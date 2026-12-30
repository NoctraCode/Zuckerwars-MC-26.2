package com.noctra.zuckerwars.world.scu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * update6 natural SCU sky islands (replaces update5's density-function islands). Pure functions of (world seed salt, x, z) plus the
 * immutable main-island snapshot, so every chunk computes exactly the same island columns as its neighbours: no seams.
 *
 * Placement: one candidate island per CELL x CELL grid cell (90 % filled), jittered inside the cell. Size variants: small (r 28-50),
 * medium (r 50-90), large (r 90-150); with 288-block cells this leaves gaps of roughly 50-200 blocks, and two large neighbours sometimes
 * touch or overlap (they then merge into one landmass). Top height y 20-170 from a slow height field (neighbours are similar) plus a
 * little per-island variation. Depth grows with height and size: (12 + 0.85 r) x (0.35 + 0.65 h), h = (top - 20) / 150, at most 150.
 *
 * No island under another: every column is one solid span. Where several islands overlap, the column top is the edge-weighted average of
 * their tops and the bottom the lowest bottom, so overlapping islands fuse into one mass instead of stacking. Natural islands whose
 * footprint could reach a main (portal) island are left out entirely (main islands sit at y 210, above every natural island).
 */
public final class ScuNaturalIslands {
    public static final int CELL = 288, MIN_TOP = 20, MAX_TOP = 170, MAX_DEPTH = 150, MAX_RADIUS = 150;
    /** Outline warp can push the edge out by up to this factor of the radius. */
    public static final double WARP = 1.25;
    static final BlockState STONE = Blocks.STONE.defaultBlockState();
    static final Identifier SALT_ID = Identifier.fromNamespaceAndPath("zuckerwars", "scu_natural_islands");

    public record Natural(int x, int z, int top, int radius, int depth) {
        public double reach() { return radius * WARP + 2; }
    }

    private static final Map<Long, SimplexNoise[]> NOISE = new ConcurrentHashMap<>();

    /** Per-world salt (from the level seed through the generator's RandomState). */
    public static long salt(RandomState rs) { return rs.getOrCreateRandomFactory(SALT_ID).at(0, 0, 0).nextLong(); }

    static SimplexNoise[] noise(long salt) {
        return NOISE.computeIfAbsent(salt, k -> {
            RandomSource r = RandomSource.create(k ^ 0x5DEECE66DL);
            SimplexNoise[] n = new SimplexNoise[5];
            for (int i = 0; i < n.length; i++) n[i] = new SimplexNoise(r);
            return n;
        });
    }

    static double clamp(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }

    /** The candidate island of one grid cell, or null for an empty cell. */
    public static Natural cell(long salt, int cx, int cz) {
        RandomSource r = RandomSource.create(salt ^ (cx * 341873128712L) ^ (cz * 132897987541L) ^ 0x2545F4914F6CDD1DL);
        if (r.nextFloat() >= 0.9f) return null;
        int x = cx * CELL + 40 + r.nextInt(CELL - 80), z = cz * CELL + 40 + r.nextInt(CELL - 80);
        float f = r.nextFloat();
        int radius = f < 0.35f ? 28 + r.nextInt(23) : f < 0.75f ? 50 + r.nextInt(41) : 90 + r.nextInt(MAX_RADIUS - 90 + 1);
        double field = noise(salt)[0].getValue(x / 1400.0, z / 1400.0);
        double topD = MIN_TOP + (MAX_TOP - MIN_TOP) * clamp(0.5 + 0.6 * field, 0, 1) + (r.nextFloat() - 0.5) * 24;
        int top = (int) Math.round(clamp(topD, MIN_TOP, MAX_TOP));
        double h = (top - MIN_TOP) / (double) (MAX_TOP - MIN_TOP);
        int depth = (int) Math.round(Math.min(MAX_DEPTH, (12 + 0.85 * radius) * (0.35 + 0.65 * h)));
        depth = Math.min(depth, top + 56); // never below y -60
        return new Natural(x, z, top, radius, Math.max(6, depth));
    }

    /** True if a natural island could touch (or lie under) a main island: such islands are not generated at all. */
    public static boolean suppressed(Natural n, List<ScuPortals.Island> mains) {
        for (ScuPortals.Island m : mains) {
            double dx = n.x() - m.x(), dz = n.z() - m.z(), lim = m.radius() + n.reach() + 24;
            if (dx * dx + dz * dz < lim * lim) return true;
        }
        return false;
    }

    /** Every generated natural island whose footprint may touch the block rectangle. */
    public static List<Natural> near(long salt, int minX, int minZ, int maxX, int maxZ, List<ScuPortals.Island> mains) {
        int pad = (int) Math.ceil(MAX_RADIUS * WARP) + 4;
        int cx0 = Math.floorDiv(minX - pad, CELL), cx1 = Math.floorDiv(maxX + pad, CELL);
        int cz0 = Math.floorDiv(minZ - pad, CELL), cz1 = Math.floorDiv(maxZ + pad, CELL);
        List<Natural> out = new ArrayList<>();
        for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++) {
            Natural n = cell(salt, cx, cz);
            if (n == null) continue;
            double nx = clamp(n.x(), minX, maxX), nz = clamp(n.z(), minZ, maxZ), dx = nx - n.x(), dz = nz - n.z();
            if (dx * dx + dz * dz > n.reach() * n.reach()) continue;
            if (suppressed(n, mains)) continue;
            out.add(n);
        }
        return out;
    }

    /** Warped normalised distance of a column from an island centre (< 1 = inside). */
    static double dist(SimplexNoise[] nz, Natural n, int x, int z) {
        double dx = x - n.x(), dz = z - n.z();
        double d = Math.sqrt(dx * dx + dz * dz) / n.radius();
        if (d > WARP + 0.1) return d;
        return d + 0.14 * nz[1].getValue(x / 48.0, z / 48.0) + 0.06 * nz[1].getValue(x / 17.0 + 31.7, z / 17.0 - 11.3);
    }

    /** Column of the island set at x/z: fills out[0] = top (grass y), out[1] = bottom; false when the column is empty. */
    public static boolean column(long salt, List<Natural> ns, int x, int z, int[] out) {
        if (ns.isEmpty()) return false;
        SimplexNoise[] nz = noise(salt);
        double wSum = 0, tSum = 0;
        int bottom = Integer.MAX_VALUE;
        for (Natural n : ns) {
            double d = dist(nz, n, x, z);
            if (d >= 1.0) continue;
            double edge = 1.0 - d;
            double hill = n.radius() * 0.05 * smooth(edge / 0.6) * (0.6 + 0.4 * nz[2].getValue(x / 60.0, z / 60.0))
                + 2.0 * nz[2].getValue(x / 23.0 + 7.1, z / 23.0 - 3.3) * Math.min(1.0, edge * 4);
            double t = n.top() + hill;
            if (edge < 0.08) t -= (0.08 - edge) / 0.08 * 3.0;
            double rough = Math.max(0, nz[3].getValue(x / 11.0, z / 11.0)) * 4 + nz[3].getValue(x / 5.0, z / 5.0);
            int b = (int) Math.floor(n.top() - (3 + n.depth() * Math.pow(edge, 0.55)) - rough * Math.min(1.0, edge * 5));
            double w = Math.max(1e-3, edge);
            wSum += w;
            tSum += w * t;
            bottom = Math.min(bottom, b);
        }
        if (wSum <= 0) return false;
        int top = (int) Math.round(tSum / wSum);
        if (top - bottom < 3) bottom = top - 3;
        out[0] = top;
        out[1] = bottom;
        return true;
    }

    static double smooth(double v) { v = clamp(v, 0, 1); return v * v * (3 - 2 * v); }

    /** Cave pocket test inside an island column (pure). */
    public static boolean pocket(long salt, int x, int y, int z, int top, int bottom) {
        if (y <= bottom + 3 || y >= top - 7) return false;
        return noise(salt)[4].getValue(x / 15.0, y / 9.0, z / 15.0) > 0.6;
    }

    /** Writes the natural islands into a chunk (stone; the surface rule, carvers and biome features finish it). */
    public static void stamp(ChunkAccess chunk, long salt, List<ScuPortals.Island> mains) {
        ChunkPos cp = chunk.getPos();
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        List<Natural> ns = near(salt, x0, z0, x0 + 15, z0 + 15, mains);
        if (ns.isEmpty()) return;
        int minY = chunk.getMinY() + 1, maxY = chunk.getMaxY();
        int[] col = new int[2];
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) for (int lz = 0; lz < 16; lz++) {
            int x = x0 + lx, z = z0 + lz;
            if (!column(salt, ns, x, z, col)) continue;
            int top = Math.min(maxY, col[0]), bottom = Math.max(minY, col[1]);
            for (int y = bottom; y <= top; y++) {
                if (pocket(salt, x, y, z, top, bottom)) continue;
                chunk.setBlockState(m.set(x, y, z), STONE);
            }
        }
    }

    /** Analytic surface (top block y) at a column, or Integer.MIN_VALUE when there is no natural island there. */
    public static int surfaceAt(long salt, int x, int z, List<ScuPortals.Island> mains) {
        List<Natural> ns = near(salt, x, z, x, z, mains);
        int[] col = new int[2];
        return column(salt, ns, x, z, col) ? col[0] : Integer.MIN_VALUE;
    }

    private ScuNaturalIslands() {}
}
