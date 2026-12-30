package com.noctra.zuckerwars.client.turret;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.client.scu.ScuGeo;
import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.HighVoltageStreamLogic;
import com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * update10 (Steps 1 & 2): Iris-hooked high-voltage flamethrower-style particle stream VFX
 * for both ZuckerborgHighVoltageTurret and HighVoltageSentryTurret.
 *
 * - Emits a constant 1-block-thick stream of high-voltage plasma/arc particles lasting 2 seconds (40 ticks)
 *   with zero gravity drop-off up to 20 blocks.
 * - When a particle hits a block, it fans out across the surface of the 3 blocks around the impact point,
 *   conforming to surface shape (climbing ledges/walls and wrapping corners), slowing its momentum, and
 *   fading out and removing itself after 2 seconds (40 ticks).
 * - All geometry is submitted through VfxRenderTypes.energy() (IrisCompat / assignPipeline with vanilla fallback).
 */
public final class HighVoltageVfxClient {
    private static final int[] CORE = { 232, 252, 255 };
    private static final int[] ARC = { 38, 198, 255 };
    private static final int[] DEEP = { 16, 104, 255 };
    private static final int MAX_PARTICLES = 900;
    private static final int LIFETIME_TICKS = 40; // 2.0 seconds

    private static final List<HvParticle> PARTICLES = new ArrayList<>(512);
    private static long rngSeed = 0x5EED10A1L;

    private static final class HvParticle {
        Vec3 pos;
        Vec3 prevPos;
        Vec3 vel;
        Vec3 impactOrigin;
        Vec3 normal;
        boolean fanning;
        int age;
        int fanAge;
        int maxAge;
        float size;
        long seed;
    }

    public static void clear() { PARTICLES.clear(); }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(HighVoltageVfxClient::onClientTick);
    }

    private static float nextFloat() {
        rngSeed = rngSeed * 6364136223846793005L + 1442695040888963407L;
        return ((int) (rngSeed >>> 40) & 0xFFFFFF) / (float) 0x1000000;
    }

    private static void onClientTick(ClientTickEvent.Post ev) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) {
            if (level == null) PARTICLES.clear();
            return;
        }

        // 1. Spawn new stream particles from every firing High Voltage turret
        for (Entity e : level.entitiesForRendering()) {
            if (!e.isAlive()) continue;
            boolean firing = false;
            float yaw = 0f, pitch = 0f, maxDist = 20f;
            if (e instanceof ZuckerborgHighVoltageTurret hv && hv.isFiring()) {
                firing = true;
                yaw = hv.turretYaw();
                pitch = hv.turretPitch();
                maxDist = Math.max(1.0f, hv.streamDistance());
            } else if (e instanceof HighVoltageSentryTurret hs && hs.isFiring()) {
                firing = true;
                yaw = hs.turretYaw();
                pitch = hs.turretPitch();
                maxDist = Math.max(1.0f, hs.streamDistance());
            }
            if (!firing) continue;

            Vec3 muzzle = HighVoltageStreamLogic.teslaCoilTip(e.position(), yaw, pitch);
            Vec3 dir = HighVoltageStreamLogic.lookVector(yaw, pitch);
            // Orthonormal basis perpendicular to stream direction for 1-block-thick (radius 0.5) emission
            Vec3 upRef = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = dir.cross(upRef).normalize();
            Vec3 up = right.cross(dir).normalize();

            int spawnCount = PARTICLES.size() < MAX_PARTICLES - 12 ? 7 : 2;
            for (int i = 0; i < spawnCount && PARTICLES.size() < MAX_PARTICLES; i++) {
                float angle = nextFloat() * Mth.TWO_PI;
                float rad = (float) Math.sqrt(nextFloat()) * 0.44f; // stays inside 1-block-thick (diameter 1.0) stream
                Vec3 offset = right.scale(Math.cos(angle) * rad).add(up.scale(Math.sin(angle) * rad));
                double speed = 1.05 + nextFloat() * 0.35; // reaches 20 blocks in ~16 ticks, no drop-off
                HvParticle p = new HvParticle();
                p.pos = muzzle.add(offset.scale(0.35)).add(dir.scale(nextFloat() * 0.4));
                p.prevPos = p.pos;
                // Gentle radial expansion to fill the 1-block-thick cylinder along travel
                p.vel = dir.scale(speed).add(offset.scale(0.06));
                p.impactOrigin = muzzle;
                p.normal = dir.scale(-1.0);
                p.fanning = false;
                p.age = 0;
                p.fanAge = 0;
                // Limit free-flight lifetime so it doesn't travel far past maxDist if open air
                int flightMax = Math.min(LIFETIME_TICKS, Math.max(18, (int) Math.ceil((maxDist + 2.0) / speed)));
                p.maxAge = flightMax;
                p.size = 0.14f + nextFloat() * 0.12f;
                p.seed = rngSeed;
                PARTICLES.add(p);
            }
        }

        // 2. Step all particles (free-flight stream + surface-conforming 3-block fan-out)
        Iterator<HvParticle> it = PARTICLES.iterator();
        while (it.hasNext()) {
            HvParticle p = it.next();
            p.prevPos = p.pos;
            p.age++;

            if (!p.fanning) {
                if (p.age >= p.maxAge) {
                    it.remove();
                    continue;
                }
                Vec3 next = p.pos.add(p.vel);
                BlockHitResult hit = level.clip(new ClipContext(p.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    Direction face = hit.getDirection();
                    Vec3 n = Vec3.atLowerCornerOf(face.getUnitVec3i());
                    p.pos = hit.getLocation().add(n.scale(0.06));
                    p.impactOrigin = p.pos;
                    p.normal = n;
                    p.fanning = true;
                    p.fanAge = 0;
                    p.maxAge = LIFETIME_TICKS; // 2 seconds fade-out after hitting surface

                    // Project outward radial tangent velocity along the hit block surface
                    Vec3 t1 = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                    t1 = t1.cross(n).normalize();
                    Vec3 t2 = n.cross(t1).normalize();
                    float ang = nextFloat() * Mth.TWO_PI;
                    double fanSpeed = 0.34 + nextFloat() * 0.24; // decays over ~20 ticks to ~3-block radius
                    p.vel = t1.scale(Math.cos(ang) * fanSpeed).add(t2.scale(Math.sin(ang) * fanSpeed));
                } else {
                    p.pos = next;
                }
            } else {
                p.fanAge++;
                if (p.fanAge >= p.maxAge) {
                    it.remove();
                    continue;
                }
                // Slow momentum smoothly as it fans out across the 3-block radius
                p.vel = p.vel.scale(0.86);
                double speed = p.vel.length();
                if (speed > 0.004) {
                    Vec3 stepTarget = p.pos.add(p.vel);
                    // Clamp maximum spread to 3.0-block radius around the impact point
                    if (stepTarget.distanceToSqr(p.impactOrigin) > HighVoltageStreamLogic.SURFACE_FAN_RADIUS * HighVoltageStreamLogic.SURFACE_FAN_RADIUS) {
                        p.vel = p.vel.scale(0.4);
                        stepTarget = p.pos.add(p.vel);
                    }

                    // Surface conformance: check if we hit an upward step / wall ahead
                    BlockHitResult ahead = level.clip(new ClipContext(p.pos, stepTarget, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                    if (ahead.getType() == HitResult.Type.BLOCK) {
                        Vec3 newN = Vec3.atLowerCornerOf(ahead.getDirection().getUnitVec3i());
                        p.pos = ahead.getLocation().add(newN.scale(0.06));
                        // Re-project velocity onto the new wall surface so it conforms up ledges/walls
                        Vec3 vTan = p.vel.subtract(newN.scale(p.vel.dot(newN)));
                        if (vTan.lengthSqr() < 1e-5) {
                            vTan = p.normal.scale(speed * 0.8);
                        }
                        p.normal = newN;
                        p.vel = vTan;
                    } else {
                        // Probe underneath (-normal) to stay hugged to the surface or wrap around a corner
                        Vec3 probeEnd = stepTarget.subtract(p.normal.scale(0.28));
                        BlockHitResult under = level.clip(new ClipContext(stepTarget.add(p.normal.scale(0.08)), probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                        if (under.getType() == HitResult.Type.BLOCK) {
                            Vec3 newN = Vec3.atLowerCornerOf(under.getDirection().getUnitVec3i());
                            p.normal = newN;
                            p.pos = under.getLocation().add(newN.scale(0.06));
                        } else {
                            // Edge drop-off: wrap around the corner onto the perpendicular side face
                            Vec3 wrapStart = stepTarget.subtract(p.normal.scale(0.16));
                            Vec3 wrapEnd = wrapStart.subtract(p.vel.normalize().scale(0.35));
                            BlockHitResult corner = level.clip(new ClipContext(wrapStart, wrapEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                            if (corner.getType() == HitResult.Type.BLOCK) {
                                Vec3 newN = Vec3.atLowerCornerOf(corner.getDirection().getUnitVec3i());
                                p.normal = newN;
                                p.pos = corner.getLocation().add(newN.scale(0.06));
                                p.vel = p.vel.subtract(newN.scale(p.vel.dot(newN)));
                            } else {
                                p.pos = stepTarget;
                            }
                        }
                    }
                }
            }
        }
    }

    public static void onSubmit(SubmitCustomGeometryEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        List<Entity> firingTurrets = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!e.isAlive()) continue;
            if ((e instanceof ZuckerborgHighVoltageTurret hv && hv.isFiring())
                    || (e instanceof HighVoltageSentryTurret hs && hs.isFiring())) {
                firingTurrets.add(e);
            }
        }
        if (firingTurrets.isEmpty() && PARTICLES.isEmpty()) return;

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float time = (mc.level.getGameTime() % 24000L) + pt;
        Vec3 cam = ev.getLevelRenderState().cameraRenderState.pos;
        PoseStack ps = ev.getPoseStack();

        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, VfxRenderTypes.energy(), (pose, vc) -> {
            VfxManager.Geo g = new VfxManager.Geo(pose, vc, cam);

            // A. Continuous high-voltage plasma stream core + crackling arcs for each firing turret
            for (Entity e : firingTurrets) {
                float yaw = 0f, pitch = 0f, dist = 20f;
                int hitFace = -1;
                if (e instanceof ZuckerborgHighVoltageTurret hv) {
                    yaw = hv.turretYaw(); pitch = hv.turretPitch(); dist = hv.streamDistance(); hitFace = hv.hitFaceIndex();
                } else if (e instanceof HighVoltageSentryTurret hs) {
                    yaw = hs.turretYaw(); pitch = hs.turretPitch(); dist = hs.streamDistance(); hitFace = hs.hitFaceIndex();
                }
                Vec3 muzzle = HighVoltageStreamLogic.teslaCoilTip(e.getPosition(pt), yaw, pitch);
                Vec3 dir = HighVoltageStreamLogic.lookVector(yaw, pitch);
                Vec3 end = muzzle.add(dir.scale(Math.max(0.5, dist)));

                // Tesla coil muzzle discharge corona
                g.glow(muzzle, 0.42f, CORE, 0.95f);
                g.glow(muzzle, 0.68f, ARC, 0.55f);

                // 1-block-thick translucent electric stream envelope + hot core
                g.strip(muzzle, end, 0.48f, DEEP, 0.24f);
                g.strip(muzzle, end, 0.24f, ARC, 0.55f);
                g.strip(muzzle, end, 0.09f, CORE, 0.92f);

                // 4 jagged high-voltage lightning tendrils crackling inside the 1-block-thick stream
                int segs = Math.max(4, Math.min(20, (int) (dist * 0.9)));
                long baseSeed = (long) (time * 0.6f) * 37L + e.getId() * 19L;
                for (int b = 0; b < 4; b++) {
                    Vec3 prev = muzzle;
                    for (int s = 1; s <= segs; s++) {
                        float frac = s / (float) segs;
                        Vec3 base = muzzle.lerp(end, frac);
                        float j = (s == segs) ? 0.05f : 0.42f;
                        float ox = (ScuGeo.hash(baseSeed + b * 53L + s * 7L) - 0.5f) * 2.0f * j;
                        float oy = (ScuGeo.hash(baseSeed + b * 71L + s * 11L) - 0.5f) * 2.0f * j;
                        float oz = (ScuGeo.hash(baseSeed + b * 89L + s * 13L) - 0.5f) * 2.0f * j;
                        Vec3 next = base.add(ox, oy, oz);
                        g.strip(prev, next, 0.045f, CORE, 0.92f);
                        g.strip(prev, next, 0.11f, ARC, 0.45f);
                        prev = next;
                    }
                }

                // Bright impact splash glow where the stream meets a block
                if (hitFace >= 0) {
                    g.glow(end, 0.72f, CORE, 0.85f);
                    g.glow(end, 1.25f, ARC, 0.42f);
                }
            }

            // B. Simulated flamethrower stream particles + 3-block surface-conforming fan-out particles
            for (HvParticle p : PARTICLES) {
                Vec3 pos = p.prevPos.lerp(p.pos, pt);
                float alpha;
                if (!p.fanning) {
                    float lifeFrac = (p.age + pt) / (float) Math.max(1, p.maxAge);
                    alpha = Mth.clamp(1.0f - lifeFrac * 0.65f, 0.15f, 0.95f);
                    Vec3 tail = pos.subtract(p.vel.scale(0.85));
                    g.glow(pos, p.size * 1.6f, ARC, alpha * 0.55f);
                    g.glow(pos, p.size * 0.85f, CORE, alpha * 0.92f);
                    g.strip(tail, pos, p.size * 0.55f, ARC, alpha * 0.65f);
                } else {
                    // Smooth 2-second fade-out while fanning across the surface
                    float fadeFrac = (p.fanAge + pt) / (float) Math.max(1, p.maxAge);
                    alpha = Mth.clamp(1.0f - fadeFrac, 0.0f, 1.0f);
                    float sz = p.size * (1.25f + fadeFrac * 0.7f);
                    g.glow(pos, sz * 1.85f, DEEP, alpha * 0.38f);
                    g.glow(pos, sz * 1.15f, ARC, alpha * 0.68f);
                    g.glow(pos, sz * 0.55f, CORE, alpha * 0.90f);
                    // Surface-hugging crackling arc tendril along the tangent
                    if (p.vel.lengthSqr() > 1e-5) {
                        Vec3 back = pos.subtract(p.vel.normalize().scale(0.28 + 0.22 * (1.0f - fadeFrac)));
                        g.strip(back, pos, 0.055f, CORE, alpha * 0.80f);
                        g.strip(back, pos, 0.12f, ARC, alpha * 0.42f);
                    }
                }
            }
        });
    }

    private HighVoltageVfxClient() {}
}
