package com.noctra.zuckerwars.block.scu;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/**
 * Per-dimension registry of placed SCU Beacons (SavedData in the dimension's own data storage). Used by Zuckerborg targeting and
 * by the chunk-ticket validation (tickets of beacons that are no longer registered are dropped on load).
 */
public final class ScuBeaconRegistry extends SavedData {
    public static final Codec<ScuBeaconRegistry> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.listOf().optionalFieldOf("beacons", List.of()).forGetter(r -> List.copyOf(r.beacons))
    ).apply(i, ScuBeaconRegistry::new));

    public static final SavedDataType<ScuBeaconRegistry> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_beacons"), ScuBeaconRegistry::new, CODEC);

    private final Set<Long> beacons = new LinkedHashSet<>();

    public ScuBeaconRegistry() {}

    private ScuBeaconRegistry(List<Long> list) { beacons.addAll(list); }

    public static ScuBeaconRegistry get(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

    public void add(BlockPos pos) { if (beacons.add(pos.asLong())) setDirty(); }

    public void remove(BlockPos pos) { if (beacons.remove(pos.asLong())) setDirty(); }

    public boolean contains(BlockPos pos) { return beacons.contains(pos.asLong()); }

    public List<BlockPos> all() {
        List<BlockPos> l = new ArrayList<>(beacons.size());
        for (long p : beacons) l.add(BlockPos.of(p));
        return l;
    }

    /** Nearest registered beacon within range of the point (no loading; callers check the block entity). */
    public @Nullable BlockPos nearest(Vec3 from, double range) {
        BlockPos best = null;
        double bestD = range * range;
        for (long p : beacons) {
            BlockPos b = BlockPos.of(p);
            double d = Vec3.atCenterOf(b).distanceToSqr(from);
            if (d <= bestD) { bestD = d; best = b; }
        }
        return best;
    }
}
