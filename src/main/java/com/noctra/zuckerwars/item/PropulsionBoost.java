package com.noctra.zuckerwars.item;

/**
 * Zuckerborg Propulsion Device boost meter (pure, testable; one per player, server side). Units are ticks.
 * <ul>
 * <li>Capacity meter (default 5 s): every boosting tick drains 1; every non-boosting tick refills 1 (1 s per 1 s, empty to full = capacity).</li>
 * <li>Releasing Shift stops the boost; unused capacity is kept.</li>
 * <li>Meter hits empty: locked for the cooldown (default 5 s); no boost during the lockout; the meter is full when it ends.</li>
 * </ul>
 */
public final class PropulsionBoost {
    double charge = -1; // -1 = not initialised (full)
    int lockout;

    /** @return true when the player boosts this tick. */
    public boolean step(boolean held, boolean gliding, int capacityTicks, int cooldownTicks) {
        int cap = Math.max(1, capacityTicks);
        if (charge < 0 || charge > cap) charge = cap;
        if (lockout > 0) {
            if (--lockout == 0) charge = cap;
            return false;
        }
        if (held && gliding && charge > 0) {
            charge -= 1;
            if (charge <= 0) {
                charge = 0;
                lockout = Math.max(0, cooldownTicks);
                if (lockout == 0) charge = cap;
            }
            return true;
        }
        charge = Math.min(cap, charge + 1);
        return false;
    }

    public double charge() { return charge < 0 ? Double.NaN : charge; }

    public boolean locked() { return lockout > 0; }

    public int lockoutLeft() { return lockout; }

    /** Meter fill 0..1 (1 = full). */
    public float fraction(int capacityTicks) { return charge < 0 ? 1f : (float) Math.min(1, charge / Math.max(1, capacityTicks)); }
}
