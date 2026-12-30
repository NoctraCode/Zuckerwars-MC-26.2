package com.noctra.zuckerwars.item;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.monster.ThrownMonsterCan;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/**
 * update7 "M0N5T3R - throwable soda can": same look, name and lore as the M0N5T3R can. Hold use to draw back (bow-style charge,
 * bow use animation and arm pose), release to throw. The can tumbles through the air; when it hits a living entity it deals no
 * damage and gives it the M0N5T3R rush for effect_seconds, and the thrower gets the m0n5t3r cooldown (60 s). Missing (hitting a
 * block) drops the can as an item and gives no cooldown. The can is never consumed.
 */
public class ThrowableMonsterItem extends MonsterDrinkItem {
    public static final int MAX_DRAW = 72000;

    public ThrowableMonsterItem(Properties p) { super(p); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.BOW; }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) { return MAX_DRAW; }

    /** Bow charge curve: 0..1 over 20 ticks. */
    public static float power(int ticksHeld) {
        float f = ticksHeld / 20.0f;
        f = (f * f + f * 2.0f) / 3.0f;
        return Math.min(1.0f, f);
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remainingTime) {
        if (!(entity instanceof Player player)) return false;
        int held = getUseDuration(stack, entity) - remainingTime;
        float pow = power(held);
        if (pow < 0.1f) return false;
        if (level instanceof ServerLevel sl) {
            ThrownMonsterCan can = new ThrownMonsterCan(ModEntities.THROWN_M0N5T3R.get(), player, sl, stack.copyWithCount(1));
            can.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, pow * 2.2f, 0.6f);
            sl.addFreshEntity(can);
            // update8: 30s cooldown on throw, never duplicates
            player.getCooldowns().addCooldown(stack, ZuckerwarsConfig.throwableMonsterCooldownTicks());
            sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.6f, 0.6f / (sl.getRandom().nextFloat() * 0.4f + 0.8f) + pow * 0.4f);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return false;
    }

    /** Called by the projectile when it hits a living entity. */
    public static void onSuccessfulHit(Player thrower, ItemStack stack) {
        if (thrower != null) thrower.getCooldowns().addCooldown(stack, ZuckerwarsConfig.throwableMonsterCooldownTicks());
    }
}
