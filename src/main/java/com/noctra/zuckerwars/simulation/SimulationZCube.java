package com.noctra.zuckerwars.simulation;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.util.GeckoLibUtil;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * update7 + update9 (Step 7): Floating Z Cube in the Simulation sky.
 * Has 30 health; when destroyed, explodes with Iris-hooked lightning effects similar to End Crystals
 * (power 6.0 explosion, dealing similar damage) and drops a placeable 3x3 animated rotating "Simulated Z Cube" block.
 */
public class SimulationZCube extends Entity implements GeoEntity {
    public static final float MAX_HEALTH = 30.0f;
    public static final EntityDataAccessor<Float> DATA_HEALTH = SynchedEntityData.defineId(SimulationZCube.class, EntityDataSerializers.FLOAT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public SimulationZCube(EntityType<? extends SimulationZCube> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public float getHealth() { return this.entityData.get(DATA_HEALTH); }
    public float getMaxHealth() { return MAX_HEALTH; }
    public void setHealth(float hp) { this.entityData.set(DATA_HEALTH, Math.max(0f, Math.min(MAX_HEALTH, hp))); }

    @Override public void tick() { super.tick(); setDeltaMovement(0, 0, 0); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(DATA_HEALTH, MAX_HEALTH);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        setHealth(in.getFloatOr("Health", MAX_HEALTH));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putFloat("Health", getHealth());
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (isRemoved() || damage <= 0f) return false;
        float remaining = getHealth() - damage;
        setHealth(remaining);
        Vec3 center = new Vec3(getX(), getY() + 2.25, getZ());
        if (remaining > 0f) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 18, 1.5, 1.5, 1.5, 0.15);
            level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.2f, 1.3f);
            return true;
        }
        // Destroyed: explode like an End Crystal (power 6.0) with Iris-hooked lightning VFX & drop Simulated Z Cube!
        BossVfx.send(level, VfxKind.ZCUBE_EXPLOSION, getId(), center, Vec3.ZERO, 1, 24, 7.5f);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 80, 2.8, 2.8, 2.8, 0.35);
        level.playSound(null, blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.NEUTRAL, 3.0f, 1.0f);
        level.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 1.8f, 0.7f);
        discard();
        // End crystal explosion (radius 6.0F)
        level.explode(this, level.damageSources().explosion(this, source.getEntity()), null, center.x, center.y, center.z, 6.0f, false, Level.ExplosionInteraction.BLOCK);
        // Drop the placeable 3x3 animated rotating "Simulated Z Cube" block
        spawnAtLocation(level, new ItemStack(ModItems.SIMULATED_Z_CUBE.get()));
        if (level.getRandom().nextFloat() < 0.5f) {
            spawnAtLocation(level, new ItemStack(SimulationLoot.randomDrop(level.getRandom())));
        }
        return true;
    }

    @Override public boolean isPickable() { return true; }
    @Override public boolean isAttackable() { return true; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 256 * 256; }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }
}
