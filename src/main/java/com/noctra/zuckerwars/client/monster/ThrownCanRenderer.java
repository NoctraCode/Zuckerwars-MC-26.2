package com.noctra.zuckerwars.client.monster;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noctra.zuckerwars.entity.monster.ThrownMonsterCan;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;

/** update7: the thrown M0N5T3R can tumbles end over end in flight. */
public class ThrownCanRenderer extends ThrownItemRenderer<ThrownMonsterCan> {
    public ThrownCanRenderer(EntityRendererProvider.Context ctx) { super(ctx, 1.1f, false); }

    @Override
    public void submit(ThrownItemRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.scale(1.1f, 1.1f, 1.1f);
        float t = state.ageInTicks;
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 14f));
        poseStack.mulPose(Axis.XP.rotationDegrees(t * 23f));
        state.item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        poseStack.popPose();
    }
}
