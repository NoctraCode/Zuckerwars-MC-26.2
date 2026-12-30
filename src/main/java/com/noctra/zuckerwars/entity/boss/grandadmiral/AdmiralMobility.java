package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Stuck detection, UNSTICK_HOP (update2 item 6) and the stuck TELEPORT (item 3). Never breaks blocks.
 * Teleport: cooldown 400 t (20 s, update3) from the move tick, only during a player fight; up to 48 candidates (24 directed in a +-45 deg cone,
 * 5-10 blocks, dy -4..+6; 24 uniform in a radius-10 sphere) plus a line probe; floor snap (6 down) in ground modes.
 * Clip teleport_blink (8 t, overlay controller): blink-out VFX t3, move t4 (re-validated), immune t3-5, enderman sound pitch 0.6.
 */
final class AdmiralMobility {
    private static final Set<Block> HAZARDS = Set.of(Blocks.CACTUS, Blocks.SWEET_BERRY_BUSH, Blocks.POWDER_SNOW, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.COBWEB);
    private static final String T = "item3_stuck_teleport.";
    private static final String H = "item6_melee_close.unstick_hop.";

    private final ZuckerborgGrandAdmiral boss;
    // stuck tracking
    double bestDist = Double.MAX_VALUE;
    long bestAt;
    @Nullable Vec3 lastMovePos;
    long lastMoveAt;
    int pathFails, flightBlocked;
    // teleport
    long teleportReadyAt;
    private int retries;
    private long retryAt;
    private @Nullable Vec3 dest;
    // unstick hop
    private final ArrayDeque<Long> hops = new ArrayDeque<>();
    private int hopIndex;
    private double hopBest;
    private @Nullable Vec3 hopDir;

    AdmiralMobility(ZuckerborgGrandAdmiral boss) { this.boss = boss; }

    private long now() { return boss.level().getGameTime(); }

    void reset() {
        bestDist = Double.MAX_VALUE;
        bestAt = now();
        lastMovePos = boss.position();
        lastMoveAt = now();
        pathFails = 0;
        flightBlocked = 0;
    }

    /** Called every tick while approaching a foe. */
    void track(LivingEntity f) {
        long n = now();
        double d = boss.distanceTo(f);
        if (d < bestDist - AdmiralTuning.d(T + "stuck_detection.min_progress_blocks", 2)) { bestDist = d; bestAt = n; }
        if (lastMovePos == null || boss.position().distanceTo(lastMovePos) >= AdmiralTuning.d(T + "stuck_detection.physical_stuck_min_move_blocks", 0.5)) {
            lastMovePos = boss.position();
            lastMoveAt = n;
        }
    }

    boolean stuck(LivingEntity f, boolean flight) {
        long n = now();
        double d = boss.distanceTo(f);
        double minDist = flight ? AdmiralTuning.d(T + "stuck_detection.applies_when_dist_gt_ring_radius_plus_blocks_flight", 8) + 24
            : AdmiralTuning.d(T + "stuck_detection.applies_when_dist_gt_blocks_melee", 5);
        if (d <= minDist) return false;
        if (n - bestAt >= AdmiralTuning.i(T + "stuck_detection.window_ticks", 60)) return true;
        if (n - lastMoveAt >= AdmiralTuning.i(T + "stuck_detection.physical_stuck_window_ticks", 40)) return true;
        if (pathFails >= AdmiralTuning.i(T + "stuck_detection.path_fail_consecutive_replans", 3)) return true;
        return flight && flightBlocked >= AdmiralTuning.i(T + "stuck_detection.flight_blocked_ticks", 40);
    }

    /** Melee stuck rule (item 6): bestDist did not improve by 1.0 in 40 t while farther than 3. */
    boolean meleeStuck(LivingEntity f, double improvedBest, long improvedAt) {
        return boss.distanceTo(f) > AdmiralTuning.d("item6_melee_close.stuck.only_if_dist_gt_blocks", 3)
            && now() - improvedAt >= AdmiralTuning.i("item6_melee_close.stuck.window_ticks", 40);
    }

    // ------------------------------------------------------------ unstick hop

    boolean canHop() {
        long n = now();
        int window = AdmiralTuning.i(H + "max_hops_window_ticks", 200);
        while (!hops.isEmpty() && n - hops.peekFirst() > window) hops.pollFirst();
        return hops.size() < AdmiralTuning.i(H + "max_hops", 3);
    }

    void startHop(LivingEntity f) {
        hopIndex = hops.size();
        hops.addLast(now());
        hopBest = boss.distanceTo(f);
        Vec3 back = boss.position().subtract(f.position()).multiply(1, 0, 1);
        if (back.lengthSqr() < 1e-4) back = boss.getLookAngle().multiply(-1, 0, -1);
        double[] side = AdmiralTuning.doubles(H + "side_angle_deg", new double[] {0, 45, -45});
        double ang = side[Math.min(hopIndex, side.length - 1)];
        hopDir = back.normalize().yRot((float) Math.toRadians(ang));
        boss.setTemporaryFlight(true);
        boss.setState(AdmiralState.UNSTICK_HOP);
    }

    /** UNSTICK_HOP: rise + back (12 t), hover 10 t, fly approach 10 bps up to 40 t. */
    void tickHop(@Nullable LivingEntity f) {
        if (f == null) { boss.resume(); return; }
        int t = boss.stateTicks;
        int hopTicks = AdmiralTuning.i(H + "hop_ticks", 12);
        int hover = AdmiralTuning.i(H + "hover_after_ticks", 10);
        int approach = AdmiralTuning.i(H + "approach_fly_max_ticks", 40);
        double[] ups = AdmiralTuning.doubles(H + "up_blocks", new double[] {4, 8, 12});
        double up = ups[Math.min(hopIndex, ups.length - 1)];
        boss.setNoGravity(true);
        boss.getNavigation().stop();
        if (t <= hopTicks) {
            double backBpt = AdmiralTuning.d(H + "back_blocks", 3) / hopTicks;
            Vec3 v = (hopDir == null ? Vec3.ZERO : hopDir.scale(backBpt)).add(0, up / hopTicks, 0);
            if (!boss.level().noCollision(boss, boss.getBoundingBox().move(v))) v = new Vec3(0, up / hopTicks, 0);
            boss.setDeltaMovement(v);
            boss.faceTowards(f.position(), 20f);
        } else if (t <= hopTicks + hover) {
            boss.hoverStill();
            boss.faceTowards(f.position(), 20f);
        } else {
            boss.flyTo(f.position().add(0, 1, 0), AdmiralTuning.d(H + "approach_fly_bps", 10), 1.8);
            double d = boss.distanceTo(f);
            if (d < hopBest - AdmiralTuning.d(H + "success_if_dist_lt_best_minus_blocks", 1)
                && d <= AdmiralTuning.d("item6_melee_close.return_to_melee_within_blocks", 10)) {
                reset();
                boss.setTemporaryFlight(false);
                boss.setState(AdmiralState.CHASE);
                return;
            }
            if (t > hopTicks + hover + approach) {
                reset();
                if (canHop() && hops.size() < 2) startHop(f);
                else if (teleportReady() && tryStartTeleport(f)) return;
                else if (canHop()) startHop(f);
                else { boss.setTemporaryFlight(false); boss.setState(AdmiralState.UNREACHABLE); }
            }
        }
    }

    // ------------------------------------------------------------ teleport

    boolean teleportReady() {
        if (!AdmiralTuning.b(T + "enabled", true) || !boss.memory.fightActive || boss.mobFight.active) return false;
        return now() >= teleportReadyAt && now() >= retryAt;
    }

    boolean tryStartTeleport(LivingEntity f) {
        Vec3 c = sample(f);
        if (c == null) {
            retryAt = now() + AdmiralTuning.i(T + "sampling.retry_if_none_ticks", 20);
            if (++retries >= AdmiralTuning.i(T + "sampling.max_retries", 3)) { retries = 0; reset(); }
            return false;
        }
        retries = 0;
        dest = c;
        if (boss.attack != null) boss.cancelAttack();
        boss.setState(AdmiralState.TELEPORT);
        boss.triggerAnim("overlay", "teleport_blink");
        return true;
    }

    boolean immune() {
        if (boss.state != AdmiralState.TELEPORT) return false;
        int[] w = AdmiralTuning.ints(T + "animation.damage_immune_ticks", new int[] {3, 5});
        return boss.stateTicks >= w[0] && boss.stateTicks <= w[1];
    }

    void tickTeleport(@Nullable LivingEntity f) {
        int t = boss.stateTicks;
        if (boss.flyingMode()) boss.hoverStill(); else boss.getNavigation().stop();
        ServerLevel sl = boss.serverLevel();
        if (t == AdmiralTuning.i(T + "animation.blink_out_vfx_tick", 3)) BossVfx.send(sl, VfxKind.TELEPORT_OUT, boss.getId(), boss.position().add(0, 2.5, 0), Vec3.ZERO, boss.phase, 10, 1f);
        if (t == AdmiralTuning.i(T + "animation.move_tick", 4) && dest != null) {
            if (valid(dest, f, flightMode()) != null) {
                sl.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 2f,
                    (float) AdmiralTuning.d(T + "animation.sound_pitch", 0.6));
                boss.teleportTo(dest.x, dest.y, dest.z);
                boss.setDeltaMovement(Vec3.ZERO);
                teleportReadyAt = now() + AdmiralTuning.i(T + "cooldown_ticks", 400);
                if (f != null) boss.faceTowards(f.position(), 360f);
                sl.playSound(null, dest.x, dest.y, dest.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 2f, 0.6f);
                BossVfx.send(sl, VfxKind.TELEPORT_IN, boss.getId(), dest.add(0, 2.5, 0), Vec3.ZERO, boss.phase, 10, 1f);
                boss.elytra.resetCounters();
            } else retryAt = now() + 20; // destination became invalid: no cooldown spent
            dest = null;
        }
        if (t >= AdmiralTuning.i(T + "animation.end_tick", 8)) {
            reset();
            boss.resume();
        }
    }

    boolean flightMode() { return boss.flyingMode() || boss.state == AdmiralState.ELYTRA_CHASE; }

    @Nullable Vec3 sample(LivingEntity f) {
        boolean flight = flightMode();
        var rng = boss.getRandom();
        Vec3 bp = boss.position();
        Vec3 toT = f.position().subtract(bp);
        double curDist = toT.length();
        boolean curLos = los(bp, f);
        Vec3 dirH = toT.multiply(1, 0, 1).lengthSqr() < 1e-4 ? boss.getLookAngle().multiply(1, 0, 1) : toT.multiply(1, 0, 1).normalize();
        List<Vec3> cands = new ArrayList<>();
        double[] dd = AdmiralTuning.doubles(T + "sampling.directed_dist_blocks", new double[] {5, 10});
        double[] dy = AdmiralTuning.doubles(T + "sampling.directed_dy_blocks", new double[] {-4, 6});
        double cone = AdmiralTuning.d(T + "sampling.directed_cone_half_deg", 45);
        double maxR = AdmiralTuning.d(T + "max_radius_blocks", 10);
        for (int k = 0; k < AdmiralTuning.i(T + "sampling.directed_candidates", 24); k++) {
            double a = Math.toRadians((rng.nextDouble() * 2 - 1) * cone);
            double dist = dd[0] + rng.nextDouble() * (dd[1] - dd[0]);
            cands.add(bp.add(dirH.yRot((float) a).scale(dist)).add(0, dy[0] + rng.nextDouble() * (dy[1] - dy[0]), 0));
        }
        for (int k = 0; k < AdmiralTuning.i(T + "sampling.uniform_sphere_candidates", 24); k++) {
            Vec3 v = new Vec3(rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian());
            if (v.lengthSqr() < 1e-6) continue;
            cands.add(bp.add(v.normalize().scale(maxR * Math.cbrt(rng.nextDouble()))));
        }
        Vec3 line = toT.normalize();
        for (double s = Math.min(maxR, curDist - 2.5); s >= 3; s -= AdmiralTuning.d(T + "sampling.line_probe_step_blocks", 1)) cands.add(bp.add(line.scale(s)));
        Vec3 best = null;
        double bestScore = -1e9;
        for (Vec3 c0 : cands) {
            Vec3 c = valid(c0, f, flight);
            if (c == null) continue;
            double nd = c.distanceTo(f.position());
            boolean nl = los(c, f);
            if (nd > curDist - AdmiralTuning.d(T + "sampling.must_improve_target_dist_by_blocks", 1) && !(nl && !curLos)) continue;
            double score = (curDist - nd) + (nl ? AdmiralTuning.d(T + "sampling.score.los_bonus", 8) : 0)
                - AdmiralTuning.d(T + "sampling.score.dy_penalty_per_block", 0.25) * Math.abs(c.y - bp.y);
            if (score > bestScore) { bestScore = score; best = c; }
        }
        return best;
    }

    private boolean los(Vec3 from, LivingEntity f) {
        Vec3 eye = from.add(0, 4.5, 0);
        return boss.level().clip(new ClipContext(eye, f.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getType() == HitResult.Type.MISS;
    }

    /** Validates (and floor-snaps in ground modes) a candidate; null if rejected. */
    @Nullable Vec3 valid(Vec3 c, @Nullable LivingEntity f, boolean flight) {
        ServerLevel level = boss.serverLevel();
        Vec3 p = c;
        if (!flight) {
            BlockPos start = BlockPos.containing(c);
            Vec3 snapped = null;
            for (int k = 0; k <= AdmiralTuning.i(T + "sampling.floor_scan_down_blocks", 6); k++) {
                BlockPos below = start.below(k + 1);
                if (!level.isLoaded(below)) return null;
                BlockState s = level.getBlockState(below);
                if (s.isFaceSturdy(level, below, Direction.UP)) { snapped = new Vec3(c.x, below.getY() + 1, c.z); break; }
            }
            if (snapped == null) return null;
            p = snapped;
        }
        double moved = p.distanceTo(boss.position());
        if (moved < AdmiralTuning.d(T + "sampling.min_move_blocks", 3) || moved > AdmiralTuning.d(T + "max_radius_blocks", 10) + 0.01) return null;
        if (f != null && p.distanceTo(f.position()) < AdmiralTuning.d(T + "sampling.min_dist_from_target_blocks", 2.5)) return null;
        double[] ym = AdmiralTuning.doubles(T + "sampling.y_margin_from_build_limits_blocks", new double[] {1, 6});
        if (p.y < level.getMinY() + ym[0] || p.y + 5 > level.getMaxY() - ym[1]) return null;
        BlockPos bp = BlockPos.containing(p);
        if (!level.isLoaded(bp) || !level.getWorldBorder().isWithinBounds(bp)) return null;
        AABB box = boss.getType().getDimensions().makeBoundingBox(p).inflate(AdmiralTuning.d(T + "sampling.aabb_inflate_blocks", 0.1));
        if (!level.noCollision(boss, box)) return null;
        if (level.containsAnyLiquid(box)) return null;
        for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - 1, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState s = level.getBlockState(q);
            if (HAZARDS.contains(s.getBlock()) || s.is(ModBlocks.BOSS_PORTAL.get())) return null;
        }
        return p;
    }

    static float wrap(float d) { return Mth.wrapDegrees(d); }
}
