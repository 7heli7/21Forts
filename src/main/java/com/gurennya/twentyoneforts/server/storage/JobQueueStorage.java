package com.gurennya.twentyoneforts.server.storage;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.server.jobs.ChunkUnclaimJob;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayDeque;
import java.util.Deque;

public final class JobQueueStorage extends SavedData {

    private static final String DATA_NAME = TwentyOneForts.MODID + "_job_queue";

    private static final Factory<JobQueueStorage> FACTORY = new Factory<>(
            JobQueueStorage::new,
            JobQueueStorage::load
    );

    private final Deque<ChunkUnclaimJob> unclaimQueue = new ArrayDeque<>();

    public static JobQueueStorage get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public void enqueue(ChunkUnclaimJob job) {
        if (job != null && job.hasNext()) {
            unclaimQueue.addLast(job);
            setDirty();
        }
    }

    public ChunkUnclaimJob peek() {
        return unclaimQueue.peekFirst();
    }

    public ChunkUnclaimJob poll() {
        ChunkUnclaimJob job = unclaimQueue.pollFirst();
        if (job != null) {
            setDirty();
        }
        return job;
    }

    public boolean isEmpty() {
        return unclaimQueue.isEmpty();
    }

    public int pendingJobCount() {
        return unclaimQueue.size();
    }

    public int pendingChunkCount() {
        int sum = 0;
        for (ChunkUnclaimJob job : unclaimQueue) {
            sum += job.remaining();
        }
        return sum;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ChunkUnclaimJob job : unclaimQueue) {
            if (job.hasNext()) {
                list.add(job.toNbt());
            }
        }
        tag.put("unclaimJobs", list);
        return tag;
    }

    private static JobQueueStorage load(CompoundTag tag, HolderLookup.Provider registries) {
        JobQueueStorage storage = new JobQueueStorage();
        ListTag list = tag.getList("unclaimJobs", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ChunkUnclaimJob job = ChunkUnclaimJob.fromNbt(list.getCompound(i));
            if (job != null) {
                storage.unclaimQueue.addLast(job);
            }
        }
        return storage;
    }
}