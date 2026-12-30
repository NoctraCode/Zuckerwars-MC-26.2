package com.noctra.zuckerwars.config;

import java.util.List;

import net.minecraft.util.Mth;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.util.AccelerationCurve;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * SERVER config (zuckerwars-server.toml, per world in serverconfig/, synced to clients by NeoForge): every gameplay value -
 * difficulty preset, End arrival toggle, Grand Admiral health / damage / attack speed / flight speeds / acceleration curve,
 * Propulsion Device boost, SCU Beacon, and a "reset all" switch. Client code that needs one of these (Propulsion boost prediction)
 * reads this synced copy. Display / audio options live in the CLIENT config class; this class never reads them. Every getter is safe before the
 * config is loaded (returns the default) so nothing can crash on an early read. Presets multiply on top of the custom values;
 * min/max pairs are kept ordered on load.
 */
public final class ZuckerwarsConfig {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final String K = "zuckerwars.configuration.";

    public enum Preset implements net.neoforged.neoforge.common.TranslatableEnum {
        EASY(0.5, 0.5), NORMAL(1.0, 1.0), HARD(1.5, 1.2), EXTREME(2.0, 1.5), SKYEBROWS(3.0, 2.0);

        public final double hpMult, damageMult;

        Preset(double hp, double dmg) { this.hpMult = hp; this.damageMult = dmg; }

        @Override
        public net.minecraft.network.chat.Component getTranslatedName() {
            return net.minecraft.network.chat.Component.translatable("zuckerwars.configuration.preset." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    public static final double[] DEF_MELEE_MIN = {6, 10, 14}, DEF_MELEE_MAX = {10, 14, 18};
    public static final double[] DEF_RANGED_MIN = {6, 10, 14}, DEF_RANGED_MAX = {10, 14, 18};
    public static final double[] DEF_HP = {500, 500, 500};
    public static final double DEF_ATTACK_SPEED = 1.0, MIN_ATTACK_SPEED = 0.5, MAX_ATTACK_SPEED = 2.0;
    /** Designed (reference) cruise speed all flight speeds were authored against; the default cruise is 25 since update3b. */
    public static final double REF_CRUISE_BPS = 14, DEF_CRUISE_BPS = 25, DEF_MAX_FLY_BPS = 40;
    /** update4: Grand Admiral acceleration (default = update3 behaviour: linear, 1 s). */
    public static final AccelerationCurve DEF_FLIGHT_CURVE = AccelerationCurve.LINEAR;
    public static final double DEF_FLIGHT_ACCEL_S = 1.0;
    public static final int CONFIG_VERSION = 24;
    /** The pre-update4 COMMON file; its values are copied into a world's new server config once (the old file is left alone). */
    public static final String LEGACY_COMMON_FILE = "zuckerwars-common.toml";


    /** update4 Propulsion Device boost ramp (default reproduces the update3 feel: ~33 b/s top speed, reached in ~0.5 s). */
    public static final double DEF_PD_CAPACITY_S = 7.0, DEF_PD_COOLDOWN_S = 5.0, DEF_PD_MAX_SPEED = 40.0, DEF_PD_ACCEL_S = 7.6;
    public static final AccelerationCurve DEF_PD_CURVE = AccelerationCurve.QUADRATIC_EASE_OUT;

    /** update4 SCU Beacon defaults. */
    /** update5: per-tier potency bonus (added to the distance-band level); 0 = potency comes only from the band. */
    public static final int[] DEF_SCU_TIER_BONUS = {0, 0, 0, 0, 0, 0};
    public static final double[] DEF_SCU_RADIUS = {24, 48, 96, 192, 384};
    public static final int DEF_SCU_INTERVAL = 80, DEF_SCU_DURATION = 280;

    /** update5 EMP defaults: 1 + 1 x amplifier damage every 6-10 s, 1 s freeze. */
    public static final double DEF_EMP_BASE = 1.0, DEF_EMP_PER_LEVEL = 1.0, DEF_EMP_MIN_S = 6.0, DEF_EMP_MAX_S = 10.0, DEF_EMP_FREEZE_S = 1.0;
    /** update5 sky portal defaults. */
    public static final int DEF_PORTAL_HEIGHT = 16, DEF_PORTAL_DIAMETER = 30;
    public static final double DEF_PORTAL_OPEN_S = 15.0, DEF_PORTAL_GLITCH_S = 3.0;
    /** update5 SCU dimension defaults (main island; read when an island is created, stored with it). */
    public static final int DEF_ISLAND_SURFACE_Y = 210, DEF_ISLAND_RADIUS = 250, DEF_ISLAND_DOME = 50, DEF_VOID_Y = -2;
    /** update6: SCU Beacon EMP per potency level 1..5 (Joshua): damage 8/14/20/28/36, every 10/9/8/7/6 s. */
    public static final double[] DEF_EMP_BEACON_DAMAGE = {8, 14, 20, 28, 36}, DEF_EMP_BEACON_INTERVAL_S = {10, 9, 8, 7, 6};
    /** update6: minimum distance between two SCU portals (x/z, every dimension incl. the SCU). */
    public static final int DEF_PORTAL_MIN_DISTANCE = 200;
    /** update6 M0N5T3R drink. */
    public static final double DEF_MONSTER_COOLDOWN_S = 60, DEF_MONSTER_EFFECT_S = 30, DEF_MONSTER_INTRO_S = 1.5, DEF_MONSTER_MAX_SPEED = 44,
        DEF_MONSTER_ACCEL_S = 4.0, DEF_MONSTER_STEP = 3.0;
    public static final AccelerationCurve DEF_MONSTER_CURVE = AccelerationCurve.QUADRATIC_EASE_OUT;
    /** update7: no fall damage and quick water movement while the M0N5T3R rush lasts. */
    public static final boolean DEF_MONSTER_NO_FALL = true, DEF_MONSTER_WATER = true;
    public static final double DEF_MONSTER_WATER_EFF = 1.0;
    /** update7 Grand Admiral phase-3 regen per preset {hp, interval seconds}: easy, normal, hard, extreme, skyebrows. */
    public static final double[] DEF_REGEN_HP = {0, 0, 4, 8, 10}, DEF_REGEN_INTERVAL_S = {6, 6, 6, 6, 3};
    /** update7 Grand Admiral damage multiplier against non-player entities (except SCU-affiliated ones). */
    public static final double DEF_MOB_DAMAGE_MULT = 5.0;
    /** update7 ZCU portal defaults (same as the SCU portal) and the ZCU dimension disable toggle (false = enabled). */
    public static final int DEF_ZCU_PORTAL_HEIGHT = 2, DEF_ZCU_PORTAL_DIAMETER = 10;
    public static final boolean DEF_ZCU_AUTO_EFFECTS = true;
    public static final int DEF_ZCU_AUTO_RESISTANCE_AMP = 1, DEF_ZCU_AUTO_SPEED_AMP = 1, DEF_ZCU_AUTO_JUMP_AMP = 1;
    public static final double DEF_THROWABLE_COOLDOWN_S = 30.0, DEF_THROWABLE_NON_PLAYER_SPEED_S = 30.0;
    public static final int DEF_THROWABLE_NON_PLAYER_SPEED_LEVEL = 10;
    public static final double DEF_TURRET_HEALTH = 30.0, DEF_TURRET_RANGE = 50.0, DEF_TURRET_FIRE_INTERVAL_S = 2.0, DEF_TURRET_BARREL_DROP_CHANCE = 0.10;
    public static final double DEF_SENTRY_HEALTH = 50.0, DEF_SENTRY_RANGE = 50.0, DEF_SENTRY_FIRE_INTERVAL_S = 2.0, DEF_SENTRY_DAMAGE_MULT = 1.0;
    /** update10: Zuckerborg High Voltage Sentry Turret (Step 1) and High Voltage AI Sentry Turret (Step 2). */
    public static final double DEF_HV_TURRET_HEALTH = 40.0, DEF_HV_TURRET_RANGE = 20.0, DEF_HV_TURRET_DPS = 4.0, DEF_HV_TURRET_STREAM_S = 2.0, DEF_HV_TURRET_COOLDOWN_S = 0.5, DEF_HV_TURRET_BARREL_DROP = 0.10;
    public static final double DEF_HV_SENTRY_HEALTH = 50.0, DEF_HV_SENTRY_RANGE = 20.0, DEF_HV_SENTRY_DPS = 4.0, DEF_HV_SENTRY_STREAM_S = 2.0, DEF_HV_SENTRY_COOLDOWN_S = 0.5;
    public static final int DEF_HV_SENTRY_AMMO_PER_BURST = 1;
    /** update10 Step 4: Grand Admiral weapon-adaptive combat (grounded sword vs bow). */
    public static final boolean DEF_ADMIRAL_WEAPON_ADAPTIVE_AI = true;
    public static final double DEF_ADMIRAL_SWORD_AGGRESSION_MULT = 0.5;
    /** update11 Step 1: SCU Airship: Galleon defaults. */
    public static final double DEF_AIRSHIP_HEALTH = 1000.0;
    public static final double DEF_AIRSHIP_FORWARD_SPEED = 30.0; // blocks/sec
    public static final double DEF_AIRSHIP_FORWARD_ACCEL_S = 10.0; // seconds to reach top speed
    public static final double DEF_AIRSHIP_TURN_SPEED = 10.0; // deg/sec = 1 degree per 100 ms (t61u)
    public static final double DEF_AIRSHIP_ASCEND_SPEED = 10.0; // blocks/sec
    public static final double DEF_AIRSHIP_DESCEND_SPEED = 10.0; // blocks/sec
    public static final boolean DEF_AIRSHIP_TURRETS_TAKE_DAMAGE = true;
    /** t51u: airship rework defaults. */
    public static final double DEF_AIRSHIP_BOOST_SPEED = 45.0; // blocks/sec while holding Shift at the wheel
    public static final double DEF_AIRSHIP_STRAFE_SPEED = 10.0; // blocks/sec sideways (left/right keys)
    public static final double DEF_AIRSHIP_MENU_RANGE = 4.0; // blocks from the wheel for the H ship control menu
    public static final double DEF_AIRSHIP_FUEL_SECONDS_PER_COAL = 10.0; // 1 coal (1600 furnace ticks) every 10 s = 10x furnace rate
    public static final boolean DEF_AIRSHIP_REQUIRES_FUEL = true;
    public static final double DEF_AIRSHIP_AUTOPILOT_SPEED = 4.0; // blocks/sec
    public static final double DEF_AIRSHIP_AUTOPILOT_HEIGHT = 20.0; // blocks above the surface
    public static final double DEF_AIRSHIP_AUTOPILOT_RADIUS = 50.0; // targeting radius
    public static final boolean DEF_AIRSHIP_AUTOPILOT_TARGETING = true;
    public static final boolean DEF_AIRSHIP_AUTOPILOT_TARGET_HOSTILE = true;
    public static final boolean DEF_AIRSHIP_AUTOPILOT_TARGET_ZBORG = true;
    public static final boolean DEF_AIRSHIP_AUTOPILOT_TARGET_PLAYERS = false;
    /** t54u: autopilot altitude smoothing. */
    public static final boolean DEF_AIRSHIP_AP_SMOOTHING = true;
    public static final double DEF_AIRSHIP_AP_SMOOTH_VSPEED = 3.0; // max vertical speed b/s while smoothing
    public static final double DEF_AIRSHIP_AP_LOOKAHEAD = 32.0; // blocks ahead
    /** t55u: airship navigation & fixed outward turret defaults. */
    public static final double DEF_AIRSHIP_AUTOPILOT_MAX_ALT = 240.0; // max allowable altitude Y
    public static final double DEF_AIRSHIP_LANDING_RADIUS = 80.0; // blocks around destination to search flat open space
    public static final double DEF_AIRSHIP_TURRET_MAX_AIM_DEG = 50.0; // max aim angle in any direction from fixed outward facing
    public static final double DEF_AIRSHIP_TURRET_ROTATE_STEP_DEG = 30.0; // rotation button step in degrees
    public static final double DEF_AIRSHIP_TURRET_MAX_OFFSET_DEG = 60.0; // max user rotation offset so turret stays outward
    /** update11 Step 2: AI Sentry Cannon defaults. */
    public static final double DEF_CANNON_RANGE = 118.5;
    public static final double DEF_CANNON_HEALTH = 250.0;
    public static final double DEF_CANNON_DAMAGE = 25.0;
    public static final double DEF_CANNON_ZBORG_MULT = 3.0;
    public static final double DEF_CANNON_FIRE_INTERVAL_S = 4.0;
    public static final double DEF_CANNON_CHARGE_TIME_S = 2.0;
    public static final double DEF_CANNON_EXPLOSION_RADIUS = 5.0;
    /** update9: Grand Admiral Phase 4 toggle + Enderborg Dragon defaults. */
    public static final boolean DEF_PHASE4_ALL_DIFFICULTIES = true;
    public static final double DEF_KEVIN_HEALTH = 500.0, DEF_KEVIN_DAMAGE = 12.0, DEF_KEVIN_ATTACK_SPEED = 1.0;
    public static final double DEF_KEVIN_HEALTH_EASY = 300.0, DEF_KEVIN_HEALTH_NORMAL = 400.0, DEF_KEVIN_HEALTH_HARD = 500.0, DEF_KEVIN_HEALTH_EXTREME = 600.0, DEF_KEVIN_HEALTH_SKYEBROWS = 800.0;
    public static final double DEF_KEVIN_MAX_FOLLOW_DIST = 80.0;
    // update15: Zuckerborg Airship Galleon defaults
    public static final double DEF_ZB_GALLEON_HEALTH = 800.0;
    public static final double DEF_ZB_GALLEON_WEAPON_RANGE = 60.0;
    public static final double DEF_ZB_GALLEON_MAX_FOLLOW_DIST = 118.0;
    public static final double DEF_ZB_GALLEON_FLIGHT_SPEED_BPS = 3.0;
    public static final double DEF_ZB_GALLEON_VERTICAL_SPEED_BPS = 10.0;
    public static final double DEF_ZB_GALLEON_TURN_DEG_PER_100MS = 1.2;
    public static final int DEF_ZB_GALLEON_PORTAL_COOLDOWN_TICKS = 400;
    public static final int DEF_ZB_GALLEON_CRASH_TICKS = 140;
    public static final boolean DEF_ZB_GALLEON_SIM_SPAWN_ENABLED = true;
    public static final double DEF_ZB_GALLEON_SIM_SPAWN_CHANCE = 0.035;
    public static final int DEF_ZB_GALLEON_SIM_SPAWN_MAX_IN_RADIUS = 1;
    public static final double DEF_ZB_GALLEON_SIM_SPAWN_CAP_RADIUS = 256.0;
    public static final int DEF_ZB_GALLEON_SIM_SPAWN_CLEARANCE = 18;
    // update16
    public static final double DEF_ZB_GALLEON_BOSS_BAR_RADIUS = 200.0;
    public static final double DEF_ZB_GALLEON_WEAPON_BAR_RADIUS = 200.0;
    public static final double DEF_ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS = 22.0;
    public static final double DEF_ZB_GALLEON_BOOST_DISTANCE = 200.0;
    public static final double DEF_ZB_GALLEON_CANNON_RANGE = 118.0;
    public static final double DEF_ZB_GALLEON_CANNON_COOLDOWN_S = 16.0;
    public static final double DEF_ZB_GALLEON_TURRET_RANGE = 118.0;
    public static final double DEF_ZB_GALLEON_HV_RANGE = 60.0;
    public static final double DEF_ZB_GALLEON_HV_BEAM_SPEED_BPS = 10.0;
    public static final int DEF_ZB_GALLEON_HV_DAMAGE_DELAY_TICKS = 20;
    public static final int DEF_ZB_GALLEON_HV_ATTACK_TICKS = 200;
    public static final int DEF_ZB_GALLEON_HV_COOLDOWN_TICKS = 160;
    public static final double DEF_ZB_GALLEON_HV_TURN_DEG_PER_TICK = 4.0;
    public static final double DEF_ZB_GALLEON_MUSIC_RADIUS = 320.0;
    public static final double DEF_ZB_GALLEON_MUSIC_FULL_RADIUS = 220.0;
    public static final int DEF_SENTRY_AMMO_PER_SHOT = 1;
    public static final boolean DEF_ZBORG_PORTAL_SEEK = true, DEF_ZBORG_STAY_OVERWORLD = true, DEF_ZBORG_SIM_ISLAND_SPAWNS = true, DEF_ZBORG_NO_FRIENDLY_FIRE = true;
    public static final int DEF_ZBORG_PORTAL_RADIUS = 100;
    public static final double DEF_ZCU_PORTAL_OPEN_S = 15.0, DEF_ZCU_PORTAL_GLITCH_S = 3.0;
    public static final int DEF_ZCU_PORTAL_MIN_DISTANCE = 200;
    public static final boolean DEF_DISABLE_ZCU_DIMENSION = false;
    /** update7 Simulation dimension. */
    public static final boolean DEF_SIM_STRUCTURES = true, DEF_SIM_ZCUBES = true, DEF_SIM_CONVERT = true, DEF_SIM_PORTAL_SEEK = true, DEF_SIM_PORTAL_CHUNK_LOAD = true;
    public static final int DEF_SIM_ZCUBE_SPACING = 80, DEF_SIM_AGGRO_RADIUS = 30, DEF_SIM_PORTAL_RADIUS = 100;
    public static final int DEF_SIM_MAX_ZBORG_IN_RADIUS = 30, DEF_SIM_SPAWN_CAP_RADIUS = 60, DEF_SIM_MAX_BEES_IN_RADIUS = 4;
    public static final double DEF_SIM_LOOT_MULT = 1.0;
    /** update6 satellite crash + dish. */
    public static final double DEF_SAT_FALL_S = 7.0, DEF_DISH_ROTATE_S = 2.0, DEF_DISH_CHARGE_S = 6.0, DEF_DISH_FLASH_RADIUS = 96;
    public static final int DEF_SAT_LANDING_RADIUS = 20;

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ZCU_AUTO_EFFECTS;
    public static final ModConfigSpec.IntValue ZCU_AUTO_RESISTANCE_AMP, ZCU_AUTO_SPEED_AMP, ZCU_AUTO_JUMP_AMP;
    public static final ModConfigSpec.DoubleValue THROWABLE_COOLDOWN_S, THROWABLE_NON_PLAYER_SPEED_S;
    public static final ModConfigSpec.IntValue THROWABLE_NON_PLAYER_SPEED_LEVEL;
    public static final ModConfigSpec.DoubleValue TURRET_HEALTH, TURRET_RANGE, TURRET_FIRE_INTERVAL_S, TURRET_BARREL_DROP_CHANCE;
    public static final ModConfigSpec.DoubleValue SENTRY_HEALTH, SENTRY_RANGE, SENTRY_FIRE_INTERVAL_S, SENTRY_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue HV_TURRET_HEALTH, HV_TURRET_RANGE, HV_TURRET_DPS, HV_TURRET_STREAM_S, HV_TURRET_COOLDOWN_S, HV_TURRET_BARREL_DROP;
    public static final ModConfigSpec.DoubleValue HV_SENTRY_HEALTH, HV_SENTRY_RANGE, HV_SENTRY_DPS, HV_SENTRY_STREAM_S, HV_SENTRY_COOLDOWN_S;
    public static final ModConfigSpec.IntValue HV_SENTRY_AMMO_PER_BURST;
    public static final ModConfigSpec.BooleanValue ADMIRAL_WEAPON_ADAPTIVE_AI;
    public static final ModConfigSpec.DoubleValue ADMIRAL_SWORD_AGGRESSION_MULT;
    public static final ModConfigSpec.DoubleValue AIRSHIP_HEALTH, AIRSHIP_FORWARD_SPEED, AIRSHIP_FORWARD_ACCEL_S, AIRSHIP_TURN_SPEED, AIRSHIP_ASCEND_SPEED, AIRSHIP_DESCEND_SPEED;
    public static final ModConfigSpec.BooleanValue AIRSHIP_TURRETS_TAKE_DAMAGE;
    public static final ModConfigSpec.DoubleValue AIRSHIP_BOOST_SPEED, AIRSHIP_STRAFE_SPEED, AIRSHIP_MENU_RANGE, AIRSHIP_FUEL_SECONDS_PER_COAL;
    public static final ModConfigSpec.BooleanValue AIRSHIP_REQUIRES_FUEL;
    public static final ModConfigSpec.DoubleValue AIRSHIP_AUTOPILOT_SPEED, AIRSHIP_AUTOPILOT_HEIGHT, AIRSHIP_AUTOPILOT_RADIUS;
    public static final ModConfigSpec.BooleanValue AIRSHIP_AUTOPILOT_TARGETING, AIRSHIP_AUTOPILOT_TARGET_HOSTILE, AIRSHIP_AUTOPILOT_TARGET_ZBORG, AIRSHIP_AUTOPILOT_TARGET_PLAYERS;
    public static final ModConfigSpec.BooleanValue AIRSHIP_AP_SMOOTHING;
    public static final ModConfigSpec.DoubleValue AIRSHIP_AP_SMOOTH_VSPEED, AIRSHIP_AP_LOOKAHEAD;
    public static final ModConfigSpec.DoubleValue AIRSHIP_AUTOPILOT_MAX_ALT, AIRSHIP_LANDING_RADIUS, AIRSHIP_TURRET_MAX_AIM_DEG, AIRSHIP_TURRET_ROTATE_STEP_DEG, AIRSHIP_TURRET_MAX_OFFSET_DEG;
    public static final ModConfigSpec.DoubleValue CANNON_RANGE, CANNON_HEALTH, CANNON_DAMAGE, CANNON_ZBORG_MULT, CANNON_FIRE_INTERVAL_S, CANNON_CHARGE_TIME_S, CANNON_EXPLOSION_RADIUS;
    public static final ModConfigSpec.BooleanValue PHASE4_ALL_DIFFICULTIES;
    public static final ModConfigSpec.DoubleValue KEVIN_HEALTH, KEVIN_DAMAGE, KEVIN_ATTACK_SPEED;
    public static final ModConfigSpec.DoubleValue KEVIN_HEALTH_EASY, KEVIN_HEALTH_NORMAL, KEVIN_HEALTH_HARD, KEVIN_HEALTH_EXTREME, KEVIN_HEALTH_SKYEBROWS;
    public static final ModConfigSpec.DoubleValue KEVIN_MAX_FOLLOW_DIST;
    public static final ModConfigSpec.DoubleValue ZB_GALLEON_HEALTH, ZB_GALLEON_WEAPON_RANGE, ZB_GALLEON_MAX_FOLLOW_DIST,
        ZB_GALLEON_FLIGHT_SPEED_BPS, ZB_GALLEON_VERTICAL_SPEED_BPS, ZB_GALLEON_TURN_DEG_PER_100MS, ZB_GALLEON_SIM_SPAWN_CHANCE, ZB_GALLEON_SIM_SPAWN_CAP_RADIUS;
    public static final ModConfigSpec.IntValue ZB_GALLEON_PORTAL_COOLDOWN_TICKS, ZB_GALLEON_CRASH_TICKS,
        ZB_GALLEON_SIM_SPAWN_MAX_IN_RADIUS, ZB_GALLEON_SIM_SPAWN_CLEARANCE,
        ZB_GALLEON_HV_DAMAGE_DELAY_TICKS, ZB_GALLEON_HV_ATTACK_TICKS, ZB_GALLEON_HV_COOLDOWN_TICKS;
    public static final ModConfigSpec.DoubleValue ZB_GALLEON_BOSS_BAR_RADIUS, ZB_GALLEON_WEAPON_BAR_RADIUS, ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS,
        ZB_GALLEON_BOOST_DISTANCE, ZB_GALLEON_CANNON_RANGE, ZB_GALLEON_CANNON_COOLDOWN_S, ZB_GALLEON_TURRET_RANGE, ZB_GALLEON_HV_RANGE,
        ZB_GALLEON_HV_BEAM_SPEED_BPS, ZB_GALLEON_HV_TURN_DEG_PER_TICK, ZB_GALLEON_MUSIC_RADIUS, ZB_GALLEON_MUSIC_FULL_RADIUS;
    public static final ModConfigSpec.BooleanValue ZB_GALLEON_SIM_SPAWN_ENABLED;
    public static final ModConfigSpec.IntValue SENTRY_AMMO_PER_SHOT;
    public static final ModConfigSpec.BooleanValue ZBORG_PORTAL_SEEK, ZBORG_STAY_OVERWORLD, ZBORG_SIM_ISLAND_SPAWNS, ZBORG_NO_FRIENDLY_FIRE;
    public static final ModConfigSpec.IntValue ZBORG_PORTAL_RADIUS;
    public static final ModConfigSpec.IntValue SIM_MAX_ZBORG_IN_RADIUS, SIM_SPAWN_CAP_RADIUS, SIM_MAX_BEES_IN_RADIUS;
    public static final ModConfigSpec.EnumValue<Preset> PRESET;
    public static final ModConfigSpec.BooleanValue SPAWN_AFTER_DRAGON;
    public static final ModConfigSpec.BooleanValue RESET_ALL;
    public static final ModConfigSpec.DoubleValue[] MELEE_MIN = new ModConfigSpec.DoubleValue[3], MELEE_MAX = new ModConfigSpec.DoubleValue[3];
    public static final ModConfigSpec.DoubleValue[] RANGED_MIN = new ModConfigSpec.DoubleValue[3], RANGED_MAX = new ModConfigSpec.DoubleValue[3];
    public static final ModConfigSpec.DoubleValue[] HP = new ModConfigSpec.DoubleValue[3];
    public static final ModConfigSpec.DoubleValue ATTACK_SPEED, CRUISE_SPEED, MAX_FLY_SPEED, FLIGHT_ACCEL_S;
    public static final ModConfigSpec.EnumValue<AccelerationCurve> FLIGHT_CURVE;
    public static final ModConfigSpec.DoubleValue PD_CAPACITY, PD_COOLDOWN, PD_MAX_SPEED, PD_ACCEL_S;
    public static final ModConfigSpec.EnumValue<AccelerationCurve> PD_CURVE;
    public static final ModConfigSpec.IntValue[] SCU_TIER_BONUS = new ModConfigSpec.IntValue[6];
    public static final ModConfigSpec.DoubleValue EMP_BASE, EMP_PER_LEVEL, EMP_MIN_S, EMP_MAX_S, EMP_FREEZE_S;
    public static final ModConfigSpec.IntValue PORTAL_HEIGHT, PORTAL_DIAMETER;
    public static final ModConfigSpec.DoubleValue PORTAL_OPEN_S, PORTAL_GLITCH_S;
    public static final ModConfigSpec.IntValue ISLAND_SURFACE_Y, ISLAND_RADIUS, ISLAND_DOME, VOID_Y;
    public static final ModConfigSpec.DoubleValue[] SCU_RADIUS = new ModConfigSpec.DoubleValue[5];
    public static final ModConfigSpec.IntValue SCU_INTERVAL, SCU_DURATION;
    public static final ModConfigSpec.IntValue VERSION;
    public static final ModConfigSpec.DoubleValue[] EMP_BEACON_DAMAGE = new ModConfigSpec.DoubleValue[5], EMP_BEACON_INTERVAL = new ModConfigSpec.DoubleValue[5];
    public static final ModConfigSpec.IntValue PORTAL_MIN_DISTANCE, SAT_LANDING_RADIUS;
    public static final ModConfigSpec.DoubleValue MONSTER_COOLDOWN, MONSTER_EFFECT, MONSTER_INTRO, MONSTER_MAX_SPEED, MONSTER_ACCEL_S, MONSTER_STEP;
    public static final ModConfigSpec.EnumValue<AccelerationCurve> MONSTER_CURVE;
    public static final ModConfigSpec.DoubleValue SAT_FALL_S, DISH_ROTATE_S, DISH_CHARGE_S, DISH_FLASH_RADIUS;

    public static final ModConfigSpec.BooleanValue MONSTER_NO_FALL, MONSTER_WATER, DISABLE_ZCU_DIMENSION, SIM_STRUCTURES, SIM_ZCUBES, SIM_PORTAL_SEEK, SIM_CONVERT, SIM_PORTAL_CHUNK_LOAD;
    public static final ModConfigSpec.DoubleValue MONSTER_WATER_EFF, MOB_DAMAGE_MULT, SIM_LOOT_MULT, ZCU_PORTAL_OPEN_S, ZCU_PORTAL_GLITCH_S;
    public static final ModConfigSpec.DoubleValue[] REGEN_HP = new ModConfigSpec.DoubleValue[5], REGEN_INTERVAL = new ModConfigSpec.DoubleValue[5];
    public static final ModConfigSpec.IntValue ZCU_PORTAL_HEIGHT, ZCU_PORTAL_DIAMETER, ZCU_PORTAL_MIN_DISTANCE, SIM_ZCUBE_SPACING, SIM_AGGRO_RADIUS, SIM_PORTAL_RADIUS;
    public static final String[] PRESET_NAMES = {"easy", "normal", "hard", "extreme", "skyebrows"};
    static final String[] TIER_NAMES = {"copper", "iron", "redstone", "gold", "diamond", "emerald"};

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Difficulty and customization").translation(K + "difficulty").push("difficulty");
        PRESET = b.comment("Difficulty preset. Multiplies the Grand Admiral's health and damage below:",
                "Easy -50% HP / -50% damage, Normal x1, Hard +50% / +20%, Extreme +100% / +50%, Skyebrows +200% / +100%.")
            .translation(K + "preset").defineEnum("preset", Preset.NORMAL);
        SPAWN_AFTER_DRAGON = b.comment("When the Ender Dragon dies in the End, a satellite crashes near the exit portal and leaves a Satellite Dish (update6).",
                "Powering the dish with redstone plays the Zuckerborg Cube arrival and summons the Grand Admiral. OFF = no satellite crash.")
            .translation(K + "spawn_after_dragon").define("spawn_after_dragon", true);
        RESET_ALL = b.comment("Set to true and save to restore every Zuckerwars setting to its default. Switches itself back to false.")
            .translation(K + "reset_all").define("reset_all", false);
        b.pop();

        b.comment("Zuckerborg Grand Admiral").translation(K + "grand_admiral").push("grand_admiral");
        for (int i = 0; i < 3; i++) {
            int p = i + 1;
            MELEE_MIN[i] = b.comment("Phase " + p + " melee (ground) damage, lowest roll, in health points (2 = one heart). Rolls land on 0.5 steps; the preset multiplies it.")
                .translation(K + "p" + p + "_melee_min").defineInRange("p" + p + "_melee_min", DEF_MELEE_MIN[i], 0.5, 500.0);
            MELEE_MAX[i] = b.comment("Phase " + p + " melee (ground) damage, highest roll. Raised to the minimum if set lower.")
                .translation(K + "p" + p + "_melee_max").defineInRange("p" + p + "_melee_max", DEF_MELEE_MAX[i], 0.5, 500.0);
        }
        for (int i = 0; i < 3; i++) {
            int p = i + 1;
            RANGED_MIN[i] = b.comment("Phase " + p + " flying/ranged damage (lasers, bolts, swoops, charges, dives, aerial attacks), lowest roll.")
                .translation(K + "p" + p + "_ranged_min").defineInRange("p" + p + "_ranged_min", DEF_RANGED_MIN[i], 0.5, 500.0);
            RANGED_MAX[i] = b.comment("Phase " + p + " flying/ranged damage, highest roll. Raised to the minimum if set lower.")
                .translation(K + "p" + p + "_ranged_max").defineInRange("p" + p + "_ranged_max", DEF_RANGED_MAX[i], 0.5, 500.0);
        }
        for (int i = 0; i < 3; i++) {
            int p = i + 1;
            HP[i] = b.comment("Health of phase " + p + " (separate health bar per phase). Living bosses are rescaled proportionally when changed.")
                .translation(K + "p" + p + "_hp").defineInRange("p" + p + "_hp", DEF_HP[i], 10.0, 100000.0);
        }
        ATTACK_SPEED = b.comment("Base attack speed. Scales attack timing and attack animation speed together (1.0 = designed speed, 2.0 = twice as fast).")
            .translation(K + "attack_speed").defineInRange("attack_speed", DEF_ATTACK_SPEED, MIN_ATTACK_SPEED, MAX_ATTACK_SPEED);
        CRUISE_SPEED = b.comment("Cruise flying speed in blocks per second. All his other flight speeds scale by the same ratio (default 25; his designed speeds assume 14, so 25 = x1.79; always limited by Max Flying Speed).")
            .translation(K + "cruise_speed").defineInRange("cruise_speed", DEF_CRUISE_BPS, 2.0, 80.0);
        MAX_FLY_SPEED = b.comment("Hard cap on his flying speed in blocks per second, in every mode (after the cruise ratio and preset).")
            .translation(K + "max_fly_speed").defineInRange("max_fly_speed", DEF_MAX_FLY_BPS, 5.0, 80.0);
        FLIGHT_CURVE = b.comment("Shape of his flying acceleration toward the target speed (also when the target speed changes mid-flight):",
                "LINEAR - Smooth; QUADRATIC_EASE_IN - Build momentum; QUADRATIC_EASE_OUT - Quick then levels off smoothly;",
                "EXPONENTIAL - Slow then violently accelerates to max speed; LOGARITHMIC - 75% speed almost immediately then levels off the rest;",
                "S_CURVE - Smoothly eases from low speed to cruising in the middle and settles gently at top speed.")
            .translation(K + "flight_curve").defineEnum("flight_accel_curve", DEF_FLIGHT_CURVE);
        FLIGHT_ACCEL_S = b.comment("Seconds to accelerate from his current speed to the target speed (default 1.0). Slowing down is always immediate.")
            .translation(K + "flight_accel_seconds").defineInRange("flight_accel_seconds", DEF_FLIGHT_ACCEL_S, 0.05, 10.0);
        b.pop();


        b.comment("update7: Grand Admiral phase-3 health regeneration per difficulty preset (only in phase 3; 0 = none).").translation(K + "admiral_regen").push("phase3_regen");
        for (int i = 0; i < 5; i++) {
            REGEN_HP[i] = b.comment("Health points regenerated each interval in " + PRESET_NAMES[i] + " mode (phase 3 only). Default " + (int) DEF_REGEN_HP[i] + ".")
                .translation(K + "regen_hp_" + PRESET_NAMES[i]).defineInRange(PRESET_NAMES[i] + "_hp", DEF_REGEN_HP[i], 0.0, 1000.0);
            REGEN_INTERVAL[i] = b.comment("Seconds between regeneration pulses in " + PRESET_NAMES[i] + " mode. Default " + (int) DEF_REGEN_INTERVAL_S[i] + ".")
                .translation(K + "regen_interval_" + PRESET_NAMES[i]).defineInRange(PRESET_NAMES[i] + "_interval_seconds", DEF_REGEN_INTERVAL_S[i], 0.25, 600.0);
        }
        b.pop();
        MOB_DAMAGE_MULT = b.comment("update7: multiplier on the Grand Admiral's damage to non-player entities and mobs (SCU-affiliated entities excluded). Default 5.")
            .translation(K + "mob_damage_mult").defineInRange("non_player_damage_multiplier", DEF_MOB_DAMAGE_MULT, 0.0, 100.0);

        b.comment("Zuckerborg Propulsion Device").translation(K + "propulsion_device").push("propulsion_device");
        PD_CAPACITY = b.comment("Boost capacity in seconds. Holding Shift while gliding drains it; it refills 1 s per 1 s when not boosting.")
            .translation(K + "pd_capacity").defineInRange("boost_capacity_seconds", DEF_PD_CAPACITY_S, 0.5, 60.0);
        PD_COOLDOWN = b.comment("Lockout in seconds after the meter runs empty. The meter is full when it ends.")
            .translation(K + "pd_cooldown").defineInRange("empty_cooldown_seconds", DEF_PD_COOLDOWN_S, 0.0, 60.0);
        PD_MAX_SPEED = b.comment("Top boost speed in blocks per second (default 40, update7).")
            .translation(K + "pd_max_speed").defineInRange("max_boost_speed", DEF_PD_MAX_SPEED, 5.0, 80.0);
        PD_CURVE = b.comment("Shape of the boost acceleration (same curve list as the Grand Admiral). Default QUADRATIC_EASE_OUT (like the update3 boost).")
            .translation(K + "pd_curve").defineEnum("boost_accel_curve", DEF_PD_CURVE);
        PD_ACCEL_S = b.comment("Seconds from a standstill to the top boost speed (the ramp starts from your current speed). Default 9.6 (update7).").translation(K + "pd_accel_seconds").defineInRange("boost_accel_seconds", DEF_PD_ACCEL_S, 0.05, 60.0);
        b.pop();

        b.comment("SCU Beacon").translation(K + "scu_beacon").push("scu_beacon");
        for (int i = 0; i < 6; i++) {
            SCU_TIER_BONUS[i] = b.comment("Extra effect levels for a tier " + (i + 1) + " (" + TIER_NAMES[i] + ") pyramid, added to the distance-band level (default 0).",
                    "Potency = the band the entity stands in: with N layers, inside the 1-layer radius = level N, each radius band further out = one level less,",
                    "the outermost band = level I. The tier decides which effects can be chosen; caps: Slowness II, Weakness II, Resistance IV, Glowing I.")
                .translation(K + "scu_bonus_" + TIER_NAMES[i]).defineInRange("tier" + (i + 1) + "_" + TIER_NAMES[i] + "_bonus", DEF_SCU_TIER_BONUS[i], 0, 9);
        }
        for (int i = 0; i < 5; i++) {
            SCU_RADIUS[i] = b.comment("Effect radius in blocks with " + (i + 1) + " pyramid layer" + (i == 0 ? "" : "s") + ". Default " + (int) DEF_SCU_RADIUS[i] + ".")
                .translation(K + "scu_radius_" + (i + 1)).defineInRange("radius_" + (i + 1) + "_layer" + (i == 0 ? "" : "s"), DEF_SCU_RADIUS[i], 1.0, 1024.0);
        }
        SCU_INTERVAL = b.comment("Effect application interval in ticks (20 = 1 s). Default 80.")
            .translation(K + "scu_interval").defineInRange("effect_interval_ticks", DEF_SCU_INTERVAL, 10, 1200);
        SCU_DURATION = b.comment("Duration of each applied effect in ticks; always at least the interval + 40 so effects never flicker. Default 280.")
            .translation(K + "scu_duration").defineInRange("effect_duration_ticks", DEF_SCU_DURATION, 20, 12000);
        b.pop();

        b.comment("EMP effect (only affects Zuckerborg-affiliated entities)").translation(K + "emp").push("emp");
        EMP_BASE = b.comment("Damage per EMP zap at level I, in health points. Default 1.")
            .translation(K + "emp_base").defineInRange("base_damage", DEF_EMP_BASE, 0.0, 1000.0);
        EMP_PER_LEVEL = b.comment("Extra damage per zap for each level above I (level II = base + this). Default 1, so level N deals N.")
            .translation(K + "emp_per_level").defineInRange("damage_per_level", DEF_EMP_PER_LEVEL, 0.0, 1000.0);
        EMP_MIN_S = b.comment("Shortest random time between zaps in seconds. Default 6.")
            .translation(K + "emp_min").defineInRange("min_interval_seconds", DEF_EMP_MIN_S, 0.5, 300.0);
        EMP_MAX_S = b.comment("Longest random time between zaps in seconds (raised to the minimum if lower). Default 10.")
            .translation(K + "emp_max").defineInRange("max_interval_seconds", DEF_EMP_MAX_S, 0.5, 300.0);
        EMP_FREEZE_S = b.comment("How long each zap stops the entity's movement, in seconds. Default 1.")
            .translation(K + "emp_freeze").defineInRange("freeze_seconds", DEF_EMP_FREEZE_S, 0.0, 10.0);
        for (int i = 0; i < 5; i++) {
            EMP_BEACON_DAMAGE[i] = b.comment("SCU Beacon EMP at potency level " + (i + 1) + " (the distance band): damage per zap. Default " + (int) DEF_EMP_BEACON_DAMAGE[i] + ".",
                    "Beacon EMP uses these fixed values instead of base_damage / the random interval; levels above V use level V.")
                .translation(K + "emp_beacon_damage_" + (i + 1)).defineInRange("beacon_damage_level_" + (i + 1), DEF_EMP_BEACON_DAMAGE[i], 0.0, 1000.0);
            EMP_BEACON_INTERVAL[i] = b.comment("SCU Beacon EMP at potency level " + (i + 1) + ": seconds between zaps. Default " + (int) DEF_EMP_BEACON_INTERVAL_S[i] + ".")
                .translation(K + "emp_beacon_interval_" + (i + 1)).defineInRange("beacon_interval_seconds_level_" + (i + 1), DEF_EMP_BEACON_INTERVAL_S[i], 0.5, 300.0);
        }
        b.pop();

        b.comment("SCU sky portal (opened by placing a WH1T3 M0N5T3R in an SCU Beacon)").translation(K + "scu_portal").push("scu_portal");
        PORTAL_HEIGHT = b.comment("Height of the sky portal above the SCU Beacon in blocks (lowered to fit under the build limit). Default 16 (update7; was 150).")
            .translation(K + "portal_height").defineInRange("height_above_beacon", DEF_PORTAL_HEIGHT, 4, 400);
        PORTAL_DIAMETER = b.comment("Diameter of the sky portal in blocks. Default 30.")
            .translation(K + "portal_diameter").defineInRange("diameter", DEF_PORTAL_DIAMETER, 6, 96);
        PORTAL_OPEN_S = b.comment("Length of the opening animation (rising beam) in seconds; the portal can be entered after it. Default 15.")
            .translation(K + "portal_open").defineInRange("opening_seconds", DEF_PORTAL_OPEN_S, 1.0, 120.0);
        PORTAL_GLITCH_S = b.comment("Glitch-screen time before the teleport, in seconds. Default 3.")
            .translation(K + "portal_glitch").defineInRange("glitch_seconds", DEF_PORTAL_GLITCH_S, 0.0, 20.0);
        PORTAL_MIN_DISTANCE = b.comment("update6: two SCU portals cannot be closer than this many blocks (horizontal x/z distance, checked across every dimension",
                "and the SCU, because all portals map 1:1 into the one shared SCU dimension). Default 200.")
            .translation(K + "portal_min_distance").defineInRange("min_portal_distance", DEF_PORTAL_MIN_DISTANCE, 0, 2000);
        b.pop();

        b.comment("SCU dimension (sky islands). Island values are stored with each island when its portal first opens.").translation(K + "scu_dimension").push("scu_dimension");
        ISLAND_SURFACE_Y = b.comment("Surface height (grass layer) of a portal's main island. Default 210 (above the clouds at 192).")
            .translation(K + "island_y").defineInRange("main_island_surface_y", DEF_ISLAND_SURFACE_Y, 100, 300);
        ISLAND_RADIUS = b.comment("Radius of a portal's main island in blocks. Default 250.")
            .translation(K + "island_radius").defineInRange("main_island_radius", DEF_ISLAND_RADIUS, 16, 400);
        ISLAND_DOME = b.comment("Depth of the inverted dome under the main island in blocks. Default 50.")
            .translation(K + "island_dome").defineInRange("main_island_dome_depth", DEF_ISLAND_DOME, 4, 150);
        VOID_Y = b.comment("Players falling below this height in the SCU are dropped into the Overworld from the build limit instead of taking void damage. Default -2.")
            .translation(K + "void_y").defineInRange("void_threshold_y", DEF_VOID_Y, -60, 60);
        b.pop();

        b.comment("M0N5T3R energy drink (update6)").translation(K + "monster").push("m0n5t3r");
        MONSTER_COOLDOWN = b.comment("Cooldown after drinking a M0N5T3R, in seconds (the can is never used up). Default 60.")
            .translation(K + "monster_cooldown").defineInRange("cooldown_seconds", DEF_MONSTER_COOLDOWN_S, 1.0, 3600.0);
        MONSTER_EFFECT = b.comment("Length of the M0N5T3R rush from the moment you drink, in seconds. Default 30.")
            .translation(K + "monster_effect").defineInRange("effect_seconds", DEF_MONSTER_EFFECT_S, 6.0, 600.0);
        MONSTER_INTRO = b.comment("Intro transition at the start of the rush, in seconds; the run boost starts after it. Default 1.5.")
            .translation(K + "monster_intro").defineInRange("intro_seconds", DEF_MONSTER_INTRO_S, 0.0, 30.0);
        MONSTER_MAX_SPEED = b.comment("Top running (sprinting) speed during the rush, in blocks per second. Default 44 (update7).")
            .translation(K + "monster_max_speed").defineInRange("max_run_speed", DEF_MONSTER_MAX_SPEED, 6.0, 60.0);
        MONSTER_CURVE = b.comment("Shape of the running acceleration (same curve list as the Propulsion Device). Default QUADRATIC_EASE_OUT (update7).")
            .translation(K + "monster_curve").defineEnum("run_accel_curve", DEF_MONSTER_CURVE);
        MONSTER_ACCEL_S = b.comment("Seconds of sprinting from normal sprint speed to the top running speed. Default 4.0 (update7).")
            .translation(K + "monster_accel_seconds").defineInRange("run_accel_seconds", DEF_MONSTER_ACCEL_S, 0.05, 20.0);
        MONSTER_STEP = b.comment("Highest step-up (auto-climb) in blocks at top speed; it grows with your speed from vanilla 0.6. Default 3.0.")
            .translation(K + "monster_step").defineInRange("max_step_height", DEF_MONSTER_STEP, 0.6, 10.0);
        MONSTER_NO_FALL = b.comment("update7: no fall damage while the M0N5T3R rush lasts. Default true.")
            .translation(K + "monster_no_fall").define("no_fall_damage", DEF_MONSTER_NO_FALL);
        MONSTER_WATER = b.comment("update7: quick movement through water while the M0N5T3R rush lasts. Default true.")
            .translation(K + "monster_water").define("quick_water_movement", DEF_MONSTER_WATER);
        MONSTER_WATER_EFF = b.comment("update7: water movement efficiency added during the rush (1.0 = as fast as on land, like Depth Strider III). Default 1.0.")
            .translation(K + "monster_water_eff").defineInRange("water_movement_efficiency", DEF_MONSTER_WATER_EFF, 0.0, 1.0);
        THROWABLE_COOLDOWN_S = b.comment("update8: cooldown after throwing M0N5T3R - throwable soda can, in seconds. Default 30.")
            .translation(K + "throwable_cooldown").defineInRange("throwable_cooldown_seconds", DEF_THROWABLE_COOLDOWN_S, 1.0, 3600.0);
        THROWABLE_NON_PLAYER_SPEED_LEVEL = b.comment("update8: Speed effect level applied when a throwable M0N5T3R hits a non-player entity (10 = Speed X). Default 10.")
            .translation(K + "throwable_non_player_speed_level").defineInRange("throwable_non_player_speed_level", DEF_THROWABLE_NON_PLAYER_SPEED_LEVEL, 1, 255);
        THROWABLE_NON_PLAYER_SPEED_S = b.comment("update8: duration in seconds of the Speed effect applied to a non-player entity hit by a throwable M0N5T3R. Default 30.")
            .translation(K + "throwable_non_player_speed_seconds").defineInRange("throwable_non_player_speed_seconds", DEF_THROWABLE_NON_PLAYER_SPEED_S, 1.0, 600.0);
        b.pop();

        b.comment("Satellite crash and Satellite Dish (update6; summons the Grand Admiral)").translation(K + "satellite").push("satellite_dish");
        SAT_LANDING_RADIUS = b.comment("The satellite lands on solid ground within this many blocks of the End exit portal. Default 20.")
            .translation(K + "sat_landing_radius").defineInRange("landing_radius", DEF_SAT_LANDING_RADIUS, 6, 64);
        SAT_FALL_S = b.comment("Seconds the satellite takes to fall from the sky. Default 7.")
            .translation(K + "sat_fall").defineInRange("fall_seconds", DEF_SAT_FALL_S, 2.0, 30.0);
        DISH_ROTATE_S = b.comment("Seconds the powered dish takes to turn straight up. Default 2.")
            .translation(K + "dish_rotate").defineInRange("rotate_seconds", DEF_DISH_ROTATE_S, 0.5, 10.0);
        DISH_CHARGE_S = b.comment("Seconds the dish charges its beam before the Zuckerborg Cube arrives. Default 6.")
            .translation(K + "dish_charge").defineInRange("charge_seconds", DEF_DISH_CHARGE_S, 1.0, 30.0);
        DISH_FLASH_RADIUS = b.comment("Players within this many blocks get the screen flash when the beam fires. Default 96.")
            .translation(K + "dish_flash_radius").defineInRange("flash_radius", DEF_DISH_FLASH_RADIUS, 8.0, 512.0);
        b.pop();

        b.comment("ZCU Portal (update7; opened by placing a Logical AI Core in a ZCU Beacon; leads to the Simulation dimension)").translation(K + "zcu_portal").push("zcu_portal");
        ZCU_PORTAL_HEIGHT = b.comment("Height of the ZCU portal above the ZCU Beacon in blocks (ground level above the beacon). Default 2 (update8).")
            .translation(K + "zcu_portal_height").defineInRange("height_above_beacon", DEF_ZCU_PORTAL_HEIGHT, 1, 400);
        ZCU_PORTAL_DIAMETER = b.comment("Diameter of the ZCU portal in blocks. Default 30.")
            .translation(K + "zcu_portal_diameter").defineInRange("diameter", DEF_ZCU_PORTAL_DIAMETER, 4, 96);
        ZCU_PORTAL_OPEN_S = b.comment("Length of the opening animation in seconds. Default 15.")
            .translation(K + "zcu_portal_open").defineInRange("opening_seconds", DEF_ZCU_PORTAL_OPEN_S, 1.0, 120.0);
        ZCU_PORTAL_GLITCH_S = b.comment("Glitch-screen time before the teleport, in seconds. Default 3.")
            .translation(K + "zcu_portal_glitch").defineInRange("glitch_seconds", DEF_ZCU_PORTAL_GLITCH_S, 0.0, 20.0);
        ZCU_PORTAL_MIN_DISTANCE = b.comment("Two ZCU portals cannot be closer than this many blocks (horizontal). Default 200.")
            .translation(K + "zcu_portal_min_distance").defineInRange("min_portal_distance", DEF_ZCU_PORTAL_MIN_DISTANCE, 0, 2000);
        ZCU_AUTO_EFFECTS = b.comment("update8: ZCU Beacon automatically applies Resistance, Speed, and Jump Boost around it. Default true.")
            .translation(K + "zcu_auto_effects").define("auto_effects_enabled", DEF_ZCU_AUTO_EFFECTS);
        ZCU_AUTO_RESISTANCE_AMP = b.comment("update8: automatic Resistance amplifier (0 = I, 1 = II). Default 1.")
            .translation(K + "zcu_auto_resistance_amp").defineInRange("auto_resistance_amplifier", DEF_ZCU_AUTO_RESISTANCE_AMP, 0, 4);
        ZCU_AUTO_SPEED_AMP = b.comment("update8: automatic Speed amplifier (0 = I, 1 = II). Default 1.")
            .translation(K + "zcu_auto_speed_amp").defineInRange("auto_speed_amplifier", DEF_ZCU_AUTO_SPEED_AMP, 0, 4);
        ZCU_AUTO_JUMP_AMP = b.comment("update8: automatic Jump Boost amplifier (0 = I, 1 = II). Default 1.")
            .translation(K + "zcu_auto_jump_amp").defineInRange("auto_jump_boost_amplifier", DEF_ZCU_AUTO_JUMP_AMP, 0, 4);
        b.pop();

        b.comment("ZCU dimension = the Simulation (update7)").translation(K + "zcu_dimension").push("zcu_dimension");
        DISABLE_ZCU_DIMENSION = b.comment("Disable the ZCU dimension (the Simulation) reached through the ZCU portal. Default false (the dimension is enabled).",
                "When true: a Logical AI Core placed in a ZCU Beacon does not open a portal (the item is kept and the player is told),",
                "existing ZCU portals stop teleporting, and players inside the Simulation are returned safely to the Overworld.")
            .translation(K + "disable_zcu_dimension").define("disableZcuDimension", DEF_DISABLE_ZCU_DIMENSION);
        b.pop();

        b.comment("The Simulation dimension (update7)").translation(K + "simulation").push("simulation");
        SIM_STRUCTURES = b.comment("Generate simulated copies of Overworld structures and dungeons on the Simulation's sky islands. Default true.")
            .translation(K + "sim_structures").define("structures", DEF_SIM_STRUCTURES);
        SIM_ZCUBES = b.comment("Floating Z cubes in the Simulation's empty sky. Default true.")
            .translation(K + "sim_zcubes").define("z_cubes", DEF_SIM_ZCUBES);
        SIM_ZCUBE_SPACING = b.comment("Minimum distance between Z cubes in blocks. Default 80.")
            .translation(K + "sim_zcube_spacing").defineInRange("z_cube_spacing", DEF_SIM_ZCUBE_SPACING, 16, 512);
        SIM_LOOT_MULT = b.comment("Multiplier on the extra robotic loot dropped by Zuckerborg mobs and simulated blocks. Default 1.")
            .translation(K + "sim_loot").defineInRange("extra_loot_multiplier", DEF_SIM_LOOT_MULT, 0.0, 10.0);
        SIM_AGGRO_RADIUS = b.comment("When a player hurts a Zuckerborg-affiliated mob, every Zuckerborg-affiliated mob within this radius targets that player. Default 30.")
            .translation(K + "sim_aggro").defineInRange("group_aggro_radius", DEF_SIM_AGGRO_RADIUS, 0, 128);
        SIM_PORTAL_CHUNK_LOAD = b.comment("Keep 9 chunks (3x3, radius 1) around the Simulation-side portal permanently force-loaded after a player travels there for the first time. Default true.")
            .translation(K + "sim_portal_chunk_load").define("keep_portal_chunks_loaded", DEF_SIM_PORTAL_CHUNK_LOAD);
        SIM_PORTAL_SEEK = b.comment("Zuckerborg-affiliated mobs try to follow players through open portals (nether portals, SCU / ZCU portals) within portal_seek_radius. Default true.")
            .translation(K + "sim_portal_seek").define("follow_through_portals", DEF_SIM_PORTAL_SEEK);
        SIM_PORTAL_RADIUS = b.comment("Radius in which Zuckerborg-affiliated mobs look for open portals. Default 100.")
            .translation(K + "sim_portal_radius").defineInRange("portal_seek_radius", DEF_SIM_PORTAL_RADIUS, 0, 256);
        SIM_CONVERT = b.comment("Vanilla mobs killed by Zuckerborg-affiliated mobs come back as the Zuckerborg version of themselves. Default true.")
            .translation(K + "sim_convert").define("convert_killed_mobs", DEF_SIM_CONVERT);
        SIM_MAX_ZBORG_IN_RADIUS = b.comment("Maximum number of Zuckerborg-affiliated mobs allowed to spawn within spawn_cap_radius blocks of each other in the Simulation. Default 30.")
            .translation(K + "sim_max_zborg_in_radius").defineInRange("max_zuckerborg_in_radius", DEF_SIM_MAX_ZBORG_IN_RADIUS, 1, 200);
        SIM_SPAWN_CAP_RADIUS = b.comment("Radius in blocks for the Simulation Zuckerborg mob density cap. Default 60.")
            .translation(K + "sim_spawn_cap_radius").defineInRange("spawn_cap_radius", DEF_SIM_SPAWN_CAP_RADIUS, 8, 256);
        SIM_MAX_BEES_IN_RADIUS = b.comment("Maximum number of Zuckerborg Bees allowed to spawn within spawn_cap_radius blocks of each other in the Simulation. Default 4.")
            .translation(K + "sim_max_bees_in_radius").defineInRange("max_bees_in_radius", DEF_SIM_MAX_BEES_IN_RADIUS, 0, 30);
        b.pop();

        b.comment("Zuckerborg Turrets and Portable AI Sentry Turrets (update8)").translation(K + "turrets").push("turrets");
        TURRET_HEALTH = b.comment("Max health of a Zuckerborg Turret. Default 30.")
            .translation(K + "turret_health").defineInRange("zuckerborg_turret_health", DEF_TURRET_HEALTH, 5.0, 500.0);
        TURRET_RANGE = b.comment("Targeting and firing radius of a Zuckerborg Turret in blocks (1.0 to 118.5). Default 50.")
            .translation(K + "turret_range").defineInRange("zuckerborg_turret_range", DEF_TURRET_RANGE, 1.0, 118.5);
        TURRET_FIRE_INTERVAL_S = b.comment("Seconds between shots for a Zuckerborg Turret. Default 2.0.")
            .translation(K + "turret_fire_interval").defineInRange("zuckerborg_turret_fire_interval_seconds", DEF_TURRET_FIRE_INTERVAL_S, 0.25, 30.0);
        TURRET_BARREL_DROP_CHANCE = b.comment("Chance (0.0 to 1.0) for a defeated Zuckerborg Turret to drop a Zuckerborg Turret Barrel. Default 0.10 (10%).")
            .translation(K + "turret_barrel_drop_chance").defineInRange("zuckerborg_turret_barrel_drop_chance", DEF_TURRET_BARREL_DROP_CHANCE, 0.0, 1.0);
        SENTRY_HEALTH = b.comment("Max health of a Portable AI Sentry Turret. Default 50.")
            .translation(K + "sentry_health").defineInRange("sentry_health", DEF_SENTRY_HEALTH, 5.0, 500.0);
        SENTRY_RANGE = b.comment("Targeting and firing radius of a Portable AI Sentry Turret in blocks (1.0 to 118.5). Default 50.")
            .translation(K + "sentry_range").defineInRange("sentry_range", DEF_SENTRY_RANGE, 1.0, 118.5);
        SENTRY_FIRE_INTERVAL_S = b.comment("Seconds between shots for a Portable AI Sentry Turret. Default 2.0.")
            .translation(K + "sentry_fire_interval").defineInRange("sentry_fire_interval_seconds", DEF_SENTRY_FIRE_INTERVAL_S, 0.25, 30.0);
        SENTRY_AMMO_PER_SHOT = b.comment("Blaze powder consumed per shot by a Portable AI Sentry Turret. Default 1.")
            .translation(K + "sentry_ammo_per_shot").defineInRange("sentry_ammo_per_shot", DEF_SENTRY_AMMO_PER_SHOT, 0, 16);
        SENTRY_DAMAGE_MULTIPLIER = b.comment("Damage multiplier for arrows fired by a Portable AI Sentry Turret. Default 1.0.")
            .translation(K + "sentry_damage_multiplier").defineInRange("sentry_damage_multiplier", DEF_SENTRY_DAMAGE_MULT, 0.1, 20.0);
        b.pop();

        b.comment("Zuckerborg High Voltage Sentry Turret settings (update10 Step 1)").translation(K + "zuckerborg_hv_turret").push("zuckerborg_high_voltage_sentry_turret");
        HV_TURRET_HEALTH = b.comment("Max health of a Zuckerborg High Voltage Sentry Turret. Default 40.")
            .translation(K + "hv_turret_health").defineInRange("health", DEF_HV_TURRET_HEALTH, 5.0, 500.0);
        HV_TURRET_RANGE = b.comment("Stream range of a Zuckerborg High Voltage Sentry Turret in blocks (no damage drop-off). Default 20.")
            .translation(K + "hv_turret_range").defineInRange("range", DEF_HV_TURRET_RANGE, 2.0, 64.0);
        HV_TURRET_DPS = b.comment("Instant damage per second dealt by the high voltage particle stream. Default 4.0.")
            .translation(K + "hv_turret_dps").defineInRange("damage_per_second", DEF_HV_TURRET_DPS, 0.5, 100.0);
        HV_TURRET_STREAM_S = b.comment("Duration of each high voltage particle stream burst in seconds. Default 2.0.")
            .translation(K + "hv_turret_stream_s").defineInRange("stream_duration_seconds", DEF_HV_TURRET_STREAM_S, 0.5, 15.0);
        HV_TURRET_COOLDOWN_S = b.comment("Pause between high voltage stream bursts in seconds. Default 0.5.")
            .translation(K + "hv_turret_cooldown_s").defineInRange("fire_cooldown_seconds", DEF_HV_TURRET_COOLDOWN_S, 0.0, 30.0);
        HV_TURRET_BARREL_DROP = b.comment("Chance (0.0 to 1.0) for a defeated Zuckerborg High Voltage Sentry Turret to drop a Zuckerborg Turret Barrel. Default 0.10.")
            .translation(K + "hv_turret_barrel_drop").defineInRange("barrel_drop_chance", DEF_HV_TURRET_BARREL_DROP, 0.0, 1.0);
        b.pop();

        b.comment("High Voltage AI Sentry Turret settings (update10 Step 2)").translation(K + "hv_ai_sentry_turret").push("high_voltage_ai_sentry_turret");
        HV_SENTRY_HEALTH = b.comment("Max health of a High Voltage AI Sentry Turret. Default 50.")
            .translation(K + "hv_sentry_health").defineInRange("health", DEF_HV_SENTRY_HEALTH, 5.0, 500.0);
        HV_SENTRY_RANGE = b.comment("Stream range of a High Voltage AI Sentry Turret in blocks (no damage drop-off). Default 20.")
            .translation(K + "hv_sentry_range").defineInRange("range", DEF_HV_SENTRY_RANGE, 2.0, 64.0);
        HV_SENTRY_DPS = b.comment("Instant damage per second dealt by the high voltage particle stream. Default 4.0.")
            .translation(K + "hv_sentry_dps").defineInRange("damage_per_second", DEF_HV_SENTRY_DPS, 0.5, 100.0);
        HV_SENTRY_STREAM_S = b.comment("Duration of each high voltage particle stream burst in seconds. Default 2.0.")
            .translation(K + "hv_sentry_stream_s").defineInRange("stream_duration_seconds", DEF_HV_SENTRY_STREAM_S, 0.5, 15.0);
        HV_SENTRY_COOLDOWN_S = b.comment("Pause between high voltage stream bursts in seconds. Default 0.5.")
            .translation(K + "hv_sentry_cooldown_s").defineInRange("fire_cooldown_seconds", DEF_HV_SENTRY_COOLDOWN_S, 0.0, 30.0);
        HV_SENTRY_AMMO_PER_BURST = b.comment("Blaze powder consumed per stream burst by a High Voltage AI Sentry Turret. Default 1.")
            .translation(K + "hv_sentry_ammo").defineInRange("ammo_per_burst", DEF_HV_SENTRY_AMMO_PER_BURST, 0, 16);
        b.pop();

        b.comment("Enderborg Dragon boss settings (update9)").translation(K + "enderborg_dragon").push("enderborg_dragon");
        KEVIN_HEALTH = b.comment("Optional custom max health override for Enderborg Dragon. Leave at 500.0 to use the per-difficulty values below.")
            .translation(K + "enderborg_health").defineInRange("health", DEF_KEVIN_HEALTH, 50.0, 50000.0);
        KEVIN_HEALTH_EASY = b.comment("Enderborg Dragon max health in Easy mode. Default 300.")
            .translation(K + "enderborg_health_easy").defineInRange("health_easy", DEF_KEVIN_HEALTH_EASY, 50.0, 50000.0);
        KEVIN_HEALTH_NORMAL = b.comment("Enderborg Dragon max health in Normal mode. Default 400.")
            .translation(K + "enderborg_health_normal").defineInRange("health_normal", DEF_KEVIN_HEALTH_NORMAL, 50.0, 50000.0);
        KEVIN_HEALTH_HARD = b.comment("Enderborg Dragon max health in Hard mode. Default 500.")
            .translation(K + "enderborg_health_hard").defineInRange("health_hard", DEF_KEVIN_HEALTH_HARD, 50.0, 50000.0);
        KEVIN_HEALTH_EXTREME = b.comment("Enderborg Dragon max health in Extreme mode. Default 600.")
            .translation(K + "enderborg_health_extreme").defineInRange("health_extreme", DEF_KEVIN_HEALTH_EXTREME, 50.0, 50000.0);
        KEVIN_HEALTH_SKYEBROWS = b.comment("Enderborg Dragon max health in Skyebrows mode. Default 800.")
            .translation(K + "enderborg_health_skyebrows").defineInRange("health_skyebrows", DEF_KEVIN_HEALTH_SKYEBROWS, 50.0, 50000.0);
        KEVIN_DAMAGE = b.comment("Base damage per attack of Enderborg Dragon. Default 12.")
            .translation(K + "enderborg_damage").defineInRange("damage_per_attack", DEF_KEVIN_DAMAGE, 1.0, 500.0);
        KEVIN_ATTACK_SPEED = b.comment("Attack speed multiplier for Enderborg Dragon (higher = faster attacks). Default 1.0.")
            .translation(K + "enderborg_attack_speed").defineInRange("attack_speed", DEF_KEVIN_ATTACK_SPEED, 0.25, 4.0);
        KEVIN_MAX_FOLLOW_DIST = b.comment("Maximum distance (blocks) Enderborg Dragon tries to stay within from the player who last attacked it. Default 80.")
            .translation(K + "enderborg_max_follow_dist").defineInRange("max_follow_distance", DEF_KEVIN_MAX_FOLLOW_DIST, 24.0, 200.0);
        ADMIRAL_WEAPON_ADAPTIVE_AI = b.comment("Enable Grand Admiral weapon-adaptive combat: grounded sword triggers aggressive ground melee/combos, bow triggers mixed melee and flying combos. Default true.")

            .translation(K + "admiral_weapon_adaptive_ai").define("weapon_adaptive_ai", DEF_ADMIRAL_WEAPON_ADAPTIVE_AI);

        ADMIRAL_SWORD_AGGRESSION_MULT = b.comment("Cooldown/gap multiplier for Grand Admiral melee attacks & combos when fighting a grounded sword-wielding player (lower = more aggressive). Default 0.5.")

            .translation(K + "admiral_sword_aggression_mult").defineInRange("sword_aggression_cooldown_mult", DEF_ADMIRAL_SWORD_AGGRESSION_MULT, 0.2, 1.0);

        PHASE4_ALL_DIFFICULTIES = b.comment("Enable the Grand Admiral's Phase 4 (mounted on Enderborg Dragon) in every difficulty mode. Default true.")
            .translation(K + "phase4_all_difficulties").define("grand_admiral_phase4_all_difficulties", DEF_PHASE4_ALL_DIFFICULTIES);
        b.pop();

        b.comment("update11 Step 1: SCU Airship: Galleon settings").translation(K + "airship").push("scu_airship_galleon");
        AIRSHIP_HEALTH = b.comment("Maximum health points of the SCU Airship: Galleon (cannot die at 0 HP). Default 1000.")
            .translation(K + "airship_health").defineInRange("health", DEF_AIRSHIP_HEALTH, 50.0, 100000.0);
        AIRSHIP_FORWARD_SPEED = b.comment("Top forward speed in blocks per second. Default 30.")
            .translation(K + "airship_forward_speed").defineInRange("forward_speed_bps", DEF_AIRSHIP_FORWARD_SPEED, 1.0, 120.0);
        AIRSHIP_FORWARD_ACCEL_S = b.comment("Time in seconds of acceleration to reach top forward speed. Default 10.")
            .translation(K + "airship_forward_accel").defineInRange("forward_accel_seconds", DEF_AIRSHIP_FORWARD_ACCEL_S, 0.5, 60.0);
        AIRSHIP_TURN_SPEED = b.comment("Default turning speed in degrees per second (each ship can adjust it in the Navigation Map tab, max 20 deg/s = 2 deg per 100 ms). Default 10 (1 degree per 100 ms).")
            .translation(K + "airship_turn_speed").defineInRange("turning_speed_deg_per_sec", DEF_AIRSHIP_TURN_SPEED, 1.0, 180.0);
        AIRSHIP_ASCEND_SPEED = b.comment("Ascending speed in blocks per second. Default 10.")
            .translation(K + "airship_ascend_speed").defineInRange("ascending_speed_bps", DEF_AIRSHIP_ASCEND_SPEED, 1.0, 60.0);
        AIRSHIP_DESCEND_SPEED = b.comment("Descending speed in blocks per second. Default 10.")
            .translation(K + "airship_descend_speed").defineInRange("descending_speed_bps", DEF_AIRSHIP_DESCEND_SPEED, 1.0, 60.0);
        AIRSHIP_TURRETS_TAKE_DAMAGE = b.comment("Whether turrets mounted on the SCU Airship: Galleon can take damage. Default true.")
            .translation(K + "airship_turrets_damage").define("turrets_take_damage", DEF_AIRSHIP_TURRETS_TAKE_DAMAGE);
        AIRSHIP_BOOST_SPEED = b.comment("Forward boost speed in blocks per second while the controlling player holds Shift at the wheel. Default 45.")
            .translation(K + "airship_boost_speed").defineInRange("boost_speed_bps", DEF_AIRSHIP_BOOST_SPEED, 1.0, 120.0);
        AIRSHIP_STRAFE_SPEED = b.comment("Sideways speed in blocks per second when the controlling player presses left/right. Default 10.")
            .translation(K + "airship_strafe_speed").defineInRange("strafe_speed_bps", DEF_AIRSHIP_STRAFE_SPEED, 0.5, 60.0);
        AIRSHIP_MENU_RANGE = b.comment("Maximum distance in blocks from the captain's wheel at which H opens the ship control menu. Default 4.")
            .translation(K + "airship_menu_range").defineInRange("menu_range_blocks", DEF_AIRSHIP_MENU_RANGE, 1.0, 16.0);
        AIRSHIP_FUEL_SECONDS_PER_COAL = b.comment("Seconds of flight one coal (1600 furnace burn ticks) powers. Default 10 (10x the vanilla furnace rate).")
            .translation(K + "airship_fuel_seconds_per_coal").defineInRange("fuel_seconds_per_coal", DEF_AIRSHIP_FUEL_SECONDS_PER_COAL, 0.5, 600.0);
        AIRSHIP_REQUIRES_FUEL = b.comment("Whether the airship needs fuel in its 54-slot fuel inventory to move (it always hovers). Default true.")
            .translation(K + "airship_requires_fuel").define("requires_fuel", DEF_AIRSHIP_REQUIRES_FUEL);
        AIRSHIP_AUTOPILOT_SPEED = b.comment("Default forward movement speed for manual and autopilot flight in blocks per second (adjustable per ship in the menu). Default 4.")
            .translation(K + "airship_autopilot_speed").defineInRange("autopilot_speed_bps", DEF_AIRSHIP_AUTOPILOT_SPEED, 0.5, 120.0);
        AIRSHIP_AUTOPILOT_HEIGHT = b.comment("Autopilot clearance above the block surface below the ship, in blocks. Default 20.")
            .translation(K + "airship_autopilot_height").defineInRange("autopilot_height_above_surface", DEF_AIRSHIP_AUTOPILOT_HEIGHT, 2.0, 200.0);
        AIRSHIP_AUTOPILOT_RADIUS = b.comment("Autopilot targeting radius around the ship for mounted turrets, in blocks. Default 50.")
            .translation(K + "airship_autopilot_radius").defineInRange("autopilot_targeting_radius", DEF_AIRSHIP_AUTOPILOT_RADIUS, 4.0, 128.0);
        AIRSHIP_AUTOPILOT_TARGETING = b.comment("Default for a new ship's autopilot targeting switch (separate from autopilot flight). Default true.")
            .translation(K + "airship_autopilot_targeting").define("autopilot_targeting_default", DEF_AIRSHIP_AUTOPILOT_TARGETING);
        AIRSHIP_AUTOPILOT_TARGET_HOSTILE = b.comment("Default: autopilot targeting engages hostile mobs. Default true.")
            .translation(K + "airship_autopilot_target_hostile").define("autopilot_target_hostile_mobs", DEF_AIRSHIP_AUTOPILOT_TARGET_HOSTILE);
        AIRSHIP_AUTOPILOT_TARGET_ZBORG = b.comment("Default: autopilot targeting engages Zuckerborg-affiliated entities. Default true.")
            .translation(K + "airship_autopilot_target_zborg").define("autopilot_target_zuckerborg", DEF_AIRSHIP_AUTOPILOT_TARGET_ZBORG);
        AIRSHIP_AUTOPILOT_TARGET_PLAYERS = b.comment("Default: autopilot targeting engages other players. Default false.")
            .translation(K + "airship_autopilot_target_players").define("autopilot_target_players", DEF_AIRSHIP_AUTOPILOT_TARGET_PLAYERS);
        AIRSHIP_AP_SMOOTHING = b.comment("Autopilot altitude smoothing: change altitude gradually and look ahead along the flight path so the ship climbs before obstructions. Default true.")
            .translation(K + "airship_ap_smoothing").define("autopilot_altitude_smoothing", DEF_AIRSHIP_AP_SMOOTHING);
        AIRSHIP_AP_SMOOTH_VSPEED = b.comment("Maximum vertical speed in blocks per second while autopilot altitude smoothing is on. Default 4.")
            .translation(K + "airship_ap_smooth_vspeed").defineInRange("autopilot_smoothing_max_vertical_bps", DEF_AIRSHIP_AP_SMOOTH_VSPEED, 0.5, 30.0);
        AIRSHIP_AP_LOOKAHEAD = b.comment("How far ahead (blocks) autopilot scans the terrain along its flight path. Default 32.")
            .translation(K + "airship_ap_lookahead").defineInRange("autopilot_lookahead_blocks", DEF_AIRSHIP_AP_LOOKAHEAD, 0.0, 128.0);
        AIRSHIP_AUTOPILOT_MAX_ALT = b.comment("Default maximum allowable autopilot altitude (world Y). Default 240.")
            .translation(K + "airship_autopilot_max_alt").defineInRange("autopilot_max_altitude", DEF_AIRSHIP_AUTOPILOT_MAX_ALT, 32.0, 320.0);
        AIRSHIP_LANDING_RADIUS = b.comment("Search radius in blocks around target destination for flat open space auto-landing. Default 80.")
            .translation(K + "airship_landing_radius").defineInRange("landing_search_radius", DEF_AIRSHIP_LANDING_RADIUS, 10.0, 128.0);
        AIRSHIP_TURRET_MAX_AIM_DEG = b.comment("Maximum aim cone angle in degrees in any direction from a mounted turret's fixed outward facing. Default 50.")
            .translation(K + "airship_turret_max_aim").defineInRange("turret_max_aim_deg", DEF_AIRSHIP_TURRET_MAX_AIM_DEG, 10.0, 85.0);
        AIRSHIP_TURRET_ROTATE_STEP_DEG = b.comment("Step size in degrees for mounted turret rotation buttons in its inventory menu. Default 30.")
            .translation(K + "airship_turret_rotate_step").defineInRange("turret_rotate_step_deg", DEF_AIRSHIP_TURRET_ROTATE_STEP_DEG, 5.0, 60.0);
        AIRSHIP_TURRET_MAX_OFFSET_DEG = b.comment("Maximum manual rotation offset in degrees from outward base facing (keeps turrets facing away from the hull). Default 60.")
            .translation(K + "airship_turret_max_offset").defineInRange("turret_max_offset_deg", DEF_AIRSHIP_TURRET_MAX_OFFSET_DEG, 0.0, 75.0);
        b.pop();
        b.comment("Zuckerborg Airship Galleon: hostile Zuckerborg-affiliated airship with 12 infinite-ammo weapons, portal pursuit, and rare Simulation spawns between islands.").translation(K + "section.zuckerborg_airship_galleon").push("zuckerborg_airship_galleon");
        ZB_GALLEON_HEALTH = b.comment("Max health of the Zuckerborg Airship Galleon. Default 800.")
            .translation(K + "zb_galleon_health").defineInRange("max_health", DEF_ZB_GALLEON_HEALTH, 100.0, 10000.0);
        ZB_GALLEON_WEAPON_RANGE = b.comment("Targeting & firing range (blocks) for all 12 mounted cannons and turrets on the Zuckerborg Airship Galleon. Default 60.")
            .translation(K + "zb_galleon_weapon_range").defineInRange("weapon_range", DEF_ZB_GALLEON_WEAPON_RANGE, 16.0, 128.0);
        ZB_GALLEON_MAX_FOLLOW_DIST = b.comment("Maximum distance (blocks) the Zuckerborg Airship Galleon tries to stay within from the last attacking player. Default 118.")
            .translation(K + "zb_galleon_max_follow_dist").defineInRange("max_follow_distance", DEF_ZB_GALLEON_MAX_FOLLOW_DIST, 32.0, 256.0);
        ZB_GALLEON_FLIGHT_SPEED_BPS = b.comment("Minimum forward cruise/orbit speed (blocks/second) of the Zuckerborg Airship Galleon when close to its target. Default 3.")
            .translation(K + "zb_galleon_flight_speed").defineInRange("flight_speed_bps", DEF_ZB_GALLEON_FLIGHT_SPEED_BPS, 1.0, 30.0);
        ZB_GALLEON_VERTICAL_SPEED_BPS = b.comment("Vertical ascent and descent speed (blocks/second) of the Zuckerborg Airship Galleon. Default 10.")
            .translation(K + "zb_galleon_vertical_speed").defineInRange("vertical_speed_bps", DEF_ZB_GALLEON_VERTICAL_SPEED_BPS, 1.0, 30.0);
        ZB_GALLEON_TURN_DEG_PER_100MS = b.comment("Turning speed (degrees per 0.1s) of the Zuckerborg Airship Galleon. Default 1.2.")
            .translation(K + "zb_galleon_turn_speed").defineInRange("turn_speed_deg_per_100ms", DEF_ZB_GALLEON_TURN_DEG_PER_100MS, 0.2, 5.0);
        ZB_GALLEON_PORTAL_COOLDOWN_TICKS = b.comment("Minimum ticks between opening large Galleon pursuit portals. Default 400 (20 seconds).")
            .translation(K + "zb_galleon_portal_cooldown").defineInRange("portal_cooldown_ticks", DEF_ZB_GALLEON_PORTAL_COOLDOWN_TICKS, 100, 2400);
        ZB_GALLEON_CRASH_TICKS = b.comment("Maximum ticks for the 0-HP crash & falling-apart sequence before final explosion and Satellite Dish drop. Default 140 (7 seconds).")
            .translation(K + "zb_galleon_crash_ticks").defineInRange("crash_duration_ticks", DEF_ZB_GALLEON_CRASH_TICKS, 40, 400);
        ZB_GALLEON_SIM_SPAWN_ENABLED = b.comment("Allow rare natural spawns of the Zuckerborg Airship Galleon between islands in the Simulation dimension. Default true.")
            .translation(K + "zb_galleon_sim_spawn_enabled").define("sim_spawn_enabled", DEF_ZB_GALLEON_SIM_SPAWN_ENABLED);
        ZB_GALLEON_SIM_SPAWN_CHANCE = b.comment("Per-cycle rare spawn chance (0..1) for a Zuckerborg Airship Galleon between Simulation islands. Default 0.035.")
            .translation(K + "zb_galleon_sim_spawn_chance").defineInRange("sim_spawn_chance", DEF_ZB_GALLEON_SIM_SPAWN_CHANCE, 0.0, 1.0);
        ZB_GALLEON_SIM_SPAWN_MAX_IN_RADIUS = b.comment("Maximum Zuckerborg Airship Galleons allowed within sim_spawn_cap_radius in the Simulation dimension. Default 1.")
            .translation(K + "zb_galleon_sim_spawn_max").defineInRange("sim_spawn_max_in_radius", DEF_ZB_GALLEON_SIM_SPAWN_MAX_IN_RADIUS, 0, 8);
        ZB_GALLEON_SIM_SPAWN_CAP_RADIUS = b.comment("Radius (blocks) used to cap nearby Zuckerborg Airship Galleon natural spawns in the Simulation dimension. Default 256.")
            .translation(K + "zb_galleon_sim_spawn_cap_radius").defineInRange("sim_spawn_cap_radius", DEF_ZB_GALLEON_SIM_SPAWN_CAP_RADIUS, 64.0, 1024.0);
        ZB_GALLEON_SIM_SPAWN_CLEARANCE = b.comment("Minimum open-air horizontal clearance (blocks) from Simulation islands required for natural between-island spawns. Default 18.")
            .translation(K + "zb_galleon_sim_spawn_clearance").defineInRange("sim_spawn_min_island_clearance", DEF_ZB_GALLEON_SIM_SPAWN_CLEARANCE, 4, 64);
        ZB_GALLEON_BOSS_BAR_RADIUS = b.comment("Radius (blocks) within which players who attacked the Zuckerborg Airship Galleon see its red boss health bar. Default 200.")
            .translation(K + "zb_galleon_boss_bar_radius").defineInRange("boss_bar_radius", DEF_ZB_GALLEON_BOSS_BAR_RADIUS, 16.0, 512.0);
        ZB_GALLEON_WEAPON_BAR_RADIUS = b.comment("Radius (blocks) within which players who attacked the Zuckerborg Airship Galleon see its 12 mounted weapon health bars under the boss bar. Default 200.")
            .translation(K + "zb_galleon_weapon_bar_radius").defineInRange("weapon_bar_radius", DEF_ZB_GALLEON_WEAPON_BAR_RADIUS, 16.0, 512.0);
        ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS = b.comment("Maximum catch-up forward speed (blocks/second) of the Zuckerborg Airship Galleon when chasing a distant or fast-moving player. Default 22.")
            .translation(K + "zb_galleon_boost_speed").defineInRange("boost_flight_speed_bps", DEF_ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS, 1.0, 40.0);
        ZB_GALLEON_BOOST_DISTANCE = b.comment("Distance (blocks) beyond which the Zuckerborg Airship Galleon boosts toward its targeted player. Default 200.")
            .translation(K + "zb_galleon_boost_distance").defineInRange("boost_distance_threshold", DEF_ZB_GALLEON_BOOST_DISTANCE, 16.0, 1024.0);
        ZB_GALLEON_CANNON_RANGE = b.comment("Range (blocks) of the 4 middle-deck Zuckerborg cannons on the Zuckerborg Airship Galleon. Default 118.")
            .translation(K + "zb_galleon_cannon_range").defineInRange("cannon_range", DEF_ZB_GALLEON_CANNON_RANGE, 16.0, 160.0);
        ZB_GALLEON_CANNON_COOLDOWN_S = b.comment("Seconds between shots of each middle-deck Zuckerborg cannon on the Zuckerborg Airship Galleon (independent per cannon). Default 16.")
            .translation(K + "zb_galleon_cannon_cooldown").defineInRange("cannon_cooldown_seconds", DEF_ZB_GALLEON_CANNON_COOLDOWN_S, 1.0, 120.0);
        ZB_GALLEON_TURRET_RANGE = b.comment("Range (blocks) of the 4 top-deck Zuckerborg turrets on the Zuckerborg Airship Galleon. Default 118.")
            .translation(K + "zb_galleon_turret_range").defineInRange("turret_range", DEF_ZB_GALLEON_TURRET_RANGE, 16.0, 160.0);
        ZB_GALLEON_HV_RANGE = b.comment("Range (blocks) of the 4 top-deck Zuckerborg High Voltage Sentry Turrets on the Zuckerborg Airship Galleon. Default 60.")
            .translation(K + "zb_galleon_hv_range").defineInRange("hv_turret_range", DEF_ZB_GALLEON_HV_RANGE, 8.0, 128.0);
        ZB_GALLEON_HV_BEAM_SPEED_BPS = b.comment("Travel speed (blocks/second) of the plasma beam fired by High Voltage Sentry Turrets on the Zuckerborg Airship Galleon. Default 10.")
            .translation(K + "zb_galleon_hv_beam_speed").defineInRange("hv_beam_speed_bps", DEF_ZB_GALLEON_HV_BEAM_SPEED_BPS, 1.0, 120.0);
        ZB_GALLEON_HV_DAMAGE_DELAY_TICKS = b.comment("Ticks a player's hitbox must be continuously hit by the plasma beam before damage starts (damage begins after more than this many ticks). Default 20.")
            .translation(K + "zb_galleon_hv_damage_delay").defineInRange("hv_damage_delay_ticks", DEF_ZB_GALLEON_HV_DAMAGE_DELAY_TICKS, 0, 200);
        ZB_GALLEON_HV_ATTACK_TICKS = b.comment("Maximum ticks each High Voltage Sentry Turret on the ship can attack before cooling down. Default 200 (10 seconds).")
            .translation(K + "zb_galleon_hv_attack").defineInRange("hv_attack_duration_ticks", DEF_ZB_GALLEON_HV_ATTACK_TICKS, 20, 1200);
        ZB_GALLEON_HV_COOLDOWN_TICKS = b.comment("Cooldown ticks of each High Voltage Sentry Turret on the ship after an attack. Default 160 (8 seconds).")
            .translation(K + "zb_galleon_hv_cooldown").defineInRange("hv_cooldown_duration_ticks", DEF_ZB_GALLEON_HV_COOLDOWN_TICKS, 0, 1200);
        ZB_GALLEON_HV_TURN_DEG_PER_TICK = b.comment("Tracking rotation speed (degrees per tick) of High Voltage Sentry Turrets on the ship. Default 4 (slower than the 18 of standalone turrets).")
            .translation(K + "zb_galleon_hv_turn").defineInRange("hv_tracking_deg_per_tick", DEF_ZB_GALLEON_HV_TURN_DEG_PER_TICK, 0.5, 30.0);
        ZB_GALLEON_MUSIC_RADIUS = b.comment("Radius (blocks) within which the Zuckerborg Airship Galleon boss music plays. Default 320.")
            .translation(K + "zb_galleon_music_radius").defineInRange("music_radius", DEF_ZB_GALLEON_MUSIC_RADIUS, 16.0, 512.0);
        ZB_GALLEON_MUSIC_FULL_RADIUS = b.comment("Radius (blocks) within which the Zuckerborg Airship Galleon boss music plays at full volume before linearly fading to 0 at music_radius. Default 220.")
            .translation(K + "zb_galleon_music_full_radius").defineInRange("music_full_volume_radius", DEF_ZB_GALLEON_MUSIC_FULL_RADIUS, 0.0, 512.0);
        b.pop();

        b.comment("update11 Step 2: AI Sentry Cannon settings").translation(K + "ai_sentry_cannon").push("ai_sentry_cannon");
        CANNON_RANGE = b.comment("Targeting range of the AI Sentry Cannon in blocks (1.0 to 118.5). Default 118.5.")
            .translation(K + "cannon_range").defineInRange("range", DEF_CANNON_RANGE, 1.0, 118.5);
        CANNON_HEALTH = b.comment("Maximum health points of the AI Sentry Cannon. Default 250.")
            .translation(K + "cannon_health").defineInRange("health", DEF_CANNON_HEALTH, 10.0, 10000.0);
        CANNON_DAMAGE = b.comment("Base AOE damage of the AI Sentry Cannon plasma orb. Default 25.")
            .translation(K + "cannon_damage").defineInRange("damage", DEF_CANNON_DAMAGE, 1.0, 1000.0);
        CANNON_ZBORG_MULT = b.comment("Damage multiplier against Zuckerborg-affiliated entities. Default 3.0.")
            .translation(K + "cannon_zborg_mult").defineInRange("zuckerborg_damage_multiplier", DEF_CANNON_ZBORG_MULT, 1.0, 50.0);
        CANNON_FIRE_INTERVAL_S = b.comment("Seconds between cannon shots. Default 4.0.")
            .translation(K + "cannon_fire_interval").defineInRange("fire_interval_seconds", DEF_CANNON_FIRE_INTERVAL_S, 0.5, 60.0);
        CANNON_CHARGE_TIME_S = b.comment("Shot charge-up time in seconds before firing. Default 2.0.")
            .translation(K + "cannon_charge_time").defineInRange("charge_time_seconds", DEF_CANNON_CHARGE_TIME_S, 0.1, 30.0);
        CANNON_EXPLOSION_RADIUS = b.comment("AOE explosion radius on impact in blocks. Default 5.0.")
            .translation(K + "cannon_explosion_radius").defineInRange("explosion_radius", DEF_CANNON_EXPLOSION_RADIUS, 1.0, 32.0);
        b.pop();

        b.comment("Zuckerborg-affiliated mobs behaviour (update8)").translation(K + "zuckerborg_mobs").push("zuckerborg_mobs");
        ZBORG_PORTAL_SEEK = b.comment("Zuckerborg-affiliated mobs outside the Overworld seek open player or Zuckerborg portals within portal_seek_radius. Default true.")
            .translation(K + "zborg_portal_seek").define("portal_seek_enabled", DEF_ZBORG_PORTAL_SEEK);
        ZBORG_PORTAL_RADIUS = b.comment("Radius in blocks within which Zuckerborg-affiliated mobs seek open portals outside the Overworld. Default 100.")
            .translation(K + "zborg_portal_radius").defineInRange("portal_seek_radius", DEF_ZBORG_PORTAL_RADIUS, 0, 256);
        ZBORG_STAY_OVERWORLD = b.comment("Zuckerborg-affiliated mobs already in the Overworld do not return through Zuckerborg portals. Default true.")
            .translation(K + "zborg_stay_overworld").define("stay_in_overworld", DEF_ZBORG_STAY_OVERWORLD);
        ZBORG_SIM_ISLAND_SPAWNS = b.comment("Allow non-boss Zuckerborg-affiliated mobs to spawn on top of islands in the Simulation dimension. Default true.")
            .translation(K + "zborg_sim_island_spawns").define("simulation_island_spawning", DEF_ZBORG_SIM_ISLAND_SPAWNS);
        ZBORG_NO_FRIENDLY_FIRE = b.comment("Zuckerborg-affiliated mobs (including bosses) never target or harm other Zuckerborg-affiliated entities. Default true.")
            .translation(K + "zborg_no_friendly_fire").define("no_friendly_fire", DEF_ZBORG_NO_FRIENDLY_FIRE);
        b.pop();

        VERSION = b.comment("Internal config version (6 = update6 keys; 5 = update5 keys; 4 = server config; values were copied once from an old zuckerwars-common.toml if one existed). Do not edit.")
            .translation(K + "config_version").defineInRange("config_version", 1, 1, 1000);
        b.comment("update17: Chromatic Aberration armor").translation(K + "chromatic_aberration").push("chromatic_aberration");
        CA_FLIGHT_SPEED = b.comment("Rocket Boots normal flight speed (blocks/second). Default 12.").defineInRange("flight_speed_bps", 12.0, 1.0, 40.0);
        CA_BOOST_SPEED = b.comment("Rocket Boots boost top speed (blocks/second). Default 22.").defineInRange("boost_speed_bps", 22.0, 1.0, 60.0);
        CA_BOOST_SECONDS = b.comment("Rocket Boots boost duration (seconds). Default 6.").defineInRange("boost_seconds", 6.0, 0.5, 60.0);
        CA_BOOST_COOLDOWN = b.comment("Rocket Boots boost cooldown after a full boost (seconds). Default 5.").defineInRange("boost_cooldown_seconds", 5.0, 0.0, 60.0);
        CA_REDSTONE_SECONDS = b.comment("Seconds of boost per redstone dust consumed. Default 3.").defineInRange("redstone_seconds_per_dust", 3.0, 0.25, 60.0);
        CA_SPRINT_SECONDS = b.comment("Leggings M0N5T3R sprint effect duration (seconds). Default 8.").defineInRange("sprint_effect_seconds", 8.0, 0.5, 120.0);
        CA_SPRINT_COOLDOWN = b.comment("Leggings sprint effect cooldown (seconds). Default 6.").defineInRange("sprint_cooldown_seconds", 6.0, 0.0, 120.0);
        CA_SWIM = b.comment("Helmet swimming speed multiplier. Default 2.").defineInRange("swim_speed_multiplier", 2.0, 1.0, 20.0);
        END_SHIP_TEMPLATE_CHANCE = b.comment("Chance (0..1) that an End City / End Ship treasure chest also contains a Chromatic Smithing Template. Default 0.08.").defineInRange("smithing_template_end_city_chest_chance", 0.08, 0.0, 1.0);
        b.pop();

        b.comment("update17: Rotary Arrow Minigun").translation(K + "rotary_arrow_minigun").push("rotary_arrow_minigun");
        MG_INTERVAL = b.comment("Ticks between shots while the use button is held (4 ticks = 200 ms). Default 4.").defineInRange("fire_interval_ticks", 4, 1, 40);
        MG_REDSTONE = b.comment("Shots fired per Redstone Dust consumed. Default 10.").defineInRange("shots_per_redstone_dust", 10, 1, 640);
        MG_FIRE_SECONDS = b.comment("Seconds of continuous firing before overheating. Default 7.").defineInRange("max_fire_seconds", 7.0, 0.5, 120.0);
        MG_COOLDOWN_SECONDS = b.comment("Overheat cooldown (seconds). Default 10.").defineInRange("cooldown_seconds", 10.0, 0.5, 120.0);
        MG_VELOCITY = b.comment("Arrow launch speed, fully charged bow = 3.0. Default 3.0.").defineInRange("arrow_velocity", 3.0, 0.5, 10.0);
        b.pop();

        SPEC = b.build();
    }

    // ---------------------------------------------------------------- safe reads

    static double get(ModConfigSpec.DoubleValue v, double def) {
        try { return SPEC.isLoaded() ? v.getAsDouble() : def; } catch (Throwable t) { return def; }
    }

    static int geti(ModConfigSpec.IntValue v, int def) {
        try { return SPEC.isLoaded() ? v.getAsInt() : def; } catch (Throwable t) { return def; }
    }

    static AccelerationCurve curve(ModConfigSpec.EnumValue<AccelerationCurve> v, AccelerationCurve def) {
        try { AccelerationCurve c = SPEC.isLoaded() ? v.get() : def; return c == null ? def : c; } catch (Throwable t) { return def; }
    }

    public static Preset preset() {
        try { return SPEC.isLoaded() ? PRESET.get() : Preset.NORMAL; } catch (Throwable t) { return Preset.NORMAL; }
    }

    public static boolean spawnAfterDragon() {
        try { return !SPEC.isLoaded() || SPAWN_AFTER_DRAGON.getAsBoolean(); } catch (Throwable t) { return true; }
    }

    static int idx(int phase) { return Math.max(1, Math.min(3, phase)) - 1; }

    /** Pure: keeps min <= max (max is raised to min). */
    public static double[] ordered(double min, double max) { return new double[] {min, Math.max(min, max)}; }

    public static double clampAttackSpeed(double v) {
        if (Double.isNaN(v)) return DEF_ATTACK_SPEED;
        return Math.max(MIN_ATTACK_SPEED, Math.min(MAX_ATTACK_SPEED, v));
    }

    /** Pure preset math. */
    public static double presetHp(double base, Preset p) { return base * p.hpMult; }

    public static double presetDamage(double base, Preset p) { return base * p.damageMult; }

    public static double hp(int phase) { int i = idx(phase); return presetHp(get(HP[i], DEF_HP[i]), preset()); }

    public static double[] meleeRange(int phase) {
        int i = idx(phase);
        double[] r = ordered(get(MELEE_MIN[i], DEF_MELEE_MIN[i]), get(MELEE_MAX[i], DEF_MELEE_MAX[i]));
        Preset p = preset();
        return new double[] {presetDamage(r[0], p), presetDamage(r[1], p)};
    }

    public static double[] rangedRange(int phase) {
        int i = idx(phase);
        double[] r = ordered(get(RANGED_MIN[i], DEF_RANGED_MIN[i]), get(RANGED_MAX[i], DEF_RANGED_MAX[i]));
        Preset p = preset();
        return new double[] {presetDamage(r[0], p), presetDamage(r[1], p)};
    }

    public static double attackSpeed() { return clampAttackSpeed(get(ATTACK_SPEED, DEF_ATTACK_SPEED)); }

    public static double cruiseBps() { return get(CRUISE_SPEED, DEF_CRUISE_BPS); }

    /** Ratio applied to every designed flight speed. */
    public static double cruiseScale() { return cruiseBps() / REF_CRUISE_BPS; }

    public static double maxFlyBps() { return get(MAX_FLY_SPEED, DEF_MAX_FLY_BPS); }

    public static AccelerationCurve flightCurve() { return curve(FLIGHT_CURVE, DEF_FLIGHT_CURVE); }

    public static int flightAccelTicks() { return Math.max(1, (int) Math.round(get(FLIGHT_ACCEL_S, DEF_FLIGHT_ACCEL_S) * 20)); }


    public static int propulsionCapacityTicks() { return Math.max(1, (int) Math.round(get(PD_CAPACITY, DEF_PD_CAPACITY_S) * 20)); }

    public static int propulsionCooldownTicks() { return Math.max(0, (int) Math.round(get(PD_COOLDOWN, DEF_PD_COOLDOWN_S) * 20)); }

    /** Top boost speed in blocks per tick. */
    public static double propulsionMaxBpt() { return Math.max(5, Math.min(80, get(PD_MAX_SPEED, DEF_PD_MAX_SPEED))) / 20.0; }

    public static AccelerationCurve propulsionCurve() { return curve(PD_CURVE, DEF_PD_CURVE); }

    public static int propulsionAccelTicks() { return Math.max(1, (int) Math.round(get(PD_ACCEL_S, DEF_PD_ACCEL_S) * 20)); }

    /** SCU (update5): extra levels for a material tier 1..6 on top of the distance band (default 0). */
    public static int scuTierBonus(int tier) {
        int i = Math.max(1, Math.min(6, tier)) - 1;
        return Math.max(0, Math.min(9, geti(SCU_TIER_BONUS[i], DEF_SCU_TIER_BONUS[i])));
    }

    public static double empBaseDamage() { return get(EMP_BASE, DEF_EMP_BASE); }

    public static double empDamagePerLevel() { return get(EMP_PER_LEVEL, DEF_EMP_PER_LEVEL); }

    public static int empMinIntervalTicks() { return Math.max(10, (int) Math.round(get(EMP_MIN_S, DEF_EMP_MIN_S) * 20)); }

    public static int empMaxIntervalTicks() { return Math.max(empMinIntervalTicks(), (int) Math.round(get(EMP_MAX_S, DEF_EMP_MAX_S) * 20)); }

    public static int empFreezeTicks() { return Math.max(0, (int) Math.round(get(EMP_FREEZE_S, DEF_EMP_FREEZE_S) * 20)); }

    /** update6: beacon EMP potency level 1..5 (higher levels use level 5). */
    static int empIdx(int level) { return Math.max(1, Math.min(5, level)) - 1; }

    public static double empBeaconDamage(int level) { int i = empIdx(level); return Math.max(0, get(EMP_BEACON_DAMAGE[i], DEF_EMP_BEACON_DAMAGE[i])); }

    public static int empBeaconIntervalTicks(int level) { int i = empIdx(level); return Math.max(10, (int) Math.round(get(EMP_BEACON_INTERVAL[i], DEF_EMP_BEACON_INTERVAL_S[i]) * 20)); }

    public static int portalMinDistance() { return Math.max(0, geti(PORTAL_MIN_DISTANCE, DEF_PORTAL_MIN_DISTANCE)); }

    public static int monsterCooldownTicks() { return Math.max(20, (int) Math.round(get(MONSTER_COOLDOWN, DEF_MONSTER_COOLDOWN_S) * 20)); }

    public static int monsterEffectTicks() { return Math.max(120, (int) Math.round(get(MONSTER_EFFECT, DEF_MONSTER_EFFECT_S) * 20)); }

    public static int monsterIntroTicks() { return Math.max(0, Math.min(monsterEffectTicks() - 40, (int) Math.round(get(MONSTER_INTRO, DEF_MONSTER_INTRO_S) * 20))); }

    public static double monsterMaxBps() { return Math.max(6, Math.min(60, get(MONSTER_MAX_SPEED, DEF_MONSTER_MAX_SPEED))); }

    public static AccelerationCurve monsterCurve() { return curve(MONSTER_CURVE, DEF_MONSTER_CURVE); }

    public static int monsterAccelTicks() { return Math.max(1, (int) Math.round(get(MONSTER_ACCEL_S, DEF_MONSTER_ACCEL_S) * 20)); }

    public static double monsterMaxStep() { return Math.max(0.6, Math.min(10, get(MONSTER_STEP, DEF_MONSTER_STEP))); }

    public static int satLandingRadius() { return Math.max(6, Math.min(64, geti(SAT_LANDING_RADIUS, DEF_SAT_LANDING_RADIUS))); }

    public static int satFallTicks() { return Math.max(40, (int) Math.round(get(SAT_FALL_S, DEF_SAT_FALL_S) * 20)); }

    public static int dishRotateTicks() { return Math.max(10, (int) Math.round(get(DISH_ROTATE_S, DEF_DISH_ROTATE_S) * 20)); }

    public static int dishChargeTicks() { return Math.max(20, (int) Math.round(get(DISH_CHARGE_S, DEF_DISH_CHARGE_S) * 20)); }

    public static double dishFlashRadius() { return get(DISH_FLASH_RADIUS, DEF_DISH_FLASH_RADIUS); }

    public static int portalHeight() { return geti(PORTAL_HEIGHT, DEF_PORTAL_HEIGHT); }

    public static int portalDiameter() { return geti(PORTAL_DIAMETER, DEF_PORTAL_DIAMETER); }

    public static int portalOpenTicks() { return Math.max(20, (int) Math.round(get(PORTAL_OPEN_S, DEF_PORTAL_OPEN_S) * 20)); }

    public static int portalGlitchTicks() { return Math.max(0, (int) Math.round(get(PORTAL_GLITCH_S, DEF_PORTAL_GLITCH_S) * 20)); }

    public static int islandSurfaceY() { return geti(ISLAND_SURFACE_Y, DEF_ISLAND_SURFACE_Y); }

    public static int islandRadius() { return geti(ISLAND_RADIUS, DEF_ISLAND_RADIUS); }

    public static int islandDome() { return geti(ISLAND_DOME, DEF_ISLAND_DOME); }

    public static int voidY() { return geti(VOID_Y, DEF_VOID_Y); }

    /** SCU: effect radius for 1..5 layers (0 for none). */
    public static double scuRadius(int layers) {
        if (layers < 1) return 0;
        int i = Math.min(5, layers) - 1;
        return Math.max(1, get(SCU_RADIUS[i], DEF_SCU_RADIUS[i]));
    }

    public static int scuInterval() { return Math.max(10, geti(SCU_INTERVAL, DEF_SCU_INTERVAL)); }

    public static int scuDuration() { return Math.max(scuInterval() + 40, geti(SCU_DURATION, DEF_SCU_DURATION)); }


    // ---------------------------------------------------------------- update7 getters
    static boolean getb(ModConfigSpec.BooleanValue v, boolean def) {
        try { return SPEC.isLoaded() ? v.get() : def; } catch (Throwable t) { return def; }
    }

    public static boolean monsterNoFallDamage() { return getb(MONSTER_NO_FALL, DEF_MONSTER_NO_FALL); }
    public static boolean monsterQuickWater() { return getb(MONSTER_WATER, DEF_MONSTER_WATER); }
    public static double monsterWaterEfficiency() { return Math.max(0, Math.min(1, get(MONSTER_WATER_EFF, DEF_MONSTER_WATER_EFF))); }

    static int presetIndex(Preset p) { return p == null ? 1 : p.ordinal(); }
    /** Phase-3 regen HP per pulse for a preset (pure overload for tests). */
    public static double regenHp(Preset p) { int i = presetIndex(p); return Math.max(0, get(REGEN_HP[i], DEF_REGEN_HP[i])); }
    public static double regenHp() { return regenHp(preset()); }
    public static int regenIntervalTicks(Preset p) { int i = presetIndex(p); return Math.max(5, (int) Math.round(get(REGEN_INTERVAL[i], DEF_REGEN_INTERVAL_S[i]) * 20)); }
    public static int regenIntervalTicks() { return regenIntervalTicks(preset()); }
    public static double mobDamageMultiplier() { return Math.max(0, get(MOB_DAMAGE_MULT, DEF_MOB_DAMAGE_MULT)); }

    public static int zcuPortalHeight() { return geti(ZCU_PORTAL_HEIGHT, DEF_ZCU_PORTAL_HEIGHT); }
    public static int zcuPortalDiameter() { return geti(ZCU_PORTAL_DIAMETER, DEF_ZCU_PORTAL_DIAMETER); }
    public static int zcuPortalOpenTicks() { return Math.max(20, (int) Math.round(get(ZCU_PORTAL_OPEN_S, DEF_ZCU_PORTAL_OPEN_S) * 20)); }
    public static int zcuPortalGlitchTicks() { return Math.max(0, (int) Math.round(get(ZCU_PORTAL_GLITCH_S, DEF_ZCU_PORTAL_GLITCH_S) * 20)); }
    public static int zcuPortalMinDistance() { return Math.max(0, geti(ZCU_PORTAL_MIN_DISTANCE, DEF_ZCU_PORTAL_MIN_DISTANCE)); }
    /** True when the Simulation (ZCU dimension) is disabled by disableZcuDimension. */
    public static boolean zcuDimensionDisabled() { return getb(DISABLE_ZCU_DIMENSION, DEF_DISABLE_ZCU_DIMENSION); }

    public static boolean simStructures() { return getb(SIM_STRUCTURES, DEF_SIM_STRUCTURES); }
    public static boolean simZCubes() { return getb(SIM_ZCUBES, DEF_SIM_ZCUBES); }
    public static int simZCubeSpacing() { return Math.max(16, geti(SIM_ZCUBE_SPACING, DEF_SIM_ZCUBE_SPACING)); }
    public static double simLootMultiplier() { return Math.max(0, get(SIM_LOOT_MULT, DEF_SIM_LOOT_MULT)); }
    public static int simAggroRadius() { return Math.max(0, geti(SIM_AGGRO_RADIUS, DEF_SIM_AGGRO_RADIUS)); }
    public static boolean simPortalSeek() { return getb(SIM_PORTAL_SEEK, DEF_SIM_PORTAL_SEEK); }
    public static boolean simPortalChunkLoad() { return getb(SIM_PORTAL_CHUNK_LOAD, DEF_SIM_PORTAL_CHUNK_LOAD); }
    public static int simPortalRadius() { return Math.max(0, geti(SIM_PORTAL_RADIUS, DEF_SIM_PORTAL_RADIUS)); }
    public static boolean simConvert() { return getb(SIM_CONVERT, DEF_SIM_CONVERT); }

    public static boolean zcuAutoEffectsEnabled() { return getb(ZCU_AUTO_EFFECTS, DEF_ZCU_AUTO_EFFECTS); }
    public static int zcuAutoResistanceAmp() { return Math.max(0, geti(ZCU_AUTO_RESISTANCE_AMP, DEF_ZCU_AUTO_RESISTANCE_AMP)); }
    public static int zcuAutoSpeedAmp() { return Math.max(0, geti(ZCU_AUTO_SPEED_AMP, DEF_ZCU_AUTO_SPEED_AMP)); }
    public static int zcuAutoJumpAmp() { return Math.max(0, geti(ZCU_AUTO_JUMP_AMP, DEF_ZCU_AUTO_JUMP_AMP)); }

    public static int throwableMonsterCooldownTicks() { return Math.max(20, (int) Math.round(get(THROWABLE_COOLDOWN_S, DEF_THROWABLE_COOLDOWN_S) * 20)); }
    public static int throwableNonPlayerSpeedAmplifier() { return Math.max(0, geti(THROWABLE_NON_PLAYER_SPEED_LEVEL, DEF_THROWABLE_NON_PLAYER_SPEED_LEVEL) - 1); }
    public static int throwableNonPlayerSpeedTicks() { return Math.max(20, (int) Math.round(get(THROWABLE_NON_PLAYER_SPEED_S, DEF_THROWABLE_NON_PLAYER_SPEED_S) * 20)); }

    public static double turretHealth() { return Math.max(5.0, get(TURRET_HEALTH, DEF_TURRET_HEALTH)); }
    public static double turretRange() { return Math.max(1.0, Math.min(118.5, get(TURRET_RANGE, DEF_TURRET_RANGE))); }
    public static int turretFireIntervalTicks() { return Math.max(5, (int) Math.round(get(TURRET_FIRE_INTERVAL_S, DEF_TURRET_FIRE_INTERVAL_S) * 20)); }
    public static double turretBarrelDropChance() { return Math.max(0.0, Math.min(1.0, get(TURRET_BARREL_DROP_CHANCE, DEF_TURRET_BARREL_DROP_CHANCE))); }
    public static double sentryHealth() { return Math.max(5.0, get(SENTRY_HEALTH, DEF_SENTRY_HEALTH)); }
    public static double sentryRange() { return Math.max(1.0, Math.min(118.5, get(SENTRY_RANGE, DEF_SENTRY_RANGE))); }
    public static int sentryFireIntervalTicks() { return Math.max(5, (int) Math.round(get(SENTRY_FIRE_INTERVAL_S, DEF_SENTRY_FIRE_INTERVAL_S) * 20)); }
    public static int sentryAmmoPerShot() { return Math.max(0, geti(SENTRY_AMMO_PER_SHOT, DEF_SENTRY_AMMO_PER_SHOT)); }
    public static double sentryDamageMultiplier() { return Math.max(0.1, get(SENTRY_DAMAGE_MULTIPLIER, DEF_SENTRY_DAMAGE_MULT)); }
    public static double hvTurretHealth() { return Math.max(5.0, get(HV_TURRET_HEALTH, DEF_HV_TURRET_HEALTH)); }
    public static double hvTurretRange() { return Math.max(2.0, get(HV_TURRET_RANGE, DEF_HV_TURRET_RANGE)); }
    public static double hvTurretDps() { return Math.max(0.5, get(HV_TURRET_DPS, DEF_HV_TURRET_DPS)); }
    public static int hvTurretStreamTicks() { return Math.max(10, (int) Math.round(get(HV_TURRET_STREAM_S, DEF_HV_TURRET_STREAM_S) * 20)); }
    public static int hvTurretCooldownTicks() { return Math.max(0, (int) Math.round(get(HV_TURRET_COOLDOWN_S, DEF_HV_TURRET_COOLDOWN_S) * 20)); }
    public static double hvTurretBarrelDropChance() { return Math.max(0.0, Math.min(1.0, get(HV_TURRET_BARREL_DROP, DEF_HV_TURRET_BARREL_DROP))); }
    public static double hvSentryHealth() { return Math.max(5.0, get(HV_SENTRY_HEALTH, DEF_HV_SENTRY_HEALTH)); }
    public static double hvSentryRange() { return Math.max(2.0, get(HV_SENTRY_RANGE, DEF_HV_SENTRY_RANGE)); }
    public static double hvSentryDps() { return Math.max(0.5, get(HV_SENTRY_DPS, DEF_HV_SENTRY_DPS)); }
    public static int hvSentryStreamTicks() { return Math.max(10, (int) Math.round(get(HV_SENTRY_STREAM_S, DEF_HV_SENTRY_STREAM_S) * 20)); }
    public static int hvSentryCooldownTicks() { return Math.max(0, (int) Math.round(get(HV_SENTRY_COOLDOWN_S, DEF_HV_SENTRY_COOLDOWN_S) * 20)); }
    public static int hvSentryAmmoPerBurst() { return Math.max(0, geti(HV_SENTRY_AMMO_PER_BURST, DEF_HV_SENTRY_AMMO_PER_BURST)); }
    public static boolean admiralWeaponAdaptiveAi() { return getb(ADMIRAL_WEAPON_ADAPTIVE_AI, DEF_ADMIRAL_WEAPON_ADAPTIVE_AI); }
    public static double admiralSwordAggressionMult() { return Math.max(0.2, Math.min(1.0, get(ADMIRAL_SWORD_AGGRESSION_MULT, DEF_ADMIRAL_SWORD_AGGRESSION_MULT))); }
    public static double kevinHealth(Preset p) {
        return switch (p) {
            case EASY -> Math.max(50.0, get(KEVIN_HEALTH_EASY, DEF_KEVIN_HEALTH_EASY));
            case NORMAL -> Math.max(50.0, get(KEVIN_HEALTH_NORMAL, DEF_KEVIN_HEALTH_NORMAL));
            case HARD -> Math.max(50.0, get(KEVIN_HEALTH_HARD, DEF_KEVIN_HEALTH_HARD));
            case EXTREME -> Math.max(50.0, get(KEVIN_HEALTH_EXTREME, DEF_KEVIN_HEALTH_EXTREME));
            case SKYEBROWS -> Math.max(50.0, get(KEVIN_HEALTH_SKYEBROWS, DEF_KEVIN_HEALTH_SKYEBROWS));
        };
    }
    public static double kevinHealth() {
        double custom = get(KEVIN_HEALTH, DEF_KEVIN_HEALTH);
        if (Math.abs(custom - DEF_KEVIN_HEALTH) > 0.01) return Math.max(50.0, custom);
        return kevinHealth(preset());
    }
    public static double kevinDamage() { return Math.max(1.0, get(KEVIN_DAMAGE, DEF_KEVIN_DAMAGE)); }
    public static double kevinAttackSpeed() { return Math.max(0.25, get(KEVIN_ATTACK_SPEED, DEF_KEVIN_ATTACK_SPEED)); }
    public static double kevinMaxFollowDist() { return Math.max(24.0, get(KEVIN_MAX_FOLLOW_DIST, DEF_KEVIN_MAX_FOLLOW_DIST)); }
    public static double zbGalleonHealth() { return Math.max(100.0, get(ZB_GALLEON_HEALTH, DEF_ZB_GALLEON_HEALTH)); }
    public static double zbGalleonWeaponRange() { return Math.max(16.0, get(ZB_GALLEON_WEAPON_RANGE, DEF_ZB_GALLEON_WEAPON_RANGE)); }
    public static double zbGalleonMaxFollowDist() { return Math.max(32.0, get(ZB_GALLEON_MAX_FOLLOW_DIST, DEF_ZB_GALLEON_MAX_FOLLOW_DIST)); }
    public static double zbGalleonFlightSpeedBps() { return Math.max(1.0, get(ZB_GALLEON_FLIGHT_SPEED_BPS, DEF_ZB_GALLEON_FLIGHT_SPEED_BPS)); }
    public static double zbGalleonVerticalSpeedBps() { return Math.max(1.0, get(ZB_GALLEON_VERTICAL_SPEED_BPS, DEF_ZB_GALLEON_VERTICAL_SPEED_BPS)); }
    public static double zbGalleonTurnDegPer100ms() { return Math.max(0.2, get(ZB_GALLEON_TURN_DEG_PER_100MS, DEF_ZB_GALLEON_TURN_DEG_PER_100MS)); }
    public static int zbGalleonPortalCooldownTicks() { return Math.max(100, geti(ZB_GALLEON_PORTAL_COOLDOWN_TICKS, DEF_ZB_GALLEON_PORTAL_COOLDOWN_TICKS)); }
    public static int zbGalleonCrashTicks() { return Math.max(40, geti(ZB_GALLEON_CRASH_TICKS, DEF_ZB_GALLEON_CRASH_TICKS)); }
    public static boolean zbGalleonSimSpawnEnabled() { return getb(ZB_GALLEON_SIM_SPAWN_ENABLED, DEF_ZB_GALLEON_SIM_SPAWN_ENABLED); }
    public static double zbGalleonSimSpawnChance() { return Mth.clamp(get(ZB_GALLEON_SIM_SPAWN_CHANCE, DEF_ZB_GALLEON_SIM_SPAWN_CHANCE), 0.0, 1.0); }
    public static int zbGalleonSimSpawnMaxInRadius() { return Math.max(0, geti(ZB_GALLEON_SIM_SPAWN_MAX_IN_RADIUS, DEF_ZB_GALLEON_SIM_SPAWN_MAX_IN_RADIUS)); }
    public static double zbGalleonSimSpawnCapRadius() { return Math.max(64.0, get(ZB_GALLEON_SIM_SPAWN_CAP_RADIUS, DEF_ZB_GALLEON_SIM_SPAWN_CAP_RADIUS)); }
    public static int zbGalleonSimSpawnClearance() { return Math.max(4, geti(ZB_GALLEON_SIM_SPAWN_CLEARANCE, DEF_ZB_GALLEON_SIM_SPAWN_CLEARANCE)); }
    public static double zbGalleonBossBarRadius() { return Math.max(16.0, get(ZB_GALLEON_BOSS_BAR_RADIUS, DEF_ZB_GALLEON_BOSS_BAR_RADIUS)); }
    public static double zbGalleonWeaponBarRadius() { return Math.max(16.0, get(ZB_GALLEON_WEAPON_BAR_RADIUS, DEF_ZB_GALLEON_WEAPON_BAR_RADIUS)); }
    public static double zbGalleonBoostFlightSpeedBps() { return Math.max(1.0, get(ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS, DEF_ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS)); }
    public static double zbGalleonBoostDistance() { return Math.max(16.0, get(ZB_GALLEON_BOOST_DISTANCE, DEF_ZB_GALLEON_BOOST_DISTANCE)); }
    public static double zbGalleonCannonRange() { return Math.max(16.0, get(ZB_GALLEON_CANNON_RANGE, DEF_ZB_GALLEON_CANNON_RANGE)); }
    public static int zbGalleonCannonCooldownTicks() { return Math.max(20, (int) Math.round(get(ZB_GALLEON_CANNON_COOLDOWN_S, DEF_ZB_GALLEON_CANNON_COOLDOWN_S) * 20.0)); }
    public static double zbGalleonTurretRange() { return Math.max(16.0, get(ZB_GALLEON_TURRET_RANGE, DEF_ZB_GALLEON_TURRET_RANGE)); }
    public static double zbGalleonHvRange() { return Math.max(8.0, get(ZB_GALLEON_HV_RANGE, DEF_ZB_GALLEON_HV_RANGE)); }
    public static double zbGalleonHvBeamSpeedBps() { return Math.max(1.0, get(ZB_GALLEON_HV_BEAM_SPEED_BPS, DEF_ZB_GALLEON_HV_BEAM_SPEED_BPS)); }
    public static int zbGalleonHvDamageDelayTicks() { return Math.max(0, geti(ZB_GALLEON_HV_DAMAGE_DELAY_TICKS, DEF_ZB_GALLEON_HV_DAMAGE_DELAY_TICKS)); }
    public static int zbGalleonHvAttackTicks() { return Math.max(20, geti(ZB_GALLEON_HV_ATTACK_TICKS, DEF_ZB_GALLEON_HV_ATTACK_TICKS)); }
    public static int zbGalleonHvCooldownTicks() { return Math.max(0, geti(ZB_GALLEON_HV_COOLDOWN_TICKS, DEF_ZB_GALLEON_HV_COOLDOWN_TICKS)); }
    public static float zbGalleonHvTurnDegPerTick() { return (float) Math.max(0.5, get(ZB_GALLEON_HV_TURN_DEG_PER_TICK, DEF_ZB_GALLEON_HV_TURN_DEG_PER_TICK)); }
    public static final ModConfigSpec.DoubleValue CA_FLIGHT_SPEED, CA_BOOST_SPEED, CA_BOOST_SECONDS, CA_BOOST_COOLDOWN, CA_REDSTONE_SECONDS, CA_SPRINT_SECONDS, CA_SPRINT_COOLDOWN, CA_SWIM, END_SHIP_TEMPLATE_CHANCE, MG_FIRE_SECONDS, MG_COOLDOWN_SECONDS, MG_VELOCITY;
    public static final ModConfigSpec.IntValue MG_INTERVAL, MG_REDSTONE;
    public static double chromaticFlightSpeedBps() { return get(CA_FLIGHT_SPEED, 12.0); }
    public static double chromaticBoostSpeedBps() { return get(CA_BOOST_SPEED, 22.0); }
    public static int chromaticBoostTicks() { return Math.max(1, (int) Math.round(get(CA_BOOST_SECONDS, 6.0) * 20)); }
    public static int chromaticBoostCooldownTicks() { return Math.max(0, (int) Math.round(get(CA_BOOST_COOLDOWN, 5.0) * 20)); }
    public static int chromaticRedstoneIntervalTicks() { return Math.max(1, (int) Math.round(get(CA_REDSTONE_SECONDS, 3.0) * 20)); }
    public static int chromaticSprintTicks() { return Math.max(1, (int) Math.round(get(CA_SPRINT_SECONDS, 8.0) * 20)); }
    public static int chromaticSprintCooldownTicks() { return Math.max(0, (int) Math.round(get(CA_SPRINT_COOLDOWN, 6.0) * 20)); }
    public static double chromaticSwimMultiplier() { return get(CA_SWIM, 2.0); }
    public static double endShipTemplateChance() { return get(END_SHIP_TEMPLATE_CHANCE, 0.08); }
    public static int minigunFireIntervalTicks() { return Math.max(1, geti(MG_INTERVAL, 4)); }
    public static int minigunShotsPerRedstoneDust() { return Math.max(1, geti(MG_REDSTONE, 10)); }
    public static int minigunMaxFireTicks() { return Math.max(1, (int) Math.round(get(MG_FIRE_SECONDS, 7.0) * 20)); }
    public static int minigunCooldownTicks() { return Math.max(1, (int) Math.round(get(MG_COOLDOWN_SECONDS, 10.0) * 20)); }
    public static double minigunArrowVelocity() { return get(MG_VELOCITY, 3.0); }

    public static double zbGalleonMusicRadius() { return Math.max(16.0, get(ZB_GALLEON_MUSIC_RADIUS, DEF_ZB_GALLEON_MUSIC_RADIUS)); }
    public static double zbGalleonMusicFullRadius() { return Math.min(zbGalleonMusicRadius(), Math.max(0.0, get(ZB_GALLEON_MUSIC_FULL_RADIUS, DEF_ZB_GALLEON_MUSIC_FULL_RADIUS))); }
    public static boolean phase4AllDifficulties() { return getb(PHASE4_ALL_DIFFICULTIES, DEF_PHASE4_ALL_DIFFICULTIES); }
    public static boolean phase4Enabled() { Preset p = preset(); return phase4AllDifficulties() || p == Preset.EXTREME || p == Preset.SKYEBROWS; }

    public static double airshipHealth() { return Math.max(50.0, get(AIRSHIP_HEALTH, DEF_AIRSHIP_HEALTH)); }
    public static double airshipForwardSpeedBps() { return Math.max(1.0, get(AIRSHIP_FORWARD_SPEED, DEF_AIRSHIP_FORWARD_SPEED)); }
    public static double airshipForwardAccelSeconds() { return Math.max(0.5, get(AIRSHIP_FORWARD_ACCEL_S, DEF_AIRSHIP_FORWARD_ACCEL_S)); }
    public static double airshipTurnSpeedDegPerSec() { return Math.max(1.0, get(AIRSHIP_TURN_SPEED, DEF_AIRSHIP_TURN_SPEED)); }
    public static double airshipAscendSpeedBps() { return Math.max(1.0, get(AIRSHIP_ASCEND_SPEED, DEF_AIRSHIP_ASCEND_SPEED)); }
    public static double airshipDescendSpeedBps() { return Math.max(1.0, get(AIRSHIP_DESCEND_SPEED, DEF_AIRSHIP_DESCEND_SPEED)); }
    public static boolean airshipTurretsTakeDamage() { return getb(AIRSHIP_TURRETS_TAKE_DAMAGE, DEF_AIRSHIP_TURRETS_TAKE_DAMAGE); }
    public static double airshipBoostSpeedBps() { return Math.max(1.0, get(AIRSHIP_BOOST_SPEED, DEF_AIRSHIP_BOOST_SPEED)); }
    public static double airshipStrafeSpeedBps() { return Math.max(0.5, get(AIRSHIP_STRAFE_SPEED, DEF_AIRSHIP_STRAFE_SPEED)); }
    public static double airshipMenuRange() { return Math.max(1.0, get(AIRSHIP_MENU_RANGE, DEF_AIRSHIP_MENU_RANGE)); }
    public static double airshipFuelSecondsPerCoal() { return Math.max(0.5, get(AIRSHIP_FUEL_SECONDS_PER_COAL, DEF_AIRSHIP_FUEL_SECONDS_PER_COAL)); }
    public static boolean airshipRequiresFuel() { return getb(AIRSHIP_REQUIRES_FUEL, DEF_AIRSHIP_REQUIRES_FUEL); }
    public static double airshipAutopilotSpeedBps() { return Math.max(0.5, get(AIRSHIP_AUTOPILOT_SPEED, DEF_AIRSHIP_AUTOPILOT_SPEED)); }
    public static double airshipAutopilotHeight() { return Math.max(2.0, get(AIRSHIP_AUTOPILOT_HEIGHT, DEF_AIRSHIP_AUTOPILOT_HEIGHT)); }
    public static double airshipAutopilotRadius() { return Math.max(4.0, get(AIRSHIP_AUTOPILOT_RADIUS, DEF_AIRSHIP_AUTOPILOT_RADIUS)); }
    public static boolean airshipAutopilotTargetingDefault() { return getb(AIRSHIP_AUTOPILOT_TARGETING, DEF_AIRSHIP_AUTOPILOT_TARGETING); }
    public static boolean airshipAutopilotTargetHostileDefault() { return getb(AIRSHIP_AUTOPILOT_TARGET_HOSTILE, DEF_AIRSHIP_AUTOPILOT_TARGET_HOSTILE); }
    public static boolean airshipAutopilotTargetZborgDefault() { return getb(AIRSHIP_AUTOPILOT_TARGET_ZBORG, DEF_AIRSHIP_AUTOPILOT_TARGET_ZBORG); }
    public static boolean airshipAutopilotSmoothing() { return getb(AIRSHIP_AP_SMOOTHING, DEF_AIRSHIP_AP_SMOOTHING); }
    public static double airshipAutopilotSmoothVerticalBps() { return Math.max(0.5, get(AIRSHIP_AP_SMOOTH_VSPEED, DEF_AIRSHIP_AP_SMOOTH_VSPEED)); }
    public static double airshipAutopilotLookahead() { return Math.max(0.0, get(AIRSHIP_AP_LOOKAHEAD, DEF_AIRSHIP_AP_LOOKAHEAD)); }
    public static boolean airshipAutopilotTargetPlayersDefault() { return getb(AIRSHIP_AUTOPILOT_TARGET_PLAYERS, DEF_AIRSHIP_AUTOPILOT_TARGET_PLAYERS); }
    public static double airshipAutopilotMaxAltitude() { return Math.max(32.0, get(AIRSHIP_AUTOPILOT_MAX_ALT, DEF_AIRSHIP_AUTOPILOT_MAX_ALT)); }
    public static double airshipLandingSearchRadius() { return Math.max(10.0, get(AIRSHIP_LANDING_RADIUS, DEF_AIRSHIP_LANDING_RADIUS)); }
    public static double airshipTurretMaxAimDeg() { return Math.max(10.0, get(AIRSHIP_TURRET_MAX_AIM_DEG, DEF_AIRSHIP_TURRET_MAX_AIM_DEG)); }
    public static double airshipTurretRotateStepDeg() { return Math.max(5.0, get(AIRSHIP_TURRET_ROTATE_STEP_DEG, DEF_AIRSHIP_TURRET_ROTATE_STEP_DEG)); }
    public static double airshipTurretMaxOffsetDeg() { return Math.max(0.0, get(AIRSHIP_TURRET_MAX_OFFSET_DEG, DEF_AIRSHIP_TURRET_MAX_OFFSET_DEG)); }

    public static double cannonRange() { return Math.max(1.0, Math.min(118.5, get(CANNON_RANGE, DEF_CANNON_RANGE))); }
    public static double cannonHealth() { return Math.max(10.0, get(CANNON_HEALTH, DEF_CANNON_HEALTH)); }
    public static double cannonDamage() { return Math.max(1.0, get(CANNON_DAMAGE, DEF_CANNON_DAMAGE)); }
    public static double cannonZborgMultiplier() { return Math.max(1.0, get(CANNON_ZBORG_MULT, DEF_CANNON_ZBORG_MULT)); }
    public static double cannonFireIntervalSeconds() { return Math.max(0.5, get(CANNON_FIRE_INTERVAL_S, DEF_CANNON_FIRE_INTERVAL_S)); }
    public static int cannonFireIntervalTicks() { return Math.max(10, (int) Math.round(cannonFireIntervalSeconds() * 20.0)); }
    public static double cannonChargeTimeSeconds() { return Math.max(0.1, get(CANNON_CHARGE_TIME_S, DEF_CANNON_CHARGE_TIME_S)); }
    public static int cannonChargeTimeTicks() { return Math.max(2, (int) Math.round(cannonChargeTimeSeconds() * 20.0)); }
    public static double cannonExplosionRadius() { return Math.max(1.0, get(CANNON_EXPLOSION_RADIUS, DEF_CANNON_EXPLOSION_RADIUS)); }

    public static boolean zborgPortalSeek() { return getb(ZBORG_PORTAL_SEEK, DEF_ZBORG_PORTAL_SEEK) && getb(SIM_PORTAL_SEEK, DEF_SIM_PORTAL_SEEK); }
    public static int zborgPortalRadius() { return Math.max(0, geti(ZBORG_PORTAL_RADIUS, DEF_ZBORG_PORTAL_RADIUS)); }
    public static boolean zborgStayInOverworld() { return getb(ZBORG_STAY_OVERWORLD, DEF_ZBORG_STAY_OVERWORLD); }
    public static boolean zborgSimIslandSpawns() { return getb(ZBORG_SIM_ISLAND_SPAWNS, DEF_ZBORG_SIM_ISLAND_SPAWNS); }
    public static int simMaxZborgInRadius() { return Math.max(1, geti(SIM_MAX_ZBORG_IN_RADIUS, DEF_SIM_MAX_ZBORG_IN_RADIUS)); }
    public static int simSpawnCapRadius() { return Math.max(8, geti(SIM_SPAWN_CAP_RADIUS, DEF_SIM_SPAWN_CAP_RADIUS)); }
    public static int simMaxBeesInRadius() { return Math.max(0, geti(SIM_MAX_BEES_IN_RADIUS, DEF_SIM_MAX_BEES_IN_RADIUS)); }
    public static boolean zborgNoFriendlyFire() { return getb(ZBORG_NO_FRIENDLY_FIRE, DEF_ZBORG_NO_FRIENDLY_FIRE); }

    // ---------------------------------------------------------------- load / reload: ordering fix + reset all

    public static void onConfig(ModConfigEvent e) {
        if (e instanceof ModConfigEvent.Unloading || e.getConfig().getSpec() != SPEC) return;
        try {
            boolean changed = false;
            if (RESET_ALL.get()) {
                resetAll();
                LOGGER.info("Zuckerwars: all settings reset to defaults");
                return;
            }
            changed |= migrate();
            changed |= fixOrder(EMP_MIN_S, EMP_MAX_S);
            for (int i = 0; i < 3; i++) {
                changed |= fixOrder(MELEE_MIN[i], MELEE_MAX[i]);
                changed |= fixOrder(RANGED_MIN[i], RANGED_MAX[i]);
            }
            if (changed) SPEC.save();
        } catch (Throwable t) {
            LOGGER.warn("Zuckerwars: config post-processing failed (defaults are used where needed)", t);
        }
    }

    /**
     * update4: the first time a world's server config loads (version below 4), copy the values of an old config/zuckerwars-common.toml
     * into it so nobody silently loses settings; the old file is left alone. Old v1 files keep the 14 -> 25 b/s cruise bump.
     */
    public static boolean migrateForTest() { return migrate(); }
    static boolean migrate() {
        if (VERSION.get() >= CONFIG_VERSION) return false;
        java.nio.file.Path legacy = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(LEGACY_COMMON_FILE);
        // update5 (version 5): new keys only (EMP, sky portal, SCU dimension, tier bonus replaces the tier amplifier); the legacy copy
        // runs only for a file that never went through update4 (version < 4), so a version-4 file is never overwritten again.
        if (VERSION.get() < 4 && java.nio.file.Files.isRegularFile(legacy)) {
            try {
                int[] n = copyLegacy(legacy);
                LOGGER.info("Zuckerwars: copied {} setting(s) from the old {} into this world's zuckerwars-server.toml ({} reset to defaults); the old file was left unchanged",
                    n[0], LEGACY_COMMON_FILE, n[1]);
            } catch (Throwable t) {
                LOGGER.warn("Zuckerwars: could not read the old {}; server settings use their defaults", LEGACY_COMMON_FILE, t);
            }
        }
        // update7 (version 7): new defaults. A value still equal to the old default follows the new default; customised values stay.
        if (VERSION.get() < 7) {
            int n = 0;
            n += bump(PORTAL_HEIGHT, 150, DEF_PORTAL_HEIGHT);
            n += bump(PD_MAX_SPEED, 33.0, DEF_PD_MAX_SPEED);
            n += bump(PD_ACCEL_S, 0.6, DEF_PD_ACCEL_S);
            n += bump(PD_CAPACITY, 5.0, DEF_PD_CAPACITY_S);
            n += bump(MONSTER_ACCEL_S, 3.0, DEF_MONSTER_ACCEL_S);
            n += bump(MONSTER_MAX_SPEED, 40.0, DEF_MONSTER_MAX_SPEED);
            try {
                if (MONSTER_CURVE.get() == AccelerationCurve.S_CURVE) { MONSTER_CURVE.set(DEF_MONSTER_CURVE); n++; }
            } catch (Throwable ignored) {}
            if (n > 0) LOGGER.info("Zuckerwars: update7 moved {} unchanged default setting(s) to their new defaults", n);
        }
        if (VERSION.get() < 8) {
            int n8 = 0;
            n8 += bump(PD_ACCEL_S, 9.6, DEF_PD_ACCEL_S);
            n8 += bump(ZCU_PORTAL_HEIGHT, 16, DEF_ZCU_PORTAL_HEIGHT);
            if (n8 > 0) LOGGER.info("Zuckerwars: update8 moved {} unchanged default setting(s) to their new defaults", n8);
        }
        if (VERSION.get() < 9) {
            int n9 = 0;
            n9 += bump(ZCU_PORTAL_DIAMETER, 30, DEF_ZCU_PORTAL_DIAMETER);
            n9 += bump(MONSTER_INTRO, 5.0, DEF_MONSTER_INTRO_S);
            if (n9 > 0) LOGGER.info("Zuckerwars: update8-fixes moved {} unchanged default setting(s) to their new defaults", n9);
        }
        if (VERSION.get() < 10) {
            int n10 = 0;
            n10 += bump(ZCU_PORTAL_DIAMETER, 26, DEF_ZCU_PORTAL_DIAMETER);
            n10 += bump(SENTRY_HEALTH, 30.0, DEF_SENTRY_HEALTH);
            n10 += bump(SENTRY_RANGE, 25.0, 40.0);
            if (n10 > 0) LOGGER.info("Zuckerwars: update9 moved {} unchanged default setting(s) to their new defaults", n10);
        }
        if (VERSION.get() < 11) {
            int n11 = 0;
            n11 += bump(TURRET_RANGE, 25.0, DEF_TURRET_RANGE);
            n11 += bump(SENTRY_RANGE, 40.0, DEF_SENTRY_RANGE);
            if (n11 > 0) LOGGER.info("Zuckerwars: update10 moved {} unchanged default setting(s) to their new defaults", n11);
        }
        if (VERSION.get() < 12) {
            int n12 = 0;
            try {
                if (!PHASE4_ALL_DIFFICULTIES.get()) {
                    PHASE4_ALL_DIFFICULTIES.set(DEF_PHASE4_ALL_DIFFICULTIES);
                    n12++;
                }
            } catch (Throwable ignored) {}
            if (n12 > 0) LOGGER.info("Zuckerwars: update10 Step 5 migrated Phase 4 all-difficulties default OFF -> ON");
        }
        if (VERSION.get() < 14) {
            int n14 = 0;
            n14 += bump(HP[1], 800.0, DEF_HP[1]);
            n14 += bump(HP[2], 300.0, DEF_HP[2]);
            if (n14 > 0) LOGGER.info("Zuckerwars: update11 Step 3 migrated {} unchanged Grand Admiral phase HP default(s) to 500", n14);
        }
        if (VERSION.get() < 15) {
            int n15 = bump(CANNON_ZBORG_MULT, 5.0, DEF_CANNON_ZBORG_MULT);
            if (n15 > 0) LOGGER.info("Zuckerwars: t51u migrated unchanged AI Sentry Cannon Zuckerborg damage multiplier default 5.0 -> 3.0");
        }
        if (VERSION.get() < 16) {
            if (Math.abs(AIRSHIP_AUTOPILOT_SPEED.get() - 10.0) < 1e-6) {
                AIRSHIP_AUTOPILOT_SPEED.set(DEF_AIRSHIP_AUTOPILOT_SPEED);
                LOGGER.info("Zuckerwars: t55u migrated unchanged airship autopilot speed default 10.0 -> {}", DEF_AIRSHIP_AUTOPILOT_SPEED);
            }
        }
        if (VERSION.get() < 17) {
            int n17 = 0;
            n17 += bump(AIRSHIP_TURN_SPEED, 45.0, DEF_AIRSHIP_TURN_SPEED);
            n17 += bump(AIRSHIP_LANDING_RADIUS, 50.0, DEF_AIRSHIP_LANDING_RADIUS);
            if (n17 > 0) LOGGER.info("Zuckerwars: t61u migrated {} unchanged airship default(s) (turn speed 45 -> 10 deg/s, landing radius 50 -> 80)", n17);
        }
        if (VERSION.get() < 19) {
            int n19 = bump(ZB_GALLEON_FLIGHT_SPEED_BPS, 10.0, DEF_ZB_GALLEON_FLIGHT_SPEED_BPS);
            if (n19 > 0) LOGGER.info("Zuckerwars: update16 migrated unchanged Zuckerborg Airship Galleon flight speed default 10.0 -> {}", DEF_ZB_GALLEON_FLIGHT_SPEED_BPS);
        }
        if (VERSION.get() < 21) {
            int n21 = bump(AIRSHIP_AUTOPILOT_SPEED, 7.0, DEF_AIRSHIP_AUTOPILOT_SPEED);
            if (n21 > 0) LOGGER.info("Zuckerwars: update18 migrated unchanged airship forward speed default 7.0 -> {}", DEF_AIRSHIP_AUTOPILOT_SPEED);
        }
        if (VERSION.get() < 22) {
            int n22 = 0;
            n22 += bump(AIRSHIP_AUTOPILOT_SPEED, 5.0, DEF_AIRSHIP_AUTOPILOT_SPEED);
            n22 += bump(AIRSHIP_AP_SMOOTH_VSPEED, 4.0, DEF_AIRSHIP_AP_SMOOTH_VSPEED);
            n22 += bump(CA_SWIM, 5.0, 2.0);
            if (n22 > 0) LOGGER.info("Zuckerwars: update19 migrated {} unchanged default(s) (airship AP speed 5 -> {}, vertical smooth 4 -> {}, helmet swim 5 -> 2)", n22, DEF_AIRSHIP_AUTOPILOT_SPEED, DEF_AIRSHIP_AP_SMOOTH_VSPEED);
        }
        if (VERSION.get() < 23) {
            int n23 = 0;
            n23 += bump(ZB_GALLEON_FLIGHT_SPEED_BPS, 4.0, DEF_ZB_GALLEON_FLIGHT_SPEED_BPS);
            n23 += bump(ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS, 7.0, DEF_ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS);
            n23 += bump(ZB_GALLEON_BOSS_BAR_RADIUS, 150.0, DEF_ZB_GALLEON_BOSS_BAR_RADIUS);
            n23 += bump(ZB_GALLEON_WEAPON_BAR_RADIUS, 118.0, DEF_ZB_GALLEON_WEAPON_BAR_RADIUS);
            if (n23 > 0) LOGGER.info("Zuckerwars: update20 migrated {} unchanged Zuckerborg Galleon default(s) (speed 4..7 -> {}..{}, bar radii -> {})", n23, DEF_ZB_GALLEON_FLIGHT_SPEED_BPS, DEF_ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS, DEF_ZB_GALLEON_BOSS_BAR_RADIUS);
        }
        if (VERSION.get() < 24) {
            int n24 = bump(ZB_GALLEON_MUSIC_RADIUS, 150.0, DEF_ZB_GALLEON_MUSIC_RADIUS);
            if (n24 > 0) LOGGER.info("Zuckerwars: update21 migrated {} unchanged Zuckerborg Galleon music radius default 150 -> {}", n24, DEF_ZB_GALLEON_MUSIC_RADIUS);
        }
        VERSION.set(CONFIG_VERSION);
        return true;
    }

    static int bump(ModConfigSpec.IntValue v, int oldDef, int newDef) {
        try { if (v.get() == oldDef) { v.set(newDef); return 1; } } catch (Throwable ignored) {}
        return 0;
    }

    static int bump(ModConfigSpec.DoubleValue v, double oldDef, double newDef) {
        try { if (Math.abs(v.get() - oldDef) < 1e-9) { v.set(newDef); return 1; } } catch (Throwable ignored) {}
        return 0;
    }

    /** Copies every value present (and valid) in the legacy file; returns {copied, skipped}. */
    static int[] copyLegacy(java.nio.file.Path legacy) throws java.io.IOException {
        com.electronwill.nightconfig.core.CommentedConfig old;
        try (java.io.Reader r = java.nio.file.Files.newBufferedReader(legacy)) {
            old = new com.electronwill.nightconfig.toml.TomlParser().parse(r);
        }
        int copied = 0, skipped = 0;
        for (ModConfigSpec.ConfigValue<?> v : allValues()) {
            Object raw = old.get(v.getPath());
            if (raw == null) continue;
            if (applyLegacy(v, raw)) copied++;
            else skipped++;
        }
        Object oldVersion = old.get(List.of("config_version"));
        if (!(oldVersion instanceof Number nv && nv.intValue() >= 2) && CRUISE_SPEED.get() == 14.0) {
            CRUISE_SPEED.set(DEF_CRUISE_BPS);
            LOGGER.info("Zuckerwars: config migrated, cruise_speed 14 -> {}", DEF_CRUISE_BPS);
        }
        return new int[] {copied, skipped};
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean applyLegacy(ModConfigSpec.ConfigValue<?> v, Object raw) {
        try {
            if (v instanceof ModConfigSpec.DoubleValue d && raw instanceof Number num) {
                double x = num.doubleValue();
                if (!Double.isFinite(x)) return false;
                d.set(x);
            } else if (v instanceof ModConfigSpec.IntValue iv && raw instanceof Number num) {
                iv.set(num.intValue());
            } else if (v instanceof ModConfigSpec.BooleanValue bv && raw instanceof Boolean bo) {
                bv.set(bo);
            } else if (v instanceof ModConfigSpec.EnumValue ev && raw != null) {
                Class<? extends Enum> type = (Class<? extends Enum>) ev.getDefault().getClass();
                ev.set(Enum.valueOf(type, raw.toString().trim().toUpperCase(java.util.Locale.ROOT)));
            } else {
                return false;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean fixOrder(ModConfigSpec.DoubleValue min, ModConfigSpec.DoubleValue max) {
        if (max.get() < min.get()) { max.set(min.get()); return true; }
        return false;
    }

    static <T> void reset(ModConfigSpec.ConfigValue<T> v) { v.set(v.getDefault()); }

    /** Every value of the SERVER spec except the version (kept in sync with the spec; used by reset_all and the reset test). */
    public static List<ModConfigSpec.ConfigValue<?>> allValues() {
        java.util.ArrayList<ModConfigSpec.ConfigValue<?>> l = new java.util.ArrayList<>(List.of(PRESET, SPAWN_AFTER_DRAGON));
        for (int i = 0; i < 3; i++) l.addAll(List.of(MELEE_MIN[i], MELEE_MAX[i], RANGED_MIN[i], RANGED_MAX[i], HP[i]));
        l.addAll(List.of(ATTACK_SPEED, CRUISE_SPEED, MAX_FLY_SPEED, FLIGHT_CURVE, FLIGHT_ACCEL_S,
            PD_CAPACITY, PD_COOLDOWN, PD_MAX_SPEED, PD_CURVE, PD_ACCEL_S, SCU_INTERVAL, SCU_DURATION));
        l.addAll(List.of(SCU_TIER_BONUS));
        l.addAll(List.of(SCU_RADIUS));
        l.addAll(List.of(EMP_BASE, EMP_PER_LEVEL, EMP_MIN_S, EMP_MAX_S, EMP_FREEZE_S, PORTAL_HEIGHT, PORTAL_DIAMETER, PORTAL_OPEN_S, PORTAL_GLITCH_S,
            ISLAND_SURFACE_Y, ISLAND_RADIUS, ISLAND_DOME, VOID_Y));
        l.addAll(List.of(EMP_BEACON_DAMAGE));
        l.addAll(List.of(EMP_BEACON_INTERVAL));
        l.addAll(List.of(PORTAL_MIN_DISTANCE, MONSTER_COOLDOWN, MONSTER_EFFECT, MONSTER_INTRO, MONSTER_MAX_SPEED, MONSTER_CURVE, MONSTER_ACCEL_S, MONSTER_STEP,
            SAT_LANDING_RADIUS, SAT_FALL_S, DISH_ROTATE_S, DISH_CHARGE_S, DISH_FLASH_RADIUS));
        l.addAll(List.of(MONSTER_NO_FALL, MONSTER_WATER, MONSTER_WATER_EFF, MOB_DAMAGE_MULT));
        l.addAll(List.of(REGEN_HP));
        l.addAll(List.of(REGEN_INTERVAL));
        l.addAll(List.of(ZCU_PORTAL_HEIGHT, ZCU_PORTAL_DIAMETER, ZCU_PORTAL_OPEN_S, ZCU_PORTAL_GLITCH_S, ZCU_PORTAL_MIN_DISTANCE, DISABLE_ZCU_DIMENSION,
            SIM_STRUCTURES, SIM_ZCUBES, SIM_ZCUBE_SPACING, SIM_PORTAL_CHUNK_LOAD, SIM_LOOT_MULT, SIM_AGGRO_RADIUS, SIM_PORTAL_SEEK, SIM_PORTAL_RADIUS, SIM_CONVERT, SIM_MAX_ZBORG_IN_RADIUS, SIM_SPAWN_CAP_RADIUS, SIM_MAX_BEES_IN_RADIUS, SENTRY_HEALTH, SENTRY_RANGE, SENTRY_FIRE_INTERVAL_S, SENTRY_AMMO_PER_SHOT, SENTRY_DAMAGE_MULTIPLIER, KEVIN_HEALTH, KEVIN_HEALTH_EASY, KEVIN_HEALTH_NORMAL, KEVIN_HEALTH_HARD, KEVIN_HEALTH_EXTREME, KEVIN_HEALTH_SKYEBROWS, KEVIN_DAMAGE, KEVIN_ATTACK_SPEED, PHASE4_ALL_DIFFICULTIES,
            KEVIN_MAX_FOLLOW_DIST, ZB_GALLEON_HEALTH, ZB_GALLEON_WEAPON_RANGE, ZB_GALLEON_MAX_FOLLOW_DIST, ZB_GALLEON_FLIGHT_SPEED_BPS, ZB_GALLEON_TURN_DEG_PER_100MS, ZB_GALLEON_PORTAL_COOLDOWN_TICKS, ZB_GALLEON_CRASH_TICKS, ZB_GALLEON_SIM_SPAWN_ENABLED, ZB_GALLEON_SIM_SPAWN_CHANCE, ZB_GALLEON_SIM_SPAWN_MAX_IN_RADIUS, ZB_GALLEON_SIM_SPAWN_CAP_RADIUS, ZB_GALLEON_SIM_SPAWN_CLEARANCE,
            HV_TURRET_HEALTH, HV_TURRET_RANGE, HV_TURRET_DPS, HV_TURRET_STREAM_S, HV_TURRET_COOLDOWN_S, HV_TURRET_BARREL_DROP,
            HV_SENTRY_HEALTH, HV_SENTRY_RANGE, HV_SENTRY_DPS, HV_SENTRY_STREAM_S, HV_SENTRY_COOLDOWN_S, HV_SENTRY_AMMO_PER_BURST, ADMIRAL_WEAPON_ADAPTIVE_AI, ADMIRAL_SWORD_AGGRESSION_MULT));
        l.addAll(List.of(AIRSHIP_HEALTH, AIRSHIP_FORWARD_SPEED, AIRSHIP_FORWARD_ACCEL_S, AIRSHIP_TURN_SPEED, AIRSHIP_ASCEND_SPEED, AIRSHIP_DESCEND_SPEED,
            AIRSHIP_TURRETS_TAKE_DAMAGE, AIRSHIP_BOOST_SPEED, AIRSHIP_STRAFE_SPEED, AIRSHIP_MENU_RANGE, AIRSHIP_FUEL_SECONDS_PER_COAL, AIRSHIP_REQUIRES_FUEL,
            AIRSHIP_AUTOPILOT_SPEED, AIRSHIP_AUTOPILOT_HEIGHT, AIRSHIP_AUTOPILOT_RADIUS, AIRSHIP_AUTOPILOT_TARGETING, AIRSHIP_AUTOPILOT_TARGET_HOSTILE,
            AIRSHIP_AUTOPILOT_TARGET_ZBORG, AIRSHIP_AUTOPILOT_TARGET_PLAYERS,
            AIRSHIP_AP_SMOOTHING, AIRSHIP_AP_SMOOTH_VSPEED, AIRSHIP_AP_LOOKAHEAD,
            AIRSHIP_AUTOPILOT_MAX_ALT, AIRSHIP_LANDING_RADIUS, AIRSHIP_TURRET_MAX_AIM_DEG,
            AIRSHIP_TURRET_ROTATE_STEP_DEG, AIRSHIP_TURRET_MAX_OFFSET_DEG));
        l.addAll(List.of(CANNON_RANGE, CANNON_HEALTH, CANNON_DAMAGE, CANNON_ZBORG_MULT, CANNON_FIRE_INTERVAL_S, CANNON_CHARGE_TIME_S, CANNON_EXPLOSION_RADIUS));
        return l;
    }

    static void resetAll() {
        for (ModConfigSpec.ConfigValue<?> v : allValues()) reset(v);
        VERSION.set(CONFIG_VERSION);
        RESET_ALL.set(false);
        SPEC.save();
    }

    /** Config screen "reset all" (singleplayer / integrated server only). */
    public static boolean resetAllIfLoaded() {
        try {
            if (!SPEC.isLoaded()) return false;
            resetAll();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private ZuckerwarsConfig() {}
}
