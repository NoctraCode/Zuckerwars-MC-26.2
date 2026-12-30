package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.List;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;
import com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.SimulationDimension;
import com.noctra.zuckerwars.simulation.SimulationIslandSpawner;
import com.noctra.zuckerwars.simulation.SimulationTerrain;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.world.portal.BossPortalManager;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Update 15 GameTests:
 * - Phase 4 Enderborg Dragon attacker memory, < 80-block leash/pursuit, and sword vs. bow behavior switching.
 * - Zuckerborg Airship Galleon: 800 HP, Zuckerborg affiliation, fuel-free flight, 12 infinite-ammo 60b-range weapons,
 *   targeting rules, boarding & damage without inventory access, < 118-block pursuit & 17x26 large portal,
 *   low-health VFX/alarm + 0-HP crash/fall-apart dropping a Satellite Dish, and Simulation between-islands rare spawn rule.
 */
final class Update15GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u15_dragon_memory_and_leash", () -> Update15GameTests::dragonMemoryAndLeash);
        AdmiralGameTests.TEST_FUNCTIONS.register("u15_dragon_sword_vs_bow", () -> Update15GameTests::dragonSwordVsBow);
        AdmiralGameTests.TEST_FUNCTIONS.register("u15_zb_galleon_core_and_weapons", () -> Update15GameTests::zbGalleonCoreAndWeapons);
        AdmiralGameTests.TEST_FUNCTIONS.register("u15_zb_galleon_board_damage_no_inv", () -> Update15GameTests::zbGalleonBoardDamageNoInv);
        AdmiralGameTests.TEST_FUNCTIONS.register("u15_zb_galleon_follow_and_large_portal", () -> Update15GameTests::zbGalleonFollowAndLargePortal);
        AdmiralGameTests.TEST_FUNCTIONS.register("u15_zb_galleon_crash_and_dish_drop", () -> Update15GameTests::zbGalleonCrashAndDishDrop);
        AdmiralGameTests.TEST_FUNCTIONS.register("u15_zb_galleon_sim_spawn_rule", () -> Update15GameTests::zbGalleonSimSpawnRule);
    }

    private static ZuckerborgAirshipEntity spawnZbShip(GameTestHelper h, double dx, double dy, double dz) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        ZuckerborgAirshipEntity ship = ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(p.getX() + dx, p.getY() + dy, p.getZ() + dz, 0f, 0f);
        sl.addFreshEntity(ship);
        return ship;
    }

    static void dragonMemoryAndLeash(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos base = h.absolutePos(new BlockPos(4, 2, 4));
        Player p1 = h.makeMockPlayer(GameType.SURVIVAL);
        p1.setPos(base.getX() + 0.5, base.getY() + 10.0, base.getZ() + 0.5);
        Player p2 = h.makeMockPlayer(GameType.SURVIVAL);
        p2.setPos(base.getX() + 15.0, base.getY() + 10.0, base.getZ() + 0.5);

        KevinDragonborg dragon = ModEntities.KEVIN_DRAGONBORG.get().create(sl, EntitySpawnReason.COMMAND);
        dragon.snapTo(base.getX() + 5.0, base.getY() + 15.0, base.getZ() + 5.0, 0f, 0f);
        sl.addFreshEntity(dragon);

        // Attack by p1 then p2 -> last attacking player (p2) must become current target
        dragon.hurtServer(sl, sl.damageSources().playerAttack(p1), 5.0f);
        h.assertTrue(p1.getUUID().equals(dragon.getLastAttackingPlayerId()), "p1 remembered as last attacker");
        dragon.hurtServer(sl, sl.damageSources().playerAttack(p2), 5.0f);
        h.assertTrue(p2.getUUID().equals(dragon.getLastAttackingPlayerId()), "p2 overwrites as last attacker");
        h.assertTrue(dragon.getMemory().attackers.size() == 2, "both attackers recorded in AdmiralMemory");

        // Move p2 to 95 blocks away and verify dragon closes strictly below 80 blocks
        p2.setPos(base.getX() + 98.0, base.getY() + 15.0, base.getZ() + 5.0);
        double startDist = dragon.distanceTo(p2);
        h.assertTrue(startDist > 80.0, "starting distance > 80: " + startDist);
        for (int i = 0; i < 45; i++) {
            dragon.tick();
        }
        double endDist = dragon.distanceTo(p2);
        System.out.println("[u15_dragon_memory_and_leash] startDist=" + startDist + " endDist=" + endDist);
        h.assertTrue(endDist < 80.0, "dragon must close inside 80 blocks of last attacker, got " + endDist);
        dragon.discard();
        h.succeed();
    }

    static void dragonSwordVsBow(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos base = h.absolutePos(new BlockPos(4, 2, 4));
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(base.getX() + 0.5, base.getY() + 2.0, base.getZ() + 0.5);

        KevinDragonborg dragon = ModEntities.KEVIN_DRAGONBORG.get().create(sl, EntitySpawnReason.COMMAND);
        dragon.snapTo(base.getX() + 8.0, base.getY() + 4.0, base.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(dragon);
        dragon.recordPlayerAttack(p, 4.0f);

        // 1. Default (empty hand)
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(dragon.getWeaponFightStyle(p) == KevinDragonborg.WeaponFightStyle.DEFAULT, "empty hand -> DEFAULT");

        // 2. Holding Bow -> BOW style, immediately takes off from ground phase
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        h.assertTrue(dragon.getWeaponFightStyle(p) == KevinDragonborg.WeaponFightStyle.BOW, "bow -> BOW");
        dragon.forcePhase(false);
        dragon.tick();
        h.assertTrue(dragon.isAirbornePhase(), "dragon takes off against bow-wielding player");

        // 3. Holding Sword -> SWORD style, executes close-range air spark claw swipe within 11.5b
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        h.assertTrue(dragon.getWeaponFightStyle(p) == KevinDragonborg.WeaponFightStyle.SWORD, "sword -> SWORD");
        dragon.setPos(p.getX() + 7.0, p.getY() + 3.0, p.getZ());
        for (int i = 0; i < 60; i++) {
            dragon.tick();
            if ("air_spark_claw".equals(dragon.getLastExecutedAttack())) break;
        }
        h.assertTrue("air_spark_claw".equals(dragon.getLastExecutedAttack()),
            "against sword at close range, expected air_spark_claw, got: " + dragon.getLastExecutedAttack());

        // Switch back to Bow at 18b -> fires ranged lightning_storm_charge or electric_breath
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        dragon.setPos(p.getX() + 18.0, p.getY() + 10.0, p.getZ());
        boolean sawRanged = false;
        for (int i = 0; i < 80; i++) {
            dragon.tick();
            String atk = dragon.getLastExecutedAttack();
            if ("lightning_storm_charge".equals(atk) || "electric_breath".equals(atk)) { sawRanged = true; break; }
        }
        h.assertTrue(sawRanged, "against bow, expected ranged attack, got: " + dragon.getLastExecutedAttack());
        dragon.discard();
        h.succeed();
    }

    static void zbGalleonCoreAndWeapons(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 0.5, 110, 0.5);
        ship.tick(); // triggers ensureWeaponsMounted

        h.assertTrue(Math.abs(ship.getAirshipMaxHealth() - 800.0f) < 0.1f, "default max health 800, got " + ship.getAirshipMaxHealth());
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 800.0f) < 0.1f, "initial health 800");
        h.assertTrue(ZborgFaction.affiliated(ship), "Zuckerborg Airship Galleon must be Zuckerborg-affiliated");
        h.assertTrue(ship.countLiveMountedWeapons(sl) == 12, "expected 12 mounted weapons, got " + ship.countLiveMountedWeapons(sl));

        // Verify exact weapon breakdown & 60b range + infinite ammo + always powered + targeting
        int cannons = 0, topTurrets = 0, hvTurrets = 0;
        Zombie nonZb = new Zombie(sl);
        nonZb.setPos(ship.getX() + 20, ship.getY() + 6, ship.getZ());
        sl.addFreshEntity(nonZb);
        Entity zbMob = com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE.get().create(sl, EntitySpawnReason.COMMAND);
        zbMob.setPos(ship.getX() + 20, ship.getY() + 6, ship.getZ() + 4);
        sl.addFreshEntity(zbMob);

        for (int idx : ZuckerborgAirshipEntity.MIDDLE_CANNON_SLOTS) {
            Entity e = ship.getMountedTurretEntity(sl, idx);
            h.assertTrue(e instanceof AiSentryCannon c && c.isZuckerborgVariant(), "middle slot " + idx + " must be Zuckerborg cannon");
            AiSentryCannon c = (AiSentryCannon) e;
            h.assertTrue(c.countAmmo() > 0 && c.consumeAmmo(), "cannon has infinite ammo");
            h.assertTrue(c.isRedstonePowered(), "cannon is always powered");
            h.assertTrue(Math.abs(c.getEffectiveRange() - 118.0) < 0.1, "cannon range 118 (update16), got " + c.getEffectiveRange());
            h.assertTrue(c.isValidLivingTarget(nonZb, 0), "cannon targets non-Zuckerborg mob");
            h.assertFalse(c.isValidLivingTarget((net.minecraft.world.entity.LivingEntity) zbMob, 0), "cannon ignores Zuckerborg mob");
            cannons++;
        }
        for (int idx : ZuckerborgAirshipEntity.TOP_TURRET_SLOTS) {
            Entity e = ship.getMountedTurretEntity(sl, idx);
            h.assertTrue(e instanceof ZuckerborgTurret, "top slot " + idx + " must be ZuckerborgTurret");
            ZuckerborgTurret t = (ZuckerborgTurret) e;
            h.assertTrue(Math.abs(t.getEffectiveRange() - 118.0) < 0.1, "top turret range 118 (update16)");
            h.assertTrue(t.canTarget(nonZb), "top turret targets non-Zuckerborg mob");
            h.assertFalse(t.canTarget((net.minecraft.world.entity.LivingEntity) zbMob), "top turret ignores Zuckerborg mob");
            topTurrets++;
        }
        for (int idx : ZuckerborgAirshipEntity.HV_TURRET_SLOTS) {
            Entity e = ship.getMountedTurretEntity(sl, idx);
            h.assertTrue(e instanceof ZuckerborgHighVoltageTurret, "hv slot " + idx + " must be ZuckerborgHighVoltageTurret");
            ZuckerborgHighVoltageTurret t = (ZuckerborgHighVoltageTurret) e;
            h.assertTrue(Math.abs(t.getEffectiveRange() - 60.0) < 0.1, "hv turret range 60");
            h.assertTrue(t.canTarget(nonZb), "hv turret targets non-Zuckerborg mob");
            h.assertFalse(t.canTarget((net.minecraft.world.entity.LivingEntity) zbMob), "hv turret ignores Zuckerborg mob");
            hvTurrets++;
        }
        h.assertTrue(cannons == 4 && topTurrets == 4 && hvTurrets == 4, "4 cannons + 4 top turrets + 4 HV turrets");

        // Flies without fuel
        double startX = ship.getX(), startZ = ship.getZ();
        for (int i = 0; i < 20; i++) ship.tick();
        double moved = Math.hypot(ship.getX() - startX, ship.getZ() - startZ);
        h.assertTrue(moved > 0.5, "Zuckerborg Airship Galleon flies without fuel, moved=" + moved);

        nonZb.discard(); zbMob.discard(); ship.discard();
        h.succeed();
    }

    static void zbGalleonBoardDamageNoInv(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 0.5, 110, 0.5);
        ship.tick();

        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(ship.getX(), ship.getY() + 8.5, ship.getZ());
        h.assertTrue(ship.isPlayerOnBoard(p), "player can board the Zuckerborg Airship Galleon");
        h.assertFalse(ship.allowsPlayerInventoryAccess(), "inventory access disabled");
        h.assertTrue(ship.interactFromPart(null, p, InteractionHand.MAIN_HAND) == InteractionResult.PASS, "interact returns PASS (no menu)");

        // Cannon inventory also blocked
        Entity cannon = ship.getMountedTurretEntity(sl, ZuckerborgAirshipEntity.MIDDLE_CANNON_SLOTS[0]);
        h.assertTrue(cannon instanceof AiSentryCannon c && c.mobInteract(p, InteractionHand.MAIN_HAND) == InteractionResult.PASS,
            "mounted Zuckerborg cannon blocks player inventory");

        // Player can deal damage to ship and gets recorded in memory
        boolean hurt = ship.hurtServer(sl, sl.damageSources().playerAttack(p), 25.0f);
        h.assertTrue(hurt, "player damage accepted");
        h.assertTrue(Math.abs(ship.getAirshipHealth() - 775.0f) < 0.1f, "health reduced to 775, got " + ship.getAirshipHealth());
        h.assertTrue(p.getUUID().equals(ship.getLastAttackingPlayerId()), "attacking player recorded in AdmiralMemory");

        ship.discard();
        h.succeed();
    }

    static void zbGalleonFollowAndLargePortal(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 0.5, 110, 0.5);
        ship.tick();

        // Test large 17x26 Galleon portal geometry & build directly
        BossPortalManager mgr = BossPortalManager.get(sl.getServer());
        BlockPos base = h.absolutePos(new BlockPos(2, 95, 2));
        BossPortalManager.Side orig = new BossPortalManager.Side(sl.dimension(), base, net.minecraft.core.Direction.Axis.X, 1,
            BossPortalManager.GALLEON_WIDTH, BossPortalManager.GALLEON_HEIGHT);
        BossPortalManager.Side dest = new BossPortalManager.Side(sl.dimension(), base.offset(0, 0, 24), net.minecraft.core.Direction.Axis.X, -1,
            BossPortalManager.GALLEON_WIDTH, BossPortalManager.GALLEON_HEIGHT);
        h.assertTrue(orig.isLarge() && orig.width() == 17 && orig.height() == 26, "large portal is 17x26");

        BossPortalManager.Pair pair = mgr.create(sl.getServer(), ship.getUUID(), orig, dest);
        mgr.start(pair);
        for (int t = 0; t < 105; t++) mgr.tick(sl.getServer());
        h.assertTrue(pair.stage == BossPortalManager.Stage.READY, "large portal reaches READY after 100 ticks");
        h.assertTrue(sl.getBlockState(orig.at(0, 0)).is(Blocks.LAPIS_BLOCK), "large portal frame built with lapis");
        h.assertTrue(sl.getBlockState(orig.at(8, 12)).is(ModBlocks.BOSS_PORTAL.get()), "large portal interior built with boss_portal");
        mgr.remove(sl.getServer(), pair);

        // Verify config max follow distance default is 118
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonMaxFollowDist() - 118.0) < 0.1, "default max follow dist 118");

        ship.discard();
        h.succeed();
    }

    static void zbGalleonCrashAndDishDrop(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 0.5, 40, 0.5);
        ship.tick();

        // Low health -> damage tier >= 2 and alarm active
        ship.setAirshipHealth(160.0f);
        ship.tick();
        h.assertTrue(ship.getDamageTier() >= 2, "low health damage tier >= 2");
        h.assertTrue(ship.isAlarmActive(), "low health alarm active");

        // Deal lethal damage -> enters crash sequence
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        ship.hurtServer(sl, sl.damageSources().playerAttack(p), 500.0f);
        h.assertTrue(ship.isCrashing(), "enters crashing state at 0 HP");
        h.assertTrue(ship.isAlarmActive(), "alarms active during crash");

        double yBefore = ship.getY();
        for (int i = 0; i < 160 && !ship.isRemoved(); i++) {
            ship.tick();
        }
        h.assertTrue(ship.isRemoved(), "ship finishes crashing and dies");
        h.assertTrue(ship.getY() < yBefore, "ship descended during crash");

        List<ItemEntity> drops = sl.getEntitiesOfClass(ItemEntity.class, new AABB(ship.blockPosition()).inflate(24.0),
            it -> it.getItem().is(ModItems.SATELLITE_DISH.get()));
        h.assertFalse(drops.isEmpty(), "Zuckerborg Airship Galleon drops a Satellite Dish on death");
        for (ItemEntity d : drops) d.discard();
        h.succeed();
    }

    static void zbGalleonSimSpawnRule(GameTestHelper h) {
        ServerLevel overworld = h.getLevel();
        BlockPos anyPos = h.absolutePos(new BlockPos(4, 90, 4));
        h.assertFalse(SimulationIslandSpawner.isBetweenIslandsInSimulation(overworld, anyPos, 18),
            "must NOT spawn in Overworld (only in Simulation dimension)");

        // Find both an actual Simulation natural island column (must be rejected) and an open-air between-islands spot (must be accepted)
        BlockPos foundIsland = null;
        BlockPos foundBetween = null;
        for (int x = -500; x <= 500 && (foundIsland == null || foundBetween == null); x += 16) {
            for (int z = -500; z <= 500 && (foundIsland == null || foundBetween == null); z += 16) {
                if (foundIsland == null && SimulationTerrain.isIslandColumn(overworld, x, z)) {
                    foundIsland = new BlockPos(x, 92, z);
                } else if (foundBetween == null && SimulationIslandSpawner.isBetweenIslandsColumn(overworld, x, z, 18)) {
                    foundBetween = new BlockPos(x, 92, z);
                }
            }
        }
        h.assertTrue(foundIsland != null, "should locate a Simulation natural island column");
        h.assertFalse(SimulationIslandSpawner.isBetweenIslandsColumn(overworld, foundIsland.getX(), foundIsland.getZ(), 18),
            "must reject spawning directly on a Simulation island");
        h.assertTrue(foundBetween != null, "should find valid between-islands open-air spot");
        h.assertFalse(SimulationTerrain.isIslandColumn(overworld, foundBetween.getX(), foundBetween.getZ()),
            "accepted between-islands spot must not be an island column");
        ServerLevel sim = overworld.getServer().getLevel(SimulationDimension.LEVEL);
        if (sim != null) {
            h.assertFalse(SimulationIslandSpawner.isBetweenIslandsInSimulation(sim, foundIsland, 18),
                "Simulation dimension rejects island column");
            h.assertTrue(SimulationIslandSpawner.isBetweenIslandsInSimulation(sim, foundBetween, 18),
                "Simulation dimension accepts between-islands spot");
        }
        h.succeed();
    }
}
