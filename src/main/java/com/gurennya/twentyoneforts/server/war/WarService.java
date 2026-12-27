package com.gurennya.twentyoneforts.server.war;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.town.Nation;
import com.gurennya.twentyoneforts.core.town.Town;
import com.gurennya.twentyoneforts.core.town.WarSubject;
import com.gurennya.twentyoneforts.core.town.WarWindow;
import com.gurennya.twentyoneforts.core.war.CasusBelliEntry;
import com.gurennya.twentyoneforts.core.war.PendingPlayerPenalty;
import com.gurennya.twentyoneforts.core.war.UltimatumDemand;
import com.gurennya.twentyoneforts.core.war.WarPhase;
import com.gurennya.twentyoneforts.core.war.WarRecord;
import com.gurennya.twentyoneforts.server.jobs.ServerJobScheduler;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import com.gurennya.twentyoneforts.server.storage.WarStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class WarService {

    @FunctionalInterface
    public interface PlayerBalanceBridge {
        void takePercent(MinecraftServer server, UUID playerId, double percent);
    }

    // Точка интеграции с будущим модом/плагином экономики игроков (Town/Nation уже работают напрямую)
    private static PlayerBalanceBridge playerBalanceBridge = (server, playerId, percent) ->
            TwentyOneForts.LOGGER.info("[ECONOMY-STUB] Would take {}% balance from player {}", percent * 100.0, playerId);

    // Отложенная очистка аванпоста победителя (через 1 час после победы)
    private static final Map<UUID, ScheduledOutpostCleanup> WINNER_OUTPOST_CLEANUPS = new HashMap<>();

    private record ScheduledOutpostCleanup(ResourceLocation dimId, long chunkKey, long executeAtMillis) {}

    private WarService() {}

    public static void setPlayerBalanceBridge(PlayerBalanceBridge bridge) {
        playerBalanceBridge = bridge;
    }

    public static WarRecord findWarByPrefix(MinecraftServer server, String prefix) {
        String lower = prefix.toLowerCase();
        for (WarRecord war : WarStorage.get(server).allWars()) {
            if (war.id().toString().toLowerCase().startsWith(lower)) {
                return war;
            }
        }
        return null;
    }

    public static WarRecord declareUltimatum(
            MinecraftServer server,
            WarSubject attacker,
            WarSubject defender,
            UltimatumDemand demand
    ) {
        if (attacker.equals(defender)) return null;
        WarStorage wars = WarStorage.get(server);
        if (wars.hasOngoingDefense(defender)) return null;

        long now = System.currentTimeMillis();
        WarRecord war = new WarRecord(
                UUID.randomUUID(),
                attacker,
                defender,
                demand,
                now,
                now + WarConfig.ULTIMATUM_TTL_MS
        );

        registerDefaultParticipants(server, war, WarRecord.Side.ATTACKER, attacker);
        registerDefaultParticipants(server, war, WarRecord.Side.DEFENDER, defender);
        war.recomputeLifeCounters(WarConfig.LIVES_PER_PLAYER, WarConfig.SMALLER_TEAM_MAX_FRACTION_OF_LARGER);

        wars.putWar(war);
        refreshWarLocks(server);
        broadcast(server, "Объявлен ультиматум [" + shortId(war.id()) + "]: "
                + describeSubject(server, attacker) + " → " + describeSubject(server, defender)
                + " (" + demand.kind() + "). Срок ответа: 48ч.");
        return war;
    }

    public static boolean acceptUltimatum(MinecraftServer server, WarRecord war) {
        if (war.phase() != WarPhase.PENDING) return false;
        executeDemand(server, war);
        war.setWinner(WarRecord.Side.ATTACKER);
        war.setPhase(WarPhase.RESOLVED);
        WarStorage.get(server).markChanged();
        refreshWarLocks(server);
        broadcast(server, "Ультиматум [" + shortId(war.id()) + "] принят. Условия выполнены.");
        return true;
    }

    public static boolean rejectUltimatum(MinecraftServer server, WarRecord war) {
        if (war.phase() != WarPhase.PENDING) return false;
        startPreparation(server, war, System.currentTimeMillis());
        return true;
    }

    public static boolean withdrawUltimatum(MinecraftServer server, WarRecord war) {
        if (war.phase() != WarPhase.PENDING) return false;
        long now = System.currentTimeMillis();
        war.setPhase(WarPhase.WITHDRAWN);

        WarStorage wars = WarStorage.get(server);
        wars.addCasusBelli(new CasusBelliEntry(
                UUID.randomUUID(),
                war.defender(),
                war.attacker(),
                CasusBelliEntry.Reason.ULTIMATUM_WITHDRAWN,
                null,
                now,
                now + WarConfig.CASUS_BELLI_TTL_MS
        ));
        wars.markChanged();
        refreshWarLocks(server);
        broadcast(server, "Ультиматум [" + shortId(war.id()) + "] отозван. Защитник получил ответный Casus Belli.");
        return true;
    }

    public static void startPreparation(MinecraftServer server, WarRecord war, long nowMillis) {
        WarWindow attWindow = resolveWarWindow(server, war.attacker());
        WarWindow defWindow = resolveWarWindow(server, war.defender());
        Optional<WarWindow> overlap = WarWindow.findOverlap(attWindow, defWindow);
        WarWindow chosen = overlap.orElse(WarWindow.SERVER_DEFAULT);

        war.setPhase(WarPhase.PREPARATION);
        war.setPhaseDeadlineMillis(nowMillis + WarConfig.PREPARATION_DURATION_MS);
        war.recomputeLifeCounters(WarConfig.LIVES_PER_PLAYER, WarConfig.SMALLER_TEAM_MAX_FRACTION_OF_LARGER);
        WarStorage.get(server).markChanged();
        refreshWarLocks(server);

        broadcast(server, String.format(
                "Война [%s]: этап подготовки (24ч). Окно боя UTC: %02d:%02d (+%dм). Жизни: %d vs %d.",
                shortId(war.id()),
                chosen.startMinuteUtc() / 60,
                chosen.startMinuteUtc() % 60,
                chosen.durationMinutes(),
                war.attackerLives(),
                war.defenderLives()
        ));
    }

    public static void startActiveBattle(MinecraftServer server, WarRecord war, long nowMillis) {
        war.setPhase(WarPhase.ACTIVE);
        war.setPhaseDeadlineMillis(nowMillis + WarConfig.ACTIVE_MAX_DURATION_MS);
        war.markCombat(nowMillis);
        WarStorage.get(server).markChanged();
        refreshWarLocks(server);

        broadcast(server, String.format(
                "Война [%s] НАЧАЛАСЬ! Счётчик жизней: %s=%d vs %s=%d.",
                shortId(war.id()),
                describeSubject(server, war.attacker()), war.attackerLives(),
                describeSubject(server, war.defender()), war.defenderLives()
        ));
    }

    public static boolean markReadyToSkip(MinecraftServer server, WarRecord war, WarRecord.Side side) {
        if (war.phase() != WarPhase.PREPARATION) return false;
        if (side == WarRecord.Side.ATTACKER) war.setAttackerReadyToSkip(true);
        if (side == WarRecord.Side.DEFENDER) war.setDefenderReadyToSkip(true);

        if (war.isAttackerReadyToSkip() && war.isDefenderReadyToSkip()) {
            startActiveBattle(server, war, System.currentTimeMillis());
        } else {
            WarStorage.get(server).markChanged();
        }
        return true;
    }

    public static void resolveWar(MinecraftServer server, WarRecord war, WarRecord.Side winner, String reason) {
        if (war.phase() == WarPhase.RESOLVED || war.phase() == WarPhase.CANCELLED || war.phase() == WarPhase.WITHDRAWN) {
            return;
        }
        war.setWinner(winner);
        war.setPhase(WarPhase.RESOLVED);

        WarRecord.Side loser = (winner == WarRecord.Side.ATTACKER) ? WarRecord.Side.DEFENDER : WarRecord.Side.ATTACKER;
        WarSubject winnerSub = (winner == WarRecord.Side.ATTACKER) ? war.attacker() : war.defender();
        WarSubject loserSub = (loser == WarRecord.Side.ATTACKER) ? war.attacker() : war.defender();

        applyDefeatConsequences(server, winnerSub, loserSub, war);
        scheduleOutpostCleanups(server, winner, loser, war);

        WarStorage.get(server).markChanged();
        refreshWarLocks(server);

        broadcast(server, String.format(
                "Война [%s] завершена! Победитель: %s (%s).",
                shortId(war.id()), describeSubject(server, winnerSub), reason
        ));
    }

    public static void tickOutpostCleanups(MinecraftServer server, long nowMillis) {
        if (WINNER_OUTPOST_CLEANUPS.isEmpty()) return;
        List<UUID> done = new ArrayList<>();
        for (Map.Entry<UUID, ScheduledOutpostCleanup> entry : WINNER_OUTPOST_CLEANUPS.entrySet()) {
            ScheduledOutpostCleanup c = entry.getValue();
            if (nowMillis >= c.executeAtMillis) {
                ServerJobScheduler.enqueueChunks(
                        server, c.dimId, new long[]{c.chunkKey}, true, "winner_outpost_expired"
                );
                done.add(entry.getKey());
            }
        }
        done.forEach(WINNER_OUTPOST_CLEANUPS::remove);
    }

    private static void scheduleOutpostCleanups(MinecraftServer server, WarRecord.Side winner, WarRecord.Side loser, WarRecord war) {
        ResourceLocation loserDim = war.outpostDim(loser);
        Long loserChunk = war.outpostChunk(loser);
        if (loserDim != null && loserChunk != null) {
            ServerJobScheduler.enqueueChunks(
                    server, loserDim, new long[]{loserChunk}, true, "loser_outpost_immediate"
            );
            war.clearOutpost(loser);
        }

        ResourceLocation winnerDim = war.outpostDim(winner);
        Long winnerChunk = war.outpostChunk(winner);
        if (winnerDim != null && winnerChunk != null) {
            WINNER_OUTPOST_CLEANUPS.put(
                    UUID.randomUUID(),
                    new ScheduledOutpostCleanup(winnerDim, winnerChunk, System.currentTimeMillis() + WarConfig.WINNER_OUTPOST_CLEANUP_MS)
            );
            war.clearOutpost(winner);
        }
    }

    private static void executeDemand(MinecraftServer server, WarRecord war) {
        TownStorage towns = TownStorage.get(server);
        UltimatumDemand demand = war.demand();

        if (demand instanceof UltimatumDemand.PayAmount pay) {
            transferBalance(towns, war.defender(), war.attacker(), pay.amount());
        } else if (demand instanceof UltimatumDemand.TransferTown tt) {
            UUID newMayor = tt.newMayorId() != null ? tt.newMayorId() : resolveLeaderId(towns, war.attacker());
            if (newMayor != null) {
                towns.transferTown(tt.townId(), newMayor, tt.newNationId(), true);
            }
        } else if (demand instanceof UltimatumDemand.KickPlayer kp) {
            if (kp.from() instanceof WarSubject.TownSubject ts) {
                towns.removeResident(ts.id(), kp.playerId());
            }
        } else if (demand instanceof UltimatumDemand.KickTownFromNation kt) {
            towns.removeTownFromNation(kt.townId());
        } else if (demand instanceof UltimatumDemand.UnclaimChunk uc) {
            ServerJobScheduler.enqueueChunks(server, uc.dimensionId(), new long[]{uc.chunkKey()}, false, "ultimatum_unclaim");
        } else if (demand instanceof UltimatumDemand.DisbandTown dt) {
            towns.disbandTown(server, dt.townId());
        } else if (demand instanceof UltimatumDemand.DisbandNation dn) {
            Nation nation = towns.getNation(dn.nationId());
            if (nation != null) {
                for (UUID townId : new ArrayList<>(nation.towns())) {
                    towns.removeTownFromNation(townId);
                }
            }
        } else if (demand instanceof UltimatumDemand.RenameSubject rs) {
            if (rs.subject() instanceof WarSubject.TownSubject ts) {
                Town town = towns.getTown(ts.id());
                if (town != null) {
                    town.setName(rs.newName());
                    towns.setDirty();
                }
            } else if (rs.subject() instanceof WarSubject.NationSubject ns) {
                Nation nation = towns.getNation(ns.id());
                if (nation != null) {
                    nation.setName(rs.newName());
                    towns.setDirty();
                }
            }
        }
    }

    private static void applyDefeatConsequences(MinecraftServer server, WarSubject winner, WarSubject loser, WarRecord war) {
        TownStorage towns = TownStorage.get(server);
        WarStorage wars = WarStorage.get(server);
        long now = System.currentTimeMillis();

        if (loser instanceof WarSubject.TownSubject ts) {
            Town losingTown = towns.getTown(ts.id());
            if (losingTown != null) {
                double treasury = losingTown.drainBalance();
                depositToSubject(towns, winner, treasury);
                towns.setDirty();

                if (war.demand() instanceof UltimatumDemand.TransferTown tt && tt.newMayorId() != null) {
                    towns.transferTown(ts.id(), tt.newMayorId(), tt.newNationId(), true);
                } else {
                    towns.disbandTown(server, ts.id());
                }
            }
        } else if (loser instanceof WarSubject.NationSubject ns) {
            Nation losingNation = towns.getNation(ns.id());
            if (losingNation != null) {
                double treasury = losingNation.drainBalance();
                depositToSubject(towns, winner, treasury);
                for (UUID townId : new ArrayList<>(losingNation.towns())) {
                    Town t = towns.getTown(townId);
                    if (t != null) {
                        depositToSubject(towns, winner, t.drainBalance());
                        towns.disbandTown(server, townId);
                    }
                }
                towns.setDirty();
            }
        } else if (loser instanceof WarSubject.PlayerSubject ps) {
            UUID playerId = ps.id();
            boolean clearInv = ThreadLocalRandom.current().nextDouble() < WarConfig.SOLO_LOSS_CLEAR_INV_CHANCE;
            wars.blockTownJoinUntil(playerId, now + WarConfig.TOWN_JOIN_BAN_MS);

            ServerPlayer online = server.getPlayerList().getPlayer(playerId);
            if (online != null) {
                applySoloPenaltyNow(online, WarConfig.SOLO_LOSS_MONEY_PERCENT, clearInv);
            } else {
                wars.queuePenalty(playerId, new PendingPlayerPenalty(
                        clearInv, WarConfig.SOLO_LOSS_MONEY_PERCENT, now, "war_loss:" + shortId(war.id())
                ));
            }
        }
    }

    public static void applySoloPenaltyNow(ServerPlayer player, double moneyPercent, boolean clearInv) {
        playerBalanceBridge.takePercent(player.server, player.getUUID(), moneyPercent);
        if (clearInv) {
            player.getInventory().clearContent();
            player.sendSystemMessage(Component.literal("Вы проиграли войну: инвентарь очищен, 80% баланса списано, вступление в города заблокировано на 48ч."));
        } else {
            player.sendSystemMessage(Component.literal("Вы проиграли войну: 80% баланса списано, вступление в города заблокировано на 48ч (инвентарь сохранился)."));
        }
    }

    public static void refreshWarLocks(MinecraftServer server) {
        TownStorage towns = TownStorage.get(server);
        for (Town town : towns.allTowns()) town.setLockedForWar(false);
        for (Nation nation : towns.allNations()) nation.setLockedForWar(false);

        for (WarRecord war : WarStorage.get(server).getOngoingWars()) {
            lockSubject(towns, war.attacker());
            lockSubject(towns, war.defender());
        }
        towns.setDirty();
    }

    private static void lockSubject(TownStorage towns, WarSubject subject) {
        if (subject instanceof WarSubject.TownSubject ts) {
            Town t = towns.getTown(ts.id());
            if (t != null) t.setLockedForWar(true);
        } else if (subject instanceof WarSubject.NationSubject ns) {
            Nation n = towns.getNation(ns.id());
            if (n != null) {
                n.setLockedForWar(true);
                for (UUID tid : n.towns()) {
                    Town t = towns.getTown(tid);
                    if (t != null) t.setLockedForWar(true);
                }
            }
        }
    }

    private static void registerDefaultParticipants(MinecraftServer server, WarRecord war, WarRecord.Side side, WarSubject subject) {
        TownStorage towns = TownStorage.get(server);
        if (subject instanceof WarSubject.PlayerSubject ps) {
            war.registerParticipant(side, ps.id());
        } else if (subject instanceof WarSubject.TownSubject ts) {
            Town town = towns.getTown(ts.id());
            if (town != null) {
                town.residents().forEach(id -> war.registerParticipant(side, id));
            }
        } else if (subject instanceof WarSubject.NationSubject ns) {
            Nation nation = towns.getNation(ns.id());
            if (nation != null) {
                for (UUID tid : nation.towns()) {
                    Town town = towns.getTown(tid);
                    if (town != null) town.residents().forEach(id -> war.registerParticipant(side, id));
                }
            }
        }
    }

    private static WarWindow resolveWarWindow(MinecraftServer server, WarSubject subject) {
        TownStorage towns = TownStorage.get(server);
        if (subject instanceof WarSubject.TownSubject ts) {
            Town t = towns.getTown(ts.id());
            return t != null ? t.warWindow() : WarWindow.SERVER_DEFAULT;
        } else if (subject instanceof WarSubject.NationSubject ns) {
            Nation n = towns.getNation(ns.id());
            return n != null ? n.warWindow() : WarWindow.SERVER_DEFAULT;
        }
        return WarWindow.SERVER_DEFAULT;
    }

    private static void transferBalance(TownStorage towns, WarSubject from, WarSubject to, double amount) {
        if (from instanceof WarSubject.TownSubject ts) {
            Town t = towns.getTown(ts.id());
            if (t != null && t.withdraw(amount)) {
                depositToSubject(towns, to, amount);
                towns.setDirty();
            }
        } else if (from instanceof WarSubject.NationSubject ns) {
            Nation n = towns.getNation(ns.id());
            if (n != null && n.withdraw(amount)) {
                depositToSubject(towns, to, amount);
                towns.setDirty();
            }
        }
    }

    private static void depositToSubject(TownStorage towns, WarSubject subject, double amount) {
        if (amount <= 0) return;
        if (subject instanceof WarSubject.TownSubject ts) {
            Town t = towns.getTown(ts.id());
            if (t != null) t.deposit(amount);
        } else if (subject instanceof WarSubject.NationSubject ns) {
            Nation n = towns.getNation(ns.id());
            if (n != null) n.deposit(amount);
        }
    }

    private static UUID resolveLeaderId(TownStorage towns, WarSubject subject) {
        if (subject instanceof WarSubject.PlayerSubject ps) return ps.id();
        if (subject instanceof WarSubject.TownSubject ts) {
            Town t = towns.getTown(ts.id());
            return t != null ? t.mayorId() : null;
        }
        if (subject instanceof WarSubject.NationSubject ns) {
            Nation n = towns.getNation(ns.id());
            if (n != null && n.capitalTownId() != null) {
                Town cap = towns.getTown(n.capitalTownId());
                return cap != null ? cap.mayorId() : null;
            }
        }
        return null;
    }

    public static String describeSubject(MinecraftServer server, WarSubject subject) {
        TownStorage towns = TownStorage.get(server);
        if (subject instanceof WarSubject.TownSubject ts) {
            Town t = towns.getTown(ts.id());
            return t != null ? "Город:" + t.name() : "Город:" + shortId(ts.id());
        } else if (subject instanceof WarSubject.NationSubject ns) {
            Nation n = towns.getNation(ns.id());
            return n != null ? "Нация:" + n.name() : "Нация:" + shortId(ns.id());
        }
        ServerPlayer online = server.getPlayerList().getPlayer(subject.id());
        return online != null ? "Игрок:" + online.getName().getString() : "Игрок:" + shortId(subject.id());
    }

    public static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }

    public static void broadcast(MinecraftServer server, String msg) {
        server.getPlayerList().broadcastSystemMessage(Component.literal("[21Forts] " + msg), false);
    }
}