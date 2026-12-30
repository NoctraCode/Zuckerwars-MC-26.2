package com.noctra.zuckerwars.entity.boss.grandadmiral;

/** FSM states (AI_DESIGN §1, AI_DESIGN_UPDATE2 §0). The byte id is synced to the client to pick the loop clip. Saved by name. */
public enum AdmiralState {
    SPAWN_INTRO, DORMANT, MOB_FIGHT, RETURN_HOME,
    ACQUIRE, CHASE, IN_RANGE, ATTACK, BLOCK, STAGGER, COMBO_RECOVER, UNREACHABLE,
    ALIGN, UNSTICK_HOP, TELEPORT,
    HOVER, ORBIT, SLAM_POSITION, DRAGON_FLIGHT,
    ELYTRA_CHASE, STAGGER_FALL,
    CHASE_TRAIL, WAIT_OFFLINE,
    PORTAL_PREP, PORTAL_BUILD, PORTAL_WALK, PORTAL_ARRIVE,
    PHASE_CHANGE, PHASE3_TRANSITION, DEATH,
    // update3 (appended: the byte id is synced)
    P2_LANDING, CLIMB_OUT,
    // update9 (appended: the byte id is synced)
    PLACE_TURRET, PHASE4_MOUNTED;

    private static final AdmiralState[] VALUES = values();

    public static AdmiralState byId(int id) { return id >= 0 && id < VALUES.length ? VALUES[id] : DORMANT; }

    /** Saved-name lookup; v2 names map to their replacements. */
    public static AdmiralState byName(String name) {
        if ("SEEK_PORTAL".equals(name) || "PORTAL_HOP".equals(name)) return CHASE_TRAIL;
        try { return valueOf(name); } catch (IllegalArgumentException ex) { return DORMANT; }
    }

    public boolean invulnerable() { return this == SPAWN_INTRO || this == PHASE_CHANGE || this == PHASE3_TRANSITION || this == DEATH || this == CLIMB_OUT; }

    public boolean portal() { return this == PORTAL_PREP || this == PORTAL_BUILD || this == PORTAL_WALK || this == PORTAL_ARRIVE; }

    /** States where the main controller plays a loop (hurt flinches may layer on top). */
    public boolean loopState() {
        return this != ATTACK && this != STAGGER && this != COMBO_RECOVER && this != TELEPORT && this != STAGGER_FALL && !invulnerable();
    }
}
