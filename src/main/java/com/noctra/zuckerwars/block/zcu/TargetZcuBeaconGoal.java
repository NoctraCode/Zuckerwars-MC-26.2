package com.noctra.zuckerwars.block.zcu;

import java.util.EnumSet;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity;
import com.noctra.zuckerwars.block.scu.ScuBeaconRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** update7: SCU-affiliated mobs (tag zuckerwars:scu_affiliated) path to the nearest ZCU Beacon and break it. */
public class TargetZcuBeaconGoal extends Goal {
    private final PathfinderMob mob;
    private @Nullable BlockPos target;
    private int attackTicks, nextSearch;

    public TargetZcuBeaconGoal(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean isZcu(ServerLevel sl, BlockPos p) {
        return sl.isLoaded(p) && sl.getBlockEntity(p) instanceof ScuBeaconBlockEntity be && be.isZcu();
    }

    @Override
    public boolean canUse() {
        if (mob.getTarget() != null || !(mob.level() instanceof ServerLevel sl)) return false;
        if (--nextSearch > 0) return false;
        nextSearch = 40;
        BlockPos best = null;
        double bestD = 48 * 48;
        for (BlockPos p : ScuBeaconRegistry.get(sl).all()) {
            double d = Vec3.atCenterOf(p).distanceToSqr(mob.position());
            if (d < bestD && isZcu(sl, p)) { bestD = d; best = p; }
        }
        target = best;
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && mob.getTarget() == null && mob.level() instanceof ServerLevel sl && isZcu(sl, target);
    }

    @Override
    public void start() { attackTicks = 0; if (target != null) mob.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.1); }

    @Override
    public void stop() { target = null; mob.getNavigation().stop(); }

    @Override
    public void tick() {
        if (target == null || !(mob.level() instanceof ServerLevel sl)) return;
        Vec3 c = Vec3.atCenterOf(target);
        mob.getLookControl().setLookAt(c.x, c.y, c.z);
        if (mob.position().distanceTo(c) > 3.0) {
            if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(c.x, target.getY(), c.z, 1.1);
            attackTicks = 0;
            return;
        }
        mob.getNavigation().stop();
        if (++attackTicks == 1) mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (attackTicks >= 20) {
            if (sl.getGameRules().get(GameRules.MOB_GRIEFING)) sl.destroyBlock(target, true, mob);
            target = null;
        }
    }
}
