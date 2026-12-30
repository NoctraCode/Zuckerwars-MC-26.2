package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.noctra.zuckerwars.client.airship.ZbGalleonWeaponBarsHud;
import com.noctra.zuckerwars.config.ZuckerwarsClientConfig;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;
import com.noctra.zuckerwars.registry.ModDamageTypes;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.registry.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Update 16 GameTests: Zuckerborg Airship Galleon boss bar, weapon bars, speed/boost, portal restriction, weapons, music disc, death messages, config. */
final class Update16GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_boss_bar_and_weapon_bars", () -> Update16GameTests::bossBarAndWeaponBars);
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_speed_boost_and_portals", () -> Update16GameTests::speedBoostAndPortals);
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_cannons_and_turret_layout", () -> Update16GameTests::cannonsAndTurretLayout);
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_hv_sentry_behavior", () -> Update16GameTests::hvSentryBehavior);
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_music_disc_and_sounds", () -> Update16GameTests::musicDiscAndSounds);
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_death_messages", () -> Update16GameTests::deathMessages);
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_config_defaults", () -> Update16GameTests::configDefaults);
        AdmiralGameTests.TEST_FUNCTIONS.register("u16_music_single_instance_loop", () -> Update16GameTests::musicSingleInstanceLoop);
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

    static void bossBarAndWeaponBars(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 110);
        ship.tick();
        var bar = ship.getZbBossBar();
        h.assertTrue(bar != null, "boss bar created");
        h.assertTrue(bar.getColor() == net.minecraft.world.BossEvent.BossBarColor.RED, "boss bar is red");
        h.assertTrue(bar.getName().getString().equals("Zuckerborg Airship Galleon"), "boss bar title, got " + bar.getName().getString());
        h.assertTrue(bar.getId().equals(ship.getUUID()), "boss bar id equals ship uuid (client HUD matching)");
        h.assertTrue(Math.abs(bar.getProgress() - 1f) < 0.01f, "full health progress");
        ship.setAirshipHealth(400f);
        ship.tick();
        h.assertTrue(Math.abs(bar.getProgress() - 0.5f) < 0.02f, "progress follows health, got " + bar.getProgress());

        String data = ship.buildWeaponBars(sl);
        List<ZbGalleonWeaponBarsHud.Entry> entries = ZbGalleonWeaponBarsHud.parse(data);
        h.assertTrue(entries.size() == 12, "12 weapon bar entries, got " + entries.size() + " data=" + data);
        String[] expect = {"C1","C2","C3","C4","T1","T2","T3","T4","HV1","HV2","HV3","HV4"};
        for (int i = 0; i < 12; i++) {
            h.assertTrue(entries.get(i).label().equals(expect[i]), "label " + i + " = " + expect[i] + ", got " + entries.get(i).label());
            h.assertTrue(entries.get(i).alive() && entries.get(i).hp() > 0, "weapon " + expect[i] + " alive with hp");
        }
        h.assertTrue(ship.getWeaponBarsData().equals(data), "weapon bars synced via entity data");
        h.assertTrue(Math.abs(ship.getWeaponBarRadius() - 200f) < 0.01f, "weapon bar radius synced 200");

        // Destroy one turret -> its bar shows dead / 0
        Entity t = ship.getMountedTurretEntity(sl, ZuckerborgAirshipEntity.TOP_TURRET_SLOTS[1]);
        t.discard();
        String data2 = ship.buildWeaponBars(sl);
        var e2 = ZbGalleonWeaponBarsHud.parse(data2);
        h.assertTrue(!e2.get(5).alive() && e2.get(5).hp() == 0f, "destroyed T2 shows dead: " + data2);

        // Visibility radii defaults (updated to 200 in update20)
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonBossBarRadius() - 200.0) < 1e-6, "boss bar radius 200");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonWeaponBarRadius() - 200.0) < 1e-6, "weapon bar radius 200");
        ship.discard();
        h.assertTrue(bar.getPlayers().isEmpty(), "boss bar cleared on removal");
        h.succeed();
    }

    static void speedBoostAndPortals(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonFlightSpeedBps() - 3.0) < 1e-6, "default min flight speed 3 b/s, got " + ZuckerwarsConfig.zbGalleonFlightSpeedBps());
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonBoostFlightSpeedBps() - 22.0) < 1e-6, "max catch-up speed 22 b/s");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonBoostDistance() - 200.0) < 1e-6, "boost distance 200");

        ZuckerborgAirshipEntity ship = spawnZbShip(h, 120);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        sl.addFreshEntity(p);

        p.setPos(ship.getX(), ship.getY() + 4, ship.getZ() - 30);
        ship.recordPlayerAttack(p, 5f);
        h.assertTrue(Math.abs(ship.movementSpeedBpsFor(p, ship) - 3.0) < 1e-6, "3 b/s when target at close range, got " + ship.movementSpeedBpsFor(p, ship));
        p.setPos(ship.getX(), ship.getY() + 4, ship.getZ() - 260);
        h.assertTrue(Math.abs(ship.movementSpeedBpsFor(p, ship) - 22.0) < 1e-6, "22 b/s when target more than 200 away, got " + ship.movementSpeedBpsFor(p, ship));
        p.setPos(ship.getX(), ship.getY() + 4, ship.getZ() - 60);
        p.startFallFlying();
        System.out.println("[u16_speed] elytra=" + p.isFallFlying() + " speed=" + ship.movementSpeedBpsFor(p, ship));
        if (p.isFallFlying()) h.assertTrue(Math.abs(ship.movementSpeedBpsFor(p, ship) - 22.0) < 1e-6, "22 b/s when target elytra-flying");
        p.stopFallFlying();

        // same dimension far away: no portal opened
        h.assertTrue(ship.getActivePortalPairId() < 0, "no portal in same dimension even when far");
        var pair = ship.openLargePortalTo(sl, p);
        h.assertTrue(pair == null, "openLargePortalTo refuses same-dimension target");
        ship.discard();
        h.succeed();
    }

    private static double horizSpeedBps(ZuckerborgAirshipEntity ship, Player p, int ticks) {
        double px = p.getX(), pz = p.getZ();
        double off = Math.hypot(px - ship.getX(), pz - ship.getZ());
        double sum = 0;
        for (int i = 0; i < ticks; i++) {
            // keep the player at a fixed offset ahead so distance stays constant
            p.setPos(ship.getX(), ship.getY() + 4, ship.getZ() - off);
            ship.tick();
            Vec3 v = ship.getDeltaMovement();
            sum += Math.hypot(v.x, v.z);
        }
        return sum / ticks * 20.0;
    }

    static void cannonsAndTurretLayout(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 110);
        for (int slot : ZuckerborgAirshipEntity.MIDDLE_CANNON_SLOTS) {
            Entity e = ship.getMountedTurretEntity(sl, slot);
            h.assertTrue(e instanceof AiSentryCannon, "cannon at middle slot " + slot);
            AiSentryCannon c = (AiSentryCannon) e;
            h.assertTrue(Math.abs(c.getEffectiveRange() - 118.0) < 0.01, "cannon range 118, got " + c.getEffectiveRange());
            Vec3 lp = AirshipEntity.HARDPOINTS.get(slot).localPos();
            h.assertTrue(Math.abs(lp.y - 5.18) < 0.01 && Math.abs(Math.abs(lp.x) - 3.6) < 0.01, "cannon on middle deck side");
        }
        h.assertTrue(ZuckerwarsConfig.zbGalleonCannonCooldownTicks() == 320, "cannon cooldown 16 s = 320 ticks");
        // independent cooldown: staggered initial offsets differ per cannon
        List<Integer> cds = new ArrayList<>();
        for (int slot : ZuckerborgAirshipEntity.MIDDLE_CANNON_SLOTS) {
            AiSentryCannon c = (AiSentryCannon) ship.getMountedTurretEntity(sl, slot);
            c.tick();
            cds.add(c.getFireCooldown());
        }
        System.out.println("[u16_cannons] initial cooldowns " + cds);
        h.assertTrue(cds.stream().distinct().count() >= 2, "cannons have independent staggered timers: " + cds);

        for (int i = 0; i < 4; i++) {
            int slot = ZuckerborgAirshipEntity.TOP_TURRET_SLOTS[i];
            Entity e = ship.getMountedTurretEntity(sl, slot);
            h.assertTrue(e instanceof ZuckerborgTurret, "Zuckerborg turret at top slot " + slot);
            h.assertTrue(Math.abs(((ZuckerborgTurret) e).getEffectiveRange() - 118.0) < 0.01, "top turret range 118");
            Vec3 lp = AirshipEntity.HARDPOINTS.get(slot).localPos();
            h.assertTrue(Math.abs(lp.y - 8.18) < 0.01, "top turret on top deck");
            h.assertTrue(i < 2 ? lp.z < 0 : lp.z > 0, "top turrets: 2 front, 2 back (slot " + slot + " z=" + lp.z + ")");
        }
        for (int i = 0; i < 4; i++) {
            int slot = ZuckerborgAirshipEntity.HV_TURRET_SLOTS[i];
            Entity e = ship.getMountedTurretEntity(sl, slot);
            h.assertTrue(e instanceof ZuckerborgHighVoltageTurret, "HV turret at slot " + slot);
            h.assertTrue(Math.abs(((ZuckerborgHighVoltageTurret) e).getEffectiveRange() - 60.0) < 0.01, "HV range 60");
            Vec3 lp = AirshipEntity.HARDPOINTS.get(slot).localPos();
            h.assertTrue(Math.abs(lp.y - 8.18) < 0.01, "HV on top deck");
            h.assertTrue(i < 2 ? lp.z < 0 : lp.z > 0, "HV turrets: 2 front, 2 back (slot " + slot + " z=" + lp.z + ")");
        }
        ship.discard();
        h.succeed();
    }

    static void hvSentryBehavior(GameTestHelper h) {
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonHvBeamSpeedBps() - 10.0) < 1e-6, "beam speed 10 b/s");
        h.assertTrue(ZuckerwarsConfig.zbGalleonHvDamageDelayTicks() == 20, "damage delay 20 ticks");
        h.assertTrue(ZuckerwarsConfig.zbGalleonHvAttackTicks() == 200, "attack 200 ticks");
        h.assertTrue(ZuckerwarsConfig.zbGalleonHvCooldownTicks() == 160, "cooldown 160 ticks");
        h.assertTrue(ZuckerwarsConfig.zbGalleonHvTurnDegPerTick() < 18f, "slower tracking than standalone 18 deg/tick");
        ServerLevel sl = h.getLevel();
        ZuckerborgAirshipEntity ship = spawnZbShip(h, 110);
        ZuckerborgHighVoltageTurret hv = (ZuckerborgHighVoltageTurret) ship.getMountedTurretEntity(sl, ZuckerborgAirshipEntity.HV_TURRET_SLOTS[0]);
        h.assertTrue(hv.onZbGalleon(), "HV recognises Zuckerborg galleon host");
        ship.discard();
        h.succeed();
    }

    static void musicDiscAndSounds(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        h.assertTrue(ModItems.MUSIC_DISC_THE_CAPTAIN.get().components().has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE), "disc is jukebox playable");
        var song = sl.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).get(ModItems.THE_CAPTAIN_SONG);
        h.assertTrue(song.isPresent(), "jukebox song the_captain registered");
        var js = song.get().value();
        h.assertTrue(Math.abs(js.lengthInSeconds() - 273.74f) < 0.05f, "song length 273.74 s, got " + js.lengthInSeconds());
        h.assertTrue(js.description().getString().equals("The Captain (Symphonic Metalcore Version) - NOCTRA"), "song description, got " + js.description().getString());
        h.assertTrue(ModSounds.THE_CAPTAIN.getId().equals(Identifier.fromNamespaceAndPath("zuckerwars", "music.the_captain")), "boss music sound registered");
        h.assertTrue(ModSounds.MUSIC_DISC_THE_CAPTAIN.isBound(), "disc sound registered");
        h.assertTrue(ZuckerwarsClientConfig.zbGalleonMusicEnabled(), "galleon music enabled by default");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonMusicRadius() - 320.0) < 1e-6, "music radius 320");
        h.succeed();
    }

    static void deathMessages(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        ZuckerborgTurret t = ModEntities.ZUCKERBORG_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        ZuckerborgHighVoltageTurret hv = ModEntities.ZUCKERBORG_HIGH_VOLTAGE_TURRET.get().create(sl, EntitySpawnReason.COMMAND);
        AiSentryCannon c = ModEntities.AI_SENTRY_CANNON.get().create(sl, EntitySpawnReason.COMMAND);
        DamageSource s1 = ModDamageTypes.source(t, ModDamageTypes.ZUCKERBORG_AIRSHIP_TURRET);
        DamageSource s2 = ModDamageTypes.source(hv, ModDamageTypes.ZUCKERBORG_AIRSHIP_HV_TURRET);
        DamageSource s3 = ModDamageTypes.source(c, ModDamageTypes.ZUCKERBORG_AIRSHIP_CANNON);
        String m1 = s1.getLocalizedDeathMessage(p).getString();
        String m2 = s2.getLocalizedDeathMessage(p).getString();
        String m3 = s3.getLocalizedDeathMessage(p).getString();
        System.out.println("[u16_death] " + m1 + " | " + m2 + " | " + m3);
        h.assertTrue(m1.contains("Zuckerborg Airship Turret"), "turret death message: " + m1);
        h.assertTrue(m2.contains("High Voltage Sentry Turret"), "HV death message: " + m2);
        h.assertTrue(m3.contains("Zuckerborg Airship Cannon"), "cannon death message: " + m3);
        h.succeed();
    }

    static void musicSingleInstanceLoop(GameTestHelper h) {
        //
        // no instance yet, one or several galleons in range -> start exactly one instance
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(true, 1, false, false, false, false) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.START, "start with one galleon");
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(true, 3, false, false, false, false) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.START, "start once with three galleons");
        // already playing with several galleons -> keep the same instance (never stack)
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(true, 3, false, true, false, true) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.KEEP, "multiple galleons keep single instance");
        // one galleon died / left, another still in range -> keep playing, no restart
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(true, 1, false, true, false, true) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.KEEP, "remaining galleon keeps song going");
        // fading out but another galleon is in range -> cancel fade, continue the same playback
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(true, 2, false, true, true, true) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.CANCEL_FADE, "cancel fade when another galleon remains");
        // none left -> fade out
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(true, 0, false, true, false, true) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.FADE_OUT, "fade out when none in range");
        // toggle off -> fade out
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(false, 2, false, true, false, true) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.FADE_OUT, "fade out when disabled");
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(false, 2, false, false, false, false) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.NONE, "disabled never starts");
        // stream ended unexpectedly while still in range -> restart the single instance (loop safety net)
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.decide(true, 1, false, true, false, false) == com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.Action.START, "restart single instance if stream stopped");
        h.assertTrue(com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.withinRadius(150 * 150, 150) && !com.noctra.zuckerwars.entity.airship.ZbGalleonMusicLogic.withinRadius(151 * 151, 150), "music radius 150");
        h.succeed();
    }

    static void configDefaults(GameTestHelper h) {
        h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION == 24, "config version 24");
        h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_ZB_GALLEON_FLIGHT_SPEED_BPS - 3.0) < 1e-9, "flight speed default 3");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonCannonRange() - 118.0) < 1e-6, "cannon range default 118");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonTurretRange() - 118.0) < 1e-6, "turret range default 118");
        h.assertTrue(Math.abs(ZuckerwarsConfig.zbGalleonHvRange() - 60.0) < 1e-6, "hv range default 60");
        h.succeed();
    }
}
