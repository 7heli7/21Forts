package com.gurennya.twentyoneforts.server.jobs;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;

public final class ChunkUnclaimJob {

    private final ResourceLocation dimensionId;
    private final long[] chunkKeys;
    private int cursor;
    private final boolean rollback;
    private final String reason;

    public ChunkUnclaimJob(ResourceLocation dimensionId, long[] chunkKeys, boolean rollback, String reason) {
        this.dimensionId = dimensionId;
        this.chunkKeys = chunkKeys;
        this.cursor = 0;
        this.rollback = rollback;
        this.reason = reason != null ? reason : "";
    }

    public ResourceLocation dimensionId() {
        return dimensionId;
    }

    public boolean rollback() {
        return rollback;
    }

    public String reason() {
        return reason;
    }

    public boolean hasNext() {
        return cursor < chunkKeys.length;
    }

    public long nextKey() {
        return chunkKeys[cursor++];
    }

    public int remaining() {
        return Math.max(0, chunkKeys.length - cursor);
    }

    public int total() {
        return chunkKeys.length;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dimensionId.toString());
        tag.putBoolean("rollback", rollback);
        tag.putString("reason", reason);
        long[] left = cursor == 0 ? chunkKeys : Arrays.copyOfRange(chunkKeys, cursor, chunkKeys.length);
        tag.putLongArray("chunks", left);
        return tag;
    }

    public static ChunkUnclaimJob fromNbt(CompoundTag tag) {
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dim"));
        if (dim == null) {
            return null;
        }
        long[] chunks = tag.getLongArray("chunks");
        if (chunks.length == 0) {
            return null;
        }
        return new ChunkUnclaimJob(dim, chunks, tag.getBoolean("rollback"), tag.getString("reason"));
    }
}