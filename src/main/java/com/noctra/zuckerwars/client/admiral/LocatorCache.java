package com.noctra.zuckerwars.client.admiral;

import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

/** Last rendered world position of each GeckoLib locator, per entity id (client thread). */
public final class LocatorCache {
    private static final Map<Integer, Map<String, Vec3>> POSITIONS = new HashMap<>();

    public static void put(int entityId, String locator, Vec3 world) {
        POSITIONS.computeIfAbsent(entityId, k -> new HashMap<>()).put(locator, world);
    }

    public static @Nullable Vec3 get(int entityId, @Nullable String locator) {
        if (locator == null) return null;
        Map<String, Vec3> m = POSITIONS.get(entityId);
        return m == null ? null : m.get(locator);
    }

    public static void remove(int entityId) { POSITIONS.remove(entityId); }

    public static void clear() { POSITIONS.clear(); }

    private LocatorCache() {}
}
