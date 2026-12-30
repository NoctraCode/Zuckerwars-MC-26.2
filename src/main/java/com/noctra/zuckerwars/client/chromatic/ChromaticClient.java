package com.noctra.zuckerwars.client.chromatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.noctra.zuckerwars.item.ChromaticArmor;
import com.noctra.zuckerwars.network.ChromaticPayloads;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** update17: client input for Chromatic Aberration Rocket Boots and synced VFX state. */
public final class ChromaticClient {
    private ChromaticClient() {}

    public record Fx(boolean flying, boolean boosting, boolean fullSet) {}
    static final Map<Integer, Fx> FX = new HashMap<>();

    public static final class Shot {
        public final int entityId; public final double x, y, z; public final float dx, dy, dz; public int age;
        Shot(ChromaticPayloads.MinigunShot p) { entityId = p.entityId(); x = p.x(); y = p.y(); z = p.z(); dx = p.dx(); dy = p.dy(); dz = p.dz(); }
    }
    static final List<Shot> SHOTS = new ArrayList<>();
    public static List<Shot> shots() { return SHOTS; }

    static long clientTicks;
    static boolean sprintWasDown;
    static final java.util.ArrayDeque<Long> SPRINT_TAPS = new java.util.ArrayDeque<>();

    static void tickSprint(Minecraft mc, LocalPlayer p) {
        clientTicks++;
        boolean down = mc.options.keySprint.isDown();
        boolean pressed = down && !sprintWasDown;
        sprintWasDown = down;
        boolean legs = p.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.CHROMATIC_ABERRATION_LEGGINGS.get());
        if (!legs || mc.gui.screen() != null || !p.isAlive()) {
            SPRINT_TAPS.clear();
            return;
        }
        while (!SPRINT_TAPS.isEmpty() && clientTicks - SPRINT_TAPS.peekFirst() > 18) SPRINT_TAPS.removeFirst();
        if (pressed) {
            SPRINT_TAPS.addLast(clientTicks);
            if (SPRINT_TAPS.size() >= 3) {
                SPRINT_TAPS.clear();
                if (p.onGround() || com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics.blocksRocketBoots(p)) {
                    ClientPacketDistributor.sendToServer(new ChromaticPayloads.Sprint());
                }
            }
        }
    }

    static boolean jumpWasDown;
    static int sinceJumpPress = 100;
    static int lastFlags = -1;
    static int sinceSend;

    public static void onState(ChromaticPayloads.State p) {
        FX.put(p.entityId(), new Fx(p.flying(), p.boosting(), p.fullSet()));
    }
    public static void onShot(ChromaticPayloads.MinigunShot p) {
        SHOTS.add(new Shot(p));
        MinigunSoundClient.onShot(p.entityId());
    }
    public static Fx fx(int id) { return FX.get(id); }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        Iterator<Shot> it = SHOTS.iterator();
        while (it.hasNext()) { Shot s = it.next(); if (++s.age > 12) it.remove(); }
        MinigunSoundClient.tick();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            lastFlags = -1;
            SPRINT_TAPS.clear();
            sprintWasDown = false;
            return;
        }
        tickSprint(mc, p);
        boolean boots = p.getItemBySlot(EquipmentSlot.FEET).is(ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get());
        boolean jump = mc.options.keyJump.isDown();
        int flags = 0;
        if (boots) {
            sinceJumpPress++;
            if (jump && !jumpWasDown) {
                if (sinceJumpPress <= 7) { flags |= 128; sinceJumpPress = 100; }
                else sinceJumpPress = 0;
            }
            if (mc.options.keyUp.isDown()) flags |= 1;
            if (mc.options.keyDown.isDown()) flags |= 2;
            if (mc.options.keyLeft.isDown()) flags |= 4;
            if (mc.options.keyRight.isDown()) flags |= 8;
            if (jump) flags |= 16;
            if (mc.options.keyShift.isDown()) flags |= 64; // Shift boosts, like the propulsion device
            if (mc.options.keySprint.isDown()) flags |= 32; // sprint key descends
        }
        jumpWasDown = jump;
        if (boots && com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics.blocksRocketBoots(p)) {
            // No flight toggle or boost while standing on an SCU Airship Galleon.
            flags &= ~(16 | 64 | 128);
            sinceJumpPress = 100;
            Fx f = FX.get(p.getId());
            if (f != null && (f.flying() || f.boosting())) FX.put(p.getId(), new Fx(false, false, f.fullSet()));
        }
        sinceSend++;
        if (boots && (flags != lastFlags || sinceSend >= 5)) {
            ClientPacketDistributor.sendToServer(new ChromaticPayloads.Input(flags));
            lastFlags = flags;
            sinceSend = 0;
        } else if (!boots && lastFlags != 0 && lastFlags != -1) {
            ClientPacketDistributor.sendToServer(new ChromaticPayloads.Input(0));
            lastFlags = 0;
        }
    }
}
