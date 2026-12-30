package com.noctra.zuckerwars.item;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * update5 "WH1T3 M0N5T3R": white soda can with three claw marks, always dropped by the Grand Admiral. Placed in an SCU Beacon's
 * payment slot it opens the SCU sky portal (ScuBeaconMenu). The name is blue here (hotbar label, chat); the glitchy animated
 * chromatic-aberration name is drawn client-side in tooltips (client/scu/GlitchNameTooltip). Two lore lines (gray).
 */
public class WhiteMonsterItem extends Item {
    public static final int NAME_COLOR = 0x2E9BFF;

    public WhiteMonsterItem(Item.Properties p) { super(p); }

    public static Item.Properties properties(Item.Properties p) {
        return p.stacksTo(16).component(DataComponents.LORE, new ItemLore(List.of(
            Component.translatable("item.zuckerwars.wh1t3_m0n5t3r.lore1").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)),
            Component.translatable("item.zuckerwars.wh1t3_m0n5t3r.lore2").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)))));
    }

    @Override
    public Component getName(ItemStack stack) { return super.getName(stack).copy().withColor(NAME_COLOR); }
}
