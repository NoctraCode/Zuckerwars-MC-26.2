package com.noctra.zuckerwars.client.dish;

import org.jspecify.annotations.Nullable;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedBlockGeoModel;
import com.geckolib.renderer.GeoBlockRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.block.dish.SatelliteDishBlockEntity;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** update6: GeckoLib renderer for the Satellite Dish (legs, mast, reflector, emitter above the core block) with the Zuckerwars glowmask. */
public class SatelliteDishRenderer extends GeoBlockRenderer<SatelliteDishBlockEntity, BlockEntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "satellite_dish");
    static final DataTicket<BlockPos> POS = DataTicket.create("zuckerwars_dish_pos", BlockPos.class);

    public SatelliteDishRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedBlockGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
    }

    @Override
    public void extractRenderState(SatelliteDishBlockEntity be, BlockEntityRenderState state, float pt, Vec3 cam, ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        super.extractRenderState(be, state, pt, cam, crumbling);
        state.addGeckolibData(POS, be.getBlockPos());
        try { DishClient.seen(be); } catch (Throwable ignored) {}
    }

    @Override
    public void adjustRenderPose(RenderPassInfo<BlockEntityRenderState> info) {
        super.adjustRenderPose(info);
        BlockPos pos = info.getGeckolibData(POS);
        if (pos != null) info.addBonePositionListener("emitter", (world, model, local) -> DishClient.emitter(pos, world));
    }

    @Override
    public AABB getRenderBoundingBox(SatelliteDishBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return new AABB(p.getX() - 2, p.getY(), p.getZ() - 2, p.getX() + 3, p.getY() + 6, p.getZ() + 3);
    }

    @Override
    public int getViewDistance() { return 128; }
}
