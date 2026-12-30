package com.noctra.zuckerwars.client.airship;

import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** t51u Step 5: tabbed ship control menu screen for the SCU Airship: Galleon. */
public class AirshipScreen extends AbstractContainerScreen<AirshipMenu> {
    private static final int TAB_W = 69;
    private int tab = 0;
    private final java.util.List<Button> tabButtons = new java.util.ArrayList<>();
    private final java.util.List<int[]> actionButtons = new java.util.ArrayList<>(); // id, x, y, w, h (relative), drawn manually

    public AirshipScreen(AirshipMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, 212, 244);
        this.inventoryLabelY = 149;
        this.titleLabelY = 4;
    }

    @Override
    protected void init() {
        super.init();
        tabButtons.clear();
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    /** Dev auto test only: show a tab. */
    public void devSetTab(int t) { setTab(t); }

    private void setTab(int t) {
        tab = t;
        menu.fuelTabActive = t == 4;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        // tabs: two rows of 3 above? placed inside top area under title
        for (int i = 0; i < 6; i++) {
            int tx = leftPos + 2 + (i % 3) * TAB_W;
            int ty = topPos + 14 + (i / 3) * 12;
            if (mx >= tx && mx < tx + TAB_W - 1 && my >= ty && my < ty + 11) {
                setTab(i);
                return true;
            }
        }
        for (int[] b : buttonsForTab()) {
            int bx = leftPos + b[1], by = topPos + b[2];
            if (mx >= bx && mx < bx + b[3] && my >= by && my < by + b[4]) {
                send(b[0]);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Buttons of the current tab: {id, x, y, w, h}. */
    private java.util.List<int[]> buttonsForTab() {
        java.util.List<int[]> l = new java.util.ArrayList<>();
        switch (tab) {
            case 0 -> l.add(new int[] { 20, 26, 112, 160, 16 });
            case 1 -> {
                for (int g = 0; g < 5; g++) l.add(new int[] { 10 + g, 18, 52 + g * 17, 140, 15 });
            }
            case 2 -> {
                l.add(new int[] { 1, 26, 60, 160, 16 });
                l.add(new int[] { 2, 26, 86, 160, 16 });
            }
            case 3 -> {
                l.add(new int[] { 3, 18, 58, 20, 16 });
                l.add(new int[] { 4, 174, 58, 20, 16 });
                l.add(new int[] { 5, 18, 90, 20, 16 });
                l.add(new int[] { 6, 174, 90, 20, 16 });
            }
            case 5 -> {
                l.add(new int[] { 30, 10, 50, 192, 14 });
                l.add(new int[] { 31, 10, 67, 18, 14 });
                l.add(new int[] { 32, 184, 67, 18, 14 });
                l.add(new int[] { 33, 10, 84, 192, 14 });
                l.add(new int[] { 34, 10, 101, 192, 13 });
                l.add(new int[] { 35, 10, 116, 192, 13 });
                l.add(new int[] { 36, 10, 131, 192, 13 });
                l.add(new int[] { 37, 10, 146, 192, 13 });
                l.add(new int[] { 38, 10, 161, 192, 13 });
            }
            default -> {}
        }
        return l;
    }

    private String label(int id) {
        return switch (id) {
            case 20 -> "Fire all turrets (salvo)";
            case 1 -> "Ramp: " + (menu.rampDeployed() ? "LOWERED" : "RAISED");
            case 2 -> "Ship alarm: " + (menu.alarmActive() ? "ON" : "OFF");
            case 3, 5, 31 -> "-";
            case 4, 6, 32 -> "+";
            case 30 -> "Autopilot flight: " + (menu.autopilot() ? "ON" : "OFF");
            case 33 -> "Autopilot targeting: " + (menu.autopilotTargeting() ? "ON" : "OFF");
            case 34 -> box(menu.targetHostile()) + " Hostile mobs";
            case 35 -> box(menu.targetZborg()) + " Zuckerborg entities";
            case 36 -> box(menu.targetPlayers()) + " Players";
            case 37 -> box(menu.targetAirships()) + " Other airships";
            case 38 -> box(menu.onlyZborg()) + " Only Zuckerborg-affiliated";
            default -> {
                if (id >= 10 && id < 15) {
                    String[] n = { "Upper corners", "Bow turrets", "Stern turrets", "Port broadside", "Starboard broadside" };
                    int g = id - 10;
                    yield n[g] + ": " + (menu.groupEnabled(g) ? "ACTIVE" : "OFF");
                }
                yield "";
            }
        };
    }

    private static String box(boolean b) { return b ? "[x]" : "[ ]"; }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
        g.text(font, title, 8, 4, 0xFF7BE8FF, false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        menu.fuelTabActive = tab == 4;
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF091424);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF101E30);
        for (int i = 0; i < 6; i++) {
            int tx = x + 2 + (i % 3) * TAB_W;
            int ty = y + 14 + (i / 3) * 12;
            g.fill(tx, ty, tx + TAB_W - 1, ty + 11, i == tab ? 0xFF28A8FF : 0xFF203850);
            g.text(font, Component.literal(AirshipMenu.TAB_NAMES[i]), tx + 3, ty + 2, i == tab ? 0xFF001018 : 0xFFB8D8EA, false);
        }
        for (int[] b : buttonsForTab()) {
            int bx = x + b[1], by = y + b[2];
            g.fill(bx, by, bx + b[3], by + b[4], 0xFF2C4660);
            g.fill(bx + 1, by + 1, bx + b[3] - 1, by + b[4] - 1, 0xFF1B3046);
            String s = label(b[0]);
            g.text(font, Component.literal(s), bx + (b[3] - font.width(s)) / 2, by + (b[4] - 8) / 2, 0xFFE8F6FF, false);
        }
        switch (tab) {
            case 0 -> {
                g.text(font, Component.literal("Redstone terminals:"), x + 10, y + 46, 0xFF9AC4DC, false);
                String[] names = { "Ramp control", "Turret fire all", "Port broadside", "Starboard broadside", "Bow turrets", "Stern turrets", "Upper corners", "Ship alarm" };
                int mask = menu.redstoneMask();
                for (int i = 0; i < names.length; i++) {
                    boolean on = (mask & (1 << i)) != 0;
                    g.text(font, Component.literal(names[i] + ": " + (on ? "POWERED" : "off")), x + 14, y + 57 + i * 7 - (i > 5 ? 0 : 0), on ? 0xFFFF6655 : 0xFF7F9AAF, false);
                }
            }
            case 1 -> g.text(font, Component.literal("Hardpoint activation"), x + 10, y + 42, 0xFF9AC4DC, false);
            case 2 -> g.text(font, Component.literal("Ramp and ship alarm"), x + 10, y + 46, 0xFF9AC4DC, false);
            case 3 -> {
                String t = String.format(java.util.Locale.ROOT, "Top speed: %.1f b/s", menu.topSpeed());
                String c = String.format(java.util.Locale.ROOT, "Accel time: %.1f s", menu.accel());
                g.text(font, Component.literal(t), x + (imageWidth - font.width(t)) / 2, y + 48, 0xFFFFD866, false);
                g.text(font, Component.literal(c), x + (imageWidth - font.width(c)) / 2, y + 80, 0xFFFFD866, false);
            }
            case 4 -> {
                long energy = menu.fuelEnergy();
                long cap = AirshipEntity.getFuelEnergyCapacity();
                double frac = Math.min(1.0, energy / (double) cap);
                
                // energy meter on the right side
                int mx0 = x + 170 - 0;
                g.fill(x + 194, y + 42, x + 204, y + 148, 0xFF203850);
                int hgt = (int) Math.round(106 * frac);
                g.fill(x + 195, y + 147 - hgt, x + 203, y + 147, 0xFF40E0FF);
                for (int r = 0; r < 6; r++) for (int c = 0; c < 9; c++) slot(g, x + 26 + c * 18, y + 42 + r * 18);
                for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) slot(g, x + 26 + c * 18, y + 162 + r * 18);
                for (int c = 0; c < 9; c++) slot(g, x + 26 + c * 18, y + 220);
                String e = String.format(java.util.Locale.ROOT, "Energy: %.1f coal  (%d%%)", energy / 1600.0, (int) Math.round(frac * 100));
                g.text(font, Component.literal(e), x + 26, y + 151, 0xFFFFD866, false);
            }
            case 5 -> {
                String s = String.format(java.util.Locale.ROOT, "Speed %.1f b/s", menu.autopilotSpeed());
                g.text(font, Component.literal(s), x + (imageWidth - font.width(s)) / 2, y + 70, 0xFFFFD866, false);
            }
            default -> {}
        }
    }

    static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF203850);
        g.fill(x, y, x + 16, y + 16, 0xFF3E5266);
    }
}
