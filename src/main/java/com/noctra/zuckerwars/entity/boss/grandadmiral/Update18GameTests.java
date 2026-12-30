package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.effect.MonsterRush;
import com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.item.ChromaticArmor;
import com.noctra.zuckerwars.item.RotaryArrowMinigunItem;
import com.noctra.zuckerwars.registry.ModEffects;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.Vec3;

/** Update 18 GameTests. */
final class Update18GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u18_minigun_redstone", () -> Update18GameTests::minigun);
        AdmiralGameTests.TEST_FUNCTIONS.register("u18_airship_autopilot", () -> Update18GameTests::autopilot);
        AdmiralGameTests.TEST_FUNCTIONS.register("u18_boots_airship_deck", () -> Update18GameTests::boots);
        AdmiralGameTests.TEST_FUNCTIONS.register("u18_leggings_triple_tap", () -> Update18GameTests::leggings);
        AdmiralGameTests.TEST_FUNCTIONS.register("u18_end_city_loot_config", () -> Update18GameTests::loot);
    }

    static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        return p;
    }

    static void remove(ServerLevel sl, ServerPlayer p) {
        sl.getServer().getPlayerList().remove(p);
        p.discard();
    }

    static AirshipEntity ship(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        AirshipEntity s = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        s.snapTo(p.getX() + 0.5, 150, p.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(s);
        s.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 64));
        return s;
    }

    static int count(ServerPlayer p, net.minecraft.world.item.Item item) { return Update17GameTests.count(p, item); }

    static void minigun(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ServerPlayer p = player(h);
        try {
            ItemStack gun = new ItemStack(ModItems.ROTARY_ARROW_MINIGUN.get());
            RotaryArrowMinigunItem mg = (RotaryArrowMinigunItem) gun.getItem();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            p.getInventory().setItem(2, new ItemStack(Items.ARROW, 64));
            p.getInventory().setItem(3, new ItemStack(Items.COAL, 10));
            h.assertTrue(!mg.fireOne(sl, p, gun, InteractionHand.MAIN_HAND), "coal alone cannot fuel the minigun");
            h.assertTrue(count(p, Items.ARROW) == 64 && count(p, Items.COAL) == 10, "failed shot consumes nothing");

            p.getInventory().setItem(4, new ItemStack(Items.REDSTONE, 2));
            for (int i = 0; i < 20; i++) {
                h.assertTrue(mg.fireOne(sl, p, gun, InteractionHand.MAIN_HAND), "shot " + (i + 1) + " fires");
                int expected = i < 10 ? 1 : 0;
                h.assertTrue(count(p, Items.REDSTONE) == expected, "redstone after shot " + (i + 1) + ": " + count(p, Items.REDSTONE));
            }
            h.assertTrue(count(p, Items.ARROW) == 44, "20 arrows consumed");
            h.assertTrue(!mg.fireOne(sl, p, gun, InteractionHand.MAIN_HAND), "stops without redstone");
            h.assertTrue(count(p, Items.ARROW) == 44 && count(p, Items.COAL) == 10, "no extra arrows or coal consumed");

            int old = ZuckerwarsConfig.MG_REDSTONE.get();
            try {
                ZuckerwarsConfig.MG_REDSTONE.set(4);
                ItemStack g2 = new ItemStack(ModItems.ROTARY_ARROW_MINIGUN.get());
                p.setItemInHand(InteractionHand.MAIN_HAND, g2);
                p.getInventory().setItem(4, new ItemStack(Items.REDSTONE, 3));
                for (int i = 0; i < 9; i++) mg.fireOne(sl, p, g2, InteractionHand.MAIN_HAND);
                h.assertTrue(count(p, Items.REDSTONE) == 0, "configured 4 shots per redstone dust");
            } finally {
                ZuckerwarsConfig.MG_REDSTONE.set(old);
            }
            h.assertTrue(ZuckerwarsConfig.minigunShotsPerRedstoneDust() == 10, "default 10 shots per redstone dust");
            h.assertTrue(ModSoundsHolder.registered(), "custom minigun sound registered");
        } finally {
            remove(sl, p);
        }
        h.succeed();
    }

    static final class ModSoundsHolder {
        static boolean registered() { return com.noctra.zuckerwars.registry.ModSounds.ROTARY_ARROW_MINIGUN_SHOOT.isBound(); }
    }

    static void autopilot(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity s = ship(h);
        Zombie z = null;
        try {
            h.assertTrue(Math.abs(s.getAutopilotSpeed() - ZuckerwarsConfig.DEF_AIRSHIP_AUTOPILOT_SPEED) < 1e-6, "default forward speed " + ZuckerwarsConfig.DEF_AIRSHIP_AUTOPILOT_SPEED + " b/s, got " + s.getAutopilotSpeed());

            // Migration preserves customized values and changes only the old default.
            double oldSpeed = ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.get();
            int oldVersion = ZuckerwarsConfig.VERSION.get();
            try {
                ZuckerwarsConfig.VERSION.set(20);
                ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.set(7.0);
                ZuckerwarsConfig.migrateForTest();
                h.assertTrue(ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.get() == ZuckerwarsConfig.DEF_AIRSHIP_AUTOPILOT_SPEED && ZuckerwarsConfig.VERSION.get() == ZuckerwarsConfig.CONFIG_VERSION, "old default migrates to 4");
                ZuckerwarsConfig.VERSION.set(20);
                ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.set(9.0);
                ZuckerwarsConfig.migrateForTest();
                h.assertTrue(ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.get() == 9.0, "custom speed preserved");
            } finally {
                ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.set(oldSpeed);
                ZuckerwarsConfig.VERSION.set(oldVersion);
            }

            s.setYRot(170f);
            int dx = Mth.floor(s.getX()) + 48, dz = Mth.floor(s.getZ()) - 64;
            s.setDestination(dx, dz);
            s.setAutopilotTargeting(true);
            s.setAutopilot(true);

            // A nearby hostile must not divert a ship that is travelling to a destination.
            z = new Zombie(sl);
            z.snapTo(s.getX() - 8, s.getY(), s.getZ() + 8, 0f, 0f);
            z.setNoAi(true);
            z.setNoGravity(true);
            sl.addFreshEntity(z);

            double prev = Math.hypot(dx - s.getX(), dz - s.getZ());
            double maxSpeed = 0, totalTurn = 0;
            int arrived = -1;
            for (int t = 0; t < 1600; t++) {
                Vec3 before = s.position();
                float yaw = s.getYRot();
                s.tick();
                double d = Math.hypot(dx - s.getX(), dz - s.getZ());
                maxSpeed = Math.max(maxSpeed, Math.hypot(s.getX() - before.x, s.getZ() - before.z) * 20.0);
                totalTurn += Math.abs(Mth.wrapDegrees(s.getYRot() - yaw));
                if (d <= 2.5) { arrived = t; break; }
                prev = d;
            }
            System.out.println("[u18_autopilot] arrived=" + arrived + " maxSpeed=" + maxSpeed + " totalTurn=" + totalTurn + " lastDist=" + prev);
            h.assertTrue(arrived >= 0, "autopilot reaches off-axis destination");
            h.assertTrue(Math.abs(maxSpeed - ZuckerwarsConfig.DEF_AIRSHIP_AUTOPILOT_SPEED) < 0.05, "autopilot cruises at 4 b/s, max=" + maxSpeed);
            h.assertTrue(totalTurn < 360.0, "autopilot does not spin in circles, turned " + totalTurn);
            for (int t = 0; t < 40; t++) s.tick();
            h.assertTrue(Math.hypot(dx - s.getX(), dz - s.getZ()) <= 2.5, "stays at destination");
            z.discard();
            z = null;

            // Close destination behind the ship: the old controller orbited nearby waypoints.
            s.setAutopilotTargeting(false);
            Vec3 bow = s.getBowForwardWorld();
            int bx = (int) Math.round(s.getX() - bow.x * 8 + bow.z * 3);
            int bz = (int) Math.round(s.getZ() - bow.z * 8 - bow.x * 3);
            s.setDestination(bx, bz);
            boolean second = false;
            for (int t = 0; t < 1200; t++) {
                s.tick();
                if (Math.hypot(bx - s.getX(), bz - s.getZ()) <= 2.5) { second = true; break; }
            }
            h.assertTrue(second, "autopilot reaches a close destination behind the ship");
        } finally {
            if (z != null) z.discard();
            s.discard();
        }
        h.succeed();
    }

    static void boots(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity s = ship(h);
        ServerPlayer p = player(h);
        try {
            s.setYRot(35f);
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get()));
            p.getInventory().setItem(5, new ItemStack(Items.REDSTONE, 4));
            ChromaticArmor.State st = ChromaticArmor.state(p);

            for (double deck : new double[] {AirshipDeckPhysics.UPPER_DECK_Y, AirshipDeckPhysics.LOWER_DECK_1_Y, AirshipDeckPhysics.LOWER_DECK_2_Y}) {
                Vec3 at = s.localToWorld(new Vec3(0, deck, 12));
                p.setPos(at.x, at.y, at.z);
                h.assertTrue(AirshipDeckPhysics.blocksRocketBoots(p), "detects deck at " + deck);
                ChromaticArmor.onInput(p, 128 | 64 | 16);
                ChromaticArmor.tick(p);
                h.assertTrue(!st.flying && !st.boosting, "boots cannot activate on deck " + deck);
                // Even a stale server flight state must be cancelled on the deck.
                st.flying = true;
                st.boostHeld = true;
                st.boostHeldAt = sl.getGameTime();
                ChromaticArmor.tick(p);
                h.assertTrue(!st.flying && !st.boosting, "existing flight and boost stop on deck " + deck);
            }
            h.assertTrue(count(p, Items.REDSTONE) == 4, "no boost redstone consumed on deck");

            Vec3 jump = s.localToWorld(new Vec3(0, AirshipDeckPhysics.UPPER_DECK_Y + 1.1, 12));
            p.setPos(jump.x, jump.y, jump.z);
            ChromaticArmor.onInput(p, 128);
            h.assertTrue(!st.flying, "jumping above the deck does not bypass the restriction");

            Vec3 away = s.localToWorld(new Vec3(25, 12, 0));
            p.setPos(away.x, away.y, away.z);
            h.assertTrue(!AirshipDeckPhysics.blocksRocketBoots(p), "off the ship");
            ChromaticArmor.onInput(p, 128);
            ChromaticArmor.onInput(p, 1 | 64);
            ChromaticArmor.tick(p);
            h.assertTrue(st.flying && st.boosting, "flight and boost work away from the ship");
        } finally {
            remove(sl, p);
            s.discard();
        }
        h.succeed();
    }

    static void leggings(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ServerPlayer p = player(h);
        try {
            p.setOnGround(true);
            h.assertTrue(!ChromaticArmor.onSprintActivate(p), "requires leggings");
            p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.CHROMATIC_ABERRATION_LEGGINGS.get()));
            p.setSprinting(true);
            ChromaticArmor.tick(p);
            h.assertTrue(!p.hasEffect(ModEffects.M0N5T3R_RUSH), "ordinary sprinting no longer activates rush");

            p.setOnGround(false);
            h.assertTrue(!ChromaticArmor.onSprintActivate(p), "requires ground");
            p.setOnGround(true);

            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                com.noctra.zuckerwars.network.ChromaticPayloads.Sprint.CODEC.encode(buf, new com.noctra.zuckerwars.network.ChromaticPayloads.Sprint());
                h.assertTrue(com.noctra.zuckerwars.network.ChromaticPayloads.Sprint.CODEC.decode(buf) != null, "sprint packet round trip");
            } finally {
                buf.release();
            }

            h.assertTrue(ChromaticArmor.onSprintActivate(p), "triple-tap request activates rush");
            ChromaticArmor.State st = ChromaticArmor.state(p);
            var effect = p.getEffect(ModEffects.M0N5T3R_RUSH);
            h.assertTrue(effect != null && effect.getDuration() == 160 && st.sprintTicks == 160, "8 second rush");
            var sync = MonsterRush.stateOf(p);
            h.assertTrue(sync.intro() == 0 && sync.total() == 160, "client sync skips intro");
            var mod = p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(MonsterRush.SPEED_ID);
            h.assertTrue(mod != null && mod.amount() > 1.0, "rush speed applies immediately without intro delay");
            h.assertTrue(!ChromaticArmor.onSprintActivate(p), "cannot reactivate while active");

            for (int i = 0; i < 160; i++) ChromaticArmor.tick(p);
            h.assertTrue(!st.sprintActive && !p.hasEffect(ModEffects.M0N5T3R_RUSH), "rush ends after 8 seconds");
            h.assertTrue(st.sprintCooldown == 120, "6 second cooldown, got " + st.sprintCooldown);
            h.assertTrue(!ChromaticArmor.onSprintActivate(p), "cooldown rejects activation");
            for (int i = 0; i < 120; i++) ChromaticArmor.tick(p);
            h.assertTrue(ChromaticArmor.onSprintActivate(p), "activates again after cooldown");

            MonsterRush.drink(p);
            h.assertTrue(MonsterRush.stateOf(p).intro() == ZuckerwarsConfig.monsterIntroTicks(), "drinking still has its normal intro");
            p.removeEffect(ModEffects.M0N5T3R_RUSH);
        } finally {
            remove(sl, p);
        }
        h.succeed();
    }

    static int[] roll(LootTable table, LootParams params, int trials) {
        int templates = 0, other = 0;
        for (int i = 0; i < trials; i++) {
            for (ItemStack st : table.getRandomItems(params)) {
                if (st.is(ModItems.CHROMATIC_UPGRADE_SMITHING_TEMPLATE.get())) templates++;
                else other++;
            }
        }
        return new int[] {templates, other};
    }

    static void loot(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var reg = sl.getServer().reloadableRegistries();
        LootTable end = reg.getLootTable(BuiltInLootTables.END_CITY_TREASURE);
        LootTable dungeon = reg.getLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        LootParams params = new LootParams.Builder(sl)
            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 2))))
            .create(LootContextParamSets.CHEST);
        double old = ZuckerwarsConfig.END_SHIP_TEMPLATE_CHANCE.get();
        try {
            h.assertTrue(Math.abs(ZuckerwarsConfig.END_SHIP_TEMPLATE_CHANCE.getDefault() - 0.08) < 1e-9, "default chance 8%");
            ZuckerwarsConfig.END_SHIP_TEMPLATE_CHANCE.set(0.0);
            int[] zero = roll(end, params, 200);
            h.assertTrue(zero[0] == 0 && zero[1] > 0, "0% gives no templates and keeps vanilla loot");
            ZuckerwarsConfig.END_SHIP_TEMPLATE_CHANCE.set(1.0);
            int[] all = roll(end, params, 200);
            h.assertTrue(all[0] == 200 && all[1] > 0, "100% gives one template per chest and keeps vanilla loot: " + all[0]);
            int[] other = roll(dungeon, params, 100);
            h.assertTrue(other[0] == 0, "other loot tables unchanged");
            ZuckerwarsConfig.END_SHIP_TEMPLATE_CHANCE.set(0.5);
            int[] half = roll(end, params, 600);
            h.assertTrue(half[0] > 220 && half[0] < 380, "50% chance applied: " + half[0]);
        } finally {
            ZuckerwarsConfig.END_SHIP_TEMPLATE_CHANCE.set(old);
        }
        h.succeed();
    }
}
