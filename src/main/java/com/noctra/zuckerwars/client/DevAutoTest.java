package com.noctra.zuckerwars.client;

import java.io.File;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.client.vfx.IrisCompat;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.entity.boss.grandadmiral.EggArrivals;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgGrandAdmiral;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * DEV ONLY, enabled solely by -Dzuckerwars.devAutoTest=true (never in a normal launch). On joining a singleplayer world it spawns a
 * passive Grand Admiral in front of the player, fires every VfxKind in turn, plays egg cube cutscenes, takes screenshots, optionally
 * toggles the Iris shader pack through Iris's public config API (-Dzuckerwars.devAutoTest.toggle=true: off -> on -> off), logs
 * markers and quits. Used for headless client verification on the build box.
 */
final class DevAutoTest {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean TOGGLE = Boolean.getBoolean("zuckerwars.devAutoTest.toggle");
    /** update4: -Dzuckerwars.devAutoTest.scu=true (env ZW_SCU) builds a 5-layer emerald SCU Beacon and screenshots its beam, pack off / on, near / far. */
    private static final boolean SCU = Boolean.getBoolean("zuckerwars.devAutoTest.scu");
    private static net.minecraft.core.BlockPos scuPos;
    /** update5: -Dzuckerwars.devAutoTest.scu5=true (env ZW_SCU5): beacon model, beam pulses, EMP sparks, sky portal opening / stable, SCU island, pack off / on. */
    private static final boolean SCU5 = Boolean.getBoolean("zuckerwars.devAutoTest.scu5");
    private static int empBoss = -1;
    private static boolean wantFly;
    private static int t = -1;
    private static int kind;
    private static int bossId = -1;

    static void install() {
        LOGGER.info("[Zuckerwars devAutoTest] enabled (toggle={}, scu={}, scu5={}, u6={}, u6mp={})", TOGGLE, SCU, SCU5, U6, U6MP);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> { try { tick(); } catch (Throwable x) { LOGGER.error("[Zuckerwars devAutoTest] tick failed", x); } });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Init.Post e) -> {
            if (Minecraft.getInstance().level != null) return;
            var scr = e.getScreen();
            LOGGER.info("[Zuckerwars devAutoTest] pre-world screen: {}", scr.getClass().getSimpleName());
            if (scr instanceof net.minecraft.client.gui.screens.ConfirmScreen || scr instanceof net.minecraft.client.gui.screens.BackupConfirmScreen) {
                for (var w : scr.children()) {
                    if (w instanceof net.minecraft.client.gui.components.Button btn) {
                        String msg = btn.getMessage().getString();
                        if (msg.contains("know") || msg.contains("Proceed") || msg.contains("Yes") || msg.contains("Load")) {
                            LOGGER.info("[Zuckerwars devAutoTest] auto-clicking {}: {}", scr.getClass().getSimpleName(), msg);
                            btn.onPress(null);
                            break;
                        }
                    }
                }
            }
        });
    }

    private static void cmd(IntegratedServer s, String c) {
        s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer srv = mc.getSingleplayerServer();
        if (U6MP && mc.level != null && mc.player != null) { t++; tickU6Mp(mc); return; }

        if (mc.level == null || mc.player == null || srv == null) return;
        t++;
        if (U19) { tickU19(mc, srv); return; }
        if (U17) { tickU17(mc, srv); return; }
        if (U16) { tickU16(mc, srv); return; }
        if (U15) { tickU15(mc, srv); return; }
        if (U14) { tickU14(mc, srv); return; }
        if (U13) { tickU13(mc, srv); return; }
        if (U12) { tickU12(mc, srv); return; }
        if (U11C) { tickU11C(mc, srv); return; }
        if (U11) { tickU11(mc, srv); return; }
        if (U10) { tickU10(mc, srv); return; }
        if (U9) { tickU9(mc, srv); return; }
        if (U8FIX) { tickU8Fix(mc, srv); return; }
        if (U8) { tickU8(mc, srv); return; }
        if (U7) { tickU7(mc, srv); return; }
        if (U6) { tickU6(mc, srv); return; }
        if (SCU5) { tickScu5(mc, srv); return; }
        if (SCU) { tickScu(mc, srv); return; }
        if (t == 40) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "tp @a ~ ~ ~ 0 15");
        }
        if (t == 60) srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            ServerLevel sl = p.level();
            Vec3 at = ground(sl, p.position().add(0, 0, 11));
            ZuckerborgGrandAdmiral b = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (b != null) {
                b.snapTo(at.x, at.y, at.z, 180f, 0);
                b.setNoAi(true);
                sl.addFreshEntity(b);
                bossId = b.getId();
            }
            LOGGER.info("[Zuckerwars devAutoTest] spawned Grand Admiral at {}", at);
        });
        if (t >= 80 && t % 12 == 0) srv.execute(() -> {
            if (srv.getPlayerList().getPlayers().isEmpty()) return;
            ServerLevel sl = srv.getPlayerList().getPlayers().get(0).level();
            var b = bossId >= 0 ? sl.getEntity(bossId) : null;
            if (b == null) return;
            VfxKind k = VfxKind.values()[kind++ % VfxKind.values().length];
            Vec3 c = b.position().add(0, 2.2, 0);
            BossVfx.send(sl, k, b.getId(), c, new Vec3(0, 0, -6), 3, 20, k == VfxKind.SHOCKWAVE ? 6f : 2f);
        });
        if (t == 90 || t == 430 || t == 830) srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            ServerLevel sl = p.level();
            Vec3 g = ground(sl, p.position().add(-7, 0, 14));
            ZuckerborgCube cube = ZuckerborgCube.createForEgg(sl, g);
            if (sl.addFreshEntity(cube)) EggArrivals.get(srv).track(sl, cube, 180f, cube.cutsceneTicks());
            LOGGER.info("[Zuckerwars devAutoTest] egg cube cutscene at {}", g);
        });
        if (TOGGLE && t == 400) setShaders(true);
        if (TOGGLE && t == 800) setShaders(false);
        if (t % 50 == 0) LOGGER.info("[Zuckerwars devAutoTest] t={} mode={} packActive={} irisBound={} customSubmits pack={} plain={}", t, VfxRenderTypes.mode(), IrisCompat.shaderPackActive(), IrisCompat.bound(), VfxRenderTypes.packSubmits, VfxRenderTypes.plainSubmits);
        if (t == 260 || t == 330 || t == 640 || t == 720 || t == 1040 || t == 1120) {
            String name = "zw_t" + t + "_" + VfxRenderTypes.mode() + (IrisCompat.shaderPackActive() ? "_pack" : "_nopack") + ".png";
            Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] screenshot {}: {}", name, msg.getString()));
        }
        if (t == (TOGGLE ? 1180 : 420)) {
            LOGGER.info("[Zuckerwars devAutoTest] done, quitting");
            mc.stop();
        }
    }

    private static void tickScu(Minecraft mc, IntegratedServer srv) {
        if (t == 40) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule advance_time false");
        }
        if (t == 60) srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            ServerLevel sl = p.level();
            Vec3 g = ground(sl, p.position().add(0, 0, 24));
            int x = (int) Math.floor(g.x), y = (int) g.y + 5, z = (int) Math.floor(g.z);
            scuPos = new net.minecraft.core.BlockPos(x, y, z);
            var src = srv.createCommandSourceStack().withSuppressedOutput();
            var cmds = srv.getCommands();
            cmds.performPrefixedCommand(src, "fill " + (x - 7) + " " + (y - 5) + " " + (z - 7) + " " + (x + 7) + " " + (y + 30) + " " + (z + 7) + " air");
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (x - n) + " " + (y - n) + " " + (z - n) + " " + (x + n) + " " + (y - n) + " " + (z + n) + " emerald_block");
            cmds.performPrefixedCommand(src, "setblock " + x + " " + y + " " + z + " zuckerwars:scu_beacon");
            cmds.performPrefixedCommand(src, "tp @a " + (x + 0.5) + " " + (y + 1) + " " + (z - 26.5) + " 0 -28");
            LOGGER.info("[Zuckerwars devAutoTest] SCU Beacon placed at {} on a 5-layer emerald pyramid", scuPos);
        });
        if (t == 200) srv.execute(() -> {
            if (scuPos != null && srv.getPlayerList().getPlayers().get(0).level().getBlockEntity(scuPos) instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity be)
                LOGGER.info("[Zuckerwars devAutoTest] SCU state layers={} tier={} beam={} active={}", be.layers(), be.tier(), be.beam(), be.active());
        });
        if (t == 330) setShaders(true);
        if (t == 620 && scuPos != null) cmd(srv, "tp @a " + (scuPos.getX() + 0.5) + " " + (scuPos.getY() + 40) + " " + (scuPos.getZ() - 300.5) + " 0 -8");
        if (t == 860) setShaders(false);
        if (t % 50 == 0) LOGGER.info("[Zuckerwars devAutoTest] t={} mode={} packActive={} irisBound={} scuBeams={} scuSubmitted={} customSubmits pack={} plain={}", t, VfxRenderTypes.mode(), IrisCompat.shaderPackActive(), IrisCompat.bound(), com.noctra.zuckerwars.client.scu.ScuBeamClient.count(), com.noctra.zuckerwars.client.scu.ScuBeamClient.submitted, VfxRenderTypes.packSubmits, VfxRenderTypes.plainSubmits);
        if (t == 260 || t == 560 || t == 820 || t == 1060) {
            String name = "zw_scu_t" + t + (t >= 820 ? "_far" : "_near") + (IrisCompat.shaderPackActive() ? "_pack" : "_nopack") + ".png";
            Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] screenshot {}: {}", name, msg.getString()));
        }
        if (t == 1120) {
            LOGGER.info("[Zuckerwars devAutoTest] SCU done (beams={} submitted={}), quitting", com.noctra.zuckerwars.client.scu.ScuBeamClient.count(), com.noctra.zuckerwars.client.scu.ScuBeamClient.submitted);
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String what) {
        String name = "zw5_t" + t + "_" + what + (IrisCompat.shaderPackActive() ? "_pack" : "_nopack") + ".png";
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] screenshot {}: {}", name, msg.getString()));
    }

    private static void zapBoss(IntegratedServer srv) {
        srv.execute(() -> {
            if (srv.getPlayerList().getPlayers().isEmpty()) return;
            ServerLevel sl = srv.overworld();
            if (empBoss >= 0 && sl.getEntity(empBoss) instanceof net.minecraft.world.entity.LivingEntity le) com.noctra.zuckerwars.effect.Emp.zap(sl, le, 0);
        });
    }

    private static void fly(IntegratedServer srv, boolean on) {
        srv.execute(() -> {
            for (ServerPlayer p : srv.getPlayerList().getPlayers()) { p.getAbilities().mayfly = true; p.getAbilities().flying = on; p.onUpdateAbilities(); }
        });
        wantFly = on; // enforced on the client every tick (movement is client-authoritative; a gamemode change resets flying)
    }

    private static void tickScu5(Minecraft mc, IntegratedServer srv) {
        if (mc.player != null && mc.player.getAbilities().flying != wantFly && (!wantFly || mc.player.getAbilities().mayfly)) {
            mc.player.getAbilities().flying = wantFly;
            mc.player.onUpdateAbilities();
        }
        if (t == 30) setShaders(false);
        if (t == 40) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule advance_time false");
        }
        if (t == 45) fly(srv, true);
        if (t == 60) srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            ServerLevel sl = p.level();
            Vec3 g = ground(sl, p.position().add(0, 0, 24));
            int x = (int) Math.floor(g.x), y = (int) g.y + 22, z = (int) Math.floor(g.z); // floating pyramid above the tree tops
            scuPos = new net.minecraft.core.BlockPos(x, y, z);
            var src = srv.createCommandSourceStack().withSuppressedOutput();
            var cmds = srv.getCommands();
            cmds.performPrefixedCommand(src, "fill " + (x - 7) + " " + (y - 5) + " " + (z - 7) + " " + (x + 7) + " " + (y + 30) + " " + (z + 7) + " air");
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (x - n) + " " + (y - n) + " " + (z - n) + " " + (x + n) + " " + (y - n) + " " + (z + n) + " emerald_block");
            cmds.performPrefixedCommand(src, "setblock " + x + " " + y + " " + z + " zuckerwars:scu_beacon");
            cmds.performPrefixedCommand(src, "tp @a " + (x + 0.5) + " " + (y + 3) + " " + (z - 22.5) + " 0 -12");
            LOGGER.info("[Zuckerwars devAutoTest] SCU5 beacon placed at {}", scuPos);
        });
        if (t == 110) shot(mc, "beam_pulses");
        if (t == 130 && scuPos != null) cmd(srv, "tp @a " + (scuPos.getX() - 2.5) + " " + (scuPos.getY() + 1.2) + " " + (scuPos.getZ() - 3.5) + " -35 28");
        if (t == 190) shot(mc, "beacon_model");
        if (t == 200 && scuPos != null) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            if (sl.getBlockEntity(scuPos) instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity be)
                LOGGER.info("[Zuckerwars devAutoTest] SCU5 state layers={} tier={} beam={} active={}", be.layers(), be.tier(), be.beam(), be.active());
            Vec3 a = ground(sl, new Vec3(scuPos.getX() + 0.5, 0, scuPos.getZ() - 40.5));
            ZuckerborgGrandAdmiral b = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (b != null) {
                b.snapTo(a.x, a.y, a.z, 180f, 0);
                b.setNoAi(true);
                sl.addFreshEntity(b);
                empBoss = b.getId();
            }
            srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "tp @a " + a.x + " " + (a.y + 1.2) + " " + (a.z - 6) + " 0 0");
            LOGGER.info("[Zuckerwars devAutoTest] SCU5 EMP Admiral at {}", a);
        });
        if (t == 240 || t == 262) zapBoss(srv);
        if (t == 245) shot(mc, "emp");
        if (t == 300 && scuPos != null) srv.execute(() -> {
            var r = com.noctra.zuckerwars.world.scu.ScuPortals.open(srv.overworld(), scuPos);
            LOGGER.info("[Zuckerwars devAutoTest] SCU5 portal open -> {}", r);
            srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "tp @a " + (scuPos.getX() + 0.5) + " " + (scuPos.getY() + 2) + " " + (scuPos.getZ() - 70.5) + " 0 -50");
        });
        if (t == 400) shot(mc, "portal_opening");
        if (t == 470) setShaders(true);
        if (t == 640) shot(mc, "portal_stable");
        if (t == 650 && scuPos != null) cmd(srv, "tp @a " + (scuPos.getX() + 0.5) + " " + (scuPos.getY() + 60) + " " + (scuPos.getZ() - 420.5) + " 0 -12");
        if (t == 720) shot(mc, "portal_far");
        if (t == 730 && scuPos != null) cmd(srv, "tp @a " + (scuPos.getX() - 2.5) + " " + (scuPos.getY() + 1.2) + " " + (scuPos.getZ() - 3.5) + " -35 28");
        if (t == 780) shot(mc, "beacon_model");
        if (t == 790) srv.execute(() -> {
            if (empBoss >= 0 && srv.overworld().getEntity(empBoss) instanceof net.minecraft.world.entity.Entity b)
                srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "tp @a " + b.getX() + " " + (b.getY() + 1.2) + " " + (b.getZ() - 6) + " 0 0");
        });
        if (t == 830 || t == 852) zapBoss(srv);
        if (t == 833 || t == 838) shot(mc, "emp");
        if (t == 875) fly(srv, false);
        if (t >= 880 && t <= 960 && t % 10 == 0 && scuPos != null) srv.execute(() -> {
            var ps = com.noctra.zuckerwars.world.scu.ScuPortals.get(srv).portalAt(srv.overworld(), scuPos);
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            if (ps != null) LOGGER.info("[Zuckerwars devAutoTest] SCU5 drop t={} dim={} y={} yo={} flying={} stable={} crosses={} pending={} gameTime={} openedAt={}", t, p.level().dimension().identifier(), p.getY(), p.yo, p.getAbilities().flying,
                ps.stable(srv.overworld().getGameTime()), com.noctra.zuckerwars.world.scu.ScuPortals.crosses(ps, p.position(), p.position(), p.getBbHeight()), com.noctra.zuckerwars.world.scu.ScuPortals.pending(p), srv.overworld().getGameTime(), ps.openedAt());
        });
        if (t == 880 && scuPos != null) srv.execute(() -> {
            var ps = com.noctra.zuckerwars.world.scu.ScuPortals.get(srv).portalAt(srv.overworld(), scuPos);
            if (ps == null) { LOGGER.error("[Zuckerwars devAutoTest] SCU5 no portal"); return; }
            Vec3 c = ps.centre();
            srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "tp @a " + c.x + " " + (c.y + 2.5) + " " + c.z + " 0 60");
            LOGGER.info("[Zuckerwars devAutoTest] SCU5 dropping the player through the portal at {}", c);
        });
        if (t == 920) shot(mc, "glitch");
        if (t == 1040) {
            LOGGER.info("[Zuckerwars devAutoTest] SCU5 player now in {} at {} (toScu={})", mc.level.dimension().identifier(), mc.player.blockPosition(), com.noctra.zuckerwars.world.scu.ScuPortals.toScu);
            cmd(srv, "execute as @a at @s run tp @s ~ ~ ~ 0 10");
            fly(srv, true);
        }
        if (t == 1140) shot(mc, "island_arrival");
        if (t == 1150) cmd(srv, "execute in zuckerwars:scu run tp @a " + (scuPos == null ? 0 : scuPos.getX() + 0.5) + " 300 " + (scuPos == null ? 0 : scuPos.getZ() - 330.5) + " 0 22");
        if (t == 1300) shot(mc, "island_overview");
        if (t == 1310) cmd(srv, "execute in zuckerwars:scu run tp @a " + (scuPos == null ? 0 : scuPos.getX() + 0.5) + " 213 " + (scuPos == null ? 0 : scuPos.getZ() - 12.5) + " 0 5");
        if (t == 1380) shot(mc, "return_ring");
        if (t == 1390) setShaders(false);
        if (t == 1470) shot(mc, "return_ring");
        if (t == 1480) cmd(srv, "execute in zuckerwars:scu run tp @a " + (scuPos == null ? 0 : scuPos.getX() + 0.5) + " 300 " + (scuPos == null ? 0 : scuPos.getZ() - 330.5) + " 0 22");
        if (t == 1560) shot(mc, "island_overview");
        if (t == 1565) cmd(srv, "execute in zuckerwars:scu run tp @a " + (scuPos == null ? 0 : scuPos.getX() + 0.5) + " 213.6 " + ((scuPos == null ? 0 : scuPos.getZ() + 0.5) - 12) + " 0 0"); // step away: arms the return ring
        if (t == 1580) cmd(srv, "execute in zuckerwars:scu run tp @a " + (scuPos == null ? 0 : scuPos.getX() + 0.5) + " 213.6 " + (scuPos == null ? 0 : scuPos.getZ() + 0.5) + " 0 0"); // through the ring
        if (t == 1600) shot(mc, "return_glitch");
        if (t == 1660) LOGGER.info("[Zuckerwars devAutoTest] SCU5 after the return ring: {} at {} (back={})", mc.level.dimension().identifier(), mc.player.blockPosition(), com.noctra.zuckerwars.world.scu.ScuPortals.back);
        if (t == 1665) cmd(srv, "execute in zuckerwars:scu run tp @a " + (scuPos == null ? 0 : scuPos.getX() + 0.5) + " 120 " + ((scuPos == null ? 0 : scuPos.getZ() + 0.5) + 400) + " 0 0");
        if (t == 1675) fly(srv, false);
        if (t == 1680) cmd(srv, "execute as @a at @s run tp @s ~ -3 ~");
        if (t == 1720) LOGGER.info("[Zuckerwars devAutoTest] SCU5 after void drop: {} at {} (drops={})", mc.level.dimension().identifier(), mc.player.blockPosition(), com.noctra.zuckerwars.world.scu.ScuPortals.drops);
        if (t % 50 == 0) LOGGER.info("[Zuckerwars devAutoTest] t={} mode={} packActive={} irisBound={} scuBeams={} portals sky={} ret={} portalSubmitted={} customSubmits pack={} plain={}", t, VfxRenderTypes.mode(), IrisCompat.shaderPackActive(), IrisCompat.bound(), com.noctra.zuckerwars.client.scu.ScuBeamClient.count(), com.noctra.zuckerwars.client.scu.ScuPortalClient.skyCount(), com.noctra.zuckerwars.client.scu.ScuPortalClient.returnCount(), com.noctra.zuckerwars.client.scu.ScuPortalClient.submitted, VfxRenderTypes.packSubmits, VfxRenderTypes.plainSubmits);
        if (t == 1740) {
            LOGGER.info("[Zuckerwars devAutoTest] SCU5 done (toScu={} back={} drops={} zaps={} glitch={}), quitting", com.noctra.zuckerwars.world.scu.ScuPortals.toScu, com.noctra.zuckerwars.world.scu.ScuPortals.back, com.noctra.zuckerwars.world.scu.ScuPortals.drops, com.noctra.zuckerwars.effect.Emp.zaps, com.noctra.zuckerwars.client.scu.ScuGlitchOverlay.shown);
            mc.stop();
        }
    }


    // ------------------------------------------------------------------ update6
    /** update6: -Dzuckerwars.devAutoTest.u6=true (env ZW_U6): satellite crash, dish waves / beam / flash / cube, M0N5T3R item + drink + run,
     *  SCU Beacon menu (EMP icon), SCU islands; pass 1 pack off, pass 2 pack on. */
    private static final boolean U6 = Boolean.getBoolean("zuckerwars.devAutoTest.u6");
    /** update6: -Dzuckerwars.devAutoTest.u6mp=true (env ZW_U6MP): on a dedicated server (RCON gives the can), drink M0N5T3R and sprint for 20 s. */
    private static final boolean U6MP = Boolean.getBoolean("zuckerwars.devAutoTest.u6mp");
    private static net.minecraft.core.BlockPos u6Site;
    private static Vec3 u6Home;
    private static double u6MaxBps;

    private static void shot6(Minecraft mc, String what) {
        String name = "zw6_t" + t + "_" + what + (IrisCompat.shaderPackActive() ? "_pack" : "_nopack") + ".png";
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] screenshot {}: {}", name, msg.getString()));
    }

    private static void keys(Minecraft mc, boolean up, boolean sprint, boolean use) {
        mc.options.keyUp.setDown(up);
        mc.options.keySprint.setDown(sprint);
        mc.options.keyUse.setDown(use);
        if (sprint && mc.player != null) mc.player.setSprinting(true);
    }

    private static void logSpeed(Minecraft mc, String tag) {
        if (mc.player == null) return;
        Vec3 v = mc.player.position().subtract(mc.player.xo, mc.player.yo, mc.player.zo);
        double bps = Math.hypot(v.x, v.z) * 20;
        u6MaxBps = Math.max(u6MaxBps, bps);
        LOGGER.info("[Zuckerwars devAutoTest] {} t={} speed={} b/s (max {}) rush={} step={} pos={}", tag, t, String.format("%.1f", bps), String.format("%.1f", u6MaxBps),
            mc.player.hasEffect(com.noctra.zuckerwars.registry.ModEffects.M0N5T3R_RUSH), String.format("%.2f", mc.player.maxUpStep()), mc.player.blockPosition());
    }

    private static void tickU6(Minecraft mc, IntegratedServer srv) {
        if (mc.player != null && mc.player.getAbilities().flying != wantFly && (!wantFly || mc.player.getAbilities().mayfly)) {
            mc.player.getAbilities().flying = wantFly;
            mc.player.onUpdateAbilities();
        }
        if (t == 30) setShaders(false);
        if (t == 40) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule advance_time false");
            u6Home = mc.player.position();
        }
        if (t == 45) fly(srv, true);
        if (t == 1300) setShaders(true);
        int b = t >= 1500 ? 1500 : 100;
        int pass = t >= 1500 ? 1 : 0;
        int s = t - b;
        if (s == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            Vec3 g = ground(sl, u6Home.add(pass * 120, 0, 60));
            int x = (int) Math.floor(g.x), y = (int) g.y, z = (int) Math.floor(g.z);
            u6Site = new net.minecraft.core.BlockPos(x, y, z);
            var src = srv.createCommandSourceStack().withSuppressedOutput();
            var cmds = srv.getCommands();
            cmds.performPrefixedCommand(src, "fill " + (x - 12) + " " + y + " " + (z - 12) + " " + (x + 12) + " " + (y + 20) + " " + (z + 12) + " air");
            cmds.performPrefixedCommand(src, "fill " + (x - 12) + " " + (y - 1) + " " + (z - 12) + " " + (x + 12) + " " + (y - 1) + " " + (z + 12) + " grass_block");
            cmds.performPrefixedCommand(src, "kill @e[type=item]");
            var sat = com.noctra.zuckerwars.entity.satellite.SatelliteCrash.launch(sl, u6Site, net.minecraft.core.Direction.NORTH, 100);
            // camera beside the fall path (perpendicular to the approach), looking at the upper part of the path
            Vec3 off = sat.visualOffset(0), land = Vec3.atBottomCenterOf(u6Site);
            Vec3 hd = new Vec3(off.x, 0, off.z).normalize(), side = new Vec3(-hd.z, 0, hd.x);
            Vec3 cam = land.add(side.scale(85)).add(hd.scale(25)).add(0, 12, 0), look = land.add(off.scale(0.4)).subtract(cam);
            float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
            cmds.performPrefixedCommand(src, "tp @a " + cam.x + " " + cam.y + " " + cam.z + " " + yaw + " " + pitch);
            LOGGER.info("[Zuckerwars devAutoTest] U6 pass {} satellite launched at {}", pass, u6Site);
        });
        if (s == 60) shot6(mc, "satellite_fall");
        if (s == 85) shot6(mc, "satellite_fall_low");
        if (s == 95 && u6Site != null) cmd(srv, "tp @a " + (u6Site.getX() + 0.5) + " " + (u6Site.getY() + 14) + " " + (u6Site.getZ() - 32.5) + " 0 20");
        if (s == 103) shot6(mc, "satellite_impact");
        if (s == 114) shot6(mc, "satellite_shatter");
        if (s == 160) shot6(mc, "satellite_wreck");
        if (s == 230 && u6Site != null) cmd(srv, "tp @a " + (u6Site.getX() + 3.5) + " " + (u6Site.getY() + 2.6) + " " + (u6Site.getZ() - 6.5) + " 25 -18");
        if (s == 285) shot6(mc, "dish_waves");
        if (s == 290 && u6Site != null) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            LOGGER.info("[Zuckerwars devAutoTest] U6 dish at site: {}", sl.getBlockState(u6Site));
            sl.setBlock(u6Site.east(), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        });
        if (s == 312) shot6(mc, "dish_rotate");
        if (s == 333) shot6(mc, "dish_flash");
        if (s == 380) shot6(mc, "dish_charge");
        if (s == 440) shot6(mc, "dish_beam_peak");
        if (s == 520) shot6(mc, "cube_intro");
        if (s == 600) {
            cmd(srv, "kill @e[type=zuckerwars:zuckerborg_grand_admiral]");
            cmd(srv, "kill @e[type=zuckerwars:zuckerborg_cube]");
            if (u6Site != null) cmd(srv, "setblock " + (u6Site.getX() + 1) + " " + u6Site.getY() + " " + u6Site.getZ() + " air");
            cmd(srv, "item replace entity @a hotbar.0 with zuckerwars:m0n5t3r");
            if (u6Site != null) {
                int x = u6Site.getX(), y = u6Site.getY(), z = u6Site.getZ();
                for (int z0 = z - 10; z0 < z + 330; z0 += 100) { // a straight runway so the rush can reach its top speed
                    cmd(srv, "fill " + (x - 3) + " " + y + " " + z0 + " " + (x + 3) + " " + (y + 12) + " " + (z0 + 99) + " air");
                    cmd(srv, "fill " + (x - 3) + " " + (y - 1) + " " + z0 + " " + (x + 3) + " " + (y - 1) + " " + (z0 + 99) + " grass_block");
                }
                cmd(srv, "tp @a " + (x + 0.5) + " " + y + " " + (z - 8.5) + " 0 5");
            }
            fly(srv, false);
        }
        if (s == 605 && mc.player != null) mc.player.getInventory().setSelectedSlot(0);
        if (s == 615 || s == 700 || s == 760) { cmd(srv, "kill @e[type=zuckerwars:zuckerborg_grand_admiral]"); cmd(srv, "kill @e[type=zuckerwars:zuckerborg_cube]"); }
        if (s == 625) shot6(mc, "m0n5t3r_item");
        if (s == 630) keys(mc, false, false, true);
        if (s == 672) keys(mc, false, false, false);
        if (s == 690) shot6(mc, "m0n5t3r_intro");
        if (s == 740) shot6(mc, "m0n5t3r_intro_late");
        if (s == 770) { if (u6Site != null) cmd(srv, "tp @a " + (u6Site.getX() + 0.5) + " " + u6Site.getY() + " " + (u6Site.getZ() - 8.5) + " 0 5"); keys(mc, true, true, false); }
        if (s == 950 || s == 1000) LOGGER.info("[Zuckerwars devAutoTest] U6 after effect clear: rush={} clientRush={}", mc.player.hasEffect(com.noctra.zuckerwars.registry.ModEffects.M0N5T3R_RUSH), com.noctra.zuckerwars.client.monster.MonsterClient.any());
        if (s > 770 && s <= 900) { keys(mc, true, true, false); if (s % 10 == 0) logSpeed(mc, "U6 run"); }
        if (s == 820) shot6(mc, "m0n5t3r_run");
        if (s == 840) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        if (s == 860) shot6(mc, "m0n5t3r_outline");
        if (s == 880) shot6(mc, "m0n5t3r_outline2");
        if (s == 900) { keys(mc, false, false, false); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); }
        if (s == 905) cmd(srv, "effect clear @a zuckerwars:m0n5t3r_rush");
        if (s == 912) shot6(mc, "m0n5t3r_exit");
        if (s == 930) srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            ServerLevel sl = srv.overworld();
            Vec3 g = ground(sl, p.position().add(0, 0, 8));
            int x = (int) Math.floor(g.x), y = (int) g.y + 6, z = (int) Math.floor(g.z);
            var src = srv.createCommandSourceStack().withSuppressedOutput();
            var cmds = srv.getCommands();
            cmds.performPrefixedCommand(src, "fill " + (x - 6) + " " + (y - 5) + " " + (z - 6) + " " + (x + 6) + " " + (y + 3) + " " + (z + 6) + " air");
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (x - n) + " " + (y - n) + " " + (z - n) + " " + (x + n) + " " + (y - n) + " " + (z + n) + " emerald_block");
            net.minecraft.core.BlockPos bp = new net.minecraft.core.BlockPos(x, y, z);
            cmds.performPrefixedCommand(src, "setblock " + x + " " + y + " " + z + " zuckerwars:scu_beacon");
            scuPos = bp;
        });
        if (s == 950 && scuPos != null) srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            if (srv.overworld().getBlockEntity(scuPos) instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity be) {
                if (!be.suppression()) be.trySwitchMode(new net.minecraft.world.SimpleContainer(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_INGOT, 4)));
                LOGGER.info("[Zuckerwars devAutoTest] U6 beacon layers={} tier={} suppression={}", be.layers(), be.tier(), be.suppression());
                p.openMenu(be);
            }
        });
        if (s == 990) shot6(mc, "beacon_menu");
        if (s == 1000 && mc.player != null) mc.player.closeContainer();
        if (s == 1010) { fly(srv, true); cmd(srv, "execute in zuckerwars:scu run tp @a 0.5 330 -380.5 0 24"); }
        if (s == 1150) shot6(mc, "scu_islands");
        if (s == 1160) cmd(srv, "execute in zuckerwars:scu run tp @a 300.5 260 300.5 135 18");
        if (s == 1260) shot6(mc, "scu_islands2");
        if (s == 1270 && u6Home != null) cmd(srv, "execute in minecraft:overworld run tp @a " + u6Home.x + " " + (u6Home.y + 2) + " " + u6Home.z + " 0 10");
        if (t % 50 == 0) LOGGER.info("[Zuckerwars devAutoTest] t={} mode={} packActive={} irisBound={} customSubmits pack={} plain={}", t, VfxRenderTypes.mode(), IrisCompat.shaderPackActive(), IrisCompat.bound(), VfxRenderTypes.packSubmits, VfxRenderTypes.plainSubmits);
        if (t == 2800) {
            LOGGER.info("[Zuckerwars devAutoTest] U6 done (max run speed {} b/s), quitting", String.format("%.1f", u6MaxBps));
            mc.stop();
        }
    }


    /** update7: -Dzuckerwars.devAutoTest.u7=true (env ZW_U7): propulsion wings + flames, throwable can, ZCU beacon + portal, Simulation islands, Z cubes, Zuckerborg mobs. */

    /** update8: -Dzuckerwars.devAutoTest.u8=true (env ZW_U8): captures all Update 8 screenshots with shaders off & on. */
    private static final boolean U8 = Boolean.getBoolean("zuckerwars.devAutoTest.u8");
    private static net.minecraft.core.BlockPos u8Site;

    private static void shot8(Minecraft mc, String what) {
        String name = "zw8_" + what + (IrisCompat.shaderPackActive() ? "_pack" : "_nopack") + ".png";
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] screenshot {}: {}", name, msg.getString()));
    }

    private static void logPropulsionShot(Minecraft mc, String what) {
        if (mc.player == null) return;
        float k = com.noctra.zuckerwars.client.propulsion.PropulsionClient.intensity(mc.player, 1f);
        float speedBps = (float) (mc.player.getDeltaMovement().length() * 20.0);
        float baseLen = (float) com.noctra.zuckerwars.config.ZuckerwarsClientConfig.propulsionFlameLength();
        float flameL = com.noctra.zuckerwars.client.vfx.VfxManager.propulsionFlameLength(baseLen, k, speedBps);
        boolean boosting = com.noctra.zuckerwars.client.propulsion.PropulsionClient.boosting(mc.player);
        LOGGER.info("[Zuckerwars devAutoTest] propulsion {} (pack={}): boosting={} k={} speed={} b/s baseLen={} flameL={}",
            what, IrisCompat.shaderPackActive(), boosting, String.format("%.3f", k), String.format("%.2f", speedBps), baseLen, String.format("%.2f", flameL));
    }

    private static boolean u8NightPackDone = false;
    private static int u8CamId = -1;

    private static void enableFlight(IntegratedServer srv) {
        srv.execute(() -> {
            var p = srv.getPlayerList().getPlayers().get(0);
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
    }

    private static void trackU8Cam(Minecraft mc, IntegratedServer srv, double ox, double oy, double oz, float yaw, float pitch) {
        if (mc.level == null || mc.player == null || u8CamId < 0) return;
        net.minecraft.world.entity.Entity found = mc.level.getEntity(u8CamId);
        if (found != null) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.setCameraEntity(found);
            double tx = mc.player.getX() + ox, ty = mc.player.getY() + oy, tz = mc.player.getZ() + oz;
            found.setPos(tx, ty, tz);
            found.setOldPosAndRot();
            found.setYRot(yaw);
            found.setXRot(pitch);
            found.setYHeadRot(yaw);
        }
        final int cid = u8CamId;
        srv.execute(() -> {
            var p = srv.getPlayerList().getPlayers().get(0);
            var e = srv.overworld().getEntity(cid);
            if (e != null) {
                e.setPos(p.getX() + ox, p.getY() + oy, p.getZ() + oz);
                e.setYRot(yaw);
                e.setXRot(pitch);
                e.setYHeadRot(yaw);
            }
        });
    }

    private static void tickU8(Minecraft mc, IntegratedServer srv) {
        if (t == 25) setShaders(false);
        if (t == 35) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule advance_time false");
            cmd(srv, "item replace entity @a weapon.mainhand with air");
        }
        if (t == 42) cmd(srv, "execute in minecraft:overworld run tp @a 0 125 0");
        if (t == 50) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            int x = 0, z = -18, y = 120;
            u8Site = new net.minecraft.core.BlockPos(x, y, z);
            // Clean any stale ZCU beacons / portals from earlier runs in this column so no old beam or portal interferes
            for (int sy = 50; sy <= 170; sy++) {
                var bp = new net.minecraft.core.BlockPos(x, sy, z);
                if (sl.getBlockState(bp).is(com.noctra.zuckerwars.registry.ModBlocks.ZCU_BEACON.get())) {
                    com.noctra.zuckerwars.world.zcu.ZcuPortals.onBeaconRemoved(sl, bp);
                    sl.removeBlock(bp, false);
                }
            }
            for (var p : com.noctra.zuckerwars.world.zcu.ZcuPortals.get(srv).portals()) {
                var bp = p.beaconPos();
                if (Math.hypot(bp.getX() - x, bp.getZ() - z) < com.noctra.zuckerwars.config.ZuckerwarsConfig.zcuPortalMinDistance()) {
                    com.noctra.zuckerwars.world.zcu.ZcuPortals.onBeaconRemoved(sl, bp);
                }
            }
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sl);
            var cmds = srv.getCommands();
            // Clear any leftover stacked platforms above y=120 (each slice 45*16*45 = 32400 < 32768)
            for (int dy = 0; dy < 64; dy += 16) {
                cmds.performPrefixedCommand(src, "fill " + (x - 22) + " " + (y + dy) + " " + (z - 22) + " " + (x + 22) + " " + (y + dy + 15) + " " + (z + 22) + " air");
            }
            cmds.performPrefixedCommand(src, "fill " + (x - 20) + " " + (y - 1) + " " + (z - 20) + " " + (x + 20) + " " + (y - 1) + " " + (z + 20) + " grass_block");
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (x - n) + " " + (y - n) + " " + (z - n) + " " + (x + n) + " " + (y - n) + " " + (z + n) + " emerald_block");
            cmds.performPrefixedCommand(src, "setblock " + x + " " + y + " " + z + " zuckerwars:zcu_beacon");
            cmds.performPrefixedCommand(src, "execute positioned " + x + " " + y + " " + z + " run kill @e[type=!player,distance=..48]");
        });
        // 1a. Close-up of ZCU Beacon "ZCU" text + black helix beam (before opening portal)
        if (t == 65) {
            srv.execute(() -> {
                ServerLevel sl = srv.overworld();
                if (sl.getBlockEntity(u8Site) instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity be) be.rescan(sl);
            });
            cmd(srv, "execute positioned " + u8Site.getX() + " " + u8Site.getY() + " " + u8Site.getZ() + " run kill @e[type=!player,distance=..48]");
            cmd(srv, "execute in minecraft:overworld run tp @a " + (u8Site.getX() + 0.5) + " " + u8Site.getY() + " " + (u8Site.getZ() + 2.6) + " 180 22");
        }
        if (t == 85) shot8(mc, "zcu_beacon_closeup");

        // 1b. Open 30-block-diameter ground-level digital galaxy black hole portal + black helix beam
        if (t == 88) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var r = com.noctra.zuckerwars.world.zcu.ZcuPortals.open(sl, u8Site);
            LOGGER.info("[Zuckerwars devAutoTest] U8 ZCU portal open -> {}", r);
        });
        if (t == 93) {
            enableFlight(srv);
            cmd(srv, "tp @a " + (u8Site.getX() + 0.5) + " " + (u8Site.getY() + 5.5) + " " + (u8Site.getZ() + 25.5) + " 180 -6");
        }
        if (t == 175) shot8(mc, "zcu_beacon_portal");
        if (t == 180) setShaders(true);
        if (t == 225) shot8(mc, "zcu_beacon_portal");
        if (t == 230) setShaders(false);

        // 2. Propulsion Device: idle (no jet engines) vs boosting (fold-out dual wing fighter-jet engines + elongated blue flames + smoke)
        if (t == 240) {
            cmd(srv, "item replace entity @a armor.chest with zuckerwars:zuckerborg_propulsion_device");
            cmd(srv, "tp @a " + (u8Site.getX() + 20.5) + " " + u8Site.getY() + " " + (u8Site.getZ() + 20.5) + " 180 5");
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        if (t == 255) shot8(mc, "propulsion_idle");
        if (t == 265) srv.execute(() -> {
            var p = srv.getPlayerList().getPlayers().get(0);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(u8Site.getX() + 0.5, u8Site.getY() + 85, u8Site.getZ() - 45.5);
            p.setYRot(0f);
            p.setXRot(-1f);
            p.startFallFlying();
            p.setDeltaMovement(0, 0, 1.85);
            p.hurtMarked = true;
        });
        // Hold boost through shaders-OFF full-boost shots (t = 266..364), refill (t = 365..414), then re-boost for shaders-ON full-boost shots (t = 415..474)
        if ((t >= 266 && t <= 364) || (t >= 415 && t <= 474)) mc.options.keyShift.setDown(true);
        else if (t == 365) mc.options.keyShift.setDown(false);
        // Keep player high and flying straight south (+Z) during the multi-angle boost showcase
        if (t >= 268 && t <= 474 && t % 4 == 0) srv.execute(() -> {
            var p = srv.getPlayerList().getPlayers().get(0);
            if (!p.isFallFlying()) p.startFallFlying();
            p.setYRot(0f);
            p.setXRot(-1f);
            if (p.getY() < u8Site.getY() + 45) {
                var v = p.getDeltaMovement();
                p.teleportTo(p.getX(), u8Site.getY() + 85, p.getZ());
                p.setDeltaMovement(v);
                p.hurtMarked = true;
            }
        });
        // Boost shaders-ON initial velocity when re-engaging at t = 415 so full speed (~40 b/s, k ~ 1.0) is reached well before t = 440
        if (t == 415) srv.execute(() -> {
            var p = srv.getPlayerList().getPlayers().get(0);
            if (!p.isFallFlying()) p.startFallFlying();
            p.setYRot(0f);
            p.setXRot(-1f);
            p.setDeltaMovement(0, 0, 1.95);
            p.hurtMarked = true;
        });
        // 2a. Behind view at full boost (shaders OFF, ~64 ticks into boost)
        if (t == 330) { logPropulsionShot(mc, "propulsion_boost"); shot8(mc, "propulsion_boost"); }
        // 2b. Spawn invisible tracking camera ArmorStand for close 3/4 rear & side views
        if (t == 331) srv.execute(() -> {
            var p = srv.getPlayerList().getPlayers().get(0);
            var sl = srv.overworld();
            var camEnt = new net.minecraft.world.entity.decoration.ArmorStand(sl, p.getX() - 3.4, p.getY() + 0.95, p.getZ() - 5.2);
            camEnt.setInvisible(true);
            camEnt.setNoGravity(true);
            sl.addFreshEntity(camEnt);
            u8CamId = camEnt.getId();
        });
        // Track player from close 3/4 rear angle (t = 333..347 OFF, t = 442..456 ON)
        if ((t >= 333 && t <= 347) || (t >= 442 && t <= 456)) {
            trackU8Cam(mc, srv, -3.4, 0.95, -5.2, -45f, 10f);
        }
        if (t == 345) { logPropulsionShot(mc, "propulsion_boost_34"); shot8(mc, "propulsion_boost_34"); }
        // Track player from close side profile showing player + full ~4-block blue flame + trailing smoke (t = 349..363 OFF, t = 458..472 ON)
        if ((t >= 349 && t <= 363) || (t >= 458 && t <= 472)) {
            trackU8Cam(mc, srv, -5.2, 0.5, -2.8, -90f, 4f);
        }
        if (t == 361) { logPropulsionShot(mc, "propulsion_boost_side"); shot8(mc, "propulsion_boost_side"); }
        // Restore player camera for shaders-ON behind shot
        if (t == 366) {
            if (mc.player != null) mc.setCameraEntity(mc.player);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            setShaders(true);
        }
        if (t == 438) { logPropulsionShot(mc, "propulsion_boost"); shot8(mc, "propulsion_boost"); }
        if (t == 454) { logPropulsionShot(mc, "propulsion_boost_34"); shot8(mc, "propulsion_boost_34"); }
        if (t == 470) { logPropulsionShot(mc, "propulsion_boost_side"); shot8(mc, "propulsion_boost_side"); }
        if (t == 476) {
            mc.options.keyShift.setDown(false);
            if (mc.player != null) mc.setCameraEntity(mc.player);
            srv.execute(() -> {
                if (u8CamId >= 0) {
                    var e = srv.overworld().getEntity(u8CamId);
                    if (e != null) e.discard();
                    u8CamId = -1;
                }
            });
            setShaders(false);
        }

        // 3. M0N5T3R chromatic aberration glitch outline around player (ring FX removed; wait past 5s intro so NO intro title/bands!)
        if (t == 490) {
            cmd(srv, "item replace entity @a armor.chest with air");
            cmd(srv, "tp @a " + (u8Site.getX() + 20.5) + " " + u8Site.getY() + " " + (u8Site.getZ() + 20.5) + " 180 8");
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            srv.execute(() -> com.noctra.zuckerwars.effect.MonsterRush.applyTo(srv.getPlayerList().getPlayers().get(0)));
        }
        // t=525 is 115 ticks (5.75s) after applyTo -> past the 5s intro, showing clean 3D RGB glitch outline around the player!
        if (t == 605) shot8(mc, "monster_glitch");
        if (t == 612) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            com.noctra.zuckerwars.client.scu.ScuGlitchOverlay.clear();
            srv.execute(() -> srv.getPlayerList().getPlayers().get(0).removeEffect(com.noctra.zuckerwars.registry.ModEffects.M0N5T3R_RUSH));
        }

        // 4. Upgraded Zuckerborg Mobs + Close-Up Turrets (well away from ZCU portal -> ZERO glitch bands!)
        if (t == 625) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            int bx = u8Site.getX() + 36, by = u8Site.getY(), bz = u8Site.getZ() + 36;
            var src = srv.createCommandSourceStack().withSuppressedOutput();
            var cmds = srv.getCommands();
            cmds.performPrefixedCommand(src, "fill " + (bx - 6) + " " + (by - 1) + " " + (bz - 12) + " " + (bx + 14) + " " + (by - 1) + " " + (bz + 12) + " grass_block");
            cmds.performPrefixedCommand(src, "fill " + (bx - 6) + " " + by + " " + (bz - 12) + " " + (bx + 14) + " " + (by + 10) + " " + (bz + 12) + " air");
            String[] mobs = {"zombie", "skeleton", "creeper", "enderman", "spider"};
            for (int i = 0; i < mobs.length; i++) {
                cmds.performPrefixedCommand(src, "summon zuckerwars:zuckerborg_" + mobs[i] + " " + (bx + i * 2.1) + " " + by + " " + bz + " {NoAI:1b,Rotation:[0f,0f]}");
            }
            cmds.performPrefixedCommand(src, "summon zuckerwars:zuckerborg_turret " + (bx + 1.5) + " " + by + " " + (bz - 8) + " {NoAI:1b,Rotation:[0f,0f]}");
            cmds.performPrefixedCommand(src, "summon zuckerwars:portable_ai_sentry_turret " + (bx + 4.8) + " " + by + " " + (bz - 8) + " {NoAI:1b,Rotation:[0f,0f]}");
            // Spawn a blue-lightning TurretLightningArrow right in front of the turret barrel so the lightning VFX is visible
            var arrow = new com.noctra.zuckerwars.entity.turret.TurretLightningArrow(com.noctra.zuckerwars.registry.ModEntities.TURRET_ARROW.get(), sl);
            arrow.setPos(bx + 3.15, by + 1.65, bz - 6.8);
            arrow.setNoGravity(true);
            arrow.setDeltaMovement(0, 0, 0.001);
            sl.addFreshEntity(arrow);
        });
        if (t == 635) {
            com.noctra.zuckerwars.client.scu.ScuGlitchOverlay.clear();
            cmd(srv, "tp @a " + (u8Site.getX() + 40.2) + " " + (u8Site.getY() + 0.6) + " " + (u8Site.getZ() + 42.2) + " 180 4");
        }
        if (t == 655) shot8(mc, "zborg_mobs");
        if (t == 665) {
            com.noctra.zuckerwars.client.scu.ScuGlitchOverlay.clear();
            cmd(srv, "tp @a " + (u8Site.getX() + 39.15) + " " + (u8Site.getY() + 0.8) + " " + (u8Site.getZ() + 32.6) + " 180 6");
        }
        if (t == 685) shot8(mc, "sentry_turret");

        // 5. Simulation dimension: animated block textures close-up, custom biomes, vivid space skybox (day & night + glitchy CA clouds), & Dungeons (Castle + Airship)
        if (t == 695) {
            enableFlight(srv);
            cmd(srv, "execute in zuckerwars:simulation run tp @a 40.5 140 40.5 0 -22");
        }
        if (t == 725) srv.execute(() -> {
            ServerLevel sim = srv.getLevel(com.noctra.zuckerwars.simulation.SimulationDimension.LEVEL);
            if (sim == null) return;
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sim);
            var cmds = srv.getCommands();
            cmds.performPrefixedCommand(src, "time set noon");
            // Solid viewing platform + close-up showcase wall of 8 animated Simulation circuit blocks
            cmds.performPrefixedCommand(src, "fill 36 138 39 45 138 47 zuckerwars:simulated_stone");
            cmds.performPrefixedCommand(src, "fill 36 139 39 45 144 45 air");
            String[] simBlocks = {"grass_block", "stone", "oak_planks", "oak_log", "diamond_ore", "deepslate_tiles", "iron_block", "sand"};
            for (int i = 0; i < simBlocks.length; i++) {
                cmds.performPrefixedCommand(src, "setblock " + (37 + i) + " 139 45 zuckerwars:simulated_" + simBlocks[i]);
                cmds.performPrefixedCommand(src, "setblock " + (37 + i) + " 140 45 zuckerwars:simulated_" + simBlocks[i]);
            }
            // Place a large Fortified Castle & Airship (with turrets & garrison) for clean dungeon shots
            com.noctra.zuckerwars.simulation.ZuckerborgDungeonGen.placeCastleVariant(sim, new net.minecraft.core.BlockPos(110, 130, 110), sim.getRandom(), 0);
            com.noctra.zuckerwars.simulation.ZuckerborgDungeonGen.placeAirshipVariant(sim, new net.minecraft.core.BlockPos(110, 188, 195), sim.getRandom(), 0);
            LOGGER.info("[Zuckerwars devAutoTest] U8 Simulation biome at (40,140,40): {}", sim.getBiome(new net.minecraft.core.BlockPos(40, 140, 40)).getRegisteredName());
        });
        // Close-up of animated Simulation block textures
        if (t == 745) {
            enableFlight(srv);
            cmd(srv, "execute in zuckerwars:simulation run tp @a 40.5 139.5 41.2 0 4");
        }
        if (t == 765) shot8(mc, "sim_blocks");

        // Day sky: brighter cosmic indigo + spiral galaxy + multi-lobed nebulas + glitchy CA clouds (wait for mod 40 in [2..8])
        if (t == 775) {
            enableFlight(srv);
            cmd(srv, "execute in zuckerwars:simulation run tp @a 40.5 145 40.5 0 -24");
        }
        if (t >= 795 && t <= 835 && mc.level != null && (mc.level.getGameTime() % 40L) == 4L) {
            shot8(mc, "sim_sky_day");
        }
        if (t == 846) {
            cmd(srv, "time set midnight");
            enableFlight(srv);
            cmd(srv, "execute in zuckerwars:simulation run tp @a 40.5 145 40.5 0 -24");
        }
        if (t == 870) shot8(mc, "sim_sky_night");
        if (t == 875) setShaders(true);
        // Wait generously for Iris shader reload + terrain load (t >= 975 && mc.level != null && !mc.isPaused()) so we NEVER capture "Loading terrain..."!
        if (t >= 955 && t <= 1000 && !u8NightPackDone && t >= 975 && mc.level != null && !mc.isPaused()) {
            u8NightPackDone = true;
            shot8(mc, "sim_sky_night");
        }
        if (t == 1005) setShaders(false);

        // 6. Zuckerborg Dungeons: Fortified Castle & Airship with Turrets clearly framed
        if (t == 1025) {
            cmd(srv, "time set noon");
            enableFlight(srv);
            cmd(srv, "execute in zuckerwars:simulation run tp @a 83.5 143 83.5 -45 10");
        }
        if (t == 1060) shot8(mc, "dungeon_castle");
        if (t == 1070) {
            enableFlight(srv);
            cmd(srv, "execute in zuckerwars:simulation run tp @a 76.5 186 165.5 -48.5 -3");
        }
        if (t == 1105) shot8(mc, "dungeon_airship");

        if (t == 1125) { LOGGER.info("[Zuckerwars devAutoTest] u8 done"); mc.stop(); }
    }

    private static final boolean U7 = Boolean.getBoolean("zuckerwars.devAutoTest.u7");
    private static net.minecraft.core.BlockPos u7Site;

    private static void shot7(Minecraft mc, String what) {
        String name = "zw7_t" + t + "_" + what + (IrisCompat.shaderPackActive() ? "_pack" : "_nopack") + ".png";
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] screenshot {}: {}", name, msg.getString()));
    }

    private static void tickU7(Minecraft mc, IntegratedServer srv) {
        if (t == 30) setShaders(false);
        if (t == 40) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule advance_time false");
            u6Home = mc.player.position();
        }
        if (t == 60) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            Vec3 g = ground(sl, u6Home.add(0, 0, 80));
            int x = (int) Math.floor(g.x), y = (int) g.y, z = (int) Math.floor(g.z);
            u7Site = new net.minecraft.core.BlockPos(x, y, z);
            var src = srv.createCommandSourceStack().withSuppressedOutput();
            var cmds = srv.getCommands();
            cmds.performPrefixedCommand(src, "fill " + (x - 14) + " " + y + " " + (z - 14) + " " + (x + 14) + " " + (y + 24) + " " + (z + 14) + " air");
            cmds.performPrefixedCommand(src, "fill " + (x - 14) + " " + (y - 1) + " " + (z - 14) + " " + (x + 14) + " " + (y - 1) + " " + (z + 14) + " grass_block");
        });
        // --- propulsion: wear device, glide, boost
        if (t == 90) {
            cmd(srv, "item replace entity @a armor.chest with zuckerwars:zuckerborg_propulsion_device");
            fly(srv, false);
        }
        if (t == 110) srv.execute(() -> { var p = srv.getPlayerList().getPlayers().get(0); p.teleportTo(u7Site.getX() + 0.5, u7Site.getY() + 40, u7Site.getZ() - 30.5); p.setDeltaMovement(0, 0, 1.2); });
        if (t == 114) srv.execute(() -> { var p = srv.getPlayerList().getPlayers().get(0); p.startFallFlying(); });
        if (t >= 116 && t <= 200) { mc.options.keyShift.setDown(true); }
        if (t == 140) { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); }
        if (t == 170) shot7(mc, "propulsion_back");
        if (t == 175) { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }
        if (t == 190) shot7(mc, "propulsion_front");
        if (t == 200) { mc.options.keyShift.setDown(false); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); }
        // --- throwable can in hand (bow pose)
        if (t == 215) {
            cmd(srv, "item replace entity @a armor.chest with air");
            cmd(srv, "item replace entity @a weapon.mainhand with zuckerwars:m0n5t3r_throwable");

        }
        if (t == 220) srv.execute(() -> { var p = srv.getPlayerList().getPlayers().get(0); p.teleportTo(u7Site.getX() + 0.5, u7Site.getY(), u7Site.getZ() + 0.5); p.setYRot(0); p.setXRot(0); });
        if (t >= 230 && t <= 262) mc.options.keyUse.setDown(true);
        if (t == 255) shot7(mc, "throwable_can_draw");
        if (t == 262) mc.options.keyUse.setDown(false);
        if (t == 270) shot7(mc, "throwable_can_flight");
        // --- ZCU beacon with pyramid + portal
        if (t == 290) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            int x = u7Site.getX(), y = u7Site.getY(), z = u7Site.getZ();
            var src = srv.createCommandSourceStack().withSuppressedOutput();
            var cmds = srv.getCommands();
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (x - n) + " " + (y - n) + " " + (z - n) + " " + (x + n) + " " + (y - n) + " " + (z + n) + " emerald_block");
            cmds.performPrefixedCommand(src, "fill " + (x - 14) + " " + y + " " + (z - 14) + " " + (x + 14) + " " + (y + 24) + " " + (z + 14) + " air");
            cmds.performPrefixedCommand(src, "setblock " + x + " " + y + " " + z + " zuckerwars:zcu_beacon");
        });
        if (t == 340) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var r = com.noctra.zuckerwars.world.zcu.ZcuPortals.open(sl, u7Site);
            LOGGER.info("[Zuckerwars devAutoTest] ZCU portal open -> {}", r);
        });
        if (t == 345) cmd(srv, "tp @a " + 0 + " 0 0");
        if (t == 350) cmd(srv, "tp @a " + (u7Site.getX() + 0.5) + " " + (u7Site.getY() + 1) + " " + (u7Site.getZ() + 26.5) + " 180 -32");
        if (t == 420) shot7(mc, "zcu_beacon_portal");
        if (t == 430) setShaders(true);
        if (t == 470) shot7(mc, "zcu_beacon_portal");
        if (t == 480) setShaders(false);
        // --- Simulation
        if (t == 500) cmd(srv, "execute in zuckerwars:simulation run tp @a 72 135 40 0 15");
        if (t == 520) srv.execute(() -> {
            ServerLevel sim = srv.getLevel(com.noctra.zuckerwars.simulation.SimulationDimension.LEVEL);
            if (sim == null) { LOGGER.warn("[Zuckerwars devAutoTest] no simulation level"); return; }
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sim);
            var cmds = srv.getCommands();
            String[] ms = {"zombie", "skeleton", "creeper", "spider", "enderman"};
            for (int i = 0; i < ms.length; i++) cmds.performPrefixedCommand(src, "summon zuckerwars:zuckerborg_" + ms[i] + " " + (64 + i * 4) + " " + sim.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 64 + i * 4, 54 + (i % 2) * 3) + " " + (54 + (i % 2) * 3) + " {NoAI:1b,Rotation:[180f,0f]}");
            cmds.performPrefixedCommand(src, "summon zuckerwars:simulation_z_cube 73 133 70");
            cmds.performPrefixedCommand(src, "time set midnight");
        });
        if (t == 540) srv.execute(() -> { var p = srv.getPlayerList().getPlayers().get(0); cmd(srv, "execute in zuckerwars:simulation run tp @a " + p.getX() + " " + p.getY() + " " + p.getZ() + " 0 8"); });
        if (t == 600) srv.execute(() -> {
            ServerLevel sim = srv.getLevel(com.noctra.zuckerwars.simulation.SimulationDimension.LEVEL);
            if (sim == null) return;
            int cubes = 0, zborg = 0, vanilla = 0;
            for (var e : sim.getAllEntities()) {
                if (e instanceof com.noctra.zuckerwars.simulation.SimulationZCube) cubes++;
                else if (e instanceof com.noctra.zuckerwars.entity.zborg.ZborgMob) zborg++;
                else if (e instanceof net.minecraft.world.entity.Mob) vanilla++;
            }
            LOGGER.info("[Zuckerwars devAutoTest] simulation entities: z_cubes={} zuckerborg={} vanilla_mobs={}", cubes, zborg, vanilla);
        });
        if (t == 640) shot7(mc, "simulation");
        if (t == 650) setShaders(true);
        if (t == 690) shot7(mc, "simulation");
        // --- disableZcuDimension = true while a player is in the Simulation: eviction + DISABLED portal opening (in-memory only, not saved)
        if (t == 700) srv.execute(() -> { com.noctra.zuckerwars.config.ZuckerwarsConfig.DISABLE_ZCU_DIMENSION.set(true); LOGGER.info("[Zuckerwars devAutoTest] disableZcuDimension -> true (player in {})", srv.getPlayerList().getPlayers().get(0).level().dimension().identifier()); });
        if (t == 740) srv.execute(() -> {
            var p = srv.getPlayerList().getPlayers().get(0);
            var r = com.noctra.zuckerwars.world.zcu.ZcuPortals.open(srv.overworld(), u7Site);
            LOGGER.info("[Zuckerwars devAutoTest] after disable: player in {} at {}, ZCU open -> {}", p.level().dimension().identifier(), p.blockPosition(), r);
        });
        if (t == 760) shot7(mc, "disabled_returned");
        if (t == 770) srv.execute(() -> com.noctra.zuckerwars.config.ZuckerwarsConfig.DISABLE_ZCU_DIMENSION.set(false));
        if (t == 790) { LOGGER.info("[Zuckerwars devAutoTest] u7 done"); mc.stop(); }
    }

    private static void tickU6Mp(Minecraft mc) {
        if (t == 20) LOGGER.info("[Zuckerwars devAutoTest] U6MP joined {} as {}", mc.getCurrentServer() == null ? "?" : mc.getCurrentServer().ip, mc.player.getName().getString());
        if (t == 300) { mc.player.getInventory().setSelectedSlot(0); LOGGER.info("[Zuckerwars devAutoTest] U6MP holding {}", mc.player.getMainHandItem()); }
        if (t == 310) keys(mc, false, false, true);
        if (t == 352) keys(mc, false, false, false);
        if (t == 360) LOGGER.info("[Zuckerwars devAutoTest] U6MP after drink: rush={} cooldown={}", mc.player.hasEffect(com.noctra.zuckerwars.registry.ModEffects.M0N5T3R_RUSH), mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
        if (t > 460 && t <= 900) { keys(mc, true, true, false); if (t % 10 == 0) logSpeed(mc, "U6MP run"); }
        if (t == 901) keys(mc, false, false, false);
        if (t == 960) {
            LOGGER.info("[Zuckerwars devAutoTest] U6MP done (max run speed {} b/s, still connected={}), quitting", String.format("%.1f", u6MaxBps), mc.getConnection() != null);
            mc.stop();
        }
    }

    private static Vec3 ground(ServerLevel sl, Vec3 p) {
        int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(p.x), (int) Math.floor(p.z));
        return new Vec3(Math.floor(p.x) + 0.5, y, Math.floor(p.z) + 0.5);
    }

    /** Iris public API: IrisApi.getInstance().getConfig().setShadersEnabledAndApply(boolean) (what the Iris GUI calls). */
    private static void setShaders(boolean on) {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi", true, Thread.currentThread().getContextClassLoader());
            Object inst = api.getMethod("getInstance").invoke(null);
            Object cfg = api.getMethod("getConfig").invoke(inst);
            cfg.getClass().getMethod("setShadersEnabledAndApply", boolean.class).invoke(cfg, on);
            LOGGER.info("[Zuckerwars devAutoTest] shaders {} via Iris API", on ? "ENABLED" : "DISABLED");
        } catch (Throwable t) {
            LOGGER.error("[Zuckerwars devAutoTest] could not toggle shaders", t);
        }
    }


    private static final boolean U8FIX = Boolean.getBoolean("zuckerwars.devAutoTest.u8fix");
    private static final boolean U9 = Boolean.getBoolean("zuckerwars.devAutoTest.u9");
    private static final boolean U10 = Boolean.getBoolean("zuckerwars.devAutoTest.u10");
    private static final boolean U11 = Boolean.getBoolean("zuckerwars.devAutoTest.u11");
    private static final boolean U11C = Boolean.getBoolean("zuckerwars.devAutoTest.u11c");
    private static final boolean U12 = Boolean.getBoolean("zuckerwars.devAutoTest.u12");
    private static final boolean U13 = Boolean.getBoolean("zuckerwars.devAutoTest.u13");
    private static final boolean U14 = Boolean.getBoolean("zuckerwars.devAutoTest.u14");
    private static final boolean U15 = Boolean.getBoolean("zuckerwars.devAutoTest.u15");
    private static net.minecraft.core.BlockPos u11Site = new net.minecraft.core.BlockPos(0, 130, -18);
    private static net.minecraft.core.BlockPos u10Site = new net.minecraft.core.BlockPos(0, 120, -18);
    private static net.minecraft.core.BlockPos u9Site;
    private static int u9KevinId = -1;
    private static int u9AdmiralId = -1;
    private static net.minecraft.core.BlockPos u8FixSite;
    private static net.minecraft.core.BlockPos u8FixScuSite;

    private static void shotFix(Minecraft mc, String what) {
        String name = "u8fix_" + what + (IrisCompat.shaderPackActive() ? "_pack" : "_nopack") + ".png";
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] screenshot {}: {}", name, msg.getString()));
    }

    /** update8-fixes (Steps 1-10): captures all requested fix verification screenshots (shaders off & on). */
    private static void tickU8Fix(Minecraft mc, IntegratedServer srv) {
        if (t == 20) setShaders(false);
        if (t == 30) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule advance_time false");
            cmd(srv, "item replace entity @a weapon.mainhand with air");
        }
        if (t == 36) cmd(srv, "execute in minecraft:overworld run tp @a 0 125 0");

        // --- Setup clean showcase platform at (0, 120, -18) ---
        if (t == 45) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            int x = 0, z = -18, y = 120;
            u8FixSite = new net.minecraft.core.BlockPos(x, y, z);
            u8FixScuSite = new net.minecraft.core.BlockPos(x + 260, y, z);
            // Clean any stale beacons/portals
            for (var p : new java.util.ArrayList<>(com.noctra.zuckerwars.world.zcu.ZcuPortals.get(srv).portals())) {
                com.noctra.zuckerwars.world.zcu.ZcuPortals.onBeaconRemoved(sl, p.beaconPos());
            }
            for (var p : new java.util.ArrayList<>(com.noctra.zuckerwars.world.scu.ScuPortals.get(srv).portals())) {
                com.noctra.zuckerwars.world.scu.ScuPortals.onBeaconRemoved(sl, p.beaconPos());
            }
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sl);
            var cmds = srv.getCommands();
            for (int dy = 0; dy < 48; dy += 16) {
                cmds.performPrefixedCommand(src, "fill " + (x - 24) + " " + (y + dy) + " " + (z - 24) + " " + (x + 24) + " " + (y + dy + 15) + " " + (z + 24) + " air");
            }
            sl.removeBlock(u8FixSite, false);
            cmds.performPrefixedCommand(src, "fill " + (x - 22) + " " + (y - 1) + " " + (z - 22) + " " + (x + 22) + " " + (y - 1) + " " + (z + 22) + " smooth_stone");
            net.minecraft.world.phys.AABB initClear = new net.minecraft.world.phys.AABB(x - 80, y - 40, z - 80, x + 80, y + 60, z + 80);
            for (net.minecraft.world.entity.Entity e : sl.getEntities((net.minecraft.world.entity.Entity) null, initClear, ent -> !(ent instanceof ServerPlayer))) e.discard();

            // Spawn Lineup A (5 mobs): Blaze, Spider, Pillager (illager), Evoker, Creeper facing +Z (yaw 0)
            String[] mobsA = {"zuckerborg_blaze", "zuckerborg_spider", "zuckerborg_pillager", "zuckerborg_evoker", "zuckerborg_creeper"};
            for (int i = 0; i < mobsA.length; i++) {
                double mx = x - 5.0 + i * 2.5 + 0.5;
                cmds.performPrefixedCommand(src, "summon zuckerwars:" + mobsA[i] + " " + mx + " " + (y + (mobsA[i].equals("zuckerborg_blaze") ? 0.2 : 0.0)) + " " + (z + 0.5) + " {NoAI:1b,Invulnerable:1b,Rotation:[0f,0f]}");
            }
        });
        // Shot 1 & 2: Lineup A front & side/back close-up
        if (t == 60) {
            enableFlight(srv);
            cmd(srv, "tp @a " + (u8FixSite.getX() + 0.5) + " " + (u8FixSite.getY() + 1.3) + " " + (u8FixSite.getZ() + 7.2) + " 180 6");
        }
        if (t == 80) shotFix(mc, "mobs_a_front");
        if (t == 82) {
            // Close-up of Zuckerborg Blaze (leftmost mob at x - 4.5) to confirm cyan/blue particles and zero black smoke
            cmd(srv, "tp @a " + (u8FixSite.getX() - 4.5) + " " + (u8FixSite.getY() + 1.1) + " " + (u8FixSite.getZ() + 3.2) + " 180 6");
        }
        if (t == 94) shotFix(mc, "blaze_closeup");
        if (t == 96) {
            cmd(srv, "tp @a " + (u8FixSite.getX() + 5.8) + " " + (u8FixSite.getY() + 2.2) + " " + (u8FixSite.getZ() - 5.5) + " 42 16");
        }
        if (t == 108) shotFix(mc, "mobs_a_sideback");

        // --- Lineup B (5 mobs): Pig, Cow, Bee, Fox, Villager ---
        if (t == 110) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sl);
            var cmds = srv.getCommands();
            int x = u8FixSite.getX(), y = u8FixSite.getY(), z = u8FixSite.getZ();
            // Discard Lineup A cleanly (no death poof particles or leftover smoke)
            net.minecraft.world.phys.AABB clearBox = new net.minecraft.world.phys.AABB(x - 48, y - 24, z - 48, x + 48, y + 48, z + 48);
            for (net.minecraft.world.entity.Entity e : sl.getEntities((net.minecraft.world.entity.Entity) null, clearBox, ent -> !(ent instanceof ServerPlayer))) {
                e.discard();
            }
            String[] mobsB = {"zuckerborg_pig", "zuckerborg_cow", "zuckerborg_bee", "zuckerborg_fox", "zuckerborg_villager"};
            for (int i = 0; i < mobsB.length; i++) {
                double mx = x - 5.0 + i * 2.5 + 0.5;
                double my = y + (mobsB[i].equals("zuckerborg_bee") ? 1.1 : 0.0);
                cmds.performPrefixedCommand(src, "summon zuckerwars:" + mobsB[i] + " " + mx + " " + my + " " + (z + 0.5) + " {NoAI:1b,Invulnerable:1b,Rotation:[0f,0f]}");
            }
        });
        if (t == 125) cmd(srv, "tp @a " + (u8FixSite.getX() + 0.5) + " " + (u8FixSite.getY() + 1.2) + " " + (u8FixSite.getZ() + 6.8) + " 180 8");
        if (t == 145) shotFix(mc, "mobs_b_front");
        if (t == 150) cmd(srv, "tp @a " + (u8FixSite.getX() - 5.5) + " " + (u8FixSite.getY() + 2.0) + " " + (u8FixSite.getZ() - 5.2) + " -42 18");
        if (t == 170) shotFix(mc, "mobs_b_sideback");

        // --- Step 6: Portable AI Sentry Turret placed as block (unpowered vs powered with lever) + Dispenser 3x3 inventory ---
        if (t == 176) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sl);
            var cmds = srv.getCommands();
            int x = u8FixSite.getX(), y = u8FixSite.getY(), z = u8FixSite.getZ();
            cmds.performPrefixedCommand(src, "execute positioned " + x + " " + y + " " + z + " run kill @e[type=!player,distance=..48]");
            var pUnpowered = new net.minecraft.core.BlockPos(x - 2, y, z);
            var pPowered = new net.minecraft.core.BlockPos(x + 2, y, z);
            var pLever = pPowered.east();
            sl.setBlockAndUpdate(pUnpowered, com.noctra.zuckerwars.registry.ModBlocks.PORTABLE_AI_SENTRY_TURRET.get().defaultBlockState());
            sl.setBlockAndUpdate(pPowered, com.noctra.zuckerwars.registry.ModBlocks.PORTABLE_AI_SENTRY_TURRET.get().defaultBlockState());
            // Place a switched-ON lever on the ground right next to the powered sentry
            sl.setBlockAndUpdate(pLever, net.minecraft.world.level.block.Blocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true));
            if (sl.getBlockEntity(pUnpowered) instanceof com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity be1) {
                be1.ensureTurret(0f);
                be1.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 32));
            }
            if (sl.getBlockEntity(pPowered) instanceof com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity be2) {
                be2.ensureTurret(0f);
                be2.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 64));
                be2.setItem(4, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 32));
            }
        });
        if (t == 192) cmd(srv, "tp @a " + (u8FixSite.getX() + 0.5) + " " + (u8FixSite.getY() + 1.5) + " " + (u8FixSite.getZ() + 6.0) + " 180 10");
        if (t == 210) shotFix(mc, "sentry_unpowered_vs_powered");
        // Open powered sentry's Dispenser-style 3x3 inventory screen
        if (t == 215) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var pPowered = new net.minecraft.core.BlockPos(u8FixSite.getX() + 2, u8FixSite.getY(), u8FixSite.getZ());
            if (!srv.getPlayerList().getPlayers().isEmpty() && sl.getBlockEntity(pPowered) instanceof com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity be) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                sp.openMenu(be, buf -> { buf.writeBoolean(true); buf.writeBlockPos(pPowered); buf.writeInt(-1); });
            }
        });
        if (t == 230) shotFix(mc, "sentry_inventory");
        if (t == 235) mc.execute(() -> { if (mc.player != null) mc.player.closeContainer(); });

        // --- Steps 7 & 8: ZCU Beacon & Portal beam at 64 blocks and 140 blocks (shaders off & on) + top-down portal radius ---
        if (t == 242) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sl);
            var cmds = srv.getCommands();
            int x = u8FixSite.getX(), y = u8FixSite.getY(), z = u8FixSite.getZ();
            sl.removeBlock(new net.minecraft.core.BlockPos(x - 2, y, z), false);
            sl.removeBlock(new net.minecraft.core.BlockPos(x + 2, y, z), false);
            sl.removeBlock(new net.minecraft.core.BlockPos(x + 3, y, z), false);
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (x - n) + " " + (y - n) + " " + (z - n) + " " + (x + n) + " " + (y - n) + " " + (z + n) + " emerald_block");
            cmds.performPrefixedCommand(src, "setblock " + x + " " + y + " " + z + " zuckerwars:zcu_beacon");
            if (sl.getBlockEntity(u8FixSite) instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity be) be.rescan(sl);
            var r = com.noctra.zuckerwars.world.zcu.ZcuPortals.open(sl, u8FixSite);
            LOGGER.info("[Zuckerwars devAutoTest] U8FIX ZCU portal open -> {} (diameter={})", r, com.noctra.zuckerwars.config.ZuckerwarsConfig.zcuPortalDiameter());
            int sx = u8FixScuSite.getX(), sy = u8FixScuSite.getY(), sz = u8FixScuSite.getZ();
            cmds.performPrefixedCommand(src, "fill " + (sx - 12) + " " + (sy - 1) + " " + (sz - 12) + " " + (sx + 12) + " " + (sy - 1) + " " + (sz + 12) + " smooth_stone");
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (sx - n) + " " + (sy - n) + " " + (sz - n) + " " + (sx + n) + " " + (sy - n) + " " + (sz + n) + " emerald_block");
            cmds.performPrefixedCommand(src, "setblock " + sx + " " + sy + " " + sz + " zuckerwars:scu_beacon");
            if (sl.getBlockEntity(u8FixScuSite) instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity be) be.rescan(sl);
            var sr = com.noctra.zuckerwars.world.scu.ScuPortals.open(sl, u8FixScuSite);
            LOGGER.info("[Zuckerwars devAutoTest] U8FIX SCU portal open -> {}", sr);
        });
        // 64 blocks away (shaders OFF)
        if (t == 260) cmd(srv, "tp @a " + (u8FixSite.getX() + 0.5) + " " + (u8FixSite.getY() + 18) + " " + (u8FixSite.getZ() + 64.5) + " 180 -14");
        if (t == 320) shotFix(mc, "zcu_beam_64");
        // 140 blocks away (shaders OFF - proves distant rendering beyond 128-block chunk scan!)
        if (t == 325) cmd(srv, "tp @a " + (u8FixSite.getX() + 0.5) + " " + (u8FixSite.getY() + 26) + " " + (u8FixSite.getZ() + 140.5) + " 180 -12");
        if (t == 365) shotFix(mc, "zcu_beam_140");
        // Shaders ON at 140 blocks and 64 blocks
        if (t == 370) setShaders(true);
        if (t == 420) shotFix(mc, "zcu_beam_140");
        if (t == 425) cmd(srv, "tp @a " + (u8FixSite.getX() + 0.5) + " " + (u8FixSite.getY() + 18) + " " + (u8FixSite.getZ() + 64.5) + " 180 -14");
        if (t == 460) shotFix(mc, "zcu_beam_64");
        if (t == 465) setShaders(false);
        // Top-down / elevated wide shot of ZCU portal teleport radius (diameter 26, radius 13)
        if (t == 475) cmd(srv, "tp @a " + (u8FixSite.getX() + 0.5) + " " + (u8FixSite.getY() + 42) + " " + (u8FixSite.getZ() + 16.5) + " 180 68");
        if (t == 500) shotFix(mc, "zcu_portal_topdown");

        // --- Steps 7 & 9: SCU Beacon & Portal comparison shot (64 blocks away) + SCU beam tractor lift! ---
        if (t == 99999) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var src = srv.createCommandSourceStack().withSuppressedOutput().withLevel(sl);
            var cmds = srv.getCommands();
            int sx = u8FixScuSite.getX(), sy = u8FixScuSite.getY(), sz = u8FixScuSite.getZ();
            cmds.performPrefixedCommand(src, "fill " + (sx - 12) + " " + (sy - 1) + " " + (sz - 12) + " " + (sx + 12) + " " + (sy - 1) + " " + (sz + 12) + " smooth_stone");
            for (int n = 1; n <= 5; n++) cmds.performPrefixedCommand(src, "fill " + (sx - n) + " " + (sy - n) + " " + (sz - n) + " " + (sx + n) + " " + (sy - n) + " " + (sz + n) + " emerald_block");
            cmds.performPrefixedCommand(src, "setblock " + sx + " " + sy + " " + sz + " zuckerwars:scu_beacon");
            if (sl.getBlockEntity(u8FixScuSite) instanceof com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity be) be.rescan(sl);
            var r = com.noctra.zuckerwars.world.scu.ScuPortals.open(sl, u8FixScuSite);
            LOGGER.info("[Zuckerwars devAutoTest] U8FIX SCU portal open -> {}", r);
        });
        if (t == 525) cmd(srv, "tp @a " + (u8FixScuSite.getX() + 0.5) + " " + (u8FixScuSite.getY() + 18) + " " + (u8FixScuSite.getZ() + 64.5) + " 180 -14");
        if (t == 585) shotFix(mc, "scu_beam_compare");

        // Step 9: Stand in the SCU beacon beam (survival/non-flying) so the beam lifts player smoothly up toward the SCU portal!
        if (t == 592) {
            srv.execute(() -> {
                if (srv.getPlayerList().getPlayers().isEmpty()) return;
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                // Wait until SCU portal is stable: fast-forward portal openedAt or wait — actually let's set portal openedAt back by 400 ticks? No, we already opened at t=506; 15s = 300 ticks, so let's wait or just teleport into beam at t=825?
                // Wait: instead of waiting 300 ticks, let's check: at t=506 + 310 = t=816 it is stable! Let's do Simulation sky first at t=595..790, then SCU beam lift at t=825!
            });
        }

        // --- Step 4: Simulation sky with NO vanilla clouds (shaders OFF and ON) ---
        if (t == 595) {
            cmd(srv, "gamemode creative @a");
            enableFlight(srv);
            cmd(srv, "execute in zuckerwars:simulation run tp @a 0 135 0 0 -38");
            cmd(srv, "time set 6000");
        }
        // Align capture with a 2-second CA burst (gameTime % 40 < 8), with fallback so both nopack and pack always capture
        if (t >= 645 && t < 692 && mc.level != null && ((mc.level.getGameTime() % 40L) < 8L || t == 691)) {
            shotFix(mc, "sim_sky");
            t = 695;
        }
        if (t == 696) setShaders(true);
        if (t >= 745 && t < 798 && mc.level != null && ((mc.level.getGameTime() % 40L) < 8L || t == 797)) {
            shotFix(mc, "sim_sky");
            t = 800;
        }
        if (t == 801) setShaders(false);

        // --- Step 9: Back to Overworld SCU beacon (now stable after 300+ ticks!), stand in beam -> lifted all the way into SCU portal & teleported! ---
        if (t == 825) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            srv.execute(() -> {
                ServerLevel sl = srv.overworld();
                if (srv.getPlayerList().getPlayers().isEmpty()) return;
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                // Yaw 90 (looking -X) puts THIRD_PERSON_BACK camera +4 blocks east of the beam looking sideways at the player rising inside it, pitch -18 shows portal above
                sp.teleportTo(sl, u8FixScuSite.getX() + 1.35, u8FixScuSite.getY() + 1.1, u8FixScuSite.getZ() + 0.5, java.util.Set.of(), 90f, -12f, false);
            });
        }
        if (t >= 830 && t <= 930 && t % 10 == 0 && mc.player != null && mc.level != null) {
            LOGGER.info("[Zuckerwars devAutoTest] U8FIX SCU beam lift t={}: playerY={} (beaconY={}, portalY={}) dim={}",
                t, String.format("%.2f", mc.player.getY()), u8FixScuSite.getY(), u8FixScuSite.getY() + com.noctra.zuckerwars.config.ZuckerwarsConfig.portalHeight(),
                mc.level.dimension().identifier());
        }
        if (t == 846) {
            // External side shot of the player partway up the beam (mid-air between beacon and portal)
            shotFix(mc, "scu_beam_lift");
        }
        if (t == 940) {
            boolean inScu = mc.level != null && com.noctra.zuckerwars.world.scu.ScuDimension.is(mc.level);
            LOGGER.info("[Zuckerwars devAutoTest] U8FIX SCU beam lift final: inScu={} dim={} toScuCount={}",
                inScu, mc.level != null ? mc.level.dimension().identifier() : "null", com.noctra.zuckerwars.world.scu.ScuPortals.toScu);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            LOGGER.info("[Zuckerwars devAutoTest] U8FIX complete, quitting");
            mc.stop();
        }
    }

    private static void shot9(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u9_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] U9 shot {}: {}", fn, msg.getString()));
    }

    private static void buildU9Platform(ServerLevel sl, net.minecraft.core.BlockPos site) {
        int x = site.getX(), y = site.getY(), z = site.getZ();
        net.minecraft.core.BlockPos.MutableBlockPos mp = new net.minecraft.core.BlockPos.MutableBlockPos();
        var stone = net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int dx = -22; dx <= 22; dx++) {
            for (int dz = -22; dz <= 22; dz++) {
                mp.set(x + dx, y - 1, z + dz);
                sl.setBlock(mp, stone, 3);
                for (int dy = 0; dy <= 12; dy++) {
                    mp.set(x + dx, y + dy, z + dz);
                    if (!sl.getBlockState(mp).isAir()) sl.setBlock(mp, air, 3);
                }
            }
        }
    }

    private static void clearU9Entities(ServerLevel sl, net.minecraft.core.BlockPos site) {
        net.minecraft.world.phys.AABB clearBox = new net.minecraft.world.phys.AABB(site).inflate(90);
        for (var e : sl.getEntities((net.minecraft.world.entity.Entity) null, clearBox, ent -> !(ent instanceof ServerPlayer))) e.discard();
    }

    private static void runU9Pass(Minecraft mc, IntegratedServer srv, int lt) {
        // Each pass runs 8 scenes over 240 local ticks (lt = 0..239)
        // Scene 1 (lt 0..28): Portable AI Sentry Turret powered on targeting Zuckerborg-affiliated mobs
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            buildU9Platform(sl, u9Site);
            clearU9Entities(sl, u9Site);
            net.minecraft.core.BlockPos sp = u9Site.offset(-3, 0, 0);
            sl.setBlockAndUpdate(sp, com.noctra.zuckerwars.registry.ModBlocks.PORTABLE_AI_SENTRY_TURRET.get().defaultBlockState());
            sl.setBlockAndUpdate(sp.offset(-1, 0, 0), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            if (sl.getBlockEntity(sp) instanceof com.noctra.zuckerwars.block.turret.PortableSentryBlockEntity sbe) {
                sbe.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 64));
                sbe.ensureTurret(-90f);
            }
            var zbPig = com.noctra.zuckerwars.entity.zborg.ZborgEntities.PIG.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            var zbZombie = com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (zbPig != null) { zbPig.snapTo(u9Site.getX() + 6.5, u9Site.getY(), u9Site.getZ() - 1.5, 90, 0); zbPig.setNoAi(true); zbPig.setInvulnerable(true); sl.addFreshEntity(zbPig); }
            if (zbZombie != null) { zbZombie.snapTo(u9Site.getX() + 6.5, u9Site.getY(), u9Site.getZ() + 1.5, 90, 0); zbZombie.setNoAi(true); zbZombie.setInvulnerable(true); sl.addFreshEntity(zbZombie); }
        });
        if (lt == 4) { enableFlight(srv); cmd(srv, "tp @a " + (u9Site.getX() + 1.5) + " " + (u9Site.getY() + 2.8) + " " + (u9Site.getZ() + 9.5) + " 180 14"); }
        if (lt == 24) shot9(mc, "sentry_targeting");

        // Scene 2 (lt 30..52): Enderborg Dragon in Air with electric breath
        if (lt == 30) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            sl.setBlockAndUpdate(u9Site.offset(-3, 0, 0), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(u9Site.offset(-4, 0, 0), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            clearU9Entities(sl, u9Site);
            var kevin = com.noctra.zuckerwars.registry.ModEntities.KEVIN_DRAGONBORG.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (kevin != null) {
                kevin.snapTo(u9Site.getX() + 0.5, u9Site.getY() + 7.5, u9Site.getZ() + 0.5, 0f, 0f);
                kevin.forcePhase(true);
                kevin.setNoAi(true);
                sl.addFreshEntity(kevin);
                u9KevinId = kevin.getId();
                Vec3 mouth = kevin.position().add(0, 2.0, 2.8);
                BossVfx.send(sl, VfxKind.DRAGON_BREATH, kevin.getId(), mouth, new Vec3(-6.0, -4.5, 10.0), 1, 35, 14f);
                BossVfx.send(sl, VfxKind.LIGHTNING_CHARGE, kevin.getId(), mouth.add(-1.5, 0.5, 3.0), Vec3.ZERO, 1, 35, 1.8f);
            }
        });
        if (lt == 34) { enableFlight(srv); cmd(srv, "tp @a " + (u9Site.getX() + 9.5) + " " + (u9Site.getY() + 8.5) + " " + (u9Site.getZ() + 14.5) + " 145 8"); }
        if (lt == 48) shot9(mc, "enderborg_air");

        // Scene 3 (lt 54..76): Enderborg Dragon ON THE GROUND using ground attacks
        if (lt == 54) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            if (sl.getEntity(u9KevinId) instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg kevin) {
                kevin.snapTo(u9Site.getX() + 0.5, u9Site.getY(), u9Site.getZ() + 0.5, 25f, 0f);
                kevin.forcePhase(false);
                kevin.setOnGround(true);
                Vec3 mouth = kevin.position().add(-1.2, 2.0, 2.8);
                BossVfx.send(sl, VfxKind.DRAGON_BREATH, kevin.getId(), mouth, new Vec3(-5.0, -0.4, 9.0), 1, 30, 12f);
                BossVfx.send(sl, VfxKind.SLASH, kevin.getId(), kevin.position().add(0, 1.4, 3.2), new Vec3(0, 0, 1), 1, 30, 4.5f);
                BossVfx.send(sl, VfxKind.SHOCKWAVE, kevin.getId(), kevin.position().add(0, 0.15, 0), Vec3.ZERO, 1, 25, 6.0f);
            }
        });
        if (lt == 58) { enableFlight(srv); cmd(srv, "tp @a " + (u9Site.getX() + 8.5) + " " + (u9Site.getY() + 3.6) + " " + (u9Site.getZ() + 12.0) + " 145 14"); }
        if (lt == 72) shot9(mc, "enderborg_ground");

        // Scene 4 (lt 78..108): Grand Admiral ON THE GROUND placing a Zuckerborg Turret
        if (lt == 78) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU9Entities(sl, u9Site);
            var boss = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (boss != null) {
                boss.snapTo(u9Site.getX() - 1.5, u9Site.getY(), u9Site.getZ() + 0.5, -65f, 0f);
                boss.setOnGround(true);
                sl.addFreshEntity(boss);
                u9AdmiralId = boss.getId();
                boss.tryStartTurretPlacement(sl);
            }
            // Also place a completed Zuckerborg Turret right beside the active placement ring so both the placement VFX and the turret are unmistakably visible
            var turret = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_TURRET.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
            if (turret != null) {
                turret.snapTo(u9Site.getX() + 1.8, u9Site.getY(), u9Site.getZ() + 0.5, 0f, 0f);
                turret.setNoAi(true);
                sl.addFreshEntity(turret);
            }
            BossVfx.send(sl, VfxKind.TURRET_PLACE, u9AdmiralId, new Vec3(u9Site.getX() + 1.8, u9Site.getY(), u9Site.getZ() + 0.5), Vec3.ZERO, 1, 35, 1.8f);
        });
        if (lt == 82) { enableFlight(srv); cmd(srv, "tp @a " + (u9Site.getX() + 0.5) + " " + (u9Site.getY() + 2.6) + " " + (u9Site.getZ() + 7.5) + " 180 14"); }
        if (lt == 96) shot9(mc, "admiral_turret");

        // Scene 5 & 6 (lt 104..168): Phase 4 Grand Admiral SEATED on Enderborg Dragon (Charge-up + Warning + Boss Bar, then Massive Blue Laser Cone)
        if (lt == 104) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU9Entities(sl, u9Site);
            var boss = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (boss != null) {
                boss.snapTo(u9Site.getX() + 2.5, u9Site.getY() + 6.0, u9Site.getZ() + 0.5, 55f, 0f);
                sl.addFreshEntity(boss);
                u9AdmiralId = boss.getId();
                boss.enterPhase4(sl);
                if (boss.getVehicle() instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg k) {
                    k.setYRot(55f);
                    k.yBodyRot = 55f;
                    k.setNoAi(true);
                }
            }
        });
        if (lt == 108) { enableFlight(srv); cmd(srv, "tp @a " + (u9Site.getX() + 9.5) + " " + (u9Site.getY() + 9.2) + " " + (u9Site.getZ() + 14.5) + " 148 9"); }
        // Trigger real Phase 4 charge-up + evade warning AFTER entity sync settled
        if (lt == 112) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            if (sl.getEntity(u9AdmiralId) instanceof ZuckerborgGrandAdmiral boss) {
                boss.triggerPhase4LaserNow(sl);
            }
        });
        if (lt == 124) shot9(mc, "phase4_charge");

        // Phase 4 Massive Blue Laser Cone shooting sideways-forward across the camera view
        if (lt == 130) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            if (sl.getEntity(u9AdmiralId) instanceof ZuckerborgGrandAdmiral boss) {
                Vec3 origin = boss.getEyePosition();
                BossVfx.send(sl, VfxKind.PHASE4_LASER, boss.getId(), origin, new Vec3(-34.0, -3.5, 16.0), 3, 35, 18f);
            }
        });
        if (lt == 142) shot9(mc, "phase4_laser");

        // Scene 7 (lt 150..186): Simulated Z Cube 3x3 Rotating Rubik's Cube Block resting on platform
        if (lt == 150) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU9Entities(sl, u9Site);
            sl.setBlockAndUpdate(u9Site, com.noctra.zuckerwars.registry.ModBlocks.SIMULATED_Z_CUBE.get().defaultBlockState());
            com.noctra.zuckerwars.registry.ModBlocks.SIMULATED_Z_CUBE.get().setPlacedBy(sl, u9Site, sl.getBlockState(u9Site), null, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.SIMULATED_Z_CUBE.get()));
        });
        if (lt == 154) { enableFlight(srv); cmd(srv, "tp @a " + (u9Site.getX() + 5.8) + " " + (u9Site.getY() + 3.4) + " " + (u9Site.getZ() + 6.8) + " 140 16"); }
        if (lt == 176) shot9(mc, "sim_zcube_block");

        // Scene 8 (lt 182..204): Z Cube Lightning Explosion
        if (lt == 182) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            com.noctra.zuckerwars.block.zcube.SimulatedZCubeBlock.destroyWholeCube(sl, u9Site, false);
            BossVfx.send(sl, VfxKind.ZCUBE_EXPLOSION, -1, Vec3.atCenterOf(u9Site).add(0, 2.5, 0), Vec3.ZERO, 1, 30, 7.5f);
        });
        if (lt == 192) shot9(mc, "zcube_explosion");
    }

    private static void tickU9(Minecraft mc, IntegratedServer srv) {
        if (t == 20) setShaders(false);
        if (t == 28) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set noon");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule advance_time false");
            cmd(srv, "item replace entity @a weapon.mainhand with air");
        }
        if (t == 32) {
            u9Site = new net.minecraft.core.BlockPos(0, 120, -18);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 124 -10 180 10");
            enableFlight(srv);
        }

        // Pass 1: Shaders OFF (t = 40..244 -> lt = 0..204)
        if (t >= 40 && t <= 244) {
            runU9Pass(mc, srv, t - 40);
        }

        // Switch Complementary Iris Shaders ON
        if (t == 250) setShaders(true);

        // Pass 2: Shaders ON (t = 290..494 -> lt = 0..204)
        if (t >= 290 && t <= 494) {
            runU9Pass(mc, srv, t - 290);
        }

        if (t == 504) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U9 complete (all 16 nopack + pack shots), quitting");
            mc.stop();
        }
    }


    private static void shot10(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u10_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] U10 shot {}: {}", fn, msg.getString()));
    }

    private static void buildU10Platform(ServerLevel sl, net.minecraft.core.BlockPos site) {
        int x = site.getX(), y = site.getY(), z = site.getZ();
        net.minecraft.core.BlockPos.MutableBlockPos mp = new net.minecraft.core.BlockPos.MutableBlockPos();
        var stone = net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int dx = -28; dx <= 34; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                mp.set(x + dx, y - 1, z + dz);
                sl.setBlock(mp, stone, 3);
                for (int dy = 0; dy <= 14; dy++) {
                    mp.set(x + dx, y + dy, z + dz);
                    if (!sl.getBlockState(mp).isAir()) sl.setBlock(mp, air, 3);
                }
            }
        }
    }

    private static void runU10Pass(Minecraft mc, IntegratedServer srv, int lt) {
        // Scene 1 (lt 0..28): Step 1 — Zuckerborg High Voltage Sentry Turret firing 1-block-thick stream
        if (lt == 0) {
            com.noctra.zuckerwars.client.turret.HighVoltageVfxClient.clear();
            srv.execute(() -> {
                ServerLevel sl = srv.overworld();
                if (!srv.getPlayerList().getPlayers().isEmpty()) {
                    srv.getPlayerList().getPlayers().get(0).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                }
                buildU10Platform(sl, u10Site);
                clearU9Entities(sl, u10Site);
                var hv = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_HIGH_VOLTAGE_TURRET.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                var cow1 = net.minecraft.world.entity.EntityTypes.COW.create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (hv != null) {
                    hv.snapTo(u10Site.getX() - 6.5, u10Site.getY(), u10Site.getZ() + 0.5, -90f, 0f);
                    hv.forceFireStream(-90f, 0f, 200);
                    sl.addFreshEntity(hv);
                }
                if (cow1 != null) {
                    cow1.snapTo(u10Site.getX() + 5.5, u10Site.getY(), u10Site.getZ() + 0.5, 90f, 0f);
                    cow1.setNoAi(true);
                    cow1.setInvulnerable(true);
                    sl.addFreshEntity(cow1);
                }
            });
        }
        if (lt == 4) { enableFlight(srv); cmd(srv, "tp @a " + (u10Site.getX() - 0.5) + " " + (u10Site.getY() + 2.8) + " " + (u10Site.getZ() + 9.5) + " 180 12"); }
        if (lt == 20) shot10(mc, "hv_stream");

        // Scene 2 (lt 30..62): Step 1 — Stream hitting a stepped stone wall & fanning out 3 blocks conforming to surface
        if (lt == 30) {
            com.noctra.zuckerwars.client.turret.HighVoltageVfxClient.clear();
            srv.execute(() -> {
                ServerLevel sl = srv.overworld();
                clearU9Entities(sl, u10Site);
                var stone = net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState();
                for (int dz = -4; dz <= 4; dz++) {
                    for (int dy = 0; dy <= 4; dy++) {
                        sl.setBlock(u10Site.offset(2, dy, dz), stone, 3);
                    }
                    if (Math.abs(dz) <= 2) {
                        sl.setBlock(u10Site.offset(1, 0, dz), stone, 3);
                    }
                }
                var hv = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_HIGH_VOLTAGE_TURRET.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (hv != null) {
                    hv.snapTo(u10Site.getX() - 5.5, u10Site.getY(), u10Site.getZ() + 0.5, -90f, 0f);
                    hv.forceFireStream(-90f, 4f, 200);
                    sl.addFreshEntity(hv);
                }
            });
        }
        if (lt == 34) cmd(srv, "tp @a " + (u10Site.getX() - 4.2) + " " + (u10Site.getY() + 2.9) + " " + (u10Site.getZ() + 7.2) + " 218 14");
        if (lt == 54) shot10(mc, "hv_fanout");

        // Scene 3 (lt 64..92): Step 2 — Placed High Voltage AI Sentry Turret powered by redstone firing at Z-Borg mobs
        if (lt == 64) {
            com.noctra.zuckerwars.client.turret.HighVoltageVfxClient.clear();
            srv.execute(() -> {
                ServerLevel sl = srv.overworld();
                buildU10Platform(sl, u10Site);
                clearU9Entities(sl, u10Site);
                var sp = u10Site.offset(-4, 0, 0);
                sl.setBlockAndUpdate(sp, com.noctra.zuckerwars.registry.ModBlocks.HIGH_VOLTAGE_AI_SENTRY_TURRET.get().defaultBlockState());
                sl.setBlockAndUpdate(sp.offset(-1, 0, 0), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
                if (sl.getBlockEntity(sp) instanceof com.noctra.zuckerwars.block.turret.HighVoltageSentryBlockEntity hvbe) {
                    hvbe.inventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 64));
                    hvbe.inventory().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 32));
                    var t = hvbe.ensureTurretSpawned();
                    hvbe.syncPower(true);
                    if (t != null) t.forceFireStream(-90f, 0f, 200);
                }
                var zbPig = com.noctra.zuckerwars.entity.zborg.ZborgEntities.PIG.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                var zbZom = com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (zbPig != null) { zbPig.snapTo(u10Site.getX() + 4.5, u10Site.getY(), u10Site.getZ() - 0.8, 90f, 0f); zbPig.setNoAi(true); zbPig.setInvulnerable(true); sl.addFreshEntity(zbPig); }
                if (zbZom != null) { zbZom.snapTo(u10Site.getX() + 5.5, u10Site.getY(), u10Site.getZ() + 0.8, 90f, 0f); zbZom.setNoAi(true); zbZom.setInvulnerable(true); sl.addFreshEntity(zbZom); }
            });
        }
        if (lt == 68) cmd(srv, "tp @a " + (u10Site.getX() + 0.5) + " " + (u10Site.getY() + 2.6) + " " + (u10Site.getZ() + 8.5) + " 180 12");
        if (lt == 86) shot10(mc, "hv_sentry_placed");

        // Scene 4 (lt 94..116): Step 2 — High Voltage AI Sentry Turret dispenser inventory & firing mode GUI
        if (lt == 94) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var sp = u10Site.offset(-4, 0, 0);
            if (!srv.getPlayerList().getPlayers().isEmpty() && sl.getBlockEntity(sp) instanceof com.noctra.zuckerwars.block.turret.HighVoltageSentryBlockEntity hvbe) {
                ServerPlayer player = srv.getPlayerList().getPlayers().get(0);
                player.teleportTo(sl, sp.getX() + 0.5, sp.getY() + 1.0, sp.getZ() + 2.5, java.util.Set.of(), 180f, 15f, false);
                hvbe.setFiringMode(com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret.MODE_EVERY_ENTITY);
                player.openMenu(hvbe, buf -> {
                    buf.writeBoolean(true);
                    buf.writeBlockPos(sp);
                    buf.writeInt(-1);
                });
            }
        });
        if (lt == 108) shot10(mc, "hv_sentry_gui");
        if (lt == 112 && mc.player != null) mc.player.closeContainer();

        // Scene 5 (lt 118..154): Step 3 — Exact ballistic arrow turrets firing at ~50b level & elevated targets
        if (lt == 118) {
            com.noctra.zuckerwars.client.turret.HighVoltageVfxClient.clear();
            srv.execute(() -> {
                ServerLevel sl = srv.overworld();
                buildU10Platform(sl, u10Site);
                clearU9Entities(sl, u10Site);
                var stone = net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState();
                for (int dy = 0; dy < 8; dy++) sl.setBlock(u10Site.offset(24, dy, -4), stone, 3);

                var ps = com.noctra.zuckerwars.registry.ModEntities.PORTABLE_SENTRY_TURRET.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                var zt = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_TURRET.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                var tgt50 = com.noctra.zuckerwars.entity.zborg.ZborgEntities.ZOMBIE.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                var tgtHigh = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (ps != null) { ps.snapTo(u10Site.getX() - 22.5, u10Site.getY(), u10Site.getZ() + 0.5, -90f, -8f); ps.setPowered(true); sl.addFreshEntity(ps); }
                if (zt != null) { zt.snapTo(u10Site.getX() - 22.5, u10Site.getY(), u10Site.getZ() - 4.5, -90f, -20f); sl.addFreshEntity(zt); }
                if (tgt50 != null) { tgt50.snapTo(u10Site.getX() + 27.5, u10Site.getY(), u10Site.getZ() + 0.5, 90f, 0f); tgt50.setNoAi(true); tgt50.setInvulnerable(true); sl.addFreshEntity(tgt50); }
                if (tgtHigh != null) { tgtHigh.snapTo(u10Site.getX() + 24.5, u10Site.getY() + 8.0, u10Site.getZ() - 3.5, 90f, 0f); tgtHigh.setNoAi(true); tgtHigh.setInvulnerable(true); sl.addFreshEntity(tgtHigh); }
            });
        }
        if (lt == 122) { enableFlight(srv); cmd(srv, "tp @a " + (u10Site.getX() - 26.5) + " " + (u10Site.getY() + 6.5) + " " + (u10Site.getZ() + 8.5) + " 252 6"); }
        if (lt == 134 || lt == 139 || lt == 143 || lt == 146) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var box = new net.minecraft.world.phys.AABB(u10Site).inflate(60);
            var psList = sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.PortableSentryTurret.class, box);
            var ztList = sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.ZuckerborgTurret.class, box);
            if (!psList.isEmpty()) {
                var ps = psList.get(0);
                ps.fireArrowAt(ps, new Vec3(u10Site.getX() + 27.5, u10Site.getY() + 1.0, u10Site.getZ() + 0.5));
            }
            if (!ztList.isEmpty()) {
                var zt = ztList.get(0);
                zt.fireArrowAt(new Vec3(u10Site.getX() + 24.5, u10Site.getY() + 9.4, u10Site.getZ() - 3.5));
            }
        });
        if (lt == 148) shot10(mc, "ballistics_50b");

        // Scene 6 (lt 156..184): Step 4 — Grand Admiral grounded aggressive melee vs grounded sword player
        if (lt == 156) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            buildU10Platform(sl, u10Site);
            clearU9Entities(sl, u10Site);
            if (!srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer player = srv.getPlayerList().getPlayers().get(0);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                player.teleportTo(sl, u10Site.getX() + 6.5, u10Site.getY(), u10Site.getZ() + 0.5, java.util.Set.of(), 90f, -6f, false);
            }
            var boss = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (boss != null) {
                boss.snapTo(u10Site.getX() + 1.5, u10Site.getY(), u10Site.getZ() + 0.5, -90f, 0f);
                boss.setYBodyRot(-90f);
                boss.setYHeadRot(-90f);
                boss.setNoAi(true);
                sl.addFreshEntity(boss);
                boss.triggerAnim("main", "combo_a");
                BossVfx.send(sl, VfxKind.SLASH, boss.getId(), boss.position().add(1.8, 2.2, 0), new Vec3(1, 0, 0), 1, 24, 2.4f);
            }
        });
        if (lt == 172) shot10(mc, "admiral_sword");

        // Scene 7 (lt 186..216): Step 4 — Grand Admiral flying combo (AERIAL_COMBO) vs bow player
        if (lt == 186) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU9Entities(sl, u10Site);
            if (!srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer player = srv.getPlayerList().getPlayers().get(0);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
                player.teleportTo(sl, u10Site.getX() + 9.5, u10Site.getY() + 1.0, u10Site.getZ() + 0.5, java.util.Set.of(), 90f, -24f, false);
            }
            var boss = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (boss != null) {
                boss.snapTo(u10Site.getX() + 0.5, u10Site.getY() + 5.2, u10Site.getZ() + 0.5, -90f, 18f);
                boss.setYBodyRot(-90f);
                boss.setYHeadRot(-90f);
                boss.setNoGravity(true);
                boss.setNoAi(true);
                sl.addFreshEntity(boss);
                boss.triggerAnim("main", "aerial_combo");
                BossVfx.send(sl, VfxKind.STAGGER_SPARK, boss.getId(), boss.position().add(0, 2.2, 0), new Vec3(1, -0.35, 0), 2, 26, 2.8f);
                BossVfx.send(sl, VfxKind.SLASH, boss.getId(), boss.position().add(1.8, 2.0, 0), new Vec3(1, -0.25, 0), 2, 26, 2.6f);
            }
        });
        if (lt == 202) shot10(mc, "admiral_bow");
    }

    private static void tickU10(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule doDaylightCycle false");
            cmd(srv, "gamerule doMobSpawning false");
            setShaders(false);
            u10Site = new net.minecraft.core.BlockPos(0, 120, -18);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 124 -10 180 10");
            enableFlight(srv);
        }

        // Pass 1: Shaders OFF (t = 40..256 -> lt = 0..216)
        if (t >= 40 && t <= 256) {
            runU10Pass(mc, srv, t - 40);
        }

        // Switch Complementary Iris Shaders ON
        if (t == 262) setShaders(true);

        // Pass 2: Shaders ON (t = 302..518 -> lt = 0..216)
        if (t >= 302 && t <= 518) {
            runU10Pass(mc, srv, t - 302);
        }

        if (t == 528) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U10 complete (all 14 nopack + pack shots), quitting");
            mc.stop();
        }
    }


    private static java.util.UUID u11ShipUuid = null;

    private static com.noctra.zuckerwars.entity.airship.AirshipEntity findU11Ship(ServerLevel sl) {
        if (u11ShipUuid != null && sl.getEntity(u11ShipUuid) instanceof com.noctra.zuckerwars.entity.airship.AirshipEntity s && s.isAlive()) {
            return s;
        }
        var ships = sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.AirshipEntity.class, new net.minecraft.world.phys.AABB(u11Site).inflate(300));
        return ships.isEmpty() ? null : ships.get(0);
    }

    private static void tpLook(IntegratedServer srv, double px, double py, double pz, double tx, double ty, double tz) {
        double dx = tx - px, dy = ty - py, dz = tz - pz;
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.max(1e-4, horiz)));
        srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            for (ServerPlayer pl : srv.getPlayerList().getPlayers()) {
                pl.getAbilities().mayfly = true;
                pl.getAbilities().flying = true;
                pl.onUpdateAbilities();
                pl.teleportTo(sl, px, py, pz, java.util.Set.of(), yaw, pitch, false);
            }
        });
    }

    private static void shot11(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u11_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] U11 shot {}: {}", fn, msg.getString()));
    }

    private static void clearU11Entities(ServerLevel sl, net.minecraft.core.BlockPos site) {
        u11ShipUuid = null;
        var box = new net.minecraft.world.phys.AABB(site).inflate(350.0);
        for (var e : sl.getEntities((net.minecraft.world.entity.Entity) null, box, x -> !(x instanceof net.minecraft.world.entity.player.Player))) {
            e.discard();
        }
    }

    private static void runU11Pass(Minecraft mc, IntegratedServer srv, int lt) {
        int sx = u11Site.getX(), sy = u11Site.getY(), sz = u11Site.getZ();

        // Scene 1 (lt 0..20): Airship 3/4 side silhouette (Victorian steampunk galleon, curved hull, bowsprit, sterncastle, 50x25 hull, 15x50 balloon 12b above, 4 ropes)
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU11Entities(sl, u11Site);
            var ship = com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (ship != null) {
                ship.snapTo(sx, sy, sz, 0f, 0f);
                sl.addFreshEntity(ship);
                u11ShipUuid = ship.getUUID();
            }
        });
        if (lt == 4) tpLook(srv, sx + 34, sy + 14, sz + 8, sx, sy + 13, sz);
        if (lt == 18) shot11(mc, "airship_side");

        // Scene 2a (lt 22..38): Airship interior — First Lower Deck showing stairs going UP to Upper Deck & stairs going DOWN to Second Lower Deck
        if (lt == 22) tpLook(srv, sx + 2.4, sy + 9.6, sz + 1.0, sx - 0.2, sy + 9.0, sz - 4.5);
        if (lt == 36) shot11(mc, "airship_interior");

        // Scene 2b (lt 40..56): Airship interior — Second Lower Deck (Y=8) & stairs descending from First Lower Deck
        if (lt == 40) tpLook(srv, sx + 2.2, sy + 5.6, sz + 1.2, sx, sy + 5.8, sz - 4.8);
        if (lt == 54) shot11(mc, "airship_lower_deck2");

        // Scene 3a (lt 58..76): Airship upper deck turrets mounted on hardpoints
        if (lt == 58) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU11Ship(sl);
            if (ship != null) {
                // Upper deck corners & bow/stern
                ship.mountCraftableTurret(sl, 0, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), null);
                ship.mountCraftableTurret(sl, 1, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), null);
                ship.mountCraftableTurret(sl, 4, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), null);
                ship.mountCraftableTurret(sl, 5, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), null);
                // First lower deck starboard broadside hardpoints (slots 16..23) & port broadside (slots 8..11)
                ship.mountCraftableTurret(sl, 16, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), null);
                ship.mountCraftableTurret(sl, 17, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), null);
                ship.mountCraftableTurret(sl, 18, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), null);
                ship.mountCraftableTurret(sl, 19, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), null);
                ship.mountCraftableTurret(sl, 20, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), null);
                ship.mountCraftableTurret(sl, 21, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), null);
                ship.mountCraftableTurret(sl, 8,  new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), null);
                ship.mountCraftableTurret(sl, 9,  new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), null);
            }
        });
        if (lt == 62) tpLook(srv, sx + 8, sy + 17, sz - 17, sx, sy + 12.5, sz - 9);
        if (lt == 74) shot11(mc, "airship_turrets");

        // Scene 3b (lt 78..94): First lower deck side hardpoints with turrets mounted facing outward
        if (lt == 78) tpLook(srv, sx + 9.5, sy + 9.4, sz - 7.0, sx + 3.6, sy + 8.6, sz + 1.5);
        if (lt == 92) shot11(mc, "airship_lower_turrets");

        // Scene 4 (lt 96..132): Ramp lowered via redstone (wait 32 ticks so ramp finishes swinging down to 50 deg walkable incline!)
        if (lt == 96) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU11Ship(sl);
            if (ship != null) {
                ship.getVirtualLevel().setBlock(com.noctra.zuckerwars.entity.airship.AirshipRedstoneBridge.Terminal.RAMP_CONTROL.localPos, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            }
        });
        if (lt == 100) tpLook(srv, sx + 20, sy + 12, sz + 12, sx + 6.5, sy + 8, sz);
        if (lt == 130) shot11(mc, "airship_ramp");

        // Scene 5 (lt 134..156): Low-health (<25%) towering dark smoke, roaring fire, cascading sparks + pulsing red alarm strobes
        if (lt == 134) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU11Ship(sl);
            if (ship != null) {
                ship.setAirshipHealth(120.0f); // 12% HP -> critical smoke, fire & sparks
                ship.getVirtualLevel().setBlock(com.noctra.zuckerwars.entity.airship.AirshipRedstoneBridge.Terminal.SHIP_ALARM.localPos, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            }
        });
        if (lt == 138) tpLook(srv, sx + 18, sy + 20, sz + 16, sx, sy + 13, sz + 2);
        if (lt == 154) shot11(mc, "airship_damage");

        // Scene 6 (lt 158..182): Stern thrust & speed VFX while accelerating forward (camera directly behind stern!)
        if (lt == 158) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU11Ship(sl);
            if (ship != null) {
                ship.setAirshipHealth(1000.0f);
                ship.setAlarmActive(false);
                // Pilot from Captain's Wheel with elytra Shift boost!
                if (!srv.getPlayerList().getPlayers().isEmpty()) {
                    ServerPlayer pl = srv.getPlayerList().getPlayers().get(0);
                    ship.applyManualButtons(true, false, false, false, false, false);
                }
                for (int k = 0; k < 40; k++) {
                    ship.applyManualButtons(true, false, false, false, false, false);
                    ship.tick();
                }
            }
        });
        if (lt >= 159 && lt <= 178) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU11Ship(sl);
            if (ship != null) {
                ship.applyManualButtons(true, false, false, false, false, false);
                double px = ship.getX() + 10.0, py = ship.getY() + 11.0, pz = ship.getZ() - 26.0;
                double tx = ship.getX(), ty = ship.getY() + 9.0, tz = ship.getZ() - 12.0;
                double dx = tx - px, dy = ty - py, dz = tz - pz;
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.max(1e-4, Math.hypot(dx, dz))));
                for (ServerPlayer pl : srv.getPlayerList().getPlayers()) {
                    pl.getAbilities().mayfly = true;
                    pl.getAbilities().flying = true;
                    pl.onUpdateAbilities();
                    pl.teleportTo(sl, px, py, pz, java.util.Set.of(), yaw, pitch, false);
                }
            }
        });
        if (lt == 178) shot11(mc, "airship_thrust");

        // Scene 7 (lt 184..210): AI Sentry Cannon placed & firing vivid blue plasma lightning orb (NO white IMPACT_FLASH!)
        if (lt == 184) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU11Entities(sl, u11Site);
            buildU10Platform(sl, u11Site);
            var cp = u11Site.offset(0, 0, 0);
            sl.setBlock(cp, com.noctra.zuckerwars.registry.ModBlocks.AI_SENTRY_CANNON.get().defaultBlockState(), 3);
            sl.setBlock(cp.east(), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            if (sl.getBlockEntity(cp) instanceof com.noctra.zuckerwars.block.turret.AiSentryCannonBlockEntity cbe) {
                cbe.getAmmo().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BLOCK, 16));
                cbe.ensureCannonSpawned();
                cbe.syncPower(true);
            }
        });
        if (lt == 188) tpLook(srv, sx + 7.2, sy + 3.6, sz + 3.2, sx + 0.5, sy + 2.0, sz - 2.2);
        if (lt == 190) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var orb = com.noctra.zuckerwars.registry.ModEntities.PLASMA_CANNON_ORB.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (orb != null) {
                orb.setPos(sx + 0.5, sy + 2.4, sz - 4.0);
                orb.setDeltaMovement(0, 0.0, -0.01);
                orb.setNoGravity(true);
                sl.addFreshEntity(orb);
            }
        });
        if (lt == 204) shot11(mc, "cannon_firing");

        // Scene 8 (lt 212..228): AI Sentry Cannon Dispenser-style Iron Block GUI
        if (lt == 214) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var cp = u11Site.offset(0, 0, 0);
            if (!srv.getPlayerList().getPlayers().isEmpty() && sl.getBlockEntity(cp) instanceof com.noctra.zuckerwars.block.turret.AiSentryCannonBlockEntity cbe) {
                ServerPlayer player = srv.getPlayerList().getPlayers().get(0);
                player.openMenu(cbe, buf -> {
                    buf.writeBoolean(true);
                    buf.writeBlockPos(cp);
                    buf.writeInt(-1);
                });
            }
        });
        if (lt == 222) shot11(mc, "cannon_gui");
        if (lt == 226 && mc.player != null) mc.player.closeContainer();

        // Scene 9 (lt 230..250): Grand Admiral riding & controlling Enderborg Dragon
        if (lt == 230) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            sl.setBlock(u11Site, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            sl.setBlock(u11Site.east(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            clearU11Entities(sl, u11Site);
            var boss = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (boss != null) {
                boss.snapTo(sx, sy + 6, sz, 0f, 0f);
                sl.addFreshEntity(boss);
                boss.enterPhase4(sl);
                if (boss.getVehicle() instanceof com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg drg) {
                    drg.setNoAi(true);
                    drg.setNoGravity(true);
                    drg.snapTo(sx, sy + 6, sz, 180f, 0f);
                }
                boss.setNoAi(true);
            }
        });
        if (lt == 234) tpLook(srv, sx + 11.5, sy + 10.5, sz + 13.5, sx, sy + 8.0, sz);
        if (lt == 238) shot11(mc, "admiral_dragon_a");
        if (lt == 246) shot11(mc, "admiral_dragon");

        // Scene 10 (lt 252..270): Enderborg Dragon attack animation (plasma breath + bite/tail VFX)
        if (lt == 252) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var dragons = sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg.class, new net.minecraft.world.phys.AABB(u11Site).inflate(60));
            if (!dragons.isEmpty()) {
                var drg = dragons.get(0);
                drg.triggerAnim("action", "breath_attack");
                BossVfx.send(sl, VfxKind.PHASE4_LASER, drg.getId(), drg.getEyePosition(), new Vec3(0, -1.5, 12.0), 3, 24, 3.0f);
                BossVfx.send(sl, VfxKind.SHOCKWAVE, drg.getId(), drg.position(), Vec3.ZERO, 2, 24, 5.0f);
            }
        });
        if (lt == 264) shot11(mc, "dragon_attack");
    }

    private static void tickU11(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            cmd(srv, "gamerule doDaylightCycle false");
            cmd(srv, "gamerule doMobSpawning false");
            setShaders(false);
            u11Site = new net.minecraft.core.BlockPos(0, 130, -18);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 134 -10 180 10");
            enableFlight(srv);
        }
        if (t >= 30 && t <= 300) runU11Pass(mc, srv, t - 30);
        if (t == 306) setShaders(true);
        if (t >= 346 && t <= 616) runU11Pass(mc, srv, t - 346);
        if (t == 624) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U11 complete (all 24 nopack + pack shots), quitting");
            mc.stop();
        }
    }


    private static java.util.UUID u11cCrew = null;

    private static void shotC(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u11c_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("[Zuckerwars devAutoTest] U11C shot {}: {}", fn, msg.getString()));
    }

    private static void u11cMenu(Minecraft mc, ServerPlayer pl, com.noctra.zuckerwars.entity.airship.AirshipEntity ship, int tab) {
        pl.openMenu(new net.minecraft.world.SimpleMenuProvider(
            (id, inv, p) -> new com.noctra.zuckerwars.entity.airship.AirshipMenu(id, inv, ship),
            net.minecraft.network.chat.Component.translatable("entity.zuckerwars.scu_airship_galleon")), buf -> buf.writeInt(ship.getId()));
    }

    /** t51u screenshots: front/back facing, saddle, menu tabs, crew on moving deck, HV turret. */
    private static void runU11CPass(Minecraft mc, IntegratedServer srv, int lt) {
        int sx = 0, sy = 140, sz = -18;
        var site = new net.minecraft.core.BlockPos(sx, sy, sz);
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU11Entities(sl, site);
            var ship = com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (ship != null) {
                ship.snapTo(sx + 0.5, sy, sz + 0.5, 0f, 0f);
                sl.addFreshEntity(ship);
                u11ShipUuid = ship.getUUID();
                ship.getFuel().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 64));
                ship.getFuel().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 10));
                ship.getFuel().setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAVA_BUCKET));
            }
        });
        // Front: ship travels toward -Z at yaw 0, so the bow should face the camera placed at -Z
        if (lt == 4) tpLook(srv, sx + 0.5, sy + 16, sz - 34, sx + 0.5, sy + 12, sz);
        if (lt == 18) shotC(mc, "airship_front");
        // Back: camera at +Z
        if (lt == 22) tpLook(srv, sx + 0.5, sy + 16, sz + 34, sx + 0.5, sy + 12, sz);
        if (lt == 36) shotC(mc, "airship_back");
        // Saddle area at the wheel (helm at local +7)
        if (lt == 40) tpLook(srv, sx + 0.5, sy + 14.2, sz + 0.5 + 3.2, sx + 0.5, sy + 13.0, sz + 7.0);
        if (lt == 54) shotC(mc, "saddle_wheel");
        // Menu tabs
        String[] tabs = { "menu_redstone", "menu_hardpoints", "menu_ramp_alarm", "menu_speed", "menu_fuel", "menu_autopilot" };
        for (int i = 0; i < 6; i++) {
            int base = 58 + i * 14;
            final int ti = i;
            if (lt == base) srv.execute(() -> {
                var ship = findU11Ship(srv.overworld());
                var pls = srv.getPlayerList().getPlayers();
                if (ship != null && !pls.isEmpty()) {
                    var pl = pls.get(0);
                    var near = ship.localToWorld(new net.minecraft.world.phys.Vec3(0, 12, 5));
                    pl.teleportTo(srv.overworld(), near.x, near.y, near.z, java.util.Set.of(), 0f, 20f, false);
                    u11cMenu(mc, pl, ship, ti);
                }
            });
            if (lt == base + 3) mc.execute(() -> {
                if (mc.gui.screen() instanceof com.noctra.zuckerwars.client.airship.AirshipScreen as) as.devSetTab(ti);
            });
            if (lt == base + 10) shotC(mc, tabs[i]);
        }
        // Crew standing on moving deck
        if (lt == 144) {
            mc.execute(() -> mc.player.closeContainer());
            srv.execute(() -> {
                var ship = findU11Ship(srv.overworld());
                if (ship == null) return;
                var pls = srv.getPlayerList().getPlayers();
                var pl = pls.get(0);
                pl.closeContainer();
                var d = ship.localToWorld(new net.minecraft.world.phys.Vec3(1.5, 12.0, -2.0));
                pl.teleportTo(srv.overworld(), d.x, d.y, d.z, java.util.Set.of(), 180f, 0f, false);
                pl.getAbilities().flying = false;
                pl.onUpdateAbilities();
                ship.setAutopilot(true);
                var m = net.minecraft.world.entity.EntityTypes.MANNEQUIN.create(srv.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (m != null) {
                    var c = ship.localToWorld(new net.minecraft.world.phys.Vec3(-1.5, 12.0, -1.0));
                    m.snapTo(c.x, c.y, c.z, 180f, 0f);
                    m.setInvulnerable(true);
                    m.setNoGravity(true);
                    srv.overworld().addFreshEntity(m);
                    u11cCrew = m.getUUID();
                }
            });
        }
        if (lt == 150) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            if (ship == null) return;
            var c = ship.localToWorld(new net.minecraft.world.phys.Vec3(0.0, 13.0, -1.0));
            for (ServerPlayer pl : srv.getPlayerList().getPlayers()) {
                double px = c.x + 8.0, py = c.y + 5.0, pz = c.z - 8.0;
                double dx = c.x - px, dy = c.y - py, dz = c.z - pz;
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz)));
                pl.getAbilities().flying = true;
                pl.onUpdateAbilities();
                pl.teleportTo(srv.overworld(), px, py, pz, java.util.Set.of(), yaw, pitch, false);
            }
        });
        if (lt >= 146 && lt <= 170) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            if (ship == null || u11cCrew == null) return;
            var e = srv.overworld().getEntity(u11cCrew);
            if (e != null) {
                var c = ship.localToWorld(new net.minecraft.world.phys.Vec3(-1.5, 12.0, -1.0));
                e.snapTo(c.x, c.y, c.z, ship.getYRot(), 0f);
            }
        });
        if (lt == 170) shotC(mc, "moving_deck_player");
        // HV turret
        if (lt == 174) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU11Ship(sl);
            if (ship != null) ship.setAutopilot(false);
            clearU11Entities(sl, site);
            buildU10Platform(sl, site);
            var t = com.noctra.zuckerwars.registry.ModEntities.HIGH_VOLTAGE_SENTRY_TURRET.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (t != null) {
                t.snapTo(sx + 0.5, sy, sz + 0.5, 180f, 0f);
                sl.addFreshEntity(t);
            }
        });
        if (lt == 178) tpLook(srv, sx + 0.5, sy + 2.6, sz + 6.5, sx + 0.5, sy + 1.0, sz + 0.5);
        if (lt == 190) shotC(mc, "hv_turret");
        if (lt == 192) tpLook(srv, sx + 0.5, sy + 2.0, sz + 3.6, sx + 0.5, sy + 1.0, sz + 0.5);
        if (lt == 202) shotC(mc, "hv_turret_close");
    }

    private static double u11dStartZ = 0, u11dCruiseZ = 0;
    private static net.neoforged.neoforge.common.util.FakePlayer u11dFake = null;
    /** A fake pilot so the real (camera) player is not locked to the helm during screenshots. */
    private static net.minecraft.world.entity.player.Player u11dPilot(ServerLevel sl) {
        if (u11dFake == null || u11dFake.level() != sl) {
            u11dFake = net.neoforged.neoforge.common.util.FakePlayerFactory.get(sl, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("zw-u11d-pilot".getBytes()), "zw_pilot"));
        }
        return u11dFake;
    }

    private static void u11dLookLocal(IntegratedServer srv, com.noctra.zuckerwars.entity.airship.AirshipEntity ship,
                                      double px, double py, double pz, double tx, double ty, double tz) {
        var p = ship.localToWorld(new net.minecraft.world.phys.Vec3(px, py, pz));
        var t = ship.localToWorld(new net.minecraft.world.phys.Vec3(tx, ty, tz));
        tpLook(srv, p.x, p.y, p.z, t.x, t.y, t.z);
    }

    /** u11d: interior alignment after the 180-degree model flip, bow vs travel direction, cruise and Shift boost. */
    private static void runU11DScenes(Minecraft mc, IntegratedServer srv, int lt) {
        int sx = 0, sy = 140, sz = -18;
        var site = new net.minecraft.core.BlockPos(sx, sy, sz);
        if (lt == 204) {
            mc.execute(() -> mc.player.closeContainer());
            srv.execute(() -> {
                ServerLevel sl = srv.overworld();
                clearU11Entities(sl, site);
                var ship = com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (ship == null) return;
                ship.snapTo(sx + 0.5, sy, sz + 0.5, 0f, 0f);
                sl.addFreshEntity(ship);
                u11ShipUuid = ship.getUUID();
                ship.getFuel().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 16));
                var P = com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get();
                var H = com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get();
                var C = com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get();
                int[] slots = {0, 1, 2, 3, 4, 5, 6, 7, 9, 11, 13, 17, 19, 21};
                for (int i = 0; i < slots.length; i++) {
                    var it = (i % 3 == 0) ? P : (i % 3 == 1 ? H : C);
                    ship.mountCraftableTurret(sl, slots[i], new net.minecraft.world.item.ItemStack(it), null);
                }
                ship.setRampDeployed(true);
            });
        }
        // Helm from the bow side of the upper deck, looking aft (+Z)
        if (lt == 208) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) u11dLookLocal(srv, ship, 1.6, 13.7, 2.6, 0.0, 13.2, 7.2); });
        if (lt == 220) shotC(mc, "interior_helm");
        // Upper deck looking forward (-Z) toward the stair opening to lower deck 1 and the bow
        if (lt == 224) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) u11dLookLocal(srv, ship, 2.6, 13.8, 4.5, 0.0, 11.6, -4.5); });
        if (lt == 236) shotC(mc, "interior_upper_stairs");
        // Lower deck 1 looking aft at the stairs down to lower deck 2
        if (lt == 240) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) u11dLookLocal(srv, ship, 2.3, 9.7, -6.5, -0.2, 8.6, 3.0); });
        if (lt == 252) shotC(mc, "interior_lower1");
        // Lower deck 2 looking aft along the stairs
        if (lt == 256) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) u11dLookLocal(srv, ship, 2.0, 5.7, -1.0, 0.0, 5.6, 6.5); });
        if (lt == 268) shotC(mc, "interior_lower2");
        // Lower deck 1 broadside hardpoints (starboard)
        if (lt == 272) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) u11dLookLocal(srv, ship, -2.4, 9.7, -7.5, 3.6, 8.8, 1.5); });
        if (lt == 284) shotC(mc, "interior_hardpoints");
        // Deployed starboard ramp from outside
        if (lt == 288) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) { ship.setRampDeployed(true); u11dLookLocal(srv, ship, 19.0, 15.0, 11.0, 7.0, 6.5, 0.0); } });
        if (lt == 300) { shotC(mc, "ramp_deployed"); srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            var pls = srv.getPlayerList().getPlayers();
            if (ship != null && !pls.isEmpty()) LOGGER.info("[Zuckerwars devAutoTest] U11D ramp shot: ramp={} cam={} ship={} yaw={}", ship.isRampDeployed(), pls.get(0).position(), ship.position(), ship.getYRot());
        }); }
        // Bow hardpoints from ahead (-Z): bow should face the camera
        if (lt == 304) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) { ship.setRampDeployed(false); u11dLookLocal(srv, ship, 7.0, 17.0, -24.0, 0.0, 12.5, -9.0); } });
        if (lt == 316) shotC(mc, "bow_hardpoints");
        // Controlled cruise (no Shift): log displacement vs yaw, side view
        if (lt == 320) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            var pls = srv.getPlayerList().getPlayers();
            if (ship == null || pls.isEmpty()) return;
            ship.applyManualButtons(true, false, false, false, false, false);
            u11dStartZ = ship.getZ();
        });
        if (lt >= 321 && lt <= 360) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            if (ship != null) ship.applyManualButtons(true, false, false, false, false, false);
        });
        if (lt == 326) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) u11dLookLocal(srv, ship, 30.0, 15.0, -4.0, 0.0, 11.0, 0.0); });
        if (lt == 358) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            if (ship == null) return;
            u11dCruiseZ = ship.getZ();
            var f = ship.getLookAngle();
            LOGGER.info("[Zuckerwars devAutoTest] U11D cruise(no Shift): dz={} yaw={} forward=({}, {}) boosting={} throttle={}",
                String.format("%.2f", ship.getZ() - u11dStartZ), String.format("%.1f", ship.getYRot()),
                String.format("%.2f", f.x), String.format("%.2f", f.z), ship.isBoosting(), String.format("%.2f", ship.getThrottle()));
        });
        if (lt == 359) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) { ship.applyManualButtons(false, false, false, false, false, false); u11dLookLocal(srv, ship, 30.0, 15.0, -4.0, 0.0, 11.0, 0.0); } });
        if (lt == 360) shotC(mc, "cruise_side");
        // Shift boost: stern view of boost thrust
        if (lt == 361) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            var pls = srv.getPlayerList().getPlayers();
            if (ship != null) { ship.applyManualButtons(true, false, false, false, false, false); u11dCruiseZ = ship.getZ(); }
        });
        if (lt >= 362 && lt <= 392) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            if (ship != null) ship.applyManualButtons(true, false, false, false, false, false);
        });
        if (lt == 364) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) u11dLookLocal(srv, ship, 9.0, 13.0, 30.0, 0.0, 8.0, 12.0); });
        if (lt == 390) srv.execute(() -> {
            var ship = findU11Ship(srv.overworld());
            if (ship == null) return;
            LOGGER.info("[Zuckerwars devAutoTest] U11D boost(Shift): dz since cruise end={} speed={} b/s boosting={} throttle={}",
                String.format("%.2f", ship.getZ() - u11dCruiseZ), String.format("%.2f", ship.getDeltaMovement().horizontalDistance() * 20.0),
                ship.isBoosting(), String.format("%.2f", ship.getThrottle()));
        });
        if (lt == 392) shotC(mc, "boost_stern");
        if (lt == 396) srv.execute(() -> { var ship = findU11Ship(srv.overworld()); if (ship != null) ship.applyManualButtons(false, false, false, false, false, false); });
    }

    private static void tickU11C(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            setShaders(false);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 144 -10 180 10");
            enableFlight(srv);
        }
        if (t >= 90 && t <= 300) runU11CPass(mc, srv, t - 90);
        if (t >= 90 && t <= 490) runU11DScenes(mc, srv, t - 90);
        if (t == 496) setShaders(true);
        if (t >= 536 && t <= 746) runU11CPass(mc, srv, t - 536);
        if (t >= 536 && t <= 936) runU11DScenes(mc, srv, t - 536);
        if (t == 944) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U11C complete, quitting");
            mc.stop();
        }
    }


    private static void shotU12(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u12_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1,
            msg -> LOGGER.info("[Zuckerwars devAutoTest] U12 shot {}: {}", fn, msg.getString()));
    }

    private static void u12LookLocal(IntegratedServer srv, com.noctra.zuckerwars.entity.airship.AirshipEntity ship,
                                     double lx, double ly, double lz, double tx, double ty, double tz) {
        ServerLevel sl = srv.overworld();
        Vec3 cam = ship.localToWorld(new Vec3(lx, ly, lz));
        Vec3 tgt = ship.localToWorld(new Vec3(tx, ty, tz));
        double dx = tgt.x - cam.x, dy = tgt.y - cam.y, dz = tgt.z - cam.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.max(1e-4, Math.hypot(dx, dz))));
        for (ServerPlayer pl : srv.getPlayerList().getPlayers()) {
            pl.getAbilities().mayfly = true;
            pl.getAbilities().flying = true;
            pl.onUpdateAbilities();
            pl.teleportTo(sl, cam.x, cam.y, cam.z, java.util.Set.of(), yaw, pitch, false);
        }
    }

    private static void runU12Pass(Minecraft mc, IntegratedServer srv, int lt) {
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.AirshipEntity.class, new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400))) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.AiSentryCannon.class, new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400))) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret.class, new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400))) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.PortableSentryTurret.class, new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400))) e.discard();
            var ship = com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (ship != null) {
                ship.snapTo(0.5, 118.0, 0.5, 0f, 0f);
                ship.getFuel().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 64));
                ship.setDestination(120, -140);
                sl.addFreshEntity(ship);
                ServerPlayer owner = srv.getPlayerList().getPlayers().isEmpty() ? null : srv.getPlayerList().getPlayers().get(0);
                // Mount turrets on bow, upper corners, and port/starboard broadsides
                ship.mountCraftableTurret(sl, 0, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), owner);
                ship.mountCraftableTurret(sl, 4, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), owner);
                ship.mountCraftableTurret(sl, 5, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), owner);
                ship.mountCraftableTurret(sl, 8, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), owner);
                ship.mountCraftableTurret(sl, 10, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), owner);
                ship.mountCraftableTurret(sl, 16, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), owner);
                ship.tick();
                u12LookLocal(srv, ship, 38.0, 14.0, 0.0, 0.0, 10.0, 0.0);
            }
        });
        if (lt == 18) shotU12(mc, "exterior_side");

        // Front (bow) view
        if (lt == 22) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, 8.0, 14.0, -34.0, 0.0, 9.0, -8.0); });
        if (lt == 36) shotU12(mc, "exterior_front");

        // Back (stern) view
        if (lt == 40) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, -8.0, 14.0, 34.0, 0.0, 9.0, 8.0); });
        if (lt == 54) shotU12(mc, "exterior_back");

        // Interior Captain's Cabin (Lower Floor Y=2..5, Z=+9..+17) with 4 chests
        if (lt == 58) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, 0.0, 3.0, 10.2, 0.0, 2.6, 16.0); });
        if (lt == 72) shotU12(mc, "interior_cabin_chests");

        // Interior Middle Floor / Gun Deck (Y=5..8, 3b tall)
        if (lt == 76) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, 0.0, 6.2, -13.0, 0.0, 5.8, 4.0); });
        if (lt == 90) shotU12(mc, "interior_gundeck");

        // Upper deck with 1-block rails, wheel, and bow hardpoints
        if (lt == 94) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, 2.2, 9.6, 14.0, -1.5, 8.4, -4.0); });
        if (lt == 108) shotU12(mc, "upper_deck_rails");

        // Navigation Map Screen (Tab 0) & Manual Control Tab (Tab 1)
        if (lt == 112) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                Vec3 near = s.localToWorld(new Vec3(0.0, 8.0, 10.5));
                sp.teleportTo(srv.overworld(), near.x, near.y, near.z, java.util.Set.of(), 180f, 0f, false);
                s.openNavMenu(sp);
            }
        });
        if (lt == 128) shotU12(mc, "nav_map");
        if (lt == 132) {
            if (mc.gui.screen() instanceof com.noctra.zuckerwars.client.airship.AirshipNavScreen scr) scr.devSetTab(1);
        }
        if (lt == 142) shotU12(mc, "manual_control");
        if (lt == 146) if (mc.player != null) mc.player.closeContainer();

        // Mounted Turret Inventory with <- 30° / +30° -> rotation buttons
        if (lt == 150) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                var turret = s.getMountedTurret(srv.overworld(), 4);
                if (turret instanceof net.minecraft.world.MenuProvider mp) {
                    Vec3 near = turret.position().add(0, 0, 1.5);
                    sp.teleportTo(srv.overworld(), near.x, near.y, near.z, java.util.Set.of(), 0f, 0f, false);
                    sp.openMenu(mp, buf -> {
                        buf.writeBoolean(false);
                        buf.writeBlockPos(net.minecraft.core.BlockPos.ZERO);
                        buf.writeInt(turret.getId());
                    });
                }
            }
        });
        if (lt == 164) shotU12(mc, "turret_menu");
        if (lt == 168) if (mc.player != null) mc.player.closeContainer();

        // Moving deck + player standing on deck + Iris stern thrust VFX
        if (lt == 172) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                Vec3 deck = s.localToWorld(new Vec3(0.0, 8.0, 6.0));
                sp.teleportTo(srv.overworld(), deck.x, deck.y, deck.z, java.util.Set.of(), 180f, 12f, false);
                s.applyManualButtons(true, false, false, false, false, false);
            }
        });
        if (lt >= 173 && lt <= 198) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null) s.applyManualButtons(true, false, false, false, false, false);
        });
        if (lt == 196) shotU12(mc, "moving_deck_player");
        if (lt == 199) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null) {
                s.applyManualButtons(false, false, false, false, false, false);
                // Land cleanly on ground & open side ramp automatically
                ServerLevel sl = srv.overworld();
                int gy = s.sampleHullFootprintMaxY(sl, net.minecraft.util.Mth.floor(s.getX()), net.minecraft.util.Mth.floor(s.getZ()));
                s.setPos(s.getX(), gy + 1.0, s.getZ());
                s.startLanding(com.noctra.zuckerwars.entity.airship.AirshipEntity.LandingMode.BENEATH);
            }
        });
        if (lt == 235) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null) u12LookLocal(srv, s, -22.0, 8.5, 9.0, -6.0, 3.5, 0.0);
        });
        if (lt == 250) shotU12(mc, "landed_ramp");
    }

    private static void tickU12(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            setShaders(false);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 130 -10 180 10");
            enableFlight(srv);
        }
        if (t >= 60 && t <= 315) runU12Pass(mc, srv, t - 60);
        if (t == 325) setShaders(true);
        if (t >= 375 && t <= 630) runU12Pass(mc, srv, t - 375);
        if (t == 640) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U12 complete, quitting");
            mc.stop();
        }
    }

    private static void shotU13(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u13_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1,
            msg -> LOGGER.info("[Zuckerwars devAutoTest] U13 shot {}: {}", fn, msg.getString()));
    }

    private static void u13Tab(Minecraft mc, int tab) {
        if (mc.gui.screen() instanceof com.noctra.zuckerwars.client.airship.AirshipNavScreen scr) scr.devSetTab(tab);
    }

    private static void runU13Pass(Minecraft mc, IntegratedServer srv, int lt) {
        if (lt == 0) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            net.minecraft.world.phys.AABB big = new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400);
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.AirshipEntity.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.AiSentryCannon.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.PortableSentryTurret.class, big)) e.discard();
            var ship = com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (ship != null) {
                ship.snapTo(0.5, 118.0, 0.5, 0f, 0f);
                ship.getFuel().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 64));
                ship.setDestination(120, -140);
                sl.addFreshEntity(ship);
                ServerPlayer owner = srv.getPlayerList().getPlayers().isEmpty() ? null : srv.getPlayerList().getPlayers().get(0);
                ship.mountCraftableTurret(sl, 0, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.PORTABLE_AI_SENTRY_TURRET.get()), owner);
                ship.mountCraftableTurret(sl, 4, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), owner);
                ship.mountCraftableTurret(sl, 5, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get()), owner);
                ship.mountCraftableTurret(sl, 16, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.AI_SENTRY_CANNON.get()), owner);
                ship.setAirshipHealth(640f);
                ship.getRepairStorage().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 64));
                ship.getRepairStorage().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SPRUCE_PLANKS, 64));
                ship.getRepairStorage().setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 20));
                ship.getShipStorage().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 12));
                ship.getShipStorage().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 30));
                ship.getAmmoStorage().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 64));
                ship.getAmmoStorage().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BLOCK, 32));
                ship.getFuel().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 48));
                ship.getFuel().setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAVA_BUCKET));
                ship.tick();
                u12LookLocal(srv, ship, 40.0, 16.0, 0.0, 0.0, 11.0, 0.0);
            }
        });
        if (lt == 18) shotU13(mc, "exterior_side_posts");
        if (lt == 22) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, 14.0, 15.0, -40.0, 0.0, 9.0, -12.0); });
        if (lt == 36) shotU13(mc, "bow_front");
        if (lt == 40) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, 22.0, 13.0, -30.0, 0.0, 9.0, -14.0); });
        if (lt == 54) shotU13(mc, "bow_side_front");
        if (lt == 58) srv.execute(() -> { var s = findU11Ship(srv.overworld()); if (s != null) u12LookLocal(srv, s, 26.0, 17.0, -4.0, 0.0, 11.0, -6.0); });
        if (lt == 72) shotU13(mc, "posts_side_close");

        // Wheel menu tabs
        if (lt == 76) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                Vec3 near = s.localToWorld(new Vec3(0.0, 8.0, 10.5));
                sp.teleportTo(srv.overworld(), near.x, near.y, near.z, java.util.Set.of(), 180f, 0f, false);
                s.openNavMenu(sp);
            }
        });
        if (lt == 90) shotU13(mc, "tab_nav_map");
        if (lt == 94) u13Tab(mc, 2);
        if (lt == 104) shotU13(mc, "tab_health_status");
        if (lt == 108) u13Tab(mc, 3);
        if (lt == 118) shotU13(mc, "tab_ship_inventory");
        if (lt == 122) u13Tab(mc, 4);
        if (lt == 132) shotU13(mc, "tab_ammunition");
        if (lt == 136) u13Tab(mc, 5);
        if (lt == 146) shotU13(mc, "tab_turret_targeting");
        if (lt == 150) u13Tab(mc, 1);
        if (lt == 158) shotU13(mc, "tab_manual_control");
        if (lt >= 159 && lt <= 161) u13Tab(mc, 6);
        if (lt == 162) shotU13(mc, "tab_fuel");
        if (lt == 168) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                Vec3 near = s.localToWorld(new Vec3(0.0, 8.0, 10.5));
                sp.teleportTo(srv.overworld(), near.x, near.y, near.z, java.util.Set.of(), 180f, 0f, false);
                s.openNavMenu(sp);
            }
        });
        if (lt >= 170 && lt <= 172) u13Tab(mc, 6);
        if (lt == 172) shotU13(mc, "tab_fuel_reopen");
        if (lt == 173) if (mc.player != null) mc.player.closeContainer();

        // Mounted turret inventory with Remove Turret button
        if (lt == 164) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                var turret = s.getMountedTurret(srv.overworld(), 4);
                if (turret instanceof net.minecraft.world.MenuProvider mp) {
                    Vec3 near = turret.position().add(0, 0, 1.5);
                    sp.teleportTo(srv.overworld(), near.x, near.y, near.z, java.util.Set.of(), 0f, 0f, false);
                    sp.openMenu(mp, buf -> {
                        buf.writeBoolean(false);
                        buf.writeBlockPos(net.minecraft.core.BlockPos.ZERO);
                        buf.writeInt(turret.getId());
                    });
                }
            }
        });
        if (lt == 178) shotU13(mc, "turret_menu_remove");
        if (lt == 182) if (mc.player != null) mc.player.closeContainer();

        // Land, deploy ramp, stand player on the ramp, look from the side
        if (lt == 186) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null) {
                ServerLevel sl = srv.overworld();
                int gy = s.sampleHullFootprintMaxY(sl, net.minecraft.util.Mth.floor(s.getX()), net.minecraft.util.Mth.floor(s.getZ()));
                s.setPos(s.getX(), gy + 1.0, s.getZ());
                s.setRampDeployed(true);
            }
        });
        if (lt == 196) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                Vec3 rp = s.localToWorld(new Vec3(8.0, 4.0, 0.0));
                sp.teleportTo(srv.overworld(), rp.x, rp.y, rp.z, java.util.Set.of(), 90f, 0f, false);
            }
        });
        if (lt == 200) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        if (lt == 206) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
                LOGGER.info("[Zuckerwars devAutoTest] U13 ramp player local={}", s.worldToLocal(sp.position()));
                // player stands on ramp facing outward (+X); third-person camera behind shows the player on the ramp
            }
        });
        if (lt == 220) shotU13(mc, "player_on_ramp");
        if (lt == 224) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
    }

    private static void shotU14(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u14_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1,
            msg -> LOGGER.info("[Zuckerwars devAutoTest] U14 shot {}: {}", fn, msg.getString()));
    }

    private static void u14Tab(Minecraft mc, int tab) {
        if (mc.gui.screen() instanceof com.noctra.zuckerwars.client.airship.AirshipNavScreen scr) scr.devSetTab(tab);
    }

    private static void u14OpenMenu(IntegratedServer srv) {
        var s = findU11Ship(srv.overworld());
        if (s != null && !srv.getPlayerList().getPlayers().isEmpty()) {
            ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
            Vec3 near = s.localToWorld(new Vec3(0.0, 8.0, 10.5));
            sp.teleportTo(srv.overworld(), near.x, near.y, near.z, java.util.Set.of(), 180f, 0f, false);
            s.openNavMenu(sp);
        }
    }

    private static void runU14Pass(Minecraft mc, IntegratedServer srv, int lt) {
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            net.minecraft.world.phys.AABB big = new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400);
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.AirshipEntity.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.AiSentryCannon.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.turret.PortableSentryTurret.class, big)) e.discard();
            cmd(srv, "gamemode creative @a");
            // reuse U13 setup by calling the same spawn path: place ship via item command
        });
        if (lt == 2) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = ModEntities_create(sl);
            if (ship != null) {
                ship.snapTo(0.5, 110.0, 0.5, 0f, 0f);
                sl.addFreshEntity(ship);
                ship.getFuel().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 64));
                ship.getRepairStorage().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 64));
                ship.getRepairStorage().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64));
                ship.setAirshipHealth(600f);
            }
        });
        if (lt == 10) srv.execute(() -> u14OpenMenu(srv));
        if (lt == 44) shotU14(mc, "nav_map_turning_speed");
        if (lt == 46) u14Tab(mc, 2);
        if (lt == 49) shotU14(mc, "health_tab_auto_repair");
        if (lt == 50) u14Tab(mc, 5);
        if (lt == 58) shotU14(mc, "targeting_tab_new_modes");
        if (lt == 62) u14Tab(mc, 7);
        if (lt == 70) shotU14(mc, "misc_tab");
        if (lt == 74) u14Tab(mc, 1);
        if (lt == 82) shotU14(mc, "manual_tab_larger_menu");
        if (lt == 86) if (mc.player != null) mc.player.closeContainer();

        // Damage VFX on the lower decks: damage ship to critical, look from the side and from above
        if (lt == 90) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null) {
                s.setAirshipHealth(150f);
                u12LookLocal(srv, s, 30.0, 12.0, 0.0, 0.0, 5.0, 0.0);
            }
        });
        if (lt == 104) shotU14(mc, "damage_vfx_side");
        if (lt == 108) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null) u12LookLocal(srv, s, 4.0, 34.0, 26.0, 0.0, 6.0, 0.0);
        });
        if (lt == 120) shotU14(mc, "damage_vfx_high_angle");

        // Forced landing at 0 health: place ship 15 blocks above open terrain (away from any overhead test platform) so it descends at 5 b/s for 60 ticks and grounds cleanly
        if (lt == 124) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var s = findU11Ship(sl);
            if (s != null) {
                int gx = -120, gz = -120;
                sl.getChunk(gx >> 4, gz >> 4);
                int ground = s.sampleHullFootprintMaxY(sl, gx, gz);
                s.snapTo(gx + 0.5, ground + 15.0, gz + 0.5, 0f, 0f);
                s.setAirshipHealth(0f);
                LOGGER.info("[Zuckerwars devAutoTest] U14 forced landing start y={} targetGround={}", s.getY(), ground);
                u12LookLocal(srv, s, 28.0, 8.0, 18.0, 0.0, 3.0, 0.0);
            }
        });
        if (lt == 144) srv.execute(() -> {
            var s = findU11Ship(srv.overworld());
            if (s != null) LOGGER.info("[Zuckerwars devAutoTest] U14 forced landing mid state={} y={}", s.isForcedLanding() ? "descending" : (s.isForcedLanded() ? "landed" : "none"), s.getY());
        });
        if (lt == 200) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var s = findU11Ship(sl);
            if (s != null) {
                int ground = s.sampleHullFootprintMaxYBelow(sl, net.minecraft.util.Mth.floor(s.getX()), net.minecraft.util.Mth.floor(s.getZ()), s.getY());
                LOGGER.info("[Zuckerwars devAutoTest] U14 forced landing end state={} y={} ground={} ramp={}", s.isForcedLanding() ? "descending" : (s.isForcedLanded() ? "landed" : "none"), s.getY(), ground, s.isRampDeployed());
                u12LookLocal(srv, s, 26.0, 7.0, 18.0, 0.0, 3.0, 0.0);
            }
        });
        if (lt == 216) shotU14(mc, "forced_landing_grounded");
    }

    private static com.noctra.zuckerwars.entity.airship.AirshipEntity ModEntities_create(ServerLevel sl) {
        return com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
    }


    private static final boolean U16 = Boolean.getBoolean("zuckerwars.devAutoTest.u16");

    private static void shotU16(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u16_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1,
            msg -> LOGGER.info("[Zuckerwars devAutoTest] U16 shot {}: {}", fn, msg.getString()));
    }

    private static void logU16Music(String when) {
        LOGGER.info("[Zuckerwars devAutoTest] U16 music {}: livingInRange={} hasInstance={} audible={} starts={}", when,
            com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.livingInRange(),
            com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.hasInstance(),
            com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.audible(),
            com.noctra.zuckerwars.client.airship.ZbGalleonMusicClient.starts);
    }

    private static void clearU16(ServerLevel sl) {
        var big = new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400);
        for (var e : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, big)) {
            if (!(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
        }
    }

    private static com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity spawnU16Ship(ServerLevel sl, double x, double y, double z) {
        var ship = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get()
            .create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (ship != null) {
            ship.snapTo(x, y, z, 0f, 0f);
            sl.addFreshEntity(ship);
            ship.ensureWeaponsMounted(sl);
        }
        return ship;
    }

    private static void runU16Pass(Minecraft mc, IntegratedServer srv, int lt) {
        srv.execute(() -> { // survival mode drops flight; keep the camera hovering
            for (var pl : srv.getPlayerList().getPlayers()) {
                if (!pl.getAbilities().flying) { pl.getAbilities().mayfly = true; pl.getAbilities().flying = true; pl.onUpdateAbilities(); }
            }
        });
        // keep the staged galleon(s) parked at their spawn pose so the camera framing stays stable
        if (lt < 156) srv.execute(() -> {
            for (var sh : srv.overworld().getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity.class,
                    new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400))) {
                double px = sh.getX() > 35 ? 70.5 : 0.5;
                sh.snapTo(px, 175.0, 0.5, 0f, 0f);
                sh.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            }
        });
        // 1. Boss bar + compact weapon bars, player in survival ~45 blocks in front
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            clearU16(sl);
            cmd(srv, "gamemode survival @a");
            cmd(srv, "effect give @a minecraft:resistance infinite 4 true");
            var ship = spawnU16Ship(sl, 0.5, 175.0, 0.5);
            if (ship != null) {
                // damage a few weapons so the compact bars show partial health
                int i = 0;
                for (var w : sl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, ship.getBoundingBox().inflate(30))) {
                    if ((Object) w == (Object) ship) continue;
                    if (i == 1 || i == 5) w.setHealth(w.getMaxHealth() * 0.5f);
                    if (i == 9) w.kill(sl);
                    i++;
                }
                u12LookLocal(srv, ship, 0.0, 2.0, -46.0, 0.0, 6.0, 0.0);
            }
        });
        if (lt == 40) { shotU16(mc, "boss_and_weapon_bars"); logU16Music("one ship"); }
        if (lt == 44) srv.execute(() -> {
            var ship = findU15Ship(srv.overworld());
            if (ship != null) LOGGER.info("[Zuckerwars devAutoTest] U16 weapon bars: {}", ship.getWeaponBarsData());
        });

        // 2. Top-down deck layout: turrets 2 front + 2 back, HV sentries 2 front + 2 back
        if (lt == 50) srv.execute(() -> {
            cmd(srv, "gamemode creative @a"); // creative players are not targeted, so the ship holds still
            var ship = findU15Ship(srv.overworld());
            if (ship != null) {
                ship.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                u12LookLocal(srv, ship, 0.0, 44.0, -10.0, 0.0, 8.0, 0.0);
            }
        });
        if (lt == 80) shotU16(mc, "top_deck_layout");

        // 3. Traveling HV plasma beam toward the player
        if (lt == 86) srv.execute(() -> {
            cmd(srv, "gamemode survival @a");
            var ship = findU15Ship(srv.overworld());
            if (ship != null) u12LookLocal(srv, ship, 14.0, 12.0, -40.0, 0.0, 8.0, -8.0);
        });
        if (lt == 120) { shotU16(mc, "hv_beam_a"); srv.execute(() -> {
            var sh = findU15Ship(srv.overworld());
            for (var pl : srv.getPlayerList().getPlayers()) LOGGER.info("[Zuckerwars devAutoTest] U16 beam frame player={} rot={}/{} ship={} yaw={}", pl.position(), pl.getYRot(), pl.getXRot(), sh == null ? null : sh.position(), sh == null ? 0 : sh.getYRot());
        }); }
        if (lt == 150) shotU16(mc, "hv_beam_b");

        // 4. Second galleon within 200 blocks: still exactly one music instance
        if (lt == 156) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU15Ship(sl);
            if (ship != null) {
                spawnU16Ship(sl, ship.getX() + 70.0, ship.getY(), ship.getZ() + 20.0);
                u12LookLocal(srv, ship, 0.0, 4.0, -60.0, 0.0, 6.0, 0.0);
            }
        });
        if (lt == 190) { shotU16(mc, "two_galleons"); logU16Music("two ships"); }

        // 5. Remove one galleon: the song keeps playing (no restart) because the other remains
        if (lt == 194) srv.execute(() -> {
            var list = srv.overworld().getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity.class,
                new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400));
            if (!list.isEmpty()) list.get(0).discard();
        });
        if (lt == 220) logU16Music("after removing one of two");

        // 6. Remove the last galleon: music fades out
        if (lt == 224) srv.execute(() -> clearU16(srv.overworld()));
        if (lt == 290) logU16Music("after removing all");
    }

    private static void tickU16(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode survival @a");
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            setShaders(false);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 178 -40 0 0");
            enableFlight(srv);
        }
        if (t >= 60 && t <= 360) runU16Pass(mc, srv, t - 60);
        if (t == 370) setShaders(true);
        if (t >= 420 && t <= 720) runU16Pass(mc, srv, t - 420);
        if (t == 735) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U16 complete, quitting");
            mc.stop();
        }
    }

    private static void shotU15(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u15_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1,
            msg -> LOGGER.info("[Zuckerwars devAutoTest] U15 shot {}: {}", fn, msg.getString()));
    }

    private static com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity findU15Ship(ServerLevel sl) {
        var list = sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.ZuckerborgAirshipEntity.class,
            new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400));
        return list.isEmpty() ? null : list.get(0);
    }

    private static void runU15Pass(Minecraft mc, IntegratedServer srv, int lt) {
        // 1. Exterior: Zuckerborg Airship Galleon (dark blue/black + glowing light-blue circuits + 12 weapons)
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var big = new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400);
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.AirshipEntity.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.boss.kevindragonborg.KevinDragonborg.class, big)) e.discard();
            for (var e : sl.getEntitiesOfClass(com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgGrandAdmiral.class, big)) e.discard();
            com.noctra.zuckerwars.world.portal.BossPortalManager.get(srv).removeAll(srv);

            var ship = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_AIRSHIP_GALLEON.get()
                .create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (ship != null) {
                ship.snapTo(0.5, 175.0, 0.5, 0f, 0f);
                sl.addFreshEntity(ship);
                ship.ensureWeaponsMounted(sl);
                u12LookLocal(srv, ship, 28.0, 14.0, -24.0, 0.0, 8.0, 0.0);
            }
        });
        if (lt == 18) shotU15(mc, "zb_galleon_exterior");

        // 2. Large 17x26 Galleon Portal in front of the ship
        if (lt == 24) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU15Ship(sl);
            if (ship != null) {
                var mgr = com.noctra.zuckerwars.world.portal.BossPortalManager.get(srv);
                var base = new net.minecraft.core.BlockPos((int) ship.getX() - 8, (int) ship.getY() - 1, (int) ship.getZ() - 26);
                var orig = new com.noctra.zuckerwars.world.portal.BossPortalManager.Side(sl.dimension(), base, net.minecraft.core.Direction.Axis.X, 1,
                    com.noctra.zuckerwars.world.portal.BossPortalManager.GALLEON_WIDTH, com.noctra.zuckerwars.world.portal.BossPortalManager.GALLEON_HEIGHT);
                var dest = new com.noctra.zuckerwars.world.portal.BossPortalManager.Side(sl.dimension(), base.offset(0, 0, -40), net.minecraft.core.Direction.Axis.X, -1,
                    com.noctra.zuckerwars.world.portal.BossPortalManager.GALLEON_WIDTH, com.noctra.zuckerwars.world.portal.BossPortalManager.GALLEON_HEIGHT);
                var pair = mgr.create(srv, ship.getUUID(), orig, dest);
                mgr.start(pair);
                for (int k = 0; k < 102; k++) mgr.tick(srv);
                u12LookLocal(srv, ship, 32.0, 14.0, -44.0, 0.0, 11.0, -24.0);
            }
        });
        if (lt == 44) shotU15(mc, "zb_galleon_large_portal");

        // 3. Crashing & falling-apart VFX + alarms
        if (lt == 50) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            com.noctra.zuckerwars.world.portal.BossPortalManager.get(srv).removeAll(srv);
            var ship = findU15Ship(sl);
            if (ship != null) {
                ship.setAirshipHealth(0f);
                ship.beginCrashSequence(sl);
                u12LookLocal(srv, ship, 32.0, 12.0, -20.0, 0.0, 7.0, 0.0);
            }
        });
        if (lt == 62) shotU15(mc, "zb_galleon_crashing");

        // 4. Phase 4 Grand Admiral mounted on Enderborg Dragon
        if (lt == 76) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var ship = findU15Ship(sl);
            if (ship != null) ship.discard();
            var boss = com.noctra.zuckerwars.registry.ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get()
                .create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (boss != null) {
                boss.snapTo(0.5, 178.0, -14.0, 0f, 0f);
                sl.addFreshEntity(boss);
                boss.enterPhase4(sl);
                cmd(srv, "execute in minecraft:overworld run tp @a 0 178 10 180 0");
            }
        });
        if (lt == 96) shotU15(mc, "enderborg_dragon_p4");
    }

    private static void tickU15(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set 13200");
            cmd(srv, "weather clear");
            setShaders(false);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 178 -20 0 10");
            enableFlight(srv);
        }
        if (t >= 60 && t <= 165) runU15Pass(mc, srv, t - 60);
        if (t == 175) setShaders(true);
        if (t >= 225 && t <= 330) runU15Pass(mc, srv, t - 225);
        if (t == 345) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U15 complete, quitting");
            mc.stop();
        }
    }

    private static void tickU14(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            setShaders(false);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 130 -10 180 10");
            enableFlight(srv);
        }
        if (t >= 60 && t <= 280) runU14Pass(mc, srv, t - 60);
        if (t == 290) setShaders(true);
        if (t >= 340 && t <= 560) runU14Pass(mc, srv, t - 340);
        if (t == 570) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U14 complete, quitting");
            mc.stop();
        }
    }

    private static void tickU13(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "gamemode creative @a");
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            setShaders(false);
            cmd(srv, "execute in minecraft:overworld run tp @a 0 130 -10 180 10");
            enableFlight(srv);
        }
        if (t >= 60 && t <= 290) runU13Pass(mc, srv, t - 60);
        if (t == 300) setShaders(true);
        if (t >= 350 && t <= 580) runU13Pass(mc, srv, t - 350);
        if (t == 590) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U13 complete, quitting");
            mc.stop();
        }
    }

    private DevAutoTest() {}

    private static final boolean U17 = Boolean.getBoolean("zuckerwars.devAutoTest.u17");

    private static void shotU17(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u18_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1,
            msg -> LOGGER.info("[Zuckerwars devAutoTest] U17 shot {}: {}", fn, msg.getString()));
    }

    private static void runU17Pass(Minecraft mc, IntegratedServer srv, int lt) {
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var big = new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400);
            for (var e : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, big)) if (!(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
            for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
                sl.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, 199, z - 60), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                for (int y = 200; y <= 204; y++) sl.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, z - 60), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            }
            // Dark backdrop behind the firing direction makes the scene readable.
            for (int x = -12; x <= 12; x++) for (int y = 200; y <= 208; y++)
                sl.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, -48), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());

            var ship = com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (ship != null) {
                ship.snapTo(0.5, 192.0, -60.5, 0f, 0f);
                sl.addFreshEntity(ship);
                ship.setJukeboxSong("zuckerwars:the_captain");
                ship.setJukeboxVolume(70);
                ship.jukeboxPlay();
            }
            for (var sp : srv.getPlayerList().getPlayers()) {
                sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                sp.getInventory().clearContent();
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_HELMET.get()));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_CHESTPLATE.get()));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_LEGGINGS.get()));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get()));
                sp.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.ROTARY_ARROW_MINIGUN.get()));
                sp.getInventory().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 64));
                sp.getInventory().setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.REDSTONE, 16));
                sp.getInventory().setSelectedSlot(0);
                sp.getCooldowns().removeCooldown(net.minecraft.resources.Identifier.fromNamespaceAndPath("zuckerwars", "rotary_arrow_minigun"));
                var st = com.noctra.zuckerwars.item.ChromaticArmor.state(sp);
                st.flying = false;
                sp.teleportTo(sl, 0.5, 200.0, -60.5, java.util.Set.of(), 0f, 0f, true);
            }
        });
        if (lt == 20) { u14OpenMenu(srv); }
        if (lt == 30) u14Tab(mc, 8);
        if (lt == 45) mc.getMusicManager().startPlaying(net.minecraft.sounds.Musics.GAME);
        if (lt == 60) {
            shotU17(mc, "jukebox_tab");
            LOGGER.info("[Zuckerwars devAutoTest] U18 jukebox suppressed={} vanillaMusic={}",
                com.noctra.zuckerwars.client.airship.AirshipJukeboxClient.suppressesVanillaMusic(), mc.getMusicManager().getCurrentMusicTranslationKey());
        }
        if (lt == 70) {
            mc.execute(() -> mc.player.closeContainer());
            srv.execute(() -> {
                for (var e : srv.overworld().getEntitiesOfClass(com.noctra.zuckerwars.entity.airship.AirshipEntity.class,
                        new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400))) e.discard();
            });
        }
        // front view of the helmet
        if (lt == 80) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            cmd(srv, "tp @a 0.5 200 -60.5 0 0");
        }
        if (lt == 85) mc.player.getInventory().setSelectedSlot(4);
        if (lt == 85) srv.execute(() -> { for (var sp : srv.getPlayerList().getPlayers()) sp.getInventory().setSelectedSlot(4); });
        if (lt >= 80 && lt <= 220) {
            mc.player.setYRot(0); mc.player.setXRot(0);
            mc.player.yBodyRot = mc.player.yBodyRotO = 0;
            mc.player.yHeadRot = mc.player.yHeadRotO = 0;
        }
        if (lt == 110) shotU17(mc, "helmet_front");
        if (lt == 115) mc.player.getInventory().setSelectedSlot(0);
        if (lt == 115) srv.execute(() -> { for (var sp : srv.getPlayerList().getPlayers()) sp.getInventory().setSelectedSlot(0); });

        // minigun first person, holding right click
        if (lt == 120) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            cmd(srv, "tp @a 0.5 200 -60.5 0 0");
        }
        if (lt == 130) {
            com.noctra.zuckerwars.client.chromatic.MinigunSoundClient.devHold = true;
            mc.options.keyUse.setDown(true);
            srv.execute(() -> {
                for (var sp : srv.getPlayerList().getPlayers()) {
                    sp.getInventory().setSelectedSlot(0);
                    sp.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
                }
            });
            mc.player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        if (lt >= 131 && lt < 210) {
            // Keep the simulated hold active even if the window has no physical mouse input.
            if (!mc.player.isUsingItem()) mc.player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
            srv.execute(() -> {
                for (var sp : srv.getPlayerList().getPlayers()) {
                    if (!sp.isUsingItem() && sp.getMainHandItem().getItem() instanceof com.noctra.zuckerwars.item.RotaryArrowMinigunItem)
                        sp.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
                }
            });
        }
        if (lt == 145) {
            shotU17(mc, "minigun_fp");
            LOGGER.info("[Zuckerwars devAutoTest] U18 first person sound active={} looping={} starts={}",
                com.noctra.zuckerwars.client.chromatic.MinigunSoundClient.active(mc.player.getId()),
                com.noctra.zuckerwars.client.chromatic.MinigunSoundClient.looping(mc.player.getId()),
                com.noctra.zuckerwars.client.chromatic.MinigunSoundClient.starts);
        }
        if (lt == 160) shotU17(mc, "minigun_fp_b");
        if (lt == 170) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        if (lt == 185) shotU17(mc, "minigun_tp");
        if (lt == 190) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        if (lt == 204) shotU17(mc, "minigun_tp_front");
        if (lt == 210) {
            com.noctra.zuckerwars.client.chromatic.MinigunSoundClient.devHold = false;
            mc.options.keyUse.setDown(false);
            mc.player.stopUsingItem();
            srv.execute(() -> { for (var sp : srv.getPlayerList().getPlayers()) sp.stopUsingItem(); });
        }
        if (lt == 220) {
            LOGGER.info("[Zuckerwars devAutoTest] U18 released sound active={} jukebox suppressed={}",
                com.noctra.zuckerwars.client.chromatic.MinigunSoundClient.active(mc.player.getId()),
                com.noctra.zuckerwars.client.airship.AirshipJukeboxClient.suppressesVanillaMusic());
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        }
    }

    private static void tickU17(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            setShaders(false);
        }
        if (t >= 60 && t <= 280) runU17Pass(mc, srv, t - 60);
        if (t == 290) setShaders(true);
        if (t >= 340 && t <= 560) runU17Pass(mc, srv, t - 340);
        if (t == 575) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U17 complete, quitting");
            mc.stop();
        }
    }

    private static final boolean U19 = Boolean.getBoolean("zuckerwars.devAutoTest.u19");

    private static void shotU19(Minecraft mc, String name) {
        String tag = IrisCompat.shaderPackActive() ? "pack" : "nopack";
        String fn = "u19_" + name + "_" + tag + ".png";
        Screenshot.grab(mc.gameDirectory, fn, mc.gameRenderer.mainRenderTarget(), 1,
            msg -> LOGGER.info("[Zuckerwars devAutoTest] U19 shot {}: {}", fn, msg.getString()));
    }

    private static void runU19Pass(Minecraft mc, IntegratedServer srv, int lt) {
        if (lt == 0) srv.execute(() -> {
            ServerLevel sl = srv.overworld();
            var big = new net.minecraft.world.phys.AABB(-400, -64, -400, 400, 320, 400);
            for (var e : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, big)) {
                if (!(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
            }
            // Flat smooth-stone landing pad at Y=199 (surface Y=200.0)
            for (int x = -22; x <= 22; x++) {
                for (int z = -26; z <= 22; z++) {
                    sl.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, 199, z - 60), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                    for (int y = 200; y <= 212; y++) {
                        sl.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, z - 60), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    }
                }
            }
            var ship = com.noctra.zuckerwars.registry.ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (ship != null) {
                ship.snapTo(0.5, 203.0, -60.5, 0f, 0f);
                sl.addFreshEntity(ship);
                ship.startLanding(com.noctra.zuckerwars.entity.airship.AirshipEntity.LandingMode.BENEATH);
            }
            for (var sp : srv.getPlayerList().getPlayers()) {
                sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                sp.getInventory().clearContent();
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_HELMET.get()));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_CHESTPLATE.get()));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_LEGGINGS.get()));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(com.noctra.zuckerwars.registry.ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get()));
            }
        });
        // After landing finishes & ramp unfolds (~50 ticks), place player midway on the folded-down ramp (lx = -8.0, ly = 4.0)
        if (lt == 60) {
            srv.execute(() -> {
                for (var sp : srv.getPlayerList().getPlayers()) {
                    sp.teleportTo(srv.overworld(), -7.5, 204.0, -60.5, java.util.Set.of(), -45f, 18f, false);
                    sp.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                }
            });
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        if (lt == 95) {
            LOGGER.info("[Zuckerwars devAutoTest] U19 player on ramp pos=({}, {}, {}) onGround={}",
                mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.onGround());
            shotU19(mc, "ramp_player");
        }
        // Wider overview of the landed ship resting cleanly on the stone pad with folded-down ramp visible
        if (lt == 110) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            srv.execute(() -> {
                for (var sp : srv.getPlayerList().getPlayers()) {
                    sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    sp.getAbilities().mayfly = true;
                    sp.getAbilities().flying = true;
                    sp.onUpdateAbilities();
                    sp.teleportTo(srv.overworld(), -20.5, 207.5, -45.5, java.util.Set.of(), -135f, 15f, false);
                }
            });
        }
        if (lt == 135) {
            shotU19(mc, "landed_ship");
        }
    }

    private static void tickU19(Minecraft mc, IntegratedServer srv) {
        if (t == 1) {
            cmd(srv, "time set 6000");
            cmd(srv, "weather clear");
            setShaders(false);
        }
        if (t >= 40 && t <= 185) runU19Pass(mc, srv, t - 40);
        if (t == 195) setShaders(true);
        if (t >= 245 && t <= 390) runU19Pass(mc, srv, t - 245);
        if (t == 405) {
            setShaders(false);
            LOGGER.info("[Zuckerwars devAutoTest] U19 complete, quitting");
            mc.stop();
        }
    }

}
