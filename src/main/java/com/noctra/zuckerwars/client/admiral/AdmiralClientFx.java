package com.noctra.zuckerwars.client.admiral;

import java.util.function.Supplier;

import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralAnim;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgGrandAdmiral;
import com.noctra.zuckerwars.registry.ModSounds;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Client keyframe hooks: the zuckerborg:* particle keyframes drive the GPU VFX (VfxManager), the 40 zuckerborg:* sound keyframes map to
 * zuckerwars:zuckerborg.* events in sounds.json. Instruction/marker keyframes are handled as no-ops (AdmiralAnim.instructionHook).
 */
public final class AdmiralClientFx {

    static final RandomSource RNG = RandomSource.create();

    public static void install() {
        AdmiralAnim.particleHook = e -> spawn(e.animatable(), e.keyframeData().getEffect(), e.keyframeData().getLocatorName());
        AdmiralAnim.soundHook = e -> {
            var point = e.controller().getCurrentAnimationPoint();
            String clip = point == null ? "" : point.animation().name().replace(AdmiralAnim.P, "");
            sound(e.animatable(), clip, e.keyframeData().getTime(), e.keyframeData().getSound());
        };
    }

    static String strip(String id) {
        int c = id.indexOf(':');
        return c >= 0 ? id.substring(c + 1) : id;
    }

    /** Particle keyframes become GPU VFX one-shots anchored to the vfx_* bones (no vanilla particles). */
    static void spawn(ZuckerborgGrandAdmiral boss, String effect, String locator) {
        if (boss == null || !boss.level().isClientSide()) return;
        VfxManager.keyframe(boss, effect, locator);
    }

    /** Played by the server (vanilla hurt/death sound path) so they are heard even when the model is not rendered: skip the keyframes. */
    static final java.util.Set<String> SERVER_PLAYED = java.util.Set.of("boss_hurt", "boss_hurt_heavy", "boss_death_scream");

    /**
     * Keyframe sound with per-clip overrides for the custom SFX that sounds.json cannot tell apart by name: the uppercut single and the
     * hook/uppercut moves inside combo A (hits 3-4) and combo C (body hook, hit 5) use the "uppercut and hook" file.
     */
    static void sound(ZuckerborgGrandAdmiral boss, String clip, double time, String id) {
        String name = strip(id);
        if (SERVER_PLAYED.contains(name) || !boss.level().isClientSide()) return;
        double ticks = time > 6.0 ? time : time * 20.0; // keyframe time unit guard (seconds vs ticks); windows below are >= 28 t
        boolean hook = "punch_impact".equals(name) && ("uppercut".equals(clip)
            || ("melee_combo_chain".equals(clip) && ticks >= 28 && ticks <= 56)
            || ("combo_rush_chain".equals(clip) && ticks >= 33 && ticks <= 44));
        if (hook) {
            boss.level().playLocalSound(boss.getX(), boss.getY() + 2, boss.getZ(), ModSounds.ADMIRAL_UPPERCUT_HOOK.get(), SoundSource.HOSTILE, 1f, 0.95f + RNG.nextFloat() * 0.1f, false);
            return;
        }
        sound(boss, id);
    }

    static void sound(ZuckerborgGrandAdmiral boss, String id) {
        Supplier<SoundEvent> s = ModSounds.ANIMATION_SOUNDS.get(strip(id));
        if (s == null || !boss.level().isClientSide()) return;
        boss.level().playLocalSound(boss.getX(), boss.getY() + 2, boss.getZ(), s.get(), SoundSource.HOSTILE, 1.0f, 0.95f + RNG.nextFloat() * 0.1f, false);
    }

    private AdmiralClientFx() {}
}
