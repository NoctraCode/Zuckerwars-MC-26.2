package com.noctra.zuckerwars.client.propulsion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * update8: Zuckerborg Propulsion Device render layer.
 * Based on the black-and-blue technological elytra, with fighter-jet style swept wings and 2 wing-mounted jet engines
 * (one in the middle of each wing) that ONLY appear and fold out during boost flight and animate with flight speed.
 *
 * PlayerModel body local axes during fall-flying:
 *   +X = left/right across shoulders
 *   -Y = forward (head / flight direction)
 *   +Y = backward (feet / exhaust direction)
 *   +Z = up (out of the player's back)
 */
public class PropulsionRocketLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    static final Identifier TEX = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/entity/propulsion_rocket.png");
    static final Identifier WING_TEX = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/entity/propulsion_wings.png");

    public PropulsionRocketLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible || !state.chestEquipment.is(ModItems.ZUCKERBORG_PROPULSION_DEVICE.get())) return;
        float deploy = state.isFallFlying ? PropulsionClient.deployById(state.id) : 0f;
        // Fighter-jet engines ONLY appear and fold out during boost flight
        if (deploy <= 0.02f) return;

        float speed = PropulsionClient.speedNormById(state.id);
        float p = 1f / 16f;
        float pulse = 0.85f + 0.15f * Mth.sin(state.ageInTicks * (0.4f + speed * 0.9f));

        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);

        // Two fighter-jet style wing assemblies with 1 rocket engine in the middle of each wing
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            poseStack.pushPose();
            // Pivot near upper shoulder blade on the back (+Z is up off the back during gliding)
            poseStack.translate(sgn * 2.0f * p, 2.5f * p, 3.6f * p);
            // Smooth fold-out from tucked along back (+Y) to full swept fighter-jet spread:
            // Rotating around Z sweeps wingtips backward (+Y); variable-geometry speed sweep pulls wings back further at high speed.
            float foldSweep = sgn * ((1f - deploy) * 76f + 8f + speed * 14f);
            float foldDihedral = -sgn * ((1f - deploy) * 42f - 4f + speed * 3f);
            poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(foldSweep));
            poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(foldDihedral));
            poseStack.scale(deploy, deploy, deploy);

            final int sg = sgn;
            final float fSpeed = speed;
            final float fPulse = pulse;

            // Sleek black-and-blue fighter-jet horizontal airfoil wing (chord along Y, thin along Z)
            collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(WING_TEX), (pose, vc) -> {
                float len = (19f + fSpeed * 3.5f) * p;
                float x0 = sg < 0 ? -len : 0.4f * p;
                float x1 = sg < 0 ? -0.4f * p : len;
                // Main swept fighter wing (black)
                box(pose, vc, x0, 0.2f * p, 0f, x1, 9.8f * p, 1.15f * p, 0f, 0f, 1f, 0.5f, light);
                // Glowing electric-blue technological leading-edge circuit strip (-Y front edge)
                box(pose, vc, x0, -0.55f * p, -0.18f * p, x1, 1.4f * p, 1.32f * p, 0f, 0.5f, 1f, 0.75f, 0xF000F0);
                // Rear control aileron (+Y trailing edge, tilts subtly with speed)
                box(pose, vc, x0, 9.5f * p, 0.1f * p, x1, (11.1f + fSpeed * 0.6f) * p, 0.95f * p, 0f, 0.5f, 1f, 0.75f, light);
                // Vertical fighter-jet wingtip stabilizer fin (rising in +Z at the wingtip)
                float tx0 = sg < 0 ? -len - 0.7f * p : len - 0.7f * p;
                float tx1 = sg < 0 ? -len + 0.7f * p : len + 0.7f * p;
                box(pose, vc, tx0, 1.5f * p, 0f, tx1, 9.5f * p, 4.6f * p, 0f, 0f, 0.25f, 0.5f, light);
            });

            // Fighter-jet style jet engine nacelle mounted right in the middle of each wing, pointing straight backward (+Y)
            collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEX), (pose, vc) -> {
                float mx = sg * (9.5f + fSpeed * 1.0f) * p;
                // Forward air intake cowling (-Y front)
                box(pose, vc, mx - 1.8f * p, -1.6f * p, -0.5f * p, mx + 1.8f * p, 1.4f * p, 3.1f * p, 0.5f, 0f, 1f, 0.5f, light);
                // Main armored turbine fuselage (along Y)
                box(pose, vc, mx - 2.1f * p, 1.4f * p, -0.8f * p, mx + 2.1f * p, 10.2f * p, 3.4f * p, 0f, 0f, 0.5f, 1f, light);
                // Variable-geometry glowing blue afterburner nozzle at the rear (+Y exit, dilates with speed/pulse)
                float noz = (1.35f + 0.28f * fSpeed * fPulse) * p;
                box(pose, vc, mx - noz, 10.2f * p, -0.2f * p, mx + noz, (12.4f + fSpeed * 0.9f) * p, 2.8f * p, 0.5f, 0.5f, 1f, 1f, 0xF000F0);
                // Side cooling fins on nacelle
                box(pose, vc, mx - 2.8f * p, 2.6f * p, 0.9f * p, mx - 2.1f * p, 9.4f * p, 1.7f * p, 0.5f, 0f, 1f, 0.5f, light);
                box(pose, vc, mx + 2.1f * p, 2.6f * p, 0.9f * p, mx + 2.8f * p, 9.4f * p, 1.7f * p, 0.5f, 0f, 1f, 0.5f, light);
            });

            poseStack.popPose();
        }
        poseStack.popPose();
    }

    static void v(PoseStack.Pose pose, VertexConsumer vc, float x, float y, float z, float u, float vv, int light, float nx, float ny, float nz) {
        vc.addVertex(pose, x, y, z).setColor(-1).setUv(u, vv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    static void box(PoseStack.Pose pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float u0, float v0, float u1, float v1, int light) {
        v(pose, vc, x0, y0, z0, u0, v0, light, 0, 0, -1); v(pose, vc, x1, y0, z0, u1, v0, light, 0, 0, -1); v(pose, vc, x1, y1, z0, u1, v1, light, 0, 0, -1); v(pose, vc, x0, y1, z0, u0, v1, light, 0, 0, -1);
        v(pose, vc, x1, y0, z1, u0, v0, light, 0, 0, 1); v(pose, vc, x0, y0, z1, u1, v0, light, 0, 0, 1); v(pose, vc, x0, y1, z1, u1, v1, light, 0, 0, 1); v(pose, vc, x1, y1, z1, u0, v1, light, 0, 0, 1);
        v(pose, vc, x0, y0, z1, u0, v0, light, -1, 0, 0); v(pose, vc, x0, y0, z0, u1, v0, light, -1, 0, 0); v(pose, vc, x0, y1, z0, u1, v1, light, -1, 0, 0); v(pose, vc, x0, y1, z1, u0, v1, light, -1, 0, 0);
        v(pose, vc, x1, y0, z0, u0, v0, light, 1, 0, 0); v(pose, vc, x1, y0, z1, u1, v0, light, 1, 0, 0); v(pose, vc, x1, y1, z1, u1, v1, light, 1, 0, 0); v(pose, vc, x1, y1, z0, u0, v1, light, 1, 0, 0);
        v(pose, vc, x0, y0, z1, u0, v0, light, 0, -1, 0); v(pose, vc, x1, y0, z1, u1, v0, light, 0, -1, 0); v(pose, vc, x1, y0, z0, u1, v1, light, 0, -1, 0); v(pose, vc, x0, y0, z0, u0, v1, light, 0, -1, 0);
        v(pose, vc, x0, y1, z0, u0, v0, light, 0, 1, 0); v(pose, vc, x1, y1, z0, u1, v0, light, 0, 1, 0); v(pose, vc, x1, y1, z1, u1, v1, light, 0, 1, 0); v(pose, vc, x0, y1, z1, u0, v1, light, 0, 1, 0);
    }
}
