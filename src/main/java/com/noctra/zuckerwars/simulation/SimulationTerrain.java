package com.noctra.zuckerwars.simulation;

import java.util.List;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.world.scu.ScuNaturalIslands;
import com.noctra.zuckerwars.world.scu.ScuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** update7: post-decoration pass of the Simulation: biome surface tint, simulated block swap, trim blocks outside islands. */
public final class SimulationTerrain {
    public static void finish(WorldGenLevel level, ChunkAccess chunk) {
        ChunkPos cp = chunk.getPos();
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        long salt = saltOf(level);
        List<ScuPortals.Island> mains = com.noctra.zuckerwars.world.zcu.ZcuPortals.ISLANDS;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int minY = chunk.getMinY(), maxY = chunk.getMaxY();
        boolean[] island = new boolean[256];
        for (int lx = 0; lx < 16; lx++) for (int lz = 0; lz < 16; lz++) {
            int x = x0 + lx, z = z0 + lz;
            boolean in = ScuNaturalIslands.surfaceAt(salt, x, z, mains) != Integer.MIN_VALUE;
            if (!in) for (ScuPortals.Island mi : mains) {
                double dx = x - mi.x(), dz = z - mi.z();
                if (dx * dx + dz * dz <= (mi.radius() + 1.0) * (mi.radius() + 1.0)) { in = true; break; }
            }
            island[lx * 16 + lz] = in;
        }
        for (int lx = 0; lx < 16; lx++) for (int lz = 0; lz < 16; lz++) {
            int x = x0 + lx, z = z0 + lz;
            boolean in = island[lx * 16 + lz];
            Holder<Biome> biome = null;
            // top solid block for surface tint
            int top = Integer.MIN_VALUE;
            if (in) {
                for (int y = maxY; y >= minY; y--) {
                    BlockState s = chunk.getBlockState(m.set(x, y, z));
                    if (!s.isAir()) { top = y; break; }
                }
            }
            if (top != Integer.MIN_VALUE) biome = chunk.getNoiseBiome(lx >> 2, Math.max(minY, top) >> 2, lz >> 2);
            for (int y = minY; y <= maxY; y++) {
                BlockState s = chunk.getBlockState(m.set(x, y, z));
                if (s.isAir()) continue;
                if (s.hasBlockEntity()) {
                    // chests, spawners, vaults, hoppers...: keep the vanilla block (and its loot) on islands; outside, drop it with its block entity
                    if (!in) { chunk.removeBlockEntity(m.immutable()); chunk.setBlockState(m, Blocks.AIR.defaultBlockState()); }
                    continue;
                }
                if (!in) { chunk.setBlockState(m, Blocks.AIR.defaultBlockState()); continue; }
                BlockState t = s;
                if (biome != null && top != Integer.MIN_VALUE && y >= top - 3 && y <= top) t = surfaceTint(s, biome, y == top);
                BlockState sim = SimulationContent.simulated(t);
                if (sim != s) chunk.setBlockState(m, sim);
            }
        }
    }

    static long saltOf(WorldGenLevel level) {
        long s = SimulationChunkGenerator.SALT;
        if (s != Long.MIN_VALUE) return s;
        return new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(level.getSeed()))
            .forkPositional().fromHashOf("zuckerwars:scu_natural_islands").nextLong();
    }

    /** Biome-flavoured surfaces (the shared surface rule makes everything grass/dirt). */
    static BlockState surfaceTint(BlockState s, Holder<Biome> biome, boolean top) {
        String b = biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
        boolean grass = s.is(Blocks.GRASS_BLOCK), dirt = s.is(Blocks.DIRT);
        if (!grass && !dirt) {
            if (s.is(Blocks.STONE) && (b.contains("badlands"))) return top ? Blocks.RED_SAND.defaultBlockState() : Blocks.TERRACOTTA.defaultBlockState();
            return s;
        }
        if (b.contains("desert")) return Blocks.SAND.defaultBlockState();
        if (b.contains("badlands")) return top && grass ? Blocks.RED_SAND.defaultBlockState() : Blocks.TERRACOTTA.defaultBlockState();
        if (b.contains("beach")) return Blocks.SAND.defaultBlockState();
        if (b.contains("ocean") || b.contains("river")) return Blocks.SAND.defaultBlockState();
        if (b.contains("mushroom")) return grass ? Blocks.MYCELIUM.defaultBlockState() : s;
        if (b.contains("snow") || b.contains("frozen") || b.contains("ice") || b.contains("grove")) {
            return grass && top ? Blocks.SNOW_BLOCK.defaultBlockState() : s;
        }
        if (b.contains("stony")) return grass ? Blocks.STONE.defaultBlockState() : s;
        return s;
    }

    private SimulationTerrain() {}

    /** update15: Returns true iff world column (x, z) belongs to any natural or main island in the Simulation dimension. */
    public static boolean isIslandColumn(net.minecraft.server.level.ServerLevel level, int x, int z) {
        long salt = saltOf(level);
        List<ScuPortals.Island> mains = com.noctra.zuckerwars.world.zcu.ZcuPortals.ISLANDS;
        if (ScuNaturalIslands.surfaceAt(salt, x, z, mains) != Integer.MIN_VALUE) return true;
        for (ScuPortals.Island mi : mains) {
            double dx = x - mi.x(), dz = z - mi.z();
            if (dx * dx + dz * dz <= (mi.radius() + 1.0) * (mi.radius() + 1.0)) return true;
        }
        return false;
    }
}
