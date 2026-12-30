package com.noctra.zuckerwars.registry;

import java.util.List;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

/** Data-driven damage types (data/zuckerwars/damage_type/*.json) including per-attack Grand Admiral death messages. */
public final class ModDamageTypes {
    public static final ResourceKey<DamageType> ZUCKERBORG_STRIKE = key("zuckerborg_strike");
    public static final ResourceKey<DamageType> ZUCKERBORG_LASER = key("zuckerborg_laser");
    public static final ResourceKey<DamageType> ZUCKERBORG_SHOCKWAVE = key("zuckerborg_shockwave");
    /** update5: EMP discharge (no attacker; not in bypasses_armor). */
    public static final ResourceKey<DamageType> EMP = key("emp");
    /** update16: custom death messages for weapons mounted on the Zuckerborg Airship Galleon. */
    public static final ResourceKey<DamageType> ZUCKERBORG_AIRSHIP_TURRET = key("zuckerborg_airship_turret");
    public static final ResourceKey<DamageType> ZUCKERBORG_AIRSHIP_HV_TURRET = key("zuckerborg_airship_hv_turret");
    public static final ResourceKey<DamageType> ZUCKERBORG_AIRSHIP_CANNON = key("zuckerborg_airship_cannon");

    /** update10 Step 5: Per-attack Grand Admiral damage types for distinct custom death messages. */
    public static final ResourceKey<DamageType> ADMIRAL_JAB = key("admiral_jab");
    public static final ResourceKey<DamageType> ADMIRAL_UPPERCUT = key("admiral_uppercut");
    public static final ResourceKey<DamageType> ADMIRAL_KICK = key("admiral_kick");
    public static final ResourceKey<DamageType> ADMIRAL_MELEE_COMBO = key("admiral_melee_combo");
    public static final ResourceKey<DamageType> ADMIRAL_KICK_COMBO = key("admiral_kick_combo");
    public static final ResourceKey<DamageType> ADMIRAL_RUSH_COMBO = key("admiral_rush_combo");
    public static final ResourceKey<DamageType> ADMIRAL_AERIAL_COMBO = key("admiral_aerial_combo");
    public static final ResourceKey<DamageType> ADMIRAL_GROUND_SLAM = key("admiral_ground_slam");
    public static final ResourceKey<DamageType> ADMIRAL_AIR_SLAM = key("admiral_air_slam");
    public static final ResourceKey<DamageType> ADMIRAL_SWOOP = key("admiral_swoop");
    public static final ResourceKey<DamageType> ADMIRAL_CHARGE = key("admiral_charge");
    public static final ResourceKey<DamageType> ADMIRAL_LASER_BEAM = key("admiral_laser_beam");
    public static final ResourceKey<DamageType> ADMIRAL_LASER_SWEEP = key("admiral_laser_sweep");
    public static final ResourceKey<DamageType> ADMIRAL_LASER_FLYBY = key("admiral_laser_flyby");
    public static final ResourceKey<DamageType> ADMIRAL_PHASE4_LASER = key("admiral_phase4_laser");

    public static final List<ResourceKey<DamageType>> MELEE_PENETRATING = List.of(
        ZUCKERBORG_STRIKE, ZUCKERBORG_SHOCKWAVE,
        ADMIRAL_JAB, ADMIRAL_UPPERCUT, ADMIRAL_KICK,
        ADMIRAL_MELEE_COMBO, ADMIRAL_KICK_COMBO, ADMIRAL_RUSH_COMBO, ADMIRAL_AERIAL_COMBO,
        ADMIRAL_GROUND_SLAM, ADMIRAL_AIR_SLAM, ADMIRAL_SWOOP, ADMIRAL_CHARGE
    );

    public static final List<ResourceKey<DamageType>> RANGED_LASER = List.of(
        ZUCKERBORG_LASER, ADMIRAL_LASER_BEAM, ADMIRAL_LASER_SWEEP, ADMIRAL_LASER_FLYBY, ADMIRAL_PHASE4_LASER
    );

    private static ResourceKey<DamageType> key(String path) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, path));
    }

    /** 26.2: RegistryAccess#lookupOrThrow(...).getOrThrow(key). */
    public static DamageSource source(Entity attacker, ResourceKey<DamageType> type) {
        return new DamageSource(attacker.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), attacker);
    }

    private ModDamageTypes() {}
}
