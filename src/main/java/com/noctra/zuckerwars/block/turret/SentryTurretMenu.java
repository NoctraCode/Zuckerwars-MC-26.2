package com.noctra.zuckerwars.block.turret;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** update8 (Step 7) + update10 + update11: Dispenser-style 3x3 ammo menu for Portable, High Voltage, and AI Sentry Cannon turrets. */
public class SentryTurretMenu extends AbstractContainerMenu {
    public final Container ammo;
    public final ContainerData data;
    public final @Nullable BlockPos blockPos;
    public final int entityId;
    public final boolean ironAmmo;

    public SentryTurretMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, new SimpleContainer(PortableSentryTurret.INV_SIZE), new SimpleContainerData(6),
            buf.readBoolean() ? buf.readBlockPos() : readSkipPos(buf), buf.readInt(), false);
    }

    private static @Nullable BlockPos readSkipPos(FriendlyByteBuf buf) {
        buf.readBlockPos();
        return null;
    }

    public SentryTurretMenu(int id, Inventory inv, Container ammo, ContainerData data, @Nullable BlockPos blockPos, int entityId) {
        this(id, inv, ammo, data, blockPos, entityId, false);
    }

    public SentryTurretMenu(int id, Inventory inv, Container ammo, ContainerData data, @Nullable BlockPos blockPos, int entityId, boolean ironAmmo) {
        super(ModMenus.SENTRY_TURRET.get(), id);
        this.ammo = ammo;
        this.data = data;
        this.blockPos = blockPos;
        this.entityId = entityId;
        this.ironAmmo = ironAmmo;
        addDataSlots(data);

        // Dispenser-style 3x3 ammo grid (slots 0..8)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                addSlot(new Slot(ammo, r * 3 + c, 62 + c * 18, 42 + r * 18) {
                    @Override public boolean mayPlace(ItemStack stack) {
                        return isIronAmmo() ? stack.is(Items.IRON_BLOCK) : stack.is(Items.BLAZE_POWDER);
                    }
                });
            }
        }
        // Player inventory (3x9 + hotbar)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(inv, 9 + r * 9 + c, 8 + c * 18, 128 + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new Slot(inv, c, 8 + c * 18, 186));
        }
    }

    public int firingMode() { return data.get(0); }
    public int ammoCount() { return data.get(1); }
    public boolean isPowered() { return data.get(2) != 0; }
    public boolean isIronAmmo() { return ironAmmo || (data.getCount() > 3 && data.get(3) != 0); }
    public boolean isMountedOnAirship() { return data.getCount() > 4 && data.get(4) != 0; }
    public int mountYawOffsetDeg() { return data.getCount() > 5 ? data.get(5) : 0; }

    @Override
    public boolean stillValid(Player player) {
        if (blockPos != null) {
            var be = player.level().getBlockEntity(blockPos);
            double d2 = player.distanceToSqr(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
            if (d2 >= 64.0 || be == null || be.isRemoved()) return false;
            if (be instanceof PortableSentryBlockEntity pbe) return pbe.isOwner(player);
            if (be instanceof HighVoltageSentryBlockEntity hvbe) return hvbe.isOwner(player);
            if (be instanceof AiSentryCannonBlockEntity cbe) return cbe.isOwner(player);
            return false;
        }
        Entity e = player.level().getEntity(entityId);
        if (e instanceof PortableSentryTurret s) return s.isAlive() && s.distanceToSqr(player) < 64.0 && (s.getMountedAirshipId() != null ? s.distanceToSqr(player) < 8.0 * 8.0 : s.isOwner(player));
        if (e instanceof HighVoltageSentryTurret hs) return hs.isAlive() && hs.distanceToSqr(player) < 64.0 && (hs.getMountedAirshipId() != null ? hs.distanceToSqr(player) < 8.0 * 8.0 : hs.isOwner(player));
        if (e instanceof AiSentryCannon c) return c.isAlive() && c.distanceToSqr(player) < 64.0 && (c.getMountedAirshipId() != null ? c.distanceToSqr(player) < 8.0 * 8.0 : c.isOwner(player));
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack st = slot.getItem();
            copy = st.copy();
            if (index < PortableSentryTurret.INV_SIZE) {
                if (!this.moveItemStackTo(st, PortableSentryTurret.INV_SIZE, this.slots.size(), true)) return ItemStack.EMPTY;
            } else {
                boolean ok = isIronAmmo() ? st.is(Items.IRON_BLOCK) : st.is(Items.BLAZE_POWDER);
                if (!ok) return ItemStack.EMPTY;
                if (!this.moveItemStackTo(st, 0, PortableSentryTurret.INV_SIZE, false)) return ItemStack.EMPTY;
            }
            if (st.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return copy;
    }
}
