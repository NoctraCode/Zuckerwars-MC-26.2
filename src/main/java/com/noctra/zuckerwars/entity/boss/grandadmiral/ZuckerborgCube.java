package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.vfx.BossVfx;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * update3 End arrival: the Zuckerborg Cube (4x4x4). DESCEND (eased, ~8 s) -> LANDED (pulse, 2 s) -> SHATTER: GPU shard and shockwave
 * VFX plus vanilla glass/explosion sounds (no explosion, no terrain damage), the Grand Admiral is revealed climbing out, then the
 * cube is removed. Invulnerable, no collision, saved (stage and timers survive a reload). Animations are looked up by name
 * (descend / pulse / shatter); a missing clip simply does not play.
 */
public class ZuckerborgCube extends Entity implements GeoEntity {
    public static final float SIZE = 4.5f;
    static final EntityDataAccessor<Byte> DATA_STAGE = SynchedEntityData.defineId(ZuckerborgCube.class, EntityDataSerializers.BYTE);
    public static final int DESCEND = 0, LANDED = 1, SHATTER = 2;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    int stageTicks;
    double startY, groundY;
    boolean admiralSpawned;
    /** Spawn-egg cube: no enderman truce, own descent duration, tracked by {@link EggArrivals}. */
    boolean egg;
    /** update6: cube summoned by a satellite dish in the End: the Admiral gets the enderman truce like the old End arrival. */
    boolean truce;
    int descendDur;
    float eggYaw;
    int totalTicks;

    public ZuckerborgCube(EntityType<? extends ZuckerborgCube> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static ZuckerborgCube create(ServerLevel level, Vec3 ground, double dropHeight) {
        ZuckerborgCube c = new ZuckerborgCube(ModEntities.ZUCKERBORG_CUBE.get(), level);
        c.groundY = ground.y;
        c.startY = Math.min(ground.y + dropHeight, level.getMaxY() - SIZE - 2);
        if (c.startY < c.groundY) c.startY = c.groundY;
        c.setPos(ground.x, c.startY, ground.z);
        return c;
    }

    /** Result of {@link #planEgg}: where the cube starts, how long it falls, or skipping the fall altogether. */
    public record EggPlan(double startY, int descendTicks, boolean skipDescent) {}

    /**
     * Pure. Egg cutscene descent: the same height and duration as the End arrival ({@code drop} blocks over {@code normalTicks}),
     * capped below the build limit and below the ceiling ({@code ceilingY}, NaN = open sky). A shorter fall scales the duration
     * proportionally (min 30 ticks). If there is no room for the cube (clearance under the ceiling < SIZE + 0.5) the fall is skipped.
     */
    public static EggPlan planEgg(double groundY, double ceilingY, double maxY, double drop, int normalTicks) {
        double top = maxY - SIZE - 2;
        if (!Double.isNaN(ceilingY)) top = Math.min(top, ceilingY - SIZE - 0.1);
        if (top < groundY + 0.4) return new EggPlan(groundY, 0, true);
        double full = groundY + Math.max(1.0, drop);
        if (top >= full) return new EggPlan(full, normalTicks, false);
        int ticks = Math.max(30, (int) Math.round(normalTicks * (top - groundY) / Math.max(1.0, drop)));
        return new EggPlan(top, Math.min(ticks, normalTicks), false);
    }

    /** First collision block above the spot (its bottom Y), scanning the cube's column up to the fall height; NaN when open. */
    static double findCeiling(ServerLevel level, Vec3 ground, double drop) {
        int x = net.minecraft.util.Mth.floor(ground.x), z = net.minecraft.util.Mth.floor(ground.z);
        int from = net.minecraft.util.Mth.floor(ground.y) + 1, to = Math.min(level.getMaxY(), (int) Math.ceil(ground.y + drop + SIZE + 1));
        net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int y = from; y <= to; y++) {
            p.set(x, y, z);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return y;
        }
        return Double.NaN;
    }

    /** Spawn-egg cube at the targeted spot (ground = bottom centre of the spawn block). */
    public static ZuckerborgCube createForEgg(ServerLevel level, Vec3 ground) {
        double drop = AdmiralTuning.d("update3_end_arrival.cube_drop_height_blocks", 80);
        EggPlan plan = planEgg(ground.y, findCeiling(level, ground, drop), level.getMaxY(), drop, descendTicks());
        ZuckerborgCube c = new ZuckerborgCube(ModEntities.ZUCKERBORG_CUBE.get(), level);
        c.egg = true;
        c.groundY = ground.y;
        c.startY = plan.startY();
        c.descendDur = plan.descendTicks();
        c.setPos(ground.x, plan.skipDescent() ? ground.y : plan.startY(), ground.z);
        if (plan.skipDescent()) c.setStage(SHATTER); // roof fallback: no room to fall, play only the shatter
        return c;
    }

    public double groundY() { return groundY; }

    /**
     * update6: the satellite dish summon. The update3 cube intro (fall, landed pulse, shatter, Admiral climb_out) at the dish spot,
     * tracked by {@link EggArrivals} like the spawn egg (save/reload resume, timeout fallback). Facing the nearest player.
     */
    public static boolean summonFromDish(ServerLevel sl, net.minecraft.core.BlockPos pos, boolean truce) {
        EggArrivals arrivals = EggArrivals.get(sl.getServer());
        if (arrivals.full()) return false;
        ZuckerborgCube cube = createForEgg(sl, Vec3.atBottomCenterOf(pos));
        Player p = sl.getNearestPlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 128, false);
        float yaw = p == null ? 0f : (float) (Math.atan2(-(p.getX() - (pos.getX() + 0.5)), p.getZ() - (pos.getZ() + 0.5)) * 180 / Math.PI);
        cube.eggYaw = yaw;
        cube.truce = truce;
        if (!sl.addFreshEntity(cube)) return false;
        arrivals.track(sl, cube, yaw, cube.cutsceneTicks());
        return true;
    }

    /** Length of the whole egg cutscene in ticks (fall + landed + shatter). */
    public int cutsceneTicks() { return descendDur + (descendDur > 0 ? landedTicks() : 0) + shatterTicks(); }

    /** Short visual-only lightning burst at a landing (no fire, no damage, no block changes). */
    void landingBurst(ServerLevel sl) {
        for (int i = 0; i < 3; i++) {
            net.minecraft.world.entity.LightningBolt bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(sl, EntitySpawnReason.EVENT);
            if (bolt == null) continue;
            double a = sl.getRandom().nextDouble() * Math.PI * 2, d = i == 0 ? 0 : 3 + sl.getRandom().nextDouble() * 6;
            bolt.setVisualOnly(true);
            bolt.snapTo(getX() + Math.cos(a) * d, groundY, getZ() + Math.sin(a) * d);
            sl.addFreshEntity(bolt);
        }
    }

    static int descendTicks() { return AdmiralTuning.i("update3_end_arrival.cube_descend_ticks", 160); }
    static int landedTicks() { return AdmiralTuning.i("update3_end_arrival.cube_landed_ticks", 40); }
    /** shatter_burst marker (0.3 s). */
    static final int BURST_TICK = 6;

    static int shatterTicks() { return AdmiralTuning.i("update3_end_arrival.cube_shatter_ticks", 30); }

    /** Pure: eased descent height (fast, then braking into the landing). */
    public static double descentY(double startY, double groundY, int tick, int dur) {
        double u = Math.max(0, Math.min(1, tick / (double) Math.max(1, dur)));
        double e = 1 - (1 - u) * (1 - u) * (1 - u);
        return startY + (groundY - startY) * e;
    }

    public int stage() { return entityData.get(DATA_STAGE); }

    void setStage(int s) { entityData.set(DATA_STAGE, (byte) s); stageTicks = 0; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(DATA_STAGE, (byte) DESCEND); }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        try {
            stageTicks++;
            if (egg && ++totalTicks > cutsceneTicks() + EggArrivals.timeoutMargin() / 2) throw new IllegalStateException("egg cutscene timed out");
            switch (stage()) {
                case DESCEND -> {
                    int d = egg ? descendDur : descendTicks();
                    double y = descentY(startY, groundY, stageTicks, d);
                    setDeltaMovement(0, y - getY(), 0);
                    setPos(getX(), y, getZ());
                    if (stageTicks % 30 == 1) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 6f, 0.6f);
                    if (stageTicks >= d) {
                        setPos(getX(), groundY, getZ());
                        setDeltaMovement(Vec3.ZERO);
                        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 4f, 0.5f);
                        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 6f, 0.7f);
                        BossVfx.send(sl, VfxKind.SHOCKWAVE, getId(), position().add(0, 0.1, 0), new Vec3(0, 1, 0), 3, 20, 9f); // client anchors to vfx_impact
                        if (egg) landingBurst(sl);
                        setStage(LANDED);
                    }
                }
                case LANDED -> {
                    setDeltaMovement(Vec3.ZERO);
                    if (stageTicks % 20 == 1) sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 4f, 0.8f);
                    if (stageTicks >= landedTicks()) {
                        setStage(SHATTER); // shatter_crack (t0)
                        sl.playSound(null, getX(), getY() + SIZE / 2, getZ(), SoundEvents.GLASS_HIT, SoundSource.HOSTILE, 4f, 0.5f);
                        sl.playSound(null, getX(), getY() + SIZE / 2, getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 5f, 0.7f);
                    }
                }
                default -> {
                    if (egg && descendDur == 0 && stageTicks == 1) landingBurst(sl);
                    if (stageTicks == BURST_TICK) { // shatter_burst (t6): shards, sounds, the Admiral starts climb_out in the same tick
                        Vec3 c = position().add(0, SIZE / 2, 0);
                        BossVfx.send(sl, VfxKind.CUBE_SHATTER, getId(), c, Vec3.ZERO, 3, 50, SIZE); // client anchors to vfx_core
                        BossVfx.send(sl, VfxKind.SHOCKWAVE, getId(), position().add(0, 0.1, 0), new Vec3(0, 1, 0), 3, 24, 12f);
                        sl.playSound(null, c.x, c.y, c.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 6f, 0.6f);
                        sl.playSound(null, c.x, c.y, c.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 6f, 0.9f);
                        sl.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 5f, 0.8f);
                    }
                    if (!admiralSpawned && stageTicks >= BURST_TICK) spawnAdmiral(sl);
                    if (stageTicks >= shatterTicks()) {
                        if (!admiralSpawned) spawnAdmiral(sl);
                        finished(sl);
                        discard();
                    }
                }
            }
        } catch (Throwable t) {
            // never crash the server tick over a cinematic: skip straight to the reveal
            com.mojang.logging.LogUtils.getLogger().warn("Zuckerwars: Zuckerborg Cube tick failed, revealing the Admiral", t);
            if (!admiralSpawned) spawnAdmiral(sl);
            finished(sl);
            discard();
        }
    }

    void finished(ServerLevel sl) {
        if (egg) EggArrivals.get(sl.getServer()).complete(getUUID());
        else EndArrival.get(sl.getServer()).cubeFinished(getUUID());
    }

    /** Spawns the Admiral at the spot and starts climb_out. Used by the cube and by the egg timeout. */
    static boolean spawnBoss(ServerLevel sl, Vec3 ground, float yaw, boolean truce) {
        ZuckerborgGrandAdmiral boss = ModEntities.ZUCKERBORG_GRAND_ADMIRAL.get().create(sl, EntitySpawnReason.EVENT);
        if (boss == null) return false;
        boss.snapTo(ground.x, ground.y, ground.z, yaw, 0);
        boss.setYHeadRot(yaw);
        boss.setYBodyRot(yaw);
        boss.startClimbOut(truce);
        return sl.addFreshEntity(boss);
    }

    void spawnAdmiral(ServerLevel sl) {
        admiralSpawned = true;
        Player p = sl.getNearestPlayer(this, 128);
        float yaw = egg ? eggYaw : p == null ? getYRot() : (float) (Math.atan2(-(p.getX() - getX()), p.getZ() - getZ()) * 180 / Math.PI);
        spawnBoss(sl, new Vec3(getX(), groundY, getZ()), yaw, !egg || truce);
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
        entityData.set(DATA_STAGE, (byte) Math.max(0, Math.min(2, in.getIntOr("zw_stage", 0))));
        stageTicks = in.getIntOr("zw_stage_ticks", 0);
        startY = in.getDoubleOr("zw_start_y", getY());
        groundY = in.getDoubleOr("zw_ground_y", getY());
        admiralSpawned = in.getBooleanOr("zw_admiral_spawned", false);
        egg = in.getBooleanOr("zw_egg", false);
        truce = in.getBooleanOr("zw_truce", false);
        descendDur = in.getIntOr("zw_descend_dur", 0);
        eggYaw = in.getFloatOr("zw_egg_yaw", 0f);
        totalTicks = in.getIntOr("zw_total_ticks", 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putInt("zw_stage", stage());
        out.putInt("zw_stage_ticks", stageTicks);
        out.putDouble("zw_start_y", startY);
        out.putDouble("zw_ground_y", groundY);
        out.putBoolean("zw_admiral_spawned", admiralSpawned);
        out.putBoolean("zw_egg", egg);
        out.putBoolean("zw_truce", truce);
        out.putInt("zw_descend_dur", descendDur);
        out.putFloat("zw_egg_yaw", eggYaw);
        out.putInt("zw_total_ticks", totalTicks);
    }

    // ---------------------------------------------------------------- GeckoLib

    private static final Map<String, Optional<RawAnimation>> ANIMS = new ConcurrentHashMap<>();

    static Optional<RawAnimation> anim(String shortName, boolean hold) {
        return ANIMS.computeIfAbsent(shortName, n -> {
            String full = AdmiralAnim.resolver.apply("zuckerborg_cube", n);
            if (full == null) return Optional.empty();
            return Optional.of(hold ? RawAnimation.begin().thenPlayAndHold(full) : RawAnimation.begin().thenLoop(full));
        });
    }

    /** LANDED: land_impact (if the model has it) once, then the pulse loop. */
    static Optional<RawAnimation> landed() {
        return ANIMS.computeIfAbsent("#landed", k -> {
            String impact = AdmiralAnim.resolver.apply("zuckerborg_cube", "land_impact"), pulse = AdmiralAnim.resolver.apply("zuckerborg_cube", "pulse");
            if (impact == null && pulse == null) return Optional.empty();
            RawAnimation r = RawAnimation.begin();
            if (impact != null) r = r.thenPlay(impact);
            return Optional.of(pulse != null ? r.thenLoop(pulse) : r);
        });
    }

    public static void clearAnimCache() { ANIMS.clear(); }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<ZuckerborgCube>("main", 4, test -> {
            int st = test.animatable().stage();
            Optional<RawAnimation> a = st == DESCEND ? anim("descend", false) : st == LANDED ? landed() : anim("shatter", true);
            return a.map(test::setAndContinue).orElse(PlayState.STOP);
        })
            // the update3 cube clips carry instruction / particle / sound markers that are handled server-side by the cube's own
            // timers (shatter_burst etc.): explicit no-op handlers so GeckoLib does not warn
            .setCustomInstructionKeyframeHandler(e -> {})
            .setParticleKeyframeHandler(e -> {})
            .setSoundKeyframeHandler(e -> {}));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }
}
