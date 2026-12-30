package com.noctra.zuckerwars.entity.zborg;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** update8 (Step 10): Zuckerborg Wither - keeps full vanilla Wither boss AI & moveset, never targets Zuckerborg-affiliated entities. */
public class ZborgWitherBoss extends net.minecraft.world.entity.boss.wither.WitherBoss implements ZborgMob {
    public ZborgWitherBoss(EntityType<? extends net.minecraft.world.entity.boss.wither.WitherBoss> type, Level level) { super(type, level); }

    @Override
    public void setAlternativeTarget(int headIndex, int entityId) {
        if (entityId > 0 && ZuckerwarsConfig.zborgNoFriendlyFire() && level() != null) {
            Entity e = level().getEntity(entityId);
            if (e != null && ZborgFaction.affiliated(e)) {
                super.setAlternativeTarget(headIndex, 0);
                return;
            }
        }
        super.setAlternativeTarget(headIndex, entityId);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && ZuckerwarsConfig.zborgNoFriendlyFire() && ZborgFaction.affiliated(target)) return;
        super.setTarget(target);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (ZuckerwarsConfig.zborgNoFriendlyFire() && ZborgFaction.affiliated(target)) return false;
        return super.canAttack(target);
    }
}
