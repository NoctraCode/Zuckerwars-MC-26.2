package com.noctra.zuckerwars.block.scu;

import java.util.List;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.effect.Emp;
import com.noctra.zuckerwars.registry.ModEffects;
import com.noctra.zuckerwars.registry.ModTags;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * SCU Beacon effect tables and strength math (pure; GameTested). Each mode has its own list; an entry unlocks at a material tier.
 * The number of effects that can be active at once grows with the tier (1 at tiers 1-2, 2 at tiers 3-5, 3 at tier 6).
 *
 * update5 potency: the level an entity gets is its DISTANCE BAND, in both modes: a beacon with N full layers reaches radius(N); an
 * entity within radius(1) gets level N, each band further out (radius(j-1) .. radius(j)) one level less, the outermost band level I.
 * The configured per-tier bonus (default 0) is added on top; the tier itself only unlocks effects and the number of slots.
 * Caps: Slowness II, Weakness II (Joshua, update5), Resistance IV (never invulnerable), Glowing I.
 * update5 lists: Sanctuary Absorption -> Health Boost; Suppression Wither -> EMP (tier 6 / emerald, Zuckerborg only).
 */
public final class ScuEffects {
    public record Entry(String key, Holder<MobEffect> effect, int minTier, int maxAmp) {}

    public static final List<Entry> SANCTUARY = List.of(
        new Entry("speed", MobEffects.SPEED, 1, 9),
        new Entry("haste", MobEffects.HASTE, 1, 9),
        new Entry("jump_boost", MobEffects.JUMP_BOOST, 2, 9),
        new Entry("resistance", MobEffects.RESISTANCE, 3, 3),
        new Entry("strength", MobEffects.STRENGTH, 4, 9),
        new Entry("regeneration", MobEffects.REGENERATION, 5, 9),
        new Entry("health_boost", MobEffects.HEALTH_BOOST, 6, 9));

    public static final List<Entry> SUPPRESSION = List.of(
        new Entry("slowness", MobEffects.SLOWNESS, 1, 1),
        new Entry("glowing", MobEffects.GLOWING, 1, 0),
        new Entry("weakness", MobEffects.WEAKNESS, 2, 1),
        new Entry("mining_fatigue", MobEffects.MINING_FATIGUE, 3, 9),
        new Entry("emp", ModEffects.EMP, 6, 9));

    public static List<Entry> list(boolean suppression) { return suppression ? SUPPRESSION : SANCTUARY; }

    public static int maxSelected(int tier) { return tier >= 6 ? 3 : tier >= 3 ? 2 : tier >= 1 ? 1 : 0; }

    /** A selection bitmask is valid for this mode / tier: only unlocked entries, at most maxSelected(tier). 0 is always valid. */
    public static boolean valid(boolean suppression, int mask, int tier) {
        List<Entry> l = list(suppression);
        if (mask < 0 || (mask >> l.size()) != 0) return false;
        if (Integer.bitCount(mask) > maxSelected(tier)) return false;
        for (int i = 0; i < l.size(); i++) if ((mask & (1 << i)) != 0 && l.get(i).minTier() > tier) return false;
        return true;
    }

    /**
     * Distance band level for a beacon with this many layers: N inside radius(1), N-1 inside radius(2), ..., 1 inside radius(N);
     * 0 outside radius(N). Radii come from the server config (defaults 24/48/96/192/384).
     */
    public static int bandLevel(int layers, double distance) {
        int n = Math.max(0, Math.min(ScuPyramid.MAX_LAYERS, layers));
        for (int j = 1; j <= n; j++) if (distance <= ScuPyramid.radius(j)) return n - j + 1;
        return 0;
    }

    /** Amplifier for a band level (1 = level I = amplifier 0) plus the tier bonus, capped per effect; -1 when level is 0. */
    public static int amplifier(Entry e, int tier, int level) {
        if (level <= 0) return -1;
        return Math.max(0, Math.min(e.maxAmp(), level - 1 + ZuckerwarsConfig.scuTierBonus(tier)));
    }

    /** Amplifier at a distance from a beacon with layers / tier (-1 = out of range). */
    public static int amplifierAt(Entry e, int tier, int layers, double distance) { return amplifier(e, tier, bandLevel(layers, distance)); }

    /** EMP is only applied to entities it can affect (Zuckerborg); other effects to every target. */
    public static boolean appliesTo(Entry e, LivingEntity target) {
        return !e.key().equals("emp") || Emp.affected(target);
    }

    /** Suppression targets: Zuckerborg-affiliated mobs and monsters hostile to players. Never players. */
    public static boolean suppressionTarget(LivingEntity e) {
        if (e instanceof Player || !e.isAlive()) return false;
        if (e.getType().builtInRegistryHolder().is(ModTags.ZUCKERBORG_AFFILIATED)) return true;
        return e instanceof Enemy || e.getType().getCategory() == MobCategory.MONSTER;
    }

    private ScuEffects() {}
}
