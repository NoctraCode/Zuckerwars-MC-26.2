package com.noctra.zuckerwars.block.scu;

import java.util.EnumSet;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * Reusable goal for goal-driven Zuckerborg-affiliated mobs: path to the nearest active SCU Beacon (ScuTargeting) and destroy it
 * once in reach (drops itself; respects the mobGriefing game rule). Add it with a priority below the player-target goals.
 * The Grand Admiral runs an FSM without goals, so he uses the same query from his own idle state instead (low priority, behind players).
 */
public class TargetScuBeaconGoal extends Goal {
    private final PathfinderMob mob;
    private final double range, speed;
    private @Nullable BlockPos target;
    private int attackTicks, nextSearch;

    public TargetScuBeaconGoal(PathfinderMob mob, double range, double speed) {
        this.mob = mob;
        this.range = range;
        this.speed = speed;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (mob.getTarget() != null || !(mob.level() instanceof ServerLevel sl)) return false;
        if (--nextSearch > 0) return false;
        nextSearch = 40;
        target = ScuTargeting.find(sl, mob.position(), range);
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && mob.getTarget() == null && mob.level() instanceof ServerLevel sl && ScuTargeting.stillValid(sl, target);
    }

    @Override
    public void start() { attackTicks = 0; if (target != null) mob.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, speed); }

    @Override
    public void stop() { target = null; mob.getNavigation().stop(); }

    @Override
    public void tick() {
        if (target == null || !(mob.level() instanceof ServerLevel sl)) return;
        Vec3 c = Vec3.atCenterOf(target);
        mob.getLookControl().setLookAt(c.x, c.y, c.z);
        if (mob.position().distanceTo(c) > 3.0) {
            if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(c.x, target.getY(), c.z, speed);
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

    public @Nullable BlockPos target() { return target; }
}
