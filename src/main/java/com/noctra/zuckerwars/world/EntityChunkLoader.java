package com.noctra.zuckerwars.world;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;

/**
 * Generic moving 3x3 entity chunk loader (design doc Module B "EntityChunkLoader"; replaces BossChunkTickets) plus the
 * temporary block-owned tickets used by the boss portal destination/origin.
 * 26.2: NeoForge TicketController (persistent, reinstated before entities load) instead of the doc's TicketType<UUID>.
 * The UUID overload always yields an entity-ticking forced ticket in 26.2; the boolean only allows natural spawning (pass false).
 * The entity controller keeps the old id zuckerwars:grand_admiral so tickets saved by earlier builds stay valid.
 */
public final class EntityChunkLoader {
    /** Owners (entity UUIDs) a registered source still vouches for; tickets of any other owner are dropped on load. */
    public static final List<BiPredicate<MinecraftServer, UUID>> KEEP_ENTITY = new CopyOnWriteArrayList<>();
    /** Block owners (portal anchors) still in use; others are dropped on load. */
    public static final List<BiPredicate<ServerLevel, BlockPos>> KEEP_BLOCK = new CopyOnWriteArrayList<>();

    public static final TicketController ENTITY_CONTROLLER = new TicketController(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "grand_admiral"),
        (level, helper) -> {
            for (UUID owner : Set.copyOf(helper.getEntityTickets().keySet())) {
                boolean keep = false;
                for (BiPredicate<MinecraftServer, UUID> k : KEEP_ENTITY) if (k.test(level.getServer(), owner)) { keep = true; break; }
                if (!keep) helper.removeAllTickets(owner);
            }
        });

    public static final TicketController BLOCK_CONTROLLER = new TicketController(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "boss_portal"),
        (level, helper) -> {
            for (BlockPos owner : Set.copyOf(helper.getBlockTickets().keySet())) {
                boolean keep = false;
                for (BiPredicate<ServerLevel, BlockPos> k : KEEP_BLOCK) if (k.test(level, owner)) { keep = true; break; }
                if (!keep) helper.removeAllTickets(owner);
            }
        });

    /** update4: SCU Beacons force-load only their own chunk; tickets of beacons missing from ScuBeaconRegistry are dropped on load. */
    public static final TicketController SCU_CONTROLLER = new TicketController(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_beacon"),
        (level, helper) -> {
            var reg = com.noctra.zuckerwars.block.scu.ScuBeaconRegistry.get(level);
            for (BlockPos owner : Set.copyOf(helper.getBlockTickets().keySet())) if (!reg.contains(owner)) helper.removeAllTickets(owner);
        });

    public static void forceScu(ServerLevel level, BlockPos pos, boolean add) {
        SCU_CONTROLLER.forceChunk(level, pos, pos.getX() >> 4, pos.getZ() >> 4, add, false);
    }

    /** update10 Step 6: Keeps 3x3 (9 chunks, radius 1) around the Simulation-side portal force-loaded after first travel. */
    public static final TicketController SIM_PORTAL_CONTROLLER = new TicketController(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "sim_portal"),
        (level, helper) -> {
            boolean keep = com.noctra.zuckerwars.simulation.SimulationDimension.is(level)
                && com.noctra.zuckerwars.config.ZuckerwarsConfig.simPortalChunkLoad()
                && !com.noctra.zuckerwars.config.ZuckerwarsConfig.zcuDimensionDisabled()
                && com.noctra.zuckerwars.world.zcu.ZcuPortals.get(level.getServer()).hasVisitedSimulation();
            if (!keep) {
                for (BlockPos owner : Set.copyOf(helper.getBlockTickets().keySet())) helper.removeAllTickets(owner);
            }
        });

    /** Forces or releases the (2*radius+1)^2 chunk square centered on portalPos in the Simulation dimension. */
    public static int setSimPortalChunks(ServerLevel sim, BlockPos portalPos, int radius, boolean add) {
        int cx = portalPos.getX() >> 4;
        int cz = portalPos.getZ() >> 4;
        int changed = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (SIM_PORTAL_CONTROLLER.forceChunk(sim, portalPos, cx + dx, cz + dz, add, false)) changed++;
            }
        }
        return changed;
    }

    public static void register(RegisterTicketControllersEvent event) {
        event.register(ENTITY_CONTROLLER);
        event.register(BLOCK_CONTROLLER);
        event.register(SCU_CONTROLLER);
        event.register(SIM_PORTAL_CONTROLLER);
    }

    /** Force/release one chunk for a block owner (portal tickets). */
    public static void forceBlock(ServerLevel level, BlockPos owner, int chunkX, int chunkZ, boolean add) {
        BLOCK_CONTROLLER.forceChunk(level, owner, chunkX, chunkZ, add, false);
    }

    /** Per-entity state: which chunks are forced in which level. Call update() every server tick; releaseAll() on removal. */
    public static final class Holder {
        private final Set<Long> forced = new HashSet<>();
        private ServerLevel level;
        private long centre = Long.MIN_VALUE;
        private final int radius;

        public Holder() { this(1); }
        public Holder(int radius) { this.radius = radius; }

        public void update(ServerLevel lvl, UUID owner, ChunkPos pos) {
            if (level != null && level != lvl) releaseAll(owner);
            long packed = pos.pack();
            int want = (2 * radius + 1) * (2 * radius + 1);
            if (level == lvl && packed == centre && forced.size() == want) return;
            level = lvl;
            centre = packed;
            Set<Long> wanted = new HashSet<>();
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) wanted.add(ChunkPos.pack(pos.x() + dx, pos.z() + dz));
            for (long c : Set.copyOf(forced)) {
                if (!wanted.contains(c)) {
                    ENTITY_CONTROLLER.forceChunk(lvl, owner, ChunkPos.getX(c), ChunkPos.getZ(c), false, false);
                    forced.remove(c);
                }
            }
            for (long c : wanted) {
                ENTITY_CONTROLLER.forceChunk(lvl, owner, ChunkPos.getX(c), ChunkPos.getZ(c), true, false);
                forced.add(c);
            }
        }

        public void releaseAll(UUID owner) {
            if (level != null) for (long c : forced) ENTITY_CONTROLLER.forceChunk(level, owner, ChunkPos.getX(c), ChunkPos.getZ(c), false, false);
            forced.clear();
            level = null;
            centre = Long.MIN_VALUE;
        }

        public int count() { return forced.size(); }
    }

    private EntityChunkLoader() {}
}
