package com.noctra.zuckerwars.entity.satellite;

import java.util.UUID;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.block.dish.SatelliteDishBlock;
import com.noctra.zuckerwars.entity.boss.grandadmiral.EndArrival;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * update6: the falling Zuckerborg satellite (about Ender-Dragon size, GeckoLib model zuckerwars:satellite). It comes in on a steep,
 * accelerating slant from high above (fall_seconds), trailing fire, smoke and sparks with visual-only lightning, hits the landing spot
 * (shockwave, flash, shards, explosion and block-dust particles; no block damage, no item or block litter), shatters into visual debris
 * (GeckoLib "shatter" clip) and leaves the Satellite Dish block standing in the crater spot, while smoke and sparks rise for a few
 * seconds. Not pickable, not hurtable, no collision. State is saved, so a reload resumes the fall or the wreck.
 */
public class SatelliteCrash extends Entity implements GeoEntity {
    public static final int FALL = 0, WRECK = 1;
    public static final int WRECK_TICKS = 110, SHATTER_TICKS = 34;
    static final EntityDataAccessor<Byte> DATA_PHASE = SynchedEntityData.defineId(SatelliteCrash.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Float> DATA_PITCH = SynchedEntityData.defineId(SatelliteCrash.class, EntityDataSerializers.FLOAT);
    static final EntityDataAccessor<Integer> DATA_FALL = SynchedEntityData.defineId(SatelliteCrash.class, EntityDataSerializers.INT);
    /** The entity itself sits on the landing spot the whole time (so it ticks wherever the crash site is loaded); the fall is a visual
     *  offset (start minus landing) eased by the synced fall tick. */
    static final EntityDataAccessor<org.joml.Vector3fc> DATA_OFFSET = SynchedEntityData.defineId(SatelliteCrash.class, EntityDataSerializers.VECTOR3);
    static final EntityDataAccessor<Integer> DATA_T = SynchedEntityData.defineId(SatelliteCrash.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
    int t;
    Direction dishFacing = Direction.NORTH;
    boolean dishPlaced;
    /** Client: ticks in the current phase. */
    public int clientPhaseTicks;
    byte lastPhase;

    public SatelliteCrash(EntityType<? extends SatelliteCrash> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Spawns a satellite that lands at landing (the air block above solid ground) after fallTicks and leaves a dish facing dishFacing. */
    public static SatelliteCrash launch(ServerLevel sl, BlockPos landing, Direction dishFacing, int fallTicks) {
        return launch(sl, landing, dishFacing, fallTicks, Math.min(150, Math.max(40, sl.getMaxY() - landing.getY() - 8)));
    }

    /** Same with an explicit drop height (GameTests use a short drop so the whole path stays in loaded chunks). */
    public static SatelliteCrash launch(ServerLevel sl, BlockPos landing, Direction dishFacing, int fallTicks, double height) {
        SatelliteCrash s = new SatelliteCrash(ModEntities.SATELLITE_CRASH.get(), sl);
        RandomSource r = sl.getRandom();
        double ang = r.nextDouble() * Math.PI * 2;
        s.to = Vec3.atBottomCenterOf(landing);
        s.from = s.to.add(Math.cos(ang) * height * 0.75, height, Math.sin(ang) * height * 0.75);
        s.dishFacing = dishFacing;
        s.entityData.set(DATA_FALL, Math.max(10, fallTicks));
        s.orient();
        s.setPos(s.to);
        s.syncOffset();
        sl.addFreshEntity(s);
        sl.playSound(null, s.to.x, s.to.y + 20, s.to.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 4.0f, 0.5f);
        return s;
    }

    void syncOffset() {
        Vec3 d = from.subtract(to);
        entityData.set(DATA_OFFSET, new org.joml.Vector3f((float) d.x, (float) d.y, (float) d.z));
    }

    /** Where the satellite is drawn, relative to the entity (landing) position, at partial tick pt; zero after the impact. */
    public Vec3 visualOffset(float pt) {
        if (phase() != FALL) return Vec3.ZERO;
        org.joml.Vector3fc o = entityData.get(DATA_OFFSET);
        Vec3 off = new Vec3(o.x(), o.y(), o.z());
        double u = Math.max(0, Math.min(1, (entityData.get(DATA_T) + pt) / (double) Math.max(1, fallTicks())));
        double e = u * u * (0.35 + 0.65 * u);
        return off.scale(1 - e);
    }

    void orient() {
        Vec3 d = to.subtract(from);
        if (d.lengthSqr() < 1.0E-6) return;
        setYRot((float) (Math.atan2(-d.x, d.z) * 180 / Math.PI));
        entityData.set(DATA_PITCH, (float) (Math.atan2(-d.y, Math.hypot(d.x, d.z)) * 180 / Math.PI));
    }

    public int phase() { return entityData.get(DATA_PHASE); }
    public float divePitch() { return entityData.get(DATA_PITCH); }
    public int fallTicks() { return entityData.get(DATA_FALL); }
    public int fallTick() { return entityData.get(DATA_T); }

    /** Pure: position along the fall at tick t of fall (accelerating, ease-in). */
    public static Vec3 fallPos(Vec3 from, Vec3 to, int t, int fall) {
        double u = Math.max(0, Math.min(1, t / (double) Math.max(1, fall)));
        double e = u * u * (0.35 + 0.65 * u) / 1.0; // cubic-ish ease-in
        return from.lerp(to, e);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(DATA_PHASE, (byte) FALL);
        b.define(DATA_PITCH, 30f);
        b.define(DATA_FALL, 140);
        b.define(DATA_OFFSET, new org.joml.Vector3f());
        b.define(DATA_T, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) { clientTick(); return; }
        if (!(level() instanceof ServerLevel sl)) return;
        try { serverTick(sl); } catch (Throwable th) {
            LogUtils.getLogger().warn("[Zuckerwars] satellite tick failed; placing the dish and ending", th);
            if (!dishPlaced) placeDish(sl);
            done(sl);
        }
    }

    void serverTick(ServerLevel sl) {
        t++;
        if (phase() == FALL) {
            int fall = fallTicks();
            Vec3 now = fallPos(from, to, t, fall);
            entityData.set(DATA_T, t);
            if (t % 20 == 0) sl.playSound(null, now.x, now.y, now.z, SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 4.0f, 0.5f);
            if (t > fall / 2 && t % 9 == 0) bolt(sl, now.add((random.nextDouble() - 0.5) * 16, -2 - random.nextDouble() * 6, (random.nextDouble() - 0.5) * 16));
            if (t >= fall) impact(sl);
            return;
        }
        // WRECK: the dish stands; smoke and sparks rise from the crater
        if (t % 3 == 0) {
            double k = 1 - t / (double) WRECK_TICKS;
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, to.x, to.y + 0.5, to.z, (int) (2 + 4 * k), 3.0, 0.4, 3.0, 0.02);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y + 1.0, to.z, (int) (2 + 8 * k), 3.5, 1.2, 3.5, 0.3);
            if (t % 9 == 0) sl.sendParticles(ParticleTypes.LAVA, to.x, to.y + 0.3, to.z, 2, 3.0, 0.2, 3.0, 0);
        }
        if (t >= WRECK_TICKS) done(sl);
    }

    void impact(ServerLevel sl) {
        setPos(to);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(DATA_PHASE, (byte) WRECK);
        t = 0;
        Vec3 c = to.add(0, 1.5, 0);
        BossVfx.send(sl, VfxKind.SHOCKWAVE, to.add(0, 0.15, 0), 0, 14f);
        BossVfx.send(sl, VfxKind.SHOCKWAVE, to.add(0, 0.25, 0), 1, 8f);
        BossVfx.send(sl, VfxKind.IMPACT_FLASH, c, 0, 10f);
        BossVfx.send(sl, VfxKind.DEATH_BURST, c, 0, 2.5f);
        BossVfx.send(sl, VfxKind.CUBE_SHATTER, -1, c.add(0, 2, 0), new Vec3(0, 1, 0), 0, 40, 3.0f);
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 2, 2, 0.5, 2, 0);
        sl.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 18, 5, 1.5, 5, 0);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 120, 5, 2.5, 5, 0.12);
        sl.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, c.x, c.y, c.z, 40, 4, 1, 4, 0.04);
        sl.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 80, 4, 1.5, 4, 0.25);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 160, 5, 2, 5, 0.8);
        BlockState ground = sl.getBlockState(BlockPos.containing(to).below());
        if (!ground.isAir()) sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), c.x, to.y + 0.2, c.z, 200, 4, 0.3, 4, 0.4);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 6.0f, 0.6f);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 6.0f, 0.7f);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 4.0f, 0.5f);
        for (int i = 0; i < 3; i++) bolt(sl, to.add((random.nextDouble() - 0.5) * 10, 0, (random.nextDouble() - 0.5) * 10));
        placeDish(sl);
        LogUtils.getLogger().info("[Zuckerwars] satellite crashed at {}; satellite dish revealed", BlockPos.containing(to));
    }

    void bolt(ServerLevel sl, Vec3 at) {
        LightningBolt b = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(sl, EntitySpawnReason.EVENT);
        if (b == null) return;
        b.setVisualOnly(true);
        b.snapTo(at.x, at.y, at.z);
        sl.addFreshEntity(b);
    }

    void placeDish(ServerLevel sl) {
        dishPlaced = true;
        BlockPos p = BlockPos.containing(to);
        for (int i = 1; i <= SatelliteDishBlock.CLEARANCE; i++) { // the crash clears light clutter (grass, snow) above the spot only
            BlockState s = sl.getBlockState(p.above(i));
            if (!s.isAir() && s.canBeReplaced()) sl.setBlock(p.above(i), Blocks.AIR.defaultBlockState(), 3);
        }
        if (!sl.getBlockState(p).canBeReplaced()) p = p.above();
        sl.setBlock(p, ModBlocks.SATELLITE_DISH.get().defaultBlockState().setValue(SatelliteDishBlock.FACING, dishFacing), 3);
        if (sl.dimension() == Level.END) EndArrival.get(sl.getServer()).dishPlaced(p);
    }

    void done(ServerLevel sl) {
        UUID id = getUUID();
        discard();
        if (sl.dimension() == Level.END) EndArrival.get(sl.getServer()).satelliteDone(id);
    }

    void clientTick() {
        byte ph = entityData.get(DATA_PHASE);
        if (ph != lastPhase) { lastPhase = ph; clientPhaseTicks = 0; } else clientPhaseTicks++;
        if (ph != FALL) return;
        Vec3 p = position().add(visualOffset(0)), v = visualOffset(1).subtract(visualOffset(0));
        Vec3 back = v.lengthSqr() > 1.0E-4 ? v.normalize().scale(-1) : new Vec3(0, 1, 0);
        Level l = level();
        for (int i = 0; i < 8; i++) {
            double s = random.nextDouble() * 6;
            Vec3 q = p.add(back.scale(s)).add((random.nextDouble() - 0.5) * 5, 1 + (random.nextDouble() - 0.5) * 3, (random.nextDouble() - 0.5) * 5);
            l.addParticle(i % 3 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, q.x, q.y, q.z, back.x * 0.1, back.y * 0.1, back.z * 0.1);
        }
        for (int i = 0; i < 3; i++) {
            Vec3 q = p.add(back.scale(random.nextDouble() * 12)).add((random.nextDouble() - 0.5) * 3, 1, (random.nextDouble() - 0.5) * 3);
            l.addParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, q.x, q.y, q.z, 0, 0.02, 0);
        }
        l.addParticle(ParticleTypes.ELECTRIC_SPARK, p.x + (random.nextDouble() - 0.5) * 14, p.y + 1 + (random.nextDouble() - 0.5) * 3, p.z + (random.nextDouble() - 0.5) * 14, 0, 0, 0);
        if (random.nextInt(3) == 0) l.addParticle(ParticleTypes.LAVA, p.x, p.y + 1, p.z, 0, 0, 0);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) { return false; }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean isIgnoringBlockTriggers() { return true; }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) { return d < 512 * 512; }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        from = new Vec3(in.getDoubleOr("zw_fx", getX()), in.getDoubleOr("zw_fy", getY()), in.getDoubleOr("zw_fz", getZ()));
        to = new Vec3(in.getDoubleOr("zw_tx", getX()), in.getDoubleOr("zw_ty", getY()), in.getDoubleOr("zw_tz", getZ()));
        t = in.getIntOr("zw_t", 0);
        entityData.set(DATA_PHASE, (byte) Math.max(FALL, Math.min(WRECK, in.getIntOr("zw_phase", FALL))));
        entityData.set(DATA_FALL, Math.max(10, in.getIntOr("zw_fall", 140)));
        dishFacing = Direction.from2DDataValue(in.getIntOr("zw_facing", 2));
        dishPlaced = in.getBooleanOr("zw_dish", false);
        orient();
        syncOffset();
        if (phase() == FALL) entityData.set(DATA_T, t);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putDouble("zw_fx", from.x); out.putDouble("zw_fy", from.y); out.putDouble("zw_fz", from.z);
        out.putDouble("zw_tx", to.x); out.putDouble("zw_ty", to.y); out.putDouble("zw_tz", to.z);
        out.putInt("zw_t", t);
        out.putInt("zw_phase", phase());
        out.putInt("zw_fall", fallTicks());
        out.putInt("zw_facing", dishFacing.get2DDataValue());
        out.putBoolean("zw_dish", dishPlaced);
    }

    // ---------------------------------------------------------------- GeckoLib

    static final RawAnimation FALL_ANIM = RawAnimation.begin().thenLoop("animation.satellite.fall");
    static final RawAnimation SHATTER_ANIM = RawAnimation.begin().thenPlayAndHold("animation.satellite.shatter");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<SatelliteCrash>("main", 0, test ->
            test.setAndContinue(test.animatable().phase() == FALL ? FALL_ANIM : SHATTER_ANIM)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
