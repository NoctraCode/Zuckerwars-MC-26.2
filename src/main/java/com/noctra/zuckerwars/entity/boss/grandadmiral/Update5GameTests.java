package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.List;

import com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity;
import com.noctra.zuckerwars.block.scu.ScuBeaconMenu;
import com.noctra.zuckerwars.block.scu.ScuEffects;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.effect.Emp;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEffects;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.world.scu.ScuChunkGenerator;
import com.noctra.zuckerwars.world.scu.ScuDimension;
import com.noctra.zuckerwars.world.scu.ScuIslandGen;
import com.noctra.zuckerwars.world.scu.ScuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** update5 GameTests: EMP, distance-band potency, SCU sky portal (WH1T3 M0N5T3R), SCU dimension and island helpers. */
final class Update5GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u5_emp_rules", () -> Update5GameTests::empRules);
        AdmiralGameTests.TEST_FUNCTIONS.register("u5_emp_zap_freeze", () -> Update5GameTests::empZapFreeze);
        AdmiralGameTests.TEST_FUNCTIONS.register("u5_emp_effect_live", () -> Update5GameTests::empEffectLive);
        AdmiralGameTests.TEST_FUNCTIONS.register("u5_emp_ignores_others", () -> Update5GameTests::empIgnoresOthers);
        AdmiralGameTests.TEST_FUNCTIONS.register("u5_bands", () -> Update5GameTests::bands);
        AdmiralGameTests.TEST_FUNCTIONS.register("u5_portal_open", () -> Update5GameTests::portalOpen);
        AdmiralGameTests.TEST_FUNCTIONS.register("u5_scu_dimension", () -> Update5GameTests::scuDimension);
    }

    static ScuEffects.Entry entry(List<ScuEffects.Entry> list, net.minecraft.core.Holder<?> effect) {
        for (ScuEffects.Entry e : list) if (e.effect().equals(effect)) return e;
        return null;
    }

    /** EMP only touches Zuckerborg; damage = base + per_level x amplifier (1 x (amp+1) by default); interval 6-10 s; beacon lists. */
    static void empRules(GameTestHelper h) {
        var b = AdmiralGameTests.boss(h);
        var cow = h.spawn(EntityTypes.COW, new BlockPos(2, 1, 2));
        var zombie = h.spawn(EntityTypes.ZOMBIE, new BlockPos(3, 1, 3));
        h.assertTrue(Emp.affected(b), "the Grand Admiral must be EMP-affected");
        h.assertTrue(!Emp.affected(cow) && !Emp.affected(zombie), "cows and zombies are not Zuckerborg");
        for (int amp = 0; amp < 5; amp++) h.assertTrue(Emp.damage(amp) == amp + 1, "damage(" + amp + ") = " + Emp.damage(amp));
        RandomSource r = RandomSource.create(5);
        int lo = Integer.MAX_VALUE, hi = 0;
        for (int i = 0; i < 400; i++) { int t = Emp.interval(r); lo = Math.min(lo, t); hi = Math.max(hi, t); }
        h.assertTrue(lo >= 120 && hi <= 200 && hi - lo > 40, "interval range " + lo + ".." + hi);
        ScuEffects.Entry emp = entry(ScuEffects.SUPPRESSION, ModEffects.EMP);
        h.assertTrue(emp != null && emp.minTier() == 6, "EMP in Suppression at the emerald tier: " + emp);
        h.assertTrue(entry(ScuEffects.SUPPRESSION, MobEffects.WITHER) == null, "Wither must be gone from Suppression");
        h.assertTrue(entry(ScuEffects.SANCTUARY, MobEffects.HEALTH_BOOST) != null && entry(ScuEffects.SANCTUARY, MobEffects.ABSORPTION) == null, "Health Boost replaces Absorption");
        h.assertTrue(ScuEffects.appliesTo(emp, b) && !ScuEffects.appliesTo(emp, zombie) && !ScuEffects.appliesTo(emp, cow), "EMP beacon target filter");
        h.assertTrue(b.canBeAffected(new MobEffectInstance(ModEffects.EMP, 100)), "the Admiral must accept EMP");
        b.discard(); cow.discard(); zombie.discard();
        h.succeed();
    }

    /** A zap damages, freezes for freeze_seconds (even when pushed upward every tick, like the flying Admiral), then releases. */
    static void empZapFreeze(GameTestHelper h) {
        var b = AdmiralGameTests.boss(h);
        b.state = AdmiralState.DORMANT; // past the (invulnerable) spawn intro
        var cow = h.spawn(EntityTypes.COW, new BlockPos(3, 1, 3));
        ServerLevel l = h.getLevel();
        h.runAfterDelay(5, () -> {
            float hp = b.getHealth(), cowHp = cow.getHealth();
            long z0 = Emp.zaps;
            b.setNoGravity(true);
            Emp.zap(l, b, 0);
            Emp.zap(l, cow, 3);
            h.assertTrue(Emp.zaps == z0 + 1, "exactly one zap (the cow is ignored)");
            h.assertTrue(b.getHealth() < hp && b.getHealth() >= hp - 1.001f, "EMP I damage: " + hp + " -> " + b.getHealth());
            h.assertTrue(cow.getHealth() == cowHp && !Emp.frozen(cow), "cow untouched");
            h.assertTrue(Emp.frozen(b), "not frozen after the zap");
            Vec3 at = b.position();
            for (int t = 1; t <= 12; t++) h.runAfterDelay(t, () -> b.setDeltaMovement(0.3, 0.9, 0.3));
            h.runAfterDelay(14, () -> h.assertTrue(b.position().distanceTo(at) < 0.01 && Emp.frozen(b), "moved while frozen: " + b.position().distanceTo(at)));
            h.runAfterDelay(ZuckerwarsConfig.empFreezeTicks() + 4, () -> {
                h.assertTrue(!Emp.frozen(b), "still frozen after " + ZuckerwarsConfig.empFreezeTicks() + " ticks");
                b.discard(); cow.discard();
                h.succeed();
            });
        });
    }

    /** The effect itself: on the Admiral it zaps within 6-10 s; on a cow it never does anything. */
    static void empEffectLive(GameTestHelper h) {
        var b = AdmiralGameTests.boss(h);
        b.state = AdmiralState.DORMANT;
        h.runAfterDelay(2, () -> {
            float hp = b.getHealth();
            long z0 = Emp.zaps;
            b.addEffect(new MobEffectInstance(ModEffects.EMP, 600, 0));
            h.assertTrue(b.hasEffect(ModEffects.EMP), "EMP not applied to the Admiral");
            h.runAfterDelay(110, () -> h.assertTrue(b.getHealth() == hp, "zapped before 6 s"));
            h.runAfterDelay(206, () -> {
                h.assertTrue(b.getHealth() < hp && Emp.zaps > z0, "no zap within 10 s: " + b.getHealth() + " / " + hp);
                b.discard();
                h.succeed();
            });
        });
    }

    /** EMP on a non-Zuckerborg mob (cow): the effect may sit on it, but it never zaps, damages or freezes it. */
    static void empIgnoresOthers(GameTestHelper h) {
        var cow = h.spawn(EntityTypes.COW, new BlockPos(1, 1, 1));
        cow.setNoAi(true);
        float hp = cow.getHealth();
        long z0 = Emp.zaps;
        cow.addEffect(new MobEffectInstance(ModEffects.EMP, 600, 4));
        // drive the effect tick directly (deterministic: 400 effect ticks, longer than any zap interval)
        for (int i = 0; i < 400; i++) ModEffects.EMP.value().applyEffectTick(h.getLevel(), cow, 4);
        Emp.zap(h.getLevel(), cow, 4);
        h.assertTrue(Emp.zaps == z0 && cow.getHealth() == hp && !Emp.frozen(cow), "EMP touched a cow: zaps " + (Emp.zaps - z0) + " health " + cow.getHealth());
        cow.discard();
        h.succeed();
    }

    /** Distance bands: N layers -> outermost band level 1, each band inward +1, inside radius[1] level N; caps; tier bonus default 0. */
    static void bands(GameTestHelper h) {
        double[] r = new double[6];
        for (int i = 1; i <= 5; i++) r[i] = ZuckerwarsConfig.scuRadius(i);
        h.assertTrue(r[1] == 24 && r[2] == 48 && r[3] == 96 && r[4] == 192 && r[5] == 384, "default radii " + java.util.Arrays.toString(r));
        int[][] five = { {0, 5}, {24, 5}, {25, 4}, {48, 4}, {49, 3}, {96, 3}, {97, 2}, {192, 2}, {193, 1}, {384, 1}, {385, 0} };
        for (int[] c : five) h.assertTrue(ScuEffects.bandLevel(5, c[0]) == c[1], "5 layers, d=" + c[0] + ": level " + ScuEffects.bandLevel(5, c[0]) + " want " + c[1]);
        int[][] three = { {0, 3}, {24, 3}, {30, 2}, {60, 1}, {96, 1}, {97, 0} };
        for (int[] c : three) h.assertTrue(ScuEffects.bandLevel(3, c[0]) == c[1], "3 layers, d=" + c[0] + ": level " + ScuEffects.bandLevel(3, c[0]) + " want " + c[1]);
        h.assertTrue(ScuEffects.bandLevel(1, 10) == 1 && ScuEffects.bandLevel(1, 30) == 0 && ScuEffects.bandLevel(0, 0) == 0, "1 / 0 layers");
        ScuEffects.Entry weak = entry(ScuEffects.SUPPRESSION, MobEffects.WEAKNESS), slow = entry(ScuEffects.SUPPRESSION, MobEffects.SLOWNESS);
        ScuEffects.Entry emp = entry(ScuEffects.SUPPRESSION, ModEffects.EMP), boost = entry(ScuEffects.SANCTUARY, MobEffects.HEALTH_BOOST);
        for (int d : new int[] {0, 30, 60}) {
            h.assertTrue(ScuEffects.amplifierAt(weak, 6, 5, d) == 1 && ScuEffects.amplifierAt(slow, 6, 5, d) == 1, "weakness / slowness capped at II at d=" + d);
        }
        h.assertTrue(ScuEffects.amplifierAt(weak, 6, 5, 300) == 0 && ScuEffects.amplifierAt(slow, 6, 5, 300) == 0, "outer band: level I");
        h.assertTrue(ScuEffects.amplifierAt(weak, 6, 5, 400) == -1, "outside the radius: nothing");
        h.assertTrue(ScuEffects.amplifierAt(emp, 6, 5, 0) == 4 && ScuEffects.amplifierAt(emp, 6, 5, 100) == 1 && ScuEffects.amplifierAt(emp, 6, 5, 300) == 0, "EMP bands");
        h.assertTrue(ScuEffects.amplifierAt(boost, 6, 5, 10) == 4 && ScuEffects.amplifierAt(boost, 6, 5, 200) == 0, "Health Boost bands");
        for (int t = 1; t <= 6; t++) h.assertTrue(ZuckerwarsConfig.scuTierBonus(t) == 0, "tier bonus default 0 (tier " + t + ")");
        h.succeed();
    }

    /** WH1T3 M0N5T3R in the payment slot opens the sky portal once (can consumed), refuses a second time (can kept), closes with the beacon. */
    static void portalOpen(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2);
        BlockPos abs = h.absolutePos(rel);
        for (int y = 1; y <= 9; y++) h.setBlock(rel.above(y), Blocks.AIR);
        Update4GameTests.pyramid(h, rel, 1, Blocks.IRON_BLOCK);
        h.setBlock(rel, ModBlocks.SCU_BEACON.get());
        if (!(sl.getBlockEntity(abs) instanceof ScuBeaconBlockEntity be)) { h.fail("no SCU block entity"); return; }
        be.rescan(sl);
        h.assertTrue(be.active(), "beacon not active");
        ScuPortals s = ScuPortals.get(sl.getServer());
        if (s.portalAt(sl, abs) != null) ScuPortals.onBeaconRemoved(sl, abs); // leftover of an earlier run at the same grid spot
        s.clearForTest(abs, 400); // update6: portals / rings of other runs nearby would trip the 200-block spacing rule
        Player p = h.makeMockServerPlayer(GameType.SURVIVAL);
        ScuBeaconMenu m = new ScuBeaconMenu(0, p.getInventory(), new SimpleContainerData(ScuBeaconBlockEntity.DATA_COUNT), ContainerLevelAccess.create(sl, abs));
        m.getSlot(0).set(new ItemStack(ModItems.WH1T3_M0N5T3R.get(), 2));
        h.assertTrue(m.getSlot(0).getItem().getCount() == 1, "one can consumed: " + m.getSlot(0).getItem().getCount());
        var portal = s.portalAt(sl, abs);
        h.assertTrue(portal != null, "no portal after the can");
        h.assertTrue(portal.height() == Math.min(16, sl.getMaxY() - 3 - abs.getY()) && portal.diameter() == 30, "portal size " + portal);
        h.assertTrue(!portal.stable(sl.getGameTime()) && portal.openTicks() == 300, "opening 15 s: " + portal.openTicks());
        h.assertTrue(s.islandAt(abs.getX(), abs.getZ()) != null && s.islandAt(abs.getX(), abs.getZ()).surfaceY() == 210, "main island recorded 1:1 at y 210");
        // second can: refused, kept
        m.getSlot(0).set(ItemStack.EMPTY);
        m.getSlot(0).set(new ItemStack(ModItems.WH1T3_M0N5T3R.get(), 1));
        h.assertTrue(m.getSlot(0).getItem().getCount() == 1, "the can must stay when a portal already exists");
        h.assertTrue(ScuPortals.open(sl, abs) == ScuPortals.Result.ALREADY_OPEN, "second open");
        h.assertTrue(s.portals().stream().filter(x -> x.beacon() == abs.asLong()).count() == 1, "exactly one portal");
        // crossing geometry (inside 90 % of the radius, through the disc plane)
        Vec3 c = portal.centre();
        h.assertTrue(ScuPortals.crosses(portal, c.x, c.z, c.y - 1.2, c.y + 0.6), "body through the centre");
        h.assertTrue(ScuPortals.crosses(portal, c.x + 13, c.z, c.y - 1.2, c.y + 0.6), "13 blocks out (inside 13.5)");
        h.assertTrue(!ScuPortals.crosses(portal, c.x + 14, c.z, c.y - 1.2, c.y + 0.6), "14 blocks out");
        h.assertTrue(!ScuPortals.crosses(portal, c.x, c.z, c.y - 10, c.y - 8), "below the disc");
        // lag-proof swept test: an 18-block jump between two server ticks still counts; passing beside the disc does not
        h.assertTrue(ScuPortals.crosses(portal, new Vec3(c.x + 2, c.y + 9, c.z), new Vec3(c.x + 2, c.y - 9, c.z), 1.8), "fast fall through the disc");
        h.assertTrue(!ScuPortals.crosses(portal, new Vec3(c.x + 16, c.y + 9, c.z), new Vec3(c.x + 16, c.y - 9, c.z), 1.8), "fast fall beside the disc");
        h.assertTrue(!ScuPortals.crosses(portal, new Vec3(c.x, c.y + 9, c.z), new Vec3(c.x, c.y + 4, c.z), 1.8), "still above the disc");
        Vec3 rc = new Vec3(0.5, 215.5, 0.5);
        h.assertTrue(ScuPortals.ringCrossed(rc, new Vec3(1, 215, -3), new Vec3(1, 215, 4)), "walked through the return ring between ticks");
        h.assertTrue(!ScuPortals.ringCrossed(rc, new Vec3(6, 215, -3), new Vec3(6, 215, 4)), "walked past the return ring");
        // SCU dimension: wrong dimension refusal; no pyramid: inactive
        // (the GameTest server never creates datapack dimensions; the SCU level itself is verified on the dedicated server)
        ServerLevel scu = sl.getServer().getLevel(ScuDimension.LEVEL);
        if (scu != null) h.assertTrue(ScuPortals.open(scu, BlockPos.ZERO) == ScuPortals.Result.WRONG_DIMENSION, "portal inside the SCU");
        h.assertTrue(ScuPortals.open(sl, abs.offset(5, 0, 5)) == ScuPortals.Result.INACTIVE, "no beacon: inactive");
        m.getSlot(0).set(ItemStack.EMPTY);
        // breaking the beacon closes the portal
        h.setBlock(rel, Blocks.AIR);
        h.assertTrue(s.portalAt(sl, abs) == null, "portal survived the beacon");
        s.clearForTest(abs, 300);
        h.succeed();
    }

    /** The SCU dimension: custom generator, -64..320, peaceful biome; main island shape helpers (flat top, 50-deep inverted dome, river). */
    static void scuDimension(GameTestHelper h) {
        // the GameTest server builds a flat world without datapack dimensions: check the datapack registries the SCU level is made from
        var ra = h.getLevel().getServer().registryAccess();
        var id = net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "scu");
        var type = ra.lookupOrThrow(net.minecraft.core.registries.Registries.DIMENSION_TYPE).getValue(id);
        h.assertTrue(type != null && type.minY() == -64 && type.height() == 384, "dimension type zuckerwars:scu " + type);
        h.assertTrue(ra.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE_SETTINGS).getValue(id) != null, "noise settings zuckerwars:scu");
        h.assertTrue(ra.lookupOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_CARVER).getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("zuckerwars", "scu_cave")) != null, "carver");
        h.assertTrue(ra.lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE).getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("zuckerwars", "scu_ore_diamond")) != null, "ores");
        var sky = ra.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("zuckerwars", "scu_sky"));
        h.assertTrue(sky != null, "biome zuckerwars:scu_sky");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.CHUNK_GENERATOR.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("zuckerwars", "scu_islands")) == ScuChunkGenerator.CODEC, "chunk generator codec");
        var mobs = sky.getMobSettings();
        h.assertTrue(mobs.getMobs(net.minecraft.world.entity.MobCategory.MONSTER).isEmpty(), "hostile spawns in the SCU");
        var is = new ScuPortals.Island(0, 0, 210, 250, 50);
        h.assertTrue(Math.abs(ScuIslandGen.depth(is, 0) - 54) < 1e-9 && Math.abs(ScuIslandGen.depth(is, 250) - 4) < 1e-9, "dome depth");
        h.assertTrue(ScuIslandGen.depth(is, 125) > ScuIslandGen.depth(is, 200), "dome shape");
        h.assertTrue(!ScuIslandGen.river(is, 0, 0) && !ScuIslandGen.river(is, 245, 0), "no river at the centre or the rim");
        int river = 0;
        for (int x = -250; x <= 250; x += 2) for (int z = -250; z <= 250; z += 2) if (x * x + z * z <= 250 * 250 && ScuIslandGen.river(is, x, z)) river++;
        h.assertTrue(river > 300, "river columns " + river);
        h.assertTrue(ZuckerwarsConfig.islandSurfaceY() > 192 && ZuckerwarsConfig.islandSurfaceY() - ZuckerwarsConfig.islandDome() - 4 > -2, "island above the clouds and above the void threshold");
        h.succeed();
    }

    private Update5GameTests() {}
}
