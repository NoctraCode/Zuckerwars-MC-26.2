package com.noctra.zuckerwars.entity.airship;

/**
 * update16: pure decision logic for the Zuckerborg Airship Galleon boss music (client-independent so GameTests can verify it).
 * One music instance per client: it plays while at least one living galleon is within music range, keeps playing (no restart)
 * while any other living galleon remains in range, and fades out only when none are left.
 */
public final class ZbGalleonMusicLogic {
    public enum Action { NONE, START, KEEP, CANCEL_FADE, FADE_OUT }

    private ZbGalleonMusicLogic() {}

    /**
     * @param enabled client toggle
     * @param livingInRange number of living, non-crashing galleons within music_radius of the player
     * @param admiralAudible Grand Admiral theme currently audible (avoid two boss songs at once)
     * @param hasInstance a music instance exists and is not stopped
     * @param fading the instance is fading out
     * @param active the sound engine reports the instance as active
     */
    public static Action decide(boolean enabled, int livingInRange, boolean admiralAudible, boolean hasInstance, boolean fading, boolean active) {
        boolean want = enabled && livingInRange > 0 && !admiralAudible;
        if (want) {
            if (!hasInstance) return Action.START;
            if (fading) return Action.CANCEL_FADE;
            if (!active) return Action.START; // stream ended unexpectedly: restart the single instance
            return Action.KEEP;
        }
        if (hasInstance && !fading) return Action.FADE_OUT;
        return Action.NONE;
    }

    /** True if a candidate position is within the music radius. */
    public static boolean withinRadius(double distSqr, double radius) { return distSqr <= radius * radius; }

    /**
     * update21: Volume multiplier for distance to the nearest living Zuckerborg Airship Galleon.
     * Full volume (1.0) at or within fullRadius (default 220b), linear drop-off to 0.0 at maxRadius (default 320b).
     */
    public static float distanceVolume(double dist, double fullRadius, double maxRadius) {
        if (dist <= fullRadius) return 1.0f;
        if (dist >= maxRadius) return 0.0f;
        double span = maxRadius - fullRadius;
        if (span <= 1e-6) return 0.0f;
        return (float) Math.clamp((maxRadius - dist) / span, 0.0, 1.0);
    }
}
