package com.noctra.zuckerwars.client;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.admiral.AdmiralBoltRenderer;
import com.noctra.zuckerwars.client.admiral.AdmiralClientFx;
import com.noctra.zuckerwars.client.admiral.BossMusicClient;
import com.noctra.zuckerwars.client.admiral.GrandAdmiralRenderer;
import com.noctra.zuckerwars.client.admiral.LocatorCache;
import com.noctra.zuckerwars.client.distant.DistantClient;
import com.noctra.zuckerwars.client.portal.BossPortalRenderer;
import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.network.BossMusicPayloads;
import com.noctra.zuckerwars.network.DistantPayloads;
import com.noctra.zuckerwars.network.VfxPayload;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Client entry point: renderers, payload handlers, GPU VFX, distant proxies, keyframe hooks. Never loaded on a dedicated server. */
@Mod(value = Zuckerwars.MODID, dist = Dist.CLIENT)
public class ZuckerwarsClient {
    public ZuckerwarsClient(IEventBus modBus, ModContainer container) {
        modBus.addListener(ZuckerwarsClient::onRenderers);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent e) -> com.noctra.zuckerwars.client.scu.ZcuFxClient.onSubmit(e));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor e) -> com.noctra.zuckerwars.client.scu.ZcuFxClient.onFogColor(e));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> com.noctra.zuckerwars.client.scu.ZcuFxClient.tick());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles e) -> {
            try {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                var pl = mc.player;
                if (pl == null || !pl.isFallFlying() || !com.noctra.zuckerwars.client.propulsion.PropulsionClient.boosting(pl)) return;
                double amt = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.propulsionScreenShake();
                if (amt <= 0) return;
                float pt = (float) e.getPartialTick();
                float k = com.noctra.zuckerwars.client.propulsion.PropulsionClient.intensity(pl, pt);
                float t = (pl.tickCount + pt);
                float a = (float) (amt * 1.6 * k * k);
                e.setYaw(e.getYaw() + a * (float) Math.sin(t * 2.9));
                e.setPitch(e.getPitch() + a * 0.7f * (float) Math.sin(t * 3.7 + 1.3));
                e.setRoll(e.getRoll() + a * 0.8f * (float) Math.sin(t * 2.3 + 0.4));
            } catch (Throwable ignored) {}
        });
        modBus.addListener(ZuckerwarsClient::onPayloadHandlers);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) -> {
            e.register(com.noctra.zuckerwars.registry.ModMenus.SCU_BEACON.get(), com.noctra.zuckerwars.client.scu.ScuBeaconScreen::new);
            e.register(com.noctra.zuckerwars.registry.ModMenus.SENTRY_TURRET.get(), com.noctra.zuckerwars.client.turret.SentryTurretScreen::new);
            e.register(com.noctra.zuckerwars.registry.ModMenus.AIRSHIP.get(), com.noctra.zuckerwars.client.airship.AirshipScreen::new);
            e.register(com.noctra.zuckerwars.registry.ModMenus.AIRSHIP_NAV.get(), com.noctra.zuckerwars.client.airship.AirshipNavScreen::new);
        });
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers e) -> {
            com.noctra.zuckerwars.client.zborg.ZborgClient.addLayers(e);
            for (var skin : e.getSkins()) {
                net.minecraft.client.renderer.entity.player.AvatarRenderer<net.minecraft.client.player.AbstractClientPlayer> r = e.getPlayerRenderer(skin);
                if (r != null) r.addLayer(new com.noctra.zuckerwars.client.propulsion.PropulsionRocketLayer(r));
                if (r != null) r.addLayer(new com.noctra.zuckerwars.client.chromatic.ChromaticArmorLayer(r));
                if (r != null) r.addLayer(new com.noctra.zuckerwars.client.monster.MonsterOutlineLayer(r, skin == net.minecraft.world.entity.player.PlayerModelType.SLIM));
            }
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) -> e.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR,
            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "propulsion_meter"), com.noctra.zuckerwars.client.propulsion.PropulsionClient::renderHud));
        // update5: SCU glitch screen (above every HUD layer), glitch item name tooltip, SCU sky (no dark void disc)
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) -> e.registerAboveAll(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "scu_glitch"), com.noctra.zuckerwars.client.scu.ScuGlitchOverlay::render));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent e) ->
            e.register(com.noctra.zuckerwars.client.scu.GlitchNameTooltip.Name.class, com.noctra.zuckerwars.client.scu.GlitchNameTooltip::create));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent e) ->
            e.register(com.noctra.zuckerwars.client.scu.GlitchNameTooltip.MonsterName.class, com.noctra.zuckerwars.client.scu.GlitchNameTooltip::createMonster));
        // update6: M0N5T3R screen effects (below every HUD layer; the monochrome pass is a GUI picture-in-picture), dish screen flash
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) -> {
            e.registerBelowAll(net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "m0n5t3r"), com.noctra.zuckerwars.client.monster.MonsterScreenFx::render);
            e.registerAboveAll(net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "dish_flash"), com.noctra.zuckerwars.client.dish.DishClient::renderFlash);
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent e) ->
            e.register(com.noctra.zuckerwars.client.monster.MonoPip.State.class, com.noctra.zuckerwars.client.monster.MonoPip.Renderer::new));
        NeoForge.EVENT_BUS.addListener(com.noctra.zuckerwars.client.monster.MonsterClient::onFov);
        com.noctra.zuckerwars.vfx.VfxSide.vanilla = () -> VfxRenderTypes.mode() != com.noctra.zuckerwars.vfx.VfxMode.GPU;
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterCustomEnvironmentEffectRendererEvent e) ->
            { e.registerSkyboxRenderer(com.noctra.zuckerwars.world.scu.ScuDimension.SKYBOX, new com.noctra.zuckerwars.client.scu.ScuSkyRenderer()); e.registerSkyboxRenderer(com.noctra.zuckerwars.simulation.SimulationDimension.SKYBOX, new com.noctra.zuckerwars.client.scu.SimulationSkyRenderer()); });
        NeoForge.EVENT_BUS.addListener(com.noctra.zuckerwars.client.scu.GlitchNameTooltip::onGather);
        NeoForge.EVENT_BUS.addListener(com.noctra.zuckerwars.client.airship.ZbGalleonWeaponBarsHud::onBossBar);
        AdmiralClientFx.install();
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() -> { VfxRenderTypes.registerWithIris(); VfxRenderTypes.logStartup(); }));
        if (Boolean.getBoolean("zuckerwars.devAutoTest")) DevAutoTest.install();
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, com.noctra.zuckerwars.config.ZuckerwarsClientConfig.SPEC);
        modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Loading e) -> com.noctra.zuckerwars.config.ZuckerwarsClientConfig.onConfig(e));
        modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading e) -> com.noctra.zuckerwars.config.ZuckerwarsClientConfig.onConfig(e));
        container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class, (mod, parent) -> new ZuckerwarsConfigScreen(mod, parent));
        com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralAnim.resolver = ZuckerwarsClient::resolveAnim;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            BossMusicClient.tick();
            com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.tick();
            com.noctra.zuckerwars.client.airship.AirshipJukeboxClient.tick();
            com.noctra.zuckerwars.client.chromatic.ChromaticClient.tick();
            com.noctra.zuckerwars.client.propulsion.PropulsionClient.tick();
            VfxManager.tick();
            DistantClient.tick();
            com.noctra.zuckerwars.client.scu.ScuBeamClient.tick();
            com.noctra.zuckerwars.client.scu.ScuPortalClient.tick();
            com.noctra.zuckerwars.client.scu.ScuGlitchOverlay.tick();
            com.noctra.zuckerwars.client.monster.MonsterClient.tick();
            com.noctra.zuckerwars.client.dish.DishClient.tick();
            com.noctra.zuckerwars.client.airship.AirshipInputClient.tick();
            syncSimulationClouds();
        });
        NeoForge.EVENT_BUS.addListener((SubmitCustomGeometryEvent e) -> {
            VfxManager.onSubmit(e);
            DistantClient.onSubmit(e);
            com.noctra.zuckerwars.client.scu.ScuBeamClient.onSubmit(e);
            com.noctra.zuckerwars.client.scu.ScuPortalClient.onSubmit(e);
            com.noctra.zuckerwars.client.monster.MonsterClient.onSubmit(e);
            com.noctra.zuckerwars.client.dish.DishClient.onSubmit(e);
            com.noctra.zuckerwars.client.scu.SimulationSkyVfx.onSubmit(e);
            com.noctra.zuckerwars.client.turret.TurretVfxClient.onSubmit(e);
            com.noctra.zuckerwars.client.chromatic.ChromaticWorldVfx.onSubmit(e);
            com.noctra.zuckerwars.client.turret.HighVoltageVfxClient.onSubmit(e);
            com.noctra.zuckerwars.client.airship.AirshipVfxClient.onSubmit(e);
            com.noctra.zuckerwars.client.turret.PlasmaCannonVfxClient.onSubmit(e);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent e) -> {
            if (com.noctra.zuckerwars.simulation.SimulationDimension.is(e.getLevel())) e.getRenderState().cloudColor = 0;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderHandEvent e) -> {
            if (e.getItemStack().is(com.noctra.zuckerwars.registry.ModItems.ROTARY_ARROW_MINIGUN.get())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((SelectMusicEvent e) -> { if (BossMusicClient.audible() || com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.audible() || com.noctra.zuckerwars.client.airship.AirshipJukeboxClient.suppressesVanillaMusic()) e.setMusic(null); });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> { if (e.getLevel().isClientSide()) clearSession(); });
        com.noctra.zuckerwars.client.turret.HighVoltageVfxClient.register();
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.stopAll(); clearSession(); com.noctra.zuckerwars.client.turret.HighVoltageVfxClient.clear(); VfxRenderTypes.reset(); });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone e) -> { VfxManager.clear(); DistantClient.clear(); com.noctra.zuckerwars.client.scu.ScuBeamClient.clear(); com.noctra.zuckerwars.client.scu.ScuPortalClient.clear(); });
    }

    /** update3: name lookup in GeckoLib's baked animation cache: full clip name for a short name in the given file, or null. */
    static String resolveAnim(String file, String shortName) {
        try {
            var cache = com.geckolib.cache.GeckoLibResources.getBakedAnimations().cache();
            for (var e : cache.entrySet()) {
                if (!e.getKey().getPath().endsWith(file)) continue;
                var names = e.getValue().animations().keySet();
                for (String n : names) if (n.equals("animation." + file + "." + shortName)) return n;
                for (String n : names) if (n.endsWith("." + shortName)) return n;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static net.minecraft.client.CloudStatus savedCloudStatus;

    private static void syncSimulationClouds() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        boolean inSim = mc.level != null && com.noctra.zuckerwars.simulation.SimulationDimension.is(mc.level);
        if (inSim) {
            if (savedCloudStatus == null) {
                savedCloudStatus = mc.options.cloudStatus().get();
                if (savedCloudStatus != net.minecraft.client.CloudStatus.OFF) {
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                }
            }
        } else if (savedCloudStatus != null) {
            mc.options.cloudStatus().set(savedCloudStatus);
            savedCloudStatus = null;
        }
    }

    static void clearSession() {
        if (savedCloudStatus != null) {
            net.minecraft.client.Minecraft.getInstance().options.cloudStatus().set(savedCloudStatus);
            savedCloudStatus = null;
        }
        com.noctra.zuckerwars.client.propulsion.PropulsionClient.clear();
        com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralAnim.clearResolved();
        com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube.clearAnimCache();
        BossMusicClient.stopAll();
        com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.stopAll();
        VfxManager.clear();
        DistantClient.clear();
        com.noctra.zuckerwars.client.scu.ScuBeamClient.clear();
        com.noctra.zuckerwars.client.scu.ScuPortalClient.clear();
        com.noctra.zuckerwars.client.scu.ScuGlitchOverlay.clear();
        com.noctra.zuckerwars.client.monster.MonsterClient.clear();
        com.noctra.zuckerwars.client.dish.DishClient.clear();
        LocatorCache.clear();
    }

    static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get(), GrandAdmiralRenderer::new);
        e.registerEntityRenderer(ModEntities.ADMIRAL_BOLT.get(), AdmiralBoltRenderer::new);
        e.registerEntityRenderer(ModEntities.ZUCKERBORG_CUBE.get(), com.noctra.zuckerwars.client.admiral.ZuckerborgCubeRenderer::new);
        e.registerBlockEntityRenderer(ModBlocks.BOSS_PORTAL_BE.get(), BossPortalRenderer::new);
        e.registerBlockEntityRenderer(ModBlocks.SATELLITE_DISH_BE.get(), com.noctra.zuckerwars.client.dish.SatelliteDishRenderer::new);
        e.registerEntityRenderer(ModEntities.SATELLITE_CRASH.get(), com.noctra.zuckerwars.client.dish.SatelliteCrashRenderer::new);
        com.noctra.zuckerwars.client.zborg.ZborgClient.register(e);
        e.registerEntityRenderer(ModEntities.SIMULATION_Z_CUBE.get(), com.noctra.zuckerwars.client.zborg.SimulationZCubeRenderer::new);
        e.registerEntityRenderer(ModEntities.THROWN_M0N5T3R.get(), com.noctra.zuckerwars.client.monster.ThrownCanRenderer::new);
        e.registerEntityRenderer(ModEntities.ZUCKERBORG_TURRET.get(), ctx -> new com.noctra.zuckerwars.client.turret.TurretRenderer<>(ctx, false));
        e.registerEntityRenderer(ModEntities.PORTABLE_SENTRY_TURRET.get(), ctx -> new com.noctra.zuckerwars.client.turret.TurretRenderer<>(ctx, true));
        e.registerEntityRenderer(ModEntities.ZUCKERBORG_HIGH_VOLTAGE_TURRET.get(), com.noctra.zuckerwars.client.turret.HighVoltageTurretRenderer::new);
        e.registerEntityRenderer(ModEntities.HIGH_VOLTAGE_SENTRY_TURRET.get(), com.noctra.zuckerwars.client.turret.HighVoltageTurretRenderer::new);
        e.registerEntityRenderer(ModEntities.TURRET_ARROW.get(), com.noctra.zuckerwars.client.turret.TurretLightningArrowRenderer::new);
        e.registerEntityRenderer(ModEntities.KEVIN_DRAGONBORG.get(), com.noctra.zuckerwars.client.kevin.KevinDragonborgRenderer::new);
        e.registerEntityRenderer(ModEntities.KEVIN_LIGHTNING_CHARGE.get(), com.noctra.zuckerwars.client.kevin.KevinLightningChargeRenderer::new);
        e.registerBlockEntityRenderer(ModBlocks.SIMULATED_Z_CUBE_BE.get(), com.noctra.zuckerwars.client.zcube.SimulatedZCubeBlockRenderer::new);
        e.registerEntityRenderer(ModEntities.SCU_AIRSHIP_GALLEON.get(), com.noctra.zuckerwars.client.airship.AirshipRenderer::new);
        e.registerEntityRenderer(ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get(), com.noctra.zuckerwars.client.airship.ZuckerborgAirshipRenderer::new);
        e.registerEntityRenderer(ModEntities.AI_SENTRY_CANNON.get(), com.noctra.zuckerwars.client.turret.AiSentryCannonRenderer::new);
        e.registerEntityRenderer(ModEntities.PLASMA_CANNON_ORB.get(), com.noctra.zuckerwars.client.turret.PlasmaCannonOrbRenderer::new);
    }

    static void onPayloadHandlers(RegisterClientPayloadHandlersEvent e) {
        e.register(BossMusicPayloads.Start.TYPE, (p, ctx) -> BossMusicClient.onStart(p));
        e.register(BossMusicPayloads.Pos.TYPE, (p, ctx) -> BossMusicClient.onPos(p));
        e.register(BossMusicPayloads.Stop.TYPE, (p, ctx) -> BossMusicClient.onStop(p));
        e.register(VfxPayload.TYPE, (p, ctx) -> VfxManager.onPayload(p));
        e.register(DistantPayloads.Update.TYPE, (p, ctx) -> DistantClient.onUpdate(p));
        e.register(DistantPayloads.Remove.TYPE, (p, ctx) -> DistantClient.onRemove(p));
        e.register(com.noctra.zuckerwars.network.ScuBeaconPayloads.Sync.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.scu.ScuBeamClient.onSync(p));
        e.register(com.noctra.zuckerwars.network.ScuBeaconPayloads.Remove.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.scu.ScuBeamClient.onRemove(p));
        e.register(com.noctra.zuckerwars.network.ScuPortalPayloads.Sync.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.scu.ScuPortalClient.onSync(p));
        e.register(com.noctra.zuckerwars.network.ScuPortalPayloads.Remove.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.scu.ScuPortalClient.onRemove(p));
        e.register(com.noctra.zuckerwars.network.ScuPortalPayloads.Glitch.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.scu.ScuGlitchOverlay.onGlitch(p));
        e.register(com.noctra.zuckerwars.network.PropulsionPayloads.State.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.propulsion.PropulsionClient.onState(p));
        e.register(com.noctra.zuckerwars.network.AirshipPayloads.GridDelta.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.airship.AirshipInputClient.onGridDelta(p));
        e.register(com.noctra.zuckerwars.network.AirshipPayloads.NavMapData.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.airship.AirshipInputClient.onNavMapData(p));
        e.register(com.noctra.zuckerwars.network.ChromaticPayloads.State.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.chromatic.ChromaticClient.onState(p));
        e.register(com.noctra.zuckerwars.network.ChromaticPayloads.MinigunShot.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.chromatic.ChromaticClient.onShot(p));
        e.register(com.noctra.zuckerwars.network.ChromaticPayloads.MinigunStop.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.chromatic.MinigunSoundClient.onStop(p.entityId()));
        e.register(com.noctra.zuckerwars.network.MonsterPayloads.State.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.monster.MonsterClient.onState(p));
        e.register(com.noctra.zuckerwars.network.MonsterPayloads.Stop.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.monster.MonsterClient.onStop(p));
        e.register(com.noctra.zuckerwars.network.DishPayloads.Flash.TYPE, (p, ctx) -> com.noctra.zuckerwars.client.dish.DishClient.onFlash(p));
    }
}
