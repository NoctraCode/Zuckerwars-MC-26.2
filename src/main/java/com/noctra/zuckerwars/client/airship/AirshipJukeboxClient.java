package com.noctra.zuckerwars.client.airship;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.noctra.zuckerwars.entity.airship.AirshipEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.JukeboxSong;

/**
 * update17: plays the SCU Airship Galleon jukebox song locally, following the ship, audible within 30 blocks.
 * Stops when the ship stops, is removed/unloaded, or the listener leaves the radius. Volume follows the ship's slider.
 */
public final class AirshipJukeboxClient {
    private AirshipJukeboxClient() {}
    public static final double RADIUS = 30.0;

    static final class ShipSound extends AbstractTickableSoundInstance {
        final int shipId;
        final String song;
        ShipSound(SoundEvent ev, AirshipEntity ship, String song) {
            super(ev, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.shipId = ship.getId();
            this.song = song;
            this.looping = true;
            this.delay = 0;
            this.attenuation = SoundInstance.Attenuation.LINEAR;
            this.x = ship.getX(); this.y = ship.getY(); this.z = ship.getZ();
            this.volume = ship.getJukeboxVolume() / 100f;
        }
        void end() { stop(); }
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) { stop(); return; }
            Entity e = mc.level.getEntity(shipId);
            if (!(e instanceof AirshipEntity ship) || ship.isRemoved() || !ship.isJukeboxPlaying() || !song.equals(ship.getJukeboxSong())) { stop(); return; }
            this.x = ship.getX(); this.y = ship.getY(); this.z = ship.getZ();
            double d = Math.sqrt(mc.player.distanceToSqr(ship));
            float vol = ship.getJukeboxVolume() / 100f;
            if (d > RADIUS) vol = 0f;
            else vol *= (float) (1.0 - d / RADIUS) * 0.35f + 0.65f * vol * (float) (1.0 - d / RADIUS) / Math.max(0.01f, vol == 0 ? 1 : vol);
            this.volume = Math.max(0f, vol);
        }
    }

    static final Map<Integer, ShipSound> PLAYING = new HashMap<>();
    public static int starts;

    public static boolean isPlaying(int shipId) { ShipSound s = PLAYING.get(shipId); return s != null && !s.isStopped(); }

    /** True while an audible SCU jukebox song is playing within 30 blocks of the local player. */
    public static boolean suppressesVanillaMusic() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof AirshipEntity ship && !ship.isRemoved() && ship.isJukeboxPlaying()
                    && ship.getJukeboxVolume() > 0 && mc.player.distanceToSqr(ship) <= RADIUS * RADIUS) {
                Identifier id = Identifier.tryParse(ship.getJukeboxSong());
                if (id != null && mc.level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).get(id).isPresent()) return true;
            }
        }
        return false;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { stopAll(); return; }
        Iterator<Map.Entry<Integer, ShipSound>> it = PLAYING.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            if (en.getValue().isStopped()) it.remove();
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof AirshipEntity ship)) continue;
            if (!ship.isJukeboxPlaying()) continue;
            if (mc.player.distanceToSqr(ship) > RADIUS * RADIUS) continue;
            ShipSound cur = PLAYING.get(ship.getId());
            if (cur != null && cur.song.equals(ship.getJukeboxSong()) && !cur.isStopped()) continue;
            if (cur != null) cur.end();
            Identifier id = Identifier.tryParse(ship.getJukeboxSong());
            if (id == null) continue;
            var holder = mc.level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).get(id);
            if (holder.isEmpty()) continue;
            JukeboxSong song = holder.get().value();
            ShipSound snd = new ShipSound(song.soundEvent().value(), ship, ship.getJukeboxSong());
            PLAYING.put(ship.getId(), snd);
            mc.getSoundManager().play(snd);
            starts++;
        }
        if (suppressesVanillaMusic()) mc.getMusicManager().stopPlaying();
    }

    public static void stopAll() {
        for (ShipSound s : PLAYING.values()) s.end();
        PLAYING.clear();
    }
}
