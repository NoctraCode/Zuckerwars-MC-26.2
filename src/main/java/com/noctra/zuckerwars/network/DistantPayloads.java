package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Distant-render sync (Phase A item 1): position/rotation/state of registry-listed entities to every player in the dimension. */
public final class DistantPayloads {
    public record Update(int entityId, Identifier typeId, double x, double y, double z, float yRot, float bodyRot, int[] state) implements CustomPacketPayload {
        public static final Type<Update> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "distant_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC = StreamCodec.ofMember(Update::write, Update::read);

        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(entityId); b.writeIdentifier(typeId);
            b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
            b.writeFloat(yRot); b.writeFloat(bodyRot);
            b.writeVarInt(state.length);
            for (int s : state) b.writeVarInt(s);
        }

        private static Update read(RegistryFriendlyByteBuf b) {
            int id = b.readVarInt();
            Identifier t = b.readIdentifier();
            double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
            float yr = b.readFloat(), br = b.readFloat();
            int n = Math.min(b.readVarInt(), 64);
            int[] s = new int[n];
            for (int i = 0; i < n; i++) s[i] = b.readVarInt();
            return new Update(id, t, x, y, z, yr, br, s);
        }

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Remove(int entityId) implements CustomPacketPayload {
        public static final Type<Remove> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "distant_remove"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.ofMember((p, b) -> b.writeVarInt(p.entityId), b -> new Remove(b.readVarInt()));

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private DistantPayloads() {}
}
