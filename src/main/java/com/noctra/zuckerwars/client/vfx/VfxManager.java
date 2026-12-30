package com.noctra.zuckerwars.client.vfx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.client.admiral.LocatorCache;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralState;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgGrandAdmiral;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.network.VfxPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * Phase A item 1: every boss effect is drawn as additive GPU geometry (strips, rings, glows) through {@link VfxRenderTypes#energy()}
 * instead of vanilla particles. Server one-shots arrive as {@link VfxPayload}; animation particle keyframes become local one-shots
 * anchored to the vfx_* bones (falling back to the GeckoLib locators, then the body). Persistent effects (thrusters while flying,
 * P3 chest core and hand glow) are drawn every frame the boss was rendered. Client thread only; every draw is guarded.
 */
public final class VfxManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int MAX_FX = 512;
    static final Vec3 UP = new Vec3(0, 1, 0);

    enum Shape { SLASH, RING, BEAM, MACH, FLASH, RUNES, BLINK_OUT, BLINK_IN, BURST, PULSE, SPARKS, DASH_LINE, STREAK, GLOW, SHARDS, ARCS, TURRET_PLACE, DRAGON_BREATH, LIGHTNING_CHARGE, PHASE4_CHARGE, PHASE4_LASER, ZCUBE_EXPLOSION }

    static final class Fx {
        Shape shape; Vec3 pos; Vec3 dir; int entityId; Vec3 offset; int phase; int age; int dur; float scale; long seed;
    }

    /** Last render info per boss entity id (written by the renderer, read by the persistent effects). */
    static final class BossInfo { int phase; boolean flying; int state; float bodyYaw; float speed; long frame; long tick; boolean p3Glow; }

    private static final List<Fx> FX = new ArrayList<>();
    private static final Map<Integer, BossInfo> BOSSES = new HashMap<>();
    /** update3: Zuckerborg Cube aura (centre, half size, stage) per entity id, written by the cube renderer. */
    static final class CubeInfo { int id; Vec3 centre; float half; int stage; long frame; long tick; }
    private static final Map<Integer, CubeInfo> CUBES = new HashMap<>();
    static final int[] CUBE_BLUE = {0x7F, 0xD8, 0xFF}, CUBE_HOT = {0xDF, 0xF6, 0xFF};
    private static float animTime;
    private static long frame;
    /** Client ticks (vanilla path recency; render frames are not reliable under shader packs). */
    static long ticks;
    private static boolean warned;

    // ---------------------------------------------------------------- input

    public static void onPayload(VfxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Shape s = switch (VfxKind.of(p.kind())) {
            case SLASH -> Shape.SLASH;
            case SHOCKWAVE -> Shape.RING;
            case BEAM -> Shape.BEAM;
            case MACH_CONE -> Shape.MACH;
            case IMPACT_FLASH, BOLT_HIT -> Shape.FLASH;
            case PORTAL_RUNES -> Shape.RUNES;
            case TELEPORT_OUT -> Shape.BLINK_OUT;
            case TELEPORT_IN -> Shape.BLINK_IN;
            case P3_BURST, DEATH_BURST -> Shape.BURST;
            case REGEN_PULSE -> Shape.PULSE;
            case STAGGER_SPARK -> Shape.SPARKS;
            case CHARGE_LINE -> Shape.DASH_LINE;
            case SWOOP_STREAK -> Shape.STREAK;
            case CUBE_SHATTER -> Shape.SHARDS;
            case EMP_ARC -> Shape.ARCS;
            case TURRET_PLACE -> Shape.TURRET_PLACE;
            case DRAGON_BREATH -> Shape.DRAGON_BREATH;
            case LIGHTNING_CHARGE -> Shape.LIGHTNING_CHARGE;
            case PHASE4_CHARGE -> Shape.PHASE4_CHARGE;
            case PHASE4_LASER -> Shape.PHASE4_LASER;
            case ZCUBE_EXPLOSION -> Shape.ZCUBE_EXPLOSION;
        };
        Vec3 pos = new Vec3(p.x(), p.y(), p.z());
        if (!Double.isFinite(pos.x) || !Double.isFinite(pos.y) || !Double.isFinite(pos.z)) return;
        // update3 cube: shatter at the vfx_core bone, ground rings at vfx_impact (when the renderer has seen them)
        if (s == Shape.SHARDS || (s == Shape.RING && CUBES.containsKey(p.entityId()))) {
            Vec3 b = LocatorCache.get(p.entityId(), s == Shape.SHARDS ? "vfx_core" : "vfx_impact");
            if (b != null && b.distanceToSqr(pos) < 64) pos = s == Shape.RING ? b.add(0, 0.1, 0) : b;
        }
        Vec3 dir = new Vec3(p.dx(), p.dy(), p.dz());
        if (!Double.isFinite(dir.x + dir.y + dir.z)) dir = Vec3.ZERO;
        boolean anchored = s == Shape.MACH || s == Shape.PULSE || s == Shape.BURST || s == Shape.SPARKS || s == Shape.ARCS || s == Shape.PHASE4_CHARGE;
        add(s, pos, dir, anchored ? p.entityId() : -1, p.phase(), Mth.clamp(p.duration(), 1, 200), Mth.clamp(p.scale(), 0.05f, 32f));
    }

    static void add(Shape shape, Vec3 pos, Vec3 dir, int entityId, int phase, int dur, float scale) {
        if (VfxRenderTypes.mode() == com.noctra.zuckerwars.vfx.VfxMode.VANILLA) {
            VanillaVfx.enqueue(shape, pos, dir, phase, dur, scale); // spawned from the next client tick, never from a render callback
            return;
        }
        if (FX.size() >= MAX_FX) FX.remove(0);
        Fx f = new Fx();
        f.shape = shape; f.pos = pos; f.dir = dir; f.entityId = entityId; f.phase = phase; f.dur = dur; f.scale = scale;
        f.seed = pos.hashCode() * 31L + FX.size();
        Minecraft mc = Minecraft.getInstance();
        Entity e = entityId >= 0 && mc.level != null ? mc.level.getEntity(entityId) : null;
        f.offset = e == null ? null : (pos.distanceToSqr(e.position()) > 25.0 ? new Vec3(0, e.getBbHeight() * 0.55, 0) : pos.subtract(e.position()));
        FX.add(f);
    }

    /** Animation particle keyframe (replaces the old vanilla particle spawn). */
    public static void keyframe(ZuckerborgGrandAdmiral boss, String effect, String locator) {
        String n = effect == null ? "" : effect.toLowerCase(java.util.Locale.ROOT);
        Vec3 at = anchor(boss, locator);
        int ph = boss.syncedPhase();
        Vec3 vel = boss.getDeltaMovement();
        if (n.contains("laser_beam") || n.contains("muzzle")) add(Shape.FLASH, at, Vec3.ZERO, -1, ph, 6, 0.5f);
        else if (n.contains("shockwave") || n.contains("dust_ring") || n.contains("ground_crack"))
            add(Shape.RING, new Vec3(at.x, n.contains("air_") ? at.y : boss.getY() + 0.1, at.z), UP, -1, ph, 14, n.contains("small") ? 1.5f : 3.0f);
        else if (n.contains("lightning") || n.contains("electric") || n.contains("spark") || n.contains("arc") || n.contains("crackle") || n.contains("debris"))
            add(Shape.SPARKS, at, Vec3.ZERO, -1, ph, 8, n.contains("burst") || n.contains("bolt") ? 1.2f : 0.6f);
        else if (n.contains("trail") || n.contains("streak") || n.contains("afterimage") || n.contains("whiff") || n.contains("swoosh") || n.contains("motes"))
            add(Shape.STREAK, at, vel.lengthSqr() > 1.0E-4 ? vel.normalize() : boss.getLookAngle(), -1, ph, 8, 0.5f);
        else if (n.contains("aura") || n.contains("glow") || n.contains("charge") || n.contains("core") || n.contains("flare") || n.contains("ignite"))
            add(Shape.GLOW, at, Vec3.ZERO, -1, ph, n.contains("burst") ? 12 : 8, n.contains("eye") ? 0.15f : n.contains("aura") ? 1.0f : 0.4f);
        else add(Shape.FLASH, at, Vec3.ZERO, -1, ph, 5, 0.3f);
    }

    static String vfxBoneFor(String locator) {
        if (locator == null) return "vfx_chest_core";
        return switch (locator) {
            case "fist_right", "laser_muzzle_right" -> "vfx_hand_right";
            case "fist_left", "laser_muzzle_left" -> "vfx_hand_left";
            case "foot_right" -> "vfx_foot_right";
            case "foot_left" -> "vfx_foot_left";
            case "aura_center" -> "vfx_chest_core";
            default -> null;
        };
    }

    static Vec3 anchor(ZuckerborgGrandAdmiral boss, String locator) {
        Vec3 body = boss.position().add(0, boss.getBbHeight() * 0.55, 0);
        Vec3 p = null;
        if (locator != null && (locator.startsWith("laser_muzzle") || locator.startsWith("eye") || "ground_impact".equals(locator)))
            p = LocatorCache.get(boss.getId(), locator);
        if (p == null) { String b = vfxBoneFor(locator); if (b != null) p = LocatorCache.get(boss.getId(), b); }
        if (p == null && "trail_origin".equals(locator)) p = thrusterMid(boss.getId(), boss.yBodyRot);
        if (p == null) p = LocatorCache.get(boss.getId(), locator);
        return p != null && p.distanceToSqr(boss.position()) < 100 ? p : body;
    }

    static Vec3 forward(float yawDeg) {
        float r = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    /** The thruster bones sit at the cape: push the emitter 0.35 blocks behind the body. */
    static Vec3 thruster(int id, String bone, float bodyYaw) {
        Vec3 p = LocatorCache.get(id, bone);
        return p == null ? null : p.subtract(forward(bodyYaw).scale(0.35));
    }

    static Vec3 thrusterMid(int id, float bodyYaw) {
        Vec3 a = thruster(id, "vfx_back_thruster_left", bodyYaw), b = thruster(id, "vfx_back_thruster_right", bodyYaw);
        return a == null || b == null ? null : a.add(b).scale(0.5);
    }

    /** Called by the boss renderer each time it extracts the boss. */
    public static void seen(ZuckerborgGrandAdmiral boss) {
        BossInfo i = BOSSES.computeIfAbsent(boss.getId(), k -> new BossInfo());
        i.phase = boss.syncedPhase();
        i.flying = boss.syncedFlying();
        AdmiralState st = boss.syncedState();
        i.state = st.ordinal();
        i.p3Glow = i.phase >= 3 || st == AdmiralState.PHASE3_TRANSITION;
        i.bodyYaw = boss.yBodyRot;
        i.speed = (float) boss.getDeltaMovement().length();
        i.frame = frame;
        i.tick = ticks;
    }

    /** update3: called by the cube renderer each time it extracts the cube. */
    public static void seenCube(int id, Vec3 centre, float half, int stage) {
        CubeInfo i = CUBES.computeIfAbsent(id, k -> new CubeInfo());
        i.id = id; i.centre = centre; i.half = half; i.stage = stage; i.frame = frame; i.tick = ticks;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) { if (mc.level == null) clear(); return; }
        for (Iterator<Fx> it = FX.iterator(); it.hasNext();) {
            Fx f = it.next();
            if (++f.age > f.dur) it.remove();
        }
        BOSSES.values().removeIf(b -> frame - b.frame > 200);
        CUBES.values().removeIf(b -> frame - b.frame > 200);
        ticks++;
        if (VfxRenderTypes.mode() == com.noctra.zuckerwars.vfx.VfxMode.VANILLA) {
            try {
                // refresh from the entities themselves (no dependency on render callbacks a shader pack may skip)
                Vec3 me = mc.player == null ? null : mc.player.position();
                for (Entity en : mc.level.entitiesForRendering()) {
                    if (me != null && en.distanceToSqr(me) > 160 * 160) continue;
                    if (en instanceof ZuckerborgGrandAdmiral boss) seen(boss);
                    else if (en instanceof com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube c)
                        seenCube(c.getId(), c.position().add(0, com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube.SIZE / 2, 0), com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube.SIZE / 2, c.stage());
                }
                VanillaVfx.tick(BOSSES, CUBES, ticks);
            } catch (Throwable t) { warnOnce(t); }
        } else VanillaVfx.clearPending();
    }

    public static void clear() {
        FX.clear();
        BOSSES.clear();
        CUBES.clear();
    }

    // ---------------------------------------------------------------- drawing

    public static void onSubmit(SubmitCustomGeometryEvent e) {
        frame++;
        if (VfxRenderTypes.mode() != com.noctra.zuckerwars.vfx.VfxMode.GPU) { FX.clear(); return; } // vanilla particles instead (VanillaVfx, client tick)
        if (FX.isEmpty() && BOSSES.isEmpty() && CUBES.isEmpty() && !com.noctra.zuckerwars.client.propulsion.PropulsionClient.any() && !!com.noctra.zuckerwars.client.propulsion.PropulsionClient.gliding(0f).isEmpty()) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            List<Fx> snapshot = new ArrayList<>(FX);
            List<Map.Entry<Integer, BossInfo>> bosses = new ArrayList<>();
            for (Map.Entry<Integer, BossInfo> b : BOSSES.entrySet()) if (frame - b.getValue().frame <= 2) bosses.add(b);
            List<CubeInfo> cubes = new ArrayList<>();
            for (CubeInfo ci : CUBES.values()) if (frame - ci.frame <= 2 && ci.centre != null) cubes.add(ci);
            animTime = (mc.level.getGameTime() % 24000L) + pt;
            List<net.minecraft.world.entity.player.Player> flames = com.noctra.zuckerwars.client.propulsion.PropulsionClient.gliding(pt);
            // resolve anchors now (entity lookups on the client thread)
            Map<Fx, Vec3> anchored = new HashMap<>();
            for (Fx f : snapshot) {
                if (f.offset == null || f.entityId < 0) continue;
                Entity en = mc.level.getEntity(f.entityId);
                if (en != null) anchored.put(f, en.getPosition(pt).add(f.offset));
            }
            if (!flames.isEmpty()) {
                VfxRenderTypes.submit(e.getSubmitNodeCollector(), e.getPoseStack(), VfxRenderTypes.scu(VfxRenderTypes.ScuTex.WHITE), ((pose, vc) -> {
                    try {
                        for (net.minecraft.world.entity.player.Player fl : flames) {
                            drawPropulsionBody(pose, vc, cam, fl, pt);
                            drawPropulsionSmoke(pose, vc, cam, fl, pt);
                        }
                    } catch (Throwable t) { warnOnce(t); }
                }));
            }
            VfxRenderTypes.submit(e.getSubmitNodeCollector(), e.getPoseStack(), VfxRenderTypes.energy(), ((pose, vc) -> {
                try {
                    Geo g = new Geo(pose, vc, cam);
                    for (Fx f : snapshot) draw(g, f, anchored.getOrDefault(f, f.pos), pt);
                    for (Map.Entry<Integer, BossInfo> b : bosses) drawBoss(g, b.getKey(), b.getValue());
                    for (CubeInfo ci : cubes) drawCube(g, ci.id, ci);
                    for (net.minecraft.world.entity.player.Player fl : flames) drawPropulsion(g, fl, pt);
                } catch (Throwable t) { warnOnce(t); }
            }));
        } catch (Throwable t) { warnOnce(t); }
    }

    /** Pseudo-random in [-1, 1] from a seed and a lane. */
    static double rnd(long s, int lane) { return (((s >>> (8 + lane * 9)) & 0x1FF) / 511.0) * 2.0 - 1.0; }

    static void warnOnce(Throwable t) {
        if (!warned) LOGGER.warn("Zuckerwars: VFX draw failed (further errors suppressed)", t);
        warned = true;
    }

    public static int[] core(int phase) {
        return switch (phase) {
            case 3 -> new int[] {0x7F, 0xD8, 0xFF};
            case 2 -> new int[] {0x5A, 0x8C, 0xFF};
            default -> new int[] {0x3F, 0xA9, 0xFF};
        };
    }

    public static int hotRgb(int phase) { int[] h = hot(phase); return (h[0] << 16) | (h[1] << 8) | h[2]; }

    public static int[] hot(int phase) { return phase >= 3 ? new int[] {0xE6, 0xF9, 0xFF} : new int[] {0xBF, 0xE6, 0xFF}; }

    static void draw(Geo g, Fx f, Vec3 pos, float pt) {
        float t = Mth.clamp((f.age + pt) / Math.max(1, f.dur), 0f, 1f);
        float fade = 1f - t;
        int[] c = core(f.phase), h = hot(f.phase);
        Vec3 dir = f.dir;
        switch (f.shape) {
            case SLASH -> {
                Vec3 fw = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : forward(0);
                Vec3 side = fw.cross(UP);
                if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
                side = side.normalize();
                Vec3 up = side.cross(fw).normalize();
                double r = 1.3 * f.scale;
                int segs = 12;
                float reveal = Math.min(1f, t * 3f);
                Vec3 prev = null;
                for (int i = 0; i <= segs; i++) {
                    float a = (-75f + 150f * i / segs) * Mth.DEG_TO_RAD;
                    if ((float) i / segs > reveal) break;
                    Vec3 p = pos.add(side.scale(Math.sin(a) * r)).add(up.scale(Math.cos(a) * r * 0.5)).add(fw.scale(Math.cos(a) * r * 0.6));
                    if (prev != null) {
                        float taper = (float) Math.sin(Math.PI * i / segs);
                        g.strip(prev, p, 0.18f * f.scale * (0.4f + taper), h, 0.9f * fade);
                        g.strip(prev, p, 0.45f * f.scale * (0.4f + taper), c, 0.45f * fade);
                    }
                    prev = p;
                }
            }
            case RING -> {
                double r = 0.4 + f.scale * Math.pow(t, 0.6);
                Vec3 n = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : UP;
                g.ring(pos, n, r, 0.25 + 0.35 * f.scale * 0.2, c, 0.85f * fade, 32, 0, false);
                g.ring(pos, n, r * 0.92, 0.08, h, 0.9f * fade, 32, 0, false);
            }
            case TURRET_PLACE -> {
                float spin = (f.age + pt) * 6f;
                double h0 = 0.2 + 1.8 * t;
                g.ring(pos.add(0, 0.08, 0), UP, 1.15, 0.14, c, 0.9f * fade, 28, spin, true);
                g.ring(pos.add(0, h0, 0), UP, 0.85 * (1.1 - 0.3 * t), 0.12, h, 0.95f * fade, 24, -spin * 1.4f, false);
                for (int k = 0; k < 4; k++) {
                    double ang = spin * 0.05 + k * Math.PI * 0.5;
                    Vec3 b0 = pos.add(Math.cos(ang) * 0.85, 0.05, Math.sin(ang) * 0.85);
                    g.strip(b0, b0.add(0, h0, 0), 0.09f, h, 0.85f * fade);
                }
                g.glow(pos.add(0, h0 * 0.5, 0), 1.3f, c, 0.65f * fade);
            }
            case DRAGON_BREATH -> {
                Vec3 end = pos.add(dir);
                Vec3 fw = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : forward(0);
                double len = dir.length();
                g.strip(pos, end, 0.55f, h, 0.9f * fade);
                g.strip(pos, end, 1.35f, c, 0.55f * fade);
                for (int k = 1; k <= 5; k++) {
                    double frac = k / 5.0;
                    Vec3 ptAt = pos.add(fw.scale(len * frac));
                    g.ring(ptAt, fw, 0.4 + frac * 2.2, 0.18, k % 2 == 0 ? h : c, 0.7f * fade, 20, (f.age + pt) * 8f * (k % 2 == 0 ? 1 : -1), false);
                }
                long sB = f.seed;
                for (int k = 0; k < 6; k++) {
                    sB = sB * 6364136223846793005L + 1442695040888963407L;
                    double frac = ((sB >>> 16) & 0xFF) / 255.0;
                    double jx = (((sB >>> 24) & 0xFF) / 255.0 - 0.5) * 1.8 * frac;
                    double jy = (((sB >>> 32) & 0xFF) / 255.0 - 0.5) * 1.8 * frac;
                    double jz = (((sB >>> 40) & 0xFF) / 255.0 - 0.5) * 1.8 * frac;
                    Vec3 p1 = pos.add(fw.scale(len * Math.max(0.05, frac - 0.18)));
                    Vec3 p2 = pos.add(fw.scale(len * frac)).add(jx, jy, jz);
                    g.strip(p1, p2, 0.12f, h, 0.85f * fade);
                }
            }
            case LIGHTNING_CHARGE -> {
                g.glow(pos, 1.4f * f.scale, h, 0.9f * fade);
                g.glow(pos, 2.2f * f.scale, c, 0.55f * fade);
                g.ring(pos, UP, 0.9 * f.scale, 0.12, h, 0.8f * fade, 16, (f.age + pt) * 10f, false);
            }
            case PHASE4_CHARGE -> {
                float pulse = 0.75f + 0.25f * Mth.sin((f.age + pt) * 0.9f);
                double r = (2.2 + 3.6 * (1.0 - t * 0.45)) * Math.max(1.0, f.scale * 0.35);
                float spin = (f.age + pt) * 10f;
                int[] deepBlue = {0, 102, 255};
                int[] elecCyan = {34, 221, 255};
                g.ring(pos, UP, r, 0.55, deepBlue, 0.95f * pulse, 40, spin, true);
                g.ring(pos, UP, r * 0.68, 0.35, elecCyan, 0.95f * pulse, 36, -spin * 1.4f, true);
                g.ring(pos, new Vec3(1, 0, 0), r * 0.92, 0.42, elecCyan, 0.9f * pulse, 36, -spin * 1.2f, false);
                g.ring(pos, new Vec3(0, 0, 1), r * 0.92, 0.42, deepBlue, 0.9f * pulse, 36, spin * 1.3f, false);
                g.ring(pos, new Vec3(0.707, 0.707, 0), r * 0.8, 0.3, h, 0.85f * pulse, 32, spin * 1.6f, false);
                // Converging energy arcs pulling inward toward the Admiral
                for (int k = 0; k < 12; k++) {
                    double ang = (spin * 0.04) + k * (Math.PI * 2.0 / 12.0);
                    double elev = ((k % 3) - 1) * 0.65;
                    Vec3 outer = pos.add(Math.cos(ang) * r * 1.35, elev * r * 0.75, Math.sin(ang) * r * 1.35);
                    Vec3 mid = pos.add(Math.cos(ang + 0.25) * r * 0.65, elev * r * 0.3, Math.sin(ang + 0.25) * r * 0.65);
                    g.strip(outer, mid, 0.24f, deepBlue, 0.9f * pulse);
                    g.strip(mid, pos, 0.32f, elecCyan, 0.95f * pulse);
                }
                g.glow(pos, (float) (r * 0.7), h, 0.95f * pulse);
                g.glow(pos, (float) (r * 1.25), deepBlue, 0.8f * pulse);
            }
            case PHASE4_LASER -> {
                Vec3 end = pos.add(dir);
                Vec3 fw = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : forward(0);
                double len = dir.length();
                float a = 0.98f * Math.max(0.45f, fade);
                int[] deepBlue = {0, 102, 255};
                int[] elecCyan = {34, 221, 255};
                // Intense multi-layered core beam
                g.strip(pos, end, 1.45f, h, a);
                g.strip(pos, end, 3.0f, elecCyan, 0.85f * a);
                g.strip(pos, end, 5.4f, deepBlue, 0.55f * a);
                // Volumetric expanding blue laser cone rays
                Vec3 upRef = Math.abs(fw.y) > 0.9 ? new Vec3(1, 0, 0) : UP;
                Vec3 right = fw.cross(upRef).normalize();
                Vec3 orthoUp = right.cross(fw).normalize();
                double endConeR = 2.2 + Math.min(9.5, len * 0.14);
                float spin = (f.age + pt) * 0.22f;
                for (int k = 0; k < 8; k++) {
                    double ang = spin + k * (Math.PI * 2.0 / 8.0);
                    Vec3 radial = right.scale(Math.cos(ang)).add(orthoUp.scale(Math.sin(ang)));
                    Vec3 rimEnd = end.add(radial.scale(endConeR));
                    g.strip(pos.add(radial.scale(0.55)), rimEnd, 0.85f, k % 2 == 0 ? deepBlue : elecCyan, 0.78f * a);
                }
                g.glow(pos, 4.5f, h, a);
                g.glow(pos, 6.8f, deepBlue, 0.8f * a);
                g.glow(end, 7.5f, elecCyan, 0.9f * a);
                int rings = Math.max(4, Math.min(14, (int) (len / 6.0)));
                for (int k = 1; k <= rings; k++) {
                    double frac = (double) k / rings;
                    double coneR = 1.4 + frac * endConeR;
                    Vec3 ptAt = pos.add(fw.scale(len * frac));
                    g.ring(ptAt, fw, coneR, 0.45, k % 2 == 0 ? elecCyan : deepBlue, 0.9f * a, 32, (f.age + pt) * 8f * (k % 2 == 0 ? 1 : -1), true);
                }
            }
            case ZCUBE_EXPLOSION -> {
                double r = 0.8 + f.scale * Math.pow(t, 0.45);
                g.glow(pos, (float) (r * 0.9), h, 0.95f * fade);
                g.ring(pos, UP, r, 0.45, c, 0.9f * fade, 36, 0, false);
                g.ring(pos, new Vec3(1, 0, 0), r * 0.85, 0.28, h, 0.75f * fade, 32, 0, false);
                g.ring(pos, new Vec3(0, 0, 1), r * 0.85, 0.28, c, 0.75f * fade, 32, 0, false);
                long sE = f.seed;
                for (int i = 0; i < 16; i++) {
                    sE = sE * 6364136223846793005L + 1442695040888963407L;
                    double yaw = ((sE >>> 16) & 0xFFFF) / 65535.0 * Math.PI * 2;
                    double pitch = (((sE >>> 32) & 0xFFFF) / 65535.0 - 0.5) * Math.PI;
                    Vec3 d = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
                    Vec3 mid = pos.add(d.scale(r * 0.65)).add(0, (i % 3 - 1) * 0.5, 0);
                    g.strip(pos, mid, 0.22f, h, 0.95f * fade);
                    g.strip(mid, pos.add(d.scale(r * 1.25)), 0.14f, c, 0.85f * fade);
                }
            }
            case BEAM -> {
                Vec3 end = pos.add(dir);
                float w = Math.max(0.25f, f.scale * 1.6f);
                float a = t < 0.15f ? 1f : fade;
                g.strip(pos, end, w * 0.35f, h, a);
                g.strip(pos, end, w, c, 0.6f * a);
                g.glow(pos, w * 1.4f, h, 0.8f * a);
                g.glow(end, w * 1.8f, c, 0.7f * a);
            }
            case MACH -> {
                Vec3 fw = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : forward(0);
                for (int k = 0; k < 3; k++) {
                    double back = 0.6 + k * 1.1 + t * 0.8;
                    double r = (0.9 + k * 0.7) * Math.max(0.6, f.scale);
                    g.ring(pos.subtract(fw.scale(back)), fw, r, 0.12 + k * 0.05, k == 0 ? h : c, (0.7f - k * 0.18f) * fade, 24, 0, false);
                }
                g.glow(pos.add(fw.scale(0.8)), 1.0f, h, 0.6f * fade);
            }
            case FLASH -> {
                float r = f.scale * (1.2f - 0.6f * t) + 0.2f;
                g.glow(pos, r * 1.8f, c, 0.7f * fade);
                g.glow(pos, r * 0.8f, h, fade);
                if (dir.lengthSqr() > 1.0E-6) g.ring(pos, dir.normalize(), r * (0.6 + t), 0.08, h, 0.8f * fade, 16, 0, false);
            }
            case RUNES -> {
                Vec3 n = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : forward(0);
                float in = Math.min(1f, (f.age + pt) / 10f), out = Math.min(1f, (f.dur - f.age) / 10f);
                float a = in * out;
                float spin = (f.age + pt) * 3f;
                g.ring(pos, n, 3.4 * in, 0.18, c, 0.8f * a, 40, spin, true);
                g.ring(pos, n, 2.6 * in, 0.10, h, 0.7f * a, 30, -spin * 1.5f, true);
                g.ring(pos, n, 4.1 * in, 0.06, c, 0.5f * a, 48, spin * 0.5f, false);
            }
            case BLINK_OUT, BLINK_IN -> {
                boolean out = f.shape == Shape.BLINK_OUT;
                float k = out ? t : 1f - t;
                double r = 0.3 + 1.8 * (out ? (1 - k) : k);
                g.strip(pos.add(0, -2.5, 0), pos.add(0, 2.5, 0), 0.6f * (1 - t) + 0.05f, h, fade);
                g.ring(pos, UP, r, 0.15, c, 0.9f * fade, 24, 0, false);
                g.ring(pos.add(0, -2.2, 0), UP, r * 1.2, 0.12, c, 0.6f * fade, 24, 0, false);
                g.glow(pos, 1.5f * fade + 0.2f, h, fade);
            }
            case BURST -> {
                double r = 0.5 + f.scale * Math.pow(t, 0.5);
                g.ring(pos, UP, r, 0.4, c, 0.8f * fade, 40, 0, false);
                g.ring(pos, new Vec3(1, 0, 0), r * 0.9, 0.3, h, 0.6f * fade, 40, 0, false);
                g.ring(pos, new Vec3(0, 0, 1), r * 0.9, 0.3, h, 0.6f * fade, 40, 0, false);
                g.glow(pos, (float) (r * 0.6), h, 0.8f * fade);
                long s = f.seed;
                for (int i = 0; i < 10; i++) {
                    s = s * 6364136223846793005L + 1442695040888963407L;
                    double yaw = ((s >>> 16) & 0xFFFF) / 65535.0 * Math.PI * 2, pitch = (((s >>> 32) & 0xFFFF) / 65535.0 - 0.5) * Math.PI;
                    Vec3 d = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
                    g.strip(pos.add(d.scale(r * 0.3)), pos.add(d.scale(r * 1.1)), 0.15f, h, 0.7f * fade);
                }
            }
            case SHARDS -> {
                // update3 cube shatter: 48 tumbling light-blue shards with gravity, a ground shockwave and a flash
                double secs = (f.age + pt) / 20.0;
                g.glow(pos, f.scale * (1.2f + 2f * t), CUBE_HOT, 0.9f * Math.max(0, 1f - t * 3f));
                g.ring(new Vec3(pos.x, pos.y - f.scale * 0.5, pos.z), UP, 1 + f.scale * 4 * Math.pow(t, 0.5), 0.5, CUBE_BLUE, 0.8f * fade, 48, 0, false);
                g.ring(pos, UP, 1 + f.scale * 2.5 * Math.pow(t, 0.4), 0.2, CUBE_HOT, 0.7f * fade, 48, 0, false);
                long s2 = f.seed;
                for (int i = 0; i < 48; i++) {
                    s2 = s2 * 6364136223846793005L + 1442695040888963407L;
                    double yaw = ((s2 >>> 16) & 0xFFFF) / 65535.0 * Math.PI * 2, up = ((s2 >>> 32) & 0xFFFF) / 65535.0;
                    double sp = 4 + ((s2 >>> 48) & 0xFF) / 255.0 * 8;
                    Vec3 v0 = new Vec3(Math.cos(yaw) * sp, 2 + up * 9, Math.sin(yaw) * sp);
                    Vec3 start = pos.add(v0.normalize().scale(f.scale * 0.4));
                    Vec3 p = start.add(v0.scale(secs)).add(0, -9.8 * secs * secs, 0);
                    Vec3 vel = v0.add(0, -19.6 * secs, 0);
                    Vec3 tail = p.subtract(vel.normalize().scale(0.6 + 0.4 * (i % 3)));
                    int[] col = (i & 1) == 0 ? CUBE_BLUE : new int[] {0x5A, 0x63, 0x78};
                    g.strip(tail, p, 0.22f + 0.08f * (i % 4), col, 0.85f * fade);
                }
            }
            case PULSE -> {
                double y = -2.2 + 4.4 * t;
                g.ring(pos.add(0, y, 0), UP, 1.4 * f.scale * 0.6, 0.15, h, 0.8f * fade, 24, 0, false);
                g.glow(pos, 1.2f, c, 0.4f * fade);
            }
            case SPARKS -> {
                long s = f.seed;
                int n = (int) (6 + 6 * f.scale);
                for (int i = 0; i < n; i++) {
                    s = s * 6364136223846793005L + 1442695040888963407L;
                    double yaw = ((s >>> 16) & 0xFFFF) / 65535.0 * Math.PI * 2, pitch = (((s >>> 32) & 0xFFFF) / 65535.0 - 0.5) * Math.PI;
                    Vec3 d = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
                    double a = (0.2 + t * 1.2) * f.scale, b = a + 0.35 * f.scale;
                    // jagged: midpoint offset
                    Vec3 p0 = pos.add(d.scale(a)), p2 = pos.add(d.scale(b));
                    Vec3 mid = p0.add(p2).scale(0.5).add(d.cross(UP).scale(0.08 * ((i & 1) == 0 ? 1 : -1)));
                    g.strip(p0, mid, 0.05f, h, fade);
                    g.strip(mid, p2, 0.05f, h, fade);
                }
                g.glow(pos, 0.5f * f.scale, c, 0.6f * fade);
            }
            case ARCS -> {
                // update5 EMP: jagged electric arcs between random points of the entity's box, re-rolled every 2 ticks (flicker),
                // white-hot core strips over cyan glow strips, plus a soft glow; dir = (bbox width, bbox height)
                double w = Math.max(0.4, dir.x) * 0.6, hh = Math.max(0.6, dir.y) * 0.55;
                long s = f.seed + (f.age / 2) * 7919L;
                int arcs = 8 + (int) Math.min(12, f.scale * 3);
                float flick = ((f.age & 1) == 0 ? 1f : 0.7f) * (0.35f + 0.65f * fade);
                int[] cyan = {0x7F, 0xE8, 0xFF}, white = {0xF2, 0xFB, 0xFF};
                for (int i = 0; i < arcs; i++) {
                    s = s * 6364136223846793005L + 1442695040888963407L;
                    Vec3 a = pos.add(rnd(s, 0) * w, rnd(s, 1) * hh, rnd(s, 2) * w);
                    Vec3 b = pos.add(rnd(s, 3) * w, rnd(s, 4) * hh, rnd(s, 5) * w);
                    Vec3 prev = a;
                    int segs = 5;
                    for (int k = 1; k <= segs; k++) {
                        s = s * 6364136223846793005L + 1442695040888963407L;
                        Vec3 p = k == segs ? b : a.lerp(b, (double) k / segs).add(rnd(s, 0) * 0.4, rnd(s, 1) * 0.4, rnd(s, 2) * 0.4);
                        g.strip(prev, p, 0.22f, cyan, 0.45f * flick);
                        g.strip(prev, p, 0.07f, white, 1.0f * flick);
                        prev = p;
                    }
                }
                g.glow(pos, (float) Math.max(w, hh) * 1.5f, cyan, 0.55f * flick);
                if (f.age < 4) g.glow(pos, (float) Math.max(w, hh) * 0.9f, white, 0.8f * (1f - f.age / 4f)); // zap flash
            }
            case DASH_LINE -> {
                Vec3 end = pos.add(dir);
                double len = dir.length();
                if (len < 1.0E-3) return;
                int dashes = Math.max(2, (int) (len / 1.2));
                float pulse = 0.6f + 0.4f * Mth.sin((f.age + pt) * 1.5f);
                for (int i = 0; i < dashes; i++) {
                    double a = (double) i / dashes, b = a + 0.5 / dashes;
                    g.strip(pos.lerp(end, a), pos.lerp(end, b), 0.12f, c, 0.8f * pulse * fade);
                }
            }
            case STREAK -> {
                Vec3 fw = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : forward(0);
                double len = 1.5 + 4.5 * f.scale * (0.5 + 0.5 * fade);
                g.strip(pos, pos.subtract(fw.scale(len)), 0.35f * f.scale + 0.1f, c, 0.7f * fade);
                g.strip(pos, pos.subtract(fw.scale(len * 0.7)), 0.12f * f.scale + 0.05f, h, 0.9f * fade);
            }
            case GLOW -> {
                float r = f.scale * (0.8f + 0.4f * Mth.sin(t * Mth.PI));
                g.glow(pos, r * 1.6f, c, 0.5f * fade);
                g.glow(pos, r * 0.6f, h, 0.8f * fade);
            }
        }
    }

    /** update3: pulsing light-blue aura, glowing edges and a glowing Z on the side and top faces of the Zuckerborg Cube. */
    static final String[] CUBE_FACES = {"vfx_face_north", "vfx_face_east", "vfx_face_south", "vfx_face_west", "vfx_face_up", "vfx_face_down"};

    /** update3: pulsing light-blue aura on the cube's vfx_core, soft glows on the six vfx_face_* anchors, rings at vfx_impact. */
    static void drawCube(Geo g, int id, CubeInfo ci) {
        if (ci.stage >= 2) return;
        float pulse = 0.5f + 0.5f * Mth.sin(animTime * (float) (Math.PI * 2 / 40)); // pulse clip: 2 s, peak at t20
        float hs = ci.half;
        Vec3 core = LocatorCache.get(id, "vfx_core");
        if (core == null || core.distanceToSqr(ci.centre) > 36) core = ci.centre;
        Vec3 impact = LocatorCache.get(id, "vfx_impact");
        if (impact == null || impact.distanceToSqr(ci.centre) > 36) impact = ci.centre.add(0, -hs, 0);
        g.glow(core, hs * (2.0f + 0.35f * pulse), CUBE_BLUE, 0.16f + 0.16f * pulse);
        g.glow(core, hs * (1.3f + 0.2f * pulse), CUBE_HOT, 0.08f + 0.10f * pulse);
        for (String f : CUBE_FACES) {
            Vec3 fp = LocatorCache.get(id, f);
            if (fp == null || fp.distanceToSqr(core) > 36) continue;
            Vec3 out = fp.subtract(core);
            Vec3 at = out.lengthSqr() > 1e-6 ? fp.add(out.normalize().scale(0.15)) : fp;
            g.glow(at, hs * (0.55f + 0.15f * pulse), CUBE_BLUE, 0.22f + 0.2f * pulse);
        }
        g.ring(impact.add(0, 0.1, 0), UP, hs * (1.6 + 0.25 * pulse), 0.12 * hs, CUBE_BLUE, 0.35f + 0.25f * pulse, 40, animTime * 2f, true);
        g.ring(core, UP, hs * (1.9 + 0.3 * pulse), 0.06 * hs, CUBE_BLUE, 0.25f + 0.2f * pulse, 40, -animTime * 3f, true);
        if (ci.stage == 0) { // falling: thruster glow under the cube (vfx_face_down)
            Vec3 down = LocatorCache.get(id, "vfx_face_down");
            if (down != null && down.distanceToSqr(core) < 36) g.glow(down, hs * 0.8f, CUBE_HOT, 0.35f + 0.2f * pulse);
        }
    }

    static final int[] FLAME_DEEP = {0x04, 0x24, 0xE6};
    static final int[] FLAME_BLUE = {0x12, 0x5E, 0xFF};
    static final int[] FLAME_CORE = {0x4A, 0xC2, 0xFF};
    static final int[] FLAME_WARP = {0x14, 0x6C, 0xFF};

    /** Computes the orthonormal flight basis and the 2 wing jet-engine nozzle world positions for a boosting player. */
    private static Vec3[] propulsionFrame(net.minecraft.world.entity.player.Player p, float pt) {
        Vec3 look = p.getViewVector(pt);
        Vec3 vel = p.getDeltaMovement();
        Vec3 fwd = vel.lengthSqr() > 0.01 ? vel.normalize() : look;
        Vec3 dir = fwd.scale(-1);
        Vec3 side = fwd.cross(UP);
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(fwd).normalize();
        Vec3 centre = p.getPosition(pt).add(0, p.getBbHeight() * 0.5, 0);
        // Matches PropulsionRocketLayer wing-engine nacelle exit (mx ~ 0.65, z ~ +0.26 up, rear nozzle ~ 0.68 behind centre)
        Vec3 n0 = centre.add(side.scale(0.62)).add(up.scale(0.06)).add(dir.scale(0.32));
        Vec3 n1 = centre.subtract(side.scale(0.62)).add(up.scale(0.06)).add(dir.scale(0.32));
        return new Vec3[] { dir, side, up, n0, n1 };
    }

    /** Softly fades flame geometry only very close to the camera lens so normal third-person back view keeps full flames visible. */
    private static float camFade(Vec3 pos, Vec3 cam) {
        float d = (float) pos.distanceTo(cam);
        return Mth.clamp((d - 0.25f) / 0.50f, 0f, 1f);
    }

    /** Softly fades wider smoke geometry within ~1.5 blocks of the camera lens. */
    private static float camFadeSmoke(Vec3 pos, Vec3 cam) {
        float d = (float) pos.distanceTo(cam);
        return Mth.clamp((d - 0.60f) / 0.90f, 0f, 1f);
    }

    /** Computes boost- and speed-amplified rocket flame length; reads around configured baseLen (4.0 blocks default) at full boost and top speed. */
    public static float propulsionFlameLength(float baseLen, float k, float speedBps) {
        if (baseLen <= 0.05f) return 0f;
        float speedNorm = Mth.clamp(speedBps / 40.0f, 0f, 1.35f);
        return Math.max(0.5f, baseLen * (0.32f + 0.45f * k + 0.35f * speedNorm));
    }

    private static float propulsionTaper(float a) {
        return (float) Math.pow(Math.max(0.0, 1.0 - a), 0.72) * (1.0f + 0.14f * Mth.sin(a * Mth.PI));
    }

    private static float propulsionEnv(float a) {
        return (float) Math.pow(Math.max(0.0, 1.0 - a), 0.36);
    }

    private static Vec3 propulsionWarp(Vec3 nozzle, Vec3 dir, Vec3 side, Vec3 up, float li, float a, float amp, int engineIdx) {
        double wx = (Math.sin(animTime * 7.2 + a * 22.0 + engineIdx * 3.1) * 0.032
                   + Math.sin(animTime * 13.0 - a * 31.0 + engineIdx) * 0.015) * a * amp;
        double wy = (Math.cos(animTime * 6.4 + a * 19.0 + engineIdx * 2.3) * 0.028
                   + Math.cos(animTime * 11.8 - a * 28.0 + engineIdx) * 0.014) * a * amp;
        return nozzle.add(dir.scale(li * a)).add(side.scale(wx)).add(up.scale(wy));
    }

    private static void scuCone(PoseStack.Pose pose, VertexConsumer vc, Vec3 cam,
                                Vec3 p0, Vec3 p1, Vec3 side, Vec3 up,
                                float r0, float r1, int col0, int col1, int segs) {
        for (int s = 0; s < segs; s++) {
            double th0 = Math.PI * 2.0 * s / segs, th1 = Math.PI * 2.0 * (s + 1) / segs;
            Vec3 d0 = side.scale(Math.cos(th0)).add(up.scale(Math.sin(th0)));
            Vec3 d1 = side.scale(Math.cos(th1)).add(up.scale(Math.sin(th1)));
            Vec3 v0 = p0.add(d0.scale(r0)).subtract(cam);
            Vec3 v1 = p0.add(d1.scale(r0)).subtract(cam);
            Vec3 v2 = p1.add(d1.scale(r1)).subtract(cam);
            Vec3 v3 = p1.add(d0.scale(r1)).subtract(cam);
            float u0 = (float) s / segs, u1 = (float) (s + 1) / segs;
            com.noctra.zuckerwars.client.scu.ScuGeo.v(pose, vc, (float) v0.x, (float) v0.y, (float) v0.z, u0, 0f, col0);
            com.noctra.zuckerwars.client.scu.ScuGeo.v(pose, vc, (float) v1.x, (float) v1.y, (float) v1.z, u1, 0f, col0);
            com.noctra.zuckerwars.client.scu.ScuGeo.v(pose, vc, (float) v2.x, (float) v2.y, (float) v2.z, u1, 1f, col1);
            com.noctra.zuckerwars.client.scu.ScuGeo.v(pose, vc, (float) v3.x, (float) v3.y, (float) v3.z, u0, 1f, col1);
        }
    }

    /** update8: Translucent (Iris-hooked BEACON_BEAM) saturated blue rocket plume body so flames read long, thick, and deep blue even against bright daytime sky and under shaders. */
    static void drawPropulsionBody(PoseStack.Pose pose, VertexConsumer vc, Vec3 cam, net.minecraft.world.entity.player.Player p, float pt) {
        if (!com.noctra.zuckerwars.client.propulsion.PropulsionClient.boosting(p)) return;
        float k = com.noctra.zuckerwars.client.propulsion.PropulsionClient.intensity(p, pt);
        float speedBps = (float) (p.getDeltaMovement().length() * 20.0);
        float baseLen = (float) com.noctra.zuckerwars.config.ZuckerwarsClientConfig.propulsionFlameLength();
        float L = propulsionFlameLength(baseLen, k, speedBps);
        if (L < 0.2f) return;

        Vec3[] fr = propulsionFrame(p, pt);
        Vec3 dir = fr[0], side = fr[1], up = fr[2];
        Vec3[] nozzles = { fr[3], fr[4] };

        float speedNorm = Mth.clamp(speedBps / 40.0f, 0f, 1.35f);
        float amp = 0.70f + 0.50f * k + 0.30f * speedNorm;
        float fl = 0.96f + 0.04f * Mth.sin(animTime * 3.8f) + 0.03f * Mth.sin(animTime * 8.3f);
        float radScale = 0.85f + 0.30f * k;
        int axial = 16, radial = 8;

        for (int i = 0; i < 2; i++) {
            Vec3 n = nozzles[i];
            float li = L * fl;
            for (int sgi = 0; sgi < axial; sgi++) {
                float a0 = sgi / (float) axial, a1 = (sgi + 1) / (float) axial;
                Vec3 p0 = propulsionWarp(n, dir, side, up, li, a0, amp, i);
                Vec3 p1 = propulsionWarp(n, dir, side, up, li, a1, amp, i);

                float cf0 = camFade(p0, cam), cf1 = camFade(p1, cam);
                if (cf0 <= 0.005f && cf1 <= 0.005f) continue;

                float env0 = propulsionEnv(a0), env1 = propulsionEnv(a1);
                float t0 = propulsionTaper(a0), t1 = propulsionTaper(a1);

                // Phasing at the tail end (rear 35% ripples and pulses without erasing the flame's length, staying above Iris BEACON_BEAM alpha threshold)
                float w0 = 0.5f + 0.5f * Mth.sin(animTime * 6.0f - sgi * 1.65f + i * 2.3f);
                float w1 = 0.5f + 0.5f * Mth.sin(animTime * 6.0f - (sgi + 1) * 1.65f + i * 2.3f);
                float ph0 = a0 > 0.65f ? (0.58f + 0.42f * w0) : (0.94f + 0.06f * Mth.sin(animTime * 3.5f - sgi * 0.8f + i));
                float ph1 = a1 > 0.65f ? (0.58f + 0.42f * w1) : (0.94f + 0.06f * Mth.sin(animTime * 3.5f - (sgi + 1) * 0.8f + i));
                float pr0 = a0 > 0.65f ? (0.82f + 0.28f * w0) : 1.0f;
                float pr1 = a1 > 0.65f ? (0.82f + 0.28f * w1) : 1.0f;

                // Outer saturated cobalt-blue sheath
                int out0 = com.noctra.zuckerwars.client.scu.ScuGeo.argb(0.70f * env0 * ph0 * cf0, 0x04, 0x2A, 0xE8);
                int out1 = com.noctra.zuckerwars.client.scu.ScuGeo.argb(0.70f * env1 * ph1 * cf1, 0x04, 0x2A, 0xE8);
                scuCone(pose, vc, cam, p0, p1, side, up, 0.24f * radScale * t0 * pr0, 0.24f * radScale * t1 * pr1, out0, out1, radial);

                // Main electric-blue body plume
                int mid0 = com.noctra.zuckerwars.client.scu.ScuGeo.argb(0.88f * env0 * ph0 * cf0, 0x10, 0x64, 0xFF);
                int mid1 = com.noctra.zuckerwars.client.scu.ScuGeo.argb(0.88f * env1 * ph1 * cf1, 0x10, 0x64, 0xFF);
                scuCone(pose, vc, cam, p0, p1, side, up, 0.155f * radScale * t0 * pr0, 0.155f * radScale * t1 * pr1, mid0, mid1, radial);
            }
        }
    }

    /** update8: Additive (Iris-hooked EMISSIVE_ENTITIES) electric-blue Mach core, shock diamonds, heat-warp shimmer, and phasing plasma glow layered over drawPropulsionBody. */
    static void drawPropulsion(Geo g, net.minecraft.world.entity.player.Player p, float pt) {
        if (!com.noctra.zuckerwars.client.propulsion.PropulsionClient.boosting(p)) return;
        float k = com.noctra.zuckerwars.client.propulsion.PropulsionClient.intensity(p, pt);
        float speedBps = (float) (p.getDeltaMovement().length() * 20.0);
        float baseLen = (float) com.noctra.zuckerwars.config.ZuckerwarsClientConfig.propulsionFlameLength();
        float L = propulsionFlameLength(baseLen, k, speedBps);
        if (L < 0.2f) return;

        Vec3[] fr = propulsionFrame(p, pt);
        Vec3 dir = fr[0], side = fr[1], up = fr[2];
        Vec3[] nozzles = { fr[3], fr[4] };

        float speedNorm = Mth.clamp(speedBps / 40.0f, 0f, 1.35f);
        float amp = 0.70f + 0.50f * k + 0.30f * speedNorm;
        float fl = 0.96f + 0.04f * Mth.sin(animTime * 3.8f) + 0.03f * Mth.sin(animTime * 8.3f);
        float radScale = 0.85f + 0.30f * k;
        int axial = 16, radial = 8;

        for (int i = 0; i < 2; i++) {
            Vec3 n = nozzles[i];
            float li = L * fl;

            for (int sgi = 0; sgi < axial; sgi++) {
                float a0 = sgi / (float) axial, a1 = (sgi + 1) / (float) axial;
                Vec3 p0 = propulsionWarp(n, dir, side, up, li, a0, amp, i);
                Vec3 p1 = propulsionWarp(n, dir, side, up, li, a1, amp, i);

                float cf0 = camFade(p0, g.cam), cf1 = camFade(p1, g.cam);
                if (cf0 <= 0.005f && cf1 <= 0.005f) continue;

                float env0 = propulsionEnv(a0), env1 = propulsionEnv(a1);
                float t0 = propulsionTaper(a0), t1 = propulsionTaper(a1);

                float w0 = 0.5f + 0.5f * Mth.sin(animTime * 6.0f - sgi * 1.65f + i * 2.3f);
                float w1 = 0.5f + 0.5f * Mth.sin(animTime * 6.0f - (sgi + 1) * 1.65f + i * 2.3f);
                float phAdd0 = a0 > 0.58f ? (0.28f + 0.72f * w0 * w0) : (0.92f + 0.08f * Mth.sin(animTime * 3.5f - sgi * 0.8f + i));
                float phAdd1 = a1 > 0.58f ? (0.28f + 0.72f * w1 * w1) : (0.92f + 0.08f * Mth.sin(animTime * 3.5f - (sgi + 1) * 0.8f + i));
                float pr0 = a0 > 0.58f ? (0.82f + 0.28f * w0) : 1.0f;
                float pr1 = a1 > 0.58f ? (0.82f + 0.28f * w1) : 1.0f;

                // Electric-blue additive plasma glow over the full plume length
                g.cone(p0, p1, side, up, (0.20f * t0 * pr0) * radScale, (0.20f * t1 * pr1) * radScale,
                    FLAME_BLUE, 0.54f * env0 * phAdd0 * cf0, 0.54f * env1 * phAdd1 * cf1, radial);

                // Heat-warp outer distortion shimmer sheath on the rear 78% of the plume (phase-shifted wave)
                if (a0 > 0.22f) {
                    double swx0 = Math.sin(animTime * 7.8 - a0 * 20.0 + i * 1.7) * 0.045 * a0 * amp;
                    double swy0 = Math.cos(animTime * 6.9 - a0 * 18.0 + i * 2.9) * 0.040 * a0 * amp;
                    double swx1 = Math.sin(animTime * 7.8 - a1 * 20.0 + i * 1.7) * 0.045 * a1 * amp;
                    double swy1 = Math.cos(animTime * 6.9 - a1 * 18.0 + i * 2.9) * 0.040 * a1 * amp;
                    Vec3 wp0 = p0.add(side.scale(swx0)).add(up.scale(swy0));
                    Vec3 wp1 = p1.add(side.scale(swx1)).add(up.scale(swy1));
                    g.cone(wp0, wp1, side, up, (0.31f * (1f - 0.58f * a0)) * radScale, (0.31f * (1f - 0.58f * a1)) * radScale,
                        FLAME_WARP, 0.18f * env0 * phAdd0 * cf0, 0.18f * env1 * phAdd1 * cf1, radial);
                }

                // Bright cyan-blue Mach core + shock-diamond pulses (first 60% of the plume)
                if (a0 < 0.60f) {
                    float c0 = 1f - a0 / 0.60f, c1 = Math.max(0f, 1f - a1 / 0.60f);
                    float d0 = 0.76f + 0.24f * Mth.sin(a0 * 28f - animTime * 5.0f);
                    float d1 = 0.76f + 0.24f * Mth.sin(a1 * 28f - animTime * 5.0f);
                    float cr0 = (float) Math.pow(c0, 0.65) * d0;
                    float cr1 = (float) Math.pow(c1, 0.65) * d1;
                    g.cone(p0, p1, side, up, (0.095f * cr0) * radScale, (0.095f * cr1) * radScale,
                        FLAME_CORE, 0.68f * c0 * cf0, 0.68f * c1 * cf1, radial);
                }
            }

            // Tight afterburner exit glow right at the engine nozzle
            float ncf = camFade(n, g.cam);
            if (ncf > 0.01f) {
                g.glow(n.add(dir.scale(0.06)), 0.18f * radScale * fl, FLAME_CORE, 0.58f * ncf);
                g.glow(n.add(dir.scale(0.24)), 0.28f * radScale * fl, FLAME_BLUE, 0.34f * ncf);
            }
        }
    }

    /** update8: Translucent (non-additive, Iris-hooked) greyer, fainter smoke trail following 8 blocks behind each wing jet engine flame. */
    static void drawPropulsionSmoke(PoseStack.Pose pose, VertexConsumer vc, Vec3 cam, net.minecraft.world.entity.player.Player p, float pt) {
        if (!com.noctra.zuckerwars.client.propulsion.PropulsionClient.boosting(p)) return;
        float smoke = (float) com.noctra.zuckerwars.config.ZuckerwarsClientConfig.propulsionSmokeLength();
        if (smoke <= 0.2f) return;

        float k = com.noctra.zuckerwars.client.propulsion.PropulsionClient.intensity(p, pt);
        float speedBps = (float) (p.getDeltaMovement().length() * 20.0);
        float baseLen = (float) com.noctra.zuckerwars.config.ZuckerwarsClientConfig.propulsionFlameLength();
        float L = propulsionFlameLength(baseLen, k, speedBps);

        Vec3[] fr = propulsionFrame(p, pt);
        Vec3 dir = fr[0], side = fr[1], up = fr[2];
        Vec3[] nozzles = { fr[3], fr[4] };

        int sn = 14;
        int segs = 6;
        for (int i = 0; i < 2; i++) {
            Vec3 tail0 = nozzles[i].add(dir.scale(L * 0.82f));
            for (int sgi = 0; sgi < sn; sgi++) {
                float a0 = sgi / (float) sn, a1 = (sgi + 1) / (float) sn;
                double wobX0 = 0.22 * Math.sin(animTime * 0.9 + sgi * 0.75 + i * 2.0) * a0;
                double wobY0 = 0.18 * Math.cos(animTime * 0.8 + sgi * 0.65 + i) * a0;
                double wobX1 = 0.22 * Math.sin(animTime * 0.9 + (sgi + 1) * 0.75 + i * 2.0) * a1;
                double wobY1 = 0.18 * Math.cos(animTime * 0.8 + (sgi + 1) * 0.65 + i) * a1;
                Vec3 sp0 = tail0.add(dir.scale(smoke * a0)).add(side.scale(wobX0)).add(up.scale(wobY0));
                Vec3 sp1 = tail0.add(dir.scale(smoke * a1)).add(side.scale(wobX1)).add(up.scale(wobY1));

                float cf0 = camFadeSmoke(sp0, cam), cf1 = camFadeSmoke(sp1, cam);
                if (cf0 <= 0.005f && cf1 <= 0.005f) continue;

                // Soft ramp-in at flame tail and gentle fade-out over the 8-block smoke trail
                float env0 = Math.min(1f, a0 * 4.5f) * (1f - a0) * (1f - a0 * 0.30f);
                float env1 = Math.min(1f, a1 * 4.5f) * (1f - a1) * (1f - a1 * 0.30f);
                float alpha0 = env0 * (0.13f + 0.08f * k) * cf0;
                float alpha1 = env1 * (0.13f + 0.08f * k) * cf1;
                if (alpha0 <= 0.004f && alpha1 <= 0.004f) continue;

                int col0 = com.noctra.zuckerwars.client.scu.ScuGeo.argb(alpha0, 0x5A, 0x64, 0x72);
                int col1 = com.noctra.zuckerwars.client.scu.ScuGeo.argb(alpha1, 0x5A, 0x64, 0x72);
                float r0 = 0.13f + 0.24f * a0;
                float r1 = 0.13f + 0.24f * a1;
                scuCone(pose, vc, cam, sp0, sp1, side, up, r0, r1, col0, col1, segs);
            }
        }
    }

    static void drawBoss(Geo g, int id, BossInfo b) {
        int[] c = core(b.phase), h = hot(b.phase);
        if (b.flying) {
            Vec3 fw = forward(b.bodyYaw);
            float len = 0.9f + Math.min(2.5f, b.speed * 1.5f);
            for (String bone : new String[] {"vfx_back_thruster_left", "vfx_back_thruster_right"}) {
                Vec3 p = thruster(id, bone, b.bodyYaw);
                if (p == null) continue;
                Vec3 end = p.subtract(fw.scale(len)).add(0, -0.35 * len, 0);
                g.strip(p, end, 0.28f, c, 0.55f);
                g.strip(p, p.lerp(end, 0.55), 0.11f, h, 0.85f);
                g.glow(p, 0.35f, h, 0.7f);
            }
        }
        if (b.p3Glow) {
            Vec3 chest = LocatorCache.get(id, "vfx_chest_core");
            if (chest != null) { g.glow(chest, 0.9f, c, 0.45f); g.glow(chest, 0.35f, h, 0.8f); }
            for (String bone : new String[] {"vfx_hand_left", "vfx_hand_right"}) {
                Vec3 p = LocatorCache.get(id, bone);
                if (p != null) g.glow(p, 0.4f, c, 0.5f);
            }
        }
    }

    /** Camera-relative quad emitter. Vertex alpha carries the falloff (edges 0, core = alpha). */
    public static final class Geo {
        final PoseStack.Pose pose; final VertexConsumer vc; final Vec3 cam;

        public Geo(PoseStack.Pose pose, VertexConsumer vc, Vec3 cam) { this.pose = pose; this.vc = vc; this.cam = cam; }

        void v(Vec3 p, float u, float vv, int[] c, float a) {
            int al = Mth.clamp((int) (a * 255f), 0, 255);
            vc.addVertex(pose, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setUv(u, vv).setColor(c[0], c[1], c[2], al);
        }

        public void strip(Vec3 a, Vec3 b, float halfWidth, int[] c, float alpha) {
            if (alpha <= 0.003f) return;
            Vec3 d = b.subtract(a);
            Vec3 view = a.add(b).scale(0.5).subtract(cam);
            Vec3 side = d.cross(view);
            if (side.lengthSqr() < 1.0E-10) side = d.cross(UP);
            if (side.lengthSqr() < 1.0E-10) side = new Vec3(1, 0, 0);
            side = side.normalize().scale(halfWidth);
            v(a.subtract(side), 0, 0, c, 0); v(b.subtract(side), 1, 0, c, 0); v(b, 1, 0.5f, c, alpha); v(a, 0, 0.5f, c, alpha);
            v(a, 0, 0.5f, c, alpha); v(b, 1, 0.5f, c, alpha); v(b.add(side), 1, 1, c, 0); v(a.add(side), 0, 1, c, 0);
        }

        /** 3D multi-sided tapered frustum/cone along segment a->b using orthogonal basis (side, up). */
        public void cone(Vec3 a, Vec3 b, Vec3 side, Vec3 up, float r0, float r1, int[] c, float alpha0, float alpha1, int segs) {
            if (alpha0 <= 0.003f && alpha1 <= 0.003f) return;
            for (int i = 0; i < segs; i++) {
                double th0 = Math.PI * 2.0 * i / segs, th1 = Math.PI * 2.0 * (i + 1) / segs;
                Vec3 d0 = side.scale(Math.cos(th0)).add(up.scale(Math.sin(th0)));
                Vec3 d1 = side.scale(Math.cos(th1)).add(up.scale(Math.sin(th1)));
                float u0 = (float) i / segs, u1 = (float) (i + 1) / segs;
                v(a.add(d0.scale(r0)), u0, 0, c, alpha0);
                v(a.add(d1.scale(r0)), u1, 0, c, alpha0);
                v(b.add(d1.scale(r1)), u1, 1, c, alpha1);
                v(b.add(d0.scale(r1)), u0, 1, c, alpha1);
            }
        }

        public void ring(Vec3 centre, Vec3 normal, double radius, double halfWidth, int[] c, float alpha, int segs, float spinDeg, boolean dashed) {
            if (alpha <= 0.003f || radius <= 0) return;
            Vec3 n = normal.normalize();
            Vec3 u = Math.abs(n.y) < 0.99 ? n.cross(UP).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
            Vec3 w = n.cross(u).normalize();
            double r0 = Math.max(0, radius - halfWidth), r1 = radius + halfWidth;
            for (int i = 0; i < segs; i++) {
                if (dashed && (i % 3) == 2) continue;
                double a0 = Math.toRadians(spinDeg) + Math.PI * 2 * i / segs, a1 = Math.toRadians(spinDeg) + Math.PI * 2 * (i + 1) / segs;
                Vec3 d0 = u.scale(Math.cos(a0)).add(w.scale(Math.sin(a0))), d1 = u.scale(Math.cos(a1)).add(w.scale(Math.sin(a1)));
                float s0 = (float) i / segs, s1 = (float) (i + 1) / segs;
                v(centre.add(d0.scale(r0)), s0, 0, c, 0); v(centre.add(d1.scale(r0)), s1, 0, c, 0);
                v(centre.add(d1.scale(radius)), s1, 0.5f, c, alpha); v(centre.add(d0.scale(radius)), s0, 0.5f, c, alpha);
                v(centre.add(d0.scale(radius)), s0, 0.5f, c, alpha); v(centre.add(d1.scale(radius)), s1, 0.5f, c, alpha);
                v(centre.add(d1.scale(r1)), s1, 1, c, 0); v(centre.add(d0.scale(r1)), s0, 1, c, 0);
            }
        }

        public void glow(Vec3 centre, float radius, int[] c, float alpha) {
            if (alpha <= 0.003f || radius <= 0) return;
            Vec3 f = centre.subtract(cam);
            if (f.lengthSqr() < 1.0E-6) return;
            f = f.normalize();
            Vec3 right = f.cross(UP);
            if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
            right = right.normalize();
            Vec3 up = right.cross(f).normalize();
            int segs = 12;
            for (int i = 0; i < segs; i++) {
                double a0 = Math.PI * 2 * i / segs, a1 = Math.PI * 2 * (i + 1) / segs;
                Vec3 p0 = centre.add(right.scale(Math.cos(a0) * radius)).add(up.scale(Math.sin(a0) * radius));
                Vec3 p1 = centre.add(right.scale(Math.cos(a1) * radius)).add(up.scale(Math.sin(a1) * radius));
                v(centre, 0, 0.5f, c, alpha); v(centre, 0, 0.5f, c, alpha); v(p1, 1, 1, c, 0); v(p0, 1, 0, c, 0);
            }
        }
    }

    private VfxManager() {}
}
