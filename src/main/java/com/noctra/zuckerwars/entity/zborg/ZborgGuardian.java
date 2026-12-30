package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Guardian (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgGuardian extends net.minecraft.world.entity.monster.Guardian implements ZborgMob {
    public ZborgGuardian(EntityType<? extends net.minecraft.world.entity.monster.Guardian> type, Level level) { super(type, level); }
}
