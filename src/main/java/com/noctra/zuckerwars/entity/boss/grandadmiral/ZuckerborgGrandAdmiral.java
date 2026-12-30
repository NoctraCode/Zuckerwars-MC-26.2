package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.distant.DistantSyncable;
import com.noctra.zuckerwars.network.BossMusicPayloads;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.vfx.BossVfx;
import com.noctra.zuckerwars.world.EntityChunkLoader;
import com.noctra.zuckerwars.world.portal.BossPortalManager;
import com.noctra.zuckerwars.registry.ModDamageTypes;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Zuckerborg Grand Admiral boss (AI_DESIGN.md). Ender-Dragon-style FSM ticked from customServerAiStep; goal selectors stay empty.
 * Server owns every hit (AttackDef ticks); GeckoLib triggers only drive visuals.
 */
public class ZuckerborgGrandAdmiral extends Monster implements GeoEntity, DistantSyncable {
    /** Live bosses on this server, by UUID (server thread only). */
    public static final Map<UUID, ZuckerborgGrandAdmiral> LIVE = new ConcurrentHashMap<>();

    static final EntityDataAccessor<Byte> DATA_PHASE = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Byte> DATA_STATE = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Byte> DATA_ATTACK_ID = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Integer> DATA_ATTACK_START = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Byte> DATA_ORBIT_ID = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Byte> DATA_TURN = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Integer> DATA_TARGET_ID = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> DATA_DEATH_TICK = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Optional<BlockPos>> DATA_SLAM_POINT = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    static final EntityDataAccessor<Boolean> DATA_FLYING = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.BOOLEAN);

    static final EntityDataAccessor<Byte> DATA_STRAFE = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Float> DATA_ATTACK_SPEED = SynchedEntityData.defineId(ZuckerborgGrandAdmiral.class, EntityDataSerializers.FLOAT);

    static final Identifier PHASE2_HEALTH = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "grand_admiral_phase2_health");
    static final Identifier P3_MELEE_SPEED = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "p3_melee_speed");

    static {
        // chunk tickets of a boss that died / was removed have no chase record any more -> dropped when the level loads
        EntityChunkLoader.KEEP_ENTITY.add((server, owner) -> BossChaseRecords.get(server).contains(owner));
    }

    /** Cooldown set; mob fights use their own instance (AI_DESIGN §4.2). */
    static final class Cooldowns {
        long combo, laser, slam, block, dodge;
    }

    final AdmiralMemory memory = new AdmiralMemory();
    final AdmiralMobFight mobFight = new AdmiralMobFight(this);
    final AdmiralChase chase = new AdmiralChase(this);
    final EntityChunkLoader.Holder tickets = new EntityChunkLoader.Holder();
    final AdmiralMobility mobility = new AdmiralMobility(this);
    final AdmiralElytra elytra = new AdmiralElytra(this);
    final AdmiralFlight flight = new AdmiralFlight(this);
    private @Nullable ServerBossEvent bossBar;
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    AdmiralState state = AdmiralState.SPAWN_INTRO;
    int stateTicks;
    int phase = 1;
    @Nullable BlockPos anchor;
    boolean temporaryFlight;
    Cooldowns mainCd = new Cooldowns();
    Cooldowns mobCd = new Cooldowns();
    int staggerMask;
    long aggroTick, phase2Start;
    boolean tauntDone;

    // attack runner
    @Nullable AttackDef attack;
    int attackTick;
    @Nullable LivingEntity attackFoe;
    @Nullable Vec3 lockedAim, slamImpact, slamStart;
    boolean finisherHitInProgress;
    int whiffsAtEnd;
    long gapUntil;
    @Nullable AttackDef lastCombo, lastSingle;
    int sameSingleRow;
    final Map<UUID, Long> lastHitOn = new HashMap<>();
    final Map<UUID, Integer> comboHitsOn = new HashMap<>();
    final Map<UUID, Long> graceUntil = new HashMap<>();
    final Map<UUID, Boolean> beamHitThisAttack = new HashMap<>();
    float comboStepTaken;
    long slamWaitSince = -1;

    // movement
    int repathTicks, unreachableTicks, stuckTicks, noclipTicks, blockTicks, dodgeTicks;
    int dodgeSide;
    @Nullable Vec3 lastPos;
    float lastYaw;

    // orbit (AI_DESIGN §6.1)
    int orbitId = -1;
    final int[] lastOrbits = {-1, -1};
    double theta, psi, orbitLaps, raise;
    int passTicks, passLen, hoverLen;
    @Nullable Vec3 orbitCenter;
    double ascentY0, ascentRise;

    // death
    @Nullable DamageSource pendingLootSource;
    double deathY0, deathH0;
    long lastRecordWrite;

    // update2
    boolean p3Flight = true;          // phase-3 mode: true = FLIGHT, false = MELEE
    int p3ModeTicks, p3ModeLen, p3NearTicks, p3FarTicks;
    long p3Start;
    @Nullable AttackDef pendingAttack;
    @Nullable LivingEntity alignFoe;
    @Nullable Cooldowns alignSnapshot;
    long alignSnapshotElytraCombo;
    double meleeBest = Double.MAX_VALUE;
    long meleeBestAt;
    final java.util.ArrayDeque<Vec3> foeTrack = new java.util.ArrayDeque<>();
    int foeTrackId = -1;
    float sweepPreYaw;
    boolean distantProxy;

    // update3
    double attackAcc;                 // fractional attack ticks (config attack speed)
    boolean p2Landed, p2ComboDone;    // phase-2 landing for one combo
    long p2LandedAt;
    int foeGroundTicks;
    long endermanTruceUntil = Long.MIN_VALUE;
    final FlightRamp ramp = new FlightRamp();
    double flightGoalBpt = -1;
    int flightGoalTick = -1;
    int travelTick = -1;
    int clientClimbSeen = -1; // client: last tick seen in CLIMB_OUT (animation blend)
    // update9 Step 3: turret placement (once per minute, 5 seconds = 100 ticks to place)
    private long nextTurretPlaceTick;
    private @Nullable BlockPos turretPlacePos;
    private int turretPlaceTicks;
    // update9 Step 5: Phase 4 mounted on Enderborg Dragon (300 HP, 25s cooldown, 3s charge + 3s laser cone)
    public static final double PHASE4_HEALTH = 300.0;
    public static final int PHASE4_LASER_COOLDOWN_TICKS = 500; // 25 seconds
    public static final int PHASE4_LASER_CHARGE_TICKS = 60;    // 3 seconds
    public static final int PHASE4_LASER_FIRE_TICKS = 60;      // 3 seconds
    private int phase4LaserCooldown = 100;
    private int phase4ChargeTicks;
    private int phase4FireTicks;
    // update11 Step 3: if Enderborg Dragon dies first, Admiral falls to ground & fights melee-only with combo attacks
    private boolean dragonDiedMeleeOnly = false;
    private float dragonControlAngle = 0f;
    public boolean isDragonDiedMeleeOnly() { return dragonDiedMeleeOnly; }
    private Vec3 phase4AimDir = new Vec3(0, 0, 1);
    double travelThisTick;
    public ZuckerborgGrandAdmiral(EntityType<? extends ZuckerborgGrandAdmiral> type, Level level) {
        super(type, level);
        this.xpReward = 50; // design gives no amount; Wither-like 50 XP (decision 2026-12-11)
        setPersistenceRequired();
        // AI_DESIGN §5 path malus (compiled from ai_tuning phase1.path_malus)
        setPathfindingMalus(PathType.WATER, 8f);
        setPathfindingMalus(PathType.LAVA, 8f);
        setPathfindingMalus(PathType.FIRE, 0f);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0f);
        setPathfindingMalus(PathType.POWDER_SNOW, 8f);
        setPathfindingMalus(PathType.DAMAGING, 8f);
        setPathfindingMalus(PathType.FENCE, -1f);
        setPathfindingMalus(PathType.UNPASSABLE_RAIL, 0f);
        setPathfindingMalus(PathType.DOOR_WOOD_CLOSED, -1f);
        setPathfindingMalus(PathType.LEAVES, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 500.0)
            .add(Attributes.ATTACK_DAMAGE, 12.0)
            .add(Attributes.MOVEMENT_SPEED, 0.30)
            .add(Attributes.FLYING_SPEED, 0.6)
            .add(Attributes.FOLLOW_RANGE, 160.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.ARMOR, 10.0)
            .add(Attributes.ARMOR_TOUGHNESS, 4.0)
            .add(Attributes.STEP_HEIGHT, 1.5);
    }

    // ------------------------------------------------------------------ synced data / GeckoLib

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_PHASE, (byte) 1);
        b.define(DATA_STATE, (byte) AdmiralState.SPAWN_INTRO.ordinal());
        b.define(DATA_ATTACK_ID, (byte) -1);
        b.define(DATA_ATTACK_START, 0);
        b.define(DATA_ORBIT_ID, (byte) -1);
        b.define(DATA_TURN, (byte) 0);
        b.define(DATA_TARGET_ID, -1);
        b.define(DATA_DEATH_TICK, 0);
        b.define(DATA_SLAM_POINT, Optional.empty());
        b.define(DATA_FLYING, false);
        b.define(DATA_STRAFE, (byte) 0);
        b.define(DATA_ATTACK_SPEED, 1f);
    }

    public AdmiralState syncedState() { return AdmiralState.byId(entityData.get(DATA_STATE)); }
    public int syncedPhase() { return entityData.get(DATA_PHASE); }
    public boolean syncedFlying() { return entityData.get(DATA_FLYING); }
    public int syncedTurn() { return entityData.get(DATA_TURN); }
    public int syncedDeathTick() { return entityData.get(DATA_DEATH_TICK); }
    public Optional<BlockPos> syncedSlamPoint() { return entityData.get(DATA_SLAM_POINT); }
    public int syncedStrafe() { return entityData.get(DATA_STRAFE); }
    public float syncedAttackSpeed() { return entityData.get(DATA_ATTACK_SPEED); }
    void setTargetId(int id) { entityData.set(DATA_TARGET_ID, id); }
    public int syncedAttackId() { return entityData.get(DATA_ATTACK_ID); }
    public int syncedAttackStart() { return entityData.get(DATA_ATTACK_START); }

    // ------------------------------------------------------------------ distant rendering (Phase A item 1)

    @Override
    public int[] distantState() {
        return new int[] {phase, state.ordinal(), entityData.get(DATA_ATTACK_ID), flyingMode() ? 1 : 0, entityData.get(DATA_TURN),
            entityData.get(DATA_DEATH_TICK), entityData.get(DATA_STRAFE), deathTime};
    }

    @Override
    public void applyDistantState(int[] s) {
        if (s.length < 7) return;
        entityData.set(DATA_PHASE, (byte) s[0]);
        entityData.set(DATA_STATE, (byte) s[1]);
        entityData.set(DATA_ATTACK_ID, (byte) s[2]);
        entityData.set(DATA_FLYING, s[3] != 0);
        entityData.set(DATA_TURN, (byte) s[4]);
        entityData.set(DATA_DEATH_TICK, s[5]);
        entityData.set(DATA_STRAFE, (byte) s[6]);
    }

    @Override public void setDistantProxy(boolean proxy) { distantProxy = proxy; }
    @Override public boolean isDistantProxy() { return distantProxy; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        String p = AdmiralAnim.P;
        AnimationController<ZuckerborgGrandAdmiral> main = new AnimationController<ZuckerborgGrandAdmiral>("main", 2, test -> {
            int st = test.getDataOrDefault(AdmiralAnim.STATE, AdmiralState.DORMANT.ordinal());
            boolean flying = Boolean.TRUE.equals(test.getDataOrDefault(AdmiralAnim.FLYING, false));
            float speed = test.getDataOrDefault(AdmiralAnim.SPEED, 0f);
            float heightAboveGround = test.getDataOrDefault(AdmiralAnim.HEIGHT_ABOVE_GROUND, 0f);
            int turn = test.getDataOrDefault(AdmiralAnim.TURN, 0);
            int strafe = test.getDataOrDefault(AdmiralAnim.STRAFE, 0);
            float atkSpeed = test.getDataOrDefault(AdmiralAnim.ATTACK_SPEED, 1f);
            test.setControllerSpeed(st == AdmiralState.ATTACK.ordinal() ? Mth.clamp(atkSpeed, 0.5f, 2f) : 1f);
            // update3: climb_out ends up to ~26 deg off guard_idle -> blend 6 ticks into guard_idle after it
            ZuckerborgGrandAdmiral self = test.animatable();
            if (st == AdmiralState.CLIMB_OUT.ordinal()) self.clientClimbSeen = self.tickCount;
            boolean afterClimb = self.clientClimbSeen >= 0 && self.tickCount - self.clientClimbSeen <= 40;
            test.controller().setTransitionTicks(afterClimb ? 6 : 2);
            if (afterClimb && st == AdmiralState.DORMANT.ordinal() && !flying && speed <= 0.02f) return test.setAndContinue(AdmiralAnim.GUARD_IDLE);
            return test.setAndContinue(loopFor(AdmiralState.byId(st), flying, speed, heightAboveGround, turn, strafe, test.isMoving()));
        });
        for (String one : new String[] {"jab_left", "cross_right", "uppercut", "roundhouse_kick", "front_kick", "laser_attack",
            "hurt_heavy", "combo_recover", "dodge_left", "dodge_right", "taunt", "fly_start", "fly_stop"}) {
            main.triggerableAnim(one, RawAnimation.begin().thenPlay(p + one));
        }
        main.triggerableAnim("combo_a", RawAnimation.begin().thenPlay(p + "melee_combo_chain_tell").thenPlay(p + "melee_combo_chain"))
            .triggerableAnim("combo_b", RawAnimation.begin().thenPlay(p + "combo_kick_chain_tell").thenPlay(p + "combo_kick_chain"))
            .triggerableAnim("combo_c", RawAnimation.begin().thenPlay(p + "combo_rush_chain_tell").thenPlay(p + "combo_rush_chain"))
            .triggerableAnim("laser_single", RawAnimation.begin().thenPlay(p + "laser_charge_tell").thenPlay(p + "laser_single"))
            .triggerableAnim("laser_sweep", RawAnimation.begin().thenPlay(p + "laser_charge_tell").thenPlay(p + "laser_sweep"))
            .triggerableAnim("slam", RawAnimation.begin().thenPlay(p + "slam_tell").thenPlay(p + "ground_slam"))
            .triggerableAnim("spawn_intro", RawAnimation.begin().thenPlayAndHold(p + "spawn_intro"))
            .triggerableAnim("phase_change_1", RawAnimation.begin().thenPlayAndHold(p + "phase_change_1"))
            .triggerableAnim("death", RawAnimation.begin().thenPlayAndHold(p + "phase_change_2"))
            // update2 clips (ANIMATIONS_UPDATE2.md)
            .triggerableAnim("portal_summon", RawAnimation.begin().thenLoop(p + "portal_summon"))
            .triggerableAnim("phase3_transition", RawAnimation.begin().thenPlayAndHold(p + "phase3_transition"))
            .triggerableAnim("swoop", RawAnimation.begin().thenPlay(p + "fly_swoop_charge"))
            .triggerableAnim("charge", RawAnimation.begin().thenPlay(p + "fly_charge"))
            .triggerableAnim("stagger_fall_tumble", RawAnimation.begin().thenPlay(p + "stagger_fall_tumble"))
            .triggerableAnim("aerial_combo", RawAnimation.begin().thenPlay(p + "aerial_combo_string_tell").thenPlay(p + "aerial_combo_string"))
            .triggerableAnim("air_slam", RawAnimation.begin().thenPlay(p + "ground_slam"))
            .triggerableAnim("laser_single_p3", RawAnimation.begin().thenPlay(p + "laser_charge_tell").thenPlay(p + "laser_single_p3"))
            .triggerableAnim("aerial_dash_strike_p3", RawAnimation.begin().thenPlay(p + "aerial_dash_strike_tell").thenPlay(p + "aerial_dash_strike_p3"))
            .setSoundKeyframeHandler(e -> AdmiralAnim.soundHook.handle(e))
            .setParticleKeyframeHandler(e -> AdmiralAnim.particleHook.handle(e))
            .setCustomInstructionKeyframeHandler(e -> AdmiralAnim.instructionHook.handle(e));
        AnimationController<ZuckerborgGrandAdmiral> hurt = new AnimationController<ZuckerborgGrandAdmiral>("hurt", 1, t -> PlayState.STOP)
            .triggerableAnim("hurt", RawAnimation.begin().thenPlay(p + "hurt"))
            .triggerableAnim("fly_hurt", RawAnimation.begin().thenPlay(p + "fly_hurt"))
            .triggerableAnim("block_hit", RawAnimation.begin().thenPlay(p + "block_hit"))
            .setSoundKeyframeHandler(e -> AdmiralAnim.soundHook.handle(e))
            .setParticleKeyframeHandler(e -> AdmiralAnim.particleHook.handle(e));
        AnimationController<ZuckerborgGrandAdmiral> fx = new AnimationController<ZuckerborgGrandAdmiral>("fx", 0,
            t -> t.setAndContinue(t.getDataOrDefault(AdmiralAnim.PHASE, 1) >= 2 ? AdmiralAnim.FX_P2 : AdmiralAnim.FX_P1))
            .setParticleKeyframeHandler(e -> AdmiralAnim.particleHook.handle(e))
            .setSoundKeyframeHandler(e -> AdmiralAnim.soundHook.handle(e));
        // teleport_blink keys only the root bone's scale: separate overlay controller over whatever main plays
        AnimationController<ZuckerborgGrandAdmiral> overlay = new AnimationController<ZuckerborgGrandAdmiral>("overlay", 0, t -> PlayState.STOP)
            .triggerableAnim("teleport_blink", AdmiralAnim.TELEPORT_BLINK)
            .setParticleKeyframeHandler(e -> AdmiralAnim.particleHook.handle(e))
            .setSoundKeyframeHandler(e -> AdmiralAnim.soundHook.handle(e))
            .setCustomInstructionKeyframeHandler(e -> AdmiralAnim.instructionHook.handle(e));
        hurt.setCustomInstructionKeyframeHandler(e -> AdmiralAnim.instructionHook.handle(e));
        fx.setCustomInstructionKeyframeHandler(e -> AdmiralAnim.instructionHook.handle(e));
        controllers.add(main, hurt, fx, overlay);
    }

    /** update9 Step 3: computes vertical distance in blocks above the nearest solid ground below feet. */
    public float computeHeightAboveGround() {
        if (this.onGround()) return 0f;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos(this.getBlockX(), Mth.floor(this.getY() - 0.05), this.getBlockZ());
        int minY = Math.max(level().getMinY(), mp.getY() - 16);
        while (mp.getY() >= minY) {
            BlockState bs = level().getBlockState(mp);
            if (!bs.isAir() && !bs.getCollisionShape(level(), mp).isEmpty()) {
                return (float) Math.max(0.0, this.getY() - (mp.getY() + 1.0));
            }
            mp.move(0, -1, 0);
        }
        return 16f;
    }

    static RawAnimation loopFor(AdmiralState st, boolean flying, float speed, float heightAboveGround, int turn, int strafe, boolean moving) {
        if (st == AdmiralState.CLIMB_OUT) return AdmiralAnim.climbOut();
        if (st == AdmiralState.PORTAL_BUILD || st == AdmiralState.PORTAL_PREP || st == AdmiralState.PLACE_TURRET) return AdmiralAnim.GUARD_IDLE;
        if (st == AdmiralState.PHASE4_MOUNTED) return AdmiralAnim.PHASE4_RIDE;
        // update9 Step 3: >2 blocks above ground -> flying (>2 b/s = 0.1 b/t) or floating (<=2 b/s)
        if (heightAboveGround > 2.0f || (flying && heightAboveGround > 0.35f) || st == AdmiralState.ELYTRA_CHASE || st == AdmiralState.UNSTICK_HOP) {
            if (strafe != 0) return strafe < 0 ? AdmiralAnim.STRAFE_LEFT : AdmiralAnim.STRAFE_RIGHT;
            if (st == AdmiralState.ORBIT || st == AdmiralState.CHASE_TRAIL || st == AdmiralState.DRAGON_FLIGHT) {
                if (turn != 0) return turn < 0 ? AdmiralAnim.FLY_ORBIT : AdmiralAnim.FLY_ORBIT_RIGHT;
            }
            return speed > 0.1f ? AdmiralAnim.FLY_FAST : AdmiralAnim.HOVER_IDLE;
        }
        if (st == AdmiralState.BLOCK) return AdmiralAnim.BLOCK;
        // update9 Step 3: walking animation when feet are on the ground
        if (moving || speed > 0.015f) return speed > 0.17f ? AdmiralAnim.RUN : AdmiralAnim.WALK;
        return st == AdmiralState.DORMANT || st == AdmiralState.SPAWN_INTRO ? AdmiralAnim.IDLE : AdmiralAnim.GUARD_IDLE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }

    // ------------------------------------------------------------------ vanilla overrides (anti-cheese, persistence)

    @Override public boolean removeWhenFarAway(double distSqr) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public boolean canUsePortal(boolean ignorePassenger) { return false; }
    @Override protected boolean canRide(Entity vehicle) { return vehicle instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg; }
    /** Item 12 + update9 Step 5: never rides boats or minecarts, only Enderborg Dragon in Phase 4. */
    @Override public boolean startRiding(Entity vehicle, boolean force, boolean sendEventAndTriggers) {
        if (vehicle instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg) {
            return super.startRiding(vehicle, force, sendEventAndTriggers);
        }
        return false;
    }
    /** Item 12: cannot drown. */
    @Override public boolean canBreatheUnderwater() { return true; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public void makeStuckInBlock(BlockState blockState, Vec3 speedMultiplier) {}
    @Override public void checkDespawn() {}
    @Override public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) { return false; }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        Holder<MobEffect> e = effect.getEffect();
        if (e.is(MobEffects.SLOWNESS) || e.is(MobEffects.WEAKNESS) || e.is(MobEffects.LEVITATION) || e.is(MobEffects.POISON) || e.is(MobEffects.WITHER)) return false;
        return super.canBeAffected(effect);
    }

    /** Finishers and the slam disable shields for 5 s (Player#blockUsingItem asks the attacker). */
    @Override
    public float getSecondsToDisableBlocking() {
        return finisherHitInProgress ? AdmiralTuning.i("damage.shield_disable_ticks_finishers_and_slam", 100) / 20f : 0f;
    }

    // ------------------------------------------------------------------ helpers

    /** Phase flight: phase 2 always, phase 3 in FLIGHT mode. */
    boolean baseFlight() { return !dragonDiedMeleeOnly && ((phase == 2 && !p2Landed) || (phase >= 3 && p3Flight)); }

    boolean flyingMode() { return baseFlight() || temporaryFlight; }

    float yawErrorTo(Vec3 p) {
        double dx = p.x - getX(), dz = p.z - getZ();
        if (dx * dx + dz * dz < 1e-4) return 0;
        return Math.abs(Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f - getYRot()));
    }

    void haltForPortal() {
        getNavigation().stop();
        if (flyingMode()) hoverStill();
        else setDeltaMovement(0, getDeltaMovement().y, 0);
    }

    /** Turn rate before an attack (update2 item 11 face_before_attack). */
    float alignTurnRate() {
        String k = "item11_attack_timing.face_before_attack.turn_deg_per_tick.";
        if (state == AdmiralState.ELYTRA_CHASE || elytra.glider != null) return (float) AdmiralTuning.d(k + "elytra", 20);
        if (phase >= 3) return (float) (p3Flight ? AdmiralTuning.d(k + "p3_flight", 15) : AdmiralTuning.d(k + "p3_melee", 24));
        if (phase == 2) return (float) AdmiralTuning.d(k + "p2_flight", 12);
        return (float) AdmiralTuning.d(k + "p1_ground", 20);
    }

    static Cooldowns copy(Cooldowns c) {
        Cooldowns o = new Cooldowns();
        o.combo = c.combo; o.laser = c.laser; o.slam = c.slam; o.block = c.block; o.dodge = c.dodge;
        return o;
    }

    /**
     * Facing gate (update2 item 11): start now if within the attack's align tolerance, else ALIGN (turn at the mode's rate) for
     * at most 20 t; on timeout the pick is cancelled and no cooldown is consumed.
     */
    void requestAttack(AttackDef def, LivingEntity f) {
        // the bolt fly-by is a strafing pass (torso locked on the target while circling), so it skips the facing gate
        if (def == AttackDef.LASER_FLYBY || yawErrorTo(f.position()) <= def.alignToleranceDeg()) { startAttack(def, f); return; }
        pendingAttack = def;
        alignFoe = f;
        alignSnapshot = copy(cd());
        alignSnapshotElytraCombo = elytra.comboReadyAt;
        setState(AdmiralState.ALIGN);
    }

    void tickAlign() {
        AttackDef def = pendingAttack;
        LivingEntity f = alignFoe;
        if (def == null || f == null || !f.isAlive() || f.level() != level()) { pendingAttack = null; resume(); return; }
        if (elytra.glider != null) { ServerPlayer g = elytra.target(); if (g != null) elytra.steer(g); }
        else if (flyingMode()) hoverStill();
        else getNavigation().stop();
        faceTowards(f.position(), alignTurnRate());
        if (yawErrorTo(f.position()) <= def.alignToleranceDeg()) {
            pendingAttack = null;
            startAttack(def, f);
            return;
        }
        if (stateTicks >= AdmiralTuning.i("item11_attack_timing.face_before_attack.align_max_ticks", 20)) {
            if (alignSnapshot != null) { if (mobFight.active) mobCd = alignSnapshot; else mainCd = alignSnapshot; }
            elytra.comboReadyAt = alignSnapshotElytraCombo;
            pendingAttack = null;
            resume();
        }
    }

    Cooldowns cd() { return mobFight.active ? mobCd : mainCd; }

    long now() { return level().getGameTime(); }

    ServerLevel serverLevel() { return (ServerLevel) level(); }

    void setState(AdmiralState s) {
        if (state != s) {
            state = s;
            stateTicks = 0;
            if (!level().isClientSide()) writeChaseRecord();
        }
    }

    @Nullable ServerPlayer targetPlayer() {
        if (memory.currentTarget == null || level().getServer() == null) return null;
        return level().getServer().getPlayerList().getPlayer(memory.currentTarget);
    }

    /** The current foe: a mob while mob-fighting, else the primary player if it can be fought directly. */
    @Nullable LivingEntity foe() {
        if (mobFight.active) return mobFight.target();
        ServerPlayer p = targetPlayer();
        return AdmiralMemory.validAttacker(p) && p.level() == level() ? p : null;
    }

    void setTemporaryFlight(boolean on) {
        if (baseFlight()) { temporaryFlight = false; return; }
        if (temporaryFlight == on) return;
        temporaryFlight = on;
        setNoGravity(on);
        if (on) { getNavigation().stop(); triggerAnim("main", "fly_start"); }
        else triggerAnim("main", "fly_stop");
    }

    void faceTowards(Vec3 p, float maxTurn) {
        double dx = p.x - getX(), dz = p.z - getZ();
        if (dx * dx + dz * dz < 1e-4) return;
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        float yaw = Mth.approachDegrees(getYRot(), want, maxTurn);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    double groundY(double x, double z) {
        return level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
    }

    boolean grounded(LivingEntity e) {
        return e.onGround() || e.getY() - groundY(e.getX(), e.getZ()) <= AdmiralTuning.d("phase2.slam.grounded_tolerance", 3);
    }

    boolean hasLos(LivingEntity e) { return hasLineOfSight(e); }

    /** Walk with the ground navigator (phase 1 only). */
    void walkTo(Vec3 p, double speedMult) {
        if (temporaryFlight) setTemporaryFlight(false);
        if (--repathTicks <= 0 || getNavigation().isDone()) {
            if (!getNavigation().moveTo(p.x, p.y, p.z, speedMult)) mobility.pathFails++; else mobility.pathFails = 0;
            repathTicks = AdmiralTuning.i("item6_melee_close.repath_ticks", 5);
        }
    }

    /**
     * Straight obstacle-avoiding flight steering (AI_DESIGN §4.5/§6.2): accelerates toward aim, climbs over obstacles,
     * and phases through terrain (noPhysics) for at most 60 ticks after being stuck for 100. Never breaks blocks.
     */
    boolean flyTo(Vec3 aim, double blocksPerSecond, double arrive) {
        if (state != AdmiralState.ELYTRA_CHASE) blocksPerSecond *= ZuckerwarsConfig.cruiseScale();
        blocksPerSecond = Math.min(blocksPerSecond, ZuckerwarsConfig.maxFlyBps());
        flightGoalBpt = blocksPerSecond / 20.0;
        flightGoalTick = tickCount;
        if (!baseFlight() && !temporaryFlight) setTemporaryFlight(true);
        setNoGravity(true);
        getNavigation().stop();
        Vec3 to = aim.subtract(position());
        double dist = to.length();
        if (dist <= arrive) {
            setDeltaMovement(getDeltaMovement().scale(0.6));
            return true;
        }
        double sp = Math.min(blocksPerSecond / 20.0, dist);
        Vec3 desired = to.normalize().scale(sp);
        Vec3 cur = getDeltaMovement();
        double accel = Math.max(0.06, sp * 0.2);
        Vec3 dv = desired.subtract(cur);
        if (dv.length() > accel) dv = dv.normalize().scale(accel);
        Vec3 v = cur.add(dv);
        if (noclipTicks > 0) {
            if (--noclipTicks == 0) noPhysics = false;
        } else {
            double probe = Math.min(AdmiralTuning.d("chase.flight.obstacle_probe", 8), Math.max(2, v.length() * 6));
            Vec3 dir = v.lengthSqr() > 1e-6 ? v.normalize() : desired.normalize();
            if (!level().noCollision(this, getBoundingBox().move(dir.scale(probe)).deflate(0.05))) {
                v = new Vec3(v.x * 0.5, Math.max(v.y, 0) + Math.max(0.15, sp * 0.6), v.z * 0.5);
                mobility.flightBlocked++;
            } else mobility.flightBlocked = 0;
            if (lastPos != null && position().distanceTo(lastPos) < Math.max(0.02, sp * 0.1)) {
                if (++stuckTicks > AdmiralTuning.i("chase.flight.stuck_ticks", 100)) {
                    noclipTicks = AdmiralTuning.i("chase.flight.noclip_ticks", 60);
                    noPhysics = true;
                    stuckTicks = 0;
                }
            } else stuckTicks = 0;
        }
        lastPos = position();
        setDeltaMovement(v);
        if (v.horizontalDistanceSqr() > 1e-4) faceTowards(position().add(v), AdmiralTuning.i("phase2.max_turn_deg_per_tick", 12) * 2f);
        return false;
    }

    void hoverStill() {
        setNoGravity(true);
        getNavigation().stop();
        setDeltaMovement(getDeltaMovement().scale(0.5).add(0, Math.sin(tickCount * 0.1) * 0.01, 0));
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel sl && !isRemoved()) {
            LIVE.put(getUUID(), this);
            tickets.update(sl, getUUID(), chunkPosition());
            if (bossBar == null) {
                bossBar = new ServerBossEvent(getUUID(), Component.translatable("entity.zuckerwars.zuckerborg_grand_admiral"), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
            }
            updateBossBar(sl);
            BossMusicController.tick(this, memory.fightActive && state != AdmiralState.WAIT_OFFLINE);
            if (now() - lastRecordWrite >= AdmiralTuning.i("chase.logout.record_write_ticks", 100)) writeChaseRecord();
            entityData.set(DATA_FLYING, flyingMode());
            entityData.set(DATA_PHASE, (byte) phase);
            entityData.set(DATA_STATE, (byte) state.ordinal());
            float yawDelta = Mth.wrapDegrees(getYRot() - lastYaw);
            lastYaw = getYRot();
            entityData.set(DATA_TURN, (byte) (yawDelta > 0.75f ? 1 : yawDelta < -0.75f ? -1 : 0));
            entityData.set(DATA_STRAFE, (byte) strafeSide());
            entityData.set(DATA_ATTACK_SPEED, (float) ZuckerwarsConfig.attackSpeed());
            if (tickCount % 20 == 1) syncConfiguredHealth();
            trackFoe();
        }
    }

    /** Strafe clip side: while circling a target (orbit / bolt fly-by) pick by which side the target is on. */
    int strafeSide() {
        if (!flyingMode() || !(state == AdmiralState.ORBIT || (state == AdmiralState.ATTACK && attack == AttackDef.LASER_FLYBY))) return 0;
        LivingEntity f = attackFoe != null ? attackFoe : foe();
        if (f == null) return 0;
        float rel = Mth.wrapDegrees((float) (Mth.atan2(f.getZ() - getZ(), f.getX() - getX()) * Mth.RAD_TO_DEG - 90) - getYRot());
        if (Math.abs(rel) < 45) return 0;
        return rel < 0 ? -1 : 1; // MC yaw: negative relative angle = target on his left
    }

    /** 5-tick position history of the current foe (bolt lead, update2 item 11). */
    void trackFoe() {
        LivingEntity f = attackFoe != null ? attackFoe : (state == AdmiralState.DEATH ? null : foe());
        if (f == null) { foeTrack.clear(); foeTrackId = -1; return; }
        if (f.getId() != foeTrackId) { foeTrack.clear(); foeTrackId = f.getId(); }
        foeTrack.addLast(f.position());
        while (foeTrack.size() > 6) foeTrack.pollFirst();
    }

    Vec3 foeVelocity() {
        if (foeTrack.size() < 2) return Vec3.ZERO;
        return foeTrack.peekLast().subtract(foeTrack.peekFirst()).scale(1.0 / (foeTrack.size() - 1));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        stateTicks++;
        memory.decay();
        if (anchor == null) anchor = blockPosition();
        if (dodgeTicks > 0) tickDodge();
        if (level.getDifficulty() == Difficulty.PEACEFUL && !state.invulnerable()) {
            if (attack != null) cancelAttack();
            if (state != AdmiralState.DORMANT) setState(AdmiralState.DORMANT);
            if (flyingMode()) hoverStill();
            return;
        }
        if (phase == 4 && !dragonDiedMeleeOnly && state != AdmiralState.DEATH) {
            if (state != AdmiralState.PHASE4_MOUNTED) setState(AdmiralState.PHASE4_MOUNTED);
            tickPhase4Mounted(level);
            return;
        }
        if (phase == 3 && state != AdmiralState.DEATH && state != AdmiralState.PHASE3_TRANSITION) tickRegen(level);
        if (phase == 3 && (memory.fightActive || mobFight.active)) tickP3Mode();
        tickP2LandWatch();
        if (memory.fightActive && !mobFight.active && now() % 5 == 0 && elytra.glider == null && elytraEligible() && elytra.tryStart()) { governFlight(); return; }
        // update9 Step 3: once per minute, place a Zuckerborg Turret on the ground (takes 5 seconds)
        if (phase < 4 && (memory.fightActive || mobFight.active) && state != AdmiralState.PLACE_TURRET
                && state != AdmiralState.ATTACK && !state.invulnerable() && !state.portal()
                && now() >= nextTurretPlaceTick && foe() != null) {
            if (tryStartTurretPlacement(level)) { governFlight(); return; }
        }
        switch (state) {
            case PLACE_TURRET -> tickPlaceTurret(level);
            case PHASE4_MOUNTED -> tickPhase4Mounted(level);
            case CLIMB_OUT -> tickClimbOut();
            case P2_LANDING -> tickP2Landing();
            case SPAWN_INTRO -> tickIntro();
            case ALIGN -> tickAlign();
            case UNSTICK_HOP -> mobility.tickHop(foe());
            case TELEPORT -> mobility.tickTeleport(foe());
            case DRAGON_FLIGHT -> flight.tickDragon(foe());
            case ELYTRA_CHASE -> elytra.tick();
            case STAGGER_FALL -> elytra.tickStaggerFall();
            case PORTAL_PREP, PORTAL_BUILD, PORTAL_WALK, PORTAL_ARRIVE -> chase.tick(level);
            case PHASE3_TRANSITION -> tickPhase3Transition(level);
            case DORMANT -> tickDormant();
            case MOB_FIGHT -> { if (!mobFight.active) setState(AdmiralState.DORMANT); else resume(); }
            case RETURN_HOME -> tickReturnHome();
            case ACQUIRE -> tickAcquire();
            case CHASE, IN_RANGE, UNREACHABLE -> tickGroundCombat();
            case HOVER, ORBIT, SLAM_POSITION -> tickAirCombat();
            case ATTACK -> tickAttackScaled(level);
            case BLOCK -> { LivingEntity f = foe(); if (f != null) faceTowards(f.position(), 20f); if (--blockTicks <= 0) resume(); }
            case STAGGER -> { if (stateTicks >= 18) resume(); }
            case COMBO_RECOVER -> { if (stateTicks >= 28) resume(); }
            case CHASE_TRAIL, WAIT_OFFLINE -> chase.tick(level);
            case PHASE_CHANGE -> tickPhaseChange();
            case DEATH -> {}
        }
        if (mobFight.active || state == AdmiralState.DORMANT || state == AdmiralState.WAIT_OFFLINE) mobFight.tick(level);
        if (memory.fightActive && !mobFight.active && now() % 20 == 0 && !state.invulnerable() && attack == null) reselectTarget(false);
        governFlight();
    }

    // ------------------------------------------------------------------ update3

    /** Config attack speed: the attack runner advances attackSpeed attack-ticks per server tick (0.5..2.0). */
    void tickAttackScaled(ServerLevel level) {
        attackAcc += ZuckerwarsConfig.attackSpeed();
        int steps = 0;
        while (attackAcc >= 1.0 && steps < 3) {
            attackAcc -= 1.0;
            steps++;
            tickAttack(level);
            if (attack == null || state != AdmiralState.ATTACK) { attackAcc = 0; return; }
        }
    }

    /** Config HP per phase (with preset): rescales max and current health proportionally when the target changes (hot apply). */
    void syncConfiguredHealth() {
        if (state == AdmiralState.PHASE_CHANGE || state == AdmiralState.PHASE3_TRANSITION || state == AdmiralState.DEATH || isDeadOrDying()) return;
        AttributeInstance mh = getAttribute(Attributes.MAX_HEALTH);
        if (mh == null) return;
        double want = phase == 4 ? PHASE4_HEALTH : ZuckerwarsConfig.hp(phase);
        double cur = getMaxHealth();
        if (Math.abs(cur - want) < 0.01) return;
        double frac = cur > 0 ? Mth.clamp(getHealth() / cur, 0, 1) : 1;
        mh.addOrReplacePermanentModifier(new AttributeModifier(PHASE2_HEALTH, want - mh.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
        setHealth((float) Math.max(1.0, want * frac));
    }

    static int landTimeout() { return AdmiralTuning.i("update3_p2_landing.timeout_ticks", 300); }

    static boolean landingTimedOut(long landedAt, long now, int timeout) { return now - landedAt >= timeout; }

    /** update10 Step 4: Combat stance derived from the targeted player's main-hand item and grounded state. */
    public enum WeaponFightStyle { DEFAULT, GROUNDED_SWORD, BOW }

    public WeaponFightStyle weaponFightStyle(@Nullable LivingEntity f) {
        if (!ZuckerwarsConfig.admiralWeaponAdaptiveAi() || !(f instanceof net.minecraft.world.entity.player.Player p)) {
            return WeaponFightStyle.DEFAULT;
        }
        ItemStack main = p.getMainHandItem();
        if (main.is(ItemTags.SWORDS)) {
            boolean onGround = p.onGround() && !p.isFallFlying() && !p.getAbilities().flying;
            return onGround ? WeaponFightStyle.GROUNDED_SWORD : WeaponFightStyle.DEFAULT;
        }
        if (main.getItem() instanceof BowItem || main.getItem() instanceof CrossbowItem) {
            return WeaponFightStyle.BOW;
        }
        return WeaponFightStyle.DEFAULT;
    }

    public int effectiveComboCooldownTicks(@Nullable LivingEntity f) {
        int base = AdmiralTuning.i("item5_melee_combo.combo_cooldown_ticks", 240);
        if (weaponFightStyle(f) == WeaponFightStyle.GROUNDED_SWORD) {
            return Math.max(30, (int) Math.round(base * ZuckerwarsConfig.admiralSwordAggressionMult()));
        }
        return base;
    }

    /** Phase 2: target grounded while he flies -> land near them for melee combat, then take off (timeout guarded). */
    void tickP2LandWatch() {
        LivingEntity f = foe();
        WeaponFightStyle style = weaponFightStyle(f);
        if (p2Landed) {
            int timeout = style == WeaponFightStyle.GROUNDED_SWORD ? landTimeout() * 2 : landTimeout();
            boolean done = style != WeaponFightStyle.GROUNDED_SWORD && p2ComboDone && attack == null
                && state != AdmiralState.COMBO_RECOVER && state != AdmiralState.ALIGN;
            if (phase != 2 || !memory.fightActive || mobFight.active || done || landingTimedOut(p2LandedAt, now(), timeout)) takeOffAfterLanding();
            return;
        }
        if (phase != 2 || !memory.fightActive || mobFight.active || state == AdmiralState.P2_LANDING) { if (state != AdmiralState.P2_LANDING) foeGroundTicks = 0; return; }
        boolean grounded = f instanceof ServerPlayer sp && sp.onGround() && !sp.isFallFlying() && !sp.getAbilities().flying;
        foeGroundTicks = grounded ? foeGroundTicks + 1 : 0;
        int reqTicks = AdmiralTuning.i("update3_p2_landing.grounded_ticks", 400);
        if (style == WeaponFightStyle.GROUNDED_SWORD) reqTicks = Math.min(reqTicks, 100);
        else if (style == WeaponFightStyle.BOW) reqTicks = Math.min(reqTicks, 200);
        if (foeGroundTicks >= reqTicks && attack == null && pendingAttack == null
            && (state == AdmiralState.HOVER || state == AdmiralState.ORBIT)) {
            foeGroundTicks = 0;
            setState(AdmiralState.P2_LANDING);
        }
    }

    void tickP2Landing() {
        LivingEntity f = foe();
        if (f == null || phase != 2) { resume(); return; }
        Vec3 away = position().subtract(f.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
        Vec3 spot = f.position().add(away.normalize().scale(AdmiralTuning.d("update3_p2_landing.land_distance_blocks", 3.5)));
        double gy = groundY(spot.x, spot.z);
        boolean arrived = flyTo(new Vec3(spot.x, gy, spot.z), AdmiralTuning.d("phase2.transit_speed", 14), 1.5);
        faceTowards(f.position(), 15f);
        if (arrived || (getY() - gy < 1.5 && position().multiply(1, 0, 1).distanceTo(spot.multiply(1, 0, 1)) < 2.5) || stateTicks >= 100) {
            p2Landed = true;
            p2ComboDone = false;
            p2LandedAt = now();
            setNoGravity(false);
            noPhysics = false;
            triggerAnim("main", "fly_stop");
            cd().combo = now();
            gapUntil = 0;
            meleeBest = Double.MAX_VALUE;
            setState(AdmiralState.CHASE);
        } else if (stateTicks >= 160) resume();
    }

    void takeOffAfterLanding() {
        if (attack != null) cancelAttack();
        p2Landed = false;
        p2ComboDone = false;
        foeGroundTicks = 0;
        getNavigation().stop();
        if (phase == 2) {
            setNoGravity(true);
            triggerAnim("main", "fly_start");
            setDeltaMovement(getDeltaMovement().add(0, 0.4, 0));
        }
        if (state != AdmiralState.DEATH && state != AdmiralState.PHASE_CHANGE && !state.invulnerable()) { setState(AdmiralState.HOVER); resume(); }
    }

    /** Hard cap on flight speed (config max, default 40 b/s) and a 1 s acceleration ramp; swoop/charge keep their clip-timed profile. */
    void governFlight() {
        Vec3 v = getDeltaMovement();
        boolean airborne = isNoGravity() || flyingMode();
        double cap = ZuckerwarsConfig.maxFlyBps() / 20.0;
        if (!airborne) { ramp.reset(v.length()); return; }
        boolean clipTimed = state == AdmiralState.ATTACK && attack != null && (attack.kind == AttackDef.Kind.SWOOP || attack.kind == AttackDef.Kind.CHARGE);
        double want = v.length();
        double out;
        if (clipTimed) { out = Math.min(want, cap); ramp.reset(out); }
        else out = ramp.apply(want, cap, flightGoalTick == tickCount ? flightGoalBpt : -1);
        if (want > 1e-6 && out < want - 1e-9) setDeltaMovement(v.scale(out / want));
    }

    /** End arrival: climbing out of the Zuckerborg Cube; endermen truce for the first 5 minutes. */
    public void startClimbOut() { startClimbOut(true); }

    /** truce = false for the spawn-egg cutscene (the truce is an End-arrival rule only). */
    public void startClimbOut(boolean truce) {
        state = AdmiralState.CLIMB_OUT;
        stateTicks = 0;
        if (truce) endermanTruceUntil = level().getGameTime() + AdmiralTuning.i("update3_end_arrival.enderman_truce_ticks", 6000);
        entityData.set(DATA_STATE, (byte) state.ordinal());
    }

    void tickClimbOut() {
        getNavigation().stop();
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        if (stateTicks == 1) anchor = blockPosition();
        if (stateTicks >= AdmiralTuning.i("update3_end_arrival.climb_out_ticks", 56)) {
            mainCd = initialCooldowns();
            setState(AdmiralState.DORMANT);
            if (memory.fightActive && memory.currentTarget != null) setState(AdmiralState.ACQUIRE);
        }
    }

    public static boolean truceActive(long until, long now) { return now < until; }

    public boolean endermanTruce() { return truceActive(endermanTruceUntil, level().getGameTime()); }

    void tickIntro() {
        if (stateTicks == 1) {
            triggerAnim("main", "spawn_intro");
            anchor = blockPosition();
        }
        if (stateTicks >= AdmiralTuning.i("spawn_intro.length_ticks", 92)) {
            stopTriggeredAnim("main", "spawn_intro");
            mainCd = initialCooldowns();
            setState(AdmiralState.DORMANT);
            if (memory.fightActive && memory.currentTarget != null) setState(AdmiralState.ACQUIRE);
        }
    }

    Cooldowns initialCooldowns() {
        Cooldowns c = new Cooldowns();
        long n = now();
        c.combo = n + AdmiralTuning.i("item5_melee_combo.first_combo_after_aggro_ticks", 240);
        c.laser = n + 80;
        c.slam = n + AdmiralTuning.i("phase2.slam.first_after_phase2_ticks", 400);
        return c;
    }

    // ------------------------------------------------------------------ update4: SCU Beacon targeting (low priority, behind players and mob fights)
    public static final double SCU_RANGE = 64;
    net.minecraft.core.BlockPos scuTarget;
    int scuAttackTicks, scuChaseTicks, scuSlams;
    long scuNextScan;

    /** Nearest active SCU Beacon within 64 blocks (ScuTargeting: registered, loaded, "SCU" tag, pyramid built), or null. */
    public net.minecraft.core.BlockPos findScuTarget() {
        return level() instanceof ServerLevel sl ? com.noctra.zuckerwars.block.scu.ScuTargeting.find(sl, position(), SCU_RANGE) : null;
    }

    public net.minecraft.core.BlockPos scuTarget() { return scuTarget; }

    /** Idle only: approach the beacon and smash it (drops itself; respects mobGriefing). Returns true while busy with it. */
    boolean tickScuTarget() {
        if (!(level() instanceof ServerLevel sl)) return false;
        if (scuTarget != null && (!com.noctra.zuckerwars.block.scu.ScuTargeting.stillValid(sl, scuTarget) || ++scuChaseTicks > 900)) { scuTarget = null; scuAttackTicks = 0; scuNextScan = now() + 200; }
        if (scuTarget == null) {
            if (now() < scuNextScan) return false;
            scuNextScan = now() + 40;
            scuTarget = findScuTarget();
            scuChaseTicks = 0;
            if (scuTarget == null) return false;
        }
        Vec3 c = Vec3.atCenterOf(scuTarget);
        // fly in (a beacon sits on top of a stepped pyramid, so walking paths fail): hover just above it, then slam
        Vec3 aim = new Vec3(c.x, scuTarget.getY() + 1.2, c.z);
        double horiz = position().multiply(1, 0, 1).distanceTo(c.multiply(1, 0, 1)), dy = getY() - scuTarget.getY();
        if (horiz > 3.0 || dy < -0.5 || dy > 4.0) {
            scuAttackTicks = 0;
            getNavigation().stop();
            flyTo(aim, 10, 1.0);
            return true;
        }
        hoverStill();
        faceTowards(c, 20f);
        if (++scuAttackTicks == 1) triggerAnim("main", "slam");
        if (scuAttackTicks >= 30) {
            scuSlams++;
            if (sl.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)) sl.destroyBlock(scuTarget, true, this);
            scuTarget = null;
            scuAttackTicks = 0;
            setState(AdmiralState.RETURN_HOME);
        }
        return true;
    }

    void tickDormant() {
        if (!memory.fightActive && !mobFight.active && tickScuTarget()) return;
        if (phase >= 2 && anchor != null) flyTo(Vec3.atCenterOf(anchor).add(0, 10, 0), 6, 1.5);
        else if (temporaryFlight) setTemporaryFlight(false);
        ServerPlayer near = (ServerPlayer) level().getNearestPlayer(this, 16);
        if (near != null) getLookControl().setLookAt(near, 10f, 10f);
        if (memory.fightActive && memory.currentTarget != null) setState(AdmiralState.ACQUIRE);
    }

    void tickReturnHome() {
        if (anchor == null) { setState(AdmiralState.DORMANT); return; }
        Vec3 home = Vec3.atBottomCenterOf(anchor);
        if (flyingMode()) {
            Vec3 aim = phase >= 2 ? home.add(0, 10, 0) : home.add(0, 1, 0);
            if (flyTo(aim, AdmiralTuning.d("phase2.transit_speed", 14), 2.0)) {
                if (phase == 1) setTemporaryFlight(false);
                setState(AdmiralState.DORMANT);
            }
        } else {
            walkTo(home, AdmiralTuning.d("attributes.walk_mult", 0.8));
            if (position().distanceTo(home) < 2.0 || stateTicks > 600) { getNavigation().stop(); setState(AdmiralState.DORMANT); }
        }
    }

    void tickAcquire() {
        LivingEntity f = foe();
        if (f == null) { chase.begin(); return; }
        faceTowards(f.position(), 20f);
        entityData.set(DATA_TARGET_ID, f.getId());
        if (stateTicks >= 10 || Math.abs(Mth.wrapDegrees(getYRot() - (float) (Mth.atan2(f.getZ() - getZ(), f.getX() - getX()) * Mth.RAD_TO_DEG - 90))) < 15) resume();
    }

    /** Choose the follow-up state from the current situation (one place for every "back to normal" transition). */
    void resume() {
        if (state == AdmiralState.DEATH || state == AdmiralState.PHASE_CHANGE) return;
        if (mobFight.active) {
            LivingEntity t = mobFight.target();
            if (t == null) { setState(flyingMode() ? AdmiralState.HOVER : AdmiralState.IN_RANGE); return; }
            setState(flyingMode() ? AdmiralState.HOVER : AdmiralState.CHASE);
            return;
        }
        if (!memory.fightActive || memory.currentTarget == null) { setState(AdmiralState.DORMANT); return; }
        if (elytra.glider != null && elytra.target() != null && elytra.target().isFallFlying()) { setState(AdmiralState.ELYTRA_CHASE); return; }
        elytra.glider = null;
        LivingEntity f = foe();
        double start = AdmiralChase.startDistance();
        if (f == null || f.distanceTo(this) > start) { chase.begin(); return; }
        if (baseFlight()) {
            // item 9: dragon-graph approach from <= 100 blocks until the outer ring
            setState(f.distanceTo(this) > flight.outerRadius() + 8 ? AdmiralState.DRAGON_FLIGHT : AdmiralState.HOVER);
        } else {
            if (temporaryFlight && f.distanceTo(this) < AdmiralTuning.d("chase.phase1.land_within", 40)) setTemporaryFlight(false);
            setState(temporaryFlight ? AdmiralState.HOVER : AdmiralState.CHASE);
        }
    }

    /** Target choice among attackers (AI_DESIGN §4.1). */
    void reselectTarget(boolean ignoreLock) {
        if (level().getServer() == null) return;
        UUID best = null;
        double bestScore = -1e9, curScore = -1e9;
        for (AdmiralMemory.AttackerRecord r : memory.attackers.values()) {
            ServerPlayer p = level().getServer().getPlayerList().getPlayer(r.uuid);
            if (p != null && (p.isCreative() || p.isSpectator())) continue;
            boolean online = p != null && p.isAlive();
            double s = (online ? AdmiralTuning.d("targeting.online_alive_bonus", 1000) : p != null ? AdmiralTuning.d("targeting.dead_bonus", 500) : 0)
                + r.recentDamage * AdmiralTuning.d("targeting.w_recent", 1) + r.totalDamage * AdmiralTuning.d("targeting.w_total", 0.25);
            if (r.uuid.equals(memory.currentTarget)) s += AdmiralTuning.d("targeting.current_bonus", 25);
            if (p != null && p.level() == level()) s -= Math.min(p.distanceTo(this), AdmiralTuning.d("targeting.distance_cap", 400)) * 0.5;
            else s -= AdmiralTuning.d("targeting.other_dimension_penalty", 200);
            if (r.uuid.equals(memory.currentTarget)) curScore = s;
            if (s > bestScore) { bestScore = s; best = r.uuid; }
        }
        if (best == null || best.equals(memory.currentTarget)) return;
        if (memory.preferredTarget != null && level().getServer().getPlayerList().getPlayer(memory.preferredTarget) == null && memory.currentTarget != null
            && level().getServer().getPlayerList().getPlayer(memory.currentTarget) != null) return; // keep the stand-in while the preferred target is offline
        if (ignoreLock || memory.currentTarget == null || (now() >= memory.targetLockUntil && bestScore >= curScore + AdmiralTuning.d("targeting.switch_margin", 150))) {
            memory.currentTarget = best;
            memory.targetLockUntil = now() + AdmiralTuning.i("targeting.target_lock_ticks", 100);
        }
    }

    // ------------------------------------------------------------------ phase 1 ground combat (AI_DESIGN §5)

    void tickGroundCombat() {
        if (baseFlight()) { setState(AdmiralState.HOVER); return; }
        LivingEntity f = foe();
        if (f == null) { if (mobFight.active) { setState(AdmiralState.IN_RANGE); return; } chase.begin(); return; }
        if (!mobFight.active && f.distanceTo(this) > AdmiralChase.startDistance()) { chase.begin(); return; }
        if (mobFight.active && !mobFight.reachable(f)) { setTemporaryFlight(true); setState(AdmiralState.HOVER); return; }
        entityData.set(DATA_TARGET_ID, f.getId());
        double dist = Math.hypot(f.getX() - getX(), f.getZ() - getZ());
        double dy = f.getY() - getY();
        double[] band = AdmiralTuning.doubles("item6_melee_close.in_range_band_blocks", new double[] {1.8, 3.0});
        if (state == AdmiralState.UNREACHABLE) unreachableTicks++;
        if (!mobFight.active && state != AdmiralState.UNREACHABLE && dodgeTicks == 0 && now() % 2 == 0) checkDodge(f);

        boolean inBand = dist <= (state == AdmiralState.IN_RANGE ? AdmiralTuning.d("phase1.leave_band_distance", 4) : band[1]) && Math.abs(dy) < 2.5;
        if (inBand) {
            if (state != AdmiralState.IN_RANGE) setState(AdmiralState.IN_RANGE);
            unreachableTicks = 0;
            getNavigation().stop();
            faceTowards(f.position(), AdmiralTuning.i("phase1.turn_deg_per_tick", 20));
            if (dist < 1.6 && cd().combo > now()) {
                Vec3 back = position().subtract(f.position()).multiply(1, 0, 1).normalize().scale(0.12);
                if (level().noCollision(this, getBoundingBox().move(back))) setDeltaMovement(getDeltaMovement().add(back));
            }
            chooseGroundAttack(f, dist);
            return;
        }
        if (state == AdmiralState.IN_RANGE) { setState(AdmiralState.CHASE); meleeBest = dist; meleeBestAt = now(); }
        // combos may start from up to 5 blocks (item 5): the tell closes the remaining gap
        if (dist <= AdmiralTuning.d("item5_melee_combo.combo_start_max_dist_blocks", 5) && Math.abs(dy) <= AdmiralTuning.d("item5_melee_combo.combo_start_max_dy_blocks", 3)
            && cd().combo <= now() && now() >= gapUntil && hasLos(f)) {
            chooseGroundAttack(f, dist);
            if (state == AdmiralState.ATTACK || state == AdmiralState.ALIGN) return;
        }
        double speed = dist > AdmiralTuning.d("attributes.run_distance", 8) ? AdmiralTuning.d("attributes.run_mult", 1.25) : AdmiralTuning.d("attributes.walk_mult", 0.8);
        walkTo(f.position(), speed);
        faceTowards(f.position(), phase >= 3 ? 24f : 20f);
        // item 6 stuck: bestDist not improved by 1.0 in 40 t -> UNSTICK_HOP x2 -> TELEPORT -> UNREACHABLE
        if (dist < meleeBest - AdmiralTuning.d("item6_melee_close.stuck.min_improve_blocks", 1)) { meleeBest = dist; meleeBestAt = now(); }
        if (meleeBest == Double.MAX_VALUE) { meleeBest = dist; meleeBestAt = now(); }
        mobility.track(f);
        if (!mobFight.active && memory.fightActive && state != AdmiralState.UNREACHABLE && mobility.meleeStuck(f, meleeBest, meleeBestAt)) {
            meleeBest = Double.MAX_VALUE;
            if (mobility.canHop()) { mobility.startHop(f); return; }
            if (mobility.teleportReady() && mobility.tryStartTeleport(f)) return;
        }
        Path path = getNavigation().getPath();
        boolean noReach = (path == null || (getNavigation().isDone() && dist > 4) || (path.isDone() && !path.canReach()));
        boolean high = dy >= AdmiralTuning.d("phase1.unreachable.height_threshold", 3) && dist < 6;
        if (noReach || high) {
            if (++unreachableTicks >= AdmiralTuning.i("phase1.unreachable.detect_ticks", 40) && state != AdmiralState.UNREACHABLE && !mobFight.active) {
                setState(AdmiralState.UNREACHABLE);
                if (!tauntDone) { triggerAnim("main", "taunt"); tauntDone = true; }
            }
        } else if (state == AdmiralState.UNREACHABLE) {
            setState(AdmiralState.CHASE);
            unreachableTicks = 0;
        } else unreachableTicks = Math.max(0, unreachableTicks - 1);
        if (state == AdmiralState.UNREACHABLE && unreachableTicks > AdmiralTuning.i("phase1.unreachable.projectile_immunity_after_ticks", 100)) {
            heal((float) AdmiralTuning.d("phase1.unreachable.regen_hp_per_s", 2) / 20f);
        }
    }

    void chooseGroundAttack(LivingEntity f, double dist) {
        if (now() < gapUntil) return;
        Cooldowns c = cd();
        WeaponFightStyle style = weaponFightStyle(f);
        double comboMaxDist = style == WeaponFightStyle.GROUNDED_SWORD
            ? AdmiralTuning.d("item5_melee_combo.combo_start_max_dist_blocks", 5) + 1.0
            : AdmiralTuning.d("item5_melee_combo.combo_start_max_dist_blocks", 5);
        if (c.combo <= now() && dist <= comboMaxDist
            && Math.abs(f.getY() - getY()) <= AdmiralTuning.d("item5_melee_combo.combo_start_max_dy_blocks", 3) && hasLos(f)) {
            AttackDef pick;
            do { pick = AttackDef.COMBOS[random.nextInt(AttackDef.COMBOS.length)]; } while (pick == lastCombo && AdmiralTuning.b("phase1.combo_no_repeat", true));
            lastCombo = pick;
            c.combo = now() + pick.totalTicks() + effectiveComboCooldownTicks(f);
            requestAttack(pick, f);
            return;
        }
        // update10 Step 4: against a bow-wielding player at mid-range, launch into a flying combo!
        if (style == WeaponFightStyle.BOW && phase != 4 && c.combo <= now() && dist > 5.0 && dist <= 18.0 && hasLos(f)) {
            setTemporaryFlight(true);
            c.combo = now() + AttackDef.AERIAL_COMBO.totalTicks() + effectiveComboCooldownTicks(f);
            requestAttack(AttackDef.AERIAL_COMBO, f);
            return;
        }
        if (dragonDiedMeleeOnly) {
            if (dist <= AdmiralTuning.d("item5_melee_combo.combo_range_blocks", 4.5)) {
                AttackDef[] combos = { AttackDef.COMBO_A, AttackDef.COMBO_B, AttackDef.COMBO_C };
                AttackDef pick = combos[random.nextInt(combos.length)];
                c.combo = now() + pick.totalTicks() + 30;
                requestAttack(pick, f);
            }
            return;
        }
        if (p2Landed && style != WeaponFightStyle.GROUNDED_SWORD) return; // phase-2 landing: one combo unless grounded-sword fight
        if (dist > AdmiralTuning.d("item5_melee_combo.single_range_blocks", 3.4)) return;
        AttackDef pick;
        if (dist < AdmiralTuning.d("phase1.force_front_kick_below", 1.6)) pick = AttackDef.FRONT_KICK;
        else {
            double[] w = new double[AttackDef.SINGLES.length];
            double total = 0;
            float rel = Mth.wrapDegrees((float) (Mth.atan2(f.getZ() - getZ(), f.getX() - getX()) * Mth.RAD_TO_DEG - 90) - getYRot());
            for (int k = 0; k < w.length; k++) {
                AttackDef d = AttackDef.SINGLES[k];
                w[k] = AdmiralTuning.d("phase1.single_weights." + d.trigger, new double[] {30, 25, 15, 15, 15}[k]);
                if (d == AttackDef.UPPERCUT && !f.onGround()) w[k] *= AdmiralTuning.d("phase1.uppercut_airborne_mult", 3);
                if (d == AttackDef.ROUNDHOUSE_KICK && Math.abs(rel) > AdmiralTuning.d("phase1.offaxis_deg", 45)) w[k] *= AdmiralTuning.d("phase1.roundhouse_offaxis_mult", 3);
                if (d == lastSingle && sameSingleRow >= AdmiralTuning.i("phase1.max_same_single_in_row", 2)) w[k] = 0;
                total += w[k];
            }
            double r = random.nextDouble() * total;
            int k = 0;
            while (k < w.length - 1 && (r -= w[k]) > 0) k++;
            pick = AttackDef.SINGLES[k];
        }
        sameSingleRow = pick == lastSingle ? sameSingleRow + 1 : 1;
        lastSingle = pick;
        requestAttack(pick, f);
    }

    void checkDodge(LivingEntity f) {
        Cooldowns c = cd();
        if (c.dodge > now()) return;
        double range = AdmiralTuning.d("perception.projectile_scan_range", 6);
        for (Projectile proj : level().getEntitiesOfClass(Projectile.class, getBoundingBox().inflate(range), pr -> pr.getOwner() == f)) {
            Vec3 v = proj.getDeltaMovement();
            if (v.lengthSqr() < 0.01) continue;
            Vec3 future = proj.position().add(v.scale(10));
            if (getBoundingBox().inflate(1.0).clip(proj.position(), future).isEmpty()) continue;
            c.dodge = now() + AdmiralTuning.i("phase1.dodge.cooldown_ticks", 120);
            if (random.nextDouble() >= AdmiralTuning.d("phase1.dodge.chance", 0.3)) return;
            float yawRad = getYRot() * Mth.DEG_TO_RAD;
            Vec3 left = new Vec3(Mth.cos(yawRad), 0, Mth.sin(yawRad));
            dodgeSide = level().noCollision(this, getBoundingBox().move(left.scale(2.5))) ? 1 : -1;
            triggerAnim("main", dodgeSide > 0 ? "dodge_left" : "dodge_right");
            dodgeTicks = 12;
            return;
        }
    }

    void tickDodge() {
        int t = 12 - dodgeTicks;
        dodgeTicks--;
        if (t >= 2 && t <= 7) {
            float yawRad = getYRot() * Mth.DEG_TO_RAD;
            Vec3 side = new Vec3(Mth.cos(yawRad), 0, Mth.sin(yawRad)).scale(dodgeSide * AdmiralTuning.d("phase1.dodge.distance", 2.5) / 6.0);
            setDeltaMovement(side.x, getDeltaMovement().y, side.z);
        }
    }

    boolean dodgeIframes() { int t = 12 - dodgeTicks; return dodgeTicks > 0 && t >= 2 && t <= 7; }

    // ------------------------------------------------------------------ phase 2 / temporary flight air combat (AI_DESIGN §6)

    void tickAirCombat() {
        LivingEntity f = foe();
        if (f == null) {
            if (mobFight.active) { hoverStill(); return; }
            chase.begin();
            return;
        }
        if (!mobFight.active && f.distanceTo(this) > AdmiralChase.startDistance()) { chase.begin(); return; }
        if (!baseFlight() && !temporaryFlight) { setState(AdmiralState.CHASE); return; }
        if (!baseFlight() && mobFight.active && mobFight.reachable(f) && f.distanceTo(this) < 12) { setTemporaryFlight(false); setState(AdmiralState.CHASE); return; }
        if (!baseFlight() && !mobFight.active && f.distanceTo(this) < AdmiralTuning.d("chase.phase1.land_within", 40)) { setTemporaryFlight(false); setState(AdmiralState.CHASE); return; }
        entityData.set(DATA_TARGET_ID, f.getId());
        // item 3: stuck in flight -> teleport first
        mobility.track(f);
        if (!mobFight.active && memory.fightActive && mobility.stuck(f, true) && mobility.teleportReady() && mobility.tryStartTeleport(f)) return;
        if (phase == 3) {
            if (state != AdmiralState.SLAM_POSITION && flight.tickLineup(f)) return;
            if ((state == AdmiralState.HOVER || state == AdmiralState.ORBIT) && attack == null) {
                if (state == AdmiralState.HOVER && stateTicks < 6) { hoverStill(); faceTowards(f.position(), 15f); return; }
                if (flight.tryP3Attack(f)) return;
            }
            if (state == AdmiralState.SLAM_POSITION) {
                Vec3 above = f.position().add(0, AdmiralTuning.d("phase2.slam.hover_height", 10), 0);
                boolean there = flyTo(above, AdmiralTuning.d("phase2.transit_speed", 14), 2.5);
                faceTowards(f.position(), 15f);
                if (there || stateTicks >= AdmiralTuning.i("phase2.slam.position_max_ticks", 60)) requestAttack(AttackDef.SLAM, f);
                return;
            }
            if (state == AdmiralState.HOVER && stateTicks > 30) { startOrbitPass(f); return; } // HOLD between attacks
            if (state == AdmiralState.ORBIT) { orbitStep(f, 1.6); if (passTicks >= passLen) setState(AdmiralState.HOVER); return; }
            hoverStill();
            faceTowards(f.position(), 15f);
            return;
        }
        Cooldowns c = cd();
        double dist = distanceTo(f);
        if (weaponFightStyle(f) == WeaponFightStyle.BOW && phase != 4 && c.combo <= now()
                && dist <= 22.0 && hasLos(f) && attack == null && (state == AdmiralState.HOVER || state == AdmiralState.ORBIT)) {
            c.combo = now() + AttackDef.AERIAL_COMBO.totalTicks() + effectiveComboCooldownTicks(f);
            requestAttack(AttackDef.AERIAL_COMBO, f);
            return;
        }
        boolean slamReady = c.slam <= now() && (!mobFight.active || mobFight.slamWorthy(f));
        boolean laserReady = c.laser <= now() && now() < c.slam - AdmiralTuning.i("phase2.laser.no_laser_before_slam_ticks", 40) || (c.laser <= now() && !slamReady);
        if (slamReady && state != AdmiralState.SLAM_POSITION) {
            if (grounded(f)) { slamWaitSince = -1; setState(AdmiralState.SLAM_POSITION); }
            else if (slamWaitSince < 0) slamWaitSince = now();
            else if (now() - slamWaitSince > AdmiralTuning.i("phase2.slam.wait_for_grounded_ticks", 100)) { c.slam = now() + AdmiralTuning.i("phase2.slam.cooldown_ticks", 400); slamWaitSince = -1; }
        }
        switch (state) {
            case SLAM_POSITION -> {
                Vec3 above = f.position().add(0, AdmiralTuning.d("phase2.slam.hover_height", 10), 0);
                boolean there = flyTo(above, AdmiralTuning.d("phase2.transit_speed", 14), 2.5);
                faceTowards(f.position(), 12f);
                if (there || stateTicks >= AdmiralTuning.i("phase2.slam.position_max_ticks", 60)) requestAttack(AttackDef.SLAM, f);
            }
            case ORBIT -> {
                orbitStep(f, 1.0);
                if (laserReady && dist <= AdmiralTuning.d("phase2.laser.flyby_max_range", 40) && hasLos(f)) requestAttack(AttackDef.LASER_FLYBY, f);
                else if (passTicks >= passLen || orbitLaps >= AdmiralTuning.d("phase2.pass_laps", 1.5)) {
                    triggerAnim("main", "fly_stop");
                    hoverLen = 20 + random.nextInt(21);
                    setState(AdmiralState.HOVER);
                }
            }
            default -> { // HOVER
                Vec3 away = position().subtract(f.position()).multiply(1, 0, 1);
                if (away.lengthSqr() < 1) away = new Vec3(1, 0, 0);
                double want = mobFight.active ? 14 : 16;
                Vec3 aim = f.position().add(away.normalize().scale(want)).add(0, mobFight.active ? 8 : 10, 0);
                flyTo(aim, 4, 1.5);
                faceTowards(f.position(), 12f);
                if (hoverLen <= 0) hoverLen = 20 + random.nextInt(21);
                if (stateTicks >= hoverLen) {
                    if (laserReady && dist <= AdmiralTuning.d("mob_fight.abilities.laser_range", 40) && hasLos(f)
                        && (mobFight.active || random.nextDouble() < AdmiralTuning.d("phase2.laser.hover_laser_chance", 0.6))) {
                        requestAttack(random.nextInt(3) < 2 ? AttackDef.LASER_SINGLE : AttackDef.LASER_SWEEP, f);
                    } else {
                        startOrbitPass(f);
                    }
                }
            }
        }
    }

    void startOrbitPass(LivingEntity f) {
        int pick;
        do { pick = random.nextInt(5); } while (pick == lastOrbits[0] || pick == lastOrbits[1]);
        lastOrbits[1] = lastOrbits[0];
        lastOrbits[0] = pick;
        orbitId = pick;
        entityData.set(DATA_ORBIT_ID, (byte) pick);
        theta = random.nextDouble() * Math.PI * 2;
        psi = random.nextDouble() * Math.PI * 2;
        orbitLaps = 0;
        raise = 0;
        passTicks = 0;
        double[] secs = AdmiralTuning.doubles("phase2.pass_seconds", new double[] {10, 16});
        passLen = (int) ((secs[0] + random.nextDouble() * (secs[1] - secs[0])) * 20);
        if (orbitCenter == null) orbitCenter = f.position();
        triggerAnim("main", "fly_start");
        setState(AdmiralState.ORBIT);
    }

    /** O1..O5 parametric offsets about the orbit centre: {x, z, h} before the random rotation psi. */
    static double[] orbitPoint(int id, double th) {
        return switch (id) {
            case 0 -> new double[] {16 * Math.cos(th), 16 * Math.sin(th), 14};
            case 1 -> new double[] {24 * Math.cos(th), -24 * Math.sin(th), 20};
            case 2 -> {
                double s = Math.sin(th), d = 1 + s * s;
                yield new double[] {26 * Math.cos(th) / d, 26 * s * Math.cos(th) / d, 16 + 3 * Math.sin(2 * th)};
            }
            case 3 -> new double[] {28 * Math.cos(th), 14 * Math.sin(th), 13 + 7 * Math.sin(th)};
            default -> {
                double r = 10 + 12 * Math.abs(Math.cos(1.5 * th));
                yield new double[] {r * Math.cos(th), -r * Math.sin(th), 15};
            }
        };
    }

    static final double[] ORBIT_SPEED = {9, 11, 10, 12, 10};

    void orbitStep(LivingEntity f, double speedScale) {
        passTicks++;
        if (orbitId < 0) { startOrbitPass(f); return; }
        Vec3 tp = f.position();
        orbitCenter = orbitCenter == null ? tp : orbitCenter.add(tp.subtract(orbitCenter).scale(AdmiralTuning.d("phase2.orbit_center_lerp", 0.1)));
        double v = ORBIT_SPEED[orbitId] * speedScale;
        double[] a = orbitPoint(orbitId, theta), b = orbitPoint(orbitId, theta + 0.01);
        double deriv = Math.max(1e-3, Math.hypot(b[0] - a[0], b[1] - a[1]) / 0.01);
        double dTheta = v * 0.05 / deriv;
        theta += dTheta;
        orbitLaps += dTheta / (Math.PI * 2);
        double ahead = theta + v * AdmiralTuning.d("phase2.lookahead_s", 0.5) / deriv;
        double[] pt = orbitPoint(orbitId, ahead);
        double cos = Math.cos(psi), sin = Math.sin(psi);
        double x = orbitCenter.x + pt[0] * cos - pt[1] * sin, z = orbitCenter.z + pt[0] * sin + pt[1] * cos;
        double desc = passTicks < 60 && getY() > orbitCenter.y + pt[2] + raise + 8 ? (60 - passTicks) / 60.0 * (getY() - orbitCenter.y - pt[2]) : 0;
        double y = orbitCenter.y + pt[2] + raise + desc;
        double minY = groundY(x, z) + AdmiralTuning.d("phase2.min_clearance", 6);
        double maxY = Math.min(orbitCenter.y + AdmiralTuning.d("phase2.max_above_target", 40), level().getMaxY() - 8);
        y = Mth.clamp(y, Math.min(minY, maxY), maxY);
        Vec3 aim = new Vec3(x, y, z);
        Vec3 vel = getDeltaMovement();
        if (vel.lengthSqr() > 1e-4) {
            Vec3 ahead6 = position().add(0, 2.5, 0).add(vel.normalize().scale(AdmiralTuning.d("phase2.obstruction_ray", 6)));
            BlockHitResult hit = level().clip(new ClipContext(position().add(0, 2.5, 0), ahead6, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hit.getType() != HitResult.Type.MISS) raise = Math.min(raise + AdmiralTuning.d("phase2.obstruction_raise", 4), AdmiralTuning.d("phase2.obstruction_raise_max", 16));
        }
        flyTo(aim, Math.max(v * 1.6, 4), 0.5);
    }

    // ------------------------------------------------------------------ attack runner (AI_DESIGN §7.1)

    void startAttack(AttackDef def, LivingEntity f) {
        attack = def;
        attackTick = 0;
        attackAcc = 0;
        attackFoe = f;
        lockedAim = null;
        slamImpact = null;
        slamStart = null;
        whiffsAtEnd = 0;
        comboStepTaken = 0;
        comboHitsOn.clear();
        beamHitThisAttack.clear();
        Cooldowns c = cd();
        if (def.kind == AttackDef.Kind.LASER) {
            int[] iv = AdmiralTuning.ints("phase2.laser.interval_ticks", new int[] {80, 120});
            c.laser = now() + iv[0] + random.nextInt(Math.max(1, iv[1] - iv[0] + 1));
        } else if (def == AttackDef.SLAM) {
            c.slam = now() + AdmiralTuning.i("phase2.slam.cooldown_ticks", 400);
            slamStart = position();
        }
        flight.clearMotion();
        getNavigation().stop();
        if (def == AttackDef.LASER_FLYBY) level().playSound(null, getX(), getY() + 2.5, getZ(), ModSounds.ADMIRAL_FLYING_ATTACK.get(), getSoundSource(), 1f, 1f);
        triggerAnim("main", def.trigger);
        entityData.set(DATA_ATTACK_ID, (byte) def.ordinal());
        entityData.set(DATA_ATTACK_START, (int) now());
        setState(AdmiralState.ATTACK);
    }

    void cancelAttack() {
        if (attack != null) stopTriggeredAnim("main", attack.trigger);
        attack = null;
        attackFoe = null;
        entityData.set(DATA_ATTACK_ID, (byte) -1);
        entityData.set(DATA_SLAM_POINT, Optional.empty());
    }

    void tickAttack(ServerLevel level) {
        AttackDef def = attack;
        if (def == null) { resume(); return; }
        attackTick++;
        LivingEntity f = attackFoe;
        if (f != null && (!f.isAlive() || f.level() != level())) f = attackFoe = null;
        int[] hits = def.hitTicks();
        int nextHit = Integer.MAX_VALUE;
        for (int k = 0; k < hits.length; k++) { int t = def.resolveTick(k); if (t >= attackTick) { nextHit = t; break; } }
        int commit = AdmiralTuning.i("phase1.commit_window_ticks", 6);
        // yaw: free turn, then commit (4 deg/t) for the 6 ticks before H; lasers stop turning after the lock
        boolean elytraMode = elytra.glider != null;
        if (f != null) {
            if (def.kind == AttackDef.Kind.LASER) {
                if (attackTick < def.lockTick()) faceTowards(f.position(), AdmiralTuning.i("phase2.laser.turn_deg_per_tick_before_lock", 8));
            } else if (def.kind == AttackDef.Kind.MELEE) {
                float free = phase >= 3 ? 24f : AdmiralTuning.i("phase1.turn_deg_per_tick", 20);
                faceTowards(f.position(), nextHit - attackTick <= commit ? AdmiralTuning.i("phase1.commit_turn_deg_per_tick", 4) : free);
            }
        }
        // movement per attack kind
        switch (def.kind) {
            case MELEE -> {
                ServerPlayer g = elytraMode ? elytra.target() : null;
                if (g != null) elytra.steer(g); // keep velocity matching during elytra attacks
                else if (flyingMode()) hoverStill();
                if (g == null && f != null && def.combo) {
                    double hd = Math.hypot(f.getX() - getX(), f.getZ() - getZ());
                    if (attackTick < def.offset()) {
                        // item 5: close in to 2.6 during the tell (0.25 bpt, 0.4 in phase 3)
                        double close = AdmiralTuning.d("item5_melee_combo.tell_close_in_to_blocks", 2.6);
                        if (hd > close) {
                            double bpt = Math.min(hd - close, phase >= 3 ? AdmiralTuning.d("item5_melee_combo.tell_close_in_bpt_p3", 0.4) : AdmiralTuning.d("item5_melee_combo.tell_close_in_bpt", 0.25));
                            Vec3 fwd = f.position().subtract(position()).multiply(1, 0, 1).normalize().scale(bpt);
                            if (level().noCollision(this, getBoundingBox().move(fwd))) setPos(position().add(fwd));
                        }
                    } else if (comboStepTaken < AdmiralTuning.d("item5_melee_combo.combo_step_max_blocks", 2.5) && attackTick == nextHit - 3 && hd > 2.6) {
                        double step = AdmiralTuning.d("item5_melee_combo.combo_step_per_hit_blocks", 0.3);
                        Vec3 fwd = f.position().subtract(position()).multiply(1, 0, 1).normalize().scale(step);
                        if (level().noCollision(this, getBoundingBox().move(fwd))) { setPos(position().add(fwd)); comboStepTaken += step; }
                    }
                }
            }
            case LASER -> {
                if (def == AttackDef.LASER_FLYBY && f != null) orbitStep(f, attackTick < 9 ? 1.0 - 0.65 * attackTick / 9.0 : AdmiralTuning.d("phase2.laser.flyby_slow_to", 0.35));
                else hoverStill();
                if (attackTick == def.lockTick() && f != null) {
                    lockedAim = f.getEyePosition();
                    if (def == AttackDef.LASER_SWEEP) {
                        // update2 laser_sweep fix: pre-yaw the body so the clip's visual sweep lands on the locked aim
                        float aimYaw = (float) (Mth.atan2(lockedAim.z - getZ(), lockedAim.x - getX()) * Mth.RAD_TO_DEG) - 90f;
                        float pre = (float) AdmiralTuning.d("phase2.laser.sweep_body_preyaw_deg", -14.4);
                        sweepPreYaw = pre;
                        setYRot(aimYaw + pre);
                        yBodyRot = getYRot();
                        yHeadRot = getYRot();
                    }
                }
                if (lockedAim == null && f != null && attackTick > def.lockTick()) lockedAim = f.getEyePosition();
            }
            case SLAM -> {
                if (def == AttackDef.AIR_SLAM) { ServerPlayer g = elytraMode ? elytra.target() : null; if (g != null) elytra.steer(g); else hoverStill(); }
                else tickSlamMotion(def, f);
            }
            case SWOOP -> flight.swoopMotion(attackTick, f);
            case CHARGE -> flight.chargeMotion(attackTick, f);
        }
        for (int k = 0; k < hits.length; k++) {
            if (attackTick == def.resolveTick(k)) resolveHit(level, def, k);
        }
        if (attackTick >= def.totalTicks()) endAttack(def);
    }

    void tickSlamMotion(AttackDef def, @Nullable LivingEntity f) {
        int tr = AttackDef.transitionTicks();
        int off = def.offset();
        int local = attackTick - off - tr; // tick within ground_slam
        if (attackTick <= def.lockTick() && f != null) {
            BlockPos ground = BlockPos.containing(f.getX(), groundY(f.getX(), f.getZ()), f.getZ());
            entityData.set(DATA_SLAM_POINT, Optional.of(ground));
            if (attackTick == def.lockTick()) slamImpact = Vec3.atBottomCenterOf(ground);
        }
        if (slamImpact == null && attackTick > def.lockTick()) slamImpact = new Vec3(getX(), groundY(getX(), getZ()), getZ());
        int[] dive = AdmiralTuning.ints("phase2.slam.dive_ticks", new int[] {23, 29});
        int planted = AdmiralTuning.i("phase2.slam.planted_until_tick", 52), climbEnd = AdmiralTuning.i("phase2.slam.climb_end_tick", 60);
        setNoGravity(true);
        if (local < dive[0]) {
            hoverStill();
            if (local == dive[0] - 1) slamStart = position();
        } else if (local <= dive[1] + 1 && slamImpact != null && slamStart != null) {
            double t = Mth.clamp((local - dive[0]) / (double) (dive[1] + 1 - dive[0]), 0, 1);
            Vec3 p = slamStart.lerp(slamImpact, t);
            noPhysics = true;
            setPos(p);
            setDeltaMovement(Vec3.ZERO);
        } else if (local <= planted) {
            noPhysics = false;
            setDeltaMovement(Vec3.ZERO);
            entityData.set(DATA_SLAM_POINT, Optional.empty());
        } else if (local <= climbEnd) {
            noPhysics = false;
            double climb = AdmiralTuning.d("phase2.slam.climb_blocks", 10) / Math.max(1, climbEnd - planted);
            setDeltaMovement(0, climb, 0);
        }
    }

    void resolveHit(ServerLevel level, AttackDef def, int hitIndex) {
        int landed = 0;
        DamageSource src = ModDamageTypes.source(this, def.damageType());
        boolean finisher = def.isFinisher(hitIndex);
        long n = now();
        // update2: one roll per hit, sampled at the hit tick (projectiles: at release), phase range + roll class
        boolean flyingClass = def.kind == AttackDef.Kind.LASER || def.kind == AttackDef.Kind.SWOOP || def.kind == AttackDef.Kind.CHARGE
            || flyingMode() || elytra.glider != null;
        double roll = AdmiralDamage.roll(phase, def.rollKind(hitIndex), random, flyingClass);
        switch (def.kind) {
            case MELEE -> {
                String vol = def.volumes[Math.min(hitIndex, def.volumes.length - 1)];
                double[] kb = HitResolver.knockback(vol);
                for (LivingEntity e : HitResolver.melee(this, vol)) {
                    if (!canHitNow(e, def, n)) continue;
                    finisherHitInProgress = finisher;
                    boolean ok = HitResolver.apply(this, level, e, src, position(), kb[0], kb[1], roll);
                    finisherHitInProgress = false;
                    if (ok) { landed++; noteLanded(e, def, finisher, n); }
                }
                Vec3 fist = position().add(getLookAngle().multiply(1, 0, 1).normalize().scale(2.0)).add(0, 3.0, 0);
                BossVfx.send(level, VfxKind.SLASH, getId(), fist, getLookAngle(), phase, 8, finisher ? 1.6f : 1.0f);
            }
            case LASER -> {
                if (def == AttackDef.LASER_SWEEP) resolveSweep(level, def, src, roll, n);
                else landed += fireBolts(level, def);
            }
            case SLAM -> {
                boolean air = def == AttackDef.AIR_SLAM;
                Vec3 impact = air ? position() : slamImpact != null ? slamImpact : position();
                List<LivingEntity> victims;
                if (air) {
                    double r = AdmiralTuning.d("item7_elytra_chase.attacks.air_slam.radius_blocks", 3.5);
                    victims = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r, r, r), e -> HitResolver.valid(this, e));
                } else victims = HitResolver.slam(this, impact);
                for (LivingEntity e : victims) {
                    if (!canHitNow(e, def, n)) continue;
                    finisherHitInProgress = true;
                    Vec3 from = new Vec3(impact.x, e.getY(), impact.z);
                    boolean ok = air
                        ? HitResolver.apply(this, level, e, src, from, 0.2, -AdmiralTuning.d("item7_elytra_chase.attacks.air_slam.kb_down", 0.8), roll)
                        : HitResolver.apply(this, level, e, src, from, AdmiralTuning.d("phase2.slam.kb_out", 1.2), AdmiralTuning.d("phase2.slam.kb_up", 0.5), roll);
                    finisherHitInProgress = false;
                    if (ok) { landed++; noteLanded(e, def, true, n); }
                }
                BossVfx.send(level, VfxKind.SHOCKWAVE, getId(), impact.add(0, 0.1, 0), new Vec3(0, 1, 0), phase, 24,
                    (float) (air ? AdmiralTuning.d("item7_elytra_chase.attacks.air_slam.radius_blocks", 3.5) : AdmiralTuning.d("phase2.slam.radius", 5)));
                level.playSound(null, impact.x, impact.y, impact.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.0f, 0.7f);
                entityData.set(DATA_SLAM_POINT, Optional.empty());
            }
            case SWOOP, CHARGE -> {
                boolean swoop = def.kind == AttackDef.Kind.SWOOP;
                double kb = swoop ? AdmiralTuning.d("item4_phase3.swoop.kb", 1.0) : AdmiralTuning.d("item4_phase3.charge.kb", 1.4);
                double up = swoop ? AdmiralTuning.d("item4_phase3.swoop.kb_up", 0.6) : AdmiralTuning.d("item4_phase3.charge.kb_up", 0.4);
                for (LivingEntity e : swoop ? flight.swoopHits() : flight.chargeHits()) {
                    if (!canHitNow(e, def, n)) continue;
                    Vec3 from = position().subtract(getDeltaMovement().scale(4));
                    if (HitResolver.apply(this, level, e, src, from, kb, up, roll)) { landed++; noteLanded(e, def, false, n); }
                }
                BossVfx.send(level, VfxKind.IMPACT_FLASH, getId(), position().add(0, 2.5, 0), getDeltaMovement(), phase, 8, 1.5f);
            }
        }
        if (def.combo && hitIndex >= def.defaultHits.length - 2 && landed == 0) whiffsAtEnd++;
    }

    /**
     * laser_sweep (update2 fix): the body was pre-yawed by -14.4 deg at the aim lock; at H the damage ray is lockedAim - muzzle
     * with no extra rotation, muzzles use the visual yaw (body + 14.4), 3 rays per palm at -1.2 / 0 / +1.2 deg, max 1 hit per target.
     */
    void resolveSweep(ServerLevel level, AttackDef def, DamageSource src, double roll, long n) {
        Vec3 aim = lockedAim != null ? lockedAim : position().add(getLookAngle().scale(10)).add(0, 3, 0);
        double len = AdmiralTuning.d("phase2.laser.sweep_beam_length", 40);
        double rad = AdmiralTuning.d("phase2.laser.sweep_beam_radius", 0.75);
        double[] wedge = AdmiralTuning.doubles("laser_sweep_answer.wedge_rays_deg", new double[] {-1.2, 0, 1.2});
        float visualYaw = getYRot() - sweepPreYaw;
        for (int side : new int[] {-1, 1}) {
            Vec3 origin = muzzle(side, visualYaw);
            Vec3 dir = aim.subtract(origin).normalize();
            for (double w : wedge) {
                Vec3 d = dir.yRot((float) Math.toRadians(w));
                for (LivingEntity e : HitResolver.beam(this, origin, d, len, rad)) {
                    if (beamHitThisAttack.containsKey(e.getUUID()) || !canHitNow(e, def, n)) continue;
                    beamHitThisAttack.put(e.getUUID(), true);
                    if (HitResolver.apply(this, level, e, src, origin, 0.4, 0, roll)) noteLanded(e, def, false, n);
                }
            }
            Vec3 end = HitResolver.beamEnd(this, origin, dir, len);
            BossVfx.send(level, VfxKind.BEAM, getId(), origin, end.subtract(origin), phase, 12, (float) rad);
        }
    }

    /** Bolt speed (bps) by phase and distance: clamp(min + dist/48 * (max-min)). */
    double boltSpeed(double dist) {
        String k = "item11_attack_timing.projectile.speed_bps.p" + Mth.clamp(phase, 1, 3);
        double[] def = phase >= 3 ? new double[] {26, 40} : phase == 2 ? new double[] {20, 32} : new double[] {15, 25};
        double[] r = AdmiralTuning.doubles(k, def);
        if (r.length < 2) r = def;
        return Mth.clamp(r[0] + dist / 48.0 * (r[1] - r[0]), r[0], r[1]);
    }

    /** Lead aim: t = dist / speed; aim = pos + v_avg5 * t * lead (recomputed once), offset capped at 8 blocks. */
    Vec3 leadAim(Vec3 from, Vec3 targetPos, double speedBps) {
        double lead = AdmiralTuning.d("item11_attack_timing.projectile.lead_fraction.p" + Mth.clamp(phase, 1, 3), phase >= 3 ? 0.75 : phase == 2 ? 0.5 : 0);
        Vec3 v = foeVelocity();
        if (lead <= 0 || v.length() < AdmiralTuning.d("item11_attack_timing.projectile.lead_min_target_speed_bpt", 0.1)) return targetPos;
        double bpt = speedBps / 20.0;
        Vec3 aim = targetPos;
        for (int i = 0; i < 2; i++) {
            double t = from.distanceTo(aim) / bpt;
            Vec3 off = v.scale(t * lead);
            double cap = AdmiralTuning.d("item11_attack_timing.projectile.lead_max_offset_blocks", 8);
            if (off.length() > cap) off = off.normalize().scale(cap);
            aim = targetPos.add(off);
        }
        return aim;
    }

    /** laser_attack fly-by (2 bolts) and laser_single (1 bolt, right palm) fire AdmiralBolt projectiles at the old H. */
    int fireBolts(ServerLevel level, AttackDef def) {
        LivingEntity f = attackFoe;
        Vec3 target = f != null ? f.getEyePosition().add(0, -0.4, 0) : lockedAim != null ? lockedAim : position().add(getLookAngle().scale(20));
        int[] sides = def == AttackDef.LASER_FLYBY ? new int[] {-1, 1} : new int[] {1};
        for (int side : sides) {
            Vec3 origin = muzzle(side, getYRot());
            double speed = boltSpeed(origin.distanceTo(target));
            Vec3 aim = leadAim(origin, target, speed);
            // rolled at release; the difficulty multiplier is applied on impact (AdmiralBolt)
            AdmiralBolt.fire(this, origin, aim, speed, (float) AdmiralDamage.roll(phase, AdmiralDamage.Roll.FULL, random, true));
        }
        level.playSound(null, getX(), getY() + 3, getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.5f, 0.6f);
        return 0;
    }

    /** Bolt landed on a victim (counts like a landed hit for lockouts / mob fights). */
    void onBoltHit(LivingEntity victim) { noteLanded(victim, AttackDef.LASER_SINGLE, false, now()); }

    /** Laser muzzle in the fire pose (ai_tuning muzzle_offset_fire_pose), side -1 = left, +1 = right, for a given visual yaw. */
    Vec3 muzzle(int side, float yawDeg) {
        float yawRad = yawDeg * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0, Mth.cos(yawRad));
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        return position().add(fwd.scale(AdmiralTuning.d("phase2.laser.muzzle_offset_fire_pose.forward", 1.9)))
            .add(right.scale(side * AdmiralTuning.d("phase2.laser.muzzle_offset_fire_pose.lateral", 0.75)))
            .add(0, AdmiralTuning.d("phase2.laser.muzzle_offset_fire_pose.up", 3.4), 0);
    }

    /** Per-target lockout (10 t), combo landing cap (3) and post-finisher grace (30 t), AI_DESIGN §8. */
    boolean canHitNow(LivingEntity e, AttackDef def, long n) {
        Long last = lastHitOn.get(e.getUUID());
        if (last != null && n - last < AdmiralTuning.i("damage.per_target_lockout_ticks", 10)) return false;
        Long grace = graceUntil.get(e.getUUID());
        if (grace != null && n < grace) return false;
        if (def.combo && comboHitsOn.getOrDefault(e.getUUID(), 0) >= AdmiralTuning.i("damage.combo_max_hits_per_target", 3)) return false;
        return true;
    }

    void noteLanded(LivingEntity e, AttackDef def, boolean finisher, long n) {
        lastHitOn.put(e.getUUID(), n);
        if (def.combo) comboHitsOn.merge(e.getUUID(), 1, Integer::sum);
        if (finisher) graceUntil.put(e.getUUID(), n + AdmiralTuning.i("damage.post_finisher_grace_ticks", 30));
        mobFight.onDealt(e);
    }

    void endAttack(AttackDef def) {
        attack = null;
        attackFoe = null;
        noPhysics = false;
        entityData.set(DATA_ATTACK_ID, (byte) -1);
        entityData.set(DATA_SLAM_POINT, Optional.empty());
        flight.clearMotion();
        flight.onAttackEnd();
        if (def.combo && p2Landed) p2ComboDone = true;
        LivingEntity currentFoe = foe();
        boolean swordAggro = weaponFightStyle(currentFoe) == WeaponFightStyle.GROUNDED_SWORD;
        double mult = swordAggro ? ZuckerwarsConfig.admiralSwordAggressionMult() : 1.0;
        if (def.combo) {
            Cooldowns c = cd();
            c.combo = now() + effectiveComboCooldownTicks(currentFoe);
            int postCombo = AdmiralTuning.i("item5_melee_combo.post_combo_gap_ticks", 20);
            gapUntil = now() + Math.max(8, (int) Math.round(postCombo * mult));
        } else {
            int[] gap = phase >= 3 ? AdmiralTuning.ints("item5_melee_combo.gap_after_single_ticks_p3", new int[] {6, 12})
                : AdmiralTuning.ints("item5_melee_combo.gap_after_single_ticks_p1", new int[] {10, 20});
            int rawGap = gap[0] + random.nextInt(Math.max(1, gap[1] - gap[0] + 1));
            gapUntil = now() + Math.max(4, (int) Math.round(rawGap * mult));
        }
        if (lastHitOn.size() > 64) lastHitOn.entrySet().removeIf(en -> now() - en.getValue() > 200);
        if (def.combo && whiffsAtEnd >= 2) {
            triggerAnim("main", "combo_recover");
            setState(AdmiralState.COMBO_RECOVER);
            return;
        }
        resume();
    }

    // ------------------------------------------------------------------ damage taken, phases (AI_DESIGN §9, §10)

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource src, float amount) {
        if (state == AdmiralState.DEATH || isDeadOrDying()) return false;
        if (src.is(DamageTypes.DROWN)) return false; // item 12: he cannot drown
        boolean bypass = src.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        var resp = AdmiralMemory.resolveResponsiblePlayer(src);
        ServerPlayer sp = resp instanceof ServerPlayer s && !s.isCreative() && !s.isSpectator() ? s : null;
        if (sp != null) {
            if (onPlayerAttack(sp, amount)) return false; // first player hit: full reset to 500/500 phase 1, the hit itself is negated
        } else if (src.getEntity() instanceof LivingEntity le && !(le instanceof net.minecraft.world.entity.player.Player)) mobFight.onDamagedBy(le);
        if (state.invulnerable() && !bypass) return false;
        if (mobility.immune() && !bypass) return false; // teleport blink ticks 3-5
        if (dodgeIframes() && src.getDirectEntity() instanceof Projectile) return false;
        if (state == AdmiralState.UNREACHABLE && sp != null && sp.getUUID().equals(memory.currentTarget) && src.getDirectEntity() instanceof Projectile
            && unreachableTicks > AdmiralTuning.i("phase1.unreachable.projectile_immunity_after_ticks", 100)) {
            triggerAnim("hurt", "block_hit");
            return false;
        }
        // Decision 2026-12-11: non-player damage is NOT floored; mobs can hurt him and push him into phase 2.
        amount *= damageTakenMultiplier(src);
        if (amount <= 0f) return false;
        if (phase == 1 && amount >= getHealth() && !bypass) {
            setHealth(1f);
            startPhaseChange();
            return true;
        }
        if (phase == 2 && amount >= getHealth() && !bypass) {
            // update2 item 4: a player's lethal hit in phase 2 starts PHASE3_TRANSITION; non-player damage keeps the 1 HP floor
            setHealth(1f);
            if (sp != null && memory.fightActive) startPhase3Transition();
            return true;
        }
        if (phase == 3 && amount >= getHealth() && !bypass && ZuckerwarsConfig.phase4Enabled()) {
            // update9 Step 5: Extreme/Skyebrows (or config toggle) triggers Phase 4 mounted on Enderborg Dragon (300 HP)
            setHealth(1f);
            enterPhase4(level);
            return true;
        }
        boolean blockingNow = state == AdmiralState.BLOCK;
        if (sp != null && state == AdmiralState.IN_RANGE && src.getDirectEntity() == sp && cd().block <= now()
            && random.nextDouble() < AdmiralTuning.d("phase1.block.chance", 0.25)) {
            int[] dur = AdmiralTuning.ints("phase1.block.duration_ticks", new int[] {20, 30});
            blockTicks = dur[0] + random.nextInt(Math.max(1, dur[1] - dur[0] + 1));
            cd().block = now() + AdmiralTuning.i("phase1.block.cooldown_ticks", 160);
            setState(AdmiralState.BLOCK);
        }
        boolean hurt = super.hurtServer(level, src, amount);
        if (hurt) {
            if (blockingNow) triggerAnim("hurt", "block_hit");
            else if (state.loopState() && attack == null) triggerAnim("hurt", flyingMode() ? "fly_hurt" : "hurt");
            if (phase == 1 && sp != null && !state.portal()) checkStagger();
            if (sp != null) elytra.onHit(sp);
        }
        return hurt;
    }

    float damageTakenMultiplier(DamageSource src) {
        if (state == AdmiralState.BLOCK && src.getSourcePosition() != null) {
            Vec3 to = src.getSourcePosition().subtract(position());
            float rel = Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG - 90) - getYRot());
            if (Math.abs(rel) <= AdmiralTuning.d("phase1.block.front_arc_deg", 60)) return (float) AdmiralTuning.d("phase1.block.damage_mult", 0.2);
        }
        if (state == AdmiralState.COMBO_RECOVER && stateTicks <= 23) return (float) AdmiralTuning.d("phase1.combo_recover_damage_mult", 1.25);
        return 1f;
    }

    /** Returns true when this was the first player hit (he reset to full phase 1 health and the hit is negated). */
    boolean onPlayerAttack(ServerPlayer sp, float amount) {
        long n = now();
        memory.recordAttack(sp, amount, n);
        if (phase == 4 && getVehicle() instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg d) d.recordPlayerAttack(sp, amount);
        if (level().getServer() != null) BossTrailManager.get(level().getServer()).startTracking(getUUID(), sp);
        boolean first = !memory.fightActive;
        if (first) {
            if (mobFight.active) mobFight.abort();
            resetForFirstPlayerHit();
            memory.fightActive = true;
            aggroTick = n;
            mainCd.combo = n + AdmiralTuning.i("item5_melee_combo.first_combo_after_aggro_ticks", 240);
            level().playSound(null, getX(), getY() + 2.5, getZ(), ModSounds.ADMIRAL_POWER_ON.get(), getSoundSource(), 1f, 1f);
        }
        if (mobFight.active) {
            mobFight.abort();
            if (attack != null) cancelAttack();
        }
        boolean idle = state == AdmiralState.DORMANT || state == AdmiralState.MOB_FIGHT || state == AdmiralState.RETURN_HOME || state == AdmiralState.WAIT_OFFLINE;
        if (memory.currentTarget == null || idle || targetPlayer() == null) {
            memory.currentTarget = sp.getUUID();
            memory.targetLockUntil = n + AdmiralTuning.i("targeting.target_lock_ticks", 100);
            if (!state.invulnerable() && attack == null) setState(AdmiralState.ACQUIRE);
        }
        writeChaseRecord();
        return first;
    }

    /**
     * Decision 2026-12-11 (Joshua): the first player hit always starts the fight from full phase 1 health (500/500), even if mobs
     * already damaged him or pushed him into phase 2. Phase 2 modifier, flight, stagger marks and any running phase change are cleared.
     */
    void resetForFirstPlayerHit() {
        if (attack != null) cancelAttack();
        boolean wasChanging = state == AdmiralState.PHASE_CHANGE;
        if (wasChanging) stopTriggeredAnim("main", "phase_change_1");
        AttributeInstance mh = getAttribute(Attributes.MAX_HEALTH);
        if (mh != null) mh.addOrReplacePermanentModifier(new AttributeModifier(PHASE2_HEALTH,
            ZuckerwarsConfig.hp(1) - mh.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
        AttributeInstance ms = getAttribute(Attributes.MOVEMENT_SPEED);
        if (ms != null) ms.removeModifier(P3_MELEE_SPEED);
        p2Landed = false;
        if (wasChanging || state == AdmiralState.PHASE3_TRANSITION) stopTriggeredAnim("main", "phase3_transition");
        p3Flight = true;
        phase = 1;
        temporaryFlight = false;
        noPhysics = false;
        setNoGravity(false);
        orbitCenter = null;
        orbitId = -1;
        staggerMask = 0;
        setHealth(getMaxHealth());
        if (wasChanging || state == AdmiralState.PHASE3_TRANSITION || state == AdmiralState.HOVER || state == AdmiralState.ORBIT
            || state == AdmiralState.SLAM_POSITION || state == AdmiralState.DRAGON_FLIGHT) {
            state = AdmiralState.ACQUIRE;
            stateTicks = 0;
        }
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) { return ModSounds.ADMIRAL_HURT.get(); }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() { return ModSounds.ADMIRAL_DEFEATED.get(); }

    void checkStagger() {
        int[] th = AdmiralTuning.ints("health.stagger_thresholds_p1", new int[] {400, 300, 200, 100});
        double hpScale = getMaxHealth() / 500.0; // thresholds are designed for the 500 HP phase 1
        for (int k = 0; k < th.length; k++) {
            if ((staggerMask & (1 << k)) == 0 && getHealth() <= th[k] * hpScale) {
                staggerMask |= 1 << k;
                if (attack != null) cancelAttack();
                triggerAnim("main", "hurt_heavy");
                setState(AdmiralState.STAGGER);
                return;
            }
        }
    }

    void startPhaseChange() {
        if (attack != null) cancelAttack();
        if (level() instanceof ServerLevel sl) chase.abortPortal(sl); // a phase change interrupts a portal build
        elytra.glider = null;
        mobFight.abort();
        getNavigation().stop();
        setState(AdmiralState.PHASE_CHANGE);
        triggerAnim("main", "phase_change_1");
    }

    void tickPhaseChange() {
        int lift = AdmiralTuning.i("phase_change_1.liftoff_tick", 69);
        int apex = AdmiralTuning.i("phase_change_1.apex_tick", 129);
        int start2 = AdmiralTuning.i("phase_change_1.phase2_start_tick", 130);
        setDeltaMovement(Vec3.ZERO);
        if (stateTicks == lift) {
            setNoGravity(true);
            ascentY0 = getY();
            double want = AdmiralTuning.d("phase_change_1.ascent_blocks", 50);
            Vec3 from = position().add(0, getBbHeight(), 0);
            BlockHitResult up = level().clip(new ClipContext(from, from.add(0, want, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            ascentRise = up.getType() == HitResult.Type.MISS ? want : Math.max(0, up.getLocation().y - from.y - 1);
            ascentRise = Math.min(ascentRise, level().getMaxY() - 8 - getY() - getBbHeight());
        }
        if (stateTicks > lift && stateTicks <= apex) {
            double t = (stateTicks - lift) / (double) (apex - lift);
            double s = t * t * (3 - 2 * t);
            setPos(getX(), ascentY0 + ascentRise * s, getZ());
        }
        if (stateTicks >= start2) {
            phase = 2;
            temporaryFlight = false;
            AttributeInstance mh = getAttribute(Attributes.MAX_HEALTH);
            if (mh != null) mh.addOrReplacePermanentModifier(new AttributeModifier(PHASE2_HEALTH,
                ZuckerwarsConfig.hp(2) - mh.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
            setHealth(getMaxHealth());
            setNoGravity(true);
            stopTriggeredAnim("main", "phase_change_1");
            phase2Start = now();
            mainCd.slam = now() + AdmiralTuning.i("phase2.slam.first_after_phase2_ticks", 400);
            mainCd.laser = now() + 80;
            orbitCenter = null;
            setState(AdmiralState.HOVER);
            resume(); // no player fight yet (mob-triggered phase change) -> DORMANT hover at home
        }
    }

    // ------------------------------------------------------------------ phase 3 (update2 item 4; clip phase3_transition 72 t)

    void startPhase3Transition() {
        if (attack != null) cancelAttack();
        pendingAttack = null;
        if (level() instanceof ServerLevel sl) {
            chase.abortPortal(sl);
            for (AdmiralBolt bolt : sl.getEntitiesOfClass(AdmiralBolt.class, getBoundingBox().inflate(96), x -> x.getOwner() == this)) bolt.discard();
        }
        elytra.glider = null;
        flight.lineup = null;
        mobFight.abort();
        getNavigation().stop();
        temporaryFlight = false;
        setNoGravity(true);
        noPhysics = false;
        setState(AdmiralState.PHASE3_TRANSITION);
        triggerAnim("main", "phase3_transition");
    }

    static int p3BurstTick() { return AdmiralTuning.i("item4_phase3.transition.burst_tick", 43); }
    static int p3EndTick() { return AdmiralTuning.i("item4_phase3.transition.end_tick_clip", 72); }

    void tickPhase3Transition(ServerLevel level) {
        hoverStill();
        int t = stateTicks;
        if (t == p3BurstTick()) {
            // phase3_burst marker: apply P3 stats (500 HP pool), radial knockback, light-blue burst VFX
            phase = 3;
            p3Flight = true;
            AttributeInstance mh = getAttribute(Attributes.MAX_HEALTH);
            if (mh != null) mh.addOrReplacePermanentModifier(new AttributeModifier(PHASE2_HEALTH,
                ZuckerwarsConfig.hp(3) - mh.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
            setHealth(getMaxHealth());
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(8), e -> HitResolver.valid(this, e))) {
                Vec3 away = e.position().subtract(position()).multiply(1, 0, 1);
                if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
                e.push(away.normalize().scale(1.2).add(0, 0.4, 0));
                e.hurtMarked = true;
            }
            BossVfx.send(level, VfxKind.P3_BURST, getId(), position().add(0, 2.5, 0), Vec3.ZERO, 3, 30, 8f);
            level.playSound(null, getX(), getY() + 2.5, getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 3f, 0.8f);
        }
        if (t >= p3EndTick()) {
            if (phase < 3) phase = 3; // safety if the burst tick was skipped (tuning reload mid-transition)
            stopTriggeredAnim("main", "phase3_transition");
            p3Start = now();
            p3ModeTicks = 0;
            p3ModeLen = 0;
            flight.nextFlightAttackAt = now() + 20;
            flight.flightAttacksThisDwell = 0;
            orbitCenter = null;
            setState(AdmiralState.HOVER);
            resume();
        }
    }

    /**
     * update7: phase-3 health regeneration per difficulty preset (server config phase3_regen): hard 4 HP every 6 s, extreme 8 HP every
     * 6 s, skyebrows 10 HP every 3 s; none on easy / normal. Only in phase 3 (never during the transition or death), capped at max health.
     */
    void tickRegen(ServerLevel level) {
        if (phase < 3) return;
        double hp = ZuckerwarsConfig.regenHp();
        if (hp <= 0) return;
        int interval = ZuckerwarsConfig.regenIntervalTicks();
        long since = now() - p3Start;
        if (since > 0 && since % interval == 0 && getHealth() < getMaxHealth()) {
            setHealth(Math.min(getMaxHealth(), getHealth() + (float) hp));
            BossVfx.send(level, VfxKind.REGEN_PULSE, getId(), position().add(0, 2.5, 0), Vec3.ZERO, 3, 20, 2f);
        }
    }

    boolean p3SwitchAllowed() {
        return attack == null && pendingAttack == null && flight.lineup == null && switch (state) {
            case HOVER, ORBIT, CHASE, IN_RANGE, UNREACHABLE -> true;
            default -> false;
        };
    }

    /** Phase-3 mode switching (melee 100-160 t, flight 120-200 t or 2 flight attacks, min 30 t, early-switch rules). */
    void tickP3Mode() {
        p3ModeTicks++;
        if (p3ModeLen <= 0) {
            int[] r = p3Flight ? AdmiralTuning.ints("item4_phase3.modes.flight_dwell_ticks", new int[] {120, 200})
                : AdmiralTuning.ints("item4_phase3.modes.melee_dwell_ticks", new int[] {100, 160});
            int rawLen = r[0] + random.nextInt(Math.max(1, r[1] - r[0] + 1));
            if (weaponFightStyle(foe()) == WeaponFightStyle.GROUNDED_SWORD) {
                rawLen = p3Flight ? Math.max(40, (int) Math.round(rawLen * 0.45)) : (int) Math.round(rawLen * 2.0);
            }
            p3ModeLen = rawLen;
        }
        LivingEntity f = foe();
        if (f != null) {
            double d = distanceTo(f);
            double aboveGround = f.getY() - groundY(f.getX(), f.getZ());
            p3NearTicks = d <= 10 && aboveGround <= 3 ? p3NearTicks + 1 : 0;
            p3FarTicks = d > 16 || f.getY() - getY() > 6 ? p3FarTicks + 1 : 0;
        }
        if (!p3SwitchAllowed() || p3ModeTicks < AdmiralTuning.i("item4_phase3.modes.min_dwell_ticks", 30)) return;
        boolean sw;
        if (p3Flight) {
            sw = p3ModeTicks >= p3ModeLen || flight.flightAttacksThisDwell >= AdmiralTuning.i("item4_phase3.modes.flight_to_melee_after_flight_attacks", 2)
                || (p3NearTicks >= 20 && p3ModeTicks >= 60);
            if (f == null || !grounded(f)) sw = false; // melee only against a reachable, grounded target
        } else {
            sw = p3ModeTicks >= p3ModeLen || p3FarTicks >= 20 || mobility.pathFails >= 2;
        }
        if (sw) setP3Mode(!p3Flight);
    }

    void setP3Mode(boolean toFlight) {
        p3Flight = toFlight;
        p3ModeTicks = 0;
        p3ModeLen = 0;
        p3NearTicks = p3FarTicks = 0;
        flight.flightAttacksThisDwell = 0;
        AttributeInstance ms = getAttribute(Attributes.MOVEMENT_SPEED);
        if (toFlight) {
            if (ms != null) ms.removeModifier(P3_MELEE_SPEED);
            setNoGravity(true);
            triggerAnim("main", "fly_start");
            orbitCenter = null;
            setState(AdmiralState.HOVER);
        } else {
            if (ms != null) ms.addOrReplacePermanentModifier(new AttributeModifier(P3_MELEE_SPEED,
                AdmiralTuning.d("item4_phase3.melee_mode.speed_modifier_amount", 0.6), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            setNoGravity(false);
            triggerAnim("main", "fly_stop");
            meleeBest = Double.MAX_VALUE;
            setState(AdmiralState.CHASE);
        }
    }

    boolean elytraEligible() {
        return switch (state) {
            case ATTACK, ALIGN, STAGGER, STAGGER_FALL, PHASE_CHANGE, PHASE3_TRANSITION, DEATH, SPAWN_INTRO, TELEPORT, WAIT_OFFLINE, MOB_FIGHT,
                PORTAL_PREP, PORTAL_BUILD, PORTAL_WALK, PORTAL_ARRIVE, ELYTRA_CHASE, DORMANT, RETURN_HOME -> false;
            default -> true;
        };
    }

    // ------------------------------------------------------------------ death (AI_DESIGN §10)

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        pendingLootSource = source; // loot + XP at death_complete (tick 96)
    }

    /** update21: Ensure every ItemEntity dropped by the Zuckerborg Grand Admiral spawns with gravity enabled. */
    @Override
    public net.minecraft.world.entity.item.@org.jspecify.annotations.Nullable ItemEntity spawnAtLocation(
            ServerLevel level, net.minecraft.world.item.ItemStack itemStack, Vec3 offset) {
        net.minecraft.world.entity.item.ItemEntity item = super.spawnAtLocation(level, itemStack, offset);
        if (item != null) item.setNoGravity(false);
        return item;
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (!(level() instanceof ServerLevel sl)) return;
        entityData.set(DATA_DEATH_TICK, deathTime);
        if (deathTime == 1) {
            if (attack != null) cancelAttack();
            state = AdmiralState.DEATH;
            mobFight.abort();
            setNoGravity(true);
            getNavigation().stop();
            triggerAnim("main", "death");
            chase.abortPortal(sl);
            BossPortalManager.get(sl.getServer()).abortForBoss(sl.getServer(), getUUID());
            deathY0 = getY();
            deathH0 = getY() - groundY(getX(), getZ());
        }
        int[] conv = AdmiralTuning.ints("death.convulse_ticks", new int[] {0, 32});
        int[] fall = AdmiralTuning.ints("death.fall_ticks", new int[] {32, 68});
        double maxH = AdmiralTuning.d("death.max_height_before_fall", 20);
        setDeltaMovement(Vec3.ZERO);
        if (deathTime <= conv[1]) {
            double h = getY() - groundY(getX(), getZ());
            if (h > maxH) setPos(getX(), getY() - (h - maxH) / Math.max(1, conv[1] - deathTime + 1), getZ());
            if (deathTime % 8 == 1) {
                LightningBolt bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(sl, EntitySpawnReason.TRIGGERED);
                if (bolt != null) {
                    bolt.setVisualOnly(true);
                    bolt.setPos(getX() + random.nextGaussian() * 1.5, getY(), getZ() + random.nextGaussian() * 1.5);
                    sl.addFreshEntity(bolt);
                }
            }
            if (deathTime == conv[1]) { deathY0 = getY(); deathH0 = Math.max(0, getY() - groundY(getX(), getZ())); }
        } else if (deathTime <= fall[1]) {
            double t = (deathTime - fall[0]) / (double) (fall[1] - fall[0]);
            setPos(getX(), deathY0 - deathH0 * t * t, getZ());
        }
        if (deathTime >= AdmiralTuning.i("death.remove_tick", 96) && !isRemoved()) {
            if (bossBar != null) bossBar.removeAllPlayers();
            BossMusicController.stop(sl.getServer(), getUUID(), BossMusicPayloads.REASON_DEATH, (short) AdmiralTuning.i("music.death_fade_ticks", 60));
            DamageSource src = pendingLootSource != null ? pendingLootSource : damageSources().generic();
            super.dropAllDeathLoot(sl, src);
            BossVfx.send(sl, VfxKind.DEATH_BURST, getId(), position().add(0, 2.5, 0), Vec3.ZERO, phase, 30, 6f);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ boss bar (IMPLEMENTATION_NOTES §6)

    boolean barShown() {
        if (state == AdmiralState.DEATH && deathTime >= 96) return false;
        if (phase == 4 || state == AdmiralState.PHASE4_MOUNTED) return true;
        if ("spawn".equals(AdmiralTuning.s("boss_bar.show_at", "first_player_hit"))) {
            return state != AdmiralState.SPAWN_INTRO || stateTicks >= AdmiralTuning.i("spawn_intro.boss_bar_visible_tick_if_show_at_spawn", 57);
        }
        return memory.fightActive && state != AdmiralState.WAIT_OFFLINE;
    }

    void updateBossBar(ServerLevel sl) {
        if (bossBar == null) return;
        float max = Math.max(1f, getMaxHealth());
        float prog = Mth.clamp(getHealth() / max, 0f, 1f);
        if (state == AdmiralState.PHASE3_TRANSITION) {
            int a = p3BurstTick(), z = AdmiralTuning.i("item4_phase3.transition.bar_refill_end_tick", 67);
            prog = stateTicks < a ? 0f : Mth.clamp((stateTicks - a) / (float) Math.max(1, z - a), 0f, 1f);
        }
        bossBar.setColor(phase >= 3 ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.BLUE);
        if (state == AdmiralState.PHASE_CHANGE) {
            int lift = AdmiralTuning.i("phase_change_1.liftoff_tick", 69), apex = AdmiralTuning.i("phase_change_1.apex_tick", 129);
            prog = stateTicks < lift ? 0f : Mth.clamp((stateTicks - lift) / (float) (apex - lift), 0f, 1f);
        }
        if (state == AdmiralState.DEATH) prog = 0f;
        bossBar.setProgress(prog);
        if (tickCount % 10 != 0) return;
        if (!barShown()) { bossBar.removeAllPlayers(); return; }
        for (ServerPlayer p : sl.players()) {
            if (p.distanceTo(this) <= 160) bossBar.addPlayer(p); else bossBar.removePlayer(p);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (bossBar != null && barShown()) bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (bossBar != null) bossBar.removePlayer(player);
    }

    // ------------------------------------------------------------------ mob fight reset (AI_DESIGN §4.2)

    void onMobFightStart() {
        mobCd = new Cooldowns();
        mobCd.laser = now();
        mobCd.slam = now();
        resume();
    }

    /** RESET: no healing, no phase change, attackers and fightActive untouched. */
    void resetFromMobFight() {
        if (attack != null) cancelAttack();
        mobFight.abort();
        mainCd = initialCooldowns();
        setNoGravity(baseFlight());
        if (!baseFlight() && temporaryFlight) { temporaryFlight = false; setNoGravity(false); triggerAnim("main", "fly_stop"); }
        setState(AdmiralState.RETURN_HOME);
    }

    // ------------------------------------------------------------------ logout / login (AI_DESIGN §4.7)

    public void onPlayerLogout(UUID player) {
        if (!player.equals(memory.currentTarget)) return;
        if (memory.preferredTarget == null) memory.preferredTarget = player;
        UUID other = chase.bestOnlineAttacker(player);
        if (other != null) {
            memory.currentTarget = other;
            memory.targetLockUntil = now() + AdmiralTuning.i("targeting.target_lock_ticks", 100);
            if (!state.invulnerable()) { if (attack != null) cancelAttack(); setState(AdmiralState.ACQUIRE); }
        } else if (!state.invulnerable() && attack == null) {
            chase.begin();
        }
        writeChaseRecord();
    }

    public void onPlayerLogin(ServerPlayer player) {
        UUID id = player.getUUID();
        if (id.equals(memory.preferredTarget) || ((state == AdmiralState.WAIT_OFFLINE || mobFight.active) && memory.attackers.containsKey(id))) {
            if (mobFight.active) mobFight.abort();
            memory.currentTarget = id;
            if (id.equals(memory.preferredTarget)) memory.preferredTarget = null;
            memory.targetLockUntil = now() + AdmiralTuning.i("targeting.target_lock_ticks", 100);
            if (!state.invulnerable()) { if (attack != null) cancelAttack(); chase.begin(); }
            writeChaseRecord();
        }
    }

    public void onPlayerRespawn(ServerPlayer player) {
        AdmiralMemory.AttackerRecord r = memory.get(player.getUUID());
        if (r != null) r.respawnGraceUntil = now() + AdmiralTuning.i("targeting.respawn_grace_ticks", 100);
    }

    void writeChaseRecord() {
        if (level().getServer() == null || isRemoved()) return;
        lastRecordWrite = now();
        BossChaseRecords.get(level().getServer()).put(getUUID(), new BossChaseRecords.Record(level().dimension(), position(),
            Optional.ofNullable(memory.preferredTarget), Optional.ofNullable(memory.currentTarget), state.name()));
    }

    // ------------------------------------------------------------------ removal / persistence

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel sl && !isRemoved()) {
            if (bossBar != null) bossBar.removeAllPlayers();
            LIVE.remove(getUUID(), this);
            if (reason == RemovalReason.CHANGED_DIMENSION) {
                tickets.releaseAll(getUUID()); // the new instance re-adds the 9 in the new level (same UUID)
            } else if (reason.shouldDestroy()) {
                tickets.releaseAll(getUUID());
                BossPortalManager.get(sl.getServer()).abortForBoss(sl.getServer(), getUUID());
                BossMusicController.stop(sl.getServer(), getUUID(), BossMusicPayloads.REASON_UNLOAD, (short) AdmiralTuning.i("music.unload_fade_ticks", 20));
                BossTrailManager.get(sl.getServer()).releaseBoss(getUUID());
                BossChaseRecords.get(sl.getServer()).remove(getUUID());
            } else {
                // unloaded with its chunk / server stop: keep the persisted tickets so it reloads with its 3x3
                BossMusicController.stop(sl.getServer(), getUUID(), BossMusicPayloads.REASON_UNLOAD, (short) AdmiralTuning.i("music.unload_fade_ticks", 20));
            }
        }
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        ValueOutput ai = out.child("ZuckerAI");
        boolean transientState = switch (state) {
            case ATTACK, STAGGER, BLOCK, COMBO_RECOVER, ALIGN, TELEPORT, UNSTICK_HOP, STAGGER_FALL, ELYTRA_CHASE, DRAGON_FLIGHT, P2_LANDING,
                PORTAL_PREP, PORTAL_BUILD, PORTAL_WALK, PORTAL_ARRIVE -> true;
            default -> false;
        };
        AdmiralState saved = state == AdmiralState.PHASE3_TRANSITION ? AdmiralState.HOVER
            : transientState ? (baseFlight() ? AdmiralState.HOVER : AdmiralState.CHASE) : state;
        if (state == AdmiralState.PORTAL_PREP || state == AdmiralState.PORTAL_BUILD || state == AdmiralState.PORTAL_WALK) saved = AdmiralState.CHASE_TRAIL;
        ai.putString("state", saved.name());
        ai.putInt("stateTicks", stateTicks);
        ai.putInt("phase", phase);
        ai.putBoolean("temporaryFlight", temporaryFlight);
        if (anchor != null) ai.store("anchor", BlockPos.CODEC, anchor);
        ai.putInt("staggerMask", staggerMask);
        ai.putBoolean("tauntDone", tauntDone);
        ai.putLong("comboReadyAt", mainCd.combo);
        ai.putLong("laserReadyAt", mainCd.laser);
        ai.putLong("slamReadyAt", mainCd.slam);
        ai.putBoolean("p3Flight", p3Flight);
        ai.putBoolean("dragonDiedMeleeOnly", dragonDiedMeleeOnly);
        ai.putLong("p3Start", p3Start);
        ai.putLong("teleportReadyAt", mobility.teleportReadyAt);
        ai.putLong("endermanTruceUntil", endermanTruceUntil);
        memory.save(ai.child("memory"));
        chase.save(ai.child("chase"));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        in.child("ZuckerAI").ifPresent(ai -> {
            state = AdmiralState.byName(ai.getStringOr("state", "DORMANT"));
            if (state == AdmiralState.SPAWN_INTRO || state == AdmiralState.DEATH) state = AdmiralState.DORMANT;
            stateTicks = ai.getIntOr("stateTicks", 0);
            phase = ai.getIntOr("phase", 1);
            temporaryFlight = ai.getBooleanOr("temporaryFlight", false);
            anchor = ai.read("anchor", BlockPos.CODEC).orElse(null);
            staggerMask = ai.getIntOr("staggerMask", 0);
            tauntDone = ai.getBooleanOr("tauntDone", false);
            mainCd.combo = ai.getLongOr("comboReadyAt", 0);
            mainCd.laser = ai.getLongOr("laserReadyAt", 0);
            mainCd.slam = ai.getLongOr("slamReadyAt", 0);
            p3Flight = ai.getBooleanOr("p3Flight", true);
            dragonDiedMeleeOnly = ai.getBooleanOr("dragonDiedMeleeOnly", false);
            p3Start = ai.getLongOr("p3Start", 0);
            mobility.teleportReadyAt = ai.getLongOr("teleportReadyAt", 0);
            endermanTruceUntil = ai.getLongOr("endermanTruceUntil", Long.MIN_VALUE);
            ai.child("memory").ifPresent(memory::load);
            ai.child("chase").ifPresent(chase::load);
            if (phase >= 3) { // restart phase 3 in FLIGHT mode
                p3Flight = true;
                AttributeInstance ms = getAttribute(Attributes.MOVEMENT_SPEED);
                if (ms != null) ms.removeModifier(P3_MELEE_SPEED);
            }
            setNoGravity(baseFlight() || temporaryFlight || state == AdmiralState.PHASE_CHANGE);
        });
    }

    // ------------------------------------------------------------------ update9 Step 3: Turret Placement (1/min, 5s)

    public boolean tryStartTurretPlacement(ServerLevel level) {
        BlockPos spot = findTurretGroundSpot(level);
        if (spot == null) return false;
        this.turretPlacePos = spot;
        this.turretPlaceTicks = 0;
        this.getNavigation().stop();
        if (this.attack != null) cancelAttack();
        setState(AdmiralState.PLACE_TURRET);
        triggerAnim("main", "portal_summon");
        BossVfx.send(level, VfxKind.TURRET_PLACE, getId(), Vec3.atBottomCenterOf(spot), Vec3.ZERO, phase, 100, 1.5f);
        level.playSound(null, spot, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.4f, 1.2f);
        return true;
    }

    private @Nullable BlockPos findTurretGroundSpot(ServerLevel level) {
        BlockPos base = this.blockPosition();
        int[][] offsets = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}, {1, 0}, {0, 1}};
        for (int[] off : offsets) {
            int x = base.getX() + off[0];
            int z = base.getZ() + off[1];
            for (int dy = 2; dy >= -14; dy--) {
                BlockPos p = new BlockPos(x, base.getY() + dy, z);
                BlockPos below = p.below();
                if (!level.getBlockState(below).isAir() && !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                        && level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()) {
                    return p;
                }
            }
        }
        return null;
    }

    private void tickPlaceTurret(ServerLevel level) {
        this.getNavigation().stop();
        this.setDeltaMovement(0, flyingMode() ? 0 : Math.min(0, getDeltaMovement().y), 0);
        if (turretPlacePos == null) {
            resume();
            return;
        }
        faceTowards(Vec3.atCenterOf(turretPlacePos), 18f);
        turretPlaceTicks++;
        if (turretPlaceTicks % 20 == 0 && turretPlaceTicks < 100) {
            BossVfx.send(level, VfxKind.TURRET_PLACE, getId(), Vec3.atBottomCenterOf(turretPlacePos), Vec3.ZERO, phase, 22, 1.5f);
        }
        if (turretPlaceTicks >= 100) {
            var turret = ModEntities.ZUCKERBORG_TURRET.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (turret != null) {
                turret.snapTo(turretPlacePos.getX() + 0.5, turretPlacePos.getY(), turretPlacePos.getZ() + 0.5, this.getYRot(), 0f);
                level.addFreshEntity(turret);
                BossVfx.send(level, VfxKind.IMPACT_FLASH, turret.getId(), turret.position().add(0, 1.0, 0), Vec3.ZERO, phase, 14, 2.0f);
                level.playSound(null, turretPlacePos, SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 1.3f, 1.4f);
            }
            nextTurretPlaceTick = now() + 1200; // once per minute
            turretPlacePos = null;
            turretPlaceTicks = 0;
            stopTriggeredAnim("main", "portal_summon");
            resume();
        }
    }

    public int getTurretPlaceTicks() { return turretPlaceTicks; }

    // ------------------------------------------------------------------ update9 Step 5: Phase 4 (Mounted on Enderborg Dragon)

    /** Syncs player attack memory when the Enderborg Dragon is hit during Phase 4. */
    public void syncPhase4Attacker(net.minecraft.world.entity.player.Player p, float amount) {
        if (p == null || p.isCreative() || p.isSpectator()) return;
        memory.recordAttack(p, Math.max(0.1f, amount), now());
        memory.fightActive = true;
        memory.currentTarget = p.getUUID();
    }

    public void enterPhase4(ServerLevel level) {
        if (attack != null) cancelAttack();
        pendingAttack = null;
        mobFight.abort();
        getNavigation().stop();
        phase = 4;
        dragonDiedMeleeOnly = false;
        entityData.set(DATA_PHASE, (byte) 4);
        AttributeInstance mh = getAttribute(Attributes.MAX_HEALTH);
        if (mh != null) {
            mh.addOrReplacePermanentModifier(new AttributeModifier(PHASE2_HEALTH, PHASE4_HEALTH - mh.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
        }
        setHealth((float) PHASE4_HEALTH);
        setState(AdmiralState.PHASE4_MOUNTED);
        phase4LaserCooldown = 100; // first charge begins 5s after entering phase 4
        phase4ChargeTicks = 0;
        phase4FireTicks = 0;

        // Spawn Enderborg Dragon and mount him!
        var kevin = ModEntities.KEVIN_DRAGONBORG.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (kevin != null) {
            kevin.snapTo(getX(), getY(), getZ(), getYRot(), 0f);
            kevin.setRiderAdmiral(this.getUUID());
            kevin.copyMemoryFrom(this.memory);
            level.addFreshEntity(kevin);
            this.startRiding(kevin, true, true);
        }
        if (bossBar == null) {
            bossBar = new ServerBossEvent(getUUID(), Component.translatable("entity.zuckerwars.zuckerborg_grand_admiral"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        }
        bossBar.setColor(BossEvent.BossBarColor.WHITE);
        bossBar.setProgress(1.0f);
        for (ServerPlayer p : level.players()) {
            if (p.distanceTo(this) <= 160) bossBar.addPlayer(p);
        }
        BossVfx.send(level, VfxKind.P3_BURST, getId(), position().add(0, 2.0, 0), Vec3.ZERO, 3, 30, 10f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3.0f, 0.75f);
    }

    /** For GameTests / DevAutoTest: start Phase 4 charge-up immediately. */
    public void triggerPhase4LaserNow(ServerLevel level) {
        phase4LaserCooldown = 0;
        phase4ChargeTicks = PHASE4_LASER_CHARGE_TICKS;
        phase4FireTicks = 0;
        beginPhase4ChargeWarning(level);
    }

    public int getPhase4ChargeTicks() { return phase4ChargeTicks; }
    public int getPhase4FireTicks() { return phase4FireTicks; }

    private void beginPhase4ChargeWarning(ServerLevel level) {
        Component warn = Component.translatable("message.zuckerwars.admiral.phase4_laser_warning");
        for (ServerPlayer sp : level.getPlayers(p -> p.distanceToSqr(this) <= 160.0 * 160.0)) {
            sp.sendSystemMessage(warn);
            sp.sendOverlayMessage(warn);
        }
        BossVfx.send(level, VfxKind.PHASE4_CHARGE, getId(), getEyePosition(), Vec3.ZERO, 3, PHASE4_LASER_CHARGE_TICKS, 5.0f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 3.0f, 0.65f);
    }

    private void tickPhase4Mounted(ServerLevel level) {
        if (!this.isPassenger()) {
            // update11 Step 3: Enderborg Dragon died first -> fall to the ground and fight melee-only doing only combo attacks!
            dragonDiedMeleeOnly = true;
            p3Flight = false;
            temporaryFlight = false;
            setNoGravity(false);
            phase4ChargeTicks = 0;
            phase4FireTicks = 0;
            setState(AdmiralState.CHASE);
            return;
        }
        LivingEntity target = foe();
        if (target == null) {
            for (ServerPlayer sp : level.getPlayers(p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && p.distanceToSqr(this) <= 96.0 * 96.0)) {
                target = sp;
                break;
            }
        }
        if (target != null) {
            faceTowards(target.position(), 12f);
            // update11 Step 3: Grand Admiral controls the height and direction of the Enderborg Dragon!
            if (getVehicle() instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg dragon) {
                ServerPlayer trackedPlayer = dragon.resolveTrackedPlayer(level);
                if (trackedPlayer != null && trackedPlayer.level().dimension() == level.dimension()) {
                    target = trackedPlayer;
                    memory.currentTarget = trackedPlayer.getUUID();
                }
                double maxFollow = ZuckerwarsConfig.kevinMaxFollowDist();
                if (dragon.distanceTo(target) < maxFollow - 12.0) {
                    var wStyle = dragon.getWeaponFightStyle(target);
                    dragonControlAngle += (wStyle == com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg.WeaponFightStyle.BOW ? 0.085f : 0.045f);
                    double desiredHeight = target.getY() + (wStyle == com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg.WeaponFightStyle.SWORD ? 7.0
                        : (phase4ChargeTicks > 0 || phase4FireTicks > 0 ? 10.0 : 14.0));
                    double desiredRadius = wStyle == com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg.WeaponFightStyle.SWORD ? 10.0
                        : (phase4FireTicks > 0 ? 16.0 : 20.0);
                    Vec3 desiredPos = new Vec3(
                        target.getX() + Math.cos(dragonControlAngle) * desiredRadius,
                        desiredHeight,
                        target.getZ() + Math.sin(dragonControlAngle) * desiredRadius
                    );
                    float dirYaw = (float) (Mth.atan2(target.getZ() - dragon.getZ(), target.getX() - dragon.getX()) * Mth.RAD_TO_DEG) - 90.0f;
                    dragon.setAdmiralControl(desiredHeight, dirYaw, desiredPos);
                }
            }
        }

        // 1. Firing phase (3 seconds = 60 ticks, advancing 50 blocks/sec = 2.5 blocks/tick)
        if (phase4FireTicks > 0) {
            int elapsed = PHASE4_LASER_FIRE_TICKS - phase4FireTicks + 1;
            double prevReach = (elapsed - 1) * 2.5;
            double curReach = elapsed * 2.5; // 50 blocks/sec -> 150 blocks at 3s
            Vec3 origin = getEyePosition();
            Vec3 dir = phase4AimDir.lengthSqr() > 1e-6 ? phase4AimDir.normalize() : getLookAngle().normalize();

            if (elapsed % 3 == 1) {
                BossVfx.send(level, VfxKind.PHASE4_LASER, getId(), origin, dir.scale(curReach), 3, 6, (float) Math.min(32.0, curReach * 0.25));
            }

            // Deal 18 damage points per second (3.6 dmg every 4 ticks) to anything in the cone!
            if (elapsed % 4 == 1) {
                AABB search = new AABB(origin, origin.add(dir.scale(curReach))).inflate(12.0);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, search, x -> x != this && x != this.getVehicle() && x.isAlive())) {
                    Vec3 rel = e.getEyePosition().subtract(origin);
                    double proj = rel.dot(dir);
                    if (proj >= 0.0 && proj <= curReach) {
                        double coneR = 2.2 + proj * 0.12;
                        Vec3 closest = origin.add(dir.scale(proj));
                        if (e.getEyePosition().distanceTo(closest) <= coneR + e.getBbWidth() * 0.5) {
                            e.invulnerableTime = 0;
                            e.hurtServer(level, ModDamageTypes.source(this, ModDamageTypes.ADMIRAL_PHASE4_LASER), 3.6f);
                        }
                    }
                }
            }

            // Destroy blocks below obsidian mining level (0 <= destroySpeed < 50.0f) in the newly reached shell
            destroyBlocksInLaserShell(level, origin, dir, prevReach, curReach);

            phase4FireTicks--;
            if (phase4FireTicks == 0) {
                phase4LaserCooldown = PHASE4_LASER_COOLDOWN_TICKS; // 25 seconds until next charge
            }
            return;
        }

        // 2. Charging phase (3 seconds = 60 ticks)
        if (phase4ChargeTicks > 0) {
            if (target != null) {
                Vec3 aim = target.getEyePosition().subtract(getEyePosition());
                if (aim.lengthSqr() > 1e-4) phase4AimDir = aim.normalize();
            } else {
                phase4AimDir = getLookAngle().normalize();
            }
            if (phase4ChargeTicks % 15 == 0) {
                BossVfx.send(level, VfxKind.PHASE4_CHARGE, getId(), getEyePosition(), Vec3.ZERO, 3, 18, 5.0f);
            }
            phase4ChargeTicks--;
            if (phase4ChargeTicks == 0) {
                phase4FireTicks = PHASE4_LASER_FIRE_TICKS;
                level.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 3.5f, 0.55f);
            }
            return;
        }

        // 3. Cooldown (25 seconds = 500 ticks)
        if (phase4LaserCooldown > 0) {
            phase4LaserCooldown--;
            return;
        }
        if (target != null) {
            phase4ChargeTicks = PHASE4_LASER_CHARGE_TICKS;
            beginPhase4ChargeWarning(level);
        }
    }

    private void destroyBlocksInLaserShell(ServerLevel level, Vec3 origin, Vec3 dir, double fromDist, double toDist) {
        Vec3 up = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = dir.cross(up).normalize();
        Vec3 orthoUp = right.cross(dir).normalize();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int broken = 0;
        for (double d = Math.max(2.0, fromDist); d <= toDist && broken < 180; d += 1.0) {
            double coneR = Math.min(7.0, 1.5 + d * 0.08);
            int rInt = Mth.ceil(coneR);
            Vec3 center = origin.add(dir.scale(d));
            for (int rx = -rInt; rx <= rInt && broken < 180; rx++) {
                for (int ry = -rInt; ry <= rInt && broken < 180; ry++) {
                    if (rx * rx + ry * ry > coneR * coneR) continue;
                    Vec3 p = center.add(right.scale(rx)).add(orthoUp.scale(ry));
                    mp.set(Mth.floor(p.x), Mth.floor(p.y), Mth.floor(p.z));
                    if (!level.isLoaded(mp)) continue;
                    BlockState bs = level.getBlockState(mp);
                    if (bs.isAir() || !bs.getFluidState().isEmpty()) continue;
                    float speed = bs.getDestroySpeed(level, mp);
                    // Destroy blocks below obsidian mining level (obsidian destroySpeed == 50.0f; unbreakables like bedrock are < 0)
                    if (speed >= 0.0f && speed < 50.0f) {
                        level.destroyBlock(mp, false, this);
                        broken++;
                    }
                }
            }
        }
    }

}
