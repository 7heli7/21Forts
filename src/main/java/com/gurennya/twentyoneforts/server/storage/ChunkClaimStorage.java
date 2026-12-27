package com.gurennya.twentyoneforts.server.storage;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.core.chunk.ClaimedChunk;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ChunkClaimStorage extends SavedData {

    private static final String DATA_NAME = TwentyOneForts.MODID + "_chunk_claims";

    private static final Factory<ChunkClaimStorage> FACTORY = new Factory<>(
            ChunkClaimStorage::new,
            ChunkClaimStorage::load
    );

    private final Long2ObjectMap<ClaimedChunk> claims = new Long2ObjectOpenHashMap<>();

    public static ChunkClaimStorage get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public ClaimedChunk getClaim(int chunkX, int chunkZ) {
        return claims.get(ChunkPos.asLong(chunkX, chunkZ));
    }

    public ClaimedChunk getClaim(long chunkKey) {
        return claims.get(chunkKey);
    }

    public void putClaim(ClaimedChunk claim) {
        claims.put(claim.chunkKey(), claim);
        setDirty();
    }

    public ClaimedChunk removeClaim(long chunkKey) {
        ClaimedChunk removed = claims.remove(chunkKey);
        if (removed != null) {
            setDirty();
        }
        return removed;
    }

    public List<ClaimedChunk> getClaimsByTown(UUID townId) {
        List<ClaimedChunk> result = new ArrayList<>();
        for (ClaimedChunk claim : claims.values()) {
            if (claim.ownerTownId().equals(townId)) {
                result.add(claim);
            }
        }
        return result;
    }

    public int count() {
        return claims.size();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ClaimedChunk claim : claims.values()) {
            list.add(claim.toNbt());
        }
        tag.put("claims", list);
        return tag;
    }

    private static ChunkClaimStorage load(CompoundTag tag, HolderLookup.Provider registries) {
        ChunkClaimStorage storage = new ChunkClaimStorage();
        ListTag list = tag.getList("claims", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ClaimedChunk claim = ClaimedChunk.fromNbt(list.getCompound(i));
            storage.claims.put(claim.chunkKey(), claim);
        }
        return storage;
    }
}