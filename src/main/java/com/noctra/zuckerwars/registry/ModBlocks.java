package com.noctra.zuckerwars.registry;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.world.portal.BossPortalBlock;
import com.noctra.zuckerwars.world.portal.BossPortalBlockEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks + block entities. The boss portal block has no item (it only exists while a Grand Admiral portal is open). */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Zuckerwars.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Zuckerwars.MODID);

    public static final DeferredBlock<BossPortalBlock> BOSS_PORTAL = BLOCKS.registerBlock("boss_portal", BossPortalBlock::new,
        p -> p.noCollision().strength(-1.0f, 3600000.0f).noLootTable().lightLevel(s -> 11).pushReaction(PushReaction.BLOCK)
            .noOcclusion().noTerrainParticles().sound(SoundType.GLASS));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BossPortalBlockEntity>> BOSS_PORTAL_BE = BLOCK_ENTITIES.register("boss_portal",
        () -> new BlockEntityType<>(BossPortalBlockEntity::new, BOSS_PORTAL.get()));

    /** update4: SCU Beacon (white/black Zuckerborg-tech beacon; drops itself, pickaxe). */
    public static final DeferredBlock<com.noctra.zuckerwars.block.scu.ScuBeaconBlock> SCU_BEACON = BLOCKS.registerBlock("scu_beacon", com.noctra.zuckerwars.block.scu.ScuBeaconBlock::new,
        p -> p.strength(5.0f, 1200.0f).noOcclusion().lightLevel(s -> 15).sound(SoundType.NETHERITE_BLOCK).mapColor(net.minecraft.world.level.material.MapColor.SNOW));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity>> SCU_BEACON_BE = BLOCK_ENTITIES.register("scu_beacon",
        () -> new BlockEntityType<>(com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity::new, SCU_BEACON.get()));

    /** update6: Satellite Dish core (black/blue command-block look; GeckoLib dish above; drops itself, pickaxe). */
    public static final DeferredBlock<com.noctra.zuckerwars.block.dish.SatelliteDishBlock> SATELLITE_DISH = BLOCKS.registerBlock("satellite_dish", com.noctra.zuckerwars.block.dish.SatelliteDishBlock::new,
        p -> p.strength(5.0f, 1200.0f).requiresCorrectToolForDrops().noOcclusion().lightLevel(s -> 7).sound(SoundType.NETHERITE_BLOCK).mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.noctra.zuckerwars.block.dish.SatelliteDishBlockEntity>> SATELLITE_DISH_BE = BLOCK_ENTITIES.register("satellite_dish",
        () -> new BlockEntityType<>(com.noctra.zuckerwars.block.dish.SatelliteDishBlockEntity::new, SATELLITE_DISH.get()));

    /** update7: ZCU Beacon (Zuckerborg version of the SCU Beacon). */
    public static final DeferredBlock<com.noctra.zuckerwars.block.zcu.ZcuBeaconBlock> ZCU_BEACON = BLOCKS.registerBlock("zcu_beacon", com.noctra.zuckerwars.block.zcu.ZcuBeaconBlock::new,
        p -> p.strength(5.0f, 1200.0f).noOcclusion().lightLevel(s -> 15).sound(SoundType.NETHERITE_BLOCK).mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.noctra.zuckerwars.block.zcu.ZcuBeaconBlockEntity>> ZCU_BEACON_BE = BLOCK_ENTITIES.register("zcu_beacon",
        () -> new BlockEntityType<>(com.noctra.zuckerwars.block.zcu.ZcuBeaconBlockEntity::new, ZCU_BEACON.get()));

    /** update8-fixes (Step 6): Placeable & minable Portable AI Sentry Turret block (drops itself, Dispenser-style inventory, redstone-powered). */
    public static final DeferredBlock<com.noctra.zuckerwars.block.turret.PortableSentryBlock> PORTABLE_AI_SENTRY_TURRET = BLOCKS.registerBlock("portable_ai_sentry_turret",
        com.noctra.zuckerwars.block.turret.PortableSentryBlock::new,
        p -> p.strength(2.5f, 12.0f).noOcclusion().sound(SoundType.METAL).mapColor(net.minecraft.world.level.material.MapColor.METAL));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity>> PORTABLE_AI_SENTRY_TURRET_BE = BLOCK_ENTITIES.register("portable_ai_sentry_turret",
        () -> new BlockEntityType<>(com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity::new, PORTABLE_AI_SENTRY_TURRET.get()));

    /** update10 (Step 2): Placeable & minable High Voltage AI Sentry Turret block. */
    public static final DeferredBlock<com.noctra.zuckerwars.block.turret.HighVoltageSentryBlock> HIGH_VOLTAGE_AI_SENTRY_TURRET = BLOCKS.registerBlock("high_voltage_ai_sentry_turret",
        com.noctra.zuckerwars.block.turret.HighVoltageSentryBlock::new,
        p -> p.strength(2.5f, 12.0f).noOcclusion().sound(SoundType.METAL).mapColor(net.minecraft.world.level.material.MapColor.METAL));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.noctra.zuckerwars.block.turret.HighVoltageSentryBlockEntity>> HIGH_VOLTAGE_AI_SENTRY_TURRET_BE = BLOCK_ENTITIES.register("high_voltage_ai_sentry_turret",
        () -> new BlockEntityType<>(com.noctra.zuckerwars.block.turret.HighVoltageSentryBlockEntity::new, HIGH_VOLTAGE_AI_SENTRY_TURRET.get()));

    /** update9 (Step 7): Placeable 3x3 animated rotating "Simulated Z Cube" block + structural parts. */
    public static final DeferredBlock<com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlock> SIMULATED_Z_CUBE = BLOCKS.registerBlock("simulated_z_cube",
        com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlock::new,
        p -> p.strength(3.0f, 120.0f).noOcclusion().lightLevel(s -> 12).sound(SoundType.AMETHYST).mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));

    public static final DeferredBlock<com.noctra.zuckerwars.block.zcube.SimulatedZCubePartBlock> SIMULATED_Z_CUBE_PART = BLOCKS.registerBlock("simulated_z_cube_part",
        com.noctra.zuckerwars.block.zcube.SimulatedZCubePartBlock::new,
        p -> p.strength(3.0f, 120.0f).noOcclusion().noLootTable().lightLevel(s -> 10).sound(SoundType.AMETHYST).mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlockEntity>> SIMULATED_Z_CUBE_BE = BLOCK_ENTITIES.register("simulated_z_cube",
        () -> new BlockEntityType<>(com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlockEntity::new, SIMULATED_Z_CUBE.get()));

    /** update11 (Step 2): Placeable/minable AI Sentry Cannon block & BlockEntity. */
    public static final DeferredBlock<com.noctra.zuckerwars.block.turret.AiSentryCannonBlock> AI_SENTRY_CANNON = BLOCKS.registerBlock(
        "ai_sentry_cannon", com.noctra.zuckerwars.block.turret.AiSentryCannonBlock::new,
        p -> p.strength(4.0f, 12.0f).noOcclusion());
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.noctra.zuckerwars.block.turret.AiSentryCannonBlockEntity>> AI_SENTRY_CANNON_BE = BLOCK_ENTITIES.register(
        "ai_sentry_cannon", () -> new BlockEntityType<>(com.noctra.zuckerwars.block.turret.AiSentryCannonBlockEntity::new, AI_SENTRY_CANNON.get()));

    private ModBlocks() {}
}
