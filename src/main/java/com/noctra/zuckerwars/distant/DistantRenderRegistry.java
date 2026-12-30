package com.noctra.zuckerwars.distant;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.entity.EntityType;

/** Entity types rendered at distance. Generic: any DistantSyncable type can be added during mod construction. */
public final class DistantRenderRegistry {
    private static final Set<EntityType<?>> TYPES = ConcurrentHashMap.newKeySet();

    public static void register(EntityType<?> type) { TYPES.add(type); }

    public static boolean isRegistered(EntityType<?> type) { return TYPES.contains(type); }

    private DistantRenderRegistry() {}
}
