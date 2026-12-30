package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlock;
import com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlockEntity;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.SimulationZCube;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.world.zcu.ZcuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** update9 GameTests covering all 7 steps. */
final class Update9GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u9_step1_sentry", () -> Update9GameTests::step1Sentry);
        AdmiralGameTests.TEST_FUNCTIONS.register("u9_step2_zborg_turret", () -> Update9GameTests::step2ZborgTurret);
        AdmiralGameTests.TEST_FUNCTIONS.register("u9_step3_admiral_idle_and_turret", () -> Update9GameTests::step3AdmiralIdleAndTurret);
        AdmiralGameTests.TEST_FUNCTIONS.register("u9_step4_enderborg_dragon", () -> Update9GameTests::step4KevinDragonborg);
        AdmiralGameTests.TEST_FUNCTIONS.register("u9_step5_phase4", () -> Update9GameTests::step5Phase4);
        AdmiralGameTests.TEST_FUNCTIONS.register("u9_step6_zcu_radius", () -> Update9GameTests::step6ZcuRadius);
        AdmiralGameTests.TEST_FUNCTIONS.register("u9_step7_zcube", () -> Update9GameTests::step7ZCube);
    }

    static void step1Sentry(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ZuckerwarsConfig.sentryHealth() == 50.0, "Sentry default health 50: " + ZuckerwarsConfig.sentryHealth());
        h.assertTrue(ZuckerwarsConfig.sentryRange() == 50.0, "Sentry default range 50 (u10): " + ZuckerwarsConfig.sentryRange());
        h.assertTrue(Math.abs(ZuckerwarsConfig.sentryDamageMultiplier() - 1.0) < 0.01, "Sentry damage mult default 1.0");

        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        PortableSentryTurret s1 = ModEntities.PORTABLE_SENTRY_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        PortableSentryTurret s2 = ModEntities.PORTABLE_SENTRY_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        Mob zbPig = ZborgEntities.PIG.get().create(sl, EntitySpawnReason.COMMAND);
        Mob vanillaPig = EntityTypes.PIG.create(sl, EntitySpawnReason.COMMAND);
        Mob vanillaZombie = EntityTypes.ZOMBIE.create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(s1 != null && s2 != null && zbPig != null && vanillaPig != null && vanillaZombie != null, "Entities created");
        try {
            s1.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            s2.snapTo(p.getX() + 3.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(s1);
            sl.addFreshEntity(s2);
            h.assertTrue(Math.abs(s1.getMaxHealth() - 50.0f) < 0.01f, "Sentry spawned with 50 HP");
            h.assertTrue(s1.canTarget(zbPig), "Sentry targets ALL Zuckerborg-affiliated entities (including Zuckerborg Pig)");
            h.assertTrue(s1.canTarget(vanillaZombie), "Sentry targets hostile vanilla mob");
            h.assertTrue(!s1.canTarget(vanillaPig), "Sentry does NOT target passive vanilla pig");
            h.assertTrue(!s1.canTarget(s2), "Sentry does NOT target another Portable AI Sentry Turret");
            // Friendly fire check between Portable AI Sentry Turrets
            boolean hurt = s2.hurtServer(sl, sl.damageSources().mobAttack(s1), 10.0f);
            h.assertTrue(!hurt && s2.getHealth() == s2.getMaxHealth(), "Portable Sentry cannot damage another Portable Sentry");
            // Exact discrete ballistic aiming past 25 blocks (update10 Step 3)
            var arrow = s1.fireArrowAt(zbPig, s1.getEyePosition().add(32, 0, 0));
            h.assertTrue(arrow != null && arrow.getDeltaMovement().y > 0.1, "Long-range shot (>25b) aims upward via exact ballistics");
            if (arrow != null) arrow.discard();
        } finally {
            s1.discard(); s2.discard(); zbPig.discard(); vanillaPig.discard(); vanillaZombie.discard();
        }
        h.succeed();
    }

    static void step2ZborgTurret(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        ZuckerborgTurret z1 = ModEntities.ZUCKERBORG_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        ZuckerborgTurret z2 = ModEntities.ZUCKERBORG_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        Mob vanillaCow = EntityTypes.COW.create(sl, EntitySpawnReason.COMMAND);
        Mob zbZombie = ZborgEntities.ZOMBIE.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(z1 != null && z2 != null && vanillaCow != null && zbZombie != null, "Entities created");
        try {
            z1.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            z2.snapTo(p.getX() + 3.5, p.getY(), p.getZ() + 0.5, 0, 0);
            vanillaCow.snapTo(p.getX() + 5.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(z1);
            sl.addFreshEntity(z2);
            sl.addFreshEntity(vanillaCow);
            h.assertTrue(z1.canTarget(vanillaCow), "Zuckerborg Turret targets vanilla Minecraft mobs");
            h.assertTrue(!z1.canTarget(z2), "Zuckerborg Turret does NOT target other Zuckerborg Turrets");
            h.assertTrue(!z1.canTarget(zbZombie), "Zuckerborg Turret does NOT target Zuckerborg-affiliated mobs");
            boolean hurt = z2.hurtServer(sl, sl.damageSources().mobAttack(z1), 10.0f);
            h.assertTrue(!hurt && z2.getHealth() == z2.getMaxHealth(), "Zuckerborg Turret cannot damage another Zuckerborg Turret");
            // Killing vanilla cow via Zuckerborg Turret triggers ZborgFaction conversion
            h.assertTrue(ZborgFaction.affiliated(z1) && ZborgEntities.ZBORG_OF.containsKey(EntityTypes.COW), "Zuckerborg Turret is affiliated and Cow has Zuckerborg variant");
        } finally {
            z1.discard(); z2.discard(); vanillaCow.discard(); zbZombie.discard();
        }
        h.succeed();
    }

    static void step3AdmiralIdleAndTurret(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(4, 2, 4));
        // Solid floor under Admiral for turret placement
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                sl.setBlockAndUpdate(p.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
            }
        }
        ZuckerborgGrandAdmiral boss = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
        Mob vanillaCow = EntityTypes.COW.create(sl, EntitySpawnReason.COMMAND);
        Mob zbCow = ZborgEntities.COW.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(boss != null && vanillaCow != null && zbCow != null, "Entities created");
        try {
            boss.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(boss);
            // Idle/offline targeting check
            h.assertTrue(AdmiralMobFight.candidateType(boss, vanillaCow), "Admiral targets non-Zuckerborg mob");
            h.assertTrue(!AdmiralMobFight.candidateType(boss, zbCow), "Admiral does NOT target Zuckerborg-affiliated mob");
            // Animation selection checks (walk on ground, float <=2 b/s >2b up, fly >2 b/s >2b up)
            h.assertTrue(ZuckerborgGrandAdmiral.loopFor(AdmiralState.CHASE, false, 0.08f, 0.0f, 0, 0, true) == AdmiralAnim.WALK, "Walk animation on ground");
            h.assertTrue(ZuckerborgGrandAdmiral.loopFor(AdmiralState.HOVER, true, 0.05f, 3.0f, 0, 0, false) == AdmiralAnim.HOVER_IDLE, "Floating animation >2b up at <=2 b/s");
            h.assertTrue(ZuckerborgGrandAdmiral.loopFor(AdmiralState.HOVER, true, 0.25f, 3.0f, 0, 0, true) == AdmiralAnim.FLY_FAST, "Flying animation >2b up at >2 b/s");
            // Turret placement (5 seconds = 100 ticks)
            h.assertTrue(boss.tryStartTurretPlacement(sl), "Admiral starts placing Zuckerborg Turret");
            h.assertTrue(boss.state == AdmiralState.PLACE_TURRET, "State is PLACE_TURRET");
            for (int i = 0; i < 105; i++) boss.customServerAiStep(sl);
            var turrets = sl.getEntitiesOfClass(ZuckerborgTurret.class, new AABB(p).inflate(6.0));
            h.assertTrue(!turrets.isEmpty(), "Zuckerborg Turret spawned after 5s placement");
            for (var t : turrets) t.discard();
        } finally {
            boss.discard(); vanillaCow.discard(); zbCow.discard();
        }
        h.succeed();
    }

    static void step4KevinDragonborg(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ZuckerwarsConfig.kevinHealth() == 400.0 || ZuckerwarsConfig.kevinHealth() == 500.0, "Enderborg Dragon health matches preset: " + ZuckerwarsConfig.kevinHealth());
        h.assertTrue(ZuckerwarsConfig.kevinDamage() == 12.0, "Enderborg Dragon default damage 12");
        h.assertTrue(Math.abs(ZuckerwarsConfig.kevinAttackSpeed() - 1.0) < 0.01, "Enderborg Dragon default attack speed 1.0");

        BlockPos p = h.absolutePos(new BlockPos(4, 5, 4));
        KevinDragonborg kevin = ModEntities.KEVIN_DRAGONBORG.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(kevin != null, "Enderborg Dragon created");
        try {
            kevin.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(kevin);
            h.assertTrue(Math.abs(kevin.getMaxHealth() - 500.0f) < 0.01f, "Enderborg Dragon has 500 HP");
            h.assertTrue(ZborgFaction.affiliated(kevin), "Enderborg Dragon is Zuckerborg-affiliated");
            h.assertTrue(kevin.isAirbornePhase(), "Kevin starts in air phase");
            kevin.forcePhase(false);
            h.assertTrue(!kevin.isAirbornePhase(), "Kevin switches to ground phase");
            // Crafting recipe: 8 Logical AI Cores surrounding Ender Dragon Egg
            ItemStack core = new ItemStack(ModItems.LOGICAL_AI_CORE.get());
            ItemStack egg = new ItemStack(Items.DRAGON_EGG);
            ItemStack out = Update7GameTests.craft(sl, core, core, core, core, egg, core, core, core, core);
            h.assertTrue(out.is(ModItems.KEVIN_DRAGONBORG_SPAWN_EGG.get()), "Enderborg Dragon spawn egg recipe: " + out);
        } finally {
            kevin.discard();
        }
        h.succeed();
    }

    static void step5Phase4(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // Verify gating by difficulty preset and toggle
        ZuckerwarsConfig.Preset origPreset = ZuckerwarsConfig.PRESET.get();
        boolean origToggle = ZuckerwarsConfig.PHASE4_ALL_DIFFICULTIES.get();
        BlockPos p = h.absolutePos(new BlockPos(4, 4, 4));
        ZuckerborgGrandAdmiral boss = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(boss != null, "Grand Admiral created");
        try {
            ZuckerwarsConfig.PHASE4_ALL_DIFFICULTIES.set(false);
            ZuckerwarsConfig.PRESET.set(ZuckerwarsConfig.Preset.NORMAL);
            h.assertTrue(!ZuckerwarsConfig.phase4Enabled(), "Phase 4 OFF on NORMAL when toggle explicitly disabled");
            ZuckerwarsConfig.PRESET.set(ZuckerwarsConfig.Preset.EXTREME);
            h.assertTrue(ZuckerwarsConfig.phase4Enabled(), "Phase 4 ON on EXTREME");
            ZuckerwarsConfig.PRESET.set(ZuckerwarsConfig.Preset.SKYEBROWS);
            h.assertTrue(ZuckerwarsConfig.phase4Enabled(), "Phase 4 ON on SKYEBROWS");
            ZuckerwarsConfig.PRESET.set(ZuckerwarsConfig.Preset.NORMAL);
            ZuckerwarsConfig.PHASE4_ALL_DIFFICULTIES.set(true);
            h.assertTrue(ZuckerwarsConfig.phase4Enabled(), "Phase 4 ON on NORMAL when toggle enabled");

            boss.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(boss);
            boss.enterPhase4(sl);
            h.assertTrue(boss.phase == 4 && boss.state == AdmiralState.PHASE4_MOUNTED, "Entered Phase 4 mounted");
            h.assertTrue(Math.abs(boss.getMaxHealth() - 300.0f) < 0.01f && Math.abs(boss.getHealth() - 300.0f) < 0.01f, "Phase 4 has 300 HP");
            h.assertTrue(boss.getVehicle() instanceof KevinDragonborg, "Grand Admiral is riding Enderborg Dragon");

            // Test laser block destruction: destroys stone (< obsidian), preserves obsidian & bedrock
            int eyeY = (int) Math.floor(boss.getEyeY());
            BlockPos stonePos = new BlockPos(p.getX(), eyeY, p.getZ() + 5);
            BlockPos obsPos = new BlockPos(p.getX(), eyeY, p.getZ() + 6);
            BlockPos bedPos = new BlockPos(p.getX(), eyeY, p.getZ() + 7);
            sl.setBlockAndUpdate(stonePos, Blocks.STONE.defaultBlockState());
            sl.setBlockAndUpdate(obsPos, Blocks.OBSIDIAN.defaultBlockState());
            sl.setBlockAndUpdate(bedPos, Blocks.BEDROCK.defaultBlockState());
            boss.setYRot(0f); // facing +Z
            boss.setXRot(0f);
            boss.triggerPhase4LaserNow(sl);
            for (int i = 0; i < 65; i++) boss.customServerAiStep(sl);
            h.assertTrue(sl.getBlockState(stonePos).isAir(), "Phase 4 laser destroys stone (below obsidian)");
            h.assertTrue(sl.getBlockState(obsPos).is(Blocks.OBSIDIAN), "Phase 4 laser does NOT destroy obsidian");
            h.assertTrue(sl.getBlockState(bedPos).is(Blocks.BEDROCK), "Phase 4 laser does NOT destroy bedrock");
            sl.setBlockAndUpdate(stonePos, Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(obsPos, Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(bedPos, Blocks.AIR.defaultBlockState());
            if (boss.getVehicle() != null) boss.getVehicle().discard();
        } finally {
            ZuckerwarsConfig.PRESET.set(origPreset);
            ZuckerwarsConfig.PHASE4_ALL_DIFFICULTIES.set(origToggle);
            boss.discard();
        }
        h.succeed();
    }

    static void step6ZcuRadius(GameTestHelper h) {
        h.assertTrue(ZuckerwarsConfig.zcuPortalDiameter() == 10, "ZCU portal diameter default 10 (radius 5): " + ZuckerwarsConfig.zcuPortalDiameter());
        Vec3 c = new Vec3(0, 10, 0);
        h.assertTrue(ZcuPortals.omniCrosses(c, 5.0, new Vec3(9, 10, 0), new Vec3(4.5, 10, 0), 1.8), "Inside radius 5 crosses");
        h.assertTrue(!ZcuPortals.omniCrosses(c, 5.0, new Vec3(9, 10, 0), new Vec3(6.5, 10, 0), 1.8), "Outside radius 5 does not cross");
        h.succeed();
    }

    static void step7ZCube(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(5, 22, 5));
        SimulationZCube zc = ModEntities.SIMULATION_Z_CUBE.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(zc != null, "SimulationZCube created");
        try {
            zc.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            sl.addFreshEntity(zc);
            h.assertTrue(Math.abs(zc.getHealth() - 30.0f) < 0.01f, "SimulationZCube starts with 30 HP");
            zc.hurtServer(sl, sl.damageSources().generic(), 15.0f);
            h.assertTrue(!zc.isRemoved() && Math.abs(zc.getHealth() - 15.0f) < 0.01f, "Survives 15 damage with 15 HP left");
            zc.hurtServer(sl, sl.damageSources().generic(), 15.0f);
            h.assertTrue(zc.isRemoved(), "Destroyed at 30 total damage");
            var drops = sl.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(8.0), ie -> ie.getItem().is(ModItems.SIMULATED_Z_CUBE.get()));
            h.assertTrue(!drops.isEmpty(), "Drops placeable Simulated Z Cube block item");
            for (var d : drops) d.discard();

            // Place 3x3x3 Simulated Z Cube block and verify multiblock + BE + cleanup
            BlockPos bp = h.absolutePos(new BlockPos(5, 2, 5));
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = 0; dy <= 2; dy++)
                    for (int dz = -1; dz <= 1; dz++)
                        sl.setBlockAndUpdate(bp.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(bp, ModBlocks.SIMULATED_Z_CUBE.get().defaultBlockState());
            ModBlocks.SIMULATED_Z_CUBE.get().setPlacedBy(sl, bp, sl.getBlockState(bp), null, new ItemStack(ModItems.SIMULATED_Z_CUBE.get()));
            h.assertTrue(sl.getBlockEntity(bp) instanceof SimulatedZCubeBlockEntity, "SimulatedZCubeBlockEntity created");
            h.assertTrue(sl.getBlockState(bp.offset(1, 2, 1)).is(ModBlocks.SIMULATED_Z_CUBE_PART.get()), "3x3x3 corner part placed");
            SimulatedZCubeBlock.destroyWholeCube(sl, bp, false);
            h.assertTrue(sl.getBlockState(bp).isAir() && sl.getBlockState(bp.offset(1, 2, 1)).isAir(), "Destroying clears all 27 blocks");
        } finally {
            if (!zc.isRemoved()) zc.discard();
        }
        h.succeed();
    }

    private Update9GameTests() {}
}
