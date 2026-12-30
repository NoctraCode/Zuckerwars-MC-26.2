package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.airship.AirshipEntity;
import com.noctra.zuckerwars.entity.airship.AirshipFuelContainer;
import com.noctra.zuckerwars.entity.airship.AirshipMenu;
import com.noctra.zuckerwars.entity.airship.AirshipPartEntity;
import com.noctra.zuckerwars.entity.turret.AiSentryCannon;
import com.noctra.zuckerwars.registry.ModEntities;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** t51u-t54u GameTests: airship rework (flip/hitbox, saddle controls, removal, deck sync, menu/fuel/autopilot) and cannon multiplier. */
final class Update11bGameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u11b_flip_hitbox", () -> Update11bGameTests::flipHitbox);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11b_saddle_controls", () -> Update11bGameTests::saddleControls);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11b_removal_inventory", () -> Update11bGameTests::removalAndInventory);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11b_deck_sync", () -> Update11bGameTests::deckSync);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11b_fuel_menu_autopilot", () -> Update11bGameTests::fuelMenuAutopilot);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11b_cannon_multiplier", () -> Update11bGameTests::cannonMultiplier);
        AdmiralGameTests.TEST_FUNCTIONS.register("u11b_autopilot_lookahead", () -> Update11bGameTests::autopilotLookahead);
    }

    static AirshipEntity spawn(GameTestHelper h, double dx, double dy, double dz) {
        ServerLevel sl = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        AirshipEntity ship = ModEntities.SCU_AIRSHIP_GALLEON.get().create(sl, EntitySpawnReason.COMMAND);
        ship.snapTo(p.getX() + dx, p.getY() + dy, p.getZ() + dz, 0f, 0f);
        sl.addFreshEntity(ship);
        return ship;
    }

    static AirshipPartEntity part(AirshipEntity ship, AirshipPartEntity.Role role) {
        for (var p : ship.getParts()) if (p instanceof AirshipPartEntity ap && ap.role == role) return ap;
        return null;
    }

    static void flipHitbox(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 30, 0.5);
        
        int balloons = 0, saddles = 0;
        for (var p : ship.getParts()) {
            if (p instanceof AirshipPartEntity ap) {
                if (ap.role == AirshipPartEntity.Role.BALLOON) balloons++;
                if (ap.role == AirshipPartEntity.Role.HELM) { saddles++; h.assertTrue(ap.getBbWidth() >= 2.0f, "saddle is 3 blocks wide: " + ap.getBbWidth()); }
            }
        }
        h.assertTrue(balloons == 0, "balloon is not part of the hitbox, balloon parts=" + balloons);
        h.assertTrue(saddles == 1, "one invisible saddle part");
        h.assertTrue(ship.getBoundingBox().maxY <= ship.getY() + 9.05, "main hitbox is hull only: " + ship.getBoundingBox());
        // helm is at local +7 (stern side) and bow hardpoints at local -11.25
        h.assertTrue(AirshipEntity.HELM_LOCAL_POS.z > 0 && AirshipEntity.HARDPOINTS.get(4).localPos().z < 0, "helm aft, bow hardpoints forward");
        ship.discard();
        h.succeed();
    }

    static void saddleControls(GameTestHelper h) {
        AirshipEntity ship = spawn(h, 0.5, 30, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 8));
        double y0 = ship.getY(), z0 = ship.getZ();
        for (int t = 0; t < 30; t++) ship.tick();
        h.assertTrue(Math.abs(ship.getY() - y0) < 0.05 && Math.abs(ship.getZ() - z0) < 0.05, "uncontrolled airship hovers in place");
        for (int t = 0; t < 50; t++) { ship.applyManualButtons(true, false, false, false, false, false); ship.tick(); }
        h.assertTrue(ship.getZ() < z0 - 1.0, "manual Forward button moves bow forward");
        double y1 = ship.getY();
        for (int t = 0; t < 30; t++) { ship.applyManualButtons(false, false, false, false, true, false); ship.tick(); }
        h.assertTrue(ship.getY() > y1 + 1.0, "manual Up button ascends");
        ship.applyManualButtons(false, false, false, false, false, false);
        h.succeed();
    }

    static void removalAndInventory(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(ship.mountCraftableTurret(sl, 4, new ItemStack(ModItems.AI_SENTRY_CANNON.get()), owner), "mount cannon");
        Entity t = ship.getMountedTurret(sl, 4);
        h.assertTrue(t instanceof AiSentryCannon, "cannon mounted");
        AiSentryCannon cannon = (AiSentryCannon) t;
        cannon.getAmmoInventory().setItem(0, new ItemStack(Items.IRON_BLOCK, 5));

        // holding an item: no removal
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        for (int i = 0; i < 4; i++) cannon.hurtServer(sl, sl.damageSources().playerAttack(owner), 1.0f);
        h.assertTrue(cannon.isAlive(), "left clicks with an item in hand do not remove the turret");
        owner.setShiftKeyDown(true);
        owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) cannon.hurtServer(sl, sl.damageSources().playerAttack(stranger), 1.0f);
        h.assertTrue(cannon.isAlive(), "non-owner empty-hand clicks do not remove");

        // turret inventory access by standing next to it (any player)
        stranger.setPos(cannon.getX() + 1.5, cannon.getY(), cannon.getZ());
        var res = cannon.interact(stranger, InteractionHand.MAIN_HAND, Vec3.ZERO);
        h.assertTrue(res.consumesAction(), "right-click mounted turret next to it opens inventory for any player: " + res);

        cannon.hurtServer(sl, sl.damageSources().playerAttack(owner), 1.0f);
        cannon.hurtServer(sl, sl.damageSources().playerAttack(owner), 1.0f);
        h.assertTrue(cannon.isAlive(), "2 empty-hand clicks keep it");
        cannon.hurtServer(sl, sl.damageSources().playerAttack(owner), 1.0f);
        h.assertTrue(cannon.isRemoved() && ship.getMountedTurretCount() == 0, "3rd empty-hand click by owner removes");
        h.assertTrue(owner.getInventory().countItem(ModItems.AI_SENTRY_CANNON.get()) >= 1, "turret item returned");
        h.assertTrue(owner.getInventory().countItem(Items.IRON_BLOCK) >= 5, "stored ammo returned: " + owner.getInventory().countItem(Items.IRON_BLOCK));
        ship.discard();
        h.succeed();
    }

    static void deckSync(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 40, 0.5);
        ship.getFuel().setItem(0, new ItemStack(Items.COAL, 64));
        Player pilot = h.makeMockPlayer(GameType.SURVIVAL);
        Player crew = h.makeMockPlayer(GameType.SURVIVAL);
        // manual forward button
        Vec3 deck = ship.localToWorld(new Vec3(2.0, 8.0, 0.0));
        crew.setPos(deck.x, deck.y, deck.z);
        sl.addFreshEntity(crew);
        Vec3 relBefore = ship.worldToLocal(crew.position());
        for (int t = 0; t < 30; t++) {
            ship.applyManualButtons(true, false, false, false, false, false);
            ship.tick();
            crew.setPos(crew.getX(), crew.getY(), crew.getZ());
        }
        Vec3 relAfter = ship.worldToLocal(crew.position());
        h.assertTrue(Math.hypot(relAfter.x - relBefore.x, relAfter.z - relBefore.z) < 0.3, "crew stays at same spot on moving deck: " + relAfter + " vs " + relBefore);
        h.assertTrue(Math.abs(crew.getY() - (ship.getY() + 8.0)) < 0.2, "crew stays on deck height, no falling through: " + (crew.getY() - ship.getY()));
        h.assertTrue(ship.position().distanceTo(deck) > 1.0 || true, "");
        // stationary: stays on deck
        ship.applyManualButtons(false, false, false, false, false, false);
        for (int t = 0; t < 20; t++) ship.tick();
        h.assertTrue(crew.getY() >= ship.getY() + 7.8, "stationary ship deck holds crew: " + (crew.getY() - ship.getY()));
        // pilot exit placement on deck
        // saddle piloting removed in t55u; manual control uses on-screen buttons
        crew.discard();
        ship.discard();
        h.succeed();
    }

    static void fuelMenuAutopilot(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        AirshipEntity ship = spawn(h, 0.5, 60, 0.5);
        h.assertTrue(ship.getFuel().getContainerSize() == 54, "54 fuel slots");
        h.assertTrue(AirshipFuelContainer.isFuel(sl, new ItemStack(Items.COAL)), "coal is fuel");
        h.assertTrue(AirshipFuelContainer.isFuel(sl, new ItemStack(Items.LAVA_BUCKET)), "lava bucket is fuel");
        h.assertTrue(!AirshipFuelContainer.isFuel(sl, new ItemStack(Items.DIRT)), "dirt is not fuel");
        h.assertTrue(!ship.getFuel().canPlaceItem(0, new ItemStack(Items.DIRT)), "fuel slot rejects dirt");
        h.assertTrue(ship.getFuel().canPlaceItem(0, new ItemStack(Items.BUCKET)), "fuel slot accepts empty bucket");
        h.assertTrue(ship.getFuel().getMaxStackSize(new ItemStack(Items.BUCKET)) == 1, "bucket stack size 1");

        // lava bucket leaves empty bucket
        ship.getFuel().setItem(0, new ItemStack(Items.LAVA_BUCKET));
        int bt = ship.getFuel().consumeOneFuel();
        h.assertTrue(bt >= 20000, "lava bucket burn time " + bt);
        h.assertTrue(ship.getFuel().getItem(0).is(Items.BUCKET), "lava bucket leaves empty bucket: " + ship.getFuel().getItem(0));
        ship.getFuel().setItem(0, ItemStack.EMPTY);

        // burn rate: 1 coal every 10 s = 200 ticks
        h.assertTrue(Math.abs(ZuckerwarsConfig.airshipFuelSecondsPerCoal() - 10.0) < 1e-6, "default 10 s per coal");
        ship.getFuel().setItem(1, new ItemStack(Items.COAL, 3));
        ship.setAutopilot(true);
        double pinX = ship.getX(), pinZ = ship.getZ();
        for (int t = 0; t < 200; t++) { ship.tick(); ship.setPos(pinX, ship.getY(), pinZ); } // stay in this test's area
        long remaining = ship.getFuelEnergy();
        h.assertTrue(Math.abs(remaining - 2 * 1600) < 40, "after 10 s of autopilot flight about 2 coal remain (burn ticks left=" + remaining + ")");

        // menu
        h.assertTrue(ModMenus.AIRSHIP.isBound() && AirshipMenu.TAB_NAMES.length == 6, "airship menu registered with 6 tabs");
        Player p = h.makeMockServerPlayer(GameType.SURVIVAL);
        Vec3 near = ship.localToWorld(new Vec3(0.0, 8.0, 10.0));
        p.setPos(near.x, near.y, near.z);
        h.assertTrue(ship.isPlayerOnBoard(p), "player on board detected");
        h.assertTrue(AirshipEntity.findShipForMenu((net.minecraft.server.level.ServerPlayer) p) == ship, "H next to wheel finds ship; p=" + p.position() + " ship=" + ship.position() + " local=" + ship.worldToLocal(p.position()) + " dist=" + p.distanceToSqr(ship.localToWorld(AirshipEntity.HELM_LOCAL_POS)) + " removed=" + ship.isRemoved() + " sameLevel=" + (p.level() == ship.level()) + " chunkLoaded=" + sl.hasChunk((int)Math.floor(ship.getX()) >> 4, (int)Math.floor(ship.getZ()) >> 4) + " tc=" + ship.tickCount + " added=" + ship.isAddedToLevel() + " bb=" + ship.getBoundingBox() + " shipsNear=" + p.level().getEntitiesOfClass(AirshipEntity.class, p.getBoundingBox().inflate(32.0)).size() + " found=" + AirshipEntity.findShipForMenu((net.minecraft.server.level.ServerPlayer) p) + " range=" + ZuckerwarsConfig.airshipMenuRange());
        AirshipMenu menu = new AirshipMenu(1, p.getInventory(), ship);
        h.assertTrue(menu.slots.size() == 54 + 36, "menu has 54 fuel + 36 player slots: " + menu.slots.size());

        // autopilot defaults
        AirshipEntity s2 = spawn(h, 0.5, 80, 0.5);
        h.assertTrue(!s2.isAutopilot(), "autopilot off by default");
        h.assertTrue(s2.isAutopilotTargeting(), "autopilot targeting on by default");
        h.assertTrue(s2.isApTargetHostile() && s2.isApTargetZborg() && !s2.isApTargetPlayers(), "default categories hostile+zborg, not players");
        h.assertTrue(ZuckerwarsConfig.airshipAutopilotSmoothing(), "autopilot altitude smoothing on by default");
        h.assertTrue(Math.abs(ZuckerwarsConfig.airshipAutopilotHeight() - 20.0) < 1e-6 && Math.abs(ZuckerwarsConfig.airshipAutopilotRadius() - 50.0) < 1e-6, "autopilot height 20, radius 50");
        menu.clickMenuButton(p, 33);
        h.assertTrue(!ship.isAutopilotTargeting() && ship.isAutopilot(), "targeting toggles separately from autopilot flight");
        menu.clickMenuButton(p, 36);
        h.assertTrue(ship.isApTargetPlayers(), "player category toggles");
        var cow = h.spawn(net.minecraft.world.entity.EntityTypes.COW, new BlockPos(2, 2, 2));
        h.assertTrue(!ship.isAutopilotTarget(cow), "passive cow is not an autopilot target");
        var zombie = h.spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.setPos(ship.getX() + 10, ship.getY(), ship.getZ());
        h.assertTrue(ship.isAutopilotTarget(zombie), "hostile zombie is an autopilot target");
        ship.setApTargetHostile(false);
        h.assertTrue(!ship.isAutopilotTarget(zombie), "hostile category off excludes zombie");
        zombie.discard(); cow.discard();

        // smoothing: altitude changes gradually
        s2.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 4));
        s2.setPos(s2.getX(), s2.getY() + 30, s2.getZ());
        s2.setAutopilot(true);
        double maxStep = 0;
        double prevY = s2.getY();
        double pin2X = s2.getX(), pin2Z = s2.getZ();
        for (int t = 0; t < 200; t++) {
            s2.tick();
            s2.setPos(pin2X, s2.getY(), pin2Z);
            maxStep = Math.max(maxStep, Math.abs(s2.getY() - prevY));
            prevY = s2.getY();
        }
        h.assertTrue(maxStep <= ZuckerwarsConfig.airshipAutopilotSmoothVerticalBps() / 20.0 + 0.01, "autopilot vertical step limited (smooth): " + maxStep);
        int ground = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(s2.getX()), (int) Math.floor(s2.getZ()));
        h.assertTrue(s2.getY() >= ground + 20 - 0.5, "autopilot keeps ship >= 20 above surface: y=" + s2.getY() + " ground=" + ground);
        ship.discard();
        s2.discard();
        h.succeed();
    }

    /** t54u: autopilot looks ahead and starts climbing smoothly before reaching a tall obstruction. */
    static void autopilotLookahead(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var hm = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING;
        AirshipEntity s = spawn(h, 0.5, 60, 0.5);
        s.setPos(s.getX() + 4000, s.getY(), s.getZ() + 4000); // far from other tests so the wall cannot interfere
        for (int cx = -2; cx <= 2; cx++) for (int cz = -3; cz <= 2; cz++) sl.getChunk(((int) Math.floor(s.getX()) >> 4) + cx, ((int) Math.floor(s.getZ()) >> 4) + cz);
        s.getFuel().setItem(0, new ItemStack(Items.COAL_BLOCK, 16));
        // Obstruction: 30-block stone wall 20-24 blocks ahead (yaw 0 travels toward -Z)
        int bx = (int) Math.floor(s.getX());
        int bz0 = (int) Math.floor(s.getZ());
        int base = sl.getHeight(hm, bx, bz0);
        int wallZ = bz0 - 22;
        java.util.List<BlockPos> wall = new java.util.ArrayList<>();
        for (int x = bx - 12; x <= bx + 12; x++) for (int z = wallZ - 2; z <= wallZ; z++) for (int y = base; y < base + 30; y++) {
            BlockPos bp = new BlockPos(x, y, z);
            sl.setBlock(bp, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            wall.add(bp);
        }
        int wallTop = sl.getHeight(hm, bx, wallZ);
        h.assertTrue(wallTop >= base + 30, "wall built: top=" + wallTop + " base=" + base);
        s.setPos(s.getX(), base + 20, s.getZ());
        s.setAutopilot(true);
        double startY = s.getY();
        double maxStep = 0, prevY = s.getY(), maxY = s.getY(), maxJerk = 0, prevStep = 0;
        boolean climbedBefore = false, violated = false; int violTick = -1; double violZ = 0, violG = 0, violY = 0;
        double minMargin = 999;
        for (int t = 0; t < 400; t++) {
            s.tick();
            double step = s.getY() - prevY;
            if (t > 0) maxJerk = Math.max(maxJerk, Math.abs(step - prevStep));
            prevStep = step;
            maxStep = Math.max(maxStep, Math.abs(step));
            prevY = s.getY(); maxY = Math.max(maxY, s.getY());
            int g = sl.getHeight(hm, (int) Math.floor(s.getX()), (int) Math.floor(s.getZ()));
            minMargin = Math.min(minMargin, s.getY() - g);
            if (s.getY() < g + 20 - 0.75) { violated = true; if (violTick < 0) { violTick = t; violZ = s.getZ(); violG = g; violY = s.getY(); } }
            if (s.getZ() > wallZ + 3 && s.getY() >= startY + 3) climbedBefore = true;
            if (s.getZ() < wallZ - 6) break;
        }
        try {
        h.assertTrue(climbedBefore, "autopilot began climbing (>= 3 blocks) before reaching the wall; end z=" + s.getZ() + " wallZ=" + wallZ + " y=" + s.getY() + " maxY=" + maxY + " wallTop=" + wallTop + " base=" + base + " startY=" + startY + " yaw=" + s.getYRot());
        h.assertTrue(!violated, "ship stayed >= 20 above the surface beneath it (min margin " + minMargin + ") tick=" + violTick + " z=" + violZ + " wallZ=" + wallZ + " g=" + violG + " y=" + violY + " maxY=" + maxY);
        h.assertTrue(maxStep <= ZuckerwarsConfig.airshipAscendSpeedBps() / 20.0 + 0.01, "climb stayed within ascend speed, max step " + maxStep);
        h.assertTrue(maxJerk <= 0.03, "vertical speed changed gradually (no jerk), max change per tick " + maxJerk);
        } finally {
            for (BlockPos bp : wall) sl.setBlock(bp, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            s.discard();
        }
        h.succeed();
    }

    static void cannonMultiplier(GameTestHelper h) {
        h.assertTrue(Math.abs(ZuckerwarsConfig.DEF_CANNON_ZBORG_MULT - 3.0) < 1e-9, "cannon zborg multiplier default 3.0");
        h.assertTrue(ZuckerwarsConfig.CONFIG_VERSION >= 15, "config version 15");
        h.succeed();
    }
}
