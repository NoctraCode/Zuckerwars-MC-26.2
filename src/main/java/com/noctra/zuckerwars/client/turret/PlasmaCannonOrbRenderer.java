package com.noctra.zuckerwars.client.turret;

import com.noctra.zuckerwars.entity.turret.PlasmaCannonOrb;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** update11 Step 2: EntityRenderer for PlasmaCannonOrb (Iris-hooked GPU plasma lightning VFX rendered in PlasmaCannonVfxClient). */
public class PlasmaCannonOrbRenderer extends EntityRenderer<PlasmaCannonOrb, EntityRenderState> {
    public PlasmaCannonOrbRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }
}
