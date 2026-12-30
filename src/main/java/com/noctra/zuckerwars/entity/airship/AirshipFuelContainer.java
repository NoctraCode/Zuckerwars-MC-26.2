package com.noctra.zuckerwars.entity.airship;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * t51u Step 5: 54-slot fuel inventory of the SCU Airship: Galleon.
 * Slots behave like a vanilla furnace fuel slot: only items with a furnace burn time (furnace fuel values) may be placed,
 * and an empty bucket may be placed (max stack 1) so a lava bucket leaves its bucket behind.
 */
public class AirshipFuelContainer extends SimpleContainer {
    public static final int SIZE = 54;
    private final AirshipEntity ship;
    public Level levelForCheck() { return ship != null ? ship.level() : null; }

    public AirshipFuelContainer(AirshipEntity ship) {
        super(SIZE);
        this.ship = ship;
    }

    public static int burnTime(Level level, ItemStack stack) {
        if (stack.isEmpty() || level == null) return 0;
        try {
            return Math.max(0, stack.getBurnTime(RecipeType.SMELTING, level.fuelValues()));
        } catch (Throwable t) {
            return 0;
        }
    }

    public static boolean isFuel(Level level, ItemStack stack) {
        return burnTime(level, stack) > 0;
    }

    public static boolean isBucket(ItemStack stack) {
        return stack.is(Items.BUCKET);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return isFuel(levelForCheck(), stack) || isBucket(stack);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return isBucket(stack) ? 1 : super.getMaxStackSize(stack);
    }

    /** Total burn ticks stored in all slots (furnace burn values x count). */
    public long storedBurnTicks() {
        long total = 0;
        for (int i = 0; i < getContainerSize(); i++) {
            ItemStack st = getItem(i);
            if (!st.isEmpty()) total += (long) burnTime(levelForCheck(), st) * st.getCount();
        }
        return total;
    }

    /** Consumes one fuel item from the first fuel slot; returns its burn time (0 if none). */
    public int consumeOneFuel() {
        for (int i = 0; i < getContainerSize(); i++) {
            ItemStack st = getItem(i);
            int bt = burnTime(levelForCheck(), st);
            if (bt <= 0) continue;
            var remainder = st.getItem().getCraftingRemainder();
            st.shrink(1);
            if (st.isEmpty()) {
                setItem(i, remainder != null ? remainder.create() : ItemStack.EMPTY);
            } else {
                setChanged();
            }
            return bt;
        }
        return 0;
    }

    public Container asContainer() { return this; }
}
