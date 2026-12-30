package com.noctra.zuckerwars.entity.airship;

import java.lang.reflect.Field;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * t55u: Server-safe walkable deck, wall, 1-block upper rail, and ramp collision physics for SCU Airship: Galleon
 * (35 blocks long, 9 blocks hull height, two 3-block-tall interior floors).
 * - Players on board act as if standing on stationary blocks: the ship's velocity (deltaPos in X/Y/Z + deltaYaw)
 *   is added to the player's movement in every direction each tick on both server and client.
 * - Solid side/bow/stern walls on middle (Y=5..8) and lower (Y=2..5) floors prevent falling out.
 * - Upper deck (Y=8.0) has 1-block-tall edge collision rails (Y=8.0..9.0) so players can jump or fly over them.
 * - Deployed starboard ramp (lx=4.0, ly=8.0 -> lx=12.0, ly=0.0) has its own walkable collision box.
 * - Resets server flying / floating counters so survival players are never kicked for flying.
 */
public final class AirshipDeckPhysics {
    public static final double UPPER_DECK_Y   = 8.0;
    public static final double LOWER_DECK_1_Y = 5.0; // Middle floor (Gun Deck), 3 blocks tall (5..8)
    public static final double LOWER_DECK_2_Y = 2.0; // Lower floor (Captain's Cabin), 3 blocks tall (2..5)

    public static final double HULL_HALF_W    = 3.45; // interior wall clamp X (outer wall 4.25, player half-width 0.3)
    public static final double HULL_HALF_L    = 16.65; // interior bow/stern wall clamp Z (outer wall 17.5)
    public static final double RAIL_TOP_Y     = UPPER_DECK_Y + 1.0; // 1-block-tall upper deck rail (Y=9.0)

    // update19: GeckoLib 5 negates Bedrock geo.x, so the visual ramp (geo.x +4.0..+15.32, rotated +45 deg down)
    // and the upper-deck rail opening render on the port (-X) side at ship-local lx = -4.0..-12.0, lz = -1.30..+1.30.
    public static final double RAMP_START_X     = -4.0;
    public static final double RAMP_END_X       = -12.0;
    public static final double RAMP_APRON_X     = -13.0;
    public static final double RAMP_HALF_W      = 1.30;  // outer ramp width (plank + curbs)
    public static final double RAMP_WALK_HALF_W = 1.05;  // walkable interior between the 0.25-block curbs
    public static final double RAMP_THICKNESS_Y = 0.50;  // vertical thickness of the 0.35-block plank tilted 45 deg

    private static final Field ABOVE_GROUND_TICK_FIELD = findField("aboveGroundTickCount");
    private static final Field ABOVE_GROUND_VEH_FIELD  = findField("aboveGroundVehicleTickCount");
    private static final Field CLIENT_FLOATING_FIELD   = findField("clientIsFloating");

    private static Field findField(String name) {
        try {
            Field f = ServerGamePacketListenerImpl.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Prevents survival-mode "Kicked for flying" while standing or walking on a moving airship. */
    public static void resetAboveGroundTicks(ServerPlayer sp) {
        if (sp.connection == null) return;
        try {
            if (ABOVE_GROUND_TICK_FIELD != null) ABOVE_GROUND_TICK_FIELD.setInt(sp.connection, 0);
            if (ABOVE_GROUND_VEH_FIELD != null) ABOVE_GROUND_VEH_FIELD.setInt(sp.connection, 0);
            if (CLIENT_FLOATING_FIELD != null) CLIENT_FLOATING_FIELD.setBoolean(sp.connection, false);
        } catch (Throwable ignored) {}
    }

    /** t58u: half-width of the walkable pointed upper bow extension at local Z (extension spans Z -21.0..-17.5). */
    public static double bowExtensionHalfWidth(double lz) {
        if (lz >= -17.5) return 4.0;
        if (lz >= -18.75) return 3.6;
        if (lz >= -19.85) return 2.6;
        if (lz >= -20.65) return 1.4;
        if (lz >= -21.0) return 0.45;
        return 0.0;
    }

    /** Top walkable surface Y of the deployed ramp at ship-local X (ramp spans lx = -4.0 at Y=8.0 down to lx = -12.0 at Y=0.0). */
    public static double rampSurfaceY(double lx) {
        double ax = Math.abs(lx);
        double startAbs = Math.abs(RAMP_START_X);
        double endAbs = Math.abs(RAMP_END_X);
        if (ax >= endAbs) return 0.0;
        double t = Mth.clamp((ax - startAbs) / (endAbs - startAbs), 0.0, 1.0);
        return Mth.lerp(t, UPPER_DECK_Y, 0.0);
    }

    /** True if ship-local (lx, lz) lies over the folded-down ramp footprint (including entry/exit apron). */
    public static boolean isInRampFootprint(double lx, double lz) {
        return lx <= RAMP_START_X + 0.55 && lx >= RAMP_APRON_X && Math.abs(lz) <= RAMP_HALF_W + 0.25;
    }

    public static void tickDeckCarry(AirshipEntity airship, Vec3 deltaPos, float deltaYawDeg) {
        AABB search = airship.getBoundingBox().inflate(20.0, 14.0, 20.0);
        java.util.LinkedHashSet<Player> players = new java.util.LinkedHashSet<>();
        for (Player p : airship.level().players()) {
            if (p.isAlive() && !p.isSpectator() && p.getVehicle() != airship && search.intersects(p.getBoundingBox())) players.add(p);
        }
        players.addAll(airship.level().getEntitiesOfClass(Player.class, search,
            p -> p.isAlive() && !p.isSpectator() && p.getVehicle() != airship));

        double yawRad = Math.toRadians(airship.getYRot());
        double cosY = Math.cos(yawRad);
        double sinY = Math.sin(yawRad);
        double dYawRad = Math.toRadians(deltaYawDeg);

        for (Player player : players) {
            // Compute player position in ship-local frame relative to the ship's previous position
            Vec3 prevShipPos = airship.position().subtract(deltaPos);
            Vec3 rel = player.position().subtract(prevShipPos);
            double prevYawRad = Math.toRadians(airship.getYRot() - deltaYawDeg);
            double pCos = Math.cos(prevYawRad);
            double pSin = Math.sin(prevYawRad);
            double lx = rel.x * pCos + rel.z * pSin;
            double ly = rel.y;
            double lz = -rel.x * pSin + rel.z * pCos;

            // 1. Folded-down boarding ramp collision (update19: port side lx = -4.0..-12.0, lz = -1.30..+1.30, thickness 0.50)
            // Fits the exact GeckoLib visual ramp size and thickness:
            // - Walking up or down steps smoothly onto the sloped top surface without falling through.
            // - Falling onto the ramp from above is caught on the top surface (no tunnelling).
            // - Players underneath the ramp are blocked by the underside (rY - RAMP_THICKNESS_Y) rather than snapped through.
            boolean onRamp = false;
            double targetLocalY = Double.NaN;
            if (airship.isRampDeployed() && isInRampFootprint(lx, lz)) {
                double rY = rampSurfaceY(Math.min(lx, RAMP_START_X));
                double botY = rY - RAMP_THICKNESS_Y;
                double vy = player.getDeltaMovement().y;
                boolean jumpingUp = vy > 0.25;
                if (ly >= rY - 1.15 && ly <= rY + 1.15) {
                    onRamp = true;
                    if (ly < rY + 0.35) {
                        lz = Mth.clamp(lz, -RAMP_WALK_HALF_W, RAMP_WALK_HALF_W);
                    }
                    if (!jumpingUp && (ly <= rY + 0.65 || ly + vy <= rY + 0.05)) {
                        targetLocalY = rY;
                    }
                } else if (ly > rY + 1.15 && ly <= rY + 3.0 && (vy < -0.35 || ly + vy <= rY + 0.1)) {
                    // Fast fall from above: catch on the ramp surface instead of tunnelling through
                    onRamp = true;
                    lz = Mth.clamp(lz, -RAMP_WALK_HALF_W, RAMP_WALK_HALF_W);
                    targetLocalY = rY;
                } else if (ly < rY - 1.15 && ly + player.getBbHeight() > botY && lx <= RAMP_START_X && lx >= RAMP_END_X) {
                    // Player is underneath the ramp: solid underside collision box prevents head clipping through
                    onRamp = true;
                    ly = Math.min(ly, botY - player.getBbHeight());
                    if (vy > 0.0) {
                        player.setDeltaMovement(player.getDeltaMovement().x, 0.0, player.getDeltaMovement().z);
                    }
                }
            }

            // 2. Hull interior & upper deck region (X: -4.4..4.4, Z: -17.6..17.6, Y: 0.5..12.5)
            boolean inHullFootprint = !onRamp && Math.abs(lx) <= 4.35 && Math.abs(lz) <= 17.55 && ly >= 0.5 && ly <= 12.5;
            boolean bowExtCandidate = !onRamp && !inHullFootprint && lz < -17.55 && lz >= -21.1
                && ly >= UPPER_DECK_Y - 1.0 && ly <= UPPER_DECK_Y + 2.5 && Math.abs(lx) <= 4.0;
            if (!onRamp && !inHullFootprint && !bowExtCandidate) continue;

            boolean isInsideInterior = false;
            if (inHullFootprint) {
                // --- Interior floors (Middle Y=5..8 and Lower Y=2..5): solid enclosing walls ---
                if (ly < UPPER_DECK_Y - 0.15) {
                    isInsideInterior = true;
                    // Solid side, bow, and stern walls so players cannot fall from middle or lower floors
                    lx = Mth.clamp(lx, -HULL_HALF_W, HULL_HALF_W);
                    lz = Mth.clamp(lz, -HULL_HALF_L, HULL_HALF_L);

                    // Captain's Cabin bulkhead wall on Lower Floor (Z=9.0, doorway at |lx| <= 1.1)
                    if (ly < LOWER_DECK_1_Y - 0.1 && Math.abs(lz - 9.0) < 0.45 && Math.abs(lx) > 1.05) {
                        lz = lz < 9.0 ? 8.55 : 9.45;
                    }
                } else {
                    // --- Upper Weather Deck (Y >= 8.0): 1-block-tall edge collision rails (Y=8.0..9.0) ---
                    boolean atRampOpening = airship.isRampDeployed() && lx < -(HULL_HALF_W - 0.2) && Math.abs(lz) <= 1.45;
                    if (ly < RAIL_TOP_Y - 0.05) {
                        // Below top of the 1-block rail: collide with rails so player stays on deck unless they jump or fly over!
                        if (!atRampOpening) {
                            lx = Mth.clamp(lx, -HULL_HALF_W, HULL_HALF_W);
                        } else if (lx < -HULL_HALF_W) {
                            lx = -HULL_HALF_W;
                        }
                        lz = Mth.clamp(lz, -HULL_HALF_L, HULL_HALF_L);
                    } else if (ly <= RAIL_TOP_Y + 0.35 && player.getDeltaMovement().y <= 0.1) {
                        // Standing on top of the 1-block gunwale rail edge
                        boolean onEdgeRail = (Math.abs(lx) >= HULL_HALF_W && Math.abs(lx) <= 4.35 && !atRampOpening)
                            || (Math.abs(lz) >= HULL_HALF_L && Math.abs(lz) <= 17.55);
                        if (onEdgeRail) {
                            targetLocalY = RAIL_TOP_Y;
                        }
                    }
                }

                // --- Staircases connecting the 3 decks ---
                // Upper (8.0) <-> Middle (5.0): X in [-1.2, 1.2], Z in [-8.0, -5.0]
                boolean inUpperStair = Math.abs(lx) <= 1.2 && lz >= -8.0 && lz <= -5.0 && ly >= LOWER_DECK_1_Y - 0.6 && ly <= UPPER_DECK_Y + 0.8;
                // Middle (5.0) <-> Lower (2.0): X in [-1.2, 1.2], Z in [1.0, 4.0]
                boolean inLowerStair = Math.abs(lx) <= 1.2 && lz >= 1.0 && lz <= 4.0 && ly >= LOWER_DECK_2_Y - 0.6 && ly <= LOWER_DECK_1_Y + 0.8;

                if (inUpperStair) {
                    double stairY = LOWER_DECK_1_Y + Mth.clamp(lz - (-8.0), 0.0, 3.0);
                    if (ly <= stairY + 0.45 && ly >= stairY - 1.0 && player.getDeltaMovement().y <= 0.15) {
                        targetLocalY = stairY;
                    }
                } else if (inLowerStair) {
                    double stairY = LOWER_DECK_2_Y + Mth.clamp(lz - 1.0, 0.0, 3.0);
                    if (ly <= stairY + 0.45 && ly >= stairY - 1.0 && player.getDeltaMovement().y <= 0.15) {
                        targetLocalY = stairY;
                    }
                }

                // --- Floor planes (only catch when falling/standing, never block jumping upward!) ---
                boolean jumpingUp = player.getDeltaMovement().y > 0.18;
                if (Double.isNaN(targetLocalY) && !jumpingUp) {
                    if (ly >= UPPER_DECK_Y - 0.85 && ly <= UPPER_DECK_Y + 0.35 && !inUpperStair && Math.abs(lx) <= 4.1 && Math.abs(lz) <= 17.3) {
                        targetLocalY = UPPER_DECK_Y;
                    } else if (ly >= LOWER_DECK_1_Y - 0.85 && ly <= LOWER_DECK_1_Y + 0.35 && !inLowerStair && Math.abs(lx) <= HULL_HALF_W + 0.25 && Math.abs(lz) <= HULL_HALF_L + 0.25) {
                        targetLocalY = LOWER_DECK_1_Y;
                    } else if (ly >= LOWER_DECK_2_Y - 1.5 && ly <= LOWER_DECK_2_Y + 0.35 && Math.abs(lx) <= HULL_HALF_W + 0.25 && Math.abs(lz) <= HULL_HALF_L + 0.25) {
                        targetLocalY = LOWER_DECK_2_Y;
                    }
                }

                // Prevent clipping upward through interior ceilings when jumping on Lower or Middle floor
                if (isInsideInterior && !inUpperStair && !inLowerStair) {
                    if (ly >= LOWER_DECK_2_Y && ly < LOWER_DECK_1_Y && ly + 1.8 > LOWER_DECK_1_Y - 0.2) {
                        ly = Math.min(ly, LOWER_DECK_1_Y - 2.0);
                        if (player.getDeltaMovement().y > 0) {
                            player.setDeltaMovement(player.getDeltaMovement().x, 0.0, player.getDeltaMovement().z);
                        }
                    } else if (ly >= LOWER_DECK_1_Y && ly < UPPER_DECK_Y && ly + 1.8 > UPPER_DECK_Y - 0.2) {
                        ly = Math.min(ly, UPPER_DECK_Y - 2.0);
                        if (player.getDeltaMovement().y > 0) {
                            player.setDeltaMovement(player.getDeltaMovement().x, 0.0, player.getDeltaMovement().z);
                        }
                    }
                }

                // --- Placed AirshipBlockGrid VoxelShapes & pressure plates ---
                BlockPos feetLocal = BlockPos.containing(lx, ly, lz);
                AirshipVirtualLevel vl = airship.getVirtualLevel();
                BlockState atFeet = vl.getBlockState(feetLocal);
                if (!atFeet.isAir()) {
                    vl.onEntityStepOn(feetLocal);
                    VoxelShape shape = atFeet.getCollisionShape(vl, feetLocal);
                    if (!shape.isEmpty() && !jumpingUp) {
                        double topY = feetLocal.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                        if (ly <= topY + 0.35 && ly >= topY - 1.0) {
                            targetLocalY = Math.max(Double.isNaN(targetLocalY) ? topY : targetLocalY, topY);
                        }
                    }
                }
            }

            // t58u: pointed upper bow extension (Z -21.0..-17.5) is walkable upper deck, with tapered side rails
            boolean onBowExt = false;
            if (!onRamp && lz < -17.55 && lz >= -21.1 && ly >= UPPER_DECK_Y - 1.0 && ly <= UPPER_DECK_Y + 2.5) {
                double halfW = bowExtensionHalfWidth(lz);
                if (halfW > 0 && Math.abs(lx) <= halfW + 0.3) {
                    onBowExt = true;
                    if (ly < RAIL_TOP_Y - 0.05) lx = Mth.clamp(lx, -(halfW - 0.3), Math.max(0.05, halfW - 0.3));
                    if (lz < -20.9) lz = -20.9;
                    if (Double.isNaN(targetLocalY) && player.getDeltaMovement().y <= 0.18 && ly <= UPPER_DECK_Y + 0.6) {
                        targetLocalY = UPPER_DECK_Y;
                    }
                }
            }

            // If player is high above the upper deck (flying out of ship), don't pull them back down
            if (Double.isNaN(targetLocalY) && !isInsideInterior && !onRamp && ly > RAIL_TOP_Y + 1.8) {
                continue;
            }

            // Transform ship-local (lx, newY, lz) into the ship's NEW world frame (position + new yaw):
            // This adds the airship's full velocity (deltaPos in X, Y, Z) and yaw rotation to the player!
            double newLocalY = Double.isNaN(targetLocalY) ? ly : targetLocalY;
            double worldX = airship.getX() + (lx * cosY - lz * sinY);
            double worldY = airship.getY() + newLocalY;
            double worldZ = airship.getZ() + (lx * sinY + lz * cosY);

            player.setPos(worldX, worldY, worldZ);
            if (!Double.isNaN(targetLocalY)) {
                if (player.getDeltaMovement().y < 0.0) {
                    player.setDeltaMovement(player.getDeltaMovement().x, 0.0, player.getDeltaMovement().z);
                }
                player.setOnGround(true);
                player.fallDistance = 0.0f;
            } else {
                // Player is jumping/airborne above deck while ship moves: keep ship's Y motion & prevent fall/fly kick
                player.fallDistance = 0.0f;
            }
            if (Math.abs(deltaYawDeg) > 1e-4) {
                player.setYRot(player.getYRot() + deltaYawDeg);
            }
            if (player instanceof ServerPlayer sp) {
                resetAboveGroundTicks(sp);
            }
        }
    }


    // Players that jumped from an SCU deck remain blocked until they leave the ship or land elsewhere.
    private static final java.util.Map<Player, AirshipEntity> DECK_JUMPS_SERVER = new java.util.WeakHashMap<>();
    private static final java.util.Map<Player, AirshipEntity> DECK_JUMPS_CLIENT = new java.util.WeakHashMap<>();

    public static boolean isOnScuDeckSurface(AirshipEntity ship, Player p) {
        if (ship.isRemoved() || ship.isZuckerborgAirship()) return false;
        net.minecraft.world.entity.Entity v = p.getVehicle();
        if (v == ship) return true;
        if (v instanceof AirshipPartEntity part && part.getParent() == ship) return true;
        Vec3 l = ship.worldToLocal(p.position());
        double x = l.x, y = l.y, z = l.z;
        if (ship.isRampDeployed() && isInRampFootprint(x, z)) {
            double r = rampSurfaceY(Math.min(x, RAMP_START_X));
            if (y >= r - 0.3 && y <= r + 0.3) return true;
        }
        if (z < -17.3 && z >= -21.1 && Math.abs(x) <= bowExtensionHalfWidth(Math.max(z, -21.0)) + 0.3
                && Math.abs(y - UPPER_DECK_Y) <= 0.3) return true;
        if (Math.abs(x) > 4.35 || Math.abs(z) > 17.55) return false;

        if (Math.abs(x) <= 4.1 && Math.abs(z) <= 17.3 && Math.abs(y - UPPER_DECK_Y) <= 0.3) return true;
        if (Math.abs(x) <= HULL_HALF_W + 0.25 && Math.abs(z) <= HULL_HALF_L + 0.25
                && (Math.abs(y - LOWER_DECK_1_Y) <= 0.3 || Math.abs(y - LOWER_DECK_2_Y) <= 0.3)) return true;
        boolean rail = Math.abs(x) >= HULL_HALF_W - 0.1 || Math.abs(z) >= HULL_HALF_L - 0.1;
        if (rail && Math.abs(y - RAIL_TOP_Y) <= 0.3) return true;
        if (Math.abs(x) <= 1.2) {
            if (z >= -8.0 && z <= -5.0 && Math.abs(y - (LOWER_DECK_1_Y + Mth.clamp(z + 8.0, 0.0, 3.0))) <= 0.35) return true;
            if (z >= 1.0 && z <= 4.0 && Math.abs(y - (LOWER_DECK_2_Y + Mth.clamp(z - 1.0, 0.0, 3.0))) <= 0.35) return true;
        }
        AirshipVirtualLevel vl = ship.getVirtualLevel();
        for (double off : new double[] {0.05, 0.3}) {
            BlockPos bp = BlockPos.containing(x, y - off, z);
            BlockState bs = vl.getBlockState(bp);
            if (!bs.isAir()) {
                VoxelShape shape = bs.getCollisionShape(vl, bp);
                if (!shape.isEmpty()) {
                    double top = bp.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                    if (Math.abs(y - top) <= 0.3) return true;
                }
            }
        }
        return false;
    }

    /** Shared client/server check for Chromatic Rocket Boots. */
    public static boolean blocksRocketBoots(Player p) {
        java.util.Map<Player, AirshipEntity> DECK_JUMPS = p.level().isClientSide() ? DECK_JUMPS_CLIENT : DECK_JUMPS_SERVER;
        AirshipEntity found = null;
        AABB box = p.getBoundingBox().inflate(32.0, 16.0, 32.0);
        for (AirshipEntity ship : p.level().getEntitiesOfClass(AirshipEntity.class, box)) {
            if (isOnScuDeckSurface(ship, p)) { found = ship; break; }
        }
        net.minecraft.world.entity.Entity v = p.getVehicle();
        if (found == null && v instanceof AirshipEntity ship && !ship.isZuckerborgAirship()) found = ship;
        if (found != null) {
            DECK_JUMPS.put(p, found);
            return true;
        }
        AirshipEntity previous = DECK_JUMPS.get(p);
        if (previous != null) {
            if (!previous.isRemoved() && previous.level() == p.level() && previous.isPlayerOnBoard(p)) {
                // Jumping on the deck must not bypass the restriction with a double-tap.
                return true;
            }
            DECK_JUMPS.remove(p);
        }
        return false;
    }

    private AirshipDeckPhysics() {}
}
