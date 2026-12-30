package com.noctra.zuckerwars.world.scu;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * update5: the "SCU" sky-island dimension (data/zuckerwars/dimension/scu.json, dimension_type/scu.json). 1:1 with the Overworld
 * (coordinate_scale 1), Overworld sky (NeoForge custom skybox zuckerwars:scu only removes the dark below-horizon disc), one biome
 * (zuckerwars:scu_sky: no structures, no dungeons, no hostile spawns), sky islands at y 20-90 from noise + one main island per
 * sky portal stamped by ScuChunkGenerator.
 */
public final class ScuDimension {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu"));
    public static final Identifier SKYBOX = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu");

    public static boolean is(Level level) { return level != null && level.dimension() == LEVEL; }

    private ScuDimension() {}
}
