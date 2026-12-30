package com.noctra.zuckerwars.client.turret;

import com.noctra.zuckerwars.entity.turret.TurretLightningArrow;

import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.resources.Identifier;

/** update8: Renders TurretLightningArrow; its blue lightning VFX aura is drawn via Iris-hooked VfxRenderTypes in TurretVfxClient. */
public class TurretLightningArrowRenderer extends ArrowRenderer<TurretLightningArrow, ArrowRenderState> {
    private static final Identifier ARROW_TEX = Identifier.withDefaultNamespace("textures/entity/projectiles/arrow.png");

    public TurretLightningArrowRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override
    public ArrowRenderState createRenderState() { return new ArrowRenderState(); }

    @Override
    protected Identifier getTextureLocation(ArrowRenderState state) { return ARROW_TEX; }
}
