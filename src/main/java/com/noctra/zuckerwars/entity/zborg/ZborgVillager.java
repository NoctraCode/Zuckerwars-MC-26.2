package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Villager (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgVillager extends net.minecraft.world.entity.npc.villager.Villager implements ZborgMob {
    public ZborgVillager(EntityType<? extends net.minecraft.world.entity.npc.villager.Villager> type, Level level) { super(type, level); }
}
