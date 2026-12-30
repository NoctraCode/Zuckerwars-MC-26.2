package com.noctra.zuckerwars.registry;

import com.mojang.serialization.MapCodec;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.world.scu.ScuChunkGenerator;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** update5: chunk generator type for the SCU dimension (zuckerwars:scu_islands, used by data/zuckerwars/dimension/scu.json). */
public final class ModWorldgen {
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, Zuckerwars.MODID);

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<ScuChunkGenerator>> SCU_ISLANDS = CHUNK_GENERATORS.register("scu_islands", () -> ScuChunkGenerator.CODEC);

    /** update7: chunk generator type for the Simulation (zuckerwars:simulation_islands). */
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<com.noctra.zuckerwars.simulation.SimulationChunkGenerator>> SIMULATION_ISLANDS =
        CHUNK_GENERATORS.register("simulation_islands", () -> com.noctra.zuckerwars.simulation.SimulationChunkGenerator.CODEC);

    private ModWorldgen() {}
}
