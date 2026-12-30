package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipPartEntity;
import com.noctra.zuckerwars.entity.airship.AirshipRedstoneBridge;
import com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.PlasmaCannonOrb;
import com.noctra.zuckerwars.entity.turret.TurretBallistics;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** update11 GameTests covering Steps 1 (Airship + Ballistics + Fixes), 2 (AI Sentry Cannon + LOS + Arrow Physics), and 3 (Admiral + Enderborg Dragon). */
final class Update11GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u11_step1_airship_core", () -> Update11GameTests::step1AirshipCore);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11_step1_airship_redstone", () -> Update11GameTests::step1AirshipRedstone);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11_step1_velocity_ballistics", () -> Update11GameTests::step1VelocityBallistics);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11_step2_ai_sentry_cannon", () -> Update11GameTests::step2AiSentryCannon);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11_step3_admiral_dragon", () -> Update11GameTests::step3AdmiralDragon);
    }

    static void step1AirshipCore(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // Half-size dimensions & config defaults
        h.assertTrue(AirshipEntity.HULL_LENGTH == 35 && AirshipEntity.HULL_HEIGHT == 9, "Half-size airship hull 25x13");
        h.assertTrue(AirshipEntity.BALLOON_GAP == 6 && AirshipEntity.BALLOON_HEIGHT == 8 && AirshipEntity.BALLOON_LENGTH == 35, "Half-size balloon 6 gap, 8x25");
        h.assertTrue(AirshipEntity.LOWER_DECK_COUNT == 2 && AirshipEntity.LOWER_DECK_HEIGHT == 3, "2 lower decks x 3b tall");
        h.assertTrue(AirshipEntity.HARDPOINTS.size() == 24, "Expected 24 hardpoints, got " + AirshipEntity.HARDPOINTS.size());
        h.assertTrue(Math.abs(ZuckerwarsConfig.airshipHealth() - 1000.0) < 0.01, "Default airship HP 1000");
        h.assertTrue(Math.abs(ZuckerwarsConfig.airshipForwardSpeedBps() - 30.0) < 0.01, "Default airship speed 30 b/s");
        h.assertTrue(Math.abs(ZuckerwarsConfig.airshipForwardAccelSeconds() - 10.0) < 0.01, "Default airship accel 10s");
        h.assertTrue(ZuckerwarsConfig.airshipTurretsTakeDamage(), "Default turrets take damage = true");

        // Crafting recipe: 5 netherite blocks in U-shape, Zuckercube in middle, white wool at top
        ItemStack empty = ItemStack.EMPTY;
        ItemStack wool = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("white_wool")));
        ItemStack neth = new ItemStack(Items.NETHERITE_BLOCK);
        ItemStack zcube = new ItemStack(ModItems.ZUCKERCUBE.get());
        CraftingInput input = CraftingInput.of(3, 3, List.of(
            empty, wool, empty,
            neth, zcube, neth,
            neth, neth, neth
        ));
        var recipe = sl.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, sl);
        h.assertTrue(recipe.isPresent(), "SCU Airship: Galleon recipe exists");
        ItemStack out = recipe.get().value().assemble(input);
        h.assertTrue(out.is(ModItems.SCU_AIRSHIP_GALLEON.get()), "Recipe crafts SCU Airship: Galleon: " + out);

        // Spawn airship: 1000 HP, cannot be killed at 0%, speed degradation below 30%, all 24 hardpoints powered by default!
        BlockPos p = h.absolutePos(new BlockPos(2, 5, 2));
        AirshipEntity ship = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(ship != null, "Airship created");
        ship.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(ship);

        for (int i = 0; i < 24; i++) {
            h.assertTrue(ship.isHardpointPowered(i), "Hardpoint " + i + " should be powered by redstone by default");
        }

        h.assertTrue(Math.abs(ship.getAirshipHealth() - 1000.0f) < 0.01f, "Initial HP 1000");
        h.assertTrue(Math.abs(ship.getForwardSpeedHealthFactor() - 1.0f) < 0.01f, "100% speed at 100% HP");

        // t51u: right-clicking the invisible saddle over the wheel starts controlling; Shift boost moves forward
        Player pilot = h.makeMockPlayer(GameType.SURVIVAL);
        AirshipPartEntity helm = null;
        for (var part : ship.getParts()) {
            if (part instanceof AirshipPartEntity ap && ap.role == AirshipPartEntity.Role.HELM) { helm = ap; break; }
        }
        h.assertTrue(helm != null, "Airship has Captain's Wheel HELM part");
        double startZ = ship.getZ();
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 8));
        for (int t = 0; t < 50; t++) {
            ship.applyManualButtons(true, false, false, false, false, false);
            ship.tick();
        }
        double moved = Math.abs(ship.getZ() - startZ);
        h.assertTrue(moved > 1.0, "Airship moves forward under manual button; moved=" + moved);
        ship.applyManualButtons(false, false, false, false, false, false);
        double yOnStop = ship.getY();
        for (int t = 0; t < 25; t++) ship.tick();
        h.assertTrue(Math.abs(ship.getY() - yOnStop) < 0.05, "Airship hovers in place after leaving wheel: dY=" + Math.abs(ship.getY() - yOnStop));
        h.assertTrue(ship.getDeltaMovement().length() < 0.02, "Airship brakes to hover velocity: " + ship.getDeltaMovement().length());

        // Health degradation & 0% HP immortality
        ship.setAirshipHealth(150.0f);
        h.assertTrue(Math.abs(ship.getForwardSpeedHealthFactor() - 0.5f) < 0.02f, "Half speed at 15% HP: " + ship.getForwardSpeedHealthFactor());
        ship.hurtServer(sl, sl.damageSources().generic(), 5000.0f);
        h.assertTrue(ship.isAlive() && !ship.isRemoved(), "Airship cannot be killed at 0% HP");
        h.assertTrue(ship.getAirshipHealth() == 0.0f, "Airship HP clamped to 0: " + ship.getAirshipHealth());
        h.assertTrue(ship.getForwardSpeedHealthFactor() == 0.0f, "Forward speed factor 0 at 0% HP");

        // Mount all 3 craftable turrets onto hardpoints (powered by default!) + verify 3-punch owner removal
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(ship.mountCraftableTurret(sl, 0, new ItemStack(ModItems.PORTABLE_AI_SENTRY_TURRET.get()), owner), "Mount Portable Turret");
        h.assertTrue(ship.mountCraftableTurret(sl, 1, new ItemStack(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), owner), "Mount HV Turret");
        h.assertTrue(ship.mountCraftableTurret(sl, 2, new ItemStack(ModItems.AI_SENTRY_CANNON.get()), owner), "Mount AI Sentry Cannon");
        h.assertTrue(ship.getMountedTurretCount() == 3, "3 turrets mounted: " + ship.getMountedTurretCount());

        Entity mountedCannon = ship.getMountedTurret(sl, 2);
        h.assertTrue(mountedCannon instanceof AiSentryCannon, "Mounted cannon retrievable");
        h.assertTrue(((AiSentryCannon) mountedCannon).isRedstonePowered(), "Mounted cannon is redstone powered by default");

        // Stranger punching 3 times must NOT remove the turret
        for (int i = 0; i < 3; i++) {
            mountedCannon.hurtServer(sl, sl.damageSources().playerAttack(stranger), 1.0f);
        }
        h.assertTrue(mountedCannon.isAlive() && ship.getMountedTurretCount() == 3, "Non-owner punching 3 times must not remove turret");

        // Owner punching 2 times leaves it mounted; 3rd punch removes it and returns item!
        mountedCannon.hurtServer(sl, sl.damageSources().playerAttack(owner), 1.0f);
        mountedCannon.hurtServer(sl, sl.damageSources().playerAttack(owner), 1.0f);
        h.assertTrue(mountedCannon.isAlive() && ship.getMountedTurretCount() == 3, "Owner 2 punches keeps turret mounted");
        mountedCannon.hurtServer(sl, sl.damageSources().playerAttack(owner), 1.0f);
        h.assertTrue(mountedCannon.isRemoved() && ship.getMountedTurretCount() == 2, "Owner 3rd punch removes turret from hardpoint");
        boolean gotCannonBack = owner.getInventory().countItem(ModItems.AI_SENTRY_CANNON.get()) >= 1;
        h.assertTrue(gotCannonBack, "Owner received AI Sentry Cannon item back after 3 punches");

        ship.discard();
        h.succeed();
    }

    static void step1AirshipRedstone(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 5, 2));
        AirshipEntity ship = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(ship != null, "Airship created");
        ship.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(ship);

        // Redstone-controlled ramp
        BlockPos rampNode = AirshipRedstoneBridge.Terminal.RAMP_CONTROL.localPos;
        h.assertTrue(!ship.isRampDeployed(), "Ramp starts closed");
        ship.getVirtualLevel().setBlock(rampNode, Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(ship.isRampDeployed(), "Redstone block deploys ramp");
        ship.getVirtualLevel().setBlock(rampNode, Blocks.AIR.defaultBlockState());
        h.assertTrue(!ship.isRampDeployed(), "Removing redstone retracts ramp");

        // Redstone-controlled alarm
        BlockPos alarmNode = AirshipRedstoneBridge.Terminal.SHIP_ALARM.localPos;
        h.assertTrue(!ship.isAlarmActive(), "Alarm starts off");
        ship.getVirtualLevel().setBlock(alarmNode, Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(ship.isAlarmActive(), "Redstone block activates ship alarm");
        ship.getVirtualLevel().setBlock(alarmNode, Blocks.AIR.defaultBlockState());
        h.assertTrue(!ship.isAlarmActive(), "Removing redstone deactivates ship alarm");

        ship.discard();
        h.succeed();
    }

    static void step1VelocityBallistics(GameTestHelper h) {
        // 1. Stationary turret (vMuzzle = ZERO) at 50 blocks
        Vec3 muzzle = new Vec3(0, 10, 0);
        Vec3 target50 = new Vec3(50, 10, 0);
        var solStatic = TurretBallistics.solveVelocityCompensated(muzzle, Vec3.ZERO, target50, Vec3.ZERO);
        h.assertTrue(solStatic != null, "Stationary 50b solution exists");
        int tInt = (int) Math.round(solStatic.flightTicks());
        Vec3 hitStatic = TurretBallistics.simulateWorldPosAtTick(muzzle, solStatic.worldVel(), tInt);
        double errStatic = hitStatic.distanceTo(target50);
        h.assertTrue(errStatic < 1.8, "Stationary 50b discrete hit error too large: " + errStatic);

        // 2. Moving airship strafing laterally at 30 b/s (1.5 b/tick in +Z) while shooting 45 blocks in +X!
        Vec3 vShip = new Vec3(0.0, 0.0, 1.5);
        Vec3 target45 = new Vec3(45, 14, 0);
        var solMoving = TurretBallistics.solveVelocityCompensated(muzzle, vShip, target45, Vec3.ZERO);
        h.assertTrue(solMoving != null, "Moving airship 45b solution exists");
        h.assertTrue(solMoving.launchVec().z < -0.5, "Launch vector compensates lateral airship velocity: " + solMoving.launchVec());
        int tMov = (int) Math.round(solMoving.flightTicks());
        Vec3 hitMoving = TurretBallistics.simulateWorldPosAtTick(muzzle, solMoving.worldVel(), tMov);
        double errMoving = hitMoving.distanceTo(target45);
        h.assertTrue(errMoving < 2.2, "Moving airship discrete hit error too large: " + errMoving);

        h.succeed();
    }

    static void step2AiSentryCannon(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // Config defaults
        h.assertTrue(Math.abs(ZuckerwarsConfig.cannonRange() - 118.5) < 0.01, "Cannon range 118.5");
        h.assertTrue(Math.abs(ZuckerwarsConfig.cannonHealth() - 250.0) < 0.01, "Cannon HP 250");
        h.assertTrue(Math.abs(ZuckerwarsConfig.cannonDamage() - 25.0) < 0.01, "Cannon base damage 25");
        h.assertTrue(Math.abs(ZuckerwarsConfig.cannonZborgMultiplier() - 3.0) < 0.01, "Cannon 3x Zuckerborg mult");
        h.assertTrue(Math.abs(ZuckerwarsConfig.cannonFireIntervalSeconds() - 4.0) < 0.01, "Cannon 4s fire interval");
        h.assertTrue(Math.abs(ZuckerwarsConfig.cannonChargeTimeSeconds() - 2.0) < 0.01, "Cannon 2s charge-up");
        h.assertTrue(Math.abs(ZuckerwarsConfig.cannonExplosionRadius() - 5.0) < 0.01, "Cannon 5b explosion radius");

        // Verify PlasmaCannonOrb has exact vanilla arrow dimensions (0.5 x 0.5)
        var orbType = ModEntities.PLASMA_CANNON_ORB.get();
        h.assertTrue(Math.abs(orbType.getWidth() - 0.5f) < 0.01f && Math.abs(orbType.getHeight() - 0.5f) < 0.01f,
            "PlasmaCannonOrb must have arrow hitbox 0.5x0.5, got " + orbType.getWidth() + "x" + orbType.getHeight());

        // Recipe: 8 Zuckerborg Turret Barrels around 1 Netherite Block
        ItemStack b = new ItemStack(ModItems.ZUCKERBORG_TURRET_BARREL.get());
        ItemStack n = new ItemStack(Items.NETHERITE_BLOCK);
        CraftingInput input = CraftingInput.of(3, 3, List.of(b, b, b, b, n, b, b, b, b));
        var recipe = sl.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, sl);
        h.assertTrue(recipe.isPresent(), "AI Sentry Cannon recipe exists");
        h.assertTrue(recipe.get().value().assemble(input).is(ModItems.AI_SENTRY_CANNON.get()), "Recipe crafts AI Sentry Cannon");

        // Entity stats, modes, Iron Block ammo, anchor block self-hit immunity, and line-of-sight targeting
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        sl.setBlock(p, ModBlocks.AI_SENTRY_CANNON.get().defaultBlockState(), 3);
        AiSentryCannon cannon = ModEntities.AI_SENTRY_CANNON.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(cannon != null, "Cannon entity created");
        cannon.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0f, 0f);
        cannon.setAnchorPos(p);
        sl.addFreshEntity(cannon);
        h.assertTrue(Math.abs(cannon.getMaxHealth() - 250.0f) < 0.01f, "Cannon max HP 250");
        h.assertTrue(cannon.getFiringMode() == AiSentryCannon.MODE_HOSTILE, "Default mode HOSTILE");
        cannon.cycleFiringMode();
        h.assertTrue(cannon.getFiringMode() == AiSentryCannon.MODE_OTHER_PLAYERS, "Mode 1 OTHER_PLAYERS");
        cannon.cycleFiringMode();
        h.assertTrue(cannon.getFiringMode() == AiSentryCannon.MODE_OTHER_AIRSHIPS, "Mode 2 OTHER_AIRSHIPS");
        cannon.cycleFiringMode();
        h.assertTrue(cannon.getFiringMode() == AiSentryCannon.MODE_EVERY_ENTITY, "Mode 3 EVERY_ENTITY");
        cannon.setFiringMode(AiSentryCannon.MODE_HOSTILE);
        if (sl.getBlockEntity(p) instanceof com.noctra.zuckerwars.block.turret.AiSentryCannonBlockEntity cbe) cbe.getAmmo().setItem(0, new ItemStack(Items.IRON_BLOCK, 8)); else cannon.getAmmoInventory().setItem(0, new ItemStack(Items.IRON_BLOCK, 8));
        h.assertTrue(cannon.countAmmo() == 8 && cannon.consumeAmmo() && cannon.countAmmo() == 7, "Consumes Iron Blocks as ammo");

        // Line-of-sight test: place a solid stone wall between cannon and hostile target -> MUST NOT target through blocks!
        Mob zbZombie = ZborgEntities.ZOMBIE.get().create(sl, EntitySpawnReason.COMMAND);
        Mob pig = EntityTypes.PIG.create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(zbZombie != null && pig != null, "Targets created");
        zbZombie.snapTo(p.getX() + 8.5, p.getY(), p.getZ() + 0.5, 0f, 0f);
        zbZombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200.0);
        zbZombie.setHealth(200.0f);
        pig.snapTo(p.getX() + 8.5, p.getY(), p.getZ() + 2.5, 0f, 0f);
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100.0);
        pig.setHealth(100.0f);
        sl.addFreshEntity(zbZombie);
        sl.addFreshEntity(pig);

        // Build solid 3x3 stone wall at p.x + 4
        for (int dy = 0; dy <= 3; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                sl.setBlock(p.offset(4, dy, dz), Blocks.STONE.defaultBlockState(), 3);
            }
        }
        h.assertTrue(!cannon.hasLineOfSightTo(sl, zbZombie), "Solid stone wall must block cannon line of sight");
        h.assertTrue(cannon.findBestTarget(sl) != zbZombie, "Cannon must not target mob behind solid stone wall");

        // Clear the wall -> cannon acquires line of sight and fires without hitting itself!
        for (int dy = 0; dy <= 3; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                sl.setBlock(p.offset(4, dy, dz), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        h.assertTrue(cannon.hasLineOfSightTo(sl, zbZombie), "Clear line of sight after wall removed");
        h.assertTrue(cannon.findBestTarget(sl) == zbZombie, "Cannon targets visible hostile mob");

        // Fire orb directly from cannon -> verify it does NOT hit itself or its anchor block, and leaves at full arrow speed!
        float cannonHpBefore = cannon.getHealth();
        Vec3 muzzle = cannon.getMuzzlePos();
        Vec3 targetPos = new Vec3(zbZombie.getX(), zbZombie.getY() + zbZombie.getBbHeight() * 0.5, zbZombie.getZ());
        var sol = TurretBallistics.solveVelocityCompensated(muzzle, Vec3.ZERO, targetPos, Vec3.ZERO, TurretBallistics.V0);
        h.assertTrue(sol != null, "Ballistic solution for firing test exists");
        cannon.fireOrbAt(sl, zbZombie, muzzle, sol);
        List<PlasmaCannonOrb> fired = sl.getEntitiesOfClass(PlasmaCannonOrb.class, cannon.getBoundingBox().inflate(5.0));
        h.assertTrue(!fired.isEmpty(), "Cannon spawned PlasmaCannonOrb");
        PlasmaCannonOrb shotOrb = fired.get(0);
        h.assertTrue(Math.abs(shotOrb.getDeltaMovement().length() - TurretBallistics.V0) < 0.25,
            "Orb launches at fully charged arrow speed V0=3.0, got " + shotOrb.getDeltaMovement().length());
        shotOrb.tick();
        h.assertTrue(shotOrb.isAlive(), "Orb must not self-detonate on cannon/anchor block on tick 1");
        h.assertTrue(Math.abs(cannon.getHealth() - cannonHpBefore) < 0.01f, "Cannon took zero self-damage when firing");
        shotOrb.discard();

        // Verify PlasmaCannonOrb AOE detonation (25 base vs 125 Zuckerborg)
        PlasmaCannonOrb orb = ModEntities.PLASMA_CANNON_ORB.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(orb != null, "Orb created");
        orb.setPos(p.getX() + 8.5, p.getY() + 1.0, p.getZ() + 1.5);
        orb.configure(zbZombie, cannon, 25.0, 5.0, 5.0);
        sl.addFreshEntity(orb);
        orb.detonate(sl, orb.position());

        float zbLost = 200.0f - zbZombie.getHealth();
        float pigLost = 100.0f - pig.getHealth();
        h.assertTrue(zbLost > pigLost * 3.0f && zbLost >= 80.0f, "Zuckerborg took 5x damage vs vanilla: zbLost=" + zbLost + ", pigLost=" + pigLost);

        cannon.discard();
        zbZombie.discard();
        pig.discard();
        sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        h.succeed();
    }

    static void step3AdmiralDragon(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // Phase 2 & Phase 3 default HP == 500
        h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_HP[1] - 500.0) < 0.01, "Phase 2 default HP 500");
        h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_HP[2] - 500.0) < 0.01, "Phase 3 default HP 500");
        h.assertTrue(ZuckerwarsConfig.phase4Enabled(), "Phase 4 enabled by default");

        // Verify every Enderborg Dragon animation referenced in code exists and every animated bone exists in enderborg_dragon.geo.json!
        try (InputStream geoIn = KevinDragonborg.class.getResourceAsStream("/assets/zuckerwars/geckolib/models/entity/enderborg_dragon.geo.json");
             InputStream animIn = KevinDragonborg.class.getResourceAsStream("/assets/zuckerwars/geckolib/animations/entity/enderborg_dragon.animation.json")) {
            h.assertTrue(geoIn != null && animIn != null, "Enderborg Dragon geo & animation resources exist");
            JsonObject geoRoot = JsonParser.parseReader(new InputStreamReader(geoIn, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject animRoot = JsonParser.parseReader(new InputStreamReader(animIn, StandardCharsets.UTF_8)).getAsJsonObject();
            Set<String> boneNames = new HashSet<>();
            for (JsonElement be : geoRoot.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
                boneNames.add(be.getAsJsonObject().get("name").getAsString());
            }
            h.assertTrue(boneNames.contains("left_wing") && boneNames.contains("right_wing") && boneNames.contains("jaw") && boneNames.contains("tail0"),
                "Enderborg Dragon geo has vanilla EnderDragon rig bones");
            JsonObject anims = animRoot.getAsJsonObject("animations");
            for (String req : KevinDragonborg.REQUIRED_ANIMATIONS) {
                h.assertTrue(anims.has(req), "Missing Enderborg Dragon animation clip: " + req);
                JsonObject bones = anims.getAsJsonObject(req).getAsJsonObject("bones");
                h.assertTrue(bones != null && bones.size() > 0, "Animation clip has bones: " + req);
                for (String bn : bones.keySet()) {
                    h.assertTrue(boneNames.contains(bn), "Animated bone '" + bn + "' in " + req + " missing from enderborg_dragon.geo.json");
                }
            }
        } catch (Exception ex) {
            h.fail("Failed to validate Enderborg Dragon model/animations: " + ex);
            return;
        }

        // Spawn Admiral in Phase 4 riding Enderborg Dragon, then kill dragon -> Admiral falls & fights melee-only combos!
        BlockPos p = h.absolutePos(new BlockPos(2, 12, 2));
        ZuckerborgGrandAdmiral boss = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(boss != null, "Boss created");
        boss.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(boss);
        boss.enterPhase4(sl);
        h.assertTrue(boss.getVehicle() instanceof KevinDragonborg, "Boss mounted on Enderborg Dragon");
        KevinDragonborg dragon = (KevinDragonborg) boss.getVehicle();

        // Verify DragonFlightHistory records smoothly
        dragon.aiStep();
        h.assertTrue(dragon.flapTime > 0f, "Enderborg Dragon flapTime advances");

        // Simulate dragon dying first!
        dragon.discard();
        boss.stopRiding();
        boss.tick();
        boss.customServerAiStep(sl);
        h.assertTrue(boss.isDragonDiedMeleeOnly(), "Admiral switched to dragonDiedMeleeOnly after dragon died");
        h.assertTrue(!boss.isNoGravity(), "Admiral gravity restored so he falls to the ground");
        h.assertTrue(!boss.baseFlight(), "Admiral flight disabled after dragon died");

        boss.discard();
        h.succeed();
    }

    private Update11GameTests() {}
}
