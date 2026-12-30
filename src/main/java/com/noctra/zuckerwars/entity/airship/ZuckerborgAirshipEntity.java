package com.noctra.zuckerwars.entity.airship;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.boss.grandadmiral.AdmiralMemory;
import com.noctra.zuckerwars.entity.boss.grandadmiral.BossTrailManager;
import com.noctra.zuckerwars.entity.boss.grandadmiral.Breadcrumb;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.ZuckerborgHighVoltageTurret;
import com.noctra.zuckerwars.entity.turret.ZuckerborgTurret;
import com.noctra.zuckerwars.entity.zborg.ZborgMob;
import com.noctra.zuckerwars.network.VfxKind;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.vfx.BossVfx;
import com.noctra.zuckerwars.world.EntityChunkLoader;
import com.noctra.zuckerwars.world.portal.BossPortalManager;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * update15: "Zuckerborg Airship Galleon" — hostile Zuckerborg-affiliated version of the SCU Airship Galleon.
 * - Dark blue & black hull with glowing light-blue circuit traces (Iris-safe ZuckerGlowLayer).
 * - 800 HP default (configurable), does NOT need fuel to fly, uses the same terrain-following rules as the SCU Galleon.
 * - Armed with 12 always-powered, infinite-ammo, 60-block-range Zuckerborg weapons:
 *   4 Zuckerborg cannons on the middle deck (2 port, 2 starboard), 4 Zuckerborg turrets on the top deck,
 *   and 4 Zuckerborg High Voltage Sentry Turrets.
 * - Only targets players and non-Zuckerborg mobs.
 * - Players can board and deal damage, but cannot access any inventory/menu/chest.
 * - Persistent Grand Admiral attacker memory: always follows and targets the player who last attacked it
 *   no matter where they are, staying < 118 blocks away, using larger 17x26 Galleon portals across dimensions/long distances.
 * - Plays low-health damage VFX (Iris-hooked); at 0 HP crashes, falls apart with alarms & Iris VFX, and drops a Satellite Dish.
 */
public class ZuckerborgAirshipEntity extends AirshipEntity implements ZborgMob {
    /** 4 top-deck corners -> 4 Zuckerborg Turrets */
    public static final int[] TOP_TURRET_SLOTS = { 0, 1, 2, 3 };
    /** 2 bow + 2 stern -> 4 Zuckerborg High Voltage Sentry Turrets */
    public static final int[] HV_TURRET_SLOTS = { 4, 5, 6, 7 };
    /** 2 port + 2 starboard middle-deck broadsides -> 4 Zuckerborg Cannons */
    public static final int[] MIDDLE_CANNON_SLOTS = { 10, 13, 18, 21 };

    static {
        BossPortalManager.ARRIVAL_HOOKS.add(info -> {
            if (info.entity() instanceof ZuckerborgAirshipEntity ship) {
                ship.onPortalArrive(info.pairId());
            }
        });
    }

    private final AdmiralMemory memory = new AdmiralMemory();
    private final EntityChunkLoader.Holder chunkHolder = new EntityChunkLoader.Holder(2);
    private boolean weaponsSpawned = false;
    private boolean dishDropped = false;
    private int crashTickCounter = 0;
    private long portalPairId = -1;
    private long portalCooldownUntil = 0;
    private int portalFlyTicks = 0;
    private int trailNodeIndex = -1;
    private float patrolAngle = 0f;
    private double patrolOriginX = Double.NaN;
    private double patrolOriginZ = Double.NaN;
    private double patrolCruiseY = 92.0;

    /** update16: synced compact weapon status "C1:hp:max:alive;..." for the client HUD bars. */
    public static final EntityDataAccessor<String> DATA_WEAPON_BARS = SynchedEntityData.defineId(ZuckerborgAirshipEntity.class, EntityDataSerializers.STRING);
    /** update16/20: synced weapon-bar visibility radius (server config, default 200). */
    public static final EntityDataAccessor<Float> DATA_WEAPON_BAR_RADIUS = SynchedEntityData.defineId(ZuckerborgAirshipEntity.class, EntityDataSerializers.FLOAT);
    /** update20: synced comma-separated UUIDs of players who have attacked this galleon (or its weapons). */
    public static final EntityDataAccessor<String> DATA_ATTACKER_UUIDS = SynchedEntityData.defineId(ZuckerborgAirshipEntity.class, EntityDataSerializers.STRING);
    private @Nullable ServerBossEvent zbBossBar;
    private String lastWeaponBars = "";
    private String lastAttackerUuids = "";

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_WEAPON_BARS, "");
        builder.define(DATA_WEAPON_BAR_RADIUS, 200.0f);
        builder.define(DATA_ATTACKER_UUIDS, "");
    }

    public String getWeaponBarsData() { return entityData.get(DATA_WEAPON_BARS); }
    public float getWeaponBarRadius() { return entityData.get(DATA_WEAPON_BAR_RADIUS); }
    public String getAttackerUuidsData() { return entityData.get(DATA_ATTACKER_UUIDS); }
    public @Nullable ServerBossEvent getZbBossBar() { return zbBossBar; }

    public boolean hasPlayerAttacked(@Nullable UUID playerId) {
        return playerId != null && memory.attackers.containsKey(playerId);
    }

    /** Client- and server-safe check of whether playerId is synced as an attacker of this galleon. */
    public boolean isAttackerSynced(@Nullable UUID playerId) {
        if (playerId == null) return false;
        if (!level().isClientSide() && memory.attackers.containsKey(playerId)) return true;
        String raw = entityData.get(DATA_ATTACKER_UUIDS);
        if (raw == null || raw.isEmpty()) return false;
        String needle = playerId.toString();
        for (String token : raw.split(",")) {
            if (needle.equals(token)) return true;
        }
        return false;
    }

    private void syncAttackerUuidsData() {
        if (level().isClientSide()) return;
        String joined;
        if (memory.attackers.isEmpty()) {
            joined = "";
        } else {
            TreeSet<String> sorted = new TreeSet<>();
            for (UUID id : memory.attackers.keySet()) sorted.add(id.toString());
            joined = String.join(",", sorted);
        }
        if (!joined.equals(lastAttackerUuids)) {
            lastAttackerUuids = joined;
            entityData.set(DATA_ATTACKER_UUIDS, joined);
        }
    }

    /** update20: red boss bar visible ONLY within boss_bar_radius (default 200) of players who attacked this galleon. */
    @Override
    protected void tickBossBar(ServerLevel level) {
        if (zbBossBar == null) {
            zbBossBar = new ServerBossEvent(getUUID(), Component.translatable("entity.zuckerwars.zuckerborg_airship_galleon"),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        }
        syncAttackerUuidsData();
        zbBossBar.setName(hasCustomName() ? getCustomName() : Component.translatable("entity.zuckerwars.zuckerborg_airship_galleon"));
        zbBossBar.setColor(BossEvent.BossBarColor.RED);
        zbBossBar.setProgress(isCrashing() ? 0f : getHealthFraction());
        double radius = ZuckerwarsConfig.zbGalleonBossBarRadius();
        double r2 = radius * radius;
        boolean shipActive = !isRemoved() && isAlive() && !isCrashing();
        for (ServerPlayer sp : level.players()) {
            boolean in = shipActive && sp.isAlive() && hasPlayerAttacked(sp.getUUID()) && sp.distanceToSqr(this) <= r2;
            if (in) zbBossBar.addPlayer(sp); else zbBossBar.removePlayer(sp);
        }
        for (ServerPlayer tracked : new ArrayList<>(zbBossBar.getPlayers())) {
            if (!shipActive || tracked.level() != level || tracked.isRemoved() || !tracked.isAlive()
                    || !hasPlayerAttacked(tracked.getUUID()) || tracked.distanceToSqr(this) > r2) {
                zbBossBar.removePlayer(tracked);
            }
        }
        updateWeaponBars(level);
    }

    private void clearZbBossBar() {
        if (zbBossBar != null) zbBossBar.removeAllPlayers();
    }

    static String labelForSlot(int slot) {
        for (int i = 0; i < MIDDLE_CANNON_SLOTS.length; i++) if (MIDDLE_CANNON_SLOTS[i] == slot) return "C" + (i + 1);
        for (int i = 0; i < TOP_TURRET_SLOTS.length; i++) if (TOP_TURRET_SLOTS[i] == slot) return "T" + (i + 1);
        for (int i = 0; i < HV_TURRET_SLOTS.length; i++) if (HV_TURRET_SLOTS[i] == slot) return "HV" + (i + 1);
        return "W" + slot;
    }

    /** Builds the compact weapon bar string from the live mounted weapons (destroyed/missing = 0 HP, dead). */
    public String buildWeaponBars(ServerLevel sl) {
        StringBuilder sb = new StringBuilder();
        int[][] groups = { MIDDLE_CANNON_SLOTS, TOP_TURRET_SLOTS, HV_TURRET_SLOTS };
        for (int[] g : groups) {
            for (int slot : g) {
                UUID id = mountedTurrets.get(slot);
                Entity e = id == null ? null : sl.getEntity(id);
                float hp = 0f, max = 1f;
                boolean alive = false;
                if (e instanceof LivingEntity le && le.isAlive()) {
                    hp = le.getHealth();
                    max = le.getMaxHealth();
                    alive = true;
                } else if (e instanceof LivingEntity le) {
                    max = le.getMaxHealth();
                }
                if (sb.length() > 0) sb.append(';');
                sb.append(labelForSlot(slot)).append(':').append(Math.round(hp * 10f) / 10f).append(':')
                    .append(Math.round(max * 10f) / 10f).append(':').append(alive ? 1 : 0);
            }
        }
        return sb.toString();
    }

    private void updateWeaponBars(ServerLevel sl) {
        String data = buildWeaponBars(sl);
        if (!data.equals(lastWeaponBars)) {
            lastWeaponBars = data;
            entityData.set(DATA_WEAPON_BARS, data);
        }
        float wr = (float) ZuckerwarsConfig.zbGalleonWeaponBarRadius();
        if (Math.abs(entityData.get(DATA_WEAPON_BAR_RADIUS) - wr) > 0.01f) entityData.set(DATA_WEAPON_BAR_RADIUS, wr);
    }

    public ZuckerborgAirshipEntity(EntityType<? extends AirshipEntity> type, Level level) {
        super(type, level);
        this.storageDropped = true; // Never drop SCU player containers; drops Satellite Dish on crash death
        float hp = (float) ZuckerwarsConfig.zbGalleonHealth();
        this.entityData.set(DATA_MAX_HEALTH, hp);
        this.entityData.set(DATA_HEALTH, hp);
    }

    @Override public boolean isZuckerborgAirship() { return true; }
    @Override protected double getConfiguredMaxHealth() { return ZuckerwarsConfig.zbGalleonHealth(); }
    @Override public boolean allowsPlayerInventoryAccess() { return false; }

    public AdmiralMemory getMemory() { return memory; }
    public @Nullable UUID getLastAttackingPlayerId() { return memory.currentTarget; }
    public long getActivePortalPairId() { return portalPairId; }

    public void recordPlayerAttack(Player p, float amount) {
        if (p == null || p.isCreative() || p.isSpectator()) return;
        memory.recordAttack(p, Math.max(0.1f, amount), level().getGameTime());
        memory.fightActive = true;
        memory.currentTarget = p.getUUID();
        memory.preferredTarget = p.getUUID();
        trailNodeIndex = -1;
        syncAttackerUuidsData();
        if (p instanceof ServerPlayer sp && level() instanceof ServerLevel sl && sl.getServer() != null) {
            BossTrailManager.get(sl.getServer()).startTracking(this.getUUID(), sp);
        }
    }

    /** update20: Zuckerborg Airship Galleon is immune to suffocation, poison, drowning, and all fire/lava damage. */
    public static boolean isZbImmuneDamageSource(DamageSource source) {
        if (source == null) return false;
        if (AirshipEntity.isImmuneDamageSource(source)) return true;
        if (source.is(DamageTypes.DROWN) || "drown".equals(source.getMsgId())) return true;
        if (source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypes.IN_FIRE)
                || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.CAMPFIRE)) {
            return true;
        }
        return false;
    }

    @Override public boolean fireImmune() { return true; }
    @Override public boolean displayFireAnimation() { return false; }
    @Override public void setRemainingFireTicks(int ticks) { super.setRemainingFireTicks(0); }
    @Override public int getAirSupply() { return getMaxAirSupply(); }
    @Override public void setAirSupply(int air) { super.setAirSupply(getMaxAirSupply()); }

    @Override
    public boolean hurtFromPart(ServerLevel level, AirshipPartEntity part, DamageSource source, float amount) {
        // Players boarding the Zuckerborg Airship can damage ANY part (including helm/deck/hull)
        return hurtServer(level, source, amount);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (isCrashing() || isZbImmuneDamageSource(source)) return false;
        // Friendly-fire immunity from Zuckerborg-affiliated entities
        if (ZuckerwarsConfig.zborgNoFriendlyFire()) {
            Entity src = source.getEntity();
            Entity dir = source.getDirectEntity();
            if ((src != null && ZborgFaction.affiliated(src)) || (dir != null && ZborgFaction.affiliated(dir))) {
                return false;
            }
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            Player responsible = AdmiralMemory.resolveResponsiblePlayer(source);
            if (responsible != null && !responsible.isCreative() && !responsible.isSpectator()) {
                recordPlayerAttack(responsible, amount);
            }
            if (getAirshipHealth() <= 0.0f && !isCrashing()) {
                beginCrashSequence(level);
            }
        }
        return hurt;
    }

    /** Starts the dramatic 0-HP crash, alarm siren, and falling-apart sequence. */
    public void beginCrashSequence(ServerLevel level) {
        if (isCrashing()) return;
        entityData.set(DATA_CRASHING, true);
        entityData.set(DATA_CRASH_TICKS, 0);
        entityData.set(DATA_ALARM_ACTIVE, true);
        crashTickCounter = 0;
        // Abort any open portal when crashing
        if (portalPairId >= 0 && level.getServer() != null) {
            BossPortalManager.get(level.getServer()).abortForBoss(level.getServer(), this.getUUID());
            portalPairId = -1;
        }
        BossVfx.send(level, VfxKind.DEATH_BURST, getId(), position().add(0, 5.0, 0), Vec3.ZERO, 3, 25, 10.0f);
        level.playSound(null, getX(), getY() + 6.0, getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.0f, 0.65f);
        level.playSound(null, getX(), getY() + 8.0, getZ(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 3.5f, 1.35f);
    }

    /** Spawns and mounts the 12 Zuckerborg weapons onto the Galleon's hardpoints if not already mounted. */
    public void ensureWeaponsMounted(ServerLevel level) {
        if (weaponsSpawned) return;
        weaponsSpawned = true;
        // 4 top-deck Zuckerborg Turrets
        for (int slot : TOP_TURRET_SLOTS) {
            if (mountedTurrets.containsKey(slot)) continue;
            ZuckerborgTurret t = ModEntities.ZUCKERBORG_TURRET.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (t != null) {
                Vec3 wp = localToWorld(HARDPOINTS.get(slot).localPos());
                t.setPos(wp.x, wp.y, wp.z);
                t.setMountedAirship(this.getUUID(), slot);
                level.addFreshEntity(t);
                mountedTurrets.put(slot, t.getUUID());
            }
        }
        // 4 Zuckerborg High Voltage Sentry Turrets (bow + stern)
        for (int slot : HV_TURRET_SLOTS) {
            if (mountedTurrets.containsKey(slot)) continue;
            ZuckerborgHighVoltageTurret t = ModEntities.ZUCKERBORG_HIGH_VOLTAGE_TURRET.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (t != null) {
                Vec3 wp = localToWorld(HARDPOINTS.get(slot).localPos());
                t.setPos(wp.x, wp.y, wp.z);
                t.setMountedAirship(this.getUUID(), slot);
                level.addFreshEntity(t);
                mountedTurrets.put(slot, t.getUUID());
            }
        }
        // 4 middle-deck Zuckerborg Cannons (2 port, 2 starboard)
        for (int slot : MIDDLE_CANNON_SLOTS) {
            if (mountedTurrets.containsKey(slot)) continue;
            AiSentryCannon c = ModEntities.AI_SENTRY_CANNON.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (c != null) {
                Vec3 wp = localToWorld(HARDPOINTS.get(slot).localPos());
                c.setPos(wp.x, wp.y, wp.z);
                c.setZuckerborgVariant(true);
                c.setMountedAirship(this.getUUID(), slot);
                c.setAirshipRedstonePowered(true);
                level.addFreshEntity(c);
                mountedTurrets.put(slot, c.getUUID());
            }
        }
    }

    public int countLiveMountedWeapons(ServerLevel level) {
        int live = 0;
        for (UUID id : mountedTurrets.values()) {
            Entity e = level.getEntity(id);
            if (e != null && e.isAlive()) live++;
        }
        return live;
    }

    public @Nullable ServerPlayer resolveTrackedPlayer(ServerLevel sl) {
        MinecraftServer server = sl.getServer();
        if (server == null) return null;
        if (memory.currentTarget != null) {
            ServerPlayer p = server.getPlayerList().getPlayer(memory.currentTarget);
            if (AdmiralMemory.validAttacker(p)) return p;
        }
        ServerPlayer best = null;
        long bestTick = Long.MIN_VALUE;
        for (AdmiralMemory.AttackerRecord r : memory.attackers.values()) {
            ServerPlayer p = server.getPlayerList().getPlayer(r.uuid);
            if (AdmiralMemory.validAttacker(p) && r.lastHitTick > bestTick) {
                bestTick = r.lastHitTick;
                best = p;
            }
        }
        if (best != null) memory.currentTarget = best.getUUID();
        return best;
    }

    private @Nullable LivingEntity findLocalHostileTarget(ServerLevel sl) {
        double range = ZuckerwarsConfig.zbGalleonWeaponRange() + 24.0;
        AABB box = getBoundingBox().inflate(range);
        LivingEntity best = null;
        double bestDist = range * range;
        for (Player p : sl.getEntitiesOfClass(Player.class, box,
                x -> x.isAlive() && !x.isCreative() && !x.isSpectator() && !ZborgFaction.affiliated(x))) {
            double d2 = p.distanceToSqr(this);
            if (d2 < bestDist) { bestDist = d2; best = p; }
        }
        if (best != null) return best;
        for (Mob m : sl.getEntitiesOfClass(Mob.class, box, x -> x.isAlive() && !ZborgFaction.affiliated(x))) {
            double d2 = m.distanceToSqr(this);
            if (d2 < bestDist) { bestDist = d2; best = m; }
        }
        return best;
    }

    @Override
    protected boolean tickCustomFlight(ServerLevel sl) {
        ensureWeaponsMounted(sl);
        memory.decay();

        if (Double.isNaN(patrolOriginX)) {
            patrolOriginX = getX();
            patrolOriginZ = getZ();
            patrolCruiseY = Math.max(82.0, getY());
        }

        // Low-health alarm when <= 25% HP
        if (!isCrashing()) {
            entityData.set(DATA_ALARM_ACTIVE, getHealthFraction() <= 0.25f);
        }

        // 1. Crash sequence at 0 HP
        if (isCrashing()) {
            tickCrashSequence(sl);
            return true;
        }

        // 2. Resolve remembered last-attacking player (cross-distance & cross-dimension)
        ServerPlayer tracked = resolveTrackedPlayer(sl);
        if (tracked != null) {
            chunkHolder.update(sl, this.getUUID(), this.chunkPosition());
            if (tracked.level().dimension() != sl.dimension()) {
                tickLargePortalPursuit(sl, tracked);
                return true;
            }
        }

        double maxFollow = ZuckerwarsConfig.zbGalleonMaxFollowDist();
        // update16: portals are ONLY used to change dimensions. Same-dimension portal warping is disabled;
        // any leftover same-dimension portal pair is cleaned up and the ship pursues by flying.
        if (portalPairId >= 0 && tracked != null && tracked.level().dimension() == sl.dimension()) {
            BossPortalManager mgr = BossPortalManager.get(sl.getServer());
            BossPortalManager.Pair p = mgr.pair(portalPairId);
            if (p != null && !p.bossPassed) mgr.remove(sl.getServer(), p);
            portalPairId = -1;
            portalFlyTicks = 0;
        }

        // 3. Determine flight target (remembered player first, else local non-Zuckerborg target, else patrol)
        LivingEntity target = tracked;
        if (target == null && memory.currentTarget != null && sl.getEntity(memory.currentTarget) instanceof LivingEntity le && le.isAlive()) {
            target = le;
        }
        if (target == null) {
            target = findLocalHostileTarget(sl);
        }
        double minBps = ZuckerwarsConfig.zbGalleonFlightSpeedBps();
        double maxTurnDegPerTick = ZuckerwarsConfig.zbGalleonTurnDegPer100ms() / 2.0;
        double vertBpt = ZuckerwarsConfig.zbGalleonVerticalSpeedBps() / 20.0;
        double ascendBpt = vertBpt;
        double descendBpt = vertBpt;

        double fwdTarget = 0.0;
        double vertTarget = 0.0;
        double turnTarget = 0.0;

        if (target != null) {
            Vec3 aimPoint = target.position();
            double dist = Math.hypot(aimPoint.x - getX(), aimPoint.z - getZ());
            // Follow breadcrumbs if very far from tracked player
            if (tracked != null && dist > maxFollow && sl.getServer() != null) {
                List<Breadcrumb> trail = BossTrailManager.get(sl.getServer()).trail(tracked.getUUID());
                if (!trail.isEmpty()) {
                    if (trailNodeIndex < 0 || trailNodeIndex >= trail.size()) trailNodeIndex = trail.size() - 1;
                    Breadcrumb bc = trail.get(trailNodeIndex);
                    if (bc.dim().equals(sl.dimension()) && bc.pos().distanceTo(this.position()) > 12.0 && bc.pos().distanceTo(tracked.position()) < dist) {
                        aimPoint = bc.pos();
                    }
                }
            }

            double dx = aimPoint.x - getX();
            double dz = aimPoint.z - getZ();
            // update20: forward speed scales smoothly in [3.0, 22.0] b/s to catch up and stay in range of the player
            double moveBps = movementSpeedBpsFor(target, this);
            float desiredYaw;
            if (dist > 34.0) {
                desiredYaw = yawForBowDirection(dx, dz);
            } else {
                // Broadside orbit so middle-deck cannons & top-deck turrets keep clean fire arcs
                desiredYaw = Mth.wrapDegrees(yawForBowDirection(dx, dz) + 90.0f);
            }
            fwdTarget = moveBps / 20.0;

            float yawDiff = Mth.wrapDegrees(desiredYaw - getYRot());
            turnTarget = Mth.clamp(yawDiff * 0.25, -maxTurnDegPerTick, maxTurnDegPerTick);

            // update20: 10 b/s vertical ascent/descent with rotated-hull terrain clearance
            vertTarget = computeTerrainFollowingVertical(sl, target.getY() + 16.0, ascendBpt, descendBpt);
        } else {
            // Gentle patrol loop in open air (between islands in Simulation or around spawn point)
            patrolAngle += 0.008f;
            double px = patrolOriginX + Math.cos(patrolAngle) * 48.0;
            double pz = patrolOriginZ + Math.sin(patrolAngle) * 48.0;
            float desiredYaw = yawForBowDirection(px - getX(), pz - getZ());
            float yawDiff = Mth.wrapDegrees(desiredYaw - getYRot());
            turnTarget = Mth.clamp(yawDiff * 0.20, -maxTurnDegPerTick, maxTurnDegPerTick);
            fwdTarget = minBps / 20.0;
            vertTarget = computeTerrainFollowingVertical(sl, patrolCruiseY, ascendBpt, descendBpt);
        }

        // Smooth velocity & yaw update (no fuel needed!)
        yawVelocityDeg = (float) Mth.lerp(0.28, yawVelocityDeg, turnTarget);
        setYRot(Mth.wrapDegrees(getYRot() + yawVelocityDeg));

        double rad = Math.toRadians(getYRot());
        Vec3 forward = new Vec3(Math.sin(rad), 0.0, -Math.cos(rad));
        double vx = Mth.lerp(0.22, flightVelocity.x, forward.x * fwdTarget);
        double vz = Mth.lerp(0.22, flightVelocity.z, forward.z * fwdTarget);
        double vy = Mth.lerp(0.45, flightVelocity.y, vertTarget);
        flightVelocity = new Vec3(vx, vy, vz);

        double nextX = getX() + flightVelocity.x;
        double nextZ = getZ() + flightVelocity.z;
        double nextY = Mth.clamp(getY() + flightVelocity.y, sl.getMinY() + 8.0, sl.getMaxY() - 28.0);
        double clampedY = clampYAboveRotatedGround(sl, nextX, nextZ, nextY, false, false);
        if (clampedY > nextY) {
            nextY = clampedY;
            if (flightVelocity.y < 0.0) flightVelocity = new Vec3(flightVelocity.x, 0.0, flightVelocity.z);
        }
        setDeltaMovement(flightVelocity.x, nextY - getY(), flightVelocity.z);
        setPos(nextX, nextY, nextZ);

        entityData.set(DATA_THROTTLE, (float) Mth.clamp(fwdTarget / Math.max(0.1, minBps / 20.0), -1.0, 2.0));
        entityData.set(DATA_YAW_VEL, yawVelocityDeg);
        entityData.set(DATA_VERT_VEL, (float) flightVelocity.y);
        return true;
    }

    /**
     * update20: forward speed smoothly ranges from flight_speed_bps (default 3 b/s) at close/orbit range
     * up to boost_flight_speed_bps (default 22 b/s) when catching up to a distant or fast-moving player.
     */
    public double movementSpeedBpsFor(LivingEntity target, ZuckerborgAirshipEntity ship) {
        double minBps = ZuckerwarsConfig.zbGalleonFlightSpeedBps();
        double maxBps = Math.max(minBps, ZuckerwarsConfig.zbGalleonBoostFlightSpeedBps());
        if (target == null) return minBps;
        if (target instanceof Player tp && tp.isFallFlying()) {
            return maxBps;
        }
        double dx = target.getX() - ship.getX();
        double dz = target.getZ() - ship.getZ();
        double horizDist = Math.hypot(dx, dz);
        double closeDist = 36.0;
        double boostDist = Math.max(closeDist + 1.0, ZuckerwarsConfig.zbGalleonBoostDistance());
        double t = Mth.clamp((horizDist - closeDist) / (boostDist - closeDist), 0.0, 1.0);
        // Also accelerate if the target is actively fleeing away (e.g. rocket boots / speed boost)
        if (horizDist > closeDist) {
            Vec3 tv = target.getDeltaMovement();
            double awayBps = ((tv.x * dx + tv.z * dz) / horizDist) * 20.0;
            if (awayBps > 4.0) {
                double fleeT = Mth.clamp((awayBps - 4.0) / 14.0, 0.0, 1.0);
                t = Math.max(t, fleeT);
            }
        }
        return Mth.clamp(Mth.lerp(t, minBps, maxBps), minBps, maxBps);
    }

    /**
     * update20: prevents the Zuckerborg Airship Galleon hull and top deck from ever clipping into solid blocks
     * beneath its full yaw-rotated footprint.
     */
    public double clampYAboveRotatedGround(ServerLevel sl, double x, double z, double candidateY, boolean includeFluids, boolean portalArrival) {
        double topScanBase = portalArrival
            ? Math.min(sl.getMaxY() - 1.0, candidateY + AirshipDeckPhysics.UPPER_DECK_Y + 6.0)
            : Math.max(getY(), candidateY);
        double groundBelowHull = sampleRotatedHullGroundY(sl, x, z, getYRot(), portalArrival ? topScanBase : topScanBase + 0.05, includeFluids);
        double solidBelowTopDeck = sampleRotatedHullGroundY(sl, x, z, getYRot(), topScanBase + AirshipDeckPhysics.UPPER_DECK_Y + 0.05, false);
        double minAllowedY = Math.max(sl.getMinY() + 8.0, Math.max(groundBelowHull, solidBelowTopDeck - AirshipDeckPhysics.UPPER_DECK_Y));
        return Math.max(candidateY, minAllowedY);
    }

    /** update20: 10 b/s vertical ascent/descent with rotated-hull terrain clearance and open-air target matching. */
    private double computeTerrainFollowingVertical(ServerLevel sl, double desiredOpenAirY, double ascendBpt, double descendBpt) {
        double clearance = getAutopilotMinAgl();
        double groundNow = sampleRotatedHullGroundY(sl, getX(), getZ(), getYRot(), getY() + AirshipDeckPhysics.UPPER_DECK_Y + 4.0, false);
        double targetY = desiredOpenAirY;
        if (groundNow > sl.getMinY() + 2.0) {
            double highest = groundNow;
            double look = ZuckerwarsConfig.airshipAutopilotLookahead();
            Vec3 fwd = getBowForwardWorld();
            for (double d = 8.0; d <= look + 1e-6; d += 8.0) {
                int h = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(getX() + fwd.x * d), Mth.floor(getZ() + fwd.z * d));
                if (h > highest) highest = h;
            }
            targetY = Math.max(desiredOpenAirY, highest + clearance);
        }
        double clampedY = Mth.clamp(targetY, sl.getMinY() + 12.0, sl.getMaxY() - 28.0);
        double dy = clampedY - getY();
        if (Math.abs(dy) < 0.25) return 0.0;
        return dy > 0 ? Math.min(ascendBpt, dy * 0.25) : -Math.min(descendBpt, -dy * 0.25);
    }

    /** Opens a scaled-up 17x26 Grand Admiral pursuit portal that fits the Zuckerborg Airship Galleon! */
    public BossPortalManager.@Nullable Pair openLargePortalTo(ServerLevel sl, Player target) {
        MinecraftServer server = sl.getServer();
        if (server == null) return null;
        // update16: never open a portal to a player in the same dimension
        if (target.level().dimension() == sl.dimension()) return null;
        BossPortalManager mgr = BossPortalManager.get(server);
        if (!(target.level() instanceof ServerLevel destLevel)) return null;
        BossPortalManager.Side orig = BossPortalManager.findLargeOrigin(sl, this.position(), this.getYRot(),
            BossPortalManager.GALLEON_WIDTH, BossPortalManager.GALLEON_HEIGHT);
        BossPortalManager.Side dest = BossPortalManager.findLargeDestination(destLevel, target.position(), 48,
            BossPortalManager.GALLEON_WIDTH, BossPortalManager.GALLEON_HEIGHT);
        if (orig == null || dest == null) return null;
        BossPortalManager.Pair pair = mgr.create(server, this.getUUID(), orig, dest);
        mgr.start(pair);
        this.portalPairId = pair.id;
        this.portalFlyTicks = 0;
        this.portalCooldownUntil = sl.getGameTime() + ZuckerwarsConfig.zbGalleonPortalCooldownTicks();
        BossVfx.send(sl, VfxKind.PORTAL_RUNES, getId(), orig.centre(), Vec3.ZERO, 3, 50, 14.0f);
        return pair;
    }

    private void tickLargePortalPursuit(ServerLevel sl, ServerPlayer target) {
        MinecraftServer server = sl.getServer();
        if (server == null) return;
        BossPortalManager mgr = BossPortalManager.get(server);
        BossPortalManager.Pair pair = portalPairId >= 0 ? mgr.pair(portalPairId) : null;
        if (pair == null) {
            portalPairId = -1;
            if (sl.getGameTime() < portalCooldownUntil) return;
            pair = openLargePortalTo(sl, target);
            if (pair == null) {
                portalCooldownUntil = sl.getGameTime() + 60;
                return;
            }
        }
        // Turn and fly steadily into the large portal
        Vec3 portalPos = pair.origin.floorCentre();
        float desiredYaw = yawForBowDirection(portalPos.x - getX(), portalPos.z - getZ());
        float yawDiff = Mth.wrapDegrees(desiredYaw - getYRot());
        double maxTurn = ZuckerwarsConfig.zbGalleonTurnDegPer100ms();
        setYRot(Mth.wrapDegrees(getYRot() + (float) Mth.clamp(yawDiff * 0.25, -maxTurn, maxTurn)));

        Vec3 toPortal = portalPos.subtract(this.position());
        double dist = toPortal.length();
        Vec3 step = dist > 2.0 ? toPortal.normalize().scale(Math.min(0.65, dist * 0.08)) : Vec3.ZERO;
        double pNextX = getX() + step.x;
        double pNextZ = getZ() + step.z;
        double pNextY = clampYAboveRotatedGround(sl, pNextX, pNextZ, getY() + step.y, false, false);
        setPos(pNextX, pNextY, pNextZ);
        entityData.set(DATA_THROTTLE, 0.7f);

        if (pair.stage == BossPortalManager.Stage.READY) {
            portalFlyTicks++;
            if (dist <= 6.0 || portalFlyTicks >= 40) {
                // update20: keep all surviving mounted weapons attached atomically via teleport(TeleportTransition)
                mgr.forceTransport(this, pair.id);
                portalFlyTicks = 0;
            }
        }
    }

    private record MountedWeaponSnapshot(int slot, Entity weapon, float yawOffsetDeg, boolean powered) {}

    /**
     * update20: atomically transfers all surviving mounted cannons and turrets across dimensions with the ship,
     * preserving exact HP/state/destroyed slots, rebinding hardpoints, and clamping arrival Y above solid ground.
     */
    @Override
    public @Nullable Entity teleport(TeleportTransition transition) {
        if (!(level() instanceof ServerLevel fromLevel)) {
            return super.teleport(transition);
        }
        ServerLevel toLevel = transition.newLevel();
        boolean crossDim = toLevel != fromLevel;
        List<MountedWeaponSnapshot> snapshots = new ArrayList<>();
        if (crossDim) {
            for (Map.Entry<Integer, UUID> entry : mountedTurrets.entrySet()) {
                Entity w = fromLevel.getEntity(entry.getValue());
                if (w != null && w.isAlive() && !w.isRemoved()) {
                    float yawOff = (w instanceof AirshipMountableTurret mt) ? mt.getMountYawOffsetDeg() : 0.0f;
                    boolean powered = isHardpointPowered(entry.getKey());
                    snapshots.add(new MountedWeaponSnapshot(entry.getKey(), w, yawOff, powered));
                }
            }
            // Ensure destination chunks around arrival are loaded before spawning/placing ship & weapons
            int cx = Mth.floor(transition.position().x) >> 4;
            int cz = Mth.floor(transition.position().z) >> 4;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    toLevel.getChunk(cx + dx, cz + dz);
                }
            }
            clearZbBossBar();
            chunkHolder.releaseAll(this.getUUID());
        }
        boolean wasWeaponsSpawned = this.weaponsSpawned;
        Entity moved = super.teleport(transition);
        if (moved instanceof ZuckerborgAirshipEntity newShip) {
            double safeY = newShip.clampYAboveRotatedGround(toLevel, newShip.getX(), newShip.getZ(), newShip.getY(), false, true);
            if (safeY > newShip.getY()) {
                newShip.setPos(newShip.getX(), safeY, newShip.getZ());
            }
            if (crossDim) {
                newShip.mountedTurrets.clear();
                newShip.weaponsSpawned = wasWeaponsSpawned;
                for (MountedWeaponSnapshot snap : snapshots) {
                    TurretHardpoint hp = HARDPOINTS.get(snap.slot());
                    Vec3 wp = newShip.localToWorld(hp.localPos());
                    Vec3 outDir = newShip.getHardpointOutwardWorldDir(snap.slot(), snap.yawOffsetDeg());
                    float mcYaw = AirshipMountableTurret.dirToMinecraftYaw(outDir);
                    TeleportTransition wtt = new TeleportTransition(toLevel, wp, Vec3.ZERO, mcYaw, snap.weapon().getXRot(), TeleportTransition.DO_NOTHING);
                    Entity movedW = snap.weapon().teleport(wtt);
                    if (movedW != null) {
                        movedW.setPos(wp.x, wp.y, wp.z);
                        movedW.setDeltaMovement(Vec3.ZERO);
                        movedW.fallDistance = 0f;
                        movedW.setPortalCooldown(BossPortalManager.TRANSPORT_COOLDOWN);
                        movedW.setYRot(mcYaw);
                        if (movedW instanceof LivingEntity le) {
                            le.yHeadRot = mcYaw;
                            le.yBodyRot = mcYaw;
                        }
                        if (movedW instanceof AirshipMountableTurret mt) {
                            mt.setMountedAirship(newShip.getUUID(), snap.slot());
                            mt.setAirshipRedstonePowered(snap.powered() || true);
                        }
                        newShip.mountedTurrets.put(snap.slot(), movedW.getUUID());
                    }
                }
                newShip.syncAttackerUuidsData();
                newShip.updateWeaponBars(toLevel);
                newShip.chunkHolder.update(toLevel, newShip.getUUID(), newShip.chunkPosition());
            }
        }
        return moved;
    }

    private void onPortalArrive(long arrivedPairId) {
        if (this.portalPairId == arrivedPairId) {
            this.portalPairId = -1;
            this.portalFlyTicks = 0;
            this.trailNodeIndex = -1;
            if (level() instanceof ServerLevel sl) {
                double safeY = clampYAboveRotatedGround(sl, getX(), getZ(), getY(), false, true);
                if (safeY > getY()) setPos(getX(), safeY, getZ());
                ensureWeaponsMounted(sl);
                syncAttackerUuidsData();
                updateWeaponBars(sl);
                BossVfx.send(sl, VfxKind.TELEPORT_IN, getId(), position().add(0, 8.0, 0), Vec3.ZERO, 3, 25, 14.0f);
            }
        }
    }

    private void tickCrashSequence(ServerLevel sl) {
        crashTickCounter++;
        entityData.set(DATA_CRASH_TICKS, crashTickCounter);
        entityData.set(DATA_ALARM_ACTIVE, true);
        entityData.set(DATA_HIT_SHAKE, 6);

        // Loud emergency crash alarms
        if (crashTickCounter % 14 == 1) {
            sl.playSound(null, getX(), getY() + 8.0, getZ(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 3.5f, 1.45f);
            sl.playSound(null, getX(), getY() + 8.0, getZ(), SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), SoundSource.HOSTILE, 3.2f, 0.65f);
        }

        // Periodic falling-apart breakup explosions & Iris VFX bursts
        if (crashTickCounter % 18 == 0) {
            double ox = (sl.getRandom().nextDouble() - 0.5) * 14.0;
            double oy = 2.0 + sl.getRandom().nextDouble() * 8.0;
            double oz = (sl.getRandom().nextDouble() - 0.5) * 26.0;
            Vec3 burstPos = position().add(ox, oy, oz);
            BossVfx.send(sl, VfxKind.IMPACT_FLASH, getId(), burstPos, Vec3.ZERO, 3, 14, 4.5f);
            sl.playSound(null, burstPos.x, burstPos.y, burstPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.4f, 0.8f);
        }

        // Spiral descent + yaw shudder as hull breaks up
        float spin = (float) Math.sin(crashTickCounter * 0.22) * 1.8f + 0.9f;
        setYRot(Mth.wrapDegrees(getYRot() + spin));
        double fallSpeed = Math.min(0.85, 0.22 + crashTickCounter * 0.008);
        double rad = Math.toRadians(getYRot());
        Vec3 drift = new Vec3(Math.sin(rad) * 0.18, -fallSpeed, -Math.cos(rad) * 0.18);
        double cNextX = getX() + drift.x;
        double cNextZ = getZ() + drift.z;
        double nextY = getY() + drift.y;
        double groundY = sampleRotatedHullGroundY(sl, cNextX, cNextZ, getYRot(), getY() + AirshipDeckPhysics.UPPER_DECK_Y + 0.5, true);
        boolean hitGround = groundY > sl.getMinY() + 2.0 && nextY <= groundY + 0.5;
        boolean hitVoidFloor = nextY <= sl.getMinY() + 6.0;
        double safeCrashY = Math.max(sl.getMinY() + 5.0, hitGround ? groundY : nextY);

        setPos(cNextX, safeCrashY, cNextZ);
        flightVelocity = drift;
        entityData.set(DATA_VERT_VEL, (float) drift.y);
        entityData.set(DATA_YAW_VEL, spin);

        if (hitGround || hitVoidFloor || crashTickCounter >= ZuckerwarsConfig.zbGalleonCrashTicks()) {
            finishCrashAndDie(sl);
        }
    }

    private void finishCrashAndDie(ServerLevel sl) {
        if (!dishDropped) {
            dishDropped = true;
            Vec3 dropPos = position().add(0, 3.0, 0);
            ItemEntity drop = new ItemEntity(sl, dropPos.x, dropPos.y, dropPos.z, new ItemStack(ModItems.SATELLITE_DISH.get()));
            drop.setNoGravity(false);
            drop.setDefaultPickUpDelay();
            sl.addFreshEntity(drop);
            ItemEntity powerCoreDrop = new ItemEntity(sl, dropPos.x, dropPos.y, dropPos.z,
                com.noctra.zuckerwars.item.ZuckerborgAirshipPowerCoreItem.createFull());
            powerCoreDrop.setNoGravity(false);
            powerCoreDrop.setDefaultPickUpDelay();
            sl.addFreshEntity(powerCoreDrop);
        }
        BossVfx.send(sl, VfxKind.DEATH_BURST, getId(), position().add(0, 5.0, 0), Vec3.ZERO, 3, 35, 16.0f);
        BossVfx.send(sl, VfxKind.SHOCKWAVE, getId(), position().add(0, 2.0, 0), Vec3.ZERO, 3, 24, 18.0f);
        sl.playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 4.0f, 0.55f);
        sl.playSound(null, getX(), getY() + 5.0, getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 3.5f, 0.7f);
        discardMountedWeapons(sl);
        this.discard();
    }

    private void discardMountedWeapons(ServerLevel sl) {
        for (UUID id : new ArrayList<>(mountedTurrets.values())) {
            Entity e = sl.getEntity(id);
            if (e != null) e.discard();
        }
        mountedTurrets.clear();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && level() instanceof ServerLevel sl && sl.getServer() != null) {
            if (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED) {
                discardMountedWeapons(sl);
                BossTrailManager.get(sl.getServer()).releaseBoss(this.getUUID());
                BossPortalManager.get(sl.getServer()).abortForBoss(sl.getServer(), this.getUUID());
                chunkHolder.releaseAll(this.getUUID());
            }
        }
        if (!level().isClientSide()) clearZbBossBar();
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("ZbWeaponsSpawned", weaponsSpawned);
        out.putBoolean("ZbCrashing", isCrashing());
        out.putInt("ZbCrashTicks", crashTickCounter);
        out.putBoolean("ZbDishDropped", dishDropped);
        out.putLong("ZbPortalPairId", portalPairId);
        memory.save(out.child("ZbMemory"));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        weaponsSpawned = in.getBooleanOr("ZbWeaponsSpawned", false);
        boolean cr = in.getBooleanOr("ZbCrashing", false);
        crashTickCounter = in.getIntOr("ZbCrashTicks", 0);
        entityData.set(DATA_CRASHING, cr);
        entityData.set(DATA_CRASH_TICKS, crashTickCounter);
        dishDropped = in.getBooleanOr("ZbDishDropped", false);
        portalPairId = in.getLongOr("ZbPortalPairId", -1L);
        in.child("ZbMemory").ifPresent(memory::load);
        syncAttackerUuidsData();
    }

    /** update21: Ensure any ItemEntity dropped by the Zuckerborg Airship Galleon spawns with gravity enabled. */
    @Override
    public @org.jspecify.annotations.Nullable ItemEntity spawnAtLocation(ServerLevel level, ItemStack itemStack, Vec3 offset) {
        ItemEntity item = super.spawnAtLocation(level, itemStack, offset);
        if (item != null) item.setNoGravity(false);
        return item;
    }
}
