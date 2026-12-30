package com.noctra.zuckerwars.client.admiral;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.network.BossMusicPayloads;
import com.noctra.zuckerwars.network.MusicFalloff;
import com.noctra.zuckerwars.registry.ModSounds;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Client side of the boss music payloads (update3: ONE music instance per client). Every boss that wants music registers a
 * source position; a single looping {@link BossMusicSound} follows the nearest source. A boss that stops (dies, fight ends) only
 * removes its source; the theme fades out only when no source is left, so one boss dying while another lives never restarts it.
 * <p>
 * update4:
 * <ul>
 * <li>Root cause of "music stops after changing settings": while a singleplayer game is paused (any menu, e.g. the config screen)
 * the integrated server sends no POS packets but the client tick still aged the sources; after 5 s they timed out, the theme faded
 * out, and the POS packets that resumed afterwards were ignored for an unknown source (only START created one, and the server
 * sends START once per listener) - so the music stayed off until relog / dimension change. Now sources do not age while paused,
 * the sound does not time out while paused, and a POS for an unknown source re-creates it.</li>
 * <li>Watchdog: every 20 unpaused ticks, if a source is in range (audible volume) but the sound engine is not playing our instance
 * (SoundManager.isActive) for more than 8 s, the instance is stopped and replaced. Never more than one instance exists.</li>
 * </ul>
 */
public final class BossMusicClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int SOURCE_TIMEOUT_TICKS = 100;
    /** Silence (in unpaused ticks) inside the music range before the watchdog restarts the theme: 8 s. */
    public static final int RESTART_AFTER_TICKS = MusicFalloff.WATCHDOG_RESTART_TICKS;
    static final int CHECK_INTERVAL = 20;

    static final class Source { Vec3 pos; int age; MusicFalloff.Params params = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.musicParams(); }

    private static final Map<UUID, Source> SOURCES = new HashMap<>();
    private static BossMusicSound sound;
    private static int silentTicks, checkCounter;
    public static int restarts;

    public static void onStart(BossMusicPayloads.Start p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().identifier().equals(p.dimension())) return;
        Source s = SOURCES.computeIfAbsent(p.bossId(), k -> new Source());
        s.pos = new Vec3(p.x(), p.y(), p.z());
        s.age = 0;
        ensurePlaying();
    }

    public static void onPos(BossMusicPayloads.Pos p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Source s = SOURCES.get(p.bossId());
        boolean created = s == null;
        if (created) s = new Source(); // update4: POS for an unknown (timed-out) source re-creates it; the server only sends POS to listeners in its dimension
        s.pos = new Vec3(p.x(), p.y(), p.z());
        s.age = 0;
        if (created) { SOURCES.put(p.bossId(), s); ensurePlaying(); }
    }

    public static void onStop(BossMusicPayloads.Stop p) {
        Source s = SOURCES.remove(p.bossId());
        if (SOURCES.isEmpty() && sound != null) sound.fadeOut(s != null ? Math.max(1, p.fadeTicks()) : p.fadeTicks());
    }

    static void ensurePlaying() {
        Minecraft mc = Minecraft.getInstance();
        if (SOURCES.isEmpty()) return;
        if (sound != null && !sound.isStopped() && mc.getSoundManager().isActive(sound)) {
            sound.cancelFade();
            return;
        }
        startNew(mc);
    }

    /** Replaces the single instance (stop the old one first: never two). */
    static void startNew(Minecraft mc) {
        if (sound != null) { sound.stopNow(); mc.getSoundManager().stop(sound); }
        Vec3 ear = mc.gameRenderer.mainCamera().position();
        Source n = nearestSource(ear);
        sound = new BossMusicSound(ModSounds.GRAND_ADMIRAL_THEME.get(), n == null ? ear : n.pos, n == null ? MusicFalloff.Params.DEFAULT : n.params);
        silentTicks = 0;
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().play(sound);
    }

    static Source nearestSource(Vec3 ear) {
        List<Source> srcs = new ArrayList<>();
        List<Vec3> list = new ArrayList<>();
        for (Source s : SOURCES.values()) if (s.pos != null) { srcs.add(s); list.add(s.pos); }
        int i = MusicFalloff.nearestIndex(list, ear);
        return i < 0 ? null : srcs.get(i);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        MusicFalloff.Params local = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.musicParams(); // update4: CLIENT config, live
        for (Source s : SOURCES.values()) s.params = local;
        if (mc.isPaused()) return; // update4: nothing ages while the game is paused (no packets arrive then)
        SOURCES.values().removeIf(s -> ++s.age > SOURCE_TIMEOUT_TICKS);
        if (sound != null) {
            if (sound.isStopped()) sound = null;
            else if (SOURCES.isEmpty()) sound.fadeOut(20);
            else {
                Source n = nearestSource(mc.gameRenderer.mainCamera().position());
                if (n != null) sound.update(n.pos, n.params);
            }
        }
        if (sound == null && !SOURCES.isEmpty() && mc.level != null) ensurePlaying();
        watchdog(mc);
        if (audible()) mc.getMusicManager().stopPlaying();
    }

    /** update4 item 6: restart the theme after 8 s of silence while a boss is within the music range. */
    static void watchdog(Minecraft mc) {
        if (++checkCounter < CHECK_INTERVAL) return;
        checkCounter = 0;
        if (SOURCES.isEmpty() || mc.level == null) { silentTicks = 0; return; }
        Vec3 ear = mc.gameRenderer.mainCamera().position();
        Source n = nearestSource(ear);
        boolean inRange = n != null && ear.distanceTo(n.pos) <= n.params.edge();
        boolean playing = sound != null && !sound.isStopped() && !sound.stopping() && mc.getSoundManager().isActive(sound);
        if (!inRange || playing) { silentTicks = 0; return; }
        silentTicks += CHECK_INTERVAL;
        if (shouldRestart(silentTicks)) {
            restarts++;
            LOGGER.info("[Zuckerwars] Boss music was silent for {} s inside its range; restarting it", silentTicks / 20);
            startNew(mc);
        }
    }

    /** Pure: the watchdog fires once silence exceeds 8 s. */
    public static boolean shouldRestart(int silent) { return MusicFalloff.watchdogShouldRestart(silent); }

    public static boolean audible() {
        return sound != null && !sound.isStopped() && sound.getVolume() > 0.01f;
    }

    public static void stopAll() {
        if (sound != null) {
            sound.stopNow();
            Minecraft.getInstance().getSoundManager().stop(sound);
        }
        sound = null;
        silentTicks = 0;
        SOURCES.clear();
        LocatorCache.clear();
    }

    private BossMusicClient() {}
}
