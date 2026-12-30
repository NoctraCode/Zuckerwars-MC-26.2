package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noctra.zuckerwars.registry.ModTags;

import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.vfx.BossVfx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Server-side hit volumes, beams and the slam sphere (IMPLEMENTATION_NOTES §10). Tested only on the hit tick H. */
public final class HitResolver {
    private HitResolver() {}

    static double vol(String volume, String key, double def) { return AdmiralTuning.d("hit_volumes." + volume + "." + key, def); }

    static double[] band(String volume, double lo, double hi) {
        double[] y = AdmiralTuning.doubles("hit_volumes." + volume + ".y", new double[] {lo, hi});
        return y.length >= 2 ? y : new double[] {lo, hi};
    }

    /** Valid victim: not the boss, not a Zuckerborg, alive, not creative/spectator, not in respawn grace. */
    static boolean valid(ZuckerborgGrandAdmiral boss, LivingEntity e) {
        if (e == boss || !e.isAlive() || e instanceof ArmorStand) return false;
        if (e.getType().builtInRegistryHolder().is(ModTags.ZUCKERBORG)) return false;
        if (e instanceof ServerPlayer p) {
            if (p.isCreative() || p.isSpectator()) return false;
            if (p.tickCount < AdmiralTuning.i("targeting.respawn_grace_ticks", 100)) return false;
            AdmiralMemory.AttackerRecord r = boss.memory.get(p.getUUID());
            if (r != null && boss.level().getGameTime() < r.respawnGraceUntil) return false;
            if (boss.level().getDifficulty() == Difficulty.PEACEFUL) return false;
        }
        return true;
    }

    /** Melee volume test in the boss's yaw frame. */
    public static List<LivingEntity> melee(ZuckerborgGrandAdmiral boss, String volume) {
        float yawRad = boss.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0, Mth.cos(yawRad));
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 origin = boss.position();
        List<LivingEntity> out = new ArrayList<>();
        boolean ring = volume.equals("ground_finisher_ring");
        boolean arc = volume.equals("roundhouse") || volume.equals("low_sweep");
        double reach = ring ? vol(volume, "radius", 3.0) + 1.0 : arc ? vol(volume, "radius", 3.4) : vol(volume, "fwd", 3.0);
        AABB search = boss.getBoundingBox().inflate(reach + 2.0, 2.0, reach + 2.0);
        for (LivingEntity e : boss.level().getEntitiesOfClass(LivingEntity.class, search, e -> valid(boss, e))) {
            double hw = e.getBbWidth() / 2.0;
            Vec3 rel = e.position().subtract(origin);
            Vec3 relH = new Vec3(rel.x, 0, rel.z);
            double minY = e.getY() - boss.getY(), maxY = minY + e.getBbHeight();
            if (ring) {
                Vec3 centre = origin.add(fwd.scale(0.6));
                double r = vol(volume, "radius", 3.0);
                double airborne = vol(volume, "airborne_avoid_height", 1.0);
                double dist = Math.hypot(e.getX() - centre.x, e.getZ() - centre.z);
                boolean grounded = e.onGround() || minY <= airborne;
                if (dist <= r + hw && grounded && minY > -3.0 && minY <= airborne) out.add(e);
                continue;
            }
            double[] y = band(volume, 1.5, 4.5);
            if (maxY < y[0] || minY > y[1]) continue;
            double dist = relH.length();
            double angle = dist < 1e-3 ? 0 : Math.toDegrees(Math.acos(Mth.clamp(relH.normalize().dot(fwd), -1, 1)));
            if (arc) {
                double r = vol(volume, "radius", 3.4), arcDeg = vol(volume, "arc_deg", 70);
                if (dist <= r + hw && angle <= arcDeg) out.add(e);
            } else {
                double f = relH.dot(fwd), lat = Math.abs(relH.dot(right));
                double len = vol(volume, "fwd", 3.0), width = vol(volume, "width", 2.0), cone = vol(volume, "cone_deg", 45);
                if (f >= -0.5 && f <= len + hw && lat <= width / 2.0 + hw && (dist < 1.5 || angle <= cone)) out.add(e);
            }
        }
        if (AdmiralTuning.b("debug.draw_hit_volumes", false) && boss.level() instanceof ServerLevel sl) {
            Vec3 c = origin.add(fwd.scale(Math.min(reach, 3.0) / 2)).add(0, 2.5, 0);
            BossVfx.send(sl, VfxKind.IMPACT_FLASH, -1, c, Vec3.ZERO, boss.phase, 10, (float) reach);
        }
        return out;
    }

    /** Knockback for a melee volume: (kb, up). */
    public static double[] knockback(String volume) {
        double kb = vol(volume, "kb", 0.5), up = vol(volume, "up", 0.0);
        return new double[] {kb, up};
    }

    /** Beam from origin along dir; stops at the first collider block; hits living entities whose box (inflated by radius) the ray crosses. */
    public static List<LivingEntity> beam(ZuckerborgGrandAdmiral boss, Vec3 origin, Vec3 dir, double length, double radius) {
        Vec3 end = origin.add(dir.normalize().scale(length));
        BlockHitResult bhr = boss.level().clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss));
        if (bhr.getType() != HitResult.Type.MISS) end = bhr.getLocation();
        final Vec3 stop = end;
        List<LivingEntity> out = new ArrayList<>();
        AABB search = new AABB(origin, stop).inflate(radius + 1.0);
        for (LivingEntity e : boss.level().getEntitiesOfClass(LivingEntity.class, search, e -> valid(boss, e))) {
            if (e.getBoundingBox().inflate(radius).clip(origin, stop).isPresent() || e.getBoundingBox().inflate(radius).contains(origin)) out.add(e);
        }
        return out;
    }

    /** Visual beam (GPU VFX) from origin to the first block along dir, length capped. */
    public static Vec3 beamEnd(ZuckerborgGrandAdmiral boss, Vec3 origin, Vec3 dir, double length) {
        Vec3 end = origin.add(dir.normalize().scale(length));
        BlockHitResult bhr = boss.level().clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss));
        return bhr.getType() != HitResult.Type.MISS ? bhr.getLocation() : end;
    }

    /** Slam shockwave: sphere radius r around the locked impact point, vertical band, no LOS check. */
    public static List<LivingEntity> slam(ZuckerborgGrandAdmiral boss, Vec3 impact) {
        double r = AdmiralTuning.d("phase2.slam.radius", 5), v = AdmiralTuning.d("phase2.slam.vertical", 3);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : boss.level().getEntitiesOfClass(LivingEntity.class, new AABB(impact, impact).inflate(r + 1, v + 1, r + 1), e -> valid(boss, e))) {
            double dh = Math.hypot(e.getX() - impact.x, e.getZ() - impact.z);
            double dy = e.getY() - impact.y;
            if (dh <= r + e.getBbWidth() / 2 && dy >= -v && dy <= v) out.add(e);
        }
        return out;
    }

    /**
     * Apply one landed hit: the rolled base damage (AdmiralDamage) times the difficulty multiplier for players, with the
     * zuckerborg damage type (armor applies; strike/shockwave get 40% penetration in AdmiralDamage#onIncomingDamage), then knockback.
     */
    public static boolean apply(ZuckerborgGrandAdmiral boss, ServerLevel level, LivingEntity victim, DamageSource src, Vec3 from, double kb, double up, double roll) {
        if (victim.isPassenger()) victim.stopRiding();
        float dmg = AdmiralDamage.scaled(roll, victim);
        if (dmg <= 0f) return false;
        boolean hurt = victim.hurtServer(level, src, dmg);
        if (hurt) {
            double dx = from.x - victim.getX(), dz = from.z - victim.getZ();
            if (dx * dx + dz * dz < 1e-4) { dx = Mth.sin(boss.getYRot() * Mth.DEG_TO_RAD); dz = -Mth.cos(boss.getYRot() * Mth.DEG_TO_RAD); }
            if (kb > 0) victim.knockback(kb, dx, dz, src, dmg);
            if (up != 0) { victim.setDeltaMovement(victim.getDeltaMovement().add(0, up, 0)); victim.hurtMarked = true; }
        }
        return hurt;
    }

    static JsonObject obj(JsonElement e) { return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
}
