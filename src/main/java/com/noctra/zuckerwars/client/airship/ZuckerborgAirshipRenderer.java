package com.noctra.zuckerwars.client.airship;

import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

/**
 * update15: GeckoLib 5 renderer for Zuckerborg Airship Galleon.
 * Reuses the exact SCU Airship Galleon .geo.json & .animation.json model, with the dark-blue/black
 * + glowing light-blue circuit trace texture and Iris-safe ZuckerGlowLayer.
 */
public class ZuckerborgAirshipRenderer extends GeoEntityRenderer<ZuckerborgAirshipEntity, EntityRenderState> {
    public static final Identifier MODEL_ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_airship_galleon");
    public static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/entity/zuckerborg_airship_galleon.png");

    public ZuckerborgAirshipRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(MODEL_ID) {
            @Override
            public Identifier getTextureResource(GeoRenderState renderState) {
                return TEXTURE_ID;
            }
        });
        withRenderLayer(new ZuckerGlowLayer<>(this));
        this.shadowRadius = 0.0f;
    }

    @Override
    protected void applyRotations(com.geckolib.renderer.base.RenderPassInfo<EntityRenderState> renderPassInfo,
                                  com.mojang.blaze3d.vertex.PoseStack poseStack, float nativeScale) {
        super.applyRotations(renderPassInfo, poseStack, nativeScale);
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(AirshipRenderer.MODEL_FLIP_DEG));
    }

    @Override
    public boolean shouldRender(ZuckerborgAirshipEntity entity, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return entity.distanceToSqr(x, y, z) < 512.0 * 512.0;
    }
}
