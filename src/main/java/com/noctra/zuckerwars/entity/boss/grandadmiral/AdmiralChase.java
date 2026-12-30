package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.vfx.BossVfx;
import com.noctra.zuckerwars.world.portal.BossPortalManager;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Chase anywhere. Inside one dimension: CHASE_TRAIL follows the target's breadcrumbs (AI_DESIGN §4.3-4.6).
 * Target in another dimension (update2 item 2): 20 t notice, PORTAL_PREP (face the spot, max 10 t), PORTAL_BUILD (100 t, the
 * 7x10 lapis portal builds on both sides in sync, clip portal_summon), PORTAL_WALK (0.3 bpt, max 40 t, then forced transit),
 * PORTAL_ARRIVE (walk 3 blocks out over 10 t, then reacquire). Max 3 builds per 1200 t. Damage does not interrupt; a phase
 * change does (abortPortal). This replaces the v2 recorded-portal hop, the no-portal fallback and the 4x5 LapisPortal.
 * Never breaks unbreakable blocks or block entities (BossPortalManager placement guard).
 */
final class AdmiralChase {
    private final ZuckerborgGrandAdmiral boss;
    private int nodeIndex = -1;
    long pairId = -1;
    private long noticeSince = -1, retryAt;
    private final ArrayDeque<Long> builds = new ArrayDeque<>();
    private @Nullable Vec3 arriveDir;

    static {
        BossPortalManager.BOSS_ARRIVAL_HOOK = info -> {
            if (info.entity() instanceof ZuckerborgGrandAdmiral nb) nb.chase.onArrive(info.exit().normalVec(), info.pairId());
        };
    }

    AdmiralChase(ZuckerborgGrandAdmiral boss) { this.boss = boss; }

    static void bootstrap() {}

    private long now() { return boss.level().getGameTime(); }

    static double startDistance() { return AdmiralTuning.d("item9_dragon_pathing.trail_chase_start_distance_override_blocks", 116); }
    static double endDistance() { return AdmiralTuning.d("item9_dragon_pathing.trail_chase_end_distance_override_blocks", 100); }

    void begin() {
        if (boss.state.invulnerable()) return;
        if (!boss.memory.fightActive) { boss.setState(AdmiralState.DORMANT); return; }
        nodeIndex = -1;
        boss.setState(boss.targetPlayer() == null ? AdmiralState.WAIT_OFFLINE : AdmiralState.CHASE_TRAIL);
    }

    @Nullable UUID bestOnlineAttacker(@Nullable UUID except) {
        MinecraftServer server = boss.level().getServer();
        if (server == null) return null;
        UUID best = null;
        double bestDmg = -1;
        for (AdmiralMemory.AttackerRecord r : boss.memory.attackers.values()) {
            if (r.uuid.equals(except)) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(r.uuid);
            if (!AdmiralMemory.validAttacker(p)) continue;
            if (r.totalDamage > bestDmg) { bestDmg = r.totalDamage; best = r.uuid; }
        }
        return best;
    }

    private @Nullable BossPortalManager.Pair pair(ServerLevel level) {
        if (pairId < 0) return null;
        BossPortalManager.Pair p = BossPortalManager.get(level.getServer()).pair(pairId);
        if (p == null || !p.boss.equals(boss.getUUID())) { pairId = -1; return null; }
        return p;
    }

    /** Abort and clean up an unused portal (phase change, target returned, retarget). A used portal cleans itself up later. */
    void abortPortal(ServerLevel level) {
        BossPortalManager.Pair p = pair(level);
        if (p != null && !p.bossPassed) BossPortalManager.get(level.getServer()).remove(level.getServer(), p);
        if (p == null || !p.bossPassed) pairId = -1;
        noticeSince = -1;
    }

    void onArrive(Vec3 normal, long pair) {
        pairId = pair;
        arriveDir = normal;
        boss.anchor = boss.blockPosition();
        boss.setState(AdmiralState.PORTAL_ARRIVE);
    }

    void tick(ServerLevel level) {
        if (boss.state == AdmiralState.PORTAL_ARRIVE) { tickArrive(); return; }
        ServerPlayer target = boss.targetPlayer();
        if (target == null) {
            UUID other = bestOnlineAttacker(boss.memory.currentTarget);
            if (other != null) {
                abortPortal(level);
                if (boss.memory.preferredTarget == null) boss.memory.preferredTarget = boss.memory.currentTarget;
                boss.memory.currentTarget = other;
                boss.setState(AdmiralState.CHASE_TRAIL);
            } else if (boss.state.portal() && pair(level) != null && !pair(level).bossPassed && boss.state != AdmiralState.PORTAL_WALK) {
                tickPortal(level, null); // finish the build, then wait at the logout node
                return;
            } else if (boss.state != AdmiralState.WAIT_OFFLINE) {
                boss.setState(AdmiralState.WAIT_OFFLINE);
            }
            if (boss.state == AdmiralState.WAIT_OFFLINE) holdPosition();
            return;
        }
        if (!target.isAlive()) {
            Breadcrumb last = BossTrailManager.get(level.getServer()).last(target.getUUID());
            if (last != null && last.dim().equals(level.dimension())) moveTo(last.pos(), 14, 2.5);
            else holdPosition();
            return;
        }
        if (boss.state == AdmiralState.WAIT_OFFLINE) boss.setState(AdmiralState.CHASE_TRAIL);
        if (target.level() == level) {
            if (pairId >= 0) abortPortal(level); // target came back mid-build: abort, cleanup, resume combat
            noticeSince = -1;
            double dist = boss.distanceTo(target);
            if (dist <= endDistance() && boss.hasLineOfSight(target)) { boss.resume(); return; }
            if (boss.state != AdmiralState.CHASE_TRAIL) boss.setState(AdmiralState.CHASE_TRAIL);
            Vec3 aim = trailWaypoint(level, target);
            double bps = clamp(dist / AdmiralTuning.d("chase.speed.fly_divisor", 6), AdmiralTuning.d("chase.speed.fly_min_bps", 14), AdmiralTuning.d("chase.speed.fly_max_bps", 40));
            if (!level.isLoaded(BlockPos.containing(aim))) bps = Math.min(bps, AdmiralTuning.d("chase.speed.ungenerated_cap_bps", 20));
            moveTo(aim, bps, AdmiralTuning.d("chase.follow.arrive_radius_fly", 2.5));
            return;
        }
        tickPortal(level, target);
    }

    private void tickPortal(ServerLevel level, @Nullable ServerPlayer target) {
        BossPortalManager m = BossPortalManager.get(level.getServer());
        BossPortalManager.Pair p = pair(level);
        if (p != null && p.bossPassed) p = null; // an old used pair (cleaning up) is not ours to walk into again
        if (p == null) {
            if (boss.state.portal()) boss.setState(AdmiralState.CHASE_TRAIL);
            holdPosition();
            if (target == null) return;
            if (noticeSince < 0) noticeSince = now();
            if (now() - noticeSince < AdmiralTuning.i("item2_portal_pursuit.notice_delay_ticks", 20) || now() < retryAt) return;
            long n = now();
            int window = AdmiralTuning.i("item2_portal_pursuit.builds_window_ticks", 1200);
            while (!builds.isEmpty() && n - builds.peekFirst() > window) builds.pollFirst();
            if (builds.size() >= AdmiralTuning.i("item2_portal_pursuit.max_builds_per_window", 3)) return; // wait until a slot frees
            ServerLevel tl = (ServerLevel) target.level();
            BossPortalManager.Side origin = BossPortalManager.findOrigin(level, boss.position(), boss.getYRot(),
                AdmiralTuning.i("item2_portal_pursuit.origin_search_radius_blocks", 16));
            BossPortalManager.Side dest = origin == null ? null : BossPortalManager.findDestination(tl, target.position(), 50, true);
            if (origin == null || dest == null) { retryAt = n + 100; return; }
            p = m.create(level.getServer(), boss.getUUID(), origin, dest);
            pairId = p.id;
            builds.addLast(n);
            boss.setState(AdmiralState.PORTAL_PREP);
            return;
        }
        if (target != null && p.dest.dim() != target.level().dimension()) { // retargeted dimension mid-build
            m.remove(level.getServer(), p);
            pairId = -1;
            retryAt = now() + 10;
            noticeSince = now() - 1000;
            boss.setState(AdmiralState.CHASE_TRAIL);
            return;
        }
        Vec3 centre = p.origin.centre();
        switch (boss.state) {
            case PORTAL_PREP -> {
                boss.haltForPortal();
                boss.faceTowards(centre, 20f);
                if (boss.stateTicks >= AdmiralTuning.i("item2_portal_pursuit.prep_turn_max_ticks", 10) || boss.yawErrorTo(centre) < 10) {
                    m.start(p);
                    boss.setState(AdmiralState.PORTAL_BUILD);
                    boss.triggerAnim("main", "portal_summon");
                    BossVfx.send(level, VfxKind.PORTAL_RUNES, boss.getId(), centre, p.origin.normalVec(), boss.phase, 100, 1f);
                }
            }
            case PORTAL_BUILD -> {
                boss.haltForPortal();
                boss.faceTowards(centre, 20f);
                if (p.stage == BossPortalManager.Stage.READY) {
                    boss.stopTriggeredAnim("main", "portal_summon");
                    if (target == null) { boss.setState(AdmiralState.WAIT_OFFLINE); return; }
                    boss.setState(AdmiralState.PORTAL_WALK);
                }
            }
            case PORTAL_WALK -> {
                if (target == null) { boss.setState(AdmiralState.WAIT_OFFLINE); return; }
                Vec3 goal = p.origin.floorCentre().subtract(p.origin.normalVec().scale(1.0));
                Vec3 to = goal.subtract(boss.position());
                Vec3 step = to.lengthSqr() < 1e-4 ? Vec3.ZERO : to.normalize().scale(AdmiralTuning.d("item2_portal_pursuit.walk_speed_bpt", 0.3));
                boss.getNavigation().stop();
                boss.noPhysics = false;
                boolean fly = boss.isNoGravity();
                boss.setDeltaMovement(step.x, fly ? step.y : boss.getDeltaMovement().y, step.z);
                boss.faceTowards(goal, 20f);
                if (boss.stateTicks >= AdmiralTuning.i("item2_portal_pursuit.walk_max_ticks", 40)) m.forceTransport(boss, p.id);
            }
            default -> boss.setState(switch (p.stage) {
                case WAITING -> AdmiralState.PORTAL_PREP;
                case BUILDING -> AdmiralState.PORTAL_BUILD;
                case READY -> AdmiralState.PORTAL_WALK;
            });
        }
    }

    private void tickArrive() {
        Vec3 n = arriveDir != null ? arriveDir : boss.getLookAngle().multiply(1, 0, 1).normalize();
        int t = AdmiralTuning.i("item2_portal_pursuit.arrive_exit_ticks", 10);
        double per = AdmiralTuning.d("item2_portal_pursuit.arrive_exit_walk_blocks", 3) / Math.max(1, t);
        boss.getNavigation().stop();
        boss.setDeltaMovement(n.x * per, boss.isNoGravity() ? 0 : boss.getDeltaMovement().y, n.z * per);
        boss.faceTowards(boss.position().add(n), 30f);
        if (boss.stateTicks >= t) { arriveDir = null; boss.resume(); }
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    private boolean moveTo(Vec3 aim, double bps, double arrive) {
        if (boss.phase == 1 && !boss.temporaryFlight) boss.setTemporaryFlight(true);
        return boss.flyTo(aim, bps, arrive);
    }

    private void holdPosition() {
        if (boss.flyingMode()) boss.hoverStill();
        else boss.getNavigation().stop();
    }

    /** Next trail waypoint in this dimension (join within 48, look ahead up to 24 nodes with a clear line); else the target itself. */
    private Vec3 trailWaypoint(ServerLevel level, ServerPlayer target) {
        List<Breadcrumb> trail = BossTrailManager.get(level.getServer()).trail(target.getUUID());
        int lastLeg = -1;
        for (int k = trail.size() - 1; k >= 0; k--) {
            Breadcrumb b = trail.get(k);
            if (!b.dim().equals(level.dimension()) || (b.type().breaksTrail() && k != trail.size() - 1)) { lastLeg = k; break; }
        }
        int from = lastLeg + 1;
        if (from >= trail.size()) return target.position();
        if (nodeIndex < from || nodeIndex >= trail.size()) {
            double join = AdmiralTuning.d("chase.follow.join_radius", 48);
            int bestK = -1;
            double best = Double.MAX_VALUE;
            for (int k = from; k < trail.size(); k++) {
                double d = trail.get(k).pos().distanceTo(boss.position());
                if (d < best) { best = d; bestK = k; }
            }
            if (bestK < 0 || best > join) return target.position();
            nodeIndex = bestK;
        }
        if (now() % AdmiralTuning.i("chase.follow.lookahead_interval_ticks", 10) == 0 || boss.position().distanceTo(trail.get(nodeIndex).pos()) < 2.5) {
            int look = AdmiralTuning.i("chase.follow.lookahead_nodes", 24);
            Vec3 eye = boss.position().add(0, 2.5, 0);
            int pick = nodeIndex;
            for (int k = Math.min(trail.size() - 1, nodeIndex + look); k > nodeIndex; k--) {
                Vec3 p = trail.get(k).pos().add(0, 1, 0);
                if (level.clip(new ClipContext(eye, p, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getType() == HitResult.Type.MISS) { pick = k; break; }
            }
            if (pick == nodeIndex && boss.position().distanceTo(trail.get(nodeIndex).pos()) < 2.5 && nodeIndex < trail.size() - 1) pick++;
            nodeIndex = pick;
        }
        Vec3 eye = boss.position().add(0, 2.5, 0);
        if (level.clip(new ClipContext(eye, target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getType() == HitResult.Type.MISS
            && boss.distanceTo(target) < AdmiralTuning.d("chase.follow.shortcut_max_deviation", 64)) return target.position().add(0, 2, 0);
        return trail.get(nodeIndex).pos().add(0, 1, 0);
    }

    void save(ValueOutput out) {
        out.putInt("node", nodeIndex);
        out.putLong("pairId", pairId);
        long[] b = builds.stream().mapToLong(Long::longValue).toArray();
        out.putInt("buildCount", b.length);
        for (int k = 0; k < b.length; k++) out.putLong("build" + k, b[k]);
    }

    void load(ValueInput in) {
        nodeIndex = in.getIntOr("node", -1);
        pairId = in.getLongOr("pairId", -1);
        builds.clear();
        int c = in.getIntOr("buildCount", 0);
        for (int k = 0; k < c; k++) builds.addLast(in.getLongOr("build" + k, 0));
    }
}
