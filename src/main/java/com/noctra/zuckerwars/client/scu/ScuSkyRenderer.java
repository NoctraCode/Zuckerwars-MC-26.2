package com.noctra.zuckerwars.client.scu;

import org.joml.Matrix4fc;

import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.neoforged.neoforge.client.CustomSkyboxRenderer;

/**
 * update5: SCU dimension sky (NeoForge custom skybox zuckerwars:scu, set by the dimension type's neoforge:custom_skybox attribute).
 * It keeps the vanilla Overworld sky but switches off the dark "below the horizon" disc, so the void under the islands shows the
 * sky (blue by day, stars at night) instead of black. Returns false: vanilla draws everything else.
 */
public final class ScuSkyRenderer implements CustomSkyboxRenderer {
    @Override
    public boolean renderSky(LevelRenderState levelRenderState, SkyRenderState skyRenderState, Matrix4fc modelViewMatrix, Runnable setupFog) {
        skyRenderState.shouldRenderDarkDisc = false;
        return false;
    }
}
