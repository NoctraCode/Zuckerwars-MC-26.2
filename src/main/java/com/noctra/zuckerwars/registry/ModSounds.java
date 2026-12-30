package com.noctra.zuckerwars.registry;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sound events. The animation JSON references sounds as {@code zuckerborg:<name>}; they are registered here as {@code zuckerwars:<name>}. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Zuckerwars.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> GRAND_ADMIRAL_THEME = register("music.zuckerborg_grand_admiral");
    /** update4: jukebox copy of the boss theme for the "Mr. Blue - NOCTRA" disc (positional, record category). */
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_MR_BLUE = register("music_disc.mr_blue");
    /** update16: "The Captain (Symphonic Metalcore Version)" - Zuckerborg Airship Galleon boss music + music disc. */
    public static final DeferredHolder<SoundEvent, SoundEvent> THE_CAPTAIN = register("music.the_captain");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_THE_CAPTAIN = register("music_disc.the_captain");

    // Joshua's custom Grand Admiral SFX (assets/zuckerwars/sounds/entity/zuckerborg_grand_admiral/*.ogg, normalized to about -17 LUFS mono)
    private static final String E = "entity.zuckerborg_grand_admiral.";
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_HURT = register(E + "hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_MELEE = register(E + "melee");
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_UPPERCUT_HOOK = register(E + "uppercut_hook");
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_ROUNDHOUSE_KICK = register(E + "roundhouse_kick");
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_FLYING_ATTACK = register(E + "flying_attack");
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_CHARGE_UP = register(E + "charge_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_DEFEATED = register(E + "defeated");
    public static final DeferredHolder<SoundEvent, SoundEvent> ADMIRAL_POWER_ON = register(E + "power_on");
    public static final String[] CUSTOM_SOUND_IDS = {E + "hurt", E + "melee", E + "uppercut_hook", E + "roundhouse_kick", E + "flying_attack",
        E + "charge_up", E + "defeated", E + "power_on"};

    /** Every sound name the Grand Admiral animation file uses (namespace stripped). */
    public static final String[] ANIMATION_SOUND_NAMES = {
        "attack_tell_charge", "block_impact", "body_impact", "boot_scuff", "boot_step", "boot_step_heavy", "boss_death_scream", "boss_hurt", "boss_hurt_heavy", "boss_roar", "combo_tell_roar", "dash_boom", "dash_charge", "dive_whoosh", "dodge_whoosh", "electric_convulse", "electric_sputter", "eyes_boot_up", "falling_wind", "flight_boost", "flight_brake", "heavy_kick_impact", "heavy_punch_impact", "kick_impact", "knee_impact", "knuckle_crack", "laser_charge", "laser_fire", "laser_fire_sustained", "laser_power_down", "launch_boom", "low_hum", "neck_crack", "power_up", "punch_impact", "slam_impact", "slam_windup", "taunt_come_here", "whoosh", "whoosh_heavy"
    };
    public static final Map<String, Supplier<SoundEvent>> ANIMATION_SOUNDS = new HashMap<>();

    static {
        for (String name : ANIMATION_SOUND_NAMES) {
            ANIMATION_SOUNDS.put(name, register("zuckerborg." + name));
        }
    }

    /** t51u: High Voltage AI Sentry Turret lightning crackle while firing and electrical hum when a player is within 1 block. */
    public static final DeferredHolder<SoundEvent, SoundEvent> HV_TURRET_CRACKLE = register("entity.high_voltage_turret.crackle");
    public static final DeferredHolder<SoundEvent, SoundEvent> HV_TURRET_HUM = register("entity.high_voltage_turret.hum");

    public static final DeferredHolder<SoundEvent, SoundEvent> ROTARY_ARROW_MINIGUN_SHOOT = register("item.rotary_arrow_minigun.shoot");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, path)));
    }

    private ModSounds() {}
}
