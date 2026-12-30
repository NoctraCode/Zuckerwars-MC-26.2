package com.noctra.zuckerwars.client.propulsion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.noctra.zuckerwars.item.PropulsionDevice;
import com.noctra.zuckerwars.network.PropulsionPayloads;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Client side of the Zuckerborg Propulsion Device: sends the Shift state while gliding with it worn, keeps the synced boost state
 * of every player (flames are drawn for all of them), and draws the boost meter HUD next to the hotbar while worn and not full.
 */
public final class PropulsionClient {
    static final class Remote { boolean boosting; int age; float deploy; }

    private static final Map<Integer, Remote> REMOTE = new HashMap<>();
    private static boolean lastHeld;
    private static int resend;
    private static float meter = 1f;
    private static boolean locked;
    private static int meterAge = 999;

    public static void onState(PropulsionPayloads.State p) {
        Minecraft mc = Minecraft.getInstance();
        Remote r = REMOTE.computeIfAbsent(p.entityId(), k -> new Remote());
        r.boosting = p.boosting();
        r.age = 0;
        if (mc.player != null && p.entityId() == mc.player.getId()) {
            meter = Math.max(0f, Math.min(1f, p.meter()));
            locked = p.locked();
            meterAge = 0;
        }
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        for (Remote r : REMOTE.values()) {
            r.age++;
            float target = r.boosting ? 1f : 0f;
            r.deploy += (target - r.deploy) * 0.28f;
            if (r.deploy < 0.01f && !r.boosting) r.deploy = 0f;
        }
        REMOTE.values().removeIf(r -> r.age > 20 && r.deploy <= 0.01f);
        meterAge++;
        if (mc.player == null || mc.getConnection() == null) { lastHeld = false; return; }
        boolean worn = PropulsionDevice.wearing(mc.player);
        boolean held = worn && mc.player.isFallFlying() && mc.options.keyShift.isDown() && mc.gui.screen() == null;
        if (held != lastHeld || (held && ++resend >= 10)) {
            resend = 0;
            lastHeld = held;
            try { ClientPacketDistributor.sendToServer(new PropulsionPayloads.Input(held)); } catch (Throwable ignored) {}
        }
    }

    public static boolean any() { for (Remote r : REMOTE.values()) if (r.boosting) return true; return false; }

    /** Players currently gliding with the device (boosting or not): flames/smoke are drawn for all of them. */
    public static List<Player> gliding(float pt) {
        List<Player> out = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return out;
        for (Player p : mc.level.players()) {
            if (!p.isFallFlying() || !PropulsionDevice.wearing(p)) continue;
            out.add(p);
        }
        return out;
    }

    public static boolean boosting(Player p) {
        Remote r = REMOTE.get(p.getId());
        if (r != null && r.boosting) return true;
        Minecraft mc = Minecraft.getInstance();
        return p == mc.player && p.isFallFlying() && mc.options.keyShift.isDown();
    }

    /** 0..1 flight intensity from speed (blocks/tick; 40 b/s = 2 b/t). */
    /** update8: smooth 0..1 jet-engine fold-out deploy factor (only > 0 during boost flight). */
    public static float deployById(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        Remote r = REMOTE.get(entityId);
        if (r != null) return r.deploy;
        if (mc.player != null && mc.player.getId() == entityId) {
            return (mc.player.isFallFlying() && mc.options.keyShift.isDown()) ? 1f : 0f;
        }
        return 0f;
    }

    /** update8: 0..1 speed factor for wing/jet animation by entity id. */
    public static float speedNormById(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0f;
        Entity e = mc.level.getEntity(entityId);
        if (!(e instanceof Player p)) return 0f;
        return Math.max(0f, Math.min(1f, (float) (p.getDeltaMovement().length() * 20.0 / 40.0)));
    }

    public static float intensity(Player p, float pt) {
        double sp = p.getDeltaMovement().length() * 20.0;
        return (float) Math.max(0, Math.min(1, sp / 40.0));
    }

    /** HUD: small meter right of the hotbar; blue = capacity, red = empty lockout (fills as the cooldown ends). */
    public static void renderHud(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !PropulsionDevice.wearing(mc.player)) return;
        if (meterAge > 200 || (meter >= 1f && !locked)) return;
        int w = 44, h = 5;
        int x = g.guiWidth() / 2 + 96, y = g.guiHeight() - 14;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xA0000000);
        int fillW = Math.round(w * meter);
        g.fill(x, y, x + fillW, y + h, locked ? 0xFFE04848 : 0xFF4FC3FF);
        if (!locked && fillW > 1) g.fill(x, y, x + fillW, y + 1, 0xFFBDEBFF);
    }

    public static void clear() { REMOTE.clear(); lastHeld = false; meter = 1f; locked = false; meterAge = 999; }

    private PropulsionClient() {}
}
