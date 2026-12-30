package com.noctra.zuckerwars.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.PropulsionPayloads;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Zuckerborg Propulsion Device: a black elytra that never loses durability (no max damage, so gliding never damages it; also
 * flagged unbreakable) with a Shift boost: speed ramp along a configurable acceleration curve (update4; default Quadratic Ease Out, 0.6 s to 33 b/s) while gliding, drained
 * from a capacity meter (see {@link PropulsionBoost}). Input comes from the client as a key-state payload; velocity is server
 * authoritative (set on the server and pushed to the client with a motion packet). Vanilla 26.2 does not end gliding on Shift
 * (the FALL_FLYING pose wins over crouching), so nothing has to be suppressed and vanilla elytras are untouched.
 */
public class PropulsionDevice extends Item {
    public static final ResourceKey<EquipmentAsset> ASSET = ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "zuckerborg_propulsion_device"));

    public PropulsionDevice(Item.Properties p) { super(p); }

    public static Item.Properties properties(Item.Properties p) {
        return p.stacksTo(1).rarity(Rarity.EPIC)
            .component(DataComponents.GLIDER, Unit.INSTANCE)
            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
            .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST)
                .setEquipSound(SoundEvents.ARMOR_EQUIP_ELYTRA).setAsset(ASSET).setDamageOnHurt(false).build())
            .component(DataComponents.ATTRIBUTE_MODIFIERS, netheriteChestArmor());
    }

    /**
     * update3c: armor of a netherite chestplate while worn in the chest slot, read from vanilla's ArmorMaterials.NETHERITE
     * (armor 8, toughness 3, knockback resistance 0.1), with our own modifier ids so it never clashes with vanilla armor ids.
     */
    public static net.minecraft.world.item.component.ItemAttributeModifiers netheriteChestArmor() {
        var mat = net.minecraft.world.item.equipment.ArmorMaterials.NETHERITE;
        int armor = mat.defense().getOrDefault(net.minecraft.world.item.equipment.ArmorType.CHESTPLATE, 8);
        var slot = net.minecraft.world.entity.EquipmentSlotGroup.CHEST;
        var add = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
        return net.minecraft.world.item.component.ItemAttributeModifiers.builder()
            .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "propulsion_device.armor"), armor, add), slot)
            .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "propulsion_device.armor_toughness"), mat.toughness(), add), slot)
            .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "propulsion_device.knockback_resistance"), mat.knockbackResistance(), add), slot)
            .build();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        out.accept(Component.translatable("item.zuckerwars.zuckerborg_propulsion_device.tooltip").withStyle(ChatFormatting.AQUA));
        out.accept(Component.translatable("item.zuckerwars.zuckerborg_propulsion_device.tooltip2",
            fmt(ZuckerwarsConfig.propulsionCapacityTicks() / 20.0), fmt(ZuckerwarsConfig.propulsionCooldownTicks() / 20.0)).withStyle(ChatFormatting.GRAY));
    }

    static String fmt(double s) { return s == Math.rint(s) ? String.valueOf((long) s) : String.format(java.util.Locale.ROOT, "%.1f", s); }

    // ---------------------------------------------------------------- server

    static final class PlayerState { final PropulsionBoost boost = new PropulsionBoost(); double rampP0 = -1; int rampK; boolean held; long heldAt; boolean lastBoost; float lastSent = -1; boolean lastLocked; int sinceSend; }

    private static final Map<UUID, PlayerState> STATES = new HashMap<>();

    public static void register(IEventBus bus) {
        bus.addListener(PropulsionDevice::onPlayerTick);
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> STATES.remove(e.getEntity().getUUID()));
    }

    public static boolean wearing(net.minecraft.world.entity.LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ZUCKERBORG_PROPULSION_DEVICE.get());
    }

    public static void onInput(PropulsionPayloads.Input p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        PlayerState s = STATES.computeIfAbsent(sp.getUUID(), k -> new PlayerState());
        s.held = p.held();
        s.heldAt = sp.level().getGameTime();
    }

    /**
     * update4 (pure): boost target speed (blocks/tick) after k boosting ticks of a ramp that started at curve position p0, with the
     * configured curve and ramp length n (ticks from standstill to the top speed vmax).
     */
    public static double boostSpeed(com.noctra.zuckerwars.util.AccelerationCurve curve, int n, double vmax, double p0, int k) {
        double p = Math.min(1.0, Math.max(0, p0) + k / (double) Math.max(1, n));
        return vmax * curve.apply(p);
    }

    /** update4 (pure): curve position matching the current speed (the ramp continues from the speed the player already has). */
    public static double rampStart(com.noctra.zuckerwars.util.AccelerationCurve curve, double speed, double vmax) {
        return curve.inverse(Math.min(1.0, Math.max(0, speed) / Math.max(1e-6, vmax)));
    }

    /**
     * update4 (pure): new velocity for one boosting tick: direction steered half way toward the look vector (like a firework),
     * magnitude = the curve target, never below the current speed along the look (the boost never brakes).
     */
    public static Vec3 boostVelocity(Vec3 v, Vec3 look, double target) {
        Vec3 l = look.lengthSqr() < 1e-9 ? new Vec3(0, 0, 1) : look.normalize();
        double cur = v.length();
        double s = Math.max(target, v.dot(l));
        Vec3 dir = cur < 1e-6 ? l : v.scale(1 / cur).add(l);
        dir = dir.lengthSqr() < 1e-9 ? l : dir.normalize();
        return dir.scale(s);
    }

    static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        try {
            boolean worn = wearing(sp);
            PlayerState s = STATES.get(sp.getUUID());
            if (s == null) { if (!worn) return; s = new PlayerState(); STATES.put(sp.getUUID(), s); }
            long now = sp.level().getGameTime();
            boolean held = worn && s.held && now - s.heldAt <= 40;
            int cap = ZuckerwarsConfig.propulsionCapacityTicks(), cool = ZuckerwarsConfig.propulsionCooldownTicks();
            boolean boosting = s.boost.step(held, worn && sp.isFallFlying(), cap, cool);
            if (boosting) {
                var curve = ZuckerwarsConfig.propulsionCurve();
                double vmax = ZuckerwarsConfig.propulsionMaxBpt();
                Vec3 v = sp.getDeltaMovement();
                if (!s.lastBoost || s.rampP0 < 0) { s.rampP0 = rampStart(curve, v.length(), vmax); s.rampK = 0; }
                s.rampK++;
                sp.setDeltaMovement(boostVelocity(v, sp.getLookAngle(), boostSpeed(curve, ZuckerwarsConfig.propulsionAccelTicks(), vmax, s.rampP0, s.rampK)));
                sp.hurtMarked = true; // server-authoritative velocity -> motion packet to the client
            }
            if (!boosting) s.rampP0 = -1;
            boolean locked = s.boost.locked();
            float meter = locked ? 1f - s.boost.lockoutLeft() / (float) Math.max(1, cool) : s.boost.fraction(cap);
            s.sinceSend++;
            boolean changed = boosting != s.lastBoost || locked != s.lastLocked || (meter >= 1f) != (s.lastSent >= 1f);
            if (changed || (s.sinceSend >= 5 && (boosting || meter < 1f))) {
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(sp, new PropulsionPayloads.State(sp.getId(), boosting, meter, locked));
                s.lastBoost = boosting; s.lastLocked = locked; s.lastSent = meter; s.sinceSend = 0;
            }
            if (!worn && meter >= 1f && !locked) STATES.remove(sp.getUUID());
        } catch (Throwable t) {
            STATES.remove(sp.getUUID()); // never break the player tick
        }
    }
}
