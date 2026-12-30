package com.noctra.zuckerwars.network;

/** One-shot VFX kinds sent by the server. Order is the wire format: append only. */
public enum VfxKind {
    SLASH, SHOCKWAVE, BEAM, MACH_CONE, IMPACT_FLASH, PORTAL_RUNES, TELEPORT_OUT, TELEPORT_IN, P3_BURST, REGEN_PULSE,
    STAGGER_SPARK, CHARGE_LINE, DEATH_BURST, BOLT_HIT, SWOOP_STREAK,
    /** update3: Zuckerborg Cube shatter (append-only: ordinals are on the wire). */
    CUBE_SHATTER,
    /** update5: EMP electric arcs around a Zuckerborg (anchored to the entity; dir = bbox width / height). */
    EMP_ARC,
    /** update9: Grand Admiral placing a Zuckerborg Turret (5s blue holographic assembly). */
    TURRET_PLACE,
    /** update9: Enderborg Dragon electric lightning dragon's breath cone. */
    DRAGON_BREATH,
    /** update9: Enderborg Dragon lightning storm flame charge trail. */
    LIGHTNING_CHARGE,
    /** update9: Grand Admiral Phase 4 massive laser charge-up (3s). */
    PHASE4_CHARGE,
    /** update9: Grand Admiral Phase 4 massive AOE blue laser cone (3s, 50 b/s). */
    PHASE4_LASER,
    /** update9: Simulation Z Cube / lightning storm explosion burst. */
    ZCUBE_EXPLOSION;

    private static final VfxKind[] VALUES = values();

    public static VfxKind of(byte b) { int i = b & 0xFF; return i < VALUES.length ? VALUES[i] : IMPACT_FLASH; }
}
