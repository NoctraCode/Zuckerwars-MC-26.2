package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.world.portal.BossPortalManager;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Game-bus hooks for the Grand Admiral: breadcrumbs, logout/login, music listener resets, tuning reload, portal tick, armor penetration. */
public final class AdmiralEvents {
    public static void register(IEventBus gameBus) {
        AdmiralChase.bootstrap();
        BossPortalManager.bootstrap();
        gameBus.addListener(AdmiralEvents::onServerTick);
        gameBus.addListener(AdmiralEvents::onDimensionChange);
        gameBus.addListener(AdmiralEvents::onRespawn);
        gameBus.addListener(AdmiralEvents::onLogin);
        gameBus.addListener(AdmiralEvents::onLogout);
        gameBus.addListener(AdmiralEvents::onDeath);
        gameBus.addListener(AdmiralEvents::onStopping);
        gameBus.addListener(AdmiralEvents::onReloadListeners);
        gameBus.addListener(AdmiralEvents::onBreak);
        gameBus.addListener(AdmiralDamage::onIncomingDamage);
        gameBus.addListener(AdmiralEvents::onTruceDamage);
        gameBus.addListener(AdmiralEvents::onTruceTarget);
        EndArrival.register(gameBus);
        EggArrivals.register(gameBus);
    }

    static void onServerTick(ServerTickEvent.Post e) {
        BossTrailManager.get(e.getServer()).tick(e.getServer());
        BossPortalManager.get(e.getServer()).tick(e.getServer());
    }

    static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        BossTrailManager.get(p.level().getServer()).onDimensionChange(p, e.getFrom(), e.getTo());
        BossMusicController.forgetListener(p.getUUID());
    }

    static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        BossTrailManager.get(p.level().getServer()).mark(p, Breadcrumb.Type.RESPAWN);
        BossMusicController.forgetListener(p.getUUID());
        for (ZuckerborgGrandAdmiral boss : ZuckerborgGrandAdmiral.LIVE.values()) boss.onPlayerRespawn(p);
    }

    static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        BossTrailManager.get(p.level().getServer()).mark(p, Breadcrumb.Type.LOGIN);
        BossMusicController.forgetListener(p.getUUID());
        for (ZuckerborgGrandAdmiral boss : ZuckerborgGrandAdmiral.LIVE.values()) boss.onPlayerLogin(p);
    }

    static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        BossTrailManager.get(p.level().getServer()).mark(p, Breadcrumb.Type.LOGOUT);
        BossMusicController.forgetListener(p.getUUID());
        for (ZuckerborgGrandAdmiral boss : ZuckerborgGrandAdmiral.LIVE.values()) boss.onPlayerLogout(p.getUUID());
    }

    static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) BossTrailManager.get(p.level().getServer()).mark(p, Breadcrumb.Type.DEATH);
    }

    static void onStopping(ServerStoppingEvent e) {
        BossMusicController.clearAll();
        ZuckerborgGrandAdmiral.LIVE.clear();
    }

    static void onReloadListeners(AddServerReloadListenersEvent e) {
        e.addListener(AdmiralTuning.LISTENER_ID, new AdmiralTuning.Loader());
    }

    /** Active portal frames/interiors cannot be broken by players (the lapis never drops). */
    static void onBreak(BreakBlockEvent e) {
        if (e.getLevel() instanceof ServerLevel sl && BossPortalManager.get(sl.getServer()).owns(sl, e.getPos())) e.setCanceled(true);
    }

    static boolean truce(net.minecraft.world.entity.Entity a, net.minecraft.world.entity.Entity b) {
        return (a instanceof ZuckerborgGrandAdmiral boss && b instanceof net.minecraft.world.entity.monster.EnderMan && boss.endermanTruce())
            || (b instanceof ZuckerborgGrandAdmiral boss2 && a instanceof net.minecraft.world.entity.monster.EnderMan && boss2.endermanTruce());
    }

    /** update3: during the End-arrival truce he does not hurt (and so never angers) endermen, and they do not hurt him. */
    static void onTruceDamage(LivingIncomingDamageEvent e) {
        if (truce(e.getSource().getEntity(), e.getEntity())) e.setCanceled(true);
    }

    /** update3: neither side may target the other during the truce. */
    static void onTruceTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() != null && truce(e.getEntity(), e.getNewAboutToBeSetTarget())) e.setCanceled(true);
    }

    private AdmiralEvents() {}
}
