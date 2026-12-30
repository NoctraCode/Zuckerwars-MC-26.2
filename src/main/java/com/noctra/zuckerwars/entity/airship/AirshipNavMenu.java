package com.noctra.zuckerwars.entity.airship;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.registry.ModMenus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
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

/**
 * t55u + t56u: SCU Airship: Galleon wheel menu (right-click the steering wheel).
 * Tabs: Navigation Map, Manual Control, Health Status, Ship Inventory, Ammunition, Turret Targeting.
 * Slots:
 *  0        Lodestone Compass slot (Navigation Map tab)
 *  1..36    Player inventory (Navigation Map + the three storage tabs)
 *  37..90   Repair inventory, 54 slots (Health Status tab)
 *  91..144  Ship Inventory storage, 54 slots
 *  145..198 Ammunition storage, 54 slots
 *  199..252 Fuel, 54 slots: the ship's existing AirshipFuelContainer (same inventory as the H menu Fuel tab) (t60u)
 * Buttons: 1=Autopilot toggle, 2/3=AP speed -/+, 4/5=Accel -/+, 6=Landing mode toggle, 7=Land Airship,
 *   8/9=Min AGL -/+, 10/11=Max Alt -/+, 12/13=Ascent/Descent rate -/+, 14=Repair,
 *   20=Autopilot targeting toggle, 21=target hostile mobs, 22=target Zuckerborg, 23=target players.
 */
public class AirshipNavMenu extends AbstractContainerMenu {
    public static final int DATA_COUNT = 34; // t61u: 29 turn speed x100, 30 target airships, 31 only zborg, 32 forced landing state, 33 remove confirm armed // 26..28: fuel energy hi, fuel energy lo, fuel burn ticks left
    public static final int STORAGE = AirshipEntity.STORAGE_SLOTS;
    public static final int REPAIR_START = 37;
    public static final int SHIP_START = REPAIR_START + STORAGE;
    public static final int AMMO_START = SHIP_START + STORAGE;
    public static final int END = AMMO_START + STORAGE;
    public static final int FUEL_START = END;
    public static final int FUEL_END = FUEL_START + AirshipFuelContainer.SIZE;
    public static final int TAB_FUEL = 6;

    public static final int TAB_NAV = 0, TAB_MANUAL = 1, TAB_HEALTH = 2, TAB_SHIP = 3, TAB_AMMO = 4, TAB_TARGET = 5;
    public static final int TAB_MISC = 7;
    public static final int BTN_REMOVE_AIRSHIP = 40;
    /** Player inventory position (shared by the Navigation Map and storage tabs). t61u larger menu. */
    public static final int PINV_X = 262, PINV_Y = 206;

    // Storage grid geometry (relative to GUI left/top): 9x6 at (14, 46)
    public static final int GRID_X = 14, GRID_Y = 46;
    // Player inventory on storage tabs: right side
    public static final int PINV_STORE_X = 186, PINV_STORE_Y = 80;

    private final Container lodestone;
    private final ContainerData data;
    public final int shipId;
    private final @Nullable AirshipEntity ship;
    /** t61u: game time until which the Remove Airship button stays armed (confirmation click). */
    /** Client-side tab state, set by AirshipNavScreen. */
    public int activeTab = TAB_NAV;
    /** Server-side copy of the open tab (client sends it with menu button 30 + tab), used for shift-click routing. */
    public int serverTab = TAB_NAV;

    public AirshipNavMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, find(inv, buf.readInt()));
    }

    private static @Nullable AirshipEntity find(Inventory inv, int id) {
        Entity e = inv.player.level().getEntity(id);
        return e instanceof AirshipEntity s ? s : null;
    }

    public AirshipNavMenu(int id, Inventory inv, @Nullable AirshipEntity ship) {
        super(ModMenus.AIRSHIP_NAV.get(), id);
        this.ship = ship;
        this.shipId = ship != null ? ship.getId() : -1;
        this.lodestone = ship != null ? ship.getLodestoneSlot() : new SimpleContainer(1);
        this.data = ship != null && !inv.player.level().isClientSide() ? new NavData(ship) : new SimpleContainerData(DATA_COUNT);

        addSlot(new Slot(lodestone, 0, 12, 42) {
            @Override public boolean mayPlace(ItemStack stack) { return stack.is(Items.COMPASS); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean isActive() { return activeTab == TAB_NAV; }
        });

        // Player inventory (3x9 + hotbar). Navigation layout is on the right; storage tabs use the same right-side
        // position shifted... (fixed positions: storage grids occupy the left side, player inventory the right side)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) addSlot(new NavPlayerSlot(inv, 9 + r * 9 + c, PINV_X + c * 18, PINV_Y + r * 18));
        }
        for (int c = 0; c < 9; c++) addSlot(new NavPlayerSlot(inv, c, PINV_X + c * 18, PINV_Y + 58));

        Container repair = ship != null ? ship.getRepairStorage() : new SimpleContainer(STORAGE);
        Container store = ship != null ? ship.getShipStorage() : new SimpleContainer(STORAGE);
        Container ammo = ship != null ? ship.getAmmoStorage() : new SimpleContainer(STORAGE);
        addGrid(repair, TAB_HEALTH, true);
        addGrid(store, TAB_SHIP, false);
        addGrid(ammo, TAB_AMMO, false);
        // t60u: the ship's existing fuel inventory, same rules as the H menu Fuel tab
        AirshipFuelContainer fuel = ship != null ? ship.getFuel() : new AirshipFuelContainer(null);
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(fuel, r * 9 + c, GRID_X + c * 18, GRID_Y + r * 18) {
                    @Override public boolean isActive() { return activeTab == TAB_FUEL; }
                    @Override public boolean mayPlace(ItemStack stack) {
                        return AirshipFuelContainer.isFuel(container instanceof AirshipFuelContainer f && f.levelForCheck() != null ? f.levelForCheck() : null, stack)
                            || AirshipFuelContainer.isBucket(stack);
                    }
                    @Override public int getMaxStackSize(ItemStack stack) { return AirshipFuelContainer.isBucket(stack) ? 1 : super.getMaxStackSize(stack); }
                });
            }
        }
        addDataSlots(data);
    }

    private void addGrid(Container c, int tab, boolean repairOnly) {
        for (int r = 0; r < 6; r++) {
            for (int col = 0; col < 9; col++) {
                final int t = tab;
                addSlot(new Slot(c, r * 9 + col, GRID_X + col * 18, GRID_Y + r * 18) {
                    @Override public boolean isActive() { return activeTab == t; }
                    @Override public boolean mayPlace(ItemStack stack) {
                        if (repairOnly) return AirshipStorage.isRepairMaterial(stack);
                        if (t == TAB_AMMO) return AirshipStorage.isShipAmmo(stack);
                        return true;
                    }
                });
            }
        }
    }

    private boolean storageTab() { return activeTab == TAB_HEALTH || activeTab == TAB_SHIP || activeTab == TAB_AMMO || activeTab == TAB_FUEL; }

    private class NavPlayerSlot extends Slot {
        NavPlayerSlot(Container c, int i, int x, int y) { super(c, i, x, y); }
        @Override public boolean isActive() { return activeTab == TAB_NAV || storageTab(); }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (ship == null || !(player instanceof ServerPlayer sp) || !ship.canPlayerOperateNav(sp)) return false;
        switch (id) {
            case 1 -> ship.setAutopilot(!ship.isAutopilot());
            case 2 -> ship.setAutopilotSpeed(ship.getAutopilotSpeed() - 1.0);
            case 3 -> ship.setAutopilotSpeed(ship.getAutopilotSpeed() + 1.0);
            case 4 -> ship.setAccelSetting(ship.getAccelSetting() - 1.0);
            case 5 -> ship.setAccelSetting(ship.getAccelSetting() + 1.0);
            case 6 -> ship.toggleLandingMode();
            case 7 -> ship.startLanding(ship.getLandingMode());
            case 8 -> ship.setAutopilotMinAgl(ship.getAutopilotMinAgl() - 5.0);
            case 9 -> ship.setAutopilotMinAgl(ship.getAutopilotMinAgl() + 5.0);
            case 10 -> ship.setAutopilotMaxAlt(ship.getAutopilotMaxAlt() - 10.0);
            case 11 -> ship.setAutopilotMaxAlt(ship.getAutopilotMaxAlt() + 10.0);
            case 12 -> ship.setVerticalRateBps(ship.getVerticalRateBps() - 0.5);
            case 13 -> ship.setVerticalRateBps(ship.getVerticalRateBps() + 0.5);
            case 14 -> ship.repairFromStorage(); // legacy Repair button: harmless, repair is automatic now
            case 15 -> ship.adjustTurnDegPer100ms(-AirshipEntity.TURN_STEP_DEG_PER_100MS);
            case 16 -> ship.adjustTurnDegPer100ms(AirshipEntity.TURN_STEP_DEG_PER_100MS);
            case 24 -> ship.setApTargetAirships(!ship.isApTargetAirships());
            case 25 -> ship.setApOnlyZborg(!ship.isApOnlyZborg());
            case BTN_REMOVE_AIRSHIP -> {
                long now = ship.level().getGameTime();
                if (ship.removeArmedUntil >= now) {
                    ship.removeArmedUntil = -1L;
                    if (ship.level() instanceof ServerLevel sl) ship.removeAirshipAndDropAll(sl); // closes menus of players viewing the ship
                    return true;
                }
                ship.removeArmedUntil = now + 100L; // second click within 5 seconds confirms
            }
            case 20 -> ship.setAutopilotTargeting(!ship.isAutopilotTargeting());
            case 21 -> ship.setApTargetHostile(!ship.isApTargetHostile());
            case 22 -> ship.setApTargetZborg(!ship.isApTargetZborg());
            case 23 -> ship.setApTargetPlayers(!ship.isApTargetPlayers());
            case 30, 31, 32, 33, 34, 35, 36, 37, 38 -> serverTab = id - 30; // client reports the open tab
            default -> { return false; }
        }
        broadcastChanges();
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        if (ship == null || !ship.isAlive()) return false;
        return ship.isPlayerOnBoard(player) || player.distanceToSqr(ship.localToWorld(AirshipEntity.HELM_LOCAL_POS)) <= 12.0 * 12.0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack st = slot.getItem();
            copy = st.copy();
            if (index == 0) {
                if (!this.moveItemStackTo(st, 1, 37, true)) return ItemStack.EMPTY;
            } else if (index < 37) {
                // Player inventory -> the storage of the open tab (server does not know the tab, so try by item type)
                boolean moved = false;
                if (st.is(Items.COMPASS) && activeTab == TAB_NAV && this.moveItemStackTo(st, 0, 1, false)) moved = true;
                if (!moved && AirshipStorage.isRepairMaterial(st) && this.moveItemStackTo(st, REPAIR_START, SHIP_START, false)) moved = true;
                if (!moved && AirshipStorage.isShipAmmo(st) && this.moveItemStackTo(st, AMMO_START, END, false)) moved = true;
                if (!moved && serverTab == TAB_FUEL && (AirshipFuelContainer.isFuel(player.level(), st) || AirshipFuelContainer.isBucket(st))
                        && this.moveItemStackTo(st, FUEL_START, FUEL_END, false)) moved = true;
                if (!moved && this.moveItemStackTo(st, SHIP_START, AMMO_START, false)) moved = true;
                if (!moved) return ItemStack.EMPTY;
            } else {
                if (!this.moveItemStackTo(st, 1, 37, true)) return ItemStack.EMPTY;
            }
            if (st.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return copy;
    }

    public boolean autopilot() { return data.get(0) != 0; }
    public boolean hasDestination() { return data.get(1) != 0; }
    public int destX() { return data.get(2); }
    public int destZ() { return data.get(3); }
    public int minAgl() { return data.get(4); }
    public int maxAlt() { return data.get(5); }
    public double autopilotSpeed() { return data.get(6) / 10.0; }
    public double accelSeconds() { return data.get(7) / 10.0; }
    public int landingMode() { return data.get(8); }
    public boolean landingActive() { return data.get(9) != 0; }
    public boolean rampDeployed() { return data.get(10) != 0; }
    public int lodestoneStatus() { return data.get(11); }
    public int shipX() { return data.get(12); }
    public int shipZ() { return data.get(13); }
    public float health() { return data.get(14) / 10.0f; }
    public float maxHealth() { return Math.max(1f, data.get(15) / 10.0f); }
    public double repairCredit() { return data.get(16) / 1000.0; }
    public double verticalRate() { return data.get(17) / 10.0; }
    public boolean targeting() { return data.get(18) != 0; }
    public boolean targetHostile() { return data.get(19) != 0; }
    public boolean targetZborg() { return data.get(20) != 0; }
    public boolean targetPlayers() { return data.get(21) != 0; }
    public int mountedCount() { return data.get(22); }
    public int mountedPortable() { return data.get(23); }
    public int mountedHv() { return data.get(24); }
    public int mountedCannon() { return data.get(25); }
    public long fuelEnergy() { return ((long) (data.get(26) & 0xFFFF) << 16) | (data.get(27) & 0xFFFF); }
    public int fuelBurnLeft() { return data.get(28); }

    private record NavData(AirshipEntity s) implements ContainerData {
        @Override
        public int get(int i) {
            return switch (i) {
                case 0 -> s.isAutopilot() ? 1 : 0;
                case 1 -> s.hasDestination() ? 1 : 0;
                case 2 -> s.getDestX();
                case 3 -> s.getDestZ();
                case 4 -> (int) Math.round(s.getAutopilotMinAgl());
                case 5 -> (int) Math.round(s.getAutopilotMaxAlt());
                case 6 -> (int) Math.round(s.getAutopilotSpeed() * 10.0);
                case 7 -> (int) Math.round(s.getAccelSetting() * 10.0);
                case 8 -> s.getLandingMode().ordinal();
                case 9 -> s.isLandingActive() ? 1 : 0;
                case 10 -> s.isRampDeployed() ? 1 : 0;
                case 11 -> s.getLodestoneStatus();
                case 12 -> Mth.floor(s.getX());
                case 13 -> Mth.floor(s.getZ());
                case 14 -> Math.round(s.getAirshipHealth() * 10f);
                case 15 -> Math.round(s.getAirshipMaxHealth() * 10f);
                case 16 -> (int) Math.round(Math.min(0.999, s.availableRepairUnits() - Math.floor(s.availableRepairUnits() + 1e-6)) * 1000.0);
                case 17 -> (int) Math.round(s.getVerticalRateBps() * 10.0);
                case 18 -> s.isAutopilotTargeting() ? 1 : 0;
                case 19 -> s.isApTargetHostile() ? 1 : 0;
                case 20 -> s.isApTargetZborg() ? 1 : 0;
                case 21 -> s.isApTargetPlayers() ? 1 : 0;
                case 22 -> s.getMountedTurretCount();
                case 23 -> s.countMountedOfType(0);
                case 24 -> s.countMountedOfType(1);
                case 25 -> s.countMountedOfType(2);
                case 26 -> (int) (Math.min(s.getFuelEnergy(), 0xFFFFFFFFL) >> 16);
                case 27 -> (int) (Math.min(s.getFuelEnergy(), 0xFFFFFFFFL) & 0xFFFF);
                case 28 -> s.getFuelBurnLeft();
                case 29 -> (int) Math.round(s.getTurnDegPer100ms() * 100.0);
                case 30 -> s.isApTargetAirships() ? 1 : 0;
                case 31 -> s.isApOnlyZborg() ? 1 : 0;
                case 32 -> s.isForcedLanding() ? 1 : (s.isForcedLanded() ? 2 : 0);
                case 33 -> s.removeArmedUntil >= s.level().getGameTime() ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int i, int v) {}
        @Override public int getCount() { return DATA_COUNT; }
    }

    public double turnDegPer100ms() { return data.get(29) / 100.0; }
    public boolean targetAirships() { return data.get(30) != 0; }
    public boolean onlyZborg() { return data.get(31) != 0; }
    public int forcedLandingState() { return data.get(32); }
    public boolean removeArmed() { return data.get(33) != 0; }
}
