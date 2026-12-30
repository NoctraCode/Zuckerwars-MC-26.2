package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Spawner;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Grand Admiral spawn egg: using it on a block (or a fluid surface) plays the Zuckerborg Cube cutscene instead of spawning the boss
 * outright. Spawners keep vanilla behaviour (the spawner is set to the Grand Admiral, no cutscene). /summon, dispensers and every
 * other spawn path are untouched and spawn him instantly. If anything about the cutscene cannot start, it falls back to the vanilla
 * instant spawn so the egg is never wasted.
 */
public class GrandAdmiralSpawnEgg extends SpawnEggItem {
    public GrandAdmiralSpawnEgg(Item.Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel sl)) return super.useOn(context);
        BlockPos pos = context.getClickedPos();
        if (level.getBlockEntity(pos) instanceof Spawner) return super.useOn(context); // vanilla: configure the spawner
        try {
            BlockState state = level.getBlockState(pos);
            Direction face = context.getClickedFace();
            BlockPos spot = state.getCollisionShape(level, pos).isEmpty() ? pos : pos.relative(face);
            InteractionResult r = cutscene(sl, context.getPlayer(), context.getItemInHand(), spot, face != Direction.UP && face != Direction.DOWN);
            if (r != null) return r;
        } catch (Throwable t) {
            LogUtils.getLogger().warn("Zuckerwars: spawn egg cutscene failed, spawning normally", t);
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel sl) {
            try {
                BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
                if (hit.getType() == HitResult.Type.BLOCK && level.getBlockState(hit.getBlockPos()).getBlock() instanceof LiquidBlock
                    && level.mayInteract(player, hit.getBlockPos()) && player.mayUseItemAt(hit.getBlockPos(), hit.getDirection(), player.getItemInHand(hand))) {
                    InteractionResult r = cutscene(sl, player, player.getItemInHand(hand), hit.getBlockPos(), false);
                    if (r != null) {
                        if (r == InteractionResult.SUCCESS) player.awardStat(Stats.ITEM_USED.get(this));
                        return r;
                    }
                }
            } catch (Throwable t) {
                LogUtils.getLogger().warn("Zuckerwars: spawn egg (fluid) cutscene failed, spawning normally", t);
            }
        }
        return super.use(level, player, hand);
    }

    /** Starts the cutscene; null means "could not, use the vanilla path". */
    static InteractionResult cutscene(ServerLevel sl, LivingEntity user, ItemStack stack, BlockPos spot, boolean sideFace) {
        if (stack.isEmpty() || !ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().canSpawn(sl)) return null;
        EggArrivals egg = EggArrivals.get(sl.getServer());
        if (egg.full()) return null;
        BlockPos at = spot;
        if (sideFace) { // clicked a wall: settle onto the floor below like vanilla's tryMoveDown
            for (int i = 0; i < 6 && at.getY() > sl.getMinY() + 1 && sl.getBlockState(at.below()).getCollisionShape(sl, at.below()).isEmpty(); i++) at = at.below();
        }
        ZuckerborgCube cube = ZuckerborgCube.createForEgg(sl, Vec3.atBottomCenterOf(at));
        float yaw = user != null ? user.getYRot() + 180f : 0f;
        cube.eggYaw = yaw;
        if (!sl.addFreshEntity(cube)) return null;
        egg.track(sl, cube, yaw, cube.cutsceneTicks());
        stack.consume(1, user);
        sl.gameEvent(user, GameEvent.ENTITY_PLACE, at);
        return InteractionResult.SUCCESS;
    }
}
