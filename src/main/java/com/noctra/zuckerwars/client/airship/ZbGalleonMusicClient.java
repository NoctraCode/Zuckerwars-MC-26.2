package com.noctra.zuckerwars.client.airship;

import com.noctra.zuckerwars.config.ZuckerwarsClientConfig;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;
import com.noctra.zuckerwars.registry.ModSounds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * update16: "The Captain (Symphonic Metalcore Version)" boss music for the Zuckerborg Airship Galleon.
 * - Exactly ONE looping instance per client, no matter how many galleons are nearby (200-block area or more).
 * - looping = true and delay = 0 so streamed .ogg playback loops automatically from end to start.
 * - Keeps playing without restart when one galleon dies / leaves range while another living one is still in range.
 * - Fades out when no living galleon is in range, when leaving the world/dimension, or when the client toggle is off.
 */
public final class ZbGalleonMusicClient {
    static final class Music extends AbstractTickableSoundInstance {
        int fadeIn = 0;
        int fadeOut = -1;
        int age = 0;
        float distGain = 1.0f;
        Music() {
            super(ModSounds.THE_CAPTAIN.get(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.0f;
            this.x = 0; this.y = 0; this.z = 0;
        }
        void fadeOut() { if (fadeOut < 0) fadeOut = 0; }
        boolean stopping() { return fadeOut >= 0; }
        void cancelFade() { fadeOut = -1; }
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() {
            age++;
            if (fadeOut >= 0) {
                fadeOut++;
                volume = Math.max(0f, (1f - fadeOut / 40f) * Math.max(0.05f, distGain));
                if (fadeOut >= 40) stop();
            } else if (fadeIn < 30) {
                fadeIn++;
                volume = Math.max(0.0001f, (fadeIn / 30f) * distGain);
            } else {
                volume = Math.max(0.0001f, distGain);
            }
        }
    }

    private static Music sound;
    private static int scanTicker;
    private static int livingInRange;
    private static double nearestDist = Double.POSITIVE_INFINITY;
    private static Object lastLevel;
    /** Number of times a new music instance was started (for verification; stays low because there is only one instance). */
    public static int starts;

    public static boolean audible() { return sound != null && !sound.isStopped() && sound.getVolume() > 0.01f; }
    public static boolean hasInstance() { return sound != null && !sound.isStopped(); }
    public static int livingInRange() { return livingInRange; }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { stopAll(); lastLevel = null; return; }
        if (mc.level != lastLevel) { // dimension change / world change: drop the old instance
            stopAll();
            lastLevel = mc.level;
        }
        if (mc.isPaused()) return;
        if (++scanTicker >= 5) {
            scanTicker = 0;
            int n = 0;
            double minD2 = Double.POSITIVE_INFINITY;
            double r = ZuckerwarsConfig.zbGalleonMusicRadius();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof ZuckerborgAirshipEntity ship && !ship.isRemoved() && !ship.isCrashing()) {
                    double d2 = mc.player.distanceToSqr(ship);
                    if (ZbGalleonMusicLogic.withinRadius(d2, r)) {
                        n++;
                        if (d2 < minD2) minD2 = d2;
                    }
                }
            }
            livingInRange = n;
            nearestDist = Double.isFinite(minD2) ? Math.sqrt(minD2) : Double.POSITIVE_INFINITY;
        }
        if (sound != null && !sound.isStopped() && Double.isFinite(nearestDist)) {
            sound.distGain = ZbGalleonMusicLogic.distanceVolume(
                nearestDist,
                ZuckerwarsConfig.zbGalleonMusicFullRadius(),
                ZuckerwarsConfig.zbGalleonMusicRadius()
            );
        }
        if (sound != null && sound.isStopped()) sound = null;
        boolean has = sound != null;
        boolean fading = has && sound.stopping();
        boolean active = has && (sound.age < 40 || mc.getSoundManager().isActive(sound));
        ZbGalleonMusicLogic.Action a = ZbGalleonMusicLogic.decide(ZuckerwarsClientConfig.zbGalleonMusicEnabled(), livingInRange,
            com.noctra.zuckerwars.client.admiral.BossMusicClient.audible(), has, fading, active);
        switch (a) {
            case START -> startNew(mc);
            case CANCEL_FADE -> sound.cancelFade();
            case FADE_OUT -> sound.fadeOut();
            default -> {}
        }
        if (audible()) mc.getMusicManager().stopPlaying();
    }

    /** Replaces the single instance (the old one is stopped first: never two). */
    private static void startNew(Minecraft mc) {
        if (sound != null) {
            mc.getSoundManager().stop(sound);
        }
        sound = new Music();
        starts++;
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().play(sound);
    }

    public static void stopAll() {
        if (sound != null) {
            Minecraft.getInstance().getSoundManager().stop(sound);
        }
        sound = null;
        livingInRange = 0;
    }

    private ZbGalleonMusicClient() {}
}
