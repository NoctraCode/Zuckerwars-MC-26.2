package com.noctra.zuckerwars.client.admiral;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

/** update3: GeckoLib renderer for the Zuckerborg Cube (emissive glowmask for the Z) plus the GPU aura via {@link VfxManager}. */
public class ZuckerborgCubeRenderer extends GeoEntityRenderer<ZuckerborgCube, EntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zuckerborg_cube");
    static final DataTicket<Integer> ENTITY_ID = DataTicket.create("zuckerwars_cube_entity_id", Integer.class);
    /** Empty VFX bones of the update3 cube (world positions go to LocatorCache for the aura / shatter VFX). */
    public static final String[] VFX_BONES = {"vfx_core", "vfx_impact", "vfx_face_north", "vfx_face_east", "vfx_face_south", "vfx_face_west", "vfx_face_up", "vfx_face_down"};
    static final DataTicket<Integer> STAGE = DataTicket.create("zuckerwars_cube_stage", Integer.class);

    public ZuckerborgCubeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
        this.shadowRadius = 2.5f;
    }

    @Override
    public void addRenderData(ZuckerborgCube cube, Void relatedObject, EntityRenderState state, float partialTick) {
        super.addRenderData(cube, relatedObject, state, partialTick);
        state.addGeckolibData(STAGE, cube.stage());
        state.addGeckolibData(ENTITY_ID, cube.getId());
        try {
            VfxManager.seenCube(cube.getId(), cube.getPosition(partialTick).add(0, ZuckerborgCube.SIZE / 2, 0), ZuckerborgCube.SIZE / 2, cube.stage());
        } catch (Throwable ignored) {}
    }

    @Override
    public void adjustRenderPose(com.geckolib.renderer.base.RenderPassInfo<EntityRenderState> info) {
        super.adjustRenderPose(info);
        Integer id = info.getGeckolibData(ENTITY_ID);
        if (id == null) return;
        for (String bone : VFX_BONES)
            info.addBonePositionListener(bone, (world, model, local) -> { if (world != null) LocatorCache.put(id, bone, world); });
    }
}
