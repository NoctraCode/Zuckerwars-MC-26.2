package com.noctra.zuckerwars.effect;

import java.util.Map;
import java.util.WeakHashMap;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModDamageTypes;
import com.noctra.zuckerwars.registry.ModTags;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * update5 EMP logic (server only). update6: EMP applied by an SCU Beacon (ambient instance) zaps on a fixed delay with fixed damage per
 * potency level from the server table (level V 36 dmg / 6 s ... level I 8 dmg / 10 s); other EMP keeps the random 6-10 s interval. Per-entity zap timers and movement freezes are kept in weak maps (an unloaded or dead entity
 * simply drops out; timers restart after a reload). A freeze pins the entity to the position it had at the zap and zeroes its
 * velocity after every one of its ticks (EntityTickEvent.Post), so it also holds flying entities such as the Grand Admiral whose
 * flight controller sets its own velocity. Every call is guarded: a failure logs once and never reaches the game loop.
 */
public final class Emp {
    private static final Logger LOGGER = LogUtils.getLogger();
    record Freeze(Level level, Vec3 pos, long until) {}

    private static final Map<LivingEntity, Long> NEXT = new WeakHashMap<>();
    private static final Map<LivingEntity, Freeze> FROZEN = new WeakHashMap<>();
    private static boolean warned;
    /** Zaps since start (diagnostics / dev auto test). */
    public static long zaps;

    public static void register(IEventBus bus) {
        bus.addListener(Emp::onEntityTick);
        bus.addListener((ServerStoppedEvent e) -> { NEXT.clear(); FROZEN.clear(); });
    }

    /** Only Zuckerborg-affiliated entities react to EMP. */
    public static boolean affected(LivingEntity e) {
        return e != null && e.getType().builtInRegistryHolder().is(ModTags.ZUCKERBORG_AFFILIATED);
    }

    /** Damage per zap for an amplifier (pure apart from the config): base + per_level x amplifier (defaults 1 + 1 x amp). */
    public static float damage(int amplifier) {
        return (float) Math.max(0, ZuckerwarsConfig.empBaseDamage() + ZuckerwarsConfig.empDamagePerLevel() * Math.max(0, amplifier));
    }

    /** Random interval in ticks inside the configured range (inclusive). */
    public static int interval(RandomSource r) {
        int lo = ZuckerwarsConfig.empMinIntervalTicks(), hi = ZuckerwarsConfig.empMaxIntervalTicks();
        return lo + (hi > lo ? r.nextInt(hi - lo + 1) : 0);
    }

    /** update6: potency level (1..5) of an amplifier for the SCU Beacon table (levels above V use V). */
    public static int beaconLevel(int amplifier) { return Math.max(1, Math.min(5, amplifier + 1)); }

    /** update6: damage per zap for SCU-Beacon EMP at an amplifier (server table: 8/14/20/28/36 for levels I-V). */
    public static float beaconDamage(int amplifier) { return (float) ZuckerwarsConfig.empBeaconDamage(beaconLevel(amplifier)); }

    /** update6: fixed ticks between zaps for SCU-Beacon EMP (server table: 10/9/8/7/6 s for levels I-V). */
    public static int beaconInterval(int amplifier) { return ZuckerwarsConfig.empBeaconIntervalTicks(beaconLevel(amplifier)); }

    /** update6: EMP applied by an SCU Beacon is an ambient instance (the beacon applies ambient effects; /effect and potions do not). */
    public static boolean fromBeacon(LivingEntity mob) {
        net.minecraft.world.effect.MobEffectInstance inst = mob.getEffect(com.noctra.zuckerwars.registry.ModEffects.EMP);
        return inst != null && inst.isAmbient();
    }

    static void tick(ServerLevel level, LivingEntity mob, int amplifier) {
        try {
            if (!affected(mob) || !mob.isAlive()) return;
            long now = level.getGameTime();
            boolean beacon = fromBeacon(mob);
            int iv = beacon ? beaconInterval(amplifier) : interval(mob.getRandom());
            Long next = NEXT.get(mob);
            if (next == null) { NEXT.put(mob, now + iv); return; }
            if (beacon && next - now > iv) { next = now + iv; NEXT.put(mob, next); } // moved into a stronger band: never wait longer than its delay
            if (now < next) return;
            NEXT.put(mob, now + iv);
            if (beacon) zap(level, mob, beaconDamage(amplifier)); else zap(level, mob, amplifier);
        } catch (Throwable t) {
            warn(t);
        }
    }

    /** One EMP discharge: freeze, damage, arcs + sound. Public for tests and the dev auto test. */
    public static void zap(ServerLevel level, LivingEntity mob, int amplifier) { zap(level, mob, damage(amplifier)); }

    /** update6: one discharge with an explicit damage value (SCU Beacon table). */
    public static void zap(ServerLevel level, LivingEntity mob, float damage) {
        try {
            if (!affected(mob)) return;
            freeze(mob, ZuckerwarsConfig.empFreezeTicks());
            DamageSource src = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ModDamageTypes.EMP));
            mob.hurtServer(level, src, damage);
            Vec3 c = mob.getBoundingBox().getCenter();
            BossVfx.send(level, VfxKind.EMP_ARC, mob.getId(), c, new Vec3(mob.getBbWidth(), mob.getBbHeight(), 0), 0,
                Math.max(10, ZuckerwarsConfig.empFreezeTicks()), Math.max(0.6f, mob.getBbHeight()));
            level.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 0.6f, 1.8f);
            zaps++;
        } catch (Throwable t) {
            warn(t);
        }
    }

    public static void freeze(LivingEntity e, int ticks) {
        if (ticks <= 0) return;
        FROZEN.put(e, new Freeze(e.level(), e.position(), e.level().getGameTime() + ticks));
        e.setDeltaMovement(Vec3.ZERO);
        if (e instanceof Mob m) m.getNavigation().stop();
    }

    public static boolean frozen(LivingEntity e) {
        Freeze f = FROZEN.get(e);
        return f != null && e.level().getGameTime() < f.until();
    }

    static void onEntityTick(EntityTickEvent.Post ev) {
        if (FROZEN.isEmpty() || !(ev.getEntity() instanceof LivingEntity le) || le.level().isClientSide()) return;
        try {
            Freeze f = FROZEN.get(le);
            if (f == null) return;
            if (!le.isAlive() || le.level() != f.level() || le.level().getGameTime() >= f.until()) { FROZEN.remove(le); return; }
            le.setDeltaMovement(Vec3.ZERO);
            if (le.position().distanceToSqr(f.pos()) > 1.0E-6) le.setPos(f.pos());
            if (le instanceof Mob m) m.getNavigation().stop();
        } catch (Throwable t) {
            warn(t);
        }
    }

    static void warn(Throwable t) {
        if (!warned) LOGGER.warn("[Zuckerwars] EMP effect failed (further errors suppressed)", t);
        warned = true;
    }

    private Emp() {}
}
