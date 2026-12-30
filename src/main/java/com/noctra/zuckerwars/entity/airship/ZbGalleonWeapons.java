package com.noctra.zuckerwars.entity.airship;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralMemory;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** update16/20: helpers for weapons mounted on the Zuckerborg Airship Galleon. */
public final class ZbGalleonWeapons {
    private ZbGalleonWeapons() {}

    /** The Zuckerborg Airship Galleon this weapon is mounted on, or null. Works on server and client (loaded entities). */
    public static @Nullable ZuckerborgAirshipEntity host(Level level, @Nullable UUID mountedAirshipId) {
        if (mountedAirshipId == null || level == null) return null;
        if (level instanceof net.minecraft.server.level.ServerLevel sl) {
            Entity e = sl.getEntity(mountedAirshipId);
            return e instanceof ZuckerborgAirshipEntity z ? z : null;
        }
        return null; // client side: mounted host lookup is not needed (HUD data is synced on the ship)
    }

    public static boolean onZbGalleon(Level level, @Nullable UUID mountedAirshipId) {
        return host(level, mountedAirshipId) != null;
    }

    /** update20: mounted weapons on the Zuckerborg Galleon also resist poison, drowning, fire, and suffocation. */
    public static boolean isProtectedDamage(Level level, @Nullable UUID mountedAirshipId, DamageSource source) {
        return onZbGalleon(level, mountedAirshipId) && ZuckerborgAirshipEntity.isZbImmuneDamageSource(source);
    }

    /** update20: hitting any of the 12 mounted weapons registers the attacking player on the host Zuckerborg Galleon. */
    public static void notifyHostOfAttack(Level level, @Nullable UUID mountedAirshipId, DamageSource source, float amount) {
        ZuckerborgAirshipEntity host = host(level, mountedAirshipId);
        if (host == null) return;
        Player responsible = AdmiralMemory.resolveResponsiblePlayer(source);
        if (responsible != null && !responsible.isCreative() && !responsible.isSpectator()) {
            host.recordPlayerAttack(responsible, amount);
        }
    }
}
