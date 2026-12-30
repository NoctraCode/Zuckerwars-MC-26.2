package com.noctra.zuckerwars.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.entity.zborg.ZborgMob;
import com.noctra.zuckerwars.registry.ModTags;
import com.noctra.zuckerwars.world.zcu.ZcuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * update7 step 6/7: faction rules for Zuckerborg-affiliated mobs (the generated Zuckerborg versions of vanilla mobs
 * plus the existing Zuckerborg entities in the zuckerborg_affiliated tag).
 */
public final class ZborgFaction {
    static final Set<Mob> EQUIPPED = Collections.newSetFromMap(new WeakHashMap<>());
    static final List<Revival> REVIVALS = new ArrayList<>();

    record Revival(ServerLevel level, EntityType<?> type, Vec3 pos, float yaw, net.minecraft.network.chat.Component name, boolean nameVisible, int ticksLeft) {}

    public static boolean isAffiliated(Entity e) { return affiliated(e); }

    public static boolean affiliated(Entity e) {
        if (e == null) return false;
        if (e instanceof ZborgMob) return true;
        if (e instanceof com.noctra.zuckerwars.entity.turret.AiSentryCannon c && c.isZuckerborgVariant()) return true;
        return e.getType().builtInRegistryHolder().is(ModTags.ZUCKERBORG_AFFILIATED);
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(ZborgFaction::onJoin);
        NeoForge.EVENT_BUS.addListener(ZborgFaction::onChangeTarget);
        NeoForge.EVENT_BUS.addListener(ZborgFaction::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(ZborgFaction::onDamage);
        NeoForge.EVENT_BUS.addListener(ZborgFaction::onDeath);
        NeoForge.EVENT_BUS.addListener(ZborgFaction::onServerTick);
    }

    static boolean enemy(LivingEntity self, LivingEntity other) {
        if (other == self || !other.isAlive()) return false;
        if (affiliated(other)) return false;
        if (other instanceof Player p) return !p.isCreative() && !p.isSpectator();
        return other instanceof Mob;
    }

    static void equip(Mob mob) {
        if (!EQUIPPED.add(mob)) return;
        // Step 10: Zuckerborg bosses (Warden, Wither, Ender Dragon) keep their exact vanilla boss AI & moveset
        if (mob instanceof com.noctra.zuckerwars.entity.zborg.ZborgWarden
                || mob instanceof com.noctra.zuckerwars.entity.zborg.ZborgWitherBoss
                || mob instanceof com.noctra.zuckerwars.entity.zborg.ZborgEnderDragon) return;
        if (mob instanceof PathfinderMob pm) {
            boolean hasAttack = mob.getAttributes().hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            pm.goalSelector.addGoal(2, new ZborgMeleeGoal(pm, hasAttack));
        }
        if (mob instanceof PathfinderMob hp) mob.targetSelector.addGoal(1, new HurtByTargetGoal(hp).setAlertOthers());
        mob.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(mob, Player.class, 10, true, false,
            (target, level) -> target instanceof Player p && !p.isCreative() && !p.isSpectator()));
        mob.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(mob, Mob.class, 10, true, false,
            (target, level) -> target instanceof Mob m && !affiliated(m)));
    }

    static class ZborgMeleeGoal extends MeleeAttackGoal {
        final boolean vanillaDamage;
        ZborgMeleeGoal(PathfinderMob mob, boolean vanillaDamage) { super(mob, 1.15, true); this.vanillaDamage = vanillaDamage; }
        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (vanillaDamage) { super.checkAndPerformAttack(target); return; }
            if (this.canPerformAttack(target)) {
                this.resetAttackCooldown();
                if (this.mob.level() instanceof ServerLevel sl) {
                    target.hurtServer(sl, this.mob.damageSources().mobAttack(this.mob), 3.0f);
                    this.mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                }
            }
        }
    }

    static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide()) return;
        if (e.getEntity() instanceof PathfinderMob sm && sm.getType().builtInRegistryHolder().is(ModTags.SCU_AFFILIATED))
            sm.goalSelector.addGoal(3, new com.noctra.zuckerwars.block.zcu.TargetZcuBeaconGoal(sm));
        if (e.getEntity() instanceof Mob m && m instanceof ZborgMob) { equip(m); return; }
        // In the Simulation only Zuckerborg versions of vanilla mobs exist: swap a freshly spawned vanilla mob.
        if (e.getEntity() instanceof Mob m && SimulationDimension.is(e.getLevel())
                && ZborgEntities.ZBORG_OF.containsKey(m.getType()) && e.getLevel() instanceof ServerLevel sl) {
            EntityType<?> z = ZborgEntities.ZBORG_OF.get(m.getType());
            if (!e.loadedFromDisk() && !SimulationIslandSpawner.canSpawnZborgAt(sl, m.blockPosition(), z)) {
                e.setCanceled(true);
                return;
            }
            Entity made = z.create(sl, EntitySpawnReason.NATURAL);
            if (made != null) {
                made.snapTo(m.getX(), m.getY(), m.getZ(), m.getYRot(), m.getXRot());
                if (m.getCustomName() != null) { made.setCustomName(m.getCustomName()); made.setCustomNameVisible(m.isCustomNameVisible()); }
                e.setCanceled(true);
                sl.getServer().execute(() -> sl.addFreshEntity(made));
            }
        }
    }

    static void onChangeTarget(LivingChangeTargetEvent e) {
        LivingEntity self = e.getEntity();
        LivingEntity t = e.getNewAboutToBeSetTarget();
        if (t == null) return;
        if (affiliated(self) && affiliated(t)) {
            e.setNewAboutToBeSetTarget(null);
            return;
        }
        // vanilla mobs never pick zborg? fine
        if (self instanceof Mob && !(self instanceof Player) && affiliated(t) && affiliated(self)) e.setNewAboutToBeSetTarget(null);
    }

    /** Step 10 / 7: Zuckerborg-affiliated entities (including bosses & turrets) never deal friendly-fire damage to each other. */
    static void onIncomingDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        if (!ZuckerwarsConfig.zborgNoFriendlyFire()) return;
        LivingEntity victim = e.getEntity();
        if (!affiliated(victim)) return;
        Entity src = e.getSource().getEntity();
        Entity direct = e.getSource().getDirectEntity();
        if ((src != null && affiliated(src)) || (direct != null && affiliated(direct))) {
            e.setCanceled(true);
        }
    }

    static void onDamage(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof Mob victim) || !affiliated(victim)) return;
        if (!(victim.level() instanceof ServerLevel sl)) return;
        Entity src = e.getSource().getEntity();
        if (!(src instanceof Player p) || p.isCreative()) return;
        double r = ZuckerwarsConfig.simAggroRadius();
        for (Mob m : sl.getEntitiesOfClass(Mob.class, victim.getBoundingBox().inflate(r), ZborgFaction::affiliated)) {
            if (m != victim && m.distanceToSqr(victim) > r * r) continue;
            if (m.getTarget() != p) m.setTarget(p);
        }
        if (victim.getTarget() != p) victim.setTarget(p);
    }

    static void onDeath(LivingDeathEvent e) {
        if (!ZuckerwarsConfig.simConvert()) return;
        LivingEntity dead = e.getEntity();
        if (!(dead instanceof Mob victim) || affiliated(victim) || !(victim.level() instanceof ServerLevel sl)) return;
        Entity killer = e.getSource().getEntity();
        if (killer == null || !affiliated(killer)) return;
        EntityType<?> z = ZborgEntities.ZBORG_OF.get(victim.getType());
        if (z == null) return;
        REVIVALS.add(new Revival(sl, z, victim.position(), victim.getYRot(), victim.getCustomName(), victim.isCustomNameVisible(), 40));
    }

    static void onServerTick(ServerTickEvent.Post e) {
        if (!REVIVALS.isEmpty()) {
            for (int i = 0; i < REVIVALS.size(); i++) {
                Revival r = REVIVALS.get(i);
                int left = r.ticksLeft() - 1;
                if (left % 4 == 0) {
                    r.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, r.pos().x, r.pos().y + 0.8, r.pos().z, 12, 0.5, 0.8, 0.5, 0.05);
                    r.level().sendParticles(ParticleTypes.END_ROD, r.pos().x, r.pos().y + 0.8, r.pos().z, 3, 0.4, 0.6, 0.4, 0.01);
                }
                if (left <= 0) {
                    Entity made = r.type().create(r.level(), EntitySpawnReason.MOB_SUMMONED);
                    if (made != null) {
                        made.snapTo(r.pos().x, r.pos().y, r.pos().z, r.yaw(), 0f);
                        if (r.name() != null) { made.setCustomName(r.name()); made.setCustomNameVisible(r.nameVisible()); }
                        if (made instanceof Mob mm) mm.finalizeSpawn(r.level(), r.level().getCurrentDifficultyAt(made.blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
                        r.level().addFreshEntity(made);
                        r.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, r.pos().x, r.pos().y + 0.8, r.pos().z, 30, 0.6, 0.9, 0.6, 0.2);
                    }
                    REVIVALS.remove(i--);
                } else {
                    REVIVALS.set(i, new Revival(r.level(), r.type(), r.pos(), r.yaw(), r.name(), r.nameVisible(), left));
                }
            }
        }
        if (e.getServer().getTickCount() % 20 == 0 && ZuckerwarsConfig.zborgPortalSeek()) seekPortals(e.getServer());
    }

    /**
     * update8 (Step 11): Zuckerborg-affiliated mobs in ANY non-Overworld dimension actively seek open portals
     * (player-made Nether/End portals or Zuckerborg ZCU/SCU/Boss portals) within portal_seek_radius (default 100 blocks)
     * and enter them. Once already in the Overworld, they do NOT attempt to go back through Zuckerborg portals.
     */
    static void seekPortals(net.minecraft.server.MinecraftServer server) {
        double radius = ZuckerwarsConfig.zborgPortalRadius();
        if (radius <= 0) return;
        for (ServerLevel sl : server.getAllLevels()) {
            // If already in the Overworld, do NOT go back through Zuckerborg portals
            if (sl.dimension().equals(net.minecraft.world.level.Level.OVERWORLD) && ZuckerwarsConfig.zborgStayInOverworld()) continue;

            List<Vec3> centres = new ArrayList<>();
            // 1. Open ZCU portals & return rings
            try { centres.addAll(ZcuPortals.openPortalCentres(sl)); } catch (Throwable ignored) {}
            // 2. Open SCU portals & return rings
            try {
                var scu = com.noctra.zuckerwars.world.scu.ScuPortals.get(server);
                String dimStr = sl.dimension().identifier().toString();
                for (var p : scu.portals()) if (p.dim().equals(dimStr)) centres.add(p.centre());
                if (com.noctra.zuckerwars.world.scu.ScuDimension.is(sl)) {
                    for (var r : scu.rings()) centres.add(r.centre());
                }
            } catch (Throwable ignored) {}
            // 3. Open player/boss portals (Nether Portal, End Portal, Boss Portal) near players in this dimension
            try {
                for (var sp : sl.players()) {
                    BlockPos base = sp.blockPosition();
                    int scanR = Math.min(48, (int) radius);
                    for (int dx = -scanR; dx <= scanR; dx += 4) {
                        for (int dz = -scanR; dz <= scanR; dz += 4) {
                            for (int dy = -16; dy <= 24; dy += 4) {
                                BlockPos bp = base.offset(dx, dy, dz);
                                if (!sl.isLoaded(bp)) continue;
                                var bs = sl.getBlockState(bp);
                                if (bs.is(net.minecraft.world.level.block.Blocks.NETHER_PORTAL)
                                        || bs.is(net.minecraft.world.level.block.Blocks.END_PORTAL)
                                        || bs.is(com.noctra.zuckerwars.registry.ModBlocks.BOSS_PORTAL.get())) {
                                    Vec3 vc = Vec3.atCenterOf(bp);
                                    boolean dup = false;
                                    for (Vec3 ex : centres) if (ex.distanceToSqr(vc) < 36) { dup = true; break; }
                                    if (!dup) centres.add(vc);
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}

            if (centres.isEmpty()) continue;
            for (Vec3 c : centres) {
                AABB box = new AABB(c, c).inflate(radius);
                for (Mob m : sl.getEntitiesOfClass(Mob.class, box, x -> affiliated(x) && x.isAlive())) {
                    double d2 = m.distanceToSqr(c);
                    if (d2 > radius * radius) continue;
                    if (d2 < 3.5) continue;
                    // Ground or flying navigation directly toward the open portal
                    m.getNavigation().moveTo(c.x, c.y, c.z, 1.2);
                    if (m.isNoGravity() || !m.onGround()) {
                        Vec3 dir = c.subtract(m.position()).normalize().scale(0.18);
                        m.setDeltaMovement(m.getDeltaMovement().scale(0.75).add(dir));
                    }
                }
            }
        }
    }

    private ZborgFaction() {}
}
