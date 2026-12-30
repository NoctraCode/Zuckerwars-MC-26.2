package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipNavMenu;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** update17: SCU Airship Galleon jukebox command. action 0 select song, 1 play, 2 stop, 3 set volume. */
public record AirshipJukeboxPayload(int airshipId, int action, String song, int volume) implements CustomPacketPayload {
    public static final Type<AirshipJukeboxPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "airship_jukebox"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AirshipJukeboxPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, AirshipJukeboxPayload::airshipId,
        ByteBufCodecs.VAR_INT, AirshipJukeboxPayload::action,
        ByteBufCodecs.STRING_UTF8, AirshipJukeboxPayload::song,
        ByteBufCodecs.VAR_INT, AirshipJukeboxPayload::volume,
        AirshipJukeboxPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(AirshipJukeboxPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            Entity e = sp.level().getEntity(p.airshipId());
            if (!(e instanceof AirshipEntity ship) || ship instanceof ZuckerborgAirshipEntity) return;
            if (!(sp.containerMenu instanceof AirshipNavMenu menu) || menu.shipId != ship.getId()) return;
            if (!ship.canPlayerOperateNav(sp) || !menu.stillValid(sp)) return;
            apply(ship, p.action(), p.song(), p.volume());
        });
    }

    public static boolean apply(AirshipEntity ship, int action, String song, int volume) {
        switch (action) {
            case 0 -> {
                Identifier id = Identifier.tryParse(song);
                if (id == null) return false;
                var reg = ship.level().registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG);
                if (reg.get(id).isEmpty()) return false;
                boolean changed = !song.equals(ship.getJukeboxSong());
                ship.setJukeboxSong(song);
                if (changed && ship.isJukeboxPlaying()) ship.jukeboxPlay(); // restart with the new song
                return true;
            }
            case 1 -> { ship.jukeboxPlay(); return ship.isJukeboxPlaying(); }
            case 2 -> { ship.jukeboxStop(); return true; }
            case 3 -> { ship.setJukeboxVolume(volume); return true; }
            default -> { return false; }
        }
    }
}
