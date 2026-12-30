package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Sheep (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgSheep extends net.minecraft.world.entity.animal.sheep.Sheep implements ZborgMob {
    public ZborgSheep(EntityType<? extends net.minecraft.world.entity.animal.sheep.Sheep> type, Level level) { super(type, level); }
}
