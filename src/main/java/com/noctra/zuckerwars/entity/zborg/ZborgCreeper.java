package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Creeper (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgCreeper extends net.minecraft.world.entity.monster.Creeper implements ZborgMob {
    public ZborgCreeper(EntityType<? extends net.minecraft.world.entity.monster.Creeper> type, Level level) { super(type, level); }
}
