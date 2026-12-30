package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.Optional;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipMountableTurret;
import com.noctra.zuckerwars.entity.airship.AirshipPartEntity;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Update 12 (t55u) GameTests:
 * 1. Dimensions (35b long x 9b hull height, 3b interior floors, balloon outside hitbox) & Captain's Cabin 4 storage chests
 * 2. Redstone power delivered to ALL mounted hardpoint turrets (Portable, HV, Cannon)
 * 3. Fixed outward-facing turrets, no auto-rotation, +-50 deg aim cone, strict block/hull LOS, +-30 deg rotation clamped outward
 * 4. Ship facing: bow faces destination; port or stern side faces targeted enemy
 * 5. Navigation: coordinates, Lodestone compass slot, autopilot defaults (7 b/s, 10s, 20 min AGL, 240 max Alt), ramp auto-close
 * 6. Auto-landing (Beneath & Flat within 50b of destination) without clipping + ramp auto-open on touchdown
 * 7. Manual on-screen buttons, velocity carry without falling through, middle/lower floor walls, 1-block upper rails, walkable ramp
 */
final class Update12GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u12_dimensions_cabin_chests", () -> Update12GameTests::dimensionsAndCabinChests);
        AdmiralGameTests.TEST_FUNCTIONS.register("u12_redstone_all_hardpoints", () -> Update12GameTests::redstoneAllHardpoints);
        AdmiralGameTests.TEST_FUNCTIONS.register("u12_turret_outward_cone_los_rotate", () -> Update12GameTests::turretOutwardConeLosRotate);
        AdmiralGameTests.TEST_FUNCTIONS.register("u12_facing_dest_and_broadside", () -> Update12GameTests::facingDestAndBroadside);
        AdmiralGameTests.TEST_FUNCTIONS.register("u12_nav_coords_lodestone_autopilot", () -> Update12GameTests::navCoordsLodestoneAutopilot);
        AdmiralGameTests.TEST_FUNCTIONS.register("u12_landing_and_ramp", () -> Update12GameTests::landingAndRamp);
        AdmiralGameTests.TEST_FUNCTIONS.register("u12_manual_buttons_and_collision", () -> Update12GameTests::manualButtonsAndCollision);
    }

    private static AirshipEntity spawn(GameTestHelper h, double dx, double dy, double dz) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        AirshipEntity ship = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(p.getX() + dx, p.getY() + dy, p.getZ() + dz, 0f, 0f);
        sl.addFreshEntity(ship);
        return ship;
    }

    static void dimensionsAndCabinChests(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 30, 0.5);
        h.assertTrue(AirshipEntity.HULL_LENGTH == 35, "hull length is 35 (+10b): " + AirshipEntity.HULL_LENGTH);
        h.assertTrue(AirshipEntity.HULL_HEIGHT == 9, "hull height is 9 (-4b): " + AirshipEntity.HULL_HEIGHT);
        h.assertTrue(AirshipEntity.LOWER_DECK_HEIGHT == 3, "each interior floor is 3b tall: " + AirshipEntity.LOWER_DECK_HEIGHT);
        h.assertTrue(AirshipDeckPhysics.UPPER_DECK_Y == 8.0 && AirshipDeckPhysics.LOWER_DECK_1_Y == 5.0 && AirshipDeckPhysics.LOWER_DECK_2_Y == 2.0,
            "deck planes at Y=2, 5, 8 (3b interior floors)");
        h.assertTrue(ship.getBoundingBox().maxY <= ship.getY() + 9.05, "balloon excluded from hitbox: " + (ship.getBoundingBox().maxY - ship.getY()));

        int chests = 0, helms = 0, balloons = 0;
        for (var p : ship.getParts()) {
            if (p instanceof AirshipPartEntity ap) {
                if (ap.role == AirshipPartEntity.Role.CABIN_CHEST) chests++;
                if (ap.role == AirshipPartEntity.Role.HELM) helms++;
                if (ap.role == AirshipPartEntity.Role.BALLOON) balloons++;
            }
        }
        h.assertTrue(balloons == 0 && helms == 1 && chests == 4, "0 balloon parts, 1 helm, 4 cabin chests; got " + balloons + "/" + helms + "/" + chests);

        // Verify Captain's Cabin storage chests hold items
        ship.getCabinChest(0).setItem(0, new ItemStack(Items.DIAMOND, 12));
        ship.getCabinChest(3).setItem(5, new ItemStack(Items.GOLD_INGOT, 7));
        h.assertTrue(ship.getCabinChest(0).getItem(0).is(Items.DIAMOND) && ship.getCabinChest(0).getItem(0).getCount() == 12, "cabin chest 0 stores items");
        h.assertTrue(ship.getCabinChest(3).getItem(5).is(Items.GOLD_INGOT) && ship.getCabinChest(3).getItem(5).getCount() == 7, "cabin chest 3 stores items");
        h.succeed();
    }

    static void redstoneAllHardpoints(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);

        h.assertTrue(ship.mountCraftableTurret(sl, 0, new ItemStack(ModItems.PORTABLE_AI_SENTRY_TURRET.get()), owner), "mount portable");
        h.assertTrue(ship.mountCraftableTurret(sl, 4, new ItemStack(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), owner), "mount hv");
        h.assertTrue(ship.mountCraftableTurret(sl, 8, new ItemStack(ModItems.AI_SENTRY_CANNON.get()), owner), "mount cannon");

        Entity e0 = ship.getMountedTurret(sl, 0);
        Entity e4 = ship.getMountedTurret(sl, 4);
        Entity e8 = ship.getMountedTurret(sl, 8);
        h.assertTrue(e0 instanceof PortableSentryTurret && e4 instanceof HighVoltageSentryTurret && e8 instanceof AiSentryCannon, "all 3 mounted");

        // Tick 20 ticks in mid-air with NO world redstone blocks: all 3 must stay powered!
        for (int t = 0; t < 20; t++) {
            ship.tick();
            e0.tick();
            e4.tick();
            e8.tick();
        }
        h.assertTrue(((PortableSentryTurret) e0).isPowered(), "mounted Portable Sentry Turret stays redstone powered");
        h.assertTrue(((HighVoltageSentryTurret) e4).isPowered(), "mounted High Voltage Turret stays redstone powered");
        h.assertTrue(((AiSentryCannon) e8).isRedstonePowered(), "mounted AI Sentry Cannon stays redstone powered");
        h.succeed();
    }

    static void turretOutwardConeLosRotate(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 35, 0.5);
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);

        // Hardpoint 8 is port_0 (X=-3.6, Y=5.18, outward = -X)
        h.assertTrue(ship.mountCraftableTurret(sl, 8, new ItemStack(ModItems.AI_SENTRY_CANNON.get()), owner), "mount port cannon");
        AiSentryCannon cannon = (AiSentryCannon) ship.getMountedTurret(sl, 8);
        cannon.getAmmoInventory().setItem(0, new ItemStack(Items.IRON_BLOCK, 16));
        ship.tick();
        cannon.tick();

        // 1. Outward direction must point -X (away from ship)
        Vec3 out = ship.getHardpointOutwardWorldDir(8, cannon.getMountYawOffsetDeg());
        h.assertTrue(out.x < -0.95 && Math.abs(out.z) < 0.05, "port hardpoint faces outward (-X), got " + out);

        // 2. Does NOT auto-rotate when ticking with no target
        float yawBefore = cannon.getAimYaw();
        for (int t = 0; t < 15; t++) { ship.tick(); cannon.tick(); }
        h.assertTrue(Math.abs(Mth.wrapDegrees(cannon.getAimYaw() - yawBefore)) < 0.5f,
            "mounted turret stays fixed and does not auto-rotate: before=" + yawBefore + " after=" + cannon.getAimYaw());

        // 3. Aim cone (+-50 deg): target straight outward (-X) is IN cone; target inward (+X) or 70 deg off is OUT of cone
        Vec3 muzzle = cannon.getMuzzlePos();
        Vec3 targetOut = muzzle.add(-12.0, 0.0, 0.0);
        Vec3 targetInward = muzzle.add(12.0, 0.0, 0.0);
        Vec3 target70Deg = muzzle.add(-12.0 * Math.cos(Math.toRadians(70)), 0.0, 12.0 * Math.sin(Math.toRadians(70)));
        h.assertTrue(AirshipMountableTurret.isWithinAimCone(sl, ship.getUUID(), 8, 0f, muzzle, targetOut), "target straight outward is within 50 deg cone");
        h.assertTrue(!AirshipMountableTurret.isWithinAimCone(sl, ship.getUUID(), 8, 0f, muzzle, targetInward), "target inward across ship rejected");
        h.assertTrue(!AirshipMountableTurret.isWithinAimCone(sl, ship.getUUID(), 8, 0f, muzzle, target70Deg), "target at 70 deg rejected (>50 deg limit)");

        // 4. Strict block LOS: placing a solid stone wall between muzzle and targetOut blocks LOS
        BlockPos wallPos = BlockPos.containing(muzzle.add(-5.0, 0.0, 0.0));
        sl.setBlockAndUpdate(wallPos, Blocks.STONE.defaultBlockState());
        h.assertTrue(!AirshipMountableTurret.hasClearLineOfSight(sl, cannon, muzzle, targetOut, null, ship.getUUID()),
            "solid block obstructs turret line of sight");
        sl.setBlockAndUpdate(wallPos, Blocks.AIR.defaultBlockState());
        h.assertTrue(AirshipMountableTurret.hasClearLineOfSight(sl, cannon, muzzle, targetOut, null, ship.getUUID()),
            "clear line of sight passes once wall is removed");

        // 5. 30-degree rotation buttons clamped outward (+-60 deg max)
        cannon.rotateMountYawBy(30f);
        h.assertTrue(Math.abs(cannon.getMountYawOffsetDeg() - 30f) < 0.01f, "+30 deg step works");
        cannon.rotateMountYawBy(30f);
        cannon.rotateMountYawBy(30f); // should clamp at +60 so it never faces into the hull!
        h.assertTrue(cannon.getMountYawOffsetDeg() <= 60.01f, "rotation clamps outward at max offset: " + cannon.getMountYawOffsetDeg());
        Vec3 rotOut = ship.getHardpointOutwardWorldDir(8, cannon.getMountYawOffsetDeg());
        h.assertTrue(rotOut.x < -0.45, "even at max rotation offset, turret still faces outward away from ship: " + rotOut);
        h.succeed();
    }

    static void facingDestAndBroadside(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 45, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 16));
        ship.setAutopilotTargeting(false);

        // Set destination directly East (+X = +120, same Z): bow should turn toward +90 deg
        ship.setDestination(Mth.floor(ship.getX()) + 120, Mth.floor(ship.getZ()));
        ship.setAutopilot(true);
        for (int t = 0; t < 260; t++) ship.tick(); // t61u: default turn speed is now 10 deg/s (was 45)
        Vec3 bow = ship.getBowForwardWorld();
        h.assertTrue(bow.x > 0.85, "bow faces east destination (+X); bow=" + bow + " yaw=" + ship.getYRot());

        // Finish travelling to the destination; broadside combat resumes once the ship has arrived.
        for (int t = 0; t < 3000 && Math.hypot(ship.getDestX() - ship.getX(), ship.getDestZ() - ship.getZ()) > 2.5; t++) ship.tick();
        ship.tick();

        // Now enable autopilot targeting and place a hostile zombie to the North (-Z) within 30 blocks:
        // Port side (-X local) or stern side (+Z local) must turn to face North (-Z)
        ship.setAutopilotTargeting(true);
        Zombie z = new Zombie(sl);
        z.snapTo(ship.getX(), ship.getY() + 5.0, ship.getZ() - 25.0, 0f, 0f);
        z.setNoAi(true);
        sl.addFreshEntity(z);
        for (int t = 0; t < 300; t++) ship.tick(); // t61u: slower default turn speed

        Vec3 toEnemy = new Vec3(z.getX() - ship.getX(), 0.0, z.getZ() - ship.getZ()).normalize();
        Vec3 portWorld = ship.rotateLocalOffset(new Vec3(-1.0, 0.0, 0.0)).normalize();
        Vec3 sternWorld = ship.rotateLocalOffset(new Vec3(0.0, 0.0, 1.0)).normalize();
        double portDot = portWorld.dot(toEnemy);
        double sternDot = sternWorld.dot(toEnemy);
        h.assertTrue(portDot > 0.75 || sternDot > 0.75,
            "port or stern side faces targeted enemy; portDot=" + portDot + " sternDot=" + sternDot + " yaw=" + ship.getYRot());
        h.succeed();
    }

    static void navCoordsLodestoneAutopilot(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 45, 0.5);

        // Verify defaults: 7 b/s autopilot speed, 10 s accel, 20 min AGL, 240 max alt
        h.assertTrue(Math.abs(ship.getAutopilotSpeed() - ZuckerwarsConfig.DEF_AIRSHIP_AUTOPILOT_SPEED) < 0.01, "default AP speed = 4.0, got " + ship.getAutopilotSpeed());
        h.assertTrue(Math.abs(ship.getAccelSetting() - 10.0) < 0.01, "default accel = 10.0s, got " + ship.getAccelSetting());
        h.assertTrue(Math.abs(ship.getAutopilotMinAgl() - 20.0) < 0.01, "default min AGL = 20, got " + ship.getAutopilotMinAgl());
        h.assertTrue(Math.abs(ship.getAutopilotMaxAlt() - 240.0) < 0.01, "default max alt = 240, got " + ship.getAutopilotMaxAlt());

        // Custom coordinates
        ship.setDestination(512, -384);
        h.assertTrue(ship.hasDestination() && ship.getDestX() == 512 && ship.getDestZ() == -384, "custom coords set destination");

        // Lodestone compass in same dimension overrides destination
        ItemStack lodeCompass = new ItemStack(Items.COMPASS);
        lodeCompass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(sl.dimension(), new BlockPos(900, 70, -450))), true));
        ship.getLodestoneSlot().setItem(0, lodeCompass);
        h.assertTrue(ship.getLodestoneStatus() == 1 && ship.getDestX() == 900 && ship.getDestZ() == -450,
            "lodestone compass sets destination to lodestone coords");

        // Unlinked compass sets status=3 gracefully without crashing
        ship.getLodestoneSlot().setItem(0, new ItemStack(Items.COMPASS));
        h.assertTrue(ship.getLodestoneStatus() == 3, "unlinked compass handled gracefully");

        // Enabling autopilot automatically closes the ramp!
        ship.setRampDeployed(true);
        h.assertTrue(ship.isRampDeployed(), "ramp starts open");
        ship.setAutopilot(true);
        h.assertTrue(!ship.isRampDeployed(), "enabling autopilot automatically closes ramp");
        h.succeed();
    }

    static void landingAndRamp(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 18, 0.5);
        ship.setRampDeployed(false);
        int expectedGroundY = ship.sampleHullFootprintMaxY(sl, Mth.floor(ship.getX()), Mth.floor(ship.getZ()));

        // Start LandingMode.BENEATH
        ship.startLanding(AirshipEntity.LandingMode.BENEATH);
        h.assertTrue(ship.isLandingActive(), "landing started");
        for (int t = 0; t < 160 && ship.isLandingActive(); t++) ship.tick();

        h.assertTrue(!ship.isLandingActive(), "ship finished landing");
        h.assertTrue(ship.getY() >= expectedGroundY - 0.05 && ship.getY() <= expectedGroundY + 0.2,
            "ship landed on top of surface without clipping: y=" + ship.getY() + " groundY=" + expectedGroundY);
        h.assertTrue(ship.isRampDeployed(), "side ramp automatically opens upon landing");

        // Verify FLAT_NEAR_DEST finder returns a valid spot within 50 blocks of destination
        int cx = Mth.floor(ship.getX()), cz = Mth.floor(ship.getZ());
        BlockPos flatSpot = ship.findNearestFlatLandingSpot(sl, cx, cz, 50);
        double d = Math.hypot(flatSpot.getX() - cx, flatSpot.getZ() - cz);
        h.assertTrue(d <= 50.5, "flat landing spot within 50 blocks: dist=" + d);
        h.succeed();
    }

    static void manualButtonsAndCollision(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 35, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 16));

        // 1. Player standing on upper deck is carried smoothly by manual Forward button without falling through
        Player crew = h.makeMockPlayer(GameType.SURVIVAL);
        crew.setPos(ship.getX(), ship.getY() + AirshipDeckPhysics.UPPER_DECK_Y, ship.getZ());
        sl.addFreshEntity(crew);
        double zStart = ship.getZ();
        for (int t = 0; t < 50; t++) {
            ship.applyManualButtons(true, false, false, false, false, false);
            ship.tick();
        }
        h.assertTrue(ship.getZ() < zStart - 1.0, "manual Forward button moved ship");
        h.assertTrue(Math.abs(crew.getZ() - ship.getZ()) < 0.5 && Math.abs(crew.getY() - (ship.getY() + AirshipDeckPhysics.UPPER_DECK_Y)) < 0.2,
            "player carried smoothly on deck while moving; crewY=" + crew.getY() + " deckY=" + (ship.getY() + AirshipDeckPhysics.UPPER_DECK_Y));
        h.assertTrue(crew.fallDistance == 0f && crew.onGround(), "no fall distance / grounded on moving deck");
        ship.applyManualButtons(false, false, false, false, false, false);

        // 2. Solid walls on middle floor (Y=5) prevent falling off sides/bow/stern
        crew.setPos(ship.getX() + 4.1, ship.getY() + AirshipDeckPhysics.LOWER_DECK_1_Y, ship.getZ());
        ship.tick();
        h.assertTrue(crew.getX() <= ship.getX() + AirshipDeckPhysics.HULL_HALF_W + 0.05,
            "middle floor wall clamps player inside hull: x=" + (crew.getX() - ship.getX()));

        // 3. Solid walls on lower floor (Y=2) prevent falling off stern
        crew.setPos(ship.getX(), ship.getY() + AirshipDeckPhysics.LOWER_DECK_2_Y, ship.getZ() + 17.3);
        ship.tick();
        h.assertTrue(crew.getZ() <= ship.getZ() + AirshipDeckPhysics.HULL_HALF_L + 0.05,
            "lower floor stern wall clamps player inside hull: z=" + (crew.getZ() - ship.getZ()));

        // 4. Upper deck 1-block-tall edge rails: blocked at deck height (Y=8.0), cleared when jumping over (Y=9.1)
        ship.setRampDeployed(false);
        crew.setPos(ship.getX() - 4.1, ship.getY() + AirshipDeckPhysics.UPPER_DECK_Y, ship.getZ());
        ship.tick();
        h.assertTrue(crew.getX() >= ship.getX() - AirshipDeckPhysics.HULL_HALF_W - 0.05,
            "upper deck 1-block rail blocks walking off edge at Y=8");

        crew.setPos(ship.getX() - 4.1, ship.getY() + AirshipDeckPhysics.RAIL_TOP_Y + 0.15, ship.getZ());
        ship.tick();
        h.assertTrue(crew.getX() < ship.getX() - AirshipDeckPhysics.HULL_HALF_W - 0.4,
            "player jumping above 1-block rail (Y=9.15) clears the rail to exit ship");

        // 5. Deployed port ramp is walkable down to ground level (update19: GeckoLib visual ramp is at -X)
        ship.setRampDeployed(true);
        crew.setPos(ship.getX() - 8.0, ship.getY() + 4.1, ship.getZ()); // midpoint of ramp: lx=-8 -> rampY=4.0
        crew.setDeltaMovement(Vec3.ZERO);
        ship.tick();
        h.assertTrue(Math.abs(crew.getY() - (ship.getY() + 4.0)) < 0.25 && crew.onGround(),
            "deployed starboard ramp supports player walking at midpoint Y=4.0; got " + (crew.getY() - ship.getY()));
        h.succeed();
    }
}
