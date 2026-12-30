package com.noctra.zuckerwars.client.airship;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.network.AirshipPayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Client-side airship input & map data cache.
 * - Old WASD/Arrow/Shift piloting keybinds removed (manual control is via on-screen buttons in AirshipNavScreen).
 * - H key still opens the existing ship control / fuel / redstone / hardpoints menu when standing next to the wheel.
 * - Left-clicking near a mounted turret while on board opens its turret inventory menu easily.
 */
public final class AirshipInputClient {
    private static boolean hWasDown = false;
    private static final Map<Integer, AirshipPayloads.NavMapData> NAV_MAPS = new HashMap<>();

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            hWasDown = false;
            return;
        }
        if (mc.gui.screen() != null) {
            hWasDown = false;
            return;
        }
        var win = mc.getWindow();
        boolean hDown = InputConstants.isKeyDown(win, GLFW.GLFW_KEY_H);
        if (hDown && !hWasDown) {
            ClientPacketDistributor.sendToServer(new AirshipPayloads.Control(0, true));
        }
        hWasDown = hDown;
    }

    /** Easy left-click near a mounted turret on an airship opens its inventory menu. */
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;
        if (mc.player.isShiftKeyDown()) {
            // t56u: shift + left-click into air above a mounted turret -> server opens that turret's inventory
            ClientPacketDistributor.sendToServer(new AirshipPayloads.ShiftClickAbove(0));
            return;
        }
        for (AirshipEntity ship : mc.level.getEntitiesOfClass(AirshipEntity.class, mc.player.getBoundingBox().inflate(24.0))) {
            if (ship.isPlayerOnBoard(mc.player)) {
                ClientPacketDistributor.sendToServer(new AirshipPayloads.OpenNearestTurret(ship.getId()));
                return;
            }
        }
    }

    public static void onNavMapData(AirshipPayloads.NavMapData data) {
        NAV_MAPS.put(data.airshipId(), data);
    }

    public static AirshipPayloads.@Nullable NavMapData getNavMap(int airshipId) {
        return NAV_MAPS.get(airshipId);
    }

    public static void onGridDelta(AirshipPayloads.GridDelta delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(delta.airshipId());
        if (e instanceof AirshipEntity ship) {
            ship.getBlockGrid().setBlockState(delta.localPos(), Block.stateById(delta.stateId()));
        }
    }

    private AirshipInputClient() {}
}
