package com.noctra.zuckerwars.client.dish;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.admiral.ZuckerGlowLayer;
import com.noctra.zuckerwars.entity.satellite.SatelliteCrash;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

/** update6: GeckoLib renderer for the falling satellite: nose-down dive pitch with a slow roll; hidden once the shatter clip is done. */
public class SatelliteCrashRenderer extends GeoEntityRenderer<SatelliteCrash, EntityRenderState> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "satellite");
    static final DataTicket<Float> PITCH = DataTicket.create("zuckerwars_sat_pitch", Float.class);
    static final DataTicket<Integer> PHASE = DataTicket.create("zuckerwars_sat_phase", Integer.class);
    static final DataTicket<net.minecraft.world.phys.Vec3> OFFSET = DataTicket.create("zuckerwars_sat_offset", net.minecraft.world.phys.Vec3.class);
    static final DataTicket<Integer> PHASE_TICKS = DataTicket.create("zuckerwars_sat_phase_ticks", Integer.class);

    public SatelliteCrashRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ID));
        withRenderLayer(new ZuckerGlowLayer<>(this));
        this.shadowRadius = 0f;
    }

    @Override
    protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(SatelliteCrash s) { var off = s.visualOffset(0);
        return s.getBoundingBox().move(off).minmax(s.getBoundingBox()).inflate(10, 6, 10);
    }

    @Override
    public void addRenderData(SatelliteCrash s, Void relatedObject, EntityRenderState state, float pt) {
        super.addRenderData(s, relatedObject, state, pt);
        state.addGeckolibData(PITCH, s.divePitch());
        state.addGeckolibData(PHASE, s.phase());
        state.addGeckolibData(PHASE_TICKS, s.clientPhaseTicks);
        state.addGeckolibData(OFFSET, s.visualOffset(pt));
    }

    @Override
    protected void applyRotations(RenderPassInfo<EntityRenderState> info, PoseStack ps, float nativeScale) {
        var off = info.getOrDefaultGeckolibData(OFFSET, net.minecraft.world.phys.Vec3.ZERO);
        ps.translate(off.x, off.y, off.z); // world-aligned: before the yaw rotation
        super.applyRotations(info, ps, nativeScale);
        EntityRenderState st = info.renderState();
        int phase = info.getOrDefaultGeckolibData(PHASE, 0);
        if (phase == SatelliteCrash.FALL) {
            float pitch = info.getOrDefaultGeckolibData(PITCH, 30f);
            ps.translate(0, 1.5f, 0);
            ps.mulPose(Axis.XP.rotationDegrees(pitch * 0.6f));
            ps.mulPose(Axis.ZP.rotationDegrees(st.ageInTicks * 1.5f));
            ps.translate(0, -1.5f, 0);
        } else if (info.getOrDefaultGeckolibData(PHASE_TICKS, 0) > SatelliteCrash.SHATTER_TICKS + 4) {
            ps.scale(0.0001f, 0.0001f, 0.0001f);
        }
    }
}
