package com.noctra.zuckerwars.simulation;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.world.scu.ScuIslandGen;
import com.noctra.zuckerwars.world.scu.ScuNaturalIslands;
import com.noctra.zuckerwars.world.scu.ScuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * update7 generator of the Simulation ("zuckerwars:simulation_islands"): the SCU island system (empty noise + natural islands from
 * ScuNaturalIslands, main islands stamped for each ZCU portal) with the Overworld's multi-noise biome source, so biomes match the
 * Overworld 1:1 and vanilla structures start at the same places. After decoration every block is swapped for its simulated variant,
 * and anything left outside the island columns (structures hanging in the void) is removed so everything fits on the islands.
 */
public class SimulationChunkGenerator extends NoiseBasedChunkGenerator {
    public static final MapCodec<SimulationChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(NoiseBasedChunkGenerator::generatorSettings))
        .apply(i, i.stable(SimulationChunkGenerator::new)));

    public SimulationChunkGenerator(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings) { super(biomeSource, settings); }

    /** Island salt of this world (set by the first noise step; decoration runs after it). */
    public static volatile long SALT = Long.MIN_VALUE;

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        return super.fillFromNoise(blender, randomState, structureManager, chunk).thenApply(c -> {
            List<ScuPortals.Island> mains = com.noctra.zuckerwars.world.zcu.ZcuPortals.ISLANDS;
            long salt = ScuNaturalIslands.salt(randomState);
            SALT = salt;
            ScuNaturalIslands.stamp(c, salt, mains);
            ScuIslandGen.stamp(c, mains);
            return c;
        });
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        super.applyBiomeDecoration(level, chunk, structureManager);
        try { SimulationTerrain.finish(level, chunk); } catch (Throwable t) { /* cosmetic worldgen step: never fail chunk generation */ }
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        // chunk-generation creatures are replaced by their Zuckerborg versions when they join the level (SimulationMobs)
        super.spawnOriginalMobs(region);
    }

    /** True when the column x/z belongs to an island (natural or main) - used by Z cube placement. */
    public static boolean islandColumn(long salt, int x, int z) {
        List<ScuPortals.Island> mains = com.noctra.zuckerwars.world.zcu.ZcuPortals.ISLANDS;
        for (ScuPortals.Island m : mains) {
            double dx = x - m.x(), dz = z - m.z();
            if (dx * dx + dz * dz <= (m.radius() + 2.0) * (m.radius() + 2.0)) return true;
        }
        return ScuNaturalIslands.surfaceAt(salt, x, z, mains) != Integer.MIN_VALUE;
    }
}
