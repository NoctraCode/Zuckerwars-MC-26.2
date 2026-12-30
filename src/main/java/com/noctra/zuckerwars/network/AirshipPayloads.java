package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Network payloads for SCU Airship: Galleon (Update 12 navigation map, manual buttons, turret quick-open, grid sync).
 */
public final class AirshipPayloads {
    /** C2S: Open the H ship control menu when standing next to the wheel. */
    public record Control(int airshipId, boolean openMenu) implements CustomPacketPayload {
        public static final Type<Control> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_control"));
        public static final StreamCodec<FriendlyByteBuf, Control> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Control::airshipId,
            ByteBufCodecs.BOOL, Control::openMenu,
            Control::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** C2S: Set autopilot destination coordinates (from map click or custom X/Z confirm). */
    public record SetDestination(int airshipId, int destX, int destZ) implements CustomPacketPayload {
        public static final Type<SetDestination> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_set_dest"));
        public static final StreamCodec<FriendlyByteBuf, SetDestination> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SetDestination::airshipId,
            ByteBufCodecs.VAR_INT, SetDestination::destX,
            ByteBufCodecs.VAR_INT, SetDestination::destZ,
            SetDestination::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** C2S: Set autopilot min AGL and max altitude from navigation menu text boxes. */
    public record SetAltitudes(int airshipId, int minAgl, int maxAlt) implements CustomPacketPayload {
        public static final Type<SetAltitudes> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_set_alt"));
        public static final StreamCodec<FriendlyByteBuf, SetAltitudes> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SetAltitudes::airshipId,
            ByteBufCodecs.VAR_INT, SetAltitudes::minAgl,
            ByteBufCodecs.VAR_INT, SetAltitudes::maxAlt,
            SetAltitudes::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** C2S: On-screen mouse-held manual control buttons (NO keybinds). */
    public record ManualButton(int airshipId, boolean forward, boolean backward, boolean left, boolean right, boolean up, boolean down)
            implements CustomPacketPayload {
        public static final Type<ManualButton> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_manual_btn"));
        public static final StreamCodec<FriendlyByteBuf, ManualButton> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.airshipId);
                int mask = (p.forward ? 1 : 0) | (p.backward ? 2 : 0) | (p.left ? 4 : 0)
                    | (p.right ? 8 : 0) | (p.up ? 16 : 0) | (p.down ? 32 : 0);
                buf.writeByte(mask);
            },
            buf -> {
                int id = buf.readVarInt();
                int m = buf.readByte();
                return new ManualButton(id, (m & 1) != 0, (m & 2) != 0, (m & 4) != 0, (m & 8) != 0, (m & 16) != 0, (m & 32) != 0);
            });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** C2S: Easy left-click near a mounted airship turret to open its inventory menu. */
    public record OpenNearestTurret(int airshipId) implements CustomPacketPayload {
        public static final Type<OpenNearestTurret> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_open_turret"));
        public static final StreamCodec<FriendlyByteBuf, OpenNearestTurret> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OpenNearestTurret::airshipId,
            OpenNearestTurret::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** C2S: t56u shift + left-click into air (above a mounted turret) - server ray-checks and opens that turret's menu. */
    public record ShiftClickAbove(int unused) implements CustomPacketPayload {
        public static final Type<ShiftClickAbove> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_shift_click_above"));
        public static final StreamCodec<FriendlyByteBuf, ShiftClickAbove> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShiftClickAbove::unused,
            ShiftClickAbove::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void onShiftClickAbove(ShiftClickAbove p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp) || !sp.isShiftKeyDown()) return;
        for (AirshipEntity ship : sp.level().getEntitiesOfClass(AirshipEntity.class, sp.getBoundingBox().inflate(24.0))) {
            if (ship.tryOpenTurretAboveFor(sp)) return;
        }
    }

    /** S2C: Local terrain map grid around the airship for AirshipNavScreen. */
    public record NavMapData(int airshipId, int centerX, int centerZ, int step, int size, int[] colors) implements CustomPacketPayload {
        public static final Type<NavMapData> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_nav_map"));
        public static final StreamCodec<FriendlyByteBuf, NavMapData> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.airshipId);
                buf.writeVarInt(p.centerX);
                buf.writeVarInt(p.centerZ);
                buf.writeVarInt(p.step);
                buf.writeVarInt(p.size);
                buf.writeVarInt(p.colors.length);
                for (int c : p.colors) buf.writeInt(c);
            },
            buf -> {
                int id = buf.readVarInt();
                int cx = buf.readVarInt();
                int cz = buf.readVarInt();
                int step = buf.readVarInt();
                int size = buf.readVarInt();
                int len = Math.min(buf.readVarInt(), 64 * 64);
                int[] cols = new int[len];
                for (int i = 0; i < len; i++) cols[i] = buf.readInt();
                return new NavMapData(id, cx, cz, step, size, cols);
            });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** S2C: Placed block grid delta on airship. */
    public record GridDelta(int airshipId, BlockPos localPos, int stateId) implements CustomPacketPayload {
        public GridDelta(int airshipId, BlockPos localPos, BlockState state) {
            this(airshipId, localPos, Block.getId(state));
        }
        public static final Type<GridDelta> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_grid_delta"));
        public static final StreamCodec<FriendlyByteBuf, GridDelta> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GridDelta::airshipId,
            BlockPos.STREAM_CODEC, GridDelta::localPos,
            ByteBufCodecs.VAR_INT, GridDelta::stateId,
            GridDelta::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void onControl(Control p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        if (p.openMenu()) {
            AirshipEntity ship = AirshipEntity.findShipForMenu(sp);
            if (ship != null) ship.openControlMenu(sp);
        }
    }

    public static void onSetDestination(SetDestination p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        if (sp.level().getEntity(p.airshipId()) instanceof AirshipEntity ship && ship.canPlayerOperateNav(sp)) {
            ship.setDestination(p.destX(), p.destZ());
        }
    }

    public static void onSetAltitudes(SetAltitudes p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        if (sp.level().getEntity(p.airshipId()) instanceof AirshipEntity ship && ship.canPlayerOperateNav(sp)) {
            ship.setAutopilotMinAgl(p.minAgl());
            ship.setAutopilotMaxAlt(p.maxAlt());
        }
    }

    public static void onManualButton(ManualButton p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        if (sp.level().getEntity(p.airshipId()) instanceof AirshipEntity ship && ship.canPlayerOperateNav(sp)) {
            ship.applyManualButtons(p.forward(), p.backward(), p.left(), p.right(), p.up(), p.down());
        }
    }

    public static void onOpenNearestTurret(OpenNearestTurret p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        if (sp.level().getEntity(p.airshipId()) instanceof AirshipEntity ship && ship.isPlayerOnBoard(sp)) {
            Entity turret = ship.findNearestMountedTurret(sp.getEyePosition(), 4.5);
            if (turret instanceof MenuProvider mp) {
                sp.openMenu(mp, buf -> {
                    buf.writeBoolean(false);
                    buf.writeBlockPos(BlockPos.ZERO);
                    buf.writeInt(turret.getId());
                });
            }
        }
    }

    private AirshipPayloads() {}
}
