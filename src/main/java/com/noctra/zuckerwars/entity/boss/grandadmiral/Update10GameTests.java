package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.List;

import com.noctra.zuckerwars.block.turret.HighVoltageSentryBlock;
import com.noctra.zuckerwars.block.turret.HighVoltageSentryBlockEntity;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.HighVoltageStreamLogic;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.entity.turret.TurretBallistics;
import com.noctra.zuckerwars.entity.turret.TurretLightningArrow;
import com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** update10 GameTests covering Steps 1, 2, and 3. */
final class Update10GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u10_step1_hv_zborg_turret", () -> Update10GameTests::step1HvZborgTurret);
        AdmiralGameTests.TEST_FUNCTIONS.register("u10_step2_hv_ai_sentry", () -> Update10GameTests::step2HvAiSentry);
        AdmiralGameTests.TEST_FUNCTIONS.register("u10_step3_ballistics", () -> Update10GameTests::step3Ballistics);
        AdmiralGameTests.TEST_FUNCTIONS.register("u10_step4_admiral_weapons", () -> Update10GameTests::step4AdmiralWeapons);
        AdmiralGameTests.TEST_FUNCTIONS.register("u10_step5_death_phase4_dragon_hp", () -> Update10GameTests::step5DeathPhase4DragonHp);
        AdmiralGameTests.TEST_FUNCTIONS.register("u10_step6_sim_portal_chunks", () -> Update10GameTests::step6SimPortalChunks);
    }

    /**
     * Step 1: Zuckerborg High Voltage Sentry Turret config, faction affiliation, targeting,
     * 20-block no-drop-off instant 4 DPS stream, and 3-block surface fan-out geometry.
     */
    static void step1HvZborgTurret(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ZuckerwarsConfig.hvTurretRange() == 20.0, "HV Turret default range 20: " + ZuckerwarsConfig.hvTurretRange());
        h.assertTrue(Math.abs(ZuckerwarsConfig.hvTurretDps() - 4.0) < 0.01, "HV Turret default DPS 4.0: " + ZuckerwarsConfig.hvTurretDps());
        h.assertTrue(ZuckerwarsConfig.hvTurretStreamTicks() == 40, "HV Turret default stream 2s (40t): " + ZuckerwarsConfig.hvTurretStreamTicks());

        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        ZuckerborgHighVoltageTurret hv = ModEntities.ZUCKERBORG_HIGH_VOLTAGE_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        Mob zbZombie = ZborgEntities.ZOMBIE.get().create(sl, EntitySpawnReason.COMMAND);
        Mob cowClose = EntityTypes.COW.create(sl, EntitySpawnReason.COMMAND);
        Mob cowFar = EntityTypes.COW.create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(hv != null && zbZombie != null && cowClose != null && cowFar != null, "Entities created");
        try {
            hv.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            zbZombie.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 4.5, 0, 0);
            cowClose.setNoAi(true);
            cowFar.setNoAi(true);
            cowClose.setNoGravity(true);
            cowFar.setNoGravity(true);
            cowClose.snapTo(p.getX() + 0.5, p.getY() + 0.9, p.getZ() + 5.5, 0, 0);
            cowFar.snapTo(p.getX() + 0.5, p.getY() + 0.9, p.getZ() + 18.5, 0, 0);
            sl.addFreshEntity(hv);
            sl.addFreshEntity(zbZombie);
            sl.addFreshEntity(cowClose);
            sl.addFreshEntity(cowFar);

            h.assertTrue(ZborgFaction.affiliated(hv), "Zuckerborg High Voltage Sentry Turret is Zuckerborg-affiliated");
            h.assertTrue(!hv.canTarget(zbZombie), "HV Turret does NOT target Zuckerborg-affiliated mobs");
            h.assertTrue(hv.canTarget(cowClose), "HV Turret targets non-Zuckerborg entities");

            // Fire stream straight along +Z (yaw = 0, pitch = 0) for 2 seconds (40 ticks)
            float closeBefore = cowClose.getHealth();
            float farBefore = cowFar.getHealth();
            float zbBefore = zbZombie.getHealth();
            hv.forceFireStream(0.0f, 0.0f, 40);
            hv.tick(); // immediate tick: instant damage!
            float closeDmg = closeBefore - cowClose.getHealth();
            float farDmg = farBefore - cowFar.getHealth();
            h.assertTrue(hv.isFiring(), "HV Turret is actively firing stream");
            h.assertTrue(closeDmg >= 1.9f && closeDmg <= 2.1f, "Instant damage on entry (2.0 per 0.5s = 4 DPS): " + closeDmg);
            h.assertTrue(Math.abs(closeDmg - farDmg) < 0.05f, "Zero damage drop-off across 18 blocks: close=" + closeDmg + " far=" + farDmg);
            h.assertTrue(zbZombie.getHealth() == zbBefore, "Zuckerborg mob inside stream takes 0 damage");

            // Verify 3-block surface fan-out detection when hitting a wall
            BlockPos wallPos = p.offset(0, 1, 8);
            sl.setBlockAndUpdate(wallPos, Blocks.STONE.defaultBlockState());
            sl.setBlockAndUpdate(wallPos.above(), Blocks.STONE.defaultBlockState());
            HighVoltageStreamLogic.StreamTrace trace = HighVoltageStreamLogic.trace(sl, hv, 0.0f, 0.0f, 20.0);
            h.assertTrue(trace.hitBlock() && trace.hitFace() != null, "Stream raycast detects block surface impact");
            // Cow placed 2.2 blocks laterally along the wall surface should be inside the 3-block fan-out radius
            cowFar.setPos(wallPos.getX() + 2.7, wallPos.getY(), wallPos.getZ() - 0.5);
            h.assertTrue(HighVoltageStreamLogic.isInsideStreamOrFan(cowFar, trace), "Entity within 3-block surface fan-out radius is hit");
            sl.setBlockAndUpdate(wallPos, Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(wallPos.above(), Blocks.AIR.defaultBlockState());
        } finally {
            hv.discard(); zbZombie.discard(); cowClose.discard(); cowFar.discard();
        }
        h.succeed();
    }

    /**
     * Step 2: High Voltage AI Sentry Turret recipe (5 barrels + 4 emerald corners), config section,
     * block placement, redstone power requirement, Blaze Powder ammo, 3 firing modes, and Zborg targeting.
     */
    static void step2HvAiSentry(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ZuckerwarsConfig.hvSentryRange() == 20.0, "HV Sentry default range 20: " + ZuckerwarsConfig.hvSentryRange());
        h.assertTrue(Math.abs(ZuckerwarsConfig.hvSentryDps() - 4.0) < 0.01, "HV Sentry default DPS 4.0: " + ZuckerwarsConfig.hvSentryDps());
        h.assertTrue(ZuckerwarsConfig.hvSentryAmmoPerBurst() == 1, "HV Sentry default ammo/burst 1");

        // Verify crafting recipe: 5 Zuckerborg Turret Barrels in plus + 4 Emeralds in corners
        ItemStack b = new ItemStack(ModItems.ZUCKERBORG_TURRET_BARREL.get());
        ItemStack e = new ItemStack(Items.EMERALD);
        CraftingInput in = CraftingInput.of(3, 3, List.of(
            e.copy(), b.copy(), e.copy(),
            b.copy(), b.copy(), b.copy(),
            e.copy(), b.copy(), e.copy()
        ));
        var match = sl.recipeAccess().getRecipeFor(RecipeType.CRAFTING, in, sl);
        h.assertTrue(match.isPresent(), "High Voltage AI Sentry Turret recipe exists");
        ItemStack out = match.get().value().assemble(in);
        h.assertTrue(out.is(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), "Recipe crafts High Voltage AI Sentry Turret: " + out);

        BlockPos bp = h.absolutePos(new BlockPos(3, 2, 3));
        sl.setBlockAndUpdate(bp, ModBlocks.HIGH_VOLTAGE_AI_SENTRY_TURRET.get().defaultBlockState());
        HighVoltageSentryBlockEntity be = (HighVoltageSentryBlockEntity) sl.getBlockEntity(bp);
        h.assertTrue(be != null, "HighVoltageSentryBlockEntity created");
        HighVoltageSentryTurret turret = be.ensureTurretSpawned();
        h.assertTrue(turret != null, "Linked HighVoltageSentryTurret spawned");

        Mob vanillaZombie = EntityTypes.ZOMBIE.create(sl, EntitySpawnReason.COMMAND);
        Mob vanillaPig = EntityTypes.PIG.create(sl, EntitySpawnReason.COMMAND);
        Mob zbPig = ZborgEntities.PIG.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(vanillaZombie != null && vanillaPig != null && zbPig != null, "Test mobs created");
        try {
            // Unpowered by default
            HighVoltageSentryBlockEntity.serverTick(sl, bp, sl.getBlockState(bp), be);
            h.assertTrue(!turret.isPowered(), "HV Sentry is unpowered without redstone");

            // Power with redstone block underneath
            sl.setBlockAndUpdate(bp.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            HighVoltageSentryBlockEntity.serverTick(sl, bp, sl.getBlockState(bp), be);
            h.assertTrue(turret.isPowered(), "HV Sentry powers on with redstone signal");

            // Dispenser inventory accepts Blaze Powder
            be.inventory().setItem(0, new ItemStack(Items.BLAZE_POWDER, 4));
            h.assertTrue(turret.countAmmo() == 4, "Blaze powder ammo counted: " + turret.countAmmo());
            h.assertTrue(turret.consumeAmmo(1) && turret.countAmmo() == 3, "Consumes blaze powder ammo");

            // Mode 0 (default): Hostile vanilla + hostile Zuckerborg-affiliated, NOT passive vanilla
            h.assertTrue(turret.firingMode() == HighVoltageSentryTurret.MODE_HOSTILE_MOBS, "Default mode is Hostile Mobs");
            h.assertTrue(turret.canTarget(vanillaZombie), "Mode 0 targets hostile vanilla zombie");
            h.assertTrue(turret.canTarget(zbPig), "Mode 0 targets Zuckerborg-affiliated mob");
            h.assertTrue(!turret.canTarget(vanillaPig), "Mode 0 ignores passive vanilla pig");

            // Mode 1: Other Players (does not target mobs)
            be.cycleFiringMode();
            h.assertTrue(turret.firingMode() == HighVoltageSentryTurret.MODE_OTHER_PLAYERS, "Cycled to Mode 1 (Other Players)");
            h.assertTrue(!turret.canTarget(vanillaZombie) && !turret.canTarget(zbPig), "Mode 1 ignores mobs");

            // Mode 2: Every Entity (targets passive vanilla pig too!)
            be.cycleFiringMode();
            h.assertTrue(turret.firingMode() == HighVoltageSentryTurret.MODE_EVERY_ENTITY, "Cycled to Mode 2 (Every Entity)");
            h.assertTrue(turret.canTarget(vanillaPig) && turret.canTarget(vanillaZombie) && turret.canTarget(zbPig), "Mode 2 targets every entity");

            // Still targeted by Zuckerborg mobs (not Zborg-affiliated)
            h.assertTrue(!ZborgFaction.affiliated(turret), "HV AI Sentry is NOT Zuckerborg-affiliated, so Zborg mobs target it");
        } finally {
            vanillaZombie.discard(); vanillaPig.discard(); zbPig.discard();
            sl.setBlockAndUpdate(bp, Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(bp.below(), Blocks.STONE.defaultBlockState());
        }
        h.succeed();
    }

    /**
     * Step 3: Exact discrete Minecraft arrow ballistic solver (Parts 1-4) across 1..118.5 blocks,
     * upward/downward elevations, config defaults (50b) and limits (1.0..118.5), and live turret firing.
     */
    static void step3Ballistics(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ZuckerwarsConfig.turretRange() == 50.0, "Zuckerborg Turret default range 50: " + ZuckerwarsConfig.turretRange());
        h.assertTrue(ZuckerwarsConfig.sentryRange() == 50.0, "Portable AI Sentry default range 50: " + ZuckerwarsConfig.sentryRange());

        // Verify discrete tick simulation matches closed-form bisection solver to < 0.05 blocks across ranges & heights
        double[][] cases = {
            { 1.0,   0.0 },
            { 10.0,  5.0 },
            { 25.0, -8.0 },
            { 50.0,  0.0 },
            { 50.0, 12.0 },
            { 50.0,-15.0 },
            { 80.0,  0.0 },
            { 100.0, 0.0 },
            { 116.0, 0.0 },
            { 118.5,-4.0 }
        };
        for (double[] c : cases) {
            double R = c[0], dy = c[1];
            double theta = TurretBallistics.solvePitch(R, dy);
            h.assertTrue(!Double.isNaN(theta), "Solver finds pitch for R=" + R + " dy=" + dy);
            double simY = TurretBallistics.simulateDiscreteYAtR(R, theta);
            double err = Math.abs(simY - dy);
            h.assertTrue(err < 0.05, "Discrete arrow sim lands within 0.05b at R=" + R + " dy=" + dy + " (err=" + err + ")");
        }

        // Verify live turret firing spawns arrows with exact speed 3.0 and solved velocity
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        ZuckerborgTurret zt = ModEntities.ZUCKERBORG_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        PortableSentryTurret ps = ModEntities.PORTABLE_SENTRY_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        Mob dummy = EntityTypes.ZOMBIE.create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(zt != null && ps != null && dummy != null, "Entities created");
        try {
            zt.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            ps.snapTo(p.getX() + 3.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(zt);
            sl.addFreshEntity(ps);

            Vec3 target50 = zt.getEyePosition().add(50.0, 8.0, 0.0);
            TurretLightningArrow a1 = zt.fireArrowAt(target50);
            TurretLightningArrow a2 = ps.fireArrowAt(dummy, ps.getEyePosition().add(0.0, -6.0, 50.0));
            h.assertTrue(a1 != null && a2 != null, "Both turrets fire solved long-range arrows");
            h.assertTrue(Math.abs(a1.getDeltaMovement().length() - 3.0) < 0.05, "Zuckerborg Turret arrow speed is 3.0 b/t: " + a1.getDeltaMovement().length());
            h.assertTrue(Math.abs(a2.getDeltaMovement().length() - 3.0) < 0.05, "Portable Sentry arrow speed is 3.0 b/t: " + a2.getDeltaMovement().length());
            h.assertTrue(a1.getDeltaMovement().y > 0.5, "Upward 50b +8y shot has positive vy: " + a1.getDeltaMovement().y);
            a1.discard();
            a2.discard();
        } finally {
            zt.discard(); ps.discard(); dummy.discard();
        }
        h.succeed();
    }

    /**
     * Step 4: Grand Admiral weapon-adaptive combat — grounded sword triggers aggressive ground melee
     * (shorter combo cooldown, grounded stance), airborne sword keeps default behavior, and bow
     * triggers mixed melee & flying combos.
     */
    static void step4AdmiralWeapons(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ZuckerwarsConfig.admiralWeaponAdaptiveAi(), "Weapon-adaptive AI enabled by default");
        h.assertTrue(Math.abs(ZuckerwarsConfig.admiralSwordAggressionMult() - 0.5) < 0.01, "Sword aggression mult default 0.5");

        BlockPos p = h.absolutePos(new BlockPos(3, 2, 3));
        ZuckerborgGrandAdmiral boss = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
        net.minecraft.world.entity.player.Player mockPlayer = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        h.assertTrue(boss != null && mockPlayer != null, "Boss and mock player created");
        try {
            boss.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            mockPlayer.snapTo(p.getX() + 4.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(boss);

            // Case A: Grounded player holding a sword -> GROUNDED_SWORD + shorter combo cooldown
            mockPlayer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            mockPlayer.setOnGround(true);
            h.assertTrue(boss.weaponFightStyle(mockPlayer) == ZuckerborgGrandAdmiral.WeaponFightStyle.GROUNDED_SWORD,
                "Grounded sword player detected as GROUNDED_SWORD");
            int swordCd = boss.effectiveComboCooldownTicks(mockPlayer);

            // Case B: Airborne player holding a sword -> DEFAULT (no sword bonus)
            mockPlayer.setOnGround(false);
            h.assertTrue(boss.weaponFightStyle(mockPlayer) == ZuckerborgGrandAdmiral.WeaponFightStyle.DEFAULT,
                "Airborne sword player keeps DEFAULT behavior");
            int defaultCd = boss.effectiveComboCooldownTicks(mockPlayer);
            h.assertTrue(swordCd < defaultCd, "Grounded sword combo cooldown (" + swordCd + ") is shorter than default (" + defaultCd + ")");

            // Case C: Player holding a bow -> BOW (mixed melee + flying combos)
            mockPlayer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
            mockPlayer.setOnGround(true);
            h.assertTrue(boss.weaponFightStyle(mockPlayer) == ZuckerborgGrandAdmiral.WeaponFightStyle.BOW,
                "Bow player detected as BOW");
            mockPlayer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.CROSSBOW));
            h.assertTrue(boss.weaponFightStyle(mockPlayer) == ZuckerborgGrandAdmiral.WeaponFightStyle.BOW,
                "Crossbow player detected as BOW");

            // Case D: Unrelated held item -> DEFAULT
            mockPlayer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            h.assertTrue(boss.weaponFightStyle(mockPlayer) == ZuckerborgGrandAdmiral.WeaponFightStyle.DEFAULT,
                "Other held item keeps DEFAULT behavior");
        } finally {
            boss.discard();
        }
        h.succeed();
    }

    /**
     * Step 5: Per-attack Grand Admiral custom death messages, Phase 4 enabled by default on all
     * difficulties, and Enderborg Dragon per-difficulty health (Easy 300, Normal 400, Hard 500, Extreme 600, Skyebrows 800).
     */
    static void step5DeathPhase4DragonHp(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // A. Phase 4 enabled by default on every difficulty preset
        h.assertTrue(ZuckerwarsConfig.phase4AllDifficulties(), "Phase 4 all-difficulties toggle defaults ON");
        ZuckerwarsConfig.Preset origPreset = ZuckerwarsConfig.preset();
        try {
            for (ZuckerwarsConfig.Preset pr : ZuckerwarsConfig.Preset.values()) {
                ZuckerwarsConfig.PRESET.set(pr);
                h.assertTrue(ZuckerwarsConfig.phase4Enabled(), "Phase 4 enabled by default on " + pr);
            }
            // B. Enderborg Dragon per-difficulty health
            h.assertTrue(ZuckerwarsConfig.kevinHealth(ZuckerwarsConfig.Preset.EASY) == 300.0, "Easy dragon HP 300");
            h.assertTrue(ZuckerwarsConfig.kevinHealth(ZuckerwarsConfig.Preset.NORMAL) == 400.0, "Normal dragon HP 400");
            h.assertTrue(ZuckerwarsConfig.kevinHealth(ZuckerwarsConfig.Preset.HARD) == 500.0, "Hard dragon HP 500");
            h.assertTrue(ZuckerwarsConfig.kevinHealth(ZuckerwarsConfig.Preset.EXTREME) == 600.0, "Extreme dragon HP 600");
            h.assertTrue(ZuckerwarsConfig.kevinHealth(ZuckerwarsConfig.Preset.SKYEBROWS) == 800.0, "Skyebrows dragon HP 800");

            // Verify live dragon syncs max health when preset changes
            var dragon = ModEntities.KEVIN_DRAGONBORG.get().create(sl, EntitySpawnReason.COMMAND);
            h.assertTrue(dragon != null, "Enderborg Dragon created");
            try {
                BlockPos dp = h.absolutePos(new BlockPos(3, 6, 3));
                dragon.snapTo(dp.getX() + 0.5, dp.getY(), dp.getZ() + 0.5, 0, 0);
                sl.addFreshEntity(dragon);
                ZuckerwarsConfig.PRESET.set(ZuckerwarsConfig.Preset.SKYEBROWS);
                dragon.tick();
                h.assertTrue(Math.abs(dragon.getMaxHealth() - 800.0f) < 0.01f, "Dragon synced to 800 HP on Skyebrows: " + dragon.getMaxHealth());
                ZuckerwarsConfig.PRESET.set(ZuckerwarsConfig.Preset.EASY);
                dragon.tick();
                h.assertTrue(Math.abs(dragon.getMaxHealth() - 300.0f) < 0.01f, "Dragon synced to 300 HP on Easy: " + dragon.getMaxHealth());
            } finally {
                dragon.discard();
            }

            // C. Per-attack custom death messages resolve cleanly with distinct message IDs & armor penetration preserved
            ZuckerborgGrandAdmiral boss = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
            net.minecraft.world.entity.player.Player mockP = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            h.assertTrue(boss != null && mockP != null, "Boss & mock player created");
            try {
                BlockPos bp = h.absolutePos(new BlockPos(2, 2, 2));
                boss.snapTo(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, 0, 0);
                sl.addFreshEntity(boss);
                var jabSrc = com.noctra.zuckerwars.registry.ModDamageTypes.source(boss, AttackDef.JAB_LEFT.damageType());
                var slamSrc = com.noctra.zuckerwars.registry.ModDamageTypes.source(boss, AttackDef.SLAM.damageType());
                var p4Src = com.noctra.zuckerwars.registry.ModDamageTypes.source(boss, com.noctra.zuckerwars.registry.ModDamageTypes.ADMIRAL_PHASE4_LASER);
                String jabMsg = jabSrc.getLocalizedDeathMessage(mockP).getString();
                String slamMsg = slamSrc.getLocalizedDeathMessage(mockP).getString();
                String p4Msg = p4Src.getLocalizedDeathMessage(mockP).getString();
                h.assertTrue(!jabMsg.equals(slamMsg) && !slamMsg.equals(p4Msg), "Distinct death messages: jab=" + jabMsg + " | slam=" + slamMsg + " | p4=" + p4Msg);
                h.assertTrue(AdmiralDamage.penetration(jabSrc) > 0.35, "Melee punch preserves 40% armor penetration");
                h.assertTrue(AdmiralDamage.penetration(p4Src) == 0.0, "Phase 4 laser has 0% armor penetration");
            } finally {
                boss.discard();
            }
        } finally {
            ZuckerwarsConfig.PRESET.set(origPreset);
        }
        h.succeed();
    }

    /**
     * Step 6: Keeps 9 chunks (3x3, radius 1) around the Simulation-side portal permanently force-loaded
     * after the first travel into the Simulation, controlled by config (default ON) and releasing when disabled.
     */
    static void step6SimPortalChunks(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var server = sl.getServer();
        h.assertTrue(ZuckerwarsConfig.simPortalChunkLoad(), "Simulation portal chunk loading defaults ON");
        ServerLevel sim = server.getLevel(com.noctra.zuckerwars.simulation.SimulationDimension.LEVEL);
        ServerLevel testLevel = sim != null ? sim : sl;
        var zcu = com.noctra.zuckerwars.world.zcu.ZcuPortals.get(server);
        BlockPos portalCenter = new BlockPos(32, 100, 32);
        boolean origCfg = ZuckerwarsConfig.SIM_PORTAL_CHUNK_LOAD.get();
        try {
            zcu.recordFirstSimulationTravel(testLevel, portalCenter);
            h.assertTrue(zcu.hasVisitedSimulation(), "First Simulation travel persisted");
            if (sim != null) {
                h.assertTrue(zcu.isSimPortalChunksForced(), "Simulation portal chunks marked forced");
                ZuckerwarsConfig.SIM_PORTAL_CHUNK_LOAD.set(false);
                zcu.syncPortalChunkLoading(server);
                h.assertTrue(!zcu.isSimPortalChunksForced(), "Chunks released when config disabled");
            } else {
                int added = com.noctra.zuckerwars.world.EntityChunkLoader.setSimPortalChunks(testLevel, portalCenter, com.noctra.zuckerwars.world.zcu.ZcuPortals.SIM_PORTAL_CHUNK_RADIUS, true);
                h.assertTrue(added == 9, "All 9 chunks (3x3 around portal) force-loaded via TicketController: " + added);
                int removed = com.noctra.zuckerwars.world.EntityChunkLoader.setSimPortalChunks(testLevel, portalCenter, com.noctra.zuckerwars.world.zcu.ZcuPortals.SIM_PORTAL_CHUNK_RADIUS, false);
                h.assertTrue(removed == 9, "All 9 chunks released cleanly when disabled: " + removed);
            }
        } finally {
            ZuckerwarsConfig.SIM_PORTAL_CHUNK_LOAD.set(origCfg);
            zcu.syncPortalChunkLoading(server);
        }
        h.succeed();
    }

    private Update10GameTests() {}
}
