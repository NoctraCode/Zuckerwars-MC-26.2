package com.noctra.zuckerwars.simulation;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** update7: "the simulation" (the ZCU dimension): sky islands like the SCU, 1:1 coordinates with the Overworld, Overworld biomes. */
public final class SimulationDimension {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "simulation"));
    public static final Identifier SKYBOX = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "simulation");

    public static boolean is(Level level) { return level != null && level.dimension() == LEVEL; }

    private SimulationDimension() {}
}
