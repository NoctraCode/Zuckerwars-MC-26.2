package com.noctra.zuckerwars.config;

import java.util.List;

import com.noctra.zuckerwars.network.MusicFalloff;
import com.noctra.zuckerwars.util.AccelerationCurve;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * CLIENT config (zuckerwars-client.toml): display and audio only - nothing here is sent to or read by the server.
 * Graphics (Iris pipeline integration, Use Vanilla VFX) and the Grand Admiral boss music (volume, radii, drop-off).
 * Gameplay values live in the SERVER config ({@link ZuckerwarsConfig}).
 */
public final class ZuckerwarsClientConfig {
    static final String K = ZuckerwarsConfig.K;
    /** Music defaults (= update2 curve: 100% inside 200 blocks, linear to 1% at 800, silent beyond). */
    public static final double DEF_MUSIC_MASTER = 100, DEF_MUSIC_FULL = 200, DEF_MUSIC_MAX = 800, DEF_MUSIC_EDGE = 1;
    public static final AccelerationCurve DEF_MUSIC_CURVE = AccelerationCurve.LINEAR;

    public static final int CLIENT_CONFIG_VERSION = 2;
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue VERSION;
    public static final ModConfigSpec.BooleanValue IRIS_PIPELINE, USE_VANILLA_VFX, RESET_ALL, SCU_GLITCH_SCREEN, SCU_CHROMATIC,
        MONSTER_MONOCHROME, MONSTER_SCREEN_FX, MONSTER_OUTLINE, DISH_FLASH;
    /** update16: Zuckerborg Airship Galleon boss music toggle (client audio). */
    public static final ModConfigSpec.BooleanValue ZB_GALLEON_MUSIC;
    public static final ModConfigSpec.DoubleValue PD_SMOKE_LENGTH, PD_FLAME_LENGTH, PD_SCREEN_SHAKE;
    public static final double DEF_PD_SMOKE_LENGTH = 8.0, DEF_PD_FLAME_LENGTH = 4.0, DEF_PD_SCREEN_SHAKE = 0.1;
    public static final ModConfigSpec.DoubleValue MUSIC_MASTER, MUSIC_FULL, MUSIC_MAX, MUSIC_EDGE;
    public static final ModConfigSpec.EnumValue<AccelerationCurve> MUSIC_CURVE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Graphics").translation(K + "graphics").push("graphics");
        USE_VANILLA_VFX = b.comment("Always use vanilla particle effects instead of the custom GPU shader effects, with or without a shader pack.",
                "OFF (default): the custom GPU effects are used, also under an Iris/Oculus shader pack (see Iris pipeline integration).",
                "If a custom pipeline fails validation (no shader pack) the game falls back to vanilla particles for the session.")
            .translation(K + "use_vanilla_vfx").define("use_vanilla_vfx", false);
        IRIS_PIPELINE = b.comment("Iris pipeline integration: the custom GPU effects are registered with Iris/Oculus (IrisApi.assignPipeline)",
                "and drawn through the active shader pack's programs.",
                "ON (default): effects are drawn under a shader pack. OFF: while a shader pack is active the custom effects are not drawn",
                "(no particle fallback; turn on Use Vanilla VFX for particles). No effect without a shader pack.")
            .translation(K + "iris_pipeline").define("iris_pipeline_integration", true);
        SCU_GLITCH_SCREEN = b.comment("update5: show the glitch screen while an SCU portal teleports you (display only; the delay itself is a server setting). Default ON.")
            .translation(K + "scu_glitch_screen").define("scu_glitch_screen", true);
        SCU_CHROMATIC = b.comment("update5: chromatic-aberration fringes and glitch stutters on the SCU beam and SCU portals (display only). Default ON.")
            .translation(K + "scu_chromatic").define("scu_chromatic_aberration", true);
        MONSTER_MONOCHROME = b.comment("update6: M0N5T3R rush - fade the world to black and white (mobs and entities stay in colour). Display only. Default ON.")
            .translation(K + "monster_monochrome").define("m0n5t3r_monochrome", true);
        MONSTER_SCREEN_FX = b.comment("update6: M0N5T3R rush - glitch screen edges, speed lines and the intro / exit transitions on your screen. Display only. Default ON.")
            .translation(K + "monster_screen_fx").define("m0n5t3r_screen_effects", true);
        MONSTER_OUTLINE = b.comment("update6: chromatic-aberration outline and speed lines around players on a M0N5T3R rush (also other players). Display only. Default ON.")
            .translation(K + "monster_outline").define("m0n5t3r_outline", true);
        DISH_FLASH = b.comment("update6: white screen flash when a Satellite Dish fires its beam. Display only. Default ON.")
            .translation(K + "dish_flash").define("satellite_dish_flash", true);
        b.pop();

        b.comment("Zuckerborg Propulsion Device visuals (update7)").translation(K + "propulsion_visuals").push("propulsion_visuals");
        PD_FLAME_LENGTH = b.comment("Length in blocks of the blue rocket flames from the three rockets at full boost and top speed. Default 4.")
            .translation(K + "pd_flame_length").defineInRange("rocket_flame_length", DEF_PD_FLAME_LENGTH, 0.5, 16.0);
        PD_SMOKE_LENGTH = b.comment("How far behind the rockets the smoke trail reaches, in blocks (it lingers for 4 seconds). Default 8.")
            .translation(K + "pd_smoke_length").defineInRange("rocket_smoke_trail_length", DEF_PD_SMOKE_LENGTH, 0.0, 32.0);
        PD_SCREEN_SHAKE = b.comment("Screen shake while boosting, as a multiplier (0 = off, 0.1 = default; grows with the boost speed). Display only.")
            .translation(K + "pd_screen_shake").defineInRange("screen_shake_amount", DEF_PD_SCREEN_SHAKE, 0.0, 5.0);
        b.pop();

        b.comment("Grand Admiral boss music (heard only on this computer)").translation(K + "music").push("grand_admiral_music");
        MUSIC_MASTER = b.comment("Master volume of the boss music in percent (multiplied by Minecraft's Music slider). Default 100.")
            .translation(K + "music_master").defineInRange("master_volume_percent", DEF_MUSIC_MASTER, 0.0, 100.0);
        MUSIC_FULL = b.comment("Inside this many blocks from the Grand Admiral the music plays at full volume. Default 200.")
            .translation(K + "music_full").defineInRange("full_volume_radius", DEF_MUSIC_FULL, 0.0, MusicFalloff.MAX_RADIUS_LIMIT);
        MUSIC_MAX = b.comment("Maximum audible radius in blocks; silent beyond it. Raised above the full-volume radius if set lower. Default 800.")
            .translation(K + "music_max").defineInRange("max_audible_radius", DEF_MUSIC_MAX, 16.0, MusicFalloff.MAX_RADIUS_LIMIT);
        MUSIC_EDGE = b.comment("Drop-off limit: volume in percent at the maximum audible radius. Default 1.")
            .translation(K + "music_edge").defineInRange("edge_volume_percent", DEF_MUSIC_EDGE, 0.0, 100.0);
        MUSIC_CURVE = b.comment("Shape of the drop-off between the full-volume radius and the maximum radius (same curve list as the flight acceleration). Default LINEAR.")
            .translation(K + "music_curve").defineEnum("dropoff_curve", DEF_MUSIC_CURVE);
        b.pop();

        b.comment("Zuckerborg Airship Galleon boss music (heard only on this computer)").translation(K + "zb_galleon_music").push("zuckerborg_airship_galleon_music");
        ZB_GALLEON_MUSIC = b.comment("Play \"The Captain (Symphonic Metalcore Version)\" while within music_radius of a living Zuckerborg Airship Galleon. Default true.")
            .translation(K + "zb_galleon_music_enabled").define("enabled", true);
        b.pop();

        RESET_ALL = b.comment("Set to true and save to restore every Zuckerwars client setting to its default. Switches itself back to false.")
            .translation(K + "reset_all_client").define("reset_all", false);
        VERSION = b.comment("Internal client config version for migrating unchanged defaults across updates.").defineInRange("config_version", 1, 1, 999);
        SPEC = b.build();
    }

    static double get(ModConfigSpec.DoubleValue v, double def) {
        try { return SPEC.isLoaded() ? v.getAsDouble() : def; } catch (Throwable t) { return def; }
    }

    /** Iris pipeline integration (default ON; ON while the config is not loaded yet). */
    public static boolean irisPipeline() {
        try { return !SPEC.isLoaded() || IRIS_PIPELINE.getAsBoolean(); } catch (Throwable t) { return true; }
    }

    public static boolean scuGlitchScreen() {
        try { return !SPEC.isLoaded() || SCU_GLITCH_SCREEN.getAsBoolean(); } catch (Throwable t) { return true; }
    }

    public static boolean scuChromatic() {
        try { return !SPEC.isLoaded() || SCU_CHROMATIC.getAsBoolean(); } catch (Throwable t) { return true; }
    }

    static boolean on(ModConfigSpec.BooleanValue v) {
        try { return !SPEC.isLoaded() || v.getAsBoolean(); } catch (Throwable t) { return true; }
    }

    public static boolean monsterMonochrome() { return on(MONSTER_MONOCHROME); }

    public static boolean monsterScreenFx() { return on(MONSTER_SCREEN_FX); }

    public static boolean monsterOutline() { return on(MONSTER_OUTLINE); }

    public static boolean dishFlash() { return on(DISH_FLASH); }

    /** update16: Zuckerborg Airship Galleon boss music (default ON). */
    public static boolean zbGalleonMusicEnabled() { return on(ZB_GALLEON_MUSIC); }

    public static double propulsionFlameLength() { return Math.max(0.5, Math.min(16, get(PD_FLAME_LENGTH, DEF_PD_FLAME_LENGTH))); }
    public static double propulsionSmokeLength() { return Math.max(0, Math.min(32, get(PD_SMOKE_LENGTH, DEF_PD_SMOKE_LENGTH))); }
    public static double propulsionScreenShake() { return Math.max(0, Math.min(5, get(PD_SCREEN_SHAKE, DEF_PD_SCREEN_SHAKE))); }

    public static boolean useVanillaVfx() {
        try { return SPEC.isLoaded() && USE_VANILLA_VFX.getAsBoolean(); } catch (Throwable t) { return false; }
    }

    public static double musicMaster() { return Math.max(0, Math.min(1, get(MUSIC_MASTER, DEF_MUSIC_MASTER) / 100.0)); }

    public static double musicMaxRadius() { return Math.max(16, Math.min(MusicFalloff.MAX_RADIUS_LIMIT, get(MUSIC_MAX, DEF_MUSIC_MAX))); }

    public static double musicFullRadius() { return Math.max(0, Math.min(musicMaxRadius() - 1, get(MUSIC_FULL, DEF_MUSIC_FULL))); }

    public static double musicEdgeVolume() { return Math.max(0, Math.min(1, get(MUSIC_EDGE, DEF_MUSIC_EDGE) / 100.0)); }

    public static AccelerationCurve musicCurve() {
        try { AccelerationCurve c = SPEC.isLoaded() ? MUSIC_CURVE.get() : DEF_MUSIC_CURVE; return c == null ? DEF_MUSIC_CURVE : c; } catch (Throwable t) { return DEF_MUSIC_CURVE; }
    }

    /** The local music settings used by the client's single boss-music instance. */
    public static MusicFalloff.Params musicParams() {
        return new MusicFalloff.Params((float) musicMaster(), (float) musicFullRadius(), (float) musicMaxRadius(), (float) musicEdgeVolume(), (byte) musicCurve().ordinal());
    }

    /** Every client value (used by reset all and the config-split test). */
    public static List<ModConfigSpec.ConfigValue<?>> allValues() {
        return List.of(USE_VANILLA_VFX, IRIS_PIPELINE, SCU_GLITCH_SCREEN, SCU_CHROMATIC, MONSTER_MONOCHROME, MONSTER_SCREEN_FX, MONSTER_OUTLINE, DISH_FLASH, PD_FLAME_LENGTH, PD_SMOKE_LENGTH, PD_SCREEN_SHAKE, MUSIC_MASTER, MUSIC_FULL, MUSIC_MAX, MUSIC_EDGE, MUSIC_CURVE);
    }

    public static void onConfig(ModConfigEvent e) {
        if (e instanceof ModConfigEvent.Unloading || e.getConfig().getSpec() != SPEC) return;
        try {
            if (RESET_ALL.get()) { resetAllIfLoaded(); return; }
            if (VERSION.get() < CLIENT_CONFIG_VERSION) {
                if (Math.abs(PD_SCREEN_SHAKE.get() - 1.0) < 1e-9) PD_SCREEN_SHAKE.set(DEF_PD_SCREEN_SHAKE);
                VERSION.set(CLIENT_CONFIG_VERSION);
                SPEC.save();
            }
            if (MUSIC_MAX.get() <= MUSIC_FULL.get()) { MUSIC_MAX.set(Math.min(MusicFalloff.MAX_RADIUS_LIMIT, MUSIC_FULL.get() + 1)); SPEC.save(); }
        } catch (Throwable ignored) {
            // defaults are used where needed
        }
    }

    /** Restores every client value (config screen "reset all" and reset_all = true). */
    public static boolean resetAllIfLoaded() {
        try {
            if (!SPEC.isLoaded()) return false;
            for (ModConfigSpec.ConfigValue<?> v : allValues()) ZuckerwarsConfig.reset(v);
            RESET_ALL.set(false);
            SPEC.save();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private ZuckerwarsClientConfig() {}
}
