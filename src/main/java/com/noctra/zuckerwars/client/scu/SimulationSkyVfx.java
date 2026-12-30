package com.noctra.zuckerwars.client.scu;

import org.slf4j.Logger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.simulation.SimulationDimension;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update8: Simulation Dimension Sky & Cloud VFX (Iris-hooked via VfxRenderTypes):
 * - Step 5: Slight blue electric circuit pattern darkened sky dome overlay.
 * - Step 9: Animated dark space skybox with twinkling stars (more at night), large distant swirling galaxies,
 *   and multi-lobed cosmic nebulas (brighter in the day), plus glitchy Simulation clouds with a blue
 *   chromatic aberration effect every 2 seconds.
 */
public final class SimulationSkyVfx {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean broken;

    public static void onSubmit(SubmitCustomGeometryEvent ev) {
        if (broken) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || !SimulationDimension.is(mc.level)) return;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            float time = (mc.level.getGameTime() % 240000L) + pt;
            float day = SimulationSkyRenderer.dayFactor(mc);
            Vec3 cam = ev.getLevelRenderState().cameraRenderState.pos;
            PoseStack ps = ev.getPoseStack();
            RenderType white = VfxRenderTypes.scu(VfxRenderTypes.ScuTex.WHITE);

            // Distance kept safely inside render distance so sky/nebula/galaxy/circuit dome never clips at far plane
            float domeR = (float) Math.max(85.0, Math.min(180.0, mc.options.getEffectiveRenderDistance() * 11.0));

            VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, white, (pose, vc) -> {
                try {
                    drawNebulas(pose, vc, domeR, time, day);
                    drawGalaxies(pose, vc, domeR * 0.97f, time, day);
                    drawExtraStars(pose, vc, domeR * 0.95f, time, day);
                    drawElectricCircuitSky(pose, vc, domeR * 0.91f, time, day);
                    drawGlitchyClouds(pose, vc, cam, time, day);
                } catch (Throwable ignored) {}
            });
        } catch (Throwable t) {
            if (!broken) LOGGER.warn("[Zuckerwars] Simulation sky VFX disabled for this session", t);
            broken = true;
        }
    }

    /** Multi-lobed cosmic nebula clouds across the sky dome (elongated wispy gas patches, brighter in the day). */
    static void drawNebulas(PoseStack.Pose pose, VertexConsumer vc, float R, float time, float day) {
        float bright = Mth.lerp(day, 0.85f, 1.35f);
        // {yaw, pitch, scale, r1, g1, b1, r2, g2, b2}
        float[][] nebs = {
            {1.15f, 0.34f, 34f,  35, 165, 255,  135,  65, 245}, // cyan-violet nebula (visible looking +Z / South)
            {2.05f, 0.44f, 38f,  95,  60, 240,   40, 210, 255}, // indigo-cyan nebula
            {3.75f, 0.40f, 36f,  25, 200, 245,   80,  90, 255}, // electric aqua nebula
            {5.10f, 0.36f, 35f, 145,  55, 235,   45, 145, 255}, // magenta-blue cosmic cloud
        };
        for (int i = 0; i < nebs.length; i++) {
            double yaw = nebs[i][0] + time * 0.00018 * (i % 2 == 0 ? 1 : -1);
            double pitch = nebs[i][1];
            float size = nebs[i][2] * (R / 130f);
            Vec3 dir = spherical(yaw, pitch);
            Vec3 center = dir.scale(R);
            Vec3 right = dir.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 up = right.cross(dir).normalize();

            int r1 = (int) nebs[i][3], g1 = (int) nebs[i][4], b1 = (int) nebs[i][5];
            int r2 = (int) nebs[i][6], g2 = (int) nebs[i][7], b2 = (int) nebs[i][8];

            // 9 overlapping elongated wispy nebula lobes (organic cosmic cloud silhouette, not concentric circles)
            for (int l = 0; l < 9; l++) {
                float h1 = ScuGeo.hash(i * 97L + l * 31L) - 0.5f;
                float h2 = ScuGeo.hash(i * 53L + l * 19L) - 0.5f;
                float h3 = ScuGeo.hash(i * 29L + l * 13L);
                double ox = h1 * size * 1.15;
                double oy = h2 * size * 0.65;
                Vec3 lobeC = center.add(right.scale(ox)).add(up.scale(oy));
                float rx = size * (0.38f + 0.32f * h3);
                float ry = rx * (0.42f + 0.28f * ScuGeo.hash(i * 11L + l * 7L));
                float angle = h3 * (float) Math.PI + time * 0.0008f * (l % 2 == 0 ? 1 : -1);
                float ca = Mth.cos(angle), sa = Mth.sin(angle);
                Vec3 lr = right.scale(ca).add(up.scale(sa));
                Vec3 lu = up.scale(ca).subtract(right.scale(sa));
                int cr = (l & 1) == 0 ? r1 : r2;
                int cg = (l & 1) == 0 ? g1 : g2;
                int cb = (l & 1) == 0 ? b1 : b2;
                float alpha = Mth.clamp((0.16f + 0.10f * (1f - Math.abs(h1))) * bright, 0f, 0.42f);
                emitSoftEllipse(pose, vc, lobeC, lr, lu, rx, ry, 10, ScuGeo.argb(alpha, cr, cg, cb), ScuGeo.argb(0f, cr, cg, cb));
            }
            // Bright star-forming nebula heart
            emitSoftEllipse(pose, vc, center, right, up, size * 0.26f, size * 0.16f, 10,
                ScuGeo.argb(Mth.clamp(0.45f * bright, 0f, 0.72f), 195, 240, 255), ScuGeo.argb(0f, r1, g1, b1));
        }
    }

    /** 3 large animated spiral galaxies with luminous tilted cores and sweeping spiral arms. */
    static void drawGalaxies(PoseStack.Pose pose, VertexConsumer vc, float R, float time, float day) {
        float bright = Mth.lerp(day, 0.90f, 1.30f);
        // {yaw, pitch, radius, tilt, r, g, b}
        float[][] gals = {
            {1.58f, 0.38f, 22f, 0.52f, 130, 215, 255}, // primary galaxy right in front of +Z camera
            {3.20f, 0.48f, 20f, 0.46f, 185, 145, 255}, // violet-blue spiral galaxy
            {4.75f, 0.42f, 19f, 0.58f, 110, 235, 255}, // cyan spiral galaxy
        };
        for (int gIdx = 0; gIdx < gals.length; gIdx++) {
            double yaw = gals[gIdx][0] + time * 0.00012;
            double pitch = gals[gIdx][1];
            float rad = gals[gIdx][2] * (R / 130f);
            float tilt = gals[gIdx][3];
            int gr = (int) gals[gIdx][4], gg = (int) gals[gIdx][5], gb = (int) gals[gIdx][6];

            Vec3 dir = spherical(yaw, pitch);
            Vec3 center = dir.scale(R);
            Vec3 right = dir.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 up = right.cross(dir).normalize();
            // Rotate galaxy plane slightly for dramatic diagonal tilt
            float planeTilt = 0.38f + gIdx * 0.55f;
            Vec3 gRight = right.scale(Mth.cos(planeTilt)).add(up.scale(Mth.sin(planeTilt)));
            Vec3 gUp = up.scale(Mth.cos(planeTilt)).subtract(right.scale(Mth.sin(planeTilt)));

            // Luminous galactic halo + white-cyan core
            emitSoftEllipse(pose, vc, center, gRight, gUp, rad * 0.65f, rad * 0.65f * tilt, 14,
                ScuGeo.argb(Mth.clamp(0.42f * bright, 0f, 0.68f), gr, gg, gb), ScuGeo.argb(0f, gr, gg, gb));
            emitSoftEllipse(pose, vc, center, gRight, gUp, rad * 0.24f, rad * 0.24f * tilt, 12,
                ScuGeo.argb(Mth.clamp(0.88f * bright, 0f, 0.98f), 230, 248, 255), ScuGeo.argb(0f, gr, gg, gb));

            // 2 sweeping logarithmic spiral arms with star clusters
            float spin = time * 0.008f * (gIdx % 2 == 0 ? 1 : -1) + gIdx * 1.4f;
            for (int arm = 0; arm < 2; arm++) {
                double baseA = arm * Math.PI + spin;
                for (int s = 0; s < 18; s++) {
                    float f0 = s / 18f, f1 = (s + 1) / 18f;
                    double a0 = baseA + f0 * 3.1;
                    double a1 = baseA + f1 * 3.1;
                    float r0 = rad * (0.14f + 0.86f * f0);
                    float r1 = rad * (0.14f + 0.86f * f1);
                    Vec3 p0 = center.add(gRight.scale(Math.cos(a0) * r0)).add(gUp.scale(Math.sin(a0) * r0 * tilt));
                    Vec3 p1 = center.add(gRight.scale(Math.cos(a1) * r1)).add(gUp.scale(Math.sin(a1) * r1 * tilt));
                    float fade = (1f - f0 * 0.72f);
                    float hw = rad * (0.095f * (1f - f0 * 0.5f));
                    Vec3 seg = p1.subtract(p0);
                    Vec3 perp = seg.cross(dir);
                    if (perp.lengthSqr() < 1e-6) continue;
                    perp = perp.normalize().scale(hw);
                    int col0 = ScuGeo.argb(Mth.clamp(0.68f * fade * bright, 0f, 0.92f),
                        (int) Mth.lerp(f0, 235, gr), (int) Mth.lerp(f0, 248, gg), 255);
                    int colEdge = ScuGeo.argb(0f, gr, gg, gb);
                    // Soft ribbon segment along the spiral arm
                    ScuGeo.v(pose, vc, (float) (p0.x - perp.x), (float) (p0.y - perp.y), (float) (p0.z - perp.z), 0, 0, colEdge);
                    ScuGeo.v(pose, vc, (float) (p1.x - perp.x), (float) (p1.y - perp.y), (float) (p1.z - perp.z), 1, 0, colEdge);
                    ScuGeo.v(pose, vc, (float) p1.x, (float) p1.y, (float) p1.z, 1, 0.5f, col0);
                    ScuGeo.v(pose, vc, (float) p0.x, (float) p0.y, (float) p0.z, 0, 0.5f, col0);
                    ScuGeo.v(pose, vc, (float) p0.x, (float) p0.y, (float) p0.z, 0, 0.5f, col0);
                    ScuGeo.v(pose, vc, (float) p1.x, (float) p1.y, (float) p1.z, 1, 0.5f, col0);
                    ScuGeo.v(pose, vc, (float) (p1.x + perp.x), (float) (p1.y + perp.y), (float) (p1.z + perp.z), 1, 1, colEdge);
                    ScuGeo.v(pose, vc, (float) (p0.x + perp.x), (float) (p0.y + perp.y), (float) (p0.z + perp.z), 0, 1, colEdge);

                    // Star-cluster knot every 3rd segment
                    if (s % 3 == 1) {
                        float sr = rad * 0.032f;
                        ScuGeo.disc(pose, vc, (float) p0.x, (float) p0.y, (float) p0.z, sr,
                            (float) right.x, (float) right.y, (float) right.z, (float) up.x, (float) up.y, (float) up.z,
                            0, 4, ScuGeo.argb(Mth.clamp(0.88f * fade * bright, 0f, 0.98f), 225, 248, 255));
                    }
                }
            }
        }
    }

    /** Twinkling starfield across the space skybox: significantly more stars visible at night than in the day. */
    static void drawExtraStars(PoseStack.Pose pose, VertexConsumer vc, float R, float time, float day) {
        int count = (int) Mth.lerp(day, 260, 85); // 3x more stars at night!
        float baseA = Mth.lerp(day, 0.95f, 0.52f);
        for (int i = 0; i < count; i++) {
            double yaw = ScuGeo.hash(i * 197L + 13L) * Math.PI * 2.0 + time * 0.0001;
            double pitch = 0.05 + ScuGeo.hash(i * 313L + 7L) * 1.42;
            Vec3 dir = spherical(yaw, pitch);
            Vec3 c = dir.scale(R);
            Vec3 right = dir.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 up = right.cross(dir).normalize();
            float tw = 0.55f + 0.45f * Mth.sin(time * 0.08f + i * 1.7f);
            float alpha = baseA * tw;
            float sz = (0.38f + 0.52f * ScuGeo.hash(i * 41L)) * (R / 130f);
            int r = (i % 5 == 0) ? 160 : (i % 7 == 0 ? 210 : 235);
            int g = (i % 5 == 0) ? 225 : (i % 7 == 0 ? 185 : 245);
            int b = 255;
            ScuGeo.disc(pose, vc, (float) c.x, (float) c.y, (float) c.z, sz,
                (float) right.x, (float) right.y, (float) right.z, (float) up.x, (float) up.y, (float) up.z,
                0, 4, ScuGeo.argb(alpha, r, g, b));
        }
    }

    /** Step 5: Slight blue electric circuit pattern darkened sky shader effect across the upper sky dome. */
    static void drawElectricCircuitSky(PoseStack.Pose pose, VertexConsumer vc, float R, float time, float day) {
        float alphaBase = Mth.lerp(day, 0.14f, 0.22f);
        int rings = 4;
        for (int rIdx = 0; rIdx < rings; rIdx++) {
            double pitch = 0.22 + rIdx * 0.30;
            float y = (float) (Math.sin(pitch) * R);
            float rad = (float) (Math.cos(pitch) * R);
            int segs = 32;
            float rot = time * 0.0012f * (rIdx % 2 == 0 ? 1 : -1);
            for (int i = 0; i < segs; i++) {
                if ((i + rIdx * 3) % 4 == 0) continue; // circuit gap
                double a0 = i * Math.PI * 2.0 / segs + rot;
                double a1 = (i + 0.78) * Math.PI * 2.0 / segs + rot;
                float pulse = 0.65f + 0.35f * Mth.sin(time * 0.08f + i * 0.6f + rIdx);
                int col = ScuGeo.argb(alphaBase * pulse, 45, 185, 255);
                float w = 0.48f * (R / 130f);
                emitHorizontalRibbon(pose, vc, y, rad - w, rad + w, a0, a1, col);
            }
        }
    }

    /** Step 9: Glitchy clouds inside the Simulation with a blue chromatic aberration effect every 2 seconds (40 ticks). */
    static void drawGlitchyClouds(PoseStack.Pose pose, VertexConsumer vc, Vec3 cam, float time, float day) {
        float cloudY = (float) (172.0 - cam.y);
        // Every 2 seconds (40 ticks), trigger a 10-tick blue chromatic aberration glitch burst
        float mod = time % 40f;
        boolean caBurst = mod < 10f;
        float caStrength = caBurst ? (float) Math.sin((mod / 10f) * Math.PI) : 0f;
        float driftX = (time * 0.06f) % 64f;
        float baseAlpha = Mth.lerp(day, 0.36f, 0.56f);

        int grid = 5;
        float cell = 32f;
        long win = (long) Math.floor(time / 40f);
        for (int gx = -grid; gx <= grid; gx++) {
            for (int gz = -grid; gz <= grid; gz++) {
                float h = ScuGeo.hash(gx * 97L + gz * 313L + 17L);
                if (h < 0.40f) continue; // ~60% sky cloud coverage
                float cx = gx * cell + driftX - (float) (cam.x % cell);
                float cz = gz * cell - (float) (cam.z % cell);
                float w = 9f + h * 13f;
                float d = 6f + ScuGeo.hash(gx * 53L + gz * 19L) * 9f;
                float distFade = Mth.clamp(1.0f - (float) Math.hypot(cx, cz) / (grid * cell * 1.15f), 0f, 1f);
                if (distFade <= 0.02f) continue;

                float jx = caBurst ? (ScuGeo.hash(win * 13 + gx * 7 + gz) - 0.5f) * 4.5f * caStrength : 0f;
                // Main tech-blue cloud slab
                emitCloudQuad(pose, vc, cx + jx, cloudY, cz, w, d,
                    ScuGeo.argb(baseAlpha * distFade, 85, 155, 225));

                // Prominent blue chromatic aberration fringes every 2 seconds!
                if (caBurst && caStrength > 0.04f) {
                    float split = 3.2f * caStrength;
                    emitCloudQuad(pose, vc, cx + jx + split, cloudY + 0.18f, cz, w * 1.04f, d,
                        ScuGeo.argb(0.75f * caStrength * distFade, 35, 235, 255)); // bright electric cyan fringe
                    emitCloudQuad(pose, vc, cx + jx - split, cloudY - 0.18f, cz + split * 0.35f, w * 1.04f, d,
                        ScuGeo.argb(0.65f * caStrength * distFade, 45, 85, 255));  // deep cobalt-blue fringe
                    // Digital glitch tear strip across cloud
                    emitCloudQuad(pose, vc, cx + jx + split * 1.4f, cloudY + 0.25f, cz, w * 0.85f, d * 0.22f,
                        ScuGeo.argb(0.80f * caStrength * distFade, 180, 245, 255));
                }
            }
        }
    }

    static void emitSoftEllipse(PoseStack.Pose pose, VertexConsumer vc, Vec3 c, Vec3 right, Vec3 up, float rx, float ry, int segs, int centerCol, int edgeCol) {
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2.0 * i / segs, a1 = Math.PI * 2.0 * (i + 1) / segs;
            Vec3 p0 = c.add(right.scale(Math.cos(a0) * rx)).add(up.scale(Math.sin(a0) * ry));
            Vec3 p1 = c.add(right.scale(Math.cos(a1) * rx)).add(up.scale(Math.sin(a1) * ry));
            ScuGeo.v(pose, vc, (float) c.x, (float) c.y, (float) c.z, 0.5f, 0.5f, centerCol);
            ScuGeo.v(pose, vc, (float) c.x, (float) c.y, (float) c.z, 0.5f, 0.5f, centerCol);
            ScuGeo.v(pose, vc, (float) p1.x, (float) p1.y, (float) p1.z, 1, 1, edgeCol);
            ScuGeo.v(pose, vc, (float) p0.x, (float) p0.y, (float) p0.z, 0, 1, edgeCol);
        }
    }

    static void emitCloudQuad(PoseStack.Pose pose, VertexConsumer vc, float cx, float y, float cz, float hw, float hd, int col) {
        ScuGeo.v(pose, vc, cx - hw, y, cz - hd, 0, 0, col);
        ScuGeo.v(pose, vc, cx + hw, y, cz - hd, 1, 0, col);
        ScuGeo.v(pose, vc, cx + hw, y, cz + hd, 1, 1, col);
        ScuGeo.v(pose, vc, cx - hw, y, cz + hd, 0, 1, col);
    }

    static void emitHorizontalRibbon(PoseStack.Pose pose, VertexConsumer vc, float y, float rIn, float rOut, double a0, double a1, int col) {
        float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
        float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
        ScuGeo.v(pose, vc, c0 * rIn,  y, s0 * rIn,  0, 0, col);
        ScuGeo.v(pose, vc, c0 * rOut, y, s0 * rOut, 1, 0, col);
        ScuGeo.v(pose, vc, c1 * rOut, y, s1 * rOut, 1, 1, col);
        ScuGeo.v(pose, vc, c1 * rIn,  y, s1 * rIn,  0, 1, col);
    }

    static Vec3 spherical(double yaw, double pitch) {
        double cp = Math.cos(pitch);
        return new Vec3(Math.cos(yaw) * cp, Math.sin(pitch), Math.sin(yaw) * cp);
    }

    private SimulationSkyVfx() {}
}
