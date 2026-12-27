package com.gurennya.twentyoneforts.network.payload;

import com.gurennya.twentyoneforts.TwentyOneForts;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public record WarActionPayload(UUID warId, Action action, int refreshRadius) implements CustomPacketPayload {

    public enum Action {
        ACCEPT,
        REJECT,
        WITHDRAW,
        SKIP_WAIT
    }

    public static final Type<WarActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TwentyOneForts.MODID, "war_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WarActionPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUUID(p.warId);
                        buf.writeEnum(p.action);
                        buf.writeVarInt(p.refreshRadius);
                    },
                    buf -> new WarActionPayload(
                            buf.readUUID(),
                            buf.readEnum(Action.class),
                            buf.readVarInt()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}