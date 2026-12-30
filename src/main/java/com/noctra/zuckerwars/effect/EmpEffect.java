package com.noctra.zuckerwars.effect;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/**
 * update5 EMP mob effect. Ticks every tick but does nothing on entities outside #zuckerwars:zuckerborg_affiliated; on Zuckerborg it
 * zaps at a random interval (server config, default 6-10 s): damage (base + per level x amplifier, default amplifier + 1), a 1 s
 * movement freeze and an electric-arc VFX. All logic lives in {@link Emp}; nothing here can throw into the entity tick.
 */
public class EmpEffect extends MobEffect {
    public EmpEffect() { super(MobEffectCategory.HARMFUL, 0x7FD8FF); }

    @Override
    public boolean shouldApplyEffectTickThisTick(int tickCount, int amplification) { return true; }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity mob, int amplification) {
        Emp.tick(level, mob, amplification);
        return true;
    }
}
