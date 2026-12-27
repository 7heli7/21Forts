package com.gurennya.twentyoneforts.core.war;

import com.gurennya.twentyoneforts.core.town.WarSubject;
import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

public record CasusBelliEntry(
        UUID id,
        WarSubject owner,       // кто получил право объявить ультиматум
        WarSubject target,      // кому можно объявить ультиматум (игрок / город / нация)
        Reason reason,
        UUID actorPlayerId,     // конкретный нарушитель (если применимо)
        long createdAtMillis,
        long expiresAtMillis
) {
    public enum Reason {
        RESIDENT_KILLED,
        TERRITORIAL_CLAIM_MODIFIED,
        ULTIMATUM_WITHDRAWN
    }

    public boolean isExpired(long nowMillis) {
        return nowMillis >= expiresAtMillis;
    }

    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.put("owner", owner.toNbt());
        t.put("target", target.toNbt());
        t.putString("reason", reason.name());
        if (actorPlayerId != null) t.putUUID("actor", actorPlayerId);
        t.putLong("createdAt", createdAtMillis);
        t.putLong("expiresAt", expiresAtMillis);
        return t;
    }

    public static CasusBelliEntry fromNbt(CompoundTag t) {
        return new CasusBelliEntry(
                t.getUUID("id"),
                WarSubject.fromNbt(t.getCompound("owner")),
                WarSubject.fromNbt(t.getCompound("target")),
                Reason.valueOf(t.getString("reason")),
                t.hasUUID("actor") ? t.getUUID("actor") : null,
                t.getLong("createdAt"),
                t.getLong("expiresAt")
        );
    }
}