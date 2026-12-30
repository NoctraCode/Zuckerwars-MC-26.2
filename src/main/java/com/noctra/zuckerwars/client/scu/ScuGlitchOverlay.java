package com.noctra.zuckerwars.client.scu;

import com.noctra.zuckerwars.network.ScuPortalPayloads;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * update5 glitch screen shown while a portal teleport is pending (ScuPortalPayloads.Glitch, default 3 s): tearing bars that jump
 * sideways, red / cyan chromatic-aberration bands, scanlines, black dropouts and a white flash at the end. Pure GUI fills (no custom
 * pipeline), drawn above every HUD layer; never draws when nothing is pending.
 */
public final class ScuGlitchOverlay {
    private static int total, left;
    public static int shown;

    public static void onGlitch(ScuPortalPayloads.Glitch p) {
        total = Math.max(1, p.ticks());
        left = total;
        shown++;
    }

    public static void tick() {
        if (left > 0 && !Minecraft.getInstance().isPaused()) left--;
    }

    public static void clear() { left = 0; }

    public static boolean active() { return left > 0; }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        if (left <= 0 || !com.noctra.zuckerwars.config.ZuckerwarsClientConfig.scuGlitchScreen()) return;
        Minecraft mc = Minecraft.getInstance();
        float pt = dt.getGameTimeDeltaPartialTick(false);
        float prog = Mth.clamp((total - left + pt) / total, 0f, 1f);
        float k = 0.25f + 0.75f * prog; // builds up
        int w = g.guiWidth(), h = g.guiHeight();
        long frame = (mc.level == null ? 0 : mc.level.getGameTime()) * 7 + (long) (pt * 3);
        // scanlines
        int scanA = (int) (40 * k);
        for (int y = (int) (frame & 1); y < h; y += 3) g.fill(0, y, w, y + 1, scanA << 24);
        // tearing bars + CA bands
        int bars = 4 + (int) (14 * k);
        for (int i = 0; i < bars; i++) {
            float r1 = ScuGeo.hash(frame * 31 + i * 7), r2 = ScuGeo.hash(frame * 17 + i * 13), r3 = ScuGeo.hash(frame * 11 + i * 3);
            int y = (int) (r1 * h), bh = 2 + (int) (r2 * 18 * k);
            int shift = (int) ((r3 - 0.5f) * 60 * k);
            int a = (int) (90 + 120 * k * r2);
            int col = switch (i % 4) { case 0 -> 0xFF2828; case 1 -> 0x28DCFF; case 2 -> 0xFFFFFF; default -> 0x000000; };
            g.fill(Math.max(0, shift), y, Math.min(w, w + shift), y + bh, (Math.min(255, a) << 24) | col);
            if ((i & 1) == 0) g.fill(0, y + bh, w, y + bh + 1, (int) (180 * k) << 24 | 0xFFFFFF);
        }
        // CA frame edges
        int edge = (int) (6 + 18 * k);
        g.fill(0, 0, edge, h, ((int) (110 * k) << 24) | 0xFF2828);
        g.fill(w - edge, 0, w, h, ((int) (110 * k) << 24) | 0x28DCFF);
        // dropout blocks
        if (ScuGeo.hash(frame * 5) < 0.3f * k) {
            int bx = (int) (ScuGeo.hash(frame * 9) * w), by = (int) (ScuGeo.hash(frame * 19) * h);
            g.fill(bx, by, Math.min(w, bx + 40 + (int) (80 * k)), Math.min(h, by + 10 + (int) (30 * k)), 0xE0000000);
        }
        // white flash in the last 15 %
        if (prog > 0.85f) g.fill(0, 0, w, h, ((int) (255 * Mth.clamp((prog - 0.85f) / 0.15f, 0f, 1f)) << 24) | 0xFFFFFF);
    }

    private ScuGlitchOverlay() {}
}
