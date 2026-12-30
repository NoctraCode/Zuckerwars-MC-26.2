package com.noctra.zuckerwars.client.distant;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.distant.DistantRenderRegistry;
import com.noctra.zuckerwars.distant.DistantSyncable;
import com.noctra.zuckerwars.network.DistantPayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * Phase A item 1, client half: a local proxy copy of each registered entity the server reports, drawn only while the real entity is
 * not tracked by this client (beyond tracking range / view distance). The proxy is never added to the level and never ticks; it is
 * placed inside the far plane at a clamped distance and scaled so its on-screen size matches the true distance, and it uses the
 * fog-guarded distant render type. Any failure disables proxies for the session instead of crashing.
 */
public final class DistantClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int STALE_TICKS = 100;
    static final double MAX_RENDER = 1024;

    static final class Entry {
        Entity proxy; double tx, ty, tz; float yaw, body; int lastUpdate;
    }

    private static final Map<Integer, Entry> PROXIES = new HashMap<>();
    private static int clientTicks;
    private static boolean broken;

    public static void onUpdate(DistantPayloads.Update p) {
        if (broken) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            if (!Double.isFinite(p.x()) || !Double.isFinite(p.y()) || !Double.isFinite(p.z())) return;
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(p.typeId()).orElse(null);
            if (type == null || !DistantRenderRegistry.isRegistered(type)) return;
            Entry e = PROXIES.get(p.entityId());
            if (e == null || e.proxy.getType() != type || e.proxy.level() != mc.level) {
                Entity proxy = type.create(mc.level, EntitySpawnReason.LOAD);
                if (!(proxy instanceof DistantSyncable ds)) return;
                proxy.setId(-1_000_000 - p.entityId());
                ds.setDistantProxy(true);
                proxy.setPos(p.x(), p.y(), p.z());
                proxy.xo = p.x(); proxy.yo = p.y(); proxy.zo = p.z();
                e = new Entry();
                e.proxy = proxy;
                PROXIES.put(p.entityId(), e);
            }
            e.tx = p.x(); e.ty = p.y(); e.tz = p.z(); e.yaw = p.yRot(); e.body = p.bodyRot();
            e.lastUpdate = clientTicks;
            ((DistantSyncable) e.proxy).applyDistantState(p.state());
        } catch (Throwable t) { disable(t); }
    }

    public static void onRemove(DistantPayloads.Remove p) {
        PROXIES.remove(p.entityId());
    }

    public static void tick() {
        clientTicks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { PROXIES.clear(); return; }
        if (broken) return;
        try {
            for (Iterator<Entry> it = PROXIES.values().iterator(); it.hasNext();) {
                Entry e = it.next();
                Entity p = e.proxy;
                if (clientTicks - e.lastUpdate > STALE_TICKS || p.level() != mc.level) { it.remove(); continue; }
                p.xo = p.getX(); p.yo = p.getY(); p.zo = p.getZ();
                double nx = p.getX() + (e.tx - p.getX()) * 0.5, ny = p.getY() + (e.ty - p.getY()) * 0.5, nz = p.getZ() + (e.tz - p.getZ()) * 0.5;
                p.setDeltaMovement(nx - p.getX(), ny - p.getY(), nz - p.getZ());
                p.setPos(nx, ny, nz);
                p.yRotO = p.getYRot();
                p.setYRot(e.yaw);
                if (p instanceof LivingEntity le) {
                    le.yBodyRotO = le.yBodyRot; le.yBodyRot = e.body;
                    le.yHeadRotO = le.yHeadRot; le.yHeadRot = e.yaw;
                }
                p.tickCount++;
            }
        } catch (Throwable t) { disable(t); }
    }

    public static void onSubmit(SubmitCustomGeometryEvent ev) {
        if (broken || PROXIES.isEmpty()) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
            Vec3 cam = ev.getLevelRenderState().cameraRenderState.pos;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            double clampTo = Math.max(24.0, mc.options.getEffectiveRenderDistance() * 16.0 * 0.85);
            PoseStack ps = ev.getPoseStack();
            for (Map.Entry<Integer, Entry> me : PROXIES.entrySet()) {
                if (mc.level.getEntity(me.getKey()) != null) continue; // tracked: vanilla renders the real one
                Entity proxy = me.getValue().proxy;
                Vec3 rel = proxy.getPosition(pt).subtract(cam);
                double dist = rel.length();
                if (dist > MAX_RENDER || dist < 1.0E-3) continue;
                float s = dist > clampTo ? (float) (clampTo / dist) : 1f;
                EntityRenderState state = dispatcher.extractEntity(proxy, pt);
                state.shadowPieces.clear();
                state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
                ps.pushPose();
                ps.translate(rel.x * s, rel.y * s, rel.z * s);
                ps.scale(s, s, s);
                dispatcher.submit(state, ev.getLevelRenderState().cameraRenderState, 0, 0, 0, ps, ev.getSubmitNodeCollector());
                ps.popPose();
            }
        } catch (Throwable t) { disable(t); }
    }

    static void disable(Throwable t) {
        if (!broken) LOGGER.warn("Zuckerwars: distant rendering disabled for this session", t);
        broken = true;
        PROXIES.clear();
    }

    public static void clear() {
        PROXIES.clear();
        broken = false;
    }

    private DistantClient() {}
}
