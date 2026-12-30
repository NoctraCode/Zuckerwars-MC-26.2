package com.noctra.zuckerwars.client.admiral;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralBolt;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

/** Laser bolt: a GPU energy streak along its velocity (no texture, no particles). */
public class AdmiralBoltRenderer extends EntityRenderer<AdmiralBolt, AdmiralBoltRenderer.State> {
    public static class State extends EntityRenderState {
        public Vec3 dir = new Vec3(0, 0, 1);
        public int phase = 1;
    }

    public AdmiralBoltRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(AdmiralBolt bolt, State state, float partialTicks) {
        super.extractRenderState(bolt, state, partialTicks);
        Vec3 v = bolt.getDeltaMovement();
        state.dir = v.lengthSqr() > 1.0E-6 ? v.normalize() : bolt.getLookAngle();
        state.phase = bolt.phase();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        Vec3 camLocal = camera.pos.subtract(state.x, state.y, state.z);
        Vec3 dir = state.dir;
        int phase = state.phase;
        if (VfxRenderTypes.mode() == com.noctra.zuckerwars.vfx.VfxMode.VANILLA) { super.submit(state, poseStack, collector, camera); return; } // vanilla particles (VanillaVfx)
        VfxRenderTypes.submit(collector, poseStack, VfxRenderTypes.energy(), ((pose, vc) -> {
            try {
                VfxManager.Geo g = new VfxManager.Geo(pose, vc, camLocal);
                Vec3 head = dir.scale(0.4), tail = dir.scale(-1.6);
                g.strip(head, tail, 0.22f, VfxManager.core(phase), 0.75f);
                g.strip(head, tail.scale(0.6), 0.08f, VfxManager.hot(phase), 1f);
                g.glow(head, 0.35f, VfxManager.hot(phase), 0.8f);
            } catch (Throwable ignored) {
                // never crash the frame for a cosmetic
            }
        }));
        super.submit(state, poseStack, collector, camera);
    }
}
