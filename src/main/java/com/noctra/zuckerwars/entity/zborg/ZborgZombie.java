package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Zombie (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgZombie extends net.minecraft.world.entity.monster.zombie.Zombie implements ZborgMob {
    public ZborgZombie(EntityType<? extends net.minecraft.world.entity.monster.zombie.Zombie> type, Level level) { super(type, level); }
}
