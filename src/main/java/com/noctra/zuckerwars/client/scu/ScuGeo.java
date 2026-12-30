package com.noctra.zuckerwars.client.scu;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/**
 * update5 shared SCU geometry (camera-relative, inside the caller's pose). Every vertex carries every element our formats can
 * need: the custom scu_beam pipeline uses BLOCK (position, colour, uv0, uv2), the vanilla beacon-beam fallback ENTITY (adds overlay
 * and normal). Full-bright. All shapes are QUADS (degenerate quads for fans).
 */
public final class ScuGeo {
    public static final int FULL_BRIGHT = 0xF000F0;

    public static int argb(float a, int r, int g, int b) { return (Mth.clamp((int) (a * 255), 0, 255) << 24) | (r << 16) | (g << 8) | b; }

    public static void v(PoseStack.Pose pose, VertexConsumer vc, float x, float y, float z, float u, float vv, int color) {
        vc.addVertex(pose, x, y, z).setColor(color).setUv(u, vv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
    }

    /**
     * Square prism segment from y0 to y1 rotated by angle (degrees), with its axis offset (ox0, oz0) at the bottom and (ox1, oz1) at
     * the top (turbulence), v running from v0 to v1.
     */
    public static void prismSeg(PoseStack.Pose pose, VertexConsumer vc, float r, float angleDeg, float y0, float y1,
                                float ox0, float oz0, float ox1, float oz1, float v0, float v1, int color) {
        double a = Math.toRadians(angleDeg);
        for (int i = 0; i < 4; i++) {
            double t0 = a + i * Math.PI / 2, t1 = a + (i + 1) * Math.PI / 2;
            float x0 = (float) (Math.cos(t0) * r), z0 = (float) (Math.sin(t0) * r), x1 = (float) (Math.cos(t1) * r), z1 = (float) (Math.sin(t1) * r);
            float u0 = i * 0.25f, u1 = u0 + 0.25f;
            v(pose, vc, x0 + ox1, y1, z0 + oz1, u0, v1, color);
            v(pose, vc, x0 + ox0, y0, z0 + oz0, u0, v0, color);
            v(pose, vc, x1 + ox0, y0, z1 + oz0, u1, v0, color);
            v(pose, vc, x1 + ox1, y1, z1 + oz1, u1, v1, color);
        }
    }

    /** Flat horizontal ring (inner..outer radius) at height y around (cx, cz). */
    public static void ring(PoseStack.Pose pose, VertexConsumer vc, float cx, float y, float cz, float inner, float outer, int segs, int colorIn, int colorOut) {
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2 * i / segs, a1 = Math.PI * 2 * (i + 1) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            v(pose, vc, cx + c0 * inner, y, cz + s0 * inner, 0.5f, 0.5f, colorIn);
            v(pose, vc, cx + c1 * inner, y, cz + s1 * inner, 0.5f, 0.5f, colorIn);
            v(pose, vc, cx + c1 * outer, y, cz + s1 * outer, 0.5f, 0.5f, colorOut);
            v(pose, vc, cx + c0 * outer, y, cz + s0 * outer, 0.5f, 0.5f, colorOut);
        }
    }

    /**
     * Textured disc (the whole texture mapped onto a circle) in the plane spanned by unit vectors (ax..) and (bx..), centred at
     * (cx, cy, cz), radius r, texture rotated by rot radians.
     */
    public static void disc(PoseStack.Pose pose, VertexConsumer vc, float cx, float cy, float cz, float r,
                            float ax, float ay, float az, float bx, float by, float bz, float rot, int segs, int color) {
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2 * i / segs, a1 = Math.PI * 2 * (i + 1) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float tu0 = 0.5f + 0.5f * (float) Math.cos(a0 + rot), tv0 = 0.5f + 0.5f * (float) Math.sin(a0 + rot);
            float tu1 = 0.5f + 0.5f * (float) Math.cos(a1 + rot), tv1 = 0.5f + 0.5f * (float) Math.sin(a1 + rot);
            v(pose, vc, cx, cy, cz, 0.5f, 0.5f, color);
            v(pose, vc, cx, cy, cz, 0.5f, 0.5f, color);
            v(pose, vc, cx + (ax * c1 + bx * s1) * r, cy + (ay * c1 + by * s1) * r, cz + (az * c1 + bz * s1) * r, tu1, tv1, color);
            v(pose, vc, cx + (ax * c0 + bx * s0) * r, cy + (ay * c0 + by * s0) * r, cz + (az * c0 + bz * s0) * r, tu0, tv0, color);
        }
    }

    /** Deterministic hash in [0, 1) for glitch timing. */
    public static float hash(long n) {
        n = (n ^ 0x5DEECE66DL) * 0x9E3779B97F4A7C15L;
        n ^= n >>> 29;
        n *= 0xBF58476D1CE4E5B9L;
        n ^= n >>> 32;
        return (n & 0xFFFFFF) / (float) 0x1000000;
    }

    private ScuGeo() {}
}
