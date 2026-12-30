package com.noctra.zuckerwars.client.monster;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;

/**
 * update6 M0N5T3R monochrome as a GUI picture-in-picture. 26.2 extracts the GUI before the level renders, so the world frame can only
 * be read when the GUI is drawn: {@link Renderer#prepare} runs inside GuiRenderer.render (after the level, post effects and any shader
 * pack's final pass), copies the main colour target into its own texture and adds two kinds of blits to the GUI layer the state was
 * submitted in: a full-screen grayscale pass (alpha = amount) and colour patches over visible entities. Both use GUI pipelines
 * (zuckerwars:pipeline/m0n5t3r_mono[_patch]) that run at GUI time, outside any shader pack's world passes, so Iris needs no
 * assignment for them (it does not handle GUI pipelines). Any failure turns the pass off for the session; nothing else changes.
 */
public final class MonoPip {
    /** Patch: centre and half size in texture uv (0..1, v up = texture space). */
    public record Patch(float cu, float cv, float hu, float hv) {}

    public record State(int x0, int y0, int x1, int y1, float amount, List<Patch> patches) implements PictureInPictureRenderState {
        @Override public float scale() { return 1f; }
        @Override public @Nullable ScreenRectangle scissorArea() { return null; }
        @Override public @Nullable ScreenRectangle bounds() { return new ScreenRectangle(x0, y0, x1 - x0, y1 - y0); }
    }

    static RenderPipeline gray, patch;
    static boolean failed;

    static Identifier id(String p) { return Identifier.fromNamespaceAndPath(Zuckerwars.MODID, p); }

    static void build() {
        if (gray != null) return;
        gray = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET).withLocation(id("pipeline/m0n5t3r_mono"))
            .withFragmentShader(id("core/m0n5t3r_mono")).build();
        patch = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET).withLocation(id("pipeline/m0n5t3r_mono_patch"))
            .withFragmentShader(id("core/m0n5t3r_mono")).withShaderDefine("PATCH").build();
    }

    public static boolean usable() { return !failed; }

    public static final class Renderer extends PictureInPictureRenderer<State> {
        GpuTexture copy;
        GpuTextureView view;

        @Override
        public void prepare(State st, GuiRenderState gui, FeatureRenderDispatcher features, int guiScale) {
            if (failed) return;
            try {
                build();
                RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
                GpuTexture src = main.getColorTexture();
                if (src == null) return;
                int w = src.getWidth(0), h = src.getHeight(0);
                GpuDevice dev = RenderSystem.getDevice();
                if (copy == null || copy.getWidth(0) != w || copy.getHeight(0) != h || copy.getFormat() != src.getFormat()) {
                    release();
                    copy = dev.createTexture(() -> "zuckerwars m0n5t3r frame copy", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, src.getFormat(), w, h, 1, 1);
                    view = dev.createTextureView(copy);
                }
                dev.createCommandEncoder().copyTextureToTexture(src, copy, 0, 0, 0, 0, 0, w, h);
                TextureSetup tex = TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                int a = Math.max(0, Math.min(255, (int) (st.amount() * 255)));
                gui.addBlitToCurrentLayer(new BlitRenderState(gray, tex, st.pose(), st.x0(), st.y0(), st.x1(), st.y1(), 0f, 1f, 1f, 0f,
                    (a << 24) | 0xFFFFFF, null, null));
                float sw = st.x1() - st.x0(), sh = st.y1() - st.y0();
                for (Patch p : st.patches()) {
                    // screen rect of the patch (gui units); texture v runs bottom-up
                    float gx0 = (p.cu() - p.hu()) * sw, gx1 = (p.cu() + p.hu()) * sw;
                    float gy0 = (1f - (p.cv() + p.hv())) * sh, gy1 = (1f - (p.cv() - p.hv())) * sh;
                    int x0 = Math.max(st.x0(), (int) Math.floor(gx0)), x1 = Math.min(st.x1(), (int) Math.ceil(gx1));
                    int y0 = Math.max(st.y0(), (int) Math.floor(gy0)), y1 = Math.min(st.y1(), (int) Math.ceil(gy1));
                    if (x1 <= x0 || y1 <= y0) continue;
                    float u0 = x0 / sw, u1 = x1 / sw, v0 = 1f - y0 / sh, v1 = 1f - y1 / sh;
                    int col = (b(p.cu()) << 16) | (b(p.cv()) << 8) | b(p.hu() * 2f) | (b(p.hv() * 2f) << 24);
                    // ARGB: A = hv*2, R = cu, G = cv, B = hu*2  ->  shader reads rg = centre, ba = (hu*2, hv*2)
                    gui.addBlitToCurrentLayer(new BlitRenderState(patch, tex, st.pose(), x0, y0, x1, y1, u0, u1, v0, v1, col, null, null));
                }
            } catch (Throwable t) {
                failed = true;
                LogUtils.getLogger().warn("[Zuckerwars] M0N5T3R monochrome pass unavailable; turned off for this session", t);
            }
        }

        static int b(float f) { return Math.max(0, Math.min(255, Math.round(f * 255f))); }

        void release() {
            if (view != null) view.close();
            if (copy != null) copy.close();
            view = null;
            copy = null;
        }

        @Override public void close() { release(); super.close(); }

        @Override public Class<State> getRenderStateClass() { return State.class; }

        @Override protected void renderToTexture(State st, PoseStack poseStack, SubmitNodeCollector c) {}

        @Override protected String getTextureLabel() { return "zuckerwars_m0n5t3r_mono"; }
    }

    private MonoPip() {}
}
