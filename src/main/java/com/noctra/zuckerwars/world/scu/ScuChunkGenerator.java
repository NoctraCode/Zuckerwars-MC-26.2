package com.noctra.zuckerwars.world.scu;

import java.util.concurrent.CompletableFuture;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * update5 SCU generator ("zuckerwars:scu_islands"): the vanilla noise generator with zuckerwars:scu noise settings (update6: empty
 * density - all terrain is stamped: natural islands from ScuNaturalIslands, y 20-170) plus the main islands of every SCU sky portal, stamped right after the noise step so the surface
 * rule, carvers and biome features treat them like natural terrain. Islands come from the immutable snapshot ScuPortals.ISLANDS.
 */
public class ScuChunkGenerator extends NoiseBasedChunkGenerator {
    public static final MapCodec<ScuChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(NoiseBasedChunkGenerator::generatorSettings))
        .apply(i, i.stable(ScuChunkGenerator::new)));

    public ScuChunkGenerator(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings) { super(biomeSource, settings); }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        return super.fillFromNoise(blender, randomState, structureManager, chunk).thenApply(c -> {
            java.util.List<ScuPortals.Island> mains = ScuPortals.ISLANDS;
            ScuNaturalIslands.stamp(c, ScuNaturalIslands.salt(randomState), mains); // update6 natural islands (none under / near main islands)
            ScuIslandGen.stamp(c, mains);
            ScuExplored.mark(c.getPos()); // update6: chunks that got terrain (decides main island vs. nearest island for new portals)
            return c;
        });
    }
}
