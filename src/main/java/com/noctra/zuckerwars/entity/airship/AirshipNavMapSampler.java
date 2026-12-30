package com.noctra.zuckerwars.entity.airship;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.network.AirshipPayloads;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.network.PacketDistributor;

import org.slf4j.Logger;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Samples the 64x64 (+-1280 block) SCU Airship navigation map without force-loading chunks or stalling the server tick.
 *
 * <ul>
 *   <li>Loaded chunks are sampled live from block states and the {@code WORLD_SURFACE} heightmap.</li>
 *   <li>Unloaded chunks are sampled asynchronously on a small pool of background daemon threads (radial order from
 *       the ship outward) using {@link ChunkGenerator#getBaseHeight} (and {@link FlatLevelSource#getBaseColumn} for
 *       flat worlds) plus {@link ChunkGenerator#getBiomeSource()}'s noise biome sampler, then cached per dimension
 *       in a bounded LRU keyed by chunk coordinates.</li>
 *   <li>Cells where terrain genuinely cannot be determined (e.g. End/void empty columns or generator errors) stay
 *       {@link #DARK_UNKNOWN}.</li>
 * </ul>
 */
public final class AirshipNavMapSampler {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final int DARK_UNKNOWN = 0xFF101820;
    private static final int MAX_CACHE_PER_DIM = 32768;
    private static final int FLUSH_BATCH_SIZE = 512;
    private static final int WORKER_THREADS = Math.min(4, Math.max(2, Runtime.getRuntime().availableProcessors() / 2));

    private static final ConcurrentHashMap<ResourceKey<Level>, Map<Long, Long>> CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, AtomicLong> REQUEST_GEN = new ConcurrentHashMap<>();
    private static final AtomicInteger THREAD_ID = new AtomicInteger(1);
    private static final ExecutorService SAMPLER_EXEC = Executors.newFixedThreadPool(WORKER_THREADS, r -> {
        Thread t = new Thread(r, "Zuckerwars-NavMapSampler-" + THREAD_ID.getAndIncrement());
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY);
        return t;
    });

    private AirshipNavMapSampler() {}

    public record MapSampleResult(int[] colors, int loadedCount, int unloadedCount, int darkCount, long elapsedMs) {}

    private static Map<Long, Long> cacheFor(ResourceKey<Level> dim) {
        return CACHE.computeIfAbsent(dim, k -> Collections.synchronizedMap(new LinkedHashMap<>(4096, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Long> eldest) {
                return size() > MAX_CACHE_PER_DIM;
            }
        }));
    }

    private static long packChunk(int chunkX, int chunkZ) {
        return (((long) chunkX) << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    private static long packSample(int surfY, int argb) {
        return (((long) surfY) << 32) | (argb & 0xFFFFFFFFL);
    }

    private static int unpackY(long packed) {
        return (int) (packed >> 32);
    }

    private static int unpackColor(long packed) {
        return (int) packed;
    }

    public static void clearCache() {
        CACHE.clear();
        REQUEST_GEN.clear();
    }

    /**
     * Immediately sends a map packet with all loaded + cached cells, then asynchronously samples any missing
     * unloaded cells radially from the ship outward on background worker threads and pushes progressive updates
     * while the player's {@link AirshipNavMenu} stays open.
     */
    public static void sendMap(AirshipEntity ship, ServerPlayer sp) {
        if (!(ship.level() instanceof ServerLevel sl)) return;
        final int size = AirshipEntity.NAV_MAP_SIZE;
        final int step = AirshipEntity.NAV_MAP_STEP;
        final int cx = Mth.floor(ship.getX());
        final int cz = Mth.floor(ship.getZ());
        final int half = (size / 2) * step;
        final int total = size * size;
        final ResourceKey<Level> dim = sl.dimension();
        final Map<Long, Long> dimCache = cacheFor(dim);

        int[] baseColors = new int[total];
        int[] heights = new int[total];
        int[] missWx = new int[total];
        int[] missWz = new int[total];
        int missCount = 0;

        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int gz = 0; gz < size; gz++) {
            int wz = cz - half + gz * step;
            for (int gx = 0; gx < size; gx++) {
                int wx = cx - half + gx * step;
                int idx = gz * size + gx;
                if (sl.hasChunkAt(wx, wz)) {
                    long s = sampleLoadedCell(sl, mp, wx, wz);
                    heights[idx] = unpackY(s);
                    baseColors[idx] = unpackColor(s);
                } else {
                    Long cached = dimCache.get(packChunk(wx >> 4, wz >> 4));
                    if (cached != null) {
                        heights[idx] = unpackY(cached);
                        baseColors[idx] = unpackColor(cached);
                    } else {
                        heights[idx] = sl.getMinY();
                        baseColors[idx] = DARK_UNKNOWN;
                        missWx[missCount] = wx;
                        missWz[missCount] = wz;
                        missCount++;
                    }
                }
            }
        }

        int[] shaded = shadeGrid(baseColors, heights, size);
        PacketDistributor.sendToPlayer(sp, new AirshipPayloads.NavMapData(ship.getId(), cx, cz, step, size, shaded));

        if (missCount == 0) return;

        // Sort missing cells radially from the ship center outward so nearby terrain fills first
        Integer[] order = new Integer[missCount];
        for (int i = 0; i < missCount; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> {
            long dax = missWx[a] - cx, daz = missWz[a] - cz;
            long dbx = missWx[b] - cx, dbz = missWz[b] - cz;
            return Long.compare(dax * dax + daz * daz, dbx * dbx + dbz * dbz);
        });
        final int[] orderedWx = new int[missCount];
        final int[] orderedWz = new int[missCount];
        for (int i = 0; i < missCount; i++) {
            orderedWx[i] = missWx[order[i]];
            orderedWz[i] = missWz[order[i]];
        }

        final String reqKey = ship.getUUID() + ":" + sp.getUUID();
        final long genToken = REQUEST_GEN.computeIfAbsent(reqKey, k -> new AtomicLong()).incrementAndGet();
        final int toSample = missCount;
        final ChunkGenerator generator = sl.getChunkSource().getGenerator();
        final RandomState randomState = sl.getChunkSource().randomState();
        final LevelHeightAccessor heightAcc = LevelHeightAccessor.create(sl.getMinY(), sl.getHeight());
        final int seaLevel = generator.getSeaLevel();
        final boolean isNether = dim == Level.NETHER;
        final boolean isEnd = dim == Level.END;
        final MinecraftServer server = sl.getServer();
        final long startNs = System.nanoTime();
        final AtomicInteger nextIndex = new AtomicInteger(0);
        final AtomicInteger completed = new AtomicInteger(0);

        int workers = Math.min(WORKER_THREADS, Math.max(1, toSample / 64));
        for (int w = 0; w < workers; w++) {
            SAMPLER_EXEC.execute(() -> {
                while (true) {
                    if (!server.isRunning() || REQUEST_GEN.get(reqKey).get() != genToken) return;
                    int i = nextIndex.getAndIncrement();
                    if (i >= toSample) return;
                    int wx = orderedWx[i];
                    int wz = orderedWz[i];
                    int chunkX = wx >> 4;
                    int chunkZ = wz >> 4;
                    long cKey = packChunk(chunkX, chunkZ);
                    if (!dimCache.containsKey(cKey)) {
                        int sampleX = (chunkX << 4) + 8;
                        int sampleZ = (chunkZ << 4) + 8;
                        long sample = sampleUnloadedCell(generator, randomState, heightAcc, seaLevel, isNether, isEnd, sampleX, sampleZ);
                        dimCache.put(cKey, sample);
                    }
                    int done = completed.incrementAndGet();
                    boolean isLast = (done == toSample);
                    if (isLast || (done % FLUSH_BATCH_SIZE == 0)) {
                        final boolean finalFlush = isLast;
                        final long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
                        server.execute(() -> {
                            if (REQUEST_GEN.get(reqKey).get() != genToken) return;
                            if (!ship.isAlive() || sp.hasDisconnected()) return;
                            if (!(sp.containerMenu instanceof AirshipNavMenu nm) || nm.shipId != ship.getId()) return;
                            if (!(ship.level() instanceof ServerLevel curSl) || curSl.dimension() != dim) return;
                            sendCachedSnapshot(curSl, ship, sp, dimCache, cx, cz, size, step, finalFlush, elapsedMs);
                        });
                    }
                }
            });
        }
    }

    private static void sendCachedSnapshot(
        ServerLevel sl, AirshipEntity ship, ServerPlayer sp, Map<Long, Long> dimCache,
        int cx, int cz, int size, int step, boolean logStats, long elapsedMs
    ) {
        int half = (size / 2) * step;
        int total = size * size;
        int[] baseColors = new int[total];
        int[] heights = new int[total];
        int loaded = 0, unloaded = 0, dark = 0;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int gz = 0; gz < size; gz++) {
            int wz = cz - half + gz * step;
            for (int gx = 0; gx < size; gx++) {
                int wx = cx - half + gx * step;
                int idx = gz * size + gx;
                if (sl.hasChunkAt(wx, wz)) {
                    long s = sampleLoadedCell(sl, mp, wx, wz);
                    heights[idx] = unpackY(s);
                    baseColors[idx] = unpackColor(s);
                    loaded++;
                } else {
                    Long cached = dimCache.get(packChunk(wx >> 4, wz >> 4));
                    if (cached != null) {
                        heights[idx] = unpackY(cached);
                        baseColors[idx] = unpackColor(cached);
                        if (baseColors[idx] == DARK_UNKNOWN) dark++;
                        else unloaded++;
                    } else {
                        heights[idx] = sl.getMinY();
                        baseColors[idx] = DARK_UNKNOWN;
                        dark++;
                    }
                }
            }
        }
        int[] shaded = shadeGrid(baseColors, heights, size);
        PacketDistributor.sendToPlayer(sp, new AirshipPayloads.NavMapData(ship.getId(), cx, cz, step, size, shaded));
        if (logStats) {
            LOGGER.info("[AirshipNavMap] sampled 64x64 (+-{}b) around ({},{}) in {}ms ({} workers): loaded={}, unloaded={}, dark={}",
                half, cx, cz, elapsedMs, WORKER_THREADS, loaded, unloaded, dark);
        }
    }

    /** Synchronous sampling helper for GameTests, using the exact same loaded/unloaded sampling and cache path. */
    public static MapSampleResult sampleSyncForTest(ServerLevel sl, int cx, int cz) {
        final int size = AirshipEntity.NAV_MAP_SIZE;
        final int step = AirshipEntity.NAV_MAP_STEP;
        final int half = (size / 2) * step;
        final int total = size * size;
        final ResourceKey<Level> dim = sl.dimension();
        final Map<Long, Long> dimCache = cacheFor(dim);
        final ChunkGenerator generator = sl.getChunkSource().getGenerator();
        final RandomState randomState = sl.getChunkSource().randomState();
        final LevelHeightAccessor heightAcc = LevelHeightAccessor.create(sl.getMinY(), sl.getHeight());
        final int seaLevel = generator.getSeaLevel();
        final boolean isNether = dim == Level.NETHER;
        final boolean isEnd = dim == Level.END;
        final long startNs = System.nanoTime();

        int[] baseColors = new int[total];
        int[] heights = new int[total];
        int loaded = 0, unloaded = 0, dark = 0;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int gz = 0; gz < size; gz++) {
            int wz = cz - half + gz * step;
            for (int gx = 0; gx < size; gx++) {
                int wx = cx - half + gx * step;
                int idx = gz * size + gx;
                if (sl.hasChunkAt(wx, wz)) {
                    long s = sampleLoadedCell(sl, mp, wx, wz);
                    heights[idx] = unpackY(s);
                    baseColors[idx] = unpackColor(s);
                    loaded++;
                } else {
                    int chunkX = wx >> 4;
                    int chunkZ = wz >> 4;
                    long cKey = packChunk(chunkX, chunkZ);
                    Long cached = dimCache.get(cKey);
                    long s;
                    if (cached != null) {
                        s = cached;
                    } else {
                        int sampleX = (chunkX << 4) + 8;
                        int sampleZ = (chunkZ << 4) + 8;
                        s = sampleUnloadedCell(generator, randomState, heightAcc, seaLevel, isNether, isEnd, sampleX, sampleZ);
                        dimCache.put(cKey, s);
                    }
                    heights[idx] = unpackY(s);
                    baseColors[idx] = unpackColor(s);
                    if (baseColors[idx] == DARK_UNKNOWN) dark++;
                    else unloaded++;
                }
            }
        }
        int[] shaded = shadeGrid(baseColors, heights, size);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        return new MapSampleResult(shaded, loaded, unloaded, dark, elapsedMs);
    }

    private static long sampleLoadedCell(ServerLevel sl, BlockPos.MutableBlockPos mp, int wx, int wz) {
        int y = sl.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz);
        mp.set(wx, Math.max(sl.getMinY(), y - 1), wz);
        BlockState st = sl.getBlockState(mp);
        MapColor mc = st.getMapColor(sl, mp);
        int rgb = mc != null ? mc.col : 0x3A5A3A;
        if (rgb == 0) rgb = 0x264A6A;
        return packSample(y, 0xFF000000 | rgb);
    }

    private static long sampleUnloadedCell(
        ChunkGenerator gen, RandomState rs, LevelHeightAccessor heightAcc,
        int seaLevel, boolean isNether, boolean isEnd, int wx, int wz
    ) {
        try {
            int minY = heightAcc.getMinY();
            int y = gen.getBaseHeight(wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, heightAcc, rs);

            if (gen instanceof FlatLevelSource) {
                if (y <= minY) return packSample(minY, DARK_UNKNOWN);
                NoiseColumn col = gen.getBaseColumn(wx, wz, heightAcc, rs);
                BlockState top = col.getBlock(Math.max(minY, y - 1));
                int rgb = top.getBlock().defaultMapColor().col;
                if (rgb == 0) rgb = 0x3A5A3A;
                return packSample(y, 0xFF000000 | rgb);
            }

            if (isEnd) {
                if (y <= minY) return packSample(minY, DARK_UNKNOWN);
                return packSample(y, 0xFF000000 | MapColor.SAND.col);
            }

            if (isNether) {
                Holder<Biome> bh = gen.getBiomeSource().getNoiseBiome(
                    QuartPos.fromBlock(wx), QuartPos.fromBlock(64), QuartPos.fromBlock(wz), rs.sampler());
                int rgb = netherBiomeColor(bh);
                return packSample(y, 0xFF000000 | rgb);
            }

            if (y <= minY) {
                int ws = gen.getBaseHeight(wx, wz, Heightmap.Types.WORLD_SURFACE_WG, heightAcc, rs);
                if (ws <= minY) return packSample(minY, DARK_UNKNOWN);
                y = ws;
            }

            boolean isWater = (seaLevel > minY && y < seaLevel);
            int surfY = isWater ? seaLevel : y;
            Holder<Biome> bh = gen.getBiomeSource().getNoiseBiome(
                QuartPos.fromBlock(wx), QuartPos.fromBlock(Math.max(minY, surfY)), QuartPos.fromBlock(wz), rs.sampler());
            int rgb = overworldBiomeColor(bh, wx, surfY, wz, seaLevel, isWater, seaLevel - y);
            return packSample(isWater ? y : surfY, 0xFF000000 | rgb);
        } catch (Throwable t) {
            return packSample(heightAcc.getMinY(), DARK_UNKNOWN);
        }
    }

    private static int netherBiomeColor(Holder<Biome> bh) {
        if (bh.is(Biomes.CRIMSON_FOREST)) return MapColor.CRIMSON_NYLIUM.col;
        if (bh.is(Biomes.WARPED_FOREST)) return MapColor.WARPED_NYLIUM.col;
        if (bh.is(Biomes.SOUL_SAND_VALLEY)) return MapColor.COLOR_BROWN.col;
        if (bh.is(Biomes.BASALT_DELTAS)) return MapColor.COLOR_GRAY.col;
        return MapColor.NETHER.col;
    }

    private static int overworldBiomeColor(
        Holder<Biome> bh, int wx, int surfY, int wz, int seaLevel, boolean isWater, int waterDepth
    ) {
        Biome biome = bh.value();
        String path = bh.unwrapKey().map(k -> k.identifier().getPath()).orElse("");

        if (isWater) {
            if (path.contains("frozen") || path.contains("ice")
                    || biome.coldEnoughToSnow(new BlockPos(wx, seaLevel, wz), seaLevel)) {
                return MapColor.ICE.col;
            }
            int base = MapColor.WATER.col;
            float depthShade = waterDepth <= 4 ? 1.08f : (waterDepth >= 18 ? 0.84f : 0.96f);
            return scaleRgb(base, depthShade);
        }

        if (bh.is(BiomeTags.IS_BADLANDS)) return MapColor.TERRACOTTA_ORANGE.col;
        if (bh.is(Biomes.DESERT) || bh.is(BiomeTags.IS_BEACH)) return MapColor.SAND.col;
        if (bh.is(Biomes.STONY_SHORE) || bh.is(Biomes.STONY_PEAKS)) return MapColor.STONE.col;
        if (bh.is(Biomes.MUSHROOM_FIELDS)) return MapColor.COLOR_PURPLE.col;

        if (biome.coldEnoughToSnow(new BlockPos(wx, surfY, wz), seaLevel)
                || path.contains("snowy") || path.contains("frozen") || path.contains("ice") || path.contains("grove")) {
            if (surfY > 155 && path.contains("jagged")) return MapColor.STONE.col;
            return MapColor.SNOW.col;
        }

        if (surfY >= 135 && bh.is(BiomeTags.IS_MOUNTAIN)) return MapColor.STONE.col;

        if (bh.is(BiomeTags.IS_FOREST) || bh.is(BiomeTags.IS_TAIGA) || bh.is(BiomeTags.IS_JUNGLE)) {
            return blendRgb(MapColor.PLANT.col, MapColor.GRASS.col, 0.55f);
        }
        if (bh.is(BiomeTags.IS_SAVANNA)) return 0x8F9E38;
        if (bh.is(Biomes.SWAMP) || bh.is(Biomes.MANGROVE_SWAMP)) return 0x4C6B32;
        if (bh.is(Biomes.CHERRY_GROVE)) return 0x9BC45A;

        return MapColor.GRASS.col;
    }

    private static int[] shadeGrid(int[] baseColors, int[] heights, int size) {
        int[] out = new int[size * size];
        for (int gz = 0; gz < size; gz++) {
            for (int gx = 0; gx < size; gx++) {
                int idx = gz * size + gx;
                int base = baseColors[idx];
                if (base == DARK_UNKNOWN) {
                    out[idx] = DARK_UNKNOWN;
                    continue;
                }
                int y = heights[idx];
                int yPrev = (gz > 0 && baseColors[(gz - 1) * size + gx] != DARK_UNKNOWN)
                    ? heights[(gz - 1) * size + gx]
                    : y;
                float shade = y > yPrev ? 1.12f : (y < yPrev ? 0.86f : 1.0f);
                out[idx] = 0xFF000000 | scaleRgb(base & 0xFFFFFF, shade);
            }
        }
        return out;
    }

    private static int scaleRgb(int rgb, float factor) {
        int r = Mth.clamp((int) (((rgb >> 16) & 0xFF) * factor), 0, 255);
        int g = Mth.clamp((int) (((rgb >> 8) & 0xFF) * factor), 0, 255);
        int b = Mth.clamp((int) ((rgb & 0xFF) * factor), 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    private static int blendRgb(int rgbA, int rgbB, float tA) {
        float tB = 1.0f - tA;
        int r = Mth.clamp((int) (((rgbA >> 16) & 0xFF) * tA + ((rgbB >> 16) & 0xFF) * tB), 0, 255);
        int g = Mth.clamp((int) (((rgbA >> 8) & 0xFF) * tA + ((rgbB >> 8) & 0xFF) * tB), 0, 255);
        int b = Mth.clamp((int) ((rgbA & 0xFF) * tA + (rgbB & 0xFF) * tB), 0, 255);
        return (r << 16) | (g << 8) | b;
    }
}
