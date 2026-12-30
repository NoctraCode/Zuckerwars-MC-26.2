package com.noctra.zuckerwars.client.admiral;

import com.noctra.zuckerwars.network.MusicFalloff;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Looping, non-positional boss theme whose volume follows MusicFalloff to the nearest boss (update3: one instance per client). */
public class BossMusicSound extends AbstractTickableSoundInstance {
    Vec3 bossPos;
    MusicFalloff.Params params;
    int sinceUpdate, fadeInTicks = 20, fadeInT, fadeOutTicks, fadeOutT = -1;

    BossMusicSound(SoundEvent event, Vec3 bossPos, MusicFalloff.Params params) {
        super(event, SoundSource.MUSIC, RandomSource.create());
        this.bossPos = bossPos;
        this.params = params;
        this.looping = true;
        this.delay = 0;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.relative = true;
        this.x = 0; this.y = 0; this.z = 0;
        this.volume = 0.0001f;
    }

    void update(Vec3 pos, MusicFalloff.Params p) { bossPos = pos; if (p != null) params = p; sinceUpdate = 0; }

    void fadeOut(int ticks) {
        if (fadeOutT >= 0) return;
        fadeOutTicks = Math.max(1, ticks);
        fadeOutT = 0;
    }

    boolean stopping() { return fadeOutT >= 0; }

    /** Another boss still wants music: keep playing (no restart flicker). */
    void cancelFade() { fadeOutT = -1; sinceUpdate = 0; }

    double distanceVolume() {
        Minecraft mc = Minecraft.getInstance();
        Vec3 ear = mc.gameRenderer.mainCamera().position();
        return params.volume(ear.distanceTo(bossPos));
    }

    @Override
    public void tick() {
        if (++sinceUpdate > 100) fadeOut(20); // client_timeout_ticks
        double fadeIn = Math.min(1.0, ++fadeInT / (double) fadeInTicks);
        double fadeOut = 1.0;
        if (fadeOutT >= 0) {
            fadeOut = 1.0 - (++fadeOutT) / (double) fadeOutTicks;
            if (fadeOut <= 0) { stop(); return; }
        }
        this.volume = (float) Math.max(0.0001, distanceVolume() * fadeIn * fadeOut);
    }

    void stopNow() { stop(); }

    /** Start even when the Music slider is at 0 so raising the slider mid-fight makes it audible (volume = ours x MUSIC x MASTER). */
    @Override
    public boolean canStartSilent() { return true; }
}
