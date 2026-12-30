package com.noctra.zuckerwars.entity.airship;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.BlockPos;

/**
 * Event-driven Redstone-to-Airship System Integration for 35b x 9b SCU Airship: Galleon.
 */
public class AirshipRedstoneBridge {
    public enum Terminal {
        RAMP_CONTROL(new BlockPos(3, 8, 0)),
        TURRET_FIRE_ALL(new BlockPos(0, 8, 10)),
        PORT_BROADSIDE(new BlockPos(-3, 5, 0)),
        STARBOARD_BROADSIDE(new BlockPos(3, 5, 0)),
        BOW_TURRETS(new BlockPos(0, 8, -16)),
        STERN_TURRETS(new BlockPos(0, 8, 16)),
        UPPER_CORNERS(new BlockPos(0, 8, 0)),
        SHIP_ALARM(new BlockPos(0, 8, 11));

        public final BlockPos localPos;
        Terminal(BlockPos localPos) { this.localPos = localPos; }
    }

    private final AirshipEntity airship;
    private final Map<Terminal, Integer> prevSignals = new EnumMap<>(Terminal.class);

    public AirshipRedstoneBridge(AirshipEntity airship) {
        this.airship = airship;
        for (Terminal t : Terminal.values()) {
            prevSignals.put(t, 0);
        }
    }

    /** Event-driven hook invoked by AirshipVirtualLevel#updateNeighborsAt. */
    public void onVirtualBlockChanged(BlockPos changedPos, AirshipVirtualLevel vLevel) {
        for (Terminal t : Terminal.values()) {
            if (manhattan(changedPos, t.localPos) <= 2) {
                int prev = prevSignals.getOrDefault(t, 0);
                int sig = vLevel.getBestNeighborSignal(t.localPos);
                if (sig != prev) {
                    prevSignals.put(t, sig);
                    airship.onRedstoneTerminalChanged(t, prev, sig);
                }
            }
        }
        airship.refreshHardpointRedstonePower(vLevel);
    }

    public int getSignal(Terminal t) {
        return prevSignals.getOrDefault(t, 0);
    }

    public boolean isPowered(Terminal t) {
        return getSignal(t) > 0;
    }

    private static int manhattan(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getZ() - b.getZ());
    }
}
