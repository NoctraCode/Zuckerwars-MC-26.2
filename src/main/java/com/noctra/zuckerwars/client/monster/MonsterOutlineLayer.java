package com.noctra.zuckerwars.client.monster;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noctra.zuckerwars.config.ZuckerwarsClientConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * update6: chromatic outline around a player on a M0N5T3R rush (everyone sees it, display toggle m0n5t3r_outline). Two inflated copies
 * of the player model drawn with vanilla's energy-swirl render type (the charged-creeper look, which shader packs handle natively):
 * a red one shifted one way and a cyan one shifted the other, flickering slightly, fading in over the intro and out at the end.
 */
public class MonsterOutlineLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    static final Identifier SWIRL = Identifier.withDefaultNamespace("textures/entity/creeper/creeper_armor.png");
    final PlayerModel outer;

    public MonsterOutlineLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, boolean slim) {
        super(parent);
        outer = new PlayerModel(LayerDefinition.create(PlayerModel.createMesh(new CubeDeformation(0.58f), slim), 64, 64).bakeRoot(), slim);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible || !ZuckerwarsClientConfig.monsterOutline() || !MonsterClient.any()) return;
        float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float k = MonsterClient.strength(state.id, pt);
        if (k <= 0.02f) return;
        float t = state.ageInTicks;
        // update8: crisp chromatic aberration glitch outline replacing the old ring FX (periodic 2s glitch burst + constant RGB fringe)
        boolean burst = ((int) t % 40) < 6;
        float h = (float) MonsterClient.hash((long) (t / 2) * 13 + state.id);
        float jitter = burst ? (0.095f + 0.055f * h) : (h < 0.30f ? 0.068f : 0.042f);
        float yJit = burst ? (h - 0.5f) * 0.05f : 0.012f;
        int a = (int) (255 * Math.min(1f, k * (burst ? 1.15f : 0.95f)));
        draw(poseStack, collector, state, jitter, yJit, (a << 24) | 0xFF2848, t, 0.0f);
        draw(poseStack, collector, state, -jitter, -yJit, (a << 24) | 0x28E8FF, t, 0.37f);
        if (burst) draw(poseStack, collector, state, 0f, yJit * 1.4f, ((int) (a * 0.65f) << 24) | 0xC050FF, t, 0.71f);
    }

    void draw(PoseStack ps, SubmitNodeCollector collector, AvatarRenderState state, float dx, float dy, int color, float t, float uo) {
        ps.pushPose();
        ps.translate(dx, dy, 0);
        collector.order(2).submitModel(outer, state, ps, RenderTypes.energySwirl(SWIRL, (t * 0.02f + uo) % 1f, (t * 0.013f) % 1f),
            0xF000F0, OverlayTexture.NO_OVERLAY, scale(color), null, state.outlineColor, null);
        ps.popPose();
    }

    /** energy_swirl is additive: scale the colour by the alpha instead (alpha kept for packs that use it). */
    static int scale(int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255f;
        int r = (int) (((argb >> 16) & 0xFF) * a), g = (int) (((argb >> 8) & 0xFF) * a), b = (int) ((argb & 0xFF) * a);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}
