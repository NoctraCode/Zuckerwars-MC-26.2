package com.noctra.zuckerwars.client.admiral;

import java.util.HashMap;
import java.util.Map;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.constant.DataTickets;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.geckolib.util.RenderUtil;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Glowmask layer for all zuckerwars GeckoLib entities (replaces GeckoLib's glow layer, which is not used anywhere). Decided per
 * frame: while an Iris shader pack is active (or Iris cannot be asked) the glow uses vanilla {@link RenderTypes#eyes}, which shader
 * packs handle; GeckoLib's emissive pipeline (geckolib:pipeline/emissive, unknown to Iris: "Missing program" + GL 1282) is never
 * used then. Without a pack GeckoLib's high-quality emissive render type is used.
 */
public class ZuckerGlowLayer<T extends GeoAnimatable, O, R extends GeoRenderState> extends GeoRenderLayer<T, O, R> {
    private static final int FULL_BRIGHT = 15728640;
    private final Map<Identifier, Identifier> glowmasks = new HashMap<>();

    public ZuckerGlowLayer(GeoRenderer<T, O, R> renderer) { super(renderer); }

    @Override
    protected Identifier getTextureResource(R renderState) {
        return glowmasks.computeIfAbsent(renderer.getTextureLocation(renderState), RenderUtil::getEmissiveResource);
    }

    protected @Nullable RenderType glowType(R renderState) {
        Identifier tex = getTextureResource(renderState);
        boolean outline = false;
        if (renderState instanceof EntityRenderState es) {
            if (es.isInvisible) {
                if (!renderState.getOrDefaultGeckolibData(DataTickets.INVISIBLE_TO_PLAYER, false)) return RenderTypes.entityTranslucentCullItemTarget(tex);
                return es.appearsGlowing() ? RenderTypes.outline(tex) : null;
            }
            outline = es.appearsGlowing();
        }
        if (VfxRenderTypes.vanillaGlow()) return RenderTypes.eyes(tex);
        return com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer.EmissiveRenderType.getRenderType(tex, outline, false, false);
    }

    @Override
    public void submitRenderTask(RenderPassInfo<R> info, SubmitNodeCollector tasks) {
        if (!info.willRender()) return;
        RenderType type;
        try { type = glowType(info.renderState()); } catch (Throwable t) { return; }
        if (type == null) return;
        int light = info.packedLight();
        info.renderState().addGeckolibData(DataTickets.PACKED_LIGHT, FULL_BRIGHT);
        try {
            renderer.submitRenderTasks(info, tasks.order(1), type);
        } finally {
            info.renderState().addGeckolibData(DataTickets.PACKED_LIGHT, light);
        }
    }
}
