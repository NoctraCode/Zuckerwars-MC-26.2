package com.noctra.zuckerwars.client.monster;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.noctra.zuckerwars.config.ZuckerwarsClientConfig;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * update6 M0N5T3R screen effects for the drinker (GUI layer below the HUD; client toggles m0n5t3r_monochrome / m0n5t3r_screen_effects).
 * Timeline over the 30 s effect: intro (5 s: green flash and RGB tear, glitch bars, a glitching "M0N5T3R" title, the world drains to
 * monochrome with flicker, speed lines spin up, white flash at the end), main (monochrome world with living things and other entities
 * kept in colour, glitch at the screen edges, speed lines that grow with the running speed), exit (2 s: colour returns smoothly,
 * glitch fades, a small cyan flash).
 */
public final class MonsterScreenFx {
    static final int MAX_PATCHES = 40;

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !MonsterClient.any()) return;
        float pt = dt.getGameTimeDeltaPartialTick(false);
        float[] tl = MonsterClient.timeline(mc.player.getId(), pt);
        if (tl == null) return;
        float t = tl[0], intro = tl[2], exit = tl[3];
        boolean skipIntro = MonsterClient.noIntro(mc.player.getId());
        int w = g.guiWidth(), h = g.guiHeight();
        long frame = net.minecraft.util.Util.getMillis() / 50;

        // monochrome amount: drains in over the intro with flicker, back out in the exit
        float in = Mth.clamp((t - intro * 0.16f) / (intro * 0.64f), 0f, 1f);
        if (skipIntro) in = 1f;
        float amount = Math.min(MonsterClient.smooth(in), MonsterClient.smooth(exit));
        if (!skipIntro && t < intro && in > 0 && in < 1 && MonsterClient.hash(frame * 3) < 0.18) amount = MonsterClient.hash(frame * 5) < 0.5 ? 0f : 1f;
        if (ZuckerwarsClientConfig.monsterMonochrome() && MonoPip.usable() && amount > 0.01f) {
            g.submitPictureInPictureRenderState(new MonoPip.State(0, 0, w, h, amount, patches(mc, pt)));
            g.nextStratum();
        }
        if (!ZuckerwarsClientConfig.monsterScreenFx()) return;

        Vec3 v = mc.player.position().subtract(mc.player.xo, mc.player.yo, mc.player.zo);
        float speed = (float) Math.hypot(v.x, v.z) * 20f; // blocks per second
        float run = Mth.clamp((speed - 5f) / 30f, 0f, 1f);
        float on = Math.min(skipIntro ? 1f : Mth.clamp((t - intro * 0.4f) / (intro * 0.6f), 0f, 1f), MonsterClient.smooth(exit));

        speedLines(g, w, h, frame, pt, on * (0.25f + 0.75f * run), t);
        edgeGlitch(g, w, h, frame, on * (0.5f + 0.5f * run) + (!skipIntro && t < intro ? 0.6f * (1 - t / intro) : 0f));
        if (!skipIntro && t < intro) intro(g, mc, w, h, frame, t / intro);
        if (exit < 1f && exit > 0f) {
            float k = 1f - exit;
            if (k > 0.85f) g.fill(0, 0, w, h, ((int) (110 * (1 - (k - 0.85f) / 0.15f)) << 24) | 0x7FF0FF);
        }
    }

    /** Speed lines: thin streaks converging on the centre, spun in from the screen edge; red / cyan / white. */
    static void speedLines(GuiGraphicsExtractor g, int w, int h, long frame, float pt, float k, float t) {
        if (k <= 0.02f) return;
        float cx = w / 2f, cy = h / 2f, R = (float) Math.hypot(cx, cy);
        int n = 28 + (int) (60 * k);
        for (int i = 0; i < n; i++) {
            double a = MonsterClient.hash(i * 7919L + (frame / 2) * 13) * Math.PI * 2;
            double len = (0.18 + 0.32 * MonsterClient.hash(i * 31L + frame)) * R * (0.6 + 0.6 * k);
            float r0 = (float) (R * (0.62 - 0.22 * k) + MonsterClient.hash(i * 17L + frame / 2) * R * 0.25);
            int alpha = (int) (k * (120 + 110 * MonsterClient.hash(i * 3L + frame)));
            int col = i % 5 == 0 ? 0xFF4646 : i % 5 == 1 ? 0x50E6FF : 0xF0FAFF;
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate((float) a);
            g.fill((int) r0, 0, (int) (r0 + len), i % 4 == 0 ? 2 : 1, (Math.min(255, alpha) << 24) | col);
            g.pose().popMatrix();
        }
    }

    /** Glitch at the screen edges: torn RGB bars and blocks hugging the borders. */
    static void edgeGlitch(GuiGraphicsExtractor g, int w, int h, long frame, float k) {
        if (k <= 0.02f) return;
        k = Math.min(1f, k);
        int edge = 6 + (int) (10 * k);
        g.fill(0, 0, edge / 2, h, ((int) (70 * k) << 24) | 0xFF2828);
        g.fill(w - edge / 2, 0, w, h, ((int) (70 * k) << 24) | 0x28DCFF);
        int bars = 4 + (int) (10 * k);
        for (int i = 0; i < bars; i++) {
            double r = MonsterClient.hash(frame * 977L + i * 131L);
            if (r > 0.35 + 0.5 * k) continue;
            int y = (int) (MonsterClient.hash(frame * 31L + i) * h), bh = 2 + (int) (MonsterClient.hash(frame * 7L + i) * 10 * k);
            int bw = (int) (edge * 1.5 + MonsterClient.hash(frame * 11L + i) * 60 * k);
            int col = (i & 1) == 0 ? 0xFF3030 : 0x30E0FF;
            int a = (int) (90 + 120 * k);
            if (i % 2 == 0) g.fill(0, y, bw, y + bh, (Math.min(255, a) << 24) | col);
            else g.fill(w - bw, y, w, y + bh, (Math.min(255, a) << 24) | col);
            if (i % 3 == 0) {
                int x = (int) (MonsterClient.hash(frame * 3L + i) * w), by = MonsterClient.hash(frame + i) < 0.5 ? 0 : h - edge;
                g.fill(x, by, x + 10 + (int) (40 * k), by + edge / 2, ((int) (150 * k) << 24) | 0x46FF5A);
            }
        }
    }

    /** The 5 s intro: green flash, RGB tears, scanlines, glitching title, white flash into the rush. */
    static void intro(GuiGraphicsExtractor g, Minecraft mc, int w, int h, long frame, float p) {
        // 0..0.12: green flash
        if (p < 0.14f) g.fill(0, 0, w, h, ((int) (200 * (1 - p / 0.14f)) << 24) | 0x46FF5A);
        // tears + scanlines (strong early, fading)
        float tear = p < 0.7f ? 1f - p / 0.7f * 0.6f : 0.4f * (1 - (p - 0.7f) / 0.3f);
        for (int y = (int) (frame & 1); y < h; y += 3) g.fill(0, y, w, y + 1, ((int) (40 * tear) << 24));
        int n = (int) (6 + 10 * tear);
        for (int i = 0; i < n; i++) {
            if (MonsterClient.hash(frame * 53L + i) > 0.55) continue;
            int y = (int) (MonsterClient.hash(frame * 19L + i * 7) * h), bh = 1 + (int) (MonsterClient.hash(frame * 23L + i) * 14);
            int shift = (int) ((MonsterClient.hash(frame * 29L + i) - 0.5) * 60 * tear);
            g.fill(Math.max(0, shift), y, Math.min(w, w + shift), y + bh, ((int) (110 * tear) << 24) | ((i & 1) == 0 ? 0xFF2A2A : 0x2ADCFF));
        }
        // title 0.08 .. 0.8
        if (p > 0.08f && p < 0.8f) {
            float a = Math.min(1f, Math.min((p - 0.08f) / 0.1f, (0.8f - p) / 0.12f));
            String text = "M0N5T3R";
            boolean glitch = MonsterClient.hash(frame * 41L) < 0.3;
            if (glitch) {
                StringBuilder sb = new StringBuilder(text);
                int at = (int) (MonsterClient.hash(frame * 43L) * sb.length());
                sb.setCharAt(at, "\u2588\u2593#%/\\".charAt((int) (MonsterClient.hash(frame * 47L) * 6)));
                text = sb.toString();
            }
            float s = 4f + 0.6f * p;
            int tw = mc.font.width(text);
            int split = glitch ? 3 : 1;
            g.pose().pushMatrix();
            g.pose().translate(w / 2f, h / 2f - 14);
            g.pose().scale(s, s);
            int al = (int) (255 * a) << 24;
            g.text(mc.font, text, -tw / 2 - split, -4, al | 0xFF2A2A, false);
            g.text(mc.font, text, -tw / 2 + split, -4, al | 0x2ADCFF, false);
            g.text(mc.font, text, -tw / 2, -4, al | 0x8FE3FF, false);
            g.pose().popMatrix();
            String sub = "STAY CAFFEINATED";
            g.text(mc.font, sub, w / 2 - mc.font.width(sub) / 2, h / 2 + 22, ((int) (200 * a) << 24) | 0x46FF5A, false);
        }
        // white flash into the rush 0.9 .. 1.0
        if (p > 0.9f) g.fill(0, 0, w, h, ((int) (230 * (p - 0.9f) / 0.1f) << 24) | 0xFFFFFF);
    }

    /** Soft colour patches over visible entities (projected bounding boxes, line-of-sight checked). */
    static List<MonoPip.Patch> patches(Minecraft mc, float pt) {
        List<MonoPip.Patch> out = new ArrayList<>();
        try {
            CameraRenderState cam = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
            if (!cam.initialized) return out;
            Matrix4f m = new Matrix4f(cam.projectionMatrix).mul(cam.viewRotationMatrix);
            Vec3 cp = cam.pos;
            Entity viewer = mc.getCameraEntity();
            boolean firstPerson = mc.options.getCameraType().isFirstPerson();
            List<Entity> list = new ArrayList<>();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == viewer && firstPerson) continue;
                if (e.isInvisible() || e instanceof ExperienceOrb) continue;
                if (e.position().distanceToSqr(cp) > 96 * 96) continue;
                list.add(e);
            }
            list.sort((a, b) -> Double.compare(a.position().distanceToSqr(cp), b.position().distanceToSqr(cp)));
            for (Entity e : list) {
                if (out.size() >= MAX_PATCHES) break;
                Vec3 pos = e.getPosition(pt);
                AABB bb = e.getBoundingBox().move(pos.subtract(e.position())).inflate(e instanceof ItemEntity ? 0.25 : 0.2);
                float minX = 2, minY = 2, maxX = -2, maxY = -2;
                boolean behind = false;
                Vector4f v = new Vector4f();
                for (int i = 0; i < 8 && !behind; i++) {
                    double x = (i & 1) == 0 ? bb.minX : bb.maxX, y = (i & 2) == 0 ? bb.minY : bb.maxY, z = (i & 4) == 0 ? bb.minZ : bb.maxZ;
                    v.set((float) (x - cp.x), (float) (y - cp.y), (float) (z - cp.z), 1f);
                    m.transform(v);
                    if (v.w <= 0.05f) { behind = true; break; }
                    float nx = v.x / v.w, ny = v.y / v.w;
                    minX = Math.min(minX, nx); maxX = Math.max(maxX, nx); minY = Math.min(minY, ny); maxY = Math.max(maxY, ny);
                }
                if (behind || maxX < -1 || minX > 1 || maxY < -1 || minY > 1) continue;
                if (!visible(mc, cp, bb)) continue;
                // ndc -> texture uv (u right, v up)
                float u0 = (minX + 1) / 2, u1 = (maxX + 1) / 2, v0 = (minY + 1) / 2, v1 = (maxY + 1) / 2;
                float hu = (u1 - u0) / 2 * 1.25f + 0.004f, hv = (v1 - v0) / 2 * 1.18f + 0.004f;
                if (hu > 0.5f || hv > 0.5f) { hu = Math.min(hu, 0.5f); hv = Math.min(hv, 0.5f); }
                out.add(new MonoPip.Patch((u0 + u1) / 2, (v0 + v1) / 2, hu, hv));
            }
        } catch (Throwable ignored) {}
        return out;
    }

    static boolean visible(Minecraft mc, Vec3 cp, AABB bb) {
        Vec3[] pts = {bb.getCenter(), new Vec3(bb.getCenter().x, bb.maxY - 0.1, bb.getCenter().z)};
        Entity viewer = mc.getCameraEntity();
        for (Vec3 p : pts) {
            HitResult hr = mc.level.clip(new ClipContext(cp, p, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer == null ? net.minecraft.world.phys.shapes.CollisionContext.empty() : net.minecraft.world.phys.shapes.CollisionContext.of(viewer)));
            if (hr.getType() == HitResult.Type.MISS || hr.getLocation().distanceToSqr(p) < 0.3) return true;
        }
        return false;
    }

    private MonsterScreenFx() {}
}
