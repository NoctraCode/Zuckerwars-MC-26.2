package com.noctra.zuckerwars.entity.turret;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipMountableTurret;
import com.noctra.zuckerwars.entity.zborg.ZborgMob;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * update10 (Step 1): Zuckerborg High Voltage Sentry Turret.
 * 2-block-tall futuristic dispenser turret with Tesla coil barrel on a 360-degree rotating base.
 * Scans 360 degrees with a +-90 deg X/Y forward targeting area, firing a constant 2-second,
 * 1-block-thick high-voltage particle stream (20 block range, no drop-off, instant 4 DPS)
 * that fans out across a 3-block radius when hitting a block surface. Never targets or damages
 * Zuckerborg-affiliated entities.
 */
public class ZuckerborgHighVoltageTurret extends Mob implements ZborgMob, AirshipMountableTurret {
    public static final EntityDataAccessor<Float> DATA_HEAD_YAW = SynchedEntityData.defineId(ZuckerborgHighVoltageTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> DATA_HEAD_PITCH = SynchedEntityData.defineId(ZuckerborgHighVoltageTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> DATA_LOCKED = SynchedEntityData.defineId(ZuckerborgHighVoltageTurret.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> DATA_FIRING = SynchedEntityData.defineId(ZuckerborgHighVoltageTurret.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Float> DATA_STREAM_DIST = SynchedEntityData.defineId(ZuckerborgHighVoltageTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Integer> DATA_HIT_FACE = SynchedEntityData.defineId(ZuckerborgHighVoltageTurret.class, EntityDataSerializers.INT);

    private @Nullable UUID mountedAirshipId;
    private int mountedHardpointIndex = -1;
    private float mountYawOffsetDeg = 0.0f;

    @Override public void setMountedAirship(@Nullable UUID airshipId, int hardpointIndex) {
        this.mountedAirshipId = airshipId;
        this.mountedHardpointIndex = hardpointIndex;
    }
    @Override public @Nullable UUID getMountedAirshipId() { return mountedAirshipId; }
    @Override public int getMountedHardpointIndex() { return mountedHardpointIndex; }
    @Override public void setAirshipRedstonePowered(boolean powered) {}
    @Override public void triggerAirshipSalvo(Vec3 forwardWorldDir) {}
    @Override public float getMountYawOffsetDeg() { return mountYawOffsetDeg; }
    @Override public void setMountYawOffsetDeg(float offsetDeg) { this.mountYawOffsetDeg = offsetDeg; }
    public double getEffectiveRange() {
        if (onZbGalleon()) return ZuckerwarsConfig.zbGalleonHvRange();
        return mountedAirshipId != null ? ZuckerwarsConfig.zbGalleonWeaponRange() : ZuckerwarsConfig.hvTurretRange();
    }
    public boolean onZbGalleon() { return com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.onZbGalleon(level(), mountedAirshipId); }

    // update16: ship-mounted HV sentry state
    /** Synced beam travel fraction progress: current beam length in blocks (grows at hv_beam_speed_bps). */
    private double beamLength = 0.0;
    private int zbAttackTicks = 0;
    private int zbCooldownTicks = 0;
    private final Map<UUID, Integer> exposureTicks = new HashMap<>();
    private final Map<UUID, Long> exposureSeen = new HashMap<>();
    public int getZbAttackTicks() { return zbAttackTicks; }
    public int getZbCooldownTicks() { return zbCooldownTicks; }
    public double getBeamLength() { return beamLength; }
    public int getExposureTicks(UUID id) { return exposureTicks.getOrDefault(id, 0); }

    private int streamTicksLeft;
    private int cooldownTicks;
    private float scanYaw;
    private final Map<UUID, Long> lastHitTick = new HashMap<>();

    public ZuckerborgHighVoltageTurret(EntityType<? extends ZuckerborgHighVoltageTurret> type, Level level) {
        super(type, level);
        this.xpReward = 10;
        this.scanYaw = level.getRandom().nextFloat() * 360.0f;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, ZuckerwarsConfig.DEF_HV_TURRET_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.ARMOR, 6.0)
            .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_HEAD_YAW, 0.0f);
        builder.define(DATA_HEAD_PITCH, 0.0f);
        builder.define(DATA_LOCKED, false);
        builder.define(DATA_FIRING, false);
        builder.define(DATA_STREAM_DIST, 20.0f);
        builder.define(DATA_HIT_FACE, -1);
    }

    public float turretYaw() { return this.entityData.get(DATA_HEAD_YAW); }
    public float turretPitch() { return this.entityData.get(DATA_HEAD_PITCH); }
    public boolean isLocked() { return this.entityData.get(DATA_LOCKED); }
    public boolean isFiring() { return this.entityData.get(DATA_FIRING); }
    public float streamDistance() { return this.entityData.get(DATA_STREAM_DIST); }
    public int hitFaceIndex() { return this.entityData.get(DATA_HIT_FACE); }

    /** Allows tests/devAutoTest to orient and trigger a stream burst directly. */
    public void forceFireStream(float yawDeg, float pitchDeg, int durationTicks) {
        this.scanYaw = yawDeg;
        this.entityData.set(DATA_HEAD_YAW, yawDeg);
        this.entityData.set(DATA_HEAD_PITCH, Mth.clamp(pitchDeg, -90.0f, 90.0f));
        this.entityData.set(DATA_LOCKED, true);
        this.streamTicksLeft = durationTicks;
        this.cooldownTicks = 0;
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected void pushEntities() {}

    @Override
    public boolean removeWhenFarAway(double distSqr) { return false; }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        if (effect != null && effect.is(net.minecraft.world.effect.MobEffects.POISON) && onZbGalleon()) {
            return false;
        }
        return super.canBeAffected(effect);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof ZuckerborgHighVoltageTurret || source.getDirectEntity() instanceof ZuckerborgHighVoltageTurret) {
            return false;
        }
        if (com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.isProtectedDamage(level, mountedAirshipId, source)) {
            return false;
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.notifyHostOfAttack(level, mountedAirshipId, source, amount);
        return hurt;
    }

    /** Targets any living entity except Zuckerborg-affiliated entities (and creative/spectator players). */
    public boolean canTarget(LivingEntity e) {
        if (e == this || !e.isAlive()) return false;
        if (ZborgFaction.affiliated(e)) return false;
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator();
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(0, mountedAirshipId != null ? 0 : Math.min(0, this.getDeltaMovement().y), 0);
        if (!(this.level() instanceof ServerLevel sl)) return;

        double cfgHp = ZuckerwarsConfig.hvTurretHealth();
        var maxAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxAttr != null && Math.abs(maxAttr.getBaseValue() - cfgHp) > 0.01) {
            maxAttr.setBaseValue(cfgHp);
            if (this.getHealth() > cfgHp) this.setHealth((float) cfgHp);
        }

        if (onZbGalleon()) {
            tickZbGalleon(sl);
            return;
        }

        if (cooldownTicks > 0) cooldownTicks--;
        double range = getEffectiveRange();
        LivingEntity target = acquireTarget(range);

        if (target != null) {
            this.entityData.set(DATA_LOCKED, true);
            Vec3 pivot = this.position().add(0.0, 1.56, 0.0);
            Vec3 aim = TurretBallistics.targetCenterOfMass(target);
            Vec3 d = aim.subtract(pivot);
            double horiz = Math.hypot(d.x, d.z);
            float desiredYaw = (float) (Mth.atan2(d.z, d.x) * (180.0 / Math.PI)) - 90.0f;
            float desiredPitch = (float) Mth.clamp(-(Mth.atan2(d.y, horiz) * (180.0 / Math.PI)), -90.0, 90.0);
            scanYaw = Mth.approachDegrees(scanYaw, desiredYaw, 18.0f);
            this.entityData.set(DATA_HEAD_YAW, scanYaw);
            this.entityData.set(DATA_HEAD_PITCH, desiredPitch);
            this.setYRot(scanYaw);
            this.yHeadRot = scanYaw;
            this.yBodyRot = scanYaw;

            if (streamTicksLeft <= 0 && cooldownTicks <= 0 && Math.abs(Mth.degreesDifference(scanYaw, desiredYaw)) < 25.0f) {
                streamTicksLeft = ZuckerwarsConfig.hvTurretStreamTicks();
            }
        } else if (streamTicksLeft <= 0) {
            this.entityData.set(DATA_LOCKED, false);
            scanYaw = Mth.wrapDegrees(scanYaw + 3.0f);
            this.entityData.set(DATA_HEAD_YAW, scanYaw);
            this.entityData.set(DATA_HEAD_PITCH, Mth.sin(this.tickCount * 0.05f) * 10.0f);
            this.setYRot(scanYaw);
            this.yHeadRot = scanYaw;
        }

        if (streamTicksLeft > 0) {
            streamTicksLeft--;
            this.entityData.set(DATA_FIRING, true);
            HighVoltageStreamLogic.StreamTrace trace = HighVoltageStreamLogic.trace(sl, this, turretYaw(), turretPitch(), range);
            this.entityData.set(DATA_STREAM_DIST, (float) trace.distance());
            this.entityData.set(DATA_HIT_FACE, trace.hitBlock() && trace.hitFace() != null ? trace.hitFace().get3DDataValue() : -1);

            HighVoltageStreamLogic.applyStreamDamage(sl, this, trace, ZuckerwarsConfig.hvTurretDps(), this::canTarget, lastHitTick);

            if ((this.tickCount % 6) == 0) {
                sl.playSound(null, this.getX(), this.getY() + 1.56, this.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 0.35f, 1.9f);
            }
            if (streamTicksLeft <= 0) {
                cooldownTicks = ZuckerwarsConfig.hvTurretCooldownTicks();
            }
        } else {
            this.entityData.set(DATA_FIRING, false);
            this.entityData.set(DATA_HIT_FACE, -1);
        }
    }


    /**
     * update16: High Voltage Sentry Turret mounted on the Zuckerborg Airship Galleon.
     * - 60 block range, slower tracking rotation, beam travels outward at 10 blocks/second.
     * - Players only take damage after more than 1 second of continuous beam contact.
     * - Attacks for 10 seconds, then cools down 8 seconds, independently per turret.
     */
    private void tickZbGalleon(ServerLevel sl) {
        if (zbCooldownTicks > 0) {
            zbCooldownTicks--;
            this.entityData.set(DATA_FIRING, false);
            this.entityData.set(DATA_HIT_FACE, -1);
            beamLength = 0.0;
            decayExposure(sl);
            idleScanOrTrack(sl, false);
            return;
        }
        double range = getEffectiveRange();
        LivingEntity target = acquireTarget(range);
        boolean aligned = false;
        if (target != null) {
            this.entityData.set(DATA_LOCKED, true);
            Vec3 pivot = this.position().add(0.0, 1.56, 0.0);
            Vec3 aim = TurretBallistics.targetCenterOfMass(target);
            Vec3 d = aim.subtract(pivot);
            double horiz = Math.hypot(d.x, d.z);
            float desiredYaw = (float) (Mth.atan2(d.z, d.x) * (180.0 / Math.PI)) - 90.0f;
            float desiredPitch = (float) Mth.clamp(-(Mth.atan2(d.y, horiz) * (180.0 / Math.PI)), -90.0, 90.0);
            float turn = ZuckerwarsConfig.zbGalleonHvTurnDegPerTick();
            scanYaw = Mth.approachDegrees(scanYaw, desiredYaw, turn);
            float curPitch = this.entityData.get(DATA_HEAD_PITCH);
            this.entityData.set(DATA_HEAD_PITCH, Mth.approach(curPitch, desiredPitch, turn));
            this.entityData.set(DATA_HEAD_YAW, scanYaw);
            this.setYRot(scanYaw);
            this.yHeadRot = scanYaw;
            this.yBodyRot = scanYaw;
            aligned = Math.abs(Mth.degreesDifference(scanYaw, desiredYaw)) < 12.0f
                && Math.abs(this.entityData.get(DATA_HEAD_PITCH) - desiredPitch) < 12.0f;
        } else if (zbAttackTicks <= 0) {
            idleScan(sl);
        }

        boolean attacking = zbAttackTicks > 0 || (target != null && aligned);
        if (attacking) {
            zbAttackTicks++;
            this.entityData.set(DATA_FIRING, true);
            HighVoltageStreamLogic.StreamTrace full = HighVoltageStreamLogic.trace(sl, this, turretYaw(), turretPitch(), range);
            beamLength = Math.min(full.distance(), beamLength + ZuckerwarsConfig.zbGalleonHvBeamSpeedBps() / 20.0);
            boolean reachedEnd = beamLength >= full.distance() - 1e-3;
            Vec3 end = full.muzzle().add(full.dir().scale(beamLength));
            HighVoltageStreamLogic.StreamTrace beam = new HighVoltageStreamLogic.StreamTrace(full.muzzle(), full.dir(), end,
                beamLength, reachedEnd && full.hitBlock(), reachedEnd ? full.hitFace() : null);
            this.entityData.set(DATA_STREAM_DIST, (float) beamLength);
            this.entityData.set(DATA_HIT_FACE, beam.hitBlock() && beam.hitFace() != null ? beam.hitFace().get3DDataValue() : -1);
            applyDelayedDamage(sl, beam);
            if ((this.tickCount % 6) == 0) {
                sl.playSound(null, this.getX(), this.getY() + 1.56, this.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 0.35f, 1.9f);
            }
            if (zbAttackTicks >= ZuckerwarsConfig.zbGalleonHvAttackTicks()) {
                zbAttackTicks = 0;
                zbCooldownTicks = ZuckerwarsConfig.zbGalleonHvCooldownTicks();
                beamLength = 0.0;
                this.entityData.set(DATA_FIRING, false);
                exposureTicks.clear();
                exposureSeen.clear();
            }
        } else {
            this.entityData.set(DATA_FIRING, false);
            this.entityData.set(DATA_HIT_FACE, -1);
            beamLength = 0.0;
            decayExposure(sl);
        }
    }

    private void idleScanOrTrack(ServerLevel sl, boolean x) { idleScan(sl); }

    private void idleScan(ServerLevel sl) {
        this.entityData.set(DATA_LOCKED, false);
        scanYaw = Mth.wrapDegrees(scanYaw + 1.5f);
        this.entityData.set(DATA_HEAD_YAW, scanYaw);
        this.entityData.set(DATA_HEAD_PITCH, Mth.sin(this.tickCount * 0.05f) * 10.0f);
        this.setYRot(scanYaw);
        this.yHeadRot = scanYaw;
    }

    private void decayExposure(ServerLevel sl) {
        if (!exposureTicks.isEmpty()) { exposureTicks.clear(); exposureSeen.clear(); }
    }

    /** Damage only after continuous contact longer than hv_damage_delay_ticks; exposure resets when the beam leaves the hitbox. */
    private void applyDelayedDamage(ServerLevel sl, HighVoltageStreamLogic.StreamTrace beam) {
        long now = sl.getGameTime();
        double inflate = beam.hitBlock() ? HighVoltageStreamLogic.SURFACE_FAN_RADIUS + 1.0 : HighVoltageStreamLogic.STREAM_RADIUS + 1.0;
        AABB searchBox = new AABB(beam.muzzle(), beam.endPos()).inflate(inflate);
        int delay = ZuckerwarsConfig.zbGalleonHvDamageDelayTicks();
        java.util.Set<UUID> hitNow = new java.util.HashSet<>();
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, searchBox, this::canTarget)) {
            if (!HighVoltageStreamLogic.isInsideStreamOrFan(target, beam)) continue;
            UUID id = target.getUUID();
            hitNow.add(id);
            int ex = exposureTicks.getOrDefault(id, 0) + 1;
            exposureTicks.put(id, ex);
            exposureSeen.put(id, now);
            if (ex > delay && (ex - delay - 1) % HighVoltageStreamLogic.DAMAGE_INTERVAL_TICKS == 0) {
                net.minecraft.world.damagesource.DamageSource source =
                    com.noctra.zuckerwars.registry.ModDamageTypes.source(this,
                        com.noctra.zuckerwars.registry.ModDamageTypes.ZUCKERBORG_AIRSHIP_HV_TURRET);
                float hitDamage = (float) (ZuckerwarsConfig.hvTurretDps() * (HighVoltageStreamLogic.DAMAGE_INTERVAL_TICKS / 20.0));
                target.invulnerableTime = 0;
                target.hurtServer(sl, source, hitDamage);
            }
        }
        exposureTicks.keySet().removeIf(id -> !hitNow.contains(id));
        exposureSeen.keySet().removeIf(id -> !hitNow.contains(id));
    }

    protected @Nullable LivingEntity acquireTarget(double range) {
        if (!(this.level() instanceof ServerLevel sl)) return null;
        AABB box = this.getBoundingBox().inflate(range);
        Vec3 pivot = this.position().add(0.0, 1.56, 0.0);
        LivingEntity best = null;
        double bestDist = range * range;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::canTarget)) {
            double d2 = e.distanceToSqr(pivot);
            if (d2 > bestDist) continue;
            Vec3 aim = TurretBallistics.targetCenterOfMass(e);
            if (!inTargetingArea(pivot, aim)) continue;
            if (!this.hasLineOfSight(e)) continue;
            bestDist = d2;
            best = e;
        }
        return best;
    }

    /** Forward targeting area in X (yaw) and Y (pitch) of +-90 degrees in front of the turret. */
    public boolean inTargetingArea(Vec3 pivot, Vec3 targetPos) {
        Vec3 d = targetPos.subtract(pivot);
        double horiz = Math.hypot(d.x, d.z);
        float pitch = (float) -(Mth.atan2(d.y, horiz) * (180.0 / Math.PI));
        if (Math.abs(pitch) > 90.0f) return false;
        if (isLocked()) return true;
        float targetYaw = (float) (Mth.atan2(d.z, d.x) * (180.0 / Math.PI)) - 90.0f;
        return Math.abs(Mth.degreesDifference(scanYaw, targetYaw)) <= 90.0f;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel sl, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(sl, source, recentlyHit);
        if (sl.getRandom().nextDouble() < ZuckerwarsConfig.hvTurretBarrelDropChance()) {
            this.spawnAtLocation(sl, new ItemStack(ModItems.ZUCKERBORG_TURRET_BARREL.get()));
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (mountedAirshipId != null) out.putString("MountedAirship", mountedAirshipId.toString());
        out.putInt("MountedHardpoint", mountedHardpointIndex);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        String ma = in.getStringOr("MountedAirship", "");
        if (!ma.isEmpty()) { try { mountedAirshipId = UUID.fromString(ma); } catch (IllegalArgumentException ignored) {} }
        mountedHardpointIndex = in.getIntOr("MountedHardpoint", -1);
    }
}
