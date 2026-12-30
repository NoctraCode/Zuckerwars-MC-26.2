package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipNavMenu;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** Update 14 (t61u) GameTests for the SCU Airship: Galleon tuning, Misc tab, forced landing, auto repair, targeting modes. */
final class Update14GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_turn_speed", () -> Update14GameTests::turnSpeed);
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_map_range", () -> Update14GameTests::mapRange);
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_landing_radius", () -> Update14GameTests::landingRadius);
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_remove_airship", () -> Update14GameTests::removeAirship);
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_forced_landing", () -> Update14GameTests::forcedLanding);
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_auto_repair", () -> Update14GameTests::autoRepair);
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_targeting_modes", () -> Update14GameTests::targetingModes);
        AdmiralGameTests.TEST_FUNCTIONS.register("u14_momentum_100ms", () -> Update14GameTests::momentum100ms);
    }

    private static AirshipEntity spawn(GameTestHelper h, double dx, double dy, double dz) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        AirshipEntity ship = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(p.getX() + dx, p.getY() + dy, p.getZ() + dz, 0f, 0f);
        sl.addFreshEntity(ship);
        return ship;
    }

    static void turnSpeed(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 120, 0.5);
        h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_AIRSHIP_TURN_SPEED - 10.0) < 1e-9, "config default turn speed 10 deg/s");
        h.assertTrue(Math.abs(ship.getTurnDegPer100ms() - 1.0) < 1e-6, "default 1 deg per 100 ms: " + ship.getTurnDegPer100ms());
        ship.setTurnDegPer100ms(5.0);
        h.assertTrue(Math.abs(ship.getTurnDegPer100ms() - 2.0) < 1e-6, "limit 2 deg per 100 ms: " + ship.getTurnDegPer100ms());
        ship.setTurnDegPer100ms(0.0);
        h.assertTrue(Math.abs(ship.getTurnDegPer100ms() - 0.1) < 1e-6, "minimum 0.1 deg per 100 ms: " + ship.getTurnDegPer100ms());
        ship.adjustTurnDegPer100ms(0.1);
        h.assertTrue(Math.abs(ship.getTurnDegPer100ms() - 0.2) < 1e-6, "step 0.1: " + ship.getTurnDegPer100ms());

        // Manual right turn at default speed turns about 0.5 deg per tick (1 deg per 100 ms) once ramped up
        ship.setTurnDegPer100ms(1.0);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 64));
        ship.setYRot(0f);
        float start = ship.getYRot();
        float maxStep = 0f;
        float prev = ship.getYRot();
        for (int i = 0; i < 40; i++) {
            ship.applyManualButtons(false, false, false, true, false, false);
            ship.tick();
            float step = Math.abs(Mth.wrapDegrees(ship.getYRot() - prev));
            maxStep = Math.max(maxStep, step);
            prev = ship.getYRot();
        }
        float turned = Math.abs(Mth.wrapDegrees(ship.getYRot() - start));
        System.out.println("[u14_turn_speed] manual right 40 ticks turned=" + turned + " maxStep=" + maxStep);
        h.assertTrue(maxStep <= 0.5f + 1e-3f, "turn step never exceeds 0.5 deg/tick: " + maxStep);
        h.assertTrue(turned > 12f && turned <= 20.01f, "about 20 deg in 40 ticks at default: " + turned);

        // Persistence
        ship.setTurnDegPer100ms(1.7);
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, h.getLevel().registryAccess());
        ship.saveWithoutId(out);
        AirshipEntity copy = ModEntities.SCU_AIRSHIP_GALLEON.get().create(h.getLevel(), EntitySpawnReason.LOAD);
        copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, h.getLevel().registryAccess(), out.buildResult()));
        h.assertTrue(Math.abs(copy.getTurnDegPer100ms() - 1.7) < 1e-6, "turn speed saved per ship: " + copy.getTurnDegPer100ms());
        ship.discard();
        h.succeed();
    }

    static void mapRange(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        int half = AirshipEntity.NAV_MAP_SIZE * AirshipEntity.NAV_MAP_STEP / 2;
        h.assertTrue(half == 1280, "map half span 1280 blocks (8x old 160): " + half);
        h.assertTrue(AirshipEntity.NAV_MAP_SIZE == 64, "payload stays 64x64 cells");
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        int farX = p.getX() + 1000;
        int farZ = p.getZ() + 1000;
        boolean loadedBefore = sl.hasChunkAt(farX, farZ);
        var res1 = com.noctra.zuckerwars.entity.airship.AirshipNavMapSampler.sampleSyncForTest(sl, p.getX(), p.getZ());
        boolean loadedAfter = sl.hasChunkAt(farX, farZ);
        System.out.println("[u14_map_range] loaded=" + res1.loadedCount() + " unloaded=" + res1.unloadedCount() + " dark=" + res1.darkCount() + " ms=" + res1.elapsedMs());
        h.assertTrue(loadedBefore == loadedAfter, "map sampling must not force-load distant chunks");
        h.assertTrue(res1.colors().length == 4096, "64x64 color grid");
        h.assertTrue(res1.unloadedCount() > 0, "samples unloaded terrain cells beyond loaded chunks: " + res1.unloadedCount());
        h.assertTrue(res1.darkCount() == 0, "no dark unknown cells in valid terrain: dark=" + res1.darkCount());
        // Second call uses the per-dimension cache and returns the same colors
        var res2 = com.noctra.zuckerwars.entity.airship.AirshipNavMapSampler.sampleSyncForTest(sl, p.getX(), p.getZ());
        h.assertTrue(java.util.Arrays.equals(res1.colors(), res2.colors()), "cached map matches initial sample");
        h.succeed();
    }

    static void landingRadius(GameTestHelper h) {
        h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_AIRSHIP_LANDING_RADIUS - 80.0) < 1e-9, "landing radius default 80");
        h.assertTrue(Math.abs(ZuckerwarsConfig.airshipLandingSearchRadius() - 80.0) < 1e-9, "effective landing radius 80: " + ZuckerwarsConfig.airshipLandingSearchRadius());
        h.assertTrue(Math.abs(ZuckerwarsConfig.airshipAutopilotRadius() - 50.0) < 1e-6, "autopilot targeting radius 50: " + ZuckerwarsConfig.airshipAutopilotRadius());
        h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION >= 17, "config version 17");
        h.succeed();
    }

    static void removeAirship(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 60, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL, 10));
        ship.getRepairStorage().setItem(0, new ItemStack(Items.OAK_LOG, 5));
        ship.getShipStorage().setItem(0, new ItemStack(Items.DIAMOND, 3));
        ship.getAmmoStorage().setItem(0, new ItemStack(Items.BLAZE_POWDER, 7));
        ship.getLodestoneSlot().setItem(0, new ItemStack(Items.COMPASS, 1));
        ship.getCabinChest(0).setItem(0, new ItemStack(Items.EMERALD, 2));
        h.assertTrue(ship.mountCraftableTurret(sl, 5, new ItemStack(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), null), "mount HV");
        h.assertTrue(ship.mountCraftableTurret(sl, 2, new ItemStack(ModItems.AI_SENTRY_CANNON.get()), null), "mount cannon");
        Entity hv = ship.getMountedTurret(sl, 5);
        Entity cannon = ship.getMountedTurret(sl, 2);
        Vec3Box box = new Vec3Box(ship.position());

        // Confirmation: first click arms only
        var player = h.makeMockServerPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.snapTo(ship.getX(), ship.getY() + 8.0, ship.getZ() + 10.5, 0f, 0f);
        AirshipNavMenu menu = new AirshipNavMenu(1, player.getInventory(), ship);
        try { menu.clickMenuButton(player, AirshipNavMenu.BTN_REMOVE_AIRSHIP); } catch (NullPointerException ignored) {}
        h.assertTrue(!ship.isRemoved(), "first Remove Airship click only arms confirmation");
        h.assertTrue(menu.removeArmed(), "remove armed after first click");
        try { menu.clickMenuButton(player, AirshipNavMenu.BTN_REMOVE_AIRSHIP); } catch (NullPointerException ignored) {}
        h.assertTrue(ship.isRemoved(), "second click removes the airship");
        h.assertTrue(hv.isRemoved() && cannon.isRemoved(), "mounted turret and cannon removed");
        AABB area = box.aabb.inflate(30.0);
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(ModItems.SCU_AIRSHIP_GALLEON.get())).isEmpty(), "airship item dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(Items.DIAMOND)).isEmpty(), "ship inventory dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(Items.COAL)).isEmpty(), "fuel dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(Items.OAK_LOG)).isEmpty(), "repair items dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(Items.BLAZE_POWDER)).isEmpty(), "ammunition dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(Items.EMERALD)).isEmpty(), "cabin chest dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(Items.COMPASS)).isEmpty(), "lodestone slot dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get())).isEmpty(), "HV turret dropped");
        h.assertTrue(!sl.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(ModItems.AI_SENTRY_CANNON.get())).isEmpty(), "cannon dropped");
        for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, area)) ie.discard();
        h.succeed();
    }

    private record Vec3Box(AABB aabb) {
        Vec3Box(net.minecraft.world.phys.Vec3 p) { this(new AABB(p, p)); }
    }

    static void forcedLanding(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 60, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 64));
        ship.setAutopilot(true);
        ship.setAirshipHealth(0f);
        h.assertTrue(ship.isForcedLanding() && !ship.isAutopilot(), "0 health starts forced landing and disables autopilot");
        ship.setAutopilot(true);
        h.assertTrue(!ship.isAutopilot(), "autopilot cannot be enabled while crippled");
        double y0 = ship.getY();
        ship.tick();
        double dy = y0 - ship.getY();
        h.assertTrue(Math.abs(dy - 0.25) < 1e-3, "descends 5 blocks per second (0.25/tick): " + dy);
        int ticks = 1;
        while (!ship.isForcedLanded() && ticks < 1200) { ship.tick(); ticks++; }
        int ground = ship.sampleHullFootprintMaxY(sl, Mth.floor(ship.getX()), Mth.floor(ship.getZ()));
        System.out.println("[u14_forced_landing] ticks=" + ticks + " y=" + ship.getY() + " ground=" + ground + " ramp=" + ship.isRampDeployed());
        h.assertTrue(ship.isForcedLanded(), "forced landing reaches the ground");
        h.assertTrue(Math.abs(ship.getY() - ground) < 0.05, "rests on the ground without clipping: y=" + ship.getY() + " ground=" + ground);
        h.assertTrue(ship.isRampDeployed(), "ramp opens on forced landing touchdown");
        double yl = ship.getY();
        ship.applyManualButtons(false, false, false, false, true, false);
        for (int i = 0; i < 20; i++) ship.tick();
        h.assertTrue(Math.abs(ship.getY() - yl) < 1e-3, "stays grounded while at 0 health");
        ship.getRepairStorage().setItem(0, new ItemStack(Items.IRON_INGOT, 40));
        for (int i = 0; i < 12; i++) ship.tick();
        h.assertTrue(ship.getAirshipHealth() > 0f && !ship.isForcedLanded(), "repair above 0 releases the grounded state: hp=" + ship.getAirshipHealth());
        ship.discard();
        h.succeed();
    }

    static void autoRepair(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 80, 0.5);
        ship.setAirshipHealth(500f);
        ship.getRepairStorage().setItem(0, new ItemStack(Items.OAK_LOG, 64));
        ship.getRepairStorage().setItem(1, new ItemStack(Items.OAK_LOG, 64));
        for (int i = 0; i < 10; i++) ship.tick();
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 500f) < 0.5f && ship.availableRepairUnits() > 0.39 && ship.availableRepairUnits() < 0.41,
            "128 logs stay stored, no repair yet: hp=" + ship.getAirshipHealth() + " credit=" + ship.getRepairCredit());
        ship.getRepairStorage().setItem(2, new ItemStack(Items.IRON_INGOT, 24));
        for (int i = 0; i < 10; i++) ship.tick();
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 600f) < 0.5f, "auto repair +10% once requirements met: hp=" + ship.getAirshipHealth());
        ship.discard();
        h.succeed();
    }

    static void targetingModes(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 100, 0.5);
        AirshipEntity other = spawn(h, 20.5, 100, 0.5);
        ship.setAutopilot(true);
        ship.setAutopilotTargeting(true);
        h.assertTrue(!ship.isApTargetAirships() && !ship.isApOnlyZborg(), "new modes default off");
        h.assertTrue(!ship.isAutopilotTarget(other), "other airship not targeted by default");
        ship.setApTargetAirships(true);
        h.assertTrue(ship.isAutopilotTarget(other) && !ship.isAutopilotTarget(ship), "other airship targeted, not itself");
        h.assertTrue(ship.wantsOtherAirshipTargets(), "mounted turrets may engage other airships");
        h.assertTrue(ship.findOtherAirshipTargetForTurret(sl, ship.position(), 50.0) == other, "turret finds the other airship");
        Zombie zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(sl, EntitySpawnReason.COMMAND);
        zombie.snapTo(ship.getX() + 5, ship.getY() + 8, ship.getZ(), 0f, 0f);
        sl.addFreshEntity(zombie);
        ship.setApTargetHostile(true);
        h.assertTrue(ship.isAutopilotTarget(zombie), "hostile targeted normally");
        ship.setApOnlyZborg(true);
        h.assertTrue(!ship.isAutopilotTarget(zombie), "only Zuckerborg-affiliated excludes plain hostile mobs");
        h.assertTrue(!ship.isAutopilotTarget(other) && !ship.wantsOtherAirshipTargets(), "only Zuckerborg-affiliated excludes other airships");
        // persistence
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, sl.registryAccess());
        ship.saveWithoutId(out);
        AirshipEntity copy = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.LOAD);
        copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, sl.registryAccess(), out.buildResult()));
        h.assertTrue(copy.isApTargetAirships() && copy.isApOnlyZborg(), "new targeting modes persisted");
        zombie.discard();
        other.discard();
        ship.discard();
        h.succeed();
    }

    static void momentum100ms(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 150, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 64));
        ship.setAutopilot(true); // no destination: cruises straight ahead (-Z at yaw 0)
        double prevSpeed = 0.0;
        int heldPairs = 0, changedPairs = 0;
        double speedAt200 = 0.0;
        StringBuilder trace = new StringBuilder();
        for (int i = 0; i < 320; i++) {
            ship.tick();
            double sp = Math.hypot(ship.getDeltaMovement().x, ship.getDeltaMovement().z) * 20.0;
            if (i > 2 && i < 150) {
                if (Math.abs(sp - prevSpeed) < 1e-6) heldPairs++; else changedPairs++;
            }
            if (i < 60) trace.append(String.format(" %.3f", sp));
            if (i == 200) speedAt200 = sp;
            prevSpeed = sp;
        }
        double cruise = ship.getAutopilotSpeed();
        System.out.println("[u14_momentum_100ms] held=" + heldPairs + " changed=" + changedPairs + " speedAt200=" + speedAt200 + " cruise=" + cruise + " trace:" + trace);
        h.assertTrue(heldPairs > 20, "horizontal speed is held between 100 ms updates: held=" + heldPairs + " changed=" + changedPairs);
        h.assertTrue(Math.abs(speedAt200 - cruise) < 0.3, "reaches the same cruise speed: " + speedAt200 + " vs " + cruise);
        ship.discard();
        h.succeed();
    }

    private Update14GameTests() {}
}
