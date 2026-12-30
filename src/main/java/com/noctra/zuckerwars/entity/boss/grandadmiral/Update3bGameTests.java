package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.List;

import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.vfx.VfxMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** update3b GameTests: VFX mode selection (pure), egg descent planning (pure), and the spawn-egg cutscene end to end. */
final class Update3bGameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u3b_vfx_mode", () -> Update3bGameTests::vfxMode);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3b_egg_plan", () -> Update3bGameTests::eggPlan);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3b_egg_cutscene", () -> Update3bGameTests::eggCutscene);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3b_egg_roof", () -> Update3bGameTests::eggRoof);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3b_egg_timeout", () -> Update3bGameTests::eggTimeout);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3c_propulsion_armor", () -> Update3bGameTests::propulsionArmor);
    }

    /** update3c rules: VANILLA only for Use Vanilla VFX or a failed pipeline; shader packs never switch to particles. */
    static void vfxMode(GameTestHelper h) {
        for (int m = 0; m < 16; m++) {
            boolean vanilla = (m & 1) != 0, failed = (m & 2) != 0, pack = (m & 4) != 0, integ = (m & 8) != 0;
            VfxMode want = (vanilla || failed) ? VfxMode.VANILLA : VfxMode.GPU;
            VfxMode got = VfxMode.select(vanilla, failed);
            h.assertTrue(got == want, "select(" + vanilla + "," + failed + ") = " + got + ", want " + want);
            h.assertTrue(!VfxMode.reason(vanilla, failed, pack, integ).isEmpty(), "reason");
        }
        h.assertTrue(VfxMode.select(false, false) == VfxMode.GPU, "default: GPU, with or without a shader pack");
        h.assertTrue(VfxMode.select(true, false) == VfxMode.VANILLA, "Use Vanilla VFX: vanilla particles");
        h.assertTrue(VfxMode.logLine(VfxMode.GPU, false, false, false, true).equals("[Zuckerwars] VFX mode -> GPU (no shader pack)"), VfxMode.logLine(VfxMode.GPU, false, false, false, true));
        h.assertTrue(VfxMode.logLine(VfxMode.GPU, false, false, true, true).equals("[Zuckerwars] VFX mode -> GPU (shader pack active, drawn through Iris pipelines)"), VfxMode.logLine(VfxMode.GPU, false, false, true, true));
        h.assertTrue(VfxMode.logLine(VfxMode.VANILLA, true, false, true, true).equals("[Zuckerwars] VFX mode -> VANILLA (Use Vanilla VFX on)"), "vanilla log line");
        h.assertTrue(com.noctra.zuckerwars.config.ZuckerwarsClientConfig.IRIS_PIPELINE.getDefault(), "Iris pipeline integration must default ON");
        h.assertTrue(!com.noctra.zuckerwars.config.ZuckerwarsClientConfig.USE_VANILLA_VFX.getDefault(), "Use Vanilla VFX must default OFF");
        h.succeed();
    }

    /** Egg descent = End descent (80 blocks / 160 ticks), capped under the build limit and ceiling, roof skip. */
    static void eggPlan(GameTestHelper h) {
        var open = ZuckerborgCube.planEgg(64, Double.NaN, 320, 80, 160);
        h.assertTrue(open.startY() == 144 && open.descendTicks() == 160 && !open.skipDescent(), "open sky: " + open);
        var cap = ZuckerborgCube.planEgg(300, Double.NaN, 320, 80, 160);
        h.assertTrue(cap.startY() == 320 - ZuckerborgCube.SIZE - 2 && cap.descendTicks() < 160 && cap.descendTicks() >= 30 && !cap.skipDescent(), "build limit: " + cap);
        var roof = ZuckerborgCube.planEgg(64, 90, 320, 80, 160);
        h.assertTrue(Math.abs(roof.startY() - (90 - ZuckerborgCube.SIZE - 0.1)) < 1e-9 && roof.descendTicks() < 160 && roof.descendTicks() >= 30, "ceiling: " + roof);
        var low = ZuckerborgCube.planEgg(64, 67, 320, 80, 160);
        h.assertTrue(low.skipDescent() && low.startY() == 64, "no room: " + low);
        var high = ZuckerborgCube.planEgg(64, 200, 320, 80, 160);
        h.assertTrue(high.startY() == 144 && high.descendTicks() == 160, "ceiling above the fall: " + high);
        h.succeed();
    }

    /** Only this test's spot (the three egg tests may run side by side): +-1.2 blocks horizontally, any height. */
    private static AABB mine(GameTestHelper h) {
        Vec3 c = h.absoluteVec(new Vec3(1.5, 0, 1.5));
        return new AABB(c.x - 1.2, h.getLevel().getMinY(), c.z - 1.2, c.x + 1.2, h.getLevel().getMaxY() + 1, c.z + 1.2);
    }

    private static List<ZuckerborgCube> cubes(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ZuckerborgCube.class, mine(h));
    }

    private static List<ZuckerborgGrandAdmiral> bosses(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ZuckerborgGrandAdmiral.class, mine(h));
    }

    /**
     * Removes cubes and bosses on this test's own spot (the 1.2-block column of {@link #mine}): leftovers of an earlier batch at the
     * same grid position, or ours at the end. Never wider: tests of one batch run side by side about 6 blocks apart.
     */
    private static void cleanup(GameTestHelper h) {
        for (var e : cubes(h)) e.discard();
        for (var e : bosses(h)) e.discard();
    }

    private static void floor(GameTestHelper h) {
        cleanup(h);
        for (int x = 0; x <= 2; x++) for (int z = 0; z <= 2; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    }

    private static ServerPlayer use(GameTestHelper h, ItemStack egg) {
        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        BlockPos top = h.absolutePos(new BlockPos(1, 0, 1));
        var hit = new BlockHitResult(Vec3.atCenterOf(top).add(0, 0.5, 0), Direction.UP, top, false);
        InteractionResult r = egg.getItem().useOn(new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, egg, hit));
        h.assertTrue(r == InteractionResult.SUCCESS, "egg use result " + r);
        return p;
    }

    /** Egg on a block: a cube (no boss) first, the egg is consumed once, then exactly one boss after the shatter, no cube left. */
    static void eggCutscene(GameTestHelper h) {
        Update6GameTests.forceChunks(h);
        floor(h);
        ItemStack egg = new ItemStack(ModItems.ZUCKERBORG_GRAND_ADMIRAL_SPAWN_EGG.get(), 2);
        use(h, egg);
        h.assertTrue(egg.getCount() == 1, "egg consumed once: " + egg.getCount());
        h.assertTrue(cubes(h).size() == 1 && bosses(h).isEmpty(), "right after use: cubes " + cubes(h).size() + " bosses " + bosses(h).size());
        ZuckerborgCube c = cubes(h).get(0);
        final java.util.UUID[] cubeId = {c.getUUID()};
        final java.util.UUID[] bossId = {null};
        h.assertTrue(EggArrivals.get(h.getLevel().getServer()).tracking(cubeId[0]), "cube not tracked");
        h.assertTrue(c.egg && c.descendDur == 160 && c.getY() - c.groundY() >= 79, "cube starts at the End height/duration: " + c.getY() + " dur " + c.descendDur);
        h.runAfterDelay(100, () -> h.assertTrue(cubes(h).size() == 1 && bosses(h).isEmpty() && cubes(h).get(0).stage() == ZuckerborgCube.DESCEND, "still descending at 100"));
        // eventual end state: under load a fresh test chunk may start entity-ticking a few ticks late, so the cutscene can finish later
        // than 160 ticks; this test runs in its own batch, so any boss within 5 blocks is ours
        h.succeedWhen(() -> {
            Vec3 c0 = h.absoluteVec(new Vec3(1.5, 0, 1.5));
            var near = h.getLevel().getEntitiesOfClass(ZuckerborgGrandAdmiral.class, new AABB(c0.x - 5, h.getLevel().getMinY(), c0.z - 5, c0.x + 5, h.getLevel().getMaxY() + 1, c0.z + 5));
            h.assertTrue(cubes(h).isEmpty() && near.size() == 1 && near.get(0).isAlive(), "end state: cubes " + cubes(h).size() + " bosses within 5 " + near.size());
            h.assertTrue(!EggArrivals.get(h.getLevel().getServer()).tracking(cubeId[0]), "egg arrival entry left behind");
            h.assertTrue(near.get(0).endermanTruceUntil == Long.MIN_VALUE, "egg arrival must not set the enderman truce");
            for (var b : near) b.discard();
            cleanup(h);
        });
    }

    /** Low roof: no room to fall, the cube only plays the shatter and the boss still appears exactly once. */
    static void eggRoof(GameTestHelper h) {
        Update6GameTests.forceChunks(h);
        floor(h);
        for (int x = 0; x <= 2; x++) for (int z = 0; z <= 2; z++) h.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
        use(h, new ItemStack(ModItems.ZUCKERBORG_GRAND_ADMIRAL_SPAWN_EGG.get()));
        h.assertTrue(cubes(h).size() == 1 && cubes(h).get(0).stage() == ZuckerborgCube.SHATTER && cubes(h).get(0).descendDur == 0, "roof: shatter only");
        h.succeedWhen(() -> {
            h.assertTrue(bosses(h).size() == 1 && cubes(h).isEmpty(), "roof: cubes " + cubes(h).size() + " bosses " + bosses(h).size());
            cleanup(h);
        });
    }

    /** Cube removed mid-cutscene: the tracker force-spawns the boss exactly once and clears the entry. */
    static void eggTimeout(GameTestHelper h) {
        Update6GameTests.forceChunks(h);
        floor(h);
        use(h, new ItemStack(ModItems.ZUCKERBORG_GRAND_ADMIRAL_SPAWN_EGG.get()));
        final java.util.UUID id = cubes(h).get(0).getUUID();
        h.runAfterDelay(20, () -> {
            for (ZuckerborgCube c : cubes(h)) c.discard();
            h.assertTrue(bosses(h).isEmpty(), "boss before the tracker ran");
        });
        h.runAfterDelay(21, () -> h.succeedWhen(() -> {
            // the forced boss has AI and may have walked off the 1.2-block spot: count bosses within 5 blocks (this test runs in its own batch)
            Vec3 c0 = h.absoluteVec(new Vec3(1.5, 0, 1.5));
            var near = h.getLevel().getEntitiesOfClass(ZuckerborgGrandAdmiral.class, new AABB(c0.x - 5, h.getLevel().getMinY(), c0.z - 5, c0.x + 5, h.getLevel().getMaxY() + 1, c0.z + 5));
            h.assertTrue(near.size() == 1 && cubes(h).isEmpty(), "force spawn: cubes " + cubes(h).size() + " bosses within 5 " + near.size());
            h.assertTrue(!EggArrivals.get(h.getLevel().getServer()).tracking(id), "entry left behind");
            for (var b : near) b.discard();
            cleanup(h);
        }));
    }

    /** update3c: the Propulsion Device gives netherite-chestplate armor in the chest slot and stays an unbreakable glider. */
    static void propulsionArmor(GameTestHelper h) {
        ItemStack st = new ItemStack(ModItems.ZUCKERBORG_PROPULSION_DEVICE.get());
        var mods = st.get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
        h.assertTrue(mods != null, "no attribute modifiers");
        var CHEST = net.minecraft.world.entity.EquipmentSlot.CHEST;
        double armor = mods.compute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 0, CHEST);
        double tough = mods.compute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS, 0, CHEST);
        double kb = mods.compute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 0, CHEST);
        h.assertTrue(armor == 8 && tough == 3 && Math.abs(kb - 0.1) < 1e-6, "chest armor " + armor + " / " + tough + " / " + kb);
        h.assertTrue(mods.compute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 0, net.minecraft.world.entity.EquipmentSlot.MAINHAND) == 0, "armor outside the chest slot");
        var vanilla = new ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE).get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
        h.assertTrue(vanilla == null || (vanilla.compute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 0, CHEST) == armor
            && vanilla.compute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS, 0, CHEST) == tough), "differs from the vanilla netherite chestplate");
        h.assertTrue(st.has(net.minecraft.core.component.DataComponents.GLIDER) && st.has(net.minecraft.core.component.DataComponents.UNBREAKABLE) && !st.isDamageableItem(), "still an unbreakable glider");
        // what the armor bar reads: apply the chest-slot modifiers to a living entity exactly as equipment updates do, then read
        // getArmorValue() (deterministic; waiting for the wearer's tick was flaky in the test server)
        var stand = h.spawn(net.minecraft.world.entity.EntityTypes.ARMOR_STAND, new BlockPos(1, 1, 1));
        st.forEachModifier(CHEST, (attr, mod) -> {
            var inst = stand.getAttribute(attr);
            if (inst != null) inst.addOrReplacePermanentModifier(mod);
        });
        h.assertTrue(stand.getArmorValue() == 8, "armor value when worn " + stand.getArmorValue());
        h.assertTrue(Math.abs(stand.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS) - 3) < 1e-6, "toughness when worn");
        h.assertTrue(Math.abs(stand.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) - 0.1) < 1e-6, "knockback resistance when worn");
        stand.discard();
        h.succeed();
    }

    private Update3bGameTests() {}
}
