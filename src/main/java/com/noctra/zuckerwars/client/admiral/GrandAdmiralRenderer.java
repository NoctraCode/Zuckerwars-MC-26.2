package com.noctra.zuckerwars.client.admiral;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.vfx.VfxManager;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralAnim;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgGrandAdmiral;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** GeckoLib renderer: geckolib/models|animations/entity/zuckerborg_grand_admiral.*, textures/entity/zuckerborg_grand_admiral(_glowmask).png. */
public class GrandAdmiralRenderer extends GeoEntityRenderer<ZuckerborgGrandAdmiral, LivingEntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zuckerborg_grand_admiral");
    static final DataTicket<Integer> ENTITY_ID = DataTicket.create("zuckerwars_admiral_entity_id", Integer.class);
    static final String[] LOCATORS = {"aura_center", "eye_left", "eye_right", "fist_left", "fist_right", "foot_left", "foot_right",
        "ground_impact", "laser_muzzle_left", "laser_muzzle_right", "trail_origin"};
    /** update2 VFX anchor bones (thrusters sit at the cape; VfxManager offsets them backwards). */
    static final String[] VFX_BONES = {"vfx_hand_right", "vfx_hand_left", "vfx_foot_right", "vfx_foot_left",
        "vfx_back_thruster_right", "vfx_back_thruster_left", "vfx_chest_core"};

    public GrandAdmiralRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
        this.shadowRadius = 1.2f;
    }

    @Override
    public void addRenderData(ZuckerborgGrandAdmiral boss, Void relatedObject, LivingEntityRenderState state, float partialTick) {
        super.addRenderData(boss, relatedObject, state, partialTick);
        boolean distant = boss.isDistantProxy();
        state.addGeckolibData(AdmiralAnim.STATE, boss.syncedState().ordinal());
        state.addGeckolibData(AdmiralAnim.PHASE, boss.syncedPhase());
        state.addGeckolibData(AdmiralAnim.FLYING, boss.syncedFlying());
        state.addGeckolibData(AdmiralAnim.TURN, boss.syncedTurn());
        state.addGeckolibData(AdmiralAnim.STRAFE, boss.syncedStrafe());
        float horizSpeed = Math.max((float) boss.getDeltaMovement().horizontalDistance(), (float) Math.hypot(boss.getX() - boss.xOld, boss.getZ() - boss.zOld));
        state.addGeckolibData(AdmiralAnim.SPEED, horizSpeed);
        state.addGeckolibData(AdmiralAnim.HEIGHT_ABOVE_GROUND, boss.computeHeightAboveGround());
        state.addGeckolibData(AdmiralAnim.DISTANT, distant);
        state.addGeckolibData(AdmiralAnim.ATTACK_SPEED, boss.syncedAttackSpeed());
        state.addGeckolibData(ENTITY_ID, boss.getId());
        if (!distant) VfxManager.seen(boss);
    }

    @Override
    public RenderType getRenderType(LivingEntityRenderState state, Identifier texture) {
        if (Boolean.TRUE.equals(state.getOrDefaultGeckolibData(AdmiralAnim.DISTANT, false))) return VfxRenderTypes.distantEntity(texture);
        return super.getRenderType(state, texture);
    }

    @Override
    public void adjustRenderPose(RenderPassInfo<LivingEntityRenderState> info) {
        super.adjustRenderPose(info);
        Integer id = info.getGeckolibData(ENTITY_ID);
        if (id == null || Boolean.TRUE.equals(info.getGeckolibData(AdmiralAnim.DISTANT))) return;
        for (String loc : LOCATORS) {
            info.addLocatorPositionListener(loc, (world, model, local) -> { if (world != null) LocatorCache.put(id, loc, world); });
        }
        for (String bone : VFX_BONES) {
            info.addBonePositionListener(bone, (world, model, local) -> { if (world != null) LocatorCache.put(id, bone, world); });
        }
    }
}
