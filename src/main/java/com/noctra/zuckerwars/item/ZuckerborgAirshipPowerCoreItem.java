package com.noctra.zuckerwars.item;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.Consumer;

import com.noctra.zuckerwars.registry.ModDataComponents;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * update21: Zuckerborg Airship Power Core — high-capacity FE energy cell dropped at full charge
 * by the Zuckerborg Airship Galleon.
 * Capacity: 2,000,000 FE | Max Receive: 16,000 FE/t | Max Extract: 8,000 FE/t.
 */
public class ZuckerborgAirshipPowerCoreItem extends Item {
    public static final int CAPACITY = 2_000_000;
    public static final int MAX_RECEIVE = 16_000;
    public static final int MAX_EXTRACT = 8_000;

    public ZuckerborgAirshipPowerCoreItem(Properties props) {
        super(props);
    }

    public static Properties properties(Properties p) {
        return p.stacksTo(1)
            .rarity(Rarity.EPIC)
            .fireResistant()
            .component(ModDataComponents.STORED_ENERGY.get(), 0);
    }

    /** Creates a new Zuckerborg Airship Power Core at full 2,000,000 FE capacity. */
    public static ItemStack createFull() {
        ItemStack stack = new ItemStack(ModItems.ZUCKERBORG_AIRSHIP_POWER_CORE.get());
        setStoredEnergy(stack, CAPACITY);
        return stack;
    }

    public static int getStoredEnergy(ItemStack stack) {
        int raw = stack.getOrDefault(ModDataComponents.STORED_ENERGY.get(), 0);
        return Mth.clamp(raw, 0, CAPACITY);
    }

    public static void setStoredEnergy(ItemStack stack, int energy) {
        stack.set(ModDataComponents.STORED_ENERGY.get(), Mth.clamp(energy, 0, CAPACITY));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0f * getStoredEnergy(stack) / (float) CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        float ratio = getStoredEnergy(stack) / (float) CAPACITY;
        int r = Math.round(Mth.lerp(ratio, 0x20, 0x00));
        int g = Math.round(Mth.lerp(ratio, 0x60, 0xE5));
        int b = 0xFF;
        return (r << 16) | (g << 8) | b;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        NumberFormat fmt = NumberFormat.getIntegerInstance(Locale.US);
        int stored = getStoredEnergy(stack);
        out.accept(Component.translatable("tooltip.zuckerwars.zuckerborg_airship_power_core.energy",
            fmt.format(stored), fmt.format(CAPACITY)).withStyle(ChatFormatting.AQUA));
        out.accept(Component.translatable("tooltip.zuckerwars.zuckerborg_airship_power_core.transfer",
            fmt.format(MAX_RECEIVE), fmt.format(MAX_EXTRACT)).withStyle(ChatFormatting.GRAY));
    }
}
