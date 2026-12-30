package com.noctra.zuckerwars.block.zcube;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * update9 (Step 7): Placeable 3x3x3 animated rotating "Simulated Z Cube" block.
 * Bottom-center holds the controller block entity; the remaining 26 blocks of the 3x3x3 volume
 * are filled with SimulatedZCubePartBlock so the full 3x3x3 cube is solid and mineable from any face.
 */
public class SimulatedZCubeBlock extends BaseEntityBlock {
    public static final MapCodec<SimulatedZCubeBlock> CODEC = simpleCodec(SimulatedZCubeBlock::new);

    public SimulatedZCubeBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimulatedZCubeBlockEntity(pos, state);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos base = ctx.getClickedPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = base.offset(dx, dy, dz);
                    if (!level.isInWorldBounds(p) || !level.getBlockState(p).canBeReplaced(ctx)) {
                        return null;
                    }
                }
            }
        }
        return this.defaultBlockState();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) return;
        BlockState part = ModBlocks.SIMULATED_Z_CUBE_PART.get().defaultBlockState();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    BlockPos p = pos.offset(dx, dy, dz);
                    if (level.getBlockState(p).canBeReplaced()) {
                        level.setBlock(p, part, 3);
                    }
                }
            }
        }
    }

    public static void destroyWholeCube(Level level, BlockPos controllerPos, boolean dropItem) {
        if (level.isClientSide()) return;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = controllerPos.offset(dx, dy, dz);
                    BlockState bs = level.getBlockState(p);
                    if (bs.is(ModBlocks.SIMULATED_Z_CUBE.get()) || bs.is(ModBlocks.SIMULATED_Z_CUBE_PART.get())) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 35);
                    }
                }
            }
        }
        if (dropItem && level instanceof ServerLevel sl) {
            popResource(sl, controllerPos, new ItemStack(ModItems.SIMULATED_Z_CUBE.get()));
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide()) {
            destroyWholeCube(level, pos, !player.isCreative());
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
