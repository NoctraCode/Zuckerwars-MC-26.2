package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Creaking (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgCreaking extends net.minecraft.world.entity.monster.creaking.Creaking implements ZborgMob {
    public ZborgCreaking(EntityType<? extends net.minecraft.world.entity.monster.creaking.Creaking> type, Level level) { super(type, level); }
}
