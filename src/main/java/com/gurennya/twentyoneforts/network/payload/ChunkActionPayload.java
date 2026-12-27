package com.gurennya.twentyoneforts.network.payload;

import com.gurennya.twentyoneforts.TwentyOneForts;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ChunkActionPayload(int chunkX, int chunkZ, Action action, int refreshRadius) implements CustomPacketPayload {

    public enum Action {
        CLAIM_TERRITORIAL,
        CLAIM_RESIDENTIAL,
        CLAIM_TREASURY,
        UNCLAIM,
        TOGGLE_CONTESTED
    }

    public static final Type<ChunkActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TwentyOneForts.MODID, "chunk_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChunkActionPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeInt(p.chunkX);
                        buf.writeInt(p.chunkZ);
                        buf.writeEnum(p.action);
                        buf.writeVarInt(p.refreshRadius);
                    },
                    buf -> new ChunkActionPayload(
                            buf.readInt(),
                            buf.readInt(),
                            buf.readEnum(Action.class),
                            buf.readVarInt()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}