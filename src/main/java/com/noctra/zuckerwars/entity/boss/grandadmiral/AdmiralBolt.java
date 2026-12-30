package com.noctra.zuckerwars.entity.boss.grandadmiral;

import org.jetbrains.annotations.Nullable;

import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModDamageTypes;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Energy bolt (update2 item 11): laser_attack fly-by and laser_single fire this instead of the old hitscan.
 * Speed 15-40 bps by phase and distance, no gravity, radius 0.6 (entity box 0.6), stopped by blocks, never breaks blocks.
 * Damage is rolled at release (zuckerwars:zuckerborg_laser, 0% armor penetration). Not saved: a reload simply drops it.
 */
public class AdmiralBolt extends Projectile {
    private static final EntityDataAccessor<Integer> DATA_PHASE = SynchedEntityData.defineId(AdmiralBolt.class, EntityDataSerializers.INT);
    private int life;
    private int maxLife = 100;
    private float damage = 6f;

    public AdmiralBolt(EntityType<? extends AdmiralBolt> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    /** Fire from 'from' toward 'aim' at speedBps (blocks per second). */
    public static AdmiralBolt fire(ZuckerborgGrandAdmiral boss, Vec3 from, Vec3 aim, double speedBps, float damage) {
        AdmiralBolt b = new AdmiralBolt(ModEntities.ADMIRAL_BOLT.get(), boss.level());
        b.setOwner(boss);
        b.setPos(from);
        Vec3 dir = aim.subtract(from);
        if (dir.lengthSqr() < 1e-6) dir = boss.getLookAngle();
        double bpt = speedBps / 20.0;
        b.setDeltaMovement(dir.normalize().scale(bpt));
        b.maxLife = (int) Math.ceil(64.0 / Math.max(1, speedBps) * 20.0) + 10;
        b.damage = damage;
        b.entityData.set(DATA_PHASE, boss.phase);
        b.faceMotion();
        boss.level().addFreshEntity(b);
        return b;
    }

    public int phase() { return entityData.get(DATA_PHASE); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(DATA_PHASE, 1); }

    private void faceMotion() {
        Vec3 v = getDeltaMovement();
        double h = v.horizontalDistance();
        setYRot((float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG));
        setXRot((float) (Mth.atan2(v.y, h) * Mth.RAD_TO_DEG));
        yRotO = getYRot();
        xRotO = getXRot();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (++life > maxLife || !(getOwner() instanceof ZuckerborgGrandAdmiral boss) || !boss.isAlive()) { discard(); return; }
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                onHit(hit);
                if (isRemoved()) return;
            }
        }
        Vec3 v = getDeltaMovement();
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        if (!(getOwner() instanceof ZuckerborgGrandAdmiral boss)) return false;
        return e instanceof LivingEntity le && e != boss && HitResolver.valid(boss, le) && super.canHitEntity(e);
    }

    @Override
    protected void onHitEntity(EntityHitResult r) {
        if (!(level() instanceof ServerLevel sl) || !(getOwner() instanceof ZuckerborgGrandAdmiral boss)) return;
        if (r.getEntity() instanceof LivingEntity victim) {
            DamageSource src = new DamageSource(sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getOrThrow(ModDamageTypes.ADMIRAL_LASER_FLYBY), this, boss);
            float dmg = AdmiralDamage.scaled(damage, victim);
            if (dmg > 0 && victim.hurtServer(sl, src, dmg)) boss.onBoltHit(victim);
        }
        BossVfx.send(sl, VfxKind.BOLT_HIT, -1, position(), getDeltaMovement(), phase(), 8, 1.0f);
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult r) {
        if (level() instanceof ServerLevel sl) BossVfx.send(sl, VfxKind.BOLT_HIT, -1, r.getLocation(), getDeltaMovement(), phase(), 8, 0.8f);
        discard();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource src, float amount) { return false; }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public boolean isOnFire() { return false; }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) { super.addAdditionalSaveData(out); }

    @Override
    protected void readAdditionalSaveData(ValueInput in) { super.readAdditionalSaveData(in); }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) { return d < 160 * 160; }

    public @Nullable Vec3 velocity() { return getDeltaMovement(); }
}
