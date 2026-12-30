package com.noctra.zuckerwars.client.turret;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.client.scu.ScuGeo;
import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.entity.turret.TurretLightningArrow;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update8 (Steps 6 & 7): Iris-hooked blue lightning VFX crackling around TurretLightningArrows in flight.
 */
public final class TurretVfxClient {
    private static final int[] CORE = {175, 240, 255};
    private static final int[] ARC = {45, 180, 255};

    public static void onSubmit(SubmitCustomGeometryEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        List<TurretLightningArrow> arrows = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof TurretLightningArrow a && a.isAlive()) arrows.add(a);
        }
        if (arrows.isEmpty()) return;

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float time = (mc.level.getGameTime() % 24000L) + pt;
        Vec3 cam = ev.getLevelRenderState().cameraRenderState.pos;
        PoseStack ps = ev.getPoseStack();

        VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, VfxRenderTypes.energy(), (pose, vc) -> {
            VfxManager.Geo g = new VfxManager.Geo(pose, vc, cam);
            for (TurretLightningArrow a : arrows) {
                Vec3 pos = a.getPosition(pt);
                Vec3 vel = a.getDeltaMovement();
                Vec3 back = vel.lengthSqr() > 1e-4 ? vel.normalize().scale(-1.2) : new Vec3(0, 0, -0.6);
                // Bright electric core glow + trailing streak
                g.glow(pos, 0.30f, CORE, 0.90f);
                g.strip(pos, pos.add(back), 0.10f, ARC, 0.78f);
                g.strip(pos, pos.add(back.scale(0.65)), 0.045f, CORE, 0.95f);

                // 3 jagged blue lightning arcs crackling around the arrow
                long seed = (long) (time * 0.5f) * 31L + a.getId() * 17L;
                for (int b = 0; b < 3; b++) {
                    Vec3 prev = pos;
                    for (int s = 1; s <= 3; s++) {
                        float ox = (ScuGeo.hash(seed + b * 13 + s * 5) - 0.5f) * 0.65f;
                        float oy = (ScuGeo.hash(seed + b * 19 + s * 7) - 0.5f) * 0.65f;
                        float oz = (ScuGeo.hash(seed + b * 23 + s * 11) - 0.5f) * 0.65f;
                        Vec3 next = pos.add(back.scale(s * 0.35)).add(ox, oy, oz);
                        g.strip(prev, next, 0.035f, CORE, 0.90f);
                        g.strip(prev, next, 0.085f, ARC, 0.38f);
                        prev = next;
                    }
                }
            }
        });
    }

    private TurretVfxClient() {}
}
