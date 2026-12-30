package com.noctra.zuckerwars.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** update6 "M0N5T3R Rush" mob effect (marker; all logic in {@link MonsterRush}). Shown in the inventory with its own icon. */
public class MonsterRushEffect extends MobEffect {
    public MonsterRushEffect() { super(MobEffectCategory.BENEFICIAL, 0x8FE3FF); }
}
