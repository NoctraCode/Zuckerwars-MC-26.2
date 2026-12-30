package com.noctra.zuckerwars.client.turret;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

/**
 * update8 (Steps 6 & 7): 2-block-tall futuristic turret renderer with stationary armored base,
 * 360-degree rotating yoke, and pitching dispenser-style turret head on top with glowing blue circuits.
 */
public class TurretRenderer<T extends Mob> extends EntityRenderer<T, TurretRenderer.State> {
    public static final Identifier TEX_HOSTILE = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/entity/zuckerborg_turret.png");
    public static final Identifier TEX_SENTRY = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/entity/portable_sentry_turret.png");

    private final boolean sentry;

    public TurretRenderer(EntityRendererProvider.Context ctx, boolean sentry) {
        super(ctx);
        this.sentry = sentry;
        this.shadowRadius = 0.55f;
    }

    public static class State extends EntityRenderState {
        public float turretYaw;
        public float turretPitch;
        public boolean locked;
        public int flash;
        public boolean hurt;
        public boolean powered;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(T entity, State state, float pt) {
        super.extractRenderState(entity, state, pt);
        if (entity instanceof ZuckerborgTurret zt) {
            state.turretYaw = zt.turretYaw();
            state.turretPitch = zt.turretPitch();
            state.locked = zt.isLocked();
            state.flash = zt.fireFlash();
            state.powered = true;
        } else if (entity instanceof PortableSentryTurret ps) {
            state.turretYaw = ps.turretYaw();
            state.turretPitch = ps.turretPitch();
            state.locked = ps.isLocked();
            state.flash = ps.fireFlash();
            state.powered = ps.isPowered();
        }
        state.hurt = entity.hurtTime > 0;
    }

    @Override
    public void submit(State state, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, ps, collector, camera);
        Identifier tex = sentry ? TEX_SENTRY : TEX_HOSTILE;
        int light = state.lightCoords;
        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(state.hurt));
        int tint = state.hurt ? 0xFFFF8888 : 0xFFFFFFFF;

        ps.pushPose();
        // 1. Stationary armored base pedestal (y = 0.0 .. 0.95)
        collector.submitCustomGeometry(ps, RenderTypes.entityCutout(tex), (pose, vc) -> {
            // Wide lower footplate
            box(pose, vc, -0.46f, 0.00f, -0.46f, 0.46f, 0.18f, 0.46f, 0f, 0f, 0.5f, 0.25f, light, overlay, tint);
            // Armored core column
            box(pose, vc, -0.28f, 0.18f, -0.28f, 0.28f, 0.88f, 0.28f, 0f, 0.25f, 0.5f, 0.75f, light, overlay, tint);
            // 4 corner stabilizer struts
            box(pose, vc, -0.42f, 0.18f, -0.42f, -0.26f, 0.62f, -0.26f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            box(pose, vc,  0.26f, 0.18f, -0.42f,  0.42f, 0.62f, -0.26f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            box(pose, vc, -0.42f, 0.18f,  0.26f, -0.26f, 0.62f,  0.42f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            box(pose, vc,  0.26f, 0.18f,  0.26f,  0.42f, 0.62f,  0.42f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            // Glowing blue tech ring collar at base of swivel (dimmed when unpowered)
            int ringLight = state.powered ? 0xF000F0 : light;
            int ringTint = state.powered ? tint : 0xFF607080;
            box(pose, vc, -0.34f, 0.86f, -0.34f, 0.34f, 0.96f, 0.34f, 0.5f, 0.5f, 1.0f, 1.0f, ringLight, overlay, ringTint);
        });

        // 2. Rotating base / swivel yoke (rotates 360 degrees around Y)
        ps.translate(0.0f, 0.96f, 0.0f);
        ps.mulPose(Axis.YP.rotationDegrees(-state.turretYaw));
        collector.submitCustomGeometry(ps, RenderTypes.entityCutout(tex), (pose, vc) -> {
            // Rotating turntable disk
            box(pose, vc, -0.36f, 0.00f, -0.36f, 0.36f, 0.14f, 0.36f, 0f, 0f, 0.5f, 0.25f, light, overlay, tint);
            // Twin vertical yoke arms supporting the dispenser head
            box(pose, vc, -0.38f, 0.14f, -0.14f, -0.28f, 0.66f, 0.14f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            box(pose, vc,  0.28f, 0.14f, -0.14f,  0.38f, 0.66f, 0.14f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
        });

        // 3. Futuristic dispenser-style turret head on top (y ~ 1.35..2.0, pitches +-90 deg)
        ps.translate(0.0f, 0.56f, 0.0f);
        ps.mulPose(Axis.XP.rotationDegrees(state.turretPitch));
        final boolean locked = state.locked;
        final int flash = state.flash;
        collector.submitCustomGeometry(ps, RenderTypes.entityCutout(tex), (pose, vc) -> {
            // Main dispenser-cube turret housing (0.64 x 0.64 x 0.68)
            box(pose, vc, -0.32f, -0.32f, -0.34f, 0.32f, 0.32f, 0.34f, 0f, 0.25f, 0.5f, 0.75f, light, overlay, tint);
            // Glowing electric-blue circuit armor bands on left & right of dispenser head
            box(pose, vc, -0.34f, -0.12f, -0.26f, -0.32f, 0.12f, 0.26f, 0.5f, 0.5f, 1.0f, 1.0f, 0xF000F0, overlay, tint);
            box(pose, vc,  0.32f, -0.12f, -0.26f,  0.34f, 0.12f, 0.26f, 0.5f, 0.5f, 1.0f, 1.0f, 0xF000F0, overlay, tint);
            // Top sensor fin / optic lens (glows brighter when target locked)
            int opticTint = locked ? 0xFF80F8FF : tint;
            box(pose, vc, -0.12f, 0.32f, -0.18f, 0.12f, 0.44f, 0.22f, 0.5f, 0.5f, 1.0f, 1.0f, 0xF000F0, overlay, opticTint);
            // Forward dispenser aperture & futuristic turret barrel (+Z is forward in entity space)
            float recoil = flash > 0 ? -0.07f * (flash / 6.0f) : 0f;
            box(pose, vc, -0.16f, -0.16f, 0.34f, 0.16f, 0.16f, 0.42f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            box(pose, vc, -0.09f, -0.09f, 0.40f + recoil, 0.09f, 0.09f, 0.88f + recoil, 0f, 0.75f, 0.5f, 1.0f, light, overlay, tint);
            // Glowing blue lightning emitter muzzle tip
            box(pose, vc, -0.11f, -0.11f, 0.84f + recoil, 0.11f, 0.11f, 0.94f + recoil, 0.5f, 0.5f, 1.0f, 1.0f, 0xF000F0, overlay, 0xFFFFFFFF);
        });
        ps.popPose();
    }

    static void v(PoseStack.Pose pose, VertexConsumer vc, float x, float y, float z, float u, float vv, int light, int overlay, int col, float nx, float ny, float nz) {
        vc.addVertex(pose, x, y, z).setColor(col).setUv(u, vv).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    static void box(PoseStack.Pose pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1,
            float u0, float v0, float u1, float v1, int light, int overlay, int col) {
        v(pose, vc, x0, y0, z0, u0, v0, light, overlay, col, 0, 0, -1); v(pose, vc, x1, y0, z0, u1, v0, light, overlay, col, 0, 0, -1);
        v(pose, vc, x1, y1, z0, u1, v1, light, overlay, col, 0, 0, -1); v(pose, vc, x0, y1, z0, u0, v1, light, overlay, col, 0, 0, -1);
        v(pose, vc, x1, y0, z1, u0, v0, light, overlay, col, 0, 0, 1);  v(pose, vc, x0, y0, z1, u1, v0, light, overlay, col, 0, 0, 1);
        v(pose, vc, x0, y1, z1, u1, v1, light, overlay, col, 0, 0, 1);  v(pose, vc, x1, y1, z1, u0, v1, light, overlay, col, 0, 0, 1);
        v(pose, vc, x0, y0, z1, u0, v0, light, overlay, col, -1, 0, 0); v(pose, vc, x0, y0, z0, u1, v0, light, overlay, col, -1, 0, 0);
        v(pose, vc, x0, y1, z0, u1, v1, light, overlay, col, -1, 0, 0); v(pose, vc, x0, y1, z1, u0, v1, light, overlay, col, -1, 0, 0);
        v(pose, vc, x1, y0, z0, u0, v0, light, overlay, col, 1, 0, 0);  v(pose, vc, x1, y0, z1, u1, v0, light, overlay, col, 1, 0, 0);
        v(pose, vc, x1, y1, z1, u1, v1, light, overlay, col, 1, 0, 0);  v(pose, vc, x1, y1, z0, u0, v1, light, overlay, col, 1, 0, 0);
        v(pose, vc, x0, y0, z1, u0, v0, light, overlay, col, 0, -1, 0); v(pose, vc, x1, y0, z1, u1, v0, light, overlay, col, 0, -1, 0);
        v(pose, vc, x1, y0, z0, u1, v1, light, overlay, col, 0, -1, 0); v(pose, vc, x0, y0, z0, u0, v1, light, overlay, col, 0, -1, 0);
        v(pose, vc, x0, y1, z0, u0, v0, light, overlay, col, 0, 1, 0);  v(pose, vc, x1, y1, z0, u1, v0, light, overlay, col, 0, 1, 0);
        v(pose, vc, x1, y1, z1, u1, v1, light, overlay, col, 0, 1, 0);  v(pose, vc, x0, y1, z1, u0, v1, light, overlay, col, 0, 1, 0);
    }
}
