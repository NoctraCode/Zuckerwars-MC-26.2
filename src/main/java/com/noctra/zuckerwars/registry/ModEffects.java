package com.noctra.zuckerwars.registry;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.effect.EmpEffect;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** update5: mob effects. */
public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Zuckerwars.MODID);

    /** EMP: only Zuckerborg-affiliated entities are affected (see effect/Emp). */
    public static final DeferredHolder<MobEffect, EmpEffect> EMP = EFFECTS.register("emp", EmpEffect::new);

    /** update6: M0N5T3R rush (see effect/MonsterRush). */
    public static final DeferredHolder<MobEffect, com.noctra.zuckerwars.effect.MonsterRushEffect> M0N5T3R_RUSH = EFFECTS.register("m0n5t3r_rush", com.noctra.zuckerwars.effect.MonsterRushEffect::new);

    private ModEffects() {}
}
