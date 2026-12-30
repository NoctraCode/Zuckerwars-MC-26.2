package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** update6: satellite dish screen flash (server -> players near a charging dish). Display only (client toggle satellite_dish_flash). */
public final class DishPayloads {
    public record Flash(int ticks, float strength) implements CustomPacketPayload {
        public static final Type<Flash> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "dish_flash"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Flash> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Flash::ticks, ByteBufCodecs.FLOAT, Flash::strength, Flash::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private DishPayloads() {}
}
