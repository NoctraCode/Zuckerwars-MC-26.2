package com.noctra.zuckerwars.block.scu;

import java.util.HashSet;
import java.util.Set;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * SCU Beacon pyramid rules (pure apart from block lookups; GameTested). Layer n (1..5) is the (2n+1)^2 square at y - n. Tiers:
 * copper (all 8 oxidation / waxed full-block variants) 1, iron 2, redstone 3, gold 4, diamond 5, emerald 6. Mixed bases use the
 * lowest tier present; the first layer containing any other block ends the count. Beam: only y+1..y+8 must be free of opaque
 * blocks (light dampening >= 15; stained / tinted glass never blocks).
 */
public final class ScuPyramid {
    public static final int MAX_LAYERS = 5, CLEARANCE = 8;
    public static final String[] TIER_KEYS = {"none", "copper", "iron", "redstone", "gold", "diamond", "emerald"};

    public record Result(int layers, int tier) {
        public static final Result NONE = new Result(0, 0);
    }

    private static volatile Set<Block> copper;

    static Set<Block> copper() {
        Set<Block> c = copper;
        if (c == null) {
            c = new HashSet<>(Blocks.COPPER_BLOCK.asList());
            copper = c;
        }
        return c;
    }

    /** Material tier of a base block, 0 if it is not a pyramid block. */
    public static int tierOf(BlockState s) {
        Block b = s.getBlock();
        if (copper().contains(b)) return 1;
        if (b == Blocks.IRON_BLOCK) return 2;
        if (b == Blocks.REDSTONE_BLOCK) return 3;
        if (b == Blocks.GOLD_BLOCK) return 4;
        if (b == Blocks.DIAMOND_BLOCK) return 5;
        if (b == Blocks.EMERALD_BLOCK) return 6;
        return 0;
    }

    public static Result scan(BlockGetter level, BlockPos pos, int minBuildY) {
        int layers = 0, tier = 7;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int n = 1; n <= MAX_LAYERS; n++) {
            int y = pos.getY() - n;
            if (y < minBuildY) break;
            int layerTier = 7;
            boolean ok = true;
            for (int dx = -n; dx <= n && ok; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    int t = tierOf(level.getBlockState(m.set(pos.getX() + dx, y, pos.getZ() + dz)));
                    if (t == 0) { ok = false; break; }
                    layerTier = Math.min(layerTier, t);
                }
            }
            if (!ok) break;
            layers = n;
            tier = Math.min(tier, layerTier);
        }
        return layers == 0 ? Result.NONE : new Result(layers, tier);
    }

    /** The 8 blocks above are clear for the beam (no build-height check beyond that). */
    public static boolean beamClear(BlockGetter level, BlockPos pos) {
        for (int i = 1; i <= CLEARANCE; i++) {
            BlockState s = level.getBlockState(pos.above(i));
            if (blocksBeam(s)) return false;
        }
        return true;
    }

    public static boolean blocksBeam(BlockState s) {
        if (s.is(Blocks.TINTED_GLASS) || s.getBlock() instanceof StainedGlassBlock || s.getBlock() instanceof StainedGlassPaneBlock) return false;
        return s.getLightDampening() >= 15;
    }

    /** Spec formula: 24 * 2^(layers - 1) (24/48/96/192/384). */
    public static double specRadius(int layers) { return layers < 1 ? 0 : 24.0 * (1 << (Math.min(MAX_LAYERS, layers) - 1)); }

    /** Configured radius (defaults = the spec formula). */
    public static double radius(int layers) { return ZuckerwarsConfig.scuRadius(layers); }

    private ScuPyramid() {}
}
