package com.noctra.zuckerwars.entity.zborg;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** update7: Zuckerborg Spider (generated; behaviour from the vanilla class, faction rules in simulation/ZborgFaction). */
public class ZborgSpider extends net.minecraft.world.entity.monster.spider.Spider implements ZborgMob {
    public ZborgSpider(EntityType<? extends net.minecraft.world.entity.monster.spider.Spider> type, Level level) { super(type, level); }
}
