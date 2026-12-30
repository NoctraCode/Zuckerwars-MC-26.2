package com.noctra.zuckerwars.entity.zborg;

import java.util.HashMap;

import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityAttachment;
import java.util.Map;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** update7: entity types of the Zuckerborg versions of the vanilla mobs (generated list). */
public final class ZborgEntities {
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(Zuckerwars.MODID);
    /** vanilla entity type -> Zuckerborg entity type, and reverse. */
    public static final Map<EntityType<?>, EntityType<?>> ZBORG_OF = new HashMap<>();
    public static final Map<EntityType<?>, EntityType<?>> VANILLA_OF = new HashMap<>();
    static final Map<EntityType<?>, String> VANILLA_NAMES = new HashMap<>();
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgAllay>> ALLAY = ENTITIES.registerEntityType("zuckerborg_allay", ZborgAllay::new, MobCategory.CREATURE, b -> b.sized(0.35F, 0.6F) .eyeHeight(0.36F) .ridingOffset(0.04F) .clientTrackingRange(8) .updateInterval(2));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgArmadillo>> ARMADILLO = ENTITIES.registerEntityType("zuckerborg_armadillo", ZborgArmadillo::new, MobCategory.CREATURE, b -> b.sized(0.7F, 0.65F).eyeHeight(0.26F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgAxolotl>> AXOLOTL = ENTITIES.registerEntityType("zuckerborg_axolotl", ZborgAxolotl::new, MobCategory.AXOLOTLS, b -> b.sized(0.75F, 0.42F).eyeHeight(0.2751F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgBat>> BAT = ENTITIES.registerEntityType("zuckerborg_bat", ZborgBat::new, MobCategory.AMBIENT, b -> b.sized(0.5F, 0.9F).eyeHeight(0.45F).clientTrackingRange(5));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgBee>> BEE = ENTITIES.registerEntityType("zuckerborg_bee", ZborgBee::new, MobCategory.CREATURE, b -> b.sized(0.55F, 0.5F).eyeHeight(0.3F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgBlaze>> BLAZE = ENTITIES.registerEntityType("zuckerborg_blaze", ZborgBlaze::new, MobCategory.MONSTER, b -> b.fireImmune().sized(0.6F, 1.8F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgBogged>> BOGGED = ENTITIES.registerEntityType("zuckerborg_bogged", ZborgBogged::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.99F).eyeHeight(1.74F).ridingOffset(-0.7F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgBreeze>> BREEZE = ENTITIES.registerEntityType("zuckerborg_breeze", ZborgBreeze::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.77F).eyeHeight(1.3452F).clientTrackingRange(10).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCamel>> CAMEL = ENTITIES.registerEntityType("zuckerborg_camel", ZborgCamel::new, MobCategory.CREATURE, b -> b.sized(1.7F, 2.375F).eyeHeight(2.275F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCamelHusk>> CAMEL_HUSK = ENTITIES.registerEntityType("zuckerborg_camel_husk", ZborgCamelHusk::new, MobCategory.MONSTER, b -> b.sized(1.7F, 2.375F).eyeHeight(2.275F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCat>> CAT = ENTITIES.registerEntityType("zuckerborg_cat", ZborgCat::new, MobCategory.CREATURE, b -> b.sized(0.6F, 0.7F).eyeHeight(0.35F).passengerAttachments(0.5125F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCaveSpider>> CAVE_SPIDER = ENTITIES.registerEntityType("zuckerborg_cave_spider", ZborgCaveSpider::new, MobCategory.MONSTER, b -> b.sized(0.7F, 0.5F).eyeHeight(0.45F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgChicken>> CHICKEN = ENTITIES.registerEntityType("zuckerborg_chicken", ZborgChicken::new, MobCategory.CREATURE, b -> b.sized(0.4F, 0.7F) .eyeHeight(0.644F) .passengerAttachments(new Vec3(0.0, 0.7, -0.1)) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCod>> COD = ENTITIES.registerEntityType("zuckerborg_cod", ZborgCod::new, MobCategory.WATER_AMBIENT, b -> b.sized(0.5F, 0.3F).eyeHeight(0.195F).clientTrackingRange(4));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCopperGolem>> COPPER_GOLEM = ENTITIES.registerEntityType("zuckerborg_copper_golem", ZborgCopperGolem::new, MobCategory.MISC, b -> b.sized(0.49F, 0.98F).eyeHeight(0.8125F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCow>> COW = ENTITIES.registerEntityType("zuckerborg_cow", ZborgCow::new, MobCategory.CREATURE, b -> b.sized(0.9F, 1.4F).eyeHeight(1.3F).passengerAttachments(1.36875F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCreaking>> CREAKING = ENTITIES.registerEntityType("zuckerborg_creaking", ZborgCreaking::new, MobCategory.MONSTER, b -> b.sized(0.9F, 2.7F).eyeHeight(2.3F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgCreeper>> CREEPER = ENTITIES.registerEntityType("zuckerborg_creeper", ZborgCreeper::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.7F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgDolphin>> DOLPHIN = ENTITIES.registerEntityType("zuckerborg_dolphin", ZborgDolphin::new, MobCategory.WATER_CREATURE, b -> b.sized(0.9F, 0.6F).eyeHeight(0.3F));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgDonkey>> DONKEY = ENTITIES.registerEntityType("zuckerborg_donkey", ZborgDonkey::new, MobCategory.CREATURE, b -> b.sized(1.3964844F, 1.5F) .eyeHeight(1.425F) .passengerAttachments(1.1125F) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgDrowned>> DROWNED = ENTITIES.registerEntityType("zuckerborg_drowned", ZborgDrowned::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .eyeHeight(1.74F) .passengerAttachments(2.0125F) .ridingOffset(-0.7F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgElderGuardian>> ELDER_GUARDIAN = ENTITIES.registerEntityType("zuckerborg_elder_guardian", ZborgElderGuardian::new, MobCategory.MONSTER, b -> b.sized(1.9975F, 1.9975F) .eyeHeight(0.99875F) .passengerAttachments(2.350625F) .clientTrackingRange(10) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgEnderMan>> ENDERMAN = ENTITIES.registerEntityType("zuckerborg_enderman", ZborgEnderMan::new, MobCategory.MONSTER, b -> b.sized(0.6F, 2.9F) .eyeHeight(2.55F) .passengerAttachments(2.80625F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgEndermite>> ENDERMITE = ENTITIES.registerEntityType("zuckerborg_endermite", ZborgEndermite::new, MobCategory.MONSTER, b -> b.sized(0.4F, 0.3F) .eyeHeight(0.13F) .passengerAttachments(0.2375F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgEnderDragon>> ENDER_DRAGON = ENTITIES.registerEntityType("zuckerborg_ender_dragon", ZborgEnderDragon::new, MobCategory.MONSTER, b -> b.fireImmune().sized(16.0F, 8.0F).passengerAttachments(3.0F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgEvoker>> EVOKER = ENTITIES.registerEntityType("zuckerborg_evoker", ZborgEvoker::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .passengerAttachments(2.0F) .ridingOffset(-0.6F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgFox>> FOX = ENTITIES.registerEntityType("zuckerborg_fox", ZborgFox::new, MobCategory.CREATURE, b -> b.sized(0.6F, 0.7F) .eyeHeight(0.4F) .passengerAttachments(new Vec3(0.0, 0.6375, -0.25)) .clientTrackingRange(8) .immuneTo(BlockTags.FOX_IMMUNE_TO));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgFrog>> FROG = ENTITIES.registerEntityType("zuckerborg_frog", ZborgFrog::new, MobCategory.CREATURE, b -> b.sized(0.5F, 0.5F).passengerAttachments(new Vec3(0.0, 0.375, -0.25)).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgGhast>> GHAST = ENTITIES.registerEntityType("zuckerborg_ghast", ZborgGhast::new, MobCategory.MONSTER, b -> b.fireImmune() .sized(4.0F, 4.0F) .eyeHeight(2.6F) .passengerAttachments(4.0625F) .ridingOffset(0.5F) .clientTrackingRange(10) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgHappyGhast>> HAPPY_GHAST = ENTITIES.registerEntityType("zuckerborg_happy_ghast", ZborgHappyGhast::new, MobCategory.CREATURE, b -> b.sized(4.0F, 4.0F) .eyeHeight(2.6F) .passengerAttachments(new Vec3(0.0, 4.0, 1.7), new Vec3(-1.7, 4.0, 0.0), new Vec3(0.0, 4.0, -1.7), new Vec3(1.7, 4.0, 0.0)) .ridingOffset(0.5F));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgGiant>> GIANT = ENTITIES.registerEntityType("zuckerborg_giant", ZborgGiant::new, MobCategory.MONSTER, b -> b.sized(3.6F, 12.0F) .eyeHeight(10.44F) .ridingOffset(-3.75F) .clientTrackingRange(10) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgGlowSquid>> GLOW_SQUID = ENTITIES.registerEntityType("zuckerborg_glow_squid", ZborgGlowSquid::new, MobCategory.UNDERGROUND_WATER_CREATURE, b -> b.sized(0.8F, 0.8F).eyeHeight(0.4F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgGoat>> GOAT = ENTITIES.registerEntityType("zuckerborg_goat", ZborgGoat::new, MobCategory.CREATURE, b -> b.sized(0.9F, 1.3F).passengerAttachments(1.1125F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgGuardian>> GUARDIAN = ENTITIES.registerEntityType("zuckerborg_guardian", ZborgGuardian::new, MobCategory.MONSTER, b -> b.sized(0.85F, 0.85F) .eyeHeight(0.425F) .passengerAttachments(0.975F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgHoglin>> HOGLIN = ENTITIES.registerEntityType("zuckerborg_hoglin", ZborgHoglin::new, MobCategory.MONSTER, b -> b.sized(1.3964844F, 1.4F).passengerAttachments(1.49375F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgHorse>> HORSE = ENTITIES.registerEntityType("zuckerborg_horse", ZborgHorse::new, MobCategory.CREATURE, b -> b.sized(1.3964844F, 1.6F).eyeHeight(1.52F).passengerAttachments(1.44375F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgHusk>> HUSK = ENTITIES.registerEntityType("zuckerborg_husk", ZborgHusk::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .eyeHeight(1.74F) .passengerAttachments(2.075F) .ridingOffset(-0.7F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgIllusioner>> ILLUSIONER = ENTITIES.registerEntityType("zuckerborg_illusioner", ZborgIllusioner::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .passengerAttachments(2.0F) .ridingOffset(-0.6F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgIronGolem>> IRON_GOLEM = ENTITIES.registerEntityType("zuckerborg_iron_golem", ZborgIronGolem::new, MobCategory.MISC, b -> b.sized(1.4F, 2.7F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgLlama>> LLAMA = ENTITIES.registerEntityType("zuckerborg_llama", ZborgLlama::new, MobCategory.CREATURE, b -> b.sized(0.9F, 1.87F) .eyeHeight(1.7765F) .passengerAttachments(new Vec3(0.0, 1.37, -0.3)) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgMagmaCube>> MAGMA_CUBE = ENTITIES.registerEntityType("zuckerborg_magma_cube", ZborgMagmaCube::new, MobCategory.MONSTER, b -> b.fireImmune() .sized(0.52F, 0.52F) .eyeHeight(0.325F) .spawnDimensionsScale(4.0F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgMushroomCow>> MOOSHROOM = ENTITIES.registerEntityType("zuckerborg_mooshroom", ZborgMushroomCow::new, MobCategory.CREATURE, b -> b.sized(0.9F, 1.4F).eyeHeight(1.3F).passengerAttachments(1.36875F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgMule>> MULE = ENTITIES.registerEntityType("zuckerborg_mule", ZborgMule::new, MobCategory.CREATURE, b -> b.sized(1.3964844F, 1.6F).eyeHeight(1.52F).passengerAttachments(1.2125F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgNautilus>> NAUTILUS = ENTITIES.registerEntityType("zuckerborg_nautilus", ZborgNautilus::new, MobCategory.WATER_CREATURE, b -> b.sized(0.875F, 0.95F) .passengerAttachments(1.1375F) .eyeHeight(0.2751F) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgOcelot>> OCELOT = ENTITIES.registerEntityType("zuckerborg_ocelot", ZborgOcelot::new, MobCategory.CREATURE, b -> b.sized(0.6F, 0.7F).passengerAttachments(0.6375F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPanda>> PANDA = ENTITIES.registerEntityType("zuckerborg_panda", ZborgPanda::new, MobCategory.CREATURE, b -> b.sized(1.3F, 1.25F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgParched>> PARCHED = ENTITIES.registerEntityType("zuckerborg_parched", ZborgParched::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.99F).eyeHeight(1.74F).ridingOffset(-0.7F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgParrot>> PARROT = ENTITIES.registerEntityType("zuckerborg_parrot", ZborgParrot::new, MobCategory.CREATURE, b -> b.sized(0.5F, 0.9F).eyeHeight(0.54F).passengerAttachments(0.4625F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPhantom>> PHANTOM = ENTITIES.registerEntityType("zuckerborg_phantom", ZborgPhantom::new, MobCategory.MONSTER, b -> b.sized(0.9F, 0.5F) .eyeHeight(0.175F) .passengerAttachments(0.3375F) .ridingOffset(-0.125F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPig>> PIG = ENTITIES.registerEntityType("zuckerborg_pig", ZborgPig::new, MobCategory.CREATURE, b -> b.sized(0.9F, 0.9F).passengerAttachments(0.86875F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPiglin>> PIGLIN = ENTITIES.registerEntityType("zuckerborg_piglin", ZborgPiglin::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .eyeHeight(1.79F) .passengerAttachments(2.0125F) .ridingOffset(-0.7F) .clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPiglinBrute>> PIGLIN_BRUTE = ENTITIES.registerEntityType("zuckerborg_piglin_brute", ZborgPiglinBrute::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .eyeHeight(1.79F) .passengerAttachments(2.0125F) .ridingOffset(-0.7F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPillager>> PILLAGER = ENTITIES.registerEntityType("zuckerborg_pillager", ZborgPillager::new, MobCategory.MONSTER, b -> b.canSpawnFarFromPlayer() .sized(0.6F, 1.95F) .passengerAttachments(2.0F) .ridingOffset(-0.6F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPolarBear>> POLAR_BEAR = ENTITIES.registerEntityType("zuckerborg_polar_bear", ZborgPolarBear::new, MobCategory.CREATURE, b -> b.immuneTo(BlockTags.POLAR_BEAR_IMMUNE_TO).sized(1.4F, 1.4F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgPufferfish>> PUFFERFISH = ENTITIES.registerEntityType("zuckerborg_pufferfish", ZborgPufferfish::new, MobCategory.WATER_AMBIENT, b -> b.sized(0.7F, 0.7F).eyeHeight(0.455F).clientTrackingRange(4));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgRabbit>> RABBIT = ENTITIES.registerEntityType("zuckerborg_rabbit", ZborgRabbit::new, MobCategory.CREATURE, b -> b.sized(0.49F, 0.6F).eyeHeight(0.59F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgRavager>> RAVAGER = ENTITIES.registerEntityType("zuckerborg_ravager", ZborgRavager::new, MobCategory.MONSTER, b -> b.sized(1.95F, 2.2F) .passengerAttachments(new Vec3(0.0, 2.2625, -0.0625)) .clientTrackingRange(10) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSalmon>> SALMON = ENTITIES.registerEntityType("zuckerborg_salmon", ZborgSalmon::new, MobCategory.WATER_AMBIENT, b -> b.sized(0.7F, 0.4F).eyeHeight(0.26F).clientTrackingRange(4));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSheep>> SHEEP = ENTITIES.registerEntityType("zuckerborg_sheep", ZborgSheep::new, MobCategory.CREATURE, b -> b.sized(0.9F, 1.3F).eyeHeight(1.235F).passengerAttachments(1.2375F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgShulker>> SHULKER = ENTITIES.registerEntityType("zuckerborg_shulker", ZborgShulker::new, MobCategory.MONSTER, b -> b.fireImmune().canSpawnFarFromPlayer().sized(1.0F, 1.0F).eyeHeight(0.5F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSilverfish>> SILVERFISH = ENTITIES.registerEntityType("zuckerborg_silverfish", ZborgSilverfish::new, MobCategory.MONSTER, b -> b.sized(0.4F, 0.3F) .eyeHeight(0.13F) .passengerAttachments(0.2375F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSkeleton>> SKELETON = ENTITIES.registerEntityType("zuckerborg_skeleton", ZborgSkeleton::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.99F) .eyeHeight(1.74F) .ridingOffset(-0.7F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSkeletonHorse>> SKELETON_HORSE = ENTITIES.registerEntityType("zuckerborg_skeleton_horse", ZborgSkeletonHorse::new, MobCategory.CREATURE, b -> b.sized(1.3964844F, 1.6F) .eyeHeight(1.52F) .passengerAttachments(1.31875F) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSlime>> SLIME = ENTITIES.registerEntityType("zuckerborg_slime", ZborgSlime::new, MobCategory.MONSTER, b -> b.sized(0.52F, 0.52F) .eyeHeight(0.325F) .spawnDimensionsScale(4.0F) .clientTrackingRange(10) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSniffer>> SNIFFER = ENTITIES.registerEntityType("zuckerborg_sniffer", ZborgSniffer::new, MobCategory.CREATURE, b -> b.sized(1.9F, 1.75F) .eyeHeight(1.05F) .passengerAttachments(2.09375F) .nameTagOffset(2.05F) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSnowGolem>> SNOW_GOLEM = ENTITIES.registerEntityType("zuckerborg_snow_golem", ZborgSnowGolem::new, MobCategory.MISC, b -> b.immuneTo(BlockTags.SNOW_GOLEM_IMMUNE_TO) .sized(0.7F, 1.9F) .eyeHeight(1.7F) .clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSpider>> SPIDER = ENTITIES.registerEntityType("zuckerborg_spider", ZborgSpider::new, MobCategory.MONSTER, b -> b.sized(1.4F, 0.9F) .eyeHeight(0.65F) .passengerAttachments(0.765F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSquid>> SQUID = ENTITIES.registerEntityType("zuckerborg_squid", ZborgSquid::new, MobCategory.WATER_CREATURE, b -> b.sized(0.8F, 0.8F).eyeHeight(0.4F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgStray>> STRAY = ENTITIES.registerEntityType("zuckerborg_stray", ZborgStray::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.99F) .eyeHeight(1.74F) .ridingOffset(-0.7F) .immuneTo(BlockTags.STRAY_IMMUNE_TO) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgStrider>> STRIDER = ENTITIES.registerEntityType("zuckerborg_strider", ZborgStrider::new, MobCategory.CREATURE, b -> b.fireImmune().sized(0.9F, 1.7F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgSulfurCube>> SULFUR_CUBE = ENTITIES.registerEntityType("zuckerborg_sulfur_cube", ZborgSulfurCube::new, MobCategory.MONSTER, b -> b.sized(0.49F, 0.49F).eyeHeight(0.175F).spawnDimensionsScale(2.0F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgTadpole>> TADPOLE = ENTITIES.registerEntityType("zuckerborg_tadpole", ZborgTadpole::new, MobCategory.CREATURE, b -> b.sized(0.4F, 0.3F).eyeHeight(0.19500001F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgTraderLlama>> TRADER_LLAMA = ENTITIES.registerEntityType("zuckerborg_trader_llama", ZborgTraderLlama::new, MobCategory.CREATURE, b -> b.sized(0.9F, 1.87F) .eyeHeight(1.7765F) .passengerAttachments(new Vec3(0.0, 1.37, -0.3)) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgTropicalFish>> TROPICAL_FISH = ENTITIES.registerEntityType("zuckerborg_tropical_fish", ZborgTropicalFish::new, MobCategory.WATER_AMBIENT, b -> b.sized(0.5F, 0.4F).eyeHeight(0.26F).clientTrackingRange(4));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgTurtle>> TURTLE = ENTITIES.registerEntityType("zuckerborg_turtle", ZborgTurtle::new, MobCategory.CREATURE, b -> b.sized(1.2F, 0.4F).passengerAttachments(new Vec3(0.0, 0.55625, -0.25)).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgVex>> VEX = ENTITIES.registerEntityType("zuckerborg_vex", ZborgVex::new, MobCategory.MONSTER, b -> b.fireImmune() .sized(0.4F, 0.8F) .eyeHeight(0.51875F) .passengerAttachments(0.7375F) .ridingOffset(0.04F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgVillager>> VILLAGER = ENTITIES.registerEntityType("zuckerborg_villager", ZborgVillager::new, MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgVindicator>> VINDICATOR = ENTITIES.registerEntityType("zuckerborg_vindicator", ZborgVindicator::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .passengerAttachments(2.0F) .ridingOffset(-0.6F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgWanderingTrader>> WANDERING_TRADER = ENTITIES.registerEntityType("zuckerborg_wandering_trader", ZborgWanderingTrader::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgWarden>> WARDEN = ENTITIES.registerEntityType("zuckerborg_warden", ZborgWarden::new, MobCategory.MONSTER, b -> b.sized(0.9F, 2.9F) .passengerAttachments(3.15F) .attach(EntityAttachment.WARDEN_CHEST, 0.0F, 1.6F, 0.0F) .clientTrackingRange(16) .fireImmune() .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgWitch>> WITCH = ENTITIES.registerEntityType("zuckerborg_witch", ZborgWitch::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .eyeHeight(1.62F) .passengerAttachments(2.2625F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgWitherBoss>> WITHER = ENTITIES.registerEntityType("zuckerborg_wither", ZborgWitherBoss::new, MobCategory.MONSTER, b -> b.fireImmune() .immuneTo(BlockTags.WITHER_IMMUNE_TO) .sized(0.9F, 3.5F) .clientTrackingRange(10) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgWitherSkeleton>> WITHER_SKELETON = ENTITIES.registerEntityType("zuckerborg_wither_skeleton", ZborgWitherSkeleton::new, MobCategory.MONSTER, b -> b.fireImmune() .immuneTo(BlockTags.WITHER_SKELETON_IMMUNE_TO) .sized(0.7F, 2.4F) .eyeHeight(2.1F) .ridingOffset(-0.875F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgWolf>> WOLF = ENTITIES.registerEntityType("zuckerborg_wolf", ZborgWolf::new, MobCategory.CREATURE, b -> b.sized(0.6F, 0.85F) .eyeHeight(0.68F) .passengerAttachments(new Vec3(0.0, 0.81875, -0.0625)) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgZoglin>> ZOGLIN = ENTITIES.registerEntityType("zuckerborg_zoglin", ZborgZoglin::new, MobCategory.MONSTER, b -> b.fireImmune() .sized(1.3964844F, 1.4F) .passengerAttachments(1.49375F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgZombie>> ZOMBIE = ENTITIES.registerEntityType("zuckerborg_zombie", ZborgZombie::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .eyeHeight(1.74F) .passengerAttachments(2.0125F) .ridingOffset(-0.7F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgZombieHorse>> ZOMBIE_HORSE = ENTITIES.registerEntityType("zuckerborg_zombie_horse", ZborgZombieHorse::new, MobCategory.MONSTER, b -> b.sized(1.3964844F, 1.6F) .eyeHeight(1.52F) .passengerAttachments(1.31875F) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgZombieNautilus>> ZOMBIE_NAUTILUS = ENTITIES.registerEntityType("zuckerborg_zombie_nautilus", ZborgZombieNautilus::new, MobCategory.MONSTER, b -> b.sized(0.875F, 0.95F) .passengerAttachments(1.1375F) .eyeHeight(0.2751F) .clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgZombieVillager>> ZOMBIE_VILLAGER = ENTITIES.registerEntityType("zuckerborg_zombie_villager", ZborgZombieVillager::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F) .passengerAttachments(2.125F) .ridingOffset(-0.7F) .eyeHeight(1.74F) .clientTrackingRange(8) .notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<ZborgZombifiedPiglin>> ZOMBIFIED_PIGLIN = ENTITIES.registerEntityType("zuckerborg_zombified_piglin", ZborgZombifiedPiglin::new, MobCategory.MONSTER, b -> b.fireImmune() .sized(0.6F, 1.95F) .eyeHeight(1.79F) .passengerAttachments(2.0F) .ridingOffset(-0.7F) .clientTrackingRange(8) .notInPeaceful());

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener(ZborgEntities::onAttributes);
        bus.addListener(ZborgEntities::onSpawnPlacements);
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork((Runnable) ZborgEntities::link));
    }

    static void link() {
        link("allay", ALLAY.get());
        link("armadillo", ARMADILLO.get());
        link("axolotl", AXOLOTL.get());
        link("bat", BAT.get());
        link("bee", BEE.get());
        link("blaze", BLAZE.get());
        link("bogged", BOGGED.get());
        link("breeze", BREEZE.get());
        link("camel", CAMEL.get());
        link("camel_husk", CAMEL_HUSK.get());
        link("cat", CAT.get());
        link("cave_spider", CAVE_SPIDER.get());
        link("chicken", CHICKEN.get());
        link("cod", COD.get());
        link("copper_golem", COPPER_GOLEM.get());
        link("cow", COW.get());
        link("creaking", CREAKING.get());
        link("creeper", CREEPER.get());
        link("dolphin", DOLPHIN.get());
        link("donkey", DONKEY.get());
        link("drowned", DROWNED.get());
        link("elder_guardian", ELDER_GUARDIAN.get());
        link("enderman", ENDERMAN.get());
        link("endermite", ENDERMITE.get());
        link("ender_dragon", ENDER_DRAGON.get());
        link("evoker", EVOKER.get());
        link("fox", FOX.get());
        link("frog", FROG.get());
        link("ghast", GHAST.get());
        link("happy_ghast", HAPPY_GHAST.get());
        link("giant", GIANT.get());
        link("glow_squid", GLOW_SQUID.get());
        link("goat", GOAT.get());
        link("guardian", GUARDIAN.get());
        link("hoglin", HOGLIN.get());
        link("horse", HORSE.get());
        link("husk", HUSK.get());
        link("illusioner", ILLUSIONER.get());
        link("iron_golem", IRON_GOLEM.get());
        link("llama", LLAMA.get());
        link("magma_cube", MAGMA_CUBE.get());
        link("mooshroom", MOOSHROOM.get());
        link("mule", MULE.get());
        link("nautilus", NAUTILUS.get());
        link("ocelot", OCELOT.get());
        link("panda", PANDA.get());
        link("parched", PARCHED.get());
        link("parrot", PARROT.get());
        link("phantom", PHANTOM.get());
        link("pig", PIG.get());
        link("piglin", PIGLIN.get());
        link("piglin_brute", PIGLIN_BRUTE.get());
        link("pillager", PILLAGER.get());
        link("polar_bear", POLAR_BEAR.get());
        link("pufferfish", PUFFERFISH.get());
        link("rabbit", RABBIT.get());
        link("ravager", RAVAGER.get());
        link("salmon", SALMON.get());
        link("sheep", SHEEP.get());
        link("shulker", SHULKER.get());
        link("silverfish", SILVERFISH.get());
        link("skeleton", SKELETON.get());
        link("skeleton_horse", SKELETON_HORSE.get());
        link("slime", SLIME.get());
        link("sniffer", SNIFFER.get());
        link("snow_golem", SNOW_GOLEM.get());
        link("spider", SPIDER.get());
        link("squid", SQUID.get());
        link("stray", STRAY.get());
        link("strider", STRIDER.get());
        link("sulfur_cube", SULFUR_CUBE.get());
        link("tadpole", TADPOLE.get());
        link("trader_llama", TRADER_LLAMA.get());
        link("tropical_fish", TROPICAL_FISH.get());
        link("turtle", TURTLE.get());
        link("vex", VEX.get());
        link("villager", VILLAGER.get());
        link("vindicator", VINDICATOR.get());
        link("wandering_trader", WANDERING_TRADER.get());
        link("warden", WARDEN.get());
        link("witch", WITCH.get());
        link("wither", WITHER.get());
        link("wither_skeleton", WITHER_SKELETON.get());
        link("wolf", WOLF.get());
        link("zoglin", ZOGLIN.get());
        link("zombie", ZOMBIE.get());
        link("zombie_horse", ZOMBIE_HORSE.get());
        link("zombie_nautilus", ZOMBIE_NAUTILUS.get());
        link("zombie_villager", ZOMBIE_VILLAGER.get());
        link("zombified_piglin", ZOMBIFIED_PIGLIN.get());
    }

    static void link(String vanilla, EntityType<?> z) {
        EntityType<?> v = BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(vanilla));
        if (v == null) return;
        ZBORG_OF.put(v, z);
        VANILLA_OF.put(z, v);
        VANILLA_NAMES.put(z, vanilla);
    }

    public static String vanillaName(EntityType<?> z) { return VANILLA_NAMES.get(z); }

    static void onAttributes(EntityAttributeCreationEvent e) {
        e.put(ALLAY.get(), attributes(net.minecraft.world.entity.animal.allay.Allay.class));
        e.put(ARMADILLO.get(), attributes(net.minecraft.world.entity.animal.armadillo.Armadillo.class));
        e.put(AXOLOTL.get(), attributes(net.minecraft.world.entity.animal.axolotl.Axolotl.class));
        e.put(BAT.get(), attributes(net.minecraft.world.entity.ambient.Bat.class));
        e.put(BEE.get(), attributes(net.minecraft.world.entity.animal.bee.Bee.class));
        e.put(BLAZE.get(), attributes(net.minecraft.world.entity.monster.Blaze.class));
        e.put(BOGGED.get(), attributes(net.minecraft.world.entity.monster.skeleton.Bogged.class));
        e.put(BREEZE.get(), attributes(net.minecraft.world.entity.monster.breeze.Breeze.class));
        e.put(CAMEL.get(), attributes(net.minecraft.world.entity.animal.camel.Camel.class));
        e.put(CAMEL_HUSK.get(), attributes(net.minecraft.world.entity.animal.camel.CamelHusk.class));
        e.put(CAT.get(), attributes(net.minecraft.world.entity.animal.feline.Cat.class));
        e.put(CAVE_SPIDER.get(), attributes(net.minecraft.world.entity.monster.spider.CaveSpider.class));
        e.put(CHICKEN.get(), attributes(net.minecraft.world.entity.animal.chicken.Chicken.class));
        e.put(COD.get(), attributes(net.minecraft.world.entity.animal.fish.Cod.class));
        e.put(COPPER_GOLEM.get(), attributes(net.minecraft.world.entity.animal.golem.CopperGolem.class));
        e.put(COW.get(), attributes(net.minecraft.world.entity.animal.cow.Cow.class));
        e.put(CREAKING.get(), attributes(net.minecraft.world.entity.monster.creaking.Creaking.class));
        e.put(CREEPER.get(), attributes(net.minecraft.world.entity.monster.Creeper.class));
        e.put(DOLPHIN.get(), attributes(net.minecraft.world.entity.animal.dolphin.Dolphin.class));
        e.put(DONKEY.get(), attributes(net.minecraft.world.entity.animal.equine.Donkey.class));
        e.put(DROWNED.get(), attributes(net.minecraft.world.entity.monster.zombie.Drowned.class));
        e.put(ELDER_GUARDIAN.get(), attributes(net.minecraft.world.entity.monster.ElderGuardian.class));
        e.put(ENDERMAN.get(), attributes(net.minecraft.world.entity.monster.EnderMan.class));
        e.put(ENDERMITE.get(), attributes(net.minecraft.world.entity.monster.Endermite.class));
        e.put(ENDER_DRAGON.get(), attributes(net.minecraft.world.entity.boss.enderdragon.EnderDragon.class));
        e.put(EVOKER.get(), attributes(net.minecraft.world.entity.monster.illager.Evoker.class));
        e.put(FOX.get(), attributes(net.minecraft.world.entity.animal.fox.Fox.class));
        e.put(FROG.get(), attributes(net.minecraft.world.entity.animal.frog.Frog.class));
        e.put(GHAST.get(), attributes(net.minecraft.world.entity.monster.Ghast.class));
        e.put(HAPPY_GHAST.get(), attributes(net.minecraft.world.entity.animal.happyghast.HappyGhast.class));
        e.put(GIANT.get(), attributes(net.minecraft.world.entity.monster.Giant.class));
        e.put(GLOW_SQUID.get(), attributes(net.minecraft.world.entity.animal.squid.GlowSquid.class));
        e.put(GOAT.get(), attributes(net.minecraft.world.entity.animal.goat.Goat.class));
        e.put(GUARDIAN.get(), attributes(net.minecraft.world.entity.monster.Guardian.class));
        e.put(HOGLIN.get(), attributes(net.minecraft.world.entity.monster.hoglin.Hoglin.class));
        e.put(HORSE.get(), attributes(net.minecraft.world.entity.animal.equine.Horse.class));
        e.put(HUSK.get(), attributes(net.minecraft.world.entity.monster.zombie.Husk.class));
        e.put(ILLUSIONER.get(), attributes(net.minecraft.world.entity.monster.illager.Illusioner.class));
        e.put(IRON_GOLEM.get(), attributes(net.minecraft.world.entity.animal.golem.IronGolem.class));
        e.put(LLAMA.get(), attributes(net.minecraft.world.entity.animal.equine.Llama.class));
        e.put(MAGMA_CUBE.get(), attributes(net.minecraft.world.entity.monster.cubemob.MagmaCube.class));
        e.put(MOOSHROOM.get(), attributes(net.minecraft.world.entity.animal.cow.MushroomCow.class));
        e.put(MULE.get(), attributes(net.minecraft.world.entity.animal.equine.Mule.class));
        e.put(NAUTILUS.get(), attributes(net.minecraft.world.entity.animal.nautilus.Nautilus.class));
        e.put(OCELOT.get(), attributes(net.minecraft.world.entity.animal.feline.Ocelot.class));
        e.put(PANDA.get(), attributes(net.minecraft.world.entity.animal.panda.Panda.class));
        e.put(PARCHED.get(), attributes(net.minecraft.world.entity.monster.skeleton.Parched.class));
        e.put(PARROT.get(), attributes(net.minecraft.world.entity.animal.parrot.Parrot.class));
        e.put(PHANTOM.get(), attributes(net.minecraft.world.entity.monster.Phantom.class));
        e.put(PIG.get(), attributes(net.minecraft.world.entity.animal.pig.Pig.class));
        e.put(PIGLIN.get(), attributes(net.minecraft.world.entity.monster.piglin.Piglin.class));
        e.put(PIGLIN_BRUTE.get(), attributes(net.minecraft.world.entity.monster.piglin.PiglinBrute.class));
        e.put(PILLAGER.get(), attributes(net.minecraft.world.entity.monster.illager.Pillager.class));
        e.put(POLAR_BEAR.get(), attributes(net.minecraft.world.entity.animal.polarbear.PolarBear.class));
        e.put(PUFFERFISH.get(), attributes(net.minecraft.world.entity.animal.fish.Pufferfish.class));
        e.put(RABBIT.get(), attributes(net.minecraft.world.entity.animal.rabbit.Rabbit.class));
        e.put(RAVAGER.get(), attributes(net.minecraft.world.entity.monster.Ravager.class));
        e.put(SALMON.get(), attributes(net.minecraft.world.entity.animal.fish.Salmon.class));
        e.put(SHEEP.get(), attributes(net.minecraft.world.entity.animal.sheep.Sheep.class));
        e.put(SHULKER.get(), attributes(net.minecraft.world.entity.monster.Shulker.class));
        e.put(SILVERFISH.get(), attributes(net.minecraft.world.entity.monster.Silverfish.class));
        e.put(SKELETON.get(), attributes(net.minecraft.world.entity.monster.skeleton.Skeleton.class));
        e.put(SKELETON_HORSE.get(), attributes(net.minecraft.world.entity.animal.equine.SkeletonHorse.class));
        e.put(SLIME.get(), attributes(net.minecraft.world.entity.monster.cubemob.Slime.class));
        e.put(SNIFFER.get(), attributes(net.minecraft.world.entity.animal.sniffer.Sniffer.class));
        e.put(SNOW_GOLEM.get(), attributes(net.minecraft.world.entity.animal.golem.SnowGolem.class));
        e.put(SPIDER.get(), attributes(net.minecraft.world.entity.monster.spider.Spider.class));
        e.put(SQUID.get(), attributes(net.minecraft.world.entity.animal.squid.Squid.class));
        e.put(STRAY.get(), attributes(net.minecraft.world.entity.monster.skeleton.Stray.class));
        e.put(STRIDER.get(), attributes(net.minecraft.world.entity.monster.Strider.class));
        e.put(SULFUR_CUBE.get(), attributes(net.minecraft.world.entity.monster.cubemob.SulfurCube.class));
        e.put(TADPOLE.get(), attributes(net.minecraft.world.entity.animal.frog.Tadpole.class));
        e.put(TRADER_LLAMA.get(), attributes(net.minecraft.world.entity.animal.equine.TraderLlama.class));
        e.put(TROPICAL_FISH.get(), attributes(net.minecraft.world.entity.animal.fish.TropicalFish.class));
        e.put(TURTLE.get(), attributes(net.minecraft.world.entity.animal.turtle.Turtle.class));
        e.put(VEX.get(), attributes(net.minecraft.world.entity.monster.Vex.class));
        e.put(VILLAGER.get(), attributes(net.minecraft.world.entity.npc.villager.Villager.class));
        e.put(VINDICATOR.get(), attributes(net.minecraft.world.entity.monster.illager.Vindicator.class));
        e.put(WANDERING_TRADER.get(), attributes(net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader.class));
        e.put(WARDEN.get(), attributes(net.minecraft.world.entity.monster.warden.Warden.class));
        e.put(WITCH.get(), attributes(net.minecraft.world.entity.monster.Witch.class));
        e.put(WITHER.get(), attributes(net.minecraft.world.entity.boss.wither.WitherBoss.class));
        e.put(WITHER_SKELETON.get(), attributes(net.minecraft.world.entity.monster.skeleton.WitherSkeleton.class));
        e.put(WOLF.get(), attributes(net.minecraft.world.entity.animal.wolf.Wolf.class));
        e.put(ZOGLIN.get(), attributes(net.minecraft.world.entity.monster.Zoglin.class));
        e.put(ZOMBIE.get(), attributes(net.minecraft.world.entity.monster.zombie.Zombie.class));
        e.put(ZOMBIE_HORSE.get(), attributes(net.minecraft.world.entity.animal.equine.ZombieHorse.class));
        e.put(ZOMBIE_NAUTILUS.get(), attributes(net.minecraft.world.entity.animal.nautilus.ZombieNautilus.class));
        e.put(ZOMBIE_VILLAGER.get(), attributes(net.minecraft.world.entity.monster.zombie.ZombieVillager.class));
        e.put(ZOMBIFIED_PIGLIN.get(), attributes(net.minecraft.world.entity.monster.zombie.ZombifiedPiglin.class));
    }

    /** Copies the vanilla class's attribute builder (createAttributes or similar static no-arg builder), else mob defaults. */
    static AttributeSupplier attributes(Class<?> cls) {
        for (Class<?> k = cls; k != null && k != Object.class; k = k.getSuperclass()) {
            for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) || m.getParameterCount() != 0) continue;
                if (m.getReturnType() != AttributeSupplier.Builder.class) continue;
                try {
                    m.setAccessible(true);
                    return ((AttributeSupplier.Builder) m.invoke(null)).build();
                } catch (Throwable ignored) {}
            }
        }
        return net.minecraft.world.entity.Mob.createMobAttributes().add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, 3.0).build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void onSpawnPlacements(net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent event) {
        for (var holder : ENTITIES.getEntries()) {
            EntityType<?> t = holder.get();
            event.register((EntityType) t, net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, rand) -> {
                    if (level instanceof net.minecraft.world.level.ServerLevelAccessor sla
                            && com.noctra.zuckerwars.simulation.SimulationDimension.is(sla.getLevel())
                            && (reason == net.minecraft.world.entity.EntitySpawnReason.NATURAL
                                || reason == net.minecraft.world.entity.EntitySpawnReason.CHUNK_GENERATION)) {
                        return com.noctra.zuckerwars.simulation.SimulationIslandSpawner.canSpawnZborgAt(sla.getLevel(), pos, type);
                    }
                    return true;
                },
                net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
    }

    private ZborgEntities() {}
}
