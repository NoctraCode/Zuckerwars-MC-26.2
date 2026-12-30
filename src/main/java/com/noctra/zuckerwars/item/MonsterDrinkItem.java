package com.noctra.zuckerwars.item;

import java.util.List;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.effect.MonsterRush;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * update6 "M0N5T3R": black can with three green claw marks, drunk like a potion (32 ticks, drink animation). It is never used up:
 * after a sip it goes on the item cooldown (server config, default 60 s) and recharges. Drinking starts the M0N5T3R rush
 * ({@link MonsterRush}: 30 s, 5 s intro, sprint up to 40 b/s with auto step-up). Name light blue; the animated chromatic name with
 * speed lines is drawn client-side in tooltips (client/scu/GlitchNameTooltip). Three gray lore lines. Crafted from a glass bottle
 * surrounded by 8 iron blocks.
 */
public class MonsterDrinkItem extends Item {
    public static final int NAME_COLOR = 0x8FE3FF;
    public static final int USE_TICKS = 32;

    public MonsterDrinkItem(Item.Properties p) { super(p); }

    public static Item.Properties properties(Item.Properties p) {
        return p.stacksTo(1).rarity(Rarity.EPIC).component(DataComponents.LORE, new ItemLore(List.of(
            lore("item.zuckerwars.m0n5t3r.lore1"), lore("item.zuckerwars.m0n5t3r.lore2"), lore("item.zuckerwars.m0n5t3r.lore3"))));
    }

    static Component lore(String key) { return Component.translatable(key).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)); }

    @Override
    public Component getName(ItemStack stack) { return super.getName(stack).copy().withColor(NAME_COLOR); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.DRINK; }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) { return USE_TICKS; }

    /** Not consumed: start the rush, put the can on cooldown, return the same stack. */
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof Player p) {
            p.getCooldowns().addCooldown(stack, ZuckerwarsConfig.monsterCooldownTicks());
            p.awardStat(Stats.ITEM_USED.get(this));
        }
        if (!level.isClientSide() && entity instanceof ServerPlayer sp) {
            MonsterRush.drink(sp);
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.8f, 0.9f);
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.6f, 1.8f);
        }
        return stack;
    }
}
