package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.cache.animation.keyframeevent.CustomInstructionKeyframeData;
import com.geckolib.cache.animation.keyframeevent.ParticleKeyframeData;
import com.geckolib.cache.animation.keyframeevent.SoundKeyframeData;
import com.geckolib.constant.dataticket.DataTicket;

/** Animation names, render-state data tickets and client keyframe hooks (set by the client; no-ops on a dedicated server). */
public final class AdmiralAnim {
    public static final String P = "animation.zuckerborg_grand_admiral.";

    public static final RawAnimation IDLE = RawAnimation.begin().thenLoop(P + "idle");
    public static final RawAnimation GUARD_IDLE = RawAnimation.begin().thenLoop(P + "guard_idle");
    public static final RawAnimation WALK = RawAnimation.begin().thenLoop(P + "walk");
    public static final RawAnimation RUN = RawAnimation.begin().thenLoop(P + "run");
    public static final RawAnimation BLOCK = RawAnimation.begin().thenLoop(P + "block");
    public static final RawAnimation HOVER_IDLE = RawAnimation.begin().thenLoop(P + "hover_idle");
    public static final RawAnimation FLY_IDLE = RawAnimation.begin().thenLoop(P + "fly_idle");
    public static final RawAnimation FLY_ORBIT = RawAnimation.begin().thenLoop(P + "fly_orbit");
    public static final RawAnimation FLY_ORBIT_RIGHT = RawAnimation.begin().thenLoop(P + "fly_orbit_right");
    public static final RawAnimation FX_P1 = RawAnimation.begin().thenLoop(P + "fx_aura_phase1");
    public static final RawAnimation FX_P2 = RawAnimation.begin().thenLoop(P + "fx_aura_phase2");
    // update2 loops
    public static final RawAnimation FLY_FAST = RawAnimation.begin().thenLoop(P + "fly_fast");
    public static final RawAnimation STRAFE_LEFT = RawAnimation.begin().thenLoop(P + "fly_orbit_strafe_left");
    public static final RawAnimation STRAFE_RIGHT = RawAnimation.begin().thenLoop(P + "fly_orbit_strafe_right");
    public static final RawAnimation TELEPORT_BLINK = RawAnimation.begin().thenPlay(P + "teleport_blink");
    public static final RawAnimation PHASE4_RIDE = RawAnimation.begin().thenLoop(P + "phase4_ride");

    /** Render-state data written by GrandAdmiralRenderer#addRenderData and read by the controllers. */
    public static final DataTicket<Integer> STATE = DataTicket.create("zuckerwars_admiral_state", Integer.class);
    public static final DataTicket<Integer> PHASE = DataTicket.create("zuckerwars_admiral_phase", Integer.class);
    public static final DataTicket<Boolean> FLYING = DataTicket.create("zuckerwars_admiral_flying", Boolean.class);
    public static final DataTicket<Integer> TURN = DataTicket.create("zuckerwars_admiral_turn", Integer.class);
    public static final DataTicket<Float> SPEED = DataTicket.create("zuckerwars_admiral_speed", Float.class);
    /** -1 strafing with the target on his left, +1 on his right, 0 not strafing. */
    public static final DataTicket<Integer> STRAFE = DataTicket.create("zuckerwars_admiral_strafe", Integer.class);
    /** True when this render is the distant proxy (fog-guarded render type). */
    public static final DataTicket<Boolean> DISTANT = DataTicket.create("zuckerwars_admiral_distant", Boolean.class);
    /** Config attack speed (0.5..2.0): playback speed of the main controller while attacking. */
    public static final DataTicket<Float> ATTACK_SPEED = DataTicket.create("zuckerwars_admiral_attack_speed", Float.class);
    /** update9 Step 3: blocks above solid ground (<=0.35 = feet on ground; >2.0 = floating/flying). */
    public static final DataTicket<Float> HEIGHT_ABOVE_GROUND = DataTicket.create("zuckerwars_admiral_height_above_ground", Float.class);

    /**
     * Animation name lookup (update3): the client replaces this with a GeckoLib cache query that returns the full name of the
     * first loaded clip matching the short name, or null. Lets new Blockbench clips drop in without code changes.
     */
    public static volatile java.util.function.BiFunction<String, String, String> resolver = (file, shortName) -> null;
    private static final java.util.Map<String, RawAnimation> RESOLVED = new java.util.concurrent.ConcurrentHashMap<>();

    /** Plays (and holds) the first existing clip of the given short names in the Grand Admiral animation file. */
    public static RawAnimation resolveHold(String file, String prefix, String... names) {
        String key = file + "|" + String.join(",", names);
        return RESOLVED.computeIfAbsent(key, k -> {
            for (String n : names) {
                String full = resolver.apply(file, n);
                if (full != null) return RawAnimation.begin().thenPlayAndHold(full);
            }
            return RawAnimation.begin().thenPlayAndHold(prefix + names[names.length - 1]);
        });
    }

    /** Clears name lookups after a resource reload (new clips may have arrived). */
    public static void clearResolved() { RESOLVED.clear(); }

    /** End arrival: climb_out from update3 if present, else the existing spawn_intro clip. */
    public static RawAnimation climbOut() { return resolveHold("zuckerborg_grand_admiral", P, "climb_out", "spawn_intro"); }

    // Client keyframe hooks: replaced by the client setup.
    public static volatile AnimationController.KeyframeEventHandler<ZuckerborgGrandAdmiral, SoundKeyframeData> soundHook = e -> {};
    public static volatile AnimationController.KeyframeEventHandler<ZuckerborgGrandAdmiral, ParticleKeyframeData> particleHook = e -> {};
    public static volatile AnimationController.KeyframeEventHandler<ZuckerborgGrandAdmiral, CustomInstructionKeyframeData> instructionHook = e -> {};

    private AdmiralAnim() {}
}
