package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.block.turret.AiSentryCannonBlockEntity;
import com.noctra.zuckerwars.block.turret.HighVoltageSentryBlockEntity;
import com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity;
import com.noctra.zuckerwars.block.turret.SentryTurretMenu;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipMountableTurret;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S payloads for sentry turret / cannon firing mode and mounted airship 30-degree rotation. */
public final class TurretPayloads {
    public record ToggleMode(int containerId) implements CustomPacketPayload {
        public static final Type<ToggleMode> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "sentry_toggle_mode"));
        public static final StreamCodec<FriendlyByteBuf, ToggleMode> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ToggleMode::containerId, ToggleMode::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** t55u: Rotate a mounted airship turret's fixed outward facing by -30 or +30 degrees (clamped outward). */
    public record RotateMounted(int containerId, int direction) implements CustomPacketPayload {
        public static final Type<RotateMounted> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "sentry_rotate_mounted"));
        public static final StreamCodec<FriendlyByteBuf, RotateMounted> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RotateMounted::containerId,
            ByteBufCodecs.VAR_INT, RotateMounted::direction,
            RotateMounted::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** t56u: "Remove Turret" button in a mounted turret's inventory menu: drops the turret in place and frees the hardpoint. */
    public record RemoveMounted(int containerId) implements CustomPacketPayload {
        public static final Type<RemoveMounted> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "sentry_remove_mounted"));
        public static final StreamCodec<FriendlyByteBuf, RemoveMounted> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RemoveMounted::containerId, RemoveMounted::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void onRemoveMounted(RemoveMounted p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof SentryTurretMenu m
                && m.containerId == p.containerId() && m.stillValid(sp) && m.blockPos == null) {
            var ent = sp.level().getEntity(m.entityId);
            boolean removed = false;
            if (ent instanceof PortableSentryTurret s && s.getMountedAirshipId() != null) removed = s.removeFromAirshipDropInPlace(sp.level());
            else if (ent instanceof HighVoltageSentryTurret hv && hv.getMountedAirshipId() != null) removed = hv.removeFromAirshipDropInPlace(sp.level());
            else if (ent instanceof AiSentryCannon c && c.getMountedAirshipId() != null) removed = c.removeFromAirshipDropInPlace(sp.level());
            if (removed) sp.closeContainer();
        }
    }

    public static void onToggleMode(ToggleMode p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof SentryTurretMenu m
                && m.containerId == p.containerId() && m.stillValid(sp)) {
            if (m.blockPos != null) {
                var be = sp.level().getBlockEntity(m.blockPos);
                if (be instanceof PortableSentryBlockEntity pbe && pbe.isOwner(sp)) {
                    pbe.toggleFiringMode();
                    m.broadcastChanges();
                } else if (be instanceof HighVoltageSentryBlockEntity hvbe && hvbe.isOwner(sp)) {
                    hvbe.cycleFiringMode();
                    m.broadcastChanges();
                } else if (be instanceof AiSentryCannonBlockEntity cbe && cbe.isOwner(sp)) {
                    cbe.cycleFiringMode();
                    m.broadcastChanges();
                }
            } else {
                var ent = sp.level().getEntity(m.entityId);
                if (ent instanceof PortableSentryTurret sentry && (sentry.getMountedAirshipId() != null || sentry.isOwner(sp))) {
                    sentry.toggleFiringMode();
                    m.broadcastChanges();
                } else if (ent instanceof HighVoltageSentryTurret hvSentry && (hvSentry.getMountedAirshipId() != null || hvSentry.isOwner(sp))) {
                    hvSentry.cycleFiringMode();
                    m.broadcastChanges();
                } else if (ent instanceof AiSentryCannon cannon && (cannon.getMountedAirshipId() != null || cannon.isOwner(sp))) {
                    cannon.cycleFiringMode();
                    m.broadcastChanges();
                }
            }
        }
    }

    public static void onRotateMounted(RotateMounted p, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof SentryTurretMenu m
                && m.containerId == p.containerId() && m.stillValid(sp) && m.blockPos == null) {
            var ent = sp.level().getEntity(m.entityId);
            if (ent instanceof AirshipMountableTurret mt && mt.getMountedAirshipId() != null) {
                float step = (float) ZuckerwarsConfig.airshipTurretRotateStepDeg();
                mt.rotateMountYawBy(p.direction() < 0 ? -step : step);
                m.broadcastChanges();
            }
        }
    }

    private TurretPayloads() {}
}
