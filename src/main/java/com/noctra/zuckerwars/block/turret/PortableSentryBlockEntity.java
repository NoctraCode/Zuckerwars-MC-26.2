package com.noctra.zuckerwars.block.turret;

import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * update8-fixes (Step 6): BlockEntity for the Portable AI Sentry Turret block.
 * Owns the Dispenser-style 9-slot Blaze Powder inventory, firing mode (default: hostile vanilla + hostile Zuckerborg),
 * redstone power state, and lifecycle of the linked PortableSentryTurret entity.
 */
public class PortableSentryBlockEntity extends BlockEntity implements MenuProvider, Container {
    private @Nullable UUID ownerUuid;
    private @Nullable UUID turretUuid;
    private int firingMode = PortableSentryTurret.MODE_HOSTILE_MOBS;
    private boolean powered;
    private boolean turretDestroyedByCombat;

    public final SimpleContainer ammo = new SimpleContainer(PortableSentryTurret.INV_SIZE) {
        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return stack.is(Items.BLAZE_POWDER);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            PortableSentryBlockEntity.this.setChanged();
        }
    };

    public final ContainerData menuData = new ContainerData() {
        @Override
        public int get(int i) {
            return switch (i) {
                case 0 -> firingMode;
                case 1 -> countAmmo();
                case 2 -> powered ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int i, int v) {
            if (i == 0) setFiringMode(v);
        }

        @Override
        public int getCount() { return 3; }
    };

    public PortableSentryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.PORTABLE_AI_SENTRY_TURRET_BE.get(), pos, state);
        this.powered = state.hasProperty(PortableSentryBlock.POWERED) && state.getValue(PortableSentryBlock.POWERED);
    }

    public void setOwner(@Nullable UUID uuid) { this.ownerUuid = uuid; setChanged(); }
    public @Nullable UUID owner() { return ownerUuid; }
    public boolean isOwner(Player p) { return ownerUuid == null || ownerUuid.equals(p.getUUID()); }

    public int firingMode() { return firingMode; }
    public void setFiringMode(int mode) {
        this.firingMode = mode == PortableSentryTurret.MODE_OTHER_PLAYERS ? PortableSentryTurret.MODE_OTHER_PLAYERS : PortableSentryTurret.MODE_HOSTILE_MOBS;
        setChanged();
        PortableSentryTurret t = linkedTurret();
        if (t != null) t.setFiringMode(this.firingMode);
    }
    public void toggleFiringMode() {
        setFiringMode(firingMode == PortableSentryTurret.MODE_HOSTILE_MOBS ? PortableSentryTurret.MODE_OTHER_PLAYERS : PortableSentryTurret.MODE_HOSTILE_MOBS);
    }

    public boolean isPowered() { return powered; }

    public void syncPower(boolean pwr) {
        this.powered = pwr;
        PortableSentryTurret t = linkedTurret();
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

    public @Nullable PortableSentryTurret linkedTurret() {
        if (!(this.level instanceof ServerLevel sl) || turretUuid == null) return null;
        Entity e = sl.getEntity(turretUuid);
        return e instanceof PortableSentryTurret s && s.isAlive() ? s : null;
    }

    public void onLinkedTurretKilled() {
        this.turretDestroyedByCombat = true;
        this.turretUuid = null;
        if (this.level instanceof ServerLevel sl && sl.getBlockState(worldPosition).is(ModBlocks.PORTABLE_AI_SENTRY_TURRET.get())) {
            sl.destroyBlock(worldPosition, true);
        }
    }

    public @Nullable PortableSentryTurret ensureTurret(float initialYaw) {
        if (!(this.level instanceof ServerLevel sl) || turretDestroyedByCombat) return null;
        PortableSentryTurret existing = linkedTurret();
        if (existing != null) return existing;
        // Also check if a linked turret is already at this block pos (after chunk reload)
        var near = sl.getEntitiesOfClass(PortableSentryTurret.class,
            new net.minecraft.world.phys.AABB(worldPosition).inflate(0.5),
            t -> t.isAlive() && worldPosition.equals(t.homePos()));
        if (!near.isEmpty()) {
            PortableSentryTurret found = near.get(0);
            this.turretUuid = found.getUUID();
            syncTurret(found);
            return found;
        }
        PortableSentryTurret sentry = ModEntities.PORTABLE_SENTRY_TURRET.get().create(sl, EntitySpawnReason.STRUCTURE);
        if (sentry == null) return null;
        sentry.setPos(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5);
        sentry.setYRot(initialYaw);
        sentry.setHomePos(worldPosition);
        syncTurret(sentry);
        sl.addFreshEntity(sentry);
        this.turretUuid = sentry.getUUID();
        setChanged();
        return sentry;
    }

    void syncTurret(PortableSentryTurret t) {
        t.setHomePos(worldPosition);
        t.setOwner(ownerUuid);
        t.setFiringMode(firingMode);
        t.setPowered(powered);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PortableSentryBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        boolean pwr = PortableSentryBlock.hasPower(sl, pos);
        if (pwr != be.powered) {
            be.powered = pwr;
            if (state.getValue(PortableSentryBlock.POWERED) != pwr) {
                sl.setBlock(pos, state.setValue(PortableSentryBlock.POWERED, pwr), Block.UPDATE_ALL);
            }
        }
        PortableSentryTurret t = be.ensureTurret(0f);
        if (t != null) {
            t.setOwner(be.ownerUuid);
            t.setFiringMode(be.firingMode);
            t.setPowered(be.powered);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (this.level instanceof ServerLevel sl) {
            Containers.dropContents(sl, pos, this.ammo);
            PortableSentryTurret t = linkedTurret();
            if (t != null) {
                t.setHomePos(null);
                t.discard();
            }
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
        firingMode = in.getIntOr("FiringMode", PortableSentryTurret.MODE_HOSTILE_MOBS);
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            int cnt = in.getIntOr("Ammo_" + i, 0);
            ammo.setItem(i, cnt > 0 ? new ItemStack(Items.BLAZE_POWDER, Math.min(64, cnt)) : ItemStack.EMPTY);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.zuckerwars.portable_ai_sentry_turret");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SentryTurretMenu(id, inv, this.ammo, this.menuData, this.worldPosition, -1);
    }

    // Container delegation so hoppers work just like a Dispenser
    @Override public int getContainerSize() { return ammo.getContainerSize(); }
    @Override public boolean isEmpty() { return ammo.isEmpty(); }
    @Override public ItemStack getItem(int slot) { return ammo.getItem(slot); }
    @Override public ItemStack removeItem(int slot, int amount) { return ammo.removeItem(slot, amount); }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ammo.removeItemNoUpdate(slot); }
    @Override public void setItem(int slot, ItemStack stack) { ammo.setItem(slot, stack); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return ammo.canPlaceItem(slot, stack); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { ammo.clearContent(); }
}
