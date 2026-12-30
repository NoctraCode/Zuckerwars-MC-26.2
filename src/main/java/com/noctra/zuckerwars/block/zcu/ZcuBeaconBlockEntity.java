package com.noctra.zuckerwars.block.zcu;

import com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity;
import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * update7 ZCU Beacon: same pyramid, tiers, modes, payments and ranges as the SCU Beacon, but its effects only apply to
 * Zuckerborg-affiliated entities, and a Logical AI Core in its payment slot opens the ZCU portal (ZcuPortals).
 */
public class ZcuBeaconBlockEntity extends ScuBeaconBlockEntity {
    public ZcuBeaconBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.ZCU_BEACON_BE.get(), pos, state); }

    @Override
    public boolean isZcu() { return true; }
}
