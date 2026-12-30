package com.noctra.zuckerwars.client.airship;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.client.scu.ScuGeo;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update11 Step 1: Iris-hooked GPU shader VFX for SCU Airship: Galleon (zero vanilla particles):
 * Two-pass rendering (TRANSLUCENT scuWhite / Iris BEACON_BEAM + ADDITIVE energy / Iris EMISSIVE_ENTITIES)
 * so dark smoke, roaring fires, cascading sparks, stern thrust plumes, and crimson alarm strobes
 * are unmistakable both with shaders OFF and with Complementary Shaders ON.
 */
public final class AirshipVfxClient {
    private static final int[] SMOKE_DARK  = { 28, 30, 36 };
    private static final int[] SMOKE_MID   = { 58, 62, 70 };
    private static final int[] FIRE_DEEP   = { 235, 64, 12 };
    private static final int[] FIRE_OUTER  = { 255, 132, 24 };
    private static final int[] FIRE_CORE   = { 255, 232, 110 };
    private static final int[] SPARK_CYAN  = { 90, 224, 255 };
    private static final int[] SPARK_GOLD  = { 255, 206, 86 };
    private static final int[] THRUST_BLUE = { 36, 172, 255 };
    private static final int[] THRUST_CORE = { 130, 238, 255 };
    private static final int[] THRUST_GOLD = { 255, 168, 48 };
    private static final int[] ALARM_DEEP  = { 215, 18, 18 };
    private static final int[] ALARM_RED   = { 255, 42, 42 };

    // t61u: damage smoke/fire/sparks moved down to the lower decks (hull sides of the lower floor Y 2..5 and the keel),
    // drifting outward away from the hull, with a short rise so the upper deck (Y=8) stays visible.
    private static final Vec3[] DAMAGE_NODES = {
        new Vec3(-5.3,  3.2, -10.0),
        new Vec3( 5.3,  3.4,   2.0),
        new Vec3(-4.9,  2.6,  13.0),
        new Vec3( 4.9,  2.6,  13.0),
        new Vec3( 0.0,  1.2,  15.5),
        new Vec3(-5.3,  2.8,  -2.5),
        new Vec3( 5.3,  3.0, -12.0),
        new Vec3( 0.0,  0.8,  -6.0)
    };

    private static final Vec3[] THRUST_NOZZLES = {
        new Vec3(-4.80, 5.4, 17.5),
        new Vec3( 4.80, 5.4, 17.5),
        new Vec3( 0.00, 4.8, 17.6)
    };

    public static void onSubmit(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
        float time = (level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) * 0.05f;
        PoseStack pose = event.getPoseStack();
        var collector = event.getSubmitNodeCollector();

        boolean anyActive = false;
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof AirshipEntity ship && ship.distanceToSqr(cam) <= 384.0 * 384.0) {
                if (ship.getDamageTier() > 0 || Math.abs(ship.getThrottle()) >= 0.03f || ship.isAlarmActive() || ship.isCrashing()) {
                    anyActive = true;
                    break;
                }
            }
        }
        if (!anyActive) return;

        // PASS 1: TRANSLUCENT (VfxRenderTypes.scuWhite -> Iris BEACON_BEAM)
        // Required so dark billowing smoke actually darkens & outer fire/thrust/strobe volumes read vividly under shaders!
        VfxRenderTypes.submit(collector, pose, VfxRenderTypes.scu(VfxRenderTypes.ScuTex.WHITE), (entry, vc) -> {
            for (Entity e : level.entitiesForRendering()) {
                if (!(e instanceof AirshipEntity ship)) continue;
                if (ship.distanceToSqr(cam) > 384.0 * 384.0) continue;

                int dmgTier = ship.getDamageTier();
                float throttle = Math.abs(ship.getThrottle());
                boolean alarm = ship.isAlarmActive();

                // 1a. Towering billowing dark smoke + rich outer flames
                if (dmgTier >= 1) {
                    int nodeCount = Math.min(DAMAGE_NODES.length, dmgTier == 1 ? 3 : (dmgTier == 2 ? 6 : 8));
                    for (int n = 0; n < nodeCount; n++) {
                        Vec3 wp = ship.localToWorld(DAMAGE_NODES[n]).subtract(cam);
                        int puffs = 4 + dmgTier * 2;
                        for (int p = 0; p < puffs; p++) {
                            float phase = (time * 0.75f + n * 0.31f + p / (float) puffs) % 1.0f;
                            float rise = 0.4f + phase * (2.2f + dmgTier * 0.6f); // t61u: short rise, stays below the upper deck
                            float outward = DAMAGE_NODES[n].x < -0.5 ? -1f : (DAMAGE_NODES[n].x > 0.5 ? 1f : 0f);
                            float driftX = outward * phase * 3.2f + Mth.sin(time * 1.9f + n * 1.7f + p) * (0.9f + phase * 0.8f);
                            float driftZ = Mth.cos(time * 1.6f + n * 2.1f + p) * (1.4f + phase * 1.6f);
                            float r = 1.1f + phase * (1.8f + dmgTier * 0.65f);
                            float alpha = (1.0f - phase * 0.85f) * (0.58f + dmgTier * 0.11f);
                            int[] col = (p % 2 == 0) ? SMOKE_DARK : SMOKE_MID;
                            sphere(vc, entry, wp.add(driftX, rise, driftZ), r, 8, 6, col, alpha);
                        }
                        if (dmgTier >= 2) {
                            float flicker = 0.88f + 0.28f * Mth.sin(time * 15.0f + n * 2.9f);
                            float fR = (1.35f + (dmgTier - 2) * 0.75f) * flicker;
                            sphere(vc, entry, wp.add(0, 1.3, 0), fR * 1.45f, 8, 6, FIRE_DEEP, 0.82f);
                            sphere(vc, entry, wp.add(0, 2.2, 0), fR * 1.05f, 8, 6, FIRE_OUTER, 0.88f);
                            // Rising flame tongue
                            beam(vc, entry, wp.add(0, 0.6, 0), wp.add(Mth.sin(time * 11f + n) * 0.6, 2.8 + fR * 1.6, Mth.cos(time * 10f + n) * 0.6), fR * 0.65f, FIRE_OUTER, 0.78f);
                        }
                    }
                }

                // 2a. Dramatic stern thrust exhaust cones & slipstream rings (translucent body)
                if (throttle >= 0.03f) {
                    float tVis = Math.max(0.35f, throttle);
                    Vec3 aftDir = ship.rotateLocalOffset(new Vec3(0, 0, 1)).normalize();
                    for (int i = 0; i < THRUST_NOZZLES.length; i++) {
                        float scale = (i == 2) ? 1.15f : 1.0f;
                        Vec3 nozzle = ship.localToWorld(THRUST_NOZZLES[i]).subtract(cam);
                        double plumeLen = (7.5 + tVis * 14.5) * scale;
                        float pulse = 0.9f + 0.18f * Mth.sin(time * 20.0f + i * 2.1f);
                        // Outer golden-orange steampunk afterburner sheath
                        taperedBeam(vc, entry, nozzle, nozzle.add(aftDir.scale(plumeLen * 0.82)), 1.55f * scale * pulse, 0.35f * scale, THRUST_GOLD, 0.72f);
                        // Vivid electric blue plasma jet sheath
                        taperedBeam(vc, entry, nozzle, nozzle.add(aftDir.scale(plumeLen)), 1.15f * scale * pulse, 0.22f * scale, THRUST_BLUE, 0.86f);
                        // Expanding slipstream thrust rings streaming aft
                        int rings = ship.isBoosting() ? 8 : 5;
                        for (int rIdx = 0; rIdx < rings; rIdx++) {
                            float rp = (time * (2.2f + tVis * 2.6f) * (ship.isBoosting() ? 1.5f : 1.0f) + rIdx * (ship.isBoosting() ? 0.125f : 0.20f)) % 1.0f;
                            Vec3 rc = nozzle.add(aftDir.scale(rp * plumeLen * 1.15));
                            float rad = (1.1f + rp * 2.4f) * scale;
                            ring3d(vc, entry, rc, aftDir, rad, rad + 0.32f, 12, THRUST_BLUE, (1.0f - rp) * 0.78f);
                        }
                    }
                }

                // 2.5a. update15: Crashing & falling-apart breakup VFX (flying hull debris + explosions + smoke)
                if (ship.isCrashing()) {
                    float prog = Math.min(1.0f, ship.getCrashTicks() / 120.0f);
                    int[] DEBRIS_DARK = { 12, 22, 46 };
                    int[] DEBRIS_BLUE = { 24, 52, 108 };
                    for (int d = 0; d < 14; d++) {
                        float dPhase = (time * 0.9f + d * 0.17f) % 1.0f;
                        double ang = d * 2.39996 + time * 0.6;
                        double spread = (3.5 + prog * 11.0) * dPhase;
                        double localZ = ((d % 7) - 3) * 4.5;
                        Vec3 base = ship.localToWorld(new Vec3(0.0, 5.0 + (d % 3) * 2.8, localZ)).subtract(cam);
                        Vec3 pos = base.add(Math.cos(ang) * spread, 2.5 * dPhase - 5.5 * dPhase * dPhase, Math.sin(ang) * spread);
                        float rad = (1.1f + (d % 3) * 0.45f) * (1.0f - dPhase * 0.45f);
                        sphere(vc, entry, pos, rad, 6, 4, (d % 2 == 0) ? DEBRIS_DARK : DEBRIS_BLUE, 0.92f * (1.0f - dPhase * 0.6f));
                        // Smoke trail behind breaking hull chunks
                        sphere(vc, entry, pos.add(0, 0.8, 0), rad * 1.45f, 6, 4, SMOKE_DARK, 0.65f * (1.0f - dPhase * 0.8f));
                    }
                    // Rolling hull breakup fireballs
                    for (int f = 0; f < 5; f++) {
                        float fp = (time * 1.4f + f * 0.21f) % 1.0f;
                        Vec3 fPos = ship.localToWorld(new Vec3((f % 2 == 0 ? -3.8 : 3.8), 4.5 + (f % 3) * 2.2, (f - 2) * 6.5)).subtract(cam);
                        float fRad = 2.4f + fp * 4.2f;
                        sphere(vc, entry, fPos, fRad, 8, 6, FIRE_DEEP, (1.0f - fp) * 0.88f);
                        sphere(vc, entry, fPos.add(0, 1.2, 0), fRad * 0.72f, 8, 6, FIRE_OUTER, (1.0f - fp) * 0.92f);
                    }
                }

                // 3a. Crimson alarm strobe cones & beacon housings
                if (alarm) {
                    float strobe = 0.55f + 0.45f * Math.abs(Mth.sin(time * 6.5f));
                    Vec3 mast = ship.localToWorld(new Vec3(0.0, 17.5, 9.2)).subtract(cam);
                    sphere(vc, entry, mast, 1.85f + strobe * 0.75f, 10, 8, ALARM_DEEP, 0.85f);
                    double ang = time * 4.5;
                    Vec3 dir1 = new Vec3(Math.cos(ang), -0.15, Math.sin(ang)).normalize();
                    Vec3 dir2 = new Vec3(-Math.cos(ang), -0.15, -Math.sin(ang)).normalize();
                    taperedBeam(vc, entry, mast, mast.add(dir1.scale(20.0)), 0.75f, 2.4f, ALARM_RED, strobe * 0.68f);
                    taperedBeam(vc, entry, mast, mast.add(dir2.scale(20.0)), 0.75f, 2.4f, ALARM_RED, strobe * 0.68f);
                }
            }
        });

        // PASS 2: ADDITIVE EMISSIVE (VfxRenderTypes.energy -> Iris EMISSIVE_ENTITIES)
        VfxRenderTypes.submit(collector, pose, VfxRenderTypes.energy(), (entry, vc) -> {
            for (Entity e : level.entitiesForRendering()) {
                if (!(e instanceof AirshipEntity ship)) continue;
                if (ship.distanceToSqr(cam) > 384.0 * 384.0) continue;

                int dmgTier = ship.getDamageTier();
                float throttle = Math.abs(ship.getThrottle());
                boolean alarm = ship.isAlarmActive();

                // 0b. update15: Crashing glowing cyan circuit overload arcs & white-hot breakup cores
                if (ship.isCrashing()) {
                    for (int a = 0; a < 8; a++) {
                        double localZ = (a - 3.5) * 4.2;
                        Vec3 start = ship.localToWorld(new Vec3((a % 2 == 0 ? -4.2 : 4.2), 4.0 + (a % 3) * 2.5, localZ)).subtract(cam);
                        Vec3 end = start.add(Mth.sin(time * 19f + a * 2.1f) * 5.0, Mth.cos(time * 17f + a) * 4.0, Mth.sin(time * 15f + a * 3.3f) * 5.0);
                        beam(vc, entry, start, end, 0.32f, SPARK_CYAN, 0.95f);
                        sphere(vc, entry, start, 1.4f + 0.5f * Math.abs(Mth.sin(time * 14f + a)), 6, 4, FIRE_CORE, 0.88f);
                    }
                }

                // 1b. Bright fire cores & cascading electrical sparks
                if (dmgTier >= 1) {
                    int nodeCount = Math.min(DAMAGE_NODES.length, dmgTier == 1 ? 3 : (dmgTier == 2 ? 6 : 8));
                    for (int n = 0; n < nodeCount; n++) {
                        Vec3 wp = ship.localToWorld(DAMAGE_NODES[n]).subtract(cam);
                        if (dmgTier >= 2) {
                            float flicker = 0.85f + 0.3f * Mth.sin(time * 16.0f + n * 3.1f);
                            float fR = (0.95f + (dmgTier - 2) * 0.55f) * flicker;
                            sphere(vc, entry, wp.add(0, 1.4, 0), fR, 8, 6, FIRE_CORE, 0.82f);
                        }
                        int sparks = dmgTier >= 3 ? 6 : (dmgTier == 2 ? 3 : 2);
                        for (int s = 0; s < sparks; s++) {
                            float sp = (time * 3.8f + n * 0.43f + s * 0.29f) % 1.0f;
                            Vec3 a = wp.add(Mth.sin(s * 2.3f + time * 7f) * 1.1, 0.8, Mth.cos(s * 2.3f + time * 7f) * 1.1);
                            Vec3 mid = a.add(Mth.cos(s * 4.1f + time * 11f) * (1.8 + sp * 1.5), 1.6 * (1.0 - sp * 0.5), Mth.sin(s * 3.7f + time * 10f) * (1.8 + sp * 1.5));
                            Vec3 b = mid.add(Mth.sin(s * 5.2f + time * 13f) * 1.5, -1.2 * sp, Mth.cos(s * 4.9f + time * 12f) * 1.5);
                            int[] sc = (s % 2 == 0) ? SPARK_CYAN : SPARK_GOLD;
                            beam(vc, entry, a, mid, 0.18f, sc, (1.0f - sp * 0.6f) * 0.92f);
                            beam(vc, entry, mid, b, 0.12f, sc, (1.0f - sp * 0.7f) * 0.85f);
                        }
                    }
                }

                // 2b. Bright hot cyan core jets inside stern thrust plumes
                if (throttle >= 0.03f) {
                    float tVis = Math.max(0.35f, throttle);
                    Vec3 aftDir = ship.rotateLocalOffset(new Vec3(0, 0, 1)).normalize();
                    for (int i = 0; i < THRUST_NOZZLES.length; i++) {
                        float scale = (i == 2) ? 1.15f : 1.0f;
                        Vec3 nozzle = ship.localToWorld(THRUST_NOZZLES[i]).subtract(cam);
                        double plumeLen = (6.0 + tVis * 11.5) * scale;
                        float pulse = 0.9f + 0.18f * Mth.sin(time * 22.0f + i * 2.1f);
                        sphere(vc, entry, nozzle, 1.35f * scale * pulse, 10, 6, THRUST_CORE, 0.88f);
                        taperedBeam(vc, entry, nozzle, nozzle.add(aftDir.scale(plumeLen)), 0.72f * scale * pulse, 0.12f * scale, THRUST_CORE, 0.88f);
                    }
                }

                // 3b. Blazing red alarm mast core
                if (alarm) {
                    float strobe = 0.55f + 0.45f * Math.abs(Mth.sin(time * 6.5f));
                    Vec3 mast = ship.localToWorld(new Vec3(0.0, 17.5, 9.2)).subtract(cam);
                    sphere(vc, entry, mast, 1.15f + strobe * 0.55f, 10, 8, ALARM_RED, strobe * 0.95f);
                }
            }
        });
    }

    public static void sphere(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose entry, Vec3 c, float r, int segs, int rings, int[] rgb, float alpha) {
        int col = ScuGeo.argb(alpha, rgb[0], rgb[1], rgb[2]);
        for (int i = 0; i < rings; i++) {
            double phi0 = Math.PI * i / rings;
            double phi1 = Math.PI * (i + 1) / rings;
            float y0 = (float) (c.y + r * Math.cos(phi0));
            float y1 = (float) (c.y + r * Math.cos(phi1));
            float r0 = (float) (r * Math.sin(phi0));
            float r1 = (float) (r * Math.sin(phi1));
            for (int j = 0; j < segs; j++) {
                double th0 = 2.0 * Math.PI * j / segs;
                double th1 = 2.0 * Math.PI * (j + 1) / segs;
                float c0 = (float) Math.cos(th0), s0 = (float) Math.sin(th0);
                float c1 = (float) Math.cos(th1), s1 = (float) Math.sin(th1);
                ScuGeo.v(entry, vc, (float) c.x + r0 * c0, y0, (float) c.z + r0 * s0, 0f, 0f, col);
                ScuGeo.v(entry, vc, (float) c.x + r1 * c0, y1, (float) c.z + r1 * s0, 0f, 1f, col);
                ScuGeo.v(entry, vc, (float) c.x + r1 * c1, y1, (float) c.z + r1 * s1, 1f, 1f, col);
                ScuGeo.v(entry, vc, (float) c.x + r0 * c1, y0, (float) c.z + r0 * s1, 1f, 0f, col);
            }
        }
    }

    public static void beam(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose entry, Vec3 a, Vec3 b, float r, int[] rgb, float alpha) {
        taperedBeam(vc, entry, a, b, r, r, rgb, alpha);
    }

    public static void taperedBeam(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose entry, Vec3 a, Vec3 b, float rA, float rB, int[] rgb, float alpha) {
        Vec3 d = b.subtract(a);
        if (d.lengthSqr() < 1e-6) return;
        Vec3 dir = d.normalize();
        Vec3 up = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = dir.cross(up).normalize();
        Vec3 v = dir.cross(u).normalize();
        int col = ScuGeo.argb(alpha, rgb[0], rgb[1], rgb[2]);
        quad(vc, entry, a.subtract(u.scale(rA)), b.subtract(u.scale(rB)), b.add(u.scale(rB)), a.add(u.scale(rA)), col);
        quad(vc, entry, a.subtract(v.scale(rA)), b.subtract(v.scale(rB)), b.add(v.scale(rB)), a.add(v.scale(rA)), col);
    }

    public static void ring3d(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose entry, Vec3 c, Vec3 axis, float rIn, float rOut, int segs, int[] rgb, float alpha) {
        Vec3 up = Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = axis.cross(up).normalize();
        Vec3 v = axis.cross(u).normalize();
        int col = ScuGeo.argb(alpha, rgb[0], rgb[1], rgb[2]);
        for (int i = 0; i < segs; i++) {
            double a0 = 2.0 * Math.PI * i / segs;
            double a1 = 2.0 * Math.PI * (i + 1) / segs;
            Vec3 d0 = u.scale(Math.cos(a0)).add(v.scale(Math.sin(a0)));
            Vec3 d1 = u.scale(Math.cos(a1)).add(v.scale(Math.sin(a1)));
            quad(vc, entry, c.add(d0.scale(rIn)), c.add(d1.scale(rIn)), c.add(d1.scale(rOut)), c.add(d0.scale(rOut)), col);
        }
    }

    private static void quad(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose entry, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int col) {
        ScuGeo.v(entry, vc, (float) p0.x, (float) p0.y, (float) p0.z, 0f, 0f, col);
        ScuGeo.v(entry, vc, (float) p1.x, (float) p1.y, (float) p1.z, 0f, 1f, col);
        ScuGeo.v(entry, vc, (float) p2.x, (float) p2.y, (float) p2.z, 1f, 1f, col);
        ScuGeo.v(entry, vc, (float) p3.x, (float) p3.y, (float) p3.z, 1f, 0f, col);
    }

    private AirshipVfxClient() {}
}
