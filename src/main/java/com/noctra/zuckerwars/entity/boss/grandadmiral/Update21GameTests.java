package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.List;

import com.mojang.authlib.GameProfile;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.combat.ZuckerborgDeathMessages;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem;
import com.noctra.zuckerwars.registry.ModDamageTypes;
import com.noctra.zuckerwars.registry.ModDataComponents;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.SimulationIslandSpawner;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Update 21 GameTests:
 * 1. Every zuckerwars:* recipe has a loaded recipe-unlock advancement and unlocks when picking up an ingredient.
 * 2. Zuckerborg Airship Galleon music radius is 320b with full volume <= 220b and linear drop-off 220..320b.
 * 3. All 96 custom Zuckerborg player death messages resolve cleanly with victim & killer names.
 * 4. Simulation Zuckerborg Enderman spawns are rare (biome weight <= 2, maxCount <= 1, island cap <= 2).
 * 5. Zuckerborg Airship Power Core holds 2,000,000 FE (16,000 in / 8,000 out) via STORED_ENERGY + Energy capability,
 *    and is dropped at full capacity by the Zuckerborg Airship Galleon.
 * 6. Both Zuckerborg Grand Admiral and Zuckerborg Airship Galleon spawn dropped ItemEntities with gravity enabled.
 */
final class Update21GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u21_recipe_unlock_advancements", () -> Update21GameTests::recipeUnlockAdvancements);
        AdmiralGameTests.TEST_FUNCTIONS.register("u21_zb_galleon_music_range", () -> Update21GameTests::zbGalleonMusicRange);
        AdmiralGameTests.TEST_FUNCTIONS.register("u21_zuckerborg_death_messages", () -> Update21GameTests::zuckerborgDeathMessages);
        AdmiralGameTests.TEST_FUNCTIONS.register("u21_sim_enderman_rare_spawn", () -> Update21GameTests::simEndermanRareSpawn);
        AdmiralGameTests.TEST_FUNCTIONS.register("u21_power_core_fe_and_drop", () -> Update21GameTests::powerCoreFeAndDrop);
        AdmiralGameTests.TEST_FUNCTIONS.register("u21_boss_drops_gravity", () -> Update21GameTests::bossDropsGravity);
    }

    /** 1. Every zuckerwars:* recipe has a loaded advancement and unlocks on ingredient pickup. */
    private static void recipeUnlockAdvancements(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var server = sl.getServer();
        var recipes = server.getRecipeManager().getRecipes().stream()
            .filter(rh -> Zuckerwars.MODID.equals(rh.id().identifier().getNamespace()))
            .toList();
        h.assertTrue(recipes.size() >= 16, "expected at least 16 zuckerwars recipes, got " + recipes.size());

        List<String> missing = new ArrayList<>();
        for (RecipeHolder<?> rh : recipes) {
            Identifier advId = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "recipes/" + rh.id().identifier().getPath());
            AdvancementHolder adv = server.getAdvancements().get(advId);
            if (adv == null) missing.add(advId.toString());
        }
        h.assertTrue(missing.isEmpty(), "missing recipe unlock advancements: " + missing);

        // Verify picking up an ingredient triggers the advancement and unlocks the recipe in a ServerPlayer's recipe book
        @SuppressWarnings("removal")
        ServerPlayer sp = (ServerPlayer) h.makeMockServerPlayerInLevel();
        ItemStack barrel = new ItemStack(ModItems.ZUCKERBORG_TURRET_BARREL.get());
        ItemStack barrelCopy = barrel.copy();
        sp.getInventory().add(barrel);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(sp, sp.getInventory(), barrelCopy);

        AdvancementHolder sentryAdv = server.getAdvancements().get(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "recipes/portable_ai_sentry_turret"));
        h.assertTrue(sentryAdv != null && sp.getAdvancements().getOrStartProgress(sentryAdv).isDone(),
            "picking up zuckerborg_turret_barrel should grant recipes/portable_ai_sentry_turret");

        var sentryRecipeKey = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "portable_ai_sentry_turret"));
        h.assertTrue(sp.getRecipeBook().contains(sentryRecipeKey),
            "portable_ai_sentry_turret should be unlocked in player's recipe book");
        h.succeed();
    }

    /** 2. Galleon music 320b range with linear drop-off after 220b. */
    private static void zbGalleonMusicRange(GameTestHelper h) {
        h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION >= 24, "CONFIG_VERSION should be >= 24");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonMusicRadius() - 320.0) < 1e-6, "music radius default 320");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonMusicFullRadius() - 220.0) < 1e-6, "music full-volume radius default 220");

        h.assertTrue(ZbGalleonMusicLogic.withinRadius(320.0 * 320.0, 320.0), "320b is inside range");
        h.assertTrue(!ZbGalleonMusicLogic.withinRadius(320.5 * 320.5, 320.0), "320.5b is outside range");

        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(0.0, 220.0, 320.0) - 1.0f) < 1e-5f, "0b -> 1.0");
        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(150.0, 220.0, 320.0) - 1.0f) < 1e-5f, "150b -> 1.0");
        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(220.0, 220.0, 320.0) - 1.0f) < 1e-5f, "220b -> 1.0");
        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(245.0, 220.0, 320.0) - 0.75f) < 1e-5f, "245b -> 0.75");
        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(270.0, 220.0, 320.0) - 0.50f) < 1e-5f, "270b -> 0.50");
        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(295.0, 220.0, 320.0) - 0.25f) < 1e-5f, "295b -> 0.25");
        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(320.0, 220.0, 320.0) - 0.0f) < 1e-5f, "320b -> 0.0");
        h.assertTrue(Math.abs(ZbGalleonMusicLogic.distanceVolume(400.0, 220.0, 320.0) - 0.0f) < 1e-5f, "400b -> 0.0");
        h.succeed();
    }

    /** 3. All Zuckerborg-affiliated entities have valid translated custom player death messages. */
    private static void zuckerborgDeathMessages(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var victim = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);

        // Check every single category & variant (16 * 6 = 96 messages)
        for (String cat : ZuckerborgDeathMessages.ALL_CATEGORIES) {
            for (int v = 0; v < ZuckerborgDeathMessages.VARIANTS_PER_CATEGORY; v++) {
                String key = ZuckerborgDeathMessages.translationKey(cat, v);
                String rendered = Component.translatable(key, Component.literal("TestPlayer"), Component.literal("ZuckerborgBot")).getString();
                h.assertTrue(!rendered.startsWith("death.attack."), "untranslated death message key: " + key);
                h.assertTrue(rendered.contains("TestPlayer"), "missing victim name in " + key + ": " + rendered);
                h.assertTrue(rendered.contains("ZuckerborgBot"), "missing killer name in " + key + ": " + rendered);
            }
        }

        // Check live entity mapping & ZuckerborgDeathSource formatting for representative entities
        EntityType<?>[] samples = {
            ModEntities.KEVIN_DRAGONBORG.get(),
            ZborgEntities.ENDERMAN.get(),
            ZborgEntities.CREEPER.get(),
            ZborgEntities.SKELETON.get(),
            ZborgEntities.ZOMBIE.get(),
            ZborgEntities.WARDEN.get(),
            ModEntities.ZUCKERBORG_CUBE.get()
        };
        for (EntityType<?> et : samples) {
            Entity e = et.create(sl, EntitySpawnReason.COMMAND);
            h.assertTrue(e != null, "failed to instantiate " + et);
            h.assertTrue(ZuckerborgDeathMessages.isZuckerborgKiller(e), "expected Zuckerborg killer: " + et);
            DamageSource base = sl.damageSources().generic();
            String key = ZuckerborgDeathMessages.translationKey(ZuckerborgDeathMessages.categoryFor(et), 0);
            var custom = new ZuckerborgDeathMessages.ZuckerborgDeathSource(base, key, e.getDisplayName());
            String msg = custom.getLocalizedDeathMessage(victim).getString();
            h.assertTrue(!msg.startsWith("death.attack."), "untranslated live message for " + et + ": " + msg);
            e.discard();
        }

        // Verify existing Grand Admiral / Galleon custom damage sources are preserved (not overridden)
        var admiral = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(admiral != null, "admiral created");
        DamageSource jab = ModDamageTypes.source(admiral, ModDamageTypes.ADMIRAL_JAB);
        h.assertTrue(ZuckerborgDeathMessages.hasExistingCustomDeathMessage(jab), "admiral_jab should be recognized as existing custom");
        admiral.discard();
        h.succeed();
    }

    /** 4. Simulation Zuckerborg Enderman spawns are rare (biome weight <= 2, maxCount <= 1, island cap <= 2). */
    private static void simEndermanRareSpawn(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var biomeReg = sl.registryAccess().lookupOrThrow(Registries.BIOME);
        int checkedBiomes = 0;
        for (var entry : biomeReg.listElements().toList()) {
            Identifier id = entry.key().identifier();
            if (!Zuckerwars.MODID.equals(id.getNamespace()) || !id.getPath().startsWith("sim_")) continue;
            checkedBiomes++;
            Biome biome = entry.value();
            var monsters = biome.getMobSettings().getMobs(MobCategory.MONSTER).unwrap();
            for (var weighted : monsters) {
                if (weighted.value().type() == ZborgEntities.ENDERMAN.get()) {
                    h.assertTrue(weighted.weight() <= 2,
                        "expected rare zuckerborg_enderman weight <= 2 in " + id + ", got " + weighted.weight());
                    h.assertTrue(weighted.value().maxCount() <= 1,
                        "expected zuckerborg_enderman maxCount <= 1 in " + id + ", got " + weighted.value().maxCount());
                }
            }
        }
        h.assertTrue(checkedBiomes >= 12, "expected at least 12 sim_* biomes, checked " + checkedBiomes);

        // Verify SimulationIslandSpawner area cap for Zuckerborg Endermen
        BlockPos center = h.absolutePos(new BlockPos(4, 2, 4));
        List<Mob> spawned = new ArrayList<>();
        for (int i = 0; i < SimulationIslandSpawner.SIM_MAX_ENDERMEN_IN_RADIUS; i++) {
            Mob e = ZborgEntities.ENDERMAN.get().create(sl, EntitySpawnReason.NATURAL);
            h.assertTrue(e != null, "enderman created");
            e.setPos(center.getX() + 0.5 + i, center.getY(), center.getZ() + 0.5);
            sl.addFreshEntity(e);
            spawned.add(e);
        }
        h.assertTrue(!SimulationIslandSpawner.canSpawnZborgAt(sl, center, ZborgEntities.ENDERMAN.get()),
            "SimulationIslandSpawner should block additional Zuckerborg Endermen once cap is reached");
        for (Mob m : spawned) m.discard();
        h.succeed();
    }

    /** 5. Power Core DataComponentType STORED_ENERGY + NeoForge 26.2 Energy capability + Galleon full drop. */
    private static void powerCoreFeAndDrop(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ItemStack empty = new ItemStack(ModItems.ZUCKERBORG_AIRSHIP_POWER_CORE.get());
        h.assertTrue(empty.getOrDefault(ModDataComponents.STORED_ENERGY.get(), -1) == 0, "default STORED_ENERGY should be 0");

        // Test Energy capability insert (clamped to MAX_RECEIVE = 16,000)
        EnergyHandler emptyHandler = empty.getCapability(Capabilities.Energy.ITEM, ItemAccess.forStack(empty));
        h.assertTrue(emptyHandler != null, "Power Core must expose Capabilities.Energy.ITEM");
        h.assertTrue(emptyHandler.getCapacityAsLong() == 2_000_000L, "capacity must be 2,000,000 FE");
        int inserted;
        try (Transaction tx = Transaction.open(null)) {
            inserted = emptyHandler.insert(50_000, tx);
            tx.commit();
        }
        h.assertTrue(inserted == 16_000, "insert must clamp to maxReceive 16,000 FE/t, got " + inserted);
        h.assertTrue(ZuckerborgAirshipPowerCoreItem.getStoredEnergy(empty) == 16_000, "STORED_ENERGY component must persist 16,000");

        // Test Energy capability extract on full core (clamped to MAX_EXTRACT = 8,000)
        ItemStack full = ZuckerborgAirshipPowerCoreItem.createFull();
        h.assertTrue(ZuckerborgAirshipPowerCoreItem.getStoredEnergy(full) == 2_000_000, "createFull must hold 2,000,000 FE");
        EnergyHandler fullHandler = full.getCapability(Capabilities.Energy.ITEM, ItemAccess.forStack(full));
        h.assertTrue(fullHandler != null, "full Power Core handler");
        int extracted;
        try (Transaction tx = Transaction.open(null)) {
            extracted = fullHandler.extract(50_000, tx);
            tx.commit();
        }
        h.assertTrue(extracted == 8_000, "extract must clamp to maxExtract 8,000 FE/t, got " + extracted);
        h.assertTrue(ZuckerborgAirshipPowerCoreItem.getStoredEnergy(full) == 1_992_000, "STORED_ENERGY must be 1,992,000 after extract");

        // Verify Zuckerborg Airship Galleon drops a full Power Core on crash death
        BlockPos pos = h.absolutePos(new BlockPos(8, 12, 8));
        ZuckerborgAirshipEntity ship = ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(ship != null, "galleon created");
        ship.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        sl.addFreshEntity(ship);
        ship.hurtServer(sl, sl.damageSources().genericKill(), 1_000_000.0f);
        for (int i = 0; i < 200 && !ship.isRemoved(); i++) {
            ship.tick();
        }
        List<ItemEntity> drops = sl.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(24.0));
        ItemEntity coreDrop = drops.stream()
            .filter(it -> it.getItem().is(ModItems.ZUCKERBORG_AIRSHIP_POWER_CORE.get()))
            .findFirst().orElse(null);
        h.assertTrue(coreDrop != null, "Zuckerborg Airship Galleon must drop Zuckerborg Airship Power Core");
        h.assertTrue(ZuckerborgAirshipPowerCoreItem.getStoredEnergy(coreDrop.getItem()) == 2_000_000,
            "dropped Power Core must be at full 2,000,000 FE capacity, got " + ZuckerborgAirshipPowerCoreItem.getStoredEnergy(coreDrop.getItem()));
        for (ItemEntity it : drops) it.discard();
        if (!ship.isRemoved()) ship.discard();
        h.succeed();
    }

    /** 6. Drops from both Zuckerborg Grand Admiral and Zuckerborg Airship Galleon have gravity enabled and fall. */
    private static void bossDropsGravity(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos airPos = h.absolutePos(new BlockPos(8, 20, 8));

        // 1) Grand Admiral spawnAtLocation drop
        ZuckerborgGrandAdmiral admiral = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(admiral != null, "admiral created");
        admiral.setPos(airPos.getX() + 0.5, airPos.getY(), airPos.getZ() + 0.5);
        sl.addFreshEntity(admiral);
        ItemEntity admDrop = admiral.spawnAtLocation(sl, new ItemStack(ModItems.SCU_BEACON.get()), Vec3.ZERO);
        try {
            h.assertTrue(admDrop != null, "admiral drop created");
            h.assertTrue(!admDrop.isNoGravity(), "Grand Admiral dropped ItemEntity must have gravity enabled (!isNoGravity)");
            admDrop.setDeltaMovement(Vec3.ZERO);
            double admY0 = admDrop.getY();
            for (int t = 0; t < 15; t++) admDrop.tick();
            h.assertTrue(admDrop.getY() < admY0 - 0.5, "Grand Admiral drop must fall under gravity: y0=" + admY0 + " y1=" + admDrop.getY());
        } finally {
            if (admDrop != null) admDrop.discard();
            admiral.discard();
        }

        // 2) Zuckerborg Airship Galleon crash drops
        ZuckerborgAirshipEntity ship = ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        h.assertTrue(ship != null, "galleon created");
        ship.setPos(airPos.getX() + 0.5, airPos.getY(), airPos.getZ() + 0.5);
        sl.addFreshEntity(ship);
        List<ItemEntity> shipDrops = List.of();
        try {
            ship.hurtServer(sl, sl.damageSources().genericKill(), 1_000_000.0f);
            for (int i = 0; i < 200 && !ship.isRemoved(); i++) {
                ship.tick();
            }
            shipDrops = sl.getEntitiesOfClass(ItemEntity.class, new AABB(airPos).inflate(28.0),
                it -> it.getItem().is(ModItems.SATELLITE_DISH.get()) || it.getItem().is(ModItems.ZUCKERBORG_AIRSHIP_POWER_CORE.get()));
            h.assertTrue(shipDrops.size() >= 2, "expected at least 2 drops from Galleon (Satellite Dish + Power Core), got " + shipDrops.size());
            for (ItemEntity it : shipDrops) {
                h.assertTrue(!it.isNoGravity(), "Galleon dropped ItemEntity must have gravity enabled: " + it.getItem());
                it.setPos(airPos.getX() + 0.5, airPos.getY() + 6.0, airPos.getZ() + 0.5);
                it.setOnGround(false);
                it.setDeltaMovement(Vec3.ZERO);
                double y0 = it.getY();
                for (int k = 0; k < 15; k++) it.tick();
                h.assertTrue(it.getY() < y0 - 0.5, "Galleon drop must fall under gravity: item=" + it.getItem() + " y0=" + y0 + " y1=" + it.getY() + " removed=" + it.isRemoved());
            }
        } finally {
            for (ItemEntity it : shipDrops) it.discard();
            if (!ship.isRemoved()) ship.discard();
        }
        h.succeed();
    }

    private Update21GameTests() {}
}
