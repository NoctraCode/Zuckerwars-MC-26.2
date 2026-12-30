package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.item.ChromaticArmor;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** update17: Chromatic Aberration Rocket Boots input (C2S) and flight/boost/full-set state (S2C). */
public final class ChromaticPayloads {
    private ChromaticPayloads() {}

    public record Input(int flags) implements CustomPacketPayload {
        public static final Type<Input> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "chromatic_input"));
        public static final StreamCodec<FriendlyByteBuf, Input> CODEC = StreamCodec.of((b, p) -> b.writeVarInt(p.flags), b -> new Input(b.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record State(int entityId, boolean flying, boolean boosting, boolean fullSet) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "chromatic_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.entityId);
            b.writeByte((p.flying ? 1 : 0) | (p.boosting ? 2 : 0) | (p.fullSet ? 4 : 0));
        }, b -> { int id = b.readVarInt(); int m = b.readByte(); return new State(id, (m & 1) != 0, (m & 2) != 0, (m & 4) != 0); });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Minigun shot: blue plasma at each barrel end, for tracking clients. */
    public record MinigunShot(int entityId, double x, double y, double z, float dx, float dy, float dz) implements CustomPacketPayload {
        public static final Type<MinigunShot> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "minigun_shot"));
        public static final StreamCodec<FriendlyByteBuf, MinigunShot> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.entityId); b.writeDouble(p.x); b.writeDouble(p.y); b.writeDouble(p.z);
            b.writeFloat(p.dx); b.writeFloat(p.dy); b.writeFloat(p.dz);
        }, b -> new MinigunShot(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Triple-tap sprint: request the leggings rush. The server validates all conditions. */
    public record Sprint() implements CustomPacketPayload {
        public static final Type<Sprint> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "chromatic_sprint"));
        public static final StreamCodec<FriendlyByteBuf, Sprint> CODEC = StreamCodec.of((b, p) -> {}, b -> new Sprint());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server tells tracking clients that a minigun stopped firing. */
    public record MinigunStop(int entityId) implements CustomPacketPayload {
        public static final Type<MinigunStop> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "minigun_stop"));
        public static final StreamCodec<FriendlyByteBuf, MinigunStop> CODEC = StreamCodec.of((b, p) -> b.writeVarInt(p.entityId), b -> new MinigunStop(b.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void onSprint(Sprint p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) ChromaticArmor.onSprintActivate(sp);
        });
    }

    public static void onInput(Input p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) ChromaticArmor.onInput(sp, p.flags());
        });
    }
}
