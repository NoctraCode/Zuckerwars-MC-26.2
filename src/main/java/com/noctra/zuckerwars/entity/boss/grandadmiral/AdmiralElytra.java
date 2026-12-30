package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Elytra chase + elytra stagger (update2 item 7). Starts when an attacker glides within 150 blocks; follows a point 10 ticks
 * ahead of the glider, 2 blocks behind/above, at target speed + 4 bps (cap 40, update3; config max fly speed). Melee in the air with
 * aerial_combo_string / melee_combo_chain, air slam and singles. 3 counted hits from a gliding player within 200 t
 * (AABB distance <= 5) -> STAGGER_FALL (stagger_fall_tumble 40 t: lands at t21, recovered t35, takeoff t37), then 200 t immunity.
 */
final class AdmiralElytra {
    private static final String K = "item7_elytra_chase.";
    private final ZuckerborgGrandAdmiral boss;
    @Nullable UUID glider;
    private long notGlidingSince = -1, beyondSince = -1;
    long airSlamReadyAt, comboReadyAt;
    private final Map<UUID, long[]> hits = new HashMap<>(); // {count, windowStart, lastGlidingTick}
    long immuneUntil;
    private double fallY0, fallH;
    private double speedBpt;

    AdmiralElytra(ZuckerborgGrandAdmiral boss) { this.boss = boss; }

    private long now() { return boss.level().getGameTime(); }

    void resetCounters() { hits.clear(); }

    /** Pick a gliding attacker (score bonus +300 = it wins over others). */
    @Nullable ServerPlayer findGlider() {
        if (boss.level().getServer() == null || !boss.memory.fightActive) return null;
        double range = AdmiralTuning.d(K + "start_range_blocks", 150);
        ServerPlayer best = null;
        double bestScore = -1e9;
        for (AdmiralMemory.AttackerRecord r : boss.memory.attackers.values()) {
            ServerPlayer p = boss.level().getServer().getPlayerList().getPlayer(r.uuid);
            if (!AdmiralMemory.validAttacker(p) || p.level() != boss.level() || !p.isFallFlying()) continue;
            double d = p.distanceTo(boss);
            if (d > range) continue;
            double s = AdmiralTuning.d(K + "target_score_bonus", 300) + r.recentDamage - d * 0.5;
            if (s > bestScore) { bestScore = s; best = p; }
        }
        return best;
    }

    boolean tryStart() {
        ServerPlayer p = findGlider();
        if (p == null) return false;
        glider = p.getUUID();
        boss.memory.currentTarget = glider;
        boss.memory.targetLockUntil = now() + 100;
        notGlidingSince = -1;
        beyondSince = -1;
        speedBpt = boss.getDeltaMovement().length();
        boss.setTemporaryFlight(true);
        boss.setNoGravity(true);
        boss.setState(AdmiralState.ELYTRA_CHASE);
        return true;
    }

    @Nullable ServerPlayer target() {
        if (glider == null || boss.level().getServer() == null) return null;
        ServerPlayer p = boss.level().getServer().getPlayerList().getPlayer(glider);
        return AdmiralMemory.validAttacker(p) && p.level() == boss.level() ? p : null;
    }

    /** Steering toward the follow point; also used while attacking (keep velocity matching). */
    void steer(ServerPlayer t) {
        Vec3 v = t.getDeltaMovement();
        Vec3 lead = t.position().add(v.scale(AdmiralTuning.d(K + "lead_ticks", 10)));
        Vec3 back = v.lengthSqr() > 1e-4 ? v.normalize().scale(-2) : Vec3.ZERO;
        Vec3 aim = lead.add(back).add(0, 2, 0);
        double dist = boss.distanceTo(t);
        double maxBps = AdmiralTuning.d(K + (boss.phase >= 3 ? "max_speed_bps_p3" : "max_speed_bps_p1_p2"), 40);
        maxBps = Math.min(maxBps, com.noctra.zuckerwars.config.ZuckerwarsConfig.maxFlyBps());
        double want = Math.min(maxBps, v.length() * 20 + AdmiralTuning.d(K + "speed_over_target_bps", 4));
        if (dist < AdmiralTuning.d(K + "keep_dist_blocks", 3)) want = Math.max(4, v.length() * 20 - 2);
        else if (dist > AdmiralTuning.d(K + "max_dist_blocks", 5)) want = maxBps;
        double accel = AdmiralTuning.d(K + "accel_bpt_per_tick", 0.25);
        double wantBpt = want / 20.0;
        speedBpt += Math.max(-accel, Math.min(accel, wantBpt - speedBpt));
        boss.flyTo(aim, Math.max(4, speedBpt * 20), 0.3);
        boss.faceTowards(t.position(), (float) AdmiralTuning.d(K + (boss.phase >= 3 ? "turn_deg_per_tick_p3" : "turn_deg_per_tick"), boss.phase >= 3 ? 20 : 15));
        if (speedBpt * 20 > 30 && boss.tickCount % 4 == 0) {
            BossVfx.send(boss.serverLevel(), VfxKind.MACH_CONE, boss.getId(), boss.position().add(0, 2.5, 0), boss.getDeltaMovement(), boss.phase, 6, (float) (speedBpt * 20 / 40));
        }
    }

    void tick() {
        ServerPlayer t = target();
        long n = now();
        if (t == null) { end(); return; }
        if (!t.isFallFlying()) { if (notGlidingSince < 0) notGlidingSince = n; } else notGlidingSince = -1;
        if (notGlidingSince >= 0 && n - notGlidingSince >= AdmiralTuning.i(K + "end_if_not_gliding_ticks", 10)) { end(); return; }
        if (boss.distanceTo(t) > AdmiralTuning.d(K + "end_if_beyond_blocks", 150)) { if (beyondSince < 0) beyondSince = n; } else beyondSince = -1;
        if (beyondSince >= 0 && n - beyondSince >= AdmiralTuning.i(K + "end_if_beyond_ticks", 40)) { end(); return; }
        steer(t);
        boss.setTargetId(t.getId());
        if (n < boss.gapUntil) return;
        double dist = boss.distanceTo(t);
        double horiz = Math.hypot(t.getX() - boss.getX(), t.getZ() - boss.getZ());
        double above = boss.getY() - t.getY();
        if (n >= comboReadyAt && dist <= 5) {
            AttackDef pick = boss.getRandom().nextInt(100) < AdmiralTuning.i(K + "attacks.aerial_combo_string.weight", 60) ? AttackDef.AERIAL_COMBO : AttackDef.COMBO_A;
            comboReadyAt = n + pick.totalTicks() + AdmiralTuning.i(K + "attacks.combo_cooldown_ticks", 240);
            boss.requestAttack(pick, t);
            return;
        }
        double[] ab = AdmiralTuning.doubles(K + "attacks.air_slam.requires_above_target_blocks", new double[] {2, 5});
        if (n >= airSlamReadyAt && above >= ab[0] && above <= ab[1] && horiz <= AdmiralTuning.d(K + "attacks.air_slam.requires_horizontal_within_blocks", 5)) {
            airSlamReadyAt = n + AdmiralTuning.i(K + "attacks.air_slam.cooldown_ticks", 160);
            boss.requestAttack(AttackDef.AIR_SLAM, t);
            return;
        }
        if (dist <= AdmiralTuning.d(K + "attacks.single_range_blocks", 3.4)) {
            AttackDef[] s = {AttackDef.JAB_LEFT, AttackDef.CROSS_RIGHT, AttackDef.UPPERCUT};
            boss.requestAttack(s[boss.getRandom().nextInt(s.length)], t);
        }
    }

    void end() {
        glider = null;
        if (boss.state == AdmiralState.ELYTRA_CHASE) boss.resume();
    }

    /** Hurt accepted from a player: count elytra hits. Returns true if a stagger started. */
    boolean onHit(ServerPlayer sp) {
        long n = now();
        if (n < immuneUntil || boss.state == AdmiralState.STAGGER_FALL || boss.state.invulnerable() || boss.state.portal()) return false;
        if (!sp.isFallFlying()) return false;
        double gap = aabbGap(sp);
        if (gap > AdmiralTuning.d(K + "stagger.hit_counts_if_dist", 5.0)) return false;
        long[] h = hits.computeIfAbsent(sp.getUUID(), k -> new long[] {0, n, n});
        if (n - h[1] > AdmiralTuning.i(K + "stagger.window_ticks", 200) || n - h[2] > 20) { h[0] = 0; h[1] = n; }
        h[0]++;
        h[2] = n;
        if (h[0] >= AdmiralTuning.i(K + "stagger.hits_needed", 3)) {
            hits.clear();
            startStaggerFall();
            return true;
        }
        return false;
    }

    private double aabbGap(ServerPlayer sp) {
        var a = boss.getBoundingBox();
        var b = sp.getBoundingBox();
        double dx = Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
        double dy = Math.max(0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
        double dz = Math.max(0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    void startStaggerFall() {
        if (boss.getY() < boss.level().getMinY() + AdmiralTuning.d(K + "stagger.abort_if_y_below_min_build_plus_blocks", 10)) return;
        if (boss.attack != null) boss.cancelAttack();
        boss.setState(AdmiralState.STAGGER_FALL);
        boss.triggerAnim("main", "stagger_fall_tumble");
        fallY0 = boss.getY();
        fallH = Math.max(0, boss.getY() - boss.groundY(boss.getX(), boss.getZ()));
        BossVfx.send(boss.serverLevel(), VfxKind.STAGGER_SPARK, boss.getId(), boss.position().add(0, 2.5, 0), Vec3.ZERO, boss.phase, 12, 1f);
    }

    /** Drives the fall so he lands at clip tick 21 (ground contact), dazed until 35, takes off at 37, ends at 40. */
    void tickStaggerFall() {
        int t = boss.stateTicks;
        Vec3 v = boss.getDeltaMovement();
        boss.getNavigation().stop();
        if (t <= 21) {
            boss.setNoGravity(true);
            double u = t / 21.0;
            double y = fallY0 - fallH * u * u;
            boss.setDeltaMovement(v.x * 0.3, 0, v.z * 0.3);
            if (boss.level().noCollision(boss, boss.getBoundingBox().move(0, y - boss.getY(), 0))) boss.setPos(boss.getX(), y, boss.getZ());
            else boss.setDeltaMovement(v.x * 0.3, -0.5, v.z * 0.3);
        } else if (t < 37) {
            boss.setNoGravity(false);
            boss.setDeltaMovement(0, Math.min(0, v.y), 0);
        } else {
            boss.setNoGravity(true);
            boss.setDeltaMovement(0, 0.15, 0);
        }
        if (t >= AdmiralTuning.i(K + "stagger.duration_ticks", 40)) {
            immuneUntil = now() + AdmiralTuning.i(K + "stagger.immunity_after_ticks", 200);
            boss.stopTriggeredAnim("main", "stagger_fall_tumble");
            boss.resume();
        }
    }
}
