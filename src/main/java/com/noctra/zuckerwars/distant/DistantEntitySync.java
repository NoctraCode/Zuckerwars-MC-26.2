package com.noctra.zuckerwars.distant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.noctra.zuckerwars.network.DistantPayloads;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server side of distant rendering: tracks registered entities per dimension and broadcasts every 2 ticks. */
public final class DistantEntitySync {
    private static final Map<ResourceKey<Level>, Map<Integer, Entity>> TRACKED = new HashMap<>();
    private static final int INTERVAL = 2;

    public static void register(IEventBus bus) {
        bus.addListener(DistantEntitySync::onJoin);
        bus.addListener(DistantEntitySync::onLeave);
        bus.addListener(DistantEntitySync::onTick);
        bus.addListener((ServerStoppedEvent e) -> TRACKED.clear());
    }

    private static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof DistantSyncable)) return;
        if (!DistantRenderRegistry.isRegistered(e.getEntity().getType())) return;
        TRACKED.computeIfAbsent(e.getLevel().dimension(), k -> new HashMap<>()).put(e.getEntity().getId(), e.getEntity());
    }

    private static void onLeave(EntityLeaveLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getLevel() instanceof ServerLevel sl)) return;
        Map<Integer, Entity> m = TRACKED.get(sl.dimension());
        if (m != null && m.remove(e.getEntity().getId()) != null) {
            try {
                PacketDistributor.sendToPlayersInDimension(sl, new DistantPayloads.Remove(e.getEntity().getId()));
            } catch (Throwable ignored) {} // mock/GameTest connections without the channel
        }
    }

    private static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        if (server.getTickCount() % INTERVAL != 0 || TRACKED.isEmpty()) return;
        for (Map.Entry<ResourceKey<Level>, Map<Integer, Entity>> en : TRACKED.entrySet()) {
            ServerLevel level = server.getLevel(en.getKey());
            if (level == null || en.getValue().isEmpty()) continue;
            List<Integer> dead = new ArrayList<>();
            for (Entity ent : en.getValue().values()) {
                if (ent.isRemoved() || ent.level() != level) { dead.add(ent.getId()); continue; }
                if (level.players().isEmpty()) continue;
                float body = ent instanceof LivingEntity le ? le.yBodyRot : ent.getYRot();
                try {
                    PacketDistributor.sendToPlayersInDimension(level, new DistantPayloads.Update(ent.getId(),
                        BuiltInRegistries.ENTITY_TYPE.getKey(ent.getType()), ent.getX(), ent.getY(), ent.getZ(), ent.getYRot(), body,
                        ((DistantSyncable) ent).distantState()));
                } catch (Throwable ignored) {} // mock/GameTest connections without the channel
            }
            for (int id : dead) {
                en.getValue().remove(id);
                try {
                    PacketDistributor.sendToPlayersInDimension(level, new DistantPayloads.Remove(id));
                } catch (Throwable ignored) {} // mock/GameTest connections without the channel
            }
        }
    }

    private DistantEntitySync() {}
}
