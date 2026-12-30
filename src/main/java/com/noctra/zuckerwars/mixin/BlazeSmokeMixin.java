package com.noctra.zuckerwars.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.noctra.zuckerwars.entity.zborg.ZborgBlaze;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.level.Level;

/**
 * Replaces vanilla Blaze LARGE_SMOKE particles on Zuckerborg Blazes with cyan/blue technological particles.
 */
@Mixin(Blaze.class)
public abstract class BlazeSmokeMixin {
    private static final DustParticleOptions ZBORG_CYAN_SPARK = new DustParticleOptions(0x38D8FF, 0.85F);

    @Redirect(
        method = "aiStep",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
        )
    )
    private void zuckerwars$replaceBlazeSmoke(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        if ((Object) this instanceof ZborgBlaze zb) {
            if (zb.getRandom().nextInt(3) == 0) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0.0, 0.04, 0.0);
            } else {
                level.addParticle(ZBORG_CYAN_SPARK, x, y, z, 0.0, 0.03, 0.0);
            }
            return;
        }
        level.addParticle(particle, x, y, z, dx, dy, dz);
    }
}
