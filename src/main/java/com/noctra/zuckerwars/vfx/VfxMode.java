package com.noctra.zuckerwars.vfx;

/**
 * Which VFX path the client uses (pure, no client classes, unit-tested). Evaluated live on every submit / tick.
 * <p>
 * update3c: there is no automatic particle fallback for shader packs any more. "Use Vanilla VFX" ON -> VANILLA (vanilla particles).
 * A custom pipeline that failed validation (no shader pack; crash safety) -> VANILLA. Everything else -> GPU, with or without an
 * Iris/Oculus shader pack: under a pack the custom pipelines are drawn through the Iris programs they were assigned to
 * ("Iris pipeline integration", default ON); a pipeline Iris could not take (or integration OFF) is simply not drawn under the pack.
 */
public enum VfxMode {
    GPU, VANILLA;

    public static VfxMode select(boolean useVanillaOption, boolean pipelineFailed) {
        if (useVanillaOption) return VANILLA;
        if (pipelineFailed) return VANILLA;
        return GPU;
    }

    public static String reason(boolean useVanillaOption, boolean pipelineFailed, boolean shaderPackActive, boolean irisIntegration) {
        if (useVanillaOption) return "Use Vanilla VFX on";
        if (pipelineFailed) return "custom pipeline failed validation";
        if (!shaderPackActive) return "no shader pack";
        return irisIntegration ? "shader pack active, drawn through Iris pipelines" : "shader pack active, Iris pipeline integration off: custom VFX hidden";
    }

    /** INFO line logged on every change of the effective state (mode, shader pack, integration option). */
    public static String logLine(VfxMode mode, boolean useVanillaOption, boolean pipelineFailed, boolean shaderPackActive, boolean irisIntegration) {
        return "[Zuckerwars] VFX mode -> " + mode + " (" + reason(useVanillaOption, pipelineFailed, shaderPackActive, irisIntegration) + ")";
    }
}
