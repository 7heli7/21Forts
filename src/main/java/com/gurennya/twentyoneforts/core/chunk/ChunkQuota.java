package com.gurennya.twentyoneforts.core.chunk;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class ChunkQuota {

    private final Map<ResourceLocation, Integer> purchasedSlots = new HashMap<>();

    public int getPurchased(ResourceLocation typeId) {
        return purchasedSlots.getOrDefault(typeId, 0);
    }

    public void setPurchased(ResourceLocation typeId, int count) {
        purchasedSlots.put(typeId, Math.max(0, count));
    }

    public void addPurchased(ResourceLocation typeId, int delta) {
        setPurchased(typeId, getPurchased(typeId) + delta);
    }

    public Map<ResourceLocation, Integer> allPurchased() {
        return Collections.unmodifiableMap(purchasedSlots);
    }

    /**
     * Проверяет, можно ли заклеймить ещё 1 чанк указанного типа:
     * 1) не превышен ли купленный запас слотов (если тип ограничен слотами);
     * 2) не превышена ли доля этого типа от общего размера города (мягкий лимит).
     */
    public boolean canClaim(ResourceLocation typeId, int claimedOfType, int totalClaimedChunks) {
        ChunkType type = ChunkTypeRegistry.get(typeId);
        if (type == null || typeId.equals(ChunkTypeRegistry.WILDERNESS_ID)) {
            return false;
        }
        int purchased = getPurchased(typeId);
        if (purchased > 0 && claimedOfType >= purchased) {
            return false;
        }
        double maxFraction = type.maxFractionForSize(Math.max(1, totalClaimedChunks + 1));
        if (maxFraction < 1.0) {
            int maxByRatio = (int) Math.ceil((totalClaimedChunks + 1) * maxFraction);
            return claimedOfType < maxByRatio;
        }
        return true;
    }

    /**
     * Полный upkeep города:
     * - за каждый заклеймленный чанк начисляется baseUpkeep;
     * - за каждый купленный, но свободный слот — reserveUpkeep.
     */
    public double calculateUpkeep(Map<ResourceLocation, Integer> claimedCounts) {
        double total = 0.0;
        for (ChunkType type : ChunkTypeRegistry.all()) {
            ResourceLocation id = type.id();
            int claimed = claimedCounts.getOrDefault(id, 0);
            int purchased = getPurchased(id);
            int unused = Math.max(0, purchased - claimed);
            total += claimed * type.baseUpkeep();
            total += unused * type.reserveUpkeep();
        }
        return total;
    }
}