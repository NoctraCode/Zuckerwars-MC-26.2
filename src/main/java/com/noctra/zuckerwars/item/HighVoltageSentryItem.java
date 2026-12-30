package com.noctra.zuckerwars.item;

import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;

/** update10 (Step 2): BlockItem for the placeable/minable High Voltage AI Sentry Turret block. */
public class HighVoltageSentryItem extends BlockItem {
    public HighVoltageSentryItem(Properties props) {
        super(ModBlocks.HIGH_VOLTAGE_AI_SENTRY_TURRET.get(), props);
    }

    @Override
    public InteractionResult place(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        if (!ctx.getLevel().getBlockState(pos.above()).canBeReplaced()) {
            return InteractionResult.FAIL;
        }
        return super.place(ctx);
    }
}
