package com.noctra.zuckerwars.entity.turret;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.block.turret.HighVoltageSentryBlockEntity;
import com.noctra.zuckerwars.block.turret.PortableSentryBlock;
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
 * update10 (Step 2): Craftable High Voltage AI Sentry Turret.
 * Same 2-block-tall Tesla-coil dispenser turret model and 2-second, 1-block-thick, 4 DPS,
 * 20-block no-drop-off high-voltage particle stream with 3-block surface fan-out as the
 * Zuckerborg High Voltage Sentry Turret.
 * Placeable/pickable like a block, targeted by Zuckerborg mobs, powered by redstone/lever,
 * dispenser-style 3x3 Blaze Powder ammo inventory, and 3 selectable firing modes:
 *   0 = Hostile Mobs (default: hostile vanilla + hostile Zuckerborg-affiliated entities)
 *   1 = Other Players
 *   2 = Every Entity
 */
public class HighVoltageSentryTurret extends Mob implements MenuProvider, com.noctra.zuckerwars.entity.airship.AirshipMountableTurret {
    public static final int MODE_HOSTILE_MOBS = 0;
    public static final int MODE_OTHER_PLAYERS = 1;
    public static final int MODE_EVERY_ENTITY = 2;
    public static final int INV_SIZE = 9;

    public static final EntityDataAccessor<Float> DATA_HEAD_YAW = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> DATA_HEAD_PITCH = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> DATA_LOCKED = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> DATA_FIRING = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Float> DATA_STREAM_DIST = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Integer> DATA_HIT_FACE = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Boolean> DATA_POWERED = SynchedEntityData.defineId(HighVoltageSentryTurret.class, EntityDataSerializers.BOOLEAN);

    private @Nullable UUID ownerUuid;
    private @Nullable BlockPos homePos;
    private final SimpleContainer ammo = new SimpleContainer(INV_SIZE);
    private int streamTicksLeft;
    private int cooldownTicks;
    private float scanYaw;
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
    @Override public void triggerAirshipSalvo(Vec3 forwardWorldDir) { setPowered(true); }
    public void setOwnerUuid(@Nullable UUID id) { this.ownerUuid = id; }


    private final Map<UUID, Long> lastHitTick = new HashMap<>();

    private final ContainerData menuData = new ContainerData() {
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
        @Override public void set(int i, int v) {
            if (i == 0) setFiringMode(v);
        }
        @Override public int getCount() { return 6; }
    };

    public HighVoltageSentryTurret(EntityType<? extends HighVoltageSentryTurret> type, Level level) {
        super(type, level);
        this.scanYaw = level.getRandom().nextFloat() * 360.0f;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, ZuckerwarsConfig.DEF_HV_SENTRY_HEALTH)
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
        builder.define(DATA_MODE, MODE_HOSTILE_MOBS);
        builder.define(DATA_POWERED, false);
    }

    public float turretYaw() { return this.entityData.get(DATA_HEAD_YAW); }
    public float turretPitch() { return this.entityData.get(DATA_HEAD_PITCH); }
    public boolean isLocked() { return this.entityData.get(DATA_LOCKED); }
    public boolean isFiring() { return this.entityData.get(DATA_FIRING); }
    public float streamDistance() { return this.entityData.get(DATA_STREAM_DIST); }
    public int hitFaceIndex() { return this.entityData.get(DATA_HIT_FACE); }
    public int firingMode() { return this.entityData.get(DATA_MODE); }
    public boolean isPowered() { return this.entityData.get(DATA_POWERED); }
    public void setPowered(boolean powered) { this.entityData.set(DATA_POWERED, powered); }

    public void setFiringMode(int mode) {
        int clamped = (mode == MODE_OTHER_PLAYERS || mode == MODE_EVERY_ENTITY) ? mode : MODE_HOSTILE_MOBS;
        this.entityData.set(DATA_MODE, clamped);
    }

    public void cycleFiringMode() {
        int next = (firingMode() + 1) % 3;
        setFiringMode(next);
        HighVoltageSentryBlockEntity be = homeBe();
        if (be != null) be.setFiringMode(next);
    }

    public void setOwner(UUID uuid) { this.ownerUuid = uuid; }
    public @Nullable UUID ownerUuid() { return this.ownerUuid; }
    public void setHomePos(@Nullable BlockPos pos) { this.homePos = pos; }
    public @Nullable BlockPos homePos() { return this.homePos; }
    public boolean isOwner(Player p) { return ownerUuid == null || ownerUuid.equals(p.getUUID()) || p.isCreative(); }

    public @Nullable HighVoltageSentryBlockEntity homeBe() {
        if (homePos == null) return null;
        return this.level().getBlockEntity(homePos) instanceof HighVoltageSentryBlockEntity be ? be : null;
    }

    public SimpleContainer inventory() {
        HighVoltageSentryBlockEntity be = homeBe();
        return be != null ? be.inventory() : this.ammo;
    }

    public int countAmmo() {
        HighVoltageSentryBlockEntity be = homeBe();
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
        HighVoltageSentryBlockEntity be = homeBe();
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

    public void forceFireStream(float yawDeg, float pitchDeg, int durationTicks) {
        this.scanYaw = yawDeg;
        this.entityData.set(DATA_HEAD_YAW, yawDeg);
        this.entityData.set(DATA_HEAD_PITCH, Mth.clamp(pitchDeg, -90.0f, 90.0f));
        this.entityData.set(DATA_LOCKED, true);
        this.streamTicksLeft = durationTicks;
        this.cooldownTicks = 0;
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
        HighVoltageSentryBlockEntity be = homeBe();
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

    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double distSqr) { return false; }

    /** t61u: mounted HV turret engages another airship when the ship's autopilot "Target Other Airships" mode is on. */
    private boolean tickMountedAirshipTarget(double range, int ammoNeeded) {
        var ship = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.otherAirshipTarget(this.level(), mountedAirshipId, this, range);
        if (ship == null || !(this.level() instanceof ServerLevel sl)) return false;
        Vec3 pivot = this.position().add(0.0, 1.56, 0.0);
        Vec3 aim = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.airshipAimPoint(ship);
        if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.isWithinAimCone(this.level(), mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg, pivot, aim)) return false;
        if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.hasClearLineOfSight(sl, this, pivot, aim, homePos, mountedAirshipId)) return false;
        this.entityData.set(DATA_LOCKED, true);
        if (streamTicksLeft <= 0 && cooldownTicks <= 0 && consumeAmmo(ammoNeeded)) {
            streamTicksLeft = ZuckerwarsConfig.hvSentryStreamTicks();
        }
        if (streamTicksLeft > 0) {
            streamTicksLeft--;
            this.entityData.set(DATA_FIRING, true);
            if (this.tickCount % 20 == 0 || this.tickCount % 20 == 10) {
                ship.hurtServer(sl, sl.damageSources().indirectMagic(this, this), (float) (ZuckerwarsConfig.hvSentryDps() * 0.5));
            }
            if (streamTicksLeft <= 0) cooldownTicks = ZuckerwarsConfig.hvSentryCooldownTicks();
        }
        return true;
    }

    /** t56u: Remove Turret button (mounted turrets only): drops the turret item and its inventory in place. */
    public boolean removeFromAirshipDropInPlace(ServerLevel level) {
        return com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.removeMountedAndDropInPlace(level, this, mountedAirshipId, mountedHardpointIndex,
            new ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), this.ammo);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (punchRemoval.onPunch(level, this, mountedAirshipId, mountedHardpointIndex, ownerUuid, source,
                new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), this.ammo)) {
            return false;
        }
        if (mountedAirshipId != null && !ZuckerwarsConfig.airshipTurretsTakeDamage()) return false;
        if (source.getEntity() instanceof HighVoltageSentryTurret || source.getDirectEntity() instanceof HighVoltageSentryTurret) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    /** Public so GameTests can verify all 3 selectable firing modes directly. */
    public boolean canTarget(LivingEntity e) {
        Boolean apf = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.autopilotFilter(this.level(), mountedAirshipId, e);
        if (apf != null) return apf && e != this && e.isAlive();
        if (e == this || !e.isAlive() || e instanceof HighVoltageSentryTurret || e instanceof PortableSentryTurret) return false;
        int mode = firingMode();
        if (mode == MODE_OTHER_PLAYERS) {
            if (!(e instanceof Player p) || p.isCreative() || p.isSpectator()) return false;
            return ownerUuid == null || !ownerUuid.equals(p.getUUID());
        }
        if (mode == MODE_EVERY_ENTITY) {
            if (e instanceof Player p) {
                if (p.isCreative() || p.isSpectator()) return false;
                return ownerUuid == null || !ownerUuid.equals(p.getUUID());
            }
            return true;
        }
        // Default MODE_HOSTILE_MOBS: attack hostile vanilla mobs (Enemy) AND hostile Zuckerborg-affiliated entities.
        if (e instanceof Player) return false;
        if (ZborgFaction.isAffiliated(e)) return true;
        return e instanceof Enemy;
    }

    private int hvSoundTicker = 0;

    /** t51u: extra lightning crackles while firing at a target, and an electrical hum for players within 1 block. */
    private void tickElectricSounds(ServerLevel sl) {
        hvSoundTicker++;
        if (isFiring() && hvSoundTicker % 5 == 0) {
            sl.playSound(null, getX(), getY() + 1.4, getZ(), com.noctra.zuckerwars.registry.ModSounds.HV_TURRET_CRACKLE.get(),
                SoundSource.BLOCKS, 0.9f, 0.9f + this.random.nextFloat() * 0.3f);
        }
        if (hvSoundTicker % 36 == 0) {
            for (net.minecraft.server.level.ServerPlayer p : sl.players()) {
                if (p.distanceToSqr(this.getX(), this.getY() + 1.0, this.getZ()) <= 1.6 * 1.6 && p.distanceToSqr(this) <= 2.6) {
                    sl.playSound(null, getX(), getY() + 1.0, getZ(), com.noctra.zuckerwars.registry.ModSounds.HV_TURRET_HUM.get(),
                        SoundSource.BLOCKS, 0.7f, 1.0f);
                    break;
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(0, Math.min(0, this.getDeltaMovement().y), 0);
        if (!(this.level() instanceof ServerLevel sl)) return;
        tickElectricSounds((ServerLevel) this.level());

        if (homePos != null) {
            HighVoltageSentryBlockEntity be = homeBe();
            if (be == null) {
                this.discard();
                return;
            }
            this.setPos(homePos.getX() + 0.5, homePos.getY(), homePos.getZ() + 0.5);
            setPowered(PortableSentryBlock.hasPower(this.level(), homePos));
        } else if (mountedAirshipId == null) {
            setPowered(PortableSentryBlock.hasPower(this.level(), this.blockPosition()));
        }

        double cfgHp = ZuckerwarsConfig.hvSentryHealth();
        var maxAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxAttr != null && Math.abs(maxAttr.getBaseValue() - cfgHp) > 0.01) {
            maxAttr.setBaseValue(cfgHp);
            if (this.getHealth() > cfgHp) this.setHealth((float) cfgHp);
        }

        if (cooldownTicks > 0) cooldownTicks--;

        // Must be powered by redstone signal or lever to power on and fire
        if (!isPowered()) {
            streamTicksLeft = 0;
            this.entityData.set(DATA_LOCKED, false);
            this.entityData.set(DATA_FIRING, false);
            this.entityData.set(DATA_HIT_FACE, -1);
            this.entityData.set(DATA_HEAD_PITCH, 34.0f);
            return;
        }

        int ammoNeeded = ZuckerwarsConfig.hvSentryAmmoPerBurst();
        boolean hasAmmo = countAmmo() >= ammoNeeded;
        double range = ZuckerwarsConfig.hvSentryRange();
        LivingEntity target = (hasAmmo || streamTicksLeft > 0) ? acquireTarget(range) : null;

        if (mountedAirshipId != null && target == null && (hasAmmo || streamTicksLeft > 0)
                && tickMountedAirshipTarget(range, ammoNeeded)) return;

        if (mountedAirshipId != null) {
            Vec3 outDir = com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.getFixedOutwardDir(this.level(), mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg);
            float fixedYaw = outDir != null ? com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.dirToMinecraftYaw(outDir) : scanYaw;
            scanYaw = fixedYaw;
            this.setYRot(fixedYaw);
            this.yHeadRot = fixedYaw;
            this.yBodyRot = fixedYaw;
            if (target != null) {
                Vec3 pivot = this.position().add(0.0, 1.56, 0.0);
                Vec3 aim = TurretBallistics.targetCenterOfMass(target);
                Vec3 d = aim.subtract(pivot);
                double horiz = Math.hypot(d.x, d.z);
                float desiredYaw = (float) (Mth.atan2(d.z, d.x) * (180.0 / Math.PI)) - 90.0f;
                float desiredPitch = (float) Mth.clamp(-(Mth.atan2(d.y, horiz) * (180.0 / Math.PI)), -50.0, 50.0);
                this.entityData.set(DATA_LOCKED, true);
                this.entityData.set(DATA_HEAD_YAW, fixedYaw);
                this.entityData.set(DATA_HEAD_PITCH, 0.0f);
                if (streamTicksLeft <= 0 && cooldownTicks <= 0 && consumeAmmo(ammoNeeded)) {
                    // Temporarily orient stream trace toward target (within 50-deg cone) while mount stays fixed outward
                    this.entityData.set(DATA_HEAD_YAW, desiredYaw);
                    this.entityData.set(DATA_HEAD_PITCH, desiredPitch);
                    streamTicksLeft = ZuckerwarsConfig.hvSentryStreamTicks();
                }
            } else if (streamTicksLeft <= 0) {
                this.entityData.set(DATA_LOCKED, false);
                this.entityData.set(DATA_HEAD_YAW, fixedYaw);
                this.entityData.set(DATA_HEAD_PITCH, 0.0f);
            }
        } else if (target != null) {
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

            if (streamTicksLeft <= 0 && cooldownTicks <= 0
                    && Math.abs(Mth.degreesDifference(scanYaw, desiredYaw)) < 25.0f
                    && consumeAmmo(ammoNeeded)) {
                streamTicksLeft = ZuckerwarsConfig.hvSentryStreamTicks();
            }
        } else if (streamTicksLeft <= 0) {
            this.entityData.set(DATA_LOCKED, false);
            scanYaw = Mth.wrapDegrees(scanYaw + (hasAmmo ? 3.0f : 0.6f));
            this.entityData.set(DATA_HEAD_YAW, scanYaw);
            this.entityData.set(DATA_HEAD_PITCH, hasAmmo ? Mth.sin(this.tickCount * 0.05f) * 10.0f : 22.0f);
            this.setYRot(scanYaw);
            this.yHeadRot = scanYaw;
        }

        if (streamTicksLeft > 0) {
            streamTicksLeft--;
            this.entityData.set(DATA_FIRING, true);
            HighVoltageStreamLogic.StreamTrace trace = HighVoltageStreamLogic.trace(sl, this, turretYaw(), turretPitch(), range);
            this.entityData.set(DATA_STREAM_DIST, (float) trace.distance());
            this.entityData.set(DATA_HIT_FACE, trace.hitBlock() && trace.hitFace() != null ? trace.hitFace().get3DDataValue() : -1);

            HighVoltageStreamLogic.applyStreamDamage(sl, this, trace, ZuckerwarsConfig.hvSentryDps(), this::canTarget, lastHitTick);

            if ((this.tickCount % 6) == 0) {
                sl.playSound(null, this.getX(), this.getY() + 1.56, this.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.35f, 1.95f);
            }
            if (streamTicksLeft <= 0) {
                cooldownTicks = ZuckerwarsConfig.hvSentryCooldownTicks();
            }
        } else {
            this.entityData.set(DATA_FIRING, false);
            this.entityData.set(DATA_HIT_FACE, -1);
        }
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
            Vec3 d = aim.subtract(pivot);
            float pitch = (float) -(Mth.atan2(d.y, Math.hypot(d.x, d.z)) * (180.0 / Math.PI));
            if (Math.abs(pitch) > 90.0f) continue;
            if (mountedAirshipId != null) {
                if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.isWithinAimCone(this.level(), mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg, pivot, aim)) continue;
            } else if (!isLocked()) {
                float targetYaw = (float) (Mth.atan2(d.z, d.x) * (180.0 / Math.PI)) - 90.0f;
                if (Math.abs(Mth.degreesDifference(scanYaw, targetYaw)) > 90.0f) continue;
            }
            if (!com.noctra.zuckerwars.entity.airship.AirshipMountableTurret.hasClearLineOfSight(sl, this, pivot, aim, homePos, mountedAirshipId)) continue;
            bestDist = d2;
            best = e;
        }
        return best;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel sl, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(sl, source, recentlyHit);
        HighVoltageSentryBlockEntity be = homeBe();
        if (be != null) {
            be.onLinkedTurretKilled();
            return;
        }
        Containers.dropContents(sl, this.blockPosition(), this.ammo);
        this.spawnAtLocation(sl, new ItemStack(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()));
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
        return Component.translatable("entity.zuckerwars.high_voltage_ai_sentry_turret");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SentryTurretMenu(id, inv, this.ammo, this.menuData, null, this.getId());
    }
}
