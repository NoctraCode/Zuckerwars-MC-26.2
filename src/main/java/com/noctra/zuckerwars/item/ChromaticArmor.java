package com.noctra.zuckerwars.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.effect.MonsterRush;
import com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics;
import com.noctra.zuckerwars.network.ChromaticPayloads;
import com.noctra.zuckerwars.registry.ModEffects;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.resources.Identifier;
import com.noctra.zuckerwars.Zuckerwars;

/**
 * update17: Chromatic Aberration armor gameplay (server authoritative).
 * Boots: no fall damage, flight similar to the propulsion device (double-tap jump toggles), 12 b/s, boost 22 b/s for 6 s then 5 s cooldown,
 * 1 redstone dust per 3 s of boost. Leggings: Speed I, ground sprint grants the M0N5T3R rush for 8 s then 6 s cooldown.
 * Helmet: underwater breathing and 2x swim speed.
 */
public final class ChromaticArmor {
    private ChromaticArmor() {}

    public static final Identifier SWIM_ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "chromatic_swim");

    public static final class State {
        public boolean flying;
        public boolean boostHeld;
        public long boostHeldAt = -1000;
        public boolean fwd, back, left, right, up, down;
        public int boostTicks;       // boost ticks used in the current boost
        public int boostFuelTicks;   // boost ticks accumulated toward the next redstone dust
        public int boostCooldown;
        public boolean boosting;
        public int sprintTicks;      // remaining leggings rush ticks
        public int sprintCooldown;
        public boolean sprintActive;
        public boolean lastSentBoost, lastSentFly, lastSentFull;
        public int sinceSend = 100;
        public boolean grantedFlight;
    }

    static final Map<UUID, State> STATES = new HashMap<>();

    public static State state(Player p) { return STATES.computeIfAbsent(p.getUUID(), k -> new State()); }
    public static State peek(Player p) { return STATES.get(p.getUUID()); }

    public static void register(IEventBus bus) {
        bus.addListener(ChromaticArmor::onPlayerTick);
        bus.addListener(ChromaticArmor::onFall);
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> STATES.remove(e.getEntity().getUUID()));
    }

    public static boolean helmet(Player p) { return p.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CHROMATIC_ABERRATION_HELMET.get()); }
    public static boolean chest(Player p) { return p.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.CHROMATIC_ABERRATION_CHESTPLATE.get()); }
    public static boolean legs(Player p) { return p.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.CHROMATIC_ABERRATION_LEGGINGS.get()); }
    public static boolean boots(Player p) { return p.getItemBySlot(EquipmentSlot.FEET).is(ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get()); }
    public static boolean fullSet(Player p) { return helmet(p) && chest(p) && legs(p) && boots(p); }

    static void onFall(LivingFallEvent e) {
        if (e.getEntity() instanceof Player p && boots(p)) {
            e.setDistance(0);
            e.setDamageMultiplier(0);
            p.fallDistance = 0;
        }
    }

    /** Client input. flags: 1 fwd, 2 back, 4 left, 8 right, 16 up, 32 down, 64 boost, 128 toggle flight. */
    public static void onInput(ServerPlayer sp, int flags) {
        State s = state(sp);
        s.fwd = (flags & 1) != 0; s.back = (flags & 2) != 0; s.left = (flags & 4) != 0; s.right = (flags & 8) != 0;
        s.up = (flags & 16) != 0; s.down = (flags & 32) != 0;
        if ((flags & 64) != 0) { s.boostHeld = true; s.boostHeldAt = sp.level().getGameTime(); }
        else s.boostHeld = false;
        if (AirshipDeckPhysics.blocksRocketBoots(sp)) {
            disableBootsOnDeck(sp, s);
            return;
        }
        if ((flags & 128) != 0 && boots(sp)) s.flying = !s.flying;
    }

    static void disableBootsOnDeck(ServerPlayer sp, State s) {
        boolean was = s.flying || s.boosting;
        s.flying = false;
        s.boosting = false;
        s.boostHeld = false;
        if (was) {
            Vec3 v = sp.getDeltaMovement();
            sp.setDeltaMovement(0.0, Math.min(0.0, v.y), 0.0);
            sp.hurtMarked = true;
        }
    }

    /** Server-authoritative activation from the triple-tap sprint packet. */
    public static boolean onSprintActivate(ServerPlayer sp) {
        if (!sp.isAlive() || sp.isSpectator() || !legs(sp) || sp.isInWater()) return false;
        if (!sp.onGround() && !AirshipDeckPhysics.blocksRocketBoots(sp)) return false;
        State s = state(sp);
        if (s.sprintActive || s.sprintCooldown > 0) return false;
        int dur = ZuckerwarsConfig.chromaticSprintTicks();
        s.sprintActive = true;
        s.sprintTicks = dur;
        MonsterRush.applyWithoutIntro(sp, dur);
        return true;
    }

    static int countRedstone(Player p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.is(Items.REDSTONE)) n += st.getCount();
        }
        return n;
    }

    public static boolean consumeRedstone(Player p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.is(Items.REDSTONE)) { st.shrink(1); return true; }
        }
        return false;
    }

    static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        try { tick(sp); } catch (Throwable t) { /* never break the player tick */ }
    }

    public static void tick(ServerPlayer sp) {
        boolean b = boots(sp), l = legs(sp), h = helmet(sp);
        State s = STATES.get(sp.getUUID());
        if (s == null) {
            if (!b && !l && !h) { clearSwim(sp); return; }
            s = state(sp);
        }
        // ---- helmet ----
        if (h) {
            if (sp.getAirSupply() < sp.getMaxAirSupply()) sp.setAirSupply(sp.getMaxAirSupply());
            AttributeInstance mv = sp.getAttribute(Attributes.MOVEMENT_SPEED);
            if (mv != null) {
                boolean swim = sp.isInWater() || sp.isSwimming();
                if (swim) {
                    double mult = ZuckerwarsConfig.chromaticSwimMultiplier() - 1.0;
                    AttributeModifier cur = mv.getModifier(SWIM_ID);
                    if (cur == null || Math.abs(cur.amount() - mult) > 1e-6) {
                        mv.removeModifier(SWIM_ID);
                        mv.addTransientModifier(new AttributeModifier(SWIM_ID, mult, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                    }
                } else if (mv.getModifier(SWIM_ID) != null) mv.removeModifier(SWIM_ID);
            }
        } else clearSwim(sp);

        // ---- leggings ----
        if (l) {
            MobEffectInstance cur = sp.getEffect(MobEffects.SPEED);
            if (cur == null || (cur.getAmplifier() == 0 && cur.getDuration() < 40 && !cur.isInfiniteDuration())) {
                sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, false, false, true));
            }
            int cd = ZuckerwarsConfig.chromaticSprintCooldownTicks();
            if (s.sprintActive) {
                s.sprintTicks--;
                if (s.sprintTicks <= 0 || !legs(sp)) {
                    s.sprintActive = false;
                    s.sprintCooldown = cd;
                    if (sp.hasEffect(ModEffects.M0N5T3R_RUSH)) sp.removeEffect(ModEffects.M0N5T3R_RUSH);
                }
            } else if (s.sprintCooldown > 0) {
                s.sprintCooldown--;
            }
        } else {
            if (s.sprintActive) {
                s.sprintActive = false;
                s.sprintCooldown = ZuckerwarsConfig.chromaticSprintCooldownTicks();
                if (sp.hasEffect(ModEffects.M0N5T3R_RUSH)) sp.removeEffect(ModEffects.M0N5T3R_RUSH);
            } else if (s.sprintCooldown > 0) {
                s.sprintCooldown--;
            }
        }

        // ---- boots ----
        if (!b) s.flying = false;
        boolean onDeck = b && AirshipDeckPhysics.blocksRocketBoots(sp);
        if (onDeck) disableBootsOnDeck(sp, s);
        boolean creative = sp.isCreative() || sp.isSpectator();
        if (s.boostCooldown > 0) s.boostCooldown--;
        long now = sp.level().getGameTime();
        boolean wantBoost = s.boostHeld && now - s.boostHeldAt <= 10;
        boolean boosting = false;
        if (b && !onDeck && s.flying && wantBoost && s.boostCooldown <= 0 && s.boostTicks < ZuckerwarsConfig.chromaticBoostTicks()) {
            if (creative || s.boostFuelTicks > 0 || countRedstone(sp) > 0) {
                if (!creative && s.boostFuelTicks == 0) consumeRedstone(sp);
                if (!creative) {
                    s.boostFuelTicks++;
                    if (s.boostFuelTicks >= ZuckerwarsConfig.chromaticRedstoneIntervalTicks()) s.boostFuelTicks = 0;
                }
                boosting = true;
                s.boostTicks++;
                if (s.boostTicks >= ZuckerwarsConfig.chromaticBoostTicks()) {
                    s.boostCooldown = ZuckerwarsConfig.chromaticBoostCooldownTicks();
                    s.boostTicks = 0;
                }
            }
        }
        if (!boosting && s.boosting) {
            // boost released: cooldown only if it ran the full duration (handled above); partial boost keeps remaining time
        }
        s.boosting = boosting;

        if (b && s.flying && !sp.isSpectator()) {
            double max = (boosting ? ZuckerwarsConfig.chromaticBoostSpeedBps() : ZuckerwarsConfig.chromaticFlightSpeedBps()) / 20.0;
            Vec3 look = sp.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z);
            if (flat.lengthSqr() < 1e-6) flat = new Vec3(0, 0, 1);
            flat = flat.normalize();
            // In Minecraft right-handed coords (+X East, +Y Up, +Z South): up x forward = (flat.z, 0, -flat.x) = player's LEFT.
            Vec3 leftVec = new Vec3(flat.z, 0, -flat.x);
            Vec3 wish = Vec3.ZERO;
            if (s.fwd) wish = wish.add(look.x, look.y, look.z);
            if (s.back) wish = wish.add(-flat.x, 0, -flat.z);
            if (s.left) wish = wish.add(leftVec.x, 0, leftVec.z);
            if (s.right) wish = wish.add(-leftVec.x, 0, -leftVec.z);
            if (s.up) wish = wish.add(0, 1, 0);
            if (s.down) wish = wish.add(0, -1, 0);
            Vec3 target = wish.lengthSqr() < 1e-6 ? Vec3.ZERO : wish.normalize().scale(max);
            Vec3 v = sp.getDeltaMovement();
            Vec3 nv = v.add(target.subtract(v).scale(0.35));
            if (nv.length() > max) nv = nv.normalize().scale(max);
            sp.setDeltaMovement(nv);
            sp.hurtMarked = true;
            sp.fallDistance = 0;
            AirshipDeckPhysics.resetAboveGroundTicks(sp);
            if (sp.onGround() && !s.up && wish.lengthSqr() < 1e-6 && !boosting) {
                // landed and idle: stay in flight mode but don't fight gravity visually
            }
        }
        if (b && s.flying) AirshipDeckPhysics.resetAboveGroundTicks(sp);

        s.sinceSend++;
        boolean full = fullSet(sp);
        if (boosting != s.lastSentBoost || s.flying != s.lastSentFly || full != s.lastSentFull || s.sinceSend >= 20) {
            try { PacketDistributor.sendToPlayersTrackingEntityAndSelf(sp, new ChromaticPayloads.State(sp.getId(), s.flying, boosting, full)); } catch (Throwable ignored) {}
            s.lastSentBoost = boosting; s.lastSentFly = s.flying; s.lastSentFull = full; s.sinceSend = 0;
        }
        if (!b && !l && !h && !s.flying) STATES.remove(sp.getUUID());
    }

    static void clearSwim(ServerPlayer sp) {
        AttributeInstance mv = sp.getAttribute(Attributes.MOVEMENT_SPEED);
        if (mv != null && mv.getModifier(SWIM_ID) != null) mv.removeModifier(SWIM_ID);
    }
}
