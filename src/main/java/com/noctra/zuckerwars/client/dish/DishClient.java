package com.noctra.zuckerwars.client.dish;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.noctra.zuckerwars.block.dish.SatelliteDishBlockEntity;
import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.config.ZuckerwarsClientConfig;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.DishPayloads;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update6 Satellite Dish client effects. The dish renderer reports every dish it draws (position, stage, emitter bone position); this
 * class draws, through {@link VfxRenderTypes#submit} with the Iris-registered vfx_energy pipeline: blue sound-wave rings rising from the
 * emitter (idle), and while charging the light-blue/white "dubstep" beam straight up whose width wobbles on an LFO that speeds up
 * (wub-wub to a fast trill), with sparks rings. Use Vanilla VFX: particles from the block's animateTick instead. The screen flash
 * (payload from the server to players within flash_radius, toggle satellite_dish_flash) pulses with the same LFO.
 */
public final class DishClient {
    static final class Seen { BlockPos pos; int stage; int stageTicks; int age; Vec3 emitter; long frame; }
    static final Map<BlockPos, Seen> SEEN = new ConcurrentHashMap<>();
    static long frame;
    static int flashTicks, flashTotal;
    static float flashStrength;
    static long ticks;

    public static void seen(SatelliteDishBlockEntity be) {
        Seen s = SEEN.computeIfAbsent(be.getBlockPos(), k -> new Seen());
        s.pos = be.getBlockPos();
        s.stage = be.stage();
        s.stageTicks = be.stageTicks();
        s.age = be.clientAge;
        s.frame = frame;
        if (s.emitter == null) s.emitter = Vec3.atBottomCenterOf(s.pos).add(0, 4.6, 0);
    }

    public static void emitter(BlockPos pos, Vec3 world) {
        Seen s = SEEN.get(pos);
        if (s != null && world != null && world.distanceToSqr(Vec3.atCenterOf(pos)) < 64) s.emitter = world;
    }

    public static void onFlash(DishPayloads.Flash p) {
        flashTotal = flashTicks = Math.max(1, p.ticks());
        flashStrength = p.strength();
    }

    public static void clear() { SEEN.clear(); flashTicks = 0; }

    public static void tick() {
        ticks++;
        if (flashTicks > 0) flashTicks--;
        SEEN.values().removeIf(s -> frame - s.frame > 40);
    }

    public static void onSubmit(SubmitCustomGeometryEvent e) {
        frame++;
        if (SEEN.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Seen> list = new ArrayList<>();
        for (Seen s : SEEN.values()) if (frame - s.frame <= 3) list.add(s);
        if (list.isEmpty()) return;
        Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
        int charge = Math.max(1, ZuckerwarsConfig.dishChargeTicks());
        VfxRenderTypes.submit(e.getSubmitNodeCollector(), e.getPoseStack(), VfxRenderTypes.energy(), (pose, vc) -> {
            VfxManager.Geo g = new VfxManager.Geo(pose, vc, cam);
            for (Seen s : list) draw(g, s, pt, charge);
        });
    }

    static final int[] BLUE = {70, 170, 255}, LIGHT = {150, 225, 255}, WHITE = {235, 248, 255};

    static void draw(VfxManager.Geo g, Seen s, float pt, int charge) {
        Vec3 em = s.emitter;
        float age = s.age + pt;
        if (s.stage != SatelliteDishBlockEntity.CHARGE) {
            // sound waves: 4 rings rising and widening from the emitter
            for (int i = 0; i < 4; i++) {
                float ph = ((age / 30f) + i / 4f) % 1f;
                float r = 0.35f + ph * 2.6f;
                float a = (1 - ph) * 0.75f * (s.stage == SatelliteDishBlockEntity.ROTATE ? 1.4f : 1f);
                g.ring(em.add(0, 0.2 + ph * 2.2, 0), new Vec3(0, 1, 0), r, 0.07 + ph * 0.06, BLUE, Math.min(1f, a), 32, age * 3, i % 2 == 1);
            }
            g.glow(em, 0.55f + 0.1f * Mth.sin(age * 0.3f), LIGHT, 0.6f);
            return;
        }
        float k = Mth.clamp((s.stageTicks + pt) / charge, 0f, 1f);
        float rate = k < 0.35f ? 0.8f : k < 0.7f ? 1.6f : 3.4f; // wobble speeds up: wub ... wub-wub ... trill
        float lfo = 0.5f + 0.5f * Mth.sin((s.stageTicks + pt) * rate);
        float width = (0.12f + 0.55f * k) * (0.45f + 0.9f * lfo);
        double height = 6 + 90 * Math.min(1, k * 1.6);
        Vec3 top = em.add(0, height, 0);
        g.strip(em, top, width * 2.2f, BLUE, 0.35f + 0.3f * lfo);
        g.strip(em, top, width, LIGHT, 0.7f + 0.3f * lfo);
        g.strip(em, top, width * 0.4f, WHITE, 0.95f);
        // wobble rings travelling up the beam
        for (int i = 0; i < 6; i++) {
            float ph = (((s.stageTicks + pt) * 0.04f * rate) + i / 6f) % 1f;
            g.ring(em.add(0, ph * height, 0), new Vec3(0, 1, 0), width * (2.5f + 2f * lfo), 0.08, i % 2 == 0 ? LIGHT : WHITE, (1 - ph) * 0.8f, 24, age * 8, false);
        }
        g.ring(em.add(0, 0.1, 0), new Vec3(0, 1, 0), 1.2 + 1.6 * lfo, 0.12, LIGHT, 0.8f, 32, age * 6, true);
        g.glow(em, 1.0f + 1.5f * k * lfo, WHITE, 0.9f);
        g.glow(top, 1.5f + 2f * lfo, LIGHT, 0.6f * k);
    }

    /** Screen flash for nearby players while a dish charges (GUI layer). */
    public static void renderFlash(GuiGraphicsExtractor gfx, DeltaTracker dt) {
        if (flashTicks <= 0 || !ZuckerwarsClientConfig.dishFlash()) return;
        float t = flashTotal - flashTicks + dt.getGameTimeDeltaPartialTick(false);
        float k = Mth.clamp(t / flashTotal, 0f, 1f);
        float rate = k < 0.35f ? 0.8f : k < 0.7f ? 1.6f : 3.4f;
        float lfo = 0.5f + 0.5f * Mth.sin(t * rate);
        float a = flashStrength * (0.06f + 0.22f * k) * lfo;
        if (k > 0.94f) a = Math.max(a, (k - 0.94f) / 0.06f * 0.85f);
        int al = Mth.clamp((int) (a * 255), 0, 255);
        if (al <= 2) return;
        gfx.fill(0, 0, gfx.guiWidth(), gfx.guiHeight(), (al << 24) | (k > 0.94f ? 0xF0FAFF : 0x8FD8FF));
    }

    private DishClient() {}
}
