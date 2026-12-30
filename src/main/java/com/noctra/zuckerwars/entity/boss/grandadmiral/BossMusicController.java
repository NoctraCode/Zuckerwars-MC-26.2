package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.noctra.zuckerwars.network.BossMusicPayloads;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server side of the boss music (AI_DESIGN §13). One entry per boss UUID (the entity is re-created on a dimension change).
 * Every position_update_ticks the listener loop sends START / POS / STOP to players by distance, not by entity tracking.
 */
public final class BossMusicController {
    private static final class Entry {
        boolean active;
        long startGameTime;
        ResourceKey<Level> dim;
        Vec3 pos = Vec3.ZERO;
        final Set<UUID> listeners = new HashSet<>();
    }

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();

    private BossMusicController() {}

    /** Called from the boss every server tick with its current music flag. */
    public static void tick(ZuckerborgGrandAdmiral boss, boolean musicActive) {
        MinecraftServer server = boss.level().getServer();
        if (server == null) return;
        Entry e = ENTRIES.computeIfAbsent(boss.getUUID(), k -> new Entry());
        long now = boss.level().getGameTime();
        if (musicActive && !e.active) e.startGameTime = now;
        boolean stopping = e.active && !musicActive;
        e.active = musicActive;
        e.dim = boss.level().dimension();
        e.pos = boss.position();
        int interval = Math.max(1, AdmiralTuning.i("music.position_update_ticks", 10));
        if (!stopping && now % interval != 0) return;
        short fade = (short) AdmiralTuning.i("music.reset_fade_ticks", 60);
        runListenerLoop(server, boss.getUUID(), e, now, BossMusicPayloads.REASON_RESET, fade);
    }

    private static void runListenerLoop(MinecraftServer server, UUID id, Entry e, long now, byte stopReason, short stopFade) {
        // update4: each client picks its own audible radius (CLIENT config, up to 4000); stream positions far enough for any setting
        double radius = Math.max(AdmiralTuning.d("music.radius_blocks", 1000), com.noctra.zuckerwars.network.MusicFalloff.MAX_RADIUS_LIMIT + 40);
        double hysteresis = Math.max(AdmiralTuning.d("music.stop_hysteresis_blocks", 1040), radius + 40);
        int elapsed = (int) Math.max(0, now - e.startGameTime);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean sameDim = p.level().dimension().equals(e.dim);
            double d = sameDim ? p.position().distanceTo(e.pos) : Double.MAX_VALUE;
            boolean listener = e.listeners.contains(p.getUUID());
            if (e.active && sameDim && d <= radius && !listener) {
                PacketDistributor.sendToPlayer(p, new BossMusicPayloads.Start(id, e.dim.identifier(), e.pos.x, e.pos.y, e.pos.z, elapsed, (byte) 0));
                e.listeners.add(p.getUUID());
            } else if (listener && (!e.active || !sameDim || d > hysteresis)) {
                byte reason = !e.active ? stopReason : BossMusicPayloads.REASON_LEFT_RADIUS;
                short fade = !e.active ? stopFade : (short) AdmiralTuning.i("music.unload_fade_ticks", 20);
                PacketDistributor.sendToPlayer(p, new BossMusicPayloads.Stop(id, reason, fade));
                e.listeners.remove(p.getUUID());
            } else if (listener) {
                PacketDistributor.sendToPlayer(p, new BossMusicPayloads.Pos(id, e.pos.x, e.pos.y, e.pos.z, elapsed));
            }
        }
        e.listeners.removeIf(u -> server.getPlayerList().getPlayer(u) == null);
    }

    /** Death (tick 96), or removal for good (UNLOAD): stop every listener with the given fade and forget the boss. */
    public static void stop(MinecraftServer server, UUID boss, byte reason, short fadeTicks) {
        Entry e = ENTRIES.remove(boss);
        if (e == null) return;
        for (UUID u : e.listeners) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p != null) PacketDistributor.sendToPlayer(p, new BossMusicPayloads.Stop(boss, reason, fadeTicks));
        }
    }

    /** Login, respawn and dimension change re-create the client level: forget the player so the next loop resends START. */
    public static void forgetListener(UUID player) {
        for (Entry e : ENTRIES.values()) e.listeners.remove(player);
    }

    public static void clearAll() { ENTRIES.clear(); }
}
