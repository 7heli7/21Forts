package com.gurennya.twentyoneforts.client;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.client.gui.RealmDashboardScreen;
import com.gurennya.twentyoneforts.network.ClientPayloadBridge;
import com.gurennya.twentyoneforts.network.payload.RequestDashboardPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = TwentyOneForts.MODID, value = Dist.CLIENT)
public final class ClientEvents {

    public static final int DEFAULT_MAP_RADIUS = 4; // сетка 9x9 чанков

    public static final KeyMapping OPEN_DASHBOARD_KEY = new KeyMapping(
            "key.twentyoneforts.open_dashboard",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            "key.categories.twentyoneforts"
    );

    private ClientEvents() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ClientPayloadBridge.setDashboardConsumer(snapshot -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof RealmDashboardScreen screen) {
                screen.updateSnapshot(snapshot);
            } else {
                mc.setScreen(new RealmDashboardScreen(snapshot));
            }
        }));
    }

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_DASHBOARD_KEY);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        while (OPEN_DASHBOARD_KEY.consumeClick()) {
            PacketDistributor.sendToServer(new RequestDashboardPayload(DEFAULT_MAP_RADIUS));
        }
    }
}