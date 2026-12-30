package com.noctra.zuckerwars;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralEvents;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralGameTests;
import com.noctra.zuckerwars.distant.DistantEntitySync;
import com.noctra.zuckerwars.distant.DistantRenderRegistry;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.world.EntityChunkLoader;
import com.noctra.zuckerwars.network.ModNetwork;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.registry.ModSounds;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

// The value here must match the modId in META-INF/neoforge.mods.toml (mod_id in gradle.properties)
@Mod(Zuckerwars.MODID)
public class Zuckerwars {
    public static final String MODID = "zuckerwars";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Zuckerwars(IEventBus modEventBus, ModContainer modContainer) {
        ModSounds.SOUNDS.register(modEventBus);
        com.noctra.zuckerwars.registry.ChromaticLootModifier.SERIALIZERS.register(modEventBus);
        ModEntities.ENTITIES.register(modEventBus);
        com.noctra.zuckerwars.registry.ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.BLOCK_ENTITIES.register(modEventBus);
        com.noctra.zuckerwars.registry.ModMenus.MENUS.register(modEventBus);
        com.noctra.zuckerwars.registry.ModEffects.EFFECTS.register(modEventBus);
        com.noctra.zuckerwars.registry.ModWorldgen.CHUNK_GENERATORS.register(modEventBus);
        com.noctra.zuckerwars.simulation.SimulationContent.register(modEventBus);
        com.noctra.zuckerwars.entity.zborg.ZborgEntities.register(modEventBus);
        AdmiralGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(ModEntities::onAttributes);
        modEventBus.addListener(ModItems::onCreativeTab);
        modEventBus.addListener(ModItems::onRegisterCapabilities);
        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(EntityChunkLoader::register);
        modEventBus.addListener(this::commonSetup);
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, com.noctra.zuckerwars.config.ZuckerwarsConfig.SPEC);
        modEventBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Loading e) -> com.noctra.zuckerwars.config.ZuckerwarsConfig.onConfig(e));
        modEventBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading e) -> com.noctra.zuckerwars.config.ZuckerwarsConfig.onConfig(e));
        AdmiralEvents.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.combat.ZuckerborgDeathMessages.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.item.PropulsionDevice.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.item.ChromaticArmor.register(NeoForge.EVENT_BUS);
        DistantEntitySync.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.effect.Emp.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.world.scu.ScuPortals.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.world.zcu.ZcuPortals.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.simulation.ZborgFaction.register(modEventBus);
        com.noctra.zuckerwars.simulation.ZCubeSpawner.register();
        com.noctra.zuckerwars.effect.MonsterRush.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.simulation.SimulationIslandSpawner.register(NeoForge.EVENT_BUS);
        com.noctra.zuckerwars.simulation.ZuckerborgDungeonGen.register(NeoForge.EVENT_BUS);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("Zuckerwars common setup");
        event.enqueueWork(() -> DistantRenderRegistry.register(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get()));
    }
}
