package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg;
import com.noctra.zuckerwars.item.ChromaticArmor;
import com.noctra.zuckerwars.item.RotaryArrowMinigunItem;
import com.noctra.zuckerwars.network.AirshipJukeboxPayload;
import com.noctra.zuckerwars.registry.ModEffects;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.core.NonNullList;

/** Update 17 GameTests. */
final class Update17GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u17_log_bug_startup_clean", () -> Update17GameTests::logBug);
        AdmiralGameTests.TEST_FUNCTIONS.register("u17_dragon_portals", () -> Update17GameTests::dragonPortals);
        AdmiralGameTests.TEST_FUNCTIONS.register("u17_airship_jukebox", () -> Update17GameTests::jukebox);
        AdmiralGameTests.TEST_FUNCTIONS.register("u17_chromatic_armor", () -> Update17GameTests::armor);
        AdmiralGameTests.TEST_FUNCTIONS.register("u17_chromatic_recipes_and_loot", () -> Update17GameTests::recipesAndLoot);
        AdmiralGameTests.TEST_FUNCTIONS.register("u17_rotary_minigun", () -> Update17GameTests::minigun);
    }

    /** The attached log contains no Zuckerwars exception; this checks the mod's registries and config still load cleanly. */
    static void logBug(GameTestHelper h) {
        h.assertTrue(ModItems.CHROMATIC_ABERRATION_HELMET.isBound(), "items registered");
        h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION == 24, "config version 24");
        h.succeed();
    }

    static void dragonPortals(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        KevinDragonborg dragon = ModEntities.KEVIN_DRAGONBORG.get().create(sl, EntitySpawnReason.COMMAND);
        dragon.snapTo(p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(dragon);
        ServerPlayer player = (ServerPlayer) h.makeMockServerPlayerInLevel();
        player.setPos(dragon.getX() + 150, dragon.getY(), dragon.getZ());
        dragon.testTickCrossDimensionPortal(sl, player);
        h.assertTrue(dragon.getActivePortalPairId() < 0, "same-dimension portal refused");
        ServerLevel nether = sl.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(nether != null, "nether loaded");
        // cross-dimension: move the player reference by changing dimension is hard for mock players; call with player in nether if possible
        if (player.level().dimension() == sl.dimension()) {
            ServerPlayer other = player;
            // teleport mock player to nether
            for (int cx = -4; cx <= 4; cx++) for (int cz = -4; cz <= 4; cz++) nether.getChunk(cx, cz);
            for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) for (int y = 60; y <= 100; y++) nether.setBlock(new BlockPos(x, y, z), y == 60 ? net.minecraft.world.level.block.Blocks.NETHERRACK.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            other.teleportTo(nether, 0.5, 61, 0.5, java.util.Set.of(), 0f, 0f, true);
        }
        if (player.level().dimension() != sl.dimension()) {
            dragon.testTickCrossDimensionPortal(sl, player);
            System.out.println("[u17_dragon] dim=" + player.level().dimension().identifier() + " pair=" + dragon.getActivePortalPairId());
            h.assertTrue(dragon.getActivePortalPairId() >= 0, "cross-dimension portal opened, pair=" + dragon.getActivePortalPairId());
        } else {
            h.fail("mock player could not change dimension");
        }
        dragon.discard();
        player.teleportTo(sl, dragon.getX(), dragon.getY(), dragon.getZ(), java.util.Set.of(), 0f, 0f, true);
        sl.getServer().getPlayerList().remove(player);
        player.discard();
        if (dragon.getActivePortalPairId() >= 0) { var mgr = com.noctra.zuckerwars.world.portal.BossPortalManager.get(sl.getServer()); var pr = mgr.pair(dragon.getActivePortalPairId()); if (pr != null) mgr.remove(sl.getServer(), pr); }
        System.out.println("[u17_dragon] nether players=" + nether.players().size() + " overworld players=" + sl.players().size());
        h.succeed();
    }

    static void jukebox(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        AirshipEntity ship = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(p.getX() + 0.5, p.getY() + 30, p.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(ship);
        h.assertTrue(!ship.isJukeboxPlaying(), "starts stopped");
        h.assertTrue(ship.getJukeboxVolume() == 100, "default volume 100");
        h.assertTrue(AirshipJukeboxPayload.apply(ship, 1, "", 0) == false, "play without song does nothing");
        h.assertTrue(AirshipJukeboxPayload.apply(ship, 0, "zuckerwars:the_captain", 0), "select The Captain");
        h.assertTrue("zuckerwars:the_captain".equals(ship.getJukeboxSong()), "song stored");
        h.assertTrue(AirshipJukeboxPayload.apply(ship, 0, "minecraft:13", 0), "select vanilla disc 13");
        h.assertTrue(!AirshipJukeboxPayload.apply(ship, 0, "zuckerwars:not_a_song", 0), "unknown song rejected");
        AirshipJukeboxPayload.apply(ship, 0, "zuckerwars:mr_blue", 0);
        h.assertTrue(AirshipJukeboxPayload.apply(ship, 1, "", 0) && ship.isJukeboxPlaying(), "play");
        AirshipJukeboxPayload.apply(ship, 3, "", 35);
        h.assertTrue(ship.getJukeboxVolume() == 35, "volume set");
        AirshipJukeboxPayload.apply(ship, 3, "", 250);
        h.assertTrue(ship.getJukeboxVolume() == 100, "volume clamped");
        AirshipJukeboxPayload.apply(ship, 2, "", 0);
        h.assertTrue(!ship.isJukeboxPlaying(), "stop");
        var songs = sl.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG);
        h.assertTrue(songs.get(Identifier.fromNamespaceAndPath("zuckerwars", "mr_blue")).isPresent(), "mr blue registered");
        h.assertTrue(songs.size() >= 10, "jukebox songs listed: " + songs.size());
        h.assertTrue(com.noctra.zuckerwars.client.airship.AirshipJukeboxClient.RADIUS == 30.0, "30 block radius");
        ship.discard();
        h.succeed();
    }

    static ItemStack smith(ServerLevel sl, ItemStack t, ItemStack b, ItemStack a) {
        SmithingRecipeInput in = new SmithingRecipeInput(t, b, a);
        return sl.getServer().getRecipeManager().getRecipeFor(RecipeType.SMITHING, in, sl).map(r -> r.value().assemble(in)).orElse(ItemStack.EMPTY);
    }

    static ItemStack craft(ServerLevel sl, ItemStack... cells) {
        NonNullList<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < 9; i++) grid.set(i, cells[i]);
        CraftingInput in = CraftingInput.of(3, 3, grid);
        return sl.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, sl).map(r -> r.value().assemble(in)).orElse(ItemStack.EMPTY);
    }

    static void recipesAndLoot(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ItemStack t = new ItemStack(ModItems.CHROMATIC_UPGRADE_SMITHING_TEMPLATE.get());
        ItemStack star = new ItemStack(Items.NETHER_STAR);
        h.assertTrue(smith(sl, t, new ItemStack(Items.NETHERITE_HELMET), star).is(ModItems.CHROMATIC_ABERRATION_HELMET.get()), "helmet smithing");
        h.assertTrue(smith(sl, t, new ItemStack(Items.NETHERITE_CHESTPLATE), star).is(ModItems.CHROMATIC_ABERRATION_CHESTPLATE.get()), "chest smithing");
        h.assertTrue(smith(sl, t, new ItemStack(Items.NETHERITE_LEGGINGS), star).is(ModItems.CHROMATIC_ABERRATION_LEGGINGS.get()), "legs smithing");
        h.assertTrue(smith(sl, t, new ItemStack(Items.NETHERITE_BOOTS), star).is(ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get()), "boots smithing");
        h.assertTrue(smith(sl, t, new ItemStack(Items.DIAMOND_HELMET), star).isEmpty(), "diamond base rejected");
        ItemStack s = new ItemStack(Items.NETHERITE_SCRAP);
        ItemStack dup = craft(sl, s, star, s, s, t, s, s, s, s);
        h.assertTrue(dup.is(ModItems.CHROMATIC_UPGRADE_SMITHING_TEMPLATE.get()) && dup.getCount() == 2, "duplication gives 2 templates: " + dup);

        LootTable table = sl.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.END_CITY_TREASURE);
        int hits = 0, trials = 4000;
        LootParams params = new LootParams.Builder(sl).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(2,2,2)))).create(LootContextParamSets.CHEST);
        boolean diamondSeen = false;
        for (int i = 0; i < trials; i++) {
            for (ItemStack st : table.getRandomItems(params)) {
                if (st.is(ModItems.CHROMATIC_UPGRADE_SMITHING_TEMPLATE.get())) hits++;
                if (st.is(Items.DIAMOND)) diamondSeen = true;
            }
        }
        double rate = hits / (double) trials;
        System.out.println("[u17_loot] template rate " + rate);
        h.assertTrue(diamondSeen, "vanilla end city treasure loot preserved");
        h.assertTrue(rate > 0.04 && rate < 0.13, "template rare in end city/ship chests, rate=" + rate);
        h.succeed();
    }

    static void armor(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ItemStack helm = new ItemStack(ModItems.CHROMATIC_ABERRATION_HELMET.get());
        ItemStack chest = new ItemStack(ModItems.CHROMATIC_ABERRATION_CHESTPLATE.get());
        ItemStack legs = new ItemStack(ModItems.CHROMATIC_ABERRATION_LEGGINGS.get());
        ItemStack boots = new ItemStack(ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get());
        h.assertTrue(helm.getMaxDamage() == new ItemStack(Items.NETHERITE_HELMET).getMaxDamage(), "helmet durability " + helm.getMaxDamage());
        h.assertTrue(chest.getMaxDamage() == new ItemStack(Items.NETHERITE_CHESTPLATE).getMaxDamage(), "chest durability");
        h.assertTrue(legs.getMaxDamage() == new ItemStack(Items.NETHERITE_LEGGINGS).getMaxDamage(), "legs durability");
        h.assertTrue(boots.getMaxDamage() == new ItemStack(Items.NETHERITE_BOOTS).getMaxDamage(), "boots durability");

        double ca = armorPoints(helm) + armorPoints(chest) + armorPoints(legs) + armorPoints(boots);
        double ne = armorPoints(new ItemStack(Items.NETHERITE_HELMET)) + armorPoints(new ItemStack(Items.NETHERITE_CHESTPLATE)) + armorPoints(new ItemStack(Items.NETHERITE_LEGGINGS)) + armorPoints(new ItemStack(Items.NETHERITE_BOOTS));
        h.assertTrue(Math.abs(ca - ne) < 1e-6 && ca > 0, "armor points match netherite " + ca + " vs " + ne);
        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayerInLevel();
        p.setItemSlot(EquipmentSlot.HEAD, helm.copy());
        p.setItemSlot(EquipmentSlot.CHEST, chest.copy());
        p.setItemSlot(EquipmentSlot.LEGS, legs.copy());
        p.setItemSlot(EquipmentSlot.FEET, boots.copy());

        p.setItemSlot(EquipmentSlot.HEAD, helm.copy());
        p.setItemSlot(EquipmentSlot.CHEST, chest.copy());
        p.setItemSlot(EquipmentSlot.LEGS, legs.copy());
        p.setItemSlot(EquipmentSlot.FEET, boots.copy());
        h.assertTrue(ChromaticArmor.fullSet(p), "full set detected");
        p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        h.assertTrue(!ChromaticArmor.fullSet(p), "partial set not full");
        p.setItemSlot(EquipmentSlot.CHEST, chest.copy());

        // boots fall damage
        var fall = new net.neoforged.neoforge.event.entity.living.LivingFallEvent(p, 20.0, 1.0f);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(fall);
        h.assertTrue(fall.getDistance() == 0 && fall.getDamageMultiplier() == 0, "boots cancel fall damage");

        // flight + boost
        p.getInventory().setItem(5, new ItemStack(Items.REDSTONE, 10));
        ChromaticArmor.State st = ChromaticArmor.state(p);
        ChromaticArmor.onInput(p, 128);
        h.assertTrue(st.flying, "double jump toggles flight");
        ChromaticArmor.onInput(p, 1 | 64);
        double maxSeen = 0;
        int boostTicks = 0;
        int redBefore = count(p, Items.REDSTONE);
        for (int i = 0; i < 130; i++) {
            ChromaticArmor.onInput(p, 1 | 64);
            ChromaticArmor.tick(p);
            if (st.boosting) boostTicks++;
            maxSeen = Math.max(maxSeen, p.getDeltaMovement().length() * 20.0);
        }
        int redAfter = count(p, Items.REDSTONE);
        System.out.println("[u17_armor] arrow? ");
        System.out.println("[u17_armor] boostTicks=" + boostTicks + " maxSpeed=" + maxSeen + " redstone used=" + (redBefore - redAfter) + " cd=" + st.boostCooldown);
        h.assertTrue(boostTicks >= 115 && boostTicks <= 121, "boost lasts about 6 s, got " + boostTicks);
        h.assertTrue(maxSeen > 20.0 && maxSeen <= 22.01, "boost speed up to 22 b/s, got " + maxSeen);
        if (p.isCreative()) {
            h.assertTrue(redBefore == redAfter, "creative players are exempt from redstone boost fuel");
            int before = count(p, Items.REDSTONE);
            ChromaticArmor.consumeRedstone(p);
            h.assertTrue(before - count(p, Items.REDSTONE) == 1, "one redstone dust is consumed per fuel charge");
            h.assertTrue(ZuckerwarsConfig.chromaticRedstoneIntervalTicks() == 60, "one dust per 3 s of boost");
        } else {
            h.assertTrue(redBefore - redAfter >= 1 && redBefore - redAfter <= 3, "redstone consumed about 1 per 3 s, used " + (redBefore - redAfter));
        }
        h.assertTrue(st.boostCooldown > 0, "cooldown after full boost");
        ChromaticArmor.onInput(p, 1);
        for (int i = 0; i < 40; i++) { ChromaticArmor.tick(p); }
        double cruise = p.getDeltaMovement().length() * 20.0;
        h.assertTrue(cruise <= 12.01, "normal flight capped at 12 b/s, got " + cruise);

        // leggings
        p.setOnGround(true);
        p.setSprinting(true);
        ChromaticArmor.tick(p);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.SPEED), "leggings speed I");
        h.assertTrue(!p.hasEffect(ModEffects.M0N5T3R_RUSH), "ordinary sprinting does not start M0N5T3R rush");
        h.assertTrue(ChromaticArmor.onSprintActivate(p), "triple-tap request starts M0N5T3R rush");
        h.assertTrue(p.hasEffect(ModEffects.M0N5T3R_RUSH), "triple-tap activates M0N5T3R rush");

        // helmet
        p.setAirSupply(10);
        ChromaticArmor.tick(p);
        h.assertTrue(p.getAirSupply() == p.getMaxAirSupply(), "helmet refills air");
        p.discard();
        h.succeed();
    }

    static double armorPoints(ItemStack st) {
        double[] sum = {0};
        var mods = st.get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
        if (mods != null) for (var e : mods.modifiers()) if (e.attribute().is(Attributes.ARMOR)) sum[0] += e.modifier().amount();
        return sum[0];
    }

    static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(item)) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    static void minigun(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ItemStack gun = new ItemStack(ModItems.ROTARY_ARROW_MINIGUN.get());
        h.assertTrue(gun.getMaxDamage() == 1000, "durability 1000");
        var ench = sl.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (String e : new String[] {"power", "punch", "flame", "infinity", "unbreaking", "mending"}) {
            var holder = ench.get(Identifier.withDefaultNamespace(e));
            h.assertTrue(holder.isPresent() && gun.supportsEnchantment(holder.get()), "supports " + e);
        }
        ItemStack bow = new ItemStack(Items.BOW), dia = new ItemStack(Items.DIAMOND), arrow = new ItemStack(Items.ARROW), star = new ItemStack(Items.NETHER_STAR);
        ItemStack out = craft(sl, bow, dia, arrow, dia, star, dia, arrow, dia, bow);
        h.assertTrue(out.is(ModItems.ROTARY_ARROW_MINIGUN.get()), "minigun recipe " + out);
        h.assertTrue(ZuckerwarsConfig.minigunFireIntervalTicks() == 4, "interval 4 ticks");
        h.assertTrue(ZuckerwarsConfig.minigunMaxFireTicks() == 140, "7 s heat");
        h.assertTrue(ZuckerwarsConfig.minigunCooldownTicks() == 200, "10 s cooldown");
        h.assertTrue(ZuckerwarsConfig.minigunShotsPerRedstoneDust() == 10, "redstone every 10");

        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().setItem(2, new ItemStack(Items.ARROW, 64));
        p.getInventory().setItem(3, new ItemStack(Items.REDSTONE, 10));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, gun);
        RotaryArrowMinigunItem mg = (RotaryArrowMinigunItem) gun.getItem();
        int arrows0 = count(p, Items.ARROW), coal0 = count(p, Items.REDSTONE);
        int fired = 0;
        System.out.println("[u17_mg] slot0=" + p.getInventory().getItem(0) + " size=" + p.getInventory().getContainerSize() + " held=" + p.getMainHandItem() + " projectile=" + p.getProjectile(gun) + " infinite=" + p.hasInfiniteMaterials() + " mode=" + p.gameMode.getGameModeForPlayer());
        for (int i = 0; i < 20; i++) {
            if (i % 4 == 0 && mg.fireOne(sl, p, gun, net.minecraft.world.InteractionHand.MAIN_HAND)) fired++;
        }
        h.assertTrue(fired == 5, "one shot every 4 ticks over 20 ticks: " + fired);
        h.assertTrue(arrows0 - count(p, Items.ARROW) == 5, "1 arrow per shot");
        for (int i = 0; i < 5; i++) mg.fireOne(sl, p, gun, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(coal0 - count(p, Items.REDSTONE) == 1, "1 redstone dust per 10 shots, used " + (coal0 - count(p, Items.REDSTONE)));
        int guard = 0;
        while (RotaryArrowMinigunItem.cool(gun) == 0 && guard++ < 100) mg.fireOne(sl, p, gun, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(RotaryArrowMinigunItem.cool(gun) == 200, "overheats into 200 tick cooldown, got " + RotaryArrowMinigunItem.cool(gun));
        h.assertTrue(RotaryArrowMinigunItem.heat(gun) >= 140, "heat reached 140, got " + RotaryArrowMinigunItem.heat(gun));
        p.discard();
        h.succeed();
    }
}
