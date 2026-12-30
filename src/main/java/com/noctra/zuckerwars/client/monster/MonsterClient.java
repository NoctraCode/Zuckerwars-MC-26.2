package com.noctra.zuckerwars.client.monster;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.config.ZuckerwarsClientConfig;
import com.noctra.zuckerwars.network.MonsterPayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * update6 M0N5T3R rush, client side (display only). Keeps who is rushing (from the server's State / Stop payloads), the timeline
 * (intro, main, exit) for the local screen effects, speed lines in the world around rushing players (custom VFX geometry, or vanilla
 * particles with Use Vanilla VFX) and caps the FOV change from the huge sprint speed.
 */
public final class MonsterClient {
    static final class Rush { long start; int total; int intro; long end = -1; boolean noIntro; }
    static final Map<Integer, Rush> RUSH = new ConcurrentHashMap<>();
    static long now;
    public static final int EXIT_TICKS = 40;

    public static void onState(MonsterPayloads.State p) {
        Rush r = RUSH.computeIfAbsent(p.entityId(), k -> new Rush());
        r.start = now - p.elapsed();
        r.total = Math.max(1, p.total());
        r.noIntro = p.intro() <= 0;
        r.intro = Math.max(1, Math.min(p.intro(), p.total()));
        r.end = -1;
    }

    /** Effect removed early (milk, death, command): run a short exit instead of cutting off. */
    public static void onStop(MonsterPayloads.Stop p) {
        Rush r = RUSH.get(p.entityId());
        if (r == null) return;
        long t = now - r.start;
        if (t >= r.total) { RUSH.remove(p.entityId()); return; }
        if (r.end < 0) r.end = now + Math.min(EXIT_TICKS / 2, r.total - t);
    }

    public static void clear() { RUSH.clear(); }

    public static void tick() {
        now++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { RUSH.clear(); return; }
        RUSH.entrySet().removeIf(e -> {
            Rush r = e.getValue();
            return now - r.start > r.total + 2 || (r.end >= 0 && now > r.end + 2) || (mc.level.getEntity(e.getKey()) == null && now - r.start > 40);
        });
        if (com.noctra.zuckerwars.vfx.VfxSide.vanillaParticles()) vanillaLines(mc);
    }

    /** Effect timeline at partial tick pt: {seconds in, total seconds, intro seconds, exit 0..1 (1 = fully on)}; null when none. */
    public static float[] timeline(int entityId, float pt) {
        Rush r = RUSH.get(entityId);
        if (r == null) return null;
        float t = (now - r.start) + pt;
        float end = r.end >= 0 ? Math.min(r.total, r.end - r.start) : r.total;
        if (t > end) return null;
        float exitLen = r.end >= 0 ? EXIT_TICKS / 2f : EXIT_TICKS;
        float exit = Math.max(0f, Math.min(1f, (end - t) / exitLen));
        return new float[] {t / 20f, r.total / 20f, r.intro / 20f, exit};
    }

    /** 0..1 strength of the "running" visuals (outline, lines) for an entity: fades in over the intro and out at the end. */
    public static float strength(int entityId, float pt) {
        float[] tl = timeline(entityId, pt);
        if (tl == null) return 0f;
        Rush r = RUSH.get(entityId);
        float in = r != null && r.noIntro ? 1f : Math.min(1f, tl[0] / Math.max(0.05f, tl[2] * 0.6f));
        return Math.min(in, smooth(tl[3]));
    }

    public static boolean noIntro(int entityId) {
        Rush r = RUSH.get(entityId);
        return r != null && r.noIntro;
    }

    public static boolean any() { return !RUSH.isEmpty(); }

    static float smooth(float x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    /** The rush speeds the sprint up to 40 b/s: keep the FOV change of the speed attribute sane (at most +20 %). */
    public static void onFov(ComputeFovModifierEvent e) {
        if (e.getPlayer() == null || !RUSH.containsKey(e.getPlayer().getId())) return;
        e.setNewFovModifier(Math.min(e.getNewFovModifier(), 1.2f));
    }

    /** Speed lines in the world: streaks trailing behind every rushing entity that is moving fast (other players see them too). */
    public static void onSubmit(SubmitCustomGeometryEvent e) {
        if (RUSH.isEmpty() || !ZuckerwarsClientConfig.monsterScreenFx()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Object[]> list = new ArrayList<>();
        for (Map.Entry<Integer, Rush> en : RUSH.entrySet()) {
            Entity ent = mc.level.getEntity(en.getKey());
            if (ent == null) continue;
            if (ent == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            Vec3 v = ent.position().subtract(ent.xo, ent.yo, ent.zo);
            double sp = Math.hypot(v.x, v.z);
            float k = strength(en.getKey(), pt) * (float) Math.min(1, Math.max(0, (sp - 0.25) / 0.9));
            if (k > 0.02f) list.add(new Object[] {ent.getPosition(pt), new Vec3(v.x, 0, v.z).normalize(), ent.getBbHeight(), k, (long) ent.getId()});
        }
        // update7: chromatic aberration pulse every 2 s around every rushing entity (like the SCU Beacon CA), visible to others
        List<Object[]> caList = new ArrayList<>();
        for (Map.Entry<Integer, Rush> en : RUSH.entrySet()) {
            Entity ent = mc.level.getEntity(en.getKey());
            if (ent == null) continue;
            float k = strength(en.getKey(), pt);
            if (k > 0.02f) caList.add(new Object[] {ent.getPosition(pt), ent.getBbHeight(), k, en.getValue().start});
        }
        if (list.isEmpty() && caList.isEmpty()) return;
        Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
        double time = mc.level.getGameTime() + pt;
        VfxRenderTypes.submit(e.getSubmitNodeCollector(), e.getPoseStack(), VfxRenderTypes.energy(), (pose, vc) -> {
            VfxManager.Geo g = new VfxManager.Geo(pose, vc, cam);
            for (Object[] o : list) {
                Vec3 p = (Vec3) o[0], dir = (Vec3) o[1];
                float h = (float) o[2], k = (float) o[3];
                long seed = (long) o[4];
                Vec3 side = dir.cross(new Vec3(0, 1, 0));
                for (int i = 0; i < 14; i++) {
                    double a = hash(seed * 31 + i), b = hash(seed * 17 + i * 7);
                    double phase = (time * (0.35 + 0.25 * a) + b) % 1.0;
                    double len = 1.6 + 2.4 * a;
                    Vec3 base = p.add(side.scale((b - 0.5) * 1.6)).add(0, 0.1 + h * hash(seed + i * 13), 0).subtract(dir.scale(0.4 + phase * 3.0));
                    float alpha = k * (float) (1 - phase) * 0.85f;
                    int[] col = i % 3 == 0 ? new int[] {255, 70, 70} : i % 3 == 1 ? new int[] {80, 230, 255} : new int[] {220, 245, 255};
                    g.strip(base, base.subtract(dir.scale(len)), 0.035f, col, alpha);
                }
            }
            // update8: ring FX removed; replaced by chromatic aberration glitch outline in MonsterOutlineLayer (Iris-hooked).
        });
    }

    static void ring(VfxManager.Geo g, Vec3 c, float r, int[] col, float a) {
        int n = 40;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            Vec3 p0 = c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), p1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
            g.strip(p0, p1, 0.06f, col, a);
            g.strip(p0.add(0, 0.9, 0), p1.add(0, 0.9, 0), 0.04f, col, a * 0.6f);
        }
    }

    static void vanillaLines(Minecraft mc) {
        if (RUSH.isEmpty() || !ZuckerwarsClientConfig.monsterScreenFx()) return;
        for (Map.Entry<Integer, Rush> en : RUSH.entrySet()) {
            Entity ent = mc.level.getEntity(en.getKey());
            if (ent == null || (ent == mc.player && mc.options.getCameraType().isFirstPerson())) continue;
            Vec3 v = ent.position().subtract(ent.xo, ent.yo, ent.zo);
            if (Math.hypot(v.x, v.z) < 0.4 || strength(en.getKey(), 0) < 0.3f) continue;
            for (int i = 0; i < 3; i++) {
                double y = ent.getY() + ent.getBbHeight() * mc.level.getRandom().nextDouble();
                mc.level.addParticle(i == 0 ? new DustParticleOptions(0xFF4646, 0.8f) : i == 1 ? new DustParticleOptions(0x50E6FF, 0.8f) : ParticleTypes.END_ROD,
                    ent.getX() - v.x * 2 + (mc.level.getRandom().nextDouble() - 0.5) * 0.8, y, ent.getZ() - v.z * 2 + (mc.level.getRandom().nextDouble() - 0.5) * 0.8,
                    -v.x * 0.3, 0, -v.z * 0.3);
            }
        }
    }

    public static double hash(long x) {
        x ^= x >>> 33; x *= 0xff51afd7ed558ccdL; x ^= x >>> 33; x *= 0xc4ceb9fe1a85ec53L; x ^= x >>> 33;
        return (x >>> 11) * 0x1.0p-53;
    }

    private MonsterClient() {}
}
