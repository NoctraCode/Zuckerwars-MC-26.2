package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server -> client one-shot GPU VFX (replaces the old server sendParticles calls). kind = VfxKind ordinal.
 * pos = world position, dir = direction / end-point delta, entityId = anchor entity (-1 none), phase = boss phase (palette),
 * duration in ticks, scale = size.
 */
public record VfxPayload(byte kind, int entityId, double x, double y, double z, float dx, float dy, float dz, byte phase, short duration, float scale)
    implements CustomPacketPayload {
    public static final Type<VfxPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "vfx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VfxPayload> CODEC = StreamCodec.ofMember(VfxPayload::write, VfxPayload::read);

    private void write(RegistryFriendlyByteBuf b) {
        b.writeByte(kind); b.writeVarInt(entityId + 1);
        b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
        b.writeFloat(dx); b.writeFloat(dy); b.writeFloat(dz);
        b.writeByte(phase); b.writeShort(duration); b.writeFloat(scale);
    }

    private static VfxPayload read(RegistryFriendlyByteBuf b) {
        return new VfxPayload(b.readByte(), b.readVarInt() - 1, b.readDouble(), b.readDouble(), b.readDouble(),
            b.readFloat(), b.readFloat(), b.readFloat(), b.readByte(), b.readShort(), b.readFloat());
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
