package com.noctra.zuckerwars.entity.turret;

import org.jspecify.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * update10 (Step 3): Exact discrete tick-based Minecraft arrow ballistic solver
 * for Portable AI Sentry Turret and Zuckerborg Turret.
 *
 * Follows parts 1-4 of the exact ballistic aiming specification:
 * - Part 1: Fixed arrow constants (v0 = 3.0 blocks/tick, drag = 0.99, gravity = 0.05)
 *           and displacements (dx, dz, R = hypot(dx, dz), dy = targetPos.y - muzzlePos.y).
 * - Part 2: Exact discrete arrow height at horizontal distance R:
 *           term = R / (300.0 * cos(theta)), t = ln(1 - term) / ln(0.99),
 *           yAtR = R * tan(theta) - 5.0 * (t - R / (3.0 * cos(theta))).
 * - Part 3: Exact low-arc pitch solver using the 24-iteration bisection loop.
 * - Part 4: Unit launch velocity vector (vx, vy, vz) and turret yaw/pitch rotation.
 */
public final class TurretBallistics {
    public static final double V0 = 3.0;
    public static final double DRAG = 0.99;
    public static final double GRAVITY = 0.05;
    public static final double LN_DRAG = Math.log(DRAG);
    public static final double MIN_RANGE = 1.0;
    public static final double MAX_RANGE = 118.5;

    /** Solved launch parameters for spawning the arrow and orienting the turret head. */
    public record LaunchSolution(
        double thetaRad,
        float yawDeg,
        float pitchDeg,
        double vx,
        double vy,
        double vz,
        double horizontalDist,
        double deltaY
    ) {}

    /** Part 1: Target aim point is the entity's exact center of mass. */
    public static Vec3 targetCenterOfMass(LivingEntity target) {
        return new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
    }

    /**
     * Part 2: Exact closed-form discrete arrow height y(theta) at horizontal distance R.
     * Returns Double.NEGATIVE_INFINITY if air drag stalls the arrow before reaching R.
     */
    public static double exactArrowHeight(double R, double theta) {
        double cosT = Math.cos(theta);
        double term = R / (300.0 * cosT);
        if (term >= 0.9999) {
            return Double.NEGATIVE_INFINITY;
        }
        double t = Math.log(1.0 - term) / LN_DRAG;
        return R * Math.tan(theta) - 5.0 * (t - (R / (3.0 * cosT)));
    }

    /**
     * Part 3: Exact low-arc pitch solver using a 24-iteration bisection loop.
     * Bounds [low, high] span from steep downward shots up to the unimodal peak angle theta_peak(R),
     * guaranteeing strict monotonicity on the low arc for all distances in [1.0, 118.5] blocks.
     * Returns Double.NaN if the target is physically unreachable at v0 = 3.0.
     */
    public static double solvePitch(double R, double dy) {
        if (R < 1.0e-4) {
            return dy >= 0.0 ? Math.PI * 0.495 : -Math.PI * 0.495;
        }
        double ratio = R / 300.0;
        if (ratio >= 0.9998) {
            return Double.NaN;
        }
        double thetaMax = Math.acos(ratio);
        if (Double.isNaN(thetaMax) || thetaMax <= 1.0e-4) {
            return Double.NaN;
        }

        // Locate peak angle theta_peak(R) where exactArrowHeight(R, theta) is maximized (unimodal on (-thetaMax, thetaMax)).
        double a = -thetaMax + 1.0e-4;
        double b = thetaMax - 1.0e-4;
        final double phi = 0.6180339887498949;
        for (int i = 0; i < 28; i++) {
            double c = b - (b - a) * phi;
            double d = a + (b - a) * phi;
            if (exactArrowHeight(R, c) < exactArrowHeight(R, d)) {
                a = c;
            } else {
                b = d;
            }
        }
        double peak = 0.5 * (a + b);
        if (exactArrowHeight(R, peak) < dy) {
            return Double.NaN;
        }

        double low = -thetaMax + 1.0e-4;
        double high = peak;
        // Exact 24-iteration bisection loop (Part 3)
        for (int i = 0; i < 24; i++) {
            double mid = 0.5 * (low + high);
            double cosMid = Math.cos(mid);
            double term = R / (300.0 * cosMid);
            if (term >= 0.9999) {
                // Stalls before reaching R; need a flatter angle if aiming too steep
                high = mid;
                continue;
            }
            double t = Math.log(1.0 - term) / LN_DRAG;
            double yMid = R * Math.tan(mid) - 5.0 * (t - R / (3.0 * cosMid));
            if (yMid < dy) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return 0.5 * (low + high);
    }

    /**
     * Parts 1-4 combined: computes the exact launch vector and turret head angles
     * from muzzlePos to targetPos, or null if unreachable.
     */
    public static @Nullable LaunchSolution solve(Vec3 muzzlePos, Vec3 targetPos) {
        double dx = targetPos.x - muzzlePos.x;
        double dz = targetPos.z - muzzlePos.z;
        double R = Math.hypot(dx, dz);
        double dy = targetPos.y - muzzlePos.y;

        double theta = solvePitch(R, dy);
        if (Double.isNaN(theta)) {
            return null;
        }

        double cosT = Math.cos(theta);
        double vx, vy, vz;
        float yawDeg;
        if (R < 1.0e-4) {
            vx = 0.0;
            vy = dy >= 0.0 ? 1.0 : -1.0;
            vz = 0.0;
            yawDeg = 0.0f;
        } else {
            // Part 4: unit launch direction vector
            vx = (dx / R) * cosT;
            vy = Math.sin(theta);
            vz = (dz / R) * cosT;
            yawDeg = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        }
        // Minecraft entity pitch: negative = UP, positive = DOWN (opposite sign of +theta UP)
        float pitchDeg = (float) Mth.clamp(-Math.toDegrees(theta), -90.0, 90.0);
        return new LaunchSolution(theta, yawDeg, pitchDeg, vx, vy, vz, R, dy);
    }

    /**
     * Discrete tick-by-tick Minecraft AbstractArrow simulation for test verification.
     * Returns the interpolated arrow height y when horizontal distance reaches R (or NaN if it stalls).
     */
    public static double simulateDiscreteYAtR(double R, double theta) {
        double x = 0.0;
        double y = 0.0;
        double vx = V0 * Math.cos(theta);
        double vy = V0 * Math.sin(theta);
        for (int tick = 0; tick < 400; tick++) {
            double nx = x + vx;
            double ny = y + vy;
            if (nx >= R) {
                double frac = (R - x) / Math.max(1.0e-9, nx - x);
                return y + frac * (ny - y);
            }
            x = nx;
            y = ny;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
        }
        return Double.NaN;
    }

    /**
     * update11 (Parts 2-7): Solved 3D velocity-compensated launch parameters for airship-mounted and ground turrets.
     */
    public record CompensatedSolution(
        double flightTicks,
        Vec3 launchVec,
        Vec3 worldVel,
        float turretYawDeg,
        float turretPitchDeg
    ) {}

    /** Part 2-4: Exact required launch velocity relative to airship to intercept at tick t > 0. */
    public static Vec3 requiredLaunchVec(Vec3 muzzlePos, Vec3 vMuzzle, Vec3 targetPos, Vec3 vTarget, double t) {
        double S = 100.0 * (1.0 - Math.pow(DRAG, t)); // Sum of 0.99^k from k=0..t-1
        // Part 3: Effective displacement to intercept at tick t
        Vec3 dEff = targetPos.subtract(muzzlePos)
                .add(vTarget.scale(t))
                .subtract(vMuzzle.scale(S));
        // Part 4: Exact required launch velocity vector relative to airship
        double vx = dEff.x / S;
        double vz = dEff.z / S;
        double vy = (dEff.y + 5.0 * (t - S)) / S; // 5.0 = g / (1 - 0.99) = 0.05 / 0.01
        return new Vec3(vx, vy, vz);
    }

    /**
     * update11 (Parts 2-7): 3D Discrete Flight-Time Velocity-Compensated Ballistic Solver.
     * Handles stationary turrets (vMuzzle = Vec3.ZERO), moving/turning airship turrets, and moving targets.
     *
     * Outer search finds the smallest tick tCurr in [1..200] where requiredSpeed(tCurr) <= launchSpeed,
     * then refines t inside [tPrev, tCurr] via the exact 16-iteration bisection from Part 5.
     */
    public static @Nullable CompensatedSolution solveVelocityCompensated(
            Vec3 muzzlePos, Vec3 vMuzzle, Vec3 targetPos, Vec3 vTarget, double launchSpeed) {
        double tPrev = 0.1;
        double tCurr = -1.0;
        double prevSpeed = requiredLaunchVec(muzzlePos, vMuzzle, targetPos, vTarget, tPrev).length();
        if (prevSpeed <= launchSpeed) {
            tCurr = tPrev;
        } else {
            for (int tick = 1; tick <= 200; tick++) {
                double spd = requiredLaunchVec(muzzlePos, vMuzzle, targetPos, vTarget, tick).length();
                if (spd <= launchSpeed) {
                    tCurr = tick;
                    tPrev = Math.max(0.1, tick - 1.0);
                    break;
                }
            }
        }
        if (tCurr < 0.0) {
            return null;
        }

        // Part 5: 16-iteration bisection refinement inside [tPrev, tCurr]
        double low = tPrev;
        double high = tCurr;
        for (int i = 0; i < 16; i++) {
            double mid = 0.5 * (low + high);
            double midSpeed = requiredLaunchVec(muzzlePos, vMuzzle, targetPos, vTarget, mid).length();
            if (midSpeed > launchSpeed) {
                low = mid;
            } else {
                high = mid;
            }
        }
        double tHit = 0.5 * (low + high);

        // Part 6: Final launch vector, world velocity, and turret rotation
        Vec3 launchVec = requiredLaunchVec(muzzlePos, vMuzzle, targetPos, vTarget, tHit);
        Vec3 worldVel = launchVec.add(vMuzzle);
        double horiz = Math.hypot(launchVec.x, launchVec.z);
        float turretYaw = (float) (Math.toDegrees(Math.atan2(launchVec.z, launchVec.x)) - 90.0);
        float turretPitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(launchVec.y, horiz)), -90.0, 90.0);
        return new CompensatedSolution(tHit, launchVec, worldVel, turretYaw, turretPitch);
    }

    /** Convenience overload using standard fully-charged bow arrow launch speed (3.0 blocks/tick). */
    public static @Nullable CompensatedSolution solveVelocityCompensated(
            Vec3 muzzlePos, Vec3 vMuzzle, Vec3 targetPos, Vec3 vTarget) {
        return solveVelocityCompensated(muzzlePos, vMuzzle, targetPos, vTarget, V0);
    }

    /** Step 7: Apply worldVel to spawned projectile and sync visual orientation (do NOT call shoot() after this). */
    public static void applyWorldVelocity(net.minecraft.world.entity.Entity projectile, Vec3 worldVel) {
        projectile.setDeltaMovement(worldVel);
        double wHoriz = Math.hypot(worldVel.x, worldVel.z);
        float yRot = (float) Math.toDegrees(Math.atan2(worldVel.x, worldVel.z));
        float xRot = (float) Math.toDegrees(Math.atan2(worldVel.y, wHoriz));
        projectile.setYRot(yRot);
        projectile.setXRot(xRot);
        projectile.yRotO = yRot;
        projectile.xRotO = xRot;
    }

    /** Discrete tick-by-tick simulation of worldVel from muzzlePos for GameTest accuracy verification. */
    public static Vec3 simulateWorldPosAtTick(Vec3 muzzlePos, Vec3 worldVel, int ticks) {
        Vec3 pos = muzzlePos;
        Vec3 vel = worldVel;
        for (int i = 0; i < ticks; i++) {
            pos = pos.add(vel);
            vel = new Vec3(vel.x * DRAG, vel.y * DRAG - GRAVITY, vel.z * DRAG);
        }
        return pos;
    }

    private TurretBallistics() {}
}
