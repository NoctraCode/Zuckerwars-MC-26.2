package com.noctra.zuckerwars.entity.turret;

import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.block.turret.PortableSentryBlock;
import com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity;
import com.noctra.zuckerwars.block.turret.SentryTurretMenu;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * update8 (Step 7) + fix Step 6: Portable AI Sentry Turret entity (normally linked to a PortableSentryBlock).
 * - Default mode (0): attacks hostile vanilla mobs (Enemy) and hostile Zuckerborg-affiliated entities (ZborgFaction.isAffiliated).
 * - Selectable mode (1): attacks other players (never its owner).
 * - Requires a redstone signal or lever (powered = true) to power on and fire.
 * - Right-click opens its Dispenser-style 3x3 Blaze Powder inventory.
 * - Still a Mob so Zuckerborg mobs target and damage it; when destroyed, breaks its block and drops loot.
 */
public class PortableSentryTurret extends Mob implements MenuProvider, com.noctra.zuckerwars.entity.airship.AirshipMountableTurret {
    public static final int MODE_HOSTILE_MOBS = 0;
    public static final int MODE_OTHER_PLAYERS = 1;
    public static final int INV_SIZE = 9;

    public static final EntityDataAccessor<Float> DATA_HEAD_YAW = SynchedEntityData.defineId(PortableSentryTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> DATA_HEAD_PITCH = SynchedEntityData.defineId(PortableSentryTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> DATA_LOCKED = SynchedEntityData.defineId(PortableSentryTurret.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Integer> DATA_FLASH = SynchedEntityData.defineId(PortableSentryTurret.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(PortableSentryTurret.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Boolean> DATA_POWERED = SynchedEntityData.defineId(PortableSentryTurret.class, EntityDataSerializers.BOOLEAN);

    private @Nullable UUID ownerUuid;
    private @Nullable UUID mountedAirshipId;
    private final com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.PunchRemovalTracker punchRemoval = new com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.PunchRemovalTracker();
    private int mountedHardpointIndex = -1;
    private float mountYawOffsetDeg = 0.0f;

    @Override public void setMountedAirship(@Nullable UUID airshipId, int hardpointIndex) { this.mountedAirshipId = airshipId; this.mountedHardpointIndex = hardpointIndex; }
    @Override public @Nullable UUID getMountedAirshipId() { return mountedAirshipId; }
    @Override public int getMountedHardpointIndex() { return mountedHardpointIndex; }
    @Override public float getMountYawOffsetDeg() { return mountYawOffsetDeg; }
    @Override public void setMountYawOffsetDeg(float offsetDeg) { this.mountYawOffsetDeg = offsetDeg; }
    @Override public void setAirshipRedstonePowered(boolean powered) { setPowered(powered); }
    public void setOwnerUuid(@Nullable UUID id) { this.ownerUuid = id; }

    @Override
    public void triggerAirshipSalvo(Vec3 forwardWorldDir) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        int ammoNeeded = ZuckerwarsConfig.sentryAmmoPerShot();
        if (countAmmo() < ammoNeeded) return;
        Vec3 muzzle = this.getEyePosition();
        Vec3 vMuzzle = getAirshipVelocity((ServerLevel) this.level());
        LivingEntity target = acquireTarget(ZuckerwarsConfig.sentryRange());
        if (target != null) {
            var csol = TurretBallistics.solveVelocityCompensated(muzzle, vMuzzle, TurretBallistics.targetCenterOfMass(target), target.getDeltaMovement());
            if (csol != null && consumeAmmo(ammoNeeded)) {
                fireCompensatedArrow(muzzle, csol);
                return;
            }
        }
        if (consumeAmmo(ammoNeeded)) {
            TurretLightningArrow arrow = new TurretLightningArrow(sl, this);
            arrow.setPos(muzzle);
            TurretBallistics.applyWorldVelocity(arrow, forwardWorldDir.normalize().scale(TurretBallistics.V0).add(vMuzzle));
            sl.addFreshEntity(arrow);
            this.entityData.set(DATA_FLASH, 5);
        }
    }

    private Vec3 getAirshipVelocity(ServerLevel sl) {
        if (mountedAirshipId != null && sl.getEntity(mountedAirshipId) instanceof com.noctra.zuckerwars.entity.airship.AirshipEntity ship) {
            return ship.getHardpointWorldVelocity(mountedHardpointIndex);
        }
        return Vec3.ZERO;
    }

    private void fireCompensatedArrow(Vec3 muzzle, TurretBallistics.CompensatedSolution sol) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        TurretLightningArrow arrow = new TurretLightningArrow(sl, this);
        arrow.setPos(muzzle);
        arrow.setBaseDamage(2.0 * ZuckerwarsConfig.sentryDamageMultiplier());
        TurretBallistics.applyWorldVelocity(arrow, sol.worldVel());
        sl.addFreshEntity(arrow);
        this.entityData.set(DATA_FLASH, 5);
        sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, net.minecraft.sounds.SoundEvents.ARROW_SHOOT, net.minecraft.sounds.SoundSource.BLOCKS, 1.0f, 1.15f);
    }
    private @Nullable BlockPos homePos;
    private int fireCooldown;
    private float scanYaw;
    /** update9 Step 1: adaptive upward aim boost (in extra dy/dist) when long-range (>25 block) shots fall short. */
    public final SimpleContainer ammo = new SimpleContainer(INV_SIZE) {
        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return stack.is(Items.BLAZE_POWDER);
        }
    };

    public final ContainerData menuData = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) {
                case 0 -> firingMode();
                case 1 -> countAmmo();
                case 2 -> isPowered() ? 1 : 0;
                case 3 -> 0;
                case 4 -> mountedAirshipId != null ? 1 : 0;
                case 5 -> Math.round(mountYawOffsetDeg);
                default -> 0;
            };
        }
        @Override public void set(int i, int v) { if (i == 0) setFiringMode(v); }
        @Override public int getCount() { return 6; }
    };

    public PortableSentryTurret(EntityType<? extends PortableSentryTurret> type, Level level) {
        super(type, level);
        this.scanYaw = level.getRandom().nextFloat() * 360f;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, ZuckerwarsConfig.DEF_SENTRY_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.ARMOR, 6.0)
            .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_HEAD_YAW, 0.0f);
        builder.define(DATA_HEAD_PITCH, 30.0f);
        builder.define(DATA_LOCKED, false);
        builder.define(DATA_FLASH, 0);
        builder.define(DATA_MODE, MODE_HOSTILE_MOBS);
        builder.define(DATA_POWERED, false);
    }

    public float turretYaw() { return this.entityData.get(DATA_HEAD_YAW); }
    public float turretPitch() { return this.entityData.get(DATA_HEAD_PITCH); }
    public boolean isLocked() { return this.entityData.get(DATA_LOCKED); }
    public int fireFlash() { return this.entityData.get(DATA_FLASH); }
    public int firingMode() { return this.entityData.get(DATA_MODE); }
    public boolean isPowered() { return this.entityData.get(DATA_POWERED); }
    public void setPowered(boolean p) { this.entityData.set(DATA_POWERED, p); }
    public void setFiringMode(int mode) { this.entityData.set(DATA_MODE, mode == MODE_OTHER_PLAYERS ? MODE_OTHER_PLAYERS : MODE_HOSTILE_MOBS); }
    public void toggleFiringMode() { setFiringMode(firingMode() == MODE_HOSTILE_MOBS ? MODE_OTHER_PLAYERS : MODE_HOSTILE_MOBS); }

    public void setOwner(@Nullable UUID uuid) { this.ownerUuid = uuid; }
    public @Nullable UUID owner() { return ownerUuid; }
    public boolean isOwner(Player p) { return ownerUuid == null || ownerUuid.equals(p.getUUID()); }

    public void setHomePos(@Nullable BlockPos pos) { this.homePos = pos == null ? null : pos.immutable(); }
    public @Nullable BlockPos homePos() { return homePos; }

    private @Nullable PortableSentryBlockEntity homeBe() {
        if (homePos == null) return null;
        return this.level().getBlockEntity(homePos) instanceof PortableSentryBlockEntity be ? be : null;
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double distSqr) { return false; }

    public int countAmmo() {
        PortableSentryBlockEntity be = homeBe();
        if (be != null) return be.countAmmo();
        int total = 0;
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            ItemStack st = ammo.getItem(i);
            if (st.is(Items.BLAZE_POWDER)) total += st.getCount();
        }
        // t56u: mounted turrets also see the airship's Ammunition storage
        return total + com.noctra.zuckerwars.entity.airship.AirshipStorage.shipAmmoCount(level(), mountedAirshipId, Items.BLAZE_POWDER);
    }

    public boolean consumeAmmo(int needed) {
        PortableSentryBlockEntity be = homeBe();
        if (be != null) return be.consumeAmmo(needed);
        if (needed <= 0) return true;
        if (countAmmo() < needed) return false;
        int rem = needed;
        // t56u: the turret's own ammo slots are used first, then the airship Ammunition storage
        for (int i = 0; i < ammo.getContainerSize() && rem > 0; i++) {
            ItemStack st = ammo.getItem(i);
            if (!st.is(Items.BLAZE_POWDER)) continue;
            int take = Math.min(rem, st.getCount());
            st.shrink(take);
            rem -= take;
        }
        ammo.setChanged();
        if (rem > 0) {
            rem -= com.noctra.zuckerwars.entity.airship.AirshipStorage.takeShipAmmo(level(), mountedAirshipId, Items.BLAZE_POWDER, rem);
        }
        return rem <= 0;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        // t51u Step 5: a hardpoint turret's inventory opens for any player standing next to it (within 4.5 blocks)
        if (mountedAirshipId != null) {
            if (this.level().isClientSide()) return InteractionResult.SUCCESS;
            if (player.distanceToSqr(this) > 4.5 * 4.5) {
                if (player instanceof net.minecraft.server.level.ServerPlayer sp0) sp0.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Stand next to the turret to open its inventory"));
                return InteractionResult.FAIL;
            }
            if (player instanceof net.minecraft.server.level.ServerPlayer sp1) {
                sp1.openMenu(this, buf -> {
                    buf.writeBoolean(false);
                    buf.writeBlockPos(net.minecraft.core.BlockPos.ZERO);
                    buf.writeInt(this.getId());
                });
            }
            return InteractionResult.SUCCESS;
        }
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (this.level().isClientSide()) return InteractionResult.SUCCESS;
        PortableSentryBlockEntity be = homeBe();
        if (be != null) {
            if (!be.isOwner(player)) {
                if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.zuckerwars.sentry.not_owner"));
                return InteractionResult.FAIL;
            }
            if (player instanceof ServerPlayer sp) {
                BlockPos hp = this.homePos;
                sp.openMenu(be, buf -> {
                    buf.writeBoolean(true);
                    buf.writeBlockPos(hp);
                    buf.writeInt(-1);
                });
            }
            return InteractionResult.SUCCESS;
        }
        if (!isOwner(player)) {
            if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.zuckerwars.sentry.not_owner"));
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer sp) {
            sp.openMenu(this, buf -> {
                buf.writeBoolean(false);
                buf.writeBlockPos(BlockPos.ZERO);
                buf.writeInt(this.getId());
            });
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(0, Math.min(0, this.getDeltaMovement().y), 0);
        if (this.level().isClientSide()) return;

        if (homePos != null) {
            PortableSentryBlockEntity be = homeBe();
            if (be == null) {
                this.discard();
                return;
            }
            // Keep turret anchored cleanly on its block
            this.setPos(homePos.getX() + 0.5, homePos.getY(), homePos.getZ() + 0.5);
            setPowered(PortableSentryBlock.hasPower(this.level(), homePos));
        } else if (mountedAirshipId == null) {
            setPowered(PortableSentryBlock.hasPower(this.level(), this.blockPosition()));
        }

        double cfgHp = ZuckerwarsConfig.sentryHealth();
        var maxAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxAttr != null && Math.abs(maxAttr.getBaseValue() - cfgHp) > 0.01) {
            maxAttr.setBaseValue(cfgHp);
            if (this.getHealth() > cfgHp) this.setHealth((float) cfgHp);
        }

        int flash = fireFlash();
        if (flash > 0) this.entityData.set(DATA_FLASH, flash - 1);
        if (fireCooldown > 0) fireCooldown--;

        // Step 6: Must be powered by a redstone signal or lever to power on and fire!
        if (!isPowered()) {
            this.entityData.set(DATA_LOCKED, false);
            this.entityData.set(DATA_HEAD_PITCH, 34.0f);
            return;
        }

        int ammoNeeded = ZuckerwarsConfig.sentryAmmoPerShot();
        boolean hasAmmo = countAmmo() >= ammoNeeded;
        double range = ZuckerwarsConfig.sentryRange();
        LivingEntity target = hasAmmo ? acquireTarget(range) : null;

        if (mountedAirshipId != null && target == null && hasAmmo && tickMountedAirshipTarget(range, ammoNeeded)) return;

        if (mountedAirshipId != null) {
            Vec3 outDir = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.getFixedOutwardDir(this.level(), mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg);
            if (outDir != null) {
                float fixedYaw = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.dirToMinecraftYaw(outDir);
                scanYaw = fixedYaw;
                this.entityData.set(DATA_HEAD_YAW, fixedYaw);
                this.entityData.set(DATA_HEAD_PITCH, 0.0f);
                this.setYRot(fixedYaw);
                this.yHeadRot = fixedYaw;
                this.yBodyRot = fixedYaw;
            }
            if (target != null) {
                Vec3 muzzle = this.getEyePosition();
                Vec3 aim = TurretBallistics.targetCenterOfMass(target);
                Vec3 vMuzzle = getAirshipVelocity((ServerLevel) this.level());
                TurretBallistics.CompensatedSolution csol = TurretBallistics.solveVelocityCompensated(muzzle, vMuzzle, aim, target.getDeltaMovement());
                if (csol != null
                        && com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.isWithinAimCone(this.level(), mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg, muzzle, aim)
                        && com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.hasClearLineOfSight((ServerLevel) this.level(), this, muzzle, aim, homePos, mountedAirshipId)) {
                    this.entityData.set(DATA_LOCKED, true);
                    if (fireCooldown <= 0 && consumeAmmo(ammoNeeded)) {
                        fireCompensatedArrow(muzzle, csol);
                        fireCooldown = ZuckerwarsConfig.sentryFireIntervalTicks();
                    }
                    return;
                }
            }
            this.entityData.set(DATA_LOCKED, false);
            return;
        }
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

                if (fireCooldown <= 0 && Math.abs(Mth.degreesDifference(scanYaw, sol.yawDeg())) < 20.0f && consumeAmmo(ammoNeeded)) {
                    fireArrow(muzzle, sol);
                    fireCooldown = ZuckerwarsConfig.sentryFireIntervalTicks();
                    this.entityData.set(DATA_FLASH, 6);
                }
                return;
            }
        }
        {
            this.entityData.set(DATA_LOCKED, false);
            scanYaw = Mth.wrapDegrees(scanYaw + (hasAmmo ? 3.0f : 0.6f));
            this.entityData.set(DATA_HEAD_YAW, scanYaw);
            this.entityData.set(DATA_HEAD_PITCH, hasAmmo ? Mth.sin(this.tickCount * 0.05f) * 10.0f : 22.0f);
            this.setYRot(scanYaw);
            this.yHeadRot = scanYaw;
        }
    }

    /** Public so GameTests can verify targeting rules directly. */
    public boolean canTarget(LivingEntity e) {
        Boolean apf = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.autopilotFilter(this.level(), mountedAirshipId, e);
        if (apf != null) return apf && e != this && e.isAlive();
        if (e == this || !e.isAlive() || e instanceof PortableSentryTurret) return false;
        if (firingMode() == MODE_OTHER_PLAYERS) {
            if (!(e instanceof Player p) || p.isCreative() || p.isSpectator()) return false;
            return ownerUuid == null || !ownerUuid.equals(p.getUUID());
        }
        // Default MODE_HOSTILE_MOBS (update9 Step 1): attack hostile vanilla mobs (Enemy) AND ALL Zuckerborg-affiliated entities.
        if (e instanceof Player) return false;
        if (ZborgFaction.isAffiliated(e)) return true;
        return e instanceof Enemy;
    }

    protected @Nullable LivingEntity acquireTarget(double range) {
        if (!(this.level() instanceof ServerLevel sl)) return null;
        AABB box = this.getBoundingBox().inflate(range);
        Vec3 eye = this.getEyePosition();
        LivingEntity best = null;
        double bestDist = range * range;

        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::canTarget)) {
            double d2 = e.distanceToSqr(eye);
            if (d2 > bestDist) continue;
            Vec3 d = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            float pitch = (float) -(Mth.atan2(d.y, Math.hypot(d.x, d.z)) * (180.0 / Math.PI));
            if (Math.abs(pitch) > 90.0f) continue;
            Vec3 aimPos = TurretBallistics.targetCenterOfMass(e);
            if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.isWithinAimCone(this.level(), mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg, eye, aimPos)) continue;
            if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.hasClearLineOfSight(sl, this, eye, aimPos, homePos, mountedAirshipId)) continue;
            if (TurretBallistics.solve(eye, aimPos) == null) continue;
            bestDist = d2;
            best = e;
        }
        return best;
    }

    /** t61u: mounted turret engages another airship when the ship's autopilot "Target Other Airships" mode is on. */
    private boolean tickMountedAirshipTarget(double range, int ammoNeeded) {
        var ship = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.otherAirshipTarget(this.level(), mountedAirshipId, this, range);
        if (ship == null || !(this.level() instanceof ServerLevel sl)) return false;
        Vec3 muzzle = this.getEyePosition();
        Vec3 aim = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.airshipAimPoint(ship);
        if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.isWithinAimCone(this.level(), mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg, muzzle, aim)) return false;
        if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.hasClearLineOfSight(sl, this, muzzle, aim, homePos, mountedAirshipId)) return false;
        var csol = TurretBallistics.solveVelocityCompensated(muzzle, getAirshipVelocity(sl), aim, ship.getDeltaMovement());
        if (csol == null) return false;
        this.entityData.set(DATA_LOCKED, true);
        if (fireCooldown <= 0 && consumeAmmo(ammoNeeded)) {
            fireCompensatedArrow(muzzle, csol);
            fireCooldown = ZuckerwarsConfig.sentryFireIntervalTicks();
        }
        return true;
    }

    /** t56u: Remove Turret button (mounted turrets only): drops the turret item and its inventory in place. */
    public boolean removeFromAirshipDropInPlace(ServerLevel level) {
        return com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.removeMountedAndDropInPlace(level, this, mountedAirshipId, mountedHardpointIndex,
            new ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), this.ammo);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (punchRemoval.onPunch(level, this, mountedAirshipId, mountedHardpointIndex, ownerUuid, source,
                new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), this.ammo)) {
            return false;
        }
        if (mountedAirshipId != null && !ZuckerwarsConfig.airshipTurretsTakeDamage()) return false;
        // update9 Step 1: Portable AI Sentry Turrets cannot deal damage to other Portable AI Sentry Turrets.
        if (source.getEntity() instanceof PortableSentryTurret || source.getDirectEntity() instanceof PortableSentryTurret) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    public @Nullable TurretLightningArrow fireArrowAt(LivingEntity target, Vec3 aimPos) {
        Vec3 muzzle = this.getEyePosition();
        TurretBallistics.LaunchSolution sol = TurretBallistics.solve(muzzle, aimPos);
        if (sol == null) return null;
        return fireArrow(muzzle, sol);
    }

    protected @Nullable TurretLightningArrow fireArrow(Vec3 muzzle, TurretBallistics.LaunchSolution sol) {
        if (!(this.level() instanceof ServerLevel sl)) return null;
        TurretLightningArrow arrow = new TurretLightningArrow(sl, this);
        arrow.setBaseDamage(3.0 * ZuckerwarsConfig.sentryDamageMultiplier());
        arrow.setPos(muzzle.x, muzzle.y, muzzle.z);
        arrow.shoot(sol.vx(), sol.vy(), sol.vz(), (float) TurretBallistics.V0, 0.0f);
        sl.addFreshEntity(arrow);
        sl.playSound(null, this.getX(), this.getY() + 1.5, this.getZ(), SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1.0f, 1.5f);
        sl.playSound(null, this.getX(), this.getY() + 1.5, this.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.3f, 2.0f);
        return arrow;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel sl, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(sl, source, recentlyHit);
        PortableSentryBlockEntity be = homeBe();
        if (be != null) {
            // Destroy the block, which drops the block item + ammo contents without double-dropping
            be.onLinkedTurretKilled();
            return;
        }
        Containers.dropContents(sl, this.blockPosition(), this.ammo);
        this.spawnAtLocation(sl, new ItemStack(ModItems.PORTABLE_AI_SENTRY_TURRET.get()));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (ownerUuid != null) out.putString("Owner", ownerUuid.toString());
        if (homePos != null) out.putLong("HomePos", homePos.asLong());
        out.putInt("FiringMode", firingMode());
        if (mountedAirshipId != null) out.putString("MountedAirship", mountedAirshipId.toString());
        out.putInt("MountedHardpoint", mountedHardpointIndex);
        out.putFloat("MountYawOffset", mountYawOffsetDeg);
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            ItemStack st = ammo.getItem(i);
            out.putInt("Ammo_" + i, st.is(Items.BLAZE_POWDER) ? st.getCount() : 0);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        Optional<String> own = in.getString("Owner");
        if (own.isPresent() && !own.get().isEmpty()) {
            try { ownerUuid = UUID.fromString(own.get()); } catch (IllegalArgumentException ignored) {}
        }
        long hp = in.getLongOr("HomePos", Long.MIN_VALUE);
        if (hp != Long.MIN_VALUE) homePos = BlockPos.of(hp);
        setFiringMode(in.getIntOr("FiringMode", MODE_HOSTILE_MOBS));
        in.getString("MountedAirship").ifPresent(s -> { if (!s.isEmpty()) try { mountedAirshipId = UUID.fromString(s); } catch (IllegalArgumentException ignored) {} });
        mountedHardpointIndex = in.getIntOr("MountedHardpoint", -1);
        mountYawOffsetDeg = in.getFloatOr("MountYawOffset", 0.0f);
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            int cnt = in.getIntOr("Ammo_" + i, 0);
            ammo.setItem(i, cnt > 0 ? new ItemStack(Items.BLAZE_POWDER, Math.min(64, cnt)) : ItemStack.EMPTY);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("entity.zuckerwars.portable_ai_sentry_turret");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SentryTurretMenu(id, inv, this.ammo, this.menuData, null, this.getId());
    }
}
