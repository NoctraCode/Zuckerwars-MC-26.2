package com.noctra.zuckerwars.block.zcube;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * update9 (Step 7): Invisible solid structural part of the 3x3x3 Simulated Z Cube multiblock.
 */
public class SimulatedZCubePartBlock extends Block {
    public SimulatedZCubePartBlock(Properties props) {
        super(props);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    public static @Nullable BlockPos findController(Level level, BlockPos from) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -2; dy <= 0; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = from.offset(dx, dy, dz);
                    if (level.getBlockState(p).is(ModBlocks.SIMULATED_Z_CUBE.get())) {
                        return p;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide()) {
            BlockPos ctrl = findController(level, pos);
            if (ctrl != null) {
                SimulatedZCubeBlock.destroyWholeCube(level, ctrl, !player.isCreative());
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
