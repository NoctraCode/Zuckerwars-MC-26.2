package com.noctra.zuckerwars.combat;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * update21: Custom player death messages for all Zuckerborg-affiliated mobs and entities
 * that do not already have dedicated custom death messages (Grand Admiral and Airship Galleon
 * weapons keep their own per-attack messages).
 *
 * Uses a DamageSource subclass pushed onto the player's CombatTracker during LivingDeathEvent
 * so vanilla ServerPlayer.die() broadcasts the exact message to both the death screen and chat
 * while respecting SHOW_DEATH_MESSAGES and team visibility rules.
 */
public final class ZuckerborgDeathMessages {
    public static final int VARIANTS_PER_CATEGORY = 6;

    /** Damage msgIds that already have bespoke Zuckerwars death messages. */
    private static final Set<String> EXISTING_CUSTOM_MSG_IDS = Set.of(
        "zuckerborg_strike", "zuckerborg_laser", "zuckerborg_shockwave", "emp",
        "admiral_jab", "admiral_uppercut", "admiral_kick", "admiral_melee_combo",
        "admiral_kick_combo", "admiral_rush_combo", "admiral_aerial_combo",
        "admiral_ground_slam", "admiral_air_slam", "admiral_swoop", "admiral_charge",
        "admiral_laser_beam", "admiral_laser_sweep", "admiral_laser_flyby", "admiral_phase4_laser",
        "zuckerborg_airship_turret", "zuckerborg_airship_hv_turret", "zuckerborg_airship_cannon"
    );

    public static final String[] ALL_CATEGORIES = {
        "enderborg_dragon",
        "enderman",
        "creeper",
        "skeleton",
        "zombie",
        "spider",
        "warden",
        "wither",
        "ender_dragon",
        "nether_fire",
        "illager",
        "nether_brute",
        "aquatic_sky",
        "construct",
        "swarm",
        "generic"
    };

    private ZuckerborgDeathMessages() {}

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOW, ZuckerborgDeathMessages::onPlayerDeath);
    }

    /** Custom DamageSource whose localized death message resolves our chosen Zuckerborg translation key. */
    public static final class ZuckerborgDeathSource extends DamageSource {
        private final String translationKey;
        private final Component killerName;

        public ZuckerborgDeathSource(DamageSource delegate, String translationKey, Component killerName) {
            super(delegate.typeHolder(), delegate.getDirectEntity(), delegate.getEntity(), delegate.sourcePositionRaw());
            this.translationKey = translationKey;
            this.killerName = killerName;
        }

        public String translationKey() {
            return translationKey;
        }

        @Override
        public Component getLocalizedDeathMessage(LivingEntity victim) {
            return Component.translatable(translationKey, victim.getDisplayName(), killerName);
        }
    }

    static void onPlayerDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DamageSource source = event.getSource();
        if (source instanceof ZuckerborgDeathSource) return;
        if (hasExistingCustomDeathMessage(source)) return;

        Entity killer = resolveZuckerborgKiller(player, source);
        if (killer == null) return;

        String category = categoryFor(killer.getType());
        String key = pickKey(category, player.getRandom());
        player.getCombatTracker().recordDamage(new ZuckerborgDeathSource(source, key, killer.getDisplayName()), 0.0f);
    }

    public static boolean hasExistingCustomDeathMessage(DamageSource source) {
        String id = source.getMsgId();
        if (id == null) return false;
        String bare = id.startsWith("zuckerwars.") ? id.substring("zuckerwars.".length()) : id;
        return EXISTING_CUSTOM_MSG_IDS.contains(bare);
    }

    /** Finds the Zuckerborg-affiliated killer responsible for a player's death, or null if unrelated. */
    public static @Nullable Entity resolveZuckerborgKiller(LivingEntity victim, DamageSource source) {
        Entity causing = source.getEntity();
        if (isZuckerborgKiller(causing)) return causing;
        Entity direct = source.getDirectEntity();
        if (direct instanceof Projectile proj && isZuckerborgKiller(proj.getOwner())) {
            return proj.getOwner();
        }
        if (isZuckerborgKiller(direct)) return direct;
        LivingEntity credit = victim.getKillCredit();
        if (isZuckerborgKiller(credit)) return credit;
        return null;
    }

    public static boolean isZuckerborgKiller(@Nullable Entity e) {
        if (e == null) return false;
        if (ZborgFaction.isAffiliated(e)) return true;
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (id == null || !Zuckerwars.MODID.equals(id.getNamespace())) return false;
        String path = id.getPath();
        return path.startsWith("zuckerborg_") || path.contains("enderborg") || path.contains("kevin_");
    }

    /** Maps any Zuckerborg-affiliated EntityType to its tailored death-message category. */
    public static String categoryFor(EntityType<?> type) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (id == null) return "generic";
        String path = id.getPath();
        if (path.equals("enderborg_dragon") || path.contains("kevin")) return "enderborg_dragon";
        if (path.equals("zuckerborg_enderman")) return "enderman";
        if (path.equals("zuckerborg_creeper")) return "creeper";
        if (path.equals("zuckerborg_skeleton") || path.equals("zuckerborg_stray") || path.equals("zuckerborg_bogged")
                || path.equals("zuckerborg_wither_skeleton") || path.equals("zuckerborg_parched")) {
            return "skeleton";
        }
        if (path.equals("zuckerborg_zombie") || path.equals("zuckerborg_husk") || path.equals("zuckerborg_drowned")
                || path.equals("zuckerborg_zombie_villager") || path.equals("zuckerborg_giant")
                || path.equals("zuckerborg_camel_husk") || path.equals("zuckerborg_zombie_horse")) {
            return "zombie";
        }
        if (path.equals("zuckerborg_spider") || path.equals("zuckerborg_cave_spider")) return "spider";
        if (path.equals("zuckerborg_warden")) return "warden";
        if (path.equals("zuckerborg_wither")) return "wither";
        if (path.equals("zuckerborg_ender_dragon")) return "ender_dragon";
        if (path.equals("zuckerborg_blaze") || path.equals("zuckerborg_ghast")
                || path.equals("zuckerborg_happy_ghast") || path.equals("zuckerborg_magma_cube")) {
            return "nether_fire";
        }
        if (path.equals("zuckerborg_pillager") || path.equals("zuckerborg_vindicator")
                || path.equals("zuckerborg_evoker") || path.equals("zuckerborg_illusioner")
                || path.equals("zuckerborg_ravager") || path.equals("zuckerborg_vex")
                || path.equals("zuckerborg_witch")) {
            return "illager";
        }
        if (path.equals("zuckerborg_piglin") || path.equals("zuckerborg_piglin_brute")
                || path.equals("zuckerborg_zombified_piglin") || path.equals("zuckerborg_hoglin")
                || path.equals("zuckerborg_zoglin")) {
            return "nether_brute";
        }
        if (path.equals("zuckerborg_guardian") || path.equals("zuckerborg_elder_guardian")
                || path.equals("zuckerborg_phantom") || path.equals("zuckerborg_breeze")
                || path.equals("zuckerborg_pufferfish") || path.equals("zuckerborg_dolphin")
                || path.equals("zuckerborg_nautilus") || path.equals("zuckerborg_zombie_nautilus")) {
            return "aquatic_sky";
        }
        if (path.equals("zuckerborg_iron_golem") || path.equals("zuckerborg_snow_golem")
                || path.equals("zuckerborg_copper_golem") || path.equals("zuckerborg_shulker")
                || path.equals("zuckerborg_creaking") || path.equals("zuckerborg_cube")) {
            return "construct";
        }
        if (path.equals("zuckerborg_bee") || path.equals("zuckerborg_silverfish")
                || path.equals("zuckerborg_endermite") || path.equals("zuckerborg_slime")
                || path.equals("zuckerborg_sulfur_cube") || path.equals("zuckerborg_wolf")
                || path.equals("zuckerborg_polar_bear") || path.equals("zuckerborg_goat")
                || path.equals("zuckerborg_llama") || path.equals("zuckerborg_trader_llama")
                || path.equals("zuckerborg_panda") || path.equals("zuckerborg_fox")) {
            return "swarm";
        }
        return "generic";
    }

    public static String translationKey(String category, int variantIndex) {
        int idx = Math.floorMod(variantIndex, VARIANTS_PER_CATEGORY) + 1;
        return "death.attack.zuckerborg_" + category + "." + idx;
    }

    public static String pickKey(String category, RandomSource random) {
        return translationKey(category, random.nextInt(VARIANTS_PER_CATEGORY));
    }

    /** Formats a deterministic variant for tests or preview. */
    public static Component format(LivingEntity victim, Entity killer, int variantIndex) {
        String key = translationKey(categoryFor(killer.getType()), variantIndex);
        return Component.translatable(key, victim.getDisplayName(), killer.getDisplayName());
    }
}
