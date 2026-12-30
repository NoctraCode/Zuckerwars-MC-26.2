package com.noctra.zuckerwars.world.zcu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.ScuPortalPayloads;
import com.noctra.zuckerwars.simulation.SimulationDimension;
import com.noctra.zuckerwars.world.scu.ScuDimension;
import com.noctra.zuckerwars.world.scu.ScuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * update7 ZCU sky portals (Logical AI Core in a ZCU Beacon) leading to the Simulation, and the Simulation's main islands.
 * Mirrors the SCU portal rules: height_above_beacon (default 16), opening animation, glitch screen, swept crossing test, a return
 * ring at the arrival point, void drop to the Overworld, closed when the beacon breaks, min_portal_distance between ZCU portals.
 * Arrival: 1:1 x/z on the island at that spot; if that column has no island, a main island is created there.
 * disableZcuDimension (server, default false): opening refused (core kept, message), portals stop teleporting, players inside the
 * Simulation are returned safely to the Overworld surface.
 */
public final class ZcuPortals extends SavedData {
    private static final Logger LOGGER = LogUtils.getLogger();

    public record Portal(String dim, long beacon, long openedAt, int height, int diameter, int openTicks, long arrival) {
        public static final Codec<Portal> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dim").forGetter(Portal::dim), Codec.LONG.fieldOf("beacon").forGetter(Portal::beacon),
            Codec.LONG.fieldOf("opened_at").forGetter(Portal::openedAt), Codec.INT.fieldOf("height").forGetter(Portal::height),
            Codec.INT.fieldOf("diameter").forGetter(Portal::diameter), Codec.INT.fieldOf("open_ticks").forGetter(Portal::openTicks),
            Codec.LONG.fieldOf("arrival").forGetter(Portal::arrival)
        ).apply(i, Portal::new));

        public BlockPos beaconPos() { return BlockPos.of(beacon); }
        public Vec3 centre() { BlockPos b = beaconPos(); return new Vec3(b.getX() + 0.5, b.getY() + height + 0.5, b.getZ() + 0.5); }
        public double radius() { return diameter / 2.0; }
        public int age(long now) { return (int) Math.max(0, Math.min(1_000_000, now - openedAt)); }
        public boolean stable(long now) { return now - openedAt >= openTicks; }
        public BlockPos arrivalPos() { return BlockPos.of(arrival); }
    }

    public record Origin(String dim, long beacon) {
        public static final Codec<Origin> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dim").forGetter(Origin::dim), Codec.LONG.fieldOf("beacon").forGetter(Origin::beacon)
        ).apply(i, Origin::new));
    }

    /** update10 Step 6: chunk radius 1 around Simulation portal = 3x3 = 9 chunks total. */
    public static final int SIM_PORTAL_CHUNK_RADIUS = 1;

    public static final Codec<ZcuPortals> CODEC = RecordCodecBuilder.create(i -> i.group(
        Portal.CODEC.listOf().optionalFieldOf("portals", List.of()).forGetter(s -> List.copyOf(s.portals)),
        ScuPortals.Island.CODEC.listOf().optionalFieldOf("islands", List.of()).forGetter(s -> List.copyOf(s.islands)),
        ScuPortals.Ring.CODEC.listOf().optionalFieldOf("rings", List.of()).forGetter(s -> List.copyOf(s.rings)),
        Codec.unboundedMap(Codec.STRING, Origin.CODEC).optionalFieldOf("origins", Map.of()).forGetter(s -> Map.copyOf(s.origins)),
        Codec.BOOL.optionalFieldOf("visited_simulation", false).forGetter(s -> s.visitedSimulation),
        Codec.LONG.optionalFieldOf("forced_portal_pos", Long.MIN_VALUE).forGetter(s -> s.forcedPortalPos)
    ).apply(i, ZcuPortals::new));

    public static final SavedDataType<ZcuPortals> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zcu_portals"), ZcuPortals::new, CODEC);
    public static final double RING_RADIUS = ScuPortals.RING_RADIUS;
    public static volatile List<ScuPortals.Island> ISLANDS = List.of();

    public enum Result { OPENED, ALREADY_OPEN, INACTIVE, WRONG_DIMENSION, TOO_CLOSE, DISABLED, MISSING }

    private final List<Portal> portals = new ArrayList<>();
    private final List<ScuPortals.Island> islands = new ArrayList<>();
    private final List<ScuPortals.Ring> rings = new ArrayList<>();
    private final Map<String, Origin> origins = new HashMap<>();
    private boolean visitedSimulation;
    private long forcedPortalPos = Long.MIN_VALUE;
    private transient @Nullable BlockPos activeForcedCenter;

    record Pending(int kind, @Nullable Portal portal, ScuPortals.Ring ring, int ticksLeft) {}
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> DROP_IMMUNE = new HashMap<>();
    private static final Map<UUID, Long> ENTITY_COOLDOWN = new HashMap<>();
    private static final Set<UUID> NEEDS_EXIT = new HashSet<>();
    private static final Map<UUID, String> ENTITY_NEEDS_EXIT = new HashMap<>();
    record LastPos(String dim, Vec3 pos) {}
    private static final Map<UUID, LastPos> LAST = new HashMap<>();
    private static int syncTicks;
    private static boolean warned;
    private static boolean disabledKnown = false, lastDisabled = false;
    public static int toSim, back, drops, evicted;

    public ZcuPortals() {}

    private ZcuPortals(List<Portal> p, List<ScuPortals.Island> i, List<ScuPortals.Ring> r, Map<String, Origin> o, boolean visited, long forcedPos) {
        portals.addAll(p); islands.addAll(i); rings.addAll(r); origins.putAll(o);
        this.visitedSimulation = visited;
        this.forcedPortalPos = forcedPos;
    }

    public boolean hasVisitedSimulation() { return visitedSimulation; }
    public boolean isSimPortalChunksForced() { return activeForcedCenter != null; }

    /** Records first travel into the Simulation and applies/persists the 3x3 (9-chunk) force-load. */
    public void recordFirstSimulationTravel(ServerLevel sim, BlockPos arrivalPos) {
        boolean changed = !visitedSimulation || forcedPortalPos == Long.MIN_VALUE;
        visitedSimulation = true;
        if (forcedPortalPos == Long.MIN_VALUE) {
            forcedPortalPos = arrivalPos.asLong();
        }
        if (changed) setDirty();
        syncPortalChunkLoading(sim.getServer());
    }

    /** Ensures the 3x3 (9 chunks, radius 1) around the Simulation portal are force-loaded iff enabled & visited. */
    public void syncPortalChunkLoading(MinecraftServer server) {
        ServerLevel sim = server.getLevel(SimulationDimension.LEVEL);
        if (sim == null) return;
        boolean want = visitedSimulation && ZuckerwarsConfig.simPortalChunkLoad() && !ZuckerwarsConfig.zcuDimensionDisabled();
        BlockPos desiredCenter = null;
        if (want) {
            if (forcedPortalPos != Long.MIN_VALUE) {
                desiredCenter = BlockPos.of(forcedPortalPos);
            } else if (!rings.isEmpty()) {
                desiredCenter = rings.get(0).ground();
                forcedPortalPos = desiredCenter.asLong();
                setDirty();
            }
        }
        if (desiredCenter == null) {
            if (activeForcedCenter != null) {
                com.noctra.zuckerwars.world.EntityChunkLoader.setSimPortalChunks(sim, activeForcedCenter, SIM_PORTAL_CHUNK_RADIUS, false);
                activeForcedCenter = null;
            }
            return;
        }
        if (activeForcedCenter != null && !activeForcedCenter.equals(desiredCenter)) {
            com.noctra.zuckerwars.world.EntityChunkLoader.setSimPortalChunks(sim, activeForcedCenter, SIM_PORTAL_CHUNK_RADIUS, false);
            activeForcedCenter = null;
        }
        if (activeForcedCenter == null) {
            com.noctra.zuckerwars.world.EntityChunkLoader.setSimPortalChunks(sim, desiredCenter, SIM_PORTAL_CHUNK_RADIUS, true);
            activeForcedCenter = desiredCenter;
        }
    }

    public static ZcuPortals get(MinecraftServer server) {
        ZcuPortals s = server.overworld().getDataStorage().computeIfAbsent(TYPE);
        if (ISLANDS.size() != s.islands.size()) ISLANDS = List.copyOf(s.islands);
        return s;
    }

    public List<Portal> portals() { return List.copyOf(portals); }
    public List<ScuPortals.Ring> rings() { return List.copyOf(rings); }
    public List<ScuPortals.Island> islands() { return List.copyOf(islands); }

    public static void register(IEventBus bus) {
        bus.addListener((LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
                try { get(sl.getServer()); } catch (Throwable t) { LOGGER.warn("[Zuckerwars] ZCU portal data could not be loaded", t); }
            }
        });
        bus.addListener((ServerStoppedEvent e) -> { ISLANDS = List.of(); PENDING.clear(); DROP_IMMUNE.clear(); ENTITY_COOLDOWN.clear(); NEEDS_EXIT.clear(); ENTITY_NEEDS_EXIT.clear(); LAST.clear(); disabledKnown = false; });
        bus.addListener((ServerTickEvent.Post e) -> {
            try { tick(e.getServer()); } catch (Throwable t) {
                if (!warned) LOGGER.warn("[Zuckerwars] ZCU portal tick failed (further errors suppressed)", t);
                warned = true;
            }
        });
    }

    static String dimId(Level level) { return level.dimension().identifier().toString(); }

    static @Nullable ServerLevel level(MinecraftServer s, String dim) {
        try { return s.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dim))); } catch (Throwable t) { return null; }
    }

    public @Nullable Portal portalAt(Level level, BlockPos beacon) {
        String d = dimId(level);
        for (Portal p : portals) if (p.beacon() == beacon.asLong() && p.dim().equals(d)) return p;
        return null;
    }

    public static String messageKey(Result r) {
        return switch (r) {
            case OPENED -> "message.zuckerwars.zcu.portal_opened";
            case ALREADY_OPEN -> "message.zuckerwars.zcu.portal_already_open";
            case INACTIVE -> "message.zuckerwars.zcu.portal_inactive";
            case WRONG_DIMENSION -> "message.zuckerwars.zcu.portal_wrong_dimension";
            case TOO_CLOSE -> "message.zuckerwars.zcu.portal_too_close";
            case DISABLED -> "message.zuckerwars.zcu.dimension_disabled";
            case MISSING -> "message.zuckerwars.zcu.missing";
        };
    }

    /** Opens a ZCU portal above an active ZCU Beacon (Logical AI Core in its payment slot). */
    public static Result open(ServerLevel level, BlockPos beacon) {
        if (ZuckerwarsConfig.zcuDimensionDisabled()) return Result.DISABLED;
        if (level.getServer().getLevel(SimulationDimension.LEVEL) == null) return Result.MISSING;
        if (SimulationDimension.is(level) || ScuDimension.is(level)) return Result.WRONG_DIMENSION;
        if (!(level.getBlockEntity(beacon) instanceof ScuBeaconBlockEntity be) || !be.isZcu() || !be.active()) return Result.INACTIVE;
        ZcuPortals s = get(level.getServer());
        if (s.portalAt(level, beacon) != null) return Result.ALREADY_OPEN;
        int height = Math.min(ZuckerwarsConfig.zcuPortalHeight(), level.getMaxY() - 3 - beacon.getY());
        if (height < 1) return Result.INACTIVE;
        if (s.moreBlocksNeeded(beacon.getX(), beacon.getZ()) > 0) return Result.TOO_CLOSE;
        BlockPos arrival = s.planArrival(level.getServer(), beacon.getX(), beacon.getZ());
        Portal p = new Portal(dimId(level), beacon.asLong(), level.getGameTime(), height, ZuckerwarsConfig.zcuPortalDiameter(), ZuckerwarsConfig.zcuPortalOpenTicks(), arrival.asLong());
        s.portals.add(p);
        s.setDirty();
        sendSky(level, p);
        level.playSound(null, beacon.getX() + 0.5, beacon.getY() + 0.5, beacon.getZ() + 0.5, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 4.0f, 0.5f);
        LOGGER.info("[Zuckerwars] ZCU portal opened above {} in {} (height {}, arrival {})", beacon, p.dim(), height, arrival);
        return Result.OPENED;
    }

    public int moreBlocksNeeded(int x, int z) {
        double min = ZuckerwarsConfig.zcuPortalMinDistance();
        if (min <= 0) return 0;
        double best = Double.MAX_VALUE;
        for (Portal p : portals) { BlockPos b = p.beaconPos(); best = Math.min(best, Math.hypot(b.getX() - x, b.getZ() - z)); }
        for (ScuPortals.Ring r : rings) { double d = r.distXZ(x, z); if (d >= 1) best = Math.min(best, d); }
        return best >= min ? 0 : (int) Math.ceil(min - best);
    }

    /** 1:1 arrival: the surface at x/z if an island is there (already generated), else the nearest island within 400 blocks, else a new main island. */
    BlockPos planArrival(MinecraftServer server, int x, int z) {
        ServerLevel sim = server.getLevel(SimulationDimension.LEVEL);
        for (ScuPortals.Island is : islands) {
            if (Math.hypot(is.x() - x, is.z() - z) <= is.radius()) return new BlockPos(x, is.surfaceY(), z);
        }
        if (sim != null && sim.hasChunk(x >> 4, z >> 4)) {
            int y = sim.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (y > sim.getMinY() + 1) return new BlockPos(x, y - 1, z);
            BlockPos near = nearestSurface(sim, x, z, 400);
            if (near != null) return near;
        } else if (sim != null) {
            long salt = com.noctra.zuckerwars.simulation.SimulationChunkGenerator.SALT;
            if (salt != Long.MIN_VALUE) {
                int top = com.noctra.zuckerwars.world.scu.ScuNaturalIslands.surfaceAt(salt, x, z, islands);
                if (top != Integer.MIN_VALUE) return new BlockPos(x, top, z);
            }
        }
        ScuPortals.Island is = new ScuPortals.Island(x, z, ZuckerwarsConfig.islandSurfaceY(), ZuckerwarsConfig.islandRadius(), ZuckerwarsConfig.islandDome());
        islands.add(is);
        ISLANDS = List.copyOf(islands);
        setDirty();
        return is.centre();
    }

    static @Nullable BlockPos nearestSurface(ServerLevel sim, int x, int z, int max) {
        for (int r = 8; r <= max; r += 8) {
            for (int a = 0; a < 32; a++) {
                int qx = x + (int) Math.round(Math.cos(a * Math.PI / 16) * r), qz = z + (int) Math.round(Math.sin(a * Math.PI / 16) * r);
                if (!sim.hasChunk(qx >> 4, qz >> 4)) sim.getChunk(qx >> 4, qz >> 4);
                int y = sim.getHeight(Heightmap.Types.MOTION_BLOCKING, qx, qz);
                if (y > sim.getMinY() + 1) return new BlockPos(qx, y - 1, qz);
            }
        }
        return null;
    }

    public static void onBeaconRemoved(ServerLevel level, BlockPos beacon) {
        ZcuPortals s = get(level.getServer());
        Portal p = s.portalAt(level, beacon);
        if (p != null) s.close(level, p);
    }

    void close(ServerLevel level, Portal p) {
        portals.remove(p);
        setDirty();
        PENDING.values().removeIf(x -> x.portal() == p);
        try {
            PacketDistributor.sendToPlayersInDimension(level, new ScuPortalPayloads.Remove((byte) 2, p.beacon()));
        } catch (Throwable ignored) {}
        LOGGER.info("[Zuckerwars] ZCU portal above {} in {} closed", p.beaconPos(), p.dim());
    }

    static void sendSky(ServerLevel level, Portal p) {
        if (level.players().isEmpty()) return;
        try {
            PacketDistributor.sendToPlayersInDimension(level, new ScuPortalPayloads.Sync((byte) 2, p.beacon(), p.centre().y, (float) p.radius(), p.age(level.getGameTime()), p.openTicks()));
        } catch (Throwable ignored) {}
    }

    static void sendReturn(ServerPlayer sp, ScuPortals.Ring r) {
        PacketDistributor.sendToPlayer(sp, new ScuPortalPayloads.Sync((byte) 3, r.ground().asLong(), r.centre().y, (float) RING_RADIUS, 1_000_000, 0));
    }

    // ---------------------------------------------------------------- tick

    static void tick(MinecraftServer server) {
        ZcuPortals s = get(server);
        boolean disabled = ZuckerwarsConfig.zcuDimensionDisabled();
        boolean sync = ++syncTicks >= 40;
        if (sync) syncTicks = 0;
        if (sync || server.getTickCount() % 20 == 0) {
            for (Portal p : new ArrayList<>(s.portals)) {
                ServerLevel l = level(server, p.dim());
                if (l == null) continue;
                BlockPos b = p.beaconPos();
                if (l.isLoaded(b) && !(l.getBlockEntity(b) instanceof ScuBeaconBlockEntity be && be.isZcu())) s.close(l, p);
            }
        }
        if (sync && !disabled) {
            for (Portal p : s.portals) { ServerLevel l = level(server, p.dim()); if (l != null) sendSky(l, p); }
            ServerLevel sim = server.getLevel(SimulationDimension.LEVEL);
            if (sim != null) for (ServerPlayer sp : sim.players()) for (ScuPortals.Ring r : s.rings) if (r.distXZ(sp.getX(), sp.getZ()) < 600) sendReturn(sp, r);
        }
        if (disabled && (!disabledKnown || !lastDisabled)) {
            // just disabled: hide the portals on clients and cancel pending transits into the Simulation
            try {
                for (Portal p : s.portals) { ServerLevel l = level(server, p.dim()); if (l != null) PacketDistributor.sendToPlayersInDimension(l, new ScuPortalPayloads.Remove((byte) 2, p.beacon())); }
                PENDING.entrySet().removeIf(e -> e.getValue().kind() == 0);
            } catch (Throwable ignored) {}
        }
        disabledKnown = true;
        lastDisabled = disabled;
        ServerLevel sim = server.getLevel(SimulationDimension.LEVEL);
        for (ServerPlayer sp : new ArrayList<>(server.getPlayerList().getPlayers())) {
            if (SimulationDimension.is(sp.level()) && disabled) { s.evict(server, sp); continue; }
            if (sp.isSpectator() || !sp.isAlive()) continue;
            s.tickPlayer(server, sp, disabled);
        }
        if (server.getTickCount() % 20 == 0) s.syncPortalChunkLoading(server);
        if (!disabled && server.getTickCount() % 4 == 0) s.tickEntities(server);
        PENDING.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        LAST.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        NEEDS_EXIT.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }

    /** disableZcuDimension: a player inside the Simulation goes back to the Overworld surface at the same x/z (safe, no fall). */
    void evict(MinecraftServer server, ServerPlayer sp) {
        ServerLevel ow = server.overworld();
        PENDING.remove(sp.getUUID());
        Vec3 at = surface(ow, sp.getBlockX(), sp.getBlockZ());
        sp.teleport(new TeleportTransition(ow, at, Vec3.ZERO, sp.getYRot(), sp.getXRot(), TeleportTransition.DO_NOTHING));
        sp.resetFallDistance();
        markArrived(sp, ow, at);
        if (sp.connection != null) sp.sendSystemMessage(Component.translatable("message.zuckerwars.zcu.dimension_disabled_returned"));
        evicted++;
        LOGGER.info("[Zuckerwars] {} was returned from the disabled Simulation to the Overworld at {}", sp.getName().getString(), BlockPos.containing(at));
    }

    void tickPlayer(MinecraftServer server, ServerPlayer sp, boolean disabled) {
        UUID id = sp.getUUID();
        Pending pend = PENDING.get(id);
        if (pend != null) {
            if (pend.ticksLeft() <= 1) {
                PENDING.remove(id);
                if (pend.kind() == 0) { if (!disabled) teleportToSim(server, sp, pend.portal()); }
                else teleportBack(server, sp);
            } else PENDING.put(id, new Pending(pend.kind(), pend.portal(), pend.ring(), pend.ticksLeft() - 1));
            return;
        }
        Long imm = DROP_IMMUNE.get(id);
        if (imm != null && (sp.onGround() || sp.isInWater() || server.getTickCount() > imm)) { DROP_IMMUNE.remove(id); imm = null; }
        ServerLevel lvl = sp.level();
        Vec3 cur = sp.position();
        LastPos lp = LAST.put(id, new LastPos(dimId(lvl), cur));
        Vec3 prev = lp != null && lp.dim().equals(dimId(lvl)) && lp.pos().distanceToSqr(cur) < 16 * 16 ? lp.pos() : cur;
        Vec3 body = sp.position().add(0, sp.getBbHeight() * 0.5, 0);
        if (SimulationDimension.is(lvl)) {
            if (sp.getY() < ZuckerwarsConfig.voidY()) { if (imm == null) voidDrop(server, sp); return; }
            if (disabled) return;
            if (NEEDS_EXIT.contains(id)) {
                boolean insideAny = false;
                for (ScuPortals.Ring r : rings) {
                    if (body.distanceTo(r.centre()) <= RING_RADIUS + 1.5) { insideAny = true; break; }
                }
                if (!insideAny) NEEDS_EXIT.remove(id);
                return;
            }
            for (ScuPortals.Ring r : rings) {
                if (omniCrosses(r.centre(), RING_RADIUS, prev, cur, sp.getBbHeight())) {
                    start(sp, new Pending(1, null, r, Math.max(1, ZuckerwarsConfig.zcuPortalGlitchTicks())));
                    return;
                }
            }
            return;
        }
        if (imm != null || disabled) return;
        String d = dimId(lvl);
        long now = lvl.getGameTime();
        if (NEEDS_EXIT.contains(id)) {
            boolean insideAny = false;
            for (Portal p : portals) {
                if (!p.dim().equals(d) || !p.stable(now)) continue;
                if (body.distanceTo(p.centre()) <= p.radius() + 1.5) { insideAny = true; break; }
            }
            if (!insideAny) NEEDS_EXIT.remove(id);
            return;
        }
        for (Portal p : portals) {
            if (!p.dim().equals(d) || !p.stable(now)) continue;
            if (omniCrosses(p.centre(), p.radius(), prev, cur, sp.getBbHeight())) { start(sp, new Pending(0, p, null, Math.max(1, ZuckerwarsConfig.zcuPortalGlitchTicks()))); return; }
        }
    }

    static void start(ServerPlayer sp, Pending p) {
        PENDING.put(sp.getUUID(), p);
        if (sp.connection != null) PacketDistributor.sendToPlayer(sp, new ScuPortalPayloads.Glitch(p.ticksLeft()));
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    void teleportToSim(MinecraftServer server, ServerPlayer sp, @Nullable Portal p) {
        ServerLevel sim = server.getLevel(SimulationDimension.LEVEL);
        if (sim == null || p == null) { if (sp.connection != null) sp.sendOverlayMessage(Component.translatable("message.zuckerwars.zcu.missing")); return; }
        BlockPos ground = p.arrivalPos();
        ScuPortals.Ring ring = null;
        for (ScuPortals.Ring r : rings) if (r.x() == ground.getX() && r.z() == ground.getZ()) ring = r;
        if (ring == null) {
            sim.getChunk(ground.getX() >> 4, ground.getZ() >> 4);
            int y = sim.getHeight(Heightmap.Types.MOTION_BLOCKING, ground.getX(), ground.getZ());
            if (y > sim.getMinY() + 1) ground = new BlockPos(ground.getX(), y - 1, ground.getZ());
            else ground = ensurePlatform(sim, ground);
            ring = new ScuPortals.Ring(ground.getX(), ground.getY(), ground.getZ());
            rings.add(ring);
        }
        origins.put(sp.getUUID().toString(), new Origin(p.dim(), p.beacon()));
        setDirty();
        Vec3 at = ScuPortals.prepareArrival(sim, ring.ground());
        sp.teleport(new TeleportTransition(sim, at, Vec3.ZERO, sp.getYRot(), sp.getXRot(), TeleportTransition.DO_NOTHING));
        sp.resetFallDistance();
        markArrived(sp, sim, at);
        sim.playSound(null, at.x, at.y, at.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.5f, 0.8f);
        sendReturn(sp, ring);
        recordFirstSimulationTravel(sim, ring.ground());
        toSim++;
        LOGGER.info("[Zuckerwars] {} entered the Simulation at {}", sp.getName().getString(), BlockPos.containing(at));
    }

    /** No ground at the arrival (island generated before it existed): a small 7x7 platform. */
    static BlockPos ensurePlatform(ServerLevel sim, BlockPos g) {
        int y = g.getY() > sim.getMinY() + 1 ? g.getY() : ZuckerwarsConfig.islandSurfaceY();
        BlockPos c = new BlockPos(g.getX(), y, g.getZ());
        var stone = com.noctra.zuckerwars.simulation.SimulationContent.simulated(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var grass = com.noctra.zuckerwars.simulation.SimulationContent.simulated(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            if (dx * dx + dz * dz > 10) continue;
            for (int dy = -2; dy <= 0; dy++) sim.setBlock(c.offset(dx, dy, dz), dy == 0 ? grass : stone, 2);
            for (int dy = 1; dy <= 4; dy++) if (!sim.getBlockState(c.offset(dx, dy, dz)).isAir()) sim.setBlock(c.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        return c;
    }

    void teleportBack(MinecraftServer server, ServerPlayer sp) {
        Origin o = origins.get(sp.getUUID().toString());
        ServerLevel target = server.overworld();
        int x = sp.getBlockX(), z = sp.getBlockZ();
        Vec3 at;
        if (o != null) {
            ServerLevel l = level(server, o.dim());
            BlockPos b = BlockPos.of(o.beacon());
            if (l != null) target = l;
            x = b.getX(); z = b.getZ();
            at = new Vec3(x + 0.5, b.getY() + 1, z + 0.5);
            target.getChunk(x >> 4, z >> 4);
            if (!target.getBlockState(BlockPos.containing(at)).isAir() || !target.getBlockState(BlockPos.containing(at).above()).isAir()) at = surface(target, x, z);
        } else at = surface(target, x, z);
        sp.teleport(new TeleportTransition(target, at, Vec3.ZERO, sp.getYRot(), sp.getXRot(), TeleportTransition.DO_NOTHING));
        sp.resetFallDistance();
        markArrived(sp, target, at);
        back++;
    }

    static Vec3 surface(ServerLevel l, int x, int z) {
        l.getChunk(x >> 4, z >> 4);
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (y <= l.getMinY()) y = l.getSeaLevel() + 1;
        return new Vec3(x + 0.5, y, z + 0.5);
    }

    void voidDrop(MinecraftServer server, ServerPlayer sp) {
        ServerLevel ow = server.overworld();
        Origin o = origins.get(sp.getUUID().toString());
        int x = sp.getBlockX(), z = sp.getBlockZ();
        if (o != null && o.dim().equals(Level.OVERWORLD.identifier().toString())) { BlockPos b = BlockPos.of(o.beacon()); x = b.getX(); z = b.getZ(); }
        Vec3 dropAt = new Vec3(x + 0.5, ow.getMaxY(), z + 0.5);
        sp.teleport(new TeleportTransition(ow, dropAt, Vec3.ZERO, sp.getYRot(), sp.getXRot(), TeleportTransition.DO_NOTHING));
        sp.resetFallDistance();
        markArrived(sp, ow, dropAt);
        DROP_IMMUNE.put(sp.getUUID(), (long) server.getTickCount() + 1200);
        drops++;
    }

    static void markArrived(ServerPlayer sp, ServerLevel destLevel, Vec3 at) {
        UUID id = sp.getUUID();
        NEEDS_EXIT.add(id);
        LAST.put(id, new LastPos(dimId(destLevel), at));
    }

    public static boolean needsExit(UUID id) { return NEEDS_EXIT.contains(id) || ENTITY_NEEDS_EXIT.containsKey(id); }

    /** GameTests only. */
    public void clearForTest() { portals.clear(); rings.clear(); PENDING.clear(); NEEDS_EXIT.clear(); ENTITY_NEEDS_EXIT.clear(); ENTITY_COOLDOWN.clear(); LAST.clear(); setDirty(); }

    /** update8: omni-angle 3D spherical radius check so players and entities entering from any angle teleport cleanly. */
    public static boolean omniCrosses(Vec3 centre, double radius, Vec3 prev, Vec3 cur, double height) {
        double r = radius + 0.5;
        double r2 = r * r;
        Vec3 a = prev.add(0, height * 0.5, 0);
        Vec3 b = cur.add(0, height * 0.5, 0);
        if (b.distanceToSqr(centre) <= r2 || a.distanceToSqr(centre) <= r2) return true;
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-8) return false;
        double t = Math.max(0.0, Math.min(1.0, centre.subtract(a).dot(ab) / len2));
        Vec3 closest = a.add(ab.scale(t));
        return closest.distanceToSqr(centre) <= r2;
    }

    /** update8: teleport non-player entities entering a ZCU portal or return ring from any angle (must leave & re-enter after arrival). */
    void tickEntities(MinecraftServer server) {
        long nowTick = server.getTickCount();
        ENTITY_COOLDOWN.values().removeIf(exp -> nowTick > exp);
        // Clear ENTITY_NEEDS_EXIT only once the arrived entity leaves every portal/ring teleport area in its arrival dimension
        if (!ENTITY_NEEDS_EXIT.isEmpty()) {
            var it = ENTITY_NEEDS_EXIT.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                ServerLevel el = level(server, entry.getValue());
                if (el == null) { it.remove(); continue; }
                net.minecraft.world.entity.Entity ent = el.getEntity(entry.getKey());
                if (ent == null || !ent.isAlive()) { it.remove(); continue; }
                Vec3 body = ent.position().add(0, ent.getBbHeight() * 0.5, 0);
                boolean insideAny = false;
                if (SimulationDimension.is(el)) {
                    for (ScuPortals.Ring ring : rings) {
                        if (body.distanceTo(ring.centre()) <= RING_RADIUS + 1.5) { insideAny = true; break; }
                    }
                } else {
                    String ed = dimId(el);
                    long now = el.getGameTime();
                    for (Portal p : portals) {
                        if (!p.dim().equals(ed) || !p.stable(now)) continue;
                        if (body.distanceTo(p.centre()) <= p.radius() + 1.5) { insideAny = true; break; }
                    }
                }
                if (!insideAny) it.remove();
            }
        }
        ServerLevel sim = server.getLevel(SimulationDimension.LEVEL);
        if (sim != null) {
            for (Portal p : new ArrayList<>(portals)) {
                ServerLevel src = level(server, p.dim());
                if (src == null || !p.stable(src.getGameTime())) continue;
                Vec3 c = p.centre();
                double r = p.radius() + 0.5;
                net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r);
                for (net.minecraft.world.entity.Entity e : src.getEntities((net.minecraft.world.entity.Entity) null, box,
                        x -> !(x instanceof ServerPlayer) && x.isAlive() && x.canUsePortal(false))) {
                    if (ENTITY_NEEDS_EXIT.containsKey(e.getUUID()) || ENTITY_COOLDOWN.containsKey(e.getUUID())) continue;
                    // Step 11: Zuckerborg-affiliated mobs already in the Overworld do not return through Zuckerborg portals
                    if (src.dimension().equals(Level.OVERWORLD) && ZuckerwarsConfig.zborgStayInOverworld()
                            && com.noctra.zuckerwars.simulation.ZborgFaction.isAffiliated(e)) continue;
                    Vec3 body = e.position().add(0, e.getBbHeight() * 0.5, 0);
                    if (body.distanceToSqr(c) > r * r) continue;
                    BlockPos arr = p.arrivalPos();
                    Vec3 dest = new Vec3(arr.getX() + 0.5, arr.getY() + 1.2, arr.getZ() + 0.5);
                    ENTITY_COOLDOWN.put(e.getUUID(), nowTick + 10L);
                    ENTITY_NEEDS_EXIT.put(e.getUUID(), dimId(sim));
                    e.teleport(new TeleportTransition(sim, dest, Vec3.ZERO, e.getYRot(), e.getXRot(), TeleportTransition.DO_NOTHING));
                }
            }
            // Return rings in the Simulation -> Overworld
            ServerLevel ow = server.overworld();
            for (ScuPortals.Ring ring : new ArrayList<>(rings)) {
                Vec3 rc = ring.centre();
                double r = RING_RADIUS + 0.5;
                net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(rc.x - r, rc.y - r, rc.z - r, rc.x + r, rc.y + r, rc.z + r);
                for (net.minecraft.world.entity.Entity e : sim.getEntities((net.minecraft.world.entity.Entity) null, box,
                        x -> !(x instanceof ServerPlayer) && x.isAlive() && x.canUsePortal(false))) {
                    if (ENTITY_NEEDS_EXIT.containsKey(e.getUUID()) || ENTITY_COOLDOWN.containsKey(e.getUUID())) continue;
                    Vec3 body = e.position().add(0, e.getBbHeight() * 0.5, 0);
                    if (body.distanceToSqr(rc) > r * r) continue;
                    Vec3 dest = surface(ow, ring.ground().getX(), ring.ground().getZ());
                    ENTITY_COOLDOWN.put(e.getUUID(), nowTick + 10L);
                    ENTITY_NEEDS_EXIT.put(e.getUUID(), dimId(ow));
                    e.teleport(new TeleportTransition(ow, dest, Vec3.ZERO, e.getYRot(), e.getXRot(), TeleportTransition.DO_NOTHING));
                }
            }
        }
    }

    /** update8: returns centres of all open ZCU portals / return rings in this level (used by Step 11 portal seeking). */
    public static List<Vec3> openPortalCentres(ServerLevel level) {
        if (ZuckerwarsConfig.zcuDimensionDisabled()) return List.of();
        ZcuPortals s = get(level.getServer());
        List<Vec3> out = new ArrayList<>();
        if (SimulationDimension.is(level)) {
            for (ScuPortals.Ring r : s.rings) out.add(r.centre());
        } else {
            String d = dimId(level);
            long now = level.getGameTime();
            for (Portal p : s.portals) if (p.dim().equals(d) && p.stable(now)) out.add(p.centre());
        }
        return out;
    }
}
