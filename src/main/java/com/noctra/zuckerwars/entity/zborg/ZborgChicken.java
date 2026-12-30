package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Chicken (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgChicken extends net.minecraft.world.entity.animal.chicken.Chicken implements ZborgMob {
    public ZborgChicken(EntityType<? extends net.minecraft.world.entity.animal.chicken.Chicken> type, Level level) { super(type, level); }
}
