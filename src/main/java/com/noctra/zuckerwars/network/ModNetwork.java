package com.noctra.zuckerwars.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Payload registration (mod bus). The server only declares the client-bound types; the client registers the handlers in
 * RegisterClientPayloadHandlersEvent (ZuckerwarsClient), so a dedicated server never loads client classes.
 */
public final class ModNetwork {
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("7").optional();
        r.playToClient(BossMusicPayloads.Start.TYPE, BossMusicPayloads.Start.CODEC);
        r.playToClient(BossMusicPayloads.Pos.TYPE, BossMusicPayloads.Pos.CODEC);
        r.playToClient(BossMusicPayloads.Stop.TYPE, BossMusicPayloads.Stop.CODEC);
        r.playToClient(VfxPayload.TYPE, VfxPayload.CODEC);
        r.playToClient(DistantPayloads.Update.TYPE, DistantPayloads.Update.CODEC);
        r.playToClient(DistantPayloads.Remove.TYPE, DistantPayloads.Remove.CODEC);
        r.playToClient(PropulsionPayloads.State.TYPE, PropulsionPayloads.State.CODEC);
        r.playToClient(ScuBeaconPayloads.Sync.TYPE, ScuBeaconPayloads.Sync.CODEC);
        r.playToClient(ScuBeaconPayloads.Remove.TYPE, ScuBeaconPayloads.Remove.CODEC);
        r.playToClient(ScuPortalPayloads.Sync.TYPE, ScuPortalPayloads.Sync.CODEC);
        r.playToClient(ScuPortalPayloads.Remove.TYPE, ScuPortalPayloads.Remove.CODEC);
        r.playToClient(ScuPortalPayloads.Glitch.TYPE, ScuPortalPayloads.Glitch.CODEC);
        r.playToClient(MonsterPayloads.State.TYPE, MonsterPayloads.State.CODEC);
        r.playToClient(MonsterPayloads.Stop.TYPE, MonsterPayloads.Stop.CODEC);
        r.playToClient(DishPayloads.Flash.TYPE, DishPayloads.Flash.CODEC);
        r.playToServer(ScuBeaconPayloads.SwitchMode.TYPE, ScuBeaconPayloads.SwitchMode.CODEC, com.noctra.zuckerwars.block.scu.ScuBeaconMenu::onSwitchMode);
        r.playToServer(ScuBeaconPayloads.SetEffects.TYPE, ScuBeaconPayloads.SetEffects.CODEC, com.noctra.zuckerwars.block.scu.ScuBeaconMenu::onSetEffects);
        r.playToServer(PropulsionPayloads.Input.TYPE, PropulsionPayloads.Input.CODEC, com.noctra.zuckerwars.item.PropulsionDevice::onInput);
        r.playToServer(TurretPayloads.ToggleMode.TYPE, TurretPayloads.ToggleMode.CODEC, TurretPayloads::onToggleMode);
        r.playToServer(TurretPayloads.RotateMounted.TYPE, TurretPayloads.RotateMounted.CODEC, TurretPayloads::onRotateMounted);
        r.playToServer(TurretPayloads.RemoveMounted.TYPE, TurretPayloads.RemoveMounted.CODEC, TurretPayloads::onRemoveMounted);
        r.playToServer(AirshipPayloads.Control.TYPE, AirshipPayloads.Control.CODEC, AirshipPayloads::onControl);
        r.playToServer(AirshipPayloads.SetDestination.TYPE, AirshipPayloads.SetDestination.CODEC, AirshipPayloads::onSetDestination);
        r.playToServer(AirshipPayloads.SetAltitudes.TYPE, AirshipPayloads.SetAltitudes.CODEC, AirshipPayloads::onSetAltitudes);
        r.playToServer(AirshipPayloads.ManualButton.TYPE, AirshipPayloads.ManualButton.CODEC, AirshipPayloads::onManualButton);
        r.playToServer(AirshipPayloads.OpenNearestTurret.TYPE, AirshipPayloads.OpenNearestTurret.CODEC, AirshipPayloads::onOpenNearestTurret);
        r.playToServer(AirshipPayloads.ShiftClickAbove.TYPE, AirshipPayloads.ShiftClickAbove.CODEC, AirshipPayloads::onShiftClickAbove);
        r.playToClient(AirshipPayloads.GridDelta.TYPE, AirshipPayloads.GridDelta.CODEC);
        r.playToClient(AirshipPayloads.NavMapData.TYPE, AirshipPayloads.NavMapData.CODEC);
        r.playToServer(AirshipJukeboxPayload.TYPE, AirshipJukeboxPayload.CODEC, AirshipJukeboxPayload::handle);
        r.playToServer(ChromaticPayloads.Input.TYPE, ChromaticPayloads.Input.CODEC, ChromaticPayloads::onInput);
        r.playToServer(ChromaticPayloads.Sprint.TYPE, ChromaticPayloads.Sprint.CODEC, ChromaticPayloads::onSprint);
        r.playToClient(ChromaticPayloads.State.TYPE, ChromaticPayloads.State.CODEC);
        r.playToClient(ChromaticPayloads.MinigunShot.TYPE, ChromaticPayloads.MinigunShot.CODEC);
        r.playToClient(ChromaticPayloads.MinigunStop.TYPE, ChromaticPayloads.MinigunStop.CODEC);
    }

    private ModNetwork() {}
}
