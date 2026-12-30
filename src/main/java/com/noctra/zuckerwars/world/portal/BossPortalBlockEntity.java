package com.noctra.zuckerwars.world.portal;

import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Carries the BER (GPU swirl shader). Server side it removes itself within 20 ticks if no live portal record owns it (orphan). */
public class BossPortalBlockEntity extends BlockEntity {
    private int age;

    public BossPortalBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.BOSS_PORTAL_BE.get(), pos, state); }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BossPortalBlockEntity be) {
        be.age++;
        if (be.age % 10 != 0 || !(level instanceof ServerLevel sl)) return;
        if (!BossPortalManager.get(sl.getServer()).owns(sl, pos)) sl.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }
}
