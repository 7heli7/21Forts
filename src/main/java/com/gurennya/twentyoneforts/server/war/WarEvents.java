package com.gurennya.twentyoneforts.server.war;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.town.Town;
import com.gurennya.twentyoneforts.core.town.WarSubject;
import com.gurennya.twentyoneforts.core.war.CasusBelliEntry;
import com.gurennya.twentyoneforts.core.war.PendingPlayerPenalty;
import com.gurennya.twentyoneforts.core.war.WarDeathRecord;
import com.gurennya.twentyoneforts.core.war.WarPhase;
import com.gurennya.twentyoneforts.core.war.WarRecord;
import com.gurennya.twentyoneforts.server.protection.CasusBelliRecorder;
import com.gurennya.twentyoneforts.server.storage.ChunkClaimStorage;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import com.gurennya.twentyoneforts.server.storage.WarStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = TwentyOneForts.MODID)
public final class WarEvents {

    private static int tickCounter = 0;

    // Runtime-состояние анти-пряток
    private static final Map<UUID, Long> COMBAT_TAG_UNTIL = new HashMap<>();
    private static final Map<UUID, Integer> SHELTER_SECONDS = new HashMap<>();
    private static final Map<UUID, Long> TEAM_OFFLINE_SINCE = new HashMap<>(); // key = warId XOR side

    private WarEvents() {}

    public static void installCasusBelliHook() {
        CasusBelliRecorder.setListener((level, actor, claim, pos, action) -> {
            MinecraftServer server = level.getServer();
            TownStorage towns = TownStorage.get(server);
            WarStorage wars = WarStorage.get(server);
            long now = System.currentTimeMillis();

            Town actorTown = towns.getTownOfPlayer(actor.getUUID());
            WarSubject target = actorTown != null
                    ? new WarSubject.TownSubject(actorTown.id())
                    : new WarSubject.PlayerSubject(actor.getUUID());

            wars.addCasusBelli(new CasusBelliEntry(
                    UUID.randomUUID(),
                    new WarSubject.TownSubject(claim.ownerTownId()),
                    target,
                    CasusBelliEntry.Reason.TERRITORIAL_CLAIM_MODIFIED,
                    actor.getUUID(),
                    now,
                    now + WarConfig.CASUS_BELLI_TTL_MS
            ));
        });
    }

    /**
     * Вызывается из ChunkProtectionEvents.onPvpDamage:
     * разрешает PvP внутри treasury/outpost, если цель под combat tag, превысила shelter timer или идёт overtime.
     */
    public static boolean shouldBypassSafePvp(ServerLevel level, Player attacker, Player victim) {
        WarStorage wars = WarStorage.get(level.getServer());
        WarRecord war = wars.findActiveWarForPlayer(victim.getUUID());
        if (war == null || war.phase() != WarPhase.ACTIVE) return false;
        if (war.sideOfPlayer(attacker.getUUID()) == WarRecord.Side.NONE) return false;
        if (war.sideOfPlayer(attacker.getUUID()) == war.sideOfPlayer(victim.getUUID())) return false;

        long now = System.currentTimeMillis();
        if (COMBAT_TAG_UNTIL.getOrDefault(victim.getUUID(), 0L) > now) return true;
        if (SHELTER_SECONDS.getOrDefault(victim.getUUID(), 0) >= WarConfig.MAX_SHELTER_SECONDS) return true;
        return isOvertimeOpenPvp(war, now);
    }

    private static boolean isOvertimeOpenPvp(WarRecord war, long now) {
        long timeLeft = war.phaseDeadlineMillis() - now;
        long sinceCombat = now - war.lastCombatMillis();
        return timeLeft <= WarConfig.FINAL_OPEN_PVP_WINDOW_MS
                || sinceCombat >= WarConfig.NO_COMBAT_OVERTIME_MS;
    }

    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        if (++tickCounter < 20) return;
        tickCounter = 0;

        MinecraftServer server = event.getServer();
        long now = System.currentTimeMillis();

        WarService.tickOutpostCleanups(server, now);

        for (WarRecord war : WarStorage.get(server).getOngoingWars()) {
            switch (war.phase()) {
                case PENDING -> {
                    if (now >= war.phaseDeadlineMillis()) {
                        WarService.startPreparation(server, war, now);
                    }
                }
                case PREPARATION -> {
                    if (now >= war.phaseDeadlineMillis()) {
                        WarService.startActiveBattle(server, war, now);
                    }
                }
                case ACTIVE -> tickActiveWar(server, war, now);
                default -> {}
            }
        }
    }

    private static void tickActiveWar(MinecraftServer server, WarRecord war, long now) {
        // 1. Проверка shelter timer для участников в treasury/outpost
        boolean openPvp = isOvertimeOpenPvp(war, now);
        updateShelterTimers(server, war.attackerParticipants(), openPvp);
        updateShelterTimers(server, war.defenderParticipants(), openPvp);

        // 2. Проверка полного оффлайна одной из команд (анти-прятки через выход из игры)
        if (checkOfflineForfeit(server, war, WarRecord.Side.ATTACKER, war.attackerParticipants(), now)) return;
        if (checkOfflineForfeit(server, war, WarRecord.Side.DEFENDER, war.defenderParticipants(), now)) return;

        // 3. Проверка дедлайна войны: побеждает больший % оставшихся жизней (при равенстве — защитник)
        if (now >= war.phaseDeadlineMillis()) {
            double attPct = war.attackerMaxLives() > 0 ? (double) war.attackerLives() / war.attackerMaxLives() : 0.0;
            double defPct = war.defenderMaxLives() > 0 ? (double) war.defenderLives() / war.defenderMaxLives() : 0.0;
            WarRecord.Side winner = attPct > defPct ? WarRecord.Side.ATTACKER : WarRecord.Side.DEFENDER;
            WarService.resolveWar(server, war, winner, "истечение времени (по % оставшихся жизней)");
        }
    }

    private static void updateShelterTimers(MinecraftServer server, Set<UUID> participants, boolean openPvp) {
        for (UUID pid : participants) {
            ServerPlayer player = server.getPlayerList().getPlayer(pid);
            if (player == null) continue;

            ClaimedChunk claim = ChunkClaimStorage.get(player.serverLevel())
                    .getClaim(ChunkPos.asLong(player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4));
            boolean inShelter = claim != null && claim.type().flags().countsAsSafeShelter();

            int secs = SHELTER_SECONDS.getOrDefault(pid, 0);
            if (inShelter) {
                secs = Math.min(WarConfig.MAX_SHELTER_SECONDS + 10, secs + 1);
                SHELTER_SECONDS.put(pid, secs);

                if (secs >= WarConfig.MAX_SHELTER_SECONDS || openPvp) {
                    player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, true));
                    if (secs == WarConfig.MAX_SHELTER_SECONDS) {
                        player.displayClientMessage(Component.literal("Время в укрытии истекло! Защита PvP отключена, вы подсвечены."), true);
                    }
                } else if (secs == WarConfig.MAX_SHELTER_SECONDS - 30) {
                    player.displayClientMessage(Component.literal("Внимание: 30 сек до отключения защиты в укрытии!"), true);
                }
            } else if (secs > 0) {
                SHELTER_SECONDS.put(pid, Math.max(0, secs - 2));
            }
        }
    }

    private static boolean checkOfflineForfeit(MinecraftServer server, WarRecord war, WarRecord.Side side, Set<UUID> participants, long now) {
        if (participants.isEmpty()) return false;
        boolean anyOnline = false;
        for (UUID pid : participants) {
            if (server.getPlayerList().getPlayer(pid) != null) {
                anyOnline = true;
                break;
            }
        }
        UUID key = new UUID(war.id().getMostSignificantBits() ^ side.ordinal(), war.id().getLeastSignificantBits());
        if (anyOnline) {
            TEAM_OFFLINE_SINCE.remove(key);
            return false;
        }
        long offlineSince = TEAM_OFFLINE_SINCE.computeIfAbsent(key, k -> now);
        if (now - offlineSince >= WarConfig.OFFLINE_FORFEIT_MS) {
            TEAM_OFFLINE_SINCE.remove(key);
            WarRecord.Side winner = (side == WarRecord.Side.ATTACKER) ? WarRecord.Side.DEFENDER : WarRecord.Side.ATTACKER;
            WarService.resolveWar(server, war, winner, "вся проигравшая команда была оффлайн");
            return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onWarDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;

        WarStorage wars = WarStorage.get(victim.server);
        WarRecord victimWar = wars.findActiveWarForPlayer(victim.getUUID());
        if (victimWar == null) return;

        if (victimWar.phase() == WarPhase.PAUSED_REVIEW) {
            event.setCanceled(true);
            attacker.displayClientMessage(Component.literal("Война на паузе для проверки администратором."), true);
            return;
        }

        WarRecord.Side attSide = victimWar.sideOfPlayer(attacker.getUUID());
        if (attSide == WarRecord.Side.NONE) {
            // Посторонний игрок ударил участника активной войны — отмена урона и телепорт на спавн
            event.setCanceled(true);
            ServerLevel overworld = attacker.server.overworld();
            BlockPos spawn = overworld.getSharedSpawnPos();
            attacker.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY() + 1.0, spawn.getZ() + 0.5, Set.of(), attacker.getYRot(), attacker.getXRot(), true);
            attacker.sendSystemMessage(Component.literal("Нельзя вмешиваться в чужую войну!"));
            return;
        }

        if (attSide != victimWar.sideOfPlayer(victim.getUUID())) {
            long now = System.currentTimeMillis();
            victimWar.markCombat(now);
            COMBAT_TAG_UNTIL.put(victim.getUUID(), now + WarConfig.COMBAT_TAG_MS);
            COMBAT_TAG_UNTIL.put(attacker.getUUID(), now + WarConfig.COMBAT_TAG_MS);
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        MinecraftServer server = victim.server;
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer p ? p : null;
        long chunkKey = ChunkPos.asLong(victim.blockPosition().getX() >> 4, victim.blockPosition().getZ() >> 4);
        long now = System.currentTimeMillis();

        // 1. Casus Belli при убийстве жителя/нации на территории города
        if (killer != null && !killer.getUUID().equals(victim.getUUID())) {
            ClaimedChunk claim = ChunkClaimStorage.get(victim.serverLevel()).getClaim(chunkKey);
            if (claim != null) {
                TownStorage towns = TownStorage.get(server);
                Town victimTown = towns.getTownOfPlayer(victim.getUUID());
                Town claimTown = towns.getTown(claim.ownerTownId());
                if (victimTown != null && claimTown != null
                        && (victimTown.id().equals(claimTown.id())
                        || (victimTown.nationId() != null && victimTown.nationId().equals(claimTown.nationId())))) {
                    Town killerTown = towns.getTownOfPlayer(killer.getUUID());
                    WarSubject target = killerTown != null
                            ? new WarSubject.TownSubject(killerTown.id())
                            : new WarSubject.PlayerSubject(killer.getUUID());
                    WarStorage.get(server).addCasusBelli(new CasusBelliEntry(
                            UUID.randomUUID(),
                            new WarSubject.TownSubject(claimTown.id()),
                            target,
                            CasusBelliEntry.Reason.RESIDENT_KILLED,
                            killer.getUUID(),
                            now,
                            now + WarConfig.CASUS_BELLI_TTL_MS
                    ));
                }
            }
        }

        // 2. Смерти участников активной войны (включая environment)
        WarStorage wars = WarStorage.get(server);
        WarRecord war = wars.findActiveWarForPlayer(victim.getUUID());
        if (war == null || war.phase() != WarPhase.ACTIVE) return;

        // Смерть от постороннего игрока не засчитывается
        if (killer != null && war.sideOfPlayer(killer.getUUID()) == WarRecord.Side.NONE) {
            return;
        }

        WarRecord.Side victimSide = war.sideOfPlayer(victim.getUUID());
        int remaining = war.decrementLife(victimSide);
        war.addDeathRecord(new WarDeathRecord(
                victim.getUUID(),
                killer != null ? killer.getUUID() : null,
                victimSide.name(),
                event.getSource().getMsgId(),
                chunkKey,
                now
        ));
        wars.markChanged();

        WarService.broadcast(server, String.format(
                "[%s] %s погиб (%s). Осталось жизней: %s=%d | %s=%d.",
                WarService.shortId(war.id()),
                victim.getName().getString(),
                event.getSource().getMsgId(),
                WarService.describeSubject(server, war.attacker()), war.attackerLives(),
                WarService.describeSubject(server, war.defender()), war.defenderLives()
        ));

        if (remaining <= 0) {
            WarRecord.Side winner = (victimSide == WarRecord.Side.ATTACKER)
                    ? WarRecord.Side.DEFENDER : WarRecord.Side.ATTACKER;
            WarService.resolveWar(server, war, winner, "закончились жизни");
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        List<PendingPlayerPenalty> penalties = WarStorage.get(player.server).takePenalties(player.getUUID());
        for (PendingPlayerPenalty p : penalties) {
            WarService.applySoloPenaltyNow(player, p.moneyPenaltyPercent(), p.clearInventory());
        }
    }
}