package com.noctra.zuckerwars.entity.airship;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * Multi-part hitbox sub-entity for SCU Airship: Galleon.
 * Covers hull, upper deck, bow, stern, the dedicated Helm / Steering Wheel (opens Navigation Map),
 * and the Captain's Cabin storage chests. Balloon is never part of the hitbox.
 */
public class AirshipPartEntity extends PartEntity<AirshipEntity> {
    public enum Role { HULL, UPPER_DECK, BOW, STERN, BALLOON, HELM, CABIN_CHEST }

    public final String partName;
    public final Role role;
    public final double localX;
    public final double localY;
    public final double localZ;
    public final int chestIndex;
    private final EntityDimensions size;

    public AirshipPartEntity(AirshipEntity parent, String partName, Role role,
                             double localX, double localY, double localZ, float width, float height) {
        this(parent, partName, role, localX, localY, localZ, width, height, -1);
    }

    public AirshipPartEntity(AirshipEntity parent, String partName, Role role,
                             double localX, double localY, double localZ, float width, float height, int chestIndex) {
        super(parent);
        this.partName = partName;
        this.role = role;
        this.localX = localX;
        this.localY = localY;
        this.localZ = localZ;
        this.chestIndex = chestIndex;
        this.size = EntityDimensions.scalable(width, height);
        this.refreshDimensions();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}

    /** Balloon is never part of the hitbox. */
    @Override
    public boolean isPickable() {
        return role != Role.BALLOON;
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return this.getParent().fireImmune();
    }

    @Override
    public boolean displayFireAnimation() {
        return !fireImmune() && super.displayFireAnimation();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (AirshipEntity.isImmuneDamageSource(source) || this.isInvulnerableToBase(source)) return false;
        if (this.getParent().isZuckerborgAirship() && ZuckerborgAirshipEntity.isZbImmuneDamageSource(source)) return false;
        return this.getParent().hurtFromPart(level, this, source, amount);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, net.minecraft.world.phys.Vec3 location) {
        return this.getParent().interactFromPart(this, player, hand);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || this.getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
