package com.noctra.zuckerwars.client.airship;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/**
 * update16/20: compact health bars for each cannon / turret mounted on the Zuckerborg Airship Galleon,
 * drawn directly under its red boss bar (3 rows of 4). Data is synced from the server on the ship entity
 * (DATA_WEAPON_BARS) and only shown while the player has attacked the ship, both are alive in the same
 * dimension, and the player is within weapon_bar_radius (default 200).
 */
public final class ZbGalleonWeaponBarsHud {
    public record Entry(String label, float hp, float max, boolean alive) {}

    public static List<Entry> parse(String data) {
        List<Entry> out = new ArrayList<>();
        if (data == null || data.isEmpty()) return out;
        for (String part : data.split(";")) {
            String[] f = part.split(":");
            if (f.length < 4) continue;
            try {
                out.add(new Entry(f[0], Float.parseFloat(f[1]), Float.parseFloat(f[2]), "1".equals(f[3])));
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    /** update20: exact eligibility predicate for rendering the 12 weapon bars (used by client HUD and GameTests). */
    public static boolean shouldRenderFor(@Nullable Player player, @Nullable ZuckerborgAirshipEntity ship) {
        if (player == null || ship == null) return false;
        if (!player.isAlive() || !ship.isAlive() || ship.isRemoved() || ship.isCrashing()) return false;
        if (!player.level().dimension().equals(ship.level().dimension())) return false;
        if (!ship.isAttackerSynced(player.getUUID())) return false;
        double r = ship.getWeaponBarRadius();
        return player.distanceToSqr(ship) <= r * r;
    }

    static ZuckerborgAirshipEntity findShip(Minecraft mc, UUID id) {
        if (mc.level == null) return null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ZuckerborgAirshipEntity z && z.getUUID().equals(id)) return z;
        }
        return null;
    }

    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ZuckerborgAirshipEntity ship = findShip(mc, e.getBossEvent().getId());
        if (!shouldRenderFor(mc.player, ship)) return;
        List<Entry> entries = parse(ship.getWeaponBarsData());
        if (entries.isEmpty()) return;

        GuiGraphicsExtractor g = e.getGuiGraphics();
        Font font = mc.font;
        int cols = 4;
        int rows = (entries.size() + cols - 1) / cols;
        int cellW = 45;
        int cellH = 11;
        int totalW = cols * cellW;
        int left = e.getX() + 91 - totalW / 2;
        int top = e.getY() + 7;
        g.fill(left - 2, top - 1, left + totalW + 1, top + rows * cellH + 1, 0x90000814);
        for (int i = 0; i < entries.size(); i++) {
            Entry en = entries.get(i);
            int cx = left + (i % cols) * cellW;
            int cy = top + (i / cols) * cellH;
            int labelColor = en.label().startsWith("HV") ? 0xFF7FF4FF : (en.label().startsWith("C") ? 0xFFFFC46B : 0xFFB8D8FF);
            g.text(font, en.label(), cx + 1, cy + 1, en.alive() ? labelColor : 0xFF606060, true);
            int labelW = 17;
            int bx = cx + labelW;
            int bw = cellW - labelW - 3;
            int by = cy + 2;
            int bh = 5;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF000000);
            g.fill(bx, by, bx + bw, by + bh, 0xFF2A0A0A);
            float frac = en.alive() && en.max() > 0 ? Math.max(0f, Math.min(1f, en.hp() / en.max())) : 0f;
            int fw = Math.round(bw * frac);
            int col = !en.alive() ? 0xFF303030 : (frac > 0.5f ? 0xFF3CE0FF : (frac > 0.25f ? 0xFFFFD040 : 0xFFFF4040));
            if (fw > 0) g.fill(bx, by, bx + fw, by + bh, col);
            if (!en.alive()) {
                g.fill(bx, by + bh / 2, bx + bw, by + bh / 2 + 1, 0xFF802020);
            }
        }
        e.setIncrement(e.getIncrement() + rows * cellH + 4);
    }

    private ZbGalleonWeaponBarsHud() {}
}
