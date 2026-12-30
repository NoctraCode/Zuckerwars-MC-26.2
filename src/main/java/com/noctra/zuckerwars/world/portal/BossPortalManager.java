package com.noctra.zuckerwars.world.portal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.world.EntityChunkLoader;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Grand Admiral (7x10) and Zuckerborg Airship Galleon (17x26) pursuit portals. Persistent (SavedData) so cleanup survives restarts.
 * Never replaces unbreakable blocks or block entities (those cells are skipped).
 * Build (dual-side, identical schedule): frame on ticks 0..59, interior on ticks 60..99, READY at tick 100.
 * Transport: any entity touching an interior block of a READY pair is queued and teleported at the end of the server tick
 * to the other side's arrival point (out along the side normal); portal cooldown 100 ticks prevents ping-pong.
 */
public final class BossPortalManager extends SavedData {
    public static final int WIDTH = 7, HEIGHT = 10;
    public static final int GALLEON_WIDTH = 17, GALLEON_HEIGHT = 26;
    public static final int FRAME_BLOCKS = 30, INTERIOR_BLOCKS = 40;
    public static final int BUILD_TICKS = 100, TRANSPORT_COOLDOWN = 100, CLEANUP_AFTER_TRANSIT = 300;
    public static final int READY_TIMEOUT = 1200, HARD_TIMEOUT = 3600;

    /** One side of a pair: frame bottom-left corner, plane axis, arrival normal sign, and portal dimensions (default 7x10). */
    public record Side(ResourceKey<Level> dim, BlockPos base, Direction.Axis axis, int normal, int width, int height) {
        public Side(ResourceKey<Level> dim, BlockPos base, Direction.Axis axis, int normal) {
            this(dim, base, axis, normal, WIDTH, HEIGHT);
        }

        public static final Codec<Side> CODEC = RecordCodecBuilder.create(i -> i.group(
            Level.RESOURCE_KEY_CODEC.fieldOf("dim").forGetter(Side::dim),
            BlockPos.CODEC.fieldOf("base").forGetter(Side::base),
            Codec.BOOL.fieldOf("axisX").forGetter(s -> s.axis == Direction.Axis.X),
            Codec.INT.fieldOf("normal").forGetter(Side::normal),
            Codec.INT.optionalFieldOf("width", WIDTH).forGetter(Side::width),
            Codec.INT.optionalFieldOf("height", HEIGHT).forGetter(Side::height)
        ).apply(i, (d, b, ax, n, w, h) -> new Side(d, b, ax ? Direction.Axis.X : Direction.Axis.Z, n >= 0 ? 1 : -1, Math.max(5, w), Math.max(5, h))));

        public int frameCount() { return 2 * width + 2 * (height - 2); }
        public int interiorCount() { return (width - 2) * (height - 2); }
        public boolean isLarge() { return width > WIDTH || height > HEIGHT; }

        public BlockPos at(int u, int v) {
            return axis == Direction.Axis.X ? base.offset(u, v, 0) : base.offset(0, v, u);
        }
        public Vec3 normalVec() { return axis == Direction.Axis.X ? new Vec3(0, 0, normal) : new Vec3(normal, 0, 0); }
        /** Centre of the interior plane at interior floor height (v = 1). */
        public Vec3 floorCentre() { return Vec3.atBottomCenterOf(at(width / 2, 1)); }
        public Vec3 centre() { return Vec3.atCenterOf(at(width / 2, 1)).add(0, (height - 3) * 0.5, 0); }
        public Vec3 arrival() {
            double offset = isLarge() ? 6.0 : 2.0;
            return floorCentre().add(normalVec().scale(offset));
        }
        public float arrivalYaw() { Vec3 n = normalVec(); return (float) (Mth.atan2(n.z, n.x) * Mth.RAD_TO_DEG) - 90.0f; }
        public AABB interiorBox() { return new AABB(Vec3.atLowerCornerOf(at(1, 1)), Vec3.atLowerCornerOf(at(width - 2, height - 2)).add(1, 1, 1)); }
        public AABB envelope() { return interiorBox().inflate(1.0).expandTowards(normalVec().scale(isLarge() ? 6 : 2)); }

        public boolean isFrame(int u, int v) { return u == 0 || u == width - 1 || v == 0 || v == height - 1; }

        /** Frame build order: bottom row centre-out, both pillars upward together, top row outside-in. */
        public List<BlockPos> frameOrder() {
            List<BlockPos> out = new ArrayList<>(frameCount());
            int mid = width / 2;
            out.add(at(mid, 0));
            for (int d = 1; d <= mid; d++) {
                if (mid - d >= 0) out.add(at(mid - d, 0));
                if (mid + d < width) out.add(at(mid + d, 0));
            }
            for (int v = 1; v < height - 1; v++) {
                out.add(at(0, v));
                out.add(at(width - 1, v));
            }
            for (int d = 0; d < mid; d++) {
                out.add(at(d, height - 1));
                out.add(at(width - 1 - d, height - 1));
            }
            if (width % 2 == 1) out.add(at(mid, height - 1));
            return out;
        }

        /** Interior fill order: bottom-up, rows left to right. */
        public List<BlockPos> interiorOrder() {
            List<BlockPos> out = new ArrayList<>(interiorCount());
            for (int v = 1; v < height - 1; v++) for (int u = 1; u < width - 1; u++) out.add(at(u, v));
            return out;
        }

        public BlockState interiorState(BlockPos p) {
            int u = axis == Direction.Axis.X ? p.getX() - base.getX() : p.getZ() - base.getZ();
            int v = p.getY() - base.getY();
            int innerW = Math.max(1, width - 2);
            int innerH = Math.max(1, height - 2);
            int pu = Mth.clamp(((u - 1) * 5) / innerW, 0, 4);
            int pv = Mth.clamp(((v - 1) * 8) / innerH, 0, 7);
            return ModBlocks.BOSS_PORTAL.get().defaultBlockState().setValue(BossPortalBlock.AXIS, axis)
                .setValue(BossPortalBlock.PU, pu).setValue(BossPortalBlock.PV, pv);
        }

        public Set<Long> chunks() {
            Set<Long> out = new HashSet<>();
            AABB e = envelope().inflate(1);
            for (int x = Mth.floor(e.minX) >> 4; x <= Mth.floor(e.maxX) >> 4; x++)
                for (int z = Mth.floor(e.minZ) >> 4; z <= Mth.floor(e.maxZ) >> 4; z++) out.add(net.minecraft.world.level.ChunkPos.pack(x, z));
            return out;
        }
    }

    public enum Stage { WAITING, BUILDING, READY }

    public static final class Pair {
        public long id;
        public Side origin, dest;
        public UUID boss;
        public Stage stage = Stage.WAITING;
        public int tick;
        public int closeAt = -1;
        public boolean bossPassed;

        static final Codec<Pair> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("id").forGetter(p -> p.id),
            Side.CODEC.fieldOf("origin").forGetter(p -> p.origin),
            Side.CODEC.fieldOf("dest").forGetter(p -> p.dest),
            UUIDUtil.CODEC.fieldOf("boss").forGetter(p -> p.boss),
            Codec.STRING.fieldOf("stage").forGetter(p -> p.stage.name()),
            Codec.INT.fieldOf("tick").forGetter(p -> p.tick),
            Codec.INT.fieldOf("closeAt").forGetter(p -> p.closeAt),
            Codec.BOOL.fieldOf("passed").forGetter(p -> p.bossPassed)
        ).apply(i, (id, o, d, b, st, t, c, pa) -> {
            Pair p = new Pair();
            p.id = id; p.origin = o; p.dest = d; p.boss = b; p.tick = t; p.closeAt = c; p.bossPassed = pa;
            try { p.stage = Stage.valueOf(st); } catch (IllegalArgumentException ex) { p.stage = Stage.BUILDING; }
            return p;
        }));

        public Side side(boolean originSide) { return originSide ? origin : dest; }
        public int framePlaced() {
            if (stage == Stage.WAITING) return 0;
            int total = origin.frameCount();
            if (tick >= 60) return total;
            return Math.min(total, (int) Math.ceil((Math.min(tick, 60) + 1) * (double) total / 60.0));
        }
        public int interiorPlaced() {
            if (stage == Stage.WAITING || tick < 60) return 0;
            int total = origin.interiorCount();
            if (tick >= 100) return total;
            return Mth.clamp((int) Math.ceil((tick - 59) * (double) total / 40.0), 0, total);
        }
    }

    public static final Codec<BossPortalManager> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.fieldOf("nextId").forGetter(m -> m.nextId),
        Pair.CODEC.listOf().fieldOf("pairs").forGetter(m -> List.copyOf(m.pairs.values()))
    ).apply(i, BossPortalManager::new));

    public static final SavedDataType<BossPortalManager> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "boss_portals"), BossPortalManager::new, CODEC);

    /** Callback for the boss when it arrives through its own portal (set by the boss package; avoids a hard dependency). */
    public static volatile @Nullable Consumer<ArrivalInfo> BOSS_ARRIVAL_HOOK;
    public static final List<Consumer<ArrivalInfo>> ARRIVAL_HOOKS = new CopyOnWriteArrayList<>();
    public record ArrivalInfo(Entity entity, Side exit, long pairId) {}

    private long nextId = 1;
    private final Map<Long, Pair> pairs = new LinkedHashMap<>();
    // transient
    private final Map<String, Long> index = new HashMap<>();
    private boolean indexDirty = true;
    private final Map<UUID, Long> cooldownUntil = new HashMap<>();
    private final Map<UUID, PendingTransport> pending = new LinkedHashMap<>();
    private long serverTicks;
    private boolean ticketsRestored;

    private record PendingTransport(ResourceKey<Level> from, long pairId, boolean fromOrigin) {}

    public BossPortalManager() {}

    private BossPortalManager(long nextId, List<Pair> list) {
        this.nextId = nextId;
        for (Pair p : list) pairs.put(p.id, p);
    }

    public static BossPortalManager get(MinecraftServer server) { return server.getDataStorage().computeIfAbsent(TYPE); }

    static {
        EntityChunkLoader.KEEP_BLOCK.add((level, owner) -> {
            BossPortalManager m = get(level.getServer());
            for (Pair p : m.pairs.values()) {
                if ((p.origin.dim == level.dimension() && p.origin.base.equals(owner)) || (p.dest.dim == level.dimension() && p.dest.base.equals(owner))) return true;
            }
            return false;
        });
    }

    /** Touch the class so its static init registers the ticket validator before levels load. */
    public static void bootstrap() {}

    private static String key(ResourceKey<Level> dim, BlockPos p) { return dim.identifier() + "|" + p.asLong(); }

    private void rebuildIndex() {
        index.clear();
        for (Pair p : pairs.values()) for (Side s : new Side[] {p.origin, p.dest}) {
            for (int u = 0; u < s.width(); u++) for (int v = 0; v < s.height(); v++) index.put(key(s.dim, s.at(u, v)), p.id);
        }
        indexDirty = false;
    }

    /** True if a live pair owns this cell (frame or interior). */
    public boolean owns(ServerLevel level, BlockPos pos) {
        if (indexDirty) rebuildIndex();
        return index.containsKey(key(level.dimension(), pos));
    }

    public @Nullable Pair pairAt(ServerLevel level, BlockPos pos) {
        if (indexDirty) rebuildIndex();
        Long id = index.get(key(level.dimension(), pos));
        return id == null ? null : pairs.get(id);
    }

    public @Nullable Pair pair(long id) { return pairs.get(id); }

    public @Nullable Pair pairForBoss(UUID boss) {
        for (Pair p : pairs.values()) if (p.boss.equals(boss)) return p;
        return null;
    }

    public int count() { return pairs.size(); }

    /** Registers a pair (stage WAITING until start()). Adds destination + origin chunk tickets right away. */
    public Pair create(MinecraftServer server, UUID boss, Side origin, Side dest) {
        Pair p = new Pair();
        p.id = nextId++;
        p.boss = boss;
        p.origin = origin;
        p.dest = dest;
        pairs.put(p.id, p);
        indexDirty = true;
        tickets(server, p, true);
        setDirty();
        return p;
    }

    public void start(Pair p) {
        if (p.stage == Stage.WAITING) { p.stage = Stage.BUILDING; p.tick = 0; setDirty(); }
    }

    private void tickets(MinecraftServer server, Pair p, boolean add) {
        for (Side s : new Side[] {p.origin, p.dest}) {
            ServerLevel l = server.getLevel(s.dim);
            if (l == null) continue;
            for (long c : s.chunks()) EntityChunkLoader.forceBlock(l, s.base, net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), add);
        }
    }

    /** Server tick (end phase). */
    public void tick(MinecraftServer server) {
        serverTicks++;
        if (!ticketsRestored) {
            ticketsRestored = true;
            for (Pair p : pairs.values()) tickets(server, p, true);
        }
        if (!pending.isEmpty()) runTransports(server);
        if (pairs.isEmpty()) return;
        List<Pair> close = new ArrayList<>();
        for (Pair p : List.copyOf(pairs.values())) {
            ServerLevel ol = server.getLevel(p.origin.dim), dl = server.getLevel(p.dest.dim);
            if (ol == null || dl == null) { close.add(p); continue; }
            if (p.stage == Stage.WAITING) {
                if (++p.tick > 200) close.add(p);
                continue;
            }
            int t = p.tick;
            if (p.stage == Stage.BUILDING) {
                if (t < 60) {
                    List<BlockPos> fo = p.origin.frameOrder();
                    List<BlockPos> fd = p.dest.frameOrder();
                    int total = fo.size();
                    int startIdx = (t * total) / 60;
                    int endIdx = ((t + 1) * total) / 60;
                    for (int i = startIdx; i < endIdx && i < total; i++) {
                        placeFrame(ol, fo.get(i));
                        if (i < fd.size()) placeFrame(dl, fd.get(i));
                        if (i % 5 == 0) {
                            ol.playSound(null, fo.get(i), SoundEvents.STONE_PLACE, SoundSource.HOSTILE, 1.0f, 0.8f);
                            if (i < fd.size()) dl.playSound(null, fd.get(i), SoundEvents.STONE_PLACE, SoundSource.HOSTILE, 1.0f, 0.8f);
                        }
                    }
                } else if (t < 100) {
                    List<BlockPos> io = p.origin.interiorOrder();
                    List<BlockPos> idst = p.dest.interiorOrder();
                    int total = io.size();
                    int k = t - 60;
                    int startIdx = (k * total) / 40;
                    int endIdx = ((k + 1) * total) / 40;
                    for (int i = startIdx; i < endIdx && i < total; i++) {
                        BlockPos a = io.get(i);
                        placeInterior(ol, a, p.origin.interiorState(a));
                        if (i < idst.size()) {
                            BlockPos b = idst.get(i);
                            placeInterior(dl, b, p.dest.interiorState(b));
                        }
                    }
                }
                if (t >= 99) {
                    p.stage = Stage.READY;
                    ol.playSound(null, BlockPos.containing(p.origin.centre()), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 2.0f, 0.7f);
                    dl.playSound(null, BlockPos.containing(p.dest.centre()), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 2.0f, 0.7f);
                }
            }
            p.tick++;
            if (p.bossPassed && p.closeAt >= 0 && p.tick >= p.closeAt) close.add(p);
            else if (!p.bossPassed && p.stage == Stage.READY && p.tick > BUILD_TICKS + READY_TIMEOUT) close.add(p);
            else if (p.tick > HARD_TIMEOUT) close.add(p);
            if (p.tick % 20 == 0) setDirty();
        }
        for (Pair p : close) remove(server, p);
        if (serverTicks % 200 == 0) cooldownUntil.values().removeIf(v -> v < serverTicks);
    }

    /** Placement guard shared by build and destination search: never unbreakable blocks, never block entities. */
    public static boolean replaceable(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        if (pos.getY() < level.getMinY() || pos.getY() >= level.getMaxY()) return false;
        BlockState s = level.getBlockState(pos);
        if (s.is(ModBlocks.BOSS_PORTAL.get())) return false;
        if (s.hasBlockEntity() || level.getBlockEntity(pos) != null) return false;
        return s.getDestroySpeed(level, pos) >= 0;
    }

    private static void placeFrame(ServerLevel level, BlockPos pos) {
        if (level.getBlockState(pos).is(Blocks.LAPIS_BLOCK)) return;
        if (replaceable(level, pos)) level.setBlock(pos, Blocks.LAPIS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static void placeInterior(ServerLevel level, BlockPos pos, BlockState state) {
        if (replaceable(level, pos)) level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    /** Remove both sides (lapis never drops: plain setBlock to air) and release tickets. Safe to call repeatedly. */
    public void remove(MinecraftServer server, Pair p) {
        if (pairs.remove(p.id) == null) return;
        for (Side s : new Side[] {p.origin, p.dest}) {
            ServerLevel l = server.getLevel(s.dim);
            if (l == null) continue;
            for (BlockPos q : s.interiorOrder()) if (l.isLoaded(q) && l.getBlockState(q).is(ModBlocks.BOSS_PORTAL.get())) l.setBlock(q, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            for (BlockPos q : s.frameOrder()) if (l.isLoaded(q) && l.getBlockState(q).is(Blocks.LAPIS_BLOCK)) l.setBlock(q, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        tickets(server, p, false);
        indexDirty = true;
        setDirty();
    }

    public void abortForBoss(MinecraftServer server, UUID boss) {
        for (Pair p : List.copyOf(pairs.values())) if (p.boss.equals(boss)) remove(server, p);
    }

    public void removeAll(MinecraftServer server) {
        for (Pair p : List.copyOf(pairs.values())) remove(server, p);
    }

    // ---------------------------------------------------------------- transport

    public void onEntityInside(ServerLevel level, BlockPos pos, Entity entity) {
        if (entity.isPassenger() || !entity.isAlive() || entity.isRemoved()) return;
        // update20: mounted airship turrets/cannons and airship part hitboxes travel atomically with their host ship.
        if (entity instanceof com.noctra.zuckerwars.entity.airship.AirshipMountableTurret mt && mt.getMountedAirshipId() != null) return;
        if (entity instanceof com.noctra.zuckerwars.entity.airship.AirshipPartEntity) return;
        if (entity.isVehicle() && !(entity instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg)) return;
        if (entity.isOnPortalCooldown() || pending.containsKey(entity.getUUID())) return;
        Long cd = cooldownUntil.get(entity.getUUID());
        if (cd != null && cd > serverTicks) return;
        Pair p = pairAt(level, pos);
        if (p == null || p.stage != Stage.READY) return;
        boolean fromOrigin = p.origin.dim == level.dimension() && p.origin.interiorBox().inflate(0.01).contains(Vec3.atCenterOf(pos));
        pending.put(entity.getUUID(), new PendingTransport(level.dimension(), p.id, fromOrigin));
    }

    /** Immediate transport request (boss walk-in timeout). */
    public boolean forceTransport(Entity entity, long pairId) {
        Pair p = pairs.get(pairId);
        if (p == null || p.stage != Stage.READY || !(entity.level() instanceof ServerLevel)) return false;
        boolean fromOrigin = entity.level().dimension() == p.origin.dim;
        pending.put(entity.getUUID(), new PendingTransport(entity.level().dimension(), pairId, fromOrigin));
        return true;
    }

    private void runTransports(MinecraftServer server) {
        Map<UUID, PendingTransport> todo = new LinkedHashMap<>(pending);
        pending.clear();
        for (Map.Entry<UUID, PendingTransport> e : todo.entrySet()) {
            try {
                PendingTransport t = e.getValue();
                Pair p = pairs.get(t.pairId);
                ServerLevel from = server.getLevel(t.from);
                if (p == null || from == null) continue;
                Entity ent = from.getEntity(e.getKey());
                if (ent == null || !ent.isAlive() || ent.isPassenger()) continue;
                Side exit = p.side(!t.fromOrigin);
                ServerLevel to = server.getLevel(exit.dim);
                if (to == null) continue;
                List<Entity> passengers = List.copyOf(ent.getPassengers());
                if (!passengers.isEmpty()) ent.ejectPassengers();
                Vec3 arr = exit.arrival();
                Vec3 speed = ent instanceof Player ? Vec3.ZERO : exit.normalVec().scale(0.1);
                TeleportTransition tt = new TeleportTransition(to, arr, speed, exit.arrivalYaw(), ent.getXRot(), TeleportTransition.DO_NOTHING);
                Entity moved = ent.teleport(tt);
                if (moved == null) continue;
                moved.setPortalCooldown(TRANSPORT_COOLDOWN);
                cooldownUntil.put(moved.getUUID(), serverTicks + TRANSPORT_COOLDOWN);
                for (Entity pass : passengers) {
                    if (pass == null || !pass.isAlive()) continue;
                    TeleportTransition ptt = new TeleportTransition(to, arr.add(0, 1.0, 0), Vec3.ZERO, exit.arrivalYaw(), pass.getXRot(), TeleportTransition.DO_NOTHING);
                    Entity movedPass = pass.teleport(ptt);
                    if (movedPass != null) {
                        movedPass.setPortalCooldown(TRANSPORT_COOLDOWN);
                        cooldownUntil.put(movedPass.getUUID(), serverTicks + TRANSPORT_COOLDOWN);
                        movedPass.startRiding(moved, true, true);
                    }
                }
                if (moved.getUUID().equals(p.boss) && !p.bossPassed) {
                    p.bossPassed = true;
                    p.closeAt = p.tick + CLEANUP_AFTER_TRANSIT;
                    setDirty();
                }
                if (moved.getUUID().equals(p.boss)) {
                    ArrivalInfo info = new ArrivalInfo(moved, exit, p.id);
                    Consumer<ArrivalInfo> hook = BOSS_ARRIVAL_HOOK;
                    if (hook != null) hook.accept(info);
                    for (Consumer<ArrivalInfo> extra : ARRIVAL_HOOKS) extra.accept(info);
                }
            } catch (RuntimeException ex) {
                Zuckerwars.LOGGER.warn("[zuckerwars] boss portal transport failed for {}", e.getKey(), ex);
            }
        }
    }

    // ---------------------------------------------------------------- placement search

    /** True when the portal plane at this side can be built without touching protected blocks; cost = blocks to replace. */
    public static int planeCost(ServerLevel level, Side s, boolean requireAir) {
        int cost = 0;
        for (int u = 0; u < s.width(); u++) for (int v = 0; v < s.height(); v++) {
            BlockPos q = s.at(u, v);
            if (!replaceable(level, q)) return -1;
            BlockState b = level.getBlockState(q);
            if (!b.isAir() && !b.canBeReplaced()) { if (requireAir) return -1; cost++; }
            if (!b.getFluidState().isEmpty()) { if (requireAir) return -1; cost++; }
        }
        return cost;
    }

    private static boolean envelopeClear(ServerLevel level, Side s, boolean carveAllowed) {
        Vec3 n = s.normalVec();
        for (int layer = 1; layer <= 2; layer++) for (int u = 1; u < s.width() - 1; u++) for (int v = 1; v < s.height() - 1; v++) {
            BlockPos q = s.at(u, v).offset((int) n.x * layer, 0, (int) n.z * layer);
            if (!replaceable(level, q)) return false;
            BlockState b = level.getBlockState(q);
            if (!carveAllowed && (!b.getCollisionShape(level, q).isEmpty() || !b.getFluidState().isEmpty())) return false;
        }
        return true;
    }

    private static Side sideFor(ResourceKey<Level> dim, Vec3 centre, int floorY, Direction.Axis axis, Vec3 faceToward, int width, int height) {
        int cx = Mth.floor(centre.x), cz = Mth.floor(centre.z);
        int half = width / 2;
        BlockPos base = axis == Direction.Axis.X ? new BlockPos(cx - half, floorY - 1, cz) : new BlockPos(cx, floorY - 1, cz - half);
        double d = axis == Direction.Axis.X ? faceToward.z - (cz + 0.5) : faceToward.x - (cx + 0.5);
        return new Side(dim, base, axis, d >= 0 ? 1 : -1, width, height);
    }

    private static Side sideFor(ResourceKey<Level> dim, Vec3 centre, int floorY, Direction.Axis axis, Vec3 faceToward) {
        return sideFor(dim, centre, floorY, axis, faceToward, WIDTH, HEIGHT);
    }

    /**
     * Origin near the boss: 4 blocks in front first (axis snapped to the nearer cardinal), else the best spot within
     * radius (default 16). Cost = blocks to replace; protected blocks reject the candidate. Returns null if none.
     */
    public static @Nullable Side findOrigin(ServerLevel level, Vec3 bossPos, float bossYaw, int radius) {
        double rad = bossYaw * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Side best = null;
        double bestScore = Double.MAX_VALUE;
        int[] dists = {4, 5, 6, 3, 8, 10, 12, 14, 16};
        int[] yaws = {0, 30, -30, 60, -60, 90, -90, 135, -135, 180};
        for (int dist : dists) {
            if (dist > radius) continue;
            for (int yo : yaws) {
                Vec3 dir = fwd.yRot((float) (yo * Mth.DEG_TO_RAD));
                Vec3 c = bossPos.add(dir.scale(dist));
                Direction.Axis axis = Math.abs(dir.x) >= Math.abs(dir.z) ? Direction.Axis.Z : Direction.Axis.X;
                for (int dy : new int[] {0, 1, -1, 2, -2}) {
                    int floorY = Mth.floor(bossPos.y) + dy;
                    Side s = sideFor(level.dimension(), c, floorY, axis, bossPos);
                    int cost = planeCost(level, s, false);
                    if (cost < 0) continue;
                    BlockPos under = s.at(3, 0).below();
                    double score = cost * 2.0 + dist * 0.6 + Math.abs(dy) * 2.0 + Math.abs(yo) / 45.0;
                    if (level.getBlockState(under).isAir()) score += 4;
                    if (score < bestScore) { bestScore = score; best = s; }
                }
            }
            if (best != null && bestScore < 6) break;
        }
        return best;
    }

    /**
     * Mid-air large portal origin in front of a Zuckerborg Airship Galleon (17x26 by default).
     */
    public static @Nullable Side findLargeOrigin(ServerLevel level, Vec3 shipPos, float shipYaw, int width, int height) {
        double rad = shipYaw * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        int minY = level.getMinY() + 4;
        int maxY = level.getMaxY() - height - 4;
        int[] dists = {22, 26, 18, 30, 14};
        int[] yaws = {0, 45, -45, 90, -90, 180};
        for (int dist : dists) {
            for (int yo : yaws) {
                Vec3 dir = fwd.yRot((float) (yo * Mth.DEG_TO_RAD));
                Vec3 c = shipPos.add(dir.scale(dist));
                Direction.Axis axis = Math.abs(dir.x) >= Math.abs(dir.z) ? Direction.Axis.Z : Direction.Axis.X;
                int floorY = Mth.clamp(Mth.floor(shipPos.y), minY, maxY);
                Side s = sideFor(level.dimension(), c, floorY, axis, shipPos, width, height);
                if (planeCost(level, s, false) >= 0) return s;
            }
        }
        return null;
    }

    /**
     * Mid-air large portal destination near the target player for a Zuckerborg Airship Galleon (17x26 by default).
     */
    public static @Nullable Side findLargeDestination(ServerLevel level, Vec3 around, int searchRadius, int width, int height) {
        int minY = level.getMinY() + 8;
        int maxY = level.getMaxY() - height - 4;
        int[] radii = {28, 38, 20, Math.min(48, Math.max(20, searchRadius))};
        int[] ups = {18, 26, 12, 34, 6};
        for (int up : ups) {
            int y = Mth.clamp(Mth.floor(around.y) + up, minY, maxY);
            for (int r : radii) {
                for (int k = 0; k < 8; k++) {
                    double a = (Math.PI * 2.0 * k) / 8.0;
                    Vec3 c = new Vec3(around.x + Math.cos(a) * r, y, around.z + Math.sin(a) * r);
                    BlockPos checkPos = BlockPos.containing(c);
                    if (!level.isLoaded(checkPos)) continue;
                    Direction.Axis axis = Math.abs(Math.cos(a)) >= Math.abs(Math.sin(a)) ? Direction.Axis.Z : Direction.Axis.X;
                    Side s = sideFor(level.dimension(), c, y, axis, around, width, height);
                    if (planeCost(level, s, true) == 0) return s;
                }
            }
        }
        // Fallback: allow replacing soft/natural blocks at elevated sky height
        int y = Mth.clamp(Mth.floor(around.y) + 22, minY, maxY);
        Side fallback = sideFor(level.dimension(), around.add(24, 0, 0), y, Direction.Axis.Z, around, width, height);
        return planeCost(level, fallback, false) >= 0 ? fallback : null;
    }

    /**
     * Destination near the target (item 2): (1) open ground spot within searchRadius (default 50) with a 7x10x3 clear
     * envelope and sturdy floor, (2) mid-air spot above the target, (3) carve a 7x10x3 chamber next to the target
     * (carved blocks are not restored - spec). Never touches unbreakable blocks or block entities.
     */
    public static @Nullable Side findDestination(ServerLevel level, Vec3 around, int searchRadius, boolean allowCarve) {
        ResourceKey<Level> dim = level.dimension();
        int budget = 6000;
        boolean ceiling = level.dimensionType().hasCeiling();
        for (int r = 4; r <= searchRadius; r += 3) {
            int steps = Math.max(8, (int) (r * 0.75));
            for (int k = 0; k < steps; k++) {
                double a = (Math.PI * 2 * k) / steps;
                int cx = Mth.floor(around.x + Math.cos(a) * r), cz = Mth.floor(around.z + Math.sin(a) * r);
                if (!level.isLoaded(new BlockPos(cx, Mth.floor(around.y), cz))) continue;
                List<Integer> ys = new ArrayList<>();
                if (!ceiling) {
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
                    if (Math.abs(y - around.y) <= 40) ys.add(y);
                }
                for (int dy = -8; dy <= 8; dy += 2) ys.add(Mth.floor(around.y) + dy);
                for (int y : ys) {
                    for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
                        if (--budget <= 0) return midAirOrCarve(level, around, allowCarve);
                        Side s = sideFor(dim, new Vec3(cx + 0.5, y, cz + 0.5), y, axis, around);
                        BlockPos floor = BlockPos.containing(s.arrival()).below();
                        if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) continue;
                        if (planeCost(level, s, true) != 0 || !envelopeClear(level, s, false)) continue;
                        return s;
                    }
                }
            }
        }
        return midAirOrCarve(level, around, allowCarve);
    }

    private static @Nullable Side midAirOrCarve(ServerLevel level, Vec3 around, boolean allowCarve) {
        ResourceKey<Level> dim = level.dimension();
        for (int up = 12; up <= 30; up += 3) {
            int y = Mth.floor(around.y) + up;
            if (y + HEIGHT + 2 >= level.getMaxY()) break;
            for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
                Side s = sideFor(dim, around.add(4, 0, 4), y, axis, around);
                if (planeCost(level, s, true) == 0 && envelopeClear(level, s, false)) return s;
            }
        }
        if (!allowCarve) return null;
        int[][] offs = {{4, 0}, {-4, 0}, {0, 4}, {0, -4}, {6, 6}, {-6, -6}, {6, -6}, {-6, 6}};
        for (int[] o : offs) {
            for (int dy : new int[] {0, 2, -2, 4}) {
                int y = Mth.clamp(Mth.floor(around.y) + dy, level.getMinY() + 2, level.getMaxY() - HEIGHT - 2);
                Direction.Axis axis = o[0] != 0 && o[1] == 0 ? Direction.Axis.Z : Direction.Axis.X;
                Side s = sideFor(dim, around.add(o[0], 0, o[1]), y, axis, around);
                if (planeCost(level, s, false) < 0 || !envelopeClear(level, s, true)) continue;
                carve(level, s);
                return s;
            }
        }
        return null;
    }

    /** Clears the 2-layer arrival envelope (the plane itself is replaced by the build). Not restored (spec). */
    private static void carve(ServerLevel level, Side s) {
        Vec3 n = s.normalVec();
        for (int layer = 1; layer <= 2; layer++) for (int u = 1; u < s.width() - 1; u++) for (int v = 1; v < s.height() - 1; v++) {
            BlockPos q = s.at(u, v).offset((int) n.x * layer, 0, (int) n.z * layer);
            if (replaceable(level, q) && !level.getBlockState(q).isAir()) level.setBlock(q, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }
}
