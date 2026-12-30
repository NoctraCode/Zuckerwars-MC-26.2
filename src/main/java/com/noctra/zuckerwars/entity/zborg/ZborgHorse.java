package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Horse (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgHorse extends net.minecraft.world.entity.animal.equine.Horse implements ZborgMob {
    public ZborgHorse(EntityType<? extends net.minecraft.world.entity.animal.equine.Horse> type, Level level) { super(type, level); }
}
