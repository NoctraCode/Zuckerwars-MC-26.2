package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.List;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity;
import com.noctra.zuckerwars.block.scu.ScuBeaconRegistry;
import com.noctra.zuckerwars.block.scu.ScuEffects;
import com.noctra.zuckerwars.block.scu.ScuPyramid;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.MusicFalloff;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.util.AccelerationCurve;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** update4 GameTests (registered through {@link AdmiralGameTests#TEST_FUNCTIONS}). */
final class Update4GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_curves", () -> Update4GameTests::curves);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_flight_curve_ramp", () -> Update4GameTests::flightCurveRamp);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_music_params", () -> Update4GameTests::musicParams);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_config_split", () -> Update4GameTests::configSplit);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_disc_song", () -> Update4GameTests::discSong);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_scu_recipe", () -> Update4GameTests::scuRecipe);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_scu_radius", () -> Update4GameTests::scuRadius);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_scu_mode_payment", () -> Update4GameTests::scuModePayment);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_scu_suppression_rules", () -> Update4GameTests::scuSuppressionRules);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_scu_pyramid", () -> Update4GameTests::scuPyramid);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_scu_admiral_target", () -> Update4GameTests::scuAdmiralTarget);
        AdmiralGameTests.TEST_FUNCTIONS.register("u4_scu_admiral_smash", () -> Update4GameTests::scuAdmiralSmash);
    }

    static boolean near(double a, double b, double eps) { return Math.abs(a - b) <= eps; }

    /** Items 2/3/4: every curve runs 0 -> 1 monotonically, inverse() undoes apply(), Logarithmic is ~75 % at 10 %. */
    static void curves(GameTestHelper h) {
        for (AccelerationCurve c : AccelerationCurve.values()) {
            h.assertTrue(near(c.apply(0), 0, 1e-9) && near(c.apply(1), 1, 1e-9), c + " endpoints " + c.apply(0) + " / " + c.apply(1));
            double prev = -1;
            for (int i = 0; i <= 100; i++) {
                double t = i / 100.0, y = c.apply(t);
                h.assertTrue(y >= prev - 1e-12, c + " not monotonic at " + t);
                h.assertTrue(near(c.apply(c.inverse(y)), y, 1e-4), c + " inverse at " + t);
                prev = y;
            }
            h.assertTrue(AccelerationCurve.byOrdinal(c.ordinal()) == c && !c.key().isEmpty(), c + " ordinal / key");
        }
        h.assertTrue(near(AccelerationCurve.LOGARITHMIC.apply(0.1), 0.75, 0.01), "logarithmic f(0.1) = " + AccelerationCurve.LOGARITHMIC.apply(0.1));
        h.assertTrue(AccelerationCurve.QUADRATIC_EASE_IN.apply(0.5) < 0.5 && AccelerationCurve.QUADRATIC_EASE_OUT.apply(0.5) > 0.5, "ease in / out shape");
        h.assertTrue(AccelerationCurve.EXPONENTIAL.apply(0.5) < 0.1 && near(AccelerationCurve.S_CURVE.apply(0.5), 0.5, 1e-9), "exponential / s-curve shape");
        h.assertTrue(AccelerationCurve.byOrdinal(99) == AccelerationCurve.LINEAR, "bad ordinal falls back to Linear");
        h.succeed();
    }

    /** Item 2: defaults (Linear, 1.0 s) and the curve ramp, also after the target speed changes mid-flight. */
    static void flightCurveRamp(GameTestHelper h) {
        h.assertTrue(ZuckerwarsConfig.flightCurve() == AccelerationCurve.LINEAR && ZuckerwarsConfig.flightAccelTicks() == 20, "defaults " + ZuckerwarsConfig.flightCurve() + " " + ZuckerwarsConfig.flightAccelTicks());
        for (AccelerationCurve c : AccelerationCurve.values()) {
            FlightRamp r = new FlightRamp();
            double v = 0;
            for (int i = 1; i <= 10; i++) {
                double nv = r.apply(2.0, 2.0, 2.0, c, 10);
                h.assertTrue(nv >= v && nv <= 2.0 + 1e-9, c + " step " + i + " " + nv);
                v = nv;
            }
            h.assertTrue(near(v, 2.0, 1e-6), c + " not at the target after the ramp: " + v);
            // target raised mid-flight: ramps from the current speed toward the new target within the ramp time
            for (int i = 0; i < 10; i++) v = r.apply(3.0, 4.0, 3.0, c, 10);
            h.assertTrue(near(v, 3.0, 1e-6), c + " new target not reached: " + v);
            h.assertTrue(r.apply(1.0, 4.0, 1.0, c, 10) == 1.0, c + " slow-down must be immediate");
        }
        FlightRamp lin = new FlightRamp();
        double first = lin.apply(2.0, 2.0, 2.0, AccelerationCurve.LOGARITHMIC, 20);
        h.assertTrue(first > 2.0 * 0.6, "logarithmic jumps to most of the speed at once: " + first);
        h.succeed();
    }

    /** Items 4/6: music falloff params (CLIENT config defaults: 100 %, 200 / 800 radii, Linear) and the watchdog threshold. */
    static void musicParams(GameTestHelper h) {
        MusicFalloff.Params p = MusicFalloff.Params.DEFAULT;
        h.assertTrue(near(p.master(), 1, 1e-6) && near(p.full(), 200, 1e-3) && near(p.edge(), 800, 1e-3) && p.curve() == 0, "defaults " + p);
        h.assertTrue(near(p.volume(150), 1, 1e-9) && near(p.volume(800), 0.01, 1e-6) && p.volume(801) == 0, "falloff " + p.volume(800));
        h.assertTrue(near(p.volume(500), MusicFalloff.volume(500), 1e-6), "Linear params match the update3 curve");
        MusicFalloff.Params half = new MusicFalloff.Params(0.5f, 200, 800, 0.01f, (byte) AccelerationCurve.S_CURVE.ordinal());
        h.assertTrue(near(half.volume(100), 0.5, 1e-6) && half.volume(300) > half.volume(700), "master + curve " + half.volume(300));
        h.assertTrue(!MusicFalloff.watchdogShouldRestart(160) && MusicFalloff.watchdogShouldRestart(161), "watchdog after > 8 s");
        h.succeed();
    }

    /**
     * update4 config split: exactly one Zuckerwars SERVER config (zuckerwars-server.toml) and no COMMON config; every gameplay value is
     * in the SERVER spec and its getter reads it; the CLIENT spec holds only graphics / music paths, none shared with the server.
     */
    static void configSplit(GameTestHelper h) {
        var server = net.neoforged.fml.config.ModConfigs.getConfigSet(net.neoforged.fml.config.ModConfig.Type.SERVER).stream().filter(c -> c.getModId().equals(Zuckerwars.MODID)).toList();
        var common = net.neoforged.fml.config.ModConfigs.getConfigSet(net.neoforged.fml.config.ModConfig.Type.COMMON).stream().filter(c -> c.getModId().equals(Zuckerwars.MODID)).toList();
        var startup = net.neoforged.fml.config.ModConfigs.getConfigSet(net.neoforged.fml.config.ModConfig.Type.STARTUP).stream().filter(c -> c.getModId().equals(Zuckerwars.MODID)).toList();
        h.assertTrue(common.isEmpty() && startup.isEmpty(), "no COMMON / STARTUP config may be registered: " + common.size() + " / " + startup.size());
        h.assertTrue(server.size() == 1 && server.get(0).getSpec() == ZuckerwarsConfig.SPEC && server.get(0).getFileName().endsWith("zuckerwars-server.toml"), "server config " + (server.isEmpty() ? "missing" : server.get(0).getFileName()));
        var spec = ZuckerwarsConfig.SPEC.getSpec();
        for (var v : ZuckerwarsConfig.allValues()) h.assertTrue(spec.contains(v.getPath()), "gameplay value outside the SERVER spec: " + v.getPath());
        for (String path : List.of("difficulty.preset", "difficulty.spawn_after_dragon", "grand_admiral.p1_hp", "grand_admiral.p2_melee_min", "grand_admiral.p3_ranged_max",
                "grand_admiral.attack_speed", "grand_admiral.cruise_speed", "grand_admiral.max_fly_speed", "grand_admiral.flight_accel_curve", "grand_admiral.flight_accel_seconds",
                "propulsion_device.boost_capacity_seconds", "propulsion_device.empty_cooldown_seconds", "propulsion_device.max_boost_speed", "propulsion_device.boost_accel_curve",
                "propulsion_device.boost_accel_seconds", "scu_beacon.tier6_emerald_bonus", "emp.base_damage", "scu_portal.height_above_beacon", "scu_dimension.main_island_surface_y", "scu_beacon.radius_5_layers", "scu_beacon.effect_interval_ticks", "scu_beacon.effect_duration_ticks"))
            h.assertTrue(spec.contains(List.of(path.split("\\."))), "SERVER spec misses " + path);
        for (var v : com.noctra.zuckerwars.config.ZuckerwarsClientConfig.allValues()) {
            String section = v.getPath().get(0);
            h.assertTrue(section.equals("graphics") || section.equals("grand_admiral_music") || section.equals("propulsion_visuals"), "CLIENT value is not display / audio: " + v.getPath());
            h.assertTrue(!spec.contains(v.getPath()), "value in both configs: " + v.getPath());
        }
        h.assertTrue(!spec.contains(List.of("graphics")) && !spec.contains(List.of("grand_admiral_music")), "display / audio sections in the SERVER spec");
        // the getters read the loaded SERVER values (set, read, restore in one tick)
        h.assertTrue(ZuckerwarsConfig.SPEC.isLoaded(), "server config not loaded on the server");
        double as = ZuckerwarsConfig.ATTACK_SPEED.get(), pd = ZuckerwarsConfig.PD_MAX_SPEED.get(), r1 = ZuckerwarsConfig.SCU_RADIUS[0].get();
        try {
            ZuckerwarsConfig.ATTACK_SPEED.set(1.5);
            ZuckerwarsConfig.PD_MAX_SPEED.set(40.0);
            ZuckerwarsConfig.SCU_RADIUS[0].set(30.0);
            h.assertTrue(ZuckerwarsConfig.attackSpeed() == 1.5 && near(ZuckerwarsConfig.propulsionMaxBpt(), 2.0, 1e-9) && ZuckerwarsConfig.scuRadius(1) == 30.0, "getters must read the SERVER config");
        } finally {
            ZuckerwarsConfig.ATTACK_SPEED.set(as);
            ZuckerwarsConfig.PD_MAX_SPEED.set(pd);
            ZuckerwarsConfig.SCU_RADIUS[0].set(r1);
        }
        h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION >= 4 && ZuckerwarsConfig.applyLegacy(ZuckerwarsConfig.FLIGHT_CURVE, "s_curve") && ZuckerwarsConfig.FLIGHT_CURVE.get() == AccelerationCurve.S_CURVE, "legacy enum copy");
        ZuckerwarsConfig.FLIGHT_CURVE.set(ZuckerwarsConfig.DEF_FLIGHT_CURVE);
        h.assertTrue(!ZuckerwarsConfig.applyLegacy(ZuckerwarsConfig.ATTACK_SPEED, "fast") && ZuckerwarsConfig.attackSpeed() == as, "invalid legacy value skipped");
        h.succeed();
    }

    /** Item 5: jukebox song registered (length ~234.66 s, comparator 15), disc playable, 100 % Admiral drop. */
    static void discSong(GameTestHelper h) {
        var songs = h.getLevel().registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG);
        var song = songs.get(ModItems.MR_BLUE_SONG);
        h.assertTrue(song.isPresent(), "jukebox song zuckerwars:mr_blue missing");
        var s = song.get().value();
        h.assertTrue(near(s.lengthInSeconds(), 234.66, 0.01) && s.comparatorOutput() == 15, "song " + s.lengthInSeconds() + " / " + s.comparatorOutput());
        ItemStack disc = new ItemStack(ModItems.MUSIC_DISC_MR_BLUE.get());
        h.assertTrue(disc.has(DataComponents.JUKEBOX_PLAYABLE) && disc.getMaxStackSize() == 1, "disc components");
        ZuckerborgGrandAdmiral b = h.spawnWithNoFreeWill(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), new BlockPos(1, 1, 1));
        var key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "entities/zuckerborg_grand_admiral"));
        var table = h.getLevel().getServer().reloadableRegistries().getLootTable(key);
        for (int run = 0; run < 20; run++) {
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel())
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, b)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, b.position())
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, h.getLevel().damageSources().magic())
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY);
            List<ItemStack> drops = new ArrayList<>();
            table.getRandomItems(params, run, drops::add);
            h.assertTrue(drops.stream().filter(d -> d.is(ModItems.MUSIC_DISC_MR_BLUE.get())).count() == 1, "run " + run + ": disc drop " + drops);
        }
        b.discard();
        h.succeed();
    }

    /** Item 7: the SCU Beacon recipe (netherite corners, beacon cross) is loaded; block drops itself. */
    static void scuRecipe(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var key = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_beacon"));
        var recipe = server.getRecipeManager().byKey(key);
        h.assertTrue(recipe.isPresent(), "recipe zuckerwars:scu_beacon missing");
        var lootKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "blocks/scu_beacon"));
        h.assertTrue(ModBlocks.SCU_BEACON.get().getLootTable().isPresent() && ModBlocks.SCU_BEACON.get().getLootTable().get().equals(lootKey), "loot table key");
        h.assertTrue(ModBlocks.SCU_BEACON.get().defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE), "pickaxe-mineable");
        h.succeed();
    }

    /** Item 8: radius per layer count = 24 / 48 / 96 / 192 / 384 (config defaults = spec formula), interval / duration. */
    static void scuRadius(GameTestHelper h) {
        double[] want = {0, 24, 48, 96, 192, 384};
        for (int n = 0; n <= 5; n++) {
            h.assertTrue(ScuPyramid.radius(n) == want[n] && ScuPyramid.specRadius(n) == want[n], n + " layers -> " + ScuPyramid.radius(n));
        }
        h.assertTrue(ZuckerwarsConfig.scuInterval() == 80 && ZuckerwarsConfig.scuDuration() >= ZuckerwarsConfig.scuInterval() + 40, "interval / duration " + ZuckerwarsConfig.scuInterval() + " / " + ZuckerwarsConfig.scuDuration());
        for (int t = 1; t <= 6; t++) h.assertTrue(ZuckerwarsConfig.scuTierBonus(t) == 0, "tier " + t + " bonus " + ZuckerwarsConfig.scuTierBonus(t)); // update5: potency comes from the distance band
        h.assertTrue(ScuEffects.maxSelected(1) == 1 && ScuEffects.maxSelected(3) == 2 && ScuEffects.maxSelected(6) == 3, "selection limit by tier");
        h.succeed();
    }

    /** Item 7 menu: switching mode costs exactly 1 ingot and clears the effects; confirming costs 1; no ingot, no change. */
    static void scuModePayment(GameTestHelper h) {
        ScuBeaconBlockEntity be = new ScuBeaconBlockEntity(BlockPos.ZERO, ModBlocks.SCU_BEACON.get().defaultBlockState());
        SimpleContainer pay = new SimpleContainer(1);
        pay.setItem(0, new ItemStack(Items.NETHERITE_INGOT, 3));
        h.assertTrue(!be.suppression() && be.mask() == 0, "starts in Sanctuary");
        h.assertTrue(!be.trySetEffects(pay, 1) && pay.getItem(0).getCount() == 3, "no pyramid (tier 0): selection rejected, nothing paid");
        h.assertTrue(be.trySwitchMode(pay) && be.suppression() && be.mask() == 0 && pay.getItem(0).getCount() == 2, "switch costs 1: " + pay.getItem(0).getCount());
        h.assertTrue(be.trySwitchMode(pay) && !be.suppression() && pay.getItem(0).getCount() == 1, "switch back costs 1");
        pay.setItem(0, new ItemStack(Items.DIAMOND, 5));
        h.assertTrue(!be.trySwitchMode(pay) && !be.suppression() && pay.getItem(0).getCount() == 5, "only netherite pays");
        pay.setItem(0, ItemStack.EMPTY);
        h.assertTrue(!be.trySwitchMode(pay) && !be.suppression(), "empty slot: no switch");
        h.assertTrue(ScuEffects.valid(false, 0b1, 1) && !ScuEffects.valid(false, 0b100, 1) && !ScuEffects.valid(false, 0b11, 1) && ScuEffects.valid(false, 0b11, 3), "tier locks");
        h.succeed();
    }

    /** Item 7 suppression: never players, Zuckerborg / monsters only, amplifier scales with proximity. */
    static void scuSuppressionRules(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Zombie zombie = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.ZOMBIE, new BlockPos(1, 1, 1));
        Cow cow = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.COW, new BlockPos(1, 1, 1));
        ZuckerborgGrandAdmiral admiral = h.spawnWithNoFreeWill(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), new BlockPos(1, 1, 1));
        h.assertTrue(!ScuEffects.suppressionTarget(player), "players are never suppressed");
        h.assertTrue(ScuEffects.suppressionTarget(zombie) && ScuEffects.suppressionTarget(admiral) && !ScuEffects.suppressionTarget(cow), "targets");
        // update5: distance bands (5 layers: <=24 -> V ... 192-384 -> I); mining fatigue is uncapped
        ScuEffects.Entry fatigue = ScuEffects.SUPPRESSION.get(3);
        int close = ScuEffects.amplifierAt(fatigue, 6, 5, 0), mid = ScuEffects.amplifierAt(fatigue, 6, 5, 100), edge = ScuEffects.amplifierAt(fatigue, 6, 5, 384);
        h.assertTrue(close == 4 && mid == 1 && edge == 0, "band scaling " + close + " / " + mid + " / " + edge);
        h.assertTrue(ScuEffects.amplifierAt(ScuEffects.SUPPRESSION.get(1), 6, 5, 0) == 0, "glowing capped at I");
        h.assertTrue(ScuEffects.amplifierAt(ScuEffects.SANCTUARY.get(3), 6, 5, 0) == 3, "resistance capped at IV");
        zombie.discard(); cow.discard(); admiral.discard();
        h.succeed();
    }

    static void pyramid(GameTestHelper h, BlockPos beacon, int layers, Block block) {
        for (int n = 1; n <= layers; n++) {
            for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) h.setBlock(beacon.offset(dx, -n, dz), block);
        }
    }

    /** Map-backed BlockGetter for the pure pyramid scans (air everywhere else). */
    static final class FakeLevel implements net.minecraft.world.level.BlockGetter {
        final java.util.Map<BlockPos, BlockState> blocks = new java.util.HashMap<>();

        void set(BlockPos p, Block b) { blocks.put(p.immutable(), b.defaultBlockState()); }

        void pyramid(BlockPos beacon, int layers, Block block) {
            for (int n = 1; n <= layers; n++) for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) set(beacon.offset(dx, -n, dz), block);
        }

        @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinY() { return -64; }
    }

    /** Item 7: tier and layers, mixed bases use the lowest tier, every copper variant counts, 8-block beam clearance, live effects. */
    static void scuPyramid(GameTestHelper h) {
        FakeLevel f = new FakeLevel();
        BlockPos at = new BlockPos(0, 70, 0);
        f.pyramid(at, 5, Blocks.EMERALD_BLOCK);
        h.assertTrue(ScuPyramid.scan(f, at, -64).equals(new ScuPyramid.Result(5, 6)), "5-layer emerald: " + ScuPyramid.scan(f, at, -64));
        f.set(at.offset(2, -3, -1), Blocks.IRON_BLOCK);
        h.assertTrue(ScuPyramid.scan(f, at, -64).equals(new ScuPyramid.Result(5, 2)), "mixed -> lowest (iron): " + ScuPyramid.scan(f, at, -64));
        List<Block> coppers = Blocks.COPPER_BLOCK.asList();
        h.assertTrue(coppers.size() >= 8, "copper variants " + coppers.size());
        for (Block c : coppers) h.assertTrue(ScuPyramid.tierOf(c.defaultBlockState()) == 1, c + " should count as copper");
        int i = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) f.set(at.offset(dx, -1, dz), coppers.get(i++ % coppers.size()));
        h.assertTrue(ScuPyramid.scan(f, at, -64).equals(new ScuPyramid.Result(5, 1)), "copper variants layer: " + ScuPyramid.scan(f, at, -64));
        f.set(at.offset(-2, -2, 2), Blocks.STONE);
        h.assertTrue(ScuPyramid.scan(f, at, -64).equals(new ScuPyramid.Result(1, 1)), "gap in layer 2 -> 1 layer: " + ScuPyramid.scan(f, at, -64));
        f.set(at.offset(-1, -1, 0), Blocks.DIRT);
        h.assertTrue(ScuPyramid.scan(f, at, -64).equals(ScuPyramid.Result.NONE), "broken first layer -> none");
        h.assertTrue(ScuPyramid.scan(f, new BlockPos(0, -62, 0), -64).layers() == 0, "build floor respected");

        h.assertTrue(ScuPyramid.beamClear(f, at), "beam clear");
        f.set(at.above(8), Blocks.TINTED_GLASS);
        h.assertTrue(ScuPyramid.beamClear(f, at), "tinted glass lets the beam through");
        f.set(at.above(8), Blocks.STONE);
        h.assertTrue(!ScuPyramid.beamClear(f, at), "stone 8 blocks up blocks the beam");
        f.set(at.above(8), Blocks.AIR);
        f.set(at.above(9), Blocks.STONE);
        h.assertTrue(ScuPyramid.beamClear(f, at), "only 8 blocks are checked");

        // live: a small 1-layer iron pyramid in the test area (tier 2, radius 24), Suppression + Slowness on a zombie next to it
        ServerLevel sl = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2);
        BlockPos abs = h.absolutePos(rel);
        for (int y = 1; y <= 9; y++) h.setBlock(rel.above(y), Blocks.AIR);
        pyramid(h, rel, 1, Blocks.IRON_BLOCK);
        h.setBlock(rel, ModBlocks.SCU_BEACON.get());
        if (!(sl.getBlockEntity(abs) instanceof ScuBeaconBlockEntity be)) { h.fail("no SCU block entity"); return; }
        be.rescan(sl);
        h.assertTrue(be.layers() == 1 && be.tier() == 2 && be.beam() && be.active() && be.radius() == 24, "BE scan " + be.layers() + "/" + be.tier() + "/" + be.beam());
        SimpleContainer pay = new SimpleContainer(1);
        pay.setItem(0, new ItemStack(Items.NETHERITE_INGOT, 2));
        h.assertTrue(be.trySwitchMode(pay) && be.trySetEffects(pay, 0b1) && pay.getItem(0).isEmpty(), "suppression + slowness paid");
        Zombie z = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.ZOMBIE, rel.offset(0, 1, 3));
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(z.position());
        be.applyEffects(sl);
        double d = Math.sqrt(z.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(abs)));
        int want = ScuEffects.amplifierAt(ScuEffects.SUPPRESSION.get(0), 2, be.layers(), d);
        h.assertTrue(z.hasEffect(MobEffects.SLOWNESS) && z.getEffect(MobEffects.SLOWNESS).getAmplifier() == want, "zombie suppressed (distance " + (int) d + "): want amp " + want + ", has " + (z.hasEffect(MobEffects.SLOWNESS) ? z.getEffect(MobEffects.SLOWNESS).getAmplifier() : -1));
        h.assertTrue(z.getEffect(MobEffects.SLOWNESS).getDuration() >= ZuckerwarsConfig.scuInterval() + 40 - 1, "duration outlasts the interval (no flicker)");
        h.assertTrue(!p.hasEffect(MobEffects.SLOWNESS), "player not suppressed");
        z.discard();
        h.setBlock(rel, Blocks.AIR); // removal unregisters it (preRemoveSideEffects)
        h.assertTrue(!ScuBeaconRegistry.get(sl).contains(abs), "removed beacon still registered");
        pyramid(h, rel, 1, Blocks.AIR);
        h.succeed();
    }

    /** Item 7 targeting: the Admiral (Zuckerborg) acquires an active SCU Beacon via the registry; inactive ones are ignored. */
    static void scuAdmiralTarget(GameTestHelper h) {
        BlockPos rel = new BlockPos(2, 2, 2);
        ServerLevel sl = h.getLevel();
        BlockPos abs = h.absolutePos(rel);
        for (int y = 1; y <= 9; y++) h.setBlock(rel.above(y), Blocks.AIR);
        h.setBlock(rel, ModBlocks.SCU_BEACON.get());
        if (!(sl.getBlockEntity(abs) instanceof ScuBeaconBlockEntity be)) { h.fail("no SCU block entity"); return; }
        ScuBeaconRegistry.get(sl).add(abs);
        ZuckerborgGrandAdmiral b = h.spawnWithNoFreeWill(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), new BlockPos(2, 2, 6));
        be.rescan(sl);
        h.assertTrue(!abs.equals(b.findScuTarget()), "no pyramid: not a target");
        pyramid(h, rel, 1, Blocks.IRON_BLOCK);
        be.rescan(sl);
        BlockPos t = b.findScuTarget();
        h.assertTrue(abs.equals(t), "Admiral should target the SCU Beacon at " + abs + ", got " + t);
        h.assertTrue(be.saveWithoutMetadata(sl.registryAccess()).getBooleanOr("SCU", false), "SCU NBT tag");
        ScuBeaconRegistry.get(sl).remove(abs);
        h.assertTrue(!abs.equals(b.findScuTarget()), "unregistered beacon ignored");
        b.discard();
        h.setBlock(rel, Blocks.AIR);
        pyramid(h, rel, 1, Blocks.AIR);
        h.succeed();
    }

    /**
     * Item 7: the Admiral's idle SCU step (tickScuTarget, run from DORMANT) slams an active beacon in reach and breaks it after 30 ticks
     * (mobGriefing on); it drops itself. Driven step by step on a no-AI Admiral so other tests' mobs cannot start a mob fight.
     */
    static void scuAdmiralSmash(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2);
        BlockPos abs = h.absolutePos(rel);
        for (int y = 1; y <= 9; y++) h.setBlock(rel.above(y), Blocks.AIR);
        pyramid(h, rel, 1, Blocks.IRON_BLOCK);
        h.setBlock(rel, ModBlocks.SCU_BEACON.get());
        if (!(sl.getBlockEntity(abs) instanceof ScuBeaconBlockEntity be)) { h.fail("no SCU block entity"); return; }
        be.rescan(sl);
        ScuBeaconRegistry.get(sl).add(abs);
        ZuckerborgGrandAdmiral b = h.spawnWithNoFreeWill(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), new BlockPos(2, 3, 2));
        b.setState(AdmiralState.DORMANT);
        h.assertTrue(b.tickScuTarget() && abs.equals(b.scuTarget()), "idle Admiral should lock on to the beacon in reach: " + b.scuTarget());
        for (int i = 0; i < 40 && h.getBlockState(rel).is(ModBlocks.SCU_BEACON.get()); i++) b.tickScuTarget();
        boolean griefing = sl.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING);
        h.assertTrue(b.scuSlams == 1, "one slam: " + b.scuSlams);
        h.assertTrue(!griefing || !h.getBlockState(rel).is(ModBlocks.SCU_BEACON.get()), "beacon not destroyed with mobGriefing on");
        h.assertTrue(b.state == AdmiralState.RETURN_HOME && b.scuTarget() == null, "returns home after the smash: " + b.state);
        long drops = sl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(abs).inflate(3)).stream().filter(it -> it.getItem().is(ModItems.SCU_BEACON.get())).count();
        h.assertTrue(!griefing || drops == 1, "the broken beacon drops itself: " + drops);
        h.assertTrue(!ScuBeaconRegistry.get(sl).contains(abs) || !griefing, "broken beacon unregistered");
        for (var it : sl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(abs).inflate(4))) it.discard();
        b.discard();
        if (!griefing) { h.setBlock(rel, Blocks.AIR); }
        pyramid(h, rel, 1, Blocks.AIR);
        h.succeed();
    }
}
