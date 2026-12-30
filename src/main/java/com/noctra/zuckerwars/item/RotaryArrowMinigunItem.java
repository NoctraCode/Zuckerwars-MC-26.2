package com.noctra.zuckerwars.item;

import java.util.List;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.ChromaticPayloads;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * update17: Rotary Arrow Minigun. Hold use to fire one fully charged arrow every 4 ticks (200 ms).
 * 1 arrow per shot, 1 Redstone Dust per 10 shots, overheats after 7 s of firing, then 10 s cooldown.
 */
public class RotaryArrowMinigunItem extends BowItem {
    public RotaryArrowMinigunItem(Properties p) { super(p); }

    static int get(ItemStack st, String k) {
        CustomData d = st.get(DataComponents.CUSTOM_DATA);
        return d == null ? 0 : d.copyTag().getIntOr(k, 0);
    }
    static void put(ItemStack st, String k, int v) {
        CustomData.update(DataComponents.CUSTOM_DATA, st, t -> t.putInt(k, v));
    }
    public static int shots(ItemStack st) { return get(st, "zw_shots"); }
    public static int heat(ItemStack st) { return get(st, "zw_heat"); }
    public static int cool(ItemStack st) { return get(st, "zw_cool"); }

    public static boolean hasRedstone(Player p) {
        if (p.hasInfiniteMaterials()) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.REDSTONE)) return true;
        return false;
    }
    static void consumeRedstone(Player p) {
        if (p.hasInfiniteMaterials()) return;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.is(Items.REDSTONE)) { st.shrink(1); return; }
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (cool(st) > 0) return InteractionResult.FAIL;
        return super.use(level, player, hand);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack st, int remaining) {
        if (!(level instanceof ServerLevel sl) || !(user instanceof Player p)) return;
        if (cool(st) > 0) { stopFiring(p); return; }
        int interval = Math.max(1, ZuckerwarsConfig.minigunFireIntervalTicks());
        int used = getUseDuration(st, user) - remaining;
        if (used % interval != 0) return;
        fireOne(sl, p, st, p.getUsedItemHand());
    }

    /** Also cool the gun while carried and not firing; called from inventory tick. */
    @Override
    public void inventoryTick(ItemStack st, ServerLevel level, net.minecraft.world.entity.Entity owner, net.minecraft.world.entity.EquipmentSlot slot) {
        int c = cool(st);
        if (c > 0) {
            put(st, "zw_cool", c - 1);
            if (c - 1 == 0) put(st, "zw_heat", 0);
            return;
        }
        boolean firing = owner instanceof LivingEntity le && le.isUsingItem() && le.getUseItem() == st;
        int h = heat(st);
        if (!firing && h > 0) put(st, "zw_heat", h - 1);
    }

    public boolean fireOne(ServerLevel sl, Player p, ItemStack st, InteractionHand hand) {
        if (cool(st) > 0) { stopFiring(p); return false; }
        ItemStack ammo = p.getProjectile(st);
        if (ammo.isEmpty() && !p.hasInfiniteMaterials()) { stopFiring(p); return false; }
        if (ammo.isEmpty()) ammo = new ItemStack(Items.ARROW);
        int shots = shots(st);
        int perRedstone = Math.max(1, ZuckerwarsConfig.minigunShotsPerRedstoneDust());
        if (shots % perRedstone == 0 && !hasRedstone(p)) {
            if (p instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.literal("Rotary Arrow Minigun needs Redstone Dust"));
            stopFiring(p);
            return false;
        }
        List<ItemStack> drawn = draw(st, ammo, p);
        if (drawn.isEmpty()) { stopFiring(p); return false; }
        float power = 3.0f * (float) ZuckerwarsConfig.minigunArrowVelocity() / 3.0f;
        shoot(sl, p, hand, st, drawn, power, 1.0f, true, null);
        if (shots % perRedstone == 0) consumeRedstone(p);
        put(st, "zw_shots", shots + 1);
        st.hurtAndBreak(1, p, hand == InteractionHand.OFF_HAND ? net.minecraft.world.entity.EquipmentSlot.OFFHAND : net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        // Looping firing audio is handled by clients from the synced shot packets.
        Vec3 look = p.getLookAngle();
        Vec3 muzzle = p.getEyePosition().add(look.scale(1.2)).add(0, -0.15, 0);
        try { PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new ChromaticPayloads.MinigunShot(p.getId(), muzzle.x, muzzle.y, muzzle.z, (float) look.x, (float) look.y, (float) look.z)); } catch (Throwable ignored) {}
        int heat = heat(st) + intervalSafe();
        if (heat >= ZuckerwarsConfig.minigunMaxFireTicks()) {
            put(st, "zw_cool", ZuckerwarsConfig.minigunCooldownTicks());
            put(st, "zw_heat", heat);
            stopFiring(p);
            p.getCooldowns().addCooldown(st, ZuckerwarsConfig.minigunCooldownTicks());
        } else {
            put(st, "zw_heat", heat);
            if (st.isEmpty()) {
                stopFiring(p);
            } else if (!p.hasInfiniteMaterials()) {
                boolean noArrows = p.getProjectile(st).isEmpty();
                boolean noRedstone = (shots + 1) % perRedstone == 0 && !hasRedstone(p);
                if (noArrows || noRedstone) {
                    if (noRedstone && p instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.literal("Rotary Arrow Minigun needs Redstone Dust"));
                    stopFiring(p);
                }
            }
        }
        return true;
    }

    static void stopFiring(Player p) {
        p.stopUsingItem();
        if (p.level() instanceof ServerLevel) {
            try { PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new ChromaticPayloads.MinigunStop(p.getId())); } catch (Throwable ignored) {}
        }
    }

    @Override
    public boolean releaseUsing(ItemStack st, Level level, LivingEntity entity, int remaining) {
        if (entity instanceof Player p && !level.isClientSide()) {
            try { PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new ChromaticPayloads.MinigunStop(p.getId())); } catch (Throwable ignored) {}
        }
        return false; // shots happen while held, never on release
    }

    @Override
    public void appendHoverText(ItemStack st, net.minecraft.world.item.Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                java.util.function.Consumer<Component> builder, net.minecraft.world.item.TooltipFlag flag) {
        builder.accept(Component.translatable("tooltip.zuckerwars.rotary_arrow_minigun.ammo", ZuckerwarsConfig.minigunShotsPerRedstoneDust())
            .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    static int intervalSafe() { return Math.max(1, ZuckerwarsConfig.minigunFireIntervalTicks()); }

    @Override
    public int getUseDuration(ItemStack st, LivingEntity user) { return 72000; }

    @Override
    public boolean isBarVisible(ItemStack st) {
        return cool(st) > 0 || heat(st) > 0 || super.isBarVisible(st);
    }
}
