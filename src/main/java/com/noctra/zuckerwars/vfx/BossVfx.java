package com.noctra.zuckerwars.vfx;

import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.network.VfxPayload;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server helper: one-shot GPU VFX to players within 256 blocks (they render it with the shader VFX pipeline). */
public final class BossVfx {
    public static final double RANGE = 256;

    public static void send(ServerLevel level, VfxKind kind, int entityId, Vec3 pos, Vec3 dir, int phase, int duration, float scale) {
        if (level.players().isEmpty()) return;
        PacketDistributor.sendToPlayersNear(level, null, pos.x, pos.y, pos.z, RANGE,
            new VfxPayload((byte) kind.ordinal(), entityId, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z,
                (byte) phase, (short) duration, scale));
    }

    public static void send(ServerLevel level, VfxKind kind, Vec3 pos, int phase, float scale) {
        send(level, kind, -1, pos, Vec3.ZERO, phase, 20, scale);
    }

    private BossVfx() {}
}
