package com.gurennya.twentyoneforts.server.jobs;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import com.gurennya.twentyoneforts.server.storage.ChunkClaimStorage;
import com.gurennya.twentyoneforts.server.storage.JobQueueStorage;
import com.gurennya.twentyoneforts.server.storage.TownStorage;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.UUID;

@EventBusSubscriber(modid = TwentyOneForts.MODID)
public final class ServerJobScheduler {

    // Жёсткий бюджет на один тик (TPS-safe): не более 2 мс И не более 25 чанков
    private static final long MAX_NANOS_PER_TICK = 2_000_000L;
    private static final int MAX_CHUNKS_PER_TICK = 25;

    @FunctionalInterface
    public interface RollbackHandler {
        void onChunkUnclaimed(ServerLevel level, long chunkKey);
    }

    // Точка расширения для будущего terrain rollback
    private static RollbackHandler rollbackHandler = (level, chunkKey) -> {};

    private ServerJobScheduler() {}

    public static void setRollbackHandler(RollbackHandler handler) {
        rollbackHandler = handler;
    }

    /**
     * Подключается к TownStorage.setUnclaimHandler(...) при инициализации мода.
     */
    public static void enqueueTownDisband(MinecraftServer server, UUID townId) {
        enqueueTownUnclaim(server, townId, false, "town_disband:" + townId);
    }

    public static void enqueueTownUnclaim(MinecraftServer server, UUID townId, boolean rollback, String reason) {
        JobQueueStorage queue = JobQueueStorage.get(server);
        int totalQueued = 0;

        for (ServerLevel level : server.getAllLevels()) {
            List<ClaimedChunk> townClaims = ChunkClaimStorage.get(level).getClaimsByTown(townId);
            if (townClaims.isEmpty()) continue;

            long[] keys = new long[townClaims.size()];
            for (int i = 0; i < townClaims.size(); i++) {
                keys[i] = townClaims.get(i).chunkKey();
            }

            ResourceLocation dimId = level.dimension().location();
            queue.enqueue(new ChunkUnclaimJob(dimId, keys, rollback, reason));
            totalQueued += keys.length;
        }

        if (totalQueued > 0) {
            TwentyOneForts.LOGGER.info(
                    "Queued batched unclaim: {} chunks (rollback={}, reason={})",
                    totalQueued, rollback, reason
            );
        }
    }

    /**
     * Универсальный метод для одиночного или группового отложенного unclaim (например, outpost после войны).
     */
    public static void enqueueChunks(MinecraftServer server, ResourceLocation dimensionId, long[] chunkKeys, boolean rollback, String reason) {
        if (chunkKeys.length == 0) return;
        JobQueueStorage.get(server).enqueue(new ChunkUnclaimJob(dimensionId, chunkKeys, rollback, reason));
    }

    public static void installTownDisbandHook() {
        TownStorage.setUnclaimHandler(ServerJobScheduler::enqueueTownDisband);
    }

    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        JobQueueStorage queue = JobQueueStorage.get(server);
        if (queue.isEmpty()) return;

        long startNanos = System.nanoTime();
        int processed = 0;
        boolean modified = false;

        while (!queue.isEmpty() && processed < MAX_CHUNKS_PER_TICK) {
            if (System.nanoTime() - startNanos >= MAX_NANOS_PER_TICK) {
                break;
            }

            ChunkUnclaimJob job = queue.peek();
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, job.dimensionId());
            ServerLevel level = server.getLevel(dimKey);
            if (level == null) {
                // Измерение недоступно — пропускаем задачу, чтобы не заблокировать очередь
                TwentyOneForts.LOGGER.warn("Skipping unclaim job for unknown dimension: {}", job.dimensionId());
                queue.poll();
                continue;
            }

            ChunkClaimStorage claims = ChunkClaimStorage.get(level);
            while (job.hasNext() && processed < MAX_CHUNKS_PER_TICK) {
                if (System.nanoTime() - startNanos >= MAX_NANOS_PER_TICK) {
                    break;
                }

                long key = job.nextKey();
                ClaimedChunk removed = claims.removeClaim(key);
                if (removed != null && job.rollback()) {
                    rollbackHandler.onChunkUnclaimed(level, key);
                }
                processed++;
                modified = true;
            }

            if (!job.hasNext()) {
                TwentyOneForts.LOGGER.info(
                        "Finished unclaim job: {} chunks (dim={}, reason={})",
                        job.total(), job.dimensionId(), job.reason()
                );
                queue.poll();
            }
        }

        if (modified) {
            queue.setDirty();
        }
    }
}