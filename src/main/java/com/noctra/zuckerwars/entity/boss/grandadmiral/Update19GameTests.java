package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipDeckPhysics;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipPartEntity;
import com.noctra.zuckerwars.item.ChromaticArmor;
import com.noctra.zuckerwars.item.ChromaticArmorItem;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;

/** Update 19 GameTests: Rocket Boots A/D strafe, Helmet 2x swim, Airship landing/top-deck clamp, immunities, defaults, ramp collision. */
final class Update19GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u19_boots_strafe_ad", () -> Update19GameTests::bootsStrafe);
        AdmiralGameTests.TEST_FUNCTIONS.register("u19_helmet_swim_speed", () -> Update19GameTests::helmetSwim);
        AdmiralGameTests.TEST_FUNCTIONS.register("u19_airship_landing_no_clip", () -> Update19GameTests::airshipLanding);
        AdmiralGameTests.TEST_FUNCTIONS.register("u19_airship_top_deck_floor_clamp", () -> Update19GameTests::airshipTopDeckClamp);
        AdmiralGameTests.TEST_FUNCTIONS.register("u19_airship_immunities", () -> Update19GameTests::airshipImmunities);
        AdmiralGameTests.TEST_FUNCTIONS.register("u19_airship_speed_defaults", () -> Update19GameTests::airshipSpeedDefaults);
        AdmiralGameTests.TEST_FUNCTIONS.register("u19_airship_ramp_walk", () -> Update19GameTests::airshipRampWalk);
    }

    static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = (ServerPlayer) h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        return p;
    }

    static void remove(ServerLevel sl, ServerPlayer p) {
        sl.getServer().getPlayerList().remove(p);
        p.discard();
    }

    static AirshipEntity ship(GameTestHelper h, double y, float yaw) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        AirshipEntity s = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        s.snapTo(p.getX() + 0.5, y, p.getZ() + 0.5, yaw, 0f);
        sl.addFreshEntity(s);
        s.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 64));
        return s;
    }

    /** Verifies A moves left and D moves right at 0, 90, 180, 270 deg player yaw. */
    static void bootsStrafe(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ServerPlayer p = player(h);
        try {
            BlockPos bp = h.absolutePos(new BlockPos(2, 2, 2));
            p.setPos(bp.getX() + 0.5, bp.getY() + 40.0, bp.getZ() + 0.5);
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get()));
            ChromaticArmor.onInput(p, 128); // enable flight
            h.assertTrue(ChromaticArmor.state(p).flying, "flight toggled on");

            // Expected LEFT unit vectors for yaws 0 (+Z fwd -> +X left), 90 (-X fwd -> +Z left), 180 (-Z fwd -> -X left), 270 (+X fwd -> -Z left)
            float[] yaws = { 0f, 90f, 180f, 270f };
            double[][] expectedLeft = { { 1, 0 }, { 0, 1 }, { -1, 0 }, { 0, -1 } };
            for (int i = 0; i < yaws.length; i++) {
                p.setYRot(yaws[i]);
                p.setXRot(0f);
                p.setDeltaMovement(Vec3.ZERO);
                ChromaticArmor.onInput(p, 4); // A = left
                for (int t = 0; t < 6; t++) ChromaticArmor.tick(p);
                Vec3 vLeft = p.getDeltaMovement();
                double dotL = vLeft.x * expectedLeft[i][0] + vLeft.z * expectedLeft[i][1];
                h.assertTrue(dotL > 0.25, "yaw " + yaws[i] + " A key moves LEFT, dot=" + dotL + " v=" + vLeft);

                p.setDeltaMovement(Vec3.ZERO);
                ChromaticArmor.onInput(p, 8); // D = right
                for (int t = 0; t < 6; t++) ChromaticArmor.tick(p);
                Vec3 vRight = p.getDeltaMovement();
                double dotR = vRight.x * (-expectedLeft[i][0]) + vRight.z * (-expectedLeft[i][1]);
                h.assertTrue(dotR > 0.25, "yaw " + yaws[i] + " D key moves RIGHT, dot=" + dotR + " v=" + vRight);
            }
        } finally {
            remove(sl, p);
        }
        h.succeed();
    }

    /** Verifies Chromatic Aberration Helmet swim speed default is 2x and migrates untouched 5.0 -> 2.0. */
    static void helmetSwim(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ServerPlayer p = player(h);
        try {
            h.assertTrue(Math.abs(ZuckerwarsConfig.chromaticSwimMultiplier() - 2.0) < 1e-6,
                "default helmet swim multiplier 2.0, got " + ZuckerwarsConfig.chromaticSwimMultiplier());
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.CHROMATIC_ABERRATION_HELMET.get()));
            p.setSwimming(true);
            ChromaticArmor.tick(p);
            AttributeInstance mv = p.getAttribute(Attributes.MOVEMENT_SPEED);
            AttributeModifier mod = mv != null ? mv.getModifier(ChromaticArmor.SWIM_ID) : null;
            h.assertTrue(mod != null && Math.abs(mod.amount() - 1.0) < 1e-6,
                "2x swim speed adds +1.0 ADD_MULTIPLIED_TOTAL modifier, got " + (mod == null ? "null" : mod.amount()));
            p.setSwimming(false);
            ChromaticArmor.tick(p);
            h.assertTrue(mv.getModifier(ChromaticArmor.SWIM_ID) == null, "modifier cleared when not swimming");

            // Config migration 5.0 -> 2.0, preserving custom values
            double oldSwim = ZuckerwarsConfig.CA_SWIM.get();
            int oldVer = ZuckerwarsConfig.VERSION.get();
            try {
                ZuckerwarsConfig.VERSION.set(21);
                ZuckerwarsConfig.CA_SWIM.set(5.0);
                ZuckerwarsConfig.migrateForTest();
                h.assertTrue(Math.abs(ZuckerwarsConfig.CA_SWIM.get() - 2.0) < 1e-6 && ZuckerwarsConfig.VERSION.get() == ZuckerwarsConfig.CONFIG_VERSION,
                    "untouched 5.0 migrates to 2.0");
                ZuckerwarsConfig.VERSION.set(21);
                ZuckerwarsConfig.CA_SWIM.set(3.5);
                ZuckerwarsConfig.migrateForTest();
                h.assertTrue(Math.abs(ZuckerwarsConfig.CA_SWIM.get() - 3.5) < 1e-6, "custom swim speed preserved");
            } finally {
                ZuckerwarsConfig.CA_SWIM.set(oldSwim);
                ZuckerwarsConfig.VERSION.set(oldVer);
            }
            // Verify all 4 Chromatic Aberration armor pieces have non-empty hover tooltips & lang keys, and helmet says 2x (not 5x)
            var lang = net.minecraft.locale.Language.getInstance();
            ChromaticArmorItem[] pieces = {
                (ChromaticArmorItem) ModItems.CHROMATIC_ABERRATION_HELMET.get(),
                (ChromaticArmorItem) ModItems.CHROMATIC_ABERRATION_CHESTPLATE.get(),
                (ChromaticArmorItem) ModItems.CHROMATIC_ABERRATION_LEGGINGS.get(),
                (ChromaticArmorItem) ModItems.CHROMATIC_ABERRATION_ROCKET_BOOTS.get()
            };
            for (ChromaticArmorItem piece : pieces) {
                String key = piece.tooltipKey();
                h.assertTrue(lang.has(key), "lang key present: " + key);
                String text = lang.getOrDefault(key);
                h.assertTrue(text != null && !text.isBlank() && !text.equals(key), "non-empty tooltip for " + key + ": " + text);
                java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
                piece.appendHoverText(new ItemStack(piece), net.minecraft.world.item.Item.TooltipContext.EMPTY,
                    net.minecraft.world.item.component.TooltipDisplay.DEFAULT, lines::add, net.minecraft.world.item.TooltipFlag.NORMAL);
                h.assertTrue(!lines.isEmpty() && !lines.get(0).getString().isBlank(), "appendHoverText emitted tooltip for " + key);
            }
            String helmText = lang.getOrDefault(((ChromaticArmorItem) ModItems.CHROMATIC_ABERRATION_HELMET.get()).tooltipKey());
            h.assertTrue(helmText.contains("2x") && !helmText.contains("5x"), "helmet tooltip says 2x not 5x: " + helmText);
        } finally {
            remove(sl, p);
        }
        h.succeed();
    }

    /** Verifies landing on uneven terrain with rotated ship stops cleanly ON TOP of the highest solid block with zero clipping. */
    static void airshipLanding(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        int baseY = Math.max(origin.getY() + 10, 80);
        // Build a flat stone pad and a raised 3-block pillar under the bow when yaw=90 deg (bow points +X: local -Z -> +X)
        BlockPos pillar = new BlockPos(origin.getX() + 14, baseY + 3, origin.getZ());
        java.util.List<BlockPos> placed = new java.util.ArrayList<>();
        try {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos bp = new BlockPos(origin.getX() + dx, baseY, origin.getZ() + dz);
                    sl.setBlockAndUpdate(bp, Blocks.STONE.defaultBlockState());
                    placed.add(bp);
                }
            }
            for (int y = baseY; y <= baseY + 3; y++) {
                BlockPos bp = new BlockPos(pillar.getX(), y, pillar.getZ());
                sl.setBlockAndUpdate(bp, Blocks.STONE.defaultBlockState());
                placed.add(bp);
            }

            AirshipEntity s = ship(h, baseY + 18.0, 90f);
            try {
                s.startLanding(AirshipEntity.LandingMode.BENEATH);
                for (int t = 0; t < 260 && s.isLandingActive(); t++) {
                    s.tick();
                }
                h.assertTrue(!s.isLandingActive(), "landing completed");
                h.assertTrue(s.isRampDeployed(), "ramp auto-deployed on landing");
                double expectedTop = baseY + 4.0; // top of stone block at baseY+3
                h.assertTrue(s.getY() >= expectedTop - 0.01,
                    "rotated hull landed ON TOP of raised bow pillar without clipping: shipY=" + s.getY() + " expected>=" + expectedTop);
            } finally {
                s.discard();
            }
        } finally {
            for (BlockPos bp : placed) sl.setBlockAndUpdate(bp, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    /** Verifies top deck never passes through or clips below a solid block beneath the ship, and roofs above don't pull it up. */
    static void airshipTopDeckClamp(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        int floorY = Math.max(origin.getY() + 10, 80);
        BlockPos solidBelow = new BlockPos(origin.getX(), floorY + 5, origin.getZ());
        BlockPos roofAbove = new BlockPos(origin.getX(), floorY + 25, origin.getZ());
        try {
            sl.setBlockAndUpdate(solidBelow, Blocks.STONE.defaultBlockState());
            sl.setBlockAndUpdate(roofAbove, Blocks.STONE.defaultBlockState());

            // Spawn ship with hull above floorY and top deck above solidBelow (top = floorY + 6)
            AirshipEntity s = ship(h, floorY + 2.0, 0f);
            try {
                double startY = s.getY();
                for (int t = 0; t < 60; t++) {
                    s.applyManualButtons(false, false, false, false, false, true); // hold Down
                    s.tick();
                    double topDeckY = s.getY() + AirshipDeckPhysics.UPPER_DECK_Y;
                    h.assertTrue(topDeckY >= (solidBelow.getY() + 1.0) - 1e-4,
                        "top deck never clips below solid block: topDeckY=" + topDeckY + " blockTop=" + (solidBelow.getY() + 1.0));
                    h.assertTrue(s.getY() <= startY + 0.05,
                        "roof far above must not pull airship upward: shipY=" + s.getY() + " startY=" + startY);
                }
            } finally {
                s.discard();
            }
        } finally {
            sl.setBlockAndUpdate(solidBelow, Blocks.AIR.defaultBlockState());
            sl.setBlockAndUpdate(roofAbove, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    /** Verifies SCU Airship Galleon and its parts are immune to suffocation (IN_WALL) and poison damage. */
    static void airshipImmunities(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity s = ship(h, 110.0, 0f);
        try {
            float hp0 = s.getAirshipHealth();
            DamageSource inWall = sl.damageSources().inWall();
            var dtReg = sl.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
            DamageSource poison = new DamageSource(dtReg.getOrThrow(NeoForgeMod.POISON_DAMAGE));

            h.assertTrue(!s.isInWall(), "airship isInWall is false");
            h.assertTrue(AirshipEntity.isImmuneDamageSource(inWall), "airship immune to IN_WALL");
            h.assertTrue(AirshipEntity.isImmuneDamageSource(poison), "airship immune to POISON");
            h.assertTrue(!s.hurtServer(sl, inWall, 50f), "IN_WALL deals no damage to main entity");
            h.assertTrue(!s.hurtServer(sl, poison, 50f), "POISON deals no damage to main entity");
            h.assertTrue(Math.abs(s.getAirshipHealth() - hp0) < 1e-4, "health unchanged after main entity immune hits");

            AirshipPartEntity hullPart = null;
            for (var p : s.getParts()) {
                if (p instanceof AirshipPartEntity ap && ap.role == AirshipPartEntity.Role.HULL) { hullPart = ap; break; }
            }
            h.assertTrue(hullPart != null, "found hull part");
            h.assertTrue(!hullPart.isInWall(), "part isInWall is false");
            h.assertTrue(!hullPart.hurtServer(sl, inWall, 50f), "IN_WALL deals no damage to part entity");
            h.assertTrue(!hullPart.hurtServer(sl, poison, 50f), "POISON deals no damage to part entity");
            h.assertTrue(Math.abs(s.getAirshipHealth() - hp0) < 1e-4, "health unchanged after part immune hits");

            // Normal damage still works
            DamageSource generic = new DamageSource(dtReg.getOrThrow(DamageTypes.GENERIC));
            h.assertTrue(s.hurtServer(sl, generic, 10f) && s.getAirshipHealth() < hp0, "normal damage still applies");
        } finally {
            s.discard();
        }
        h.succeed();
    }

    /** Verifies 3.0 b/s vertical ascent/descent default, 4.0 b/s AP speed default, and CONFIG_VERSION 22 migration. */
    static void airshipSpeedDefaults(GameTestHelper h) {
        AirshipEntity s = ship(h, 110.0, 0f);
        try {
            h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION == 24, "CONFIG_VERSION is 24");
            h.assertTrue(Math.abs(AirshipEntity.DEF_VERTICAL_RATE_BPS - 3.0) < 1e-6, "DEF_VERTICAL_RATE_BPS is 3.0");
            h.assertTrue(Math.abs(s.getVerticalRateBps() - 3.0) < 1e-6, "new ship vertical rate is 3.0 b/s");
            h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_AIRSHIP_AUTOPILOT_SPEED - 4.0) < 1e-6, "DEF_AIRSHIP_AUTOPILOT_SPEED is 4.0");
            h.assertTrue(Math.abs(s.getAutopilotSpeed() - 4.0) < 1e-6, "new ship AP speed is 4.0 b/s");
            h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_AIRSHIP_AP_SMOOTH_VSPEED - 3.0) < 1e-6, "DEF_AIRSHIP_AP_SMOOTH_VSPEED is 3.0");

            double oldAp = ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.get();
            double oldVs = ZuckerwarsConfig.AIRSHIP_AP_SMOOTH_VSPEED.get();
            int oldVer = ZuckerwarsConfig.VERSION.get();
            try {
                ZuckerwarsConfig.VERSION.set(21);
                ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.set(5.0);
                ZuckerwarsConfig.AIRSHIP_AP_SMOOTH_VSPEED.set(4.0);
                ZuckerwarsConfig.migrateForTest();
                h.assertTrue(Math.abs(ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.get() - 4.0) < 1e-6, "AP speed 5.0 migrated to 4.0");
                h.assertTrue(Math.abs(ZuckerwarsConfig.AIRSHIP_AP_SMOOTH_VSPEED.get() - 3.0) < 1e-6, "AP smooth vspeed 4.0 migrated to 3.0");
                h.assertTrue(ZuckerwarsConfig.VERSION.get() == ZuckerwarsConfig.CONFIG_VERSION, "version bumped to CONFIG_VERSION");

                ZuckerwarsConfig.VERSION.set(21);
                ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.set(8.5);
                ZuckerwarsConfig.AIRSHIP_AP_SMOOTH_VSPEED.set(6.0);
                ZuckerwarsConfig.migrateForTest();
                h.assertTrue(Math.abs(ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.get() - 8.5) < 1e-6, "custom AP speed preserved");
                h.assertTrue(Math.abs(ZuckerwarsConfig.AIRSHIP_AP_SMOOTH_VSPEED.get() - 6.0) < 1e-6, "custom vspeed preserved");
            } finally {
                ZuckerwarsConfig.AIRSHIP_AUTOPILOT_SPEED.set(oldAp);
                ZuckerwarsConfig.AIRSHIP_AP_SMOOTH_VSPEED.set(oldVs);
                ZuckerwarsConfig.VERSION.set(oldVer);
            }
        } finally {
            s.discard();
        }
        h.succeed();
    }

    /** Verifies folded-down ramp collision at yaw=0 and yaw=90: walk down & up smoothly without falling through, underside solid, closed has no collision. */
    static void airshipRampWalk(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ServerPlayer p = player(h);
        try {
            for (float yaw : new float[] { 0f, 90f }) {
                AirshipEntity s = ship(h, 110.0, yaw);
                try {
                    s.setRampDeployed(true);
                    // Walk DOWN from lx=-4.0 (Y=8.0) to lx=-12.0 (Y=0.0)
                    Vec3 startW = s.localToWorld(new Vec3(-4.0, AirshipDeckPhysics.UPPER_DECK_Y, 0.0));
                    p.setPos(startW.x, startW.y, startW.z);
                    for (double lx = -4.0; lx >= -12.0; lx -= 0.5) {
                        Vec3 stepW = s.localToWorld(new Vec3(lx, p.getY() - s.getY(), 0.0));
                        p.setPos(stepW.x, p.getY(), stepW.z);
                        p.setDeltaMovement(new Vec3(0, -0.08, 0));
                        s.tick();
                        double expect = s.getY() + AirshipDeckPhysics.rampSurfaceY(lx);
                        h.assertTrue(Math.abs(p.getY() - expect) < 0.05 && p.onGround(),
                            "yaw " + yaw + " walk down at lx=" + lx + " got y=" + (p.getY() - s.getY()) + " expect=" + AirshipDeckPhysics.rampSurfaceY(lx));
                    }

                    // Walk BACK UP from lx=-12.0 (Y=0.0) to lx=-4.0 (Y=8.0)
                    for (double lx = -11.5; lx <= -4.0; lx += 0.5) {
                        Vec3 stepW = s.localToWorld(new Vec3(lx, p.getY() - s.getY(), 0.0));
                        p.setPos(stepW.x, p.getY(), stepW.z);
                        p.setDeltaMovement(Vec3.ZERO);
                        s.tick();
                        double expect = s.getY() + AirshipDeckPhysics.rampSurfaceY(lx);
                        h.assertTrue(Math.abs(p.getY() - expect) < 0.05 && p.onGround(),
                            "yaw " + yaw + " walk up at lx=" + lx + " got y=" + (p.getY() - s.getY()) + " expect=" + AirshipDeckPhysics.rampSurfaceY(lx));
                    }

                    // Underside collision: player underneath ramp at lx=-6 (rY=6.0, botY=5.5) with head trying to clip up is clamped below botY
                    Vec3 underW = s.localToWorld(new Vec3(-6.0, 4.2, 0.0));
                    p.setPos(underW.x, underW.y, underW.z);
                    p.setDeltaMovement(new Vec3(0, 0.2, 0));
                    s.tick();
                    double botY = s.getY() + AirshipDeckPhysics.rampSurfaceY(-6.0) - AirshipDeckPhysics.RAMP_THICKNESS_Y;
                    h.assertTrue(p.getY() + p.getBbHeight() <= botY + 0.02,
                        "yaw " + yaw + " player under ramp blocked by underside: head=" + (p.getY() + p.getBbHeight()) + " botY=" + botY);

                    // Folded up: no collision
                    s.setRampDeployed(false);
                    Vec3 midW = s.localToWorld(new Vec3(-8.0, 3.5, 0.0));
                    p.setPos(midW.x, midW.y, midW.z);
                    p.setDeltaMovement(Vec3.ZERO);
                    s.tick();
                    h.assertTrue(Math.abs(p.getY() - midW.y) < 0.05, "yaw " + yaw + " folded-up ramp has no collision");
                } finally {
                    s.discard();
                }
            }
        } finally {
            remove(sl, p);
        }
        h.succeed();
    }
}
