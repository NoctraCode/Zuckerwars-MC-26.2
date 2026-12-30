package com.noctra.zuckerwars.block.turret;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * update10 (Step 2): Placeable & minable High Voltage AI Sentry Turret block.
 * Anchors a living HighVoltageSentryTurret entity so Zuckerborg mobs can target and attack it,
 * holds the dispenser-style 3x3 Blaze Powder inventory, and requires redstone power or a lever.
 */
public class HighVoltageSentryBlock extends BaseEntityBlock {
    public static final MapCodec<HighVoltageSentryBlock> CODEC = simpleCodec(HighVoltageSentryBlock::new);
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 16.0, 14.0);

    public HighVoltageSentryBlock(Properties props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HighVoltageSentryBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof HighVoltageSentryBlockEntity be) {
            if (placer instanceof Player p) be.setOwner(p.getUUID());
            boolean pwr = PortableSentryBlock.hasPower(level, pos);
            if (state.getValue(POWERED) != pwr) level.setBlock(pos, state.setValue(POWERED, pwr), Block.UPDATE_ALL);
            be.ensureTurretSpawned();
            be.syncPower(pwr);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean moved) {
        super.neighborChanged(state, level, pos, block, orientation, moved);
        if (level.isClientSide()) return;
        boolean pwr = PortableSentryBlock.hasPower(level, pos);
        if (state.getValue(POWERED) != pwr) {
            level.setBlock(pos, state.setValue(POWERED, pwr), Block.UPDATE_ALL);
        }
        if (level.getBlockEntity(pos) instanceof HighVoltageSentryBlockEntity be) {
            be.syncPower(pwr);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof HighVoltageSentryBlockEntity be) {
            if (!be.isOwner(player)) {
                if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.zuckerwars.sentry.not_owner"));
                return InteractionResult.FAIL;
            }
            if (player instanceof ServerPlayer sp) {
                sp.openMenu(be, buf -> {
                    buf.writeBoolean(true);
                    buf.writeBlockPos(pos);
                    buf.writeInt(-1);
                });
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, ModBlocks.HIGH_VOLTAGE_AI_SENTRY_TURRET_BE.get(), HighVoltageSentryBlockEntity::serverTick);
    }
}
