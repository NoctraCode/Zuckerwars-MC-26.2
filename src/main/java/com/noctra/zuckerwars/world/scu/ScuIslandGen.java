package com.noctra.zuckerwars.world.scu;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * update5 main-island shape (pure apart from the chunk writes; runs on worldgen threads, so it only reads the immutable island
 * snapshot). Per island: a perfect circle of the island radius with a flat top at surfaceY, an inverted dome underneath
 * (4 + dome x sqrt(1 - (r/R)^2) blocks deep, slightly roughened), cave pockets inside, and one meandering 3-deep river that never
 * reaches the centre or the rim. Only stone and water are written here; the dimension's surface rule turns the top into grass + 3
 * dirt, carvers add caves, and the biome adds ores, trees, flowers and grass afterwards (normal chunk steps).
 */
public final class ScuIslandGen {
    static final BlockState STONE = Blocks.STONE.defaultBlockState();
    static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final Map<Long, SimplexNoise[]> NOISE = new ConcurrentHashMap<>();

    /** Every island whose circle touches this chunk. */
    public static void stamp(ChunkAccess chunk, List<ScuPortals.Island> islands) {
        if (islands.isEmpty()) return;
        ChunkPos cp = chunk.getPos();
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        for (ScuPortals.Island is : islands) {
            double nx = Math.max(x0, Math.min(x0 + 15, is.x())), nz = Math.max(z0, Math.min(z0 + 15, is.z()));
            double ddx = nx - is.x(), ddz = nz - is.z();
            if (ddx * ddx + ddz * ddz > (is.radius() + 1.0) * (is.radius() + 1.0)) continue;
            stampIsland(chunk, x0, z0, is);
        }
    }

    static SimplexNoise[] noise(ScuPortals.Island is) {
        long key = (((long) is.x()) << 32) ^ (is.z() & 0xFFFFFFFFL);
        return NOISE.computeIfAbsent(key, k -> {
            RandomSource r = RandomSource.create(k * 0x9E3779B97F4A7C15L + 12345L);
            return new SimplexNoise[] {new SimplexNoise(r), new SimplexNoise(r)};
        });
    }

    /** Depth of the island at a horizontal distance (top to bottom), before roughening. */
    public static double depth(ScuPortals.Island is, double r) {
        double f = Math.min(1.0, r / Math.max(1.0, is.radius()));
        return 4.0 + is.dome() * Math.sqrt(Math.max(0.0, 1.0 - f * f));
    }

    /** True where the island's river runs (3 deep, 5-7 wide), clear of the 20-block centre and the rim. */
    public static boolean river(ScuPortals.Island is, int x, int z) {
        double dx = x - is.x(), dz = z - is.z();
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r < 20 || r > is.radius() - 14) return false;
        double a = ((is.x() * 31L + is.z() * 17L) & 1023) / 1024.0 * Math.PI * 2;
        double u = dx * Math.cos(a) + dz * Math.sin(a), v = -dx * Math.sin(a) + dz * Math.cos(a);
        double path = is.radius() * 0.16 + 22 * Math.sin(u / 37.0) + 9 * Math.sin(u / 13.0 + 1.3);
        double half = 2.6 + Math.sin(u / 23.0) * 0.8;
        return Math.abs(v - path) < half;
    }

    static void stampIsland(ChunkAccess chunk, int x0, int z0, ScuPortals.Island is) {
        SimplexNoise[] n = noise(is);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int top = is.surfaceY();
        int minY = chunk.getMinY(), maxY = chunk.getMaxY();
        double r2max = (double) is.radius() * is.radius();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = x0 + lx, z = z0 + lz;
                double dx = x - is.x(), dz = z - is.z();
                double d2 = dx * dx + dz * dz;
                if (d2 > r2max) continue;
                double r = Math.sqrt(d2);
                double rough = n[1].getValue(x / 11.0, z / 11.0) * 3.0 + n[1].getValue(x / 4.0, z / 4.0);
                int bottom = (int) Math.floor(top - depth(is, r) - Math.max(0, rough) * Math.min(1.0, (is.radius() - r) / 6.0));
                boolean river = river(is, x, z);
                for (int y = Math.max(minY, bottom); y <= Math.min(maxY, top); y++) {
                    BlockState st = STONE;
                    if (river && y > top - 3) st = WATER;
                    else if (y > bottom + 3 && y < top - 7 && n[0].getValue(x / 15.0, y / 9.0, z / 15.0) > 0.58) continue; // cave pocket
                    chunk.setBlockState(m.set(x, y, z), st);
                }
            }
        }
    }

    private ScuIslandGen() {}
}
