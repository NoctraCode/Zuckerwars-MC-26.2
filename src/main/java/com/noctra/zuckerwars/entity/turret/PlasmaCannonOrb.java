package com.noctra.zuckerwars.entity.turret;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipPartEntity;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * update11 Step 2 (fixes): Blue Plasma Lightning Orb fired by AI Sentry Cannon.
 * - Uses exact vanilla arrow dimensions (0.5 x 0.5, eyeHeight 0.13) and fully-charged-arrow
 *   discrete tick physics (V0 = 3.0, DRAG = 0.99, GRAVITY = 0.05) solved via
 *   TurretBallistics.solveVelocityCompensated (including airship velocity compensation).
 * - Never collides with or damages its firing cannon, its cannon anchor block, or its own airship.
 * - Explodes in an AOE on impact (default radius 5 blocks, default 25 damage, 5x = 125 damage to
 *   Zuckerborg-affiliated entities) with Iris-hooked blue plasma lightning orb VFX.
 */
public class PlasmaCannonOrb extends Projectile {
    private static final EntityDataAccessor<Float> DATA_RADIUS = SynchedEntityData.defineId(PlasmaCannonOrb.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ID = SynchedEntityData.defineId(PlasmaCannonOrb.class, EntityDataSerializers.INT);

    private @Nullable UUID targetUuid;
    private @Nullable UUID ownerTurretUuid;
    private @Nullable BlockPos ignoredAnchorPos;
    private @Nullable UUID ignoredAirshipUuid;
    private double baseDamage = ZuckerwarsConfig.DEF_CANNON_DAMAGE;
    private double zborgMult = ZuckerwarsConfig.DEF_CANNON_ZBORG_MULT;
    private double explosionRadius = ZuckerwarsConfig.DEF_CANNON_EXPLOSION_RADIUS;
    private int lifeTicks = 0;

    public PlasmaCannonOrb(EntityType<? extends PlasmaCannonOrb> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public void configure(@Nullable Entity target, @Nullable Entity ownerTurret,
                          double baseDamage, double zborgMult, double explosionRadius) {
        this.targetUuid = target != null ? target.getUUID() : null;
        this.ownerTurretUuid = ownerTurret != null ? ownerTurret.getUUID() : null;
        this.baseDamage = baseDamage;
        this.zborgMult = zborgMult;
        this.explosionRadius = explosionRadius;
        this.entityData.set(DATA_RADIUS, (float) explosionRadius);
        this.entityData.set(DATA_OWNER_ID, ownerTurret != null ? ownerTurret.getId() : -1);
        if (ownerTurret != null) this.setOwner(ownerTurret);
    }

    public void setIgnoredSources(@Nullable BlockPos anchorPos, @Nullable UUID airshipUuid) {
        this.ignoredAnchorPos = anchorPos;
        this.ignoredAirshipUuid = airshipUuid;
    }

    public float getExplosionRadius() {
        return entityData.get(DATA_RADIUS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_RADIUS, (float) ZuckerwarsConfig.DEF_CANNON_EXPLOSION_RADIUS);
        builder.define(DATA_OWNER_ID, -1);
    }

    @Override
    public void tick() {
        super.tick();
        lifeTicks++;
        if (lifeTicks > 240) {
            if (level() instanceof ServerLevel sl) detonate(sl, position());
            else discard();
            return;
        }

        Vec3 vel = getDeltaMovement();
        Vec3 pos = position();
        Vec3 nextPos = pos.add(vel);

        // Vanilla arrow-style block + entity sweep, ignoring the cannon's own anchor block on exit
        HitResult blockHit = level().clip(new ClipContext(pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (blockHit instanceof BlockHitResult bhr
                && ignoredAnchorPos != null
                && lifeTicks <= 6
                && bhr.getBlockPos().equals(ignoredAnchorPos)) {
            blockHit = BlockHitResult.miss(nextPos, bhr.getDirection(), bhr.getBlockPos());
        }

        Vec3 sweepEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : nextPos;
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
            level(), this, pos, sweepEnd,
            getBoundingBox().expandTowards(vel).inflate(0.3),
            this::canHitEntity);

        HitResult finalHit = entityHit != null ? entityHit : blockHit;
        if (finalHit.getType() != HitResult.Type.MISS) {
            if (level() instanceof ServerLevel sl) {
                detonate(sl, finalHit.getLocation());
            } else {
                discard();
            }
            return;
        }

        // Advance position first, then apply exact Minecraft AbstractArrow drag & gravity
        setPos(nextPos.x, nextPos.y, nextPos.z);
        if (!isNoGravity()) {
            vel = new Vec3(
                vel.x * TurretBallistics.DRAG,
                vel.y * TurretBallistics.DRAG - TurretBallistics.GRAVITY,
                vel.z * TurretBallistics.DRAG
            );
        } else {
            vel = vel.scale(TurretBallistics.DRAG);
        }
        setDeltaMovement(vel);
        double h = Math.hypot(vel.x, vel.z);
        setYRot((float) Math.toDegrees(Math.atan2(vel.x, vel.z)));
        setXRot((float) Math.toDegrees(Math.atan2(vel.y, h)));
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        if (entity == this || entity == getOwner()) return false;
        int ownerId = entityData.get(DATA_OWNER_ID);
        if (ownerId >= 0 && entity.getId() == ownerId) return false;
        if (ownerTurretUuid != null && entity.getUUID().equals(ownerTurretUuid)) return false;
        if (ignoredAirshipUuid != null) {
            if (entity instanceof AirshipEntity ship && ship.getUUID().equals(ignoredAirshipUuid)) return false;
            if (entity instanceof AirshipPartEntity part && part.getParent().getUUID().equals(ignoredAirshipUuid)) return false;
        }
        return super.canHitEntity(entity) || entity instanceof AirshipEntity || entity instanceof AirshipPartEntity;
    }

    /** update16: orbs fired by a Zuckerborg cannon on the Zuckerborg Airship Galleon use the custom death message. */
    private net.minecraft.world.damagesource.DamageSource cannonDamageSource() {
        Entity owner = getOwner();
        if (owner == null && ownerTurretUuid != null && level() instanceof ServerLevel sl) owner = sl.getEntity(ownerTurretUuid);
        if (owner instanceof AiSentryCannon c && c.isZuckerborgVariant()
                && com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.onZbGalleon(level(), c.getMountedAirshipId())) {
            return new net.minecraft.world.damagesource.DamageSource(level().registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getOrThrow(com.noctra.zuckerwars.registry.ModDamageTypes.ZUCKERBORG_AIRSHIP_CANNON), this, owner);
        }
        return damageSources().indirectMagic(this, getOwner());
    }

    public void detonate(ServerLevel level, Vec3 impactPos) {
        if (isRemoved()) return;
        double r = Math.max(1.0, explosionRadius);
        AABB box = new AABB(impactPos, impactPos).inflate(r);

        // Damage living entities in AOE (never damages firing cannon; 5x multiplier to Zuckerborg-affiliated)
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
            e -> e.isAlive() && e != getOwner() && (ownerTurretUuid == null || !e.getUUID().equals(ownerTurretUuid)));
        for (LivingEntity v : victims) {
            if (v.position().distanceTo(impactPos) <= r + v.getBbWidth() * 0.5) {
                double dmg = baseDamage * (ZborgFaction.affiliated(v) ? zborgMult : 1.0);
                v.hurtServer(level, cannonDamageSource(), (float) dmg);
            }
        }

        // Also damage enemy AirshipEntities in AOE (never damages the cannon's own airship)
        List<AirshipEntity> ships = level.getEntitiesOfClass(AirshipEntity.class, box.inflate(4.0),
            s -> ignoredAirshipUuid == null || !s.getUUID().equals(ignoredAirshipUuid));
        for (AirshipEntity ship : ships) {
            if (ship.getBoundingBox().inflate(r).contains(impactPos) || ship.position().distanceTo(impactPos) <= r + 7.0) {
                ship.hurtServer(level, cannonDamageSource(), (float) baseDamage);
            }
        }

        // Powerful Iris-hooked blue plasma lightning orb explosion VFX + thunder/explosion audio
        BossVfx.send(level, VfxKind.IMPACT_FLASH, getId(), impactPos, Vec3.ZERO, 3, 24, (float) r);
        BossVfx.send(level, VfxKind.SHOCKWAVE, getId(), impactPos, Vec3.ZERO, 3, 20, (float) (r * 1.4));
        level.playSound(null, impactPos.x, impactPos.y, impactPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.4f, 0.75f);
        level.playSound(null, impactPos.x, impactPos.y, impactPos.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 2.0f, 1.15f);
        discard();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putDouble("BaseDamage", baseDamage);
        out.putDouble("ZborgMult", zborgMult);
        out.putDouble("ExplosionRadius", explosionRadius);
        if (targetUuid != null) out.putString("TargetUuid", targetUuid.toString());
        if (ownerTurretUuid != null) out.putString("OwnerTurretUuid", ownerTurretUuid.toString());
        if (ignoredAirshipUuid != null) out.putString("IgnoredAirshipUuid", ignoredAirshipUuid.toString());
        if (ignoredAnchorPos != null) {
            out.putInt("AnchorX", ignoredAnchorPos.getX());
            out.putInt("AnchorY", ignoredAnchorPos.getY());
            out.putInt("AnchorZ", ignoredAnchorPos.getZ());
            out.putBoolean("HasAnchor", true);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        baseDamage = in.getDoubleOr("BaseDamage", ZuckerwarsConfig.DEF_CANNON_DAMAGE);
        zborgMult = in.getDoubleOr("ZborgMult", ZuckerwarsConfig.DEF_CANNON_ZBORG_MULT);
        explosionRadius = in.getDoubleOr("ExplosionRadius", ZuckerwarsConfig.DEF_CANNON_EXPLOSION_RADIUS);
        entityData.set(DATA_RADIUS, (float) explosionRadius);
        String t = in.getStringOr("TargetUuid", "");
        if (!t.isEmpty()) { try { targetUuid = UUID.fromString(t); } catch (IllegalArgumentException ignored) {} }
        String ot = in.getStringOr("OwnerTurretUuid", "");
        if (!ot.isEmpty()) { try { ownerTurretUuid = UUID.fromString(ot); } catch (IllegalArgumentException ignored) {} }
        String ia = in.getStringOr("IgnoredAirshipUuid", "");
        if (!ia.isEmpty()) { try { ignoredAirshipUuid = UUID.fromString(ia); } catch (IllegalArgumentException ignored) {} }
        if (in.getBooleanOr("HasAnchor", false)) {
            ignoredAnchorPos = new BlockPos(in.getIntOr("AnchorX", 0), in.getIntOr("AnchorY", 0), in.getIntOr("AnchorZ", 0));
        }
    }
}
