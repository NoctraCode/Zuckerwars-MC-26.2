package com.noctra.zuckerwars.client.zborg;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * update7: paints a Zuckerborg mob with its pale-blue circuit retexture. The vanilla renderer is reused as-is; this
 * layer redraws the same model (slightly inflated) with the derived texture at
 * zuckerwars:textures/entity/zborg/&lt;vanilla path&gt;, then adds a pulsing light-blue circuit glow.
 */
public class ZborgSkinLayer<S extends LivingEntityRenderState, M extends EntityModel<? super S>> extends RenderLayer<S, M> {
    static final Map<Class<?>, Method> TEX = new ConcurrentHashMap<>();
    static final Map<Identifier, Identifier> MAP = new ConcurrentHashMap<>();
    static final Map<Identifier, Identifier> GLOW_MAP = new ConcurrentHashMap<>();
    final LivingEntityRenderer<?, S, M> owner;
    /** second model copy, inflated so it covers the vanilla skin */
    M shell;

    public ZborgSkinLayer(LivingEntityRenderer<?, S, M> owner) {
        super(owner);
        this.owner = owner;
    }

    @SuppressWarnings("unchecked")
    Identifier vanillaTexture(S state) {
        try {
            Method m = TEX.computeIfAbsent(owner.getClass(), c -> {
                for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                    for (Method mm : k.getDeclaredMethods()) {
                        if (mm.getName().equals("getTextureLocation") && mm.getParameterCount() == 1 && mm.getReturnType() == Identifier.class) {
                            mm.setAccessible(true);
                            return mm;
                        }
                    }
                }
                return null;
            });
            if (m == null) return null;
            return (Identifier) m.invoke(owner, state);
        } catch (Throwable t) {
            return null;
        }
    }

    public static Identifier remapGlow(Identifier v) {
        return GLOW_MAP.computeIfAbsent(v, id -> {
            Identifier base = remap(id);
            String p = base.getPath();
            if (p.endsWith(".png")) return Identifier.fromNamespaceAndPath(base.getNamespace(), p.substring(0, p.length() - 4) + "_glow.png");
            return base;
        });
    }

    public static Identifier remap(Identifier v) {
        return MAP.computeIfAbsent(v, id -> {
            String p = id.getPath();
            if (!id.getNamespace().equals("minecraft") || !p.startsWith("textures/entity/")) return id;
            return Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "textures/entity/zborg/" + p.substring("textures/entity/".length()));
        });
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
        if (state.isInvisible) return;
        Identifier v = vanillaTexture(state);
        if (v == null) return;
        boolean alreadyRemapped = v.getNamespace().equals(Zuckerwars.MODID) && v.getPath().startsWith("textures/entity/zborg/");
        Identifier tex = alreadyRemapped ? v : remap(v);
        Identifier glowTex = remapGlow(v);
        M model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
        ps.pushPose();
        if (!alreadyRemapped) {
            ps.scale(1.004f, 1.004f, 1.004f);
            collector.order(1).submitModel(model, state, ps, RenderTypes.entityCutout(tex), light, overlay, -1, null, state.outlineColor, null);
        } else {
            ps.scale(1.002f, 1.002f, 1.002f);
        }
        // update8: crisp emissive glowmask for glowing light-blue circuits and glowing blue eyes (Iris-compatible via RenderTypes.eyes)
        float t = state.ageInTicks;
        float pulse = 0.72f + 0.28f * (float) Math.sin(t * 0.18f);
        int a = (int) (pulse * 255);
        int col = (a << 24) | ((int) (145 * pulse) << 16) | ((int) (235 * pulse) << 8) | (int) (255 * pulse);
        collector.order(2).submitModel(model, state, ps, RenderTypes.eyes(glowTex), 0xF000F0, OverlayTexture.NO_OVERLAY, col, null, state.outlineColor, null);
        ps.popPose();
    }
}
