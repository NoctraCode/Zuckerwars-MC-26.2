package com.noctra.zuckerwars.client.turret;

import com.noctra.zuckerwars.block.turret.SentryTurretMenu;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.network.TurretPayloads;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Dispenser-style 3x3 GUI for Portable, High Voltage, and AI Sentry Cannon turrets + 30-degree airship rotation buttons. */
public class SentryTurretScreen extends AbstractContainerScreen<SentryTurretMenu> {
    private Button modeBtn;
    private Button rotLeftBtn;
    private Button rotRightBtn;
    private Button removeBtn;

    public SentryTurretScreen(SentryTurretMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, 176, 210);
        this.inventoryLabelY = 117;
    }

    @Override
    protected void init() {
        super.init();
        modeBtn = addRenderableWidget(Button.builder(modeText(),
                b -> ClientPacketDistributor.sendToServer(new TurretPayloads.ToggleMode(menu.containerId)))
            .bounds(leftPos + 8, topPos + 17, 160, 18).build());
        rotLeftBtn = addRenderableWidget(Button.builder(Component.literal("<- 30\u00B0"),
                b -> ClientPacketDistributor.sendToServer(new TurretPayloads.RotateMounted(menu.containerId, -1)))
            .bounds(leftPos + 120, topPos + 64, 48, 14).build());
        rotRightBtn = addRenderableWidget(Button.builder(Component.literal("+30\u00B0 ->"),
                b -> ClientPacketDistributor.sendToServer(new TurretPayloads.RotateMounted(menu.containerId, 1)))
            .bounds(leftPos + 120, topPos + 80, 48, 14).build());
        removeBtn = addRenderableWidget(Button.builder(Component.literal("Remove Turret"),
                b -> ClientPacketDistributor.sendToServer(new TurretPayloads.RemoveMounted(menu.containerId)))
            .bounds(leftPos + 8, topPos + 98, 160, 16).build());
        updateRotateVisibility();
    }

    private void updateRotateVisibility() {
        boolean mounted = menu.isMountedOnAirship();
        if (rotLeftBtn != null) rotLeftBtn.visible = mounted;
        if (rotRightBtn != null) rotRightBtn.visible = mounted;
        if (removeBtn != null) removeBtn.visible = mounted;
    }

    Component modeText() {
        int m = menu.firingMode();
        if (menu.isIronAmmo()) {
            return switch (m) {
                case AiSentryCannon.MODE_OTHER_PLAYERS -> Component.translatable("gui.zuckerwars.sentry.mode_players");
                case AiSentryCannon.MODE_OTHER_AIRSHIPS -> Component.translatable("gui.zuckerwars.turret.mode.airships");
                case AiSentryCannon.MODE_EVERY_ENTITY -> Component.translatable("gui.zuckerwars.sentry.mode_every_entity");
                default -> Component.translatable("gui.zuckerwars.sentry.mode_hostiles");
            };
        }
        if (m == HighVoltageSentryTurret.MODE_EVERY_ENTITY) {
            return Component.translatable("gui.zuckerwars.sentry.mode_every_entity");
        }
        return Component.translatable(m == PortableSentryTurret.MODE_OTHER_PLAYERS
            ? "gui.zuckerwars.sentry.mode_players"
            : "gui.zuckerwars.sentry.mode_hostiles");
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (modeBtn != null) modeBtn.setMessage(modeText());
        updateRotateVisibility();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
        g.text(font, title, 8, 5, 0xFF7BE8FF, false);
        g.text(font, Component.literal("Ammo:"), 8, 44, 0xFF9AC4DC, false);
        g.text(font, Component.literal(String.valueOf(menu.ammoCount())), 8, 54, 0xFFFFD866, false);
        g.text(font, Component.literal("Redstone:"), 8, 70, 0xFF9AC4DC, false);
        g.text(font, Component.literal(menu.isPowered() ? "ON" : "OFF"), 8, 80, menu.isPowered() ? 0xFF55FFAA : 0xFFFF7755, false);
        if (menu.isIronAmmo()) {
            g.text(font, Component.literal("Iron"), 122, 40, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Blocks"), 122, 50, 0xFF9AC4DC, false);
        } else {
            g.text(font, Component.literal("Blaze"), 122, 40, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Powder"), 122, 50, 0xFF9AC4DC, false);
        }
        if (menu.isMountedOnAirship()) {
            int off = menu.mountYawOffsetDeg();
            g.text(font, Component.literal("Aim:" + (off >= 0 ? "+" : "") + off + "\u00B0"), 120, 56, 0xFF7BE8FF, false);
        }
        g.text(font, playerInventoryTitle, 8, 117, 0xFF9AC4DC, false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF091424);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF101E30);
        g.fill(x + 2, y + 115, x + imageWidth - 2, y + 116, 0xFF28A8FF);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) slot(g, x + 62 + c * 18, y + 42 + r * 18);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) slot(g, x + 8 + c * 18, y + 128 + r * 18);
        for (int c = 0; c < 9; c++) slot(g, x + 8 + c * 18, y + 186);
    }

    static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF203850);
        g.fill(x, y, x + 16, y + 16, 0xFF3E5266);
    }
}
