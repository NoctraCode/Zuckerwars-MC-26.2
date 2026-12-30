package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.registry.ModDamageTypes;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * Every damaging action. Hit ticks are server ticks counted from the triggerAnim call (tick 0):
 * resolve at {@code triggerOffset + H + anim_transition_ticks}. H values are the midpoint rule from ANIMATION_SPEC §1/§3
 * (identical before and after the approved retime: the retime moved the animation, not the hit ticks).
 * Values are re-read from the tuning file (hit_ticks / sync) at attack start.
 */
public enum AttackDef {
    JAB_LEFT("jab_left", "jab_left", 14, 0, new int[] {7}, new String[] {"punch"}, Kind.MELEE, false),
    CROSS_RIGHT("cross_right", "cross_right", 17, 0, new int[] {9}, new String[] {"punch"}, Kind.MELEE, false),
    UPPERCUT("uppercut", "uppercut", 20, 0, new int[] {10}, new String[] {"uppercut"}, Kind.MELEE, false),
    ROUNDHOUSE_KICK("roundhouse_kick", "roundhouse_kick", 26, 0, new int[] {13}, new String[] {"roundhouse"}, Kind.MELEE, false),
    FRONT_KICK("front_kick", "front_kick", 20, 0, new int[] {10}, new String[] {"front_kick"}, Kind.MELEE, false),
    COMBO_A("combo_a", "melee_combo_chain", 100, 22, new int[] {9, 21, 34, 50, 68, 88},
        new String[] {"punch", "punch", "punch", "uppercut", "roundhouse", "front_kick"}, Kind.MELEE, true),
    COMBO_B("combo_b", "combo_kick_chain", 104, 24, new int[] {11, 26, 41, 56, 84},
        new String[] {"front_kick", "low_sweep", "roundhouse", "knee", "ground_finisher_ring"}, Kind.MELEE, true),
    COMBO_C("combo_c", "combo_rush_chain", 92, 20, new int[] {5, 11, 17, 26, 39, 69},
        new String[] {"punch", "punch", "punch", "punch", "body_hook", "ground_finisher_ring"}, Kind.MELEE, true),
    LASER_FLYBY("laser_attack", "laser_attack", 48, 0, new int[] {24}, new String[] {"beam"}, Kind.LASER, false),
    LASER_SINGLE("laser_single", "laser_single", 36, 20, new int[] {18}, new String[] {"beam"}, Kind.LASER, false),
    LASER_SWEEP("laser_sweep", "laser_sweep", 72, 20, new int[] {36}, new String[] {"beam"}, Kind.LASER, false),
    SLAM("slam", "ground_slam", 60, 20, new int[] {30}, new String[] {"slam"}, Kind.SLAM, false),
    // update2 (clip timings from ANIMATIONS_UPDATE2.md)
    LASER_SINGLE_P3("laser_single_p3", "laser_single_p3", 25, 20, new int[] {13}, new String[] {"beam"}, Kind.LASER, false),
    SWOOP("swoop", "fly_swoop_charge", 48, 0, new int[] {24}, new String[] {"swoop"}, Kind.SWOOP, false),
    CHARGE("charge", "fly_charge", 40, 0, new int[] {20}, new String[] {"charge"}, Kind.CHARGE, false),
    AERIAL_COMBO("aerial_combo", "aerial_combo_string", 72, 20, new int[] {8, 21, 35, 57},
        new String[] {"punch", "punch", "roundhouse", "punch"}, Kind.MELEE, true),
    AIR_SLAM("air_slam", "ground_slam", 60, 0, new int[] {30}, new String[] {"air_slam"}, Kind.SLAM, false);

    public enum Kind { MELEE, LASER, SLAM, SWOOP, CHARGE }

    /** Name of the triggerable animation on the "main" controller. */
    public final String trigger;
    /** Payload clip name (key into ai_tuning hit_ticks). */
    public final String clip;
    public final int clipTicks;
    public final int defaultOffset;
    public final int[] defaultHits;
    public final String[] volumes;
    public final Kind kind;
    public final boolean combo;

    AttackDef(String trigger, String clip, int clipTicks, int offset, int[] hits, String[] volumes, Kind kind, boolean combo) {
        this.trigger = trigger; this.clip = clip; this.clipTicks = clipTicks; this.defaultOffset = offset;
        this.defaultHits = hits; this.volumes = volumes; this.kind = kind; this.combo = combo;
    }

    public int offset() { return defaultOffset == 0 ? 0 : AdmiralTuning.i("sync.trigger_offset_ticks." + trigger, defaultOffset); }

    public int[] hitTicks() { return AdmiralTuning.ints("hit_ticks." + clip, defaultHits); }

    public static int transitionTicks() { return AdmiralTuning.i("sync.anim_transition_ticks", 2); }

    /** Server tick (from trigger) of hit i. */
    public int resolveTick(int i) { return offset() + hitTicks()[i] + transitionTicks(); }

    public int totalTicks() { return offset() + clipTicks + transitionTicks(); }

    /** Laser aim lock tick (from trigger). */
    public int lockTick() {
        int local = switch (this) {
            case LASER_FLYBY -> AdmiralTuning.i("hit_ticks.laser_aim_lock_tick.laser_attack", 19);
            case LASER_SINGLE -> AdmiralTuning.i("hit_ticks.laser_aim_lock_tick.laser_single", 5);
            case LASER_SWEEP -> AdmiralTuning.i("hit_ticks.laser_aim_lock_tick.laser_sweep", 7);
            case LASER_SINGLE_P3 -> 3;
            case SWOOP -> AdmiralTuning.i("item4_phase3.swoop.target_lock_tick", 6);
            case CHARGE -> AdmiralTuning.i("item4_phase3.charge.direction_lock_tick", 8);
            case SLAM -> AdmiralTuning.i("phase2.slam.impact_lock_tick_in_tell", 19) - offset();
            default -> Integer.MAX_VALUE / 4;
        };
        return offset() + local + transitionTicks();
    }

    /** The last hit of a combo (finisher) disables shields and gives the post-finisher grace. */
    public boolean isFinisher(int hitIndex) { return (combo && hitIndex == defaultHits.length - 1) || this == SLAM || this == AIR_SLAM; }

    /** update2 damage roll class: UPPER finishers/slam/air slam/swoop/charge, LOWER other combo hits, FULL singles/projectiles/sweep. */
    public AdmiralDamage.Roll rollKind(int hitIndex) {
        if (isFinisher(hitIndex) || kind == Kind.SWOOP || kind == Kind.CHARGE) return AdmiralDamage.Roll.UPPER;
        if (combo) return AdmiralDamage.Roll.LOWER;
        return AdmiralDamage.Roll.FULL;
    }

    /** Align tolerance before the attack may start (update2 item 11). */
    public double alignToleranceDeg() {
        String k = "item11_attack_timing.face_before_attack.align_tolerance_deg.";
        return switch (kind) {
            case LASER -> AdmiralTuning.d(k + "projectile_beam", 5);
            case CHARGE -> AdmiralTuning.d(k + "charge", 5);
            case SLAM -> AdmiralTuning.d(k + "slam", 30);
            case SWOOP -> 30;
            case MELEE -> this == ROUNDHOUSE_KICK ? AdmiralTuning.d(k + "roundhouse_arc", 20) : AdmiralTuning.d(k + "melee_single_combo", 10);
        };
    }

    public ResourceKey<DamageType> damageType() {
        return switch (this) {
            case JAB_LEFT, CROSS_RIGHT -> ModDamageTypes.ADMIRAL_JAB;
            case UPPERCUT -> ModDamageTypes.ADMIRAL_UPPERCUT;
            case ROUNDHOUSE_KICK, FRONT_KICK -> ModDamageTypes.ADMIRAL_KICK;
            case COMBO_A -> ModDamageTypes.ADMIRAL_MELEE_COMBO;
            case COMBO_B -> ModDamageTypes.ADMIRAL_KICK_COMBO;
            case COMBO_C -> ModDamageTypes.ADMIRAL_RUSH_COMBO;
            case AERIAL_COMBO -> ModDamageTypes.ADMIRAL_AERIAL_COMBO;
            case SLAM -> ModDamageTypes.ADMIRAL_GROUND_SLAM;
            case AIR_SLAM -> ModDamageTypes.ADMIRAL_AIR_SLAM;
            case SWOOP -> ModDamageTypes.ADMIRAL_SWOOP;
            case CHARGE -> ModDamageTypes.ADMIRAL_CHARGE;
            case LASER_SINGLE, LASER_SINGLE_P3 -> ModDamageTypes.ADMIRAL_LASER_BEAM;
            case LASER_SWEEP -> ModDamageTypes.ADMIRAL_LASER_SWEEP;
            case LASER_FLYBY -> ModDamageTypes.ADMIRAL_LASER_FLYBY;
        };
    }

    public static final AttackDef[] SINGLES = {JAB_LEFT, CROSS_RIGHT, UPPERCUT, ROUNDHOUSE_KICK, FRONT_KICK};
    public static final AttackDef[] COMBOS = {COMBO_A, COMBO_B, COMBO_C};
}
