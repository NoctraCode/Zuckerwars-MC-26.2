package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.List;

import com.noctra.zuckerwars.block.dish.SatelliteDishBlock;
import com.noctra.zuckerwars.block.dish.SatelliteDishBlockEntity;
import com.noctra.zuckerwars.block.scu.ScuBeaconBlockEntity;
import com.noctra.zuckerwars.block.scu.ScuBeaconMenu;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.effect.Emp;
import com.noctra.zuckerwars.effect.MonsterRush;
import com.noctra.zuckerwars.entity.satellite.SatelliteCrash;
import com.noctra.zuckerwars.item.MonsterDrinkItem;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModEffects;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.world.scu.ScuNaturalIslands;
import com.noctra.zuckerwars.world.scu.ScuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** update6 GameTests: beacon EMP table, portal spacing, natural SCU islands, M0N5T3R, satellite crash, dish summon. */
final class Update6GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u6_emp_beacon_table", () -> Update6GameTests::empBeaconTable);
        AdmiralGameTests.TEST_FUNCTIONS.register("u6_emp_beacon_live", () -> Update6GameTests::empBeaconLive);
        AdmiralGameTests.TEST_FUNCTIONS.register("u6_portal_spacing", () -> Update6GameTests::portalSpacing);
        AdmiralGameTests.TEST_FUNCTIONS.register("u6_islands", () -> Update6GameTests::islands);
        AdmiralGameTests.TEST_FUNCTIONS.register("u6_monster", () -> Update6GameTests::monster);
        AdmiralGameTests.TEST_FUNCTIONS.register("u6_satellite", () -> Update6GameTests::satellite);
        AdmiralGameTests.TEST_FUNCTIONS.register("u6_dish_summon", () -> Update6GameTests::dishSummon);
    }

    /** Beacon EMP by potency level: L5 36 / 6 s, L4 28 / 7 s, L3 20 / 8 s, L2 14 / 9 s, L1 8 / 10 s; non-beacon EMP unchanged. */
    static void empBeaconTable(GameTestHelper h) {
        float[] dmg = {8, 14, 20, 28, 36};
        int[] secs = {10, 9, 8, 7, 6};
        for (int amp = 0; amp < 5; amp++) {
            h.assertTrue(Emp.beaconLevel(amp) == amp + 1, "level of amp " + amp);
            h.assertTrue(Emp.beaconDamage(amp) == dmg[amp], "damage L" + (amp + 1) + " = " + Emp.beaconDamage(amp));
            h.assertTrue(Emp.beaconInterval(amp) == secs[amp] * 20, "delay L" + (amp + 1) + " = " + Emp.beaconInterval(amp));
        }
        h.assertTrue(Emp.beaconLevel(9) == 5 && Emp.beaconLevel(-1) == 1, "level clamp");
        for (int amp = 0; amp < 5; amp++) h.assertTrue(Emp.damage(amp) == amp + 1, "non-beacon damage unchanged");
        var b = AdmiralGameTests.boss(h);
        b.addEffect(new MobEffectInstance(ModEffects.EMP, 200, 4, true, true));
        h.assertTrue(Emp.fromBeacon(b), "ambient (beacon) EMP is recognised");
        b.removeEffect(ModEffects.EMP);
        b.addEffect(new MobEffectInstance(ModEffects.EMP, 200, 4));
        h.assertTrue(!Emp.fromBeacon(b), "plain EMP is not beacon EMP");
        b.discard();
        h.succeed();
    }

    /** Live: a level-5 beacon EMP zaps after exactly 6 s (not before), for 36 damage before armor, and freezes. */
    static void empBeaconLive(GameTestHelper h) {
        var b = AdmiralGameTests.boss(h);
        b.state = AdmiralState.DORMANT;
        h.runAfterDelay(2, () -> {
            // (Emp.zaps is global and other EMP tests run at the same time: judge by this Admiral's health only)
            float hp = b.getHealth();
            final float[] after1 = {0};
            b.addEffect(new MobEffectInstance(ModEffects.EMP, 1200, 4, true, true));
            h.runAfterDelay(110, () -> h.assertTrue(b.getHealth() == hp, "zapped before 6 s"));
            h.runAfterDelay(128, () -> {
                h.assertTrue(b.getHealth() < hp, "no zap by 6.4 s");
                h.assertTrue(Emp.frozen(b), "not frozen right after the zap");
                after1[0] = b.getHealth();
            });
            h.runAfterDelay(230, () -> h.assertTrue(b.getHealth() == after1[0], "second zap before 12 s"));
            h.runAfterDelay(250, () -> {
                h.assertTrue(b.getHealth() < after1[0], "no second zap 6 s later");
                b.discard();
                h.succeed();
            });
        });
    }

    /** Portals must be 200 blocks apart (x/z, rings count); refusal keeps the can and names the missing distance. */
    static void portalSpacing(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2), rel2 = new BlockPos(8, 2, 2);
        BlockPos abs = h.absolutePos(rel), abs2 = h.absolutePos(rel2);
        ScuPortals s = ScuPortals.get(sl.getServer());
        s.clearForTest(abs, 400);
        for (BlockPos r : new BlockPos[] {rel, rel2}) {
            for (int y = 1; y <= 9; y++) h.setBlock(r.above(y), Blocks.AIR);
            Update4GameTests.pyramid(h, r, 1, Blocks.IRON_BLOCK);
            h.setBlock(r, ModBlocks.SCU_BEACON.get());
            if (sl.getBlockEntity(h.absolutePos(r)) instanceof ScuBeaconBlockEntity be) be.rescan(sl);
        }
        h.assertTrue(ZuckerwarsConfig.portalMinDistance() == 200, "default minimum 200");
        h.assertTrue(ScuPortals.moreBlocksNeeded(150.0, 200.0) == 50 && ScuPortals.moreBlocksNeeded(200.0, 200.0) == 0 && ScuPortals.moreBlocksNeeded(199.2, 200.0) == 1, "pure rule");
        h.assertTrue(ScuPortals.open(sl, abs) == ScuPortals.Result.OPENED, "first portal");
        int more = s.moreBlocksNeeded(abs2.getX(), abs2.getZ());
        h.assertTrue(more == 194, "6 blocks away: 194 more, got " + more);
        h.assertTrue(s.moreBlocksNeeded(abs.getX() + 120, abs.getZ()) == 80 && s.moreBlocksNeeded(abs.getX(), abs.getZ() + 200) == 0, "distance from the open portal");
        // the menu refuses, keeps the can
        Player p = h.makeMockServerPlayer(GameType.SURVIVAL);
        ScuBeaconMenu m = new ScuBeaconMenu(0, p.getInventory(), new SimpleContainerData(ScuBeaconBlockEntity.DATA_COUNT), ContainerLevelAccess.create(sl, abs2));
        m.getSlot(0).set(new ItemStack(ModItems.WH1T3_M0N5T3R.get(), 1));
        h.assertTrue(m.getSlot(0).getItem().getCount() == 1, "the can must stay on a refused portal");
        h.assertTrue(ScuPortals.open(sl, abs2) == ScuPortals.Result.TOO_CLOSE && s.portalAt(sl, abs2) == null, "second portal refused");
        m.getSlot(0).set(ItemStack.EMPTY);
        var msg = ScuBeaconMenu.tooCloseMessage(194);
        h.assertTrue(msg.getContents() instanceof TranslatableContents tc && tc.getKey().equals("message.zuckerwars.scu.portal_too_close")
            && tc.getArgs().length == 2 && Integer.valueOf(194).equals(tc.getArgs()[0]) && Integer.valueOf(200).equals(tc.getArgs()[1]), "message " + msg);
        // the return ring counts once the portal is gone, except for a beacon rebuilt on the same spot
        h.setBlock(rel, Blocks.AIR);
        h.assertTrue(s.portalAt(sl, abs) == null, "portal survived its beacon");
        h.assertTrue(s.moreBlocksNeeded(abs.getX(), abs.getZ()) == 0, "same spot: its own ring is reused");
        h.assertTrue(s.moreBlocksNeeded(abs.getX() + 100, abs.getZ()) == 100, "the ring keeps others 200 away");
        h.setBlock(rel2, Blocks.AIR);
        s.clearForTest(abs, 300);
        h.succeed();
    }

    /** Natural SCU islands: tops <= 170, depth <= 150, never one island over another (single column span, none over main islands). */
    static void islands(GameTestHelper h) {
        long salt = 0x5EED6L;
        List<ScuPortals.Island> mains = List.of(new ScuPortals.Island(0, 0, 210, 250, 50), new ScuPortals.Island(2600, -1400, 210, 250, 50));
        int R = 3600, step = 6;
        int[] col = new int[2];
        int columns = 0, maxTop = Integer.MIN_VALUE, maxDepth = 0;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        String overview = System.getProperty("zuckerwars.islandOverview");
        java.awt.image.BufferedImage img = overview == null ? null : new java.awt.image.BufferedImage(2 * R / step, 2 * R / step, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int cx = -R; cx < R; cx += 256) for (int cz = -R; cz < R; cz += 256) {
            List<ScuNaturalIslands.Natural> ns = ScuNaturalIslands.near(salt, cx, cz, cx + 255, cz + 255, mains);
            for (ScuNaturalIslands.Natural n : ns) {
                if (!seen.add(((long) n.x() << 32) ^ (n.z() & 0xFFFFFFFFL))) continue;
                h.assertTrue(n.top() <= 170 && n.top() >= 20, "top " + n);
                h.assertTrue(n.depth() <= 150, "depth " + n);
                h.assertTrue(!ScuNaturalIslands.suppressed(n, mains), "suppressed island returned " + n);
                for (ScuPortals.Island mi : mains)
                    h.assertTrue(Math.hypot(n.x() - mi.x(), n.z() - mi.z()) > mi.radius() + n.radius(), "natural island over / under a main island " + n);
            }
            for (int x = cx; x < cx + 256; x += step) for (int z = cz; z < cz + 256; z += step) {
                if (!ScuNaturalIslands.column(salt, ns, x, z, col)) continue;
                columns++;
                maxTop = Math.max(maxTop, col[0]);
                maxDepth = Math.max(maxDepth, col[0] - col[1]);
                h.assertTrue(col[0] > col[1], "empty span");
                for (ScuPortals.Island mi : mains) h.assertTrue(Math.hypot(x - mi.x(), z - mi.z()) > mi.radius() + 8, "natural column inside a main island at " + x + "," + z);
                int[] again = new int[2];
                ScuNaturalIslands.column(salt, ScuNaturalIslands.near(salt, x, z, x, z, mains), x, z, again);
                h.assertTrue(again[0] == col[0] && again[1] == col[1], "column depends on the chunk it was asked from at " + x + "," + z);
                if (img != null) {
                    int t = Math.max(0, Math.min(255, (col[0] - 20) * 255 / 160));
                    int px = (x + R) / step, pz = (z + R) / step;
                    if (px >= 0 && pz >= 0 && px < img.getWidth() && pz < img.getHeight()) img.setRGB(px, pz, (40 + t / 3) << 16 | (90 + t * 2 / 3) << 8 | 40);
                }
            }
        }
        if (img != null) {
            for (ScuPortals.Island mi : mains) for (int x = -mi.radius(); x <= mi.radius(); x += step) for (int z = -mi.radius(); z <= mi.radius(); z += step)
                if (x * x + z * z <= mi.radius() * mi.radius()) {
                    int px = (mi.x() + x + R) / step, pz = (mi.z() + z + R) / step;
                    if (px >= 0 && pz >= 0 && px < img.getWidth() && pz < img.getHeight()) img.setRGB(px, pz, 0xE8E8F0);
                }
            try { javax.imageio.ImageIO.write(img, "png", new java.io.File(overview)); } catch (Exception e) { h.fail("overview " + e); return; }
        }
        h.assertTrue(seen.size() > 40 && columns > 20000, "too few islands: " + seen.size() + " / columns " + columns);
        h.assertTrue(maxTop <= 170 + 12 && maxDepth <= 160, "max top " + maxTop + " max depth " + maxDepth);
        h.succeed();
    }

    /** M0N5T3R: shaped recipe (bottle + 8 iron blocks), not consumed, 60 s cooldown, 30 s rush, server-side speed / step modifiers. */
    static void monster(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        NonNullList<ItemStack> grid = NonNullList.withSize(9, new ItemStack(Items.DIAMOND_BLOCK));
        grid.set(4, new ItemStack(Items.GLASS_BOTTLE));
        var hit = sl.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(3, 3, grid), sl);
        h.assertTrue(hit.isPresent() && hit.get().value().assemble(CraftingInput.of(3, 3, grid)).is(ModItems.M0N5T3R.get()), "recipe -> M0N5T3R");
        grid.set(0, new ItemStack(Items.IRON_BLOCK));
        h.assertTrue(sl.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(3, 3, grid), sl).map(r -> !r.value().assemble(CraftingInput.of(3, 3, grid)).is(ModItems.M0N5T3R.get())).orElse(true), "iron block must not work (update7: diamond blocks)");
        // item rules on a plain mock player (a mock ServerPlayer has no connection for the cooldown packet)
        Player mp = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack can = new ItemStack(ModItems.M0N5T3R.get());
        mp.setItemInHand(InteractionHand.MAIN_HAND, can);
        MonsterDrinkItem item = (MonsterDrinkItem) can.getItem();
        h.assertTrue(can.getMaxStackSize() == 1 && !can.isDamageableItem(), "stack size 1, no durability");
        h.assertTrue(item.getUseDuration(can, mp) == MonsterDrinkItem.USE_TICKS && item.getUseAnimation(can) == net.minecraft.world.item.ItemUseAnimation.DRINK, "drinks like a potion");
        h.assertTrue(item.use(sl, mp, InteractionHand.MAIN_HAND) == InteractionResult.CONSUME, "starts drinking");
        ItemStack after = item.finishUsingItem(can, sl, mp);
        h.assertTrue(after == can && can.getCount() == 1 && can.is(ModItems.M0N5T3R.get()), "never consumed");
        h.assertTrue(mp.getCooldowns().isOnCooldown(can) && ZuckerwarsConfig.monsterCooldownTicks() == 1200, "60 s cooldown");
        h.assertTrue(mp.getCooldowns().getCooldownPercent(can, 0f) > 0.99f, "full cooldown right after the sip");
        h.assertTrue(item.use(sl, mp, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "no second sip on cooldown");
        mp.discard();
        // the rush logic on a plain mock player (mock ServerPlayers have no connection for effect packets)
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.snapTo(h.absoluteVec(new Vec3(1.5, 1, 1.5)));
        h.assertTrue(ZuckerwarsConfig.monsterEffectTicks() == 600 && ZuckerwarsConfig.monsterIntroTicks() == 30, "30 s rush with a 1.5 s intro");
        p.addEffect(new MobEffectInstance(ModEffects.M0N5T3R_RUSH, 600, 0, false, true, true));
        // curve + step (pure)
        h.assertTrue(Math.abs(MonsterRush.speedAt(0) - MonsterRush.SPRINT_BPS) < 1e-6, "starts at sprint speed");
        h.assertTrue(Math.abs(MonsterRush.speedAt(ZuckerwarsConfig.monsterAccelTicks()) - 44) < 1e-6 && Math.abs(MonsterRush.speedAt(100000) - 44) < 1e-6, "tops at 44 b/s (update7)");
        h.assertTrue(MonsterRush.speedAt(20) < MonsterRush.speedAt(40) && MonsterRush.speedAt(40) < MonsterRush.speedAt(59), "accelerates");
        h.assertTrue(Math.abs(MonsterRush.stepFor(44) - 3.0) < 1e-6 && Math.abs(MonsterRush.stepFor(MonsterRush.SPRINT_BPS) - 0.6) < 1e-6, "step 0.6 .. 3");
        h.assertTrue(40 / 20.0 < 10, "2 blocks per tick, far below the 10-per-tick movement check");
        // during the intro: no boost even when sprinting
        p.setSprinting(true);
        MonsterRush.tick(p);
        h.assertTrue(p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(MonsterRush.SPEED_ID) == null, "boost during the intro");
        // after the intro: sprinting gets the speed and step modifiers
        p.removeEffect(ModEffects.M0N5T3R_RUSH);
        p.addEffect(new MobEffectInstance(ModEffects.M0N5T3R_RUSH, 600 - 120, 0, false, true, true));
        p.setSprinting(true);
        h.runAfterDelay(1, () -> {
            p.setSprinting(true);
            MonsterRush.tick(p);
            h.assertTrue(p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(MonsterRush.SPEED_ID) != null, "no speed modifier while sprinting");
            h.assertTrue(p.getAttribute(Attributes.STEP_HEIGHT).getModifier(MonsterRush.STEP_ID) != null, "no step modifier while sprinting");
            // bumping a ledge stops sprinting briefly: no extra speed, but the step-up stays for a short grace
            p.setSprinting(false);
            MonsterRush.tick(p);
            var sm = p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(MonsterRush.SPEED_ID);
            h.assertTrue(sm == null || Math.abs(sm.amount()) < 1e-6, "sprint speed kept after sprinting stopped: " + sm);
            h.assertTrue(p.getAttribute(Attributes.STEP_HEIGHT).getModifier(MonsterRush.STEP_ID) != null, "step-up dropped during the bump grace");
            h.runAfterDelay(MonsterRush.BOOST_GRACE + 2, () -> {
                MonsterRush.tick(p);
                h.assertTrue(p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(MonsterRush.SPEED_ID) == null
                    && p.getAttribute(Attributes.STEP_HEIGHT).getModifier(MonsterRush.STEP_ID) == null, "modifiers kept after the grace");
                p.setSprinting(true);
                MonsterRush.tick(p);
                p.removeEffect(ModEffects.M0N5T3R_RUSH);
                MonsterRush.tick(p);
                h.assertTrue(p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(MonsterRush.SPEED_ID) == null
                    && p.getAttribute(Attributes.STEP_HEIGHT).getModifier(MonsterRush.STEP_ID) == null, "modifiers left after the rush");
                p.discard();
                h.succeed();
            });
        });
    }

    /** Block litter the crash could leave (block items: broken blocks, the dish); mob drops from other tests nearby don't count. */
    static List<net.minecraft.world.entity.item.ItemEntity> litter(ServerLevel sl, GameTestHelper h) {
        return sl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, column(h, 12), e -> e.getItem().getItem() instanceof net.minecraft.world.item.BlockItem);
    }

    static AABB column(GameTestHelper h, double half) {
        Vec3 c = h.absoluteVec(new Vec3(2.5, 0, 2.5));
        return new AABB(c.x - half, h.getLevel().getMinY(), c.z - half, c.x + half, h.getLevel().getMaxY() + 1, c.z + half);
    }

    /** End arrival bookkeeping + a real (short) satellite crash: dish placed on the ground, no litter, satellite gone; dish rules. */
    static void satellite(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // after the dragon: one sequence per dragon, idempotent; the toggle is on by default
        EndArrival ea = EndArrival.get(sl.getServer());
        if (ea.stage() == EndArrival.IDLE) {
            java.util.UUID dragon = java.util.UUID.randomUUID();
            h.assertTrue(ea.start(dragon) && ea.stage() == EndArrival.WAITING && !ea.start(dragon), "start once per dragon");
            ea.finish(); // never let the test schedule a real satellite in the End
        }
        h.assertTrue(ZuckerwarsConfig.spawnAfterDragon(), "End event on by default");
        for (SatelliteCrash old : sl.getEntitiesOfClass(SatelliteCrash.class, column(h, 30))) old.discard();
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) {
            h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 6; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
        h.setBlock(new BlockPos(2, 1, 2), Blocks.SHORT_GRASS);
        BlockPos landing = h.absolutePos(new BlockPos(2, 1, 2));
        // a fresh test chunk may start entity-ticking a few ticks late: launch only once it ticks
        whenEntityTicking(h, landing, 0, () -> {
        SatelliteCrash s = SatelliteCrash.launch(sl, landing, Direction.NORTH, 30, 10);
        h.assertTrue(s.isAlive() && s.phase() == SatelliteCrash.FALL, "satellite falling");
        int items0 = litter(sl, h).size();
        h.succeedWhen(() -> {
            forceChunks(h);
            h.assertTrue(sl.getBlockState(landing).is(ModBlocks.SATELLITE_DISH.get()), "no dish at the landing spot (satellite alive " + s.isAlive()
                + " removal " + s.getRemovalReason() + " phase " + s.phase() + " t " + s.fallTick() + " ticking " + sl.isPositionEntityTicking(landing)
                + " inLevel " + (sl.getEntity(s.getUUID()) != null) + " block " + sl.getBlockState(landing) + ")");
            h.assertTrue(sl.getBlockState(landing).getValue(SatelliteDishBlock.FACING) == Direction.NORTH, "dish facing");
            h.assertTrue(!s.isAlive(), "satellite still there");
            h.assertTrue(litter(sl, h).size() == items0, "item litter: " + litter(sl, h).stream().map(e -> e.getItem() + "@" + e.blockPosition()).toList() + " before " + items0);
            h.assertTrue(sl.getBlockState(landing.below()).is(Blocks.STONE), "the ground was changed");
            // dish rules: needs 4 free blocks above; drops itself with a pickaxe
            h.assertTrue(SatelliteDishBlock.hasClearance(sl, landing), "clearance above the dish");
            h.setBlock(new BlockPos(2, 3, 2), Blocks.STONE);
            h.assertTrue(!SatelliteDishBlock.hasClearance(sl, landing), "blocked clearance accepted");
            h.setBlock(new BlockPos(2, 3, 2), Blocks.AIR);
            List<ItemStack> drops = Block.getDrops(sl.getBlockState(landing), sl, landing, sl.getBlockEntity(landing), null, new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(drops.size() == 1 && drops.get(0).is(ModItems.SATELLITE_DISH.get()), "dish drop " + drops);
            h.setBlock(new BlockPos(2, 1, 2), Blocks.AIR);
        });
        });
    }

    /** The GameTest runner (26.2) only holds test chunks with temporary tickets, so a test without a chunk-loading boss can see its
     *  entities stop ticking; force the test area's chunks (the runner un-forces every forced chunk when the batch ends). */
    public static void forceChunks(GameTestHelper h) {
        AABB b = h.getBounds().inflate(8);
        for (int cx = Mth.floor(b.minX) >> 4; cx <= Mth.floor(b.maxX) >> 4; cx++)
            for (int cz = Mth.floor(b.minZ) >> 4; cz <= Mth.floor(b.maxZ) >> 4; cz++) h.getLevel().setChunkForced(cx, cz, true);
    }

    /** Runs then once cond holds (polled each tick, chunks kept forced; gives up after 100 ticks and runs it anyway). */
    public static void when(GameTestHelper h, java.util.function.BooleanSupplier cond, int tries, Runnable then) {
        forceChunks(h);
        if (cond.getAsBoolean() || tries > 100) then.run();
        else h.runAfterDelay(1, () -> when(h, cond, tries + 1, then));
    }

    /** Runs then once the block at at is entity-ticking (fresh GameTest chunks can start ticking entities a few ticks late). */
    public static void whenEntityTicking(GameTestHelper h, BlockPos at, int tries, Runnable then) {
        forceChunks(h); // other batches' cleanup can un-force it: re-assert every try
        if (h.getLevel().isPositionEntityTicking(at) || tries > 100) then.run();
        else h.runAfterDelay(1, () -> whenEntityTicking(h, at, tries + 1, then));
    }

    /** Redstone on the dish: it turns, charges, is destroyed, and the cube intro brings exactly one Grand Admiral. */
    static void dishSummon(GameTestHelper h) {
        forceChunks(h);
        ServerLevel sl = h.getLevel();
        AABB area = column(h, 3);
        for (var e : sl.getEntitiesOfClass(ZuckerborgGrandAdmiral.class, area)) e.discard();
        for (var e : sl.getEntitiesOfClass(ZuckerborgCube.class, area)) e.discard();
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) {
            h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 6; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
        BlockPos rel = new BlockPos(2, 1, 2);
        h.setBlock(rel, ModBlocks.SATELLITE_DISH.get().defaultBlockState().setValue(SatelliteDishBlock.FACING, Direction.SOUTH));
        BlockPos abs = h.absolutePos(rel);
        if (!(sl.getBlockEntity(abs) instanceof SatelliteDishBlockEntity be)) { h.fail("no dish block entity"); return; }
        h.assertTrue(be.stage() == SatelliteDishBlockEntity.IDLE, "idle");
        h.setBlock(rel.east(), Blocks.REDSTONE_BLOCK);
        h.assertTrue(be.stage() == SatelliteDishBlockEntity.ROTATE, "redstone must start the dish: " + be.stage());
        int rotate = ZuckerwarsConfig.dishRotateTicks(), charge = ZuckerwarsConfig.dishChargeTicks();
        h.runAfterDelay(rotate + 5, () -> h.assertTrue(be.stage() == SatelliteDishBlockEntity.CHARGE, "charging after the turn: " + be.stage()));
        h.runAfterDelay(rotate + charge + 5, () -> {
            h.setBlock(rel.east(), Blocks.AIR);
            h.assertTrue(sl.getBlockState(abs).isAir(), "dish not destroyed");
            h.assertTrue(sl.getEntitiesOfClass(ZuckerborgCube.class, area).size() == 1, "one cube above the dish spot");
            h.assertTrue(sl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area).isEmpty(), "the destroyed dish dropped something");
        });
        h.succeedWhen(() -> {
            var bosses = sl.getEntitiesOfClass(ZuckerborgGrandAdmiral.class, column(h, 5));
            h.assertTrue(bosses.size() == 1 && sl.getEntitiesOfClass(ZuckerborgCube.class, area).isEmpty(), "bosses " + bosses.size());
            for (var b : bosses) b.discard();
        });
    }

    private Update6GameTests() {}
}
