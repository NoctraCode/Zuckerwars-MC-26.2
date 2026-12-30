package com.noctra.zuckerwars.client.kevin;

import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;
import com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/**
 * update9 (Step 4): GeckoLib 5 renderer for Enderborg Dragon with Iris-safe ZuckerGlowLayer.
 */
public class KevinDragonborgRenderer extends GeoEntityRenderer<KevinDragonborg, LivingEntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "enderborg_dragon");

    public KevinDragonborgRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
        this.shadowRadius = 2.8f;
    }

    @Override
    public void addRenderData(KevinDragonborg entity, Void relatedObject, LivingEntityRenderState state, float partialTick) {
        super.addRenderData(entity, relatedObject, state, partialTick);
        state.addGeckolibData(KevinDragonborg.TICKET_AIRBORNE, entity.isAirbornePhase());
    }
}
