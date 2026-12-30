package com.noctra.zuckerwars.simulation;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** update7: fallback simulated block (block-entity blocks and classes that could not be copied): same properties, vanilla shape. */
public class SimulatedPlainBlock extends Block {
    public static final MapCodec<SimulatedPlainBlock> CODEC = simpleCodec(p -> new SimulatedPlainBlock(p, null));
    final Block vanilla;

    public SimulatedPlainBlock(BlockBehaviour.Properties p, Block vanilla) { super(p); this.vanilla = vanilla; }

    @Override
    protected MapCodec<? extends Block> codec() { return CODEC; }

    VoxelShape shapeOf(BlockState state) {
        if (vanilla == null) return null;
        try { return vanilla.defaultBlockState().getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO); } catch (Throwable t) { return null; }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        VoxelShape s = shapeOf(state);
        return s != null ? s : super.getShape(state, level, pos, ctx);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (vanilla == null) return super.getCollisionShape(state, level, pos, ctx);
        try { return vanilla.defaultBlockState().getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO); } catch (Throwable t) { return super.getCollisionShape(state, level, pos, ctx); }
    }
}
