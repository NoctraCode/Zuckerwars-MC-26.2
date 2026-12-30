package com.noctra.zuckerwars.client.turret;

import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/** update11 Step 2: GeckoLib 5 renderer for the 4x2 block AI Sentry Cannon with Iris-safe glowmask. */
public class AiSentryCannonRenderer extends GeoEntityRenderer<AiSentryCannon, LivingEntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "ai_sentry_cannon");

    public AiSentryCannonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
        this.shadowRadius = 1.2f;
    }
}
