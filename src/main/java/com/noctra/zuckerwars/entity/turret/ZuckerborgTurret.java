package com.noctra.zuckerwars.entity.turret;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import java.util.UUID;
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
 * update8 (Step 6) + update9 (Step 2) + update10 (Step 3):
 * Zuckerborg Turret (2 blocks tall, 30 HP, rotating base with futuristic dispenser head).
 * Scans 360 degrees continuously, targets non-Zuckerborg entities within +-90 deg vertical pitch
 * and configurable range (1..118.5 blocks, default 50), solves exact discrete Minecraft arrow
 * ballistics, fires a fully charged blue-lightning arrow, and has a 10% chance to drop a Barrel.
 */
public class ZuckerborgTurret extends Mob implements ZborgMob, AirshipMountableTurret {
    public static final EntityDataAccessor<Float> DATA_HEAD_YAW = SynchedEntityData.defineId(ZuckerborgTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> DATA_HEAD_PITCH = SynchedEntityData.defineId(ZuckerborgTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> DATA_LOCKED = SynchedEntityData.defineId(ZuckerborgTurret.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Integer> DATA_FLASH = SynchedEntityData.defineId(ZuckerborgTurret.class, EntityDataSerializers.INT);

    private int fireCooldown;
    private float scanYaw;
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
        if (com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.onZbGalleon(level(), mountedAirshipId)) return ZuckerwarsConfig.zbGalleonTurretRange();
        return mountedAirshipId != null ? ZuckerwarsConfig.zbGalleonWeaponRange() : ZuckerwarsConfig.turretRange();
    }

    public ZuckerborgTurret(EntityType<? extends ZuckerborgTurret> type, Level level) {
        super(type, level);
        this.xpReward = 8;
        this.scanYaw = level.getRandom().nextFloat() * 360f;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, ZuckerwarsConfig.DEF_TURRET_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.ARMOR, 6.0)
            .add(Attributes.FOLLOW_RANGE, 128.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_HEAD_YAW, 0.0f);
        builder.define(DATA_HEAD_PITCH, 0.0f);
        builder.define(DATA_LOCKED, false);
        builder.define(DATA_FLASH, 0);
    }

    public float turretYaw() { return this.entityData.get(DATA_HEAD_YAW); }
    public float turretPitch() { return this.entityData.get(DATA_HEAD_PITCH); }
    public boolean isLocked() { return this.entityData.get(DATA_LOCKED); }
    public int fireFlash() { return this.entityData.get(DATA_FLASH); }

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected void pushEntities() {}

    @Override
    public boolean removeWhenFarAway(double distSqr) { return false; }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(0, mountedAirshipId != null ? 0 : Math.min(0, this.getDeltaMovement().y), 0);
        if (this.level().isClientSide()) return;

        // Sync max health from config if newly spawned
        double cfgHp = ZuckerwarsConfig.turretHealth();
        var maxAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxAttr != null && Math.abs(maxAttr.getBaseValue() - cfgHp) > 0.01) {
            maxAttr.setBaseValue(cfgHp);
            if (this.getHealth() > cfgHp) this.setHealth((float) cfgHp);
        }

        int flash = fireFlash();
        if (flash > 0) this.entityData.set(DATA_FLASH, flash - 1);
        if (fireCooldown > 0) fireCooldown--;

        double range = getEffectiveRange();
        LivingEntity target = acquireTarget(range);
        if (target != null) {
            Vec3 muzzle = this.getEyePosition();
            Vec3 aim = TurretBallistics.targetCenterOfMass(target);
            TurretBallistics.LaunchSolution sol = TurretBallistics.solve(muzzle, aim);
            if (sol != null) {
                this.entityData.set(DATA_LOCKED, true);
                scanYaw = Mth.approachDegrees(scanYaw, sol.yawDeg(), 18.0f);
                this.entityData.set(DATA_HEAD_YAW, scanYaw);
                this.entityData.set(DATA_HEAD_PITCH, sol.pitchDeg());
                this.setYRot(scanYaw);
                this.yHeadRot = scanYaw;
                this.yBodyRot = scanYaw;

                if (fireCooldown <= 0 && Math.abs(Mth.degreesDifference(scanYaw, sol.yawDeg())) < 20.0f) {
                    fireArrow(muzzle, sol);
                    fireCooldown = ZuckerwarsConfig.turretFireIntervalTicks();
                    this.entityData.set(DATA_FLASH, 6);
                }
                return;
            }
        }

        this.entityData.set(DATA_LOCKED, false);
        // Continuously scan 360 degrees
        scanYaw = Mth.wrapDegrees(scanYaw + 3.0f);
        this.entityData.set(DATA_HEAD_YAW, scanYaw);
        this.entityData.set(DATA_HEAD_PITCH, Mth.sin(this.tickCount * 0.05f) * 10.0f);
        this.setYRot(scanYaw);
        this.yHeadRot = scanYaw;
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        if (effect != null && effect.is(net.minecraft.world.effect.MobEffects.POISON)
                && com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.onZbGalleon(level(), mountedAirshipId)) {
            return false;
        }
        return super.canBeAffected(effect);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // update9 Step 2: Zuckerborg Turrets never deal damage to other Zuckerborg Turrets.
        if (source.getEntity() instanceof ZuckerborgTurret || source.getDirectEntity() instanceof ZuckerborgTurret) {
            return false;
        }
        if (com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.isProtectedDamage(level, mountedAirshipId, source)) {
            return false;
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.notifyHostOfAttack(level, mountedAirshipId, source, amount);
        return hurt;
    }

    /** Public so GameTests can verify targeting rules directly (update9 Step 2). */
    public boolean canTarget(LivingEntity e) {
        if (e == this || !e.isAlive() || e instanceof ZuckerborgTurret) return false;
        if (ZborgFaction.affiliated(e)) return false;
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator();
        return e instanceof Mob;
    }

    protected @Nullable LivingEntity acquireTarget(double range) {
        if (!(this.level() instanceof ServerLevel sl)) return null;
        AABB box = this.getBoundingBox().inflate(range);
        Vec3 muzzle = this.getEyePosition();
        LivingEntity best = null;
        double bestDist = range * range;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::canTarget)) {
            double d2 = e.distanceToSqr(muzzle);
            if (d2 > bestDist) continue;
            Vec3 aim = TurretBallistics.targetCenterOfMass(e);
            if (!inTargetingCone(muzzle, aim)) continue;
            if (!this.hasLineOfSight(e)) continue;
            if (TurretBallistics.solve(muzzle, aim) == null) continue;
            bestDist = d2;
            best = e;
        }
        return best;
    }

    /** Forward targeting cone in front of turret (x/yaw cone + +-90 deg vertical pitch). */
    protected boolean inTargetingCone(Vec3 eye, Vec3 targetPos) {
        Vec3 d = targetPos.subtract(eye);
        double horiz = Math.hypot(d.x, d.z);
        float pitch = (float) -(Mth.atan2(d.y, horiz) * (180.0 / Math.PI));
        if (Math.abs(pitch) > 90.0f) return false;
        if (isLocked()) return true;
        float targetYaw = (float) (Mth.atan2(d.z, d.x) * (180.0 / Math.PI)) - 90.0f;
        return Math.abs(Mth.degreesDifference(scanYaw, targetYaw)) <= 65.0f;
    }

    public @Nullable TurretLightningArrow fireArrowAt(Vec3 aimPos) {
        Vec3 muzzle = this.getEyePosition();
        TurretBallistics.LaunchSolution sol = TurretBallistics.solve(muzzle, aimPos);
        if (sol == null) return null;
        return fireArrow(muzzle, sol);
    }

    protected @Nullable TurretLightningArrow fireArrow(Vec3 muzzle, TurretBallistics.LaunchSolution sol) {
        if (!(this.level() instanceof ServerLevel sl)) return null;
        TurretLightningArrow arrow = new TurretLightningArrow(sl, this);
        arrow.setPos(muzzle.x, muzzle.y, muzzle.z);
        arrow.shoot(sol.vx(), sol.vy(), sol.vz(), (float) TurretBallistics.V0, 0.0f);
        sl.addFreshEntity(arrow);
        sl.playSound(null, this.getX(), this.getY() + 1.5, this.getZ(), SoundEvents.DISPENSER_LAUNCH, SoundSource.HOSTILE, 1.0f, 1.35f);
        sl.playSound(null, this.getX(), this.getY() + 1.5, this.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 0.35f, 1.9f);
        return arrow;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel sl, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(sl, source, recentlyHit);
        if (sl.getRandom().nextDouble() < ZuckerwarsConfig.turretBarrelDropChance()) {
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
