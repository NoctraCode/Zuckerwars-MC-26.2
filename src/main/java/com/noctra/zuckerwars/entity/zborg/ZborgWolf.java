package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Wolf (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgWolf extends net.minecraft.world.entity.animal.wolf.Wolf implements ZborgMob {
    public ZborgWolf(EntityType<? extends net.minecraft.world.entity.animal.wolf.Wolf> type, Level level) { super(type, level); }
}
