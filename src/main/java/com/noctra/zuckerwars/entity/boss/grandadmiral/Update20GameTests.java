package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.noctra.zuckerwars.client.airship.ZbGalleonWeaponBarsHud;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipMountableTurret;
import com.noctra.zuckerwars.entity.airship.AirshipPartEntity;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;
import com.noctra.zuckerwars.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;

/**
 * Update 20 GameTests:
 * - Zuckerborg Airship Galleon keeps all surviving turrets/cannons attached across cross-dimension portal teleports
 * - 10 b/s vertical ascent & descent speed
 * - Zero ground clipping during downward pursuit and portal arrival
 * - Full poison, drowning, and fire immunity on galleon, parts, and mounted weapons
 * - Forward speed range 3.0..22.0 b/s catch-up + CONFIG_VERSION 23 migration
 * - Boss bar & 12 weapon bars only appear within 200 blocks of a player who attacked the galleon (and never stick)
 */
final class Update20GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u20_zb_galleon_portal_weapons", () -> Update20GameTests::portalWeapons);
        AdmiralGameTests.TEST_FUNCTIONS.register("u20_zb_galleon_vertical_speed", () -> Update20GameTests::verticalSpeed);
        AdmiralGameTests.TEST_FUNCTIONS.register("u20_zb_galleon_no_ground_clip", () -> Update20GameTests::noGroundClip);
        AdmiralGameTests.TEST_FUNCTIONS.register("u20_zb_galleon_immunities", () -> Update20GameTests::immunities);
        AdmiralGameTests.TEST_FUNCTIONS.register("u20_zb_galleon_speed_range", () -> Update20GameTests::speedRange);
        AdmiralGameTests.TEST_FUNCTIONS.register("u20_zb_galleon_health_bars", () -> Update20GameTests::healthBars);
    }

    private static ZuckerborgAirshipEntity spawnZbShip(GameTestHelper h, double dy) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        ZuckerborgAirshipEntity ship = ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(p.getX() + 0.5, p.getY() + dy, p.getZ() + 0.5, 0f, 0f);
        sl.addFreshEntity(ship);
        ship.tick();
        ship.ensureWeaponsMounted(sl);
        return ship;
    }

    /** Verifies all surviving mounted cannons & turrets stay attached with preserved HP across cross-dimension teleports. */
    static void portalWeapons(GameTestHelper h) {
        ServerLevel from = h.getLevel();
        ServerLevel dest = from.getServer().getLevel(Level.NETHER);
        h.assertTrue(dest != null && dest != from, "destination Nether dimension available");

        ZuckerborgAirshipEntity ship = spawnZbShip(h, 110);
        h.assertTrue(ship.countLiveMountedWeapons(from) == 12, "starts with 12 live weapons, got " + ship.countLiveMountedWeapons(from));

        // Damage 1 weapon (T1) and destroy 1 weapon (C1) before teleporting
        int damagedSlot = ZuckerborgAirshipEntity.TOP_TURRET_SLOTS[0];
        int destroyedSlot = ZuckerborgAirshipEntity.MIDDLE_CANNON_SLOTS[0];
        LivingEntity damaged = (LivingEntity) ship.getMountedTurretEntity(from, damagedSlot);
        float targetHp = Math.max(1.0f, damaged.getMaxHealth() * 0.4f);
        damaged.setHealth(targetHp);
        Entity destroyed = ship.getMountedTurretEntity(from, destroyedSlot);
        destroyed.discard();
        ship.tick();
        h.assertTrue(ship.countLiveMountedWeapons(from) == 11, "11 surviving weapons before teleport");

        // Record old-dimension weapon UUIDs to verify none remain stranded
        Map<Integer, UUID> oldIds = new HashMap<>();
        for (int i = 0; i < AirshipEntity.HARDPOINTS.size(); i++) {
            Entity w = ship.getMountedTurretEntity(from, i);
            if (w != null && w.isAlive()) oldIds.put(i, w.getUUID());
        }

        // Real cross-dimension teleport (Overworld -> Nether)
        Vec3 destPos = new Vec3(0.5, 72.0, 0.5);
        TeleportTransition tt = new TeleportTransition(dest, destPos, Vec3.ZERO, 90.0f, 0.0f, TeleportTransition.DO_NOTHING);
        Entity moved = ship.teleport(tt);
        h.assertTrue(moved instanceof ZuckerborgAirshipEntity, "ship teleported to destination dimension");
        ZuckerborgAirshipEntity destShip = (ZuckerborgAirshipEntity) moved;
        h.assertTrue(destShip.level() == dest, "new ship is in destination dimension");

        // Tick 10 times in destination dimension and verify all 11 surviving weapons stay attached at exact hardpoints
        for (int t = 0; t < 10; t++) {
            destShip.tick();
        }
        h.assertTrue(destShip.countLiveMountedWeapons(dest) == 11,
            "all 11 surviving weapons attached in dest dim, got " + destShip.countLiveMountedWeapons(dest));
        h.assertTrue(destShip.getMountedTurretEntity(dest, destroyedSlot) == null,
            "destroyed C1 stayed destroyed (no duplicate respawn)");

        LivingEntity movedDamaged = (LivingEntity) destShip.getMountedTurretEntity(dest, damagedSlot);
        h.assertTrue(movedDamaged != null && movedDamaged.isAlive(), "damaged T1 survived teleport");
        h.assertTrue(Math.abs(movedDamaged.getHealth() - targetHp) < 0.1f,
            "damaged T1 preserved exact HP " + targetHp + ", got " + movedDamaged.getHealth());

        // Verify exact hardpoint attachment & rebinding for all 11 weapons
        for (int slot : oldIds.keySet()) {
            Entity w = destShip.getMountedTurretEntity(dest, slot);
            h.assertTrue(w != null && w.isAlive() && w.level() == dest, "slot " + slot + " alive in dest dim");
            Vec3 expected = destShip.localToWorld(AirshipEntity.HARDPOINTS.get(slot).localPos());
            h.assertTrue(w.position().distanceTo(expected) < 0.5,
                "slot " + slot + " snapped to hardpoint (dist=" + w.position().distanceTo(expected) + ")");
            if (w instanceof AirshipMountableTurret mt) {
                h.assertTrue(destShip.getUUID().equals(mt.getMountedAirshipId()) && mt.getMountedHardpointIndex() == slot,
                    "slot " + slot + " rebound to new ship UUID");
            }
            // Old dimension should have zero live stranded copies
            Entity stranded = from.getEntity(oldIds.get(slot));
            h.assertTrue(stranded == null || !stranded.isAlive() || stranded.isRemoved(),
                "old dimension has no stranded live weapon for slot " + slot);
        }

        // Verify DATA_WEAPON_BARS reflects 11 alive + 1 dead (C1)
        List<ZbGalleonWeaponBarsHud.Entry> bars = ZbGalleonWeaponBarsHud.parse(destShip.getWeaponBarsData());
        h.assertTrue(bars.size() == 12 && !bars.get(0).alive(), "weapon bars accurate after teleport: " + destShip.getWeaponBarsData());

        // Second consecutive cross-dimension teleport (Nether -> Overworld)
        TeleportTransition ttBack = new TeleportTransition(from, new Vec3(ship.getX(), 115.0, ship.getZ()), Vec3.ZERO, 0.0f, 0.0f, TeleportTransition.DO_NOTHING);
        ZuckerborgAirshipEntity backShip = (ZuckerborgAirshipEntity) destShip.teleport(ttBack);
        h.assertTrue(backShip != null && backShip.level() == from, "second consecutive teleport succeeded");
        for (int t = 0; t < 5; t++) backShip.tick();
        h.assertTrue(backShip.countLiveMountedWeapons(from) == 11,
            "all 11 weapons still attached after 2nd consecutive teleport, got " + backShip.countLiveMountedWeapons(from));

        backShip.discard();
        h.succeed();
    }

    /** Verifies 10.0 b/s (0.5 b/tick) vertical ascent and descent speed. */
    static void verticalSpeed(GameTestHelper h) {
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonVerticalSpeedBps() - 10.0) < 1e-6,
            "default vertical speed 10.0 b/s, got " + ZuckerwarsConfig.zbGalleonVerticalSpeedBps());

        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 90);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        sl.addFreshEntity(p);
        ship.recordPlayerAttack(p, 5f);

        // Climb test: place player 60 blocks above ship
        p.setPos(ship.getX(), ship.getY() + 60.0, ship.getZ() - 30.0);
        double peakAscendBps = 0.0;
        for (int t = 0; t < 20; t++) {
            double yBefore = ship.getY();
            ship.tick();
            peakAscendBps = Math.max(peakAscendBps, (ship.getY() - yBefore) * 20.0);
        }
        h.assertTrue(peakAscendBps >= 9.0 && peakAscendBps <= 10.5,
            "ascent speed reaches ~10.0 b/s, got " + peakAscendBps);

        // Descent test: place ship high up and player 60 blocks below (still well above ground)
        ship.setPos(ship.getX(), ship.getY() + 70.0, ship.getZ());
        p.setPos(ship.getX(), ship.getY() - 60.0, ship.getZ() - 30.0);
        double peakDescendBps = 0.0;
        for (int t = 0; t < 20; t++) {
            double yBefore = ship.getY();
            ship.tick();
            peakDescendBps = Math.max(peakDescendBps, (yBefore - ship.getY()) * 20.0);
        }
        h.assertTrue(peakDescendBps >= 9.0 && peakDescendBps <= 10.5,
            "descent speed reaches ~10.0 b/s, got " + peakDescendBps);

        ship.discard();
        h.succeed();
    }

    /** Verifies the Zuckerborg Airship Galleon cannot clip into solid ground during downward pursuit or portal exit. */
    static void noGroundClip(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        int floorY = origin.getY() + 14;
        // Build a solid stone platform under the hull footprint
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -18; dz <= 18; dz++) {
                sl.setBlockAndUpdate(new BlockPos(origin.getX() + dx, floorY, origin.getZ() + dz), Blocks.STONE.defaultBlockState());
            }
        }
        double solidTopY = floorY + 1.0;

        ZuckerborgAirshipEntity ship = ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(origin.getX() + 0.5, solidTopY + 3.0, origin.getZ() + 0.5, 35.0f, 0.0f);
        sl.addFreshEntity(ship);
        ship.ensureWeaponsMounted(sl);

        // Place target BELOW the stone platform to force aggressive downward pursuit
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(origin.getX() + 0.5, floorY - 8.0, origin.getZ() + 0.5);
        sl.addFreshEntity(p);
        ship.recordPlayerAttack(p, 5f);

        for (int t = 0; t < 30; t++) {
            ship.tick();
            h.assertTrue(ship.getY() >= solidTopY - 0.01,
                "hull never clipped below solid ground " + solidTopY + ", got Y=" + ship.getY());
            h.assertTrue(ship.getY() + AirshipDeckPhysics.UPPER_DECK_Y >= solidTopY - 0.01,
                "top deck never clipped below solid ground");
        }

        // Portal arrival clamp check: candidate Y inside the stone platform must lift cleanly to >= solidTopY
        double safeY = ship.clampYAboveRotatedGround(sl, origin.getX() + 0.5, origin.getZ() + 0.5, floorY - 2.0, false, true);
        h.assertTrue(safeY >= solidTopY - 0.01,
            "portal arrival Y clamped above solid ground " + solidTopY + ", got " + safeY);

        ship.discard();
        h.succeed();
    }

    /** Verifies full poison, drowning, and fire immunity on the galleon, its parts, and its mounted weapons. */
    static void immunities(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 110);
        float startHp = ship.getAirshipHealth();

        h.assertTrue(ship.fireImmune(), "galleon is fireImmune");
        ship.setRemainingFireTicks(100);
        h.assertTrue(ship.getRemainingFireTicks() == 0, "galleon clears fire ticks");
        h.assertTrue(!ship.displayFireAnimation(), "galleon never displays fire animation");

        DamageSource poison = sl.damageSources().source(NeoForgeMod.POISON_DAMAGE);
        DamageSource drown = sl.damageSources().drown();
        DamageSource inFire = sl.damageSources().inFire();
        DamageSource onFire = sl.damageSources().onFire();
        DamageSource lava = sl.damageSources().lava();
        DamageSource hotFloor = sl.damageSources().hotFloor();
        DamageSource suffocate = sl.damageSources().inWall();

        DamageSource[] immuneSources = { poison, drown, inFire, onFire, lava, hotFloor, suffocate };
        for (DamageSource ds : immuneSources) {
            h.assertTrue(!ship.hurtServer(sl, ds, 25.0f), "galleon immune to " + ds.getMsgId());
        }
        h.assertTrue(Math.abs(ship.getAirshipHealth() - startHp) < 1e-4, "galleon HP unchanged after immune hits");

        // Verify part entities are also immune and fireImmune
        AirshipPartEntity part = (AirshipPartEntity) ship.getParts()[0];
        h.assertTrue(part.fireImmune(), "galleon part is fireImmune");
        for (DamageSource ds : immuneSources) {
            h.assertTrue(!part.hurtServer(sl, ds, 25.0f), "galleon part immune to " + ds.getMsgId());
        }
        h.assertTrue(Math.abs(ship.getAirshipHealth() - startHp) < 1e-4, "galleon HP unchanged after part immune hits");

        // Verify mounted weapons resist poison/drowning/fire too (while still taking normal attack damage)
        LivingEntity turret = (LivingEntity) ship.getMountedTurretEntity(sl, ZuckerborgAirshipEntity.TOP_TURRET_SLOTS[0]);
        float tHp = turret.getHealth();
        h.assertTrue(!turret.canBeAffected(new MobEffectInstance(MobEffects.POISON, 100, 1)), "mounted turret immune to POISON effect");
        for (DamageSource ds : immuneSources) {
            h.assertTrue(!turret.hurtServer(sl, ds, 10.0f), "mounted turret immune to " + ds.getMsgId());
        }
        h.assertTrue(Math.abs(turret.getHealth() - tHp) < 1e-4, "mounted turret HP unchanged after immune hits");
        h.assertTrue(turret.hurtServer(sl, sl.damageSources().generic(), 5.0f), "mounted turret still takes normal combat damage");

        ship.discard();
        h.succeed();
    }

    /** Verifies forward speed range 3.0..22.0 b/s and CONFIG_VERSION 23 migration. */
    static void speedRange(GameTestHelper h) {
        h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION == 24, "CONFIG_VERSION is 24");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonFlightSpeedBps() - 3.0) < 1e-6, "min speed 3.0 b/s");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonBoostFlightSpeedBps() - 22.0) < 1e-6, "max catch-up speed 22.0 b/s");

        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 120);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        sl.addFreshEntity(p);
        ship.recordPlayerAttack(p, 5f);

        // Close / orbit range -> 3.0 b/s
        p.setPos(ship.getX(), ship.getY(), ship.getZ() - 28.0);
        double closeBps = ship.movementSpeedBpsFor(p, ship);
        h.assertTrue(Math.abs(closeBps - 3.0) < 1e-6, "close speed is 3.0 b/s, got " + closeBps);

        // Mid range (~118 blocks) -> smoothly interpolated between 3.0 and 22.0
        p.setPos(ship.getX(), ship.getY(), ship.getZ() - 118.0);
        double midBps = ship.movementSpeedBpsFor(p, ship);
        h.assertTrue(midBps > 8.0 && midBps < 18.0, "mid-range speed smoothly interpolated, got " + midBps);

        // Far catch-up range (>= 200 blocks) -> 22.0 b/s
        p.setPos(ship.getX(), ship.getY(), ship.getZ() - 220.0);
        double farBps = ship.movementSpeedBpsFor(p, ship);
        h.assertTrue(Math.abs(farBps - 22.0) < 1e-6, "far catch-up speed is 22.0 b/s, got " + farBps);

        // Verify actual flight reaches ~22 b/s when chasing distant player
        double peakBps = 0.0;
        for (int t = 0; t < 25; t++) {
            double targetZ = ship.getZ() - 220.0;
            sl.getChunk(net.minecraft.util.Mth.floor(ship.getX()) >> 4, net.minecraft.util.Mth.floor(targetZ) >> 4);
            p.setPos(ship.getX(), ship.getY(), targetZ);
            ship.tick();
            Vec3 v = ship.getDeltaMovement();
            peakBps = Math.max(peakBps, Math.hypot(v.x, v.z) * 20.0);
        }
        h.assertTrue(peakBps >= 20.0 && peakBps <= 22.5, "actual catch-up flight reaches ~22 b/s, got " + peakBps);

        // Verify CONFIG_VERSION 22 -> 23 migration migrates untouched defaults and preserves custom values
        int oldVer = ZuckerwarsConfig.VERSION.get();
        double oldMin = ZuckerwarsConfig.ZB_GALLEON_FLIGHT_SPEED_BPS.get();
        double oldMax = ZuckerwarsConfig.ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS.get();
        double oldBossR = ZuckerwarsConfig.ZB_GALLEON_BOSS_BAR_RADIUS.get();
        double oldWepR = ZuckerwarsConfig.ZB_GALLEON_WEAPON_BAR_RADIUS.get();
        try {
            ZuckerwarsConfig.VERSION.set(22);
            ZuckerwarsConfig.ZB_GALLEON_FLIGHT_SPEED_BPS.set(4.0);
            ZuckerwarsConfig.ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS.set(7.0);
            ZuckerwarsConfig.ZB_GALLEON_BOSS_BAR_RADIUS.set(150.0);
            ZuckerwarsConfig.ZB_GALLEON_WEAPON_BAR_RADIUS.set(118.0);
            ZuckerwarsConfig.migrateForTest();
            h.assertTrue(ZuckerwarsConfig.VERSION.get() == 24, "version bumped to 24");
            h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonFlightSpeedBps() - 3.0) < 1e-6, "migrated 4.0 -> 3.0");
            h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonBoostFlightSpeedBps() - 22.0) < 1e-6, "migrated 7.0 -> 22.0");
            h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonBossBarRadius() - 200.0) < 1e-6, "migrated boss bar 150 -> 200");
            h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonWeaponBarRadius() - 200.0) < 1e-6, "migrated weapon bar 118 -> 200");
            // Custom values preserved
            ZuckerwarsConfig.VERSION.set(22);
            ZuckerwarsConfig.ZB_GALLEON_FLIGHT_SPEED_BPS.set(5.5);
            ZuckerwarsConfig.ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS.set(19.0);
            ZuckerwarsConfig.migrateForTest();
            h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonFlightSpeedBps() - 5.5) < 1e-6, "custom min speed preserved");
            h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonBoostFlightSpeedBps() - 19.0) < 1e-6, "custom max speed preserved");
        } finally {
            ZuckerwarsConfig.VERSION.set(oldVer);
            ZuckerwarsConfig.ZB_GALLEON_FLIGHT_SPEED_BPS.set(oldMin);
            ZuckerwarsConfig.ZB_GALLEON_BOOST_FLIGHT_SPEED_BPS.set(oldMax);
            ZuckerwarsConfig.ZB_GALLEON_BOSS_BAR_RADIUS.set(oldBossR);
            ZuckerwarsConfig.ZB_GALLEON_WEAPON_BAR_RADIUS.set(oldWepR);
        }

        ship.discard();
        h.succeed();
    }

    /** Verifies boss bar and 12 weapon bars only show within 200 blocks of a player who attacked the galleon, and never stick. */
    static void healthBars(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 110);

        Player attacker = h.makeMockPlayer(GameType.SURVIVAL);
        Player bystander = h.makeMockPlayer(GameType.SURVIVAL);
        attacker.setPos(ship.getX(), ship.getY() + 4.0, ship.getZ() - 40.0);
        bystander.setPos(ship.getX(), ship.getY() + 4.0, ship.getZ() - 40.0);
        sl.addFreshEntity(attacker);
        sl.addFreshEntity(bystander);
        ship.tick();

        // 1. Before attacking (even within 200b): neither player sees weapon bars or is in attacker list
        h.assertTrue(!ship.hasPlayerAttacked(attacker.getUUID()), "attacker not registered before hitting");
        h.assertTrue(!ZbGalleonWeaponBarsHud.shouldRenderFor(attacker, ship), "weapon bars hidden before attacking");
        h.assertTrue(!ZbGalleonWeaponBarsHud.shouldRenderFor(bystander, ship), "weapon bars hidden for bystander");
        if (attacker instanceof ServerPlayer sp) {
            h.assertTrue(!ship.getZbBossBar().getPlayers().contains(sp), "boss bar hidden before attacking");
        }

        // 2. Attacking a mounted weapon registers the attacker on the host galleon!
        LivingEntity turret = (LivingEntity) ship.getMountedTurretEntity(sl, ZuckerborgAirshipEntity.TOP_TURRET_SLOTS[0]);
        turret.hurtServer(sl, sl.damageSources().playerAttack(attacker), 5.0f);
        ship.tick();

        h.assertTrue(ship.hasPlayerAttacked(attacker.getUUID()), "hitting mounted turret registers attacker");
        h.assertTrue(ship.isAttackerSynced(attacker.getUUID()), "attacker UUID synced to client entity data");
        h.assertTrue(ZbGalleonWeaponBarsHud.shouldRenderFor(attacker, ship), "weapon bars visible for attacker within 200b");
        h.assertTrue(!ZbGalleonWeaponBarsHud.shouldRenderFor(bystander, ship), "weapon bars STILL hidden for bystander within 200b");

        // 3. Moving > 200 blocks away immediately hides both boss bar and weapon bars
        attacker.setPos(ship.getX(), ship.getY() + 4.0, ship.getZ() - 205.0);
        ship.tick();
        h.assertTrue(!ZbGalleonWeaponBarsHud.shouldRenderFor(attacker, ship), "weapon bars hidden at 205 blocks (> 200)");
        if (attacker instanceof ServerPlayer sp) {
            h.assertTrue(!ship.getZbBossBar().getPlayers().contains(sp), "boss bar removed at 205 blocks (> 200)");
        }

        // 4. Moving back within 200 blocks shows them again, and discarding ship clears immediately
        attacker.setPos(ship.getX(), ship.getY() + 4.0, ship.getZ() - 195.0);
        ship.tick();
        h.assertTrue(ZbGalleonWeaponBarsHud.shouldRenderFor(attacker, ship), "weapon bars visible again at 195 blocks (<= 200)");

        ship.discard();
        h.assertTrue(ship.getZbBossBar().getPlayers().isEmpty(), "boss bar cleared on ship removal");
        h.assertTrue(!ZbGalleonWeaponBarsHud.shouldRenderFor(attacker, ship), "weapon bars hidden after ship removal");
        h.succeed();
    }
}
