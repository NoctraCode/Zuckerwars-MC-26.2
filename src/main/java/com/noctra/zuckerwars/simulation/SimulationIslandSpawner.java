package com.noctra.zuckerwars.simulation;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * update8 (Step 12 + fix Step 5): Spawns non-boss Zuckerborg-affiliated mobs on top of islands inside the Simulation dimension.
 * Enforces both the Simulation density cap (max 30 Zuckerborg mobs within 60 blocks) and the tighter Zuckerborg Bee area cap.
 * Never spawns the Grand Admiral or boss entities (Wither, Warden, Ender Dragon).
 */
public final class SimulationIslandSpawner {
    /** update21: "enderman" removed from common pool and gated to a rare 1% roll + tight area cap. */
    private static final String[] ISLAND_POOL = {
        "zombie", "skeleton", "spider", "creeper",
        "pillager", "vindicator", "witch", "blaze",
        "cow", "pig", "sheep", "wolf", "iron_golem"
    };
    public static final int SIM_MAX_ENDERMEN_IN_RADIUS = 2;

    public static void register(IEventBus bus) {
        bus.addListener(SimulationIslandSpawner::onLevelTick);
    }

    /**
     * Step 5: Returns true iff spawning another Zuckerborg mob (of optional {@code type}) at {@code pos} in the Simulation
     * respects the configured density cap (default max 30 Zuckerborg mobs within 60 blocks) and bee cap (default max 4 bees).
     */
    public static boolean canSpawnZborgAt(ServerLevel sl, BlockPos pos, @Nullable EntityType<?> type) {
        double radius = ZuckerwarsConfig.simSpawnCapRadius();
        double r2 = radius * radius;
        int maxTotal = ZuckerwarsConfig.simMaxZborgInRadius();
        Vec3 center = Vec3.atCenterOf(pos);
        AABB box = new AABB(pos).inflate(radius);
        List<Mob> nearby = sl.getEntitiesOfClass(Mob.class, box,
            m -> m.isAlive() && ZborgFaction.isAffiliated(m) && m.position().distanceToSqr(center) <= r2);
        if (nearby.size() >= maxTotal) return false;
        if (type != null && type == ZborgEntities.BEE.get()) {
            int maxBees = ZuckerwarsConfig.simMaxBeesInRadius();
            if (maxBees <= 0) return false;
            int bees = 0;
            for (Mob m : nearby) {
                if (m.getType() == ZborgEntities.BEE.get() && ++bees >= maxBees) return false;
            }
        }
        if (type != null && type == ZborgEntities.ENDERMAN.get()) {
            int endermen = 0;
            for (Mob m : nearby) {
                if (m.getType() == ZborgEntities.ENDERMAN.get() && ++endermen >= SIM_MAX_ENDERMEN_IN_RADIUS) return false;
            }
        }
        return true;
    }

    static void onLevelTick(LevelTickEvent.Post ev) {
        if (!(ev.getLevel() instanceof ServerLevel sl) || !SimulationDimension.is(sl)) return;
        if (!ZuckerwarsConfig.zborgSimIslandSpawns()) return;
        if (sl.getGameTime() % 100 == 0) {
            trySpawnZuckerborgAirshipBetweenIslands(sl);
        }
        if (sl.getGameTime() % 60 != 0) return; // every 3 seconds
        List<ServerPlayer> players = sl.players();
        if (players.isEmpty()) return;

        RandomSource rand = sl.getRandom();
        for (ServerPlayer sp : players) {
            if (sp.isSpectator()) continue;
            if (!canSpawnZborgAt(sl, sp.blockPosition(), null)) continue;

            for (int attempt = 0; attempt < 4; attempt++) {
                int dx = rand.nextIntBetweenInclusive(-48, 48);
                int dz = rand.nextIntBetweenInclusive(-48, 48);
                if (dx * dx + dz * dz < 16 * 16) continue;
                int x = sp.getBlockX() + dx;
                int z = sp.getBlockZ() + dz;
                if (!sl.isLoaded(new BlockPos(x, 64, z))) continue;
                int topY = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (topY <= sl.getMinY() + 2) continue; // void column, not an island
                BlockPos spawnPos = new BlockPos(x, topY, z);
                BlockPos below = spawnPos.below();
                if (!sl.getBlockState(below).isSolidRender()) continue;
                if (!sl.getBlockState(spawnPos).isAir() || !sl.getBlockState(spawnPos.above()).isAir()) continue;

                String pick = (rand.nextInt(100) == 0) ? "enderman" : ISLAND_POOL[rand.nextInt(ISLAND_POOL.length)];
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zuckerborg_" + pick));
                if (type == null) continue;
                if (!canSpawnZborgAt(sl, spawnPos, type)) continue;
                var ent = type.create(sl, EntitySpawnReason.NATURAL);
                if (!(ent instanceof Mob mob)) continue;
                mob.setPos(x + 0.5, topY + 0.05, z + 0.5);
                mob.setYRot(rand.nextFloat() * 360f);
                mob.finalizeSpawn(sl, sl.getCurrentDifficultyAt(spawnPos), EntitySpawnReason.NATURAL, null);
                sl.addFreshEntity(mob);
                break;
            }
        }
    }

    private SimulationIslandSpawner() {}

    /**
     * update15: Returns true iff {@code pos} is inside the Simulation dimension AND in open space BETWEEN islands
     * (neither (x,z) nor a clearance ring around it overlaps any Simulation island or solid terrain column).
     */
    public static boolean isBetweenIslandsColumn(ServerLevel sl, int cx, int cz, int clearance) {
        if (SimulationTerrain.isIslandColumn(sl, cx, cz)) return false;
        int c = Math.max(4, clearance);
        for (int k = 0; k < 8; k++) {
            double ang = (Math.PI * 2.0 * k) / 8.0;
            int sx = cx + (int) Math.round(Math.cos(ang) * c);
            int sz = cz + (int) Math.round(Math.sin(ang) * c);
            if (SimulationTerrain.isIslandColumn(sl, sx, sz)) return false;
        }
        return true;
    }

    public static boolean isBetweenIslandsInSimulation(ServerLevel sl, BlockPos pos, int clearance) {
        if (!SimulationDimension.is(sl)) return false;
        int cx = pos.getX(), cz = pos.getZ();
        if (SimulationTerrain.isIslandColumn(sl, cx, cz)) return false;
        if (sl.isLoaded(pos) && sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz) > sl.getMinY() + 2) {
            return false;
        }
        int c = Math.max(4, clearance);
        for (int k = 0; k < 8; k++) {
            double ang = (Math.PI * 2.0 * k) / 8.0;
            int sx = cx + (int) Math.round(Math.cos(ang) * c);
            int sz = cz + (int) Math.round(Math.sin(ang) * c);
            if (SimulationTerrain.isIslandColumn(sl, sx, sz)) return false;
            BlockPos sp = new BlockPos(sx, pos.getY(), sz);
            if (sl.isLoaded(sp) && sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz) > sl.getMinY() + 2) {
                return false;
            }
        }
        return true;
    }

    /** Returns true iff another Zuckerborg Airship Galleon can naturally spawn near {@code pos} under the Simulation cap. */
    public static boolean canSpawnZuckerborgAirshipAt(ServerLevel sl, BlockPos pos) {
        if (!ZuckerwarsConfig.zbGalleonSimSpawnEnabled()) return false;
        if (!isBetweenIslandsInSimulation(sl, pos, ZuckerwarsConfig.zbGalleonSimSpawnClearance())) return false;
        int maxAllowed = ZuckerwarsConfig.zbGalleonSimSpawnMaxInRadius();
        if (maxAllowed <= 0) return false;
        double capR = ZuckerwarsConfig.zbGalleonSimSpawnCapRadius();
        double capR2 = capR * capR;
        Vec3 center = Vec3.atCenterOf(pos);
        AABB box = new AABB(pos).inflate(capR);
        List<ZuckerborgAirshipEntity> existing = sl.getEntitiesOfClass(ZuckerborgAirshipEntity.class, box,
            s -> s.isAlive() && !s.isCrashing() && s.position().distanceToSqr(center) <= capR2);
        return existing.size() < maxAllowed;
    }

    private static void trySpawnZuckerborgAirshipBetweenIslands(ServerLevel sl) {
        if (!SimulationDimension.is(sl) || !ZuckerwarsConfig.zbGalleonSimSpawnEnabled()) return;
        List<ServerPlayer> players = sl.players();
        if (players.isEmpty()) return;
        RandomSource rand = sl.getRandom();
        double chance = ZuckerwarsConfig.zbGalleonSimSpawnChance();
        for (ServerPlayer sp : players) {
            if (sp.isSpectator()) continue;
            if (rand.nextDouble() >= chance) continue;
            for (int attempt = 0; attempt < 10; attempt++) {
                double ang = rand.nextDouble() * Math.PI * 2.0;
                double dist = 64.0 + rand.nextDouble() * 64.0;
                int x = sp.getBlockX() + (int) Math.round(Math.cos(ang) * dist);
                int z = sp.getBlockZ() + (int) Math.round(Math.sin(ang) * dist);
                int y = 86 + rand.nextInt(20);
                BlockPos cand = new BlockPos(x, y, z);
                if (!sl.isLoaded(cand)) continue;
                if (!canSpawnZuckerborgAirshipAt(sl, cand)) continue;
                ZuckerborgAirshipEntity ship = ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.NATURAL);
                if (ship != null) {
                    ship.snapTo(x + 0.5, y, z + 0.5, rand.nextFloat() * 360f, 0f);
                    sl.addFreshEntity(ship);
                    return;
                }
            }
        }
    }
}
