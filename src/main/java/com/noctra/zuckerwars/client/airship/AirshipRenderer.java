package com.noctra.zuckerwars.client.airship;

import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

/**
 * update11 Step 1: GeckoLib 5 renderer for SCU Airship: Galleon with Iris-safe ZuckerGlowLayer.
 * Large 50x52 block Victorian steampunk galleon + white dirigible balloon.
 */
public class AirshipRenderer extends GeoEntityRenderer<AirshipEntity, EntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_airship_galleon");

    public AirshipRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
        this.shadowRadius = 0.0f;
    }

    /**
     * t51u Step 1: the exported galleon model points its bow toward model -Z, which GeckoLib's 180-yaw render maps to the
     * opposite side of the ship's travel direction (local -Z). An extra half turn makes the bow face the direction of travel
     * and lines the visual helm (+7), stairs and ramp up with the local-space deck physics and hardpoints.
     */
    public static final float MODEL_FLIP_DEG = 180.0f;

    @Override
    protected void applyRotations(com.geckolib.renderer.base.RenderPassInfo<EntityRenderState> renderPassInfo,
                                  com.mojang.blaze3d.vertex.PoseStack poseStack, float nativeScale) {
        super.applyRotations(renderPassInfo, poseStack, nativeScale);
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(MODEL_FLIP_DEG));
    }

    @Override
    public boolean shouldRender(AirshipEntity entity, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        // Large 50-block airship should never be frustum-culled prematurely
        return entity.distanceToSqr(x, y, z) < 512.0 * 512.0;
    }
}
