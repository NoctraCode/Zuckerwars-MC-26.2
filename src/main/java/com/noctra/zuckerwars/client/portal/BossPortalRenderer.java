package com.noctra.zuckerwars.client.portal;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.world.portal.BossPortalBlock;
import com.noctra.zuckerwars.world.portal.BossPortalBlockEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/** Boss portal interior cell: one swirling additive quad in the portal plane; UVs span the whole 5x8 interior so the swirl is continuous. */
public class BossPortalRenderer implements BlockEntityRenderer<BossPortalBlockEntity, BossPortalRenderer.State> {
    public static class State extends BlockEntityRenderState {
        public Direction.Axis axis = Direction.Axis.X;
        public int pu, pv;
    }

    public BossPortalRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(BossPortalBlockEntity be, State state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPosition, breakProgress);
        BlockState bs = be.getBlockState();
        if (bs.hasProperty(BossPortalBlock.AXIS)) state.axis = bs.getValue(BossPortalBlock.AXIS);
        state.pu = bs.hasProperty(BossPortalBlock.PU) ? bs.getValue(BossPortalBlock.PU) : 0;
        state.pv = bs.hasProperty(BossPortalBlock.PV) ? bs.getValue(BossPortalBlock.PV) : 0;
    }

    @Override
    public void submit(State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        RenderType type = VfxRenderTypes.portal();
        boolean bothSides = type == RenderTypes.lightning();
        float u0 = s.pu / 5f, u1 = (s.pu + 1) / 5f, v0 = 1f - (s.pv + 1) / 8f, v1 = 1f - s.pv / 8f;
        boolean xAxis = s.axis == Direction.Axis.X;
        VfxRenderTypes.submit(collector, poseStack, type, ((pose, vc) -> {
            try {
                float[][] q = xAxis
                    ? new float[][] {{0, 0, 0.5f}, {1, 0, 0.5f}, {1, 1, 0.5f}, {0, 1, 0.5f}}
                    : new float[][] {{0.5f, 0, 0}, {0.5f, 0, 1}, {0.5f, 1, 1}, {0.5f, 1, 0}};
                float[][] uv = {{u0, v1}, {u1, v1}, {u1, v0}, {u0, v0}};
                int[] order = {0, 1, 2, 3};
                for (int pass = 0; pass < (bothSides ? 2 : 1); pass++) {
                    for (int k = 0; k < 4; k++) {
                        int i = pass == 0 ? order[k] : order[3 - k];
                        vc.addVertex(pose, q[i][0], q[i][1], q[i][2]).setUv(uv[i][0], uv[i][1]).setColor(0x7F, 0xD8, 0xFF, 210);
                    }
                }
            } catch (Throwable ignored) {
                // cosmetic only
            }
        }));
    }

    @Override
    public int getViewDistance() { return 160; }
}
