package com.gurennya.twentyoneforts.network.dto;

import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.UUID;

public record WarSummaryDto(
        UUID warId,
        String phase,
        String attackerName,
        String defenderName,
        String demandKind,
        int attackerLives,
        int defenderLives,
        long secondsLeft,
        boolean canRespond,     // можно Принять/Отклонить (защитник в PENDING)
        boolean canWithdraw,    // можно Отозвать (атакующий в PENDING)
        boolean canSkipWait     // можно пропустить ожидание (сторона в PREPARATION)
) {
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUUID(warId);
        buf.writeUtf(phase);
        buf.writeUtf(attackerName);
        buf.writeUtf(defenderName);
        buf.writeUtf(demandKind);
        buf.writeVarInt(attackerLives);
        buf.writeVarInt(defenderLives);
        buf.writeLong(secondsLeft);
        buf.writeBoolean(canRespond);
        buf.writeBoolean(canWithdraw);
        buf.writeBoolean(canSkipWait);
    }

    public static WarSummaryDto read(RegistryFriendlyByteBuf buf) {
        return new WarSummaryDto(
                buf.readUUID(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readLong(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean()
        );
    }
}