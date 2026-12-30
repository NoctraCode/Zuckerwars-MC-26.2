package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.util.AccelerationCurve;

/**
 * Flight speed governor (pure, testable). Speeds in blocks/tick. Speeding up follows the configured acceleration curve (update4;
 * default Linear over 20 t = 1 s, the update3 behaviour): reaching the goal speed from the speed held when that goal was set takes
 * the ramp duration, and a goal change mid-flight starts a new curve from the current speed. The position on the curve is
 * recovered from the current speed every tick (inverse of the curve), so a dip below the curve resumes smoothly. Slowing down is
 * immediate; the cap always holds.
 */
public final class FlightRamp {
    /** Default ramp (1.0 s). */
    public static final int RAMP_TICKS = 20;
    double last, from, goalSeen = -1;

    public void reset(double speed) { last = Math.max(0, speed); goalSeen = -1; }

    /** Uses the configured curve and duration (COMMON config, Grand Admiral section). */
    public double apply(double want, double cap, double goal) {
        return apply(want, cap, goal, ZuckerwarsConfig.flightCurve(), ZuckerwarsConfig.flightAccelTicks());
    }

    /**
     * @param want speed requested this tick
     * @param cap hard cap
     * @param goal the steering goal speed (flyTo target), or a negative value when unknown (then the cap is the goal)
     * @param curve acceleration curve
     * @param rampTicks ticks from the start speed to the goal speed
     * @return the speed to use this tick
     */
    public double apply(double want, double cap, double goal, AccelerationCurve curve, int rampTicks) {
        want = Math.max(0, Math.min(want, cap));
        if (want <= last + 1e-9) { last = want; return want; }
        int n = Math.max(1, rampTicks);
        double g = goal > 0 ? Math.min(goal, cap) : cap;
        if (goalSeen < 0 || Math.abs(g - goalSeen) > 0.05) { goalSeen = g; from = last; }
        double span = goalSeen - from;
        double out;
        if (span <= 1e-6 || last >= goalSeen - 1e-9) {
            out = last + Math.max(span / n, 0.005); // above the goal (bursts up to the cap): the old linear step
        } else {
            double p = curve.inverse((last - from) / span);
            p = Math.min(1.0, p + 1.0 / n);
            out = Math.max(from + span * curve.apply(p), last + 1e-5);
        }
        out = Math.min(want, out);
        last = out;
        return out;
    }

    public double last() { return last; }
}
