package com.noctra.zuckerwars.client.chromatic;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.noctra.zuckerwars.item.RotaryArrowMinigunItem;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.registry.ModSounds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** One looping firing sound per player, started by server shot packets and stopped immediately on release or exhaustion. */
public final class MinigunSoundClient {
    private MinigunSoundClient() {}

    static final class Loop extends AbstractTickableSoundInstance {
        final int id;
        int sinceShot;
        int age;
        Loop(Player p) {
            super(ModSounds.ROTARY_ARROW_MINIGUN_SHOOT.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            id = p.getId();
            looping = true;
            delay = 0;
            volume = 0.9f;
            pitch = 1.0f;
            attenuation = SoundInstance.Attenuation.LINEAR;
            follow(p);
        }
        void follow(Player p) { x = p.getX(); y = p.getEyeY(); z = p.getZ(); }
        void end() { stop(); }
        @Override public void tick() {
            Minecraft mc = Minecraft.getInstance();
            age++;
            sinceShot++;
            if (mc.level == null) { stop(); return; }
            Entity e = mc.level.getEntity(id);
            if (!(e instanceof Player p) || !canContinue(mc, p)) { stop(); return; }
            int timeout = Math.max(12, com.noctra.zuckerwars.config.ZuckerwarsConfig.minigunFireIntervalTicks() + 8);
            if (sinceShot > timeout) { stop(); return; }
            follow(p);
        }
    }

    private static final Map<Integer, Loop> LOOPS = new HashMap<>();
    private static Object lastLevel;
    public static int starts;

    static ItemStack heldGun(Player p) {
        if (p.isUsingItem() && p.getUseItem().is(ModItems.ROTARY_ARROW_MINIGUN.get())) return p.getUseItem();
        if (p.getMainHandItem().is(ModItems.ROTARY_ARROW_MINIGUN.get())) return p.getMainHandItem();
        if (p.getOffhandItem().is(ModItems.ROTARY_ARROW_MINIGUN.get())) return p.getOffhandItem();
        return ItemStack.EMPTY;
    }

    static boolean canContinue(Minecraft mc, Player p) {
        if (!p.isAlive() || p.isRemoved()) return false;
        ItemStack gun = heldGun(p);
        if (gun.isEmpty() || RotaryArrowMinigunItem.cool(gun) > 0 || p.getCooldowns().isOnCooldown(gun)) return false;
        if (p == mc.player) {
            if (!mc.options.keyUse.isDown() && !devHold) return false;
            if (!p.hasInfiniteMaterials()) {
                if (p.getProjectile(gun).isEmpty()) return false;
                int per = Math.max(1, com.noctra.zuckerwars.config.ZuckerwarsConfig.minigunShotsPerRedstoneDust());
                if (RotaryArrowMinigunItem.shots(gun) % per == 0 && !RotaryArrowMinigunItem.hasRedstone(p)) return false;
            }
        }
        return true;
    }

    /** Set only by the development client autotest, which simulates holding the use button. */
    public static boolean devHold;

    public static void onShot(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (lastLevel != mc.level) { clear(); lastLevel = mc.level; }
        Entity e = mc.level.getEntity(id);
        if (!(e instanceof Player p) || !canContinue(mc, p)) return;
        Loop cur = LOOPS.get(id);
        if (cur != null && !cur.isStopped()) {
            cur.sinceShot = 0;
            if (cur.age < 5 || mc.getSoundManager().isActive(cur)) return;
        }
        if (cur != null) finish(mc, cur);
        Loop loop = new Loop(p);
        LOOPS.put(id, loop);
        mc.getSoundManager().play(loop);
        starts++;
    }

    public static void onStop(int id) {
        Loop l = LOOPS.remove(id);
        if (l != null) finish(Minecraft.getInstance(), l);
    }

    public static boolean active(int id) {
        Loop l = LOOPS.get(id);
        return l != null && !l.isStopped();
    }

    public static boolean looping(int id) {
        Loop l = LOOPS.get(id);
        return l != null && !l.isStopped() && l.isLooping();
    }

    private static void finish(Minecraft mc, Loop l) {
        l.end();
        mc.getSoundManager().stop(l);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || lastLevel != mc.level) {
            if (!LOOPS.isEmpty()) clear();
            lastLevel = mc.level;
            if (mc.level == null) return;
        }
        Iterator<Map.Entry<Integer, Loop>> it = LOOPS.entrySet().iterator();
        while (it.hasNext()) {
            Loop l = it.next().getValue();
            Entity e = mc.level.getEntity(l.id);
            if (l.isStopped() || !(e instanceof Player p) || !canContinue(mc, p)) {
                finish(mc, l);
                it.remove();
            }
        }
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        for (Loop l : LOOPS.values()) finish(mc, l);
        LOOPS.clear();
    }
}
