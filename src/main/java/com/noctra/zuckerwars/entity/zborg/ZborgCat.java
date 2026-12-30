package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Cat (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgCat extends net.minecraft.world.entity.animal.feline.Cat implements ZborgMob {
    public ZborgCat(EntityType<? extends net.minecraft.world.entity.animal.feline.Cat> type, Level level) { super(type, level); }
}
