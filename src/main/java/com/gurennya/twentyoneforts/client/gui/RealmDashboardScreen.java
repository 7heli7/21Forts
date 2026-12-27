package com.gurennya.twentyoneforts.client.gui;

import com.gurennya.twentyoneforts.client.ClientEvents;
import com.gurennya.twentyoneforts.network.dto.ChunkCellDto;
import com.gurennya.twentyoneforts.network.dto.WarSummaryDto;
import com.gurennya.twentyoneforts.network.payload.ChunkActionPayload;
import com.gurennya.twentyoneforts.network.payload.DashboardSnapshotPayload;
import com.gurennya.twentyoneforts.network.payload.RequestDashboardPayload;
import com.gurennya.twentyoneforts.network.payload.WarActionPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public final class RealmDashboardScreen extends Screen {

    private static final int PANEL_W = 420;
    private static final int PANEL_H = 248;
    private static final int CELL_SIZE = 20;

    private DashboardSnapshotPayload snapshot;
    private int selectedChunkX;
    private int selectedChunkZ;
    private int panelLeft;
    private int panelTop;
    private int mapLeft;
    private int mapTop;

    public RealmDashboardScreen(DashboardSnapshotPayload initialSnapshot) {
        super(Component.literal("TwentyOneForts"));
        this.snapshot = initialSnapshot;
        this.selectedChunkX = initialSnapshot.centerChunkX();
        this.selectedChunkZ = initialSnapshot.centerChunkZ();
    }

    public void updateSnapshot(DashboardSnapshotPayload newSnapshot) {
        this.snapshot = newSnapshot;
        rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        panelLeft = (this.width - PANEL_W) / 2;
        panelTop = (this.height - PANEL_H) / 2;
        mapLeft = panelLeft + 14;
        mapTop = panelTop + 34;

        int rightX = mapLeft + (2 * snapshot.radius() + 1) * CELL_SIZE + 14;
        int btnW = 96;
        int btnH = 18;

        // Кнопки управления выбранным чанком
        addRenderableWidget(Button.builder(Component.literal("Territorial"), b -> sendChunkAction(ChunkActionPayload.Action.CLAIM_TERRITORIAL))
                .bounds(rightX, panelTop + 58, btnW, btnH).build());
        addRenderableWidget(Button.builder(Component.literal("Residential"), b -> sendChunkAction(ChunkActionPayload.Action.CLAIM_RESIDENTIAL))
                .bounds(rightX + btnW + 4, panelTop + 58, btnW, btnH).build());

        addRenderableWidget(Button.builder(Component.literal("Treasury"), b -> sendChunkAction(ChunkActionPayload.Action.CLAIM_TREASURY))
                .bounds(rightX, panelTop + 80, btnW, btnH).build());
        addRenderableWidget(Button.builder(Component.literal("Unclaim"), b -> sendChunkAction(ChunkActionPayload.Action.UNCLAIM))
                .bounds(rightX + btnW + 4, panelTop + 80, btnW, btnH).build());

        addRenderableWidget(Button.builder(Component.literal("Contested"), b -> sendChunkAction(ChunkActionPayload.Action.TOGGLE_CONTESTED))
                .bounds(rightX, panelTop + 102, btnW, btnH).build());
        addRenderableWidget(Button.builder(Component.literal("Обновить"), b ->
                        PacketDistributor.sendToServer(new RequestDashboardPayload(ClientEvents.DEFAULT_MAP_RADIUS)))
                .bounds(rightX + btnW + 4, panelTop + 102, btnW, btnH).build());

        // Кнопки для первых 2 текущих войн/ультиматумов
        int warY = panelTop + 146;
        int shown = Math.min(2, snapshot.wars().size());
        for (int i = 0; i < shown; i++) {
            WarSummaryDto w = snapshot.wars().get(i);
            int bx = rightX;
            int by = warY + i * 44 + 20;
            if (w.canRespond()) {
                addRenderableWidget(Button.builder(Component.literal("Принять"), b ->
                                PacketDistributor.sendToServer(new WarActionPayload(w.warId(), WarActionPayload.Action.ACCEPT, ClientEvents.DEFAULT_MAP_RADIUS)))
                        .bounds(bx, by, 62, 16).build());
                addRenderableWidget(Button.builder(Component.literal("Отклонить"), b ->
                                PacketDistributor.sendToServer(new WarActionPayload(w.warId(), WarActionPayload.Action.REJECT, ClientEvents.DEFAULT_MAP_RADIUS)))
                        .bounds(bx + 66, by, 68, 16).build());
            }
            if (w.canWithdraw()) {
                addRenderableWidget(Button.builder(Component.literal("Отозвать"), b ->
                                PacketDistributor.sendToServer(new WarActionPayload(w.warId(), WarActionPayload.Action.WITHDRAW, ClientEvents.DEFAULT_MAP_RADIUS)))
                        .bounds(bx, by, 68, 16).build());
            }
            if (w.canSkipWait()) {
                addRenderableWidget(Button.builder(Component.literal("В бой!"), b ->
                                PacketDistributor.sendToServer(new WarActionPayload(w.warId(), WarActionPayload.Action.SKIP_WAIT, ClientEvents.DEFAULT_MAP_RADIUS)))
                        .bounds(bx, by, 62, 16).build());
            }
        }
    }

    private void sendChunkAction(ChunkActionPayload.Action action) {
        PacketDistributor.sendToServer(new ChunkActionPayload(
                selectedChunkX, selectedChunkZ, action, ClientEvents.DEFAULT_MAP_RADIUS
        ));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        // Тёмная полупрозрачная панель и рамка
        g.fill(panelLeft, panelTop, panelLeft + PANEL_W, panelTop + PANEL_H, 0xDD14161A);
        g.renderOutline(panelLeft, panelTop, PANEL_W, PANEL_H, 0xFF4A5568);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        int gridSize = 2 * snapshot.radius() + 1;
        int rightX = mapLeft + gridSize * CELL_SIZE + 14;

        // Заголовки
        g.drawString(font, "TwentyOneForts — Карта чанков", panelLeft + 14, panelTop + 12, 0xFFFFD54F);
        String townLine = snapshot.myTownName().isEmpty()
                ? "Вы не состоите в городе"
                : String.format("Город: %s (%.1f) %s",
                snapshot.myTownName(),
                snapshot.myTownBalance(),
                snapshot.myTownLocked() ? "[ВОЙНА]" : "");
        g.drawString(font, townLine, rightX, panelTop + 34, snapshot.myTownLocked() ? 0xFFFF6666 : 0xFFFFFFFF);
        g.drawString(font, "Чанк: [" + selectedChunkX + ", " + selectedChunkZ + "]", rightX, panelTop + 46, 0xFFAAAAAA);

        // Отрисовка сетки 9x9
        ChunkCellDto hovered = null;
        for (ChunkCellDto cell : snapshot.cells()) {
            int dx = cell.chunkX() - (snapshot.centerChunkX() - snapshot.radius());
            int dz = cell.chunkZ() - (snapshot.centerChunkZ() - snapshot.radius());
            int x = mapLeft + dx * CELL_SIZE;
            int y = mapTop + dz * CELL_SIZE;

            int color = (cell.mapColor() & 0x00FFFFFF) | 0xCC000000;
            g.fill(x + 1, y + 1, x + CELL_SIZE - 1, y + CELL_SIZE - 1, color);

            if (cell.contested()) {
                g.renderOutline(x + 1, y + 1, CELL_SIZE - 2, CELL_SIZE - 2, 0xFFFF2222);
            }
            if (cell.chunkX() == snapshot.centerChunkX() && cell.chunkZ() == snapshot.centerChunkZ()) {
                g.fill(x + 8, y + 8, x + 12, y + 12, 0xFFFFFFFF); // позиция игрока
            }
            if (cell.chunkX() == selectedChunkX && cell.chunkZ() == selectedChunkZ) {
                g.renderOutline(x, y, CELL_SIZE, CELL_SIZE, 0xFFFFFF00);
            }

            if (mouseX >= x && mouseX < x + CELL_SIZE && mouseY >= y && mouseY < y + CELL_SIZE) {
                hovered = cell;
            }
        }

        // Список войн/ультиматумов
        g.drawString(font, "Активные войны и ультиматумы:", rightX, panelTop + 132, 0xFFFFD54F);
        int warY = panelTop + 146;
        if (snapshot.wars().isEmpty()) {
            g.drawString(font, "Нет активных войн", rightX, warY, 0xFF888888);
        } else {
            int shown = Math.min(2, snapshot.wars().size());
            for (int i = 0; i < shown; i++) {
                WarSummaryDto w = snapshot.wars().get(i);
                int y = warY + i * 44;
                g.drawString(font, w.phase() + " | " + w.attackerLives() + ":" + w.defenderLives() + " | " + w.secondsLeft() + "s",
                        rightX, y, 0xFFFFFFFF);
                g.drawString(font, trim(w.attackerName() + " vs " + w.defenderName(), 32),
                        rightX, y + 10, 0xFFBBBBBB);
            }
        }

        // Легенда под картой
        g.drawString(font, "Белая точка — вы | Красная рамка — contested", mapLeft, mapTop + gridSize * CELL_SIZE + 8, 0xFF999999);

        if (hovered != null) {
            String tip = hovered.ownerName().isEmpty()
                    ? hovered.typePath() + " [" + hovered.chunkX() + "," + hovered.chunkZ() + "]"
                    : hovered.ownerName() + " — " + hovered.typePath()
                    + (hovered.contested() ? " (CONTESTED)" : "");
            g.renderTooltip(font, Component.literal(tip), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int gridSize = 2 * snapshot.radius() + 1;
            int mapW = gridSize * CELL_SIZE;
            if (mouseX >= mapLeft && mouseX < mapLeft + mapW && mouseY >= mapTop && mouseY < mapTop + mapW) {
                int dx = (int) ((mouseX - mapLeft) / CELL_SIZE);
                int dz = (int) ((mouseY - mapTop) / CELL_SIZE);
                selectedChunkX = snapshot.centerChunkX() - snapshot.radius() + dx;
                selectedChunkZ = snapshot.centerChunkZ() - snapshot.radius() + dz;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static String trim(String text, int maxLen) {
        return text.length() <= maxLen ? text : text.substring(0, maxLen - 1) + "…";
    }
}