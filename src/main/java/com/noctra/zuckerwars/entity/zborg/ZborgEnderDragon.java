package com.noctra.zuckerwars.entity.zborg;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.simulation.ZborgFaction;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** update8 (Step 10): Zuckerborg Ender Dragon - keeps full vanilla Dragon boss AI & moveset, never targets Zuckerborg-affiliated entities. */
public class ZborgEnderDragon extends net.minecraft.world.entity.boss.enderdragon.EnderDragon implements ZborgMob {
    public ZborgEnderDragon(EntityType<? extends net.minecraft.world.entity.boss.enderdragon.EnderDragon> type, Level level) { super(type, level); }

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
