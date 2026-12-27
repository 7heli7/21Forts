package com.gurennya.twentyoneforts.core.war;

import net.minecraft.nbt.CompoundTag;

public record PendingPlayerPenalty(
        boolean clearInventory,
        double moneyPenaltyPercent,
        long createdAtMillis,
        String reason
) {
    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("clearInv", clearInventory);
        t.putDouble("moneyPct", moneyPenaltyPercent);
        t.putLong("createdAt", createdAtMillis);
        t.putString("reason", reason);
        return t;
    }

    public static PendingPlayerPenalty fromNbt(CompoundTag t) {
        return new PendingPlayerPenalty(
                t.getBoolean("clearInv"),
                t.getDouble("moneyPct"),
                t.getLong("createdAt"),
                t.getString("reason")
        );
    }
}