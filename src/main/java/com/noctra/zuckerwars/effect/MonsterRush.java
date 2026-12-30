package com.noctra.zuckerwars.effect;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.MonsterPayloads;
import com.noctra.zuckerwars.registry.ModEffects;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * update6 M0N5T3R rush (server authoritative). Drinking adds the zuckerwars:m0n5t3r_rush effect for effect_seconds (default 30) and
 * tells the drinker and every client tracking them (display only; late trackers get it on StartTracking).
 *
 * Movement: after the intro (default 5 s), while the player sprints on foot, a transient MOVEMENT_SPEED modifier ramps their sprint from
 * the normal 5.6 b/s to max_run_speed (default 40 b/s) along run_accel_curve over run_accel_seconds (same curve list as the Propulsion
 * Device, default S curve), and a STEP_HEIGHT modifier grows from vanilla 0.6 to max_step_height (default 3) with the speed, so the
 * player runs up terrain at pace. Both are ordinary attributes: the server owns them, they sync to the drinker's client, and the client
 * moves with them exactly like with a Speed potion, so the server's movement checks agree (40 b/s = 2 blocks per tick, far below the
 * 10-blocks-per-tick "moved too quickly" limit; the server repeats the same step-up with the same attribute, so no "moved wrongly").
 * The extra sprint exhaustion above normal sprinting is refunded so 30 s at 40 b/s does not empty the food bar.
 */
public final class MonsterRush {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final Identifier SPEED_ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "m0n5t3r_speed");
    public static final Identifier STEP_ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "m0n5t3r_step");
    /** update7: water movement efficiency while the rush lasts. */
    public static final Identifier WATER_ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "m0n5t3r_water");
    private static final Map<Integer, Integer> MOB_SYNCED = new HashMap<>();
    /** Vanilla sprint speed on flat ground with movement speed 0.1 (blocks per second). */
    public static final double SPRINT_BPS = 5.612;
    public static final double VANILLA_STEP = 0.6;

    private static final Map<UUID, Long> SPRINT_START = new HashMap<>();
    private static final Map<UUID, Vec3> LAST = new HashMap<>();
    private static boolean warned;
    /** Leggings-triggered rushes skip the drink intro entirely. */
    private static final Map<UUID, Integer> NO_INTRO = new java.util.concurrent.ConcurrentHashMap<>();

    public static boolean isNoIntro(net.minecraft.world.entity.LivingEntity e) {
        return e instanceof ServerPlayer && NO_INTRO.containsKey(e.getUUID()) && active(e);
    }

    public static void applyWithoutIntro(ServerPlayer sp, int duration) {
        UUID id = sp.getUUID();
        NO_INTRO.put(id, duration);
        sp.forceAddEffect(new MobEffectInstance(ModEffects.M0N5T3R_RUSH, duration, 0, false, true, true), null);
        SPRINT_START.remove(id);
        LAST_BOOST.remove(id);
        send(sp, stateOf(sp), true);
        tick(sp);
    }

    public static void register(IEventBus bus) {
        bus.addListener(MonsterRush::onPlayerTick);
        bus.addListener(MonsterRush::onStartTracking);
        bus.addListener((MobEffectEvent.Remove e) -> { if (e.getEffect() != null && e.getEffect().is(ModEffects.M0N5T3R_RUSH.getKey())) stoppedAny(e.getEntity()); });
        bus.addListener((MobEffectEvent.Expired e) -> { if (e.getEffectInstance() != null && e.getEffectInstance().is(ModEffects.M0N5T3R_RUSH)) stoppedAny(e.getEntity()); });
        bus.addListener(MonsterRush::onFall);
        bus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
            if (e.getEntity() instanceof net.minecraft.world.entity.Mob mob && mob.level() instanceof net.minecraft.server.level.ServerLevel) {
                try { tickMob(mob); } catch (Throwable t) { warn(t); }
            }
        });
        bus.addListener((PlayerEvent.StartTracking e) -> {
            try {
                if (e.getTarget() instanceof net.minecraft.world.entity.Mob mob && active(mob) && e.getEntity() instanceof ServerPlayer viewer && viewer.connection != null)
                    PacketDistributor.sendToPlayer(viewer, stateOf(mob));
            } catch (Throwable t) { warn(t); }
        });
        bus.addListener((ServerStoppedEvent e) -> MOB_SYNCED.clear());
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) sync(sp, false); });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) sync(sp, false); });
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp) { clearMods(sp); sync(sp, false); } });
        bus.addListener((ServerStoppedEvent e) -> { SPRINT_START.clear(); LAST.clear(); NO_INTRO.clear(); });
    }

    /** Pure: sprint speed (b/s) after sprinting for ticks, with the configured curve, ramp length and top speed. */
    public static double speedAt(long sprintTicks) {
        double u = sprintTicks / (double) ZuckerwarsConfig.monsterAccelTicks();
        return SPRINT_BPS + (ZuckerwarsConfig.monsterMaxBps() - SPRINT_BPS) * ZuckerwarsConfig.monsterCurve().apply(u);
    }

    /** Pure: step height for a speed (0.6 at sprint speed, max_step_height at top speed). */
    public static double stepFor(double bps) {
        double top = ZuckerwarsConfig.monsterMaxBps();
        double k = top <= SPRINT_BPS ? 1 : Math.max(0, Math.min(1, (bps - SPRINT_BPS) / (top - SPRINT_BPS)));
        return VANILLA_STEP + (ZuckerwarsConfig.monsterMaxStep() - VANILLA_STEP) * Math.sqrt(k);
    }

    public static void drink(ServerPlayer sp) {
        NO_INTRO.remove(sp.getUUID());
        int total = ZuckerwarsConfig.monsterEffectTicks();
        sp.addEffect(new MobEffectInstance(ModEffects.M0N5T3R_RUSH, total, 0, false, true, true));
        SPRINT_START.remove(sp.getUUID());
        LAST_BOOST.remove(sp.getUUID());
        sync(sp, true);
        LOGGER.info("[Zuckerwars] {} drank a M0N5T3R ({} ticks)", sp.getName().getString(), total);
    }

    public static boolean active(net.minecraft.world.entity.LivingEntity sp) { return sp.hasEffect(ModEffects.M0N5T3R_RUSH); }

    /** Elapsed ticks of the current rush (0 when none). */
    public static int elapsed(net.minecraft.world.entity.LivingEntity sp) {
        MobEffectInstance inst = sp.getEffect(ModEffects.M0N5T3R_RUSH);
        if (inst == null) return 0;
        int total = ZuckerwarsConfig.monsterEffectTicks();
        return Math.max(0, total - Math.min(total, inst.getDuration()));
    }

    static void sync(ServerPlayer sp, boolean all) {
        MobEffectInstance inst = sp.getEffect(ModEffects.M0N5T3R_RUSH);
        if (inst == null) return;
        send(sp, stateOf(sp), all);
    }

    /** To the player (when connected; GameTest mock players have no connection) and, if all, to everyone tracking them. */
    static void send(ServerPlayer sp, net.minecraft.network.protocol.common.custom.CustomPacketPayload p, boolean all) {
        try {
            if (sp.connection != null && sp.connection.hasChannel(p)) PacketDistributor.sendToPlayer(sp, p);
            if (all) PacketDistributor.sendToPlayersTrackingEntity(sp, p);
        } catch (Throwable t) { warn(t); }
    }

    static void onStartTracking(PlayerEvent.StartTracking e) {
        try {
            if (!(e.getTarget() instanceof ServerPlayer target) || !(e.getEntity() instanceof ServerPlayer viewer) || !active(target) || viewer.connection == null) return;
            PacketDistributor.sendToPlayer(viewer, stateOf(target));
        } catch (Throwable t) { warn(t); }
    }

    static void stoppedAny(net.minecraft.world.entity.LivingEntity e) {
        if (e instanceof ServerPlayer sp) { stopped(sp); return; }
        clearMods(e);
        MOB_SYNCED.remove(e.getId());
        try { PacketDistributor.sendToPlayersTrackingEntity(e, new MonsterPayloads.Stop(e.getId())); } catch (Throwable t) { warn(t); }
    }

    public static MonsterPayloads.State stateOf(net.minecraft.world.entity.LivingEntity e) {
        if (isNoIntro(e)) {
            MobEffectInstance inst = e.getEffect(ModEffects.M0N5T3R_RUSH);
            int total = NO_INTRO.get(e.getUUID());
            return new MonsterPayloads.State(e.getId(), total, Math.max(0, total - inst.getDuration()), 0);
        }
        return new MonsterPayloads.State(e.getId(), ZuckerwarsConfig.monsterEffectTicks(), elapsed(e), ZuckerwarsConfig.monsterIntroTicks());
    }

    /**
     * update7: the throwable can applies the rush to any living entity. Mobs get the synced display state (outline, speed lines,
     * CA pulses seen by every player) and the water modifier; they are not force-run.
     */
    public static void applyTo(net.minecraft.world.entity.LivingEntity e) {
        if (e instanceof ServerPlayer sp) { drink(sp); return; }
        int total = ZuckerwarsConfig.monsterEffectTicks();
        e.addEffect(new MobEffectInstance(ModEffects.M0N5T3R_RUSH, total, 0, false, true, true));
        try { PacketDistributor.sendToPlayersTrackingEntity(e, stateOf(e)); } catch (Throwable t) { warn(t); }
        MOB_SYNCED.put(e.getId(), 0);
    }

    static void tickMob(net.minecraft.world.entity.Mob mob) {
        if (!active(mob)) {
            if (MOB_SYNCED.remove(mob.getId()) != null) clearMods(mob);
            return;
        }
        Integer age = MOB_SYNCED.get(mob.getId());
        if (age == null || age >= 100) { // (re)sync periodically so late viewers and reloads catch up
            try { PacketDistributor.sendToPlayersTrackingEntity(mob, stateOf(mob)); } catch (Throwable t) { warn(t); }
            MOB_SYNCED.put(mob.getId(), 0);
        } else MOB_SYNCED.put(mob.getId(), age + 1);
        water(mob);
    }

    static void water(net.minecraft.world.entity.LivingEntity e) {
        AttributeInstance w = e.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
        if (w == null) return;
        if (ZuckerwarsConfig.monsterQuickWater()) setMod(w, WATER_ID, ZuckerwarsConfig.monsterWaterEfficiency(), AttributeModifier.Operation.ADD_VALUE);
        else if (w.getModifier(WATER_ID) != null) w.removeModifier(WATER_ID);
    }

    /** update7: no fall damage while the rush lasts (config m0n5t3r.no_fall_damage). */
    static void onFall(net.neoforged.neoforge.event.entity.living.LivingFallEvent e) {
        try {
            if (ZuckerwarsConfig.monsterNoFallDamage() && active(e.getEntity())) e.setDamageMultiplier(0f);
        } catch (Throwable t) { warn(t); }
    }

    static void stopped(ServerPlayer sp) {
        NO_INTRO.remove(sp.getUUID());
        clearMods(sp);
        SPRINT_START.remove(sp.getUUID());
        LAST_BOOST.remove(sp.getUUID());
        send(sp, new MonsterPayloads.Stop(sp.getId()), true);
    }

    static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        try { tick(sp); } catch (Throwable t) { warn(t); }
    }

    /** One tick of the rush for a player (the server calls it for every ServerPlayer; GameTests drive mock players directly). */
    static final java.util.Map<UUID, Long> LAST_BOOST = new java.util.concurrent.ConcurrentHashMap<>();
    /** Ticks a bumped runner keeps the ramp and step-up after sprinting stops. */
    public static final int BOOST_GRACE = 10;

    public static void tick(net.minecraft.world.entity.player.Player sp) {
        UUID id = sp.getUUID();
        Vec3 now = sp.position();
        Vec3 last = LAST.put(id, now);
        if (!active(sp)) {
            if (SPRINT_START.remove(id) != null || hasMods(sp)) clearMods(sp);
            if (!hasMods(sp)) LAST.remove(id);
            return;
        }
        water(sp);
        boolean noIntro = isNoIntro(sp);
        boolean introDone = noIntro || elapsed(sp) >= ZuckerwarsConfig.monsterIntroTicks();
        boolean boost = introDone && sp.isSprinting() && !sp.isFallFlying() && !sp.isPassenger()
            && !sp.getAbilities().flying && (!sp.isInWater() || ZuckerwarsConfig.monsterQuickWater()) && !sp.isSpectator();
        long gt = sp.level().getGameTime();
        if (!boost) {
            // bumping into a ledge stops sprinting for a tick or two: keep the ramp and the speed-matched step-up for a short grace
            // so the runner climbs on instead of dropping back to a walk (walls taller than the step still stop them)
            Long lb = LAST_BOOST.get(id);
            boolean grace = lb != null && gt - lb <= BOOST_GRACE && introDone
                && !sp.getAbilities().flying && !sp.isPassenger() && !sp.isSpectator();
            if (grace && SPRINT_START.containsKey(id)) {
                setMod(sp.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                return;
            }
            SPRINT_START.remove(id);
            LAST_BOOST.remove(id);
            clearMods(sp);
            return;
        }
        LAST_BOOST.put(id, gt);
        long start = SPRINT_START.computeIfAbsent(id, k -> gt);
        // Leggings rush starts directly at the active Monster speed; the drink keeps its normal ramp.
        double bps = noIntro ? ZuckerwarsConfig.monsterMaxBps() : speedAt(gt - start);
        setMod(sp.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, bps / SPRINT_BPS - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setMod(sp.getAttribute(Attributes.STEP_HEIGHT), STEP_ID, stepFor(bps) - VANILLA_STEP, AttributeModifier.Operation.ADD_VALUE);
        // refund the sprint exhaustion above normal sprinting (0.1 per metre; normal sprint = 0.28 m per tick)
        if (last != null && !sp.getAbilities().invulnerable) {
            double dist = Math.hypot(now.x - last.x, now.z - last.z);
            if (dist < 6 && dist > SPRINT_BPS / 20.0) sp.getFoodData().addExhaustion((float) (-0.1 * (dist - SPRINT_BPS / 20.0)));
        }
    }

    static void setMod(AttributeInstance a, Identifier id, double value, AttributeModifier.Operation op) {
        if (a == null) return;
        AttributeModifier cur = a.getModifier(id);
        if (cur != null && Math.abs(cur.amount() - value) < 0.01) return;
        a.addOrUpdateTransientModifier(new AttributeModifier(id, value, op));
    }

    static boolean hasMods(net.minecraft.world.entity.LivingEntity sp) {
        AttributeInstance s = sp.getAttribute(Attributes.MOVEMENT_SPEED), st = sp.getAttribute(Attributes.STEP_HEIGHT);
        return (s != null && s.getModifier(SPEED_ID) != null) || (st != null && st.getModifier(STEP_ID) != null);
    }

    public static void clearMods(net.minecraft.world.entity.LivingEntity sp) {
        AttributeInstance s = sp.getAttribute(Attributes.MOVEMENT_SPEED), st = sp.getAttribute(Attributes.STEP_HEIGHT);
        if (s != null && s.getModifier(SPEED_ID) != null) s.removeModifier(SPEED_ID);
        if (st != null && st.getModifier(STEP_ID) != null) st.removeModifier(STEP_ID);
        AttributeInstance w = sp.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
        if (w != null && w.getModifier(WATER_ID) != null) w.removeModifier(WATER_ID);
    }

    static void warn(Throwable t) {
        if (!warned) LOGGER.warn("[Zuckerwars] M0N5T3R rush failed (further errors suppressed)", t);
        warned = true;
    }

    private MonsterRush() {}
}
