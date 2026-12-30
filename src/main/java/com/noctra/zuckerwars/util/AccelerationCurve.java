package com.noctra.zuckerwars.util;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/**
 * update4: shared acceleration / drop-off curve. {@link #apply(double)} maps progress t in [0,1] to [0,1] with f(0)=0, f(1)=1,
 * monotonic non-decreasing. Used by the Grand Admiral flight ramp, the Zuckerborg Propulsion Device boost ramp and the boss music
 * drop-off. Enum constant names are saved in the config files; the config screen shows the translated label with its description.
 */
public enum AccelerationCurve implements TranslatableEnum {
    /** Linear - Smooth. */
    LINEAR,
    /** Quadratic Ease In - Build momentum. */
    QUADRATIC_EASE_IN,
    /** Quadratic Ease Out - Quick then levels off smoothly. */
    QUADRATIC_EASE_OUT,
    /** Exponential - Slow then violently accelerates to max speed. */
    EXPONENTIAL,
    /** Logarithmic - 75% speed almost immediately then levels off the rest. */
    LOGARITHMIC,
    /** S Curve - Smoothly eases from low speed to cruising in the middle and settles gently at top speed. */
    S_CURVE;

    /** Logarithmic constant k with log(1 + 0.1k) / log(1 + k) = 0.75 (solved once by bisection, k ~ 1e4). */
    public static final double LOG_K = solveLogK();
    private static final double LOG_DEN = Math.log1p(LOG_K);
    private static final AccelerationCurve[] VALUES = values();

    private static double solveLogK() {
        double lo = 1, hi = 1e7;
        for (int i = 0; i < 200; i++) {
            double mid = Math.sqrt(lo * hi);
            double f = Math.log1p(0.1 * mid) / Math.log1p(mid);
            if (f < 0.75) lo = mid; else hi = mid;
        }
        return Math.sqrt(lo * hi);
    }

    public double apply(double t) {
        if (!(t > 0)) return 0; // also NaN
        if (t >= 1) return 1;
        double v = switch (this) {
            case LINEAR -> t;
            case QUADRATIC_EASE_IN -> t * t;
            case QUADRATIC_EASE_OUT -> 1 - (1 - t) * (1 - t);
            case EXPONENTIAL -> (Math.pow(2, 10 * t) - 1) / 1023.0;
            case LOGARITHMIC -> Math.log1p(LOG_K * t) / LOG_DEN;
            case S_CURVE -> t * t * t * (t * (t * 6 - 15) + 10); // smootherstep
        };
        return Math.max(0, Math.min(1, v));
    }

    /** Inverse of {@link #apply}: the smallest t with f(t) >= y (bisection; f is monotonic). */
    public double inverse(double y) {
        if (!(y > 0)) return 0;
        if (y >= 1) return 1;
        if (this == LINEAR) return y;
        double lo = 0, hi = 1;
        for (int i = 0; i < 48; i++) {
            double mid = (lo + hi) * 0.5;
            if (apply(mid) < y) lo = mid; else hi = mid;
        }
        return hi;
    }

    public static AccelerationCurve byOrdinal(int o) { return o >= 0 && o < VALUES.length ? VALUES[o] : LINEAR; }

    public String key() { return "zuckerwars.configuration.curve." + name().toLowerCase(Locale.ROOT); }

    @Override
    public Component getTranslatedName() { return Component.translatable(key()); }
}
