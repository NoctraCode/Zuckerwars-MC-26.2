package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.registry.ModDamageTypes;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Damage model (update2 item 11). Pure functions so GameTests can check the numbers.
 * Roll: base = min + (max-min) * u, rounded to 0.5. FULL u in [0,1) singles/projectiles/sweep; UPPER [0.5,1) finishers, slam,
 * air slam, swoop, charge; LOWER [0,0.5) non-finisher combo hits. Difficulty multiplier (players only): 0 / 0.75 / 1.0 / 1.25.
 * The damage types use "scaling":"never" so vanilla never scales again. Armor: no bypasses_armor tag; strike and shockwave
 * get 40% armor penetration via a NeoForge ARMOR reduction modifier, the laser gets none.
 */
public final class AdmiralDamage {
    public enum Roll { FULL, UPPER, LOWER }

    private static final String R = "item11_attack_timing.damage_roll.";

    /** update3: ranges come from the config (melee vs flying/ranged, preset applied); the old tuning keys are no longer read. */
    public static double[] range(int phase) { return range(phase, false); }

    public static double[] range(int phase, boolean flying) {
        return flying ? com.noctra.zuckerwars.config.ZuckerwarsConfig.rangedRange(phase) : com.noctra.zuckerwars.config.ZuckerwarsConfig.meleeRange(phase);
    }

    public static double rollFromU(int phase, double u) { return rollFromU(phase, u, false); }

    public static double rollFromU(int phase, double u, boolean flying) {
        double[] r = range(phase, flying);
        double base = r[0] + (r[1] - r[0]) * Mth.clamp(u, 0, 0.999999);
        return Math.round(base * 2.0) / 2.0;
    }

    public static double roll(int phase, Roll kind, RandomSource rng) { return roll(phase, kind, rng, false); }

    public static double roll(int phase, Roll kind, RandomSource rng, boolean flying) {
        double u = rng.nextDouble();
        return switch (kind) {
            case FULL -> rollFromU(phase, u, flying);
            case UPPER -> rollFromU(phase, 0.5 + u * 0.5, flying);
            case LOWER -> rollFromU(phase, u * 0.5, flying);
        };
    }

    public static double difficultyMult(Difficulty d) {
        String k = "item11_attack_timing.difficulty.";
        return switch (d) {
            case PEACEFUL -> AdmiralTuning.d(k + "peaceful_mult", 0);
            case EASY -> AdmiralTuning.d(k + "easy_mult", 0.75);
            case NORMAL -> AdmiralTuning.d(k + "normal_mult", 1.0);
            case HARD -> AdmiralTuning.d(k + "hard_mult", 1.25);
        };
    }

    /** Final pre-armor damage for a victim: players get the difficulty multiplier, mobs take the raw roll. */
    public static float scaled(double roll, LivingEntity victim) {
        if (victim instanceof Player) return (float) (roll * difficultyMult(victim.level().getDifficulty()));
        // update7: non-player entities take non_player_damage_multiplier (default 5x), except SCU-affiliated entities
        if (victim != null && victim.getType().builtInRegistryHolder().is(com.noctra.zuckerwars.registry.ModTags.SCU_AFFILIATED)) return (float) roll;
        return (float) (roll * com.noctra.zuckerwars.config.ZuckerwarsConfig.mobDamageMultiplier());
    }

    public static double penetration(ResourceKey<DamageType> type) {
        if (ModDamageTypes.MELEE_PENETRATING.contains(type))
            return AdmiralTuning.d("item11_attack_timing.armor.melee_penetration_pct", 0.4);
        if (ModDamageTypes.RANGED_LASER.contains(type))
            return AdmiralTuning.d("item11_attack_timing.armor.ranged_penetration_pct", 0.0);
        return 0;
    }

    public static double penetration(DamageSource src) {
        for (ResourceKey<DamageType> k : ModDamageTypes.MELEE_PENETRATING) {
            if (src.is(k)) return penetration(k);
        }
        for (ResourceKey<DamageType> k : ModDamageTypes.RANGED_LASER) {
            if (src.is(k)) return penetration(k);
        }
        return 0;
    }

    /** Vanilla armor formula with penetration (expected-value helper for tests and docs). */
    public static double afterArmor(double dmg, double armor, double toughness, double pen) {
        double f = 2.0 + toughness / 4.0;
        double g = Mth.clamp(armor - dmg / f, armor * 0.2, 20.0);
        double h = g / 25.0;
        return dmg * (1.0 - (1.0 - pen) * h);
    }

    /** Game-bus listener: shrink the armor reduction for penetrating types. */
    public static void onIncomingDamage(LivingIncomingDamageEvent e) {
        double pen = penetration(e.getSource());
        if (pen <= 0) return;
        float keep = (float) (1.0 - pen);
        e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * keep);
    }

    private AdmiralDamage() {}
}
