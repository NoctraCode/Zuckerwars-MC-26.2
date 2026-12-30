package com.noctra.zuckerwars.registry;

import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

public final class ModTags {
    /** Zuckerborg faction: never hurt by the Grand Admiral, never mob-fight targets. */
    public static final TagKey<EntityType<?>> ZUCKERBORG = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zuckerborg"));
    /** Escape hatch for mob fights (ships empty). */
    public static final TagKey<EntityType<?>> GRAND_ADMIRAL_IGNORES = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "grand_admiral_ignores"));

    /** update4: everything the SCU Beacon treats as Zuckerborg (suppression targets; mobs that target SCU Beacons). */
    public static final TagKey<EntityType<?>> ZUCKERBORG_AFFILIATED = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zuckerborg_affiliated"));

    /** update7: SCU-affiliated entities: exempt from the Grand Admiral's 5x non-player damage; they target and break ZCU Beacons. */
    public static final TagKey<EntityType<?>> SCU_AFFILIATED = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "scu_affiliated"));

    private ModTags() {}
}
