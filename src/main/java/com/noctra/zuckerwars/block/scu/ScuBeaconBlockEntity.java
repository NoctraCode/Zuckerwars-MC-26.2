package com.noctra.zuckerwars.block.scu;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.network.ScuBeaconPayloads;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.world.EntityChunkLoader;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * SCU Beacon state: pyramid layers (1..5 -> radius), material tier (1..6 -> strength), Sanctuary / Suppression mode, selected
 * effects (bitmask into the mode's list), beam clearance, and the "SCU" NBT tag Zuckerborg mobs look for. Server tick: pyramid scan
 * every 100 ticks (and on request), effects every configured interval, dimension-wide beam sync every 40 ticks, one force-loaded
 * chunk (its own) while a pyramid exists. Everything runs inside try/catch: a failure logs once and never crashes the server.
 */
public class ScuBeaconBlockEntity extends BlockEntity implements MenuProvider {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final int DATA_LAYERS = 0, DATA_TIER = 1, DATA_MODE = 2, DATA_MASK = 3, DATA_BEAM = 4, DATA_ZCU = 5, DATA_COUNT = 6;
    public static final int SCAN_INTERVAL = 100, SYNC_INTERVAL = 40;

    int layers, tier, mask;
    boolean suppression, beam;
    private boolean registered, ticketed, rescanRequested = true, syncDirty = true, syncedActive, warned;
    private int syncTicks;
    /** update5: game time the beacon became active (pyramid + clear beam), -1 while inactive; drives the base CA pulses on clients. */
    long activeSince = -1;

    public final ContainerData data = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) { case DATA_LAYERS -> layers; case DATA_TIER -> tier; case DATA_MODE -> suppression ? 1 : 0; case DATA_MASK -> mask; case DATA_BEAM -> beam ? 1 : 0; case DATA_ZCU -> isZcu() ? 1 : 0; default -> 0; };
        }
        @Override public void set(int i, int v) {
            switch (i) { case DATA_LAYERS -> layers = v; case DATA_TIER -> tier = v; case DATA_MODE -> suppression = v != 0; case DATA_MASK -> mask = v; case DATA_BEAM -> beam = v != 0; default -> {} }
        }
        @Override public int getCount() { return DATA_COUNT; }
    };

    public ScuBeaconBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.SCU_BEACON_BE.get(), pos, state); }

    /** update7: subclasses (ZCU Beacon) use their own block entity type. */
    protected ScuBeaconBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** update7: true for the ZCU Beacon variant (effects only on Zuckerborg-affiliated entities, ZCU portals). */
    public boolean isZcu() { return false; }

    public int layers() { return layers; }
    public int tier() { return tier; }
    public int mask() { return mask; }
    public boolean suppression() { return suppression; }
    public boolean beam() { return beam; }
    /** The "SCU" tag is always present on an SCU Beacon (saved as SCU:1b). */
    public boolean isScu() { return !isZcu(); }
    public boolean active() { return layers > 0 && beam; }
    public double radius() { return ScuPyramid.radius(layers); }

    public void requestRescan() { rescanRequested = true; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ScuBeaconBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        try {
            be.tickServer(sl);
        } catch (Throwable t) {
            if (!be.warned) LOGGER.warn("[Zuckerwars] SCU Beacon at {} tick failed (ignored)", pos, t);
            be.warned = true;
        }
    }

    void tickServer(ServerLevel sl) {
        long gt = sl.getGameTime();
        long phase = gt + (worldPosition.asLong() & 63);
        if (!registered) { ScuBeaconRegistry.get(sl).add(worldPosition); registered = true; }
        if (rescanRequested || phase % SCAN_INTERVAL == 0) rescan(sl);
        updateTicket(sl);
        if (active() && activeSince < 0) { activeSince = gt; syncDirty = true; setChanged(); }
        else if (!active() && activeSince >= 0) { activeSince = -1; syncDirty = true; setChanged(); }
        if (isZcu()) {
            if (ZuckerwarsConfig.zcuAutoEffectsEnabled() && phase % ZuckerwarsConfig.scuInterval() == 0) applyZcuAutoEffects(sl);
        } else if (active() && mask != 0 && phase % ZuckerwarsConfig.scuInterval() == 0) {
            applyEffects(sl);
        }
        if (++syncTicks >= SYNC_INTERVAL || syncDirty) sync(sl);
    }

    /** Scans the pyramid and the beam clearance now. */
    public void rescan(Level level) {
        rescanRequested = false;
        ScuPyramid.Result r = ScuPyramid.scan(level, worldPosition, level.getMinY());
        boolean clear = ScuPyramid.beamClear(level, worldPosition);
        if (r.layers() != layers || r.tier() != tier || clear != beam) {
            layers = r.layers();
            tier = r.tier();
            beam = clear;
            syncDirty = true;
            setChanged();
        }
    }

    void updateTicket(ServerLevel sl) {
        boolean want = layers > 0;
        if (want == ticketed) return;
        EntityChunkLoader.forceScu(sl, worldPosition, want);
        ticketed = want;
    }

    void sync(ServerLevel sl) {
        syncTicks = 0;
        syncDirty = false;
        if (sl.players().isEmpty()) return;
        if (layers > 0) {
            try {
                PacketDistributor.sendToPlayersInDimension(sl, new ScuBeaconPayloads.Sync(worldPosition.asLong(), (byte) layers, (byte) tier, suppression, beam,
                    activeSince < 0 ? -1 : (int) Math.min(100000, sl.getGameTime() - activeSince), isZcu()));
            } catch (Throwable ignored) {}
            syncedActive = true;
        } else if (syncedActive) {
            try {
                PacketDistributor.sendToPlayersInDimension(sl, new ScuBeaconPayloads.Remove(worldPosition.asLong()));
            } catch (Throwable ignored) {}
            syncedActive = false;
        }
    }

    /** Selected entries that are unlocked at the current tier, at most maxSelected(tier). */
    public List<ScuEffects.Entry> activeEffects() {
        List<ScuEffects.Entry> l = ScuEffects.list(suppression), out = new ArrayList<>();
        int max = ScuEffects.maxSelected(tier);
        for (int i = 0; i < l.size() && out.size() < max; i++) if ((mask & (1 << i)) != 0 && l.get(i).minTier() <= tier) out.add(l.get(i));
        return out;
    }

    /** update8: ZCU Beacon automatically applies Resistance, Speed, and Jump Boost around it to Zuckerborg-affiliated entities. */
    public void applyZcuAutoEffects(ServerLevel sl) {
        double r = ScuPyramid.radius(Math.max(1, layers));
        Vec3 c = Vec3.atCenterOf(worldPosition);
        int dur = ZuckerwarsConfig.scuDuration();
        int resAmp = ZuckerwarsConfig.zcuAutoResistanceAmp();
        int spdAmp = ZuckerwarsConfig.zcuAutoSpeedAmp();
        int jmpAmp = ZuckerwarsConfig.zcuAutoJumpAmp();
        for (LivingEntity m : sl.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(r),
                x -> com.noctra.zuckerwars.simulation.ZborgFaction.isAffiliated(x) && x.distanceToSqr(c) <= r * r)) {
            m.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, dur, resAmp, true, true));
            m.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED, dur, spdAmp, true, true));
            m.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.JUMP_BOOST, dur, jmpAmp, true, true));
        }
    }

    /** update5: potency by distance band (ScuEffects.bandLevel), both modes, every effect incl. EMP. */
    public void applyEffects(ServerLevel sl) {
        List<ScuEffects.Entry> effects = activeEffects();
        if (effects.isEmpty()) return;
        double r = radius();
        Vec3 c = Vec3.atCenterOf(worldPosition);
        int dur = ZuckerwarsConfig.scuDuration();
        if (isZcu()) {
            // update7 ZCU Beacon: sanctuary and suppression effects alike only reach Zuckerborg-affiliated entities
            for (LivingEntity m : sl.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(r),
                    x -> x.getType().builtInRegistryHolder().is(com.noctra.zuckerwars.registry.ModTags.ZUCKERBORG_AFFILIATED) && x.distanceToSqr(c) <= r * r)) {
                int level = ScuEffects.bandLevel(layers, Math.sqrt(m.distanceToSqr(c)));
                for (ScuEffects.Entry e : effects) {
                    int amp = ScuEffects.amplifier(e, tier, level);
                    if (amp >= 0 && ScuEffects.appliesTo(e, m)) m.addEffect(new MobEffectInstance(e.effect(), dur, amp, true, true));
                }
            }
        } else if (!suppression) {
            for (ServerPlayer p : sl.players()) {
                if (p.isSpectator() || p.distanceToSqr(c) > r * r) continue;
                int level = ScuEffects.bandLevel(layers, Math.sqrt(p.distanceToSqr(c)));
                for (ScuEffects.Entry e : effects) {
                    int amp = ScuEffects.amplifier(e, tier, level);
                    if (amp >= 0) p.addEffect(new MobEffectInstance(e.effect(), dur, amp, true, true));
                }
            }
        } else {
            for (LivingEntity m : sl.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(r), x -> ScuEffects.suppressionTarget(x) && x.distanceToSqr(c) <= r * r)) {
                int level = ScuEffects.bandLevel(layers, Math.sqrt(m.distanceToSqr(c)));
                for (ScuEffects.Entry e : effects) {
                    int amp = ScuEffects.amplifier(e, tier, level);
                    if (amp >= 0 && ScuEffects.appliesTo(e, m)) m.addEffect(new MobEffectInstance(e.effect(), dur, amp, true, true));
                }
            }
        }
    }

    // ---------------------------------------------------------------- payments (1 netherite ingot each)

    /** True and one ingot removed when the payment container holds a netherite ingot in slot 0. */
    public static boolean consumePayment(Container payment) {
        ItemStack s = payment.getItem(0);
        if (s.isEmpty() || !s.is(Items.NETHERITE_INGOT)) return false;
        payment.removeItem(0, 1);
        payment.setChanged();
        return true;
    }

    /** Mode toggle: costs 1 ingot, clears the selected effects, rescans. */
    public boolean trySwitchMode(Container payment) {
        if (isZcu()) return false;
        if (!consumePayment(payment)) return false;
        suppression = !suppression;
        mask = 0;
        rescanRequested = true;
        syncDirty = true;
        setChanged();
        return true;
    }

    /** Confirm a new effect selection: must be valid for mode / tier and different from the current one; costs 1 ingot. */
    public boolean trySetEffects(Container payment, int newMask) {
        if (isZcu()) return false;
        if (newMask == mask || !ScuEffects.valid(suppression, newMask, tier)) return false;
        if (!consumePayment(payment)) return false;
        mask = newMask;
        setChanged();
        return true;
    }

    // ---------------------------------------------------------------- removal / save / menu

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel sl) {
            try {
                ScuBeaconRegistry.get(sl).remove(pos);
                EntityChunkLoader.forceScu(sl, pos, false);
                ticketed = false;
                try {
                    PacketDistributor.sendToPlayersInDimension(sl, new ScuBeaconPayloads.Remove(pos.asLong()));
                } catch (Throwable ignored) {}
                if (isZcu()) com.noctra.zuckerwars.world.zcu.ZcuPortals.onBeaconRemoved(sl, pos);
                else com.noctra.zuckerwars.world.scu.ScuPortals.onBeaconRemoved(sl, pos);
            } catch (Throwable t) {
                LOGGER.warn("[Zuckerwars] SCU Beacon removal cleanup failed at {}", pos, t);
            }
        }
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putBoolean(isZcu() ? "ZCU" : "SCU", true);
        out.putInt("Layers", layers);
        out.putInt("Tier", tier);
        out.putBoolean("Suppression", suppression);
        out.putInt("Effects", mask);
        out.putBoolean("Beam", beam);
        out.putLong("ActiveSince", activeSince);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        layers = Math.max(0, Math.min(5, in.getIntOr("Layers", 0)));
        tier = Math.max(0, Math.min(6, in.getIntOr("Tier", 0)));
        suppression = in.getBooleanOr("Suppression", false);
        mask = Math.max(0, in.getIntOr("Effects", 0));
        beam = in.getBooleanOr("Beam", false);
        activeSince = in.getLongOr("ActiveSince", -1L);
        rescanRequested = true;
    }

    @Override
    public Component getDisplayName() { return Component.translatable(isZcu() ? "block.zuckerwars.zcu_beacon" : "block.zuckerwars.scu_beacon"); }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        if (level != null) rescan(level);
        return new ScuBeaconMenu(id, inv, data, ContainerLevelAccess.create(level, worldPosition));
    }
}
