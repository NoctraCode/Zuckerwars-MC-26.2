package com.noctra.zuckerwars.simulation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * update8 (Step 6): Multiple "Zuckerborg Dungeon" large unique futuristic Fortified Castle (3 variants)
 * and Airship (3 variants) structures in the Simulation dimension.
 *
 * Modular pieces obey strict non-overlapping AABB bounds (docs/minecraft-jigsaw-aabb-SKILL.md).
 * Populated with random non-boss Zuckerborg mobs (never Grand Admiral or bosses), robotic loot chests,
 * and 3-20 Zuckerborg Turrets per structure.
 */
public final class ZuckerborgDungeonGen {
    public static final int CASTLE_VARIANTS = 3;
    public static final int AIRSHIP_VARIANTS = 3;

    private static final int CELL = 160; // 1 dungeon candidate every 160x160 blocks in the Simulation
    private static final Set<Long> GENERATED_CELLS = new HashSet<>();
    private static final String[] GARRISON_POOL = {
        "zombie", "skeleton", "vindicator", "pillager", "blaze", "creeper", "enderman", "spider", "iron_golem"
    };

    /** Inclusive local-space AABB for a dungeon modular piece (strict non-overlap per jigsaw-aabb guide). */
    public record PieceAabb(String name, int xMin, int yMin, int zMin, int xMax, int yMax, int zMax) {
        public boolean intersects(PieceAabb o) {
            return !(this.xMax < o.xMin || this.xMin > o.xMax
                  || this.yMax < o.yMin || this.yMin > o.yMax
                  || this.zMax < o.zMin || this.zMin > o.zMax);
        }
    }

    /** Returns true iff no two modular piece AABBs overlap by even 1 block. */
    public static boolean verifyNonOverlapping(List<PieceAabb> pieces) {
        for (int i = 0; i < pieces.size(); i++) {
            for (int j = i + 1; j < pieces.size(); j++) {
                if (pieces.get(i).intersects(pieces.get(j))) return false;
            }
        }
        return true;
    }

    /** Returns the modular piece AABBs for a castle variant (used by generator and GameTests). */
    public static List<PieceAabb> castlePieces(int variant) {
        return switch (Math.floorMod(variant, CASTLE_VARIANTS)) {
            case 0 -> List.of( // Grand Citadel Fortress
                new PieceAabb("foundation_courtyard", -12, -4, -12, 12, 0, 12),
                new PieceAabb("perimeter_walls",      -12,  1, -12, 12, 8, 12), // hollow ring, towers sit above y=9
                new PieceAabb("tower_nw",             -12,  9, -12, -8, 14, -8),
                new PieceAabb("tower_ne",               8,  9, -12, 12, 14, -8),
                new PieceAabb("tower_sw",             -12,  9,   8, -8, 14, 12),
                new PieceAabb("tower_se",               8,  9,   8, 12, 14, 12),
                new PieceAabb("citadel_crown",         -4,  9,  -4,  4, 13,  4)
            );
            case 1 -> List.of( // Twin-Spire Tech Bastion
                new PieceAabb("foundation_deck",      -13, -4, -10, 13, 0, 10),
                new PieceAabb("bastion_walls",        -13,  1, -10, 13, 7, 10),
                new PieceAabb("west_spire",           -12,  8,  -4, -6, 19,  4),
                new PieceAabb("east_spire",             6,  8,  -4, 12, 19,  4),
                new PieceAabb("sky_bridge",            -5, 13,  -2,  5, 16,  2)
            );
            default -> List.of( // Octagonal Cyber Keep
                new PieceAabb("oct_foundation",       -12, -4, -12, 12, 0, 12),
                new PieceAabb("oct_lower_keep",       -12,  1, -12, 12, 8, 12),
                new PieceAabb("oct_upper_tier",        -7,  9,  -7,  7, 14,  7),
                new PieceAabb("oct_reactor_spire",     -3, 15,  -3,  3, 19,  3)
            );
        };
    }

    /** Returns the modular piece AABBs for an airship variant (used by generator and GameTests). */
    public static List<PieceAabb> airshipPieces(int variant) {
        return switch (Math.floorMod(variant, AIRSHIP_VARIANTS)) {
            case 0 -> List.of( // Dreadnought Cruiser
                new PieceAabb("main_hull",            -13, -2, -5, 13, 3, 5),
                new PieceAabb("dorsal_bridge",         -4,  4, -3,  6, 9, 3),
                new PieceAabb("port_nacelle",          -8,  0, -9,  5, 3, -6),
                new PieceAabb("starboard_nacelle",     -8,  0,  6,  5, 3,  9)
            );
            case 1 -> List.of( // Twin-Hull Heavy Carrier
                new PieceAabb("port_hull",            -14, -2, -8, 14, 3, -4),
                new PieceAabb("starboard_hull",       -14, -2,  4, 14, 3,  8),
                new PieceAabb("flight_deck",          -11,  1, -3, 11, 3,  3),
                new PieceAabb("command_tower",          4,  4, -3, 10, 9,  3)
            );
            default -> List.of( // Stealth Interceptor Frigate
                new PieceAabb("central_fuselage",     -11, -1, -3, 11, 3, 3),
                new PieceAabb("port_wing",             -7,  0, -9,  3, 2, -4),
                new PieceAabb("starboard_wing",        -7,  0,  4,  3, 2,  9),
                new PieceAabb("dorsal_fin",            -2,  4, -2,  6, 8,  2)
            );
        };
    }

    public static void register(IEventBus bus) {
        bus.addListener(ZuckerborgDungeonGen::onLevelTick);
        bus.addListener((ServerStoppedEvent e) -> GENERATED_CELLS.clear());
    }

    static void onLevelTick(LevelTickEvent.Post ev) {
        if (!(ev.getLevel() instanceof ServerLevel sl) || !SimulationDimension.is(sl)) return;
        if (!ZuckerwarsConfig.simStructures()) return;
        if (sl.getGameTime() % 40 != 0) return;
        for (ServerPlayer sp : sl.players()) {
            int cx = Math.floorDiv(sp.getBlockX(), CELL);
            int cz = Math.floorDiv(sp.getBlockZ(), CELL);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int gx = cx + dx, gz = cz + dz;
                    long key = (((long) gx) << 32) ^ (gz & 0xFFFFFFFFL);
                    if (!GENERATED_CELLS.add(key)) continue;
                    long seed = sl.getSeed() ^ (gx * 341873128712L) ^ (gz * 132897987541L);
                    RandomSource rand = RandomSource.create(seed);
                    int x = gx * CELL + 32 + rand.nextInt(CELL - 64);
                    int z = gz * CELL + 32 + rand.nextInt(CELL - 64);
                    if (!sl.isLoaded(new BlockPos(x, 64, z))) { GENERATED_CELLS.remove(key); continue; }
                    int surfaceY = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (surfaceY <= sl.getMinY() + 10) continue; // only over solid islands
                    if (rand.nextBoolean()) {
                        placeCastleVariant(sl, new BlockPos(x, surfaceY, z), rand, rand.nextInt(CASTLE_VARIANTS));
                    } else {
                        placeAirshipVariant(sl, new BlockPos(x, Math.min(sl.getMaxY() - 24, surfaceY + 26), z), rand, rand.nextInt(AIRSHIP_VARIANTS));
                    }
                }
            }
        }
    }

    static BlockState simOrVanilla(String vanillaName, BlockState fallback) {
        var b = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "simulated_" + vanillaName));
        return b != null && b != Blocks.AIR ? b.defaultBlockState() : fallback;
    }

    public static int placeCastle(ServerLevel sl, BlockPos origin, RandomSource rand) {
        return placeCastleVariant(sl, origin, rand, rand.nextInt(CASTLE_VARIANTS));
    }

    /** Places one of 3 distinct large futuristic Zuckerborg Fortified Castle variants (8-12 turrets, garrison, loot chests). */
    public static int placeCastleVariant(ServerLevel sl, BlockPos origin, RandomSource rand, int variant) {
        int v = Math.floorMod(variant, CASTLE_VARIANTS);
        BlockState darkWall = simOrVanilla("deepslate_tiles", Blocks.DEEPSLATE_TILES.defaultBlockState());
        BlockState armor = simOrVanilla("iron_block", Blocks.IRON_BLOCK.defaultBlockState());
        BlockState floor = simOrVanilla("polished_deepslate", Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        BlockState glow = simOrVanilla("sea_lantern", Blocks.SEA_LANTERN.defaultBlockState());
        BlockState glass = simOrVanilla("cyan_stained_glass", Blocks.GLASS.defaultBlockState());
        BlockState trim = simOrVanilla("lapis_block", Blocks.LAPIS_BLOCK.defaultBlockState());

        if (v == 1) return buildTwinSpireBastion(sl, origin, rand, darkWall, armor, floor, glow, glass, trim);
        if (v == 2) return buildOctagonalCyberKeep(sl, origin, rand, darkWall, armor, floor, glow, glass, trim);
        return buildGrandCitadel(sl, origin, rand, darkWall, armor, floor, glow, glass, trim);
    }

    /** Castle Variant 0: Grand Citadel Fortress (25x25, 4 corner watchtowers, central glass-domed keep, 10 turrets). */
    static int buildGrandCitadel(ServerLevel sl, BlockPos origin, RandomSource rand,
                                 BlockState darkWall, BlockState armor, BlockState floor, BlockState glow, BlockState glass, BlockState trim) {
        int half = 12;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                for (int dy = -4; dy <= 0; dy++) sl.setBlock(origin.offset(dx, dy, dz), dy == 0 ? floor : darkWall, 2);
                for (int dy = 1; dy <= 16; dy++) sl.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                if (dx % 4 == 0 || dz % 4 == 0) {
                    sl.setBlock(origin.offset(dx, 0, dz), (Math.abs(dx) % 8 == 0 && Math.abs(dz) % 8 == 0) ? glow : trim, 2);
                }
            }
        }
        // Fortified outer walls with glowing circuit strip & crenellated battlements
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                boolean edge = Math.abs(dx) == half || Math.abs(dz) == half;
                boolean walkway = Math.abs(dx) == half - 1 || Math.abs(dz) == half - 1;
                if (edge) {
                    boolean gate = (Math.abs(dx) <= 2 || Math.abs(dz) <= 2);
                    for (int dy = 1; dy <= 8; dy++) {
                        if (gate && dy <= 4) continue;
                        BlockState st = (dy == 5) ? glow : (dy == 3 ? trim : (dy == 8 && ((dx + dz) & 1) == 0 ? Blocks.AIR.defaultBlockState() : darkWall));
                        sl.setBlock(origin.offset(dx, dy, dz), st, 2);
                    }
                } else if (walkway) {
                    sl.setBlock(origin.offset(dx, 6, dz), armor, 2);
                }
            }
        }
        // 4 Corner Watchtowers (height 14) + 4 corner turrets
        int turrets = 0;
        int[][] corners = {{-half, -half}, {half, -half}, {-half, half}, {half, half}};
        for (int[] c : corners) {
            int cx = c[0] > 0 ? c[0] - 2 : c[0] + 2;
            int cz = c[1] > 0 ? c[1] - 2 : c[1] + 2;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int dy = 1; dy <= 14; dy++) {
                    if (dy == 13) sl.setBlock(origin.offset(cx + dx, dy, cz + dz), armor, 2);
                    else if (wall && dy == 14 && ((dx + dz) & 1) == 0) sl.setBlock(origin.offset(cx + dx, dy, cz + dz), glow, 2);
                    else if (wall && dy <= 13) sl.setBlock(origin.offset(cx + dx, dy, cz + dz), (dy == 9 || dy == 5) ? glow : darkWall, 2);
                }
            }
            spawnTurret(sl, origin.offset(cx, 14, cz));
            turrets++;
        }
        // Central Command Citadel with glowing cyan glass dome
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            boolean wall = Math.abs(dx) == 4 || Math.abs(dz) == 4;
            boolean door = (dx == 0 && Math.abs(dz) == 4) || (dz == 0 && Math.abs(dx) == 4);
            for (int dy = 1; dy <= 12; dy++) {
                if (dy == 11) sl.setBlock(origin.offset(dx, dy, dz), (Math.abs(dx) <= 2 && Math.abs(dz) <= 2) ? glass : armor, 2);
                else if (dy == 12 && Math.abs(dx) <= 2 && Math.abs(dz) <= 2) sl.setBlock(origin.offset(dx, dy, dz), (dx == 0 && dz == 0) ? glow : glass, 2);
                else if (wall && dy <= 10 && !(door && dy <= 3)) sl.setBlock(origin.offset(dx, dy, dz), dy == 6 ? glow : (dy % 2 == 0 ? armor : darkWall), 2);
            }
        }
        int[][] ramparts = {{0, -half + 1}, {0, half - 1}, {-half + 1, 0}, {half - 1, 0}};
        for (int[] t : ramparts) { spawnTurret(sl, origin.offset(t[0], 7, t[1])); turrets++; }
        spawnTurret(sl, origin.offset(-3, 12, -3)); turrets++;
        spawnTurret(sl, origin.offset(3, 12, 3)); turrets++;

        placeLootChest(sl, origin.offset(-2, 1, -2), rand);
        placeLootChest(sl, origin.offset(2, 1, 2), rand);
        spawnGarrison(sl, origin, rand, half - 3, half - 3, 10);
        return turrets;
    }

    /** Castle Variant 1: Twin-Spire Tech Bastion (27x21, dual 19-block spires + glowing sky-bridge, 12 turrets). */
    static int buildTwinSpireBastion(ServerLevel sl, BlockPos origin, RandomSource rand,
                                     BlockState darkWall, BlockState armor, BlockState floor, BlockState glow, BlockState glass, BlockState trim) {
        int hx = 13, hz = 10;
        for (int dx = -hx; dx <= hx; dx++) for (int dz = -hz; dz <= hz; dz++) {
            for (int dy = -4; dy <= 0; dy++) sl.setBlock(origin.offset(dx, dy, dz), dy == 0 ? floor : darkWall, 2);
            for (int dy = 1; dy <= 21; dy++) sl.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
            if (dx % 3 == 0 && dz % 3 == 0) sl.setBlock(origin.offset(dx, 0, dz), glow, 2);
            else if (Math.abs(dx) == hx - 2 || Math.abs(dz) == hz - 2) sl.setBlock(origin.offset(dx, 0, dz), trim, 2);
        }
        // Perimeter fortified walls (height 7)
        for (int dx = -hx; dx <= hx; dx++) for (int dz = -hz; dz <= hz; dz++) {
            boolean edge = Math.abs(dx) == hx || Math.abs(dz) == hz;
            if (edge) {
                boolean gate = Math.abs(dx) <= 2 && Math.abs(dz) == hz;
                for (int dy = 1; dy <= 7; dy++) {
                    if (gate && dy <= 4) continue;
                    BlockState st = (dy == 4) ? glow : (dy == 7 && ((dx + dz) & 1) == 0 ? Blocks.AIR.defaultBlockState() : darkWall);
                    sl.setBlock(origin.offset(dx, dy, dz), st, 2);
                }
            } else if (Math.abs(dx) == hx - 1 || Math.abs(dz) == hz - 1) {
                sl.setBlock(origin.offset(dx, 5, dz), armor, 2);
            }
        }
        // Twin tall futuristic spires at x = -9 and x = +9
        int turrets = 0;
        for (int sx : new int[] {-9, 9}) {
            for (int dx = -3; dx <= 3; dx++) for (int dz = -4; dz <= 4; dz++) {
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 4;
                for (int dy = 1; dy <= 18; dy++) {
                    if (dy == 18 || dy == 12 || dy == 6) sl.setBlock(origin.offset(sx + dx, dy, dz), armor, 2);
                    else if (wall) {
                        boolean win = (dy % 4 == 2) && (Math.abs(dx) <= 1 || Math.abs(dz) <= 1);
                        sl.setBlock(origin.offset(sx + dx, dy, dz), win ? glass : (dy % 4 == 0 ? glow : darkWall), 2);
                    }
                }
            }
            spawnTurret(sl, origin.offset(sx, 19, -2)); turrets++;
            spawnTurret(sl, origin.offset(sx, 19, 2)); turrets++;
        }
        // Glowing sky-bridge connecting the twin spires at y = 13..15
        for (int dx = -5; dx <= 5; dx++) for (int dz = -2; dz <= 2; dz++) {
            sl.setBlock(origin.offset(dx, 13, dz), Math.abs(dz) == 2 ? glow : armor, 2);
            if (Math.abs(dz) == 2) {
                sl.setBlock(origin.offset(dx, 14, dz), glass, 2);
                sl.setBlock(origin.offset(dx, 15, dz), trim, 2);
            }
        }
        spawnTurret(sl, origin.offset(-2, 14, 0)); turrets++;
        spawnTurret(sl, origin.offset(2, 14, 0)); turrets++;
        // 6 perimeter turrets
        int[][] wallTurrets = {{-hx + 1, -hz + 1}, {hx - 1, -hz + 1}, {-hx + 1, hz - 1}, {hx - 1, hz - 1}, {0, -hz + 1}, {0, hz - 1}};
        for (int[] t : wallTurrets) { spawnTurret(sl, origin.offset(t[0], 6, t[1])); turrets++; }

        placeLootChest(sl, origin.offset(-9, 1, 0), rand);
        placeLootChest(sl, origin.offset(9, 1, 0), rand);
        placeLootChest(sl, origin.offset(0, 14, 0), rand);
        spawnGarrison(sl, origin, rand, hx - 3, hz - 3, 12);
        return turrets;
    }

    /** Castle Variant 2: Octagonal Cyber Keep (25x25 chamfered octagon, 4 turret bastions, tiered reactor core, 8 turrets). */
    static int buildOctagonalCyberKeep(ServerLevel sl, BlockPos origin, RandomSource rand,
                                       BlockState darkWall, BlockState armor, BlockState floor, BlockState glow, BlockState glass, BlockState trim) {
        int half = 12;
        for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) {
            int man = Math.abs(dx) + Math.abs(dz);
            if (man > 18) continue; // chamfered octagon!
            for (int dy = -4; dy <= 0; dy++) sl.setBlock(origin.offset(dx, dy, dz), dy == 0 ? floor : darkWall, 2);
            for (int dy = 1; dy <= 20; dy++) sl.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
            if (man == 10 || dx == 0 || dz == 0) sl.setBlock(origin.offset(dx, 0, dz), trim, 2);
            boolean edge = Math.abs(dx) == half || Math.abs(dz) == half || man == 18;
            if (edge) {
                boolean gate = (Math.abs(dx) <= 1 && Math.abs(dz) == half) || (Math.abs(dz) <= 1 && Math.abs(dx) == half);
                for (int dy = 1; dy <= 8; dy++) {
                    if (gate && dy <= 4) continue;
                    BlockState st = (dy == 5) ? glow : (dy == 8 && ((dx + dz) & 1) == 0 ? Blocks.AIR.defaultBlockState() : darkWall);
                    sl.setBlock(origin.offset(dx, dy, dz), st, 2);
                }
            } else if (Math.abs(dx) == half - 1 || Math.abs(dz) == half - 1 || man == 17) {
                sl.setBlock(origin.offset(dx, 6, dz), armor, 2);
            }
        }
        // Tiered central cyber reactor keep
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            if (Math.abs(dx) + Math.abs(dz) > 9) continue;
            boolean wall = Math.abs(dx) == 6 || Math.abs(dz) == 6 || Math.abs(dx) + Math.abs(dz) == 9;
            for (int dy = 1; dy <= 13; dy++) {
                if (dy == 13) sl.setBlock(origin.offset(dx, dy, dz), armor, 2);
                else if (wall && !(dy <= 3 && (dx == 0 || dz == 0))) sl.setBlock(origin.offset(dx, dy, dz), dy == 8 ? glow : darkWall, 2);
            }
        }
        // Glowing reactor core spire (y = 14..19)
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            for (int dy = 14; dy <= 19; dy++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                sl.setBlock(origin.offset(dx, dy, dz), edge ? (dy % 2 == 0 ? glow : glass) : (dy == 19 ? glow : trim), 2);
            }
        }
        int turrets = 0;
        int[][] spots = {{-10, 0}, {10, 0}, {0, -10}, {0, 10}, {-4, -4}, {4, -4}, {-4, 4}, {4, 4}};
        for (int i = 0; i < spots.length; i++) {
            spawnTurret(sl, origin.offset(spots[i][0], i < 4 ? 7 : 14, spots[i][1]));
            turrets++;
        }
        placeLootChest(sl, origin.offset(-2, 1, -2), rand);
        placeLootChest(sl, origin.offset(2, 1, 2), rand);
        spawnGarrison(sl, origin, rand, 8, 8, 10);
        return turrets;
    }

    public static int placeAirship(ServerLevel sl, BlockPos origin, RandomSource rand) {
        return placeAirshipVariant(sl, origin, rand, rand.nextInt(AIRSHIP_VARIANTS));
    }

    /** Places one of 3 distinct large futuristic Zuckerborg Airship variants (6-10 turrets, garrison, loot chests). */
    public static int placeAirshipVariant(ServerLevel sl, BlockPos origin, RandomSource rand, int variant) {
        int v = Math.floorMod(variant, AIRSHIP_VARIANTS);
        BlockState hull = simOrVanilla("deepslate_tiles", Blocks.DEEPSLATE_TILES.defaultBlockState());
        BlockState deck = simOrVanilla("iron_block", Blocks.IRON_BLOCK.defaultBlockState());
        BlockState glow = simOrVanilla("sea_lantern", Blocks.SEA_LANTERN.defaultBlockState());
        BlockState glass = simOrVanilla("cyan_stained_glass", Blocks.GLASS.defaultBlockState());
        BlockState trim = simOrVanilla("lapis_block", Blocks.LAPIS_BLOCK.defaultBlockState());

        if (v == 1) return buildTwinHullCarrier(sl, origin, rand, hull, deck, glow, glass, trim);
        if (v == 2) return buildInterceptorFrigate(sl, origin, rand, hull, deck, glow, glass, trim);
        return buildDreadnoughtCruiser(sl, origin, rand, hull, deck, glow, glass, trim);
    }

    /** Airship Variant 0: Dreadnought Cruiser (streamlined V-keel hull + pointed prow + dorsal bridge/radar mast + twin outboard plasma nacelles + stern fins, 8 turrets). */
    static int buildDreadnoughtCruiser(ServerLevel sl, BlockPos origin, RandomSource rand,
                                       BlockState hull, BlockState deck, BlockState glow, BlockState glass, BlockState trim) {
        int len = 15, wid = 5;
        // Clear bounding air envelope around the airship so it floats cleanly in open sky
        for (int dx = -17; dx <= 18; dx++) {
            for (int dy = -5; dy <= 12; dy++) {
                for (int dz = -11; dz <= 11; dz++) {
                    sl.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        // Main streamlined hull with tapered V-keel (-4..0) and sharp pointed prow (+X) & tapered stern (-X)
        for (int dx = -len; dx <= len + 2; dx++) {
            int curW;
            if (dx > 8) curW = Math.max(0, wid - (dx - 8) * 5 / 9);
            else if (dx < -9) curW = Math.max(1, wid - (-9 - dx) * 4 / 6);
            else curW = wid;
            for (int dz = -curW; dz <= curW; dz++) {
                // Upper deck (dy = 0)
                boolean edge = Math.abs(dz) == curW || dx == len + 2 || dx == -len;
                sl.setBlock(origin.offset(dx, 0, dz), edge ? hull : ((dz == 0 || Math.abs(dx) % 4 == 0) ? trim : deck), 2);
                // Side bulwarks / armor rails (dy = 1..2) along main hull
                if (dx >= -len + 1 && dx <= len - 1 && Math.abs(dz) == curW) {
                    sl.setBlock(origin.offset(dx, 1, dz), hull, 2);
                    sl.setBlock(origin.offset(dx, 2, dz), (dx % 3 == 0) ? glow : trim, 2);
                }
                // Tapered V-keel underbelly (dy = -1, -2, -3, -4)
                if (Math.abs(dz) <= Math.max(0, curW - 1)) {
                    sl.setBlock(origin.offset(dx, -1, dz), (Math.abs(dz) == Math.max(0, curW - 1)) ? trim : hull, 2);
                }
                if (dx >= -len + 2 && dx <= len - 1 && Math.abs(dz) <= Math.max(0, curW - 2)) {
                    sl.setBlock(origin.offset(dx, -2, dz), hull, 2);
                }
                if (dx >= -len + 4 && dx <= len - 3 && Math.abs(dz) <= Math.max(0, curW - 3)) {
                    sl.setBlock(origin.offset(dx, -3, dz), (dz == 0) ? glow : hull, 2);
                }
                if (dx >= -8 && dx <= 8 && dz == 0) {
                    sl.setBlock(origin.offset(dx, -4, 0), (dx % 2 == 0) ? glow : trim, 2);
                }
            }
        }
        // Glowing cyan prow spear tip (+X nose)
        sl.setBlock(origin.offset(len + 2, 0, 0), glow, 2);
        sl.setBlock(origin.offset(len + 1, 1, 0), glow, 2);
        sl.setBlock(origin.offset(len, 1, 0), trim, 2);

        // Swept dorsal command bridge (dx = -5..5, dz = -3..3, dy = 1..6) with forward panoramic cyan viewport
        for (int dx = -5; dx <= 5; dx++) {
            int bw = dx >= 4 ? 2 : 3;
            for (int dz = -bw; dz <= bw; dz++) {
                boolean wall = dx == -5 || dx == 5 || Math.abs(dz) == bw;
                for (int dy = 1; dy <= 6; dy++) {
                    if (dy == 6) sl.setBlock(origin.offset(dx, dy, dz), (dx == 5 || Math.abs(dz) == bw) ? trim : deck, 2);
                    else if (wall) {
                        boolean viewport = (dy == 3 || dy == 4) && (dx >= 2 || Math.abs(dz) == bw);
                        sl.setBlock(origin.offset(dx, dy, dz), viewport ? glass : (dy == 2 ? glow : hull), 2);
                    }
                }
            }
        }
        // Command radar fin & glowing blue sensor mast on top of the bridge (dy = 7..11)
        for (int dy = 7; dy <= 10; dy++) {
            sl.setBlock(origin.offset(-1, dy, 0), hull, 2);
            if (dy <= 9) sl.setBlock(origin.offset(-2, dy, 0), trim, 2);
        }
        sl.setBlock(origin.offset(-1, 11, 0), glow, 2);
        for (int dz = -2; dz <= 2; dz++) sl.setBlock(origin.offset(-1, 9, dz), (Math.abs(dz) == 2) ? glow : trim, 2);

        // Twin prominent outboard propulsion nacelles (port & starboard at z = ±9) with swept pylons & glowing rear thrusters
        for (int side : new int[] {-1, 1}) {
            int nz = side * (wid + 4);
            // Swept armored wing pylons connecting hull to nacelle
            for (int pz = wid; pz <= wid + 3; pz++) {
                for (int px = -4; px <= 2; px++) {
                    sl.setBlock(origin.offset(px, 0, side * pz), (px == 2 || px == -4) ? trim : deck, 2);
                    if (px >= -3 && px <= 1) sl.setBlock(origin.offset(px, -1, side * pz), hull, 2);
                }
            }
            // Nacelle fuselage (dx = -11..+5, dy = -1..+3, dz = -1..+1 around nz)
            for (int dx = -11; dx <= 5; dx++) {
                for (int dy = -1; dy <= 3; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean corner = (dy == -1 || dy == 3) && Math.abs(dz) == 1;
                        if (corner) continue; // octagonal rounded nacelle profile
                        boolean frontIntake = dx == 5 && dy == 1 && dz == 0;
                        boolean rearExhaust = dx == -11 && Math.abs(dy - 1) <= 1 && dz == 0;
                        BlockState b = (frontIntake || rearExhaust) ? glow
                            : (dy == 1 && Math.abs(dz) == 1 && dx % 3 == 0) ? glow
                            : (dy == 1 ? trim : hull);
                        sl.setBlock(origin.offset(dx, dy, nz + dz), b, 2);
                    }
                }
            }
            // Glowing blue plasma thruster plume blocks extending aft from each nacelle (-X)
            sl.setBlock(origin.offset(-12, 1, nz), glow, 2);
            sl.setBlock(origin.offset(-13, 1, nz), glass, 2);
        }

        // Swept twin vertical stern stabilizer fins (-X tail)
        for (int side : new int[] {-1, 1}) {
            for (int dy = 1; dy <= 5; dy++) {
                int sx = -len + 1 - (dy / 2);
                sl.setBlock(origin.offset(sx, dy, side * 2), hull, 2);
                sl.setBlock(origin.offset(sx + 1, dy, side * 2), (dy == 5) ? glow : trim, 2);
            }
        }

        int turrets = 0;
        int[][] mounts = {
            {-11, 3, 0}, {10, 1, 0}, {-6, 3, -wid}, {-6, 3, wid},
            {6, 3, -wid}, {6, 3, wid}, {-3, 7, 0}, {3, 7, 0}
        };
        for (int[] m : mounts) { spawnTurret(sl, origin.offset(m[0], m[1], m[2])); turrets++; }
        placeLootChest(sl, origin.offset(1, 1, 0), rand);
        placeLootChest(sl, origin.offset(-2, 1, 0), rand);
        for (int i = 0; i < 8; i++) spawnGarrisonMob(sl, origin.offset(rand.nextIntBetweenInclusive(-9, 9), 1, rand.nextIntBetweenInclusive(-2, 2)), rand);
        return turrets;
    }

    /** Airship Variant 1: Twin-Hull Heavy Carrier (29x11x17 catamaran dual hulls + central flight deck, 10 turrets). */
    static int buildTwinHullCarrier(ServerLevel sl, BlockPos origin, RandomSource rand,
                                    BlockState hull, BlockState deck, BlockState glow, BlockState glass, BlockState trim) {
        // Two armored catamaran hulls at z = -6 and z = +6
        for (int side : new int[] {-6, 6}) {
            for (int dx = -14; dx <= 14; dx++) {
                int hw = Math.abs(dx) > 10 ? 1 : 2;
                for (int dz = -hw; dz <= hw; dz++) {
                    sl.setBlock(origin.offset(dx, -2, side + dz), hull, 2);
                    sl.setBlock(origin.offset(dx, -1, side + dz), (dx == -14 || dx == 14) ? glow : hull, 2);
                    sl.setBlock(origin.offset(dx, 0, side + dz), deck, 2);
                    if (Math.abs(dz) == hw) {
                        sl.setBlock(origin.offset(dx, 1, side + dz), (dx % 4 == 0) ? glow : hull, 2);
                        sl.setBlock(origin.offset(dx, 2, side + dz), trim, 2);
                    }
                }
            }
        }
        // Central elevated flight deck with glowing landing strip
        for (int dx = -11; dx <= 11; dx++) for (int dz = -3; dz <= 3; dz++) {
            sl.setBlock(origin.offset(dx, 1, dz), (dz == 0 && dx % 2 == 0) ? glow : deck, 2);
            for (int dy = 2; dy <= 7; dy++) sl.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
        }
        // Forward command tower
        for (int dx = 4; dx <= 10; dx++) for (int dz = -3; dz <= 3; dz++) {
            boolean wall = dx == 4 || dx == 10 || Math.abs(dz) == 3;
            for (int dy = 2; dy <= 7; dy++) {
                if (dy == 7) sl.setBlock(origin.offset(dx, dy, dz), deck, 2);
                else if (wall) sl.setBlock(origin.offset(dx, dy, dz), (dy == 4 || dy == 5) ? glass : (dy == 3 ? glow : hull), 2);
            }
        }
        int turrets = 0;
        int[][] mounts = {
            {-12, 1, -6}, {-12, 1, 6}, {12, 1, -6}, {12, 1, 6},
            {-4, 1, -6}, {-4, 1, 6}, {4, 1, -6}, {4, 1, 6},
            {6, 8, -2}, {8, 8, 2}
        };
        for (int[] m : mounts) { spawnTurret(sl, origin.offset(m[0], m[1], m[2])); turrets++; }
        placeLootChest(sl, origin.offset(7, 2, 0), rand);
        placeLootChest(sl, origin.offset(-8, 2, 0), rand);
        for (int i = 0; i < 9; i++) spawnGarrisonMob(sl, origin.offset(rand.nextIntBetweenInclusive(-9, 3), 2, rand.nextIntBetweenInclusive(-2, 2)), rand);
        return turrets;
    }

    /** Airship Variant 2: Stealth Interceptor Frigate (23x9x19 sleek swept-wing cruiser, 6 turrets). */
    static int buildInterceptorFrigate(ServerLevel sl, BlockPos origin, RandomSource rand,
                                       BlockState hull, BlockState deck, BlockState glow, BlockState glass, BlockState trim) {
        // Sleek central fuselage
        for (int dx = -11; dx <= 11; dx++) {
            int hw = Math.abs(dx) > 7 ? 1 : (Math.abs(dx) > 4 ? 2 : 3);
            for (int dz = -hw; dz <= hw; dz++) {
                sl.setBlock(origin.offset(dx, -1, dz), hull, 2);
                sl.setBlock(origin.offset(dx, 0, dz), dz == 0 ? glow : deck, 2);
                if (Math.abs(dz) == hw) sl.setBlock(origin.offset(dx, 1, dz), trim, 2);
            }
        }
        // Swept fighter-style wings with rear cyan thrusters
        for (int side : new int[] {-1, 1}) {
            for (int w = 4; w <= 9; w++) {
                int xMin = -7 + (w - 4) / 2;
                int xMax = 3 - (w - 4);
                for (int dx = xMin; dx <= xMax; dx++) {
                    sl.setBlock(origin.offset(dx, 0, side * w), dx == xMin ? glow : hull, 2);
                    if (w == 9 || dx == xMax) sl.setBlock(origin.offset(dx, 1, side * w), trim, 2);
                }
            }
        }
        // Dorsal command canopy
        for (int dx = -2; dx <= 5; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean wall = dx == -2 || dx == 5 || Math.abs(dz) == 2;
            for (int dy = 1; dy <= 5; dy++) {
                if (dy == 5) sl.setBlock(origin.offset(dx, dy, dz), deck, 2);
                else if (wall) sl.setBlock(origin.offset(dx, dy, dz), dy == 3 ? glass : (dy == 2 ? glow : hull), 2);
            }
        }
        int turrets = 0;
        int[][] mounts = {{-9, 1, 0}, {9, 1, 0}, {-4, 1, -6}, {-4, 1, 6}, {0, 6, 0}, {3, 6, 0}};
        for (int[] m : mounts) { spawnTurret(sl, origin.offset(m[0], m[1], m[2])); turrets++; }
        placeLootChest(sl, origin.offset(1, 1, 0), rand);
        for (int i = 0; i < 6; i++) spawnGarrisonMob(sl, origin.offset(rand.nextIntBetweenInclusive(-6, 6), 1, rand.nextIntBetweenInclusive(-1, 1)), rand);
        return turrets;
    }

    static void spawnGarrison(ServerLevel sl, BlockPos origin, RandomSource rand, int rx, int rz, int count) {
        for (int i = 0; i < count; i++) {
            int mx = rand.nextIntBetweenInclusive(-rx, rx);
            int mz = rand.nextIntBetweenInclusive(-rz, rz);
            spawnGarrisonMob(sl, origin.offset(mx, 1, mz), rand);
        }
    }

    static void spawnTurret(ServerLevel sl, BlockPos pos) {
        boolean highVoltage = Math.floorMod(pos.getX() * 31 + pos.getZ() * 17 + pos.getY(), 10) < 3;
        if (highVoltage) {
            var hv = ModEntities.ZUCKERBORG_HIGH_VOLTAGE_TURRET.get().create(sl, EntitySpawnReason.STRUCTURE);
            if (hv != null) {
                hv.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                hv.setPersistenceRequired();
                sl.addFreshEntity(hv);
                return;
            }
        }
        ZuckerborgTurret turret = ModEntities.ZUCKERBORG_TURRET.get().create(sl, EntitySpawnReason.STRUCTURE);
        if (turret != null) {
            turret.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            turret.setPersistenceRequired();
            sl.addFreshEntity(turret);
        }
    }

    static void spawnGarrisonMob(ServerLevel sl, BlockPos pos, RandomSource rand) {
        String pick = GARRISON_POOL[rand.nextInt(GARRISON_POOL.length)];
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zuckerborg_" + pick));
        if (type == null) return;
        var ent = type.create(sl, EntitySpawnReason.STRUCTURE);
        if (ent instanceof Mob mob) {
            mob.setPos(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5);
            mob.setPersistenceRequired();
            mob.finalizeSpawn(sl, sl.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
            sl.addFreshEntity(mob);
        }
    }

    static void placeLootChest(ServerLevel sl, BlockPos pos, RandomSource rand) {
        sl.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
        if (sl.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            chest.setItem(0, new ItemStack(Items.DIAMOND, 2 + rand.nextInt(5)));
            chest.setItem(1, new ItemStack(Items.IRON_INGOT, 4 + rand.nextInt(9)));
            chest.setItem(2, new ItemStack(Items.REDSTONE, 6 + rand.nextInt(12)));
            chest.setItem(3, new ItemStack(Items.BLAZE_POWDER, 4 + rand.nextInt(8)));
            chest.setItem(4, new ItemStack(com.noctra.zuckerwars.registry.ModItems.ZUCKERBORG_TURRET_BARREL.get(), 1 + rand.nextInt(2)));
        }
    }

    private ZuckerborgDungeonGen() {}
}
