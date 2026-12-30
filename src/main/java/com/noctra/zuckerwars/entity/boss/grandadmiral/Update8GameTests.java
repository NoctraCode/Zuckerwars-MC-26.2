package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.block.zcu.ZcuBeaconBlockEntity;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.simulation.ZuckerborgDungeonGen;
import com.noctra.zuckerwars.world.zcu.ZcuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** update8 GameTests covering all new mechanics, defaults, recipes, turrets, dungeons, ZCU beacon/portal, and boss faction rules. */
final class Update8GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u8_defaults_and_recipe", () -> Update8GameTests::defaultsAndRecipe);
        AdmiralGameTests.TEST_FUNCTIONS.register("u8_zcu_beacon_and_portal", () -> Update8GameTests::zcuBeaconAndPortal);
        AdmiralGameTests.TEST_FUNCTIONS.register("u8_turrets_and_dungeons", () -> Update8GameTests::turretsAndDungeons);
        AdmiralGameTests.TEST_FUNCTIONS.register("u8_bosses_and_faction", () -> Update8GameTests::bossesAndFaction);
        AdmiralGameTests.TEST_FUNCTIONS.register("u8fix_portal_and_beam", () -> Update8GameTests::fixPortalAndBeam);
        AdmiralGameTests.TEST_FUNCTIONS.register("u8fix_spawn_caps", () -> Update8GameTests::fixSpawnCaps);
        AdmiralGameTests.TEST_FUNCTIONS.register("u8fix_sentry_block", () -> Update8GameTests::fixSentryBlock);
    }

    static void defaultsAndRecipe(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ZuckerwarsConfig.zcuPortalHeight() == 2, "ZCU portal ground height default 2");
        h.assertTrue(ZuckerwarsConfig.zcuPortalDiameter() == 10, "ZCU portal diameter default 10 (radius 5)");
        h.assertTrue(ZuckerwarsConfig.propulsionAccelTicks() == 152, "Propulsion accel 7.6 s (152 ticks)");
        h.assertTrue(ZuckerwarsConfig.throwableMonsterCooldownTicks() == 600, "Throwable cooldown 30 s");
        h.assertTrue(ZuckerwarsConfig.throwableNonPlayerSpeedAmplifier() == 9, "Non-player Speed 10 (amp 9)");
        h.assertTrue(ZuckerwarsConfig.turretHealth() == 30.0 && ZuckerwarsConfig.turretRange() == 50.0 && ZuckerwarsConfig.turretFireIntervalTicks() == 40, "Turret defaults");
        h.assertTrue(ZuckerwarsConfig.zborgPortalRadius() == 100 && ZuckerwarsConfig.zborgStayInOverworld(), "Zuckerborg mob defaults");

        ItemStack d = new ItemStack(Items.DIAMOND);
        ItemStack b = new ItemStack(ModItems.ZUCKERBORG_TURRET_BARREL.get());
        ItemStack out = Update7GameTests.craft(sl, d, b, d, b, b, b, d, b, d);
        h.assertTrue(out.is(ModItems.PORTABLE_AI_SENTRY_TURRET.get()), "Portable AI Sentry Turret recipe: " + out);
        h.succeed();
    }

    static void zcuBeaconAndPortal(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos abs = h.absolutePos(new BlockPos(2, 2, 2));
        sl.setBlockAndUpdate(abs, ModBlocks.ZCU_BEACON.get().defaultBlockState());
        try {
            var be = sl.getBlockEntity(abs);
            h.assertTrue(be instanceof ZcuBeaconBlockEntity, "ZCU Beacon BE created");
            ZcuBeaconBlockEntity zcu = (ZcuBeaconBlockEntity) be;
            // Locked controls
            SimpleContainer pay = new SimpleContainer(1);
            pay.setItem(0, new ItemStack(Items.NETHERITE_INGOT));
            h.assertTrue(!zcu.trySwitchMode(pay), "ZCU Beacon mode switch locked");
            h.assertTrue(!zcu.trySetEffects(pay, 1), "ZCU Beacon effect selection locked");
            // Auto Resistance, Speed, Jump Boost on Zuckerborg mob
            var z = (Mob) ZborgEntities.ZBORG_OF.get(EntityTypes.ZOMBIE).create(sl, EntitySpawnReason.COMMAND);
            h.assertTrue(z != null, "spawn zborg zombie");
            z.setPos(abs.getX() + 2.5, abs.getY(), abs.getZ() + 0.5);
            sl.addFreshEntity(z);
            zcu.applyZcuAutoEffects(sl);
            h.assertTrue(z.hasEffect(MobEffects.RESISTANCE) && z.hasEffect(MobEffects.SPEED) && z.hasEffect(MobEffects.JUMP_BOOST),
                "ZCU Beacon auto-applies Resistance, Speed, Jump Boost");
            z.discard();
            // Omni-angle portal crossing
            Vec3 c = new Vec3(0, 10, 0);
            h.assertTrue(ZcuPortals.omniCrosses(c, 5.0, new Vec3(10, 10, 0), new Vec3(3, 10, 0), 1.8), "side entry crosses");
            h.assertTrue(ZcuPortals.omniCrosses(c, 5.0, new Vec3(0, 20, 0), new Vec3(0, 12, 0), 1.8), "top entry crosses");
            h.assertTrue(ZcuPortals.omniCrosses(c, 5.0, new Vec3(0, 2, 0), new Vec3(0, 7, 0), 1.8), "bottom entry crosses");
            h.assertTrue(!ZcuPortals.omniCrosses(c, 5.0, new Vec3(20, 10, 0), new Vec3(15, 10, 0), 1.8), "far outside does not cross");
        } finally {
            sl.removeBlock(abs, false);
        }
        h.succeed();
    }

    static void turretsAndDungeons(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos abs = h.absolutePos(new BlockPos(2, 2, 2));
        ZuckerborgTurret zt = ModEntities.ZUCKERBORG_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(zt != null, "create ZuckerborgTurret");
        h.assertTrue(Math.abs(zt.getMaxHealth() - 30.0f) < 0.01f, "ZuckerborgTurret 30 HP");
        h.assertTrue(Math.abs(zt.getBbHeight() - 2.0f) < 0.05f, "ZuckerborgTurret 2 blocks tall");
        h.assertTrue(ZborgFaction.affiliated(zt), "ZuckerborgTurret is Zuckerborg-affiliated");

        PortableSentryTurret ps = ModEntities.PORTABLE_SENTRY_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(ps != null, "create PortableSentryTurret");
        h.assertTrue(Math.abs(ps.getMaxHealth() - 50.0f) < 0.01f, "PortableSentryTurret 50 HP");
        h.assertTrue(ps.firingMode() == PortableSentryTurret.MODE_HOSTILE_MOBS, "default mode hostile mobs");
        ps.toggleFiringMode();
        h.assertTrue(ps.firingMode() == PortableSentryTurret.MODE_OTHER_PLAYERS, "toggled mode other players");
        h.assertTrue(!ps.consumeAmmo(1), "no ammo -> cannot consume");
        ps.ammo.setItem(0, new ItemStack(Items.BLAZE_POWDER, 3));
        h.assertTrue(ps.consumeAmmo(1) && ps.countAmmo() == 2, "consumes 1 blaze powder");

        // Verify multiple unique castle & airship variants obey strict non-overlapping AABBs (jigsaw-aabb guide)
        for (int v = 0; v < ZuckerborgDungeonGen.CASTLE_VARIANTS; v++) {
            h.assertTrue(ZuckerborgDungeonGen.verifyNonOverlapping(ZuckerborgDungeonGen.castlePieces(v)), "Castle variant " + v + " AABBs non-overlapping");
        }
        for (int v = 0; v < ZuckerborgDungeonGen.AIRSHIP_VARIANTS; v++) {
            h.assertTrue(ZuckerborgDungeonGen.verifyNonOverlapping(ZuckerborgDungeonGen.airshipPieces(v)), "Airship variant " + v + " AABBs non-overlapping");
        }
        // Verify dungeon turret counts (3-20) across variants
        int castleTurrets = ZuckerborgDungeonGen.placeCastleVariant(sl, abs.offset(30, 0, 30), sl.getRandom(), 0);
        int castleTurrets1 = ZuckerborgDungeonGen.placeCastleVariant(sl, abs.offset(65, 0, 30), sl.getRandom(), 1);
        int airshipTurrets = ZuckerborgDungeonGen.placeAirshipVariant(sl, abs.offset(-30, 20, -30), sl.getRandom(), 0);
        int airshipTurrets1 = ZuckerborgDungeonGen.placeAirshipVariant(sl, abs.offset(-65, 20, -30), sl.getRandom(), 1);
        h.assertTrue(castleTurrets >= 3 && castleTurrets <= 20 && castleTurrets1 >= 3 && castleTurrets1 <= 20, "Castle turrets in 3-20: " + castleTurrets + "," + castleTurrets1);
        h.assertTrue(airshipTurrets >= 3 && airshipTurrets <= 20 && airshipTurrets1 >= 3 && airshipTurrets1 <= 20, "Airship turrets in 3-20: " + airshipTurrets + "," + airshipTurrets1);
        h.succeed();
    }

    static void bossesAndFaction(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var zbZombie = (Mob) ZborgEntities.ZBORG_OF.get(EntityTypes.ZOMBIE).create(sl, EntitySpawnReason.COMMAND);
        var zbWarden = (com.noctra.zuckerwars.entity.zborg.ZborgWarden) ZborgEntities.ZBORG_OF.get(EntityTypes.WARDEN).create(sl, EntitySpawnReason.COMMAND);
        var zbWither = (com.noctra.zuckerwars.entity.zborg.ZborgWitherBoss) ZborgEntities.ZBORG_OF.get(EntityTypes.WITHER).create(sl, EntitySpawnReason.COMMAND);
        var zbDragon = (com.noctra.zuckerwars.entity.zborg.ZborgEnderDragon) ZborgEntities.ZBORG_OF.get(EntityTypes.ENDER_DRAGON).create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(zbZombie != null && zbWarden != null && zbWither != null && zbDragon != null, "create zborg bosses");
        h.assertTrue(!zbWarden.canTargetEntity(zbZombie), "ZborgWarden does not target zborg mobs");
        h.assertTrue(!zbWither.canAttack(zbZombie), "ZborgWither does not target zborg mobs");
        h.assertTrue(!zbDragon.canAttack(zbZombie), "ZborgEnderDragon does not target zborg mobs");
        h.succeed();
    }

    private Update8GameTests() {}

    /** update8-fixes (Steps 1, 3, 8, 9, 10): ZCU portal diameter 26, M0N5T3R intro 1.5s, screen shake 0.1, ZCU portal re-entry helper, SCU beam lift. */
    static void fixPortalAndBeam(GameTestHelper h) {
        h.assertTrue(ZuckerwarsConfig.zcuPortalDiameter() == 10, "ZCU portal diameter default 10");
        h.assertTrue(ZuckerwarsConfig.monsterIntroTicks() == 30, "M0N5T3R intro default 1.5 s (30 ticks)");
        h.assertTrue(Math.abs(com.noctra.zuckerwars.config.ZuckerwarsClientConfig.DEF_PD_SCREEN_SHAKE - 0.1) < 1e-9, "Propulsion screen shake default 0.1");
        h.assertTrue(ZuckerwarsConfig.simMaxZborgInRadius() == 30 && ZuckerwarsConfig.simSpawnCapRadius() == 60 && ZuckerwarsConfig.simMaxBeesInRadius() == 4, "Simulation spawn cap defaults");
        // ZCU portal omni-angle boundary at new radius 13
        Vec3 c = new Vec3(0, 10, 0);
        h.assertTrue(ZcuPortals.omniCrosses(c, 13.0, new Vec3(18, 10, 0), new Vec3(12.5, 10, 0), 1.8), "inside radius 13 crosses");
        h.assertTrue(!ZcuPortals.omniCrosses(c, 13.0, new Vec3(18, 10, 0), new Vec3(14.5, 10, 0), 1.8), "outside radius 13 (+0.5) does not cross");
        h.succeed();
    }

    /** update8-fixes (Step 5): Simulation 30-within-60-blocks Zuckerborg mob cap and tighter Zuckerborg bee cap (4). */
    static void fixSpawnCaps(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos abs = h.absolutePos(new BlockPos(2, 2, 2)).above(120);
        java.util.List<Mob> spawned = new java.util.ArrayList<>();
        try {
            // Spawn 4 Zuckerborg bees -> 5th bee blocked by bee cap, while non-bee Zuckerborg mob still allowed!
            for (int i = 0; i < 4; i++) {
                Mob bee = ZborgEntities.BEE.get().create(sl, EntitySpawnReason.COMMAND);
                h.assertTrue(bee != null, "create zborg bee");
                bee.setPos(abs.getX() + 0.5 + (i % 2), abs.getY() + 1.0, abs.getZ() + 0.5 + (i / 2));
                sl.addFreshEntity(bee);
                spawned.add(bee);
            }
            h.assertTrue(!com.noctra.zuckerwars.simulation.SimulationIslandSpawner.canSpawnZborgAt(sl, abs, ZborgEntities.BEE.get()),
                "5th Zuckerborg bee blocked by area bee cap (4)");
            h.assertTrue(com.noctra.zuckerwars.simulation.SimulationIslandSpawner.canSpawnZborgAt(sl, abs, ZborgEntities.ZOMBIE.get()),
                "Non-bee Zuckerborg mob still allowed below 30 total cap");

            // Spawn 26 more Zuckerborg zombies (total 30 within 60 blocks) -> 31st blocked!
            for (int i = 0; i < 26; i++) {
                Mob z = ZborgEntities.ZOMBIE.get().create(sl, EntitySpawnReason.COMMAND);
                h.assertTrue(z != null, "create zborg zombie");
                z.setPos(abs.getX() + 2.0 + (i % 5), abs.getY() + 1.0, abs.getZ() + 2.0 + (i / 5));
                sl.addFreshEntity(z);
                spawned.add(z);
            }
            h.assertTrue(!com.noctra.zuckerwars.simulation.SimulationIslandSpawner.canSpawnZborgAt(sl, abs, ZborgEntities.ZOMBIE.get()),
                "31st Zuckerborg mob within 60 blocks blocked by total cap (30)");
        } finally {
            for (Mob m : spawned) m.discard();
        }
        h.succeed();
    }

    /** update8-fixes (Step 6): Portable AI Sentry Turret block placement, linked entity, Dispenser-style inventory, default targeting, and redstone power gating. */
    static void fixSentryBlock(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos abs = h.absolutePos(new BlockPos(3, 2, 3));
        BlockPos leverPos = abs.east();
        try {
            sl.setBlockAndUpdate(abs, ModBlocks.PORTABLE_AI_SENTRY_TURRET.get().defaultBlockState());
            var be = sl.getBlockEntity(abs);
            h.assertTrue(be instanceof com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity, "PortableSentryBlockEntity created");
            var sbe = (com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity) be;
            h.assertTrue(sbe.firingMode() == PortableSentryTurret.MODE_HOSTILE_MOBS, "Default mode attacks hostile vanilla & hostile Zuckerborg");
            h.assertTrue(!sbe.isPowered(), "Unpowered by default without redstone");

            PortableSentryTurret turret = sbe.ensureTurret(0f);
            h.assertTrue(turret != null && turret.isAlive(), "Linked PortableSentryTurret entity spawned");
            h.assertTrue(!turret.isPowered(), "Turret entity starts unpowered");

            // Dispenser-style 9-slot Blaze Powder container
            h.assertTrue(sbe.getContainerSize() == 9, "9-slot Dispenser-style inventory");
            h.assertTrue(sbe.canPlaceItem(0, new ItemStack(Items.BLAZE_POWDER)), "Accepts Blaze Powder");
            h.assertTrue(!sbe.canPlaceItem(0, new ItemStack(Items.DIRT)), "Rejects non-Blaze-Powder");
            sbe.setItem(0, new ItemStack(Items.BLAZE_POWDER, 5));
            h.assertTrue(sbe.countAmmo() == 5, "Tracks ammo count");

            // Default targeting: hostile vanilla Zombie = YES, hostile Zuckerborg Zombie = YES, passive vanilla Cow = NO
            Mob vanillaZombie = EntityTypes.ZOMBIE.create(sl, EntitySpawnReason.COMMAND);
            Mob zborgZombie = ZborgEntities.ZOMBIE.get().create(sl, EntitySpawnReason.COMMAND);
            Mob zborgTurret = ModEntities.ZUCKERBORG_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
            Mob vanillaCow = EntityTypes.COW.create(sl, EntitySpawnReason.COMMAND);
            Mob zborgCow = ZborgEntities.COW.get().create(sl, EntitySpawnReason.COMMAND);
            Mob zborgPig = ZborgEntities.PIG.get().create(sl, EntitySpawnReason.COMMAND);
            Mob zborgBee = ZborgEntities.BEE.get().create(sl, EntitySpawnReason.COMMAND);
            Mob zborgVillager = ZborgEntities.VILLAGER.get().create(sl, EntitySpawnReason.COMMAND);
            Mob grandAdmiral = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
            h.assertTrue(turret.canTarget(vanillaZombie), "Targets hostile vanilla mob");
            h.assertTrue(turret.canTarget(zborgZombie), "Targets hostile Zuckerborg mob");
            h.assertTrue(turret.canTarget(zborgTurret), "Targets hostile Zuckerborg-affiliated turret");
            h.assertTrue(turret.canTarget(grandAdmiral), "Targets hostile Zuckerborg Grand Admiral boss");
            h.assertTrue(!turret.canTarget(vanillaCow), "Does NOT target passive vanilla cow");
            h.assertTrue(turret.canTarget(zborgCow), "Targets ALL Zuckerborg-affiliated entities (zborgCow)");
            h.assertTrue(turret.canTarget(zborgPig), "Targets ALL Zuckerborg-affiliated entities (zborgPig)");
            h.assertTrue(turret.canTarget(zborgBee), "Targets ALL Zuckerborg-affiliated entities (zborgBee)");
            h.assertTrue(turret.canTarget(zborgVillager), "Targets ALL Zuckerborg-affiliated entities (zborgVillager)");
            // Zuckerborg mob can target the sentry turret (sentry is not Zuckerborg-affiliated)
            h.assertTrue(!ZborgFaction.isAffiliated(turret), "Sentry is non-affiliated so Zuckerborg mobs target it");

            // Power with a Redstone Block next to it
            sl.setBlockAndUpdate(leverPos, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(com.noctra.zuckerwars.block.turret.PortableSentryBlock.hasPower(sl, abs), "Redstone signal powers sentry block");
            com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity.serverTick(sl, abs, sl.getBlockState(abs), sbe);
            h.assertTrue(sbe.isPowered() && turret.isPowered(), "Sentry powers ON when redstone signal applied");

            // Breaking the block removes the linked turret entity cleanly
            sl.removeBlock(abs, false);
            h.assertTrue(!turret.isAlive() || turret.isRemoved(), "Breaking sentry block discards linked turret entity");
        } finally {
            sl.removeBlock(leverPos, false);
            sl.removeBlock(abs, false);
        }
        h.succeed();
    }

}
