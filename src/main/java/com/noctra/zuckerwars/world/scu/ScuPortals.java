package com.noctra.zuckerwars.world.scu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
 * update5 SCU sky portals, SCU islands and per-player return origins (one SavedData in the Overworld's storage, so it survives
 * reloads). A portal belongs to an SCU Beacon (dimension + position), sits height_above_beacon blocks above it, opens for
 * opening_seconds, then can be entered by players (swept check through the horizontal disc). Entering = glitch screen for
 * glitch_seconds, then teleport to the portal's main island in the SCU (1:1 x/z of the beacon). The island's centre holds the
 * return portal (upright ring; armed once the player has stepped away from it), which brings the player back on top of the beacon
 * they came through. Falling below void_threshold_y in the SCU drops the player into the Overworld at the build limit above their
 * portal (or their own x/z). The portal closes when its beacon is broken (or found missing in a loaded chunk).
 * Multiple beacons: every portal gets its own main island at its own 1:1 coordinates (islands closer than 2 radii merge).
 * Islands are never removed (the terrain already exists); a reopened portal at the same x/z reuses its island.
 * update6: one shared SCU dimension. Portals keep at least min_portal_distance (200) blocks apart in x/z across all dimensions (TOO_CLOSE);
 * each portal stores its SCU arrival (planArrival): a fresh main island only over unexplored terrain, otherwise the nearest island.
 * Return rings are their own list (one per arrival point, shared when two arrivals would be closer than the minimum).
 */
public final class ScuPortals extends SavedData {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** update6: arrival = SCU ground position this portal leads to (decided when it opens; empty for update5 portals = their island centre). */
    public record Portal(String dim, long beacon, long openedAt, int height, int diameter, int openTicks, java.util.Optional<Long> arrival) {
        public static final Codec<Portal> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dim").forGetter(Portal::dim), Codec.LONG.fieldOf("beacon").forGetter(Portal::beacon),
            Codec.LONG.fieldOf("opened_at").forGetter(Portal::openedAt), Codec.INT.fieldOf("height").forGetter(Portal::height),
            Codec.INT.fieldOf("diameter").forGetter(Portal::diameter), Codec.INT.fieldOf("open_ticks").forGetter(Portal::openTicks),
            Codec.LONG.optionalFieldOf("arrival").forGetter(Portal::arrival)
        ).apply(i, Portal::new));

        public Portal(String dim, long beacon, long openedAt, int height, int diameter, int openTicks) {
            this(dim, beacon, openedAt, height, diameter, openTicks, java.util.Optional.empty());
        }

        public BlockPos beaconPos() { return BlockPos.of(beacon); }
        public Vec3 centre() { BlockPos b = beaconPos(); return new Vec3(b.getX() + 0.5, b.getY() + height + 0.5, b.getZ() + 0.5); }
        public double radius() { return diameter / 2.0; }
        public int age(long now) { return (int) Math.max(0, Math.min(1_000_000, now - openedAt)); }
        public boolean stable(long now) { return now - openedAt >= openTicks; }
    }

    public record Island(int x, int z, int surfaceY, int radius, int dome) {
        public static final Codec<Island> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("x").forGetter(Island::x), Codec.INT.fieldOf("z").forGetter(Island::z),
            Codec.INT.fieldOf("surface_y").forGetter(Island::surfaceY), Codec.INT.fieldOf("radius").forGetter(Island::radius),
            Codec.INT.fieldOf("dome").forGetter(Island::dome)
        ).apply(i, Island::new));

        public BlockPos centre() { return new BlockPos(x, surfaceY, z); }
        /** Return portal ring: upright (plane facing north/south), centred 3.5 blocks above the centre block's top. */
        public Vec3 ringCentre() { return new Vec3(x + 0.5, surfaceY + 1 + RING_RADIUS, z + 0.5); }
    }

    /** update6: SCU return ring (the SCU end of one or more portals); ground = the block the ring stands on. */
    public record Ring(int x, int y, int z) {
        public static final Codec<Ring> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("x").forGetter(Ring::x), Codec.INT.fieldOf("y").forGetter(Ring::y), Codec.INT.fieldOf("z").forGetter(Ring::z)
        ).apply(i, Ring::new));

        public BlockPos ground() { return new BlockPos(x, y, z); }
        public Vec3 centre() { return new Vec3(x + 0.5, y + 1 + RING_RADIUS, z + 0.5); }
        public double distXZ(double px, double pz) { return Math.hypot(px - x, pz - z); }
    }

    public record Origin(String dim, long beacon) {
        public static final Codec<Origin> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dim").forGetter(Origin::dim), Codec.LONG.fieldOf("beacon").forGetter(Origin::beacon)
        ).apply(i, Origin::new));
    }

    public static final Codec<ScuPortals> CODEC = RecordCodecBuilder.create(i -> i.group(
        Portal.CODEC.listOf().optionalFieldOf("portals", List.of()).forGetter(s -> List.copyOf(s.portals)),
        Island.CODEC.listOf().optionalFieldOf("islands", List.of()).forGetter(s -> List.copyOf(s.islands)),
        Codec.unboundedMap(Codec.STRING, Origin.CODEC).optionalFieldOf("origins", Map.of()).forGetter(s -> Map.copyOf(s.origins)),
        Ring.CODEC.listOf().optionalFieldOf("rings").forGetter(s -> java.util.Optional.of(List.copyOf(s.rings)))
    ).apply(i, ScuPortals::new));

    public static final SavedDataType<ScuPortals> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_portals"), ScuPortals::new, CODEC);

    public static final double RING_RADIUS = 3.5;
    public static final int SYNC_INTERVAL = 40;

    /** Immutable island snapshot read by the SCU chunk generator (worldgen threads). */
    public static volatile List<Island> ISLANDS = List.of();

    public enum Result { OPENED, ALREADY_OPEN, INACTIVE, WRONG_DIMENSION, TOO_CLOSE }

    private final List<Portal> portals = new ArrayList<>();
    private final List<Island> islands = new ArrayList<>();
    private final Map<String, Origin> origins = new HashMap<>();
    private final List<Ring> rings = new ArrayList<>();

    // transient per-session state
    record Pending(boolean toScu, @Nullable Portal portal, @Nullable Island island, int ticksLeft) {}
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> DROP_IMMUNE = new HashMap<>();
    private static final Set<UUID> ARMED = new HashSet<>();
    private static final Set<UUID> BEAM_NEEDS_EXIT = new HashSet<>();
    private static final Map<UUID, Long> BEAM_SAFE_FALL = new HashMap<>();
    /** Each player's position at the previous server tick (dimension id + position): swept portal tests survive lag / fast falls. */
    private static final Map<UUID, LastPos> LAST = new HashMap<>();
    record LastPos(String dim, Vec3 pos) {}
    private static int syncTicks;
    private static boolean warned;
    /** Diagnostics: completed teleports (to SCU, back, void drops). */
    public static int toScu, back, drops;

    public ScuPortals() {}

    private ScuPortals(List<Portal> p, List<Island> i, Map<String, Origin> o, java.util.Optional<List<Ring>> r) {
        portals.addAll(p);
        islands.addAll(i);
        origins.putAll(o);
        // update5 data has no rings: every main island had one ring at its centre
        if (r.isPresent()) rings.addAll(r.get());
        else for (Island is : i) rings.add(new Ring(is.x(), is.surfaceY(), is.z()));
    }

    public static ScuPortals get(MinecraftServer server) {
        ScuPortals s = server.overworld().getDataStorage().computeIfAbsent(TYPE);
        if (ISLANDS.size() != s.islands.size()) ISLANDS = List.copyOf(s.islands);
        return s;
    }

    public List<Portal> portals() { return List.copyOf(portals); }
    public List<Island> islands() { return List.copyOf(islands); }
    public @Nullable Origin origin(UUID id) { return origins.get(id.toString()); }
    public List<Ring> rings() { return List.copyOf(rings); }

    public static void register(IEventBus bus) {
        bus.addListener((LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
                try { get(sl.getServer()); } catch (Throwable t) { LOGGER.warn("[Zuckerwars] SCU portal data could not be loaded", t); }
                try { ScuExplored.load(sl.getServer()); } catch (Throwable t) { LOGGER.warn("[Zuckerwars] SCU explored-chunk data could not be loaded", t); }
            }
        });
        bus.addListener((ServerStoppedEvent e) -> { ISLANDS = List.of(); PENDING.clear(); DROP_IMMUNE.clear(); ARMED.clear(); BEAM_NEEDS_EXIT.clear(); BEAM_SAFE_FALL.clear(); LAST.clear(); ScuExplored.clear(); });
        bus.addListener((ServerTickEvent.Post e) -> {
            try { tick(e.getServer()); } catch (Throwable t) {
                if (!warned) LOGGER.warn("[Zuckerwars] SCU portal tick failed (further errors suppressed)", t);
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

    public @Nullable Island islandAt(int x, int z) {
        for (Island i : islands) if (i.x() == x && i.z() == z) return i;
        return null;
    }

    /** Opens a sky portal above an active SCU Beacon (WH1T3 M0N5T3R placed in its payment slot). */
    public static Result open(ServerLevel level, BlockPos beacon) {
        if (ScuDimension.is(level)) return Result.WRONG_DIMENSION;
        if (!(level.getBlockEntity(beacon) instanceof ScuBeaconBlockEntity be) || !be.active()) return Result.INACTIVE;
        ScuPortals s = get(level.getServer());
        if (s.portalAt(level, beacon) != null) return Result.ALREADY_OPEN;
        int height = Math.min(ZuckerwarsConfig.portalHeight(), level.getMaxY() - 3 - beacon.getY());
        if (height < 12) return Result.INACTIVE;
        if (s.moreBlocksNeeded(beacon.getX(), beacon.getZ()) > 0) return Result.TOO_CLOSE;
        BlockPos arrival = s.planArrival(level.getServer(), beacon.getX(), beacon.getZ());
        Portal p = new Portal(dimId(level), beacon.asLong(), level.getGameTime(), height, ZuckerwarsConfig.portalDiameter(), ZuckerwarsConfig.portalOpenTicks(),
            java.util.Optional.of(arrival.asLong()));
        s.portals.add(p);
        s.setDirty();
        sendSky(level, p);
        Vec3 c = Vec3.atCenterOf(beacon);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 4.0f, 0.7f);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2.0f, 0.5f);
        LOGGER.info("[Zuckerwars] SCU sky portal opened above {} in {} (height {}, diameter {})", beacon, p.dim(), height, p.diameter());
        return Result.OPENED;
    }

    // ---------------------------------------------------------------- update6: spacing + arrival planning

    /**
     * update6: how many more blocks (x/z) a new portal at x/z would need to be from the closest existing SCU portal so that the
     * minimum distance (server config, default 200) holds; 0 = allowed. Every dimension counts, because all portals map 1:1 into
     * the one SCU dimension (where their return rings stand), and return rings count too.
     */
    public int moreBlocksNeeded(int x, int z) {
        double min = ZuckerwarsConfig.portalMinDistance();
        if (min <= 0) return 0;
        double best = Double.MAX_VALUE;
        for (Portal p : portals) { BlockPos b = p.beaconPos(); best = Math.min(best, Math.hypot(b.getX() - x, b.getZ() - z)); }
        // a ring standing exactly at this x/z is this spot's own arrival ring (beacon rebuilt after its portal closed): reused, not a conflict
        for (Ring r : rings) { double d = r.distXZ(x, z); if (d >= 1) best = Math.min(best, d); }
        return best >= min ? 0 : (int) Math.ceil(min - best);
    }

    /** GameTests only: forget portals, return rings and main islands within radius (x/z) of a spot (tests of other batches run nearby). */
    public void clearForTest(BlockPos at, double radius) {
        portals.removeIf(p -> Math.hypot(p.beaconPos().getX() - at.getX(), p.beaconPos().getZ() - at.getZ()) <= radius);
        rings.removeIf(r -> r.distXZ(at.getX(), at.getZ()) <= radius);
        if (islands.removeIf(i -> Math.hypot(i.x() - at.getX(), i.z() - at.getZ()) <= radius)) ISLANDS = List.copyOf(islands);
        setDirty();
    }

    /** Pure spacing rule (tests): blocks still missing between two x/z points. */
    public static int moreBlocksNeeded(double dist, double min) { return dist >= min ? 0 : (int) Math.ceil(min - dist); }

    /**
     * update6 step 5: where a new portal at x/z arrives in the SCU (the ground block under its return ring).
     * - Already inside a main island: same x/z on that island.
     * - None of the chunks a fresh main island would change are explored yet (incl. natural islands it would suppress): a new main island
     *   centred on x/z (the very first portal always gets one).
     * - Otherwise: the surface of the nearest island to x/z (natural or main); an existing ring closer than the minimum distance is reused.
     * Without an SCU level (GameTest server) the update5 rule applies: a main island at x/z.
     */
    BlockPos planArrival(MinecraftServer server, int x, int z) {
        int sy = ZuckerwarsConfig.islandSurfaceY();
        for (Island is : islands) {
            if (Math.hypot(is.x() - x, is.z() - z) <= is.radius() - 8) return addRing(new BlockPos(x, is.surfaceY(), z));
        }
        ServerLevel scu = server.getLevel(ScuDimension.LEVEL);
        Island fresh = new Island(x, z, sy, ZuckerwarsConfig.islandRadius(), ZuckerwarsConfig.islandDome());
        if (scu == null || freshIslandAllowed(scu, fresh)) {
            islands.add(fresh);
            ISLANDS = List.copyOf(islands);
            LOGGER.info("[Zuckerwars] SCU main island created at {} {} (y {})", x, z, sy);
            return addRing(new BlockPos(x, sy, z));
        }
        BlockPos near = nearestIsland(scu, x, z);
        for (Ring r : rings) if (r.distXZ(near.getX(), near.getZ()) < ZuckerwarsConfig.portalMinDistance()) {
            LOGGER.info("[Zuckerwars] SCU portal at {} {} shares the existing return ring at {}", x, z, r.ground());
            return r.ground();
        }
        LOGGER.info("[Zuckerwars] SCU terrain at {} {} already explored: portal arrives on the nearest island at {}", x, z, near);
        return addRing(near);
    }

    BlockPos addRing(BlockPos ground) {
        for (Ring r : rings) if (r.x() == ground.getX() && r.z() == ground.getZ()) return r.ground();
        rings.add(new Ring(ground.getX(), ground.getY(), ground.getZ()));
        setDirty();
        return ground;
    }

    /** A fresh main island may be stamped only where no affected chunk has terrain yet (else it would be cut at chunk borders). */
    boolean freshIslandAllowed(ServerLevel scu, Island fresh) {
        if (ScuExplored.anyInCircle(fresh.x(), fresh.z(), fresh.radius(), 4)) return false;
        long salt = ScuNaturalIslands.salt(scu.getChunkSource().randomState());
        double r = fresh.radius() + ScuNaturalIslands.MAX_RADIUS * ScuNaturalIslands.WARP + 30;
        for (ScuNaturalIslands.Natural n : ScuNaturalIslands.near(salt, (int) (fresh.x() - r), (int) (fresh.z() - r), (int) (fresh.x() + r), (int) (fresh.z() + r), islands)) {
            if (!ScuNaturalIslands.suppressed(n, List.of(fresh))) continue;
            if (ScuExplored.anyInCircle(n.x(), n.z(), n.reach(), 4)) return false; // it would vanish from half-generated terrain
        }
        return true;
    }

    /** Nearest island surface (analytic, before trees) to x/z: natural islands and main islands; a platform height as a last resort. */
    BlockPos nearestIsland(ServerLevel scu, int x, int z) {
        long salt = ScuNaturalIslands.salt(scu.getChunkSource().randomState());
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (Island is : islands) {
            double d = Math.hypot(is.x() - x, is.z() - z);
            double edge = Math.max(0, d - (is.radius() - 10));
            if (edge < bestD) {
                double k = d < 1e-6 ? 0 : edge / d;
                bestD = edge;
                best = new BlockPos((int) Math.round(x + (is.x() - x) * k), is.surfaceY(), (int) Math.round(z + (is.z() - z) * k));
            }
        }
        for (int reach = 400; reach <= 1600 && (best == null || bestD > reach / 2.0); reach *= 2) {
            for (ScuNaturalIslands.Natural n : ScuNaturalIslands.near(salt, x - reach, z - reach, x + reach, z + reach, islands)) {
                double d = Math.hypot(n.x() - x, n.z() - z);
                // walk from x/z toward the island centre until the column is solid, then 6 more blocks inland
                int steps = (int) Math.ceil(d);
                for (int i = 0; i <= steps; i += 2) {
                    double k = d < 1e-6 ? 1 : i / d;
                    int px = (int) Math.round(x + (n.x() - x) * k), pz = (int) Math.round(z + (n.z() - z) * k);
                    if (i > bestD) break;
                    int top = ScuNaturalIslands.surfaceAt(salt, px, pz, islands);
                    if (top == Integer.MIN_VALUE) continue;
                    double k2 = d < 1e-6 ? 1 : Math.min(1, (i + 6) / d);
                    int qx = (int) Math.round(x + (n.x() - x) * k2), qz = (int) Math.round(z + (n.z() - z) * k2);
                    int top2 = ScuNaturalIslands.surfaceAt(salt, qx, qz, islands);
                    if (top2 != Integer.MIN_VALUE) { px = qx; pz = qz; top = top2; }
                    bestD = i;
                    best = new BlockPos(px, top, pz);
                    break;
                }
            }
        }
        return best != null ? best : new BlockPos(x, 64, z);
    }

    /** The beacon block is gone: close its portal (if any). */
    public static void onBeaconRemoved(ServerLevel level, BlockPos beacon) {
        ScuPortals s = get(level.getServer());
        Portal p = s.portalAt(level, beacon);
        if (p == null) return;
        s.close(level, p);
    }

    void close(ServerLevel level, Portal p) {
        portals.remove(p);
        setDirty();
        PENDING.values().removeIf(x -> x.portal() == p);
        try {
            PacketDistributor.sendToPlayersInDimension(level, new ScuPortalPayloads.Remove((byte) 0, p.beacon()));
        } catch (Throwable ignored) {}
        Vec3 c = p.centre();
        level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 4.0f, 0.5f);
        LOGGER.info("[Zuckerwars] SCU sky portal above {} in {} closed", p.beaconPos(), p.dim());
    }

    static void sendSky(ServerLevel level, Portal p) {
        if (level.players().isEmpty()) return;
        try {
            PacketDistributor.sendToPlayersInDimension(level, new ScuPortalPayloads.Sync((byte) 0, p.beacon(), p.centre().y, (float) p.radius(), p.age(level.getGameTime()), p.openTicks()));
        } catch (Throwable ignored) {}
    }

    static void sendReturn(ServerPlayer sp, Ring r) {
        Vec3 c = r.centre();
        PacketDistributor.sendToPlayer(sp, new ScuPortalPayloads.Sync((byte) 1, r.ground().asLong(), c.y, (float) RING_RADIUS, 1_000_000, 0));
    }

    static boolean near(ServerPlayer sp, Ring r, double d) { return r.distXZ(sp.getX(), sp.getZ()) < d; }

    // ---------------------------------------------------------------- server tick

    static void tick(MinecraftServer server) {
        ScuPortals s = get(server);
        if (server.getTickCount() % 100 == 0) ScuExplored.flush(server);
        boolean sync = ++syncTicks >= SYNC_INTERVAL;
        if (sync) syncTicks = 0;
        if (sync || server.getTickCount() % 20 == 0) s.validate(server);
        if (sync) {
            for (Portal p : s.portals) { ServerLevel l = level(server, p.dim()); if (l != null) sendSky(l, p); }
            ServerLevel scu = server.getLevel(ScuDimension.LEVEL);
            if (scu != null) for (ServerPlayer sp : scu.players()) for (Ring r : s.rings) if (near(sp, r, 600)) sendReturn(sp, r);
        }
        for (ServerPlayer sp : new ArrayList<>(server.getPlayerList().getPlayers())) {
            if (sp.isSpectator() || !sp.isAlive()) continue;
            s.tickPlayer(server, sp);
        }
        s.liftEntitiesInBeams(server);
        PENDING.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        LAST.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        BEAM_NEEDS_EXIT.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        BEAM_SAFE_FALL.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }

    static boolean near(ServerPlayer sp, Island is, double d) {
        double dx = sp.getX() - is.x(), dz = sp.getZ() - is.z();
        return dx * dx + dz * dz < d * d;
    }

    void validate(MinecraftServer server) {
        for (Iterator<Portal> it = new ArrayList<>(portals).iterator(); it.hasNext();) {
            Portal p = it.next();
            ServerLevel l = level(server, p.dim());
            if (l == null) continue;
            BlockPos b = p.beaconPos();
            if (l.isLoaded(b) && !(l.getBlockEntity(b) instanceof ScuBeaconBlockEntity)) close(l, p);
        }
    }

    void tickPlayer(MinecraftServer server, ServerPlayer sp) {
        UUID id = sp.getUUID();
        Pending pend = PENDING.get(id);
        if (pend != null) {
            if (pend.toScu()) {
                Vec3 v = sp.getDeltaMovement();
                sp.setDeltaMovement(v.x * 0.6, Math.max(v.y, 0.04), v.z * 0.6);
                sp.hurtMarked = true;
                sp.resetFallDistance();
            }
            if (pend.ticksLeft() <= 1) {
                PENDING.remove(id);
                if (pend.toScu()) teleportToScu(server, sp, pend.portal()); else teleportBack(server, sp, pend.island());
            } else PENDING.put(id, new Pending(pend.toScu(), pend.portal(), pend.island(), pend.ticksLeft() - 1));
            return;
        }
        Long imm = DROP_IMMUNE.get(id);
        if (imm != null && (sp.onGround() || sp.isInWater() || server.getTickCount() > imm)) { DROP_IMMUNE.remove(id); imm = null; }
        Long safe = BEAM_SAFE_FALL.get(id);
        if (safe != null) {
            sp.resetFallDistance();
            if (sp.onGround() || sp.isInWater() || server.getTickCount() > safe) BEAM_SAFE_FALL.remove(id);
        }
        ServerLevel lvl = sp.level();
        Vec3 cur = sp.position();
        LastPos lp = LAST.put(id, new LastPos(dimId(lvl), cur));
        Vec3 prev = lp != null && lp.dim().equals(dimId(lvl)) && lp.pos().distanceToSqr(cur) < 64 * 64 ? lp.pos() : cur;
        if (ScuDimension.is(lvl)) {
            if (sp.getY() < ZuckerwarsConfig.voidY()) { if (imm == null) voidDrop(server, sp); return; }
            for (Ring r : rings) {
                Vec3 rc = r.centre();
                Vec3 body = sp.position().add(0, sp.getBbHeight() * 0.5, 0);
                boolean inside = ringCrossed(rc, prev.add(0, sp.getBbHeight() * 0.5, 0), body);
                if (!ARMED.contains(id)) {
                    if (body.distanceTo(rc) > RING_RADIUS + 2.5 && near(sp, r, 320)) ARMED.add(id);
                    continue;
                }
                if (inside) { start(sp, new Pending(false, null, islandNear(r), Math.max(1, ZuckerwarsConfig.portalGlitchTicks()))); return; }
            }
            return;
        }
        if (imm != null) return;
        String d = dimId(lvl);
        long now = lvl.getGameTime();
        boolean inAnyBeam = false;
        for (Portal p : portals) {
            if (!p.dim().equals(d) || !p.stable(now)) continue;
            if (crosses(p, prev, cur, sp.getBbHeight())) { start(sp, new Pending(true, p, null, Math.max(1, ZuckerwarsConfig.portalGlitchTicks()))); return; }
            BlockPos bp = p.beaconPos();
            double bx = bp.getX() + 0.5, bz = bp.getZ() + 0.5;
            double hd = Math.hypot(sp.getX() - bx, sp.getZ() - bz);
            double minY = bp.getY() + 0.5, maxY = p.centre().y + 1.5;
            if (hd <= 1.8 && sp.getY() >= minY && sp.getY() <= maxY) {
                inAnyBeam = true;
                if (!BEAM_NEEDS_EXIT.contains(id)) {
                    Vec3 v = sp.getDeltaMovement();
                    double vx = v.x * 0.75 + (bx - sp.getX()) * 0.08;
                    double vz = v.z * 0.75 + (bz - sp.getZ()) * 0.08;
                    double vy = Math.max(v.y, 0.48);
                    sp.setDeltaMovement(vx, vy, vz);
                    sp.hurtMarked = true;
                    sp.resetFallDistance();
                    sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LEVITATION, 8, 4, true, false, false));
                    BEAM_SAFE_FALL.put(id, (long) server.getTickCount() + 120L);
                }
            }
        }
        if (!inAnyBeam && BEAM_NEEDS_EXIT.contains(id)) {
            boolean nearAny = false;
            for (Portal p : portals) {
                if (!p.dim().equals(d)) continue;
                BlockPos bp = p.beaconPos();
                if (Math.hypot(sp.getX() - (bp.getX() + 0.5), sp.getZ() - (bp.getZ() + 0.5)) <= 2.2) { nearAny = true; break; }
            }
            if (!nearAny) BEAM_NEEDS_EXIT.remove(id);
        }
    }

    /** update7: same swept disc test for any portal centre / radius (ZCU portals). */
    public static boolean crosses(Vec3 c, double radius, Vec3 prev, Vec3 cur, double height) {
        double lo = Math.min(prev.y, cur.y), hi = Math.max(prev.y, cur.y) + height;
        if (c.y < lo - 0.5 || c.y > hi + 0.5) return false;
        double dy = cur.y - prev.y;
        double t = Math.abs(dy) < 1e-6 ? 1.0 : Math.max(0.0, Math.min(1.0, (c.y - prev.y) / dy));
        double x = prev.x + (cur.x - prev.x) * t, z = prev.z + (cur.z - prev.z) * t;
        double r = radius * 0.9, dx = x - c.x, dz = z - c.z;
        return dx * dx + dz * dz <= r * r;
    }

    /** Swept test between the previous and current server-tick positions (lag-proof; a fast fall can move 4+ blocks per tick). */
    public static boolean crosses(Portal p, Vec3 prev, Vec3 cur, double height) {
        Vec3 c = p.centre();
        double lo = Math.min(prev.y, cur.y), hi = Math.max(prev.y, cur.y) + height;
        if (c.y < lo - 0.5 || c.y > hi + 0.5) return false;
        // horizontal position where the path passes the disc plane
        double dy = cur.y - prev.y;
        double t = Math.abs(dy) < 1e-6 ? 1.0 : Math.max(0.0, Math.min(1.0, (c.y - prev.y) / dy));
        double x = prev.x + (cur.x - prev.x) * t, z = prev.z + (cur.z - prev.z) * t;
        double r = p.radius() * 0.9, dx = x - c.x, dz = z - c.z;
        return dx * dx + dz * dz <= r * r;
    }

    /** Upright return ring (plane z = rc.z): the body centre is in the ring or passed through it since the last tick. */
    public static boolean ringCrossed(Vec3 rc, Vec3 prev, Vec3 cur) {
        double a = prev.z - rc.z, b = cur.z - rc.z;
        Vec3 hit;
        if (Math.abs(b) < 0.8) hit = cur;
        else if (a * b < 0) { double t = a / (a - b); hit = prev.lerp(cur, t); }
        else return false;
        return Math.hypot(hit.x - rc.x, hit.y - rc.y) < RING_RADIUS - 0.2;
    }

    /** Swept test: the player's body crossed the portal disc this tick (inside 90 % of its radius). */
    public static boolean crosses(Portal p, ServerPlayer sp) {
        return crosses(p, sp.getX(), sp.getZ(), Math.min(sp.yo, sp.getY()), Math.max(sp.yo, sp.getY()) + sp.getBbHeight());
    }

    public static boolean crosses(Portal p, double x, double z, double yLow, double yHigh) {
        Vec3 c = p.centre();
        double dx = x - c.x, dz = z - c.z, r = p.radius() * 0.9;
        if (dx * dx + dz * dz > r * r) return false;
        return c.y >= yLow - 0.5 && c.y <= yHigh + 0.5;
    }

    static void start(ServerPlayer sp, Pending p) {
        PENDING.put(sp.getUUID(), p);
        PacketDistributor.sendToPlayer(sp, new ScuPortalPayloads.Glitch(p.ticksLeft()));
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.8f, 1.6f);
    }

    public static boolean pending(ServerPlayer sp) { return PENDING.containsKey(sp.getUUID()); }

    /** The main island a ring stands on (for the fallback return position), or null on a natural island. */
    @Nullable Island islandNear(Ring r) {
        for (Island is : islands) if (Math.hypot(is.x() - r.x(), is.z() - r.z()) <= is.radius()) return is;
        return null;
    }

    void teleportToScu(MinecraftServer server, ServerPlayer sp, @Nullable Portal p) {
        ServerLevel scu = server.getLevel(ScuDimension.LEVEL);
        if (scu == null || p == null) { sp.sendOverlayMessage(Component.translatable("message.zuckerwars.scu.missing")); return; }
        BlockPos b = p.beaconPos();
        BlockPos ground;
        if (p.arrival().isPresent()) ground = BlockPos.of(p.arrival().get());
        else { // update5 portal: its main island at the beacon's x/z
            Island is = islandAt(b.getX(), b.getZ());
            if (is == null) {
                is = new Island(b.getX(), b.getZ(), ZuckerwarsConfig.islandSurfaceY(), ZuckerwarsConfig.islandRadius(), ZuckerwarsConfig.islandDome());
                islands.add(is);
                ISLANDS = List.copyOf(islands);
            }
            ground = is.centre();
        }
        Ring ring = null;
        for (Ring r : rings) if (r.x() == ground.getX() && r.z() == ground.getZ()) ring = r;
        if (ring == null) { addRing(ground); ring = new Ring(ground.getX(), ground.getY(), ground.getZ()); }
        origins.put(sp.getUUID().toString(), new Origin(p.dim(), p.beacon()));
        setDirty();
        Vec3 at = prepareArrival(scu, ring.ground());
        ARMED.remove(sp.getUUID());
        sp.teleport(new TeleportTransition(scu, at, Vec3.ZERO, sp.getYRot(), sp.getXRot(), TeleportTransition.DO_NOTHING));
        sp.resetFallDistance();
        sp.removeEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
        BEAM_SAFE_FALL.remove(sp.getUUID());
        scu.playSound(null, at.x, at.y, at.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.5f, 1.4f);
        sendReturn(sp, ring);
        toScu++;
        LOGGER.info("[Zuckerwars] {} entered the SCU at {}", sp.getName().getString(), BlockPos.containing(at));
    }

    /** Loads the island centre, makes sure there is ground and clears trees/plants out of the return ring. Returns the arrival point. */
    public static Vec3 prepareArrival(ServerLevel scu, Island is) { return prepareArrival(scu, is.centre()); }

    public static Vec3 prepareArrival(ServerLevel scu, BlockPos c) {
        scu.getChunk(c.getX() >> 4, c.getZ() >> 4);
        if (scu.getBlockState(c).isAir() || !scu.getBlockState(c).getFluidState().isEmpty()) {
            // the area was generated before this island existed: small fallback platform
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                scu.setBlockAndUpdate(c.offset(dx, 0, dz), Blocks.GRASS_BLOCK.defaultBlockState());
                for (int y = 1; y <= 3; y++) scu.setBlockAndUpdate(c.offset(dx, -y, dz), Blocks.DIRT.defaultBlockState());
            }
        }
        for (int dx = -4; dx <= 4; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 9; y++) {
            BlockPos q = c.offset(dx, y, dz);
            BlockState st = scu.getBlockState(q);
            if (st.isAir()) continue;
            if (st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.canBeReplaced() || st.is(BlockTags.FLOWERS)) scu.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
        }
        return new Vec3(c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5);
    }

    void teleportBack(MinecraftServer server, ServerPlayer sp, @Nullable Island is) {
        Origin o = origins.get(sp.getUUID().toString());
        ServerLevel target = o == null ? null : level(server, o.dim());
        Vec3 at;
        if (target != null) {
            BlockPos b = BlockPos.of(o.beacon());
            target.getChunk(b.getX() >> 4, b.getZ() >> 4);
            if (target.getBlockEntity(b) instanceof ScuBeaconBlockEntity && target.getBlockState(b.above()).getCollisionShape(target, b.above()).isEmpty()
                && target.getBlockState(b.above(2)).getCollisionShape(target, b.above(2)).isEmpty()) {
                at = new Vec3(b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5); // back on top of the beacon, under the sky portal
            } else {
                at = surface(target, b.getX(), b.getZ());
            }
        } else {
            target = server.overworld();
            int x = is != null ? is.x() : sp.getBlockX(), z = is != null ? is.z() : sp.getBlockZ();
            at = surface(target, x, z);
        }
        sp.teleport(new TeleportTransition(target, at, Vec3.ZERO, sp.getYRot(), sp.getXRot(), TeleportTransition.DO_NOTHING));
        sp.resetFallDistance();
        BEAM_NEEDS_EXIT.add(sp.getUUID());
        target.playSound(null, at.x, at.y, at.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.5f, 1.4f);
        back++;
        LOGGER.info("[Zuckerwars] {} returned from the SCU to {} in {}", sp.getName().getString(), BlockPos.containing(at), target.dimension().identifier());
    }

    static Vec3 surface(ServerLevel l, int x, int z) {
        l.getChunk(x >> 4, z >> 4);
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (y <= l.getMinY()) y = l.getSeaLevel() + 1;
        return new Vec3(x + 0.5, y, z + 0.5);
    }

    /** Step 9: lift non-player entities standing in an open SCU beacon beam up toward the SCU portal. */
    void liftEntitiesInBeams(MinecraftServer server) {
        for (Portal p : new ArrayList<>(portals)) {
            ServerLevel l = level(server, p.dim());
            if (l == null || !p.stable(l.getGameTime())) continue;
            BlockPos bp = p.beaconPos();
            double bx = bp.getX() + 0.5, bz = bp.getZ() + 0.5;
            net.minecraft.world.phys.AABB col = new net.minecraft.world.phys.AABB(bx - 1.6, bp.getY() + 0.5, bz - 1.6, bx + 1.6, p.centre().y + 0.5, bz + 1.6);
            for (net.minecraft.world.entity.Entity e : l.getEntities((net.minecraft.world.entity.Entity) null, col,
                    x -> !(x instanceof ServerPlayer) && x.isAlive() && !x.isPassenger())) {
                if (Math.hypot(e.getX() - bx, e.getZ() - bz) > 1.6) continue;
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(v.x * 0.75 + (bx - e.getX()) * 0.08, Math.max(v.y, 0.36), v.z * 0.75 + (bz - e.getZ()) * 0.08);
                e.hurtMarked = true;
                e.resetFallDistance();
            }
        }
    }

    /** Fell into the SCU void: Overworld, build limit, above the portal they came through (Overworld portals) or their own x/z. */
    void voidDrop(MinecraftServer server, ServerPlayer sp) {
        ServerLevel ow = server.overworld();
        Origin o = origins.get(sp.getUUID().toString());
        int x = sp.getBlockX(), z = sp.getBlockZ();
        if (o != null && o.dim().equals(Level.OVERWORLD.identifier().toString())) { BlockPos b = BlockPos.of(o.beacon()); x = b.getX(); z = b.getZ(); }
        Vec3 at = new Vec3(x + 0.5, ow.getMaxY(), z + 0.5);
        sp.teleport(new TeleportTransition(ow, at, Vec3.ZERO, sp.getYRot(), sp.getXRot(), TeleportTransition.DO_NOTHING));
        sp.resetFallDistance();
        DROP_IMMUNE.put(sp.getUUID(), (long) server.getTickCount() + 1200);
        drops++;
        LOGGER.info("[Zuckerwars] {} fell out of the SCU and drops into the Overworld at {}", sp.getName().getString(), BlockPos.containing(at));
    }
}
