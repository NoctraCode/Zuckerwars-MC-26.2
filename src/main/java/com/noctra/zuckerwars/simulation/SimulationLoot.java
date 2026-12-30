package com.noctra.zuckerwars.simulation;

import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;

/** update7: tiered Simulation loot. Weights: common scrap/debris/gears, uncommon stardust, rare cube/data core, epic cores. */
public final class SimulationLoot {
    public static Item randomDrop(RandomSource r) {
        int roll = r.nextInt(1000);
        if (roll < 300) return ModItems.ROBOTIC_SCRAP.get();
        if (roll < 560) return ModItems.ROBOTIC_DEBRIS.get();
        if (roll < 760) return ModItems.ROBOTIC_GEARS.get();
        if (roll < 880) return ModItems.COSMIC_STARDUST.get();
        if (roll < 940) return ModItems.ZUCKERCUBE.get();
        if (roll < 975) return ModItems.DATA_CORE.get();
        if (roll < 990) return ModItems.ZUCKERCORE.get();
        if (roll < 997) return ModItems.OTHERWORLDLY_SCHEMATIC.get();
        return ModItems.MATRIX_MULTIPLIER.get();
    }
    private SimulationLoot() {}
}
