package com.noctra.zuckerwars.block.turret;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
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

/** update11 Step 2: BlockEntity for AI Sentry Cannon holding the 3x3 Iron Block inventory and linked entity. */
public class AiSentryCannonBlockEntity extends BlockEntity implements MenuProvider {
    private final SimpleContainer ammo = new SimpleContainer(AiSentryCannon.INV_SIZE) {
        @Override public void setChanged() { super.setChanged(); AiSentryCannonBlockEntity.this.setChanged(); }
    };
    private @Nullable UUID ownerUuid;
    private @Nullable UUID cannonUuid;
    private int firingMode = AiSentryCannon.MODE_HOSTILE;
    private boolean powered = false;

    private final ContainerData data = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) {
                case 0 -> firingMode;
                case 1 -> countAmmo();
                case 2 -> powered ? 1 : 0;
                case 3 -> 1; // iron block ammo
                default -> 0;
            };
        }
        @Override public void set(int i, int v) {
            if (i == 0) { firingMode = Math.floorMod(v, AiSentryCannon.MODE_COUNT); setChanged(); }
        }
        @Override public int getCount() { return 4; }
    };

    public AiSentryCannonBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.AI_SENTRY_CANNON_BE.get(), pos, state);
    }

    public void setOwner(UUID id) { this.ownerUuid = id; setChanged(); }
    public boolean isOwner(Player p) { return ownerUuid == null || ownerUuid.equals(p.getUUID()) || p.isCreative(); }
    public int getFiringMode() { return firingMode; }
    public void cycleFiringMode() { firingMode = (firingMode + 1) % AiSentryCannon.MODE_COUNT; setChanged(); }
    public boolean isPowered() { return powered; }
    public void syncPower(boolean p) { this.powered = p; setChanged(); }
    public SimpleContainer getAmmo() { return ammo; }

    public int countAmmo() {
        int total = 0;
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            ItemStack st = ammo.getItem(i);
            if (st.is(Items.IRON_BLOCK)) total += st.getCount();
        }
        return total;
    }

    public boolean consumeAmmo() {
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            ItemStack st = ammo.getItem(i);
            if (st.is(Items.IRON_BLOCK) && !st.isEmpty()) {
                st.shrink(1);
                setChanged();
                return true;
            }
        }
        return false;
    }

    public void ensureCannonSpawned() {
        if (!(level instanceof ServerLevel sl)) return;
        if (cannonUuid != null && sl.getEntity(cannonUuid) instanceof AiSentryCannon c && c.isAlive()) return;
        AiSentryCannon c = ModEntities.AI_SENTRY_CANNON.get().create(sl, EntitySpawnReason.STRUCTURE);
        if (c != null) {
            c.snapTo(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5, 0f, 0f);
            c.setAnchorPos(worldPosition);
            c.setOwnerUuid(ownerUuid);
            c.setFiringMode(firingMode);
            c.setRedstonePowered(powered);
            sl.addFreshEntity(c);
            cannonUuid = c.getUUID();
            setChanged();
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AiSentryCannonBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        if (be.cannonUuid == null) {
            be.ensureCannonSpawned();
            return;
        }
        Entity e = sl.getEntity(be.cannonUuid);
        if (e == null || !e.isAlive()) {
            // If the cannon entity was destroyed by mobs, break the block too!
            if (e != null && !e.isAlive()) {
                sl.destroyBlock(pos, false);
            } else {
                be.ensureCannonSpawned();
            }
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel sl) {
            if (cannonUuid != null) {
                Entity e = sl.getEntity(cannonUuid);
                if (e != null) e.discard();
            }
            Containers.dropContents(sl, pos, ammo);
        }
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.zuckerwars.ai_sentry_cannon");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SentryTurretMenu(id, inv, ammo, data, worldPosition, -1, true);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("FiringMode", firingMode);
        out.putBoolean("Powered", powered);
        if (ownerUuid != null) out.putString("OwnerUuid", ownerUuid.toString());
        if (cannonUuid != null) out.putString("CannonUuid", cannonUuid.toString());
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            ItemStack st = ammo.getItem(i);
            if (!st.isEmpty()) out.store("Slot" + i, ItemStack.CODEC, st);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        firingMode = in.getIntOr("FiringMode", AiSentryCannon.MODE_HOSTILE);
        powered = in.getBooleanOr("Powered", false);
        String ow = in.getStringOr("OwnerUuid", "");
        if (!ow.isEmpty()) { try { ownerUuid = UUID.fromString(ow); } catch (IllegalArgumentException ignored) {} }
        String cu = in.getStringOr("CannonUuid", "");
        if (!cu.isEmpty()) { try { cannonUuid = UUID.fromString(cu); } catch (IllegalArgumentException ignored) {} }
        for (int i = 0; i < ammo.getContainerSize(); i++) {
            final int slot = i;
            in.read("Slot" + i, ItemStack.CODEC).ifPresent(st -> ammo.setItem(slot, st));
        }
    }
}
