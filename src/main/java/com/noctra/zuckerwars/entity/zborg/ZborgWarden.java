package com.noctra.zuckerwars.entity.zborg;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** update8 (Step 10): Zuckerborg Warden - keeps full vanilla Warden boss AI & moveset, never targets Zuckerborg-affiliated entities. */
public class ZborgWarden extends net.minecraft.world.entity.monster.warden.Warden implements ZborgMob {
    public ZborgWarden(EntityType<? extends net.minecraft.world.entity.monster.warden.Warden> type, Level level) { super(type, level); }

    @Override
    public boolean canTargetEntity(@Nullable Entity entity) {
        if (entity != null && ZuckerwarsConfig.zborgNoFriendlyFire() && ZborgFaction.affiliated(entity)) return false;
        return super.canTargetEntity(entity);
    }

    @Override
    public void increaseAngerAt(@Nullable Entity entity, int offset, boolean playListeningSound) {
        if (entity != null && ZuckerwarsConfig.zborgNoFriendlyFire() && ZborgFaction.affiliated(entity)) return;
        super.increaseAngerAt(entity, offset, playListeningSound);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && ZuckerwarsConfig.zborgNoFriendlyFire() && ZborgFaction.affiliated(target)) return;
        super.setTarget(target);
    }
}
