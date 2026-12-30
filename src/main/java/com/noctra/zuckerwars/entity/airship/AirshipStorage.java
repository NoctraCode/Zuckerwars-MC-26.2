package com.noctra.zuckerwars.entity.airship;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * Update 13 rules: repair materials (t57u), turret ammo from ship storage.
 * One 10% repair = 320 logs (#minecraft:logs: logs, wood, stripped variants, stems, hyphae)
 *   OR 1280 planks (#minecraft:planks) OR 40 iron ingots. Slabs, stairs and other wooden blocks do not count.
 */
public final class AirshipStorage {
    public static final int LOGS_PER_REPAIR = 320;
    public static final int PLANKS_PER_REPAIR = 1280;
    public static final int IRON_PER_REPAIR = 40;

    public static final TagKey<Item> T_LOGS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("zuckerwars", "airship_repair_logs"));
    public static final TagKey<Item> T_PLANKS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("zuckerwars", "airship_repair_planks"));

    private AirshipStorage() {}

    /** Repair units (1.0 = one 10% repair) contributed by one item of this stack's type; 0 if not a repair material. */
    public static double repairValue(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0;
        if (stack.is(T_LOGS)) return 1.0 / LOGS_PER_REPAIR;
        if (stack.is(T_PLANKS)) return 1.0 / PLANKS_PER_REPAIR;
        if (stack.is(Items.IRON_INGOT)) return 1.0 / IRON_PER_REPAIR;
        return 0.0;
    }

    public static boolean isRepairMaterial(ItemStack stack) { return repairValue(stack) > 0.0; }

    public static boolean isShipAmmo(ItemStack stack) {
        return stack.is(Items.BLAZE_POWDER) || stack.is(Items.IRON_BLOCK);
    }

    public static @Nullable AirshipEntity mountedShip(Level level, @Nullable UUID id) {
        if (id == null || !(level instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(id);
        return e instanceof AirshipEntity s ? s : null;
    }

    /** Ammo of the given item available in the mounted ship's Ammunition storage (0 when not mounted). */
    public static int shipAmmoCount(Level level, @Nullable UUID shipId, Item ammoItem) {
        AirshipEntity ship = mountedShip(level, shipId);
        return ship == null ? 0 : ship.countShipAmmo(ammoItem);
    }

    /** Consumes up to {@code needed} ammo items from the mounted ship's Ammunition storage; returns the number taken. */
    public static int takeShipAmmo(Level level, @Nullable UUID shipId, Item ammoItem, int needed) {
        AirshipEntity ship = mountedShip(level, shipId);
        return ship == null ? 0 : ship.takeShipAmmo(ammoItem, needed);
    }
}
