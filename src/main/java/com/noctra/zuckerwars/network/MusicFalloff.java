package com.noctra.zuckerwars.network;

import com.noctra.zuckerwars.util.AccelerationCurve;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Boss music volume factor by listener distance. Multiplied by the vanilla Music slider (the sound plays in SoundSource.MUSIC).
 * update4: radius, drop-off limit, curve and master volume come from the COMMON config and travel with the music payloads
 * ({@link Params}). Defaults = the update2 curve: inside 200 blocks 100%; 200..800 linear 100% -> 1%; beyond 800 silent.
 */
public final class MusicFalloff {
    public static final double FULL_RADIUS = 200, EDGE_RADIUS = 800, EDGE_VOLUME = 0.01;
    /** update4: upper bound of the client's max audible radius; the server streams music positions this far (+40) so any client setting works. */
    public static final double MAX_RADIUS_LIMIT = 4000;

    /** Local (CLIENT config) music settings: master 0..1, radii in blocks, edge volume 0..1, curve ordinal. */
    public record Params(float master, float full, float edge, float edgeVolume, byte curve) {
        public static final Params DEFAULT = new Params(1f, (float) FULL_RADIUS, (float) EDGE_RADIUS, (float) EDGE_VOLUME, (byte) 0);
        public static final StreamCodec<ByteBuf, Params> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, Params::master,
            ByteBufCodecs.FLOAT, Params::full,
            ByteBufCodecs.FLOAT, Params::edge,
            ByteBufCodecs.FLOAT, Params::edgeVolume,
            ByteBufCodecs.BYTE, Params::curve,
            Params::new);

        public double volume(double d) {
            return master * MusicFalloff.volume(d, full, edge, edgeVolume, AccelerationCurve.byOrdinal(curve));
        }
    }

    /** update4 watchdog: restart the boss music after more than 8 s (160 t) of silence inside its range. */
    public static final int WATCHDOG_RESTART_TICKS = 160, WATCHDOG_CHECK_TICKS = 20;

    public static boolean watchdogShouldRestart(int silentTicks) { return silentTicks > WATCHDOG_RESTART_TICKS; }

    public static double volume(double d) { return volume(d, FULL_RADIUS, EDGE_RADIUS, EDGE_VOLUME); }

    public static double volume(double d, double full, double edge, double edgeVolume) {
        return volume(d, full, edge, edgeVolume, AccelerationCurve.LINEAR);
    }

    /** Drop-off: 1 inside full, 1 - (1 - edgeVolume) * curve(t) between full and edge, 0 beyond edge. */
    public static double volume(double d, double full, double edge, double edgeVolume, AccelerationCurve curve) {
        if (Double.isNaN(d) || d > edge) return 0;
        if (d <= full) return 1;
        double t = (d - full) / Math.max(1e-6, edge - full);
        return 1.0 - (1.0 - edgeVolume) * curve.apply(t);
    }

    /** update3 (pure): index of the source nearest to the ear, -1 if none. Ties keep the first. */
    public static int nearestIndex(java.util.List<net.minecraft.world.phys.Vec3> sources, net.minecraft.world.phys.Vec3 ear) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < sources.size(); i++) {
            double d = sources.get(i).distanceToSqr(ear);
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    /** update3 (pure): volume of the single music instance = the curve at the nearest boss (never a sum). */
    public static double volumeForNearest(java.util.List<net.minecraft.world.phys.Vec3> sources, net.minecraft.world.phys.Vec3 ear) {
        int i = nearestIndex(sources, ear);
        return i < 0 ? 0 : volume(Math.sqrt(sources.get(i).distanceToSqr(ear)));
    }

    private MusicFalloff() {}
}
