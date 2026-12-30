package com.noctra.zuckerwars.client.scu;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.network.ScuPortalPayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update5 SCU portals on the client. Sky portals (kind 0) are synced dimension-wide every 2 s, so they render at any distance
 * (pulled inside 85 % of the render distance and scaled to keep their apparent size, like the SCU beam). Opening (opening_seconds):
 * a rising, pulsing white beam from the beacon with heavy red / cyan chromatic aberration, and the portal disc growing at the top.
 * Stable: an inverted-colour monochrome black hole (white core, black spiralling accretion ring, white photon ring) lying flat
 * 150 blocks up, with CA fringes, glitch stutters and a camera-facing halo so it also reads edge-on from far away.
 * Return portals (kind 1) on SCU islands: an upright white swirling ring with CA fringes.
 * Everything uses the scu_beam pipeline (Iris BEACON_BEAM) through VfxRenderTypes.submit, or the vanilla beacon-beam fallback.
 */
public final class ScuPortalClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int STALE_TICKS = 140;

    record Portal(byte kind, BlockPos pos, double y, float radius, int ageAtSync, int syncTick, int openTicks) {
        float age(int now, float pt) { return ageAtSync + (now - syncTick) + pt; }
    }

    private static final Map<Long, Portal> SKY = new HashMap<>();
    private static final Map<Long, Portal> RETURN = new HashMap<>();
    /** update7: ZCU sky portals (kind 2) and ZCU return rings (kind 3). */
    private static final Map<Long, Portal> ZSKY = new HashMap<>();
    private static final Map<Long, Portal> ZRETURN = new HashMap<>();

    static Map<Long, Portal> mapFor(byte kind) { return kind == 0 ? SKY : kind == 2 ? ZSKY : kind == 3 ? ZRETURN : RETURN; }
    private static int ticks;
    private static boolean broken;
    public static long submitted;

    public static void onSync(ScuPortalPayloads.Sync p) {
        Portal n = new Portal(p.kind(), BlockPos.of(p.pos()), p.y(), p.radius(), p.age(), ticks, Math.max(1, p.openTicks()));
        mapFor(p.kind()).put(p.pos(), n);
    }

    public static void onRemove(ScuPortalPayloads.Remove p) { mapFor(p.kind()).remove(p.pos()); }

    public static int skyCount() { return SKY.size(); }
    public static int returnCount() { return RETURN.size(); }

    public static void tick() {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { SKY.clear(); RETURN.clear(); ZSKY.clear(); ZRETURN.clear(); return; }
        if (mc.isPaused()) return;
        SKY.values().removeIf(b -> ticks - b.syncTick() > STALE_TICKS);
        RETURN.values().removeIf(b -> ticks - b.syncTick() > STALE_TICKS);
        ZSKY.values().removeIf(b -> ticks - b.syncTick() > STALE_TICKS);
        ZRETURN.values().removeIf(b -> ticks - b.syncTick() > STALE_TICKS);
    }

    public static void clear() { SKY.clear(); RETURN.clear(); ZSKY.clear(); ZRETURN.clear(); broken = false; }

    public static void onSubmit(SubmitCustomGeometryEvent ev) {
        if (broken || (SKY.isEmpty() && RETURN.isEmpty() && ZSKY.isEmpty() && ZRETURN.isEmpty())) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Vec3 cam = ev.getLevelRenderState().cameraRenderState.pos;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            float time = (mc.level.getGameTime() % 24000L) + pt;
            double clampTo = Math.max(24.0, mc.options.getEffectiveRenderDistance() * 16.0 * 0.85);
            PoseStack ps = ev.getPoseStack();
            RenderType tex = VfxRenderTypes.scu(VfxRenderTypes.ScuTex.PORTAL), white = VfxRenderTypes.scu(VfxRenderTypes.ScuTex.WHITE);
            for (Portal p : SKY.values()) {
                double cx = p.pos().getX() + 0.5, cy = p.y(), cz = p.pos().getZ() + 0.5;
                Vec3 d = new Vec3(cx - cam.x, cy - cam.y, cz - cam.z);
                double dist = d.length();
                float s = dist > clampTo ? (float) (clampTo / dist) : 1f;
                ps.pushPose();
                ps.translate(d.x * s, d.y * s, d.z * s);
                ps.scale(s, s, s);
                // far away the disc grows up to 4x (always readable on the horizon); the beam keeps its true size
                float boost = (float) Mth.clamp(dist / 160.0, 1.0, 4.0);
                drawSky(ev, ps, tex, white, p, time, ticks, pt, d.scale(1.0 / Math.max(1e-6, dist)), boost);
                ps.popPose();
            }
            for (Portal p : ZSKY.values()) {
                double cx = p.pos().getX() + 0.5, cy = p.y(), cz = p.pos().getZ() + 0.5;
                Vec3 d = new Vec3(cx - cam.x, cy - cam.y, cz - cam.z);
                double dist = d.length();
                float s2 = dist > clampTo ? (float) (clampTo / dist) : 1f;
                ps.pushPose();
                ps.translate(d.x * s2, d.y * s2, d.z * s2);
                ps.scale(s2, s2, s2);
                float boost = (float) Mth.clamp(dist / 160.0, 1.0, 4.0);
                drawZcu(ev, ps, white, p, time, pt, boost, d.scale(1.0 / Math.max(1e-6, dist)));
                ps.popPose();
            }
            for (Portal p : ZRETURN.values()) {
                double cx = p.pos().getX() + 0.5, cy = p.y(), cz = p.pos().getZ() + 0.5;
                ps.pushPose();
                ps.translate(cx - cam.x, cy - cam.y, cz - cam.z);
                Vec3 rd = new Vec3(cx - cam.x, cy - cam.y, cz - cam.z);
                drawZcu(ev, ps, white, p, time, pt, 1f, rd.scale(1.0 / Math.max(1e-6, rd.length())));
                ps.popPose();
            }
            RenderType ret = VfxRenderTypes.scu(VfxRenderTypes.ScuTex.RETURN);
            for (Portal p : RETURN.values()) {
                double cx = p.pos().getX() + 0.5, cy = p.y(), cz = p.pos().getZ() + 0.5;
                double dx = cx - cam.x, dy = cy - cam.y, dz = cz - cam.z;
                if (dx * dx + dz * dz > 512 * 512) continue;
                ps.pushPose();
                ps.translate(dx, dy, dz);
                drawReturn(ev, ps, ret, white, p, time);
                ps.popPose();
            }
        } catch (Throwable t) {
            if (!broken) LOGGER.warn("[Zuckerwars] SCU portal rendering disabled for this session", t);
            broken = true;
        }
    }

    static float smooth(float x) { x = Mth.clamp(x, 0f, 1f); return x * x * (3 - 2 * x); }

    static void drawSky(SubmitCustomGeometryEvent ev, PoseStack ps, RenderType tex, RenderType white, Portal p, float time, int now, float pt, Vec3 viewDir, float boost) {
        float age = p.age(now, pt);
        float prog = Mth.clamp(age / p.openTicks(), 0f, 1f);
        boolean opening = prog < 1f;
        float R = p.radius();
        float rad = (opening ? R * smooth((prog - 0.2f) / 0.8f) : R) * boost;
        long win = (long) Math.floor(time / 10f);
        float gh = ScuGeo.hash(win * 977 + p.pos().asLong());
        final boolean caOn = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.scuChromatic();
        boolean glitch = caOn && gh < (opening ? 0.45f : 0.22f) && (time - win * 10f) < 2.5f;
        float caA = caOn ? 1f : 0f;
        float ca = R * boost * (opening ? 0.07f : 0.035f) * (glitch ? 3.0f : 1f) * (1f + 0.5f * Mth.sin(time * 0.4f));
        float jx = glitch ? (ScuGeo.hash(win * 3 + 1) - 0.5f) * R * 0.15f : 0f, jz = glitch ? (ScuGeo.hash(win * 5 + 2) - 0.5f) * R * 0.15f : 0f;
        float rot = time * (opening ? 0.06f : 0.015f);
        float below = (float) (p.y() - (p.pos().getY() + 1.0));
        // opening beam (white, pulsing, heavy CA), rising from the beacon, fading out as the portal stabilises
        if (opening) {
            float top = -below + below * Mth.clamp(prog / 0.35f, 0f, 1f);
            float fade = Mth.clamp((1f - prog) / 0.15f, 0f, 1f);
            float pulse = 0.5f + 0.5f * Mth.sin(time * 0.9f);
            float rb = 2.2f + 1.2f * pulse;
            float bca = rb * (0.7f + 0.6f * pulse) * (glitch ? 2f : 1f);
            VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, white, (pose, vc) -> {
                try {
                    float y0 = -below;
                    ScuGeo.prismSeg(pose, vc, rb * 1.9f, -time * 2f, y0, top, jx, jz, jx, jz, 0, 1, ScuGeo.argb(0.35f * fade, 255, 255, 255));
                    ScuGeo.prismSeg(pose, vc, rb * 1.2f, time * 3f, y0, top, bca + jx, jz, bca + jx, jz, 0, 1, ScuGeo.argb(0.6f * fade * caA, 255, 40, 40));
                    ScuGeo.prismSeg(pose, vc, rb * 1.2f, time * 3f, y0, top, -bca + jx, bca * 0.4f + jz, -bca + jx, bca * 0.4f + jz, 0, 1, ScuGeo.argb(0.6f * fade * caA, 40, 220, 255));
                    ScuGeo.prismSeg(pose, vc, rb, time * 3f, y0, top, jx, jz, jx, jz, 0, 1, ScuGeo.argb(0.95f * fade, 255, 255, 255));
                    // shock rings climbing the beam
                    for (int k = 0; k < 4; k++) {
                        float ph = Mth.frac(time / 30f + k / 4f);
                        float ry = y0 + (top - y0) * ph;
                        ScuGeo.ring(pose, vc, jx, ry, jz, rb * 1.6f, rb * (2.6f + 2f * ph), 32, ScuGeo.argb(0.7f * (1 - ph) * fade, 255, 255, 255), ScuGeo.argb(0, 255, 255, 255));
                    }
                } catch (Throwable ignored) {
                    // cosmetic only
                }
            });
        }
        if (rad < 0.2f) { submitted++; return; }
        final float frad = rad;
        float halo = (float) Math.pow(1.0 - Math.min(1.0, Math.abs(viewDir.y)), 2.0);
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, tex, (pose, vc) -> {
            try {
                // CA fringes, then the black hole itself (flat, facing down and up: no culling)
                ScuGeo.disc(pose, vc, ca + jx, 0.02f, jz, frad * 1.04f, 1, 0, 0, 0, 0, 1, rot, 64, ScuGeo.argb(0.55f * caA, 255, 40, 40));
                ScuGeo.disc(pose, vc, -ca + jx, -0.02f, ca * 0.4f + jz, frad * 1.04f, 1, 0, 0, 0, 0, 1, rot, 64, ScuGeo.argb(0.55f * caA, 40, 220, 255));
                ScuGeo.disc(pose, vc, jx, 0, jz, frad, 1, 0, 0, 0, 0, 1, rot, 64, 0xFFFFFFFF);
                // camera-facing halo so the portal reads from the side / far away
                if (halo > 0.02f) {
                    Vec3 f = viewDir;
                    Vec3 right = f.cross(new Vec3(0, 1, 0));
                    if (right.lengthSqr() < 1e-6) right = new Vec3(1, 0, 0);
                    right = right.normalize();
                    Vec3 up = right.cross(f).normalize();
                    float hr = frad * 0.9f;
                    ScuGeo.disc(pose, vc, jx, 0, jz, hr, (float) right.x, (float) right.y, (float) right.z, (float) up.x, (float) up.y, (float) up.z, -rot, 48, ScuGeo.argb(0.75f * halo, 255, 255, 255));
                }
            } catch (Throwable ignored) {
                // cosmetic only
            }
        });
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, white, (pose, vc) -> {
            try {
                float pulse = 0.5f + 0.5f * Mth.sin(time * 0.35f);
                ScuGeo.ring(pose, vc, jx, 0.03f, jz, frad * 0.98f, frad * (1.08f + 0.06f * pulse), 64, ScuGeo.argb(0.8f, 255, 255, 255), ScuGeo.argb(0, 255, 255, 255));
                if (opening) ScuGeo.ring(pose, vc, jx, -0.03f, jz, frad * 0.98f, frad * 1.35f, 64, ScuGeo.argb(0.6f, 255, 255, 255), ScuGeo.argb(0, 255, 255, 255));
            } catch (Throwable ignored) {
                // cosmetic only
            }
        });
        submitted++;
    }

    static void drawReturn(SubmitCustomGeometryEvent ev, PoseStack ps, RenderType tex, RenderType white, Portal p, float time) {
        float R = p.radius();
        long win = (long) Math.floor(time / 12f);
        final boolean caOn = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.scuChromatic();
        boolean glitch = caOn && ScuGeo.hash(win * 389 + p.pos().asLong()) < 0.25f && (time - win * 12f) < 2f;
        float ca = R * 0.06f * (glitch ? 3f : 1f);
        float caA = caOn ? 1f : 0f;
        float rot = time * 0.05f;
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, tex, (pose, vc) -> {
            try {
                ScuGeo.disc(pose, vc, ca, 0, 0.01f, R * 1.04f, 1, 0, 0, 0, 1, 0, rot, 48, ScuGeo.argb(0.5f * caA, 255, 40, 40));
                ScuGeo.disc(pose, vc, -ca, ca * 0.3f, -0.01f, R * 1.04f, 1, 0, 0, 0, 1, 0, rot, 48, ScuGeo.argb(0.5f * caA, 40, 220, 255));
                ScuGeo.disc(pose, vc, 0, 0, 0, R, 1, 0, 0, 0, 1, 0, -rot, 48, 0xF8FFFFFF);
            } catch (Throwable ignored) {
                // cosmetic only
            }
        });
        submitted++;
    }


    /** update8: ZCU portal - omni-angle light-blue circuit-themed digital galaxy black hole with 3D circuit patterns & binary. */
    static void drawZcu(SubmitCustomGeometryEvent ev, PoseStack ps, RenderType white, Portal p, float time, float pt, float boost, Vec3 viewDir) {
        float prog = Mth.clamp(p.age(ticks, pt) / p.openTicks(), 0f, 1f);
        float R = p.radius() * boost * (0.15f + 0.85f * smooth(prog));
        if (R < 0.2f) return;
        final float fr = R;
        // Camera-facing basis so the digital galaxy black hole reads dramatically from any angle
        Vec3 f = viewDir.lengthSqr() > 1e-6 ? viewDir.normalize() : new Vec3(0, 0, 1);
        Vec3 right = f.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(f).normalize();
        final float rx = (float) right.x, ry = (float) right.y, rz = (float) right.z;
        final float ux = (float) up.x, uy = (float) up.y, uz = (float) up.z;

        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, white, (pose, vc) -> {
            try {
                int black = ScuGeo.argb(0.98f, 1, 2, 7);
                int deepBlue = ScuGeo.argb(0.80f, 15, 95, 220);
                int electric = ScuGeo.argb(0.92f, 65, 200, 255);
                int cyanCore = ScuGeo.argb(0.98f, 175, 242, 255);

                // 1. Camera-facing event horizon black hole core + photon ring
                ScuGeo.disc(pose, vc, 0, 0, 0, fr * 0.48f, rx, ry, rz, ux, uy, uz, 0, 48, black);
                // Photon halo around event horizon
                int segs = 48;
                for (int i = 0; i < segs; i++) {
                    double a0 = i * Math.PI * 2 / segs, a1 = (i + 1) * Math.PI * 2 / segs;
                    float rIn = fr * 0.47f, rOut = fr * 0.56f;
                    emitArc(pose, vc, rx, ry, rz, ux, uy, uz, a0, a1, rIn, rOut, cyanCore, deepBlue);
                }

                // 2. Digital galaxy spiral arms (4 swirling arms of glowing cyan/blue circuit stars)
                for (int arm = 0; arm < 4; arm++) {
                    double armBase = arm * (Math.PI * 0.5) + time * 0.035;
                    for (int step = 0; step < 18; step++) {
                        float frac = step / 17f;
                        float rr = fr * (0.49f + frac * 0.58f);
                        double a0 = armBase + frac * 2.6;
                        double a1 = a0 + 0.14;
                        float w = fr * (0.045f * (1f - frac * 0.5f));
                        int col = step % 3 == 0 ? cyanCore : (step % 2 == 0 ? electric : deepBlue);
                        emitArc(pose, vc, rx, ry, rz, ux, uy, uz, a0, a1, rr - w, rr + w, col, deepBlue);
                    }
                }

                // 3. 3D tilted rotating light-blue circuit pattern rings (3 orthogonal/tilted planes)
                float[][] bases = {
                    {1, 0, 0, 0, 0, 1},             // horizontal plane
                    {0.866f, 0.5f, 0, 0, 0, 1},     // 30-deg tilted plane
                    {0.866f, -0.5f, 0, 0, 0, 1},    // -30-deg tilted plane
                };
                for (int pl = 0; pl < bases.length; pl++) {
                    float bx = bases[pl][0], by = bases[pl][1], bz = bases[pl][2];
                    float cx = bases[pl][3], cy = bases[pl][4], cz = bases[pl][5];
                    float ringR = fr * (0.72f + pl * 0.12f);
                    float rot = time * (pl % 2 == 0 ? 0.025f : -0.02f) + pl * 1.1f;
                    int cSegs = 36;
                    for (int i = 0; i < cSegs; i++) {
                        if ((i + pl * 3 + (int) (time / 4)) % 4 == 0) continue; // circuit trace gaps
                        double a0 = i * Math.PI * 2 / cSegs + rot;
                        double a1 = (i + 0.72) * Math.PI * 2 / cSegs + rot;
                        float w = fr * 0.022f;
                        int col = (i % 3 == 0) ? cyanCore : electric;
                        emitArc(pose, vc, bx, by, bz, cx, cy, cz, a0, a1, ringR - w, ringR + w, col, deepBlue);
                    }
                }

                // 4. Orbiting binary / digital data fragments
                for (int i = 0; i < 24; i++) {
                    double ang = i * (Math.PI * 2 / 24.0) + time * (i % 2 == 0 ? 0.03f : -0.024f);
                    float rr = fr * (0.62f + 0.38f * ScuGeo.hash(i * 19 + 3));
                    float ox = (float) Math.cos(ang) * rr;
                    float oz = (float) Math.sin(ang) * rr;
                    float oy = (float) Math.sin(ang * 2.0 + time * 0.06f) * fr * 0.22f;
                    float sz = fr * ((i % 2 == 0) ? 0.025f : 0.04f);
                    ScuGeo.disc(pose, vc, ox, oy, oz, sz, rx, ry, rz, ux, uy, uz, 0, 6, i % 3 == 0 ? cyanCore : electric);
                }
            } catch (Throwable ignored) {}
        });
        submitted++;
    }

    static void emitArc(PoseStack.Pose pose, VertexConsumer vc, float bx, float by, float bz, float cx, float cy, float cz,
            double a0, double a1, float rIn, float rOut, int colIn, int colOut) {
        float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
        float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
        ScuGeo.v(pose, vc, (bx * c0 + cx * s0) * rIn,  (by * c0 + cy * s0) * rIn,  (bz * c0 + cz * s0) * rIn,  0, 0, colIn);
        ScuGeo.v(pose, vc, (bx * c0 + cx * s0) * rOut, (by * c0 + cy * s0) * rOut, (bz * c0 + cz * s0) * rOut, 1, 0, colOut);
        ScuGeo.v(pose, vc, (bx * c1 + cx * s1) * rOut, (by * c1 + cy * s1) * rOut, (bz * c1 + cz * s1) * rOut, 1, 1, colOut);
        ScuGeo.v(pose, vc, (bx * c1 + cx * s1) * rIn,  (by * c1 + cy * s1) * rIn,  (bz * c1 + cz * s1) * rIn,  0, 1, colIn);
    }

    private ScuPortalClient() {}
}
