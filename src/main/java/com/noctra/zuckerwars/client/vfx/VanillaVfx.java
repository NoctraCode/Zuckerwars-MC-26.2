package com.noctra.zuckerwars.client.vfx;

import java.util.Map;

import com.noctra.zuckerwars.client.admiral.LocatorCache;
import com.noctra.zuckerwars.client.propulsion.PropulsionClient;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralBolt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Vanilla particle equivalent of every GPU effect, used when {@link VfxRenderTypes#mode()} is VANILLA (update3c: only Use Vanilla VFX on or a failed pipeline; formerly also an Iris
 * shader pack active with Enable Iris VFX off, or a pipeline that failed validation). Only vanilla particle types, so shader packs
 * render them. Counts are kept small (one-shots 8-70 particles, persistent effects 1-4 per tick) so the frame rate holds.
 * Client thread only. Every entry point is guarded by the caller.
 */
final class VanillaVfx {
    private static final RandomSource R = RandomSource.create();
    private static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> PENDING = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static final java.util.concurrent.atomic.AtomicInteger PENDING_N = new java.util.concurrent.atomic.AtomicInteger();

    /** One-shot from a payload or animation keyframe: queued and spawned on the next client tick (cap 256). */
    static void enqueue(VfxManager.Shape shape, Vec3 pos, Vec3 dir, int phase, int dur, float scale) {
        if (PENDING_N.get() >= 256) return;
        PENDING_N.incrementAndGet();
        PENDING.add(() -> oneShot(shape, pos, dir, phase, dur, scale));
    }

    static void clearPending() { if (PENDING_N.get() > 0) { PENDING.clear(); PENDING_N.set(0); } }

    /** Test hook (dev auto test): number of one-shots spawned so far. */
    static long spawnedOneShots;

    static final int SHARD_GREY = 0x5A6378;

    private static ClientLevel level() { return Minecraft.getInstance().level; }

    private static int rgb(int[] c) { return (c[0] << 16) | (c[1] << 8) | c[2]; }

    static ParticleOptions dust(int color, float scale) { return new DustParticleOptions(color, Mth.clamp(scale, 0.3f, 4f)); }

    private static void p(ParticleOptions o, Vec3 at, double vx, double vy, double vz) {
        ClientLevel l = level();
        if (l != null) l.addParticle(o, at.x, at.y, at.z, vx, vy, vz);
    }

    private static Vec3 rnd(double s) { return new Vec3((R.nextDouble() - 0.5) * 2 * s, (R.nextDouble() - 0.5) * 2 * s, (R.nextDouble() - 0.5) * 2 * s); }

    private static void ring(Vec3 c, double radius, int n, double outSpeed, ParticleOptions o) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            double cx = Math.cos(a), cz = Math.sin(a);
            p(o, c.add(cx * radius, 0, cz * radius), cx * outSpeed, 0.02, cz * outSpeed);
        }
    }

    private static void radial(Vec3 c, int n, double speed, ParticleOptions o) {
        for (int i = 0; i < n; i++) {
            Vec3 d = rnd(1).normalize();
            p(o, c, d.x * speed, d.y * speed, d.z * speed);
        }
    }

    /** One-shot effect (payload or animation keyframe). */
    static void oneShot(VfxManager.Shape shape, Vec3 pos, Vec3 dir, int phase, int dur, float scale) {
        int col = rgb(VfxManager.core(phase));
        ParticleOptions blue = dust(col, 1.1f);
        float sc = Mth.clamp(scale, 0.2f, 14f);
        switch (shape) {
            case SLASH -> {
                Vec3 fw = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, 0, 1);
                Vec3 side = fw.cross(new Vec3(0, 1, 0));
                side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
                for (int i = 0; i <= 8; i++) {
                    double a = Math.toRadians(-75 + 150.0 * i / 8);
                    Vec3 at = pos.add(side.scale(Math.sin(a) * 1.3 * sc)).add(fw.scale(Math.cos(a) * 0.8 * sc)).add(0, Math.cos(a) * 0.4 * sc, 0);
                    p(ParticleTypes.END_ROD, at, fw.x * 0.1, 0.0, fw.z * 0.1);
                }
                p(ParticleTypes.SWEEP_ATTACK, pos.add(fw.scale(0.8)), 0, 0, 0);
            }
            case RING -> {
                double r = 0.5 + sc * 0.45;
                int n = Mth.clamp((int) (14 + sc * 4), 14, 48);
                ring(pos, r, n, 0.12 + sc * 0.03, blue);
                ring(pos, r * 0.7, n / 2, 0.2, ParticleTypes.ELECTRIC_SPARK);
                if (sc >= 8) p(ParticleTypes.SONIC_BOOM, pos.add(0, 0.5, 0), 0, 0, 0);
            }
            case TURRET_PLACE -> {
                ring(pos.add(0, 0.2, 0), 1.0, 16, 0.05, blue);
                radial(pos.add(0, 1.0, 0), 8, 0.12, ParticleTypes.ELECTRIC_SPARK);
            }
            case DRAGON_BREATH -> {
                double len = Math.min(dir.length(), 28);
                if (len > 0.1) {
                    Vec3 d = dir.normalize();
                    for (double t = 0; t <= len; t += 1.2) {
                        p(ParticleTypes.ELECTRIC_SPARK, pos.add(d.scale(t)), 0, 0, 0);
                        p(blue, pos.add(d.scale(t)).add(rnd(0.6)), 0, 0, 0);
                    }
                }
            }
            case LIGHTNING_CHARGE -> {
                p(ParticleTypes.ELECTRIC_SPARK, pos, 0, 0, 0);
                p(blue, pos, 0, 0, 0);
            }
            case PHASE4_CHARGE -> {
                ring(pos, 3.0, 24, 0.1, blue);
                radial(pos, 16, 0.25, ParticleTypes.ELECTRIC_SPARK);
            }
            case PHASE4_LASER -> {
                double len = Math.min(dir.length(), 150);
                if (len > 0.1) {
                    Vec3 d = dir.normalize();
                    for (double t = 0; t <= len; t += 2.5) {
                        Vec3 pt = pos.add(d.scale(t));
                        p(ParticleTypes.END_ROD, pt, 0, 0, 0);
                        p(blue, pt.add(rnd(1.5)), 0, 0, 0);
                        p(ParticleTypes.ELECTRIC_SPARK, pt.add(rnd(1.2)), 0, 0, 0);
                    }
                }
            }
            case ZCUBE_EXPLOSION -> {
                p(ParticleTypes.EXPLOSION, pos, 0, 0, 0);
                radial(pos, 28, 0.35, ParticleTypes.ELECTRIC_SPARK);
                ring(pos, 2.5, 24, 0.2, blue);
            }
            case BEAM -> {
                double len = Math.min(dir.length(), 48);
                if (len > 0.1) {
                    Vec3 d = dir.normalize();
                    for (double t = 0; t <= len; t += 1.5) p(ParticleTypes.END_ROD, pos.add(d.scale(t)), 0, 0, 0);
                }
            }
            case MACH -> {
                ring(pos, 1.2, 8, 0.08, ParticleTypes.CLOUD);
                radial(pos, 3, 0.15, ParticleTypes.END_ROD);
            }
            case FLASH -> {
                p(ColorParticleOption.create(ParticleTypes.FLASH, VfxManager.hotRgb(phase)), pos, 0, 0, 0);
                radial(pos, 3, 0.12, ParticleTypes.ELECTRIC_SPARK);
            }
            case RUNES -> {
                for (int i = 0; i < 10; i++) p(ParticleTypes.REVERSE_PORTAL, pos.add(rnd(1.2)).add(0, 1.2, 0), 0, 0.05, 0);
                radial(pos.add(0, 1, 0), 3, 0.05, ParticleTypes.SOUL_FIRE_FLAME);
            }
            case BLINK_OUT -> {
                for (int i = 0; i < 18; i++) p(ParticleTypes.PORTAL, pos.add(rnd(0.7)).add(0, 2.2, 0), (R.nextDouble() - 0.5) * 0.4, 0.2, (R.nextDouble() - 0.5) * 0.4);
                radial(pos.add(0, 2.2, 0), 6, 0.2, ParticleTypes.ELECTRIC_SPARK);
            }
            case BLINK_IN -> {
                for (int i = 0; i < 18; i++) p(ParticleTypes.REVERSE_PORTAL, pos.add(rnd(1.0)).add(0, 2.2, 0), 0, 0.05, 0);
                p(ColorParticleOption.create(ParticleTypes.FLASH, VfxManager.hotRgb(phase)), pos.add(0, 2.2, 0), 0, 0, 0);
            }
            case BURST -> {
                Vec3 c = pos;
                p(ParticleTypes.EXPLOSION, c, 0, 0, 0);
                radial(c, Mth.clamp((int) (10 + sc * 3), 10, 40), 0.25 + sc * 0.02, ParticleTypes.END_ROD);
                radial(c, 14, 0.2, blue);
                radial(c, 10, 0.3, ParticleTypes.ELECTRIC_SPARK);
                ring(c, 0.8, 16, 0.2, ParticleTypes.SOUL_FIRE_FLAME);
            }
            case PULSE -> ring(pos.add(0, -1.0, 0), 1.0, 16, 0.0, dust(col, 1.0f));
            case SPARKS -> radial(pos, Mth.clamp((int) (4 + sc * 4), 4, 10), 0.15, ParticleTypes.ELECTRIC_SPARK);
            case ARCS -> { // update5 EMP (Use Vanilla VFX only): electric sparks around the entity
                radial(pos, Mth.clamp((int) (6 + sc * 3), 6, 16), 0.25, ParticleTypes.ELECTRIC_SPARK);
                radial(pos, 6, 0.05, ParticleTypes.END_ROD);
            }
            case DASH_LINE -> {
                double len = Math.min(dir.length(), 24);
                if (len > 0.1) {
                    Vec3 d = dir.normalize();
                    for (double t = 0; t <= len; t += 1.2) p(ParticleTypes.END_ROD, pos.add(d.scale(t)), 0, 0, 0);
                }
            }
            case STREAK -> {
                Vec3 d = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, 1, 0);
                for (int i = 0; i < 3; i++) p(ParticleTypes.END_ROD, pos.subtract(d.scale(i * 0.5)), -d.x * 0.05, -d.y * 0.05, -d.z * 0.05);
                p(ParticleTypes.SOUL_FIRE_FLAME, pos, 0, 0, 0);
            }
            case GLOW -> p(sc > 0.7f ? dust(col, 1.4f) : ParticleTypes.END_ROD, pos, 0, 0.01, 0);
            case SHARDS -> {
                // cube shatter: explosion, flash, ~70 flying shards (blue light, grey panels) + shockwave ring
                p(ParticleTypes.EXPLOSION, pos, 0, 0, 0);
                p(ParticleTypes.EXPLOSION, pos.add(rnd(1.5)), 0, 0, 0);
                p(ColorParticleOption.create(ParticleTypes.FLASH, 0xDFF6FF), pos, 0, 0, 0);
                for (int i = 0; i < 70; i++) {
                    Vec3 d = new Vec3(R.nextDouble() - 0.5, R.nextDouble() * 0.7, R.nextDouble() - 0.5).normalize();
                    double sp = 0.3 + R.nextDouble() * 0.6;
                    ParticleOptions o = switch (i % 3) { case 0 -> ParticleTypes.END_ROD; case 1 -> dust(0x7FD8FF, 1.3f); default -> dust(SHARD_GREY, 1.6f); };
                    p(o, pos.add(d.scale(1.2)), d.x * sp, d.y * sp + 0.1, d.z * sp);
                }
                ring(pos.add(0, -sc * 0.45, 0), 1.5, 24, 0.45, ParticleTypes.ELECTRIC_SPARK);
            }
        }
    }

    // ---------------------------------------------------------------- persistent effects (once per client tick)

    private static int tickNo;

    static void tick(Map<Integer, VfxManager.BossInfo> bosses, Map<Integer, VfxManager.CubeInfo> cubes, long now) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        tickNo++;
        for (Runnable r; (r = PENDING.poll()) != null;) {
            PENDING_N.decrementAndGet();
            try { r.run(); spawnedOneShots++; } catch (Throwable ignored) {}
        }
        for (Map.Entry<Integer, VfxManager.BossInfo> e : bosses.entrySet()) {
            VfxManager.BossInfo b = e.getValue();
            if (now - b.tick > 10) continue;
            int id = e.getKey();
            int col = rgb(VfxManager.core(b.phase));
            if (b.flying) {
                Vec3 back = VfxManager.forward(b.bodyYaw).scale(-1);
                for (String bone : new String[] {"vfx_back_thruster_left", "vfx_back_thruster_right"}) {
                    Vec3 t = LocatorCache.get(id, bone);
                    if (t == null) { // not rendered (yet): approximate the cape thrusters from the entity
                        Entity be = mc.level.getEntity(id);
                        if (be == null) continue;
                        Vec3 side = new Vec3(back.z, 0, -back.x).scale(bone.endsWith("left") ? 0.35 : -0.35);
                        t = be.position().add(0, be.getBbHeight() * 0.62, 0).add(back.scale(0.45)).add(side);
                    }
                    p(ParticleTypes.SOUL_FIRE_FLAME, t, back.x * 0.08, -0.04, back.z * 0.08);
                    if ((tickNo & 1) == 0) p(ParticleTypes.END_ROD, t.add(back.scale(0.4)), back.x * 0.05, -0.02, back.z * 0.05);
                }
            }
            if (b.p3Glow) {
                Vec3 chest = LocatorCache.get(id, "vfx_chest_core");
                if (chest == null) { Entity be = mc.level.getEntity(id); if (be != null) chest = be.position().add(0, be.getBbHeight() * 0.6, 0); }
                if (chest != null) p(dust(col, 1.2f), chest.add(rnd(0.25)), 0, 0.01, 0);
                if ((tickNo & 1) == 0) for (String bone : new String[] {"vfx_hand_left", "vfx_hand_right"}) {
                    Vec3 h = LocatorCache.get(id, bone);
                    if (h != null) p(dust(col, 0.9f), h, 0, 0, 0);
                }
            }
        }
        for (Map.Entry<Integer, VfxManager.CubeInfo> e : cubes.entrySet()) {
            VfxManager.CubeInfo c = e.getValue();
            if (now - c.tick > 10 || c.centre == null || c.stage >= 2) continue;
            Vec3 core = LocatorCache.get(e.getKey(), "vfx_core");
            if (core == null || core.distanceToSqr(c.centre) > 36) core = c.centre;
            float pulse = 0.5f + 0.5f * Mth.sin(tickNo * (float) (Math.PI * 2 / 40));
            p(dust(0x7FD8FF, 1.5f + pulse), core.add(rnd(c.half * 1.1)), 0, 0.01, 0);
            p(ParticleTypes.END_ROD, core.add(rnd(c.half * 1.2)), 0, 0.01, 0);
            if (tickNo % 4 == 0) for (String f : VfxManager.CUBE_FACES) {
                Vec3 fp = LocatorCache.get(e.getKey(), f);
                if (fp != null && fp.distanceToSqr(core) < 36) p(ParticleTypes.ELECTRIC_SPARK, fp.add(rnd(0.3)), 0, 0, 0);
            }
            if (c.stage == 0) {
                Vec3 down = LocatorCache.get(e.getKey(), "vfx_face_down");
                if (down != null && down.distanceToSqr(core) < 36) { p(ParticleTypes.SOUL_FIRE_FLAME, down, 0, 0.1, 0); p(ParticleTypes.END_ROD, down.add(rnd(0.5)), 0, 0.12, 0); }
            }
        }
        for (net.minecraft.world.entity.player.Player fp : PropulsionClient.gliding(1f)) {
            Vec3 d = fp.getViewVector(1f).scale(-1).normalize();
            Vec3[] fl = new Vec3[] {fp.position().add(0, fp.getBbHeight() * 0.5, 0).add(d.scale(0.62))};
            p(ParticleTypes.SOUL_FIRE_FLAME, fl[0], d.x * 0.25, d.y * 0.25, d.z * 0.25);
            p(ParticleTypes.SOUL_FIRE_FLAME, fl[0].add(d.scale(0.3)), d.x * 0.3, d.y * 0.3, d.z * 0.3);
            if ((tickNo & 1) == 0) p(ParticleTypes.FIREWORK, fl[0].add(d.scale(0.2)), d.x * 0.15 + (R.nextDouble() - 0.5) * 0.05, d.y * 0.15, d.z * 0.15 + (R.nextDouble() - 0.5) * 0.05);
        }
        for (Entity en : mc.level.entitiesForRendering()) {
            if (en instanceof AdmiralBolt bolt && bolt.isAlive()) {
                Vec3 v = bolt.getDeltaMovement();
                p(ParticleTypes.END_ROD, bolt.position(), -v.x * 0.02, -v.y * 0.02, -v.z * 0.02);
                p(ParticleTypes.SOUL_FIRE_FLAME, bolt.position().subtract(v.scale(0.5)), 0, 0, 0);
            }
        }
    }

    private VanillaVfx() {}
}
