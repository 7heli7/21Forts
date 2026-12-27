package com.gurennya.twentyoneforts.network;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.network.payload.ChunkActionPayload;
import com.gurennya.twentyoneforts.network.payload.DashboardSnapshotPayload;
import com.gurennya.twentyoneforts.network.payload.RequestDashboardPayload;
import com.gurennya.twentyoneforts.network.payload.WarActionPayload;
import com.gurennya.twentyoneforts.server.network.DashboardSyncService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = TwentyOneForts.MODID)
public final class ModNetworking {

    private ModNetworking() {}

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToClient(
                DashboardSnapshotPayload.TYPE,
                DashboardSnapshotPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientPayloadBridge.handleDashboard(payload))
        );

        registrar.playToServer(
                RequestDashboardPayload.TYPE,
                RequestDashboardPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        DashboardSyncService.sendSnapshot(player, payload.radius());
                    }
                })
        );

        registrar.playToServer(
                ChunkActionPayload.TYPE,
                ChunkActionPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        DashboardSyncService.handleChunkAction(player, payload);
                    }
                })
        );

        registrar.playToServer(
                WarActionPayload.TYPE,
                WarActionPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        DashboardSyncService.handleWarAction(player, payload);
                    }
                })
        );
    }
}