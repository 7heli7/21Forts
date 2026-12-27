package com.gurennya.twentyoneforts.network.payload;

import com.gurennya.twentyoneforts.TwentyOneForts;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RequestDashboardPayload(int radius) implements CustomPacketPayload {

    public static final Type<RequestDashboardPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TwentyOneForts.MODID, "request_dashboard"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestDashboardPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> buf.writeVarInt(p.radius),
                    buf -> new RequestDashboardPayload(buf.readVarInt())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}