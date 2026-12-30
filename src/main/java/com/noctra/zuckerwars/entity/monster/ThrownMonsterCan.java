package com.noctra.zuckerwars.entity.monster;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.effect.MonsterRush;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * update8: Thrown M0N5T3R soda can. Never duplicates on miss or hit (thrower gets a 30 s cooldown on throw).
 * Hitting a player applies the M0N5T3R rush and its chromatic aberration glitch outline VFX.
 * Hitting a non-player living entity applies Speed 10 (amplifier 9) for 30 seconds and the same glitch VFX.
 */
public class ThrownMonsterCan extends ThrowableItemProjectile {
    public ThrownMonsterCan(EntityType<? extends ThrownMonsterCan> type, Level level) { super(type, level); }

    public ThrownMonsterCan(EntityType<? extends ThrownMonsterCan> type, LivingEntity owner, Level level, ItemStack stack) {
        super(type, owner, level, stack);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) { super.defineSynchedData(builder); }

    @Override
    protected Item getDefaultItem() { return ModItems.M0N5T3R_THROWABLE.get(); }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!(level() instanceof ServerLevel sl)) return;
        Entity target = hit.getEntity();
        if (target instanceof LivingEntity living && target.isAlive()) {
            if (living instanceof Player) {
                MonsterRush.applyTo(living);
            } else {
                // Step 3: non-player entity gets Speed 10 for 30 seconds + same M0N5T3R VFX
                living.addEffect(new MobEffectInstance(MobEffects.SPEED, ZuckerwarsConfig.throwableNonPlayerSpeedTicks(),
                    ZuckerwarsConfig.throwableNonPlayerSpeedAmplifier(), false, true, true));
                MonsterRush.applyTo(living);
            }
            sl.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.GENERIC_DRINK.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.9f, 1.3f);
        }
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (!(level() instanceof ServerLevel sl)) return;
        // update8: no item drop / no duplication on miss
        sl.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.METAL_HIT, net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, 1.4f);
        discard();
    }
}
