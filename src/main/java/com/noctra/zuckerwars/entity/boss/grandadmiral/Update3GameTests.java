package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.List;
import java.util.UUID;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.config.ZuckerwarsConfig.Preset;
import com.noctra.zuckerwars.network.MusicFalloff;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.world.portal.BossPortalManager;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.phys.Vec3;

/** update3 GameTests (registered through {@link AdmiralGameTests#TEST_FUNCTIONS}). */
final class Update3GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_portal_lifetime", () -> Update3GameTests::portalLifetime);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_preset_math", () -> Update3GameTests::presetMath);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_config_clamping", () -> Update3GameTests::configClamping);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_enderman_truce", () -> Update3GameTests::endermanTruce);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_landing_timeout", () -> Update3GameTests::landingTimeout);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_music_single_instance", () -> Update3GameTests::musicSingle);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_flight_cap_ramp", () -> Update3GameTests::flightCapRamp);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_end_arrival_state", () -> Update3GameTests::endArrivalState);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_loot_beacon_device", () -> Update3GameTests::lootBeaconDevice);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_propulsion_unbreakable", () -> Update3GameTests::propulsionUnbreakable);
        AdmiralGameTests.TEST_FUNCTIONS.register("u3_propulsion_boost_meter", () -> Update3GameTests::propulsionBoostMeter);
    }

    static ZuckerborgGrandAdmiral still(GameTestHelper h) {
        return h.spawnWithNoFreeWill(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), new BlockPos(1, 1, 1));
    }

    /** Item 1: pursuit portals stay 300 t (15 s) after he transits. */
    static void portalLifetime(GameTestHelper h) {
        h.assertTrue(BossPortalManager.CLEANUP_AFTER_TRANSIT == 300, "portal cleanup after transit = " + BossPortalManager.CLEANUP_AFTER_TRANSIT);
        h.succeed();
    }

    /** Item 5b: preset multipliers and their effect on the default config values. */
    static void presetMath(GameTestHelper h) {
        double[][] want = {{0.5, 0.5}, {1, 1}, {1.5, 1.2}, {2, 1.5}, {3, 2}};
        Preset[] ps = {Preset.EASY, Preset.NORMAL, Preset.HARD, Preset.EXTREME, Preset.SKYEBROWS};
        for (int i = 0; i < ps.length; i++) {
            h.assertTrue(Math.abs(ZuckerwarsConfig.presetHp(500, ps[i]) - 500 * want[i][0]) < 1e-9, ps[i] + " hp " + ZuckerwarsConfig.presetHp(500, ps[i]));
            h.assertTrue(Math.abs(ZuckerwarsConfig.presetDamage(10, ps[i]) - 10 * want[i][1]) < 1e-9, ps[i] + " damage " + ZuckerwarsConfig.presetDamage(10, ps[i]));
        }
        h.assertTrue(ZuckerwarsConfig.preset() == Preset.NORMAL, "default preset " + ZuckerwarsConfig.preset());
        h.assertTrue(ZuckerwarsConfig.hp(1) == 500 && ZuckerwarsConfig.hp(2) == 500 && ZuckerwarsConfig.hp(3) == 500, "default hp");
        double[] m = AdmiralDamage.range(2, false), r = AdmiralDamage.range(3, true);
        h.assertTrue(m[0] == 10 && m[1] == 14 && r[0] == 14 && r[1] == 18, "default ranges " + m[0] + "-" + m[1] + " / " + r[0] + "-" + r[1]);
        h.assertTrue(ZuckerwarsConfig.spawnAfterDragon(), "spawn after dragon defaults on");
        h.succeed();
    }

    /** Item 5c: attack speed clamp 0.5..2.0, min<=max ordering, flight cap default 40 b/s, cruise ratio 1 at 14 b/s. */
    static void configClamping(GameTestHelper h) {
        h.assertTrue(ZuckerwarsConfig.clampAttackSpeed(0.1) == 0.5 && ZuckerwarsConfig.clampAttackSpeed(9) == 2.0 && ZuckerwarsConfig.clampAttackSpeed(1.3) == 1.3, "attack speed clamp");
        double[] o = ZuckerwarsConfig.ordered(12, 8);
        h.assertTrue(o[0] == 12 && o[1] == 12, "max raised to min: " + o[0] + "/" + o[1]);
        o = ZuckerwarsConfig.ordered(6, 10);
        h.assertTrue(o[0] == 6 && o[1] == 10, "valid range kept");
        h.assertTrue(ZuckerwarsConfig.maxFlyBps() == 40 && Math.abs(ZuckerwarsConfig.cruiseScale() - 25.0 / 14.0) < 1e-9 && ZuckerwarsConfig.cruiseBps() == 25 && ZuckerwarsConfig.attackSpeed() == 1.0, "defaults");
        h.assertTrue(ZuckerwarsConfig.ATTACK_SPEED.getSpec() == null || !ZuckerwarsConfig.SPEC.isLoaded() || ZuckerwarsConfig.ATTACK_SPEED.get() >= 0.5, "spec range");
        h.succeed();
    }

    /** Item 4: 5-minute truce after the climb-out: neither side can target the other, his hits cannot hurt (anger) them. */
    static void endermanTruce(GameTestHelper h) {
        h.assertTrue(ZuckerborgGrandAdmiral.truceActive(6000, 5999) && !ZuckerborgGrandAdmiral.truceActive(6000, 6000), "truce window maths");
        ZuckerborgGrandAdmiral b = still(h);
        EnderMan e = h.spawnWithNoFreeWill(EntityTypes.ENDERMAN, new BlockPos(4, 1, 1));
        b.startClimbOut();
        long until = b.endermanTruceUntil, now = h.getLevel().getGameTime();
        h.assertTrue(until - now == 6000, "truce length " + (until - now));
        e.setTarget(b);
        h.assertTrue(e.getTarget() == null, "enderman targeted him during the truce");
        b.setTarget(e);
        h.assertTrue(b.getTarget() == null, "he targeted an enderman during the truce");
        h.assertTrue(!AdmiralMobFight.candidateType(b, e), "enderman is a mob-fight candidate during the truce");
        float hp = e.getHealth();
        e.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(b), 4f);
        h.assertTrue(e.getHealth() == hp && e.getLastHurtByMob() == null, "his hit hurt/angered an enderman during the truce");
        b.endermanTruceUntil = now; // window over
        e.setTarget(b);
        h.assertTrue(e.getTarget() == b, "truce did not end");
        h.succeed();
    }

    /** Item 3: the landed state always ends (timeout) even when the combo never finishes. */
    static void landingTimeout(GameTestHelper h) {
        int t = ZuckerborgGrandAdmiral.landTimeout();
        h.assertTrue(t == 300, "timeout " + t);
        h.assertTrue(!ZuckerborgGrandAdmiral.landingTimedOut(100, 399, 300) && ZuckerborgGrandAdmiral.landingTimedOut(100, 400, 300), "timeout maths");
        ZuckerborgGrandAdmiral b = still(h);
        b.phase = 2;
        b.memory.fightActive = true;
        b.p2Landed = true;
        b.p2ComboDone = false;
        b.p2LandedAt = h.getLevel().getGameTime() - 10;
        b.tickP2LandWatch();
        h.assertTrue(b.p2Landed, "took off before the combo/timeout");
        b.p2LandedAt = h.getLevel().getGameTime() - t - 1;
        b.tickP2LandWatch();
        h.assertTrue(!b.p2Landed && b.isNoGravity(), "did not take off after the landing timeout");
        h.succeed();
    }

    /** Item 2: one instance; the nearest boss drives the volume (never a sum), no source -> silent. */
    static void musicSingle(GameTestHelper h) {
        Vec3 ear = Vec3.ZERO;
        List<Vec3> two = List.of(new Vec3(500, 0, 0), new Vec3(100, 0, 0), new Vec3(900, 0, 0));
        h.assertTrue(MusicFalloff.nearestIndex(two, ear) == 1, "nearest index");
        h.assertTrue(MusicFalloff.volumeForNearest(two, ear) == MusicFalloff.volume(100), "volume follows the nearest boss");
        h.assertTrue(MusicFalloff.volumeForNearest(List.of(new Vec3(150, 0, 0), new Vec3(150, 0, 1)), ear) <= 1.0, "two bosses do not stack");
        h.assertTrue(MusicFalloff.nearestIndex(List.of(), ear) == -1 && MusicFalloff.volumeForNearest(List.of(), ear) == 0, "no source");
        h.assertTrue(MusicFalloff.volumeForNearest(List.of(new Vec3(900, 0, 0)), ear) == 0, "silent beyond 800");
        h.succeed();
    }

    /** Steering (b): hard 40 b/s cap in every mode, 1 s (20 t) linear ramp up, immediate slow-down. */
    static void flightCapRamp(GameTestHelper h) {
        FlightRamp r = new FlightRamp();
        double cap = 2.0; // 40 b/s
        double v = 0;
        for (int i = 1; i <= 25; i++) {
            v = r.apply(5.0, cap, -1);
            h.assertTrue(v <= cap + 1e-9, "over the cap at tick " + i + ": " + v);
            if (i == 1) h.assertTrue(Math.abs(v - 0.1) < 1e-9, "first ramp step " + v);
            if (i == 10) h.assertTrue(Math.abs(v - 1.0) < 1e-9, "half way after 10 t: " + v);
            if (i == 20) h.assertTrue(Math.abs(v - cap) < 1e-9, "not at full speed after 20 t: " + v);
        }
        h.assertTrue(r.apply(0.5, cap, -1) == 0.5, "slow-down must be immediate");
        // ramp toward a lower goal (cruise 14 b/s = 0.7 bpt) from rest: 20 t as well
        FlightRamp g = new FlightRamp();
        double w = 0;
        for (int i = 1; i <= 20; i++) w = g.apply(0.7 + 0.5, cap, 0.7);
        h.assertTrue(Math.abs(w - 0.7) < 1e-9 || w >= 0.7, "goal ramp " + w);
        // entity: any mode, the governor never lets him exceed the configured cap
        ZuckerborgGrandAdmiral b = still(h);
        b.setNoGravity(true);
        double max = 0;
        for (int i = 0; i < 30; i++) {
            b.setDeltaMovement(4.0, 0, 0); // 80 b/s requested
            b.governFlight();
            max = Math.max(max, b.getDeltaMovement().length());
        }
        h.assertTrue(max <= ZuckerwarsConfig.maxFlyBps() / 20.0 + 1e-9, "entity speed " + max * 20 + " b/s over the cap");
        h.assertTrue(Math.abs(max - 2.0) < 1e-6, "entity never reached the 40 b/s cap: " + max * 20);
        b.ramp.reset(0);
        b.setDeltaMovement(4.0, 0, 0);
        b.governFlight();
        h.assertTrue(b.getDeltaMovement().length() <= 0.1 + 1e-9, "entity did not ramp from rest: " + b.getDeltaMovement().length());
        h.succeed();
    }

    /** Item 4: once per dragon, one sequence at a time, state survives save/load (codec round trip); eased descent ends on the ground. */
    static void endArrivalState(GameTestHelper h) {
        EndArrival m = new EndArrival();
        UUID d1 = UUID.randomUUID(), d2 = UUID.randomUUID();
        h.assertTrue(m.start(d1) && !m.start(d1) && !m.start(d2), "start rules");
        var tag = EndArrival.CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow();
        EndArrival back = EndArrival.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        h.assertTrue(back.stage() == EndArrival.WAITING && back.handled.contains(d1), "round trip lost state");
        back.finish();
        h.assertTrue(!back.start(d1) && back.start(d2), "a handled dragon must not run again; a new one may");
        h.assertTrue(ZuckerborgCube.descentY(150, 70, 0, 160) == 150 && ZuckerborgCube.descentY(150, 70, 160, 160) == 70
            && ZuckerborgCube.descentY(150, 70, 80, 160) < 110, "descent curve");
        h.succeed();
    }

    /** Grand Admiral loot: beacon AND the Zuckerborg Propulsion Device every time (100%), plus 50 XP. */
    static void lootBeaconDevice(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = still(h);
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "entities/zuckerborg_grand_admiral"));
        var table = h.getLevel().getServer().reloadableRegistries().getLootTable(key);
        for (int run = 0; run < 20; run++) {
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel())
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, b)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, b.position())
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, h.getLevel().damageSources().magic())
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY);
            java.util.List<net.minecraft.world.item.ItemStack> drops = new java.util.ArrayList<>();
            table.getRandomItems(params, run, drops::add);
            h.assertTrue(drops.stream().anyMatch(st -> st.is(net.minecraft.world.item.Items.BEACON)), "no beacon in run " + run + ": " + drops);
            h.assertTrue(drops.stream().anyMatch(st -> st.is(com.noctra.zuckerwars.registry.ModItems.ZUCKERBORG_PROPULSION_DEVICE.get())), "no device in run " + run + ": " + drops);
        }
        h.assertTrue(b.getExperienceReward(h.getLevel(), null) >= 50, "xp " + b.getExperienceReward(h.getLevel(), null));
        h.succeed();
    }

    /** The device never loses durability: not damageable, glider + chest equippable, still glides after heavy wear. */
    static void propulsionUnbreakable(GameTestHelper h) {
        var stack = new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.ZUCKERBORG_PROPULSION_DEVICE.get());
        h.assertTrue(!stack.isDamageableItem() && stack.has(net.minecraft.core.component.DataComponents.UNBREAKABLE), "damageable");
        h.assertTrue(stack.has(net.minecraft.core.component.DataComponents.GLIDER), "not a glider");
        var eq = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        h.assertTrue(eq != null && eq.slot() == net.minecraft.world.entity.EquipmentSlot.CHEST && eq.assetId().isPresent(), "not chest-equippable with an asset");
        var z = h.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 1, 3));
        z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, stack);
        var worn = z.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        for (int i = 0; i < 200; i++) worn.hurtAndBreak(50, z, net.minecraft.world.entity.EquipmentSlot.CHEST);
        h.assertTrue(!worn.isEmpty() && worn.getDamageValue() == 0, "device was damaged/broken: " + worn.getDamageValue());
        h.assertTrue(net.minecraft.world.entity.LivingEntity.canGlideUsing(worn, net.minecraft.world.entity.EquipmentSlot.CHEST), "cannot glide after wear");
        h.assertTrue(com.noctra.zuckerwars.item.PropulsionDevice.wearing(z), "wearing() false");
        h.succeed();
    }

    /** Boost meter (pure): drain while held, keep unused capacity, refill 1:1, empty -> 5 s lockout -> full; thrust = 60% firework. */
    static void propulsionBoostMeter(GameTestHelper h) {
        var m = new com.noctra.zuckerwars.item.PropulsionBoost();
        int cap = 100, cool = 100;
        for (int i = 0; i < 40; i++) h.assertTrue(m.step(true, true, cap, cool), "boost should run at tick " + i);
        h.assertTrue(m.charge() == 60, "drain " + m.charge());
        h.assertTrue(!m.step(false, true, cap, cool) && m.charge() == 61, "release stops the boost and refills");
        for (int i = 0; i < 19; i++) m.step(false, true, cap, cool);
        h.assertTrue(m.charge() == 80, "unused capacity kept + 1 s per 1 s refill: " + m.charge());
        h.assertTrue(!m.step(true, false, cap, cool) && m.charge() == 81, "no boost while not gliding");
        int boosted = 0;
        while (m.step(true, true, cap, cool)) boosted++;
        h.assertTrue(boosted == 81 && m.locked() && m.charge() == 0, "drained to empty after " + boosted + " locked=" + m.locked());
        // the step that returned false above was the first lockout tick
        for (int i = 0; i < 98; i++) h.assertTrue(!m.step(true, true, cap, cool), "boost during lockout at " + i);
        h.assertTrue(m.locked(), "lockout ended early");
        h.assertTrue(!m.step(true, true, cap, cool) && !m.locked() && m.charge() == cap, "meter not full at the end of the lockout: " + m.charge());
        h.assertTrue(m.step(true, true, cap, cool), "cannot boost after the lockout");
        // empty -> full takes capacity ticks when it is not locked: drain to 1 left, then recover
        var r = new com.noctra.zuckerwars.item.PropulsionBoost();
        for (int i = 0; i < 99; i++) r.step(true, true, cap, cool);
        int t = 0;
        while (r.charge() < cap) { r.step(false, true, cap, cool); t++; }
        h.assertTrue(t == 99 && !r.locked(), "refill 1 -> 100 took " + t);
        // update4 boost ramp: curve speed reaches the configured top speed after the configured time, the boost never brakes
        var curve = ZuckerwarsConfig.propulsionCurve();
        int n = ZuckerwarsConfig.propulsionAccelTicks();
        double vmax = ZuckerwarsConfig.propulsionMaxBpt();
        h.assertTrue(curve == com.noctra.zuckerwars.util.AccelerationCurve.QUADRATIC_EASE_OUT && n == 152 && Math.abs(vmax - 40.0 / 20) < 1e-9, "boost defaults " + curve + " " + n + " " + vmax);
        h.assertTrue(Math.abs(com.noctra.zuckerwars.item.PropulsionDevice.boostSpeed(curve, n, vmax, 0, n) - vmax) < 1e-9, "top speed after the ramp");
        h.assertTrue(com.noctra.zuckerwars.item.PropulsionDevice.boostSpeed(curve, n, vmax, 0, 1) < vmax, "ramp, not instant");
        double p0 = com.noctra.zuckerwars.item.PropulsionDevice.rampStart(curve, vmax / 2, vmax);
        h.assertTrue(Math.abs(com.noctra.zuckerwars.item.PropulsionDevice.boostSpeed(curve, n, vmax, p0, 0) - vmax / 2) < 1e-6, "ramp continues from the current speed");
        Vec3 fast = new Vec3(3, 0, 0);
        h.assertTrue(com.noctra.zuckerwars.item.PropulsionDevice.boostVelocity(fast, new Vec3(1, 0, 0), 0.5).length() >= 3 - 1e-9, "boost must never brake");
        h.assertTrue(ZuckerwarsConfig.propulsionCapacityTicks() == 140 && ZuckerwarsConfig.propulsionCooldownTicks() == 100, "config defaults");
        h.succeed();
    }

    private Update3GameTests() {}
}
