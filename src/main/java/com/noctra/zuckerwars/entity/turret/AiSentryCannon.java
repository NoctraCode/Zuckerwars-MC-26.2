package com.noctra.zuckerwars.entity.turret;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.block.turret.AiSentryCannonBlockEntity;
import com.noctra.zuckerwars.block.turret.SentryTurretMenu;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipMountableTurret;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.vfx.BossVfx;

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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;

/**
 * update11 Step 2: Craftable "AI Sentry Cannon" (4 blocks long x 2 blocks high).
 * - Default 250 HP, 118.5b range, 25 base damage (5x = 125 to Zuckerborg), 4s fire interval,
 *   2s shot charge-up, 5-block AOE explosion radius.
 * - Consumes Iron Blocks as ammunition from its dispenser-style 3x3 inventory.
 * - 4 selectable firing modes: 0 = Hostile Mobs (default), 1 = Other Players, 2 = Other Airships, 3 = Every Entity.
 * - Uses velocity-compensated ballistics (TurretBallistics.solveVelocityCompensated) factoring in arrow drop
 *   and SCU Airship: Galleon velocity when mounted on a hardpoint.
 * - Requires redstone signal or lever (or AirshipRedstoneBridge power when mounted).
 */
public class AiSentryCannon extends Mob implements GeoEntity, MenuProvider, AirshipMountableTurret {
    public static final int INV_SIZE = 9;
    public static final int MODE_HOSTILE = 0;
    public static final int MODE_OTHER_PLAYERS = 1;
    public static final int MODE_OTHER_AIRSHIPS = 2;
    public static final int MODE_EVERY_ENTITY = 3;
    public static final int MODE_COUNT = 4;

    private static final EntityDataAccessor<Float> DATA_AIM_YAW = SynchedEntityData.defineId(AiSentryCannon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH = SynchedEntityData.defineId(AiSentryCannon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(AiSentryCannon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_POWERED = SynchedEntityData.defineId(AiSentryCannon.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_CHARGE_TICKS = SynchedEntityData.defineId(AiSentryCannon.class, EntityDataSerializers.INT);

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.ai_sentry_cannon.idle");
    private static final RawAnimation ANIM_CHARGE = RawAnimation.begin().thenLoop("animation.ai_sentry_cannon.charge");
    private static final RawAnimation ANIM_FIRE = RawAnimation.begin().thenPlay("animation.ai_sentry_cannon.fire");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final SimpleContainer ammoInv = new SimpleContainer(INV_SIZE);
    private @Nullable UUID ownerUuid;
    private @Nullable BlockPos anchorPos;
    private @Nullable UUID mountedAirshipId;
    private int mountedHardpointIndex = -1;
    private float mountYawOffsetDeg = 0.0f;
    private boolean zuckerborgVariant = false;
    public boolean isZuckerborgVariant() { return zuckerborgVariant; }
    public void setZuckerborgVariant(boolean v) { this.zuckerborgVariant = v; if (v) setRedstonePowered(true); }
    public double getEffectiveRange() {
        // update16: cannons on the Zuckerborg Airship Galleon reach cannon_range (default 118)
        if (ZbGalleonWeapons.onZbGalleon(level(), mountedAirshipId)) return ZuckerwarsConfig.zbGalleonCannonRange();
        return zuckerborgVariant ? ZuckerwarsConfig.zbGalleonWeaponRange() : ZuckerwarsConfig.cannonRange();
    }
    private boolean zbGalleonCooldownInit = false;
    public int getFireCooldown() { return fireCooldown; }
    private static int cannonStagger(int slot) {
        int[] slots = com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity.MIDDLE_CANNON_SLOTS;
        for (int i = 0; i < slots.length; i++) if (slots[i] == slot) return i * 20;
        return 0;
    }
    private boolean airshipRedstonePowered = true;
    private final AirshipMountableTurret.PunchRemovalTracker punchRemoval = new AirshipMountableTurret.PunchRemovalTracker();
    private int fireCooldown = 0;
    private int chargeTicks = 0;
    private @Nullable UUID chargingTargetUuid;

    private final ContainerData menuData = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) {
                case 0 -> getFiringMode();
                case 1 -> countAmmo();
                case 2 -> isRedstonePowered() ? 1 : 0;
                case 3 -> 1; // 1 = iron block cannon ammo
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

    public AiSentryCannon(EntityType<? extends AiSentryCannon> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, ZuckerwarsConfig.DEF_CANNON_HEALTH)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.ARMOR, 8.0)
            .add(Attributes.FOLLOW_RANGE, 120.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_AIM_YAW, 0f);
        builder.define(DATA_AIM_PITCH, 0f);
        builder.define(DATA_MODE, MODE_HOSTILE);
        builder.define(DATA_POWERED, false);
        builder.define(DATA_CHARGE_TICKS, 0);
    }

    @Override protected void registerGoals() {}
    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity e) {}
    @Override public boolean removeWhenFarAway(double d) { return false; }

    public float getAimYaw() { return entityData.get(DATA_AIM_YAW); }
    public float getAimPitch() { return entityData.get(DATA_AIM_PITCH); }
    public int getFiringMode() { return entityData.get(DATA_MODE); }
    public void setFiringMode(int mode) { entityData.set(DATA_MODE, Math.floorMod(mode, MODE_COUNT)); }
    public void cycleFiringMode() { setFiringMode(getFiringMode() + 1); }
    public boolean isRedstonePowered() { return entityData.get(DATA_POWERED); }
    public void setRedstonePowered(boolean p) { entityData.set(DATA_POWERED, p); }
    public int getChargeTicks() { return entityData.get(DATA_CHARGE_TICKS); }

    public void setOwnerUuid(@Nullable UUID id) { this.ownerUuid = id; }
    public @Nullable UUID getOwnerUuid() { return ownerUuid; }
    public boolean isOwner(Player p) { return ownerUuid == null || ownerUuid.equals(p.getUUID()) || p.isCreative(); }
    public void setAnchorPos(@Nullable BlockPos pos) { this.anchorPos = pos; }
    public SimpleContainer getAmmoInventory() { return ammoInv; }

    @Override public void setMountedAirship(@Nullable UUID airshipId, int hardpointIndex) {
        this.mountedAirshipId = airshipId;
        this.mountedHardpointIndex = hardpointIndex;
    }
    @Override public @Nullable UUID getMountedAirshipId() { return mountedAirshipId; }
    @Override public int getMountedHardpointIndex() { return mountedHardpointIndex; }
    @Override public float getMountYawOffsetDeg() { return mountYawOffsetDeg; }
    @Override public void setMountYawOffsetDeg(float offsetDeg) { this.mountYawOffsetDeg = offsetDeg; }
    @Override public void setAirshipRedstonePowered(boolean powered) {
        this.airshipRedstonePowered = powered;
        setRedstonePowered(powered);
    }

    /** t56u: Remove Turret button (mounted turrets only): drops the turret item and its inventory in place. */
    public boolean removeFromAirshipDropInPlace(ServerLevel level) {
        return AirshipMountableTurret.removeMountedAndDropInPlace(level, this, mountedAirshipId, mountedHardpointIndex,
            new ItemStack(ModItems.AI_SENTRY_CANNON.get()), ammoInv);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!zuckerborgVariant && punchRemoval.onPunch(level, this, mountedAirshipId, mountedHardpointIndex, ownerUuid, source,
                new ItemStack(ModItems.AI_SENTRY_CANNON.get()), ammoInv)) {
            return false;
        }
        if (mountedAirshipId != null && !ZuckerwarsConfig.airshipTurretsTakeDamage()) {
            return false;
        }
        if (com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.isProtectedDamage(level, mountedAirshipId, source)) {
            return false;
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.notifyHostOfAttack(level, mountedAirshipId, source, amount);
        return hurt;
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        if (effect != null && effect.is(net.minecraft.world.effect.MobEffects.POISON)
                && com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.onZbGalleon(level(), mountedAirshipId)) {
            return false;
        }
        return super.canBeAffected(effect);
    }

    public int countAmmo() {
        if (zuckerborgVariant) return 999;
        if (anchorPos != null && level().getBlockEntity(anchorPos) instanceof AiSentryCannonBlockEntity be) {
            return be.countAmmo();
        }
        int total = 0;
        for (int i = 0; i < ammoInv.getContainerSize(); i++) {
            ItemStack st = ammoInv.getItem(i);
            if (st.is(Items.IRON_BLOCK)) total += st.getCount();
        }
        // t56u: mounted cannons also see the airship's Ammunition storage
        return total + com.noctra.zuckerwars.entity.airship.AirshipStorage.shipAmmoCount(level(), mountedAirshipId, Items.IRON_BLOCK);
    }

    public boolean consumeAmmo() {
        if (zuckerborgVariant) return true;
        if (anchorPos != null && level().getBlockEntity(anchorPos) instanceof AiSentryCannonBlockEntity be) {
            return be.consumeAmmo();
        }
        for (int i = 0; i < ammoInv.getContainerSize(); i++) {
            ItemStack st = ammoInv.getItem(i);
            if (st.is(Items.IRON_BLOCK) && !st.isEmpty()) {
                st.shrink(1);
                ammoInv.setChanged();
                return true;
            }
        }
        // t56u: own slots first, then the airship Ammunition storage
        return com.noctra.zuckerwars.entity.airship.AirshipStorage.takeShipAmmo(level(), mountedAirshipId, Items.IRON_BLOCK, 1) > 0;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (zuckerborgVariant) return InteractionResult.PASS;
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
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (!isOwner(player)) {
            if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.zuckerwars.sentry.not_owner"));
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer sp) {
            if (anchorPos != null && level().getBlockEntity(anchorPos) instanceof AiSentryCannonBlockEntity be) {
                sp.openMenu(be, buf -> {
                    buf.writeBoolean(true);
                    buf.writeBlockPos(anchorPos);
                    buf.writeInt(-1);
                });
            } else {
                sp.openMenu(this, buf -> {
                    buf.writeBoolean(false);
                    buf.writeBlockPos(BlockPos.ZERO);
                    buf.writeInt(getId());
                });
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.zuckerwars.ai_sentry_cannon");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SentryTurretMenu(id, inv, ammoInv, menuData, null, getId(), true);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;

        // Sync config max health
        double cfgHp = ZuckerwarsConfig.cannonHealth();
        var mh = getAttribute(Attributes.MAX_HEALTH);
        if (mh != null && Math.abs(mh.getBaseValue() - cfgHp) > 0.01) {
            float frac = getHealth() / Math.max(1f, getMaxHealth());
            mh.setBaseValue(cfgHp);
            setHealth(Math.max(1f, (float) (cfgHp * frac)));
        }

        if (anchorPos != null) {
            setDeltaMovement(Vec3.ZERO);
            setPos(anchorPos.getX() + 0.5, anchorPos.getY(), anchorPos.getZ() + 0.5);
            if (sl.getBlockEntity(anchorPos) instanceof AiSentryCannonBlockEntity be) {
                setFiringMode(be.getFiringMode());
                setRedstonePowered(be.isPowered());
            }
        } else if (mountedAirshipId != null) {
            setRedstonePowered(zuckerborgVariant || airshipRedstonePowered);
        }

        if (fireCooldown > 0) fireCooldown--;
        boolean onZb = ZbGalleonWeapons.onZbGalleon(sl, mountedAirshipId);
        if (onZb && !zbGalleonCooldownInit) {
            // update16: slight stagger so the 4 cannons do not all fire on the same tick; each then runs its own 16 s timer
            zbGalleonCooldownInit = true;
            fireCooldown = Math.max(fireCooldown, cannonStagger(mountedHardpointIndex));
        }

        if (mountedAirshipId != null) {
            Vec3 outDir = AirshipMountableTurret.getFixedOutwardDir(sl, mountedAirshipId, mountedHardpointIndex, mountYawOffsetDeg);
            if (outDir != null) {
                float fixedYaw = AirshipMountableTurret.dirToMinecraftYaw(outDir);
                entityData.set(DATA_AIM_YAW, fixedYaw);
                entityData.set(DATA_AIM_PITCH, 0f);
                setYRot(fixedYaw);
                setYHeadRot(fixedYaw);
            }
        }
        if (!isRedstonePowered() || countAmmo() <= 0) {
            chargeTicks = 0;
            chargingTargetUuid = null;
            entityData.set(DATA_CHARGE_TICKS, 0);
            if (mountedAirshipId == null) {
                entityData.set(DATA_AIM_YAW, Mth.wrapDegrees(getAimYaw() + 1.2f));
            }
            return;
        }

        Entity target = findBestTarget(sl);
        if (target == null) {
            chargeTicks = 0;
            chargingTargetUuid = null;
            entityData.set(DATA_CHARGE_TICKS, 0);
            if (mountedAirshipId == null) {
                entityData.set(DATA_AIM_YAW, Mth.wrapDegrees(getAimYaw() + 1.8f));
            }
            return;
        }

        Vec3 muzzle = getMuzzlePos();
        Vec3 vMuzzle = getInheritedVelocity(sl);
        Vec3 targetPos = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
        Vec3 vTarget = target.getDeltaMovement();

        TurretBallistics.CompensatedSolution sol = TurretBallistics.solveVelocityCompensated(muzzle, vMuzzle, targetPos, vTarget, TurretBallistics.V0);
        if (sol != null && mountedAirshipId == null) {
            entityData.set(DATA_AIM_YAW, sol.turretYawDeg());
            entityData.set(DATA_AIM_PITCH, sol.turretPitchDeg());
            setYRot(sol.turretYawDeg());
            setYHeadRot(sol.turretYawDeg());
        }

        if (fireCooldown > 0) {
            entityData.set(DATA_CHARGE_TICKS, 0);
            return;
        }

        // Charge-up phase (default 2 seconds = 40 ticks)
        int neededCharge = ZuckerwarsConfig.cannonChargeTimeTicks();
        if (chargingTargetUuid == null || !chargingTargetUuid.equals(target.getUUID())) {
            chargingTargetUuid = target.getUUID();
        }
        chargeTicks++;
        entityData.set(DATA_CHARGE_TICKS, chargeTicks);
        if (chargeTicks == 1) {
            sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.4f, 1.5f);
        }
        if (chargeTicks >= neededCharge && sol != null) {
            fireOrbAt(sl, target, muzzle, sol);
            chargeTicks = 0;
            entityData.set(DATA_CHARGE_TICKS, 0);
            fireCooldown = onZb
                ? Math.max(1, ZuckerwarsConfig.zbGalleonCannonCooldownTicks() - neededCharge)
                : ZuckerwarsConfig.cannonFireIntervalTicks();
        }
    }

    @Override
    public void triggerAirshipSalvo(Vec3 forwardWorldDir) {
        if (!(level() instanceof ServerLevel sl) || countAmmo() <= 0) return;
        Entity target = findBestTarget(sl);
        Vec3 muzzle = getMuzzlePos();
        if (target != null) {
            Vec3 targetPos = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
            var sol = TurretBallistics.solveVelocityCompensated(muzzle, getInheritedVelocity(sl), targetPos, target.getDeltaMovement(), TurretBallistics.V0);
            if (sol != null) {
                fireOrbAt(sl, target, muzzle, sol);
                fireCooldown = ZuckerwarsConfig.cannonFireIntervalTicks();
                return;
            }
        }
        // Manual broadside salvo straight ahead if no target locked
        if (consumeAmmo()) {
            PlasmaCannonOrb orb = ModEntities.PLASMA_CANNON_ORB.get().create(sl, EntitySpawnReason.MOB_SUMMONED);
            if (orb != null) {
                Vec3 dir = forwardWorldDir.normalize();
                Vec3 spawnPos = computeSafeSpawnPos(sl, muzzle, dir);
                orb.setPos(spawnPos);
                orb.configure(null, this, ZuckerwarsConfig.cannonDamage(), ZuckerwarsConfig.cannonZborgMultiplier(), ZuckerwarsConfig.cannonExplosionRadius());
                orb.setIgnoredSources(anchorPos, mountedAirshipId);
                Vec3 worldVel = dir.scale(TurretBallistics.V0).add(getInheritedVelocity(sl));
                TurretBallistics.applyWorldVelocity(orb, worldVel);
                sl.addFreshEntity(orb);
                triggerAnim("action", "fire");
                sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS, 1.8f, 1.3f);
            }
        }
    }

    public void fireOrbAt(ServerLevel sl, Entity target, Vec3 muzzle, TurretBallistics.CompensatedSolution sol) {
        if (!consumeAmmo()) return;
        PlasmaCannonOrb orb = ModEntities.PLASMA_CANNON_ORB.get().create(sl, EntitySpawnReason.MOB_SUMMONED);
        if (orb == null) return;
        Vec3 launchDir = sol.launchVec().lengthSqr() > 1e-8 ? sol.launchVec().normalize() : new Vec3(0, 0, 1);
        Vec3 spawnPos = computeSafeSpawnPos(sl, muzzle, launchDir);
        orb.setPos(spawnPos);
        orb.configure(target, this, ZuckerwarsConfig.cannonDamage(), ZuckerwarsConfig.cannonZborgMultiplier(), ZuckerwarsConfig.cannonExplosionRadius());
        orb.setIgnoredSources(anchorPos, mountedAirshipId);
        // Exact fully-charged arrow velocity (V0 = 3.0) with airship velocity compensation
        TurretBallistics.applyWorldVelocity(orb, sol.worldVel());
        sl.addFreshEntity(orb);
        triggerAnim("action", "fire");
        BossVfx.send(sl, VfxKind.IMPACT_FLASH, getId(), spawnPos, Vec3.ZERO, 3, 10, 1.8f);
        sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.6f, 1.35f);
        sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS, 1.4f, 1.5f);
    }

    /** Computes a spawn point along the barrel clear of the cannon hitbox without clipping into adjacent solid blocks. */
    private Vec3 computeSafeSpawnPos(ServerLevel sl, Vec3 muzzle, Vec3 dir) {
        Vec3 desired = muzzle.add(dir.scale(1.15));
        BlockHitResult hit = sl.clip(new ClipContext(muzzle, desired, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK && (anchorPos == null || !hit.getBlockPos().equals(anchorPos))) {
            Vec3 toHit = hit.getLocation().subtract(muzzle);
            double dist = Math.max(0.1, toHit.length() - 0.35);
            return muzzle.add(dir.scale(dist));
        }
        return desired;
    }

    /** Strict block line-of-sight check from muzzle to target so the cannon never aims through solid blocks. */
    public boolean hasLineOfSightTo(ServerLevel level, Entity target) {
        Vec3 muzzle = getMuzzlePos();
        Vec3 center = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
        if (isRayClear(level, muzzle, center)) return true;
        Vec3 eye = new Vec3(target.getX(), target.getY() + target.getEyeHeight(), target.getZ());
        return isRayClear(level, muzzle, eye);
    }

    private boolean isRayClear(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 start = from;
        for (int step = 0; step < 2; step++) {
            BlockHitResult hit = level.clip(new ClipContext(start, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hit.getType() == HitResult.Type.MISS) return true;
            if (anchorPos != null && hit.getBlockPos().equals(anchorPos)) {
                Vec3 dir = to.subtract(start);
                double len = dir.length();
                if (len <= 1.1) return true;
                start = hit.getLocation().add(dir.scale(0.35 / len));
                continue;
            }
            return false;
        }
        return false;
    }

    public Vec3 getMuzzlePos() {
        return new Vec3(getX(), getY() + 1.65, getZ());
    }

    public Vec3 getInheritedVelocity(ServerLevel level) {
        if (mountedAirshipId != null && level.getEntity(mountedAirshipId) instanceof AirshipEntity ship) {
            return ship.getHardpointWorldVelocity(mountedHardpointIndex);
        }
        return Vec3.ZERO;
    }

    public @Nullable Entity findBestTarget(ServerLevel level) {
        double range = getEffectiveRange();
        double rangeSqr = range * range;
        int mode = getFiringMode();
        AABB box = getBoundingBox().inflate(range);
        Entity best = null;
        double bestDist = Double.MAX_VALUE;

        boolean apAirships = mountedAirshipId != null && level.getEntity(mountedAirshipId) instanceof AirshipEntity host
            && host.isAutopilot() && host.wantsOtherAirshipTargets();
        boolean apControls = mountedAirshipId != null && level.getEntity(mountedAirshipId) instanceof AirshipEntity host2 && host2.isAutopilot();
        if (apAirships || (!apControls && (mode == MODE_OTHER_AIRSHIPS || mode == MODE_EVERY_ENTITY))) {
            List<AirshipEntity> ships = level.getEntitiesOfClass(AirshipEntity.class, box,
                s -> s.isAlive() && (mountedAirshipId == null || !s.getUUID().equals(mountedAirshipId)));
            for (AirshipEntity ship : ships) {
                double d = distanceToSqr(ship);
                if (d <= rangeSqr && d < bestDist && hasLineOfSightTo(level, ship)) {
                    bestDist = d;
                    best = ship;
                }
            }
            if (best != null && (apAirships || mode == MODE_OTHER_AIRSHIPS)) return best;
            if (best == null && !apAirships && mode == MODE_OTHER_AIRSHIPS) return null;
        }

        List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, box, e -> {
            Boolean apf = AirshipMountableTurret.autopilotFilter(level, mountedAirshipId, e);
            return apf != null ? apf : isValidLivingTarget(e, mode);
        });
        for (LivingEntity e : list) {
            double d = distanceToSqr(e);
            if (d <= rangeSqr && d < bestDist && hasLineOfSightTo(level, e)) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    public boolean isValidLivingTarget(LivingEntity e, int mode) {
        if (zuckerborgVariant) {
            if (e == this || !e.isAlive() || e.isSpectator()) return false;
            if (ZborgFaction.affiliated(e)) return false;
            if (e instanceof Player p) return !p.isCreative() && !p.isSpectator();
            return e instanceof Mob;
        }
        if (e == this || !e.isAlive() || e.isSpectator()) return false;
        if (e instanceof PortableSentryTurret || e instanceof HighVoltageSentryTurret || e instanceof AiSentryCannon) return false;
        if (e instanceof Player p) {
            if (p.isCreative() || p.isSpectator()) return false;
            if (ownerUuid != null && ownerUuid.equals(p.getUUID())) return false;
            return mode == MODE_OTHER_PLAYERS || mode == MODE_EVERY_ENTITY;
        }
        if (mode == MODE_OTHER_PLAYERS) return false;
        if (mode == MODE_EVERY_ENTITY) return true;
        // Default MODE_HOSTILE: hostile vanilla mobs + hostile Zuckerborg-affiliated entities
        return e instanceof Enemy || ZborgFaction.affiliated(e);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("FiringMode", getFiringMode());
        if (ownerUuid != null) out.putString("OwnerUuid", ownerUuid.toString());
        if (mountedAirshipId != null) out.putString("MountedAirship", mountedAirshipId.toString());
        out.putInt("MountedHardpoint", mountedHardpointIndex);
        out.putFloat("MountYawOffset", mountYawOffsetDeg);
        out.putBoolean("ZuckerborgVariant", zuckerborgVariant);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setFiringMode(in.getIntOr("FiringMode", MODE_HOSTILE));
        String ow = in.getStringOr("OwnerUuid", "");
        if (!ow.isEmpty()) { try { ownerUuid = UUID.fromString(ow); } catch (IllegalArgumentException ignored) {} }
        String ma = in.getStringOr("MountedAirship", "");
        if (!ma.isEmpty()) { try { mountedAirshipId = UUID.fromString(ma); } catch (IllegalArgumentException ignored) {} }
        mountedHardpointIndex = in.getIntOr("MountedHardpoint", -1);
        mountYawOffsetDeg = in.getFloatOr("MountYawOffset", 0.0f);
        zuckerborgVariant = in.getBooleanOr("ZuckerborgVariant", false);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>("main", 2, test -> {
            if (getChargeTicks() > 0) return test.setAndContinue(ANIM_CHARGE);
            return test.setAndContinue(ANIM_IDLE);
        }));
        controllers.add(new AnimationController<>("action", 0, test -> PlayState.STOP)
            .triggerableAnim("fire", ANIM_FIRE));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
