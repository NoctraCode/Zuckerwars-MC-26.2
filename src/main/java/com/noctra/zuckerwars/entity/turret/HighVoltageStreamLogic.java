package com.noctra.zuckerwars.entity.turret;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * update10 (Steps 1 & 2): Shared high-voltage flamethrower-style particle stream geometry,
 * block-impact raycast, and instant 4 DPS (no drop-off) damage logic for both
 * Zuckerborg High Voltage Sentry Turret and High Voltage AI Sentry Turret.
 */
public final class HighVoltageStreamLogic {
    /** Stream cylinder radius (0.5 blocks = 1-block-thick particle stream). */
    public static final double STREAM_RADIUS = 0.5;
    /** Radius around block impact where the particle stream fans out along the surface. */
    public static final double SURFACE_FAN_RADIUS = 3.0;
    /** Damage tick cadence: 10 ticks (0.5s) at dps/2.0 = exact 4.0 HP/s, instant on first entry. */
    public static final int DAMAGE_INTERVAL_TICKS = 10;

    public record StreamTrace(
        Vec3 muzzle,
        Vec3 dir,
        Vec3 endPos,
        double distance,
        boolean hitBlock,
        @Nullable Direction hitFace
    ) {}

    /** Unit direction vector from Minecraft yaw/pitch degrees (matches TurretRenderer head orientation). */
    public static Vec3 lookVector(float yawDeg, float pitchDeg) {
        float yawRad = yawDeg * Mth.DEG_TO_RAD;
        float pitchRad = pitchDeg * Mth.DEG_TO_RAD;
        double cosP = Math.cos(pitchRad);
        return new Vec3(-Math.sin(yawRad) * cosP, -Math.sin(pitchRad), Math.cos(yawRad) * cosP).normalize();
    }

    /** World-space position of the Tesla coil discharge electrode tip at the end of the barrel. */
    public static Vec3 teslaCoilTip(Vec3 turretBasePos, float yawDeg, float pitchDeg) {
        Vec3 pivot = turretBasePos.add(0.0, 1.56, 0.0);
        return pivot.add(lookVector(yawDeg, pitchDeg).scale(0.96));
    }

    /** Raycasts from the Tesla coil tip up to maxRange blocks to locate stream termination / block impact. */
    public static StreamTrace trace(Level level, Mob turret, float yawDeg, float pitchDeg, double maxRange) {
        Vec3 muzzle = teslaCoilTip(turret.position(), yawDeg, pitchDeg);
        Vec3 dir = lookVector(yawDeg, pitchDeg);
        Vec3 maxEnd = muzzle.add(dir.scale(maxRange));
        BlockHitResult hit = level.clip(new ClipContext(muzzle, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, turret));
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 end = hit.getLocation();
            return new StreamTrace(muzzle, dir, end, muzzle.distanceTo(end), true, hit.getDirection());
        }
        return new StreamTrace(muzzle, dir, maxEnd, maxRange, false, null);
    }

    /**
     * Deals instant damage at the configured DPS (default 4.0 HP/s, zero drop-off over full range)
     * to every eligible entity inside the 1-block-thick stream or the 3-block surface fan-out zone.
     */
    public static int applyStreamDamage(
            ServerLevel level,
            Mob turret,
            StreamTrace trace,
            double dps,
            Predicate<LivingEntity> canDamage,
            Map<UUID, Long> lastHitTick) {
        long now = level.getGameTime();
        // Prune stale entries occasionally
        if ((now & 31L) == 0L && !lastHitTick.isEmpty()) {
            Iterator<Map.Entry<UUID, Long>> it = lastHitTick.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue() > 80L) it.remove();
            }
        }

        double inflate = trace.hitBlock() ? SURFACE_FAN_RADIUS + 1.0 : STREAM_RADIUS + 1.0;
        AABB searchBox = new AABB(trace.muzzle(), trace.endPos()).inflate(inflate);
        DamageSource source = new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.LIGHTNING_BOLT),
            turret, turret);
        float hitDamage = (float) (dps * (DAMAGE_INTERVAL_TICKS / 20.0));
        int hits = 0;

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, searchBox, canDamage)) {
            if (!isInsideStreamOrFan(target, trace)) continue;
            Long prev = lastHitTick.get(target.getUUID());
            if (prev != null && now - prev < DAMAGE_INTERVAL_TICKS) continue;
            lastHitTick.put(target.getUUID(), now);
            // Reset vanilla i-frames only when our own 0.5s cadence allows a fresh instant tick
            target.invulnerableTime = 0;
            if (target.hurtServer(level, source, hitDamage)) {
                hits++;
            }
        }
        return hits;
    }

    /** True if the entity intersects the 1-block-thick stream cylinder or the 3-block surface fan-out zone. */
    public static boolean isInsideStreamOrFan(LivingEntity entity, StreamTrace trace) {
        AABB inflated = entity.getBoundingBox().inflate(STREAM_RADIUS);
        if (inflated.contains(trace.muzzle()) || inflated.contains(trace.endPos())
                || inflated.clip(trace.muzzle(), trace.endPos()).isPresent()) {
            return true;
        }
        if (trace.hitBlock() && trace.hitFace() != null) {
            Vec3 center = entity.getBoundingBox().getCenter();
            Vec3 rel = center.subtract(trace.endPos());
            Vec3 normal = Vec3.atLowerCornerOf(trace.hitFace().getUnitVec3i());
            double alongNormal = rel.dot(normal);
            if (alongNormal >= -0.75 && alongNormal <= 1.25) {
                Vec3 tangential = rel.subtract(normal.scale(alongNormal));
                if (tangential.lengthSqr() <= SURFACE_FAN_RADIUS * SURFACE_FAN_RADIUS) {
                    return true;
                }
            }
        }
        return false;
    }

    private HighVoltageStreamLogic() {}
}
