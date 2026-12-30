package com.noctra.zuckerwars.client.chromatic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update17: the held six-barrel Rotary Arrow Minigun (barrels spin clockwise while firing,
 * chamber arrows glow when the holder has arrows), white rocket-boot boost flames, and airship jukebox notes.
 * Glow geometry goes through VfxRenderTypes so Iris shader packs pick it up.
 */
public final class ChromaticWorldVfx {
    private ChromaticWorldVfx() {}

    public static void onSubmit(SubmitCustomGeometryEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        for (var ent : mc.level.entitiesForRendering()) {
            if (!(ent instanceof Player p)) continue;
            boolean fp = firstPerson && p == mc.getCameraEntity();
            MinigunRenderer.submit(e, p, pt, cam, fp);
        }

        for (var ent : mc.level.entitiesForRendering()) {
            if (!(ent instanceof Player p)) continue;
            ChromaticClient.Fx fx = ChromaticClient.fx(p.getId());
            if (fx == null || !fx.boosting()) continue;
            if (p == mc.player && firstPerson) continue;
            double px = Mth.lerp(pt, p.xo, p.getX()) - cam.x;
            double py = Mth.lerp(pt, p.yo, p.getY()) - cam.y;
            double pz = Mth.lerp(pt, p.zo, p.getZ()) - cam.z;
            float yaw = p.yBodyRot * Mth.DEG_TO_RAD;
            VfxRenderTypes.submit(e.getSubmitNodeCollector(), e.getPoseStack(), VfxRenderTypes.energy(), (pose, vc) -> {
                for (int side = -1; side <= 1; side += 2) {
                    float ox = (float) (Math.cos(yaw) * 0.13 * side);
                    float oz = (float) (Math.sin(yaw) * 0.13 * side);
                    float x = (float) px + ox, z = (float) pz + oz;
                    for (int i = 0; i < 5; i++) {
                        float t0 = i / 5f, t1 = (i + 1) / 5f;
                        float w0 = 0.16f * (1f - t0 * 0.75f), w1 = 0.16f * (1f - t1 * 0.75f);
                        float y0 = (float) py - t0 * 1.15f, y1 = (float) py - t1 * 1.15f;
                        int col = i < 2 ? 0xFFFFFFFF : 0xD0F4F7FF;
                        quad(pose, vc, x - w0, y0, z, x + w0, y0, z, x + w1, y1, z, x - w1, y1, z, col);
                        quad(pose, vc, x, y0, z - w0, x, y0, z + w0, x, y1, z + w1, x, y1, z - w1, col);
                    }
                }
            });
        }

        VfxRenderTypes.submit(e.getSubmitNodeCollector(), e.getPoseStack(), VfxRenderTypes.energy(), (pose, vc) -> {
            for (var ent : mc.level.entitiesForRendering()) {
                if (!(ent instanceof com.noctra.zuckerwars.entity.airship.AirshipEntity ship) || !ship.isJukeboxPlaying()) continue;
                float t = (mc.level.getGameTime() % 40) / 40f;
                for (int i = 0; i < 4; i++) {
                    double a = t * Math.PI * 2 + i * Math.PI / 2;
                    float x = (float) (ship.getX() + Math.cos(a) * 2.2 - cam.x);
                    float z = (float) (ship.getZ() + Math.sin(a) * 2.2 - cam.z);
                    float y = (float) (ship.getY() + 9.5 + Math.sin(a * 2) * 0.3 - cam.y);
                    quad(pose, vc, x - 0.12f, y, z, x + 0.12f, y, z, x + 0.12f, y + 0.28f, z, x - 0.12f, y + 0.28f, z, 0xC07BE8FF);
                }
            }
        });
    }

    static boolean hasArrows(Player p) {
        if (p.getAbilities().instabuild) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW)) return true;
        }
        return false;
    }

    static void quad(PoseStack.Pose pose, VertexConsumer vc,
                     float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, int col) {
        vc.addVertex(pose, x0, y0, z0).setColor(col).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z1).setColor(col).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x2, y2, z2).setColor(col).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x3, y3, z3).setColor(col).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
    }
}
