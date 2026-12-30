package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Bee (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgBee extends net.minecraft.world.entity.animal.bee.Bee implements ZborgMob {
    public ZborgBee(EntityType<? extends net.minecraft.world.entity.animal.bee.Bee> type, Level level) { super(type, level); }
}
