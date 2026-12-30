package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Skeleton (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgSkeleton extends net.minecraft.world.entity.monster.skeleton.Skeleton implements ZborgMob {
    public ZborgSkeleton(EntityType<? extends net.minecraft.world.entity.monster.skeleton.Skeleton> type, Level level) { super(type, level); }
}
