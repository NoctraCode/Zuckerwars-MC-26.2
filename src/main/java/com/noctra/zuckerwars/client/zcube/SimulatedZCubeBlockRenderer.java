package com.noctra.zuckerwars.client.zcube;

import com.geckolib.model.DefaultedBlockGeoModel;
import com.geckolib.renderer.GeoBlockRenderer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlockEntity;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * update9 (Step 7): GeckoLib 5 block entity renderer for the 3x3 rotating Simulated Z Cube
 * with Iris-safe ZuckerGlowLayer.
 */
public class SimulatedZCubeBlockRenderer extends GeoBlockRenderer<SimulatedZCubeBlockEntity, BlockEntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "simulated_z_cube");

    public SimulatedZCubeBlockRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedBlockGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
    }

    @Override
    public AABB getRenderBoundingBox(SimulatedZCubeBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return new AABB(p.getX() - 2, p.getY() - 1, p.getZ() - 2, p.getX() + 3, p.getY() + 4, p.getZ() + 3);
    }

    @Override
    public int getViewDistance() { return 128; }
}
