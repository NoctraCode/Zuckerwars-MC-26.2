package com.noctra.zuckerwars.registry;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralBolt;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgGrandAdmiral;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(Zuckerwars.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<ZuckerborgGrandAdmiral>> ZUCKERBORG_GRAND_ADMIRAL = ENTITIES.registerEntityType(
        "zuckerborg_grand_admiral", ZuckerborgGrandAdmiral::new, MobCategory.MONSTER,
        b -> b.sized(1.6f, 5.0f).fireImmune().clientTrackingRange(10).eyeHeight(4.5f));

    /** update2 item 11: energy bolt (radius 0.6, no gravity). */
    public static final DeferredHolder<EntityType<?>, EntityType<AdmiralBolt>> ADMIRAL_BOLT = ENTITIES.registerEntityType(
        "admiral_bolt", AdmiralBolt::new, MobCategory.MISC,
        b -> b.sized(0.6f, 0.6f).fireImmune().clientTrackingRange(8).updateInterval(1));

    /** update3 End arrival: the Zuckerborg Cube (4.5 x 4.5 blocks, invulnerable cinematic entity). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube>> ZUCKERBORG_CUBE = ENTITIES.registerEntityType(
        "zuckerborg_cube", com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube::new, MobCategory.MISC,
        b -> b.sized(4.5f, 4.5f).fireImmune().clientTrackingRange(16).updateInterval(1));

    /** update6: falling satellite after the Ender Dragon (visual entity; leaves the Satellite Dish). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.satellite.SatelliteCrash>> SATELLITE_CRASH = ENTITIES.registerEntityType(
        "satellite_crash", com.noctra.zuckerwars.entity.satellite.SatelliteCrash::new, MobCategory.MISC,
        b -> b.sized(6f, 3f).fireImmune().noSummon().clientTrackingRange(20).updateInterval(1));

    /** update7: thrown M0N5T3R can. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.monster.ThrownMonsterCan>> THROWN_M0N5T3R = ENTITIES.registerEntityType(
        "thrown_m0n5t3r", com.noctra.zuckerwars.entity.monster.ThrownMonsterCan::new, MobCategory.MISC,
        b -> b.sized(0.3f, 0.3f).clientTrackingRange(6).updateInterval(2));

    /** update7: empty Z cube floating in the Simulation sky. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.simulation.SimulationZCube>> SIMULATION_Z_CUBE = ENTITIES.registerEntityType(
        "simulation_z_cube", com.noctra.zuckerwars.simulation.SimulationZCube::new, MobCategory.MISC,
        b -> b.sized(4.5f, 4.5f).fireImmune().clientTrackingRange(16).updateInterval(20));

    /** update8 (Step 6): Zuckerborg Turret (2 blocks tall, 30 HP, rotating base + dispenser head). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.turret.ZuckerborgTurret>> ZUCKERBORG_TURRET = ENTITIES.registerEntityType(
        "zuckerborg_turret", com.noctra.zuckerwars.entity.turret.ZuckerborgTurret::new, MobCategory.MONSTER,
        b -> b.sized(0.95f, 2.0f).eyeHeight(1.62f).clientTrackingRange(10));

    /** update8 (Step 7): Player-crafted Portable AI Sentry Turret (2 blocks tall, 30 HP). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.turret.PortableSentryTurret>> PORTABLE_SENTRY_TURRET = ENTITIES.registerEntityType(
        "portable_ai_sentry_turret", com.noctra.zuckerwars.entity.turret.PortableSentryTurret::new, MobCategory.MISC,
        b -> b.sized(0.60F, 1.95F).eyeHeight(1.62f).clientTrackingRange(10));

    /** update8 (Steps 6 & 7): Fully charged blue-lightning turret arrow. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.turret.TurretLightningArrow>> TURRET_ARROW = ENTITIES.registerEntityType(
        "turret_arrow", com.noctra.zuckerwars.entity.turret.TurretLightningArrow::new, MobCategory.MISC,
        b -> b.sized(0.5f, 0.5f).eyeHeight(0.13f).clientTrackingRange(16).updateInterval(2));

    /** update10 (Step 1): Zuckerborg High Voltage Sentry Turret (2 blocks tall, Tesla coil barrel, 20b stream). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret>> ZUCKERBORG_HIGH_VOLTAGE_TURRET = ENTITIES.registerEntityType(
        "zuckerborg_high_voltage_sentry_turret", com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret::new, MobCategory.MONSTER,
        b -> b.sized(0.95f, 2.0f).eyeHeight(1.62f).clientTrackingRange(10));

    /** update10 (Step 2): Craftable High Voltage AI Sentry Turret (2 blocks tall, Tesla coil barrel, 20b stream). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret>> HIGH_VOLTAGE_SENTRY_TURRET = ENTITIES.registerEntityType(
        "high_voltage_ai_sentry_turret", com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret::new, MobCategory.MISC,
        b -> b.sized(0.60F, 1.95F).eyeHeight(1.62f).clientTrackingRange(10));

    /** update9 (Step 4): Enderborg Dragon — technological blue Zuckerborg dragon boss (500 HP default). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg>> KEVIN_DRAGONBORG = ENTITIES.registerEntityType(
        "enderborg_dragon", com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg::new, MobCategory.MONSTER,
        b -> b.sized(4.0f, 3.2f).eyeHeight(2.2f).fireImmune().clientTrackingRange(16));

    /** update9 (Step 4): Enderborg Dragon's Lightning Storm Flame Charge projectile. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinLightningCharge>> KEVIN_LIGHTNING_CHARGE = ENTITIES.registerEntityType(
        "enderborg_lightning_charge", com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinLightningCharge::new, MobCategory.MISC,
        b -> b.sized(0.9f, 0.9f).fireImmune().clientTrackingRange(10).updateInterval(2));

    /** update11 (Step 1): SCU Airship: Galleon — 50x25 wooden steampunk galleon + white air balloon. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.airship.AirshipEntity>> SCU_AIRSHIP_GALLEON = ENTITIES.registerEntityType(
        "scu_airship_galleon", com.noctra.zuckerwars.entity.airship.AirshipEntity::new, MobCategory.MISC,
        b -> b.sized(8.0f, 9.0f).fireImmune().clientTrackingRange(24).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity>> ZUCKERBORG_AIRSHIP_GALLEON = ENTITIES.registerEntityType(
        "zuckerborg_airship_galleon", com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity::new, MobCategory.MISC,
        b -> b.sized(8.0f, 9.0f).clientTrackingRange(32).updateInterval(1));

    /** update11 (Step 2): Craftable AI Sentry Cannon (4 blocks long x 2 blocks high, 250 HP). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.turret.AiSentryCannon>> AI_SENTRY_CANNON = ENTITIES.registerEntityType(
        "ai_sentry_cannon", com.noctra.zuckerwars.entity.turret.AiSentryCannon::new, MobCategory.MISC,
        b -> b.sized(1.4f, 2.0f).eyeHeight(1.65f).clientTrackingRange(16));

    /** update11 (Step 2): Slower-moving Blue Plasma Lightning Orb fired by AI Sentry Cannon. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.noctra.zuckerwars.entity.turret.PlasmaCannonOrb>> PLASMA_CANNON_ORB = ENTITIES.registerEntityType(
        "plasma_cannon_orb", com.noctra.zuckerwars.entity.turret.PlasmaCannonOrb::new, MobCategory.MISC,
        b -> b.sized(0.5f, 0.5f).eyeHeight(0.13f).fireImmune().clientTrackingRange(16).updateInterval(1));

    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(ZUCKERBORG_GRAND_ADMIRAL.get(), ZuckerborgGrandAdmiral.createAttributes().build());
        event.put(ZUCKERBORG_TURRET.get(), com.noctra.zuckerwars.entity.turret.ZuckerborgTurret.createAttributes().build());
        event.put(PORTABLE_SENTRY_TURRET.get(), com.noctra.zuckerwars.entity.turret.PortableSentryTurret.createAttributes().build());
        event.put(ZUCKERBORG_HIGH_VOLTAGE_TURRET.get(), com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret.createAttributes().build());
        event.put(HIGH_VOLTAGE_SENTRY_TURRET.get(), com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret.createAttributes().build());
        event.put(KEVIN_DRAGONBORG.get(), com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg.createAttributes().build());
        event.put(AI_SENTRY_CANNON.get(), com.noctra.zuckerwars.entity.turret.AiSentryCannon.createAttributes().build());
    }

    private ModEntities() {}
}
