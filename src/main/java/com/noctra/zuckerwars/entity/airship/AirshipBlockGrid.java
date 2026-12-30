package com.noctra.zuckerwars.entity.airship;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Local-space integer BlockState & BlockEntity storage for SCU Airship: Galleon (35b long x 9b hull height).
 * Bounded to the interior & upper deck volume, persisted in AirshipEntity NBT.
 */
public class AirshipBlockGrid {
    public static final int MIN_X = -4, MAX_X = 4;
    public static final int MIN_Y = 2,  MAX_Y = 11;
    public static final int MIN_Z = -17, MAX_Z = 17;

    private final Map<BlockPos, BlockState> blocks = new HashMap<>();
    private final Map<BlockPos, BlockEntity> blockEntities = new HashMap<>();

    public boolean inBounds(BlockPos pos) {
        return pos.getX() >= MIN_X && pos.getX() <= MAX_X
            && pos.getY() >= MIN_Y && pos.getY() <= MAX_Y
            && pos.getZ() >= MIN_Z && pos.getZ() <= MAX_Z;
    }

    public BlockState getBlockState(BlockPos pos) {
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return blockEntities.get(pos);
    }

    public boolean setBlockState(BlockPos pos, BlockState state) {
        if (!inBounds(pos)) return false;
        BlockPos imm = pos.immutable();
        BlockState prev = blocks.getOrDefault(imm, Blocks.AIR.defaultBlockState());
        if (prev.equals(state)) return false;
        if (state.isAir()) {
            blocks.remove(imm);
            blockEntities.remove(imm);
        } else {
            blocks.put(imm, state);
            if (state.getBlock() instanceof EntityBlock eb) {
                BlockEntity be = eb.newBlockEntity(imm, state);
                if (be != null) blockEntities.put(imm, be);
            } else {
                blockEntities.remove(imm);
            }
        }
        return true;
    }

    public Map<BlockPos, BlockState> getAllBlocks() {
        return Collections.unmodifiableMap(blocks);
    }

    public Map<BlockPos, BlockEntity> getAllBlockEntities() {
        return Collections.unmodifiableMap(blockEntities);
    }

    public void clear() {
        blocks.clear();
        blockEntities.clear();
    }

    public CompoundTag saveToTag() {
        CompoundTag root = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            if (e.getValue().isAir()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("x", e.getKey().getX());
            entry.putInt("y", e.getKey().getY());
            entry.putInt("z", e.getKey().getZ());
            entry.put("state", NbtUtils.writeBlockState(e.getValue()));
            list.add(entry);
        }
        root.put("blocks", list);
        return root;
    }

    public void loadFromTag(CompoundTag root) {
        clear();
        ListTag list = root.getListOrEmpty("blocks");
        for (int i = 0; i < list.size(); i++) {
            Tag raw = list.get(i);
            if (!(raw instanceof CompoundTag entry)) continue;
            BlockPos pos = new BlockPos(entry.getIntOr("x", 0), entry.getIntOr("y", 8), entry.getIntOr("z", 0));
            CompoundTag stTag = entry.getCompoundOrEmpty("state");
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, stTag);
            if (!state.isAir() && inBounds(pos)) {
                setBlockState(pos, state);
            }
        }
    }
}
