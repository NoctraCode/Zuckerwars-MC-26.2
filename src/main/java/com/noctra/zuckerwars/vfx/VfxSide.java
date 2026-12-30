package com.noctra.zuckerwars.vfx;

import java.util.function.BooleanSupplier;

/** Common-side view of the client VFX mode (the client sets the hook; servers never ask). */
public final class VfxSide {
    public static volatile BooleanSupplier vanilla = () -> true;

    /** True when the client draws vanilla particles instead of custom geometry (Use Vanilla VFX, or custom VFX unavailable). */
    public static boolean vanillaParticles() {
        try { return vanilla.getAsBoolean(); } catch (Throwable t) { return true; }
    }

    private VfxSide() {}
}
