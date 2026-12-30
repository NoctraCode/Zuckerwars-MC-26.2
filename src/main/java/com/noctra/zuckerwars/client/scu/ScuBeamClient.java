package com.noctra.zuckerwars.client.scu;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.network.ScuBeaconPayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * SCU Beacon beams on the client (DistantScuBeaconTracker + beam renderer in one). Every active beacon of the dimension is synced
 * by the server every 2 s (ScuBeaconPayloads.Sync), so beams show at any distance, also when the beacon's chunk is not loaded here.
 * Drawn from SubmitCustomGeometryEvent: camera-relative, full-bright, no frustum culling; beyond 85% of the render distance the beam
 * is pulled in and scaled so its on-screen size matches the true distance. Width grows with distance like the vanilla beacon.
 *
 * update5: twice the update4 size; the beam is built from 32-block segments whose axis wanders (turbulence that grows with height);
 * chromatic aberration (red / cyan offset shells) is larger, present all the time and spikes every 4 s; glitch stutters (random
 * 2-4 tick jumps of the whole beam with a frozen line scroll and a wide CA split); heavy CA pulses (expanding red / white / cyan
 * rings + a flickering shell around the block) for 10 s after the beacon becomes active, then a gentle pulse every 4 s.
 * All geometry goes through VfxRenderTypes.submit on the scu_beam pipeline (Iris BEACON_BEAM) or the vanilla beacon-beam fallback.
 */
public final class ScuBeamClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int STALE_TICKS = 140;
    static final int BEAM_HEIGHT = 2048;
    static final int SEGMENT = 32;
    static final int HEAVY_PULSE_TICKS = 200;

    /** activeAt = client tick the beacon became active (from the synced age), Integer.MIN_VALUE / 2 when inactive. */
    record Beam(BlockPos pos, int layers, int tier, boolean suppression, boolean beam, int seen, int activeAt, boolean zcu) {}

    private static final Map<Long, Beam> BEAMS = new HashMap<>();
    private static int ticks;
    private static boolean broken;
    public static long submitted;

    public static void onSync(ScuBeaconPayloads.Sync p) {
        int activeAt = p.activeAge() < 0 ? Integer.MIN_VALUE / 2 : ticks - p.activeAge();
        Beam old = BEAMS.get(p.pos());
        if (old != null && p.activeAge() >= 0 && Math.abs(old.activeAt() - activeAt) < 60) activeAt = old.activeAt(); // keep it steady across syncs
        BEAMS.put(p.pos(), new Beam(BlockPos.of(p.pos()), p.layers(), p.tier(), p.suppression(), p.beam(), ticks, activeAt, p.zcu()));
    }

    public static void onRemove(ScuBeaconPayloads.Remove p) { BEAMS.remove(p.pos()); }

    public static int count() { return BEAMS.size(); }

    public static void tick() {
        ticks++;
        if (Minecraft.getInstance().level == null) { BEAMS.clear(); return; }
        if (Minecraft.getInstance().isPaused()) return;
        BEAMS.values().removeIf(b -> ticks - b.seen() > STALE_TICKS);
    }

    public static void clear() { BEAMS.clear(); broken = false; }

    public static void onSubmit(SubmitCustomGeometryEvent ev) {
        if (broken || BEAMS.isEmpty()) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Vec3 cam = ev.getLevelRenderState().cameraRenderState.pos;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            float time = (mc.level.getGameTime() % 24000L) + pt;
            double clampTo = Math.max(24.0, mc.options.getEffectiveRenderDistance() * 16.0 * 0.85);
            RenderType type = VfxRenderTypes.scuBeam();
            RenderType white = VfxRenderTypes.scu(VfxRenderTypes.ScuTex.WHITE);
            PoseStack ps = ev.getPoseStack();
            for (Beam b : BEAMS.values()) {
                if (!b.beam() || b.layers() <= 0) continue;
                double bx = b.pos().getX() + 0.5, by = b.pos().getY() + 1.0, bz = b.pos().getZ() + 0.5;
                double hx = bx - cam.x, hz = bz - cam.z;
                double hd = Math.sqrt(hx * hx + hz * hz);
                float s = hd > clampTo ? (float) (clampTo / hd) : 1f;
                float widen = (float) Math.max(1.0, hd / 96.0);
                ps.pushPose();
                ps.translate(hx * s, (by - cam.y) * s, hz * s);
                ps.scale(s, s, s);
                float base = 2f * (0.22f + 0.02f * b.tier()); // update5: doubled
                boolean isZcu = b.zcu() || ZcuFxClient.isZcu(b.pos()) || (mc.level.getBlockEntity(b.pos()) instanceof com.noctra.zuckerwars.block.zcu.ZcuBeaconBlockEntity);
                if (isZcu) {
                    float zcuWiden = (float) Math.max(1.0, hd / 72.0);
                    submitZcuBeam(ev, ps, white, time, base * zcuWiden, b, hd);
                } else {
                    submitBeam(ev, ps, type, time, base * widen, b);
                    if (hd < 160) submitBasePulses(ev, ps, white, time, b);
                }
                ps.popPose();
            }
        } catch (Throwable t) {
            if (!broken) LOGGER.warn("[Zuckerwars] SCU beam rendering disabled for this session", t);
            broken = true;
        }
    }

    /** Glitch stutter: about one in four 0.7 s windows has a 2-4 tick jump. Returns {active, dx, dz}. */
    static float[] stutter(float time, BlockPos pos) {
        long win = (long) Math.floor(time / 14f);
        float h = ScuGeo.hash(win * 31 + pos.asLong());
        float local = time - win * 14f;
        boolean on = h < 0.27f && local < 2 + h * 8;
        if (!on) return new float[] {0, 0, 0};
        float a = ScuGeo.hash(win * 131 + 7) * 6.2831853f;
        return new float[] {1, (float) Math.cos(a), (float) Math.sin(a)};
    }

    /** Axis offset (turbulence) of the beam at height y: grows with height, two travelling waves per axis. */
    static float turbX(float y, float time, float r) {
        float amp = r * (0.25f + Math.min(2.5f, y / 300f));
        return amp * (Mth.sin(y * 0.021f + time * 0.11f) * 0.7f + Mth.sin(y * 0.057f - time * 0.23f) * 0.3f);
    }

    static float turbZ(float y, float time, float r) {
        float amp = r * (0.25f + Math.min(2.5f, y / 300f));
        return amp * (Mth.cos(y * 0.017f - time * 0.13f) * 0.7f + Mth.sin(y * 0.049f + time * 0.19f) * 0.3f);
    }

    static void submitBeam(SubmitCustomGeometryEvent ev, PoseStack ps, RenderType type, float time, float r, Beam b) {
        float[] st = stutter(time, b.pos());
        final boolean caOn = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.scuChromatic();
        boolean glitch = st[0] > 0 && caOn;
        final float scroll = glitch ? Mth.frac(Math.round(time / 14f) * 0.49f) : Mth.frac(time * 0.035f); // lines rise; frozen while stuttering
        final float angle = time * 1.6f;
        final float pulse = (float) Math.pow(Math.max(0.0, Math.sin(time / 20.0 * Math.PI / 2.0)), 24.0); // every 4 s
        final float jx = glitch ? st[1] * r * 0.9f : 0f, jz = glitch ? st[2] * r * 0.9f : 0f;
        final float ca = r * (0.30f + 0.55f * pulse + (glitch ? 0.9f : 0f)); // update5: larger CA split
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, type, (pose, vc) -> {
            try {
                float glowA = 0.22f + 0.10f * (float) Math.sin(time * 0.25f);
                for (int y0 = 0; y0 < BEAM_HEIGHT; y0 += SEGMENT) {
                    int y1 = Math.min(BEAM_HEIGHT, y0 + SEGMENT);
                    float ox0 = turbX(y0, time, r) + jx, oz0 = turbZ(y0, time, r) + jz;
                    float ox1 = turbX(y1, time, r) + jx, oz1 = turbZ(y1, time, r) + jz;
                    float v0 = y0 / (r * 8f) - scroll, v1 = y1 / (r * 8f) - scroll;
                    // solid core (rotating square): white energy with black lines
                    ScuGeo.prismSeg(pose, vc, r, angle, y0, y1, ox0, oz0, ox1, oz1, v0, v1, 0xF2FFFFFF);
                    // phasing outer glow with extra turbulence
                    float w0 = 0.5f * turbZ(y0 * 1.7f, time * 1.3f, r), w1 = 0.5f * turbZ(y1 * 1.7f, time * 1.3f, r);
                    ScuGeo.prismSeg(pose, vc, r * 1.55f, -angle * 0.6f, y0, y1, ox0 + w0, oz0 - w0, ox1 + w1, oz1 - w1, v0 * 0.5f, v1 * 0.5f, ScuGeo.argb(glowA, 255, 255, 255));
                    // chromatic aberration shells (always a little, big on the pulse / glitch)
                    float caA = 0.30f + 0.40f * pulse + (glitch ? 0.3f : 0f);
                    if (caOn) ScuGeo.prismSeg(pose, vc, r * 1.2f, angle, y0, y1, ox0 + ca, oz0, ox1 + ca, oz1, v0, v1, ScuGeo.argb(caA, 255, 40, 40));
                    if (caOn) ScuGeo.prismSeg(pose, vc, r * 1.2f, angle, y0, y1, ox0 - ca, oz0 + ca * 0.3f, ox1 - ca, oz1 + ca * 0.3f, v0, v1, ScuGeo.argb(caA, 40, 220, 255));
                }
            } catch (Throwable ignored) {
                // cosmetic only
            }
        });
        submitted++;
    }

    /** Heavy CA pulses around the block for 10 s after activation, then a gentle pulse every 4 s. Local origin = beacon top centre. */
    static void submitBasePulses(SubmitCustomGeometryEvent ev, PoseStack ps, RenderType white, float time, Beam b) {
        float age = ticks - b.activeAt();
        boolean heavy = age >= 0 && age < HEAVY_PULSE_TICKS;
        float period = heavy ? 22f : 80f;
        float phase = Mth.frac(time / period);
        float strength = heavy ? 1f - age / HEAVY_PULSE_TICKS * 0.5f : 0.35f;
        float[] st = stutter(time, b.pos());
        float jit = st[0] > 0 ? 0.35f : 0f;
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, white, (pose, vc) -> {
            try {
                for (int k = 0; k < (heavy ? 3 : 1); k++) {
                    float ph = Mth.frac(phase + k / 3f);
                    float rad = 0.6f + ph * (heavy ? 9f : 5f);
                    float a = (1f - ph) * strength;
                    float y = -0.5f;
                    float off = (heavy ? 0.55f : 0.25f) * (1f + jit);
                    ScuGeo.ring(pose, vc, off, y, 0, rad, rad + 0.45f, 48, ScuGeo.argb(0.75f * a, 255, 40, 40), ScuGeo.argb(0, 255, 40, 40));
                    ScuGeo.ring(pose, vc, -off, y, off * 0.4f, rad, rad + 0.45f, 48, ScuGeo.argb(0.75f * a, 40, 220, 255), ScuGeo.argb(0, 40, 220, 255));
                    ScuGeo.ring(pose, vc, 0, y + 0.02f, 0, rad, rad + 0.3f, 48, ScuGeo.argb(0.9f * a, 255, 255, 255), ScuGeo.argb(0, 255, 255, 255));
                }
                if (heavy) {
                    // flickering CA shell around the block itself
                    float f = 0.45f + 0.35f * Mth.sin(time * 1.9f) + jit;
                    float sh = 0.78f + 0.08f * Mth.sin(time * 0.7f);
                    ScuGeo.prismSeg(pose, vc, sh, 45f, -1.05f, 0.1f, 0.18f + jit, 0, 0.18f + jit, 0, 0, 1, ScuGeo.argb(0.45f * f * strength, 255, 40, 40));
                    ScuGeo.prismSeg(pose, vc, sh, 45f, -1.05f, 0.1f, -0.18f - jit, 0.06f, -0.18f - jit, 0.06f, 0, 1, ScuGeo.argb(0.45f * f * strength, 40, 220, 255));
                    ScuGeo.prismSeg(pose, vc, sh * 1.05f, 45f, -1.05f, 0.1f, 0, 0, 0, 0, 0, 1, ScuGeo.argb(0.35f * f * strength, 255, 255, 255));
                }
            } catch (Throwable ignored) {
                // cosmetic only
            }
        });
    }

    
    /** update8 + fix Step 7: ZCU Beacon beam - full-height (2048) distant-visible pitch-black core with twin ascending blue circuit helix and crackling light-blue lightning, Iris-hooked and distinct from the SCU beam on both shaders off and on. */
    static void submitZcuBeam(SubmitCustomGeometryEvent ev, PoseStack ps, RenderType white, float time, float r, Beam b, double hd) {
        final float angle = time * 1.4f;
        final int maxY = BEAM_HEIGHT;
        final float coreR = r * 1.15f;
        final float collarY = 0.65f;

        // 1. Pitch-black central beam on its own dark ZCU_CORE texture (scuPipeline -> Iris BEACON_BEAM).
        // Using a dark texture keeps dot(colorP, colorP) near 0 in shader packs like Complementary so the black core stays jet-black instead of blooming cyan.
        // Tapered collar y=0..0.65 keeps the "ZCU" text on the beacon sides completely unobstructed.
        RenderType coreType = VfxRenderTypes.scu(VfxRenderTypes.ScuTex.ZCU_CORE);
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, coreType, (pose, vc) -> {
            try {
                int coreCol = ScuGeo.argb(1.0f, 255, 255, 255);
                taperedPrismSeg(pose, vc, r * 0.34f, coreR, angle, 0f, collarY, coreCol);
                for (int y0 = 0; y0 < maxY; ) {
                    int step = y0 < 128 ? 16 : 64;
                    float sy0 = y0 == 0 ? collarY : (float) y0;
                    float sy1 = Math.min(maxY, y0 + step);
                    ScuGeo.prismSeg(pose, vc, coreR, angle, sy0, sy1, 0, 0, 0, 0, 0, 1, coreCol);
                    y0 += step;
                }
            } catch (Throwable ignored) {}
        });

        // 2. Twin ascending blue circuit helix + crackling light-blue lightning strictly OUTSIDE the black core (no obscuring blue sheath in front of the core)
        final float helixStart = 0.55f;
        final float helixMax = 768f;
        final int steps = hd > 100 ? 110 : 140;
        final float stepY = (helixMax - helixStart) / steps;
        final float helixR = r * 2.05f;
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, white, (pose, vc) -> {
            try {
                int cyanBright = ScuGeo.argb(0.95f, 80, 225, 255);
                int cyanGlow = ScuGeo.argb(0.38f, 24, 145, 255);
                int nodeCol = ScuGeo.argb(0.98f, 190, 246, 255);
                for (int strand = 0; strand < 2; strand++) {
                    double phaseOff = strand * Math.PI;
                    for (int i = 0; i < steps; i++) {
                        float y0 = helixStart + i * stepY;
                        float y1 = helixStart + (i + 0.80f) * stepY;
                        double a0 = y0 * 0.20 - time * 0.14 + phaseOff;
                        double a1 = y1 * 0.20 - time * 0.14 + phaseOff;
                        float x0 = (float) Math.cos(a0) * helixR, z0 = (float) Math.sin(a0) * helixR;
                        float x1 = (float) Math.cos(a1) * helixR, z1 = (float) Math.sin(a1) * helixR;
                        float w = r * (hd > 80 ? 0.22f : 0.17f);
                        quadStrip(pose, vc, x0, y0, z0, x1, y1, z1, w, cyanBright);
                        quadStrip(pose, vc, x0, y0, z0, x1, y1, z1, w * 1.7f, cyanGlow);
                        if ((i + (int) (time * 0.5f)) % 6 == 0) {
                            ScuGeo.ring(pose, vc, x0, y0, z0, 0.02f, w * 1.7f, 8, nodeCol, cyanGlow);
                        }
                    }
                }
                // 3. Light-blue lightning VFX crackling outside the helix (up to y=512)
                long win = (long) Math.floor(time / 3f);
                int boltCore = ScuGeo.argb(0.95f, 165, 238, 255);
                int boltHalo = ScuGeo.argb(0.42f, 40, 165, 255);
                for (int bolt = 0; bolt < 6; bolt++) {
                    long seed = win * 97 + bolt * 31 + b.pos().asLong();
                    float baseY = ScuGeo.hash(seed) * 420f + 1.0f;
                    double ang = ScuGeo.hash(seed + 7) * Math.PI * 2.0;
                    float px = (float) Math.cos(ang) * helixR * 1.25f;
                    float py = baseY;
                    float pz = (float) Math.sin(ang) * helixR * 1.25f;
                    for (int seg = 0; seg < 7; seg++) {
                        double na = ang + (ScuGeo.hash(seed + seg * 13) - 0.5) * 0.9;
                        float nr = helixR * (1.05f + ScuGeo.hash(seed + seg * 19) * 1.35f);
                        float nx = (float) Math.cos(na) * nr;
                        float ny = py + 4.5f + ScuGeo.hash(seed + seg * 23) * 6.5f;
                        float nz = (float) Math.sin(na) * nr;
                        quadStrip(pose, vc, px, py, pz, nx, ny, nz, r * 0.14f, boltCore);
                        quadStrip(pose, vc, px, py, pz, nx, ny, nz, r * 0.30f, boltHalo);
                        px = nx; py = ny; pz = nz;
                    }
                }
            } catch (Throwable ignored) {}
        });

        // 4. Subtle Iris-hooked EMISSIVE_ENTITIES accent on the outer helix strands only (never covering the black core)
        RenderType energy = VfxRenderTypes.energy();
        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, energy, (pose, vc) -> {
            try {
                float pulse = 0.75f + 0.25f * Mth.sin(time * 0.16f);
                int strandGlow = ScuGeo.argb(0.32f * pulse, 55, 200, 255);
                int eSteps = 72;
                float eStepY = (helixMax - helixStart) / eSteps;
                for (int strand = 0; strand < 2; strand++) {
                    double phaseOff = strand * Math.PI;
                    for (int i = 0; i < eSteps; i++) {
                        float y0 = helixStart + i * eStepY;
                        float y1 = helixStart + (i + 0.85f) * eStepY;
                        double a0 = y0 * 0.20 - time * 0.14 + phaseOff;
                        double a1 = y1 * 0.20 - time * 0.14 + phaseOff;
                        float x0 = (float) Math.cos(a0) * helixR, z0 = (float) Math.sin(a0) * helixR;
                        float x1 = (float) Math.cos(a1) * helixR, z1 = (float) Math.sin(a1) * helixR;
                        quadStrip(pose, vc, x0, y0, z0, x1, y1, z1, r * 0.14f, strandGlow);
                    }
                }
            } catch (Throwable ignored) {}
        });
        submitted++;
    }

    static void taperedPrismSeg(PoseStack.Pose pose, VertexConsumer vc, float r0, float r1, float angleDeg, float y0, float y1, int color) {
        double a = Math.toRadians(angleDeg);
        for (int i = 0; i < 4; i++) {
            double t0 = a + i * Math.PI / 2, t1 = a + (i + 1) * Math.PI / 2;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0), c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            float u0 = i * 0.25f, u1 = u0 + 0.25f;
            ScuGeo.v(pose, vc, c0 * r1, y1, s0 * r1, u0, 1f, color);
            ScuGeo.v(pose, vc, c0 * r0, y0, s0 * r0, u0, 0f, color);
            ScuGeo.v(pose, vc, c1 * r0, y0, s1 * r0, u1, 0f, color);
            ScuGeo.v(pose, vc, c1 * r1, y1, s1 * r1, u1, 1f, color);
        }
    }

    static void quadStrip(com.mojang.blaze3d.vertex.PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer vc,
            float x0, float y0, float z0, float x1, float y1, float z1, float w, int col) {
        ScuGeo.v(pose, vc, x0 - w, y0, z0, 0, 0, col);
        ScuGeo.v(pose, vc, x0 + w, y0, z0, 1, 0, col);
        ScuGeo.v(pose, vc, x1 + w, y1, z1, 1, 1, col);
        ScuGeo.v(pose, vc, x1 - w, y1, z1, 0, 1, col);

        ScuGeo.v(pose, vc, x0, y0, z0 - w, 0, 0, col);
        ScuGeo.v(pose, vc, x0, y0, z0 + w, 1, 0, col);
        ScuGeo.v(pose, vc, x1, y1, z1 + w, 1, 1, col);
        ScuGeo.v(pose, vc, x1, y1, z1 - w, 0, 1, col);
    }

    private ScuBeamClient() {}
}
