package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** SCU Beacon payloads: dimension-wide beam sync (server -> client) and menu actions (client -> server). */
public final class ScuBeaconPayloads {
    static Identifier id(String p) { return Identifier.fromNamespaceAndPath(Zuckerwars.MODID, p); }

    /** activeAge (update5): ticks since the beacon became active (-1 = inactive); clients play the base pulses while it is young. */
    public record Sync(long pos, byte layers, byte tier, boolean suppression, boolean beam, int activeAge, boolean zcu) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(id("scu_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
            (buf, v) -> {
                buf.writeLong(v.pos());
                buf.writeByte(v.layers());
                buf.writeByte(v.tier());
                buf.writeBoolean(v.suppression());
                buf.writeBoolean(v.beam());
                buf.writeVarInt(v.activeAge());
                buf.writeBoolean(v.zcu());
            },
            buf -> new Sync(buf.readLong(), buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean())
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Remove(long pos) implements CustomPacketPayload {
        public static final Type<Remove> TYPE = new Type<>(id("scu_remove"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.composite(ByteBufCodecs.LONG, Remove::pos, Remove::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SwitchMode(int containerId) implements CustomPacketPayload {
        public static final Type<SwitchMode> TYPE = new Type<>(id("scu_switch_mode"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SwitchMode> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SwitchMode::containerId, SwitchMode::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SetEffects(int containerId, int mask) implements CustomPacketPayload {
        public static final Type<SetEffects> TYPE = new Type<>(id("scu_set_effects"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetEffects> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SetEffects::containerId, ByteBufCodecs.VAR_INT, SetEffects::mask, SetEffects::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private ScuBeaconPayloads() {}
}
