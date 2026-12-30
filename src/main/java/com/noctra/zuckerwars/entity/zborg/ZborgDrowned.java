package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Drowned (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgDrowned extends net.minecraft.world.entity.monster.zombie.Drowned implements ZborgMob {
    public ZborgDrowned(EntityType<? extends net.minecraft.world.entity.monster.zombie.Drowned> type, Level level) { super(type, level); }
}
