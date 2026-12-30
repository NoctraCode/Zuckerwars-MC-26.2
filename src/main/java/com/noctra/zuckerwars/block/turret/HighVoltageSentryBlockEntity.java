package com.noctra.zuckerwars.block.turret;

import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * update10 (Step 2): BlockEntity for the placeable High Voltage AI Sentry Turret block.
 * Stores owner, 3-way firing mode, redstone power state, dispenser-style 3x3 Blaze Powder inventory,
 * and manages the linked living HighVoltageSentryTurret entity.
 */
public class HighVoltageSentryBlockEntity extends BlockEntity implements MenuProvider {
    private @Nullable UUID ownerUuid;
    private @Nullable UUID turretUuid;
    private int firingMode = HighVoltageSentryTurret.MODE_HOSTILE_MOBS;
    private boolean powered;
    private boolean turretDestroyedByCombat;

    private final SimpleContainer ammo = new SimpleContainer(HighVoltageSentryTurret.INV_SIZE) {
        @Override
        public void setChanged() {
            super.setChanged();
            HighVoltageSentryBlockEntity.this.setChanged();
        }
    };

    private final ContainerData menuData = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) {
                case 0 -> firingMode;
                case 1 -> countAmmo();
                case 2 -> powered ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int i, int v) {
            if (i == 0) setFiringMode(v);
        }
        @Override public int getCount() { return 3; }
    };

    public HighVoltageSentryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.HIGH_VOLTAGE_AI_SENTRY_TURRET_BE.get(), pos, state);
    }

    public SimpleContainer inventory() { return ammo; }
    public void setOwner(@Nullable UUID uuid) { this.ownerUuid = uuid; setChanged(); }
    public @Nullable UUID ownerUuid() { return ownerUuid; }
    public boolean isOwner(Player p) { return ownerUuid == null || ownerUuid.equals(p.getUUID()) || p.isCreative(); }

    public int firingMode() { return firingMode; }
    public void setFiringMode(int mode) {
        this.firingMode = (mode == HighVoltageSentryTurret.MODE_OTHER_PLAYERS || mode == HighVoltageSentryTurret.MODE_EVERY_ENTITY)
            ? mode : HighVoltageSentryTurret.MODE_HOSTILE_MOBS;
        setChanged();
        HighVoltageSentryTurret t = linkedTurret();
        if (t != null) t.setFiringMode(this.firingMode);
    }
    public void cycleFiringMode() {
        setFiringMode((firingMode + 1) % 3);
    }

    public boolean isPowered() { return powered; }

    public void syncPower(boolean pwr) {
        this.powered = pwr;
        HighVoltageSentryTurret t = linkedTurret();
        if (t != null) t.setPowered(pwr);
    }

    public int countAmmo() {
        int total = 0;
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            ItemStack st = ammo.getItem(i);
            if (st.is(Items.BLAZE_POWDER)) total += st.getCount();
        }
        return total;
    }

    public boolean consumeAmmo(int needed) {
        if (needed <= 0) return true;
        if (countAmmo() < needed) return false;
        int rem = needed;
        for (int i = 0; i < ammo.getContainerSize() && rem > 0; i++) {
            ItemStack st = ammo.getItem(i);
            if (!st.is(Items.BLAZE_POWDER)) continue;
            int take = Math.min(rem, st.getCount());
            st.shrink(take);
            rem -= take;
        }
        ammo.setChanged();
        return true;
    }

    public @Nullable HighVoltageSentryTurret linkedTurret() {
        if (!(this.level instanceof ServerLevel sl) || turretUuid == null) return null;
        Entity e = sl.getEntity(turretUuid);
        return e instanceof HighVoltageSentryTurret s && s.isAlive() ? s : null;
    }

    public void onLinkedTurretKilled() {
        this.turretDestroyedByCombat = true;
        this.turretUuid = null;
        if (this.level instanceof ServerLevel sl && sl.getBlockState(worldPosition).is(ModBlocks.HIGH_VOLTAGE_AI_SENTRY_TURRET.get())) {
            sl.destroyBlock(worldPosition, true);
        }
    }

    public @Nullable HighVoltageSentryTurret ensureTurretSpawned() {
        if (!(this.level instanceof ServerLevel sl) || turretDestroyedByCombat) return null;
        HighVoltageSentryTurret existing = linkedTurret();
        if (existing != null) return existing;
        HighVoltageSentryTurret t = ModEntities.HIGH_VOLTAGE_SENTRY_TURRET.get().create(sl, EntitySpawnReason.EVENT);
        if (t == null) return null;
        t.setPos(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5);
        t.setHomePos(worldPosition);
        if (ownerUuid != null) t.setOwner(ownerUuid);
        t.setFiringMode(firingMode);
        t.setPowered(powered);
        t.setPersistenceRequired();
        sl.addFreshEntity(t);
        this.turretUuid = t.getUUID();
        setChanged();
        return t;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HighVoltageSentryBlockEntity be) {
        if (!(level instanceof ServerLevel)) return;
        boolean pwr = PortableSentryBlock.hasPower(level, pos);
        if (be.powered != pwr) {
            be.powered = pwr;
            if (state.getValue(HighVoltageSentryBlock.POWERED) != pwr) {
                level.setBlock(pos, state.setValue(HighVoltageSentryBlock.POWERED, pwr), 3);
            }
        }
        HighVoltageSentryTurret t = be.ensureTurretSpawned();
        if (t != null) {
            t.setPowered(pwr);
            if (t.firingMode() != be.firingMode) t.setFiringMode(be.firingMode);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (this.level instanceof ServerLevel sl) {
            Containers.dropContents(sl, pos, this.ammo);
            HighVoltageSentryTurret t = linkedTurret();
            if (t != null) t.discard();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (ownerUuid != null) out.putString("Owner", ownerUuid.toString());
        if (turretUuid != null) out.putString("TurretUuid", turretUuid.toString());
        out.putInt("FiringMode", firingMode);
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            ItemStack st = ammo.getItem(i);
            out.putInt("Ammo_" + i, st.is(Items.BLAZE_POWDER) ? st.getCount() : 0);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        Optional<String> own = in.getString("Owner");
        if (own.isPresent() && !own.get().isEmpty()) {
            try { ownerUuid = UUID.fromString(own.get()); } catch (IllegalArgumentException ignored) {}
        }
        Optional<String> tu = in.getString("TurretUuid");
        if (tu.isPresent() && !tu.get().isEmpty()) {
            try { turretUuid = UUID.fromString(tu.get()); } catch (IllegalArgumentException ignored) {}
        }
        firingMode = in.getIntOr("FiringMode", HighVoltageSentryTurret.MODE_HOSTILE_MOBS);
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            int cnt = in.getIntOr("Ammo_" + i, 0);
            ammo.setItem(i, cnt > 0 ? new ItemStack(Items.BLAZE_POWDER, Math.min(64, cnt)) : ItemStack.EMPTY);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.zuckerwars.high_voltage_ai_sentry_turret");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SentryTurretMenu(id, inv, this.ammo, this.menuData, this.worldPosition, -1);
    }
}
