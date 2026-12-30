package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.function.Consumer;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.network.MusicFalloff;
import com.noctra.zuckerwars.registry.ModDamageTypes;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * GameTests for the firm rules (run with ./gradlew runGameTestServer). Instances: data/zuckerwars/test_instance/*.json.
 */
public final class AdmiralGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, Zuckerwars.MODID);

    static {
        TEST_FUNCTIONS.register("damage_ranges", () -> AdmiralGameTests::damageRanges);
        TEST_FUNCTIONS.register("armor_penetration", () -> AdmiralGameTests::armorPenetration);
        TEST_FUNCTIONS.register("no_drown_no_ride", () -> AdmiralGameTests::noDrownNoRide);
        TEST_FUNCTIONS.register("phase3_transition", () -> AdmiralGameTests::phase3Transition);
        TEST_FUNCTIONS.register("music_falloff", () -> AdmiralGameTests::musicFalloff);
        TEST_FUNCTIONS.register("chunk_tickets", () -> AdmiralGameTests::chunkTickets);
        TEST_FUNCTIONS.register("passive_until_hit", () -> AdmiralGameTests::passiveUntilHit);
        TEST_FUNCTIONS.register("mob_damage_phase2", () -> AdmiralGameTests::mobDamagePhase2);
        TEST_FUNCTIONS.register("first_hit_reset", () -> AdmiralGameTests::firstHitReset);
        TEST_FUNCTIONS.register("portal_geometry", () -> AdmiralGameTests::portalGeometry);
        TEST_FUNCTIONS.register("sounds_registered", () -> AdmiralGameTests::soundsRegistered);
        TEST_FUNCTIONS.register("mob_fight", () -> AdmiralGameTests::mobFight);
        TEST_FUNCTIONS.register("hit_ticks", () -> AdmiralGameTests::hitTicks);
        TEST_FUNCTIONS.register("phase_change", () -> AdmiralGameTests::phaseChange);
        TEST_FUNCTIONS.register("death_sequence", () -> AdmiralGameTests::deathSequence);
        Update3GameTests.init();
        Update3bGameTests.init();
        Update4GameTests.init();
        Update5GameTests.init();
        Update6GameTests.init();
        Update7GameTests.init(); Update8GameTests.init(); Update9GameTests.init(); Update10GameTests.init(); Update11GameTests.init(); Update11bGameTests.init(); Update12GameTests.init(); Update13GameTests.init(); Update14GameTests.init(); Update15GameTests.init(); Update16GameTests.init(); Update17GameTests.init(); Update18GameTests.init(); Update19GameTests.init(); Update20GameTests.init(); Update21GameTests.init();
    }

    static ZuckerborgGrandAdmiral boss(GameTestHelper h) {
        return h.spawn(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), new BlockPos(0, 1, 0));
    }

    static Zombie armoredZombie(GameTestHelper h, BlockPos pos, int protection, int resistance) {
        Zombie z = h.spawnWithNoFreeWill(EntityTypes.ZOMBIE, pos);
        Holder<Enchantment> prot = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        if (protection > 0) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            ItemStack[] items = {new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_CHESTPLATE), new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_BOOTS)};
            for (int k = 0; k < 4; k++) {
                items[k].enchant(prot, protection);
                z.setItemSlot(slots[k], items[k]);
            }
        }
        if (resistance > 0) z.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 2000, resistance - 1));
        z.setHealth(z.getMaxHealth());
        return z;
    }

    /**
     * update2 item 11: rolls stay in the phase range on 0.5 steps (UPPER/LOWER halves), difficulty multipliers 0/0.75/1/1.25,
     * the damage types never scale with difficulty, and a naked player takes exactly roll x multiplier.
     */
    static void damageRanges(GameTestHelper h) {
        var rng = net.minecraft.util.RandomSource.create(42);
        double[][] ranges = {{6, 10}, {10, 14}, {14, 18}};
        for (int phase = 1; phase <= 3; phase++) {
            double lo = ranges[phase - 1][0], hi = ranges[phase - 1][1], mid = (lo + hi) / 2;
            for (int k = 0; k < 400; k++) {
                double f = AdmiralDamage.roll(phase, AdmiralDamage.Roll.FULL, rng);
                double u = AdmiralDamage.roll(phase, AdmiralDamage.Roll.UPPER, rng);
                double l = AdmiralDamage.roll(phase, AdmiralDamage.Roll.LOWER, rng);
                h.assertTrue(f >= lo && f <= hi && f * 2 == Math.rint(f * 2), "P" + phase + " full roll " + f);
                h.assertTrue(u >= mid && u <= hi, "P" + phase + " upper roll " + u);
                h.assertTrue(l >= lo && l <= mid, "P" + phase + " lower roll " + l);
            }
        }
        h.assertTrue(AdmiralDamage.difficultyMult(net.minecraft.world.Difficulty.EASY) == 0.75 && AdmiralDamage.difficultyMult(net.minecraft.world.Difficulty.NORMAL) == 1.0
            && AdmiralDamage.difficultyMult(net.minecraft.world.Difficulty.HARD) == 1.25 && AdmiralDamage.difficultyMult(net.minecraft.world.Difficulty.PEACEFUL) == 0, "difficulty multipliers");
        ZuckerborgGrandAdmiral b = boss(h);
        b.setNoAi(true);
        for (var key : new net.minecraft.resources.ResourceKey[] {ModDamageTypes.ZUCKERBORG_STRIKE, ModDamageTypes.ZUCKERBORG_LASER, ModDamageTypes.ZUCKERBORG_SHOCKWAVE}) {
            @SuppressWarnings("unchecked")
            var src = ModDamageTypes.source(b, (net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType>) key);
            h.assertTrue(!src.scalesWithDifficulty(), key + " scales with difficulty");
            h.assertTrue(!src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR), key + " still bypasses armor");
        }
        // A mock ServerPlayer cannot take real damage in 26.2 (null connection), so check the player scaling directly.
        var p = h.makeMockServerPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        double mult = AdmiralDamage.difficultyMult(h.getLevel().getDifficulty());
        h.assertTrue(Math.abs(AdmiralDamage.scaled(10.0, p) - 10.0 * mult) < 1.0E-4, "player scaled " + AdmiralDamage.scaled(10.0, p) + " expected " + (10.0 * mult));
        Zombie z = h.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(4, 1, 4));
        h.assertTrue(Math.abs(AdmiralDamage.scaled(10.0, z) - 50.0f) < 1e-4, "update7: mobs take 5x the raw roll, got " + AdmiralDamage.scaled(10.0, z));
        h.runAfterDelay(2, () -> {
            z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            z.setHealth(200f);
            z.invulnerableTime = 0;
            float before = z.getHealth();
            HitResolver.apply(b, h.getLevel(), z, ModDamageTypes.source(b, ModDamageTypes.ZUCKERBORG_STRIKE), z.position(), 0, 0, 10.0);
            float dealt = before - z.getHealth();
            double want = AdmiralDamage.afterArmor(10.0 * com.noctra.zuckerwars.config.ZuckerwarsConfig.mobDamageMultiplier(), z.getArmorValue(), z.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS), 0.4);
            h.assertTrue(Math.abs(dealt - want) < 0.01, "unarmoured zombie (natural armor " + z.getArmorValue() + ") took " + dealt + " expected " + want);
            h.succeed();
        });
    }

    /** update2 item 11: armor applies again; strike 40% penetration, laser 0% (D12 vs netherite: 6.93 / 3.55). */
    static void armorPenetration(GameTestHelper h) {
        h.assertTrue(Math.abs(AdmiralDamage.afterArmor(12, 20, 12, 0.4) - 6.93) < 0.01, "formula melee " + AdmiralDamage.afterArmor(12, 20, 12, 0.4));
        h.assertTrue(Math.abs(AdmiralDamage.afterArmor(12, 20, 12, 0.0) - 3.55) < 0.01, "formula laser " + AdmiralDamage.afterArmor(12, 20, 12, 0.0));
        ZuckerborgGrandAdmiral b = boss(h);
        b.setNoAi(true);
        Zombie zs = armoredZombie(h, new BlockPos(3, 1, 3), 0, 0);
        Zombie zl = armoredZombie(h, new BlockPos(6, 1, 3), 0, 0);
        // armor attributes refresh in the zombies' own tick: start once the fresh test chunk entity-ticks
        Update6GameTests.whenEntityTicking(h, zs.blockPosition(), 0, () -> {
        h.runAfterDelay(2, () -> {
            for (Zombie z : new Zombie[] {zs, zl}) {
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                ItemStack[] items = {new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_CHESTPLATE), new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_BOOTS)};
                for (int k = 0; k < 4; k++) z.setItemSlot(slots[k], items[k]);
            }
        });
        // the armor attribute follows the equipment on the zombies' own tick: wait until both wear it
        Update6GameTests.when(h, () -> zs.getArmorValue() >= 20 && zl.getArmorValue() >= 20, 0, () -> {
            boolean[] melee = {true, false};
            Zombie[] zz = {zs, zl};
            for (int k = 0; k < 2; k++) {
                Zombie z = zz[k];
                z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
                z.setHealth(200f);
                z.invulnerableTime = 0;
                double armor = z.getArmorValue(), tough = z.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS);
                var src = ModDamageTypes.source(b, melee[k] ? ModDamageTypes.ZUCKERBORG_STRIKE : ModDamageTypes.ZUCKERBORG_LASER);
                float before = z.getHealth();
                HitResolver.apply(b, h.getLevel(), z, src, z.position(), 0, 0, 12.0);
                double dealt = before - z.getHealth();
                double want = AdmiralDamage.afterArmor(12 * com.noctra.zuckerwars.config.ZuckerwarsConfig.mobDamageMultiplier(), armor, tough, melee[k] ? 0.4 : 0.0);
                h.assertTrue(Math.abs(dealt - want) < 0.02, (melee[k] ? "strike" : "laser") + " dealt " + dealt + " expected " + want + " (armor " + armor + ", toughness " + tough + ")");
                h.assertTrue(armor >= 20 && dealt < 11.5 * com.noctra.zuckerwars.config.ZuckerwarsConfig.mobDamageMultiplier(), (melee[k] ? "strike" : "laser") + " armor not applied (armor " + armor + ", dealt " + dealt + ")");
            }
            h.succeed();
        });
        });
    }

    /** Item 10: 100% inside 200, linear to 1% at 800, silent beyond 800. */
    static void musicFalloff(GameTestHelper h) {
        double[][] table = {{0, 1.0}, {200, 1.0}, {500, 0.505}, {650, 0.2575}, {800, 0.01}, {800.5, 0}, {1000, 0}};
        for (double[] row : table) {
            double v = MusicFalloff.volume(row[0]);
            h.assertTrue(Math.abs(v - row[1]) < 0.001, "volume at " + row[0] + " = " + v + " expected " + row[1]);
        }
        h.succeed();
    }

    /** Rule 5: 9 forced chunks (3x3) while alive, released on discard. */
    static void chunkTickets(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        h.runAfterDelay(5, () -> {
            h.assertTrue(b.tickets.count() == 9, "expected 9 tickets, got " + b.tickets.count());
            b.discard();
            h.assertTrue(b.tickets.count() == 0, "tickets not released on discard: " + b.tickets.count());
            h.succeed();
        });
    }

    /** Rules 3/6: with no player hit he has no target, no fight flag, no music and no boss bar viewers. */
    static void passiveUntilHit(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        h.runAfterDelay(120, () -> {
            h.assertTrue(!b.memory.fightActive, "fightActive set without a player hit");
            h.assertTrue(b.memory.currentTarget == null, "has a player target without a hit");
            h.assertTrue(!b.barShown(), "boss bar shown without a player hit");
            // other tests' zombies may be within 32 blocks, so a mob fight (rule 4) is allowed here; a player chase is not
            h.assertTrue(b.state != AdmiralState.ACQUIRE && b.state != AdmiralState.CHASE_TRAIL && b.state != AdmiralState.WAIT_OFFLINE
                && b.state != AdmiralState.SPAWN_INTRO, "unexpected state without a player hit: " + b.state);
            h.succeed();
        });
    }

    /** Decision 2026-12-11: mob damage hurts him and a lethal mob hit starts the phase change (no fight flag, no music). */
    static void mobDamagePhase2(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        Zombie z = h.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(6, 1, 6));
        h.runAfterDelay(95, () -> {
            float before = b.getHealth();
            b.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(z), 30f);
            h.assertTrue(b.getHealth() < before, "mob damage did not hurt him");
            b.invulnerableTime = 0;
            b.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(z), 10000f);
            h.assertTrue(b.isAlive() && b.state == AdmiralState.PHASE_CHANGE, "lethal mob damage did not start the phase change: " + b.state);
            h.assertTrue(!b.memory.fightActive, "mob damage set fightActive");
        });
        h.runAfterDelay(95 + 135, () -> {
            h.assertTrue(b.phase == 2 && b.getMaxHealth() == 500f, "not in phase 2 after a mob-triggered change: phase " + b.phase);
            h.assertTrue(!b.memory.fightActive && !b.barShown(), "fight started without a player");
            h.succeed();
        });
    }

    /** Decision 2026-12-11: the first player hit resets him to 500/500 phase 1 (hit negated) and starts the fight. */
    static void firstHitReset(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        h.runAfterDelay(95, () -> {
            b.hurtServer(h.getLevel(), h.getLevel().damageSources().magic(), 10000f); // non-player lethal -> phase change
        });
        h.runAfterDelay(95 + 135, () -> {
            h.assertTrue(b.phase == 2, "setup: expected phase 2, got " + b.phase);
            b.hurtServer(h.getLevel(), h.getLevel().damageSources().magic(), 100f);
            var p = (net.minecraft.server.level.ServerPlayer) h.makeMockServerPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            p.setPos(b.getX() + 2, b.getY(), b.getZ());
            boolean took = b.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 9f);
            h.assertTrue(!took, "the first player hit was not negated");
            h.assertTrue(b.phase == 1 && b.getMaxHealth() == 500f && b.getHealth() == 500f, "not reset to 500/500 phase 1: " + b.getHealth() + "/" + b.getMaxHealth() + " phase " + b.phase);
            h.assertTrue(b.memory.fightActive && p.getUUID().equals(b.memory.currentTarget), "fight not started by the first player hit");
            b.invulnerableTime = 0;
            boolean second = b.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 9f);
            h.assertTrue(b.getHealth() < 500f || !second, "the second player hit did nothing: " + b.getHealth());
            h.succeed();
        });
    }

    /** Item 2: 7x10 portal = 30 lapis + 40 portal blocks per side, synced 100-tick build, transport, never breaks block entities, cleanup. */
    static void portalGeometry(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos a = h.absolutePos(new BlockPos(1, 1, 2)), d = h.absolutePos(new BlockPos(1, 1, 9));
        var origin = new com.noctra.zuckerwars.world.portal.BossPortalManager.Side(level.dimension(), a, net.minecraft.core.Direction.Axis.X, 1);
        var dest = new com.noctra.zuckerwars.world.portal.BossPortalManager.Side(level.dimension(), d, net.minecraft.core.Direction.Axis.X, 1);
        var frame = new java.util.HashSet<>(origin.frameOrder());
        var interior = new java.util.HashSet<>(origin.interiorOrder());
        h.assertTrue(frame.size() == 30 && interior.size() == 40, "frame " + frame.size() + " interior " + interior.size());
        frame.retainAll(interior);
        h.assertTrue(frame.isEmpty(), "frame and interior overlap");
        BlockPos chestPos = dest.at(0, 3);
        level.setBlock(chestPos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        var mgr = com.noctra.zuckerwars.world.portal.BossPortalManager.get(level.getServer());
        var pair = mgr.create(level.getServer(), java.util.UUID.randomUUID(), origin, dest);
        mgr.start(pair);
        h.runAfterDelay(62, () -> {
            h.assertTrue(count(level, origin.frameOrder(), net.minecraft.world.level.block.Blocks.LAPIS_BLOCK) == 30, "origin frame not complete at tick 60");
            h.assertTrue(count(level, origin.interiorOrder(), com.noctra.zuckerwars.registry.ModBlocks.BOSS_PORTAL.get()) < 40, "interior finished too early");
        });
        h.runAfterDelay(104, () -> {
            h.assertTrue(pair.stage == com.noctra.zuckerwars.world.portal.BossPortalManager.Stage.READY, "not READY at 100: " + pair.stage);
            h.assertTrue(count(level, origin.frameOrder(), net.minecraft.world.level.block.Blocks.LAPIS_BLOCK) == 30, "origin frame");
            h.assertTrue(count(level, origin.interiorOrder(), com.noctra.zuckerwars.registry.ModBlocks.BOSS_PORTAL.get()) == 40, "origin interior");
            h.assertTrue(count(level, dest.frameOrder(), net.minecraft.world.level.block.Blocks.LAPIS_BLOCK) == 29, "dest frame (chest cell skipped)");
            h.assertTrue(count(level, dest.interiorOrder(), com.noctra.zuckerwars.registry.ModBlocks.BOSS_PORTAL.get()) == 40, "dest interior");
            h.assertTrue(level.getBlockState(chestPos).is(net.minecraft.world.level.block.Blocks.CHEST), "a block entity was replaced");
            Zombie z = h.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(4, 2, 2));
            z.teleportTo(origin.floorCentre().x, origin.floorCentre().y, origin.floorCentre().z);
            h.runAfterDelay(6, () -> {
                double dist = z.position().distanceTo(dest.arrival());
                h.assertTrue(dist < 3.0, "entity not transported (distance to arrival " + dist + ")");
                h.assertTrue(z.isOnPortalCooldown(), "no portal cooldown after transit");
                mgr.remove(level.getServer(), pair);
                h.assertTrue(count(level, origin.frameOrder(), net.minecraft.world.level.block.Blocks.LAPIS_BLOCK) == 0
                    && count(level, dest.interiorOrder(), com.noctra.zuckerwars.registry.ModBlocks.BOSS_PORTAL.get()) == 0, "cleanup left blocks");
                h.assertTrue(level.getBlockState(chestPos).is(net.minecraft.world.level.block.Blocks.CHEST), "cleanup removed the chest");
                level.setBlock(chestPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                h.succeed();
            });
        });
    }

    static int count(net.minecraft.server.level.ServerLevel level, java.util.List<BlockPos> cells, net.minecraft.world.level.block.Block block) {
        int n = 0;
        for (BlockPos p : cells) if (level.getBlockState(p).is(block)) n++;
        return n;
    }

    /** Item 12: cannot drown, never rides boats or minecarts. */
    static void noDrownNoRide(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        b.setNoAi(true);
        var boat = h.spawn(EntityTypes.OAK_BOAT, new BlockPos(3, 1, 0));
        var cart = h.spawn(EntityTypes.MINECART, new BlockPos(-3, 1, 0));
        h.runAfterDelay(2, () -> {
            h.assertTrue(b.canBreatheUnderwater(), "can drown");
            float hp = b.getHealth();
            h.assertTrue(!b.hurtServer(h.getLevel(), h.getLevel().damageSources().drown(), 50f) && b.getHealth() == hp, "took drowning damage");
            h.assertTrue(!b.startRiding(boat, true, false) && !b.startRiding(cart, true, false), "startRiding returned true");
            h.assertTrue(!b.isPassenger(), "is riding something");
            h.succeed();
        });
    }

    /** Item 4: a player's lethal P2 hit starts the 72 t transition (invulnerable), P3 = 500 HP; non-player lethal keeps 1 HP; regen +10 / 600 t. */
    static void phase3Transition(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        ZuckerborgGrandAdmiral m = h.spawn(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), new BlockPos(8, 1, 8));
        var p = (net.minecraft.server.level.ServerPlayer) h.makeMockServerPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.setPos(b.getX() + 2, b.getY(), b.getZ());
        h.runAfterDelay(95, () -> {
            for (ZuckerborgGrandAdmiral x : new ZuckerborgGrandAdmiral[] {b, m}) {
                x.memory.fightActive = true;
                x.phase = 2;
                x.setState(AdmiralState.HOVER);
                x.setHealth(5f);
                x.invulnerableTime = 0;
            }
            m.hurtServer(h.getLevel(), h.getLevel().damageSources().magic(), 100f);
            h.assertTrue(m.isAlive() && m.getHealth() == 1f && m.state != AdmiralState.PHASE3_TRANSITION, "non-player lethal in P2: " + m.getHealth() + " " + m.state + " alive=" + m.isAlive() + " removed=" + m.getRemovalReason() + " dead=" + m.isDeadOrDying());
            b.memory.recordAttack(p, 1, h.getLevel().getGameTime());
            b.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 100f);
            h.assertTrue(b.state == AdmiralState.PHASE3_TRANSITION, "player lethal in P2 did not start the transition: " + b.state);
        });
        h.runAfterDelay(95 + 20, () -> {
            b.invulnerableTime = 0;
            h.assertTrue(!b.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 50f), "hurt during the transition");
        });
        h.runAfterDelay(95 + 76, () -> {
            h.assertTrue(b.phase == 3 && b.getMaxHealth() == 500f && b.getHealth() == 500f, "P3 pool " + b.getHealth() + "/" + b.getMaxHealth() + " phase " + b.phase);
            h.assertTrue(b.state != AdmiralState.PHASE3_TRANSITION, "transition did not end");
            b.setHealth(400f);
            b.p3Start = h.getLevel().getGameTime() - 598;
        });
        h.runAfterDelay(95 + 80, () -> {
            h.assertTrue(Math.abs(b.getHealth() - 400f) < 0.01, "regen: " + b.getHealth()); // update7: no phase 3 regen on NORMAL by default
            h.succeed();
        });
    }

    /** Custom SFX events are registered and the music/hurt hooks use them. */
    static void soundsRegistered(GameTestHelper h) {
        var reg = h.getLevel().registryAccess().lookupOrThrow(Registries.SOUND_EVENT);
        for (String id : com.noctra.zuckerwars.registry.ModSounds.CUSTOM_SOUND_IDS) {
            h.assertTrue(reg.get(net.minecraft.resources.Identifier.fromNamespaceAndPath(Zuckerwars.MODID, id)).isPresent(), "sound event missing: " + id);
        }
        h.assertTrue(reg.get(net.minecraft.resources.Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "music.zuckerborg_grand_admiral")).isPresent(), "music event missing");
        h.succeed();
    }

    /** Rule 4: while no player has hit him he kills nearby mobs on his own and never starts the fight flag. */
    static void mobFight(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        Zombie z = h.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(4, 1, 0));
        h.succeedWhen(() -> {
            h.assertTrue(!b.memory.fightActive, "mob fight set fightActive");
            h.assertTrue(!z.isAlive() || z.getHealth() < z.getMaxHealth(), "zombie not attacked yet");
        });
    }

    /** Retime contract: resolve ticks equal offset + H + 2 for the combined clips (MOD_ARCHITECT_HANDOFF acceptance). */
    static void hitTicks(GameTestHelper h) {
        h.assertTrue(AttackDef.COMBO_A.resolveTick(0) == 22 + 9 + 2, "combo_a first hit tick " + AttackDef.COMBO_A.resolveTick(0));
        h.assertTrue(AttackDef.SLAM.resolveTick(0) == 20 + 30 + 2, "slam tick " + AttackDef.SLAM.resolveTick(0));
        h.assertTrue(AttackDef.LASER_FLYBY.resolveTick(0) == 24 + 2, "laser_attack tick " + AttackDef.LASER_FLYBY.resolveTick(0));
        h.assertTrue(AttackDef.JAB_LEFT.resolveTick(0) == 7 + 2, "jab tick " + AttackDef.JAB_LEFT.resolveTick(0));
        h.assertTrue(AttackDef.SWOOP.resolveTick(0) == 24 + 2 && AttackDef.CHARGE.resolveTick(0) == 20 + 2, "swoop/charge ticks");
        h.assertTrue(AttackDef.AERIAL_COMBO.resolveTick(0) == 20 + 8 + 2, "aerial combo tick " + AttackDef.AERIAL_COMBO.resolveTick(0));
        h.succeed();
    }

    /** Rule 2: phase 1 pool 500, then a separate 800 pool after the 130-tick phase change. */
    static void phaseChange(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        h.runAfterDelay(95, () -> {
            h.assertTrue(b.getMaxHealth() == 500f && b.phase == 1, "phase 1 pool is " + b.getMaxHealth());
            b.startPhaseChange();
        });
        h.runAfterDelay(95 + 135, () -> {
            h.assertTrue(b.phase == 2, "still phase " + b.phase);
            h.assertTrue(b.getMaxHealth() == 500f && b.getHealth() == 500f, "phase 2 pool " + b.getHealth() + "/" + b.getMaxHealth());
            h.succeed();
        });
    }

    /** Death: 96-tick sequence, then removed with its chunk tickets released (rule 5). */
    static void deathSequence(GameTestHelper h) {
        ZuckerborgGrandAdmiral b = boss(h);
        h.runAfterDelay(95, () -> b.hurtServer(h.getLevel(), h.getLevel().damageSources().genericKill(), 100000f));
        h.runAfterDelay(95 + 50, () -> h.assertTrue(b.isAlive() || !b.isRemoved(), "removed before the death sequence ended"));
        h.runAfterDelay(95 + 110, () -> {
            h.assertTrue(b.isRemoved(), "not removed after the death sequence");
            h.assertTrue(b.tickets.count() == 0, "tickets not released on death: " + b.tickets.count());
            var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, b.getBoundingBox().inflate(8));
            long beacons = drops.stream().filter(it -> it.getItem().is(Items.BEACON)).mapToInt(it -> it.getItem().getCount()).sum();
            long devices = drops.stream().filter(it -> it.getItem().is(com.noctra.zuckerwars.registry.ModItems.ZUCKERBORG_PROPULSION_DEVICE.get())).mapToInt(it -> it.getItem().getCount()).sum();
            long discs = drops.stream().filter(it -> it.getItem().is(com.noctra.zuckerwars.registry.ModItems.MUSIC_DISC_MR_BLUE.get())).mapToInt(it -> it.getItem().getCount()).sum();
            long cans = drops.stream().filter(it -> it.getItem().is(com.noctra.zuckerwars.registry.ModItems.WH1T3_M0N5T3R.get())).mapToInt(it -> it.getItem().getCount()).sum();
            long zcuBeacons = drops.stream().filter(it -> it.getItem().is(com.noctra.zuckerwars.registry.ModItems.ZCU_BEACON.get())).mapToInt(it -> it.getItem().getCount()).sum();
            long scuBeacons = drops.stream().filter(it -> it.getItem().is(com.noctra.zuckerwars.registry.ModItems.SCU_BEACON.get())).mapToInt(it -> it.getItem().getCount()).sum();
            h.assertTrue(beacons == 1 && devices == 1 && discs == 1 && cans == 1 && zcuBeacons == 1 && scuBeacons == 1, "expected exactly 1 beacon + 1 propulsion device + 1 Mr. Blue disc + 1 WH1T3 M0N5T3R (other stacks nearby may come from neighbouring tests), got " + drops.size() + " stacks, beacons " + beacons + ", devices " + devices + ", discs " + discs + ", cans " + cans);
            h.succeed();
        });
    }

    private AdmiralGameTests() {}
}
