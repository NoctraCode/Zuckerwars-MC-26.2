package com.noctra.zuckerwars.entity.turret;

import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.sounds.SoundEvents;

/**
 * update8 (Steps 6 & 7) + update9 + update10 (Step 3):
 * Fully charged blue-lightning arrow fired by Zuckerborg Turrets and Portable AI Sentry Turrets.
 * Rendered with blue electric sparks and lightning trails via TurretVfxClient (Iris-hooked).
 */
public class TurretLightningArrow extends AbstractArrow {
    public TurretLightningArrow(EntityType<? extends TurretLightningArrow> type, Level level) {
        super(type, level);
        this.pickup = Pickup.DISALLOWED;
        this.setCritArrow(true);
        this.setBaseDamage(3.0);
    }

    public TurretLightningArrow(Level level, LivingEntity shooter) {
        super(ModEntities.TURRET_ARROW.get(), shooter, level, new ItemStack(Items.ARROW), null);
        this.pickup = Pickup.DISALLOWED;
        this.setCritArrow(true);
        this.setBaseDamage(3.0);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        Entity owner = this.getOwner();
        if (owner instanceof PortableSentryTurret && entity instanceof PortableSentryTurret) return false;
        if (owner instanceof ZuckerborgTurret && entity instanceof ZuckerborgTurret) return false;
        return super.canHitEntity(entity);
    }

    /** t61u: turret arrows damage other SCU Airships (non-living), never the airship that fired them. */
    @Override
    protected void onHitEntity(net.minecraft.world.phys.EntityHitResult hitResult) {
        Entity entity = hitResult.getEntity();
        if (entity instanceof com.noctra.zuckerwars.entity.airship.AirshipEntity ship && this.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            Entity owner = this.getOwner();
            boolean ownShip = false;
            if (owner instanceof PortableSentryTurret pt && pt.getMountedAirshipId() != null) ownShip = pt.getMountedAirshipId().equals(ship.getUUID());
            if (!ownShip) {
                ship.hurtServer(sl, sl.damageSources().arrow(this, owner != null ? owner : this), (float) (3.0 * ZuckerwarsConfig.sentryDamageMultiplier()));
            }
            this.discard();
            return;
        }
        Entity owner = this.getOwner();
        if (owner instanceof ZuckerborgTurret zt && entity instanceof net.minecraft.world.entity.LivingEntity victim
                && this.level() instanceof net.minecraft.server.level.ServerLevel sl
                && com.noctra.zuckerwars.entity.airship.ZbGalleonWeapons.onZbGalleon(sl, zt.getMountedAirshipId())) {
            // update16: custom death message for Zuckerborg turrets mounted on the Zuckerborg Airship Galleon
            float pow = (float) this.getDeltaMovement().length();
            int damage = net.minecraft.util.Mth.ceil(net.minecraft.util.Mth.clamp(pow * 3.0, 0.0, 2.147483647E9));
            if (this.isCritArrow()) {
                long inc = this.random.nextInt(damage / 2 + 2);
                damage = (int) Math.min(inc + damage, 2147483647L);
            }
            zt.setLastHurtMob(victim);
            net.minecraft.world.damagesource.DamageSource src = new net.minecraft.world.damagesource.DamageSource(sl.registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getOrThrow(com.noctra.zuckerwars.registry.ModDamageTypes.ZUCKERBORG_AIRSHIP_TURRET), this, zt);
            if (victim.hurtServer(sl, src, damage)) {
                this.playSound(SoundEvents.ARROW_HIT, 1.0F, 1.2F / (this.random.nextFloat() * 0.2F + 0.9F));
            }
            this.discard();
            return;
        }
        super.onHitEntity(hitResult);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Items.ARROW);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isInGround() && this.inGroundTime >= 40) {
            this.discard();
        }
    }
}
