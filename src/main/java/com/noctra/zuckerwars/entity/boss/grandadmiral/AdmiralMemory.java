package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Per-player attacker memory (AI_DESIGN §3). Attackers are never forgotten until the boss dies. */
public final class AdmiralMemory {
    public static final class AttackerRecord {
        public final UUID uuid;
        public String name = "";
        public long firstHitTick, lastHitTick;
        public float totalDamage, recentDamage;
        public int hitCount;
        // runtime only
        public long respawnGraceUntil;
        public long lastBossHitTick = -1000;
        public int comboHits;
        public long finisherGraceUntil;

        AttackerRecord(UUID uuid) { this.uuid = uuid; }
    }

    public final Map<UUID, AttackerRecord> attackers = new HashMap<>();
    public @Nullable UUID currentTarget;
    public @Nullable UUID preferredTarget;
    public boolean fightActive;
    public long targetLockUntil;

    /** The player responsible for a damage source: direct, projectile owner, pet owner, TNT/area-cloud owner. */
    public static @Nullable Player resolveResponsiblePlayer(DamageSource src) {
        Entity e = src.getEntity();
        for (int depth = 0; e != null && depth < 4; depth++) {
            if (e instanceof Player p) return p;
            if (e instanceof OwnableEntity own) e = own.getOwner();
            else if (e instanceof Projectile proj) e = proj.getOwner();
            else if (e instanceof TraceableEntity tr) e = tr.getOwner();
            else return null;
        }
        return null;
    }

    public AttackerRecord recordAttack(Player p, float amount, long gameTime) {
        AttackerRecord r = attackers.computeIfAbsent(p.getUUID(), AttackerRecord::new);
        if (r.hitCount == 0) r.firstHitTick = gameTime;
        r.name = p.getGameProfile().name();
        r.lastHitTick = gameTime;
        r.totalDamage += amount;
        r.recentDamage += amount;
        r.hitCount++;
        return r;
    }

    public @Nullable AttackerRecord get(UUID id) { return attackers.get(id); }

    /** recentDamage halves every recent_damage_halflife_ticks (300). Called once per tick. */
    public void decay() {
        double half = AdmiralTuning.d("targeting.recent_damage_halflife_ticks", 300);
        float f = (float) Math.pow(0.5, 1.0 / half);
        for (AttackerRecord r : attackers.values()) r.recentDamage *= f;
    }

    public static boolean validAttacker(@Nullable ServerPlayer p) {
        return p != null && p.isAlive() && !p.isCreative() && !p.isSpectator();
    }

    public void save(ValueOutput out) {
        out.putBoolean("fightActive", fightActive);
        out.storeNullable("currentTarget", UUIDUtil.CODEC, currentTarget);
        out.storeNullable("preferredTarget", UUIDUtil.CODEC, preferredTarget);
        ValueOutput.ValueOutputList list = out.childrenList("attackers");
        for (AttackerRecord r : attackers.values()) {
            ValueOutput c = list.addChild();
            c.store("uuid", UUIDUtil.CODEC, r.uuid);
            c.putString("name", r.name);
            c.putLong("first", r.firstHitTick);
            c.putLong("last", r.lastHitTick);
            c.putFloat("total", r.totalDamage);
            c.putFloat("recent", r.recentDamage);
            c.putInt("hits", r.hitCount);
        }
    }

    public void load(ValueInput in) {
        fightActive = in.getBooleanOr("fightActive", false);
        currentTarget = in.read("currentTarget", UUIDUtil.CODEC).orElse(null);
        preferredTarget = in.read("preferredTarget", UUIDUtil.CODEC).orElse(null);
        attackers.clear();
        in.childrenListOrEmpty("attackers").stream().forEach(c -> {
            Optional<UUID> id = c.read("uuid", UUIDUtil.CODEC);
            if (id.isEmpty()) return;
            AttackerRecord r = new AttackerRecord(id.get());
            r.name = c.getStringOr("name", "");
            r.firstHitTick = c.getLongOr("first", 0);
            r.lastHitTick = c.getLongOr("last", 0);
            r.totalDamage = c.getFloatOr("total", 0);
            r.recentDamage = c.getFloatOr("recent", 0);
            r.hitCount = c.getIntOr("hits", 0);
            attackers.put(r.uuid, r);
        });
    }
}
