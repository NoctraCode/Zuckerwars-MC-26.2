package com.noctra.zuckerwars.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;

@Mixin(AbstractArrow.class)
public abstract class MinigunCritParticleMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void zuckerwars$minigunParticles(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        if (particle == net.minecraft.core.particles.ParticleTypes.CRIT) {
            var weapon = arrow.getWeaponItem();
            if (weapon != null && weapon.is(ModItems.ROTARY_ARROW_MINIGUN.get())) return;
            if (weapon == null && arrow.getOwner() instanceof Player p
                    && (p.getMainHandItem().is(ModItems.ROTARY_ARROW_MINIGUN.get()) || p.getOffhandItem().is(ModItems.ROTARY_ARROW_MINIGUN.get()))) return;
        }
        level.addParticle(particle, x, y, z, dx, dy, dz);
    }
}
