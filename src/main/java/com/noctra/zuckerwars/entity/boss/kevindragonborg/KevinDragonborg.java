package com.noctra.zuckerwars.entity.boss.kevindragonborg;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.util.GeckoLibUtil;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralMemory;
import com.noctra.zuckerwars.entity.boss.grandadmiral.BossTrailManager;
import com.noctra.zuckerwars.entity.boss.grandadmiral.Breadcrumb;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgGrandAdmiral;
import com.noctra.zuckerwars.entity.zborg.ZborgMob;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.vfx.BossVfx;
import com.noctra.zuckerwars.world.EntityChunkLoader;
import com.noctra.zuckerwars.world.portal.BossPortalManager;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.DragonFlightHistory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Enderborg Dragon — technological blue Zuckerborg-affiliated dragon boss (500 HP default).
 * update15:
 * - Shares the Grand Admiral's persistent player attack memory (AdmiralMemory), breadcrumb tracking (BossTrailManager),
 *   chunk loading, and cross-dimension BossPortalManager pursuit rules.
 * - Always follows and targets the player who last attacked it no matter where they are, staying < 80 blocks away.
 * - Adapts attack behavior based on whether the targeted player is holding a sword (aggressive close-quarters swoops &
 *   faster claw/melee combos) or a bow/crossbow (evasive high-speed aerial weaving & rapid ranged lightning/breath pressure).
 */
public class KevinDragonborg extends Mob implements GeoEntity, ZborgMob, Enemy {
    public static final int PHASE_DURATION_TICKS = 600; // 30 seconds

    public enum WeaponFightStyle { DEFAULT, SWORD, BOW }

    public static final EntityDataAccessor<Boolean> DATA_AIRBORNE = SynchedEntityData.defineId(KevinDragonborg.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Integer> DATA_ATTACK_KIND = SynchedEntityData.defineId(KevinDragonborg.class, EntityDataSerializers.INT);

    public static final DataTicket<Boolean> TICKET_AIRBORNE = DataTicket.create("zuckerwars_enderborg_airborne", Boolean.class);

    private static final String AP = "animation.enderborg_dragon.";
    private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop(AP + "fly");
    private static final RawAnimation ANIM_IDLE_GROUND = RawAnimation.begin().thenLoop(AP + "idle_ground");
    public static final List<String> REQUIRED_ANIMATIONS = List.of(
        AP + "fly", AP + "idle_ground", AP + "claw_swipe", AP + "tail_swipe",
        AP + "bite", AP + "breath_attack", AP + "plasma_breath", AP + "attack"
    );

    static {
        BossPortalManager.ARRIVAL_HOOKS.add(info -> {
            if (info.entity() instanceof KevinDragonborg dragon) {
                dragon.onPortalArrive(info.pairId());
            }
        });
    }

    public final DragonFlightHistory flightHistory = new DragonFlightHistory();
    public float oFlapTime;
    public float flapTime;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossBar = new ServerBossEvent(
        UUID.randomUUID(),
        Component.translatable("entity.zuckerwars.enderborg_dragon"),
        BossEvent.BossBarColor.BLUE,
        BossEvent.BossBarOverlay.PROGRESS
    );

    // update15: persistent player attack memory + pursuit portal state
    private final AdmiralMemory memory = new AdmiralMemory();
    private java.lang.ref.WeakReference<Player> lastAttackerRef;
    private final EntityChunkLoader.Holder chunkHolder = new EntityChunkLoader.Holder(1);
    private long portalPairId = -1;
    private long portalRetryAt = 0;
    private int portalWalkTicks = 0;
    private int trailNodeIndex = -1;
    private String lastExecutedAttack = "";

    private boolean airborne = true;
    private int phaseTicks;
    private int attackCooldown = 40;
    private int airAttackIndex;
    private int groundAttackIndex;
    private int breathTicksRemaining;
    private double admiralTargetY = Double.NaN;
    private float admiralTargetYaw = Float.NaN;
    private @Nullable Vec3 admiralDesiredPos;
    private int admiralControlTicks = 0;
    private String pendingAttackType = "";
    private int pendingAttackTicks = 0;
    private float orbitAngle;
    private @Nullable UUID riderAdmiralId;

    public KevinDragonborg(EntityType<? extends KevinDragonborg> type, Level level) {
        super(type, level);
        this.xpReward = 250;
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, ZuckerwarsConfig.DEF_KEVIN_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, 0.36)
            .add(Attributes.FLYING_SPEED, 0.85)
            .add(Attributes.ATTACK_DAMAGE, ZuckerwarsConfig.DEF_KEVIN_DAMAGE)
            .add(Attributes.ARMOR, 8.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
            .add(Attributes.FOLLOW_RANGE, 96.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_AIRBORNE, true);
        builder.define(DATA_ATTACK_KIND, 0);
    }

    public void setAdmiralControl(double targetY, float targetYaw, Vec3 desiredPos) {
        this.admiralTargetY = targetY;
        this.admiralTargetYaw = targetYaw;
        this.admiralDesiredPos = desiredPos;
        this.admiralControlTicks = 10;
    }

    public boolean hasAdmiralControl() { return admiralControlTicks > 0 && admiralDesiredPos != null && !Double.isNaN(admiralTargetY); }
    public double getAdmiralTargetY() { return admiralTargetY; }
    public float getAdmiralTargetYaw() { return admiralTargetYaw; }
    public String getPendingAttackType() { return pendingAttackType; }
    public String getLastExecutedAttack() { return lastExecutedAttack; }

    public boolean isAirbornePhase() { return this.entityData.get(DATA_AIRBORNE); }
    public int getPhaseTicks() { return phaseTicks; }
    public int getGroundAttackIndex() { return groundAttackIndex; }

    public void setRiderAdmiral(@Nullable UUID id) { this.riderAdmiralId = id; }
    public @Nullable UUID getRiderAdmiralId() { return riderAdmiralId; }

    public AdmiralMemory getMemory() { return memory; }
    public @Nullable UUID getLastAttackingPlayerId() { return memory.currentTarget; }
    public long getActivePortalPairId() { return portalPairId; }

    /** Copy player attack memory from the riding Zuckerborg Grand Admiral when Phase 4 begins. */
    public void copyMemoryFrom(AdmiralMemory src) {
        if (src == null) return;
        this.memory.fightActive = src.fightActive;
        this.memory.currentTarget = src.currentTarget;
        this.memory.preferredTarget = src.preferredTarget;
        this.memory.attackers.clear();
        for (var e : src.attackers.entrySet()) {
            AdmiralMemory.AttackerRecord s = e.getValue();
            // Recreate via recordAttack-equivalent state
            if (level() instanceof ServerLevel sl && sl.getServer() != null) {
                ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(e.getKey());
                if (sp != null) {
                    AdmiralMemory.AttackerRecord copy = this.memory.recordAttack(sp, s.totalDamage, s.lastHitTick);
                    copy.firstHitTick = s.firstHitTick;
                    copy.hitCount = Math.max(1, s.hitCount);
                    BossTrailManager.get(sl.getServer()).startTracking(this.getUUID(), sp);
                }
            }
        }
    }

    /** Record a player attack and make them the current target (last attacker wins). */
    public void recordPlayerAttack(Player p, float amount) {
        if (p == null || p.isCreative() || p.isSpectator()) return;
        long now = level().getGameTime();
        memory.recordAttack(p, Math.max(0.1f, amount), now);
        memory.fightActive = true;
        memory.currentTarget = p.getUUID();
        memory.preferredTarget = p.getUUID();
        lastAttackerRef = new java.lang.ref.WeakReference<>(p);
        trailNodeIndex = -1;
        if (p instanceof ServerPlayer sp && level() instanceof ServerLevel sl && sl.getServer() != null) {
            BossTrailManager.get(sl.getServer()).startTracking(this.getUUID(), sp);
        }
    }

    /** Sword vs. Bow combat stance detection matching the Zuckerborg Grand Admiral's weapon-adaptive rules. */
    public WeaponFightStyle getWeaponFightStyle(@Nullable LivingEntity target) {
        if (!ZuckerwarsConfig.admiralWeaponAdaptiveAi() || !(target instanceof Player p)) {
            return WeaponFightStyle.DEFAULT;
        }
        ItemStack main = p.getMainHandItem();
        if (main.is(ItemTags.SWORDS)) return WeaponFightStyle.SWORD;
        if (main.getItem() instanceof BowItem || main.getItem() instanceof CrossbowItem) return WeaponFightStyle.BOW;
        ItemStack off = p.getOffhandItem();
        if (off.is(ItemTags.SWORDS)) return WeaponFightStyle.SWORD;
        if (off.getItem() instanceof BowItem || off.getItem() instanceof CrossbowItem) return WeaponFightStyle.BOW;
        return WeaponFightStyle.DEFAULT;
    }

    /** Force phase for GameTests / DevAutoTest. */
    public void forcePhase(boolean air) {
        this.airborne = air;
        this.phaseTicks = 0;
        this.setNoGravity(air);
        this.entityData.set(DATA_AIRBORNE, air);
    }

    private void onPortalArrive(long arrivedPairId) {
        if (this.portalPairId == arrivedPairId) {
            this.portalPairId = -1;
            this.portalWalkTicks = 0;
            this.trailNodeIndex = -1;
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        Player responsible = AdmiralMemory.resolveResponsiblePlayer(source);
        if (responsible != null && !responsible.isCreative() && !responsible.isSpectator()) {
            recordPlayerAttack(responsible, amount);
            // Keep Phase 4 Grand Admiral passenger in sync with last attacking player
            for (Entity pass : getPassengers()) {
                if (pass instanceof ZuckerborgGrandAdmiral admiral) {
                    admiral.syncPhase4Attacker(responsible, amount);
                }
            }
        }
        return hurt;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && level() instanceof ServerLevel sl && sl.getServer() != null) {
            if (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED) {
                BossTrailManager.get(sl.getServer()).releaseBoss(this.getUUID());
                BossPortalManager.get(sl.getServer()).abortForBoss(sl.getServer(), this.getUUID());
                chunkHolder.releaseAll(this.getUUID());
            }
        }
        super.remove(reason);
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) { return false; }

    @Override
    public boolean requiresCustomPersistence() { return true; }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) { return false; }

    @Override
    public boolean canBreatheUnderwater() { return true; }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float scale) {
        return new Vec3(0.0, dimensions.height() * 0.38, 0.05);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossBar.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if (name != null) this.bossBar.setName(name);
    }

    private void syncConfiguredHealth() {
        AttributeInstance mh = this.getAttribute(Attributes.MAX_HEALTH);
        if (mh == null) return;
        double want = ZuckerwarsConfig.kevinHealth();
        double cur = this.getMaxHealth();
        if (Math.abs(cur - want) < 0.01) return;
        double frac = cur > 0 ? Mth.clamp(this.getHealth() / cur, 0.0, 1.0) : 1.0;
        mh.setBaseValue(want);
        this.setHealth((float) Math.max(1.0, want * frac));
    }

    public static boolean isTargetInAir(Level level, LivingEntity target) {
        if (target.onGround()) return false;
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target.getBlockX(), target.getBlockZ());
        return (target.getY() - surfaceY) > 2.5;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        this.oFlapTime = this.flapTime;
        this.flapTime += isAirbornePhase() ? 0.08f : 0.02f;
        this.flightHistory.record(this.getY(), this.getYRot());
    }

    /** Resolves the remembered last-attacking player across all dimensions, falling back to local enemies if never attacked. */
    public @Nullable ServerPlayer resolveTrackedPlayer(ServerLevel sl) {
        MinecraftServer server = sl.getServer();
        if (server == null) return null;
        if (memory.currentTarget != null) {
            ServerPlayer p = server.getPlayerList().getPlayer(memory.currentTarget);
            if (AdmiralMemory.validAttacker(p)) return p;
        }
        // Fallback to most recent online attacker in memory
        ServerPlayer best = null;
        long bestTick = Long.MIN_VALUE;
        for (AdmiralMemory.AttackerRecord r : memory.attackers.values()) {
            ServerPlayer p = server.getPlayerList().getPlayer(r.uuid);
            if (AdmiralMemory.validAttacker(p) && r.lastHitTick > bestTick) {
                bestTick = r.lastHitTick;
                best = p;
            }
        }
        if (best != null) memory.currentTarget = best.getUUID();
        return best;
    }

    @Override
    protected void customServerAiStep(ServerLevel sl) {
        super.customServerAiStep(sl);
        syncConfiguredHealth();
        memory.decay();
        this.bossBar.setProgress(Mth.clamp(this.getHealth() / Math.max(1f, this.getMaxHealth()), 0f, 1f));

        // 1. Check remembered last attacking player first (cross-distance & cross-dimension!)
        ServerPlayer tracked = resolveTrackedPlayer(sl);
        if (tracked != null) {
            chunkHolder.update(sl, this.getUUID(), this.chunkPosition());
            if (tracked.level().dimension() != sl.dimension()) {
                this.setTarget(null);
                tickCrossDimensionPortal(sl, tracked);
                return;
            }
        }

        // If we had an unused portal and target returned to our dimension, abort it
        if (portalPairId >= 0 && tracked != null && tracked.level().dimension() == sl.dimension() && this.distanceTo(tracked) < 116.0) {
            BossPortalManager mgr = BossPortalManager.get(sl.getServer());
            BossPortalManager.Pair p = mgr.pair(portalPairId);
            if (p != null && !p.bossPassed) mgr.remove(sl.getServer(), p);
            portalPairId = -1;
            portalWalkTicks = 0;
        }

        Player trackedAny = tracked;
        if (trackedAny == null && lastAttackerRef != null) {
            Player mp = lastAttackerRef.get();
            if (mp != null && mp.isAlive() && !mp.isCreative() && !mp.isSpectator()
                    && mp.getUUID().equals(memory.currentTarget) && mp.level().dimension() == sl.dimension()) {
                trackedAny = mp;
            }
        }
        LivingEntity target = trackedAny != null ? trackedAny : acquireLocalTarget(sl);
        this.setTarget(target);

        WeaponFightStyle style = getWeaponFightStyle(target);
        phaseTicks++;
        boolean targetInAir = target != null && isTargetInAir(sl, target);
        double maxFollow = ZuckerwarsConfig.kevinMaxFollowDist();
        boolean urgentPursuit = target != null && this.distanceTo(target) > Math.max(24.0, maxFollow - 12.0);

        // Air / Ground phase cycle adapted by weapon style & pursuit distance
        if (airborne) {
            int airDuration = (style == WeaponFightStyle.SWORD && !this.isVehicle()) ? PHASE_DURATION_TICKS / 3 : PHASE_DURATION_TICKS;
            if (phaseTicks >= airDuration && !urgentPursuit && style != WeaponFightStyle.BOW) {
                if (!targetInAir && !this.isVehicle()) {
                    airborne = false;
                    phaseTicks = 0;
                    this.setNoGravity(false);
                    this.entityData.set(DATA_AIRBORNE, false);
                } else if (!targetInAir && this.isVehicle()) {
                    phaseTicks = 0;
                } else {
                    phaseTicks = airDuration;
                }
            }
        } else {
            // Against BOW or during urgent pursuit (> 68b), immediately take off!
            if (phaseTicks >= PHASE_DURATION_TICKS || targetInAir || urgentPursuit || style == WeaponFightStyle.BOW) {
                airborne = true;
                phaseTicks = 0;
                this.setNoGravity(true);
                this.entityData.set(DATA_AIRBORNE, true);
            }
        }

        if (attackCooldown > 0) attackCooldown--;
        if (admiralControlTicks > 0) admiralControlTicks--;
        if (pendingAttackTicks > 0) {
            pendingAttackTicks--;
            if (pendingAttackTicks == 0 && target != null) {
                switch (pendingAttackType) {
                    case "bite" -> resolveBiteHit(sl, target);
                    case "tail_swipe" -> resolveTailSwipeHit(sl, target);
                    case "plasma_breath" -> { breathTicksRemaining = 36; tickElectricBreath(sl, target); }
                    default -> {}
                }
                pendingAttackType = "";
            }
        }

        if (breathTicksRemaining > 0) {
            breathTicksRemaining--;
            if (target != null) tickElectricBreath(sl, target);
        }

        if (target == null) {
            if (airborne) {
                this.setDeltaMovement(this.getDeltaMovement().scale(0.85));
            }
            return;
        }

        double dist = this.distanceTo(target);
        faceTowards(target.position(), 14.0f);

        // update17: portals are ONLY used to change dimensions. A far player in the same dimension is chased by
        // flying, never by opening a portal or teleporting. Clean up any leftover same-dimension pair.
        if (tracked != null && portalPairId >= 0 && tracked.level().dimension() == sl.dimension()) {
            BossPortalManager mgr = BossPortalManager.get(sl.getServer());
            BossPortalManager.Pair p = mgr.pair(portalPairId);
            if (p != null && !p.bossPassed) mgr.remove(sl.getServer(), p);
            portalPairId = -1;
            portalWalkTicks = 0;
        }

        if (airborne) {
            tickAirBehavior(sl, target, dist, style, maxFollow);
        } else {
            tickGroundBehavior(sl, target, dist, style);
        }
    }

    /** update17 test hook: run the cross-dimension portal logic once for the given player. */
    public void testTickCrossDimensionPortal(ServerLevel sl, ServerPlayer target) { tickCrossDimensionPortal(sl, target); }

    private void tickCrossDimensionPortal(ServerLevel sl, ServerPlayer target) {
        MinecraftServer server = sl.getServer();
        if (server == null) return;
        // update17: never open a portal to, or teleport to, a player in the same dimension
        if (target.level().dimension() == sl.dimension()) {
            if (portalPairId >= 0) {
                BossPortalManager m0 = BossPortalManager.get(server);
                BossPortalManager.Pair p0 = m0.pair(portalPairId);
                if (p0 != null && !p0.bossPassed) m0.remove(server, p0);
                portalPairId = -1;
                portalWalkTicks = 0;
            }
            return;
        }
        BossPortalManager mgr = BossPortalManager.get(server);
        BossPortalManager.Pair pair = portalPairId >= 0 ? mgr.pair(portalPairId) : null;
        if (pair == null) {
            portalPairId = -1;
            if (sl.getGameTime() < portalRetryAt) {
                // Keep flying toward target if in same dimension while waiting for portal retry
                if (target.level().dimension() == sl.dimension()) {
                    Vec3 toT = target.position().add(0, 8, 0).subtract(this.position());
                    if (toT.lengthSqr() > 1e-4) this.setDeltaMovement(toT.normalize().scale(2.2));
                }
                return;
            }
            ServerLevel destLevel = target.level();
            BossPortalManager.Side orig = BossPortalManager.findOrigin(sl, this.position(), this.getYRot(), 16);
            BossPortalManager.Side dest = BossPortalManager.findDestination(destLevel, target.position(), 40, true);
            if (orig == null || dest == null) {
                portalRetryAt = sl.getGameTime() + 60;
                return;
            }
            pair = mgr.create(server, this.getUUID(), orig, dest);
            mgr.start(pair);
            this.portalPairId = pair.id;
            this.portalWalkTicks = 0;
            BossVfx.send(sl, VfxKind.PORTAL_RUNES, getId(), orig.centre(), Vec3.ZERO, 2, 40, 6.0f);
        }
        // Fly toward portal origin and transit once READY
        Vec3 portalCenter = pair.origin.centre();
        faceTowards(portalCenter, 16f);
        Vec3 toPortal = portalCenter.subtract(this.position());
        if (toPortal.length() > 1.5) {
            this.setDeltaMovement(toPortal.normalize().scale(Math.min(0.85, toPortal.length() * 0.15)));
        } else {
            this.setDeltaMovement(Vec3.ZERO);
        }
        if (pair.stage == BossPortalManager.Stage.READY) {
            portalWalkTicks++;
            if (toPortal.length() <= 3.5 || portalWalkTicks >= 30) {
                mgr.forceTransport(this, pair.id);
                portalWalkTicks = 0;
            }
        }
    }

    private void tickAirBehavior(ServerLevel sl, LivingEntity target, double dist, WeaponFightStyle style, double maxFollow) {
        this.setNoGravity(true);
        Vec3 goal;
        double urgentThreshold = Math.max(24.0, maxFollow - 12.0);

        if (dist > urgentThreshold) {
            // Relentless pursuit: close rapidly to stay strictly < maxFollow (80 blocks)!
            Vec3 pursuitGoal = target.position().add(0, 7.0, 0);
            if (target instanceof ServerPlayer sp && sl.getServer() != null) {
                List<Breadcrumb> trail = BossTrailManager.get(sl.getServer()).trail(sp.getUUID());
                if (!trail.isEmpty() && dist > maxFollow) {
                    if (trailNodeIndex < 0 || trailNodeIndex >= trail.size()) trailNodeIndex = trail.size() - 1;
                    Breadcrumb bc = trail.get(trailNodeIndex);
                    if (bc.dim().equals(sl.dimension()) && bc.pos().distanceTo(this.position()) > 6.0 && bc.pos().distanceTo(target.position()) < dist) {
                        pursuitGoal = bc.pos().add(0, 7.0, 0);
                    }
                }
            }
            Vec3 toGoal = pursuitGoal.subtract(this.position());
            double len = toGoal.length();
            double speed = dist > maxFollow ? 2.45 : 1.65;
            Vec3 vel = len > 0.5 ? toGoal.normalize().scale(Math.min(speed, len * 0.25)) : Vec3.ZERO;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.5).add(vel.scale(0.5)));
            if (dist > maxFollow) return;
        } else {
            if (hasAdmiralControl() && admiralDesiredPos != null && admiralDesiredPos.distanceTo(target.position()) < maxFollow - 8.0) {
                goal = new Vec3(admiralDesiredPos.x, admiralTargetY, admiralDesiredPos.z);
                if (!Float.isNaN(admiralTargetYaw)) {
                    float ny = Mth.approachDegrees(this.getYRot(), admiralTargetYaw, 10.0f);
                    this.setYRot(ny);
                    this.yBodyRot = ny;
                    this.yHeadRot = ny;
                }
            } else {
                // Weapon-adaptive orbit geometry!
                float angularStep = switch (style) {
                    case BOW -> 0.095f;    // fast evasive weaving against bow users
                    case SWORD -> 0.055f;  // tight swoop against sword users
                    case DEFAULT -> 0.045f;
                };
                orbitAngle += angularStep;
                double desiredRadius = switch (style) {
                    case SWORD -> this.isVehicle() ? 10.0 : 8.5;
                    case BOW -> this.isVehicle() ? 20.0 : 18.0;
                    case DEFAULT -> this.isVehicle() ? 18.0 : 14.0;
                };
                double desiredHeight = switch (style) {
                    case SWORD -> this.isVehicle() ? 7.0 : 4.5;
                    case BOW -> this.isVehicle() ? 13.0 : 11.0;
                    case DEFAULT -> this.isVehicle() ? 12.0 : 9.0;
                };
                goal = target.position().add(Math.cos(orbitAngle) * desiredRadius, desiredHeight, Math.sin(orbitAngle) * desiredRadius);
            }
            Vec3 toGoal = goal.subtract(this.position());
            double len = toGoal.length();
            double maxSpeed = style == WeaponFightStyle.BOW ? 0.95 : (style == WeaponFightStyle.SWORD ? 0.88 : 0.72);
            Vec3 vel = len > 0.5 ? toGoal.normalize().scale(Math.min(maxSpeed, len * 0.12)) : Vec3.ZERO;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.75).add(vel.scale(0.25)));
        }

        if (attackCooldown > 0) return;
        double atkSpeed = ZuckerwarsConfig.kevinAttackSpeed();
        double styleMult = style == WeaponFightStyle.SWORD ? 0.72 : (style == WeaponFightStyle.BOW ? 0.80 : 1.0);
        int cd = Math.max(16, (int) Math.round((65 * styleMult) / atkSpeed));

        // Sword counter: aggressive close-range spark claw swoops (extended reach up to 11 blocks)
        if (style == WeaponFightStyle.SWORD) {
            if (dist <= 11.5) {
                performAirSparkClawSwipe(sl, target);
                attackCooldown = Math.max(14, (int) Math.round(34 / atkSpeed));
                return;
            }
            // Dive toward sword user while breathing lightning
            startElectricBreath(sl, target);
            attackCooldown = cd;
            return;
        }

        // Bow counter: relentless ranged lightning storm charges & electric dragon's breath sweeps (2:1 charges to breath)
        if (style == WeaponFightStyle.BOW) {
            if (airAttackIndex % 3 == 2) {
                startElectricBreath(sl, target);
            } else {
                fireLightningStormCharge(sl, target);
            }
            airAttackIndex++;
            attackCooldown = cd;
            return;
        }

        // Default behavior
        if (dist <= 7.5) {
            performAirSparkClawSwipe(sl, target);
            attackCooldown = Math.max(18, (int) Math.round(45 / atkSpeed));
            return;
        }
        if (airAttackIndex % 2 == 0) {
            startElectricBreath(sl, target);
        } else {
            fireLightningStormCharge(sl, target);
        }
        airAttackIndex++;
        attackCooldown = cd;
    }

    private void tickGroundBehavior(ServerLevel sl, LivingEntity target, double dist, WeaponFightStyle style) {
        this.setNoGravity(false);
        double moveSpd = style == WeaponFightStyle.SWORD ? 0.42 : 0.32;
        if (dist > 4.5) {
            Vec3 flat = target.position().subtract(this.position()).multiply(1, 0, 1);
            if (flat.lengthSqr() > 1e-4) {
                Vec3 step = flat.normalize().scale(moveSpd);
                this.setDeltaMovement(step.x, this.getDeltaMovement().y, step.z);
            }
        } else {
            this.setDeltaMovement(this.getDeltaMovement().x * 0.5, this.getDeltaMovement().y, this.getDeltaMovement().z * 0.5);
        }

        if (attackCooldown > 0 || dist > 14.0) return;
        double atkSpeed = ZuckerwarsConfig.kevinAttackSpeed();
        double styleMult = style == WeaponFightStyle.SWORD ? 0.72 : 1.0;
        int cd = Math.max(14, (int) Math.round((55 * styleMult) / atkSpeed));

        // Against sword users on the ground: pure melee combo cycle (claw -> bite -> tail swipe)
        if (style == WeaponFightStyle.SWORD) {
            int choice = groundAttackIndex % 3;
            groundAttackIndex++;
            switch (choice) {
                case 0 -> performGroundComboClawSlash(sl, target);
                case 1 -> performGroundBite(sl, target);
                default -> performGroundTailSwipe(sl, target);
            }
            attackCooldown = cd;
            return;
        }

        int choice = groundAttackIndex % 4;
        groundAttackIndex++;
        switch (choice) {
            case 0 -> performGroundComboClawSlash(sl, target);
            case 1 -> performGroundTailSwipe(sl, target);
            case 2 -> performGroundBite(sl, target);
            default -> startElectricBreath(sl, target);
        }
        attackCooldown = cd;
    }

    private void performAirSparkClawSwipe(ServerLevel sl, LivingEntity target) {
        lastExecutedAttack = "air_spark_claw";
        triggerAnim("action", "claw_swipe");
        float dmg = (float) (ZuckerwarsConfig.kevinDamage() * 1.15);
        Vec3 center = this.getEyePosition().add(this.getLookAngle().scale(3.0));
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(4.5), x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
            e.hurtServer(sl, sl.damageSources().mobAttack(this), dmg);
            Vec3 push = e.position().subtract(this.position()).normalize().scale(0.9).add(0, 0.35, 0);
            e.push(push.x, push.y, push.z);
            e.hurtMarked = true;
        }
        BossVfx.send(sl, VfxKind.SLASH, getId(), center, this.getLookAngle(), 1, 10, 4.0f);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 25, 1.5, 1.2, 1.5, 0.2);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 1.8f, 1.4f);
    }

    private void performGroundComboClawSlash(ServerLevel sl, LivingEntity target) {
        lastExecutedAttack = "ground_claw_slash";
        triggerAnim("action", "claw_swipe");
        float dmg = (float) (ZuckerwarsConfig.kevinDamage() * 1.1);
        Vec3 front = this.position().add(0, 1.8, 0).add(this.getLookAngle().multiply(1, 0, 1).normalize().scale(3.2));
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(front, front).inflate(4.0), x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
            e.hurtServer(sl, sl.damageSources().mobAttack(this), dmg);
        }
        BossVfx.send(sl, VfxKind.SLASH, getId(), front, this.getLookAngle(), 1, 12, 3.8f);
        BossVfx.send(sl, VfxKind.SLASH, getId(), front.add(0, 0.7, 0), this.getLookAngle().scale(-1), 2, 12, 3.5f);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 2.0f, 0.7f);
    }

    public void performGroundTailSwipe(ServerLevel sl, LivingEntity target) {
        lastExecutedAttack = "ground_tail_swipe";
        triggerAnim("action", "tail_swipe");
        pendingAttackType = "tail_swipe";
        pendingAttackTicks = 10;
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.6f, 1.15f);
    }

    private void resolveTailSwipeHit(ServerLevel sl, LivingEntity target) {
        float dmg = (float) (ZuckerwarsConfig.kevinDamage() * 0.95);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.5), x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
            e.hurtServer(sl, sl.damageSources().mobAttack(this), dmg);
            Vec3 away = e.position().subtract(this.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
            Vec3 kb = away.normalize().scale(1.4).add(0, 0.45, 0);
            e.push(kb.x, kb.y, kb.z);
            e.hurtMarked = true;
        }
        BossVfx.send(sl, VfxKind.SHOCKWAVE, getId(), this.position().add(0, 0.5, 0), Vec3.ZERO, 1, 16, 6.5f);
    }

    public void performGroundBite(ServerLevel sl, LivingEntity target) {
        lastExecutedAttack = "ground_bite";
        triggerAnim("action", "bite");
        pendingAttackType = "bite";
        pendingAttackTicks = 8;
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 2.0f, 0.65f);
    }

    private void resolveBiteHit(ServerLevel sl, LivingEntity target) {
        float dmg = (float) (ZuckerwarsConfig.kevinDamage() * 1.35);
        Vec3 jaw = this.position().add(0, 1.6, 0).add(this.getLookAngle().multiply(1, 0, 1).normalize().scale(3.8));
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(jaw, jaw).inflate(3.2), x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
            e.hurtServer(sl, sl.damageSources().mobAttack(this), dmg);
        }
        BossVfx.send(sl, VfxKind.IMPACT_FLASH, getId(), jaw, Vec3.ZERO, 1, 10, 2.5f);
    }

    public void startElectricBreath(ServerLevel sl, LivingEntity target) {
        lastExecutedAttack = "electric_breath";
        triggerAnim("action", "breath_attack");
        this.breathTicksRemaining = 32;
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.HOSTILE, 2.0f, 1.25f);
    }

    private void tickElectricBreath(ServerLevel sl, LivingEntity target) {
        Vec3 mouth = this.position().add(0, 2.0, 0).add(this.getLookAngle().scale(2.8));
        Vec3 toTarget = target.getEyePosition().subtract(mouth);
        Vec3 dir = toTarget.lengthSqr() > 1e-4 ? toTarget.normalize() : this.getLookAngle();
        double range = 24.0;
        if (breathTicksRemaining % 4 == 0) {
            BossVfx.send(sl, VfxKind.DRAGON_BREATH, getId(), mouth, dir.scale(range), 1, 8, 3.2f);
            float dmg = (float) (ZuckerwarsConfig.kevinDamage() * 0.45);
            AABB search = new AABB(mouth, mouth.add(dir.scale(range))).inflate(4.0);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, search, x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
                Vec3 rel = e.getEyePosition().subtract(mouth);
                double proj = rel.dot(dir);
                if (proj > 0 && proj <= range) {
                    Vec3 closest = mouth.add(dir.scale(proj));
                    if (e.getEyePosition().distanceTo(closest) <= 3.0) {
                        e.hurtServer(sl, sl.damageSources().lightningBolt(), dmg);
                    }
                }
            }
        }
    }

    public void fireLightningStormCharge(ServerLevel sl, LivingEntity target) {
        lastExecutedAttack = "lightning_storm_charge";
        triggerAnim("action", "breath_attack");
        Vec3 mouth = this.position().add(0, 2.0, 0).add(this.getLookAngle().scale(2.5));
        Vec3 dir = target.getEyePosition().subtract(mouth);
        KevinLightningCharge charge = new KevinLightningCharge(sl, this, dir);
        charge.setPos(mouth.x, mouth.y, mouth.z);
        sl.addFreshEntity(charge);
        sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.5f, 1.6f);
    }

    private @Nullable LivingEntity acquireLocalTarget(ServerLevel sl) {
        AABB box = this.getBoundingBox().inflate(72.0);
        LivingEntity best = null;
        double bestDist = 72.0 * 72.0;
        for (Player p : sl.getEntitiesOfClass(Player.class, box, x -> x.isAlive() && !x.isCreative() && !x.isSpectator() && !ZborgFaction.affiliated(x))) {
            double d2 = p.distanceToSqr(this);
            if (d2 < bestDist) {
                bestDist = d2;
                best = p;
            }
        }
        if (best != null) return best;
        for (Mob m : sl.getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(36.0), x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
            double d2 = m.distanceToSqr(this);
            if (d2 < bestDist) {
                bestDist = d2;
                best = m;
            }
        }
        return best;
    }

    private void faceTowards(Vec3 pos, float maxTurn) {
        double dx = pos.x - getX(), dz = pos.z - getZ();
        if (dx * dx + dz * dz < 1e-4) return;
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        float next = Mth.approachDegrees(getYRot(), want, maxTurn);
        setYRot(next);
        yBodyRot = next;
        yHeadRot = next;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("Airborne", airborne);
        out.putInt("PhaseTicks", phaseTicks);
        out.putInt("GroundAtkIdx", groundAttackIndex);
        out.putLong("PortalPairId", portalPairId);
        if (riderAdmiralId != null) out.putString("RiderAdmiral", riderAdmiralId.toString());
        memory.save(out.child("DragonMemory"));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        airborne = in.getBooleanOr("Airborne", true);
        phaseTicks = in.getIntOr("PhaseTicks", 0);
        groundAttackIndex = in.getIntOr("GroundAtkIdx", 0);
        portalPairId = in.getLongOr("PortalPairId", -1L);
        this.setNoGravity(airborne);
        this.entityData.set(DATA_AIRBORNE, airborne);
        in.getString("RiderAdmiral").ifPresent(s -> {
            if (!s.isEmpty()) try { riderAdmiralId = UUID.fromString(s); } catch (IllegalArgumentException ignored) {}
        });
        in.child("DragonMemory").ifPresent(memory::load);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<KevinDragonborg> main = new AnimationController<>("main", 4, test -> {
            boolean air = Boolean.TRUE.equals(test.getDataOrDefault(TICKET_AIRBORNE, true));
            return test.setAndContinue(air ? ANIM_FLY : ANIM_IDLE_GROUND);
        });
        main.triggerableAnim("claw_swipe", RawAnimation.begin().thenPlay(AP + "claw_swipe"));
        main.triggerableAnim("tail_swipe", RawAnimation.begin().thenPlay(AP + "tail_swipe"));
        main.triggerableAnim("bite", RawAnimation.begin().thenPlay(AP + "bite"));
        main.triggerableAnim("breath_attack", RawAnimation.begin().thenPlay(AP + "breath_attack"));
        main.setSoundKeyframeHandler(e -> {});
        main.setParticleKeyframeHandler(e -> {});
        main.setCustomInstructionKeyframeHandler(e -> {});
        controllers.add(main);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }
}
