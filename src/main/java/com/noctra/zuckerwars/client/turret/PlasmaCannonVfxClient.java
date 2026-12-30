package com.noctra.zuckerwars.client.turret;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.client.airship.AirshipVfxClient;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.PlasmaCannonOrb;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update11 Step 2: Powerful Blue Plasma Lightning Orb VFX for AI Sentry Cannon & PlasmaCannonOrb.
 * Two-pass Iris-hooked submission:
 * - Pass 1 (VfxRenderTypes.scuWhite -> TRANSLUCENT / Iris BEACON_BEAM): rich saturated royal & electric blue
 *   plasma body, jagged lightning arcs, and wake trail that stay vividly BLUE both with shaders OFF and ON.
 * - Pass 2 (VfxRenderTypes.energy -> ADDITIVE / Iris EMISSIVE_ENTITIES): tight electric-cyan inner core and
 *   crisp lightning filaments without washing out to white.
 */
public final class PlasmaCannonVfxClient {
    private static final int[] DEEP_BLUE     = { 10,  58, 235 };
    private static final int[] ELECTRIC_BLUE = { 24, 136, 255 };
    private static final int[] BOLT_BLUE     = { 68, 198, 255 };
    private static final int[] CYAN_CORE     = { 95, 224, 255 };

    public static void onSubmit(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float time = (level.getGameTime() + pt) * 0.1f;
        PoseStack pose = event.getPoseStack();
        var collector = event.getSubmitNodeCollector();

        boolean any = false;
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof PlasmaCannonOrb || (e instanceof AiSentryCannon c && c.getChargeTicks() > 0)) {
                any = true;
                break;
            }
        }
        if (!any) return;

        // PASS 1: TRANSLUCENT saturated electric-blue plasma sphere, jagged lightning bolts & comet trail
        VfxRenderTypes.submit(collector, pose, VfxRenderTypes.scu(VfxRenderTypes.ScuTex.WHITE), (entry, vc) -> {
            for (Entity e : level.entitiesForRendering()) {
                if (e instanceof PlasmaCannonOrb orb) {
                    Vec3 pos = orb.getPosition(pt).subtract(cam);
                    float pulse = 1.0f + 0.14f * Mth.sin(time * 9.0f + orb.getId());
                    // Rich royal blue outer plasma containment shell + vivid electric blue body
                    AirshipVfxClient.sphere(vc, entry, pos, 1.38f * pulse, 14, 10, DEEP_BLUE, 0.52f);
                    AirshipVfxClient.sphere(vc, entry, pos, 0.92f * pulse, 14, 10, ELECTRIC_BLUE, 0.88f);
                    // Orbiting blue plasma energy rings
                    Vec3 axis1 = new Vec3(Math.cos(time * 1.4), 0.7, Math.sin(time * 1.4)).normalize();
                    Vec3 axis2 = new Vec3(-Math.sin(time * 1.9), -0.5, Math.cos(time * 1.9)).normalize();
                    AirshipVfxClient.ring3d(vc, entry, pos, axis1, 1.15f * pulse, 1.38f * pulse, 16, BOLT_BLUE, 0.78f);
                    AirshipVfxClient.ring3d(vc, entry, pos, axis2, 1.35f * pulse, 1.54f * pulse, 16, DEEP_BLUE, 0.68f);
                    // 8 jagged multi-segment blue lightning arcs crackling outward
                    for (int i = 0; i < 8; i++) {
                        float a = time * 3.8f + i * 0.7854f;
                        float elev = Mth.sin(time * 3.2f + i * 1.7f) * 1.15f;
                        Vec3 p1 = pos.add(Math.cos(a) * 1.05, elev * 0.45, Math.sin(a) * 1.05);
                        Vec3 p2 = pos.add(Math.cos(a + 0.32) * 1.75, elev * 0.95 + Mth.cos(time * 7f + i) * 0.35, Math.sin(a + 0.32) * 1.75);
                        Vec3 p3 = pos.add(Math.cos(a - 0.18) * 2.45, elev * 1.35, Math.sin(a - 0.18) * 2.45);
                        AirshipVfxClient.beam(vc, entry, pos, p1, 0.13f, ELECTRIC_BLUE, 0.92f);
                        AirshipVfxClient.beam(vc, entry, p1, p2, 0.10f, BOLT_BLUE, 0.88f);
                        AirshipVfxClient.beam(vc, entry, p2, p3, 0.07f, DEEP_BLUE, 0.78f);
                    }
                    // Vivid blue plasma wake trail behind orb
                    Vec3 vel = orb.getDeltaMovement();
                    if (vel.lengthSqr() > 1e-5) {
                        Vec3 back = vel.normalize().scale(-4.2);
                        AirshipVfxClient.taperedBeam(vc, entry, pos, pos.add(back), 0.75f, 0.12f, DEEP_BLUE, 0.72f);
                        AirshipVfxClient.taperedBeam(vc, entry, pos, pos.add(back.scale(0.65)), 0.42f, 0.08f, ELECTRIC_BLUE, 0.86f);
                    }
                } else if (e instanceof AiSentryCannon cannon && cannon.getChargeTicks() > 0) {
                    float frac = Mth.clamp(cannon.getChargeTicks() / (float) Math.max(1, ZuckerwarsConfig.cannonChargeTimeTicks()), 0.0f, 1.0f);
                    float yawRad = (float) Math.toRadians(cannon.getAimYaw());
                    Vec3 fwd = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
                    Vec3 muzzle = cannon.getPosition(pt).add(0, 1.65, 0).add(fwd.scale(2.3)).subtract(cam);
                    float r = 0.28f + frac * 0.68f;
                    AirshipVfxClient.sphere(vc, entry, muzzle, r * 1.45f, 12, 8, DEEP_BLUE, 0.55f + frac * 0.25f);
                    AirshipVfxClient.sphere(vc, entry, muzzle, r, 12, 8, ELECTRIC_BLUE, 0.85f);
                    for (int i = 0; i < 6; i++) {
                        float a = time * 5.5f + i * 1.0472f;
                        Vec3 outer = muzzle.add(Math.cos(a) * (1.7 - frac * 0.5), Math.sin(a * 1.3) * 0.8, Math.sin(a) * (1.7 - frac * 0.5));
                        AirshipVfxClient.beam(vc, entry, outer, muzzle, 0.09f, BOLT_BLUE, 0.88f);
                    }
                }
            }
        });

        // PASS 2: ADDITIVE EMISSIVE tight electric-cyan inner core & crisp lightning filaments (never white-saturated)
        VfxRenderTypes.submit(collector, pose, VfxRenderTypes.energy(), (entry, vc) -> {
            for (Entity e : level.entitiesForRendering()) {
                if (e instanceof PlasmaCannonOrb orb) {
                    Vec3 pos = orb.getPosition(pt).subtract(cam);
                    float pulse = 1.0f + 0.14f * Mth.sin(time * 9.0f + orb.getId());
                    AirshipVfxClient.sphere(vc, entry, pos, 0.44f * pulse, 10, 6, CYAN_CORE, 0.72f);
                    for (int i = 0; i < 6; i++) {
                        float a = time * 4.5f + i * 1.0472f;
                        float elev = Mth.sin(time * 3.1f + i * 1.7f) * 0.95f;
                        Vec3 mid = pos.add(Math.cos(a) * 1.15, elev * 0.6, Math.sin(a) * 1.15);
                        Vec3 tip = pos.add(Math.cos(a + 0.35) * 2.05, elev * 1.2, Math.sin(a + 0.35) * 2.05);
                        AirshipVfxClient.beam(vc, entry, pos, mid, 0.06f, CYAN_CORE, 0.75f);
                        AirshipVfxClient.beam(vc, entry, mid, tip, 0.04f, BOLT_BLUE, 0.68f);
                    }
                } else if (e instanceof AiSentryCannon cannon && cannon.getChargeTicks() > 0) {
                    float frac = Mth.clamp(cannon.getChargeTicks() / (float) Math.max(1, ZuckerwarsConfig.cannonChargeTimeTicks()), 0.0f, 1.0f);
                    float yawRad = (float) Math.toRadians(cannon.getAimYaw());
                    Vec3 fwd = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
                    Vec3 muzzle = cannon.getPosition(pt).add(0, 1.65, 0).add(fwd.scale(2.3)).subtract(cam);
                    float r = 0.16f + frac * 0.36f;
                    AirshipVfxClient.sphere(vc, entry, muzzle, r, 8, 6, CYAN_CORE, 0.75f);
                }
            }
        });
    }

    private PlasmaCannonVfxClient() {}
}
