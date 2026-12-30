package com.noctra.zuckerwars.entity.boss.kevindragonborg;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * update9 (Step 4): Enderborg Dragon's mid-air Lightning Storm Flame Charge.
 * Travels rapidly toward the target and detonates into an electric blue lightning storm burst (Iris-hooked VFX).
 */
public class KevinLightningCharge extends Projectile {
    private int life;

    public KevinLightningCharge(EntityType<? extends KevinLightningCharge> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public KevinLightningCharge(Level level, LivingEntity shooter, Vec3 dir) {
        super(ModEntities.KEVIN_LIGHTNING_CHARGE.get(), level);
        this.setOwner(shooter);
        this.setNoGravity(true);
        Vec3 n = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, -1, 0);
        this.setDeltaMovement(n.scale(1.45));
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {}

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target)) return false;
        if (target == getOwner()) return false;
        return !ZborgFaction.affiliated(target);
    }

    @Override
    public void tick() {
        super.tick();
        life++;
        if (life > 140) {
            discard();
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) {
            onHit(hit);
            return;
        }
        Vec3 vel = getDeltaMovement();
        setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 0, 0, 0);
        } else if (level() instanceof ServerLevel sl && life % 3 == 0) {
            BossVfx.send(sl, VfxKind.LIGHTNING_CHARGE, getId(), position(), vel, 1, 8, 1.2f);
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!(level() instanceof ServerLevel sl)) {
            discard();
            return;
        }
        Vec3 pos = result.getLocation();
        float baseDmg = (float) ZuckerwarsConfig.kevinDamage();
        Entity owner = getOwner();
        if (result instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity direct && !ZborgFaction.affiliated(direct)) {
            direct.hurtServer(sl, sl.damageSources().mobAttack(owner instanceof LivingEntity le ? le : null), baseDmg * 1.1f);
        }
        // Lightning storm AOE blast
        AABB area = new AABB(pos, pos).inflate(4.5);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, area, x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
            double d = e.position().distanceTo(pos);
            if (d <= 4.5) {
                float falloff = (float) Math.max(0.35, 1.0 - d / 5.5);
                e.hurtServer(sl, sl.damageSources().lightningBolt(), baseDmg * 0.85f * falloff);
            }
        }
        BossVfx.send(sl, VfxKind.ZCUBE_EXPLOSION, getId(), pos, Vec3.ZERO, 1, 18, 4.5f);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 0.5, pos.z, 35, 1.8, 1.5, 1.8, 0.25);
        sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.2f, 1.25f);
        sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.5f, 1.1f);
        discard();
    }
}
