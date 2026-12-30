package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.noctra.zuckerwars.registry.ModTags;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Mob fights while no player has hit him (AI_DESIGN §4.2). Runs only from DORMANT with fightActive == false. */
final class AdmiralMobFight {
    private final ZuckerborgGrandAdmiral boss;
    boolean active;
    private @Nullable UUID targetId;
    private long lastRetarget, lastCandidateTick, targetSince, lastDealtToTarget;
    private final Map<UUID, Long> damagedBy = new HashMap<>();
    private final Map<UUID, Long> skipUntil = new HashMap<>();

    AdmiralMobFight(ZuckerborgGrandAdmiral boss) { this.boss = boss; }

    private long now() { return boss.level().getGameTime(); }

    static boolean candidateType(ZuckerborgGrandAdmiral boss, LivingEntity e) {
        if (e instanceof net.minecraft.world.entity.monster.EnderMan && boss.endermanTruce()) return false; // update3 End arrival truce
        return e != boss && e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand)
            && !ZborgFaction.affiliated(e) && !e.getType().builtInRegistryHolder().is(ModTags.ZUCKERBORG) && !e.getType().builtInRegistryHolder().is(ModTags.GRAND_ADMIRAL_IGNORES) && !e.isInvulnerable();
    }

    boolean inLeash(LivingEntity e) {
        Vec3 home = boss.anchor == null ? boss.position() : Vec3.atCenterOf(boss.anchor);
        return e.position().distanceTo(home) <= AdmiralTuning.d("mob_fight.leash_from_anchor", 64);
    }

    List<LivingEntity> candidates(ServerLevel level) {
        double h = AdmiralTuning.d("mob_fight.detect_horizontal", 32), v = AdmiralTuning.d("mob_fight.detect_vertical", 24);
        AABB box = boss.getBoundingBox().inflate(h, v, h);
        long n = now();
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> candidateType(boss, e) && inLeash(e)
            && Math.hypot(e.getX() - boss.getX(), e.getZ() - boss.getZ()) <= h
            && skipUntil.getOrDefault(e.getUUID(), 0L) <= n);
    }

    @Nullable LivingEntity target() {
        if (targetId == null || !(boss.level() instanceof ServerLevel sl)) return null;
        var e = sl.getEntity(targetId);
        return e instanceof LivingEntity le && le.isAlive() && candidateType(boss, le) ? le : null;
    }

    void onDamagedBy(LivingEntity attacker) {
        if (candidateType(boss, attacker)) damagedBy.put(attacker.getUUID(), now());
    }

    void onDealt(LivingEntity e) {
        if (e.getUUID().equals(targetId)) lastDealtToTarget = now();
    }

    double score(LivingEntity e, List<LivingEntity> all) {
        long n = now();
        double s = 0;
        Long dmg = damagedBy.get(e.getUUID());
        if (dmg != null && n - dmg <= AdmiralTuning.i("mob_fight.priority.damaged_him_window_ticks", 100)) s += AdmiralTuning.d("mob_fight.priority.damaged_him_recent", 100);
        if (e instanceof Mob m && m.getTarget() == boss) s += AdmiralTuning.d("mob_fight.priority.attacking_him", 40);
        if (e instanceof RangedAttackMob || e.isNoGravity() || (!e.onGround() && !e.isInWater())) s += AdmiralTuning.d("mob_fight.priority.flying_or_ranged", 20);
        int near = 0;
        for (LivingEntity o : all) if (o != e && o.distanceTo(e) <= 5) near++;
        s += AdmiralTuning.d("mob_fight.priority.per_mob_within_5", 3) * near;
        s += AdmiralTuning.d("mob_fight.priority.distance_weight", -1) * boss.distanceTo(e);
        return s;
    }

    /** Ground path exists, is at most 1.6x the straight line and the mob is within +-3 of his level and not in deep water. */
    boolean reachable(LivingEntity e) {
        if (boss.phase >= 2) return false;
        double dy = e.getY() - boss.getY();
        if (Math.abs(dy) > AdmiralTuning.d("mob_fight.abilities.reachable_level_tolerance", 3)) return false;
        if (e.isInWater() && e.isUnderWater()) return false;
        if (e.isNoGravity() || (!e.onGround() && e.getY() - boss.groundY(e.getX(), e.getZ()) > 2)) return false;
        double straight = boss.distanceTo(e);
        if (straight < 4) return true;
        Path p = boss.getNavigation().createPath(e, 1);
        if (p == null || !p.canReach()) return false;
        double len = 0;
        for (int k = 1; k < p.getNodeCount(); k++) len += Math.sqrt(p.getNode(k).distanceToSqr(p.getNode(k - 1)));
        return len <= straight * AdmiralTuning.d("mob_fight.abilities.reachable_path_cost_max", 1.6) + 2;
    }

    boolean slamWorthy(LivingEntity e) {
        if (e.getMaxHealth() > AdmiralTuning.d("mob_fight.abilities.slam_single_mob_hp", 100)) return true;
        double r = AdmiralTuning.d("mob_fight.abilities.slam_cluster_radius", 5);
        int cluster = boss.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(r), o -> candidateType(boss, o) && o.distanceTo(e) <= r).size();
        return cluster >= AdmiralTuning.i("mob_fight.abilities.slam_min_cluster", 3);
    }

    void tick(ServerLevel level) {
        if (!AdmiralTuning.b("mob_fight.enabled", true) || boss.memory.fightActive) { if (active) abort(); return; }
        // update9 Step 3: also target non-Zuckerborg mobs when all players that hit him have logged off (WAIT_OFFLINE)
        if (!active && boss.state != AdmiralState.DORMANT && boss.state != AdmiralState.WAIT_OFFLINE) return;
        long n = now();
        if (active) {
            Vec3 home = boss.anchor == null ? boss.position() : Vec3.atCenterOf(boss.anchor);
            if (boss.position().distanceTo(home) > AdmiralTuning.d("mob_fight.hard_leash_reset", 72)) { boss.resetFromMobFight(); return; }
            LivingEntity t = target();
            if (t != null && !inLeash(t)) { targetId = null; t = null; }
            if (t != null && n - Math.max(targetSince, lastDealtToTarget) > AdmiralTuning.i("mob_fight.unhittable_skip.no_damage_ticks", 400)) {
                skipUntil.put(t.getUUID(), n + AdmiralTuning.i("mob_fight.unhittable_skip.skip_ticks", 600));
                targetId = null;
                t = null;
            }
            if (t == null && boss.attack == null) boss.resume();
        }
        if (n % AdmiralTuning.i("mob_fight.recheck_ticks", 20) != 0) return;
        List<LivingEntity> all = candidates(level);
        if (all.isEmpty()) {
            if (active && n - lastCandidateTick >= AdmiralTuning.i("mob_fight.clear_hysteresis_ticks", 60)) boss.resetFromMobFight();
            return;
        }
        lastCandidateTick = n;
        LivingEntity cur = target();
        if (cur != null && n - lastRetarget < AdmiralTuning.i("mob_fight.retarget_min_ticks", 40)) return;
        LivingEntity best = null;
        double bestScore = -1e18;
        for (LivingEntity e : all) { double s = score(e, all); if (s > bestScore) { bestScore = s; best = e; } }
        if (best == null) return;
        if (!best.getUUID().equals(targetId)) { targetId = best.getUUID(); targetSince = n; lastDealtToTarget = n; }
        lastRetarget = n;
        if (!active) {
            active = true;
            boss.setState(AdmiralState.MOB_FIGHT);
            boss.onMobFightStart();
        }
    }

    void abort() {
        active = false;
        targetId = null;
        damagedBy.clear();
    }
}
