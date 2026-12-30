package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import org.jetbrains.annotations.Nullable;

import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dragon-style flight (update2 items 4 and 9): ring node graph around the smoothed target centre with A* routing
 * (DRAGON_FLIGHT approach from <= 100 blocks), the phase-3 flying attack table (bolt fly-by, swoop, charge, single bolt,
 * sweep, slam) with cooldowns / no-repeat / 40-60 t cadence, and the swoop + charge motion. Clip timings follow
 * ANIMATIONS_UPDATE2.md: fly_swoop_charge 48 t (contact 18-32, H 24), fly_charge 40 t (lock 8, dash 9-28, H 20).
 */
final class AdmiralFlight {
    private static final String P3 = "item4_phase3.";
    private final ZuckerborgGrandAdmiral boss;
    // graph
    private final List<Vec3> path = new ArrayList<>();
    private int pathIdx;
    private long lastPlan = -1000;
    // P3 attack table
    long nextFlightAttackAt;
    private final Map<AttackDef, Long> readyAt = new EnumMap<>(AttackDef.class);
    private @Nullable AttackDef lastPick;
    int flightAttacksThisDwell;
    // line-up for swoop / charge
    @Nullable AttackDef lineup;
    private int lineupTicks;
    // swoop / charge motion
    private @Nullable Vec3 sS, sC, sE, chargeDir;

    AdmiralFlight(ZuckerborgGrandAdmiral boss) { this.boss = boss; }

    private long now() { return boss.level().getGameTime(); }

    // ------------------------------------------------------------------ ring graph

    record Ring(int nodes, double radius, double height) {}

    List<Ring> rings() {
        List<Ring> out = new ArrayList<>();
        if (boss.phase >= 3) {
            out.add(new Ring(6, 14, 8)); out.add(new Ring(10, 24, 12)); out.add(new Ring(12, 36, 18));
        } else {
            out.add(new Ring(4, 16, 10)); out.add(new Ring(8, 28, 16)); out.add(new Ring(12, 44, 22));
        }
        return out;
    }

    double outerRadius() { List<Ring> r = rings(); return r.get(r.size() - 1).radius(); }

    private List<Vec3> nodes(Vec3 c) {
        List<Vec3> out = new ArrayList<>();
        for (Ring r : rings()) {
            for (int k = 0; k < r.nodes(); k++) {
                double a = Math.PI * 2 * k / r.nodes();
                double x = c.x + Math.cos(a) * r.radius(), z = c.z + Math.sin(a) * r.radius();
                double y = Mth.clamp(c.y + r.height(), boss.groundY(x, z) + 6, Math.min(c.y + 40, boss.level().getMaxY() - 8));
                out.add(new Vec3(x, y, z));
            }
        }
        return out;
    }

    private boolean sweepBlocked(Vec3 a, Vec3 b) {
        AABB box = boss.getBoundingBox();
        Vec3 d = b.subtract(a);
        int steps = Math.max(1, (int) (d.length() / 3));
        for (int i = 1; i <= steps; i++) {
            Vec3 p = a.add(d.scale(i / (double) steps));
            if (!boss.level().noCollision(boss, box.move(p.subtract(boss.position())))) return true;
        }
        return false;
    }

    /** A* from the boss to the outer-ring node nearest to it (edges: ring neighbours + 2 nearest on adjacent rings). */
    void plan(LivingEntity f) {
        path.clear();
        pathIdx = 0;
        lastPlan = now();
        Vec3 c = boss.orbitCenter != null ? boss.orbitCenter : f.position();
        List<Vec3> ns = nodes(c);
        List<Ring> rs = rings();
        int n = ns.size();
        int[] ringOf = new int[n];
        int[] ringStart = new int[rs.size()];
        for (int r = 0, i = 0; r < rs.size(); r++) { ringStart[r] = i; for (int k = 0; k < rs.get(r).nodes(); k++) ringOf[i++] = r; }
        List<List<Integer>> adj = new ArrayList<>();
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int r = 0; r < rs.size(); r++) {
            int cnt = rs.get(r).nodes();
            for (int k = 0; k < cnt; k++) {
                int a = ringStart[r] + k, b = ringStart[r] + (k + 1) % cnt;
                adj.get(a).add(b); adj.get(b).add(a);
                for (int rr : new int[] {r - 1, r + 1}) {
                    if (rr < 0 || rr >= rs.size()) continue;
                    int best1 = -1, best2 = -1;
                    double d1 = 1e9, d2 = 1e9;
                    for (int j = ringStart[rr]; j < ringStart[rr] + rs.get(rr).nodes(); j++) {
                        double d = ns.get(a).distanceToSqr(ns.get(j));
                        if (d < d1) { d2 = d1; best2 = best1; d1 = d; best1 = j; } else if (d < d2) { d2 = d; best2 = j; }
                    }
                    if (best1 >= 0) adj.get(a).add(best1);
                    if (best2 >= 0) adj.get(a).add(best2);
                }
            }
        }
        int outer = rs.size() - 1, goal = -1;
        double gd = 1e18;
        for (int j = ringStart[outer]; j < n; j++) { double d = ns.get(j).distanceToSqr(boss.position()); if (d < gd) { gd = d; goal = j; } }
        // start: the 3 nodes nearest to the boss
        double[] g = new double[n];
        int[] prev = new int[n];
        java.util.Arrays.fill(g, 1e18);
        java.util.Arrays.fill(prev, -1);
        PriorityQueue<double[]> open = new PriorityQueue<>((x, y) -> Double.compare(x[0], y[0]));
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, (x, y) -> Double.compare(ns.get(x).distanceToSqr(boss.position()), ns.get(y).distanceToSqr(boss.position())));
        for (int k = 0; k < Math.min(3, n); k++) {
            int i = order[k];
            g[i] = boss.position().distanceTo(ns.get(i)) + (sweepBlocked(boss.position(), ns.get(i)) ? 1000 : 0);
            open.add(new double[] {g[i] + ns.get(i).distanceTo(ns.get(goal)), i});
        }
        int expanded = 0;
        while (!open.isEmpty() && expanded++ < 400) {
            int i = (int) open.poll()[1];
            if (i == goal) break;
            for (int j : adj.get(i)) {
                double cost = g[i] + ns.get(i).distanceTo(ns.get(j)) + (sweepBlocked(ns.get(i), ns.get(j)) ? 1000 : 0);
                if (cost < g[j]) { g[j] = cost; prev[j] = i; open.add(new double[] {cost + ns.get(j).distanceTo(ns.get(goal)), j}); }
            }
        }
        List<Vec3> rev = new ArrayList<>();
        for (int i = goal; i >= 0 && rev.size() < n; i = prev[i]) rev.add(ns.get(i));
        for (int i = rev.size() - 1; i >= 0; i--) path.add(rev.get(i));
    }

    /** DRAGON_FLIGHT tick: follow the planned route at cruise speed, hand over to the pattern picker at the outer ring. */
    void tickDragon(@Nullable LivingEntity f) {
        if (f == null) { boss.resume(); return; }
        boss.orbitCenter = boss.orbitCenter == null ? f.position() : boss.orbitCenter.add(f.position().subtract(boss.orbitCenter).scale(0.1));
        double dist = boss.distanceTo(f);
        if (dist > AdmiralTuning.d("item9_dragon_pathing.exit_beyond_blocks", 116)) { boss.chase.begin(); return; }
        if (dist <= outerRadius() + 6 || boss.stateTicks > 400) { path.clear(); boss.setState(AdmiralState.HOVER); return; }
        if (path.isEmpty() || now() - lastPlan >= 20) plan(f);
        if (path.isEmpty()) { boss.flyTo(f.position().add(0, 12, 0), cruise(), 3); return; }
        Vec3 aim = path.get(Math.min(pathIdx, path.size() - 1));
        if (boss.flyTo(aim, cruise(), 3) && pathIdx < path.size() - 1) pathIdx++;
        else if (pathIdx >= path.size() - 1 && boss.position().distanceTo(aim) < 3) { path.clear(); boss.setState(AdmiralState.HOVER); }
    }

    double cruise() { return boss.phase >= 3 ? AdmiralTuning.d(P3 + "hold.speed_bps", 18) : AdmiralTuning.d("item9_dragon_pathing.p2_graph.cruise_speed_bps", 12); }

    // ------------------------------------------------------------------ phase 3 flying attacks

    private record Entry(AttackDef def, String key, int weight, int cd) {}

    private static final Entry[] TABLE = {
        new Entry(AttackDef.LASER_FLYBY, "bolt_flyby", 30, 0),
        new Entry(AttackDef.SWOOP, "swoop", 25, 100),
        new Entry(AttackDef.CHARGE, "charge", 20, 120),
        new Entry(AttackDef.LASER_SINGLE_P3, "bolt_single", 15, 80),
        new Entry(AttackDef.LASER_SWEEP, "laser_sweep", 10, 200),
        new Entry(AttackDef.SLAM, "slam", 20, 300),
    };

    /** Called from HOVER/ORBIT in phase 3. Returns true if something was started (attack, line-up or slam positioning). */
    boolean tryP3Attack(LivingEntity f) {
        long n = now();
        if (n < nextFlightAttackAt || lineup != null) return false;
        double total = 0;
        double[] w = new double[TABLE.length];
        for (int k = 0; k < TABLE.length; k++) {
            Entry e = TABLE[k];
            if (e.def == lastPick && AdmiralTuning.b(P3 + "attack_table.no_repeat_same_attack", true)) continue;
            if (readyAt.getOrDefault(e.def, 0L) > n) continue;
            if (e.def == AttackDef.SLAM && !boss.grounded(f)) continue;
            if (e.def.kind == AttackDef.Kind.LASER && !boss.hasLineOfSight(f)) continue;
            w[k] = AdmiralTuning.d(P3 + "attack_table." + e.key + ".weight", e.weight);
            total += w[k];
        }
        if (total <= 0) return false;
        double r = boss.getRandom().nextDouble() * total;
        int k = 0;
        while (k < w.length - 1 && (r -= w[k]) > 0) k++;
        while (w[k] <= 0 && k > 0) k--;
        Entry e = TABLE[k];
        lastPick = e.def;
        readyAt.put(e.def, n + AdmiralTuning.i(P3 + "attack_table." + e.key + ".cooldown_ticks", e.cd));
        int[] iv = AdmiralTuning.ints(P3 + "flying_attack.interval_ticks", new int[] {40, 60});
        nextFlightAttackAt = n + iv[0] + boss.getRandom().nextInt(Math.max(1, iv[1] - iv[0] + 1));
        flightAttacksThisDwell++;
        switch (e.def) {
            case SWOOP, CHARGE -> { lineup = e.def; lineupTicks = 0; }
            case SLAM -> boss.setState(AdmiralState.SLAM_POSITION);
            default -> boss.requestAttack(e.def, f);
        }
        return true;
    }

    void onAttackEnd() { nextFlightAttackAt = Math.max(nextFlightAttackAt, now() + 10); }

    /** Line-up flight before a swoop / charge; returns true while lining up. */
    boolean tickLineup(LivingEntity f) {
        if (lineup == null) return false;
        lineupTicks++;
        Vec3 away = boss.position().subtract(f.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1) away = new Vec3(1, 0, 0);
        away = away.normalize();
        Vec3 start;
        if (lineup == AttackDef.SWOOP) {
            double[] up = AdmiralTuning.doubles(P3 + "swoop.start_above_target_blocks", new double[] {12, 16});
            start = f.position().add(away.scale(AdmiralTuning.d(P3 + "swoop.start_behind_blocks", 16))).add(0, (up[0] + up[1]) / 2, 0);
        } else {
            start = f.position().add(away.scale(AdmiralTuning.d(P3 + "charge.line_up_dist_blocks", 19.2))).add(0, 0.5, 0);
            start = new Vec3(start.x, Math.max(start.y, boss.groundY(start.x, start.z) + 1), start.z);
        }
        boolean there = boss.flyTo(start, 24, 3);
        boss.faceTowards(f.position(), 15f);
        int max = AdmiralTuning.i(P3 + (lineup == AttackDef.SWOOP ? "strafe.approach_max_ticks" : "charge.line_up_max_ticks"), 60);
        if (there || lineupTicks >= max) {
            AttackDef d = lineup;
            lineup = null;
            boss.requestAttack(d, f);
        }
        return true;
    }

    // ------------------------------------------------------------------ swoop / charge motion

    void swoopMotion(int t, @Nullable LivingEntity f) {
        int lock = AttackDef.SWOOP.lockTick();
        if (t < lock) { boss.hoverStill(); if (f != null) boss.faceTowards(f.position(), 15f); return; }
        if (t == lock || sS == null) {
            Vec3 lockPos = f != null ? f.position() : boss.position().add(boss.getLookAngle().scale(12)).add(0, -10, 0);
            sS = boss.position();
            sE = new Vec3(2 * lockPos.x - sS.x, sS.y, 2 * lockPos.z - sS.z);
            Vec3 mid = lockPos.add(0, -0.5, 0);
            sC = mid.scale(2).subtract(sS.add(sE).scale(0.5));
        }
        int a = 12, b = 36;
        if (t < a) { boss.hoverStill(); boss.faceTowards(sE, 10f); return; }
        if (t <= b) {
            double u = (t - a) / (double) (b - a);
            Vec3 p = sS.scale((1 - u) * (1 - u)).add(sC.scale(2 * u * (1 - u))).add(sE.scale(u * u));
            Vec3 tan = sC.subtract(sS).scale(2 * (1 - u)).add(sE.subtract(sC).scale(2 * u));
            boss.noPhysics = true;
            // update3: hard flight-speed cap per server tick (also when the attack-speed setting runs 2 clip ticks per server tick)
            double budget = com.noctra.zuckerwars.config.ZuckerwarsConfig.maxFlyBps() / 20.0 - (boss.travelTick == boss.tickCount ? boss.travelThisTick : 0);
            Vec3 step = p.subtract(boss.position());
            if (step.length() > Math.max(0, budget)) p = boss.position().add(step.lengthSqr() < 1e-9 ? Vec3.ZERO : step.normalize().scale(Math.max(0, budget)));
            if (boss.travelTick != boss.tickCount) { boss.travelTick = boss.tickCount; boss.travelThisTick = 0; }
            boss.travelThisTick += p.distanceTo(boss.position());
            boss.setDeltaMovement(p.subtract(boss.position()));
            boss.setPos(p);
            boss.faceTowards(p.add(tan), 90f);
            if (t == 18) BossVfx.send(boss.serverLevel(), VfxKind.SWOOP_STREAK, boss.getId(), p.add(0, 2.5, 0), tan, boss.phase, 16, 1f);
            return;
        }
        boss.noPhysics = false;
        boss.setDeltaMovement(boss.getDeltaMovement().scale(0.8).add(0, 0.05, 0));
    }

    List<LivingEntity> swoopHits() {
        Vec3 c = boss.position().add(0, 2.5, 0);
        double r = AdmiralTuning.d(P3 + "swoop.hit_volume.radius_blocks", 2), v = AdmiralTuning.d(P3 + "swoop.hit_volume.vertical_blocks", 2.5);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : boss.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 1, v + 1, r + 1), e -> HitResolver.valid(boss, e))) {
            double dh = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
            double dy = e.getY() + e.getBbHeight() / 2 - c.y;
            if (dh <= r + e.getBbWidth() / 2 && Math.abs(dy) <= v) out.add(e);
        }
        return out;
    }

    void chargeMotion(int t, @Nullable LivingEntity f) {
        int lock = AttackDef.CHARGE.lockTick();
        if (t < lock) {
            boss.hoverStill();
            if (f != null) boss.faceTowards(f.position(), 4f);
            if (t == 1 && f != null) BossVfx.send(boss.serverLevel(), VfxKind.CHARGE_LINE, boss.getId(), boss.position().add(0, 2.5, 0), f.position().subtract(boss.position()), boss.phase, 8, 1f);
            return;
        }
        if (t == lock || chargeDir == null) {
            Vec3 to = f != null ? f.position().add(0, 0.5, 0).subtract(boss.position()) : boss.getLookAngle();
            chargeDir = to.lengthSqr() < 1e-4 ? boss.getLookAngle() : to.normalize();
            BossVfx.send(boss.serverLevel(), VfxKind.MACH_CONE, boss.getId(), boss.position().add(0, 2.5, 0), chargeDir, boss.phase, 20, 1f);
        }
        boss.noPhysics = false;
        if (t <= 28) {
            Vec3 v = chargeDir.scale(AdmiralTuning.d(P3 + "charge.dash_speed_bpt", 1.6));
            if (!boss.level().noCollision(boss, boss.getBoundingBox().move(v))) v = Vec3.ZERO;
            boss.setDeltaMovement(v);
        } else boss.setDeltaMovement(boss.getDeltaMovement().scale(0.8));
    }

    List<LivingEntity> chargeHits() {
        Vec3 dir = chargeDir != null ? chargeDir : boss.getLookAngle();
        double step = AdmiralTuning.d(P3 + "charge.dash_speed_bpt", 1.6);
        Vec3 c = boss.position().add(0, 2.5, 0);
        Vec3 a = c.subtract(dir.scale(2 * step)), b = c.add(dir.scale(2 * step));
        double r = AdmiralTuning.d(P3 + "charge.hit_volume.radius_blocks", 1.75);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : boss.level().getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(r + 1), e -> HitResolver.valid(boss, e))) {
            Vec3 p = e.position().add(0, e.getBbHeight() / 2, 0);
            Vec3 ab = b.subtract(a);
            double u = Mth.clamp(p.subtract(a).dot(ab) / Math.max(1e-6, ab.lengthSqr()), 0, 1);
            if (a.add(ab.scale(u)).distanceTo(p) <= r + e.getBbWidth() / 2) out.add(e);
        }
        return out;
    }

    void clearMotion() { sS = sC = sE = chargeDir = null; }
}
