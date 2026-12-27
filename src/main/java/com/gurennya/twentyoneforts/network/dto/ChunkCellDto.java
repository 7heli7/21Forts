package com.gurennya.twentyoneforts.network.dto;

import net.minecraft.network.RegistryFriendlyByteBuf;

public record ChunkCellDto(
        int chunkX,
        int chunkZ,
        String typePath,
        int mapColor,
        String ownerName,
        boolean contested
) {
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeInt(chunkX);
        buf.writeInt(chunkZ);
        buf.writeUtf(typePath);
        buf.writeInt(mapColor);
        buf.writeUtf(ownerName);
        buf.writeBoolean(contested);
    }

    public static ChunkCellDto read(RegistryFriendlyByteBuf buf) {
        return new ChunkCellDto(
                buf.readInt(),
                buf.readInt(),
                buf.readUtf(),
                buf.readInt(),
                buf.readUtf(),
                buf.readBoolean()
        );
    }
}