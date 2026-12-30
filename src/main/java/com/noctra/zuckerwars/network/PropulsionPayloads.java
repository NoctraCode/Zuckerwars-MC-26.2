package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Zuckerborg Propulsion Device: client Shift state -> server; server boost state (flames for everyone, meter for the wearer) -> clients. */
public final class PropulsionPayloads {
    /** Client -> server: boost key (Shift) held. Re-sent every 10 ticks while held; the server forgets it after 40 ticks of silence. */
    public record Input(boolean held) implements CustomPacketPayload {
        public static final Type<Input> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "propulsion_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Input::held, Input::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> tracking clients and the wearer: boosting flag, meter fill (0..1) and lockout flag. */
    public record State(int entityId, boolean boosting, float meter, boolean locked) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "propulsion_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, State::entityId, ByteBufCodecs.BOOL, State::boosting, ByteBufCodecs.FLOAT, State::meter, ByteBufCodecs.BOOL, State::locked, State::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private PropulsionPayloads() {}
}
