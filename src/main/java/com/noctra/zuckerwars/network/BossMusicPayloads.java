package com.noctra.zuckerwars.network;

import java.util.UUID;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server -> client boss music payloads, keyed by boss UUID (AI_DESIGN §13.4). */
public final class BossMusicPayloads {
    public static final byte REASON_DEATH = 0, REASON_RESET = 1, REASON_UNLOAD = 2, REASON_LEFT_RADIUS = 3;

    public record Start(UUID bossId, Identifier dimension, double x, double y, double z, int elapsedTicks, byte trackId) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "boss_music_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Start::bossId,
            Identifier.STREAM_CODEC, Start::dimension,
            ByteBufCodecs.DOUBLE, Start::x,
            ByteBufCodecs.DOUBLE, Start::y,
            ByteBufCodecs.DOUBLE, Start::z,
            ByteBufCodecs.VAR_INT, Start::elapsedTicks,
            ByteBufCodecs.BYTE, Start::trackId,
            Start::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Pos(UUID bossId, double x, double y, double z, int elapsedTicks) implements CustomPacketPayload {
        public static final Type<Pos> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "boss_music_pos"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Pos> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Pos::bossId,
            ByteBufCodecs.DOUBLE, Pos::x,
            ByteBufCodecs.DOUBLE, Pos::y,
            ByteBufCodecs.DOUBLE, Pos::z,
            ByteBufCodecs.VAR_INT, Pos::elapsedTicks,
            Pos::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Stop(UUID bossId, byte reason, short fadeTicks) implements CustomPacketPayload {
        public static final Type<Stop> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "boss_music_stop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stop> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Stop::bossId,
            ByteBufCodecs.BYTE, Stop::reason,
            ByteBufCodecs.SHORT, Stop::fadeTicks,
            Stop::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private BossMusicPayloads() {}
}
