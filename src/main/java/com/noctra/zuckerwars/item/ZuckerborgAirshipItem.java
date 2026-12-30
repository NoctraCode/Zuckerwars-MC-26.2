package com.noctra.zuckerwars.item;

import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** update15: Deploy/spawn item for the hostile Zuckerborg Airship Galleon. */
public class ZuckerborgAirshipItem extends Item {
    public ZuckerborgAirshipItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (level instanceof ServerLevel sl) {
            BlockPos pos = ctx.getClickedPos().above(14);
            ZuckerborgAirshipEntity ship = ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.SPAWN_ITEM_USE);
            if (ship != null) {
                float yaw = ctx.getPlayer() != null ? ctx.getPlayer().getYRot() : 0f;
                ship.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0f);
                if (ctx.getItemInHand().has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
                    ship.setCustomName(ctx.getItemInHand().getHoverName());
                    ship.setCustomNameVisible(true);
                }
                sl.addFreshEntity(ship);
                sl.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.0f, 0.75f);
                if (ctx.getPlayer() != null && !ctx.getPlayer().getAbilities().instabuild) {
                    ctx.getItemInHand().shrink(1);
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.SUCCESS;
    }
}
