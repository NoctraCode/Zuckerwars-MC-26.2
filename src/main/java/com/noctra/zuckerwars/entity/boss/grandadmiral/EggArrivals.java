package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Spawn-egg cutscene bookkeeping: one entry per Zuckerborg Cube started by a Grand Admiral spawn egg. The cube normally finishes
 * itself (shatter, boss climbs out, {@link #complete}). If the cube is removed (command, void) or never finishes, the entry's timer
 * expires and this class spawns the boss itself, exactly once, and removes the entry. The timer only runs while the cube's chunk
 * is loaded, so a long unload never causes a premature spawn. SavedData, so the cutscene resumes after a restart.
 */
public final class EggArrivals extends SavedData {
    public static final int MAX_ENTRIES = 32;
    static final int CHECK_EVERY = 10;
    /** The cube may be absent briefly right after spawning / while entities load; do not judge it missing before this many ticks. */
    static final int GRACE_TICKS = 60;

    public static final class Entry {
        final Identifier dim;
        final double x, y, z;
        final float yaw;
        final UUID cube;
        int remaining;
        int age;

        Entry(Identifier dim, double x, double y, double z, float yaw, UUID cube, int remaining, int age) {
            this.dim = dim; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.cube = cube; this.remaining = remaining; this.age = age;
        }

        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("dim").forGetter(e -> e.dim),
            Codec.DOUBLE.fieldOf("x").forGetter(e -> e.x),
            Codec.DOUBLE.fieldOf("y").forGetter(e -> e.y),
            Codec.DOUBLE.fieldOf("z").forGetter(e -> e.z),
            Codec.FLOAT.optionalFieldOf("yaw", 0f).forGetter(e -> e.yaw),
            UUIDUtil.CODEC.fieldOf("cube").forGetter(e -> e.cube),
            Codec.INT.optionalFieldOf("remaining", 0).forGetter(e -> e.remaining),
            Codec.INT.optionalFieldOf("age", 0).forGetter(e -> e.age)
        ).apply(i, Entry::new));
    }

    final List<Entry> entries = new ArrayList<>();

    public static final Codec<EggArrivals> CODEC = RecordCodecBuilder.create(i -> i.group(
        Entry.CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(m -> List.copyOf(m.entries))
    ).apply(i, EggArrivals::new));

    public static final SavedDataType<EggArrivals> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "egg_arrivals"), EggArrivals::new, CODEC);

    public EggArrivals() {}

    private EggArrivals(List<Entry> list) { entries.addAll(list); }

    public static EggArrivals get(MinecraftServer server) { return server.getDataStorage().computeIfAbsent(TYPE); }

    public static void register(IEventBus bus) { bus.addListener(EggArrivals::onServerTick); }

    public boolean full() { return entries.size() >= MAX_ENTRIES; }

    /** Tracks a cube that was just added; remaining = the cutscene's own duration plus the timeout margin. */
    public void track(ServerLevel level, ZuckerborgCube cube, float yaw, int cutsceneTicks) {
        entries.add(new Entry(level.dimension().identifier(), cube.getX(), cube.groundY(), cube.getZ(), yaw, cube.getUUID(), cutsceneTicks + timeoutMargin(), 0));
        setDirty();
    }

    static int timeoutMargin() { return AdmiralTuning.i("update3_egg.timeout_margin_ticks", 400); }

    /** The cube finished normally (it spawned the boss itself). */
    public void complete(UUID cube) {
        if (entries.removeIf(e -> e.cube.equals(cube))) setDirty();
    }

    public boolean tracking(UUID cube) { return entries.stream().anyMatch(e -> e.cube.equals(cube)); }

    public int size() { return entries.size(); }

    static void onServerTick(ServerTickEvent.Post e) {
        try {
            MinecraftServer server = e.getServer();
            if (server.getTickCount() % CHECK_EVERY != 0) return;
            EggArrivals m = get(server);
            if (m.entries.isEmpty()) return;
            m.check(server);
        } catch (Throwable t) {
            LogUtils.getLogger().warn("Zuckerwars: egg arrival check failed", t);
        }
    }

    void check(MinecraftServer server) {
        List<Entry> done = new ArrayList<>();
        for (Entry en : entries) {
            ServerLevel sl = null;
            for (ServerLevel l : server.getAllLevels()) if (l.dimension().identifier().equals(en.dim)) { sl = l; break; }
            if (sl == null) continue; // dimension not loaded (mod removed): keep the entry
            long chunk = ChunkPos.pack(BlockPos.containing(en.x, en.y, en.z));
            if (!sl.areEntitiesLoaded(chunk)) continue; // nothing ticks there: the timer waits too
            en.age += CHECK_EVERY;
            en.remaining -= CHECK_EVERY;
            Entity cube = sl.getEntity(en.cube);
            boolean missing = cube == null && en.age > GRACE_TICKS;
            if (missing || en.remaining <= 0) {
                if (cube != null) cube.discard();
                boolean ok = ZuckerborgCube.spawnBoss(sl, new Vec3(en.x, en.y, en.z), en.yaw, false);
                LogUtils.getLogger().warn("Zuckerwars: egg cutscene {} at {} ({}); Grand Admiral {}", missing ? "cube missing" : "timed out", BlockPos.containing(en.x, en.y, en.z), en.dim, ok ? "force-spawned" : "FAILED to spawn");
                done.add(en);
            }
        }
        if (!done.isEmpty()) { entries.removeAll(done); }
        setDirty();
    }
}
