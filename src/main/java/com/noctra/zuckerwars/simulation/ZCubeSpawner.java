package com.noctra.zuckerwars.simulation;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.world.zcu.ZcuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * update7: empty Z cubes float in the Simulation sky. Placement is a pure function of the world seed: one candidate per
 * spacing-sized cell (spacing >= 80), accepted only when the whole column is not a sky island column. Checked lazily
 * around players every 5 s, only in loaded chunks, so cost stays small.
 */
public final class ZCubeSpawner {
    static int timer;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ZCubeSpawner::tick);
    }

    static void tick(ServerTickEvent.Post e) {
        if (++timer < 100) return;
        timer = 0;
        if (!ZuckerwarsConfig.simZCubes()) return;
        ServerLevel sim = e.getServer().getLevel(SimulationDimension.LEVEL);
        if (sim == null || sim.players().isEmpty()) return;
        long salt = SimulationChunkGenerator.SALT;
        if (salt == Long.MIN_VALUE) return;
        int spacing = Math.max(80, ZuckerwarsConfig.simZCubeSpacing());
        long seed = sim.getSeed() ^ 0x5A7C0BE5L;
        for (ServerPlayer p : sim.players()) {
            int pcx = Math.floorDiv(p.getBlockX(), spacing), pcz = Math.floorDiv(p.getBlockZ(), spacing);
            for (int cx = pcx - 2; cx <= pcx + 2; cx++) for (int cz = pcz - 2; cz <= pcz + 2; cz++) {
                long h = mix(seed ^ (cx * 0x9E3779B97F4A7C15L) ^ (cz * 0xC2B2AE3D27D4EB4FL));
                if ((h & 3) == 0) continue; // ~75% of cells hold a cube
                int x = cx * spacing + 8 + (int) Math.floorMod(h >>> 8, spacing - 16);
                int z = cz * spacing + 8 + (int) Math.floorMod(h >>> 24, spacing - 16);
                int y = 60 + (int) Math.floorMod(h >>> 40, 150);
                if (!sim.hasChunk(x >> 4, z >> 4)) continue;
                if (islandNear(salt, x, z)) continue;
                boolean air = true;
                for (BlockPos bp : BlockPos.betweenClosed(x - 3, y - 1, z - 3, x + 3, y + 5, z + 3)) {
                    if (!sim.getBlockState(bp).isAir()) { air = false; break; }
                }
                if (!air) continue;
                AABB box = new AABB(x - 6, y - 6, z - 6, x + 6, y + 10, z + 6);
                if (!sim.getEntitiesOfClass(SimulationZCube.class, box).isEmpty()) continue;
                SimulationZCube c = ModEntities.SIMULATION_Z_CUBE.get().create(sim, EntitySpawnReason.CHUNK_GENERATION);
                if (c == null) continue;
                c.setPos(x - 1.75, y, z - 1.75);
                sim.addFreshEntity(c);
            }
        }
    }

    static boolean islandNear(long salt, int x, int z) {
        for (int dx = -4; dx <= 4; dx += 2) for (int dz = -4; dz <= 4; dz += 2)
            if (SimulationChunkGenerator.islandColumn(salt, x + dx, z + dz)) return true;
        return false;
    }

    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private ZCubeSpawner() {}
}
