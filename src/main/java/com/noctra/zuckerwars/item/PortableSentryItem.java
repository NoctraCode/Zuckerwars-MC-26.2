package com.noctra.zuckerwars.item;

import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;

/** update8-fixes (Step 6): BlockItem for the placeable/minable Portable AI Sentry Turret block. */
public class PortableSentryItem extends BlockItem {
    public PortableSentryItem(Properties props) {
        super(ModBlocks.PORTABLE_AI_SENTRY_TURRET.get(), props);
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
