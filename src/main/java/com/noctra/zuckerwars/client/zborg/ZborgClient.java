package com.noctra.zuckerwars.client.zborg;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** update7: Zuckerborg mobs reuse the vanilla renderer of their counterpart; ZborgSkinLayer repaints them. */
public final class ZborgClient {
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void reg(EntityRenderersEvent.RegisterRenderers e, EntityType<?> type, EntityRendererProvider provider) {
        e.registerEntityRenderer((EntityType) type, provider);
    }

    public static void register(EntityRenderersEvent.RegisterRenderers e) {
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ALLAY.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.AllayRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ARMADILLO.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ArmadilloRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.AXOLOTL.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.AxolotlRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.BAT.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.BatRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.BEE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.BeeRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.BeeRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.BLAZE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.BlazeRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.LivingEntityRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.BOGGED.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.BoggedRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.BREEZE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.BreezeRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.CAMEL.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.CamelRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.CAMEL_HUSK.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.CamelHuskRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.CAT.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.CatRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.CAVE_SPIDER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.CaveSpiderRenderer(ctx) {
            { this.layers.removeIf(l -> l instanceof net.minecraft.client.renderer.entity.layers.SpiderEyesLayer); this.addLayer(zborgSpiderEyes(this)); }
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.LivingEntityRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.CHICKEN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ChickenRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.COD.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.CodRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.COPPER_GOLEM.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.CopperGolemRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.COW.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.CowRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.CowRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.CREAKING.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.CreakingRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.CREEPER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.CreeperRenderer(ctx) {
            {
                this.layers.removeIf(l -> l instanceof net.minecraft.client.renderer.entity.layers.CreeperPowerLayer);
                this.addLayer(new net.minecraft.client.renderer.entity.layers.CreeperPowerLayer(this, ctx.getModelSet()) {
                    @Override protected net.minecraft.resources.Identifier getTextureLocation() { return net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "textures/entity/zborg/creeper/creeper_armor.png"); }
                });
            }
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.CreeperRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.DOLPHIN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.DolphinRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.DONKEY.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.DonkeyRenderer<>( context, net.minecraft.client.resources.model.EquipmentClientInfo.LayerType.DONKEY_SADDLE, net.minecraft.client.model.geom.ModelLayers.DONKEY_SADDLE, net.minecraft.client.renderer.entity.DonkeyRenderer.Type.DONKEY, net.minecraft.client.renderer.entity.DonkeyRenderer.Type.DONKEY_BABY )));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.DROWNED.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.DrownedRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ELDER_GUARDIAN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ElderGuardianRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ENDERMAN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.EndermanRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ENDERMITE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.EndermiteRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ENDER_DRAGON.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.EnderDragonRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.EVOKER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.EvokerRenderer<>(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.EvokerRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.FOX.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.FoxRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.FoxRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.FROG.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.FrogRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.GHAST.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.GhastRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.HAPPY_GHAST.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.HappyGhastRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.GIANT.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.GiantMobRenderer(context, 6.0F)));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.GLOW_SQUID.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.GlowSquidRenderer( context, new net.minecraft.client.model.animal.squid.SquidModel(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.GLOW_SQUID)), new net.minecraft.client.model.animal.squid.SquidModel(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.GLOW_SQUID_BABY)) )));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.GOAT.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.GoatRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.GUARDIAN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.GuardianRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.HOGLIN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.HoglinRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.HORSE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.HorseRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.HUSK.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.HuskRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ILLUSIONER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.IllusionerRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.IllusionerRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.IRON_GOLEM.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.IronGolemRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.LLAMA.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.LlamaRenderer(context, net.minecraft.client.model.geom.ModelLayers.LLAMA, net.minecraft.client.model.geom.ModelLayers.LLAMA_BABY)));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.MAGMA_CUBE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.MagmaCubeRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.MOOSHROOM.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.MushroomCowRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.MULE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.DonkeyRenderer<>( context, net.minecraft.client.resources.model.EquipmentClientInfo.LayerType.MULE_SADDLE, net.minecraft.client.model.geom.ModelLayers.MULE_SADDLE, net.minecraft.client.renderer.entity.DonkeyRenderer.Type.MULE, net.minecraft.client.renderer.entity.DonkeyRenderer.Type.MULE_BABY )));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.NAUTILUS.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.NautilusRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.OCELOT.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.OcelotRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PANDA.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.PandaRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PARCHED.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ParchedRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PARROT.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ParrotRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PHANTOM.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.PhantomRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PIG.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.PigRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.PigRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PIGLIN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.PiglinRenderer(context, net.minecraft.client.model.geom.ModelLayers.PIGLIN, net.minecraft.client.model.geom.ModelLayers.PIGLIN_BABY, net.minecraft.client.model.geom.ModelLayers.PIGLIN_ARMOR, net.minecraft.client.model.geom.ModelLayers.PIGLIN_BABY_ARMOR)));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PIGLIN_BRUTE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.PiglinRenderer( context, net.minecraft.client.model.geom.ModelLayers.PIGLIN_BRUTE, net.minecraft.client.model.geom.ModelLayers.PIGLIN_BRUTE, net.minecraft.client.model.geom.ModelLayers.PIGLIN_BRUTE_ARMOR, net.minecraft.client.model.geom.ModelLayers.PIGLIN_BRUTE_ARMOR )));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PILLAGER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.PillagerRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.IllagerRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.POLAR_BEAR.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.PolarBearRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.PUFFERFISH.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.PufferfishRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.RABBIT.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.RabbitRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.RAVAGER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.RavagerRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SALMON.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SalmonRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SHEEP.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SheepRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SHULKER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ShulkerRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SILVERFISH.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SilverfishRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SKELETON.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SkeletonRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SKELETON_HORSE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.UndeadHorseRenderer( context, net.minecraft.client.resources.model.EquipmentClientInfo.LayerType.SKELETON_HORSE_SADDLE, net.minecraft.client.model.geom.ModelLayers.SKELETON_HORSE_SADDLE, net.minecraft.client.renderer.entity.UndeadHorseRenderer.Type.SKELETON, net.minecraft.client.renderer.entity.UndeadHorseRenderer.Type.SKELETON_BABY )));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SLIME.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SlimeRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SNIFFER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SnifferRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SNOW_GOLEM.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SnowGolemRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SPIDER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.SpiderRenderer<>(ctx) {
            { this.layers.removeIf(l -> l instanceof net.minecraft.client.renderer.entity.layers.SpiderEyesLayer); this.addLayer(zborgSpiderEyes(this)); }
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.LivingEntityRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SQUID.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.SquidRenderer<>( context, new net.minecraft.client.model.animal.squid.SquidModel(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.SQUID)), new net.minecraft.client.model.animal.squid.SquidModel(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.SQUID_BABY)) )));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.STRAY.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.StrayRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.STRIDER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.StriderRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.SULFUR_CUBE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.SulfurCubeRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.TADPOLE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.TadpoleRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.TRADER_LLAMA.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.LlamaRenderer(context, net.minecraft.client.model.geom.ModelLayers.TRADER_LLAMA, net.minecraft.client.model.geom.ModelLayers.TRADER_LLAMA_BABY)));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.TROPICAL_FISH.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.TropicalFishRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.TURTLE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.TurtleRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.VEX.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.VexRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.VILLAGER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.VillagerRenderer(ctx) {
            {
                this.layers.removeIf(l -> l instanceof net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer);
                this.addLayer(new ZborgVillagerProfessionLayer<>(this, ctx.getResourceManager(), "villager",
                    new net.minecraft.client.model.npc.VillagerModel(ctx.bakeLayer(net.minecraft.client.model.geom.ModelLayers.VILLAGER_NO_HAT)),
                    new net.minecraft.client.model.npc.VillagerModel(ctx.bakeLayer(net.minecraft.client.model.geom.ModelLayers.VILLAGER_BABY_NO_HAT))));
            }
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.VillagerRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.VINDICATOR.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (ctx -> new net.minecraft.client.renderer.entity.VindicatorRenderer(ctx) {
            @Override public net.minecraft.resources.Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.IllagerRenderState s) { return ZborgSkinLayer.remap(super.getTextureLocation(s)); }
        }));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.WANDERING_TRADER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.WanderingTraderRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.WARDEN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.WardenRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.WITCH.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.WitchRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.WITHER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.WitherBossRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.WITHER_SKELETON.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.WitherSkeletonRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.WOLF.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.WolfRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOGLIN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ZoglinRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ZombieRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE_HORSE.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.UndeadHorseRenderer( context, net.minecraft.client.resources.model.EquipmentClientInfo.LayerType.ZOMBIE_HORSE_SADDLE, net.minecraft.client.model.geom.ModelLayers.ZOMBIE_HORSE_SADDLE, net.minecraft.client.renderer.entity.UndeadHorseRenderer.Type.ZOMBIE, net.minecraft.client.renderer.entity.UndeadHorseRenderer.Type.ZOMBIE_BABY )));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE_NAUTILUS.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ZombieNautilusRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE_VILLAGER.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (net.minecraft.client.renderer.entity.ZombieVillagerRenderer::new));
        reg(e, com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIFIED_PIGLIN.get(), (net.minecraft.client.renderer.entity.EntityRendererProvider) (context -> new net.minecraft.client.renderer.entity.ZombifiedPiglinRenderer( context, net.minecraft.client.model.geom.ModelLayers.ZOMBIFIED_PIGLIN, net.minecraft.client.model.geom.ModelLayers.ZOMBIFIED_PIGLIN_BABY, net.minecraft.client.model.geom.ModelLayers.ZOMBIFIED_PIGLIN_ARMOR, net.minecraft.client.model.geom.ModelLayers.ZOMBIFIED_PIGLIN_BABY_ARMOR )));
    }

    static <M extends net.minecraft.client.model.monster.spider.SpiderModel> net.minecraft.client.renderer.entity.layers.EyesLayer<net.minecraft.client.renderer.entity.state.LivingEntityRenderState, M> zborgSpiderEyes(
            net.minecraft.client.renderer.entity.RenderLayerParent<net.minecraft.client.renderer.entity.state.LivingEntityRenderState, M> parent) {
        final net.minecraft.client.renderer.rendertype.RenderType rt = net.minecraft.client.renderer.rendertype.RenderTypes.eyes(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.noctra.zuckerwars.Zuckerwars.MODID, "textures/entity/zborg/spider/spider_eyes.png"));
        return new net.minecraft.client.renderer.entity.layers.EyesLayer<>(parent) {
            @Override public net.minecraft.client.renderer.rendertype.RenderType renderType() { return rt; }
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addLayers(EntityRenderersEvent.AddLayers e) {
        for (EntityType<?> z : com.noctra.zuckerwars.entity.zborg.ZborgEntities.VANILLA_OF.keySet()) {
            try {
                Object r = e.getRenderer((EntityType) z);
                if (r instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer lr) {
                    lr.addLayer(new ZborgSkinLayer(lr));
                }
            } catch (Throwable t) {
                com.noctra.zuckerwars.Zuckerwars.LOGGER.warn("Zuckerborg skin layer failed for {}", z, t);
            }
        }
    }

    private ZborgClient() {}
}
