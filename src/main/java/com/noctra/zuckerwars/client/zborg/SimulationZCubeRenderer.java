package com.noctra.zuckerwars.client.zborg;

import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;
import com.noctra.zuckerwars.simulation.SimulationZCube;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** update7: the empty Z cube uses the Grand Admiral summon cube model. */
public class SimulationZCubeRenderer extends GeoEntityRenderer<SimulationZCube, EntityRenderState> {
    public SimulationZCubeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(com.noctra.zuckerwars.client.admiral.ZuckerborgCubeRenderer.ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
    }
}
