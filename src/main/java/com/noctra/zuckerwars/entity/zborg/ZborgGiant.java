package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Giant (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgGiant extends net.minecraft.world.entity.monster.Giant implements ZborgMob {
    public ZborgGiant(EntityType<? extends net.minecraft.world.entity.monster.Giant> type, Level level) { super(type, level); }
}
