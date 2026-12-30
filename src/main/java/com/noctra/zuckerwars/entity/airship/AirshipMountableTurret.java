package com.noctra.zuckerwars.entity.airship;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Common interface & helpers for craftable turrets mounted onto SCU Airship: Galleon hardpoints:
 * - Portable AI Sentry Turret, High Voltage AI Sentry Turret, and AI Sentry Cannon.
 * - Fixed outward facing (never pointing into or across the hull), +-50 deg max aim cone,
 *   no automatic rotation, +-30 deg manual rotation steps, strict block + hull line-of-sight,
 *   easy left-click inventory access, and sneak + 3 empty-hand left-click owner removal.
 */
public interface AirshipMountableTurret {
    void setMountedAirship(@Nullable UUID airshipId, int hardpointIndex);
    @Nullable UUID getMountedAirshipId();
    int getMountedHardpointIndex();
    void setAirshipRedstonePowered(boolean powered);
    void triggerAirshipSalvo(Vec3 forwardWorldDir);

    /** Fixed user rotation offset (degrees) relative to the hardpoint's outward base direction. Clamped so it always faces outward. */
    float getMountYawOffsetDeg();
    void setMountYawOffsetDeg(float offsetDeg);

    default void rotateMountYawBy(float deltaDeg) {
        float maxOff = (float) ZuckerwarsConfig.airshipTurretMaxOffsetDeg();
        setMountYawOffsetDeg(Mth.clamp(getMountYawOffsetDeg() + deltaDeg, -maxOff, maxOff));
    }

    /** World-space fixed outward unit vector for this mounted turret (incorporating ship yaw + hardpoint outward vector + user offset). */
    static @Nullable Vec3 getFixedOutwardDir(Level level, @Nullable UUID shipId, int hardpointIndex, float mountYawOffsetDeg) {
        if (shipId == null || !(level instanceof ServerLevel sl)) return null;
        if (!(sl.getEntity(shipId) instanceof AirshipEntity ship)) return null;
        return ship.getHardpointOutwardWorldDir(hardpointIndex, mountYawOffsetDeg);
    }

    /** Minecraft entity yaw (deg, where 0=+Z, 180=-Z, -90=+X, +90=-X) corresponding to a horizontal world direction vector. */
    static float dirToMinecraftYaw(Vec3 dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
    }

    /**
     * Checks whether a target position from muzzle is within the mounted turret's fixed outward aim cone
     * (default +-50 degrees in yaw and +-50 degrees in pitch, and never behind/into the airship).
     */
    static boolean isWithinAimCone(Level level, @Nullable UUID shipId, int hardpointIndex, float mountYawOffsetDeg,
                                   Vec3 muzzle, Vec3 targetPos) {
        if (shipId == null) return true;
        Vec3 out = getFixedOutwardDir(level, shipId, hardpointIndex, mountYawOffsetDeg);
        if (out == null) return true;
        Vec3 toTarget = targetPos.subtract(muzzle);
        double dist = toTarget.length();
        if (dist < 1e-4) return false;
        double maxDeg = ZuckerwarsConfig.airshipTurretMaxAimDeg();

        // Check horizontal yaw angle relative to fixed outward direction
        double horizLen = Math.hypot(toTarget.x, toTarget.z);
        if (horizLen > 1e-4) {
            double hx = toTarget.x / horizLen;
            double hz = toTarget.z / horizLen;
            double dotH = Mth.clamp(hx * out.x + hz * out.z, -1.0, 1.0);
            double yawDiffDeg = Math.toDegrees(Math.acos(dotH));
            if (yawDiffDeg > maxDeg) return false;
        }
        // Check vertical pitch angle relative to horizontal outward plane
        double pitchDeg = Math.abs(Math.toDegrees(Math.atan2(toTarget.y, Math.max(1e-4, horizLen))));
        if (pitchDeg > maxDeg) return false;

        // Also check total 3D cone angle
        Vec3 norm = toTarget.scale(1.0 / dist);
        double dot3 = Mth.clamp(norm.x * out.x + norm.z * out.z, -1.0, 1.0);
        return Math.toDegrees(Math.acos(dot3)) <= maxDeg;
    }

    /**
     * Strict line-of-sight check: no world solid blocks (excluding anchorPos) AND no airship hull/virtual blocks
     * obstructing the shot from muzzle to targetPos.
     */
    static boolean hasClearLineOfSight(ServerLevel level, Entity turret, Vec3 muzzle, Vec3 targetPos,
                                       @Nullable BlockPos anchorPos, @Nullable UUID mountedAirshipId) {
        BlockHitResult hit = level.clip(new ClipContext(muzzle, targetPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, turret));
        if (hit.getType() == HitResult.Type.BLOCK) {
            if (anchorPos == null || !hit.getBlockPos().equals(anchorPos)) {
                return false;
            }
        }
        // If mounted on an airship, also verify the shot doesn't pass through the ship's own hull or placed virtual blocks
        if (mountedAirshipId != null && level.getEntity(mountedAirshipId) instanceof AirshipEntity ship) {
            Vec3 delta = targetPos.subtract(muzzle);
            double len = delta.length();
            if (len > 0.6) {
                Vec3 stepDir = delta.scale(1.0 / len);
                double maxCheck = Math.min(len - 0.3, 40.0);
                for (double d = 0.85; d <= maxCheck; d += 0.5) {
                    Vec3 sample = muzzle.add(stepDir.scale(d));
                    Vec3 local = ship.worldToLocal(sample);
                    // Interior hull solid check: inside hull bounds (X: -3.5..3.5, Y: 0.0..7.85, Z: -16.8..16.8)
                    if (Math.abs(local.x) < 3.45 && local.y >= 0.0 && local.y <= 7.85 && Math.abs(local.z) < 16.8) {
                        return false;
                    }
                    BlockPos bp = BlockPos.containing(local.x, local.y, local.z);
                    if (ship.getBlockGrid().inBounds(bp) && !ship.getVirtualLevel().getBlockState(bp).isAir()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Autopilot target filter when mounted on an airship in autopilot mode.
     */
    static @Nullable Boolean autopilotFilter(Level level, @Nullable UUID shipId, Entity candidate) {
        if (shipId == null || !(level instanceof ServerLevel sl)) return null;
        return sl.getEntity(shipId) instanceof AirshipEntity ship ? ship.autopilotTargetFilter(candidate) : null;
    }

    /**
     * t55u: Easy left-click inventory access + safe owner-only 3-punch removal for mounted turrets:
     * - Normal left-click (not sneaking) on a mounted turret opens its inventory menu directly!
     * - Sneak + empty-hand left-click 3 times (by the placing player) removes the turret and returns item + ammo.
     */
    /** t56u: "Remove Turret" button - unmounts a mounted turret and drops the turret item + its own inventory in place at the hardpoint. */
    static boolean removeMountedAndDropInPlace(ServerLevel level, Entity turret, @Nullable UUID mountedAirshipId, int hardpointIndex,
                                               ItemStack dropItem, @Nullable Container extraInventory) {
        if (mountedAirshipId == null || !(level.getEntity(mountedAirshipId) instanceof AirshipEntity ship)) return false;
        ship.unmountTurret(hardpointIndex);
        double x = turret.getX(), y = turret.getY() + 0.3, z = turret.getZ();
        net.minecraft.world.entity.item.ItemEntity drop = new net.minecraft.world.entity.item.ItemEntity(level, x, y, z, dropItem.copy());
        drop.setDeltaMovement(Vec3.ZERO);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
        if (extraInventory != null) {
            for (int i = 0; i < extraInventory.getContainerSize(); i++) {
                ItemStack st = extraInventory.getItem(i);
                if (!st.isEmpty()) {
                    net.minecraft.world.entity.item.ItemEntity d = new net.minecraft.world.entity.item.ItemEntity(level, x, y, z, st.copy());
                    d.setDeltaMovement(Vec3.ZERO);
                    d.setDefaultPickUpDelay();
                    level.addFreshEntity(d);
                }
                extraInventory.setItem(i, ItemStack.EMPTY);
            }
        }
        level.playSound(null, x, y, z, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 1.0f, 0.8f);
        turret.discard();
        return true;
    }

    /** Opens a mounted turret's inventory menu for a server player. */
    static boolean openTurretMenu(ServerPlayer sp, Entity turret) {
        if (!(turret instanceof MenuProvider mp)) return false;
        sp.openMenu(mp, buf -> {
            buf.writeBoolean(false);
            buf.writeBlockPos(BlockPos.ZERO);
            buf.writeInt(turret.getId());
        });
        return true;
    }

    final class PunchRemovalTracker {
        private int punches = 0;
        private long lastPunchTick = -1000L;

        public boolean onPunch(ServerLevel level, Entity turret, @Nullable UUID mountedAirshipId, int hardpointIndex,
                               @Nullable UUID ownerUuid, DamageSource source, ItemStack dropItem, @Nullable Container extraInventory) {
            if (mountedAirshipId == null) return false;
            Entity direct = source.getDirectEntity();
            if (!(direct instanceof Player attacker)) return false;

            // Normal left-click (not sneaking): open turret inventory menu directly so it is effortless to access!
            if (!attacker.isShiftKeyDown() && turret instanceof MenuProvider mp && attacker instanceof ServerPlayer sp) {
                if (sp.distanceToSqr(turret) <= 5.5 * 5.5) {
                    sp.openMenu(mp, buf -> {
                        buf.writeBoolean(false);
                        buf.writeBlockPos(BlockPos.ZERO);
                        buf.writeInt(turret.getId());
                    });
                    return true;
                }
            }

            // Sneak + empty-hand 3-punch removal (owner only)
            if (!attacker.getMainHandItem().isEmpty()) return false;
            if (ownerUuid != null && !ownerUuid.equals(attacker.getUUID())) {
                if (attacker instanceof ServerPlayer sp) {
                    sp.sendOverlayMessage(Component.literal("Only the player who mounted this turret can remove it"));
                }
                return true;
            }
            long now = level.getGameTime();
            if (now - lastPunchTick > 100L) {
                punches = 0;
            }
            lastPunchTick = now;
            punches++;
            if (punches < 3) {
                level.playSound(null, turret.getX(), turret.getY() + 0.8, turret.getZ(),
                    SoundEvents.ANVIL_HIT, SoundSource.BLOCKS, 0.85f, 1.1f + punches * 0.15f);
                if (attacker instanceof ServerPlayer sp) {
                    sp.sendOverlayMessage(Component.literal("Turret loosening (" + punches + "/3)"));
                }
                return true;
            }
            if (level.getEntity(mountedAirshipId) instanceof AirshipEntity ship) {
                ship.unmountTurret(hardpointIndex);
            }
            if (!attacker.getInventory().add(dropItem.copy())) {
                attacker.drop(dropItem.copy(), false);
            }
            if (extraInventory != null) {
                for (int i = 0; i < extraInventory.getContainerSize(); i++) {
                    ItemStack st = extraInventory.getItem(i);
                    if (!st.isEmpty()) {
                        if (!attacker.getInventory().add(st.copy())) {
                            attacker.drop(st.copy(), false);
                        }
                        extraInventory.setItem(i, ItemStack.EMPTY);
                    }
                }
            }
            level.playSound(null, turret.getX(), turret.getY() + 0.8, turret.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);
            if (attacker instanceof ServerPlayer sp) {
                sp.sendOverlayMessage(Component.literal("Turret removed from hardpoint"));
            }
            turret.discard();
            return true;
        }
    }

    /** t61u: other-airship target for a mounted turret when its ship's autopilot "Target Other Airships" mode is on. */
    static @Nullable AirshipEntity otherAirshipTarget(Level level, @Nullable UUID shipId, Entity turret, double range) {
        if (shipId == null || !(level instanceof ServerLevel sl)) return null;
        if (!(sl.getEntity(shipId) instanceof AirshipEntity ship)) return null;
        return ship.findOtherAirshipTargetForTurret(sl, turret.position(), range);
    }

    static Vec3 airshipAimPoint(AirshipEntity ship) {
        return new Vec3(ship.getX(), ship.getY() + 4.0, ship.getZ());
    }
}
