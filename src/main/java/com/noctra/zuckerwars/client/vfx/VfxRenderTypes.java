package com.noctra.zuckerwars.client.vfx;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.vfx.VfxMode;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * Lazily built pipelines, never registered with the vanilla ShaderManager (a registered pipeline that fails to compile would take down ShaderManager on resource
 * reload). Each use asks the device whether the pipeline compiled (cached by the device, re-checked after reloads) and falls back to
 * the vanilla equivalent when it did not, when a shader pack is active, or when anything throws. Never crashes the client.
 */
public final class VfxRenderTypes {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean disabled;
    private static boolean warned;
    private static RenderPipeline energyPipeline, portalPipeline, distantPipeline, scuPipeline;
    private static RenderType energy, portal, scuBeam, scuPortal, scuWhite, scuReturn, zcuCore;
    /** update5: SCU sky portal (inverted monochrome black hole), return portal (white swirl) and plain white (opening beam, pulses). */
    public static final Identifier SCU_PORTAL_TEXTURE = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/vfx/scu_portal.png");
    public static final Identifier SCU_RETURN_TEXTURE = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/vfx/scu_return.png");
    public static final Identifier SCU_WHITE_TEXTURE = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/vfx/energy.png");
    /** update4: SCU Beacon beam texture (white energy with rising black lines; what Iris's beacon program and the vanilla fallback sample). */
    public static final Identifier SCU_BEAM_TEXTURE = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/vfx/scu_beam.png");
    public static final Identifier ZCU_CORE_TEXTURE = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/vfx/zcu_beam_core.png");
    private static final Map<Identifier, RenderType> DISTANT = new HashMap<>();

    static Identifier id(String path) { return Identifier.fromNamespaceAndPath(Zuckerwars.MODID, path); }

    private static void build() {
        if (energyPipeline != null) return;
        energyPipeline = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(id("pipeline/vfx_energy"))
            .withVertexShader(id("core/vfx_energy"))
            .withFragmentShader(id("core/vfx_energy"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();
        portalPipeline = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(id("pipeline/boss_portal"))
            .withVertexShader(id("core/vfx_energy"))
            .withFragmentShader(id("core/vfx_energy"))
            .withShaderDefine("PORTAL")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();
        distantPipeline = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(id("pipeline/distant_entity"))
            .withFragmentShader(id("core/distant_entity"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withCull(false)
            .build();
        // update4: SCU Beacon beam. BLOCK vertex format (Position, Color, UV0, UV2) = the format of Iris's BEACON shader key, so
        // IrisApi.assignPipeline(.., BEACON_BEAM) resolves an exact match (no attribute scrambling). Translucent so the black lines darken.
        scuPipeline = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(id("pipeline/scu_beam"))
            .withVertexShader(id("core/scu_beam"))
            .withFragmentShader(id("core/scu_beam"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.BLOCK)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build();
        scuBeam = RenderType.create("zuckerwars_scu_beam",
            RenderSetup.builder(scuPipeline).withTexture("Sampler0", SCU_BEAM_TEXTURE, VfxRenderTypes::repeatSampler).sortOnUpload().createRenderSetup());
        // update5: same scu_beam pipeline (Iris BEACON_BEAM), other textures; clamp sampler for the round portal images
        scuPortal = RenderType.create("zuckerwars_scu_portal",
            RenderSetup.builder(scuPipeline).withTexture("Sampler0", SCU_PORTAL_TEXTURE, VfxRenderTypes::clampSampler).sortOnUpload().createRenderSetup());
        scuReturn = RenderType.create("zuckerwars_scu_return",
            RenderSetup.builder(scuPipeline).withTexture("Sampler0", SCU_RETURN_TEXTURE, VfxRenderTypes::clampSampler).sortOnUpload().createRenderSetup());
        scuWhite = RenderType.create("zuckerwars_scu_white",
            RenderSetup.builder(scuPipeline).withTexture("Sampler0", SCU_WHITE_TEXTURE, VfxRenderTypes::repeatSampler).sortOnUpload().createRenderSetup());
        zcuCore = RenderType.create("zuckerwars_zcu_core",
            RenderSetup.builder(scuPipeline).withTexture("Sampler0", ZCU_CORE_TEXTURE, VfxRenderTypes::repeatSampler).sortOnUpload().createRenderSetup());
        energy = RenderType.create("zuckerwars_vfx_energy",
            RenderSetup.builder(energyPipeline).withTexture("Sampler0", id("textures/vfx/energy.png")).setOutputTarget(OutputTarget.WEATHER_TARGET).sortOnUpload().createRenderSetup());
        portal = RenderType.create("zuckerwars_boss_portal",
            RenderSetup.builder(portalPipeline).withTexture("Sampler0", id("textures/vfx/portal.png")).setOutputTarget(OutputTarget.WEATHER_TARGET).sortOnUpload().createRenderSetup());
    }

    private static com.mojang.blaze3d.textures.GpuSampler repeatSampler() {
        return RenderSystem.getSamplerCache().getSampler(com.mojang.blaze3d.textures.AddressMode.REPEAT, com.mojang.blaze3d.textures.AddressMode.REPEAT,
            com.mojang.blaze3d.textures.FilterMode.NEAREST, com.mojang.blaze3d.textures.FilterMode.NEAREST, false);
    }

    private static com.mojang.blaze3d.textures.GpuSampler clampSampler() {
        return RenderSystem.getSamplerCache().getSampler(com.mojang.blaze3d.textures.AddressMode.CLAMP_TO_EDGE, com.mojang.blaze3d.textures.AddressMode.CLAMP_TO_EDGE,
            com.mojang.blaze3d.textures.FilterMode.LINEAR, com.mojang.blaze3d.textures.FilterMode.LINEAR, false);
    }

    private static boolean usable(RenderPipeline p) {
        GpuDevice device = RenderSystem.tryGetDevice();
        return device != null && device.precompilePipeline(p).isValid();
    }

    private static boolean customAllowed() { return mode() == VfxMode.GPU; }

    private static int lastState = -1;
    private static boolean validated;

    /**
     * The VFX path right now, evaluated live on every call (config from the live ModConfigSpec, shader pack state from Iris); no
     * time cache. VANILLA only for "Use Vanilla VFX" or a pipeline that failed validation; otherwise GPU, also under a shader pack
     * (see {@link #submit}). The energy pipeline is validated once in a world while no pack is active (under a pack Iris compiles
     * its own program for it). Logs INFO on every change of mode / pack / integration option.
     */
    public static VfxMode mode() {
        boolean useVanilla = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.useVanillaVfx();
        boolean pack = IrisCompat.shaderPackActive();
        VfxMode m = VfxMode.select(useVanilla, disabled);
        if (m == VfxMode.GPU && !validated && !pack && inWorldSettled()) {
            try {
                build();
                if (usable(energyPipeline)) validated = true; else fail("VFX", null);
            } catch (Throwable t) { fail("VFX", t); }
            m = VfxMode.select(useVanilla, disabled);
        }
        boolean integ = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.irisPipeline();
        int state = m.ordinal() | (useVanilla ? 2 : 0) | (disabled ? 4 : 0) | (pack ? 8 : 0) | (integ ? 16 : 0);
        if (state != lastState) {
            lastState = state;
            LOGGER.info(VfxMode.logLine(m, useVanilla, disabled, pack, integ));
        }
        return m;
    }

    /**
     * Registers every zuckerwars:pipeline/* (and GeckoLib's geckolib:pipeline/emissive) with Iris at client setup, before any draw.
     * Mapping (IrisProgram -> the shader key Iris picks for the pipeline's vertex format):
     * vfx_energy, boss_portal (POSITION_TEX_COLOR, additive) -> EMISSIVE_ENTITIES (gbuffers_spidereyes, key SPS: POSITION_TEX_COLOR,
     * full-bright, no alpha test); shadow -> SHADOW_ENTITIES (POSITION_TEX_COLOR key; never drawn in the shadow pass anyway).
     * distant_entity (ENTITY, ALPHA_CUTOUT) -> ENTITIES (entity cutout keys, like vanilla entity_cutout); shadow -> SHADOW_ENTITIES.
     * geckolib:pipeline/emissive (ENTITY) -> ENTITIES_TRANSLUCENT: the only glow-like program whose first key for an ENTITY pipeline
     * is an ENTITY-format key (EMISSIVE_ENTITIES would resolve to the POSITION_TEX_COLOR key and mismatch the attributes). Our glow
     * layer still uses vanilla eyes under a pack, so GeckoLib emissive is not drawn by Zuckerwars then.
     */
    public static void registerWithIris() {
        if (!IrisCompat.irisPresent()) return;
        try { build(); } catch (Throwable t) { LOGGER.warn("[Zuckerwars] VFX pipelines could not be built for Iris registration", t); return; }
        IrisCompat.assign(energyPipeline, "EMISSIVE_ENTITIES", "SHADOW_ENTITIES");
        IrisCompat.assign(portalPipeline, "EMISSIVE_ENTITIES", "SHADOW_ENTITIES");
        IrisCompat.assign(distantPipeline, "ENTITIES", "SHADOW_ENTITIES");
        // update4: SCU beam -> BEACON_BEAM (gbuffers_beaconbeam, key BEACON: BLOCK format, full-bright, no alpha test). The beam emits
        // nothing in the shadow pass (shadowSafe); the shadow assignment only gives Iris a program so the type is never "missing".
        IrisCompat.assign(scuPipeline, "BEACON_BEAM", "SHADOW_BLOCK");
        RenderPipeline gecko = geckoEmissive();
        if (gecko != null) IrisCompat.assign(gecko, "ENTITIES_TRANSLUCENT", "SHADOW_ENTITIES");
    }

    private static RenderPipeline geckoEmissive() {
        try {
            java.lang.reflect.Field f = com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer.class.getDeclaredField("RENDER_PIPELINE");
            f.setAccessible(true);
            return (RenderPipeline) f.get(null);
        } catch (Throwable t) {
            LOGGER.warn("[Zuckerwars] Could not assign geckolib:pipeline/emissive to an Iris program ({})", t.toString());
            return null;
        }
    }

    private static RenderPipeline pipelineOf(RenderType t) {
        if (t == null) return null;
        if (t == energy) return energyPipeline;
        if (t == portal) return portalPipeline;
        if (t == scuBeam || t == scuPortal || t == scuWhite || t == scuReturn || t == zcuCore) return scuPipeline;
        if (DISTANT.containsValue(t)) return distantPipeline;
        return null;
    }

    /** Under an active shader pack a custom pipeline is drawn only when Iris took it and the integration option is on. */
    private static boolean irisDrawable(RenderPipeline p) {
        return com.noctra.zuckerwars.config.ZuckerwarsClientConfig.irisPipeline() && IrisCompat.assigned(p);
    }

    /** Glow under a shader pack must use vanilla eyes (GeckoLib's emissive pipeline is unknown to Iris). Per frame. */
    public static boolean vanillaGlow() {
        return IrisCompat.shaderPackActive();
    }

    /**
     * Validate only once the player has been in a world for 20 ticks: resources are loaded and Iris has created its pack pipeline
     * (it does so on the first world frame), so a pack that is about to be active is already reported as active.
     */
    private static boolean inWorldSettled() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.level != null && mc.player != null && mc.player.tickCount > 20;
    }

    /** Client setup (after {@link #registerWithIris}): bind Iris (its result is logged once) and log the starting mode. */
    public static void logStartup() {
        try {
            IrisCompat.shaderPackActive();
            mode();
        } catch (Throwable t) { LOGGER.warn("[Zuckerwars] VFX mode check failed", t); }
    }

    /** Custom-geometry submissions with / without an active shader pack (diagnostics, logged by the dev auto test). */
    public static long packSubmits, plainSubmits;

    /** True for a RenderType built on one of our zuckerwars:pipeline/* pipelines. */
    public static boolean isCustom(RenderType t) {
        return t != null && (t == energy || t == portal || t == scuBeam || t == scuPortal || t == scuWhite || t == scuReturn || t == zcuCore || DISTANT.containsValue(t));
    }

    /**
     * The only way custom geometry is submitted: a RenderType on our pipelines is dropped unless the mode is GPU at this moment and,
     * under an active shader pack, unless Iris took the pipeline (assignPipeline) and Iris pipeline integration is on. The geometry
     * emits nothing during the Iris shadow pass.
     */
    public static void submit(net.minecraft.client.renderer.SubmitNodeCollector collector, com.mojang.blaze3d.vertex.PoseStack pose, RenderType type,
                              net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer r) {
        if (type == null) return;
        if (!isCustom(type)) { collector.submitCustomGeometry(pose, type, r); return; } // vanilla type: shader packs handle it
        if (mode() != VfxMode.GPU) return;
        boolean pack = IrisCompat.shaderPackActive();
        if (pack && !irisDrawable(pipelineOf(type))) return; // Iris has no program for it: skip, no particles
        if (pack) packSubmits++; else plainSubmits++;
        collector.submitCustomGeometry(pose, type, shadowSafe(r));
    }

    /** Wraps custom geometry so it emits nothing during the Iris shadow pass. */
    public static net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer shadowSafe(net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer r) {
        return (pose, vc) -> { if (!IrisCompat.shadowPass()) r.render(pose, vc); };
    }

    private static void fail(String what, Throwable t) {
        if (!warned) LOGGER.warn("Zuckerwars: custom {} pipeline unavailable, using vanilla fallback", what, t);
        warned = true;
        disabled = true;
    }

    /** Additive glow strips (POSITION_TEX_COLOR; the vanilla fallback ignores the UVs). */
    public static RenderType energy() {
        if (customAllowed()) {
            try {
                build();
                if (IrisCompat.shaderPackActive() || usable(energyPipeline)) return energy; // under a pack: Iris program, see submit()
                fail("VFX", null);
            } catch (Throwable t) { fail("VFX", t); }
        }
        return RenderTypes.lightning();
    }

    public static RenderType portal() {
        if (customAllowed()) {
            try {
                build();
                if (IrisCompat.shaderPackActive() || usable(portalPipeline)) return portal; // under a pack: Iris program, see submit()
                fail("portal", null);
            } catch (Throwable t) { fail("portal", t); }
        }
        return RenderTypes.lightning();
    }

    /**
     * update4: SCU Beacon beam render type. GPU mode: our scu_beam pipeline (also under a shader pack when Iris took it and Iris
     * pipeline integration is on). Otherwise - Use Vanilla VFX, a failed pipeline, or a pack with integration off / not assigned -
     * the vanilla translucent beacon beam with our texture (white), never nothing. Both use the BLOCK vertex format.
     */
    public static RenderType scuBeam() {
        if (customAllowed()) {
            try {
                build();
                boolean pack = IrisCompat.shaderPackActive();
                if (pack ? irisDrawable(scuPipeline) : usable(scuPipeline)) return scuBeam;
                if (!pack) fail("SCU beam", null);
            } catch (Throwable t) { fail("SCU beam", t); }
        }
        return RenderTypes.beaconBeam(SCU_BEAM_TEXTURE, true);
    }

    public enum ScuTex { PORTAL, RETURN, WHITE, ZCU_CORE }

    /**
     * update5: SCU portal / return portal / white geometry on the scu_beam pipeline (Iris BEACON_BEAM). Same rules as scuBeam(): the
     * vanilla translucent beacon beam with the same texture when the custom pipeline may not be used, never nothing.
     */
    public static RenderType scu(ScuTex which) {
        Identifier tex = switch (which) { case PORTAL -> SCU_PORTAL_TEXTURE; case RETURN -> SCU_RETURN_TEXTURE; case WHITE -> SCU_WHITE_TEXTURE; case ZCU_CORE -> ZCU_CORE_TEXTURE; };
        if (customAllowed()) {
            try {
                build();
                boolean pack = IrisCompat.shaderPackActive();
                if (pack ? irisDrawable(scuPipeline) : usable(scuPipeline)) return switch (which) { case PORTAL -> scuPortal; case RETURN -> scuReturn; case WHITE -> scuWhite; case ZCU_CORE -> zcuCore; };
                if (!pack) fail("SCU portal", null);
            } catch (Throwable t) { fail("SCU portal", t); }
        }
        return RenderTypes.beaconBeam(tex, true);
    }

    public static boolean scuBeamCustom(RenderType t) { return t != null && t == scuBeam; }

    /** Boss texture at distance: entity_cutout with render-distance fog removed; vanilla entityCutout otherwise. */
    public static RenderType distantEntity(Identifier texture) {
        if (customAllowed()) {
            try {
                build();
                boolean pack = IrisCompat.shaderPackActive();
                if (pack ? irisDrawable(distantPipeline) : usable(distantPipeline)) {
                    return DISTANT.computeIfAbsent(texture, tex -> RenderType.create("zuckerwars_distant_entity",
                        RenderSetup.builder(distantPipeline).withTexture("Sampler0", tex).useLightmap().useOverlay().createRenderSetup()));
                }
                if (!pack) fail("distant entity", null);
            } catch (Throwable t) { fail("distant entity", t); }
        }
        return RenderTypes.entityCutout(texture);
    }

    /** Called on resource reload: a fixed shader file in a resource pack gets another chance. */
    public static void reset() {
        disabled = false;
        warned = false;
        validated = false;
    }

    private VfxRenderTypes() {}
}
