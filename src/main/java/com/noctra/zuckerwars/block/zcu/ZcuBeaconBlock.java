package com.noctra.zuckerwars.block.zcu;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.noctra.zuckerwars.block.scu.ScuBeaconBlock;
import com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity;
import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** update7 ZCU Beacon block: the SCU Beacon's behaviour with a ZCU block entity (opens the same menu type). */
public class ZcuBeaconBlock extends ScuBeaconBlock {
    public static final MapCodec<ZcuBeaconBlock> CODEC = simpleCodec(ZcuBeaconBlock::new);

    public ZcuBeaconBlock(BlockBehaviour.Properties p) { super(p); }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ZcuBeaconBlockEntity(pos, state); }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, ModBlocks.ZCU_BEACON_BE.get(), ScuBeaconBlockEntity::serverTick);
    }
}
