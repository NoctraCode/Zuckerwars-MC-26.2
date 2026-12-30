package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Slime (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgSlime extends net.minecraft.world.entity.monster.cubemob.Slime implements ZborgMob {
    public ZborgSlime(EntityType<? extends net.minecraft.world.entity.monster.cubemob.Slime> type, Level level) { super(type, level); }
}
