package com.noctra.zuckerwars.registry;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Zuckerwars.MODID);

    /** 26.2 spawn eggs: plain SpawnEggItem + Item.Properties#spawnEgg(EntityType) (the old colour-based constructor is gone). */
    public static final DeferredItem<com.noctra.zuckerwars.entity.boss.grandadmiral.GrandAdmiralSpawnEgg> ZUCKERBORG_GRAND_ADMIRAL_SPAWN_EGG = ITEMS.registerItem(
        "zuckerborg_grand_admiral_spawn_egg", com.noctra.zuckerwars.entity.boss.grandadmiral.GrandAdmiralSpawnEgg::new, p -> p.spawnEgg(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get()));

    /** update3: black elytra that never breaks, with a Shift boost (see PropulsionDevice). */
    public static final DeferredItem<com.noctra.zuckerwars.item.PropulsionDevice> ZUCKERBORG_PROPULSION_DEVICE = ITEMS.registerItem(
        "zuckerborg_propulsion_device", com.noctra.zuckerwars.item.PropulsionDevice::new, com.noctra.zuckerwars.item.PropulsionDevice::properties);

    /** update4: music disc "Mr. Blue - NOCTRA" (the Grand Admiral boss theme). 100 % drop from the Grand Admiral. */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.JukeboxSong> MR_BLUE_SONG = net.minecraft.resources.ResourceKey.create(
        net.minecraft.core.registries.Registries.JUKEBOX_SONG, net.minecraft.resources.Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "mr_blue"));
    public static final DeferredItem<Item> MUSIC_DISC_MR_BLUE = ITEMS.registerItem("music_disc_mr_blue", Item::new,
        p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC).jukeboxPlayable(MR_BLUE_SONG));

    /** update16: music disc "The Captain (Symphonic Metalcore Version) - NOCTRA". */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.JukeboxSong> THE_CAPTAIN_SONG = net.minecraft.resources.ResourceKey.create(
        net.minecraft.core.registries.Registries.JUKEBOX_SONG, net.minecraft.resources.Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "the_captain"));
    public static final DeferredItem<Item> MUSIC_DISC_THE_CAPTAIN = ITEMS.registerItem("music_disc_the_captain", Item::new,
        p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC).jukeboxPlayable(THE_CAPTAIN_SONG));

    /** update17: Chromatic Aberration armor (netherite stats) and its smithing template. */
    public static final DeferredItem<com.noctra.zuckerwars.item.ChromaticArmorItem> CHROMATIC_ABERRATION_HELMET = ITEMS.registerItem("chromatic_aberration_helmet",
        p -> new com.noctra.zuckerwars.item.ChromaticArmorItem(net.minecraft.world.item.equipment.ArmorType.HELMET, p),
        p -> com.noctra.zuckerwars.item.ChromaticArmorItem.properties(p, net.minecraft.world.item.equipment.ArmorType.HELMET));
    public static final DeferredItem<com.noctra.zuckerwars.item.ChromaticArmorItem> CHROMATIC_ABERRATION_CHESTPLATE = ITEMS.registerItem("chromatic_aberration_chestplate",
        p -> new com.noctra.zuckerwars.item.ChromaticArmorItem(net.minecraft.world.item.equipment.ArmorType.CHESTPLATE, p),
        p -> com.noctra.zuckerwars.item.ChromaticArmorItem.properties(p, net.minecraft.world.item.equipment.ArmorType.CHESTPLATE));
    public static final DeferredItem<com.noctra.zuckerwars.item.ChromaticArmorItem> CHROMATIC_ABERRATION_LEGGINGS = ITEMS.registerItem("chromatic_aberration_leggings",
        p -> new com.noctra.zuckerwars.item.ChromaticArmorItem(net.minecraft.world.item.equipment.ArmorType.LEGGINGS, p),
        p -> com.noctra.zuckerwars.item.ChromaticArmorItem.properties(p, net.minecraft.world.item.equipment.ArmorType.LEGGINGS));
    public static final DeferredItem<com.noctra.zuckerwars.item.ChromaticArmorItem> CHROMATIC_ABERRATION_ROCKET_BOOTS = ITEMS.registerItem("chromatic_aberration_rocket_boots",
        p -> new com.noctra.zuckerwars.item.ChromaticArmorItem(net.minecraft.world.item.equipment.ArmorType.BOOTS, p),
        p -> com.noctra.zuckerwars.item.ChromaticArmorItem.properties(p, net.minecraft.world.item.equipment.ArmorType.BOOTS));
    public static final DeferredItem<net.minecraft.world.item.SmithingTemplateItem> CHROMATIC_UPGRADE_SMITHING_TEMPLATE = ITEMS.registerItem("chromatic_upgrade_smithing_template",
        com.noctra.zuckerwars.item.ChromaticArmorItem::template, p -> p.rarity(net.minecraft.world.item.Rarity.RARE).fireResistant());
    /** update17: Rotary Arrow Minigun. */
    public static final DeferredItem<com.noctra.zuckerwars.item.RotaryArrowMinigunItem> ROTARY_ARROW_MINIGUN = ITEMS.registerItem("rotary_arrow_minigun",
        com.noctra.zuckerwars.item.RotaryArrowMinigunItem::new, p -> p.durability(1000).enchantable(1).rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update4: SCU Beacon block item. */
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SCU_BEACON = ITEMS.registerItem("scu_beacon",
        p -> new net.minecraft.world.item.BlockItem(ModBlocks.SCU_BEACON.get(), p), p -> p.useBlockDescriptionPrefix().rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update5: WH1T3 M0N5T3R (Grand Admiral drop; opens the SCU sky portal from an SCU Beacon). */
    public static final DeferredItem<com.noctra.zuckerwars.item.WhiteMonsterItem> WH1T3_M0N5T3R = ITEMS.registerItem("wh1t3_m0n5t3r",
        com.noctra.zuckerwars.item.WhiteMonsterItem::new, com.noctra.zuckerwars.item.WhiteMonsterItem::properties);

    /** update6: M0N5T3R drink (never consumed; 60 s cooldown; starts the M0N5T3R rush). */
    public static final DeferredItem<com.noctra.zuckerwars.item.MonsterDrinkItem> M0N5T3R = ITEMS.registerItem("m0n5t3r",
        com.noctra.zuckerwars.item.MonsterDrinkItem::new, com.noctra.zuckerwars.item.MonsterDrinkItem::properties);

    /** update7: M0N5T3R - throwable soda can (bow-style charged throw; applies the rush to the entity it hits). */
    public static final DeferredItem<com.noctra.zuckerwars.item.ThrowableMonsterItem> M0N5T3R_THROWABLE = ITEMS.registerItem("m0n5t3r_throwable",
        com.noctra.zuckerwars.item.ThrowableMonsterItem::new, com.noctra.zuckerwars.item.MonsterDrinkItem::properties);

    /** update7: Logical AI Core (Grand Admiral drop; opens the ZCU portal from a ZCU Beacon). */
    public static final DeferredItem<Item> LOGICAL_AI_CORE = ITEMS.registerItem("logical_ai_core", Item::new, p -> p.stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC));


    /** update7: Simulation extra loot (rarity tiers). */
    public static final DeferredItem<Item> ZUCKERCORE = ITEMS.registerItem("zuckercore", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.EPIC));
    public static final DeferredItem<Item> ROBOTIC_DEBRIS = ITEMS.registerItem("robotic_debris", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.COMMON));
    public static final DeferredItem<Item> COSMIC_STARDUST = ITEMS.registerItem("cosmic_stardust", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    public static final DeferredItem<Item> ZUCKERCUBE = ITEMS.registerItem("zuckercube", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> ROBOTIC_SCRAP = ITEMS.registerItem("robotic_scrap", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.COMMON));
    public static final DeferredItem<Item> ROBOTIC_GEARS = ITEMS.registerItem("robotic_gears", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.COMMON));
    public static final DeferredItem<Item> DATA_CORE = ITEMS.registerItem("data_core", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> OTHERWORLDLY_SCHEMATIC = ITEMS.registerItem("otherworldly_schematic", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.EPIC));
    public static final DeferredItem<Item> MATRIX_MULTIPLIER = ITEMS.registerItem("matrix_multiplier", Item::new, p -> p.rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update7: ZCU Beacon block item. */
    public static final DeferredItem<net.minecraft.world.item.BlockItem> ZCU_BEACON = ITEMS.registerItem("zcu_beacon",
        p -> new net.minecraft.world.item.BlockItem(ModBlocks.ZCU_BEACON.get(), p), p -> p.useBlockDescriptionPrefix().rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update6: Satellite Dish (summons the Grand Admiral when powered with redstone). */
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SATELLITE_DISH = ITEMS.registerItem("satellite_dish",
        p -> new net.minecraft.world.item.BlockItem(ModBlocks.SATELLITE_DISH.get(), p), p -> p.useBlockDescriptionPrefix().rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update8 (Step 6): Zuckerborg Turret Barrel (10% drop from defeated Zuckerborg Turrets). */
    public static final DeferredItem<Item> ZUCKERBORG_TURRET_BARREL = ITEMS.registerItem("zuckerborg_turret_barrel", Item::new,
        p -> p.rarity(net.minecraft.world.item.Rarity.RARE));

    /** update8 (Step 7): Portable AI Sentry Turret placeable item. */
    public static final DeferredItem<com.noctra.zuckerwars.item.PortableSentryItem> PORTABLE_AI_SENTRY_TURRET = ITEMS.registerItem("portable_ai_sentry_turret",
        com.noctra.zuckerwars.item.PortableSentryItem::new, p -> p.stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC));

    public static final DeferredItem<com.noctra.zuckerwars.item.HighVoltageSentryItem> HIGH_VOLTAGE_AI_SENTRY_TURRET = ITEMS.registerItem("high_voltage_ai_sentry_turret",
        com.noctra.zuckerwars.item.HighVoltageSentryItem::new, p -> p.stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update9 (Step 4): Enderborg Dragon spawn egg (crafted by surrounding an Ender Dragon Egg with 8 Logical AI Cores). */
    public static final DeferredItem<SpawnEggItem> KEVIN_DRAGONBORG_SPAWN_EGG = ITEMS.registerItem("enderborg_dragon_spawn_egg",
        SpawnEggItem::new, p -> p.spawnEgg(ModEntities.KEVIN_DRAGONBORG.get()).rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update9 (Step 7): Simulated Z Cube (3x3 animated rotating placeable block dropped by Simulation Z Cubes). */
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SIMULATED_Z_CUBE = ITEMS.registerItem("simulated_z_cube",
        p -> new net.minecraft.world.item.BlockItem(ModBlocks.SIMULATED_Z_CUBE.get(), p), p -> p.useBlockDescriptionPrefix().rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update11 (Step 1): SCU Airship: Galleon deployable airship item. */
    public static final DeferredItem<com.noctra.zuckerwars.item.AirshipItem> SCU_AIRSHIP_GALLEON = ITEMS.registerItem("scu_airship_galleon",
        com.noctra.zuckerwars.item.AirshipItem::new, p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC));
    public static final DeferredItem<com.noctra.zuckerwars.item.ZuckerborgAirshipItem> ZUCKERBORG_AIRSHIP_GALLEON = ITEMS.registerItem("zuckerborg_airship_galleon",
        com.noctra.zuckerwars.item.ZuckerborgAirshipItem::new, p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC));

    /** update21: Zuckerborg Airship Power Core (2,000,000 FE, 16,000 FE/t receive, 8,000 FE/t extract). */
    public static final DeferredItem<com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem> ZUCKERBORG_AIRSHIP_POWER_CORE = ITEMS.registerItem("zuckerborg_airship_power_core",
        com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem::new, com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem::properties);

    /** update11 (Step 2): AI Sentry Cannon placeable block item. */
    public static final DeferredItem<com.noctra.zuckerwars.item.AiSentryCannonItem> AI_SENTRY_CANNON = ITEMS.registerItem("ai_sentry_cannon",
        com.noctra.zuckerwars.item.AiSentryCannonItem::new, p -> p.stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC));

    public static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(ZUCKERBORG_GRAND_ADMIRAL_SPAWN_EGG.get());
            event.accept(KEVIN_DRAGONBORG_SPAWN_EGG.get());
            event.accept(ZUCKERBORG_AIRSHIP_GALLEON.get());
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES || event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(ZUCKERBORG_PROPULSION_DEVICE.get());
        }
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) event.accept(CHROMATIC_UPGRADE_SMITHING_TEMPLATE.get());
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) { event.accept(MUSIC_DISC_MR_BLUE.get()); event.accept(MUSIC_DISC_THE_CAPTAIN.get()); event.accept(WH1T3_M0N5T3R.get()); event.accept(M0N5T3R.get()); event.accept(M0N5T3R_THROWABLE.get()); event.accept(LOGICAL_AI_CORE.get()); event.accept(ZUCKERCORE.get()); event.accept(ROBOTIC_DEBRIS.get()); event.accept(COSMIC_STARDUST.get()); event.accept(ZUCKERCUBE.get()); event.accept(ROBOTIC_SCRAP.get()); event.accept(ROBOTIC_GEARS.get()); event.accept(DATA_CORE.get()); event.accept(OTHERWORLDLY_SCHEMATIC.get()); event.accept(MATRIX_MULTIPLIER.get()); event.accept(com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem.createFull()); }
        if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) event.accept(M0N5T3R.get());
        if (event.getTabKey() == CreativeModeTabs.COMBAT) { event.accept(CHROMATIC_ABERRATION_HELMET.get()); event.accept(CHROMATIC_ABERRATION_CHESTPLATE.get()); event.accept(CHROMATIC_ABERRATION_LEGGINGS.get()); event.accept(CHROMATIC_ABERRATION_ROCKET_BOOTS.get()); event.accept(CHROMATIC_UPGRADE_SMITHING_TEMPLATE.get()); event.accept(ROTARY_ARROW_MINIGUN.get()); event.accept(M0N5T3R_THROWABLE.get()); event.accept(ZUCKERBORG_TURRET_BARREL.get()); event.accept(PORTABLE_AI_SENTRY_TURRET.get()); event.accept(HIGH_VOLTAGE_AI_SENTRY_TURRET.get()); event.accept(AI_SENTRY_CANNON.get()); event.accept(SCU_AIRSHIP_GALLEON.get()); event.accept(ZUCKERBORG_AIRSHIP_GALLEON.get()); }
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) { event.accept(SCU_BEACON.get()); event.accept(SATELLITE_DISH.get()); event.accept(ZCU_BEACON.get()); event.accept(SIMULATED_Z_CUBE.get()); }
        if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) event.accept(SATELLITE_DISH.get());
    }

    private ModItems() {}

    /** update21: Registers NeoForge 26.2 Energy capability for the Zuckerborg Airship Power Core. */
    public static void onRegisterCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerItem(
            net.neoforged.neoforge.capabilities.Capabilities.Energy.ITEM,
            (stack, access) -> new net.neoforged.neoforge.transfer.energy.ItemAccessEnergyHandler(
                access,
                ModDataComponents.STORED_ENERGY.get(),
                com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem.CAPACITY,
                com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem.MAX_RECEIVE,
                com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem.MAX_EXTRACT
            ),
            ZUCKERBORG_AIRSHIP_POWER_CORE.get()
        );
    }
}
