package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Cow (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgCow extends net.minecraft.world.entity.animal.cow.Cow implements ZborgMob {
    public ZborgCow(EntityType<? extends net.minecraft.world.entity.animal.cow.Cow> type, Level level) { super(type, level); }
}
