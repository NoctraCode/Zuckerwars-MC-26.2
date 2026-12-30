package com.noctra.zuckerwars.world.scu;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * update6: which SCU chunks already have terrain ("explored"). Every chunk the SCU generator fills is marked from the worldgen thread
 * (concurrent set); the set is saved in the Overworld's data storage. Worlds from update5 have no saved set yet: on the first load the
 * SCU region files are scanned once (region header = which chunks exist on disk) and everything found counts as explored.
 * A new portal only gets a fresh main island when none of the chunks it would change are explored (otherwise the island would be cut
 * at the border of existing terrain); else its arrival point is the nearest existing island (ScuPortals).
 */
public final class ScuExplored extends SavedData {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final Set<Long> CHUNKS = ConcurrentHashMap.newKeySet();
    static volatile boolean dirty;

    public static final Codec<ScuExplored> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG_STREAM.optionalFieldOf("chunks", LongStream.empty()).forGetter(s -> CHUNKS.stream().mapToLong(Long::longValue)),
        Codec.BOOL.optionalFieldOf("scanned", false).forGetter(s -> s.scanned)
    ).apply(i, ScuExplored::new));

    public static final SavedDataType<ScuExplored> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_explored"), ScuExplored::new, CODEC);

    boolean scanned;

    public ScuExplored() {}

    private ScuExplored(LongStream chunks, boolean scanned) {
        chunks.forEach(CHUNKS::add);
        this.scanned = scanned;
    }

    /** Loads the set for this server (once per world load) and runs the one-time region scan for older worlds. */
    public static ScuExplored load(MinecraftServer server) {
        CHUNKS.clear();
        ScuExplored s = server.overworld().getDataStorage().computeIfAbsent(TYPE);
        if (!s.scanned) {
            int n = scanRegions(server);
            s.scanned = true;
            s.setDirty();
            LOGGER.info("[Zuckerwars] SCU explored-chunk scan: {} existing chunk(s) found on disk", n);
        }
        return s;
    }

    public static void clear() { CHUNKS.clear(); dirty = false; }

    /** Called from the worldgen thread for every chunk the SCU generator fills. */
    public static void mark(ChunkPos cp) {
        if (CHUNKS.add(cp.pack())) dirty = true;
    }

    public static boolean explored(int chunkX, int chunkZ) { return CHUNKS.contains(ChunkPos.pack(chunkX, chunkZ)); }

    /** Any explored chunk touching the circle (block coordinates) grown by marginChunks. */
    public static boolean anyInCircle(double cx, double cz, double radius, int marginChunks) {
        if (CHUNKS.isEmpty()) return false;
        double r = radius + marginChunks * 16 + 12;
        int x0 = (int) Math.floor((cx - r) / 16), x1 = (int) Math.floor((cx + r) / 16);
        int z0 = (int) Math.floor((cz - r) / 16), z1 = (int) Math.floor((cz + r) / 16);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            double nx = Math.max(x * 16, Math.min(x * 16 + 15, cx)), nz = Math.max(z * 16, Math.min(z * 16 + 15, cz));
            double dx = nx - cx, dz = nz - cz;
            if (dx * dx + dz * dz > r * r) continue;
            if (explored(x, z)) return true;
        }
        return false;
    }

    /** Main-thread hook: pushes worldgen marks into the saved data. */
    public static void flush(MinecraftServer server) {
        if (!dirty) return;
        dirty = false;
        server.overworld().getDataStorage().computeIfAbsent(TYPE).setDirty();
    }

    static int scanRegions(MinecraftServer server) {
        int n = 0;
        try {
            Path dir = DimensionType.getStorageFolder(ScuDimension.LEVEL, server.getWorldPath(LevelResource.ROOT)).resolve("region");
            if (!Files.isDirectory(dir)) return 0;
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : (Iterable<Path>) files::iterator) {
                    String name = f.getFileName().toString();
                    String[] parts = name.split("\\.");
                    if (parts.length != 4 || !parts[0].equals("r") || !parts[3].equals("mca")) continue;
                    int rx, rz;
                    try { rx = Integer.parseInt(parts[1]); rz = Integer.parseInt(parts[2]); } catch (NumberFormatException e) { continue; }
                    n += scanFile(f, rx, rz);
                }
            }
        } catch (Throwable t) {
            LOGGER.warn("[Zuckerwars] SCU region scan failed; existing SCU terrain may not be detected", t);
        }
        return n;
    }

    static int scanFile(Path f, int rx, int rz) throws IOException {
        int n = 0;
        try (InputStream in = Files.newInputStream(f); DataInputStream d = new DataInputStream(in)) {
            for (int i = 0; i < 1024; i++) {
                int entry;
                try { entry = d.readInt(); } catch (java.io.EOFException e) { break; }
                if (entry != 0) { CHUNKS.add(ChunkPos.pack(rx * 32 + (i & 31), rz * 32 + (i >> 5))); n++; }
            }
        }
        return n;
    }
}
