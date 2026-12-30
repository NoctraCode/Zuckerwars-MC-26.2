package com.noctra.zuckerwars.entity.airship;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.registry.ModMenus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * t51u Step 5: SCU Airship: Galleon ship control menu (opened with H next to the wheel).
 * Tabs: redstone control, hardpoint activation, ramp & alarm, speed & acceleration, fuel (54 fuel slots + energy meter), autopilot.
 * Button ids: 1 ramp toggle, 2 alarm toggle, 3 top speed -, 4 top speed +, 5 accel -, 6 accel +,
 * 10..14 hardpoint group toggles, 20 redstone salvo (TURRET_FIRE_ALL), 30 autopilot toggle, 31 autopilot speed -, 32 +,
 * 33 autopilot targeting toggle, 34 target hostile mobs, 35 target Zuckerborg, 36 target players.
 */
public class AirshipMenu extends AbstractContainerMenu {
    public static final int FUEL = AirshipFuelContainer.SIZE;
    public static final int DATA_COUNT = 22; // t61u: 20 target other airships, 21 only Zuckerborg-affiliated
    public static final String[] TAB_NAMES = { "Redstone", "Hardpoints", "Ramp & Alarm", "Speed", "Fuel", "Autopilot" };

    private final AirshipFuelContainer fuel;
    private final ContainerData data;
    public final int shipId;
    private final @Nullable AirshipEntity ship;

    public AirshipMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, find(inv, buf.readInt()));
    }

    private static @Nullable AirshipEntity find(Inventory inv, int id) {
        Entity e = inv.player.level().getEntity(id);
        return e instanceof AirshipEntity s ? s : null;
    }

    public AirshipMenu(int id, Inventory inv, @Nullable AirshipEntity ship) {
        super(ModMenus.AIRSHIP.get(), id);
        this.ship = ship;
        this.shipId = ship != null ? ship.getId() : -1;
        this.fuel = ship != null ? ship.getFuel() : new AirshipFuelContainer(null);
        this.data = ship != null && !inv.player.level().isClientSide() ? new ShipData(ship) : new SimpleContainerData(DATA_COUNT);

        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new FuelSlot(fuel, r * 9 + c, 26 + c * 18, 42 + r * 18));
            }
        }
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new PlayerSlot(inv, 9 + r * 9 + c, 26 + c * 18, 162 + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new PlayerSlot(inv, c, 26 + c * 18, 220));
        }
        addDataSlots(data);
    }

    /** Fuel slots are only active (visible/clickable) on the fuel tab; the screen toggles {@link #fuelTabActive}. */
    public boolean fuelTabActive = true;

    private class FuelSlot extends Slot {
        FuelSlot(net.minecraft.world.Container c, int i, int x, int y) { super(c, i, x, y); }
        @Override public boolean mayPlace(ItemStack stack) {
            return AirshipFuelContainer.isFuel(container instanceof AirshipFuelContainer f && f.levelForCheck() != null ? f.levelForCheck() : null, stack)
                || AirshipFuelContainer.isBucket(stack);
        }
        @Override public int getMaxStackSize(ItemStack stack) { return AirshipFuelContainer.isBucket(stack) ? 1 : super.getMaxStackSize(stack); }
        @Override public boolean isActive() { return fuelTabActive; }
    }

    private class PlayerSlot extends Slot {
        PlayerSlot(net.minecraft.world.Container c, int i, int x, int y) { super(c, i, x, y); }
        @Override public boolean isActive() { return fuelTabActive; }
    }

    public int d(int i) { return data.get(i); }
    public boolean rampDeployed() { return d(0) != 0; }
    public boolean alarmActive() { return d(1) != 0; }
    public double topSpeed() { return d(2) / 10.0; }
    public double accel() { return d(3) / 10.0; }
    public boolean autopilot() { return d(4) != 0; }
    public double autopilotSpeed() { return d(5) / 10.0; }
    public boolean autopilotTargeting() { return d(6) != 0; }
    public boolean targetHostile() { return d(7) != 0; }
    public boolean targetZborg() { return d(8) != 0; }
    public boolean targetPlayers() { return d(9) != 0; }
    public boolean targetAirships() { return d(20) != 0; }
    public boolean onlyZborg() { return d(21) != 0; }
    public boolean groupEnabled(int g) { return d(10 + g) != 0; }
    public int redstoneMask() { return d(15); }
    public long fuelEnergy() { return ((long) d(16) << 16) | (d(17) & 0xFFFF); }
    public int fuelBurnLeft() { return d(18); }
    public boolean piloted() { return d(19) != 0; }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (ship == null || !stillValid(player)) return false;
        var groups = AirshipEntity.HardpointGroup.values();
        switch (id) {
            case 1 -> ship.setRampDeployed(!ship.isRampDeployed());
            case 2 -> ship.setAlarmActive(!ship.isAlarmActive());
            case 3 -> ship.setTopSpeedSetting(ship.getTopSpeedSetting() - 2.0);
            case 4 -> ship.setTopSpeedSetting(ship.getTopSpeedSetting() + 2.0);
            case 5 -> ship.setAccelSetting(ship.getAccelSetting() - 1.0);
            case 6 -> ship.setAccelSetting(ship.getAccelSetting() + 1.0);
            case 20 -> ship.manualSalvo();
            case 30 -> ship.setAutopilot(!ship.isAutopilot());
            case 31 -> ship.setAutopilotSpeed(ship.getAutopilotSpeed() - 1.0);
            case 32 -> ship.setAutopilotSpeed(ship.getAutopilotSpeed() + 1.0);
            case 33 -> ship.setAutopilotTargeting(!ship.isAutopilotTargeting());
            case 34 -> ship.setApTargetHostile(!ship.isApTargetHostile());
            case 35 -> ship.setApTargetZborg(!ship.isApTargetZborg());
            case 36 -> ship.setApTargetPlayers(!ship.isApTargetPlayers());
            case 37 -> ship.setApTargetAirships(!ship.isApTargetAirships());
            case 38 -> ship.setApOnlyZborg(!ship.isApOnlyZborg());
            default -> {
                if (id >= 10 && id < 10 + groups.length) {
                    var g = groups[id - 10];
                    ship.setGroupEnabled(g, !ship.isGroupEnabled(g));
                } else return false;
            }
        }
        broadcastChanges();
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        if (ship == null || ship.isRemoved()) return false;
        double range = ZuckerwarsConfig.airshipMenuRange() + 6.0;
        return player.distanceToSqr(ship.localToWorld(AirshipEntity.HELM_LOCAL_POS)) <= range * range || ship.isPlayerOnBoard(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack st = slot.getItem();
            copy = st.copy();
            if (index < FUEL) {
                if (!this.moveItemStackTo(st, FUEL, this.slots.size(), true)) return ItemStack.EMPTY;
            } else {
                if (!slot.mayPlace(new ItemStack(Items.COAL)) && !AirshipFuelContainer.isFuel(player.level(), st) && !st.is(Items.BUCKET)) return ItemStack.EMPTY;
                if (!AirshipFuelContainer.isFuel(player.level(), st) && !st.is(Items.BUCKET)) return ItemStack.EMPTY;
                if (!this.moveItemStackTo(st, 0, FUEL, false)) return ItemStack.EMPTY;
            }
            if (st.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return copy;
    }

    private static final class ShipData implements ContainerData {
        private final AirshipEntity ship;
        ShipData(AirshipEntity ship) { this.ship = ship; }
        @Override public int get(int i) {
            long e = Math.min(ship.getFuelEnergy(), 0xFFFFFFFFL);
            return switch (i) {
                case 0 -> ship.isRampDeployed() ? 1 : 0;
                case 1 -> ship.isAlarmActive() ? 1 : 0;
                case 2 -> (int) Math.round(ship.getTopSpeedSetting() * 10.0);
                case 3 -> (int) Math.round(ship.getAccelSetting() * 10.0);
                case 4 -> ship.isAutopilot() ? 1 : 0;
                case 5 -> (int) Math.round(ship.getAutopilotSpeed() * 10.0);
                case 6 -> ship.isAutopilotTargeting() ? 1 : 0;
                case 7 -> ship.isApTargetHostile() ? 1 : 0;
                case 8 -> ship.isApTargetZborg() ? 1 : 0;
                case 9 -> ship.isApTargetPlayers() ? 1 : 0;
                case 10, 11, 12, 13, 14 -> ship.isGroupEnabled(AirshipEntity.HardpointGroup.values()[i - 10]) ? 1 : 0;
                case 15 -> ship.redstoneTerminalMask();
                case 16 -> (int) (e >> 16);
                case 17 -> (int) (e & 0xFFFF);
                case 18 -> ship.getFuelBurnLeft();
                case 19 -> ship.isControlled() ? 1 : 0;
                case 20 -> ship.isApTargetAirships() ? 1 : 0;
                case 21 -> ship.isApOnlyZborg() ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int i, int v) {}
        @Override public int getCount() { return DATA_COUNT; }
    }
}
