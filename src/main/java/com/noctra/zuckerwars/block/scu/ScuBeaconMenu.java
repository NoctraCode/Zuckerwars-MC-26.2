package com.noctra.zuckerwars.block.scu;

import com.noctra.zuckerwars.network.ScuBeaconPayloads;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModMenus;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** SCU Beacon menu: one Netherite Ingot payment slot + player inventory; data slots mirror the block entity. */
public class ScuBeaconMenu extends AbstractContainerMenu {
    public static final int PAY_X = 136, PAY_Y = 110, INV_X = 36, INV_Y = 137;
    final Container payment = new SimpleContainer(1) {
        @Override public boolean canPlaceItem(int slot, ItemStack s) { return accepts(s); }
        @Override public void setChanged() { super.setChanged(); ScuBeaconMenu.this.slotsChanged(this); }
    };
    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final Player owner;
    private boolean opening;
    private ItemStack lastSeen = ItemStack.EMPTY;

    /** Payment slot: Netherite Ingots (mode / effect payments) or a WH1T3 M0N5T3R (opens the SCU sky portal, update5). */
    public static boolean accepts(ItemStack s) {
        return s.is(Items.NETHERITE_INGOT) || s.is(com.noctra.zuckerwars.registry.ModItems.WH1T3_M0N5T3R.get())
            || s.is(com.noctra.zuckerwars.registry.ModItems.LOGICAL_AI_CORE.get());
    }

    boolean zcu = false;
    public boolean zcu() { return zcu; }

    public ScuBeaconMenu(int id, Inventory inv) { this(id, inv, new SimpleContainerData(ScuBeaconBlockEntity.DATA_COUNT), ContainerLevelAccess.NULL); }

    public ScuBeaconMenu(int id, Inventory inv, ContainerData data, ContainerLevelAccess access) {
        super(ModMenus.SCU_BEACON.get(), id);
        checkContainerDataCount(data, ScuBeaconBlockEntity.DATA_COUNT);
        this.data = data;
        this.access = access;
        this.owner = inv.player;
        if (access.evaluate((lvl, pos) -> lvl.getBlockEntity(pos) instanceof ScuBeaconBlockEntity be && be.isZcu(), false)) zcu = true;
        addSlot(new Slot(payment, 0, PAY_X, PAY_Y) {
            @Override public boolean mayPlace(ItemStack s) { return accepts(s); }
        });
        addDataSlots(data);
        addStandardInventorySlots(inv, INV_X, INV_Y);
    }

    public int layers() { return data.get(ScuBeaconBlockEntity.DATA_LAYERS); }
    public int tier() { return data.get(ScuBeaconBlockEntity.DATA_TIER); }
    public boolean suppression() { return data.get(ScuBeaconBlockEntity.DATA_MODE) != 0; }
    public int mask() { return data.get(ScuBeaconBlockEntity.DATA_MASK); }
    public boolean beam() { return data.get(ScuBeaconBlockEntity.DATA_BEAM) != 0; }
    public boolean isZcu() { return data.get(ScuBeaconBlockEntity.DATA_ZCU) != 0; }
    public boolean hasPayment() { return payment.getItem(0).is(Items.NETHERITE_INGOT); }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player, payment);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.SCU_BEACON.get()) || stillValid(access, player, ModBlocks.ZCU_BEACON.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack out = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return out;
        ItemStack stack = slot.getItem();
        out = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, 37, true)) return ItemStack.EMPTY;
        } else if (accepts(stack) && moveItemStackTo(stack, 0, 1, false)) {
            // moved into the payment slot
        } else if (index < 28) {
            if (!moveItemStackTo(stack, 28, 37, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 1, 28, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        if (stack.getCount() == out.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return out;
    }

    /**
     * update5: a WH1T3 M0N5T3R placed in the payment slot opens the SCU sky portal (server side): one can is consumed on success;
     * an existing portal, an inactive beacon or the SCU dimension refuse with a message and the can stays in the slot.
     */
    @Override
    public void slotsChanged(Container c) {
        super.slotsChanged(c);
        if (c != payment || opening || owner.level().isClientSide()) return;
        ItemStack s = payment.getItem(0);
        boolean zcuMenu = access.evaluate((lvl, pos) -> lvl.getBlockEntity(pos) instanceof ScuBeaconBlockEntity be && be.isZcu(), zcu);
        if (zcuMenu) { zcuSlot(s); return; }
        boolean can = s.is(com.noctra.zuckerwars.registry.ModItems.WH1T3_M0N5T3R.get());
        boolean fresh = can && !ItemStack.isSameItemSameComponents(s, lastSeen);
        lastSeen = s.copy();
        if (!fresh) return;
        opening = true;
        try {
            access.execute((lvl, pos) -> {
                if (!(lvl instanceof net.minecraft.server.level.ServerLevel sl)) return;
                var r = com.noctra.zuckerwars.world.scu.ScuPortals.open(sl, pos);
                String key = switch (r) {
                    case OPENED -> "message.zuckerwars.scu.portal_opened";
                    case ALREADY_OPEN -> "message.zuckerwars.scu.portal_already_open";
                    case INACTIVE -> "message.zuckerwars.scu.portal_inactive";
                    case WRONG_DIMENSION -> "message.zuckerwars.scu.portal_wrong_dimension";
                    case TOO_CLOSE -> "message.zuckerwars.scu.portal_too_close";
                };
                if (r == com.noctra.zuckerwars.world.scu.ScuPortals.Result.OPENED) {
                    payment.removeItem(0, 1);
                    lastSeen = payment.getItem(0).copy();
                }
                if (owner instanceof ServerPlayer sp && sp.connection != null) {
                    if (r == com.noctra.zuckerwars.world.scu.ScuPortals.Result.TOO_CLOSE) {
                        // update6: tell the player how much farther the beacon has to be (chat + action bar); the can stays in the slot
                        net.minecraft.network.chat.Component msg = tooCloseMessage(com.noctra.zuckerwars.world.scu.ScuPortals.get(sl.getServer()).moreBlocksNeeded(pos.getX(), pos.getZ()));
                        sp.sendSystemMessage(msg);
                        sp.sendOverlayMessage(msg);
                    } else sp.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(key));
                }
            });
        } finally {
            opening = false;
        }
        broadcastChanges();
    }

    /** update7: a Logical AI Core in a ZCU Beacon's payment slot opens the ZCU portal (same rules as the WH1T3 M0N5T3R in an SCU Beacon). */
    void zcuSlot(ItemStack s) {
        boolean core = s.is(com.noctra.zuckerwars.registry.ModItems.LOGICAL_AI_CORE.get());
        boolean fresh = core && !ItemStack.isSameItemSameComponents(s, lastSeen);
        lastSeen = s.copy();
        if (!fresh) return;
        opening = true;
        try {
            access.execute((lvl, pos) -> {
                if (!(lvl instanceof net.minecraft.server.level.ServerLevel sl)) return;
                var r = com.noctra.zuckerwars.world.zcu.ZcuPortals.open(sl, pos);
                if (r == com.noctra.zuckerwars.world.zcu.ZcuPortals.Result.OPENED) {
                    payment.removeItem(0, 1);
                    lastSeen = payment.getItem(0).copy();
                }
                if (owner instanceof ServerPlayer sp && sp.connection != null) {
                    if (r == com.noctra.zuckerwars.world.zcu.ZcuPortals.Result.TOO_CLOSE) {
                        net.minecraft.network.chat.Component msg = net.minecraft.network.chat.Component.translatable("message.zuckerwars.zcu.portal_too_close",
                            com.noctra.zuckerwars.world.zcu.ZcuPortals.get(sl.getServer()).moreBlocksNeeded(pos.getX(), pos.getZ()),
                            com.noctra.zuckerwars.config.ZuckerwarsConfig.zcuPortalMinDistance()).withStyle(net.minecraft.ChatFormatting.RED);
                        sp.sendSystemMessage(msg);
                        sp.sendOverlayMessage(msg);
                    } else sp.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(com.noctra.zuckerwars.world.zcu.ZcuPortals.messageKey(r)));
                }
            });
        } finally {
            opening = false;
        }
        broadcastChanges();
    }

    boolean switchMode() {
        if (isZcu()) return false;
        boolean ok = access.evaluate((lvl, pos) -> lvl.getBlockEntity(pos) instanceof ScuBeaconBlockEntity be && be.trySwitchMode(payment), false);
        broadcastChanges();
        return ok;
    }

    boolean setEffects(int mask) {
        if (isZcu()) return false;
        boolean ok = access.evaluate((lvl, pos) -> lvl.getBlockEntity(pos) instanceof ScuBeaconBlockEntity be && be.trySetEffects(payment, mask), false);
        broadcastChanges();
        return ok;
    }

    // ---------------------------------------------------------------- server payload handlers

    public static void onSwitchMode(ScuBeaconPayloads.SwitchMode p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof ScuBeaconMenu m && m.containerId == p.containerId() && m.stillValid(sp)) m.switchMode();
    }

    public static void onSetEffects(ScuBeaconPayloads.SetEffects p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof ScuBeaconMenu m && m.containerId == p.containerId() && m.stillValid(sp)) m.setEffects(p.mask());
    }

    /** update6: the refusal shown when a portal would be closer than the minimum distance (red, chat + action bar). */
    public static net.minecraft.network.chat.Component tooCloseMessage(int more) {
        return net.minecraft.network.chat.Component.translatable("message.zuckerwars.scu.portal_too_close", more,
            com.noctra.zuckerwars.config.ZuckerwarsConfig.portalMinDistance()).withStyle(net.minecraft.ChatFormatting.RED);
    }
}
