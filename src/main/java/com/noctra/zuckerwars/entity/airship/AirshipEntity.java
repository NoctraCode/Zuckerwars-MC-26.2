package com.noctra.zuckerwars.entity.airship;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.entity.turret.HighVoltageSentryTurret;
import com.noctra.zuckerwars.entity.turret.PortableSentryTurret;
import com.noctra.zuckerwars.network.AirshipPayloads;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Update 12 (t55u): "SCU Airship: Galleon" — 35 blocks long x 9 blocks hull height Victorian steampunk galleon airship.
 * - Two 3-block-tall interior floors: Lower Floor (Y=2..5, Captain's Cabin at stern with 4 storage chests)
 *   and Middle Floor (Y=5..8, 16 broadside gunports), plus Upper Weather Deck (Y=8, 1-block-tall edge rails).
 * - White dirigible balloon (35b long, Y=14.5..22.5) is NOT part of the hitbox.
 * - 24 turret hardpoints (4 upper corners, 2 bow, 2 stern, 16 middle-floor broadsides), all powered by redstone by default,
 *   always facing outward away from the hull.
 * - Right-clicking the steering wheel (HELM) opens the Navigation Map & Manual Control screen (old saddle piloting removed).
 * - Bow always faces travel destination; when targeting an enemy, port or stern side faces the enemy for turret LOS.
 * - Auto-landing ("Beneath" or "Flat Open Space within 50b of destination") opens the side ramp on touchdown;
 *   enabling autopilot automatically closes the ramp.
 */
public class AirshipEntity extends Entity implements GeoEntity {
    public static final int HULL_LENGTH = 35;
    public static final int HULL_HEIGHT = 9;
    public static final int BALLOON_GAP = 6;
    public static final int BALLOON_HEIGHT = 8;
    public static final int BALLOON_LENGTH = 35;
    public static final int LOWER_DECK_COUNT = 2;
    public static final int LOWER_DECK_HEIGHT = 3;
    public static final int CABIN_CHEST_COUNT = 4;

    public static final Vec3 HELM_LOCAL_POS = new Vec3(0.0, 8.25, 11.5);
    public static final int FUEL_SLOTS = AirshipFuelContainer.SIZE;
    public static final int COAL_BURN_TICKS = 1600;

    public enum HardpointGroup { UPPER_CORNER, BOW, STERN, PORT_BROADSIDE, STARBOARD_BROADSIDE }
    public enum LandingMode { BENEATH, FLAT_NEAR_DEST }

    public record TurretHardpoint(int index, String id, HardpointGroup group, Vec3 localPos,
                                  double outLocalX, double outLocalZ, float baseYawOffsetDeg) {}

    /** 24 hardpoints for the 35-block-long x 9-block-tall hull, each with explicit outward local unit vector. */
    public static final List<TurretHardpoint> HARDPOINTS;
    static {
        List<TurretHardpoint> list = new ArrayList<>(24);
        int idx = 0;
        double d45 = Math.sqrt(0.5);
        // 4 upper deck corners (Y=8.18)
        list.add(new TurretHardpoint(idx++, "upper_fl", HardpointGroup.UPPER_CORNER, new Vec3(-3.25, 8.18, -13.5), -d45, -d45, -45f));
        list.add(new TurretHardpoint(idx++, "upper_fr", HardpointGroup.UPPER_CORNER, new Vec3( 3.25, 8.18, -13.5),  d45, -d45,  45f));
        list.add(new TurretHardpoint(idx++, "upper_bl", HardpointGroup.UPPER_CORNER, new Vec3(-3.25, 8.18,  13.5), -d45,  d45, -135f));
        list.add(new TurretHardpoint(idx++, "upper_br", HardpointGroup.UPPER_CORNER, new Vec3( 3.25, 8.18,  13.5),  d45,  d45,  135f));
        // 2 bow (Y=8.18, facing -Z)
        list.add(new TurretHardpoint(idx++, "bow_l", HardpointGroup.BOW, new Vec3(-1.25, 8.18, -16.25), 0.0, -1.0, 0f));
        list.add(new TurretHardpoint(idx++, "bow_r", HardpointGroup.BOW, new Vec3( 1.25, 8.18, -16.25), 0.0, -1.0, 0f));
        // 2 stern (Y=8.18, facing +Z)
        list.add(new TurretHardpoint(idx++, "stern_l", HardpointGroup.STERN, new Vec3(-1.25, 8.18, 16.25), 0.0, 1.0, 180f));
        list.add(new TurretHardpoint(idx++, "stern_r", HardpointGroup.STERN, new Vec3( 1.25, 8.18, 16.25), 0.0, 1.0, 180f));
        // 16 middle-floor broadsides (Y=5.18: 8 port facing -X, 8 starboard facing +X)
        double[] broadsideZ = { -12.25, -8.75, -5.25, -1.75, 1.75, 5.25, 8.75, 12.25 };
        for (int i = 0; i < 8; i++) {
            list.add(new TurretHardpoint(idx++, "port_" + i, HardpointGroup.PORT_BROADSIDE, new Vec3(-3.6, 5.18, broadsideZ[i]), -1.0, 0.0, -90f));
        }
        for (int i = 0; i < 8; i++) {
            list.add(new TurretHardpoint(idx++, "starboard_" + i, HardpointGroup.STARBOARD_BROADSIDE, new Vec3(3.6, 5.18, broadsideZ[i]), 1.0, 0.0, 90f));
        }
        HARDPOINTS = Collections.unmodifiableList(list);
    }

    protected static final EntityDataAccessor<Float> DATA_HEALTH = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_MAX_HEALTH = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_RAMP_DEPLOYED = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.BOOLEAN);
    protected static final EntityDataAccessor<Boolean> DATA_ALARM_ACTIVE = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_ALTITUDE_HOLD = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.BOOLEAN);
    protected static final EntityDataAccessor<Float> DATA_THROTTLE = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_YAW_VEL = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_VERT_VEL = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Integer> DATA_HIT_SHAKE = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Boolean> DATA_CRASHING = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.BOOLEAN);
    protected static final EntityDataAccessor<Integer> DATA_CRASH_TICKS = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.INT);

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.idle");
    private static final RawAnimation ANIM_FWD = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.move_forward");
    private static final RawAnimation ANIM_UP = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.move_up");
    private static final RawAnimation ANIM_DOWN = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.move_down");
    private static final RawAnimation ANIM_LEFT = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.turn_left");
    private static final RawAnimation ANIM_RIGHT = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.turn_right");
    private static final RawAnimation ANIM_HIT_SHAKE = RawAnimation.begin().thenPlay("animation.scu_airship_galleon.hit_shake");
    private static final RawAnimation ANIM_DMG_LOW = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.damage_low");
    private static final RawAnimation ANIM_DMG_CRIT = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.damage_critical");
    private static final RawAnimation ANIM_RAMP_CLOSED = RawAnimation.begin().thenLoop("animation.scu_airship_galleon.ramp_closed");
    private static final RawAnimation ANIM_RAMP_LOWER = RawAnimation.begin().thenPlayAndHold("animation.scu_airship_galleon.ramp_lower");
    private static final RawAnimation ANIM_RAMP_RAISE = RawAnimation.begin().thenPlayAndHold("animation.scu_airship_galleon.ramp_raise");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final AirshipPartEntity[] parts;
    private final AirshipBlockGrid blockGrid = new AirshipBlockGrid();
    private final AirshipVirtualLevel virtualLevel;
    private final AirshipRedstoneBridge redstoneBridge;
    protected final Map<Integer, UUID> mountedTurrets = new HashMap<>();
    private final boolean[] hardpointRedstonePowered = new boolean[24];

    // Captain's cabin storage chests (4 real 27-slot chests on the lower floor at the stern)
    private final SimpleContainer[] cabinChests = new SimpleContainer[CABIN_CHEST_COUNT];
    // Lodestone compass slot (1-slot container above the navigation map)
    private final SimpleContainer lodestoneSlot = new SimpleContainer(1) {
        @Override
        public void setChanged() {
            super.setChanged();
            onLodestoneSlotChanged();
        }
    };
    private int lodestoneStatus = 0; // 0=empty, 1=linked, 2=other dimension, 3=unlinked compass

    // t56u (Update 13): wheel-menu storage tabs, each 54 slots (6x9)
    public static final int STORAGE_SLOTS = 54;
    private final SimpleContainer repairStorage = new SimpleContainer(STORAGE_SLOTS);
    private final SimpleContainer shipStorage = new SimpleContainer(STORAGE_SLOTS);
    private final SimpleContainer ammoStorage = new SimpleContainer(STORAGE_SLOTS);
    /** t57u: repair progress already consumed toward the next 10% repair, in repair units (1.0 = one 10% repair). */
    private double repairCredit = 0.0;
    /** t56u: per-ship ascent/descent rate in blocks/second (default 4.0 = smoother than the old 10 b/s). */
    public static final double DEF_VERTICAL_RATE_BPS = 3.0;
    private double verticalRateBps = DEF_VERTICAL_RATE_BPS;
    protected boolean storageDropped = false;

    // t61u (Update 14): per-ship turning speed in degrees per 100 ms (default 1.0 = 10 deg/s, range 0.1..2.0)
    public static final double DEF_TURN_DEG_PER_100MS = 1.0;
    public static final double MIN_TURN_DEG_PER_100MS = 0.1;
    public static final double MAX_TURN_DEG_PER_100MS = 2.0;
    public static final double TURN_STEP_DEG_PER_100MS = 0.1;
    private double turnDegPer100ms = -1.0; // <0 = use the server config default
    /** t61u: forward (horizontal) momentum is recomputed every 100 ms (2 ticks) and held in between. */
    private double heldHorizVx = 0.0, heldHorizVz = 0.0;
    private boolean horizHeld = false;
    private int momentumTick = 0;
    /** t61u: forced emergency landing after the ship reaches 0 health. */
    private boolean forcedLanding = false;
    private boolean forcedLanded = false;
    /** t61u: new autopilot targeting modes. */
    private boolean apTargetAirships = false;
    private boolean apOnlyZborg = false;
    /** t61u: game time until which Remove Airship is armed (confirmation click). */
    public long removeArmedUntil = -1L;
    public static final int NAV_MAP_SIZE = 64;
    public static final int NAV_MAP_STEP = 40; // 64 * 40 = 2560 blocks (+-1280 around the ship), 8x the old +-160

    protected @Nullable ServerBossEvent bossBar;

    // Fuel & ship settings
    private final AirshipFuelContainer fuel = new AirshipFuelContainer(this);
    private int fuelBurnLeft = 0;
    private int fuelBurnTotal = 0;
    private double fuelBurnCarry = 0.0;
    private double topSpeedSetting = -1.0;
    private double accelSetting = -1.0; // seconds to full speed (default 10s)
    private final boolean[] hardpointGroupEnabled = { true, true, true, true, true };

    // Navigation & autopilot state
    private boolean autopilot = false;
    private boolean hasDestination = false;
    private boolean destinationArrived = false;
    private boolean autopilotAligning = false;
    private int destX = 0;
    private int destZ = 0;
    private double autopilotSpeed = -1.0;    // b/s (default 5.0)
    private double autopilotMinAgl = -1.0;   // blocks above ground (default 20.0)
    private double autopilotMaxAlt = -1.0;   // max world Y (default 240.0)
    private boolean autopilotTargeting = ZuckerwarsConfig.airshipAutopilotTargetingDefault();
    private boolean apTargetHostile = ZuckerwarsConfig.airshipAutopilotTargetHostileDefault();
    private boolean apTargetZborg = ZuckerwarsConfig.airshipAutopilotTargetZborgDefault();
    private boolean apTargetPlayers = ZuckerwarsConfig.airshipAutopilotTargetPlayersDefault();

    // Auto-landing state
    private LandingMode landingMode = LandingMode.BENEATH;
    private boolean landingActive = false;
    private double landTargetX = 0.0;
    private double landTargetZ = 0.0;
    private double landGroundY = 64.0;

    // On-screen mouse-held manual control buttons (NO keybinds)
    private boolean btnFwd, btnBack, btnLeft, btnRight, btnUp, btnDown;
    private int manualBtnAge = 999;

    // Physics state
    private boolean movingThisTick = false;
    protected Vec3 flightVelocity = Vec3.ZERO;
    private float forwardSpeedBpt = 0f;
    protected float yawVelocityDeg = 0f;
    private float deltaYawThisTick = 0f;
    private double apVertVel = 0.0;
    private double apForwardScale = 1.0;
    protected int alarmSoundTicker = 0;

    public AirshipEntity(EntityType<? extends AirshipEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        Arrays.fill(this.hardpointRedstonePowered, true);
        for (int i = 0; i < CABIN_CHEST_COUNT; i++) {
            this.cabinChests[i] = new SimpleContainer(27);
        }
        this.virtualLevel = new AirshipVirtualLevel(this, blockGrid);
        this.redstoneBridge = new AirshipRedstoneBridge(this);
        this.parts = new AirshipPartEntity[] {
            new AirshipPartEntity(this, "hull_mid",     AirshipPartEntity.Role.HULL,        0.0,  3.5,   0.0,  8.0f,  7.0f),
            new AirshipPartEntity(this, "hull_bow",     AirshipPartEntity.Role.BOW,         0.0,  4.0, -13.0,  7.5f,  6.0f),
            new AirshipPartEntity(this, "hull_stern",   AirshipPartEntity.Role.STERN,       0.0,  4.0,  13.0,  7.5f,  6.0f),
            new AirshipPartEntity(this, "upper_deck",   AirshipPartEntity.Role.UPPER_DECK,  0.0,  7.8,   0.0,  8.0f,  1.2f),
            // Helm / steering wheel: right-click opens the Navigation Map & Manual Control screen
            new AirshipPartEntity(this, "helm",         AirshipPartEntity.Role.HELM,        0.0,  8.25, 11.5,  2.2f,  2.2f),
            // Captain's Cabin storage chests (lower floor stern, Y=2.0)
            new AirshipPartEntity(this, "cabin_chest_0", AirshipPartEntity.Role.CABIN_CHEST, -3.1, 2.0, 11.55, 1.1f, 1.1f, 0),
            new AirshipPartEntity(this, "cabin_chest_1", AirshipPartEntity.Role.CABIN_CHEST, -3.1, 2.0, 13.95, 1.1f, 1.1f, 1),
            new AirshipPartEntity(this, "cabin_chest_2", AirshipPartEntity.Role.CABIN_CHEST,  3.1, 2.0, 11.55, 1.1f, 1.1f, 2),
            new AirshipPartEntity(this, "cabin_chest_3", AirshipPartEntity.Role.CABIN_CHEST,  3.1, 2.0, 13.95, 1.1f, 1.1f, 3),
        };
        float maxHp = (float) ZuckerwarsConfig.airshipHealth();
        this.entityData.set(DATA_MAX_HEALTH, maxHp);
        this.entityData.set(DATA_HEALTH, maxHp);
    }

    // update17: SCU Airship jukebox (steering wheel Jukebox tab). Song id, playing flag, volume 0..100, start game time.
    private static final EntityDataAccessor<String> DATA_JUKE_SONG = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_JUKE_PLAYING = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_JUKE_VOLUME = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> DATA_JUKE_START = SynchedEntityData.defineId(AirshipEntity.class, EntityDataSerializers.LONG);

    public String getJukeboxSong() { return this.entityData.get(DATA_JUKE_SONG); }
    public boolean isJukeboxPlaying() { return this.entityData.get(DATA_JUKE_PLAYING) && !getJukeboxSong().isEmpty() && !(this instanceof ZuckerborgAirshipEntity); }
    public int getJukeboxVolume() { return this.entityData.get(DATA_JUKE_VOLUME); }
    public long getJukeboxStart() { return this.entityData.get(DATA_JUKE_START); }
    public void setJukeboxSong(String id) { this.entityData.set(DATA_JUKE_SONG, id == null ? "" : id); }
    public void setJukeboxVolume(int v) { this.entityData.set(DATA_JUKE_VOLUME, net.minecraft.util.Mth.clamp(v, 0, 100)); }
    public void jukeboxPlay() {
        if (this instanceof ZuckerborgAirshipEntity || getJukeboxSong().isEmpty()) return;
        this.entityData.set(DATA_JUKE_START, this.level().getGameTime());
        this.entityData.set(DATA_JUKE_PLAYING, true);
    }
    public void jukeboxStop() { this.entityData.set(DATA_JUKE_PLAYING, false); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_HEALTH, (float) ZuckerwarsConfig.DEF_AIRSHIP_HEALTH);
        builder.define(DATA_MAX_HEALTH, (float) ZuckerwarsConfig.DEF_AIRSHIP_HEALTH);
        builder.define(DATA_RAMP_DEPLOYED, false);
        builder.define(DATA_ALARM_ACTIVE, false);
        builder.define(DATA_ALTITUDE_HOLD, true);
        builder.define(DATA_THROTTLE, 0f);
        builder.define(DATA_YAW_VEL, 0f);
        builder.define(DATA_VERT_VEL, 0f);
        builder.define(DATA_HIT_SHAKE, 0);
        builder.define(DATA_CRASHING, false);
        builder.define(DATA_CRASH_TICKS, 0);
        builder.define(DATA_JUKE_SONG, "");
        builder.define(DATA_JUKE_PLAYING, false);
        builder.define(DATA_JUKE_VOLUME, 100);
        builder.define(DATA_JUKE_START, 0L);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.parts != null) {
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].setId(id + i + 1);
            }
        }
    }

    @Override public boolean isMultipartEntity() { return true; }
    @Override public PartEntity<?>[] getParts() { return parts; }
    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }

    public AirshipBlockGrid getBlockGrid() { return blockGrid; }
    public AirshipVirtualLevel getVirtualLevel() { return virtualLevel; }
    public AirshipRedstoneBridge getRedstoneBridge() { return redstoneBridge; }

    public SimpleContainer getCabinChest(int index) {
        return cabinChests[Mth.clamp(index, 0, CABIN_CHEST_COUNT - 1)];
    }

    public SimpleContainer getLodestoneSlot() { return lodestoneSlot; }
    public SimpleContainer getRepairStorage() { return repairStorage; }
    public SimpleContainer getShipStorage() { return shipStorage; }
    public SimpleContainer getAmmoStorage() { return ammoStorage; }
    /** Repair progress toward the next 10% repair, in repair units (0..1 normally; may hold overflow kept for later). */
    public double getRepairCredit() { return repairCredit; }
    public double getVerticalRateBps() { return verticalRateBps; }
    public void setVerticalRateBps(double bps) { verticalRateBps = Mth.clamp(Math.round(bps * 2.0) / 2.0, 1.0, 10.0); }

    /** Turning speed in degrees per 100 ms (per ship; default from config turning_speed_deg_per_sec / 10). */
    public double getTurnDegPer100ms() {
        double v = turnDegPer100ms > 0 ? turnDegPer100ms : ZuckerwarsConfig.airshipTurnSpeedDegPerSec() / 10.0;
        return Mth.clamp(v, MIN_TURN_DEG_PER_100MS, MAX_TURN_DEG_PER_100MS);
    }
    public void setTurnDegPer100ms(double v) {
        turnDegPer100ms = Mth.clamp(Math.round(v / TURN_STEP_DEG_PER_100MS) * TURN_STEP_DEG_PER_100MS, MIN_TURN_DEG_PER_100MS, MAX_TURN_DEG_PER_100MS);
    }
    public void adjustTurnDegPer100ms(double delta) { setTurnDegPer100ms(getTurnDegPer100ms() + delta); }
    public boolean isForcedLanding() { return forcedLanding; }
    public boolean isForcedLanded() { return forcedLanded; }
    public boolean isApTargetAirships() { return apTargetAirships; }
    public void setApTargetAirships(boolean on) { apTargetAirships = on; }
    public boolean isApOnlyZborg() { return apOnlyZborg; }
    public void setApOnlyZborg(boolean on) { apOnlyZborg = on; }

    /** Repair units currently available in the 54-slot repair inventory plus stored credit. */
    public double availableRepairUnits() {
        double total = repairCredit;
        for (int i = 0; i < repairStorage.getContainerSize(); i++) {
            ItemStack st = repairStorage.getItem(i);
            total += AirshipStorage.repairValue(st) * st.getCount();
        }
        return total;
    }

    /**
     * t57u Repair button.
     * One 10%-of-max-health repair = 320 logs OR 1280 planks OR 40 iron ingots; materials combine proportionally
     * (e.g. 160 logs + 20 iron ingots = one 10% repair). Each completed repair unit restores 10% of max health.
     * Items are moved into the stored credit only as needed; credit toward the next unit is kept (never wasted).
     * If the ship is less than 10% below max, one full unit finishes the repair (clamped to max) - nothing is wasted
     * because the credit is only spent per completed unit. At full health nothing is consumed.
     * @return number of 10% repair units applied
     */
    public int repairFromStorage() {
        float max = getAirshipMaxHealth();
        if (getAirshipHealth() >= max - 0.01f) return 0;
        double missingUnits = (max - getAirshipHealth()) / (max * 0.10);
        int unitsWanted = (int) Math.ceil(missingUnits - 1e-6);
        double targetCredit = unitsWanted; // credit needed to cover every unit that can still help
        // Pull materials from the inventory into credit, item by item, until we have enough for the wanted units.
        outer:
        for (int i = 0; i < repairStorage.getContainerSize(); i++) {
            ItemStack st = repairStorage.getItem(i);
            double v = AirshipStorage.repairValue(st);
            if (v <= 0.0) continue;
            while (!st.isEmpty() && repairCredit < targetCredit - 1e-6) {
                st.shrink(1);
                repairCredit += v;
            }
            if (st.isEmpty()) repairStorage.setItem(i, ItemStack.EMPTY);
            if (repairCredit >= targetCredit - 1e-6) break outer;
        }
        int units = (int) Math.floor(repairCredit + 1e-6);
        int applied = Math.min(units, unitsWanted);
        if (applied > 0) {
            setAirshipHealth((float) Math.min(max, getAirshipHealth() + applied * max * 0.10));
            repairCredit -= applied;
            if (repairCredit < 1e-6) repairCredit = 0.0;
            if (level() instanceof ServerLevel sl) {
                sl.playSound(null, getX(), getY() + 4.0, getZ(), SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.5f, 0.9f);
            }
        }
        repairStorage.setChanged();
        return applied;
    }

    public int countShipAmmo(net.minecraft.world.item.Item ammoItem) {
        int total = 0;
        for (int i = 0; i < ammoStorage.getContainerSize(); i++) {
            ItemStack st = ammoStorage.getItem(i);
            if (st.is(ammoItem)) total += st.getCount();
        }
        return total;
    }

    public int takeShipAmmo(net.minecraft.world.item.Item ammoItem, int needed) {
        int rem = Math.max(0, needed);
        int taken = 0;
        for (int i = 0; i < ammoStorage.getContainerSize() && rem > 0; i++) {
            ItemStack st = ammoStorage.getItem(i);
            if (!st.is(ammoItem)) continue;
            int take = Math.min(rem, st.getCount());
            st.shrink(take);
            rem -= take;
            taken += take;
        }
        if (taken > 0) ammoStorage.setChanged();
        return taken;
    }

    public int getLodestoneStatus() { return lodestoneStatus; }

    private void onLodestoneSlotChanged() {
        ItemStack stack = lodestoneSlot.getItem(0);
        if (stack.isEmpty()) {
            lodestoneStatus = 0;
            return;
        }
        LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
        if (tracker == null || tracker.target().isEmpty()) {
            lodestoneStatus = 3; // unlinked compass
            return;
        }
        GlobalPos gp = tracker.target().get();
        if (!gp.dimension().equals(level().dimension())) {
            lodestoneStatus = 2; // other dimension
            return;
        }
        lodestoneStatus = 1;
        setDestination(gp.pos().getX(), gp.pos().getZ());
    }

    public float getAirshipHealth() { return entityData.get(DATA_HEALTH); }
    public float getAirshipMaxHealth() { return Math.max(1f, entityData.get(DATA_MAX_HEALTH)); }
    public float getHealthFraction() { return Mth.clamp(getAirshipHealth() / getAirshipMaxHealth(), 0f, 1f); }
    public boolean isRampDeployed() { return entityData.get(DATA_RAMP_DEPLOYED); }
    public void setRampDeployed(boolean deployed) { entityData.set(DATA_RAMP_DEPLOYED, deployed); }
    public boolean isAlarmActive() { return entityData.get(DATA_ALARM_ACTIVE); }
    public void setAlarmActive(boolean active) { entityData.set(DATA_ALARM_ACTIVE, active); }
    public boolean isAltitudeHold() { return entityData.get(DATA_ALTITUDE_HOLD); }
    public void setAltitudeHold(boolean hold) { entityData.set(DATA_ALTITUDE_HOLD, hold); }
    public float getThrottle() { return entityData.get(DATA_THROTTLE); }
    public boolean isBoosting() { return false; }
    public float getYawVelocity() { return entityData.get(DATA_YAW_VEL); }
    public float getVerticalVelocity() { return entityData.get(DATA_VERT_VEL); }
    public float getDeltaYaw() { return deltaYawThisTick; }
    public boolean isHardpointPowered(int index) {
        return index >= 0 && index < hardpointRedstonePowered.length && hardpointRedstonePowered[index];
    }
    public boolean isManualButtonActive() {
        return manualBtnAge <= 6 && (btnFwd || btnBack || btnLeft || btnRight || btnUp || btnDown);
    }
    public boolean isFlyingMode() { return autopilot || landingActive || isManualButtonActive(); }

    public float getForwardSpeedHealthFactor() {
        float frac = getHealthFraction();
        if (frac >= 0.30f) return 1.0f;
        return Mth.clamp(frac / 0.30f, 0.0f, 1.0f);
    }

    public int getDamageTier() {
        float frac = getHealthFraction();
        if (frac < 0.25f) return 3;
        if (frac < 0.50f) return 2;
        if (frac < 0.75f) return 1;
        return 0;
    }

    public @Nullable Entity getMountedTurretEntity(ServerLevel level, int hardpointIndex) {
        UUID id = mountedTurrets.get(hardpointIndex);
        return id == null ? null : level.getEntity(id);
    }
    public boolean isZuckerborgAirship() { return false; }
    public boolean isCrashing() { return entityData.get(DATA_CRASHING); }
    public int getCrashTicks() { return entityData.get(DATA_CRASH_TICKS); }
    protected double getConfiguredMaxHealth() { return ZuckerwarsConfig.airshipHealth(); }
    public boolean allowsPlayerInventoryAccess() { return true; }
    protected boolean tickCustomFlight(ServerLevel level) { return false; }

    public void setAirshipHealth(float hp) {
        entityData.set(DATA_HEALTH, Mth.clamp(hp, 0.0f, getAirshipMaxHealth()));
        if (!level().isClientSide() && !isZuckerborgAirship()) updateForcedLandingState();
    }

    /**
     * t61u: at 0 health the ship is forced to land (autopilot + manual control disabled, straight descent at 5 b/s).
     * After touchdown it stays grounded (forcedLanded) until it is repaired above 0 health.
     */
    private void updateForcedLandingState() {
        if (getAirshipHealth() <= 0.0f) {
            if (!forcedLanding && !forcedLanded) {
                forcedLanding = true;
                autopilot = false;
                landingActive = false;
                btnFwd = btnBack = btnLeft = btnRight = btnUp = btnDown = false;
                setRampDeployed(false);
            }
        } else if (forcedLanding || forcedLanded) {
            forcedLanding = false;
            forcedLanded = false;
        }
    }

    /** update19: SCU Airship Galleon is immune to suffocation (IN_WALL) and poison damage. */
    public static boolean isImmuneDamageSource(DamageSource source) {
        if (source == null) return false;
        if (source.is(DamageTypes.IN_WALL)) return true;
        if (source.is(NeoForgeMod.POISON_DAMAGE) || source.is(Tags.DamageTypes.IS_POISON)) return true;
        String msg = source.getMsgId();
        return "inWall".equals(msg) || "poison".equals(msg);
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (amount <= 0f || isImmuneDamageSource(source) || isInvulnerableToBase(source)) return false;
        // Easy left-click near mounted turret: if a player left-clicks the hull right next to a mounted turret, open its menu instead of damaging the ship
        if (allowsPlayerInventoryAccess() && source.getDirectEntity() instanceof ServerPlayer spShift && spShift.isShiftKeyDown() && tryOpenTurretAboveFor(spShift)) {
            return false;
        }
        if (allowsPlayerInventoryAccess() && source.getDirectEntity() instanceof ServerPlayer sp && !sp.isShiftKeyDown()) {
            Entity nearTurret = findNearestMountedTurret(sp.getEyePosition(), 3.6);
            if (nearTurret instanceof net.minecraft.world.MenuProvider mp) {
                sp.openMenu(mp, buf -> {
                    buf.writeBoolean(false);
                    buf.writeBlockPos(BlockPos.ZERO);
                    buf.writeInt(nearTurret.getId());
                });
                return false;
            }
        }
        float cur = getAirshipHealth();
        setAirshipHealth(Math.max(0.0f, cur - amount));
        entityData.set(DATA_HIT_SHAKE, 10);
        triggerAnim("hit", "hit_shake");
        level.playSound(null, getX(), getY() + 6.0, getZ(), SoundEvents.WOOD_BREAK, SoundSource.NEUTRAL, 2.0f, 0.65f);
        return true;
    }

    public boolean hurtFromPart(ServerLevel level, AirshipPartEntity part, DamageSource source, float amount) {
        if (isImmuneDamageSource(source)) return false;
        if (part.role == AirshipPartEntity.Role.HELM || part.role == AirshipPartEntity.Role.CABIN_CHEST) {
            return false;
        }
        return hurtServer(level, source, amount);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        return interactFromPart(null, player, hand);
    }

    public InteractionResult interactFromPart(@Nullable AirshipPartEntity part, Player player, InteractionHand hand) {
        if (!allowsPlayerInventoryAccess()) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);

        // Name Tag support
        if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
            if (!level().isClientSide()) {
                setCustomName(stack.getHoverName());
                setCustomNameVisible(true);
                if (!player.getAbilities().instabuild) stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }

        // Mounting craftable turrets onto nearest unoccupied hardpoint
        if (stack.is(ModItems.PORTABLE_AI_SENTRY_TURRET.get())
                || stack.is(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get())
                || stack.is(ModItems.AI_SENTRY_CANNON.get())) {
            if (level() instanceof ServerLevel sl) {
                int slot = findNearestFreeHardpoint(player.position());
                if (slot >= 0 && mountCraftableTurret(sl, slot, stack, player)) {
                    if (!player.getAbilities().instabuild) stack.shrink(1);
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.SUCCESS;
        }

        // Placing vanilla blocks onto AirshipBlockGrid when sneaking + holding a BlockItem
        if (player.isShiftKeyDown() && stack.getItem() instanceof BlockItem bi) {
            if (level() instanceof ServerLevel) {
                BlockPos local = worldToLocalBlock(player.getEyePosition().add(player.getLookAngle().scale(3.0)));
                if (blockGrid.inBounds(local) && virtualLevel.getBlockState(local).isAir()) {
                    virtualLevel.setBlock(local, bi.getBlock().defaultBlockState());
                    if (!player.getAbilities().instabuild) stack.shrink(1);
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.SUCCESS;
        }

        // t55u: Right-clicking a Captain's Cabin storage chest opens its 27-slot vanilla chest inventory
        if (part != null && part.role == AirshipPartEntity.Role.CABIN_CHEST && part.chestIndex >= 0) {
            if (player instanceof ServerPlayer sp) {
                int ci = part.chestIndex;
                SimpleContainer chest = getCabinChest(ci);
                sp.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> ChestMenu.threeRows(id, inv, chest),
                    Component.literal("Captain's Cabin Chest #" + (ci + 1))));
            }
            return InteractionResult.SUCCESS;
        }

        // t55u: Right-clicking the steering wheel (HELM) opens the Navigation Map & Manual Control menu!
        if (part != null && part.role == AirshipPartEntity.Role.HELM) {
            if (player instanceof ServerPlayer sp) {
                openNavMenu(sp);
            }
            return InteractionResult.SUCCESS;
        }

        // Otherwise interact with a placed redstone block near player look
        if (level() instanceof ServerLevel) {
            BlockPos local = worldToLocalBlock(player.getEyePosition().add(player.getLookAngle().scale(2.5)));
            if (virtualLevel.interactBlock(local)) {
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    public int findNearestFreeHardpoint(Vec3 worldPos) {
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        for (TurretHardpoint hp : HARDPOINTS) {
            if (mountedTurrets.containsKey(hp.index())) continue;
            double d = localToWorld(hp.localPos()).distanceToSqr(worldPos);
            if (d < bestDist) {
                bestDist = d;
                best = hp.index();
            }
        }
        return best;
    }

    /** Finds the closest mounted turret to worldPos within maxDist blocks (for easy left-click menu access). */
    public @Nullable Entity findNearestMountedTurret(Vec3 worldPos, double maxDist) {
        if (!(level() instanceof ServerLevel sl)) return null;
        Entity best = null;
        double bestD2 = maxDist * maxDist;
        for (UUID id : mountedTurrets.values()) {
            Entity e = sl.getEntity(id);
            if (e == null || !e.isAlive()) continue;
            double d2 = e.position().add(0, 0.7, 0).distanceToSqr(worldPos);
            if (d2 < bestD2) {
                bestD2 = d2;
                best = e;
            }
        }
        return best;
    }

    /**
     * Exact world-space outward unit direction vector for a hardpoint, including optional user rotation offset (clamped outward).
     */
    public Vec3 getHardpointOutwardWorldDir(int hardpointIndex, float mountYawOffsetDeg) {
        TurretHardpoint hp = HARDPOINTS.get(Mth.clamp(hardpointIndex, 0, HARDPOINTS.size() - 1));
        double offRad = Math.toRadians(mountYawOffsetDeg);
        double c = Math.cos(offRad), s = Math.sin(offRad);
        // Rotate local outward vector by mountYawOffsetDeg around Y
        double lx = hp.outLocalX() * c - hp.outLocalZ() * s;
        double lz = hp.outLocalX() * s + hp.outLocalZ() * c;
        Vec3 world = rotateLocalOffset(new Vec3(lx, 0.0, lz));
        double len = Math.hypot(world.x, world.z);
        return len > 1e-6 ? new Vec3(world.x / len, 0.0, world.z / len) : new Vec3(0.0, 0.0, -1.0);
    }

    public boolean mountCraftableTurret(ServerLevel level, int hardpointIndex, ItemStack item, @Nullable Player owner) {
        if (hardpointIndex < 0 || hardpointIndex >= HARDPOINTS.size() || mountedTurrets.containsKey(hardpointIndex)) return false;
        TurretHardpoint hp = HARDPOINTS.get(hardpointIndex);
        Vec3 pos = localToWorld(hp.localPos());
        Vec3 outDir = getHardpointOutwardWorldDir(hardpointIndex, 0f);
        float mcYaw = AirshipMountableTurret.dirToMinecraftYaw(outDir);

        Entity spawned = null;
        if (item.is(ModItems.PORTABLE_AI_SENTRY_TURRET.get())) {
            PortableSentryTurret t = ModEntities.PORTABLE_SENTRY_TURRET.get().create(level, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
            if (t != null) {
                if (owner != null) t.setOwnerUuid(owner.getUUID());
                t.setMountedAirship(getUUID(), hardpointIndex);
                t.setMountYawOffsetDeg(0f);
                t.setAirshipRedstonePowered(hardpointRedstonePowered[hardpointIndex]);
                spawned = t;
            }
        } else if (item.is(ModItems.HIGH_VOLTAGE_AI_SENTRY_TURRET.get())) {
            HighVoltageSentryTurret t = ModEntities.HIGH_VOLTAGE_SENTRY_TURRET.get().create(level, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
            if (t != null) {
                if (owner != null) t.setOwnerUuid(owner.getUUID());
                t.setMountedAirship(getUUID(), hardpointIndex);
                t.setMountYawOffsetDeg(0f);
                t.setAirshipRedstonePowered(hardpointRedstonePowered[hardpointIndex]);
                spawned = t;
            }
        } else if (item.is(ModItems.AI_SENTRY_CANNON.get())) {
            AiSentryCannon t = ModEntities.AI_SENTRY_CANNON.get().create(level, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
            if (t != null) {
                if (owner != null) t.setOwnerUuid(owner.getUUID());
                t.setMountedAirship(getUUID(), hardpointIndex);
                t.setMountYawOffsetDeg(0f);
                t.setAirshipRedstonePowered(hardpointRedstonePowered[hardpointIndex]);
                spawned = t;
            }
        }
        if (spawned == null) return false;
        spawned.snapTo(pos.x, pos.y, pos.z, mcYaw, 0f);
        level.addFreshEntity(spawned);
        mountedTurrets.put(hardpointIndex, spawned.getUUID());
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 1.0f, 1.2f);
        return true;
    }

    public void unmountTurret(int hardpointIndex) {
        mountedTurrets.remove(hardpointIndex);
    }

    public @Nullable Entity getMountedTurret(ServerLevel level, int hardpointIndex) {
        UUID id = mountedTurrets.get(hardpointIndex);
        return id != null ? level.getEntity(id) : null;
    }

    public int getMountedTurretCount() { return mountedTurrets.size(); }

    /** t56u: count of mounted turrets of a type (0 = Portable, 1 = High Voltage, 2 = AI Sentry Cannon). */
    public int countMountedOfType(int type) {
        if (!(level() instanceof ServerLevel sl)) return 0;
        int n = 0;
        for (java.util.UUID id : mountedTurrets.values()) {
            Entity e = sl.getEntity(id);
            if (e == null || !e.isAlive()) continue;
            if (type == 0 && e instanceof PortableSentryTurret) n++;
            else if (type == 1 && e instanceof HighVoltageSentryTurret) n++;
            else if (type == 2 && e instanceof AiSentryCannon) n++;
        }
        return n;
    }

    /**
     * t56u: Shift + left-click on or just above a mounted hardpoint turret opens that turret's inventory.
     * Server-authoritative: uses the server's view of the player's eye position and look direction, and finds the
     * mounted turret whose body or the space up to 2.5 blocks above it the look ray passes closest to (within 1.6 blocks).
     */
    public @Nullable Entity findMountedTurretAlongLook(ServerPlayer sp, double reach) {
        if (!(level() instanceof ServerLevel sl)) return null;
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getViewVector(1.0f).normalize();
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        for (UUID id : mountedTurrets.values()) {
            Entity e = sl.getEntity(id);
            if (e == null || !e.isAlive()) continue;
            Vec3 base = e.position();
            double h = Math.max(1.0, e.getBbHeight());
            // sample the vertical segment from the turret base to 2.5 blocks above its top
            for (double yy = 0.0; yy <= h + 2.5; yy += 0.25) {
                Vec3 pt = base.add(0.0, yy, 0.0);
                Vec3 rel = pt.subtract(eye);
                double t = rel.dot(look);
                if (t < 0.0 || t > reach) continue;
                double d = eye.add(look.scale(t)).distanceTo(pt);
                double radius = yy > h ? 1.6 : 1.3;
                if (d <= radius && d + t * 0.01 < bestScore) {
                    bestScore = d + t * 0.01;
                    best = e;
                }
            }
        }
        return best;
    }

    /** Server entry point for shift + left-click above a turret (from attack on the hull/parts or from an empty click). */
    public boolean tryOpenTurretAboveFor(ServerPlayer sp) {
        if (!sp.isShiftKeyDown()) return false;
        if (!(isPlayerOnBoard(sp) || sp.distanceToSqr(this) <= 24.0 * 24.0)) return false;
        Entity turret = findMountedTurretAlongLook(sp, 7.0);
        return turret != null && AirshipMountableTurret.openTurretMenu(sp, turret);
    }

    public Vec3 getHardpointWorldVelocity(int hardpointIndex) {
        if (hardpointIndex < 0 || hardpointIndex >= HARDPOINTS.size()) return getDeltaMovement();
        TurretHardpoint hp = HARDPOINTS.get(hardpointIndex);
        Vec3 rotOffset = rotateLocalOffset(hp.localPos());
        double omega = Math.toRadians(deltaYawThisTick);
        Vec3 tangentialVel = new Vec3(-omega * rotOffset.z, 0.0, omega * rotOffset.x);
        return getDeltaMovement().add(tangentialVel);
    }

    public Vec3 localToWorld(Vec3 local) {
        return position().add(rotateLocalOffset(local));
    }

    /** Exact ship-local to world rotation matching AirshipRenderer (bow local -Z -> (+sin(yaw), 0, -cos(yaw))). */
    public Vec3 rotateLocalOffset(Vec3 local) {
        double yawRad = Math.toRadians(getYRot());
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        double rx = local.x * cos - local.z * sin;
        double rz = local.x * sin + local.z * cos;
        return new Vec3(rx, local.y, rz);
    }

    public Vec3 worldToLocal(Vec3 worldPos) {
        Vec3 rel = worldPos.subtract(position());
        double yawRad = Math.toRadians(getYRot());
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        double lx = rel.x * cos + rel.z * sin;
        double lz = -rel.x * sin + rel.z * cos;
        return new Vec3(lx, rel.y, lz);
    }

    public BlockPos worldToLocalBlock(Vec3 worldPos) {
        Vec3 l = worldToLocal(worldPos);
        return BlockPos.containing(l.x, l.y, l.z);
    }

    /** Bow forward unit vector in world space (matches rotateLocalOffset(0, 0, -1) and AirshipRenderer). */
    public Vec3 getBowForwardWorld() {
        double yawRad = Math.toRadians(getYRot());
        return new Vec3(Math.sin(yawRad), 0.0, -Math.cos(yawRad));
    }

    /** Yaw (degrees) that points the ship's bow directly toward (dx, dz). */
    public static float yawForBowDirection(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(dx, -dz));
    }

    public void onRedstoneTerminalChanged(AirshipRedstoneBridge.Terminal terminal, int prevSignal, int signal) {
        boolean rising = prevSignal == 0 && signal > 0;
        boolean falling = prevSignal > 0 && signal == 0;
        switch (terminal) {
            case RAMP_CONTROL -> {
                if (rising) setRampDeployed(true);
                else if (falling) setRampDeployed(false);
            }
            case SHIP_ALARM -> setAlarmActive(signal > 0);
            case TURRET_FIRE_ALL, PORT_BROADSIDE, STARBOARD_BROADSIDE, BOW_TURRETS, STERN_TURRETS, UPPER_CORNERS -> {
                if (level() instanceof ServerLevel sl) {
                    applyTerminalToTurrets(sl, terminal, rising);
                }
            }
        }
    }

    private void applyTerminalToTurrets(ServerLevel level, AirshipRedstoneBridge.Terminal terminal, boolean rising) {
        for (TurretHardpoint hp : HARDPOINTS) {
            boolean match = switch (terminal) {
                case TURRET_FIRE_ALL -> true;
                case PORT_BROADSIDE -> hp.group() == HardpointGroup.PORT_BROADSIDE;
                case STARBOARD_BROADSIDE -> hp.group() == HardpointGroup.STARBOARD_BROADSIDE;
                case BOW_TURRETS -> hp.group() == HardpointGroup.BOW;
                case STERN_TURRETS -> hp.group() == HardpointGroup.STERN;
                case UPPER_CORNERS -> hp.group() == HardpointGroup.UPPER_CORNER;
                default -> false;
            };
            if (!match) continue;
            hardpointRedstonePowered[hp.index()] = true;
            UUID id = mountedTurrets.get(hp.index());
            if (id != null && level.getEntity(id) instanceof AirshipMountableTurret t) {
                t.setAirshipRedstonePowered(true);
                if (rising) {
                    Vec3 outDir = getHardpointOutwardWorldDir(hp.index(), t.getMountYawOffsetDeg());
                    t.triggerAirshipSalvo(outDir);
                }
            }
        }
    }

    public void refreshHardpointRedstonePower(AirshipVirtualLevel vLevel) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (TurretHardpoint hp : HARDPOINTS) {
            hardpointRedstonePowered[hp.index()] = isGroupEnabled(hp.group());
            UUID id = mountedTurrets.get(hp.index());
            if (id != null && sl.getEntity(id) instanceof AirshipMountableTurret t) {
                t.setAirshipRedstonePowered(hardpointRedstonePowered[hp.index()]);
            }
        }
    }

    public void markGridDirty(BlockPos pos, BlockState state) {
        if (level() instanceof ServerLevel) {
            PacketDistributor.sendToPlayersTrackingEntity(this, new AirshipPayloads.GridDelta(getId(), pos, state));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (entityData.get(DATA_HIT_SHAKE) > 0 && !level().isClientSide()) {
            entityData.set(DATA_HIT_SHAKE, entityData.get(DATA_HIT_SHAKE) - 1);
        }

        if (!level().isClientSide()) {
            float cfgMax = (float) getConfiguredMaxHealth();
            if (Math.abs(getAirshipMaxHealth() - cfgMax) > 0.01f) {
                float frac = getHealthFraction();
                entityData.set(DATA_MAX_HEALTH, cfgMax);
                setAirshipHealth(cfgMax * frac);
            }
        }

        Vec3 prevPos = position();
        float prevYaw = getYRot();

        if (!level().isClientSide()) {
            if (tickCount % 10 == 0 && !isZuckerborgAirship()) autoRepairTick();
            tickFlightPhysics();
            virtualLevel.tick();
            tickMountedTurrets((ServerLevel) level());
            tickBossBar((ServerLevel) level());
            tickAlarmAudio((ServerLevel) level());
        }

        Vec3 deltaPos = position().subtract(prevPos);
        deltaYawThisTick = Mth.wrapDegrees(getYRot() - prevYaw);

        // Update multipart hitboxes to rotated local positions
        for (AirshipPartEntity part : parts) {
            Vec3 wp = localToWorld(new Vec3(part.localX, part.localY, part.localZ));
            part.setPos(wp.x, wp.y, wp.z);
            part.xo = wp.x;
            part.yo = wp.y;
            part.zo = wp.z;
        }

        // Deterministic deck, wall, rail & ramp physics on BOTH Client and Server
        AirshipDeckPhysics.tickDeckCarry(this, deltaPos, deltaYawThisTick);
    }

    private void tickFlightPhysics() {
        if (level() instanceof ServerLevel sl && tickCustomFlight(sl)) return;
        momentumTick++;
        if (++manualBtnAge > 8) {
            btnFwd = btnBack = btnLeft = btnRight = btnUp = btnDown = false;
        }

        double healthFactor = getForwardSpeedHealthFactor();
        double topBps = getTopSpeedSetting();
        double apBps = Math.min(getAutopilotSpeed(), topBps);
        double accelTicks = Math.max(10.0, getAccelSetting() * 20.0);
        double vRate = getVerticalRateBps();
        double ascendBpt = Math.min(ZuckerwarsConfig.airshipAscendSpeedBps(), vRate) / 20.0;
        double descendBpt = Math.min(ZuckerwarsConfig.airshipDescendSpeedBps(), vRate) / 20.0;
        // t61u: per-ship turning speed (deg per 100 ms -> deg per tick = /2)
        double maxTurnDegPerTick = getTurnDegPer100ms() / 2.0;

        if (forcedLanding || forcedLanded) {
            tickForcedLanding();
            return;
        }

        boolean manual = isManualButtonActive();
        boolean landing = !manual && landingActive;
        boolean auto = !manual && !landing && autopilot;

        double fwdTarget = 0.0;
        double vertTarget = 0.0;
        double turnTarget = 0.0;
        boolean wantsMove = false;
        boolean hasTurnGoal = false;
        boolean navigating = false;
        float turnGoalYaw = 0f;

        if (manual) {
            if (btnFwd) { fwdTarget = (apBps / 20.0) * healthFactor; wantsMove = true; }
            else if (btnBack) { fwdTarget = -(apBps * 0.65 / 20.0) * healthFactor; wantsMove = true; }
            if (btnLeft) { turnTarget = -maxTurnDegPerTick; wantsMove = true; }
            else if (btnRight) { turnTarget = maxTurnDegPerTick; wantsMove = true; }
            if (btnUp) { vertTarget = ascendBpt; wantsMove = true; }
            else if (btnDown) { vertTarget = -descendBpt; wantsMove = true; }
        } else if (landing) {
            double dx = landTargetX - getX();
            double dz = landTargetZ - getZ();
            double hDist = Math.hypot(dx, dz);
            if (hDist > 2.0) {
                // Fly to the flat landing spot first while maintaining safe clearance
                float desiredYaw = yawForBowDirection(dx, dz);
                float yawDiff = Mth.wrapDegrees(desiredYaw - getYRot());
                turnTarget = Mth.clamp(yawDiff * 0.25, -maxTurnDegPerTick, maxTurnDegPerTick);
                hasTurnGoal = true; turnGoalYaw = desiredYaw;
                double align = Math.abs(yawDiff) < 40.0 ? 1.0 : 0.0;
                fwdTarget = Math.min(apBps / 20.0, hDist * 0.08) * healthFactor * align;
                vertTarget = autopilotVerticalTarget(ascendBpt, descendBpt);
                wantsMove = true;
            } else {
                // update19: continuously re-sample the full yaw-rotated hull footprint so landing never clips into terrain
                if (level() instanceof ServerLevel sl) {
                    landGroundY = sampleRotatedHullGroundY(sl, getX(), getZ(), getYRot(), getY() + AirshipDeckPhysics.UPPER_DECK_Y + 0.5, true);
                }
                // Descend smoothly onto landGroundY without clipping into the ground
                double dy = landGroundY - getY();
                if (dy >= -0.06) {
                    // Touchdown!
                    setPos(getX(), landGroundY, getZ());
                    flightVelocity = Vec3.ZERO;
                    yawVelocityDeg = 0f;
                    landingActive = false;
                    autopilot = false;
                    setRampDeployed(true); // Automatically open the side ramp on landing!
                    if (level() instanceof ServerLevel sl) {
                        sl.playSound(null, getX(), getY() + 4.0, getZ(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0f, 0.85f);
                    }
                    entityData.set(DATA_THROTTLE, 0f);
                    entityData.set(DATA_YAW_VEL, 0f);
                    entityData.set(DATA_VERT_VEL, 0f);
                    return;
                }
                double speedDown = Math.min(descendBpt, Math.max(0.06, Math.abs(dy) * 0.12));
                vertTarget = -speedDown;
                fwdTarget = 0.0;
                wantsMove = true;
            }
        } else if (auto) {
            // Check if targeting an enemy first (port or stern side faces enemy for turret LOS)
            double dx = hasDestination ? (destX - getX()) : 0.0;
            double dz = hasDestination ? (destZ - getZ()) : 0.0;
            double dist = hasDestination ? Math.hypot(dx, dz) : 0.0;
            if (hasDestination && dist <= 2.5) destinationArrived = true;
            navigating = hasDestination && !destinationArrived;

            // A pending destination takes priority over broadside combat steering. Turrets still fire
            // independently; broadside steering resumes only after arrival or when no destination is set.
            Entity combatTarget = (!navigating && autopilotTargeting && level() instanceof ServerLevel sl) ? findAutopilotTarget(sl) : null;

            if (combatTarget != null) {
                float combatYaw = chooseCombatAspectYaw((ServerLevel) level(), combatTarget);
                float yawDiff = Mth.wrapDegrees(combatYaw - getYRot());
                turnTarget = Mth.clamp(yawDiff * 0.28, -maxTurnDegPerTick, maxTurnDegPerTick);
                hasTurnGoal = true; turnGoalYaw = combatYaw;
                // Combat without a pending destination: hold position while presenting a broadside.
                vertTarget = autopilotVerticalTarget(ascendBpt, descendBpt);
                wantsMove = true;
            } else if (navigating) {
                // Bow always faces the destination, turning by the shortest wrapped angle.
                float desiredYaw = yawForBowDirection(dx, dz);
                float yawDiff = Mth.wrapDegrees(desiredYaw - getYRot());
                double err = Math.abs(yawDiff);
                turnTarget = Mth.clamp(yawDiff * 0.25, -maxTurnDegPerTick, maxTurnDegPerTick);
                hasTurnGoal = true; turnGoalYaw = desiredYaw;
                // Hysteresis: brake and turn in place when badly misaligned, then resume once aligned.
                if (err > 35.0) autopilotAligning = true;
                else if (err < 12.0) autopilotAligning = false;
                double speed = apBps / 20.0;
                if (autopilotAligning) {
                    speed = 0.0;
                } else {
                    double align = err <= 12.0 ? 1.0 : Mth.clamp((35.0 - err) / 23.0, 0.0, 1.0);
                    speed *= align;
                    // Keep the turning radius small enough to converge instead of orbiting the waypoint.
                    if (err > 1.0) {
                        double omega = Math.toRadians(Math.max(0.01, Math.min(maxTurnDegPerTick, err * 0.25)));
                        double sinErr = Math.sin(Math.toRadians(Math.min(err, 90.0)));
                        double curveLimit = 0.7 * omega * dist / Math.max(0.001, sinErr);
                        speed = Math.min(speed, Math.max(curveLimit, 0.0));
                    }
                }
                double brake = Math.max(1e-4, (apBps / 20.0) / accelTicks) * 2.5;
                double remainingDist = Math.max(0.0, dist - 1.0);
                double approach = Math.min(Math.sqrt(2.0 * brake * remainingDist), Math.max(0.02, remainingDist * 0.035));
                speed = Math.min(speed, approach);
                vertTarget = autopilotVerticalTarget(ascendBpt, descendBpt);
                fwdTarget = speed * healthFactor * apForwardScale;
                wantsMove = true;
            } else if (!hasDestination) {
                // No destination set: cruise straight ahead at autopilot speed while holding altitude
                vertTarget = autopilotVerticalTarget(ascendBpt, descendBpt);
                fwdTarget = (apBps / 20.0) * healthFactor * apForwardScale;
                wantsMove = true;
            } else {
                // Arrived at destination: maintain smooth altitude and hover
                vertTarget = autopilotVerticalTarget(ascendBpt, descendBpt);
                fwdTarget = 0.0;
                wantsMove = Math.abs(vertTarget) > 0.01;
            }
        }

        // Fuel check (landing descent still works cleanly even if fuel runs out, hover always works)
        boolean fuelOk = landing || tickFuel(wantsMove || movingThisTick);
        if (!fuelOk) {
            fwdTarget = 0.0;
            vertTarget = Math.min(0.0, vertTarget);
            turnTarget = 0.0;
        }

        if (!manual && !auto && !landing) {
            horizHeld = false;
            flightVelocity = flightVelocity.scale(0.75);
            if (flightVelocity.lengthSqr() < 2.5e-5) flightVelocity = Vec3.ZERO;
            yawVelocityDeg *= 0.6f;
            if (Math.abs(yawVelocityDeg) < 1e-3f) yawVelocityDeg = 0f;
        } else {
            // t59u: eased turn rate. When steering toward a heading, slow down as the bow approaches it and
            // never step past the target heading, so the yaw no longer overshoots and wobbles back and forth.
            float yawStep;
            if (hasTurnGoal) {
                float remaining = Mth.wrapDegrees(turnGoalYaw - getYRot());
                double eased = Math.min(Math.abs(turnTarget), Math.abs(remaining));
                double wanted = remaining == 0f ? 0.0 : Math.copySign(eased, remaining);
                if (navigating && yawVelocityDeg != 0f && remaining != 0f
                        && Math.signum(yawVelocityDeg) != Math.signum(remaining)) {
                    yawVelocityDeg = 0f;
                }
                yawVelocityDeg = Mth.lerp(0.25f, yawVelocityDeg, (float) wanted);
                yawStep = yawVelocityDeg;
                boolean wrongWay = Math.abs(yawStep) > 1e-5f && Math.signum(yawStep) != Math.signum(remaining);
                if (Math.abs(remaining) < 0.02f
                        || (Math.abs(remaining) <= maxTurnDegPerTick && (wrongWay || Math.abs(yawStep) >= Math.abs(remaining)))) {
                    // settle exactly on the heading instead of overshooting or flipping direction
                    yawStep = Math.abs(remaining) <= maxTurnDegPerTick ? remaining : 0f;
                    yawVelocityDeg = 0f;
                }
            } else {
                yawVelocityDeg = Mth.lerp(0.3f, yawVelocityDeg, (float) turnTarget);
                yawStep = yawVelocityDeg;
            }
            if (Math.abs(yawStep) > 1e-4f) {
                setYRot(Mth.wrapDegrees(getYRot() + yawStep));
            }
            Vec3 fwd = getBowForwardWorld();
            Vec3 desired = fwd.scale(fwdTarget).add(0.0, vertTarget, 0.0);

            // Smooth horizontal acceleration based on accelSetting seconds to full speed; crisp vertical response
            // t61u: forward momentum is updated every 100 ms (every 2 ticks) with twice the per-tick step, and the
            // horizontal velocity is held between updates, so acceleration and top speed stay equivalent per second.
            double nxV, nzV;
            if (!horizHeld || (momentumTick & 1) == 0) {
                double maxHStep = Math.max(1e-4, (apBps / 20.0) / accelTicks) * 2.0;
                double dxV = desired.x - flightVelocity.x;
                double dzV = desired.z - flightVelocity.z;
                double hDiff = Math.hypot(dxV, dzV);
                if (hDiff <= maxHStep) {
                    nxV = desired.x;
                    nzV = desired.z;
                } else {
                    boolean braking = (desired.x * desired.x + desired.z * desired.z) < (flightVelocity.x * flightVelocity.x + flightVelocity.z * flightVelocity.z);
                    double hStep = braking ? maxHStep * 2.5 : maxHStep;
                    double scale = Math.min(1.0, hStep / hDiff);
                    nxV = flightVelocity.x + dxV * scale;
                    nzV = flightVelocity.z + dzV * scale;
                }
                heldHorizVx = nxV;
                heldHorizVz = nzV;
                horizHeld = true;
            } else {
                nxV = heldHorizVx;
                nzV = heldHorizVz;
            }
            if (auto && hasDestination && !landing) {
                if (destinationArrived) {
                    // Arrived: stop horizontal motion instead of drifting past the waypoint.
                    nxV = 0.0; nzV = 0.0;
                } else if (navigating) {
                    // Keep held momentum along the bow so old velocity cannot carry the ship into an orbit.
                    double mag = Math.hypot(nxV, nzV);
                    double prevMag = Math.hypot(flightVelocity.x, flightVelocity.z);
                    if (autopilotAligning) {
                        // Brake promptly while turning in place.
                        double brakeStep = Math.max(1e-4, (apBps / 20.0) / accelTicks) * 5.0;
                        mag = Math.max(0.0, Math.min(mag, prevMag - brakeStep));
                    }
                    // Never jump over the destination, even at high configured speeds.
                    double d = Math.hypot(destX - getX(), destZ - getZ());
                    mag = Math.min(mag, d);
                    nxV = fwd.x * mag;
                    nzV = fwd.z * mag;
                }
                heldHorizVx = nxV;
                heldHorizVz = nzV;
            }

            // t56u: vertical acceleration limited relative to the ascent/descent rate so changes ease in (smoother at lower rates)
            double maxVStep = Math.max(0.0015, Math.max(ascendBpt, descendBpt) / 30.0);
            double dyV = desired.y - flightVelocity.y;
            double nyV = Math.abs(dyV) <= maxVStep ? desired.y : flightVelocity.y + Math.copySign(maxVStep, dyV);
            flightVelocity = new Vec3(nxV, nyV, nzV);
        }

        double maxWorldY = Math.min(level().getMaxY() - 24.0, getAutopilotMaxAlt());
        double nextX = getX() + flightVelocity.x;
        double nextZ = getZ() + flightVelocity.z;
        double ny = landing
            ? Math.max(landGroundY, getY() + flightVelocity.y)
            : Mth.clamp(getY() + flightVelocity.y, level().getMinY() + 1.0, maxWorldY);

        // update19: hard solid-block floor & top-deck clamp across the full yaw-rotated hull footprint.
        // 1) Hull bottom cannot sink into solid ground beneath it.
        // 2) Top deck (ny + UPPER_DECK_Y) can NEVER pass through or clip below any solid block beneath it.
        if (level() instanceof ServerLevel sl) {
            double groundBelowHull = sampleRotatedHullGroundY(sl, nextX, nextZ, getYRot(), getY() + 0.05, landing);
            double solidBelowTopDeck = sampleRotatedHullGroundY(sl, nextX, nextZ, getYRot(), getY() + AirshipDeckPhysics.UPPER_DECK_Y + 0.05, false);
            double minAllowedY = Math.max(groundBelowHull, solidBelowTopDeck - AirshipDeckPhysics.UPPER_DECK_Y);
            if (landing) {
                minAllowedY = Math.max(minAllowedY, landGroundY);
            }
            if (ny < minAllowedY) {
                ny = minAllowedY;
                if (flightVelocity.y < 0.0) {
                    flightVelocity = new Vec3(flightVelocity.x, 0.0, flightVelocity.z);
                }
            }
        }

        setDeltaMovement(flightVelocity.x, ny - getY(), flightVelocity.z);
        setPos(nextX, ny, nextZ);
        if (navigating && Math.hypot(destX - getX(), destZ - getZ()) <= 2.5) {
            destinationArrived = true;
            autopilotAligning = false;
            flightVelocity = new Vec3(0.0, flightVelocity.y, 0.0);
            heldHorizVx = heldHorizVz = 0.0;
            setDeltaMovement(0.0, getDeltaMovement().y, 0.0);
        }
        movingThisTick = flightVelocity.lengthSqr() > 1e-6;

        forwardSpeedBpt = (float) Math.hypot(flightVelocity.x, flightVelocity.z);
        float throttleVis = (float) (apBps > 1e-5 ? forwardSpeedBpt / (apBps / 20.0) : 0.0);
        entityData.set(DATA_THROTTLE, Mth.clamp(throttleVis, 0f, 1.5f));
        entityData.set(DATA_YAW_VEL, yawVelocityDeg);
        entityData.set(DATA_VERT_VEL, (float) (ny - (getY() - (ny - getY()))));
        entityData.set(DATA_VERT_VEL, (float) flightVelocity.y);

        if (auto && level() instanceof ServerLevel sl && tickCount % 20 == 0) {
            autopilotTargetingTick(sl);
        }
    }

    /**
     * Picks the ship yaw that turns the port side (preferred) or stern side toward the targeted enemy
     * so mounted turrets maintain clear line of sight.
     */
    private float chooseCombatAspectYaw(ServerLevel sl, Entity enemy) {
        float enemyBearing = yawForBowDirection(enemy.getX() - getX(), enemy.getZ() - getZ());
        float portYaw = Mth.wrapDegrees(enemyBearing + 90.0f);   // local -X (port) faces enemy
        float sternYaw = Mth.wrapDegrees(enemyBearing + 180.0f); // local +Z (stern) faces enemy

        int portTurrets = countGroupTurrets(sl, HardpointGroup.PORT_BROADSIDE);
        int sternTurrets = countGroupTurrets(sl, HardpointGroup.STERN);
        if (sternTurrets > 0 && portTurrets == 0) return sternYaw;
        if (portTurrets > 0 && sternTurrets == 0) return portYaw;
        // Both or neither have turrets: choose whichever of port or stern is closer to current heading (slight preference for port's 8 broadsides)
        float dPort = Math.abs(Mth.wrapDegrees(portYaw - getYRot()));
        float dStern = Math.abs(Mth.wrapDegrees(sternYaw - getYRot()));
        return dStern + 15.0f < dPort ? sternYaw : portYaw;
    }

    private int countGroupTurrets(ServerLevel sl, HardpointGroup group) {
        int count = 0;
        for (TurretHardpoint hp : HARDPOINTS) {
            if (hp.group() != group) continue;
            UUID id = mountedTurrets.get(hp.index());
            if (id != null && sl.getEntity(id) != null) count++;
        }
        return count;
    }

    private @Nullable Entity findAutopilotTarget(ServerLevel sl) {
        double r = ZuckerwarsConfig.airshipAutopilotRadius();
        List<LivingEntity> list = sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r), this::isAutopilotTarget);
        Entity best = null;
        double bestD2 = Double.MAX_VALUE;
        for (LivingEntity e : list) {
            double d2 = e.distanceToSqr(this);
            if (d2 < bestD2) {
                bestD2 = d2;
                best = e;
            }
        }
        // t61u: Target Other Airships (other SCU Airship entities, never this ship)
        if (apTargetAirships && !apOnlyZborg) {
            for (AirshipEntity other : sl.getEntitiesOfClass(AirshipEntity.class, getBoundingBox().inflate(r), o -> o != this && o.isAlive())) {
                double d2 = other.distanceToSqr(this);
                if (d2 <= r * r && d2 < bestD2) {
                    bestD2 = d2;
                    best = other;
                }
            }
        }
        return best;
    }

    protected double autopilotVerticalTarget(double ascendBpt, double descendBpt) {
        double clearance = getAutopilotMinAgl();
        double maxAlt = getAutopilotMaxAlt();
        var hm = Heightmap.Types.MOTION_BLOCKING;
        int below = level().getHeight(hm, Mth.floor(getX()), Mth.floor(getZ()));
        int highest = below;
        double look = ZuckerwarsConfig.airshipAutopilotLookahead();
        Vec3 fwd = getBowForwardWorld();
        apForwardScale = 1.0;
        double speed = Math.max(0.05, Math.max(Math.hypot(flightVelocity.x, flightVelocity.z), getAutopilotSpeed() / 20.0));
        double smoothV = Math.max(0.025, ZuckerwarsConfig.airshipAutopilotSmoothVerticalBps() / 20.0);
        double scan = Math.min(128.0, Math.max(look, look + 60.0 * (ascendBpt > 0 ? 0.2 / smoothV : 1.0)));
        double urgentV = 0.0;
        for (double d = 4.0; d <= scan + 1e-6; d += 4.0) {
            int h = level().getHeight(hm, Mth.floor(getX() + fwd.x * d), Mth.floor(getZ() + fwd.z * d));
            if (d <= look + 1e-6 && h > highest) highest = h;
            double need = Math.min(maxAlt, h + clearance) - getY();
            if (need > 0.5) {
                double ticks = Math.max(1.0, (d - 18.0) / speed);
                urgentV = Math.max(urgentV, need / ticks);
            }
        }
        if (ZuckerwarsConfig.airshipAutopilotSmoothing() && urgentV > 0.0) {
            double maxClimb = Math.max(0.05, ascendBpt * 0.8);
            if (urgentV > maxClimb) apForwardScale = Mth.clamp(maxClimb / urgentV, 0.15, 1.0);
        }
        double floorY = Math.min(maxAlt, below + clearance);
        double targetY = Math.min(maxAlt, highest + clearance);
        double dy = targetY - getY();
        double v;
        if (ZuckerwarsConfig.airshipAutopilotSmoothing()) {
            double maxV = Math.min(ascendBpt, ZuckerwarsConfig.airshipAutopilotSmoothVerticalBps() / 20.0);
            double maxD = Math.min(descendBpt, ZuckerwarsConfig.airshipAutopilotSmoothVerticalBps() / 20.0);
            double climbCap = Math.max(maxV, Math.min(ascendBpt, urgentV * 1.25));
            double want = Mth.clamp(Math.max(dy * 0.04, urgentV), -maxD, climbCap);
            double vAccel = urgentV > maxV ? 0.02 : 0.006;
            apVertVel += Mth.clamp(want - apVertVel, -0.006, vAccel);
            v = apVertVel;
        } else {
            v = Mth.clamp(dy * 0.08, -descendBpt, ascendBpt);
            apVertVel = v;
        }
        if (getY() + v < floorY && v < ascendBpt) {
            apVertVel = Math.min(ascendBpt, Math.max(v, apVertVel) + 0.02);
            v = Math.max(v, apVertVel);
        }
        if (Math.abs(dy) < 0.03 && getY() >= floorY - 0.03 && Math.abs(v) < 0.01) v = 0.0;
        return v;
    }

    /** Starts auto-landing using either BENEATH (nearest block directly below hull) or FLAT_NEAR_DEST (nearest flat open space within 50b of destination). */
    public void startLanding(LandingMode mode) {
        if (!(level() instanceof ServerLevel sl)) return;
        if (forcedLanding || forcedLanded) return;
        this.landingMode = mode;
        this.autopilot = false;
        this.landingActive = true;

        if (mode == LandingMode.BENEATH) {
            this.landTargetX = getX();
            this.landTargetZ = getZ();
            this.landGroundY = sampleHullFootprintMaxYBelow(sl, Mth.floor(getX()), Mth.floor(getZ()), getY());
        } else {
            int cx = hasDestination ? destX : Mth.floor(getX());
            int cz = hasDestination ? destZ : Mth.floor(getZ());
            int radius = (int) Math.round(ZuckerwarsConfig.airshipLandingSearchRadius());
            BlockPos best = findNearestFlatLandingSpot(sl, cx, cz, radius);
            this.landTargetX = best.getX() + 0.5;
            this.landTargetZ = best.getZ() + 0.5;
            this.landGroundY = best.getY();
        }
    }

    /**
     * update19: Scans the full yaw-rotated hull footprint (main hull X -5..+5, Z -17.5..+17.5 plus tapered bow Z -21..-17.5)
     * for the highest solid collidable block top AT OR BELOW {@code maxScanY}.
     * Uses exact VoxelShape top Y so slabs, stairs, and full blocks are never clipped into, and ignores ceilings above maxScanY.
     */
    public double sampleRotatedHullGroundY(ServerLevel sl, double centerX, double centerZ, float yawDeg, double maxScanY, boolean includeFluids) {
        double yawRad = Math.toRadians(yawDeg);
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        int minY = sl.getMinY();
        int capY = Mth.clamp(Mth.floor(maxScanY), minY, sl.getMaxY() - 1);
        double maxTop = minY + 1.0;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();

        for (int lz = -21; lz <= 18; lz++) {
            double halfW = lz < -17 ? (AirshipDeckPhysics.bowExtensionHalfWidth(lz) + 0.5) : 5.0;
            int minX = (int) Math.floor(-halfW);
            int maxX = (int) Math.ceil(halfW);
            for (int lx = minX; lx <= maxX; lx++) {
                double rx = lx * cos - lz * sin;
                double rz = lx * sin + lz * cos;
                int wx = Mth.floor(centerX + rx);
                int wz = Mth.floor(centerZ + rz);

                int hm = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz);
                if (hm <= minY) continue;

                int startY = (hm <= capY + 1) ? (hm - 1) : capY;
                if (startY + 1.0 <= maxTop) continue; // column cannot beat current maxTop

                for (int y = startY; y >= minY; y--) {
                    if (y + 1.0 <= maxTop) break;
                    mp.set(wx, y, wz);
                    BlockState st = sl.getBlockState(mp);
                    if (st.isAir() || st.is(net.minecraft.tags.BlockTags.LEAVES)) continue;
                    VoxelShape shape = st.getCollisionShape(sl, mp);
                    if (!shape.isEmpty()) {
                        double top = y + shape.max(Direction.Axis.Y);
                        if (top <= maxScanY + 1e-4) {
                            if (top > maxTop) maxTop = top;
                            break;
                        }
                    } else if (includeFluids && !st.getFluidState().isEmpty()) {
                        double top = y + 1.0;
                        if (top <= maxScanY + 1e-4) {
                            if (top > maxTop) maxTop = top;
                            break;
                        }
                    }
                }
            }
        }
        return maxTop;
    }

    /** Scans the yaw-rotated hull footprint so the ship lands ON TOP of the highest solid block beneath it without clipping. */
    public int sampleHullFootprintMaxY(ServerLevel sl, int cx, int cz) {
        return Mth.ceil(sampleRotatedHullGroundY(sl, cx + 0.5, cz + 0.5, getYRot(), sl.getMaxY() - 1, true));
    }

    /**
     * Scans the yaw-rotated hull footprint for the highest solid ground AT OR BELOW {@code maxYLimit}, so an airship flying
     * beneath a bridge, overhang, or elevated platform descends to the ground below instead of snapping up onto it.
     */
    public int sampleHullFootprintMaxYBelow(ServerLevel sl, int cx, int cz, double maxYLimit) {
        return Mth.ceil(sampleRotatedHullGroundY(sl, cx + 0.5, cz + 0.5, getYRot(), maxYLimit, true));
    }

    /** Finds the nearest flat open landing space within radius blocks of (cx, cz). */
    public BlockPos findNearestFlatLandingSpot(ServerLevel sl, int cx, int cz, int radius) {
        int bestX = cx;
        int bestZ = cz;
        int bestY = sampleHullFootprintMaxY(sl, cx, cz);
        double bestScore = Double.MAX_VALUE;

        for (int r = 0; r <= radius; r += 4) {
            for (int dx = -r; dx <= r; dx += 4) {
                for (int dz = -r; dz <= r; dz += 4) {
                    if (r > 0 && Math.abs(dx) < r && Math.abs(dz) < r) continue;
                    if (dx * dx + dz * dz > radius * radius) continue;
                    int x = cx + dx;
                    int z = cz + dz;
                    int minH = Integer.MAX_VALUE;
                    int maxH = Integer.MIN_VALUE;
                    for (int fx = -4; fx <= 4; fx += 4) {
                        for (int fz = -14; fz <= 14; fz += 7) {
                            int h = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + fx, z + fz);
                            if (h < minH) minH = h;
                            if (h > maxH) maxH = h;
                        }
                    }
                    int variance = maxH - minH;
                    double dist = Math.hypot(dx, dz);
                    // Strongly prefer flat (variance <= 1) and close to target destination
                    double score = variance * 25.0 + dist;
                    if (score < bestScore) {
                        bestScore = score;
                        bestX = x;
                        bestZ = z;
                        bestY = maxH;
                        if (variance == 0 && dist <= 4.0) return new BlockPos(bestX, bestY, bestZ);
                    }
                }
            }
        }
        return new BlockPos(bestX, bestY, bestZ);
    }

    private boolean tickFuel(boolean moving) {
        if (!moving) return true;
        if (!ZuckerwarsConfig.airshipRequiresFuel()) return true;
        double perTick = COAL_BURN_TICKS / (ZuckerwarsConfig.airshipFuelSecondsPerCoal() * 20.0);
        if (fuelBurnLeft <= 0) {
            int bt = fuel.consumeOneFuel();
            if (bt > 0) {
                fuelBurnLeft += bt;
                fuelBurnTotal = bt;
            }
        }
        if (fuelBurnLeft <= 0) return false;
        fuelBurnCarry += perTick;
        int burn = (int) Math.floor(fuelBurnCarry);
        fuelBurnCarry -= burn;
        fuelBurnLeft = Math.max(0, fuelBurnLeft - Math.max(burn, 0));
        return true;
    }

    private void tickMountedTurrets(ServerLevel level) {
        var it = mountedTurrets.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            int idx = entry.getKey();
            Entity e = level.getEntity(entry.getValue());
            if (e == null || !e.isAlive() || e.isRemoved()) {
                it.remove();
                continue;
            }
            TurretHardpoint hp = HARDPOINTS.get(idx);
            Vec3 wp = localToWorld(hp.localPos());
            e.setPos(wp.x, wp.y, wp.z);
            e.setDeltaMovement(getHardpointWorldVelocity(idx));
            e.fallDistance = 0f;
            if (e instanceof AirshipMountableTurret mt) {
                mt.setMountedAirship(getUUID(), idx);
                mt.setAirshipRedstonePowered(hardpointRedstonePowered[idx]);
                // Keep mounted turret visually locked to its fixed outward facing!
                Vec3 outDir = getHardpointOutwardWorldDir(idx, mt.getMountYawOffsetDeg());
                float mcYaw = AirshipMountableTurret.dirToMinecraftYaw(outDir);
                e.setYRot(mcYaw);
                if (e instanceof LivingEntity le) {
                    le.yHeadRot = mcYaw;
                    le.yBodyRot = mcYaw;
                }
            }
        }
    }

    protected void tickBossBar(ServerLevel level) {
        if (bossBar == null) {
            Component title = hasCustomName() ? getCustomName() : Component.translatable("entity.zuckerwars.scu_airship_galleon");
            bossBar = new ServerBossEvent(getUUID(), title, BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
        }
        Component title = hasCustomName() ? getCustomName() : Component.translatable("entity.zuckerwars.scu_airship_galleon");
        bossBar.setName(title);
        float frac = getHealthFraction();
        bossBar.setProgress(frac);
        bossBar.setColor(frac < 0.30f ? BossEvent.BossBarColor.RED : (frac < 0.65f ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE));

        AABB deckVol = getBoundingBox().inflate(18.0, 14.0, 18.0);
        List<ServerPlayer> inside = level.getEntitiesOfClass(ServerPlayer.class, deckVol);
        for (ServerPlayer sp : inside) bossBar.addPlayer(sp);
        for (ServerPlayer tracked : new ArrayList<>(bossBar.getPlayers())) {
            if (!inside.contains(tracked)) bossBar.removePlayer(tracked);
        }
    }

    private void tickAlarmAudio(ServerLevel level) {
        if (!isAlarmActive()) {
            alarmSoundTicker = 0;
            return;
        }
        if (alarmSoundTicker % 30 == 0) {
            level.playSound(null, getX(), getY() + 8.5, getZ(), SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 2.8f, 1.35f);
            level.playSound(null, getX(), getY() + 8.5, getZ(), SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), SoundSource.BLOCKS, 2.5f, 0.7f);
        }
        alarmSoundTicker++;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (bossBar != null) bossBar.removeAllPlayers();
        if (!storageDropped && !level().isClientSide() && (reason == RemovalReason.KILLED)) {
            storageDropped = true;
            if (level() instanceof ServerLevel sl) {
                Containers.dropContents(sl, blockPosition(), repairStorage);
                Containers.dropContents(sl, blockPosition(), shipStorage);
                Containers.dropContents(sl, blockPosition(), ammoStorage);
                for (SimpleContainer c : cabinChests) Containers.dropContents(sl, blockPosition(), c);
                Containers.dropContents(sl, blockPosition(), fuel);
                Containers.dropContents(sl, blockPosition(), lodestoneSlot);
            }
        }
        super.remove(reason);
    }

    // ------------------------------------------------------------------ NBT Persistence

    private CompoundTag saveContainer(net.minecraft.world.Container c) {
        CompoundTag t = new CompoundTag();
        var ops = level().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack st = c.getItem(i);
            if (st.isEmpty()) continue;
            final int slot = i;
            try {
                ItemStack.CODEC.encodeStart(ops, st).result().ifPresent(tag -> t.put("s" + slot, tag));
            } catch (Throwable ignored) {}
        }
        return t;
    }

    private void loadContainer(net.minecraft.world.Container c, CompoundTag t) {
        var ops = level().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        for (int i = 0; i < c.getContainerSize(); i++) {
            c.setItem(i, ItemStack.EMPTY);
            var tag = t.get("s" + i);
            if (tag == null) continue;
            final int idx = i;
            try {
                ItemStack.CODEC.parse(ops, tag).result().ifPresent(st -> c.setItem(idx, st));
            } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putFloat("AirshipHealth", getAirshipHealth());
        out.putFloat("AirshipMaxHealth", getAirshipMaxHealth());
        out.putBoolean("RampDeployed", isRampDeployed());
        out.putBoolean("AlarmActive", isAlarmActive());
        out.putBoolean("AltitudeHold", isAltitudeHold());
        out.store("BlockGrid", CompoundTag.CODEC, blockGrid.saveToTag());
        CompoundTag turretsTag = new CompoundTag();
        for (var e : mountedTurrets.entrySet()) {
            turretsTag.putString("h" + e.getKey(), e.getValue().toString());
        }
        out.store("MountedTurrets", CompoundTag.CODEC, turretsTag);
        out.store("Fuel", CompoundTag.CODEC, saveContainer(fuel));
        out.store("LodestoneSlot", CompoundTag.CODEC, saveContainer(lodestoneSlot));
        out.store("RepairStorage", CompoundTag.CODEC, saveContainer(repairStorage));
        out.store("ShipStorage", CompoundTag.CODEC, saveContainer(shipStorage));
        out.store("AmmoStorage", CompoundTag.CODEC, saveContainer(ammoStorage));
        out.putDouble("RepairCredit", repairCredit);
        out.putString("JukeboxSong", getJukeboxSong());
        out.putBoolean("JukeboxPlaying", this.entityData.get(DATA_JUKE_PLAYING));
        out.putInt("JukeboxVolume", getJukeboxVolume());
        out.putDouble("VerticalRateBps", verticalRateBps);
        out.putDouble("TurnDegPer100ms", turnDegPer100ms);
        out.putBoolean("ForcedLanding", forcedLanding);
        out.putBoolean("ForcedLanded", forcedLanded);
        out.putBoolean("ApTargetAirships", apTargetAirships);
        out.putBoolean("ApOnlyZborg", apOnlyZborg);
        for (int i = 0; i < CABIN_CHEST_COUNT; i++) {
            out.store("CabinChest" + i, CompoundTag.CODEC, saveContainer(cabinChests[i]));
        }
        out.putInt("FuelBurnLeft", fuelBurnLeft);
        out.putInt("FuelBurnTotal", fuelBurnTotal);
        out.putDouble("TopSpeedSetting", topSpeedSetting);
        out.putDouble("AccelSetting", accelSetting);
        out.putBoolean("Autopilot", autopilot);
        out.putBoolean("HasDestination", hasDestination);
        out.putBoolean("DestinationArrived", destinationArrived);
        out.putInt("DestX", destX);
        out.putInt("DestZ", destZ);
        out.putDouble("AutopilotSpeed", autopilotSpeed);
        out.putDouble("AutopilotMinAgl", autopilotMinAgl);
        out.putDouble("AutopilotMaxAlt", autopilotMaxAlt);
        out.putBoolean("AutopilotTargeting", autopilotTargeting);
        out.putBoolean("ApTargetHostile", apTargetHostile);
        out.putBoolean("ApTargetZborg", apTargetZborg);
        out.putBoolean("ApTargetPlayers", apTargetPlayers);
        out.putInt("LandingMode", landingMode.ordinal());
        out.putBoolean("LandingActive", landingActive);
        out.putDouble("LandTargetX", landTargetX);
        out.putDouble("LandTargetZ", landTargetZ);
        out.putDouble("LandGroundY", landGroundY);
        for (int i = 0; i < hardpointGroupEnabled.length; i++) out.putBoolean("GroupEnabled" + i, hardpointGroupEnabled[i]);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        setJukeboxSong(in.getStringOr("JukeboxSong", ""));
        this.entityData.set(DATA_JUKE_PLAYING, in.getBooleanOr("JukeboxPlaying", false));
        setJukeboxVolume(in.getIntOr("JukeboxVolume", 100));
        this.entityData.set(DATA_JUKE_START, 0L);
        float max = in.getFloatOr("AirshipMaxHealth", (float) ZuckerwarsConfig.airshipHealth());
        entityData.set(DATA_MAX_HEALTH, max);
        setAirshipHealth(in.getFloatOr("AirshipHealth", max));
        setRampDeployed(in.getBooleanOr("RampDeployed", false));
        setAlarmActive(in.getBooleanOr("AlarmActive", false));
        setAltitudeHold(in.getBooleanOr("AltitudeHold", true));
        in.read("BlockGrid", CompoundTag.CODEC).ifPresent(blockGrid::loadFromTag);
        mountedTurrets.clear();
        in.read("MountedTurrets", CompoundTag.CODEC).ifPresent(tag -> {
            for (int i = 0; i < HARDPOINTS.size(); i++) {
                String s = tag.getStringOr("h" + i, "");
                if (!s.isEmpty()) {
                    try { mountedTurrets.put(i, UUID.fromString(s)); } catch (IllegalArgumentException ignored) {}
                }
            }
        });
        in.read("Fuel", CompoundTag.CODEC).ifPresent(t -> loadContainer(fuel, t));
        in.read("LodestoneSlot", CompoundTag.CODEC).ifPresent(t -> loadContainer(lodestoneSlot, t));
        in.read("RepairStorage", CompoundTag.CODEC).ifPresent(t -> loadContainer(repairStorage, t));
        in.read("ShipStorage", CompoundTag.CODEC).ifPresent(t -> loadContainer(shipStorage, t));
        in.read("AmmoStorage", CompoundTag.CODEC).ifPresent(t -> loadContainer(ammoStorage, t));
        repairCredit = Math.max(0.0, in.getDoubleOr("RepairCredit", 0.0));
        verticalRateBps = Mth.clamp(in.getDoubleOr("VerticalRateBps", DEF_VERTICAL_RATE_BPS), 1.0, 10.0);
        turnDegPer100ms = in.getDoubleOr("TurnDegPer100ms", -1.0);
        forcedLanding = in.getBooleanOr("ForcedLanding", false);
        forcedLanded = in.getBooleanOr("ForcedLanded", false);
        apTargetAirships = in.getBooleanOr("ApTargetAirships", false);
        apOnlyZborg = in.getBooleanOr("ApOnlyZborg", false);
        for (int i = 0; i < CABIN_CHEST_COUNT; i++) {
            final int ci = i;
            in.read("CabinChest" + i, CompoundTag.CODEC).ifPresent(t -> loadContainer(cabinChests[ci], t));
        }
        fuelBurnLeft = in.getIntOr("FuelBurnLeft", 0);
        fuelBurnTotal = in.getIntOr("FuelBurnTotal", 0);
        topSpeedSetting = in.getDoubleOr("TopSpeedSetting", -1.0);
        accelSetting = in.getDoubleOr("AccelSetting", -1.0);
        autopilot = in.getBooleanOr("Autopilot", false);
        hasDestination = in.getBooleanOr("HasDestination", false);
        destinationArrived = in.getBooleanOr("DestinationArrived", false);
        destX = in.getIntOr("DestX", 0);
        destZ = in.getIntOr("DestZ", 0);
        autopilotSpeed = in.getDoubleOr("AutopilotSpeed", -1.0);
        autopilotMinAgl = in.getDoubleOr("AutopilotMinAgl", -1.0);
        autopilotMaxAlt = in.getDoubleOr("AutopilotMaxAlt", -1.0);
        autopilotTargeting = in.getBooleanOr("AutopilotTargeting", ZuckerwarsConfig.airshipAutopilotTargetingDefault());
        apTargetHostile = in.getBooleanOr("ApTargetHostile", ZuckerwarsConfig.airshipAutopilotTargetHostileDefault());
        apTargetZborg = in.getBooleanOr("ApTargetZborg", ZuckerwarsConfig.airshipAutopilotTargetZborgDefault());
        apTargetPlayers = in.getBooleanOr("ApTargetPlayers", ZuckerwarsConfig.airshipAutopilotTargetPlayersDefault());
        int lm = in.getIntOr("LandingMode", 0);
        landingMode = lm == 1 ? LandingMode.FLAT_NEAR_DEST : LandingMode.BENEATH;
        landingActive = in.getBooleanOr("LandingActive", false);
        landTargetX = in.getDoubleOr("LandTargetX", 0.0);
        landTargetZ = in.getDoubleOr("LandTargetZ", 0.0);
        landGroundY = in.getDoubleOr("LandGroundY", 64.0);
        for (int i = 0; i < hardpointGroupEnabled.length; i++) hardpointGroupEnabled[i] = in.getBooleanOr("GroupEnabled" + i, true);
    }

    // ------------------------------------------------------------------ Navigation & Control Getters/Setters

    public AirshipFuelContainer getFuel() { return fuel; }

    public int redstoneTerminalMask() {
        int m = 0;
        var ts = AirshipRedstoneBridge.Terminal.values();
        for (int i = 0; i < ts.length; i++) if (redstoneBridge.isPowered(ts[i])) m |= 1 << i;
        return m;
    }

    public void manualSalvo() {
        if (level() instanceof ServerLevel sl) applyTerminalToTurrets(sl, AirshipRedstoneBridge.Terminal.TURRET_FIRE_ALL, true);
    }

    public boolean isGroupEnabled(HardpointGroup g) { return hardpointGroupEnabled[g.ordinal()]; }

    public void toggleHardpointGroup(HardpointGroup g) {
        hardpointGroupEnabled[g.ordinal()] = !hardpointGroupEnabled[g.ordinal()];
        refreshHardpointRedstonePower(virtualLevel);
    }

    public double getTopSpeedSetting() { return topSpeedSetting > 0 ? topSpeedSetting : ZuckerwarsConfig.airshipForwardSpeedBps(); }
    public void setTopSpeedSetting(double bps) { topSpeedSetting = Mth.clamp(bps, 1.0, 120.0); }
    public double getAccelSetting() { return accelSetting > 0 ? accelSetting : ZuckerwarsConfig.airshipForwardAccelSeconds(); }
    public void setAccelSetting(double s) { accelSetting = Mth.clamp(s, 0.5, 60.0); }

    public boolean isAutopilot() { return autopilot; }
    /** t55u: Enabling autopilot automatically closes the side ramp and cancels landing. */
    public void setAutopilot(boolean on) {
        if (on && (forcedLanding || forcedLanded)) return;
        this.autopilot = on;
        if (on) {
            this.landingActive = false;
            setRampDeployed(false);
        }
    }

    public boolean hasDestination() { return hasDestination; }
    public int getDestX() { return destX; }
    public int getDestZ() { return destZ; }
    public void setDestination(int x, int z) {
        this.destX = x;
        this.destZ = z;
        this.hasDestination = true;
        this.destinationArrived = false;
        this.autopilotAligning = false;
    }

    public double getAutopilotSpeed() { return autopilotSpeed > 0 ? autopilotSpeed : ZuckerwarsConfig.airshipAutopilotSpeedBps(); }
    public void setAutopilotSpeed(double bps) { autopilotSpeed = Mth.clamp(bps, 0.5, 120.0); }

    public double getAutopilotMinAgl() { return autopilotMinAgl > 0 ? autopilotMinAgl : ZuckerwarsConfig.airshipAutopilotHeight(); }
    public void setAutopilotMinAgl(double agl) { autopilotMinAgl = Mth.clamp(agl, 2.0, 200.0); }

    public double getAutopilotMaxAlt() { return autopilotMaxAlt > 0 ? autopilotMaxAlt : ZuckerwarsConfig.airshipAutopilotMaxAltitude(); }
    public void setAutopilotMaxAlt(double alt) { autopilotMaxAlt = Mth.clamp(alt, 32.0, 320.0); }

    public LandingMode getLandingMode() { return landingMode; }
    public void setLandingMode(LandingMode mode) { this.landingMode = mode; }
    public void toggleLandingMode() { this.landingMode = this.landingMode == LandingMode.BENEATH ? LandingMode.FLAT_NEAR_DEST : LandingMode.BENEATH; }
    public boolean isLandingActive() { return landingActive; }

    public void applyManualButtons(boolean fwd, boolean back, boolean left, boolean right, boolean up, boolean down) {
        this.btnFwd = fwd;
        this.btnBack = back;
        this.btnLeft = left;
        this.btnRight = right;
        this.btnUp = up;
        this.btnDown = down;
        this.manualBtnAge = 0;
        if (fwd || back || left || right || up || down) {
            this.landingActive = false;
        }
    }

    public boolean isAutopilotTargeting() { return autopilotTargeting; }
    public void setAutopilotTargeting(boolean on) { autopilotTargeting = on; }
    public boolean isApTargetHostile() { return apTargetHostile; }
    public void setApTargetHostile(boolean on) { apTargetHostile = on; }
    public boolean isApTargetZborg() { return apTargetZborg; }
    public void setApTargetZborg(boolean on) { apTargetZborg = on; }
    public boolean isApTargetPlayers() { return apTargetPlayers; }
    public void setApTargetPlayers(boolean on) { apTargetPlayers = on; }

    public int getFuelBurnLeft() { return fuelBurnLeft; }
    public int getFuelBurnTotal() { return fuelBurnTotal; }
    public long getFuelEnergy() { return fuelBurnLeft + fuel.storedBurnTicks(); }
    public static long getFuelEnergyCapacity() { return (long) FUEL_SLOTS * 64L * COAL_BURN_TICKS; }
    public boolean isControlled() { return isManualButtonActive(); }
    public void setGroupEnabled(HardpointGroup g, boolean v) {
        hardpointGroupEnabled[g.ordinal()] = v;
        refreshHardpointRedstonePower(virtualLevel);
    }

    public boolean isAutopilotTarget(Entity candidate) {
        if (candidate == null || !candidate.isAlive() || candidate == this) return false;
        // t61u: Target Other Airships - other SCU Airship entities only (disabled by Only Zuckerborg-Affiliated)
        if (candidate instanceof AirshipEntity) return apTargetAirships && !apOnlyZborg;
        if (!(candidate instanceof LivingEntity le)) return false;
        if (candidate instanceof PortableSentryTurret || candidate instanceof HighVoltageSentryTurret || candidate instanceof AiSentryCannon) return false;
        boolean zborg = com.noctra.zuckerwars.simulation.ZborgFaction.affiliated(le);
        // t61u: Only Zuckerborg-Affiliated Entities overrides the other category toggles
        if (apOnlyZborg) return zborg && !(candidate instanceof Player);
        if (candidate instanceof Player p) {
            return apTargetPlayers && !p.isCreative() && !p.isSpectator() && !isPlayerOnBoard(p);
        }
        if (zborg) return apTargetZborg;
        return apTargetHostile && candidate instanceof net.minecraft.world.entity.monster.Enemy;
    }

    public @Nullable Boolean autopilotTargetFilter(Entity candidate) {
        if (!autopilot) return null;
        if (!autopilotTargeting) return Boolean.FALSE;
        return isAutopilotTarget(candidate);
    }

    /** True when this ship's autopilot targeting allows mounted turrets to engage other airships. */
    public boolean wantsOtherAirshipTargets() {
        return autopilot && autopilotTargeting && apTargetAirships && !apOnlyZborg && !forcedLanding && !forcedLanded;
    }

    public @Nullable AirshipEntity findOtherAirshipTargetForTurret(ServerLevel sl, Vec3 from, double range) {
        if (!wantsOtherAirshipTargets()) return null;
        AirshipEntity best = null;
        double bd = range * range;
        for (AirshipEntity o : sl.getEntitiesOfClass(AirshipEntity.class, new net.minecraft.world.phys.AABB(from, from).inflate(range), o -> o != this && o.isAlive())) {
            double d = o.position().distanceToSqr(from);
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }

    /** t61u: automatic repair - converts repair materials as soon as a full 10% repair unit is available. */
    public void autoRepairTick() {
        if (getAirshipHealth() >= getAirshipMaxHealth() - 0.01f) return;
        if (availableRepairUnits() >= 1.0 - 1e-6) repairFromStorage();
    }

    /** t61u: forced emergency descent at 5 blocks/second straight down until the hull rests on the ground. */
    private void tickForcedLanding() {
        horizHeld = false;
        autopilot = false;
        landingActive = false;
        btnFwd = btnBack = btnLeft = btnRight = btnUp = btnDown = false;
        if (forcedLanded || !(level() instanceof ServerLevel sl)) {
            flightVelocity = Vec3.ZERO;
            setDeltaMovement(Vec3.ZERO);
            movingThisTick = false;
            entityData.set(DATA_THROTTLE, 0f);
            entityData.set(DATA_YAW_VEL, 0f);
            entityData.set(DATA_VERT_VEL, 0f);
            return;
        }
        double groundY = sampleRotatedHullGroundY(sl, getX(), getZ(), getYRot(), getY() + AirshipDeckPhysics.UPPER_DECK_Y + 0.5, true);
        double step = 5.0 / 20.0;
        double ny = getY() - step;
        if (getY() <= groundY + 0.01 || ny <= groundY) {
            setPos(getX(), groundY, getZ());
            flightVelocity = Vec3.ZERO;
            yawVelocityDeg = 0f;
            forcedLanding = false;
            forcedLanded = true;
            setRampDeployed(true);
            sl.playSound(null, getX(), getY() + 4.0, getZ(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0f, 0.7f);
            setDeltaMovement(Vec3.ZERO);
        } else {
            flightVelocity = new Vec3(0.0, -step, 0.0);
            setPos(getX(), ny, getZ());
            setDeltaMovement(0.0, -step, 0.0);
        }
        movingThisTick = false;
        entityData.set(DATA_THROTTLE, 0f);
        entityData.set(DATA_YAW_VEL, 0f);
        entityData.set(DATA_VERT_VEL, (float) flightVelocity.y);
    }

    /**
     * t61u Misc tab "Remove Airship": drops the airship item, every stored item (fuel, repair, ship inventory,
     * ammunition, lodestone slot, captain's cabin chests), and all mounted turrets/cannons with their ammo as item
     * entities at the ship, moves players on board to safe ground, then removes the ship and its parts.
     */
    public void removeAirshipAndDropAll(ServerLevel sl) {
        if (!allowsPlayerInventoryAccess()) return;
        if (storageDropped) return;
        storageDropped = true;
        BlockPos at = blockPosition();
        java.util.List<ItemStack> drops = new java.util.ArrayList<>();
        drops.add(new ItemStack(ModItems.SCU_AIRSHIP_GALLEON.get()));
        for (net.minecraft.world.Container c : new net.minecraft.world.Container[] { fuel, repairStorage, shipStorage, ammoStorage, lodestoneSlot }) {
            for (int i = 0; i < c.getContainerSize(); i++) {
                if (!c.getItem(i).isEmpty()) drops.add(c.getItem(i).copy());
                c.setItem(i, ItemStack.EMPTY);
            }
        }
        for (SimpleContainer c : cabinChests) {
            if (c == null) continue;
            for (int i = 0; i < c.getContainerSize(); i++) {
                if (!c.getItem(i).isEmpty()) drops.add(c.getItem(i).copy());
                c.setItem(i, ItemStack.EMPTY);
            }
        }
        for (UUID id : new java.util.ArrayList<>(mountedTurrets.values())) {
            Entity t = sl.getEntity(id);
            if (t instanceof PortableSentryTurret pt) pt.removeFromAirshipDropInPlace(sl);
            else if (t instanceof HighVoltageSentryTurret hv) hv.removeFromAirshipDropInPlace(sl);
            else if (t instanceof AiSentryCannon cn) cn.removeFromAirshipDropInPlace(sl);
            else if (t != null) t.discard();
        }
        mountedTurrets.clear();
        double dx = getX(), dy = getY() + 2.0, dz = getZ();
        for (ItemStack st : drops) {
            net.minecraft.world.entity.item.ItemEntity ie = new net.minecraft.world.entity.item.ItemEntity(sl, dx, dy, dz, st);
            ie.setDeltaMovement(Vec3.ZERO);
            ie.setDefaultPickUpDelay();
            sl.addFreshEntity(ie);
        }
        // Players on board: close menus and put them safely on the ground under their position
        for (ServerPlayer sp : sl.players()) {
            if (sp.containerMenu instanceof AirshipNavMenu nm && nm.shipId == getId()) sp.closeContainer();
            if (!isPlayerOnBoard(sp)) continue;
            int gy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(sp.getX()), Mth.floor(sp.getZ()));
            double safeY = Math.min(sp.getY(), Math.max(gy, sl.getMinY() + 1));
            if (sp.getY() > gy) safeY = gy;
            sp.teleportTo(sl, sp.getX(), safeY, sp.getZ(), java.util.Set.of(), sp.getYRot(), sp.getXRot(), false);
            sp.fallDistance = 0.0f;
            sp.setDeltaMovement(Vec3.ZERO);
            AirshipDeckPhysics.resetAboveGroundTicks(sp);
        }
        sl.playSound(null, dx, dy, dz, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.5f, 0.8f);
        discard();
    }

    private void autopilotTargetingTick(ServerLevel sl) {
        if (!autopilotTargeting) return;
        Entity target = findAutopilotTarget(sl);
        if (target == null) return;
        for (TurretHardpoint hp : HARDPOINTS) {
            if (!isGroupEnabled(hp.group())) continue;
            UUID id = mountedTurrets.get(hp.index());
            if (id != null && sl.getEntity(id) instanceof AirshipMountableTurret t) {
                Vec3 outDir = getHardpointOutwardWorldDir(hp.index(), t.getMountYawOffsetDeg());
                t.triggerAirshipSalvo(outDir);
            }
        }
    }

    /** Sends a 64x64 top-down local terrain map centered on the ship (+-1280 blocks), sampling unloaded terrain asynchronously via generator + biome cache. */
    public void sendNavMapTo(ServerPlayer sp) {
        AirshipNavMapSampler.sendMap(this, sp);
    }

    public boolean canPlayerOperateNav(ServerPlayer sp) {
        return isPlayerOnBoard(sp) || sp.distanceToSqr(localToWorld(HELM_LOCAL_POS)) <= 12.0 * 12.0;
    }

    public void openNavMenu(ServerPlayer sp) {
        if (!allowsPlayerInventoryAccess()) return;
        sp.openMenu(new SimpleMenuProvider(
            (id, inv, p) -> new AirshipNavMenu(id, inv, this),
            Component.literal("SCU Airship Navigation")), buf -> buf.writeInt(getId()));
        sendNavMapTo(sp);
    }

    public void openControlMenu(ServerPlayer sp) {
        if (!allowsPlayerInventoryAccess()) return;
        sp.openMenu(new SimpleMenuProvider(
            (id, inv, p) -> new AirshipMenu(id, inv, this),
            Component.translatable("entity.zuckerwars.scu_airship_galleon")), buf -> buf.writeInt(getId()));
    }

    public static @Nullable AirshipEntity findShipForMenu(ServerPlayer sp) {
        double range = ZuckerwarsConfig.airshipMenuRange();
        AABB box = sp.getBoundingBox().inflate(36.0);
        for (AirshipEntity ship : sp.level().getEntitiesOfClass(AirshipEntity.class, box)) {
            if (!ship.allowsPlayerInventoryAccess() || !ship.isPlayerOnBoard(sp)) continue;
            if (sp.distanceToSqr(ship.localToWorld(HELM_LOCAL_POS)) > range * range) continue;
            return ship;
        }
        return null;
    }

    public boolean isPlayerOnBoard(Player p) {
        Vec3 l = worldToLocal(p.position());
        if (Math.abs(l.x) <= 4.6 && Math.abs(l.z) <= 17.8 && l.y >= 1.0 && l.y <= 12.0) return true;
        // t58u: pointed upper bow extension
        if (l.z < -17.8 && l.z >= -21.3 && Math.abs(l.x) <= 4.0 && l.y >= 6.5 && l.y <= 12.0) return true;
        return isRampDeployed() && AirshipDeckPhysics.isInRampFootprint(l.x, l.z) && l.y >= -0.5 && l.y <= 9.5;
    }

    // ------------------------------------------------------------------ GeckoLib 5 Animations

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>("movement", 4, test -> {
            float vy = getVerticalVelocity();
            float yv = getYawVelocity();
            float th = getThrottle();
            if (vy > 0.05f) return test.setAndContinue(ANIM_UP);
            if (vy < -0.05f) return test.setAndContinue(ANIM_DOWN);
            if (yv < -0.25f) return test.setAndContinue(ANIM_LEFT);
            if (yv > 0.25f) return test.setAndContinue(ANIM_RIGHT);
            if (Math.abs(th) > 0.08f) return test.setAndContinue(ANIM_FWD);
            return test.setAndContinue(ANIM_IDLE);
        }));
        controllers.add(new AnimationController<>("damage", 6, test -> {
            int tier = getDamageTier();
            if (tier >= 3) return test.setAndContinue(ANIM_DMG_CRIT);
            if (tier >= 1) return test.setAndContinue(ANIM_DMG_LOW);
            return PlayState.STOP;
        }));
        controllers.add(new AnimationController<>("hit", 0, test -> PlayState.STOP)
            .triggerableAnim("hit_shake", ANIM_HIT_SHAKE));
        controllers.add(new AnimationController<>("ramp", 4, test -> {
            if (isRampDeployed()) return test.setAndContinue(ANIM_RAMP_LOWER);
            return test.setAndContinue(ANIM_RAMP_CLOSED);
        }).triggerableAnim("ramp_raise", ANIM_RAMP_RAISE));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
