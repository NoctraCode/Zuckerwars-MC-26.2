package com.noctra.zuckerwars.client.chromatic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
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
 * update17: draws the high-detail black-and-white Chromatic Aberration armor model (geometry authored in
 * geckolib/models/armor/chromatic_aberration_armor.geo.json) on the player, the full-set chromatic aberration aura,
 * and the white rocket fire under the Rocket Boots while boosting. Custom glow uses VfxRenderTypes (Iris pipeline).
 */
public class ChromaticArmorLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    static final Identifier TEX = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/armor/chromatic_white.png");

    public ChromaticArmorLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible) return;
        boolean helmet = state.headEquipment.is(ModItems.CHROMATIC_ABERRATION_HELMET.get());
        boolean chest = state.chestEquipment.is(ModItems.CHROMATIC_ABERRATION_CHESTPLATE.get());
        boolean legs = state.legsEquipment.is(ModItems.CHROMATIC_ABERRATION_LEGGINGS.get());
        boolean boots = state.feetEquipment.is(ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get());
        if (!helmet && !chest && !legs && !boots) return;
        PlayerModel m = getParentModel();
        var rt = RenderTypes.entityCutout(TEX);

        if (helmet) part(poseStack, collector, rt, m.head, light, HEAD, 0, 0, 0, -1);
        if (chest) {
            part(poseStack, collector, rt, m.body, light, BODY, 0, 0, 0, -1);
            part(poseStack, collector, rt, m.rightArm, light, ARM_R, 0, 0, 0, -1);
            part(poseStack, collector, rt, m.leftArm, light, ARM_L, 0, 0, 0, -1);
        }
        if (legs) {
            part(poseStack, collector, rt, m.rightLeg, light, LEG_R, 0, 0, 0, -1);
            part(poseStack, collector, rt, m.leftLeg, light, LEG_L, 0, 0, 0, -1);
        }
        if (boots) {
            part(poseStack, collector, rt, m.rightLeg, light, BOOT_R, 0, 0, 0, -1);
            part(poseStack, collector, rt, m.leftLeg, light, BOOT_L, 0, 0, 0, -1);
        }

        boolean full = helmet && chest && legs && boots;
        if (full) {
            // Chromatic aberration: cyan and magenta ghost silhouettes offset around the armor, plus prismatic rings.
            float shimmer = 0.6f + 0.4f * Mth.sin(state.ageInTicks * 0.25f);
            float off = 0.09f + 0.03f * shimmer;
            // Edge fringes only: filled ghost copies are additive and wash the black-and-white armor pink.
            fringe(poseStack, collector, m, helmet, chest, legs, boots, -off, 0xC020E0FF);
            fringe(poseStack, collector, m, helmet, chest, legs, boots, off, 0xC0FF30A0);
            poseStack.pushPose();
            m.body.translateAndRotate(poseStack);
            VfxRenderTypes.submit(collector, poseStack, VfxRenderTypes.energy(), (pose, vc) -> {
                for (int ring = 0; ring < 3; ring++) {
                    float yy = 0.1f + ring * 0.55f;
                    float rad = 0.62f + 0.05f * Mth.sin(state.ageInTicks * 0.2f + ring);
                    int col = ring == 0 ? 0xC020E0FF : ring == 1 ? 0xC0FF30A0 : 0xC0FFFFFF;
                    for (int i = 0; i < 24; i++) {
                        double a0 = i * Math.PI * 2 / 24 + state.ageInTicks * 0.05 * (ring % 2 == 0 ? 1 : -1);
                        double a1 = (i + 1) * Math.PI * 2 / 24 + state.ageInTicks * 0.05 * (ring % 2 == 0 ? 1 : -1);
                        float x0 = (float) Math.cos(a0) * rad, z0 = (float) Math.sin(a0) * rad;
                        float x1 = (float) Math.cos(a1) * rad, z1 = (float) Math.sin(a1) * rad;
                        vc.addVertex(pose, x0, yy, z0).setColor(col).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
                        vc.addVertex(pose, x1, yy, z1).setColor(col).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
                        vc.addVertex(pose, x1, yy + 0.04f, z1).setColor(col).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
                        vc.addVertex(pose, x0, yy + 0.04f, z0).setColor(col).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
                    }
                }
            });
            poseStack.popPose();
        }

        ChromaticClient.Fx fx = ChromaticClient.fx(state.id);
        if (boots && fx != null && fx.boosting()) {
            for (var leg : new net.minecraft.client.model.geom.ModelPart[] { m.rightLeg, m.leftLeg }) {
                poseStack.pushPose();
                leg.translateAndRotate(poseStack);
                float pulse = 0.85f + 0.15f * Mth.sin(state.ageInTicks * 1.7f);
                VfxRenderTypes.submit(collector, poseStack, VfxRenderTypes.energy(), (pose, vc) -> {
                    // model Y points down the leg; boots bottom is about y=12/16
                    float base = 13.5f / 16f;
                    for (int i = 0; i < 6; i++) {
                        float t0 = i / 6f, t1 = (i + 1) / 6f;
                        float w0 = (0.20f - 0.14f * t0) * pulse, w1 = (0.20f - 0.14f * t1) * pulse;
                        float y0 = base + t0 * 1.6f * pulse, y1 = base + t1 * 1.6f * pulse;
                        int c0 = i < 2 ? 0xFFFFFFFF : 0xC0E8ECF4;
                        quad(pose, vc, -w0, y0, -w0, w0, y0, -w0, w1, y1, -w1, -w1, y1, -w1, c0);
                        quad(pose, vc, w0, y0, -w0, w0, y0, w0, w1, y1, w1, w1, y1, -w1, c0);
                        quad(pose, vc, -w0, y0, 0, 0, y0, -w0, 0, y1, -w1, -w0, y1, 0, 0xF0FFFFFF);
                    }
                });
                poseStack.popPose();
            }
        }
    }


    /** Thin chromatic strips along the outer silhouette, offset left/right, so the armor itself stays black and white. */
    void fringe(PoseStack ps, SubmitNodeCollector collector, PlayerModel m, boolean helmet, boolean chest, boolean legs, boolean boots, float ox, int color) {
        var rt = VfxRenderTypes.energy();
        if (helmet) edge(ps, collector, rt, m.head, HEAD, ox, color);
        if (chest) {
            edge(ps, collector, rt, m.body, BODY, ox, color);
            edge(ps, collector, rt, m.rightArm, ARM_R, ox, color);
            edge(ps, collector, rt, m.leftArm, ARM_L, ox, color);
        }
        if (legs) {
            edge(ps, collector, rt, m.rightLeg, LEG_R, ox, color);
            edge(ps, collector, rt, m.leftLeg, LEG_L, ox, color);
        }
        if (boots) {
            edge(ps, collector, rt, m.rightLeg, BOOT_R, ox, color);
            edge(ps, collector, rt, m.leftLeg, BOOT_L, ox, color);
        }
    }

    void edge(PoseStack ps, SubmitNodeCollector c, net.minecraft.client.renderer.rendertype.RenderType rt, net.minecraft.client.model.geom.ModelPart mp, float[][] cubes, float ox, int color) {
        ps.pushPose();
        mp.translateAndRotate(ps);
        ps.translate(ox, 0, 0);
        VfxRenderTypes.submit(c, ps, rt, (pose, vc) -> {
            for (float[] q : cubes) {
                float x = ox < 0 ? q[0] - 0.6f : q[3] + 0.6f;
                float y0 = q[1], y1 = q[4], z0 = q[2] - 0.3f, z1 = q[5] + 0.3f;
                // vertical strip on the outer side, both windings
                v(pose, vc, x, y0, z0, 0, 0, 0xF000F0, color);
                v(pose, vc, x, y0, z1, 1, 0, 0xF000F0, color);
                v(pose, vc, x, y1, z1, 1, 1, 0xF000F0, color);
                v(pose, vc, x, y1, z0, 0, 1, 0xF000F0, color);
                v(pose, vc, x, y1, z0, 0, 1, 0xF000F0, color);
                v(pose, vc, x, y1, z1, 1, 1, 0xF000F0, color);
                v(pose, vc, x, y0, z1, 1, 0, 0xF000F0, color);
                v(pose, vc, x, y0, z0, 0, 0, 0xF000F0, color);
            }
        });
        ps.popPose();
    }

    void ghost(PoseStack ps, SubmitNodeCollector collector, PlayerModel m, int light, boolean helmet, boolean chest, boolean legs, boolean boots, float ox, float oy, float oz, int color) {
        var rt = VfxRenderTypes.energy();
        if (helmet) partGlow(ps, collector, rt, m.head, light, HEAD, ox, oy, oz, color);
        if (chest) {
            partGlow(ps, collector, rt, m.body, light, BODY, ox, oy, oz, color);
            partGlow(ps, collector, rt, m.rightArm, light, ARM_R, ox, oy, oz, color);
            partGlow(ps, collector, rt, m.leftArm, light, ARM_L, ox, oy, oz, color);
        }
        if (legs) {
            partGlow(ps, collector, rt, m.rightLeg, light, LEG_R, ox, oy, oz, color);
            partGlow(ps, collector, rt, m.leftLeg, light, LEG_L, ox, oy, oz, color);
        }
        if (boots) {
            partGlow(ps, collector, rt, m.rightLeg, light, BOOT_R, ox, oy, oz, color);
            partGlow(ps, collector, rt, m.leftLeg, light, BOOT_L, ox, oy, oz, color);
        }
    }

    void part(PoseStack ps, SubmitNodeCollector c, net.minecraft.client.renderer.rendertype.RenderType rt, net.minecraft.client.model.geom.ModelPart mp, int light, float[][] cubes, float ox, float oy, float oz, int color) {
        ps.pushPose();
        mp.translateAndRotate(ps);
        ps.translate(ox, oy, oz);
        c.submitCustomGeometry(ps, rt, (pose, vc) -> { for (float[] q : cubes) box(pose, vc, q, light, color >= 0 ? color : (int) q[6]); });
        ps.popPose();
    }

    void partGlow(PoseStack ps, SubmitNodeCollector c, net.minecraft.client.renderer.rendertype.RenderType rt, net.minecraft.client.model.geom.ModelPart mp, int light, float[][] cubes, float ox, float oy, float oz, int color) {
        ps.pushPose();
        mp.translateAndRotate(ps);
        ps.translate(ox, oy, oz);
        ps.scale(1.10f, 1.10f, 1.10f);
        VfxRenderTypes.submit(c, ps, rt, (pose, vc) -> { for (float[] q : cubes) box(pose, vc, q, 0xF000F0, (color & 0x00FFFFFF) | 0x38000000); });
        ps.popPose();
    }

    // Cubes in model pixels relative to the part pivot, converted to blocks. Format: x0,y0,z0,x1,y1,z1 in pixels, pivot-relative.
    // Player model: head pivot (0,0,0) at neck? In vanilla the head part origin is at the neck, cubes from y -8..0.
    // Geo model uses feet-origin coordinates (y up). We convert: model pixel = 24 - geoY for head? Simpler: define cubes directly in part-local pixels.
    static float[] c(float x0, float y0, float z0, float x1, float y1, float z1, int col) { return new float[] { x0, y0, z0, x1, y1, z1, col }; }

    // Head local: cube spans x -4..4, y -8..0, z -4..4
    static final float[][] HEAD = {
        c(-4.60f, -8.80f, -4.60f, 4.60f, -8.00f, 4.60f, 0xFF202028),
        c(-4.60f, -8.00f, 4.05f, 4.60f, 0.20f, 4.60f, 0xFF202028),
        c(-4.65f, -8.00f, -4.50f, -4.05f, 0.00f, 4.10f, 0xFF202028),
        c(4.05f, -8.00f, -4.50f, 4.65f, 0.00f, 4.10f, 0xFF202028),
        c(-4.70f, -8.20f, -4.80f, 4.70f, -6.50f, -4.00f, 0xFF202028),
        c(-4.80f, -6.85f, -5.00f, 4.80f, -6.40f, -4.50f, 0xFFE8EAF0),
        c(-4.65f, -6.50f, -4.80f, -4.00f, -3.00f, -4.10f, 0xFFE8EAF0),
        c(4.00f, -6.50f, -4.80f, 4.65f, -3.00f, -4.10f, 0xFFE8EAF0),
        c(-3.50f, -10.00f, -3.50f, 3.50f, -8.80f, 3.50f, 0xFF202028),
        c(-5.25f, -5.00f, -2.00f, -4.65f, -1.50f, 2.00f, 0xFFE8EAF0),
        c(4.65f, -5.00f, -2.00f, 5.25f, -1.50f, 2.00f, 0xFFE8EAF0),
    };
    // Body local: x -4..4, y 0..12, z -2..2
    static final float[][] BODY = {
        c(-4.5f, -0.5f, -2.6f, 4.5f, 12.5f, 2.6f, 0xFF202028),
        c(-3.5f, 1.5f, -3.3f, 3.5f, 6.5f, -2.3f, 0xFFE8EAF0),
        c(-1.2f, 2.5f, -3.7f, 1.2f, 4.9f, -3.1f, 0xFFE8EAF0),
        c(-4.5f, 10f, -2.9f, 4.5f, 11.5f, 2.9f, 0xFFE8EAF0),
        c(-3f, 2f, 2.6f, 3f, 11f, 4.6f, 0xFF202028),
        c(-4.5f, 0.3f, -3f, 4.5f, 1.5f, 3f, 0xFF202028),
    };
    static final float[][] ARM_R = {
        c(-3.5f, -2.5f, -2.5f, 1.5f, 10.5f, 2.5f, 0xFF202028),
        c(-4f, -3f, -3f, 1.5f, 1f, 3f, 0xFF202028),
        c(-3.3f, 5f, -2.9f, 1.3f, 6f, 2.9f, 0xFFE8EAF0),
    };
    static final float[][] ARM_L = {
        c(-1.5f, -2.5f, -2.5f, 3.5f, 10.5f, 2.5f, 0xFF202028),
        c(-1.5f, -3f, -3f, 4f, 1f, 3f, 0xFF202028),
        c(-1.3f, 5f, -2.9f, 3.3f, 6f, 2.9f, 0xFFE8EAF0),
    };
    // Leg local: y 0..12 down to feet
    static final float[][] LEG_R = {
        c(-2.3f, 0f, -2.3f, 2.3f, 9f, 2.3f, 0xFF202028),
        c(-2.5f, 3f, -2.8f, 2.5f, 6f, -1.8f, 0xFFE8EAF0),
    };
    static final float[][] LEG_L = LEG_R;
    static final float[][] BOOT_R = {
        c(-2.5f, 8f, -2.6f, 2.5f, 12.2f, 2.6f, 0xFF202028),
        c(-2.5f, 10f, -4.2f, 2.5f, 12.2f, -2.4f, 0xFFE8EAF0),
        c(-1.6f, 12.2f, -1.4f, 1.6f, 13.6f, 1.4f, 0xFFE8EAF0),
    };
    static final float[][] BOOT_L = BOOT_R;

    static void quad(PoseStack.Pose pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, int col) {
        vc.addVertex(pose, x0, y0, z0).setColor(col).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z1).setColor(col).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x2, y2, z2).setColor(col).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x3, y3, z3).setColor(col).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
    }

    static void v(PoseStack.Pose pose, VertexConsumer vc, float x, float y, float z, float u, float vv, int light, int col) {
        vc.addVertex(pose, x / 16f, y / 16f, z / 16f).setColor(col).setUv(u, vv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }

    static void box(PoseStack.Pose pose, VertexConsumer vc, float[] q, int light, int col) {
        float x0 = q[0], y0 = q[1], z0 = q[2], x1 = q[3], y1 = q[4], z1 = q[5];
        float u0 = 0.05f, v0 = 0.05f, u1 = 0.2f, v1 = 0.2f;
        v(pose, vc, x0, y0, z0, u0, v0, light, col); v(pose, vc, x1, y0, z0, u1, v0, light, col); v(pose, vc, x1, y1, z0, u1, v1, light, col); v(pose, vc, x0, y1, z0, u0, v1, light, col);
        v(pose, vc, x1, y0, z1, u0, v0, light, col); v(pose, vc, x0, y0, z1, u1, v0, light, col); v(pose, vc, x0, y1, z1, u1, v1, light, col); v(pose, vc, x1, y1, z1, u0, v1, light, col);
        v(pose, vc, x0, y0, z1, u0, v0, light, col); v(pose, vc, x0, y0, z0, u1, v0, light, col); v(pose, vc, x0, y1, z0, u1, v1, light, col); v(pose, vc, x0, y1, z1, u0, v1, light, col);
        v(pose, vc, x1, y0, z0, u0, v0, light, col); v(pose, vc, x1, y0, z1, u1, v0, light, col); v(pose, vc, x1, y1, z1, u1, v1, light, col); v(pose, vc, x1, y1, z0, u0, v1, light, col);
        v(pose, vc, x0, y0, z1, u0, v0, light, col); v(pose, vc, x1, y0, z1, u1, v0, light, col); v(pose, vc, x1, y0, z0, u1, v1, light, col); v(pose, vc, x0, y0, z0, u0, v1, light, col);
        v(pose, vc, x0, y1, z0, u0, v0, light, col); v(pose, vc, x1, y1, z0, u1, v0, light, col); v(pose, vc, x1, y1, z1, u1, v1, light, col); v(pose, vc, x0, y1, z1, u0, v1, light, col);
    }
}
