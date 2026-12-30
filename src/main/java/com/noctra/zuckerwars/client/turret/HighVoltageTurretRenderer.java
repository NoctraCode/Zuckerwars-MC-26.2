package com.noctra.zuckerwars.client.turret;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret;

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
 * update10 (Steps 1 & 2): Shared 2-block-tall futuristic High Voltage Turret renderer.
 * Stationary armored base, 360-degree rotating yoke, pitching dispenser-style turret head on top,
 * and a futuristic Tesla coil assembly mounted on the end of the barrel (primary induction windings,
 * copper/cyan coil rings, toroidal top-load capacitor ring, and glowing discharge electrode).
 */
public class HighVoltageTurretRenderer<T extends Mob> extends EntityRenderer<T, HighVoltageTurretRenderer.State> {
    public static final Identifier TEX_HV = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/entity/high_voltage_turret.png");

    public HighVoltageTurretRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.55f;
    }

    public static class State extends EntityRenderState {
        public float turretYaw;
        public float turretPitch;
        public boolean locked;
        public boolean firing;
        public boolean hurt;
        public boolean powered;
        public float age;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(T entity, State state, float pt) {
        super.extractRenderState(entity, state, pt);
        if (entity instanceof ZuckerborgHighVoltageTurret hv) {
            state.turretYaw = hv.turretYaw();
            state.turretPitch = hv.turretPitch();
            state.locked = hv.isLocked();
            state.firing = hv.isFiring();
            state.powered = true;
        } else if (entity instanceof HighVoltageSentryTurret hs) {
            state.turretYaw = hs.turretYaw();
            state.turretPitch = hs.turretPitch();
            state.locked = hs.isLocked();
            state.firing = hs.isFiring();
            state.powered = hs.isPowered();
        }
        state.hurt = entity.hurtTime > 0;
        state.age = entity.tickCount + pt;
    }

    @Override
    public void submit(State state, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, ps, collector, camera);
        int light = state.lightCoords;
        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(state.hurt));
        int tint = state.hurt ? 0xFFFF8888 : 0xFFFFFFFF;
        int glowLight = state.powered ? 0xF000F0 : light;
        int glowTint = state.firing ? 0xFFE8FFFF : (state.powered ? 0xFF88F0FF : 0xFF556677);

        ps.pushPose();
        // 1. Stationary armored base pedestal (y = 0.0 .. 0.96)
        collector.submitCustomGeometry(ps, RenderTypes.entityCutout(TEX_HV), (pose, vc) -> {
            // Wide armored footplate
            TurretRenderer.box(pose, vc, -0.46f, 0.00f, -0.46f, 0.46f, 0.18f, 0.46f, 0f, 0f, 0.5f, 0.25f, light, overlay, tint);
            // Armored high-voltage core column
            TurretRenderer.box(pose, vc, -0.28f, 0.18f, -0.28f, 0.28f, 0.88f, 0.28f, 0f, 0.25f, 0.5f, 0.75f, light, overlay, tint);
            // 4 corner stabilizer struts with insulated capacitor fins
            TurretRenderer.box(pose, vc, -0.42f, 0.18f, -0.42f, -0.26f, 0.64f, -0.26f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            TurretRenderer.box(pose, vc,  0.26f, 0.18f, -0.42f,  0.42f, 0.64f, -0.26f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            TurretRenderer.box(pose, vc, -0.42f, 0.18f,  0.26f, -0.26f, 0.64f,  0.42f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            TurretRenderer.box(pose, vc,  0.26f, 0.18f,  0.26f,  0.42f, 0.64f,  0.42f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            // Glowing electric collar at swivel base
            TurretRenderer.box(pose, vc, -0.34f, 0.86f, -0.34f, 0.34f, 0.96f, 0.34f, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, glowTint);
        });

        // 2. Rotating base / swivel yoke (rotates 360 degrees around Y)
        ps.translate(0.0f, 0.96f, 0.0f);
        ps.mulPose(Axis.YP.rotationDegrees(-state.turretYaw));
        collector.submitCustomGeometry(ps, RenderTypes.entityCutout(TEX_HV), (pose, vc) -> {
            TurretRenderer.box(pose, vc, -0.36f, 0.00f, -0.36f, 0.36f, 0.14f, 0.36f, 0f, 0f, 0.5f, 0.25f, light, overlay, tint);
            TurretRenderer.box(pose, vc, -0.38f, 0.14f, -0.14f, -0.28f, 0.66f, 0.14f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            TurretRenderer.box(pose, vc,  0.28f, 0.14f, -0.14f,  0.38f, 0.66f, 0.14f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
        });

        // 3. Dispenser-style turret head on top + futuristic Tesla coil on the end of the barrel (pitches +-90 deg)
        ps.translate(0.0f, 0.56f, 0.0f);
        ps.mulPose(Axis.XP.rotationDegrees(state.turretPitch));
        collector.submitCustomGeometry(ps, RenderTypes.entityCutout(TEX_HV), (pose, vc) -> {
            // Main dispenser-style turret housing
            TurretRenderer.box(pose, vc, -0.32f, -0.32f, -0.34f, 0.32f, 0.32f, 0.34f, 0f, 0.25f, 0.5f, 0.75f, light, overlay, tint);
            // Glowing high-voltage side busbars
            TurretRenderer.box(pose, vc, -0.35f, -0.14f, -0.26f, -0.32f, 0.14f, 0.26f, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, glowTint);
            TurretRenderer.box(pose, vc,  0.32f, -0.14f, -0.26f,  0.35f, 0.14f, 0.26f, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, glowTint);
            // Top sensor fin / HV optic
            int opticTint = state.firing ? 0xFFFFFFFF : (state.locked ? 0xFF80F8FF : glowTint);
            TurretRenderer.box(pose, vc, -0.12f, 0.32f, -0.18f, 0.12f, 0.46f, 0.22f, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, opticTint);

            // Forward dispenser aperture collar
            TurretRenderer.box(pose, vc, -0.18f, -0.18f, 0.34f, 0.18f, 0.18f, 0.44f, 0.5f, 0f, 0.75f, 0.5f, light, overlay, tint);
            // Core high-voltage barrel shaft
            TurretRenderer.box(pose, vc, -0.075f, -0.075f, 0.42f, 0.075f, 0.075f, 0.92f, 0f, 0.75f, 0.5f, 1.0f, light, overlay, tint);

            // Tesla coil induction windings (3 stepped glowing coil rings along the barrel)
            TurretRenderer.box(pose, vc, -0.16f, -0.16f, 0.48f, 0.16f, 0.16f, 0.53f, 0.75f, 0f, 1.0f, 0.5f, glowLight, overlay, glowTint);
            TurretRenderer.box(pose, vc, -0.15f, -0.15f, 0.59f, 0.15f, 0.15f, 0.64f, 0.75f, 0f, 1.0f, 0.5f, glowLight, overlay, glowTint);
            TurretRenderer.box(pose, vc, -0.14f, -0.14f, 0.70f, 0.14f, 0.14f, 0.75f, 0.75f, 0f, 1.0f, 0.5f, glowLight, overlay, glowTint);

            // Tesla coil top-load toroidal ring at the end of the barrel (4 segments around the tip)
            float tz0 = 0.80f, tz1 = 0.89f;
            TurretRenderer.box(pose, vc, -0.20f,  0.12f, tz0,  0.20f,  0.20f, tz1, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, glowTint);
            TurretRenderer.box(pose, vc, -0.20f, -0.20f, tz0,  0.20f, -0.12f, tz1, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, glowTint);
            TurretRenderer.box(pose, vc, -0.20f, -0.12f, tz0, -0.12f,  0.12f, tz1, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, glowTint);
            TurretRenderer.box(pose, vc,  0.12f, -0.12f, tz0,  0.20f,  0.12f, tz1, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, glowTint);

            // Central discharge electrode needle protruding from the Tesla coil tip
            int tipTint = state.firing ? 0xFFFFFFFF : glowTint;
            TurretRenderer.box(pose, vc, -0.045f, -0.045f, 0.88f, 0.045f, 0.045f, 1.02f, 0.5f, 0.5f, 1.0f, 1.0f, glowLight, overlay, tipTint);
        });
        ps.popPose();
    }
}
