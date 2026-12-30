package com.noctra.zuckerwars.block.scu;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Shared "find an SCU Beacon to attack" query for Zuckerborg-affiliated mobs (TargetScuBeaconGoal and the Grand Admiral). */
public final class ScuTargeting {
    /** Nearest active SCU Beacon (registered, loaded, block entity with the "SCU" tag and a pyramid) within range, or null. */
    public static @Nullable BlockPos find(ServerLevel level, Vec3 from, double range) {
        ScuBeaconRegistry reg = ScuBeaconRegistry.get(level);
        BlockPos best = null;
        double bestD = range * range;
        for (BlockPos p : reg.all()) {
            double d = Vec3.atCenterOf(p).distanceToSqr(from);
            if (d > bestD || !level.isLoaded(p)) continue;
            if (level.getBlockEntity(p) instanceof ScuBeaconBlockEntity be && be.isScu() && be.layers() > 0) { bestD = d; best = p; }
        }
        return best;
    }

    public static boolean stillValid(ServerLevel level, BlockPos p) {
        return level.isLoaded(p) && level.getBlockEntity(p) instanceof ScuBeaconBlockEntity be && be.isScu();
    }

    private ScuTargeting() {}
}
