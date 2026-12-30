package com.noctra.zuckerwars.client.scu;

import org.joml.Matrix4fc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.CustomSkyboxRenderer;

/**
 * update8: Simulation sky (NeoForge custom skybox zuckerwars:simulation).
 * Custom dark space-themed sky that responds to day/night: noticeably brighter cosmic indigo-blue in the day
 * and deeper space with dense bright stars at night. Animated galaxies, nebulas, blue electric circuit sky dome,
 * and glitchy chromatic-aberration clouds are rendered via Iris-hooked VfxRenderTypes in {@link SimulationSkyVfx}.
 */
public final class SimulationSkyRenderer implements CustomSkyboxRenderer {
    private static volatile float lastDayFactor = 0.5f;

    @Override
    public boolean renderSky(LevelRenderState levelRenderState, SkyRenderState sky, Matrix4fc modelViewMatrix, Runnable setupFog) {
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
        // 0..1 day factor: 1.0 at noon (sunAngle ~0), 0.0 at midnight (sunAngle ~PI)
        float day = Mth.clamp((float) (0.5 + 0.5 * Math.cos(sky.sunAngle)), 0f, 1f);
        lastDayFactor = day;
        float a = (float) (0.5 + 0.5 * Math.sin(t * 0.05));
        float b = (float) (0.5 + 0.5 * Math.sin(t * 0.031 + 1.7));

        // Deep space at night vs visibly brighter cosmic electric-blue/indigo during the day
        int r = (int) Mth.lerp(day, Mth.lerp(a, 2, 8), Mth.lerp(a, 26, 46));
        int g = (int) Mth.lerp(day, Mth.lerp(b, 4, 12), Mth.lerp(b, 52, 82));
        int bl = (int) Mth.lerp(day, Mth.lerp(a * 0.5f + b * 0.5f, 16, 30), Mth.lerp(a * 0.5f + b * 0.5f, 128, 178));

        sky.skyColor = ARGB.color(255, r, g, bl);
        sky.shouldRenderDarkDisc = false;
        sky.rainBrightness = 0.0F;
        // More stars at night (1.0), fewer/softer in the day (0.35)
        sky.starBrightness = Mth.lerp(day, 1.0F, 0.35F);
        sky.sunriseAndSunsetColor = 0;
        sky.starAngle = (float) ((t * 0.0025) % 1.0);
        return false;
    }

    /** 0.0 = midnight, 1.0 = noon, updated live from SkyRenderState.sunAngle. */
    public static float dayFactor(Minecraft mc) {
        return lastDayFactor;
    }
}
