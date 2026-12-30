package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipNavMenu;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.network.TurretPayloads;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Update 13 (t56u + t57u) GameTests:
 * 1. Repair: 320 logs / 1280 planks / 40 iron ingots = +10%, mixed proportional, partial credit, consume only used, never above max
 * 2. 54-slot repair / ship inventory / ammunition storage persistence in NBT + nav menu slot layout
 * 3. Mounted turrets pull ammo from the ship Ammunition storage (own slots first)
 * 4. Shift + left-click above a mounted turret opens its inventory
 * 5. Remove Turret button drops the turret + contents in place and frees the hardpoint
 * 6. Deployed ramp collision (no falling through) and stair-like step up
 * 7. Ascent/descent rate setting limits and smooths vertical motion, persisted
 */
final class Update13GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_repair_materials", () -> Update13GameTests::repairMaterials);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_storage_persistence", () -> Update13GameTests::storagePersistence);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_turret_ship_ammo", () -> Update13GameTests::turretShipAmmo);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_shift_click_above_turret", () -> Update13GameTests::shiftClickAboveTurret);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_remove_turret_button", () -> Update13GameTests::removeTurretButton);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_ramp_collision_stairs", () -> Update13GameTests::rampCollisionStairs);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_vertical_rate", () -> Update13GameTests::verticalRate);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_smooth_yaw_turn", () -> Update13GameTests::smoothYawTurn);
        AdmiralGameTests.TEST_FUNCTIONS.register("u13_nav_fuel_tab", () -> Update13GameTests::navFuelTab);
    }

    private static AirshipEntity spawn(GameTestHelper h, double dx, double dy, double dz) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        AirshipEntity ship = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(p.getX() + dx, p.getY() + dy, p.getZ() + dz, 0f, 0f);
        sl.addFreshEntity(ship);
        return ship;
    }

    private static void fill(net.minecraft.world.Container c, ItemStack st) {
        for (int i = 0; i < c.getContainerSize(); i++) c.setItem(i, ItemStack.EMPTY);
        c.setItem(0, st);
    }

    private static int count(net.minecraft.world.Container c, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    static void repairMaterials(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        float max = ship.getAirshipMaxHealth();
        h.assertTrue(Math.abs(max - 1000f) < 0.5f, "airship max health 1000: " + max);
        var rep = ship.getRepairStorage();
        h.assertTrue(rep.getContainerSize() == 54, "repair inventory has 54 slots");

        // 1. 320 logs (5 stacks) -> +10%
        ship.setAirshipHealth(500f);
        rep.setItem(0, new ItemStack(Items.OAK_LOG, 64));
        rep.setItem(1, new ItemStack(Items.STRIPPED_SPRUCE_WOOD, 64));
        rep.setItem(2, new ItemStack(Items.BIRCH_LOG, 64));
        rep.setItem(3, new ItemStack(Items.CRIMSON_STEM, 64));
        rep.setItem(4, new ItemStack(Items.CHERRY_LOG, 64));
        int units = ship.repairFromStorage();
        h.assertTrue(units == 1 && Math.abs(ship.getAirshipHealth() - 600f) < 0.5f,
            "320 logs of any type restore 10%: units=" + units + " hp=" + ship.getAirshipHealth());

        // 2. partial: 160 logs -> no repair yet, credit 0.5 kept, logs consumed into credit
        ship.setAirshipHealth(500f);
        fill(rep, new ItemStack(Items.JUNGLE_LOG, 64));
        rep.setItem(1, new ItemStack(Items.OAK_WOOD, 64));
        rep.setItem(2, new ItemStack(Items.OAK_LOG, 32));
        ship.repairFromStorage();
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 500f) < 0.5f && Math.abs(ship.getRepairCredit() - 0.5) < 1e-3,
            "160 logs = half a repair, kept as credit: hp=" + ship.getAirshipHealth() + " credit=" + ship.getRepairCredit());

        // 3. mixed: +20 iron ingots (half) completes the 10%
        rep.setItem(5, new ItemStack(Items.IRON_INGOT, 20));
        ship.repairFromStorage();
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 600f) < 0.5f && ship.getRepairCredit() < 1e-3,
            "160 logs + 20 iron ingots = one 10% repair: hp=" + ship.getAirshipHealth() + " credit=" + ship.getRepairCredit());

        // 4. 1280 planks -> +10%
        ship.setAirshipHealth(500f);
        fill(rep, ItemStack.EMPTY);
        for (int i = 0; i < 20; i++) rep.setItem(i, new ItemStack(i % 2 == 0 ? Items.OAK_PLANKS : Items.BAMBOO_PLANKS, 64));
        ship.repairFromStorage();
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 600f) < 0.5f, "1280 planks restore 10%: hp=" + ship.getAirshipHealth());

        // 5. 40 iron ingots -> +10%
        ship.setAirshipHealth(500f);
        fill(rep, new ItemStack(Items.IRON_INGOT, 40));
        ship.repairFromStorage();
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 600f) < 0.5f, "40 iron ingots restore 10%: hp=" + ship.getAirshipHealth());

        // 6. slabs / stairs are not repair materials and are not consumed
        ship.setAirshipHealth(500f);
        fill(rep, new ItemStack(Items.OAK_SLAB, 64));
        rep.setItem(1, new ItemStack(Items.OAK_STAIRS, 64));
        ship.repairFromStorage();
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 500f) < 0.5f && count(rep, Items.OAK_SLAB) == 64 && count(rep, Items.OAK_STAIRS) == 64,
            "slabs and stairs do not repair and are not consumed");

        // 7. consume only what is used: 960 logs = 3 units, only 1 needed to reach max from 95%
        ship.setAirshipHealth(950f);
        fill(rep, ItemStack.EMPTY);
        for (int i = 0; i < 15; i++) rep.setItem(i, new ItemStack(Items.OAK_LOG, 64));
        ship.repairFromStorage();
        int left = count(rep, Items.OAK_LOG);
        h.assertTrue(Math.abs(ship.getAirshipHealth() - max) < 0.5f && left == 640,
            "never above max; only the 320 logs needed are consumed, 640 remain: hp=" + ship.getAirshipHealth() + " left=" + left);

        // 8. at full health nothing is consumed
        ship.repairFromStorage();
        h.assertTrue(count(rep, Items.OAK_LOG) == 640, "full health: nothing consumed");
        ship.discard();
        h.succeed();
    }

    static void storagePersistence(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        h.assertTrue(ship.getShipStorage().getContainerSize() == 54 && ship.getAmmoStorage().getContainerSize() == 54
            && ship.getRepairStorage().getContainerSize() == 54, "three 54-slot storages");
        ship.getShipStorage().setItem(53, new ItemStack(Items.DIAMOND, 17));
        ship.getAmmoStorage().setItem(20, new ItemStack(Items.BLAZE_POWDER, 33));
        ship.getAmmoStorage().setItem(53, new ItemStack(Items.IRON_BLOCK, 9));
        ship.getRepairStorage().setItem(40, new ItemStack(Items.SPRUCE_LOG, 12));
        ship.setVerticalRateBps(2.5);

        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, sl.registryAccess());
        ship.saveWithoutId(out);
        CompoundTag tag = out.buildResult();
        AirshipEntity copy = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING, sl.registryAccess(), tag));
        h.assertTrue(copy.getShipStorage().getItem(53).is(Items.DIAMOND) && copy.getShipStorage().getItem(53).getCount() == 17, "ship inventory persisted");
        h.assertTrue(copy.getAmmoStorage().getItem(20).getCount() == 33 && copy.getAmmoStorage().getItem(53).is(Items.IRON_BLOCK), "ammunition storage persisted");
        h.assertTrue(copy.getRepairStorage().getItem(40).is(Items.SPRUCE_LOG) && copy.getRepairStorage().getItem(40).getCount() == 12, "repair inventory persisted");
        h.assertTrue(Math.abs(copy.getVerticalRateBps() - 2.5) < 1e-6, "vertical rate persisted: " + copy.getVerticalRateBps());

        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        AirshipNavMenu menu = new AirshipNavMenu(1, p.getInventory(), ship);
        h.assertTrue(menu.slots.size() == AirshipNavMenu.FUEL_END && AirshipNavMenu.FUEL_END == 253, "nav menu has lodestone + player + 4x54 slots: " + menu.slots.size());
        h.assertTrue(menu.slots.get(AirshipNavMenu.SHIP_START + 53).getItem().is(Items.DIAMOND), "menu exposes ship inventory slot 54");
        ship.discard();
        h.succeed();
    }

    static void turretShipAmmo(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        ship.getAmmoStorage().setItem(0, new ItemStack(Items.BLAZE_POWDER, 10));
        ship.getAmmoStorage().setItem(1, new ItemStack(Items.IRON_BLOCK, 4));
        h.assertTrue(ship.mountCraftableTurret(sl, 4, new ItemStack(ModItems.PORTABLE_AI_SENTRY_TURRET.get()), null), "mount portable");
        h.assertTrue(ship.mountCraftableTurret(sl, 5, new ItemStack(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), null), "mount HV");
        h.assertTrue(ship.mountCraftableTurret(sl, 8, new ItemStack(ModItems.AI_SENTRY_CANNON.get()), null), "mount cannon");
        PortableSentryTurret pt = (PortableSentryTurret) ship.getMountedTurret(sl, 4);
        HighVoltageSentryTurret hv = (HighVoltageSentryTurret) ship.getMountedTurret(sl, 5);
        AiSentryCannon cn = (AiSentryCannon) ship.getMountedTurret(sl, 8);

        h.assertTrue(pt.countAmmo() == 10 && hv.countAmmo() == 10, "mounted blaze turrets see ship blaze powder: " + pt.countAmmo());
        h.assertTrue(cn.countAmmo() == 4, "mounted cannon sees ship iron blocks: " + cn.countAmmo());

        // own slots first
        pt.ammo.setItem(0, new ItemStack(Items.BLAZE_POWDER, 2));
        h.assertTrue(pt.consumeAmmo(1), "portable consumes");
        h.assertTrue(pt.ammo.getItem(0).getCount() == 1 && count(ship.getAmmoStorage(), Items.BLAZE_POWDER) == 10, "own ammo used first");
        h.assertTrue(pt.consumeAmmo(3), "portable consumes across own + ship");
        h.assertTrue(pt.ammo.getItem(0).isEmpty() && count(ship.getAmmoStorage(), Items.BLAZE_POWDER) == 8,
            "remainder pulled from ship storage: " + count(ship.getAmmoStorage(), Items.BLAZE_POWDER));
        h.assertTrue(hv.consumeAmmo(2) && count(ship.getAmmoStorage(), Items.BLAZE_POWDER) == 6, "HV pulls from ship storage");
        h.assertTrue(cn.consumeAmmo() && count(ship.getAmmoStorage(), Items.IRON_BLOCK) == 3, "cannon pulls iron blocks from ship storage");

        // unmounted turret does not use ship storage
        PortableSentryTurret free = ModEntities.PORTABLE_SENTRY_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        free.snapTo(ship.getX() + 30, ship.getY(), ship.getZ(), 0f, 0f);
        sl.addFreshEntity(free);
        h.assertTrue(free.countAmmo() == 0 && !free.consumeAmmo(1), "unmounted turret keeps its own ammo only");
        free.discard();
        ship.discard();
        h.succeed();
    }

    static void shiftClickAboveTurret(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        h.assertTrue(ship.mountCraftableTurret(sl, 0, new ItemStack(ModItems.PORTABLE_AI_SENTRY_TURRET.get()), null), "mount");
        Entity turret = ship.getMountedTurret(sl, 0);
        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        // stand on the upper deck, look at a point ~1.5 blocks above the turret
        Vec3 above = turret.position().add(0, turret.getBbHeight() + 1.5, 0);
        Vec3 stand = turret.position().add(2.5, 0.0, 2.5);
        p.snapTo(stand.x, stand.y, stand.z, 0f, 0f);
        Vec3 eye = p.getEyePosition();
        Vec3 d = above.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.atan2(-d.y, Math.hypot(d.x, d.z)));
        p.snapTo(stand.x, stand.y, stand.z, yaw, pitch);
        p.setYHeadRot(yaw); p.setXRot(pitch);
        p.setShiftKeyDown(false);
        h.assertTrue(!ship.tryOpenTurretAboveFor(p), "without shift nothing opens");
        p.setShiftKeyDown(true);
        Entity found = ship.findMountedTurretAlongLook(p, 7.0);
        h.assertTrue(found == turret, "shift look above the turret finds it: " + found + " p=" + p.position() + " yaw=" + p.getYRot() + " pitch=" + p.getXRot() + " view=" + p.getViewVector(1f) + " turret=" + turret.position() + " h=" + turret.getBbHeight() + " stand=" + stand + " above=" + above);
        // (mock players have no network connection, so check the server-side resolution the open call uses)
        h.assertTrue(p.isShiftKeyDown() && ship.findMountedTurretAlongLook(p, 7.0) instanceof net.minecraft.world.MenuProvider,
            "shift + left-click above resolves to the turret's inventory menu");
        h.assertTrue(turret.isAlive(), "opening does not remove the turret");

        // looking away: nothing opens
        p.snapTo(stand.x, stand.y, stand.z, yaw + 180f, 0f);
        p.setYHeadRot(yaw + 180f); p.setXRot(0f);
        h.assertTrue(!ship.tryOpenTurretAboveFor(p), "looking away opens nothing");
        ship.discard();
        h.succeed();
    }

    static void removeTurretButton(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        h.assertTrue(ship.mountCraftableTurret(sl, 5, new ItemStack(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), null), "mount HV");
        HighVoltageSentryTurret hv = (HighVoltageSentryTurret) ship.getMountedTurret(sl, 5);
        Vec3 pos = hv.position();
        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        p.snapTo(pos.x + 1.5, pos.y, pos.z, 0f, 0f);
        h.assertTrue(hv instanceof net.minecraft.world.MenuProvider, "mounted turret has an inventory menu with the Remove Turret button");
        boolean removed = hv.removeFromAirshipDropInPlace(sl);
        h.assertTrue(removed && hv.isRemoved(), "remove button removes the turret");
        h.assertTrue(ship.getMountedTurret(sl, 5) == null && ship.getMountedTurretCount() == 0, "hardpoint freed");
        var drops = sl.getEntitiesOfClass(ItemEntity.class, new AABB(pos, pos).inflate(2.0),
            e -> e.getItem().is(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()));
        h.assertTrue(!drops.isEmpty(), "turret item dropped in place at the hardpoint");
        h.assertTrue(ship.mountCraftableTurret(sl, 5, new ItemStack(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), null), "hardpoint can be reused");
        ship.discard();
        h.succeed();
    }

    static void rampCollisionStairs(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        ship.setRampDeployed(true);
        Player crew = h.makeMockPlayer(GameType.SURVIVAL);
        h.getLevel().addFreshEntity(crew);
        // 1. player slightly below the ramp surface inside the footprint is lifted onto the ramp (cannot fall through)
        crew.setPos(ship.getX() - 8.0, ship.getY() + 4.0 - 0.8, ship.getZ());
        crew.setDeltaMovement(new Vec3(0, -0.6, 0));
        ship.tick();
        h.assertTrue(Math.abs(crew.getY() - (ship.getY() + 4.0)) < 0.05 && crew.onGround(),
            "player under/through ramp surface is held on the ramp: y=" + (crew.getY() - ship.getY()));

        // 2. walking up the ramp (toward the ship, from -11.0 to -4.5) steps up without jumping
        crew.setPos(ship.getX() - 11.0, ship.getY() + AirshipDeckPhysics.rampSurfaceY(-11.0), ship.getZ());
        double prevY = crew.getY();
        boolean stepped = true;
        for (double lx = -10.5; lx <= -4.5; lx += 0.5) {
            crew.setPos(ship.getX() + lx, crew.getY(), ship.getZ());
            crew.setDeltaMovement(Vec3.ZERO);
            ship.tick();
            double expect = ship.getY() + AirshipDeckPhysics.rampSurfaceY(lx);
            if (Math.abs(crew.getY() - expect) > 0.05 || crew.getY() < prevY - 1e-6) stepped = false;
            prevY = crew.getY();
        }
        h.assertTrue(stepped && Math.abs(crew.getY() - (ship.getY() + AirshipDeckPhysics.rampSurfaceY(-4.5))) < 0.05,
            "walking up the ramp steps the player up like stairs: y=" + (crew.getY() - ship.getY()));

        // 3. ramp closed: no ramp collision
        ship.setRampDeployed(false);
        crew.setPos(ship.getX() - 8.0, ship.getY() + 2.5, ship.getZ());
        ship.tick();
        h.assertTrue(Math.abs(crew.getY() - (ship.getY() + 2.5)) < 0.05, "closed ramp has no collision");
        ship.discard();
        h.succeed();
    }

    static void smoothYawTurn(GameTestHelper h) {
        // Steering smoothing: autopilot turns the bow toward a destination to starboard. The destination bearing
        // drifts slightly while the ship moves, so each tick compares the yaw step against the CURRENT desired heading.
        AirshipEntity ship = spawn(h, 0.5, 120, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 64));
        int destX = net.minecraft.util.Mth.floor(ship.getX()) + 400;
        int destZ = net.minecraft.util.Mth.floor(ship.getZ());
        ship.setDestination(destX, destZ);
        ship.setAutopilot(true);
        float prev = ship.getYRot();
        float prevStep = 0f;
        int signFlips = 0;
        int wrongWaySteps = 0;
        float maxOvershoot = 0f;
        int settledTicks = 0;
        float maxStepAfterSettle = 0f;
        StringBuilder trace = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            float desiredBefore = AirshipEntity.yawForBowDirection(destX + 0.5 - ship.getX(), destZ + 0.5 - ship.getZ());
            ship.tick();
            float yaw = ship.getYRot();
            float desired = AirshipEntity.yawForBowDirection(destX + 0.5 - ship.getX(), destZ + 0.5 - ship.getZ());
            float step = net.minecraft.util.Mth.wrapDegrees(yaw - prev);
            float remBefore = net.minecraft.util.Mth.wrapDegrees(desiredBefore - prev);
            float remAfter = net.minecraft.util.Mth.wrapDegrees(desired - yaw);
            if (i < 80 && i % 4 == 0) trace.append(String.format(" %.2f", yaw));
            if (Math.abs(step) > 1e-4f && Math.abs(prevStep) > 1e-4f && Math.signum(step) != Math.signum(prevStep)) signFlips++;
            // a step that moves the bow away from the heading it is steering toward
            if (Math.abs(step) > 0.01f && Math.abs(remBefore) > 0.5f && Math.signum(step) != Math.signum(remBefore)) wrongWaySteps++;
            // overshoot: heading error changes side while the bow was within one max turn step of the heading
            if (Math.signum(remAfter) != Math.signum(remBefore) && Math.abs(remBefore) < 2.0f && Math.abs(remAfter) > 0.05f && i > 5) {
                maxOvershoot = Math.max(maxOvershoot, Math.abs(remAfter));
            }
            if (Math.abs(remAfter) < 0.5f) settledTicks++;
            if (settledTicks > 20) maxStepAfterSettle = Math.max(maxStepAfterSettle, Math.abs(step));
            if (Math.abs(step) > 1e-4f) prevStep = step;
            prev = yaw;
        }
        float finalDesired = AirshipEntity.yawForBowDirection(destX + 0.5 - ship.getX(), destZ + 0.5 - ship.getZ());
        float finalErr = Math.abs(net.minecraft.util.Mth.wrapDegrees(finalDesired - ship.getYRot()));
        System.out.println("[u13_smooth_yaw_turn] flips=" + signFlips + " wrongWay=" + wrongWaySteps + " overshoot=" + maxOvershoot
            + " settledTicks=" + settledTicks + " maxStepAfterSettle=" + maxStepAfterSettle + " finalErr=" + finalErr + " trace:" + trace);
        h.assertTrue(signFlips == 0, "yaw turns monotonically without direction flips: flips=" + signFlips + " trace:" + trace);
        h.assertTrue(wrongWaySteps == 0, "yaw never turns away from the target heading: wrongWay=" + wrongWaySteps);
        h.assertTrue(maxOvershoot < 0.05f, "yaw does not overshoot target heading: overshoot=" + maxOvershoot);
        h.assertTrue(settledTicks > 100, "bow reaches the target heading: settledTicks=" + settledTicks);
        h.assertTrue(maxStepAfterSettle < 0.1f, "yaw does not oscillate after settling: maxStep=" + maxStepAfterSettle);
        h.assertTrue(finalErr < 0.5f, "bow settles on target heading: err=" + finalErr);
        ship.discard();
        h.succeed();
    }

    static void navFuelTab(GameTestHelper h) {
        // Fuel tab in the wheel (nav) menu shows the ship's existing fuel inventory, the same one the H menu Fuel tab uses
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 60, 0.5);
        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        Vec3 near = ship.localToWorld(new Vec3(0.0, 8.0, 10.0));
        p.setPos(near.x, near.y, near.z);
        AirshipNavMenu nav = new AirshipNavMenu(1, p.getInventory(), ship);
        com.noctra.zuckerwars.entity.airship.AirshipMenu hm = new com.noctra.zuckerwars.entity.airship.AirshipMenu(2, p.getInventory(), ship);
        h.assertTrue(nav.slots.size() == 253, "nav menu slot count 253: " + nav.slots.size());
        h.assertTrue(nav.slots.get(AirshipNavMenu.FUEL_START).container == ship.getFuel(), "nav fuel tab uses the ship's fuel container");
        h.assertTrue(hm.slots.get(0).container == ship.getFuel(), "H menu fuel tab uses the ship's fuel container");

        // rules: furnace fuel accepted, dirt rejected, empty bucket accepted with max stack 1
        var fs = nav.slots.get(AirshipNavMenu.FUEL_START);
        h.assertTrue(fs.mayPlace(new ItemStack(Items.COAL)), "fuel tab accepts coal");
        h.assertTrue(fs.mayPlace(new ItemStack(Items.LAVA_BUCKET)), "fuel tab accepts lava bucket");
        h.assertTrue(!fs.mayPlace(new ItemStack(Items.DIRT)), "fuel tab rejects dirt");
        h.assertTrue(fs.mayPlace(new ItemStack(Items.BUCKET)) && fs.getMaxStackSize(new ItemStack(Items.BUCKET)) == 1, "empty bucket allowed, max stack 1");

        // put fuel in through the nav menu fuel tab
        nav.slots.get(AirshipNavMenu.FUEL_START).set(new ItemStack(Items.COAL, 3));
        nav.slots.get(AirshipNavMenu.FUEL_START + 5).set(new ItemStack(Items.LAVA_BUCKET));
        h.assertTrue(hm.slots.get(0).getItem().is(Items.COAL) && hm.slots.get(0).getItem().getCount() == 3, "H menu sees coal placed in nav fuel tab");
        h.assertTrue(hm.slots.get(5).getItem().is(Items.LAVA_BUCKET), "H menu sees lava bucket placed in nav fuel tab");
        hm.slots.get(1).set(new ItemStack(Items.COAL_BLOCK, 2));
        h.assertTrue(nav.slots.get(AirshipNavMenu.FUEL_START + 1).getItem().is(Items.COAL_BLOCK), "nav fuel tab sees coal blocks placed in H menu");

        // shift-click routing into fuel when the fuel tab is open
        nav.clickMenuButton(p, 30 + AirshipNavMenu.TAB_FUEL);
        h.assertTrue(nav.serverTab == AirshipNavMenu.TAB_FUEL, "server knows fuel tab is open");
        p.getInventory().setItem(0, new ItemStack(Items.COAL, 10));
        nav.quickMoveStack(p, 1 + 27); // hotbar slot 0 is menu index 28? player slots: 1..27 main, 28..36 hotbar
        int coalNav = count(ship.getFuel(), Items.COAL);
        h.assertTrue(coalNav == 13, "shift-click on fuel tab moves coal into fuel: " + coalNav);

        // burn behavior: 1 coal per 10 s while moving, observed identically from both menus
        ship.getFuel().clearContent();
        nav.slots.get(AirshipNavMenu.FUEL_START).set(new ItemStack(Items.COAL, 3));
        ship.setAutopilot(true);
        double pinX = ship.getX(), pinZ = ship.getZ();
        for (int t = 0; t < 200; t++) { ship.tick(); ship.setPos(pinX, ship.getY(), pinZ); }
        nav.broadcastChanges();
        hm.broadcastChanges();
        long eNav = nav.fuelEnergy(), eH = hm.fuelEnergy();
        h.assertTrue(eNav == eH, "both menus report the same fuel energy: nav=" + eNav + " h=" + eH);
        h.assertTrue(Math.abs(eNav - 2 * 1600) < 40, "after 10 s moving about 2 coal remain: " + eNav);
        h.assertTrue(nav.fuelBurnLeft() == hm.fuelBurnLeft(), "both menus report the same burn timer");

        // lava bucket leaves an empty bucket behind when consumed
        ship.getFuel().clearContent();
        nav.slots.get(AirshipNavMenu.FUEL_START).set(new ItemStack(Items.LAVA_BUCKET));
        ship.getFuel().consumeOneFuel();
        h.assertTrue(hm.slots.get(0).getItem().is(Items.BUCKET), "lava bucket leaves empty bucket, visible in H menu: " + hm.slots.get(0).getItem());
        ship.discard();
        h.succeed();
    }

    static void verticalRate(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 80, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 64));
        h.assertTrue(Math.abs(ship.getVerticalRateBps() - AirshipEntity.DEF_VERTICAL_RATE_BPS) < 1e-6, "default vertical rate 4 b/s");
        ship.setVerticalRateBps(2.0);
        double y0 = ship.getY();
        double maxStep = 0;
        double prevV = 0;
        double maxAccel = 0;
        for (int i = 0; i < 80; i++) {
            ship.applyManualButtons(false, false, false, false, true, false);
            double before = ship.getY();
            ship.tick();
            double v = ship.getY() - before;
            maxStep = Math.max(maxStep, v);
            maxAccel = Math.max(maxAccel, Math.abs(v - prevV));
            prevV = v;
        }
        double climbedSlow = ship.getY() - y0;
        h.assertTrue(maxStep <= 2.0 / 20.0 + 1e-6, "ascent limited to 2 b/s: max step=" + maxStep);
        h.assertTrue(maxAccel <= (2.0 / 20.0) / 30.0 + 1e-6, "vertical speed eases in: max accel=" + maxAccel);

        ship.setVerticalRateBps(8.0);
        double y1 = ship.getY();
        for (int i = 0; i < 80; i++) {
            ship.applyManualButtons(false, false, false, false, true, false);
            ship.tick();
        }
        double climbedFast = ship.getY() - y1;
        h.assertTrue(climbedFast > climbedSlow + 1.0, "higher rate climbs faster: slow=" + climbedSlow + " fast=" + climbedFast);
        ship.setVerticalRateBps(50.0);
        h.assertTrue(ship.getVerticalRateBps() <= 10.0, "rate clamped to 10");
        ship.discard();
        h.succeed();
    }
}
