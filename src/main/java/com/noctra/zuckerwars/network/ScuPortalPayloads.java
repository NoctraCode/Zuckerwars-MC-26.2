package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** update5 SCU portal payloads (server -> client). kind 0 = sky portal above a beacon, 1 = return portal on an SCU island. */
public final class ScuPortalPayloads {
    static Identifier id(String p) { return Identifier.fromNamespaceAndPath(Zuckerwars.MODID, p); }

    /** pos = beacon (kind 0) or island centre block (kind 1); y = portal centre height; age / openTicks drive the opening animation. */
    public record Sync(byte kind, long pos, double y, float radius, int age, int openTicks) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(id("scu_portal_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, Sync::kind, ByteBufCodecs.LONG, Sync::pos, ByteBufCodecs.DOUBLE, Sync::y, ByteBufCodecs.FLOAT, Sync::radius,
            ByteBufCodecs.VAR_INT, Sync::age, ByteBufCodecs.VAR_INT, Sync::openTicks, Sync::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Remove(byte kind, long pos) implements CustomPacketPayload {
        public static final Type<Remove> TYPE = new Type<>(id("scu_portal_remove"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, Remove::kind, ByteBufCodecs.LONG, Remove::pos, Remove::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Glitch screen for this many ticks (the player is about to be teleported). */
    public record Glitch(int ticks) implements CustomPacketPayload {
        public static final Type<Glitch> TYPE = new Type<>(id("scu_glitch"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Glitch> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Glitch::ticks, Glitch::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private ScuPortalPayloads() {}
}
