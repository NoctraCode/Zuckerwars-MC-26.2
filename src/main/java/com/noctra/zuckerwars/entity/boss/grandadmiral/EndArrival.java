package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.EndPodiumFeature;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * update6: the End arrival is now a satellite. After the death cinematic the storm starts and a Zuckerborg satellite (SatelliteCrash)
 * falls within landing_radius (default 20) blocks of the exit portal on solid ground, shatters and leaves the Satellite Dish; powering
 * the dish with redstone summons the Admiral (see SatelliteDishBlockEntity). The config toggle "Spawn Grand Admiral after Ender Dragon
 * defeat" now controls this satellite event. Repeat kills: every newly killed dragon drops one satellite, except while a dish from an
 * earlier crash still stands in the End (no pile of dishes at the portal; tracked in "dishes", cleaned lazily when the spot is loaded).
 * Legacy saves in the update3 CUBE stage finish their cube as before.
 *
 * update3 item 4: End arrival. When an ender dragon dies in the End (config "Spawn Grand Admiral after Ender Dragon defeat", default
 * on) this runs once for that dragon: after the death cinematic a visual-only lightning storm (no fire, no damage) starts around the
 * exit portal and the Zuckerborg Cube descends ~16 blocks from it; the cube shatters and reveals the Admiral (5-minute enderman truce).
 * State (handled dragons, stage, timers, landing spot, cube id) is SavedData, so a save/reload resumes the sequence instead of
 * repeating or losing it. Every step is guarded: a failure ends the sequence instead of crashing the server.
 */
public final class EndArrival extends SavedData {
    public static final int IDLE = 0, WAITING = 1, CUBE = 2, SATELLITE = 3;
    static final int MAX_HANDLED = 64;

    int stage;
    int ticks;
    BlockPos landing = BlockPos.ZERO;
    Optional<UUID> cube = Optional.empty();
    final List<UUID> handled = new ArrayList<>();
    Optional<UUID> satellite = Optional.empty();
    final List<BlockPos> dishes = new ArrayList<>();
    int missingTicks;

    public static final Codec<EndArrival> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT.optionalFieldOf("stage", 0).forGetter(m -> m.stage),
        Codec.INT.optionalFieldOf("ticks", 0).forGetter(m -> m.ticks),
        BlockPos.CODEC.optionalFieldOf("landing", BlockPos.ZERO).forGetter(m -> m.landing),
        UUIDUtil.CODEC.optionalFieldOf("cube").forGetter(m -> m.cube),
        UUIDUtil.CODEC.listOf().optionalFieldOf("handled", List.of()).forGetter(m -> List.copyOf(m.handled)),
        UUIDUtil.CODEC.optionalFieldOf("satellite").forGetter(m -> m.satellite),
        BlockPos.CODEC.listOf().optionalFieldOf("dishes", List.of()).forGetter(m -> List.copyOf(m.dishes))
    ).apply(i, EndArrival::new));

    public static final SavedDataType<EndArrival> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "end_arrival"), EndArrival::new, CODEC);

    public EndArrival() {}

    private EndArrival(int stage, int ticks, BlockPos landing, Optional<UUID> cube, List<UUID> handled, Optional<UUID> satellite, List<BlockPos> dishes) {
        this.stage = stage < IDLE || stage > SATELLITE ? IDLE : stage;
        this.satellite = satellite;
        this.dishes.addAll(dishes);
        this.ticks = ticks;
        this.landing = landing;
        this.cube = cube;
        this.handled.addAll(handled);
    }

    public static EndArrival get(MinecraftServer server) { return server.getDataStorage().computeIfAbsent(TYPE); }

    public static void register(IEventBus bus) {
        bus.addListener(EndArrival::onDeath);
        bus.addListener(EndArrival::onServerTick);
        bus.addListener(EndArrival::onLeave);
    }

    static int delayTicks() { return AdmiralTuning.i("update3_end_arrival.delay_after_dragon_death_ticks", 220); }

    static void onDeath(LivingDeathEvent e) {
        try {
            if (!(e.getEntity() instanceof EnderDragon dragon) || !(dragon.level() instanceof ServerLevel sl)) return;
            if (sl.dimension() != Level.END || !ZuckerwarsConfig.spawnAfterDragon()) return;
            get(sl.getServer()).start(dragon.getUUID());
        } catch (Throwable t) {
            LogUtils.getLogger().warn("Zuckerwars: End arrival trigger failed", t);
        }
    }

    /** Fallback for /kill (EnderDragon#kill removes it without dying): a dragon removed as KILLED in the End also counts. */
    static void onLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) {
        try {
            if (!(e.getEntity() instanceof EnderDragon dragon) || !(e.getLevel() instanceof ServerLevel sl)) return;
            if (dragon.getRemovalReason() != Entity.RemovalReason.KILLED || sl.dimension() != Level.END || !ZuckerwarsConfig.spawnAfterDragon()) return;
            get(sl.getServer()).start(dragon.getUUID());
        } catch (Throwable t) {
            LogUtils.getLogger().warn("Zuckerwars: End arrival trigger failed", t);
        }
    }

    /** Begins the sequence for one dragon (idempotent: a dragon is handled once, and only one sequence runs at a time). */
    public boolean start(UUID dragon) {
        if (handled.contains(dragon) || stage != IDLE) return false;
        handled.add(dragon);
        while (handled.size() > MAX_HANDLED) handled.remove(0);
        stage = WAITING;
        ticks = 0;
        cube = Optional.empty();
        satellite = Optional.empty();
        setDirty();
        LogUtils.getLogger().info("Zuckerwars: ender dragon {} defeated, satellite arrival scheduled", dragon);
        return true;
    }

    public int stage() { return stage; }

    void cubeFinished(UUID id) {
        if (cube.isPresent() && cube.get().equals(id)) finish();
    }

    void finish() {
        stage = IDLE;
        ticks = 0;
        cube = Optional.empty();
        satellite = Optional.empty();
        setDirty();
    }

    public void satelliteDone(UUID id) {
        if (satellite.isPresent() && satellite.get().equals(id)) finish();
    }

    public void dishPlaced(BlockPos p) {
        if (!dishes.contains(p)) dishes.add(p.immutable());
        while (dishes.size() > 16) dishes.remove(0);
        setDirty();
    }

    public void dishGone(BlockPos p) { if (dishes.remove(p)) setDirty(); }

    public List<BlockPos> dishes() { return List.copyOf(dishes); }

    /** True while a dish from an earlier crash still stands (unloaded spots count as standing; gone ones are forgotten). */
    boolean dishStanding(ServerLevel end) {
        boolean any = false;
        for (java.util.Iterator<BlockPos> it = dishes.iterator(); it.hasNext(); ) {
            BlockPos p = it.next();
            if (!end.isLoaded(p)) { any = true; continue; }
            if (end.getBlockState(p).is(com.noctra.zuckerwars.registry.ModBlocks.SATELLITE_DISH.get())) any = true;
            else { it.remove(); setDirty(); }
        }
        return any;
    }

    /** Launches the satellite now (also used by GameTests / commands). */
    public com.noctra.zuckerwars.entity.satellite.SatelliteCrash launchSatellite(ServerLevel end, BlockPos at) {
        landing = at;
        BlockPos podium = EndPodiumFeature.getLocation(BlockPos.ZERO);
        net.minecraft.core.Direction facing = net.minecraft.core.Direction.getApproximateNearest(podium.getX() - at.getX(), 0, podium.getZ() - at.getZ());
        if (facing.getAxis().isVertical()) facing = net.minecraft.core.Direction.NORTH;
        var s = com.noctra.zuckerwars.entity.satellite.SatelliteCrash.launch(end, at, facing, ZuckerwarsConfig.satFallTicks());
        satellite = Optional.of(s.getUUID());
        stage = SATELLITE;
        ticks = 0;
        missingTicks = 0;
        setDirty();
        LogUtils.getLogger().info("Zuckerwars: Zuckerborg satellite falling toward {}", at);
        return s;
    }

    static void onServerTick(ServerTickEvent.Post e) {
        try {
            ServerLevel end = e.getServer().getLevel(Level.END);
            if (end == null) return;
            EndArrival m = get(e.getServer());
            if (m.stage != IDLE) m.tick(end);
        } catch (Throwable t) {
            LogUtils.getLogger().warn("Zuckerwars: End arrival tick failed; sequence cancelled", t);
            try { get(e.getServer()).finish(); } catch (Throwable ignored) {}
        }
    }

    void tick(ServerLevel end) {
        ticks++;
        if (ticks % 20 == 0) setDirty();
        if (stage == WAITING) {
            if (ticks < delayTicks()) {
                if (ticks > delayTicks() - 80) storm(end, ticks);
                return;
            }
            if (dishStanding(end)) {
                LogUtils.getLogger().info("Zuckerwars: a satellite dish from an earlier crash still stands in the End; no new satellite");
                finish();
                return;
            }
            launchSatellite(end, findLanding(end));
            return;
        }
        if (stage == SATELLITE) {
            if (!end.areEntitiesLoaded(ChunkPos.pack(landing))) return;
            if (ticks <= AdmiralTuning.i("update3_end_arrival.storm_ticks", 300)) storm(end, ticks);
            Entity se = satellite.map(end::getEntity).orElse(null);
            if (se == null) {
                if (++missingTicks > 100) finish();
            } else missingTicks = 0;
            return;
        }
        // CUBE stage: only advance while the landing area's entities are loaded (the cube cannot tick otherwise)
        long chunk = ChunkPos.pack(landing);
        if (!end.areEntitiesLoaded(chunk)) return;
        int stormTicks = AdmiralTuning.i("update3_end_arrival.storm_ticks", 300);
        if (ticks <= stormTicks) storm(end, ticks);
        Entity ce = cube.map(end::getEntity).orElse(null);
        if (ce == null) {
            if (++missingTicks > 100) finish(); // removed by a command or lost: end the sequence instead of waiting forever
        } else missingTicks = 0;
    }

    /** Visual-only lightning around the landing spot / exit portal (no fire, no damage); the bolts bring their own thunder. */
    void storm(ServerLevel end, int t) {
        RandomSource r = end.getRandom();
        if (t % (3 + r.nextInt(6)) != 0) return;
        BlockPos centre = stage == CUBE || stage == SATELLITE ? landing : EndPodiumFeature.getLocation(BlockPos.ZERO);
        int n = 1 + r.nextInt(2);
        for (int i = 0; i < n; i++) {
            double ang = r.nextDouble() * Math.PI * 2, dist = 6 + r.nextDouble() * 58;
            int x = centre.getX() + (int) Math.round(Math.cos(ang) * dist), z = centre.getZ() + (int) Math.round(Math.sin(ang) * dist);
            BlockPos at = new BlockPos(x, 0, z);
            if (!end.isPositionEntityTicking(at)) continue;
            int y = end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y <= end.getMinY() + 1) y = centre.getY() + r.nextInt(20) - 5; // over the void: strike mid-air near island height
            LightningBolt bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(end, EntitySpawnReason.EVENT);
            if (bolt == null) continue;
            bolt.setVisualOnly(true);
            bolt.snapTo(x + 0.5, y, z + 0.5);
            end.addFreshEntity(bolt);
        }
    }

    /**
     * update6: a landing spot within landing_radius (default 20) of the exit portal: solid sturdy top, roughly flat 5x5, the dish's
     * clearance free above, at least 7 blocks from the portal centre. Tries 12 directions at 3 distances, then a fallback.
     */
    static BlockPos findLanding(ServerLevel end) {
        BlockPos podium = EndPodiumFeature.getLocation(BlockPos.ZERO);
        int r = Math.max(8, ZuckerwarsConfig.satLandingRadius());
        int base = end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, podium.getX(), podium.getZ());
        double off = end.getRandom().nextDouble() * Math.PI * 2;
        for (int dist : new int[] {Math.max(7, (int) Math.round(r * 0.65)), Math.max(7, (int) Math.round(r * 0.85)), r}) {
            for (int k = 0; k < 12; k++) {
                double a = off + Math.PI * 2 * k / 12;
                int x = podium.getX() + (int) Math.round(Math.cos(a) * dist), z = podium.getZ() + (int) Math.round(Math.sin(a) * dist);
                if (landingOk(end, x, z)) return new BlockPos(x, end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            }
        }
        int fx = podium.getX() + Math.max(7, r * 2 / 3), fz = podium.getZ();
        return new BlockPos(fx, Math.max(end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fx, fz), Math.max(base, 60)), fz);
    }

    static boolean landingOk(ServerLevel end, int x, int z) {
        int y = end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= end.getMinY() + 5) return false;
        BlockPos ground = new BlockPos(x, y - 1, z);
        if (!end.getBlockState(ground).isFaceSturdy(end, ground, net.minecraft.core.Direction.UP)) return false;
        if (end.getBlockState(ground).is(net.minecraft.world.level.block.Blocks.BEDROCK)) return false;
        for (int dx = -2; dx <= 2; dx += 2) for (int dz = -2; dz <= 2; dz += 2)
            if (Math.abs(end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - y) > 1) return false;
        for (int i = 0; i <= com.noctra.zuckerwars.block.dish.SatelliteDishBlock.CLEARANCE; i++)
            if (!end.getBlockState(new BlockPos(x, y + i, z)).canBeReplaced()) return false;
        return true;
    }
}
