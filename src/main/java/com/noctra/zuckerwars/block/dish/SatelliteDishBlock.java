package com.noctra.zuckerwars.block.dish;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;

/**
 * update6 Satellite Dish. The block is the black/blue command-block-like core (full collision, drops itself, pickaxe); the GeckoLib
 * block-entity renderer draws the 5-block-tall dish (legs, mast, reflector, emitter) above it, pointing at the sky. It needs 4 free
 * blocks above to be placed. Any redstone signal reaching the core starts the summon (see {@link SatelliteDishBlockEntity}).
 */
public class SatelliteDishBlock extends BaseEntityBlock {
    public static final MapCodec<SatelliteDishBlock> CODEC = simpleCodec(SatelliteDishBlock::new);
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final int CLEARANCE = 4;

    public SatelliteDishBlock(BlockBehaviour.Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        if (!hasClearance(ctx.getLevel(), ctx.getClickedPos())) return null;
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    /** True when the 4 blocks above are replaceable (the dish model stands there). */
    public static boolean hasClearance(Level level, BlockPos pos) {
        for (int i = 1; i <= CLEARANCE; i++) {
            BlockPos p = pos.above(i);
            if (p.getY() > level.getMaxY()) return false;
            if (!level.getBlockState(p).canBeReplaced()) return false;
        }
        return true;
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SatelliteDishBlockEntity(pos, state); }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlocks.SATELLITE_DISH_BE.get(), level.isClientSide() ? SatelliteDishBlockEntity::clientTick : SatelliteDishBlockEntity::serverTick);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean moved) {
        if (!level.isClientSide() && level.hasNeighborSignal(pos) && level.getBlockEntity(pos) instanceof SatelliteDishBlockEntity be) be.powered();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide() && !old.is(this) && level.hasNeighborSignal(pos) && level.getBlockEntity(pos) instanceof SatelliteDishBlockEntity be) be.powered();
    }

    /** Circuit electricity on the core: electric sparks crawling over the faces. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource r) {
        int n = 1 + r.nextInt(2);
        for (int i = 0; i < n; i++) {
            Direction f = Direction.getRandom(r);
            if (f == Direction.DOWN) continue;
            double x = pos.getX() + 0.5 + f.getStepX() * 0.52 + (f.getStepX() == 0 ? (r.nextDouble() - 0.5) * 0.9 : 0);
            double y = pos.getY() + 0.5 + f.getStepY() * 0.52 + (f.getStepY() == 0 ? (r.nextDouble() - 0.5) * 0.9 : 0);
            double z = pos.getZ() + 0.5 + f.getStepZ() * 0.52 + (f.getStepZ() == 0 ? (r.nextDouble() - 0.5) * 0.9 : 0);
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, (r.nextDouble() - 0.5) * 0.05, 0.01, (r.nextDouble() - 0.5) * 0.05);
        }
        if (level.getBlockEntity(pos) instanceof SatelliteDishBlockEntity be) be.clientParticles(r);
    }
}
