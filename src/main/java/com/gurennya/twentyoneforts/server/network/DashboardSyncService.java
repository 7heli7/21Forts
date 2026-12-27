package com.gurennya.twentyoneforts.server.network;

import com.gurennya.twentyoneforts.core.chunk.ChunkTypeRegistry;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.core.town.Nation;
import com.gurennya.twentyoneforts.core.town.Town;
import com.gurennya.twentyoneforts.core.town.WarSubject;
import com.gurennya.twentyoneforts.core.war.WarPhase;
import com.gurennya.twentyoneforts.core.war.WarRecord;
import com.gurennya.twentyoneforts.network.dto.ChunkCellDto;
import com.gurennya.twentyoneforts.network.dto.WarSummaryDto;
import com.gurennya.twentyoneforts.network.payload.ChunkActionPayload;
import com.gurennya.twentyoneforts.network.payload.DashboardSnapshotPayload;
import com.gurennya.twentyoneforts.network.payload.WarActionPayload;
import com.gurennya.twentyoneforts.server.storage.ChunkClaimStorage;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import com.gurennya.twentyoneforts.server.storage.WarStorage;
import com.gurennya.twentyoneforts.server.war.WarService;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class DashboardSyncService {

    private static final int MAX_RADIUS = 6;

    private DashboardSyncService() {}

    public static void sendSnapshot(ServerPlayer player, int requestedRadius) {
        int radius = Math.max(1, Math.min(MAX_RADIUS, requestedRadius));
        ServerLevel level = player.serverLevel();
        MinecraftServer server = player.server;
        TownStorage towns = TownStorage.get(server);
        ChunkClaimStorage claims = ChunkClaimStorage.get(level);
        WarStorage wars = WarStorage.get(server);

        int centerX = player.blockPosition().getX() >> 4;
        int centerZ = player.blockPosition().getZ() >> 4;

        List<ChunkCellDto> cells = new ArrayList<>((2 * radius + 1) * (2 * radius + 1));
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int cx = centerX + dx;
                int cz = centerZ + dz;
                ClaimedChunk claim = claims.getClaim(cx, cz);
                if (claim == null) {
                    cells.add(new ChunkCellDto(cx, cz, "wilderness", 0x44333333, "", false));
                } else {
                    Town owner = towns.getTown(claim.ownerTownId());
                    String ownerName = owner != null ? owner.name() : "?";
                    cells.add(new ChunkCellDto(
                            cx, cz,
                            claim.typeId().getPath(),
                            claim.type().mapColor(),
                            ownerName,
                            claim.isContested()
                    ));
                }
            }
        }

        Town myTown = towns.getTownOfPlayer(player.getUUID());
        long now = System.currentTimeMillis();
        List<WarSummaryDto> warDtos = new ArrayList<>();
        for (WarRecord war : wars.getOngoingWars()) {
            boolean isAttackerAuth = hasAuthorityOver(towns, player.getUUID(), war.attacker());
            boolean isDefenderAuth = hasAuthorityOver(towns, player.getUUID(), war.defender());
            warDtos.add(new WarSummaryDto(
                    war.id(),
                    war.phase().name(),
                    WarService.describeSubject(server, war.attacker()),
                    WarService.describeSubject(server, war.defender()),
                    war.demand().kind(),
                    war.attackerLives(),
                    war.defenderLives(),
                    Math.max(0L, (war.phaseDeadlineMillis() - now) / 1000L),
                    war.phase() == WarPhase.PENDING && isDefenderAuth,
                    war.phase() == WarPhase.PENDING && isAttackerAuth,
                    war.phase() == WarPhase.PREPARATION && (isAttackerAuth || isDefenderAuth)
            ));
        }

        DashboardSnapshotPayload snapshot = new DashboardSnapshotPayload(
                centerX, centerZ, radius,
                myTown != null ? myTown.name() : "",
                myTown != null ? myTown.balance() : 0.0,
                myTown != null && myTown.isStaff(player.getUUID()),
                myTown != null && myTown.isLockedForWar(),
                cells,
                warDtos
        );
        PacketDistributor.sendToPlayer(player, snapshot);
    }

    public static void handleChunkAction(ServerPlayer player, ChunkActionPayload payload) {
        ServerLevel level = player.serverLevel();
        ChunkClaimStorage claims = ChunkClaimStorage.get(level);
        TownStorage towns = TownStorage.get(player.server);
        Town myTown = towns.getTownOfPlayer(player.getUUID());
        long key = ChunkPos.asLong(payload.chunkX(), payload.chunkZ());
        ClaimedChunk existing = claims.getClaim(key);

        switch (payload.action()) {
            case CLAIM_TERRITORIAL, CLAIM_RESIDENTIAL, CLAIM_TREASURY -> {
                if (myTown == null || !myTown.isStaff(player.getUUID())) {
                    player.displayClientMessage(Component.literal("Нужны права мэра/комэра"), true);
                    break;
                }
                if (existing != null && !existing.ownerTownId().equals(myTown.id())) {
                    player.displayClientMessage(Component.literal("Чанк занят другим городом"), true);
                    break;
                }
                ResourceLocation typeId = switch (payload.action()) {
                    case CLAIM_RESIDENTIAL -> ChunkTypeRegistry.RESIDENTIAL_ID;
                    case CLAIM_TREASURY -> ChunkTypeRegistry.TREASURY_ID;
                    default -> ChunkTypeRegistry.TERRITORIAL_ID;
                };
                claims.putClaim(new ClaimedChunk(key, myTown.id(), typeId, System.currentTimeMillis()));
            }
            case UNCLAIM -> {
                if (myTown == null || !myTown.isStaff(player.getUUID())
                        || existing == null || !existing.ownerTownId().equals(myTown.id())) {
                    player.displayClientMessage(Component.literal("Нет прав на снятие клейма"), true);
                    break;
                }
                claims.removeClaim(key);
            }
            case TOGGLE_CONTESTED -> {
                if (existing == null || !existing.type().flags().allowContested()) {
                    player.displayClientMessage(Component.literal("Флаг contested доступен только на territorial_claim"), true);
                    break;
                }
                existing.setContested(!existing.isContested());
                claims.setDirty();
            }
        }

        sendSnapshot(player, payload.refreshRadius());
    }

    public static void handleWarAction(ServerPlayer player, WarActionPayload payload) {
        MinecraftServer server = player.server;
        WarRecord war = WarStorage.get(server).getWar(payload.warId());
        if (war == null) return;

        TownStorage towns = TownStorage.get(server);
        boolean isAttacker = hasAuthorityOver(towns, player.getUUID(), war.attacker());
        boolean isDefender = hasAuthorityOver(towns, player.getUUID(), war.defender());

        switch (payload.action()) {
            case ACCEPT -> {
                if (isDefender) WarService.acceptUltimatum(server, war);
            }
            case REJECT -> {
                if (isDefender) WarService.rejectUltimatum(server, war);
            }
            case WITHDRAW -> {
                if (isAttacker) WarService.withdrawUltimatum(server, war);
            }
            case SKIP_WAIT -> {
                if (isAttacker) WarService.markReadyToSkip(server, war, WarRecord.Side.ATTACKER);
                if (isDefender) WarService.markReadyToSkip(server, war, WarRecord.Side.DEFENDER);
            }
        }

        sendSnapshot(player, payload.refreshRadius());
    }

    private static boolean hasAuthorityOver(TownStorage towns, UUID playerId, WarSubject subject) {
        if (subject instanceof WarSubject.PlayerSubject ps) {
            return ps.id().equals(playerId);
        } else if (subject instanceof WarSubject.TownSubject ts) {
            Town town = towns.getTown(ts.id());
            return town != null && town.isStaff(playerId);
        } else if (subject instanceof WarSubject.NationSubject ns) {
            Nation nation = towns.getNation(ns.id());
            if (nation == null || nation.capitalTownId() == null) return false;
            Town cap = towns.getTown(nation.capitalTownId());
            return cap != null && cap.isStaff(playerId);
        }
        return false;
    }
}