package com.noctra.zuckerwars.block.dish;

import org.jspecify.annotations.Nullable;

import com.geckolib.animatable.GeoBlockEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.boss.grandadmiral.ZuckerborgCube;
import com.noctra.zuckerwars.network.DishPayloads;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * update6 Satellite Dish block entity. Stages: IDLE (dish tilted at the sky, slowly sweeping, blue sound waves from the emitter),
 * ROTATE (redstone received: the reflector turns vertical, rotate_seconds), CHARGE (a light-blue/white wobble beam charges straight up
 * with a dubstep wobble, screens of players within flash_radius flash, charge_seconds), then the dish is destroyed (no drop) with a
 * shatter and the update3 Zuckerborg Cube intro plays above the spot (cube falls, shatters, the Grand Admiral climbs out; tracked like
 * the spawn egg, so save/reload and the egg timeout apply). In the End the Admiral gets the enderman truce like the old End arrival.
 * Refused (message, dish stays) when the Admiral cannot spawn (Peaceful) or too many egg cutscenes are running.
 */
public class SatelliteDishBlockEntity extends BlockEntity implements GeoBlockEntity {
    public static final int IDLE = 0, ROTATE = 1, CHARGE = 2;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    int stage;
    int stageTicks;
    /** Client: ticks since the block entity appeared (wave phase). */
    public int clientAge;

    public SatelliteDishBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.SATELLITE_DISH_BE.get(), pos, state); }

    public int stage() { return stage; }
    public int stageTicks() { return stageTicks; }

    /** Redstone reached the core (server). */
    public void powered() {
        if (stage != IDLE || !(level instanceof ServerLevel sl)) return;
        String refuse = null;
        if (!ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().canSpawn(sl)) refuse = "message.zuckerwars.dish.peaceful";
        else if (com.noctra.zuckerwars.entity.boss.grandadmiral.EggArrivals.get(sl.getServer()).full()) refuse = "message.zuckerwars.dish.busy";
        if (refuse != null) {
            Component msg = Component.translatable(refuse).withStyle(ChatFormatting.RED);
            for (ServerPlayer p : sl.players()) if (p.blockPosition().closerThan(worldPosition, 24)) p.sendSystemMessage(msg, true);
            return;
        }
        setStage(ROTATE);
        sl.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.2f, 0.5f);
        sl.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.5f, 0.6f);
        LogUtils.getLogger().info("[Zuckerwars] Satellite dish at {} powered: Grand Admiral summon started", worldPosition);
    }

    void setStage(int s) {
        stage = s;
        stageTicks = 0;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SatelliteDishBlockEntity be) {
        if (!(level instanceof ServerLevel sl) || be.stage == IDLE) return;
        try { be.tickServer(sl); } catch (Throwable t) {
            LogUtils.getLogger().warn("[Zuckerwars] Satellite dish tick failed; dish reset", t);
            be.setStage(IDLE);
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, SatelliteDishBlockEntity be) {
        be.clientAge++;
        if (be.stage != IDLE) be.stageTicks++;
    }

    void tickServer(ServerLevel sl) {
        stageTicks++;
        if (stage == ROTATE) {
            if (stageTicks % 10 == 0) sl.playSound(null, worldPosition, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.8f, 0.5f);
            if (stageTicks >= ZuckerwarsConfig.dishRotateTicks()) {
                setStage(CHARGE);
                int charge = ZuckerwarsConfig.dishChargeTicks();
                DishPayloads.Flash flash = new DishPayloads.Flash(charge, 1f);
                double r = ZuckerwarsConfig.dishFlashRadius();
                for (ServerPlayer p : sl.players()) if (p.position().distanceToSqr(Vec3.atCenterOf(worldPosition)) <= r * r) PacketDistributor.sendToPlayer(p, flash);
            }
            return;
        }
        // CHARGE: dubstep wobble (LFO speeding up), then the cube
        int charge = ZuckerwarsConfig.dishChargeTicks();
        float k = stageTicks / (float) Math.max(1, charge);
        int period = k < 0.35f ? 8 : k < 0.7f ? 4 : 2;
        if (stageTicks % period == 0) {
            float pitch = 0.5f + 0.35f * (float) Math.sin(stageTicks * 0.7) + k * 0.6f;
            sl.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 2.0f, Math.max(0.5f, Math.min(2f, pitch)));
            if (stageTicks % (period * 2) == 0) sl.playSound(null, worldPosition, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 2.0f, 0.5f + k * 1.4f);
        }
        if (stageTicks % 6 == 0) sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, worldPosition.getX() + 0.5, worldPosition.getY() + 4.6, worldPosition.getZ() + 0.5, 6, 0.6, 0.3, 0.6, 0.15);
        if (stageTicks >= charge) summon(sl);
    }

    void summon(ServerLevel sl) {
        BlockPos pos = worldPosition;
        Vec3 c = Vec3.atBottomCenterOf(pos).add(0, 2.5, 0);
        BossVfx.send(sl, VfxKind.CUBE_SHATTER, -1, c, new Vec3(0, 1, 0), 0, 30, 1.6f);
        BossVfx.send(sl, VfxKind.IMPACT_FLASH, c, 0, 3.0f);
        BossVfx.send(sl, VfxKind.SHOCKWAVE, Vec3.atBottomCenterOf(pos).add(0, 0.1, 0), 0, 4.0f);
        sl.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 6, 1.0, 1.5, 1.0, 0);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 40, 1.2, 1.8, 1.2, 0.05);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 60, 1.2, 1.8, 1.2, 0.4);
        sl.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0f, 0.8f);
        sl.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 2.0f, 0.6f);
        boolean end = sl.dimension() == Level.END;
        sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3); // destroyed, no drop
        if (end) com.noctra.zuckerwars.entity.boss.grandadmiral.EndArrival.get(sl.getServer()).dishGone(pos);
        boolean ok = ZuckerborgCube.summonFromDish(sl, pos, end);
        LogUtils.getLogger().info("[Zuckerwars] Satellite dish at {} destroyed; Zuckerborg Cube intro {}", pos, ok ? "started" : "FAILED");
    }

    /** Client particles (also the Use Vanilla VFX look): sound-wave rings from the emitter, beam sparks while charging. */
    public void clientParticles(RandomSource r) {
        if (level == null) return;
        boolean vanilla = com.noctra.zuckerwars.vfx.VfxSide.vanillaParticles();
        Vec3 top = Vec3.atBottomCenterOf(worldPosition).add(0, 4.7, 0);
        if (vanilla && stage != CHARGE && clientAge % 20 < 2) {
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                level.addParticle(new net.minecraft.core.particles.DustParticleOptions(0x4FB8FF, 1.0f),
                    top.x + Math.cos(a) * 0.8, top.y + 0.2, top.z + Math.sin(a) * 0.8, Math.cos(a) * 0.05, 0.08, Math.sin(a) * 0.05);
            }
        }
        if (stage == CHARGE) {
            for (int i = 0; i < (vanilla ? 6 : 2); i++)
                level.addParticle(vanilla ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK, top.x + (r.nextDouble() - 0.5) * 0.6, top.y + r.nextDouble() * (vanilla ? 30 : 4), top.z + (r.nextDouble() - 0.5) * 0.6, 0, 0.2, 0);
        }
    }

    // ---------------------------------------------------------------- save / sync

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        stage = Math.max(IDLE, Math.min(CHARGE, in.getIntOr("zw_stage", IDLE)));
        stageTicks = in.getIntOr("zw_stage_ticks", 0);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("zw_stage", stage);
        out.putInt("zw_stage_ticks", stageTicks);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }

    // ---------------------------------------------------------------- GeckoLib

    static final RawAnimation IDLE_ANIM = RawAnimation.begin().thenLoop("animation.satellite_dish.idle");
    static final RawAnimation ROTATE_ANIM = RawAnimation.begin().thenPlayAndHold("animation.satellite_dish.rotate");
    static final RawAnimation CHARGE_ANIM = RawAnimation.begin().thenLoop("animation.satellite_dish.charge");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<SatelliteDishBlockEntity>("main", 5, test -> {
            int st = test.animatable().stage;
            return test.setAndContinue(st == IDLE ? IDLE_ANIM : st == ROTATE ? ROTATE_ANIM : CHARGE_ANIM);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
