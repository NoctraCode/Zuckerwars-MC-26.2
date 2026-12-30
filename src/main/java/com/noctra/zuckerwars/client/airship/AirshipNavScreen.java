package com.noctra.zuckerwars.client.airship;

import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipNavMenu;
import com.noctra.zuckerwars.network.AirshipPayloads;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * SCU Airship: Galleon wheel menu (right-click the steering wheel).
 * t61u (Update 14): larger 440x300 layout (scaled down to fit at large GUI scales), turning speed control on the
 * Navigation Map tab, map range 8x farther, Misc tab with "Remove Airship", automatic repair on the Health tab,
 * and the two new autopilot targeting modes on the Turret Targeting tab.
 * Tabs: 0 Navigation Map, 1 Manual Control, 2 Health, 3 Ship Inventory, 4 Ammunition, 5 Turret Targeting, 6 Fuel, 7 Misc.
 */
public class AirshipNavScreen extends AbstractContainerScreen<AirshipNavMenu> {
    private static final int W = 510;
    private static final int H = 300;

    private static final int MAP_X = 12;
    private static final int MAP_Y = 76;
    private static final int MAP_SIZE = 192;

    private static final int RX = 214;          // right panel left
    private static final int RW = 216;          // right panel width

    private int tab = 0;
    private EditBox boxX, boxZ, boxMinAgl, boxMaxAlt;
    private Button confirmCoordsBtn, applyAltBtn;
    private boolean initializedBoxes = false;

    private int heldManualBtn = -1;

    private static final String[] MANUAL_LABELS = { "Forward", "Backward", "Left", "Right", "Up", "Down" };
    private static final int[][] MANUAL_RECTS = {
        { 182,  80, 76, 36 }, // 0: Forward
        { 182, 176, 76, 36 }, // 1: Backward
        {  96, 128, 76, 36 }, // 2: Left
        { 268, 128, 76, 36 }, // 3: Right
        { 356, 100, 70, 38 }, // 4: Up
        { 356, 156, 70, 38 }, // 5: Down
    };

    // Right-side buttons on the Navigation Map tab: {id, x, y, w, h}
    private static final int[][] NAV_BTNS = {
        { 1, RX,  56, RW, 16 },  // Autopilot ON/OFF
        { 2, RX,  98, 18, 14 },  // Speed -
        { 3, RX + RW - 18, 98, 18, 14 },  // Speed +
        { 4, RX, 116, 18, 14 },  // Accel -
        { 5, RX + RW - 18, 116, 18, 14 }, // Accel +
        { 6, RX, 134, 105, 16 }, // Landing Mode toggle
        { 7, RX + 111, 134, 105, 16 }, // Land Airship
        { 12, RX, 154, 18, 14 }, // Ascent/Descent -
        { 13, RX + RW - 18, 154, 18, 14 }, // Ascent/Descent +
        { 15, RX, 172, 18, 14 }, // Turning speed -
        { 16, RX + RW - 18, 172, 18, 14 }, // Turning speed +
    };

    private static final int[][] TARGET_BTNS = {
        { 20, 60,  46, 320, 18 },
        { 21, 60,  68, 320, 18 },
        { 22, 60,  90, 320, 18 },
        { 23, 60, 112, 320, 18 },
        { 24, 60, 134, 320, 18 },
        { 25, 60, 156, 320, 18 },
    };

    private static final int MISC_X = 120, MISC_Y = 110, MISC_W = 200, MISC_H = 24;

    private static final String[] TAB_ROW2 = { "Health", "Ship Inventory", "Ammunition", "Turret Targeting", "Fuel", "Misc", "Jukebox" };
    private static final int[] TAB2_IDS = { 2, 3, 4, 5, 6, 7, 8 };

    /** Size each tab to its label and distribute the remaining space evenly. */
    private int[][] tab2Rects() {
        int n = TAB_ROW2.length, gap = 2;
        int sum = 0;
        int[] widths = new int[n];
        for (int i = 0; i < n; i++) { widths[i] = font.width(TAB_ROW2[i]); sum += widths[i]; }
        int extra = Math.max(0, W - 16 - gap * (n - 1) - sum);
        int[][] out = new int[n][2];
        int x = 8;
        for (int i = 0; i < n; i++) {
            int pad = extra / n + (i < extra % n ? 1 : 0);
            out[i][0] = x;
            x += widths[i] + pad;
            out[i][1] = x;
            x += gap;
        }
        return out;
    }

    public AirshipNavScreen(AirshipNavMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, W, H);
        this.inventoryLabelY = 1000;
        this.titleLabelY = 5;
    }

    public void devSetTab(int t) {
        setTab(t);
    }

    /** Scale applied to the whole menu so it fits the window at large GUI scales. */
    private float uiScale() {
        return Math.min(1.0f, Math.min((this.width - 4) / (float) W, (this.height - 4) / (float) H));
    }

    private double toUiX(double x) { float s = uiScale(); return s >= 0.999f ? x : this.width / 2.0 + (x - this.width / 2.0) / s; }
    private double toUiY(double y) { float s = uiScale(); return s >= 0.999f ? y : this.height / 2.0 + (y - this.height / 2.0) / s; }

    private void pushScale(GuiGraphicsExtractor g) {
        float s = uiScale();
        g.pose().pushMatrix();
        if (s < 0.999f) {
            g.pose().translate(this.width / 2.0f, this.height / 2.0f);
            g.pose().scale(s, s);
            g.pose().translate(-this.width / 2.0f, -this.height / 2.0f);
        }
    }

    private MouseButtonEvent toUi(MouseButtonEvent e) {
        if (uiScale() >= 0.999f) return e;
        return new MouseButtonEvent(toUiX(e.x()), toUiY(e.y()), e.buttonInfo());
    }

    private void setTab(int t) {
        tab = t;
        menu.activeTab = t;
        sendMenuBtn(30 + t);
        if (t != 1 && heldManualBtn >= 0) {
            heldManualBtn = -1;
            sendManual(false, false, false, false, false, false);
        }
        updateWidgetVisibility();
    }

    @Override
    protected void init() {
        super.init();
        boxX = new EditBox(font, leftPos + 118, topPos + 44, 50, 14, Component.literal("X"));
        boxZ = new EditBox(font, leftPos + 182, topPos + 44, 50, 14, Component.literal("Z"));
        boxX.setMaxLength(8);
        boxZ.setMaxLength(8);
        addRenderableWidget(boxX);
        addRenderableWidget(boxZ);

        confirmCoordsBtn = addRenderableWidget(Button.builder(Component.literal("Confirm"), b -> submitCoords())
            .bounds(leftPos + 238, topPos + 43, 56, 16).build());

        boxMinAgl = new EditBox(font, leftPos + RX + 46, topPos + 78, 40, 14, Component.literal("Min AGL"));
        boxMaxAlt = new EditBox(font, leftPos + RX + 116, topPos + 78, 40, 14, Component.literal("Max Alt"));
        boxMinAgl.setMaxLength(4);
        boxMaxAlt.setMaxLength(4);
        addRenderableWidget(boxMinAgl);
        addRenderableWidget(boxMaxAlt);

        applyAltBtn = addRenderableWidget(Button.builder(Component.literal("Set"), b -> submitAltitudes())
            .bounds(leftPos + RX + 162, topPos + 77, 32, 16).build());

        initializedBoxes = false;
        updateWidgetVisibility();
    }

    private void updateWidgetVisibility() {
        boolean nav = (tab == 0);
        if (boxX != null) boxX.visible = nav;
        if (boxZ != null) boxZ.visible = nav;
        if (confirmCoordsBtn != null) confirmCoordsBtn.visible = nav;
        if (boxMinAgl != null) boxMinAgl.visible = nav;
        if (boxMaxAlt != null) boxMaxAlt.visible = nav;
        if (applyAltBtn != null) applyAltBtn.visible = nav;
    }

    private void submitCoords() {
        try {
            int dx = Integer.parseInt(boxX.getValue().trim());
            int dz = Integer.parseInt(boxZ.getValue().trim());
            ClientPacketDistributor.sendToServer(new AirshipPayloads.SetDestination(menu.shipId, dx, dz));
        } catch (NumberFormatException ignored) {}
    }

    private void submitAltitudes() {
        try {
            int minAgl = Mth.clamp(Integer.parseInt(boxMinAgl.getValue().trim()), 2, 200);
            int maxAlt = Mth.clamp(Integer.parseInt(boxMaxAlt.getValue().trim()), 32, 320);
            ClientPacketDistributor.sendToServer(new AirshipPayloads.SetAltitudes(menu.shipId, minAgl, maxAlt));
        } catch (NumberFormatException ignored) {}
    }

    private void sendMenuBtn(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private void sendManual(boolean fwd, boolean back, boolean left, boolean right, boolean up, boolean down) {
        ClientPacketDistributor.sendToServer(new AirshipPayloads.ManualButton(menu.shipId, fwd, back, left, right, up, down));
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (!initializedBoxes && menu.minAgl() > 0) {
            initializedBoxes = true;
            boxX.setValue(String.valueOf(menu.hasDestination() ? menu.destX() : menu.shipX()));
            boxZ.setValue(String.valueOf(menu.hasDestination() ? menu.destZ() : menu.shipZ()));
            boxMinAgl.setValue(String.valueOf(menu.minAgl()));
            boxMaxAlt.setValue(String.valueOf(menu.maxAlt()));
        }
        if (tab == 1 && heldManualBtn >= 0) {
            sendManual(heldManualBtn == 0, heldManualBtn == 1, heldManualBtn == 2,
                heldManualBtn == 3, heldManualBtn == 4, heldManualBtn == 5);
        }
    }

    @Override
    public void onClose() {
        if (heldManualBtn >= 0) {
            heldManualBtn = -1;
            sendManual(false, false, false, false, false, false);
        }
        super.onClose();
    }

    private boolean typing() {
        return (boxX != null && boxX.isFocused()) || (boxZ != null && boxZ.isFocused())
            || (boxMinAgl != null && boxMinAgl.isFocused()) || (boxMaxAlt != null && boxMaxAlt.isFocused());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (boxX != null && boxX.isFocused() && boxX.keyPressed(event)) return true;
        if (boxZ != null && boxZ.isFocused() && boxZ.keyPressed(event)) return true;
        if (boxMinAgl != null && boxMinAgl.isFocused() && boxMinAgl.keyPressed(event)) return true;
        if (boxMaxAlt != null && boxMaxAlt.isFocused() && boxMaxAlt.keyPressed(event)) return true;
        if (typing() && event.key() != 256) return true;
        return super.keyPressed(event);
    }

    private static boolean hit(double mx, double my, int bx, int by, int bw, int bh) {
        return mx >= bx && mx < bx + bw && my >= by && my < by + bh;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent rawEvent, boolean doubleClick) {
        MouseButtonEvent event = toUi(rawEvent);
        double mx = event.x(), my = event.y();

        if (my >= topPos + 6 && my < topPos + 20) {
            if (mx >= leftPos + RX && mx < leftPos + RX + 106) { setTab(0); return true; }
            if (mx >= leftPos + RX + 110 && mx < leftPos + RX + RW) { setTab(1); return true; }
        }
        if (my >= topPos + 22 && my < topPos + 36) {
            int[][] rects = tab2Rects();
            for (int i = 0; i < rects.length; i++) {
                if (mx >= leftPos + rects[i][0] && mx < leftPos + rects[i][1]) { setTab(TAB2_IDS[i]); return true; }
            }
        }

        if (tab == TAB_JUKEBOX && jukeboxClick(mx, my)) return true;
        if (tab == 0) {
            int mapL = leftPos + MAP_X, mapT = topPos + MAP_Y;
            if (mx >= mapL && mx < mapL + MAP_SIZE && my >= mapT && my < mapT + MAP_SIZE) {
                AirshipPayloads.NavMapData map = AirshipInputClient.getNavMap(menu.shipId);
                int cx = map != null ? map.centerX() : menu.shipX();
                int cz = map != null ? map.centerZ() : menu.shipZ();
                int halfSpan = map != null ? (map.size() * map.step()) / 2 : 1280;
                double fx = (mx - mapL) / (double) MAP_SIZE;
                double fz = (my - mapT) / (double) MAP_SIZE;
                int wx = cx + (int) Math.round((fx - 0.5) * 2.0 * halfSpan);
                int wz = cz + (int) Math.round((fz - 0.5) * 2.0 * halfSpan);
                boxX.setValue(String.valueOf(wx));
                boxZ.setValue(String.valueOf(wz));
                ClientPacketDistributor.sendToServer(new AirshipPayloads.SetDestination(menu.shipId, wx, wz));
                return true;
            }
            for (int[] b : NAV_BTNS) {
                if (hit(mx, my, leftPos + b[1], topPos + b[2], b[3], b[4])) {
                    sendMenuBtn(b[0]);
                    return true;
                }
            }
        } else if (tab == 1) {
            for (int i = 0; i < MANUAL_RECTS.length; i++) {
                int[] r = MANUAL_RECTS[i];
                if (hit(mx, my, leftPos + r[0], topPos + r[1], r[2], r[3])) {
                    heldManualBtn = i;
                    sendManual(i == 0, i == 1, i == 2, i == 3, i == 4, i == 5);
                    return true;
                }
            }
        } else if (tab == 5) {
            for (int[] b : TARGET_BTNS) {
                if (hit(mx, my, leftPos + b[1], topPos + b[2], b[3], b[4])) {
                    sendMenuBtn(b[0]);
                    return true;
                }
            }
        } else if (tab == 7) {
            if (hit(mx, my, leftPos + MISC_X, topPos + MISC_Y, MISC_W, MISC_H)) {
                sendMenuBtn(AirshipNavMenu.BTN_REMOVE_AIRSHIP);
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (jukeDragVolume) { jukeDragVolume = false; }
        if (heldManualBtn >= 0) {
            heldManualBtn = -1;
            sendManual(false, false, false, false, false, false);
        }
        return super.mouseReleased(toUi(event));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (jukeDragVolume && tab == TAB_JUKEBOX) { MouseButtonEvent ue = toUi(event); setVolumeFromMouse(ue.x()); return true; }
        float s = uiScale();
        return super.mouseDragged(toUi(event), dx / s, dy / s);
    }

    // ------------------------------------------------------------------ rendering (scaled to fit)

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        pushScale(g);
        super.extractBackground(g, (int) toUiX(mouseX), (int) toUiY(mouseY), a);
        drawBackgroundPanel(g);
        g.pose().popMatrix();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int ux = (int) toUiX(mouseX), uy = (int) toUiY(mouseY);
        pushScale(g);
        this.extractContents(g, ux, uy, a);
        g.pose().popMatrix();
        this.extractCarriedItem(g, mouseX, mouseY);
        this.extractTooltip(g, mouseX, mouseY);
    }

    private static String fmtTurn(double v) {
        return String.format(java.util.Locale.ROOT, "Turn: %.1f deg/100ms", v);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
        g.text(font, title, 10, 8, 0xFF7BE8FF, false);
        if (tab == TAB_JUKEBOX) drawJukebox(g);
        if (tab == 0) {
            String lodeLabel = switch (menu.lodestoneStatus()) {
                case 1 -> "Lodestone OK";
                case 2 -> "Other Dim!";
                case 3 -> "Unlinked!";
                default -> "Lodestone";
            };
            g.text(font, Component.literal(lodeLabel), 32, 48, menu.lodestoneStatus() == 1 ? 0xFF55FFAA : 0xFF9AC4DC, false);
            g.text(font, Component.literal("X:"), 104, 47, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Z:"), 170, 47, 0xFF9AC4DC, false);

            g.text(font, Component.literal("Min:"), RX + 24, 81, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Max:"), RX + 92, 81, 0xFF9AC4DC, false);

            centered(g, String.format(java.util.Locale.ROOT, "AP Speed: %.1f b/s", menu.autopilotSpeed()), RX, RW, 101);
            centered(g, String.format(java.util.Locale.ROOT, "Accel: %.1f s", menu.accelSeconds()), RX, RW, 119);
            centered(g, String.format(java.util.Locale.ROOT, "Ascent/Descent: %.1f b/s", menu.verticalRate()), RX, RW, 157);
            centered(g, fmtTurn(menu.turnDegPer100ms()), RX, RW, 175);

            String destStr = menu.hasDestination() ? "Dest: " + menu.destX() + ", " + menu.destZ() : "Click map or enter X/Z";
            g.text(font, Component.literal(destStr), 12, 274, 0xFFFFD866, false);
            g.text(font, Component.literal("Map range: 1280 blocks"), 12, 285, 0xFF9AC4DC, false);
            int fl = menu.forcedLandingState();
            if (fl != 0) {
                g.text(font, Component.literal(fl == 1 ? "0% health: forced landing" : "0% health: grounded, repair to fly"), RX, 190, 0xFFFF5555, false);
            }
        } else if (tab == 1) {
            g.text(font, Component.literal("Press & hold buttons to move airship smoothly (no keybinds)"), 14, 46, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Ship Pos: " + menu.shipX() + ", " + menu.shipZ()
                + (menu.rampDeployed() ? " | Ramp: OPEN" : " | Ramp: CLOSED")), 14, 262, 0xFFFFD866, false);
            g.text(font, Component.literal("Release button to smoothly hover in place"), 14, 276, 0xFF7BE8FF, false);
        } else if (tab == 2) {
            int tx = 196;
            float hp = menu.health(), mhp = menu.maxHealth();
            g.text(font, Component.literal(String.format(java.util.Locale.ROOT, "Airship Health: %.0f / %.0f (%.0f%%)", hp, mhp, 100f * hp / mhp)), tx, 48, 0xFFFFD866, false);
            g.text(font, Component.literal("Auto-repair: materials are converted"), tx, 76, 0xFF55FFAA, false);
            g.text(font, Component.literal("into health automatically"), tx, 87, 0xFF55FFAA, false);
            g.text(font, Component.literal("Repair: 320 logs / 1280 planks /"), tx, 106, 0xFF9AC4DC, false);
            g.text(font, Component.literal("40 iron ingots = +10% health"), tx, 117, 0xFF9AC4DC, false);
            g.text(font, Component.literal(String.format(java.util.Locale.ROOT, "Progress to next 10%%: %.0f%%", Math.min(99.9, menu.repairCredit() * 100.0))), tx, 134, 0xFF7BE8FF, false);
            g.text(font, Component.literal("Materials can be mixed."), tx, 150, 0xFF9AC4DC, false);
            int fl = menu.forcedLandingState();
            if (fl != 0) {
                g.text(font, Component.literal(fl == 1 ? "Crippled: forced landing" : "Crippled: grounded"), tx, 166, 0xFFFF5555, false);
                g.text(font, Component.literal("Repair above 0% to fly again"), tx, 177, 0xFFFF5555, false);
            }
        } else if (tab == 3) {
            g.text(font, Component.literal("Ship Inventory"), 196, 48, 0xFFFFD866, false);
            g.text(font, Component.literal("54 slots of general storage"), 196, 60, 0xFF9AC4DC, false);
        } else if (tab == 4) {
            g.text(font, Component.literal("Ammunition Storage"), 196, 48, 0xFFFFD866, false);
            g.text(font, Component.literal("Blaze Powder + Iron Blocks"), 196, 60, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Mounted turrets use their own"), 196, 80, 0xFF9AC4DC, false);
            g.text(font, Component.literal("ammo first, then this storage"), 196, 91, 0xFF9AC4DC, false);
        } else if (tab == 6) {
            int tx = 196;
            long energy = menu.fuelEnergy();
            long cap = AirshipEntity.getFuelEnergyCapacity();
            double frac = Math.min(1.0, energy / (double) cap);
            g.text(font, Component.literal("Fuel Storage"), tx, 48, 0xFFFFD866, false);
            g.text(font, Component.literal(String.format(java.util.Locale.ROOT, "Energy: %.1f coal", energy / 1600.0)), tx, 62, 0xFFFFD866, false);
            g.text(font, Component.literal((int) Math.round(frac * 100) + "% of capacity"), tx, 74, 0xFF9AC4DC, false);
            int burn = menu.fuelBurnLeft();
            g.text(font, Component.literal(burn > 0 ? String.format(java.util.Locale.ROOT, "Burning: %.1f s left", burn / 20.0) : "Burning: idle"), tx, 92, burn > 0 ? 0xFFFF9A3C : 0xFF9AC4DC, false);
            g.text(font, Component.literal("Uses 1 coal per 10 s"), tx, 106, 0xFF9AC4DC, false);
            g.text(font, Component.literal("while the ship moves"), tx, 117, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Furnace fuels only;"), tx, 132, 0xFF9AC4DC, false);
            g.text(font, Component.literal("empty buckets allowed"), tx, 143, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Same fuel as the H menu Fuel tab"), tx, 160, 0xFF7BE8FF, false);
        } else if (tab == 7) {
            centered(g, "Misc", 0, W, 60);
            centered(g, "Remove Airship drops the airship item, everything in its fuel,", 0, W, 150);
            centered(g, "repair, inventory, ammunition, lodestone and cabin chest storage,", 0, W, 161);
            centered(g, "and all mounted turrets and cannons with their ammo, as items.", 0, W, 172);
            centered(g, menu.removeArmed() ? "Click again within 5 seconds to confirm removal." : "Requires a second click within 5 seconds to confirm.", 0, W, 190);
        } else if (tab == 5) {
            g.text(font, Component.literal("Mounted turrets: " + menu.mountedCount() + "  (Portable " + menu.mountedPortable()
                + ", High Voltage " + menu.mountedHv() + ", AI Cannon " + menu.mountedCannon() + ")"), 60, 184, 0xFFFFD866, false);
            g.text(font, Component.literal("Autopilot: " + (menu.autopilot() ? "ON" : "OFF") + "   Same settings as the H menu Autopilot tab"), 60, 198, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Only Zuckerborg-affiliated overrides the other target switches."), 60, 212, 0xFF9AC4DC, false);
            g.text(font, Component.literal("Target radius: 50 blocks around the ship (server config)."), 60, 224, 0xFF9AC4DC, false);
        }
    }

    private void centered(GuiGraphicsExtractor g, String text, int x, int w, int y) {
        int tw = font.width(text);
        g.text(font, Component.literal(text), x + (w - tw) / 2, y, 0xFFE6F4FF, false);
    }

    @Override
    public void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractContents(g, mouseX, mouseY, a);
    }

    private void drawBackgroundPanel(GuiGraphicsExtractor g) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + W, y + H, 0xFF091424);
        g.fill(x + 2, y + 2, x + W - 2, y + H - 2, 0xFF101E30);

        g.fill(x + RX, y + 6, x + RX + 106, y + 20, tab == 0 ? 0xFF28A8FF : 0xFF203850);
        String n0 = "Navigation Map";
        g.text(font, Component.literal(n0), x + RX + (106 - font.width(n0)) / 2, y + 9, tab == 0 ? 0xFF001018 : 0xFFB8D8EA, false);
        g.fill(x + RX + 110, y + 6, x + RX + RW, y + 20, tab == 1 ? 0xFF28A8FF : 0xFF203850);
        String n1 = "Manual Control";
        g.text(font, Component.literal(n1), x + RX + 110 + (106 - font.width(n1)) / 2, y + 9, tab == 1 ? 0xFF001018 : 0xFFB8D8EA, false);
        int[][] rects = tab2Rects();
        for (int i = 0; i < rects.length; i++) {
            int x0 = x + rects[i][0], x1 = x + rects[i][1];
            boolean on = tab == TAB2_IDS[i];
            g.fill(x0, y + 22, x1, y + 36, on ? 0xFF28A8FF : 0xFF203850);
            int tw = font.width(TAB_ROW2[i]);
            g.text(font, Component.literal(TAB_ROW2[i]), x0 + (x1 - x0 - tw) / 2, y + 25, on ? 0xFF001018 : 0xFFB8D8EA, false);
        }

        int px = AirshipNavMenu.PINV_X, py = AirshipNavMenu.PINV_Y;
        if (tab == 0) {
            slot(g, x + 12, y + 44);
            renderMap(g, x + MAP_X, y + MAP_Y, 0, 0);

            drawBtn(g, x + RX, y + 56, RW, 16, "Autopilot: " + (menu.autopilot() ? "ON" : "OFF"), menu.autopilot() ? 0xFF1D6B48 : 0xFF2C4660);
            drawBtn(g, x + RX, y + 98, 18, 14, "-", 0xFF2C4660);
            drawBtn(g, x + RX + RW - 18, y + 98, 18, 14, "+", 0xFF2C4660);
            drawBtn(g, x + RX, y + 116, 18, 14, "-", 0xFF2C4660);
            drawBtn(g, x + RX + RW - 18, y + 116, 18, 14, "+", 0xFF2C4660);
            String modeStr = menu.landingMode() == 0 ? "Land: Beneath" : "Land: Flat (80b)";
            drawBtn(g, x + RX, y + 134, 105, 16, modeStr, 0xFF2C4660);
            drawBtn(g, x + RX + 111, y + 134, 105, 16, menu.landingActive() ? "Landing..." : "Land Airship", menu.landingActive() ? 0xFF885518 : 0xFF20587A);
            drawBtn(g, x + RX, y + 154, 18, 14, "-", 0xFF2C4660);
            drawBtn(g, x + RX + RW - 18, y + 154, 18, 14, "+", 0xFF2C4660);
            drawBtn(g, x + RX, y + 172, 18, 14, "-", 0xFF2C4660);
            drawBtn(g, x + RX + RW - 18, y + 172, 18, 14, "+", 0xFF2C4660);

            playerInvSlots(g, x, y, px, py);
        } else if (tab == 1) {
            for (int i = 0; i < MANUAL_RECTS.length; i++) {
                int[] r = MANUAL_RECTS[i];
                boolean active = (heldManualBtn == i);
                int bg = active ? 0xFF28A8FF : 0xFF223C56;
                int bx = x + r[0], by = y + r[1];
                g.fill(bx, by, bx + r[2], by + r[3], 0xFF3E6A8E);
                g.fill(bx + 1, by + 1, bx + r[2] - 1, by + r[3] - 1, bg);
                int tw = font.width(MANUAL_LABELS[i]);
                g.text(font, Component.literal(MANUAL_LABELS[i]), bx + (r[2] - tw) / 2, by + (r[3] - 8) / 2, active ? 0xFF001018 : 0xFFE6F4FF, false);
            }
        } else if ((tab >= 2 && tab <= 4) || tab == 6) {
            for (int r = 0; r < 6; r++) for (int c = 0; c < 9; c++) {
                slot(g, x + AirshipNavMenu.GRID_X + c * 18, y + AirshipNavMenu.GRID_Y + r * 18);
            }
            playerInvSlots(g, x, y, px, py);
        } else if (tab == 7) {
            boolean armed = menu.removeArmed();
            drawBtn(g, x + MISC_X, y + MISC_Y, MISC_W, MISC_H, armed ? "Confirm: Remove Airship" : "Remove Airship", armed ? 0xFF9A2A1A : 0xFF6A2A2A);
        } else if (tab == 5) {
            drawBtn(g, x + 60, y + 46, 320, 18, "Autopilot Targeting: " + (menu.targeting() ? "ON" : "OFF"), menu.targeting() ? 0xFF1D6B48 : 0xFF2C4660);
            drawBtn(g, x + 60, y + 68, 320, 18, "Target Hostile Mobs: " + (menu.targetHostile() ? "ON" : "OFF"), menu.targetHostile() ? 0xFF1D6B48 : 0xFF2C4660);
            drawBtn(g, x + 60, y + 90, 320, 18, "Target Zuckerborg Entities: " + (menu.targetZborg() ? "ON" : "OFF"), menu.targetZborg() ? 0xFF1D6B48 : 0xFF2C4660);
            drawBtn(g, x + 60, y + 112, 320, 18, "Target Players: " + (menu.targetPlayers() ? "ON" : "OFF"), menu.targetPlayers() ? 0xFF1D6B48 : 0xFF2C4660);
            drawBtn(g, x + 60, y + 134, 320, 18, "Target Other Airships: " + (menu.targetAirships() ? "ON" : "OFF"), menu.targetAirships() ? 0xFF1D6B48 : 0xFF2C4660);
            drawBtn(g, x + 60, y + 156, 320, 18, "Only Zuckerborg-Affiliated Entities: " + (menu.onlyZborg() ? "ON" : "OFF"), menu.onlyZborg() ? 0xFF1D6B48 : 0xFF2C4660);
        }
    }

    private void playerInvSlots(GuiGraphicsExtractor g, int x, int y, int px, int py) {
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) slot(g, x + px + c * 18, y + py + r * 18);
        for (int c = 0; c < 9; c++) slot(g, x + px + c * 18, y + py + 58);
        if (tab == 6) {
            double ef = Math.min(1.0, menu.fuelEnergy() / (double) AirshipEntity.getFuelEnergyCapacity());
            g.fill(x + px + 166, y + py, x + px + 174, y + py + 74, 0xFF203850);
            int eh = (int) Math.round(72 * ef);
            g.fill(x + px + 167, y + py + 73 - eh, x + px + 173, y + py + 73, 0xFF40E0FF);
        }
        if (tab == 2) {
            float frac = Math.max(0f, Math.min(1f, menu.health() / menu.maxHealth()));
            g.fill(x + 196, y + 60, x + 426, y + 72, 0xFF203850);
            int col = frac > 0.5f ? 0xFF3CCB6E : (frac > 0.25f ? 0xFFE0B030 : 0xFFE04040);
            g.fill(x + 197, y + 61, x + 197 + (int) (228 * frac), y + 71, col);
        }
    }

    private void renderMap(GuiGraphicsExtractor g, int mx0, int my0, int mouseX, int mouseY) {
        g.fill(mx0 - 1, my0 - 1, mx0 + MAP_SIZE + 1, my0 + MAP_SIZE + 1, 0xFF386080);
        g.fill(mx0, my0, mx0 + MAP_SIZE, my0 + MAP_SIZE, 0xFF142838);

        AirshipPayloads.NavMapData map = AirshipInputClient.getNavMap(menu.shipId);
        int cx = map != null ? map.centerX() : menu.shipX();
        int cz = map != null ? map.centerZ() : menu.shipZ();
        int halfSpan = map != null ? (map.size() * map.step()) / 2 : 1280;

        if (map != null && map.size() > 0 && map.colors().length >= map.size() * map.size()) {
            int sz = map.size();
            for (int gz = 0; gz < sz; gz++) {
                int py0 = my0 + (gz * MAP_SIZE) / sz;
                int py1 = my0 + ((gz + 1) * MAP_SIZE) / sz;
                for (int gx = 0; gx < sz; gx++) {
                    int px0 = mx0 + (gx * MAP_SIZE) / sz;
                    int px1 = mx0 + ((gx + 1) * MAP_SIZE) / sz;
                    g.fill(px0, py0, px1, py1, map.colors()[gz * sz + gx]);
                }
            }
        }

        g.text(font, Component.literal("N"), mx0 + MAP_SIZE / 2 - 2, my0 + 2, 0xFFFFFFFF, false);
        g.text(font, Component.literal("S"), mx0 + MAP_SIZE / 2 - 2, my0 + MAP_SIZE - 10, 0xFFCCCCCC, false);
        g.text(font, Component.literal("W"), mx0 + 3, my0 + MAP_SIZE / 2 - 4, 0xFFCCCCCC, false);
        g.text(font, Component.literal("E"), mx0 + MAP_SIZE - 8, my0 + MAP_SIZE / 2 - 4, 0xFFCCCCCC, false);

        int scx = mx0 + MAP_SIZE / 2;
        int scy = my0 + MAP_SIZE / 2;
        g.fill(scx - 3, scy - 3, scx + 4, scy + 4, 0xFF00E5FF);
        g.fill(scx - 1, scy - 1, scx + 2, scy + 2, 0xFFFFFFFF);

        if (menu.hasDestination() && halfSpan > 0) {
            int dx = menu.destX() - cx;
            int dz = menu.destZ() - cz;
            int px = mx0 + Mth.clamp((int) Math.round((0.5 + dx / (2.0 * halfSpan)) * MAP_SIZE), 2, MAP_SIZE - 3);
            int py = my0 + Mth.clamp((int) Math.round((0.5 + dz / (2.0 * halfSpan)) * MAP_SIZE), 2, MAP_SIZE - 3);
            g.fill(px - 4, py, px + 5, py + 1, 0xFFFF3333);
            g.fill(px, py - 4, px + 1, py + 5, 0xFFFF3333);
            g.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFFF55);
        }
    }

    private void drawBtn(GuiGraphicsExtractor g, int bx, int by, int bw, int bh, String text, int fill) {
        g.fill(bx, by, bx + bw, by + bh, 0xFF3E6A8E);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, fill);
        int tw = font.width(text);
        g.text(font, Component.literal(text), bx + (bw - tw) / 2, by + (bh - 8) / 2, 0xFFE6F4FF, false);
    }

    private static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF203850);
        g.fill(x, y, x + 16, y + 16, 0xFF3E5266);
    }

    public static final int TAB_JUKEBOX = 8;
    private int jukeScroll = 0;
    private boolean jukeDragVolume = false;
    private int jukeLocalVolume = -1;

    private com.noctra.zuckerwars.entity.airship.AirshipEntity jukeShip() {
        if (minecraft == null || minecraft.level == null) return null;
        net.minecraft.world.entity.Entity e = minecraft.level.getEntity(menu.shipId);
        return e instanceof com.noctra.zuckerwars.entity.airship.AirshipEntity a ? a : null;
    }

    private java.util.List<java.util.Map.Entry<String, String>> jukeSongs() {
        java.util.List<java.util.Map.Entry<String, String>> out = new java.util.ArrayList<>();
        if (minecraft == null || minecraft.level == null) return out;
        var reg = minecraft.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.JUKEBOX_SONG);
        for (var entry : reg.entrySet()) {
            out.add(java.util.Map.entry(entry.getKey().identifier().toString(), entry.getValue().description().getString()));
        }
        out.sort(java.util.Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private void jukeSend(int action, String song, int volume) {
        ClientPacketDistributor.sendToServer(new com.noctra.zuckerwars.network.AirshipJukeboxPayload(menu.shipId, action, song == null ? "" : song, volume));
    }

    private boolean jukeboxClick(double mx, double my) {
        var songs = jukeSongs();
        int x = leftPos, y = topPos;
        for (int i = 0; i < 10; i++) {
            int idx = jukeScroll + i;
            if (idx >= songs.size()) break;
            int ry = y + 62 + i * 18;
            if (mx >= x + 14 && mx < x + 300 && my >= ry && my < ry + 16) {
                jukeSend(0, songs.get(idx).getKey(), 0);
                return true;
            }
        }
        if (hit(mx, my, x + 316, y + 62, 50, 18)) { jukeScroll = Math.max(0, jukeScroll - 1); return true; }
        if (hit(mx, my, x + 372, y + 62, 54, 18)) { jukeScroll = Math.min(Math.max(0, songs.size() - 10), jukeScroll + 1); return true; }
        if (hit(mx, my, x + 316, y + 150, 110, 20)) { jukeSend(1, "", 0); return true; }
        if (hit(mx, my, x + 316, y + 176, 110, 20)) { jukeSend(2, "", 0); return true; }
        if (hit(mx, my, x + 316, y + 222, 110, 14)) { jukeDragVolume = true; setVolumeFromMouse(mx); return true; }
        return false;
    }

    private void setVolumeFromMouse(double mx) {
        int v = (int) Math.round(Mth.clamp((mx - (leftPos + 316)) / 110.0, 0, 1) * 100);
        jukeLocalVolume = v;
        jukeSend(3, "", v);
    }

    private void drawJukebox(GuiGraphicsExtractor g) {
        var ship = jukeShip();
        var songs = jukeSongs();
        String sel = ship == null ? "" : ship.getJukeboxSong();
        g.text(font, Component.literal("Jukebox Music  -  plays around the airship within 30 blocks"), 14, 44, 0xFF7BE8FF, false);
        for (int i = 0; i < 10; i++) {
            int idx = jukeScroll + i;
            if (idx >= songs.size()) break;
            int ry = 62 + i * 18;
            boolean on = songs.get(idx).getKey().equals(sel);
            g.fill(14, ry, 300, ry + 16, on ? 0xFF28A8FF : 0xFF203850);
            String label = songs.get(idx).getValue();
            if (font.width(label) > 276) label = font.plainSubstrByWidth(label, 270) + "...";
            g.text(font, Component.literal(label), 20, ry + 4, on ? 0xFF001018 : 0xFFB8D8EA, false);
        }
        drawBtn(g, 316, 62, 50, 18, "Up", 0xFF203850);
        drawBtn(g, 372, 62, 54, 18, "Down", 0xFF203850);
        String now = "None";
        for (var e : songs) if (e.getKey().equals(sel)) now = e.getValue();
        if (font.width(now) > 110) now = font.plainSubstrByWidth(now, 104) + "...";
        g.text(font, Component.literal("Selected:"), 316, 92, 0xFF9AC4DC, false);
        g.text(font, Component.literal(now), 316, 104, 0xFFE6F4FF, false);
        boolean playing = ship != null && ship.isJukeboxPlaying();
        g.text(font, Component.literal(playing ? "Status: Playing" : "Status: Stopped"), 316, 122, playing ? 0xFF66FF99 : 0xFFB8D8EA, false);
        drawBtn(g, 316, 150, 110, 20, "Play", 0xFF1E5A3A);
        drawBtn(g, 316, 176, 110, 20, "Stop", 0xFF5A1E2A);
        int vol = jukeDragVolume && jukeLocalVolume >= 0 ? jukeLocalVolume : (ship == null ? 100 : ship.getJukeboxVolume());
        g.text(font, Component.literal("Volume: " + vol + "%"), 316, 208, 0xFF9AC4DC, false);
        g.fill(316, 226, 426, 232, 0xFF203850);
        int kx = 316 + (int) Math.round(vol / 100.0 * 110);
        g.fill(316, 226, kx, 232, 0xFF28A8FF);
        g.fill(kx - 2, 222, kx + 3, 236, 0xFFE6F4FF);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (tab == TAB_JUKEBOX) {
            int max = Math.max(0, jukeSongs().size() - 10);
            jukeScroll = Mth.clamp(jukeScroll - (int) Math.signum(sy), 0, max);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

}
