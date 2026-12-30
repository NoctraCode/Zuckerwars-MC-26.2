package com.noctra.zuckerwars.client.scu;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * update7: ZCU Beacon visuals. Light-blue lightning crackles around an active ZCU beacon and the sky / fog over its effect range
 * turns dark with a blue tint. Beacons are found client-side by scanning loaded blocks near the camera every second (cheap: only
 * block entities of the beacon type), so no extra packets are needed.
 */
public final class ZcuFxClient {
    static final List<BlockPos> ZCU = new ArrayList<>();
    static int timer;

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { ZCU.clear(); return; }
        if (++timer < 20) return;
        timer = 0;
        ZCU.clear();
        if (mc.player == null) return;
        BlockPos c = mc.player.blockPosition();
        int r = 8; // chunks
        int cx = c.getX() >> 4, cz = c.getZ() >> 4;
        for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++) {
            if (!mc.level.hasChunk(x, z)) continue;
            for (var be : mc.level.getChunk(x, z).getBlockEntities().values()) {
                if (be.getBlockState().is(ModBlocks.ZCU_BEACON.get())) ZCU.add(be.getBlockPos().immutable());
            }
        }
    }

    static boolean active(Minecraft mc, BlockPos p) {
        var be = mc.level.getBlockEntity(p);
        return be instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity s && s.layers() > 0;
    }

    public static void onSubmit(SubmitCustomGeometryEvent ev) {
        if (ZCU.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        try {
            Vec3 cam = ev.getLevelRenderState().cameraRenderState.pos;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            float time = (mc.level.getGameTime() % 24000L) + pt;
            PoseStack ps = ev.getPoseStack();
            List<BlockPos> list = new ArrayList<>();
            for (BlockPos p : ZCU) if (active(mc, p)) list.add(p);
            if (list.isEmpty()) return;
            VfxRenderTypes.submit(ev.getSubmitNodeCollector(), ps, VfxRenderTypes.energy(), (pose, vc) -> {
                VfxManagerGeo g = new VfxManagerGeo(pose, vc, cam);
                for (BlockPos p : list) {
                    long win = (long) Math.floor(time / 3f);
                    for (int b = 0; b < 5; b++) {
                        double h = ScuGeo.hash(win * 977 + b * 31 + p.asLong());
                        if (h > 0.6) continue;
                        double a = ScuGeo.hash(win * 13 + b * 7 + p.asLong()) * Math.PI * 2;
                        Vec3 start = new Vec3(p.getX() + 0.5, p.getY() + 1.2, p.getZ() + 0.5);
                        Vec3 end = start.add(Math.cos(a) * (3 + 6 * h), 4 + 10 * h, Math.sin(a) * (3 + 6 * h));
                        bolt(g, start, end, win * 17 + b, 0);
                    }
                }
            });
        } catch (Throwable ignored) {}
    }

    /** wrapper so we can reuse VfxManager.Geo without exposing it specially */
    static class VfxManagerGeo {
        final com.noctra.zuckerwars.client.vfx.VfxManager.Geo g;
        VfxManagerGeo(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer vc, Vec3 cam) { g = new com.noctra.zuckerwars.client.vfx.VfxManager.Geo(pose, vc, cam); }
        void line(Vec3 a, Vec3 b, float w, int[] c, float al) { g.strip(a, b, w, c, al); }
    }

    static void bolt(VfxManagerGeo g, Vec3 a, Vec3 b, long seed, int depth) {
        int segs = 6;
        Vec3 prev = a;
        for (int i = 1; i <= segs; i++) {
            double t = i / (double) segs;
            Vec3 next = a.lerp(b, t);
            if (i < segs) next = next.add((ScuGeo.hash(seed * 31 + i) - 0.5) * 1.2, (ScuGeo.hash(seed * 17 + i * 3) - 0.5) * 0.8, (ScuGeo.hash(seed * 7 + i * 5) - 0.5) * 1.2);
            g.line(prev, next, 0.07f, new int[] {120, 215, 255}, 0.9f);
            g.line(prev, next, 0.18f, new int[] {40, 140, 255}, 0.35f);
            if (depth == 0 && i == 3 && ScuGeo.hash(seed + 99) < 0.6) bolt(g, next, next.add((ScuGeo.hash(seed + 5) - 0.5) * 4, 2, (ScuGeo.hash(seed + 6) - 0.5) * 4), seed + 41, 1);
            prev = next;
        }
    }

    /** Dark sky with blue tint inside the ZCU effect range. */
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        Minecraft mc = Minecraft.getInstance();
        if (com.noctra.zuckerwars.simulation.SimulationDimension.is(mc.level)) {
            e.setRed(e.getRed() * 0.25f + 0.02f);
            e.setGreen(e.getGreen() * 0.25f + 0.03f);
            e.setBlue(e.getBlue() * 0.30f + 0.12f);
        }
        if (ZCU.isEmpty()) return;
        if (mc.level == null || mc.player == null) return;
        Vec3 cam = e.getCamera().position();
        double best = 0;
        for (BlockPos p : ZCU) {
            if (!active(mc, p)) continue;
            var be = mc.level.getBlockEntity(p);
            int layers = be instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity s ? s.layers() : 0;
            double range = com.noctra.zuckerwars.block.scu.ScuPyramid.radius(Math.max(1, layers));
            double d = Math.sqrt(p.distToCenterSqr(cam.x, cam.y, cam.z));
            double k = Mth.clamp(1.0 - (d - range * 0.8) / (range * 0.3 + 1), 0, 1);
            best = Math.max(best, k);
        }
        if (best <= 0) return;
        float k = (float) best;
        e.setRed((float) Mth.lerp(k * 0.85, e.getRed(), 0.01f));
        e.setGreen((float) Mth.lerp(k * 0.85, e.getGreen(), 0.03f));
        e.setBlue((float) Mth.lerp(k * 0.85, e.getBlue(), 0.10f));
    }

    public static boolean isZcu(BlockPos pos) { return ZCU.contains(pos); }

    private ZcuFxClient() {}
}
