package com.gurennya.twentyoneforts.network;

import com.gurennya.twentyoneforts.network.payload.DashboardSnapshotPayload;

import java.util.function.Consumer;

public final class ClientPayloadBridge {

    private static Consumer<DashboardSnapshotPayload> dashboardConsumer = snapshot -> {};

    private ClientPayloadBridge() {}

    public static void setDashboardConsumer(Consumer<DashboardSnapshotPayload> consumer) {
        dashboardConsumer = consumer;
    }

    public static void handleDashboard(DashboardSnapshotPayload snapshot) {
        dashboardConsumer.accept(snapshot);
    }
}