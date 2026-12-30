package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** update6 M0N5T3R rush sync (server -> the drinker and every client tracking them): display only. */
public final class MonsterPayloads {
    static Identifier id(String p) { return Identifier.fromNamespaceAndPath(Zuckerwars.MODID, p); }

    /** entityId is on a rush of total ticks, elapsed ticks in, with an intro of intro ticks. */
    public record State(int entityId, int total, int elapsed, int intro) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(id("m0n5t3r_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, State::entityId, ByteBufCodecs.VAR_INT, State::total, ByteBufCodecs.VAR_INT, State::elapsed,
            ByteBufCodecs.VAR_INT, State::intro, State::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Stop(int entityId) implements CustomPacketPayload {
        public static final Type<Stop> TYPE = new Type<>(id("m0n5t3r_stop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stop> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Stop::entityId, Stop::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private MonsterPayloads() {}
}
