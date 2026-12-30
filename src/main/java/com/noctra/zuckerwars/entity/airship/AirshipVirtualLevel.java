package com.noctra.zuckerwars.entity.airship;

import java.util.Comparator;
import java.util.PriorityQueue;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * update11 Step 1: Virtual Sub-World Adapter for working vanilla blocks & redstone on SCU Airship: Galleon.
 * Handles local BlockState storage, redstone signal propagation, scheduled tick delays (buttons, repeaters,
 * pressure plates, lamps), and notifies AirshipRedstoneBridge on neighbor updates.
 */
public class AirshipVirtualLevel implements BlockGetter {
    private record ScheduledTick(BlockPos pos, long executeTick, Runnable action) {}

    private final AirshipEntity airship;
    private final AirshipBlockGrid grid;
    private final PriorityQueue<ScheduledTick> tickQueue = new PriorityQueue<>(Comparator.comparingLong(ScheduledTick::executeTick));
    private long virtualTick = 0L;

    public AirshipVirtualLevel(AirshipEntity airship, AirshipBlockGrid grid) {
        this.airship = airship;
        this.grid = grid;
    }

    public AirshipBlockGrid getGrid() {
        return grid;
    }

    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return grid.getBlockEntity(pos);
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return grid.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return Fluids.EMPTY.defaultFluidState();
    }

    @Override
    public int getHeight() {
        return AirshipBlockGrid.MAX_Y - AirshipBlockGrid.MIN_Y + 1;
    }

    @Override
    public int getMinY() {
        return AirshipBlockGrid.MIN_Y;
    }

    public boolean setBlock(BlockPos pos, BlockState state) {
        if (!grid.setBlockState(pos, state)) return false;
        recomputeRedstoneNetwork();
        updateNeighborsAt(pos, state.getBlock());
        airship.markGridDirty(pos, state);
        return true;
    }

    public void scheduleTick(BlockPos pos, int delayTicks, Runnable action) {
        tickQueue.add(new ScheduledTick(pos.immutable(), virtualTick + Math.max(1, delayTicks), action));
    }

    public void tick() {
        virtualTick++;
        while (!tickQueue.isEmpty() && tickQueue.peek().executeTick() <= virtualTick) {
            ScheduledTick st = tickQueue.poll();
            if (st != null) st.action().run();
        }
    }

    /** Compute redstone signal emitted by a block at {@code pos}. */
    public int getDirectSignal(BlockPos pos) {
        BlockState st = getBlockState(pos);
        if (st.isAir()) return 0;
        if (st.is(Blocks.REDSTONE_BLOCK)) return 15;
        if (st.getBlock() instanceof RedstoneTorchBlock) {
            return st.hasProperty(BlockStateProperties.LIT) && st.getValue(BlockStateProperties.LIT) ? 15 : 0;
        }
        if (st.getBlock() instanceof LeverBlock) {
            return st.hasProperty(BlockStateProperties.POWERED) && st.getValue(BlockStateProperties.POWERED) ? 15 : 0;
        }
        if (st.getBlock() instanceof ButtonBlock) {
            return st.hasProperty(BlockStateProperties.POWERED) && st.getValue(BlockStateProperties.POWERED) ? 15 : 0;
        }
        if (st.getBlock() instanceof PressurePlateBlock) {
            return st.hasProperty(BlockStateProperties.POWERED) && st.getValue(BlockStateProperties.POWERED) ? 15 : 0;
        }
        if (st.getBlock() instanceof RedStoneWireBlock) {
            return st.hasProperty(BlockStateProperties.POWER) ? st.getValue(BlockStateProperties.POWER) : 0;
        }
        if (st.getBlock() instanceof RepeaterBlock) {
            return st.hasProperty(BlockStateProperties.POWERED) && st.getValue(BlockStateProperties.POWERED) ? 15 : 0;
        }
        return 0;
    }

    /** Best redstone signal received at {@code pos} from itself or any of its 6 orthogonal neighbors. */
    public int getBestNeighborSignal(BlockPos pos) {
        int best = getDirectSignal(pos);
        for (Direction dir : Direction.values()) {
            best = Math.max(best, getDirectSignal(pos.relative(dir)));
        }
        return best;
    }

    /** Recompute redstone wire power levels & redstone lamp lit states across placed blocks. */
    public void recomputeRedstoneNetwork() {
        // Propagate wire power up to 15 hops
        for (int pass = 0; pass < 16; pass++) {
            boolean anyChanged = false;
            for (var entry : grid.getAllBlocks().entrySet()) {
                BlockPos pos = entry.getKey();
                BlockState st = entry.getValue();
                if (st.getBlock() instanceof RedStoneWireBlock && st.hasProperty(BlockStateProperties.POWER)) {
                    int maxPower = 0;
                    for (Direction dir : Direction.values()) {
                        BlockPos n = pos.relative(dir);
                        BlockState ns = getBlockState(n);
                        if (ns.getBlock() instanceof RedStoneWireBlock && ns.hasProperty(BlockStateProperties.POWER)) {
                            maxPower = Math.max(maxPower, ns.getValue(BlockStateProperties.POWER) - 1);
                        } else {
                            maxPower = Math.max(maxPower, getDirectSignal(n));
                        }
                    }
                    int cur = st.getValue(BlockStateProperties.POWER);
                    if (cur != maxPower) {
                        grid.setBlockState(pos, st.setValue(BlockStateProperties.POWER, maxPower));
                        anyChanged = true;
                    }
                } else if (st.getBlock() instanceof RedstoneLampBlock && st.hasProperty(BlockStateProperties.LIT)) {
                    boolean shouldLit = getBestNeighborSignal(pos) > 0;
                    if (st.getValue(BlockStateProperties.LIT) != shouldLit) {
                        grid.setBlockState(pos, st.setValue(BlockStateProperties.LIT, shouldLit));
                        airship.markGridDirty(pos, st.setValue(BlockStateProperties.LIT, shouldLit));
                        anyChanged = true;
                    }
                }
            }
            if (!anyChanged) break;
        }
    }

    /** Toggle a placed lever or press a placed button on the airship deck. */
    public boolean interactBlock(BlockPos pos) {
        BlockState st = getBlockState(pos);
        if (st.getBlock() instanceof LeverBlock && st.hasProperty(BlockStateProperties.POWERED)) {
            boolean next = !st.getValue(BlockStateProperties.POWERED);
            setBlock(pos, st.setValue(BlockStateProperties.POWERED, next));
            return true;
        }
        if (st.getBlock() instanceof ButtonBlock && st.hasProperty(BlockStateProperties.POWERED)) {
            if (!st.getValue(BlockStateProperties.POWERED)) {
                setBlock(pos, st.setValue(BlockStateProperties.POWERED, true));
                scheduleTick(pos, 20, () -> {
                    BlockState cur = getBlockState(pos);
                    if (cur.getBlock() instanceof ButtonBlock && cur.getValue(BlockStateProperties.POWERED)) {
                        setBlock(pos, cur.setValue(BlockStateProperties.POWERED, false));
                    }
                });
            }
            return true;
        }
        return false;
    }

    /** Called by AirshipDeckPhysics when a player steps onto a placed pressure plate. */
    public void onEntityStepOn(BlockPos pos) {
        BlockState st = getBlockState(pos);
        if (st.getBlock() instanceof PressurePlateBlock && st.hasProperty(BlockStateProperties.POWERED)) {
            if (!st.getValue(BlockStateProperties.POWERED)) {
                setBlock(pos, st.setValue(BlockStateProperties.POWERED, true));
                scheduleTick(pos, 20, () -> {
                    BlockState cur = getBlockState(pos);
                    if (cur.getBlock() instanceof PressurePlateBlock && cur.getValue(BlockStateProperties.POWERED)) {
                        setBlock(pos, cur.setValue(BlockStateProperties.POWERED, false));
                    }
                });
            }
        }
    }

    public void updateNeighborsAt(BlockPos pos, Block sourceBlock) {
        airship.getRedstoneBridge().onVirtualBlockChanged(pos, this);
    }
}
