package com.gurennya.twentyoneforts.core.war;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

public record WarDeathRecord(
        UUID victimId,
        UUID killerId,          // null если environment
        String victimSide,      // "ATTACKER" / "DEFENDER"
        String cause,
        long chunkKey,
        long timestampMillis
) {
    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putUUID("victim", victimId);
        if (killerId != null) t.putUUID("killer", killerId);
        t.putString("side", victimSide);
        t.putString("cause", cause);
        t.putLong("chunk", chunkKey);
        t.putLong("ts", timestampMillis);
        return t;
    }

    public static WarDeathRecord fromNbt(CompoundTag t) {
        return new WarDeathRecord(
                t.getUUID("victim"),
                t.hasUUID("killer") ? t.getUUID("killer") : null,
                t.getString("side"),
                t.getString("cause"),
                t.getLong("chunk"),
                t.getLong("ts")
        );
    }
}