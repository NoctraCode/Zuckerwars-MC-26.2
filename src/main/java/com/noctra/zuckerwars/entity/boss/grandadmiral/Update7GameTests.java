package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.noctra.zuckerwars.config.ZuckerwarsConfig;
import com.noctra.zuckerwars.entity.zborg.ZborgEntities;
import com.noctra.zuckerwars.entity.zborg.ZborgMob;
import com.noctra.zuckerwars.registry.ModBlocks;
import com.noctra.zuckerwars.registry.ModItems;
import com.noctra.zuckerwars.simulation.SimulationContent;
import com.noctra.zuckerwars.simulation.SimulationDimension;
import com.noctra.zuckerwars.simulation.ZborgFaction;
import com.noctra.zuckerwars.world.zcu.ZcuPortals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** update7 GameTests. */
final class Update7GameTests {
    static void init() {
        AdmiralGameTests.TEST_FUNCTIONS.register("u7_defaults", () -> Update7GameTests::defaults);
        AdmiralGameTests.TEST_FUNCTIONS.register("u7_recipes", () -> Update7GameTests::recipes);
        AdmiralGameTests.TEST_FUNCTIONS.register("u7_content", () -> Update7GameTests::content);
        AdmiralGameTests.TEST_FUNCTIONS.register("u7_zcu_disable", () -> Update7GameTests::zcuDisable);
    }

    static void defaults(GameTestHelper h) {
        h.assertTrue(!ZuckerwarsConfig.DEF_DISABLE_ZCU_DIMENSION && !ZuckerwarsConfig.zcuDimensionDisabled(), "disableZcuDimension is off by default");
        h.assertTrue(ZuckerwarsConfig.portalHeight() == 16, "SCU portal height default 16: " + ZuckerwarsConfig.portalHeight());
        h.assertTrue(ZuckerwarsConfig.zcuPortalHeight() == 2, "ZCU portal height default 2 (update8)");
        h.assertTrue(ZuckerwarsConfig.propulsionAccelTicks() == 152, "boost acceleration 7.6 s (update8)");
        h.assertTrue(ZuckerwarsConfig.monsterAccelTicks() == 80, "monster acceleration 4 s");
        h.assertTrue(ZuckerwarsConfig.simZCubeSpacing() >= 80 && ZuckerwarsConfig.simAggroRadius() == 30 && ZuckerwarsConfig.simPortalRadius() == 100, "simulation defaults");
        h.succeed();
    }

    static ItemStack craft(ServerLevel sl, ItemStack... cells) {
        NonNullList<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < 9; i++) grid.set(i, cells[i]);
        CraftingInput in = CraftingInput.of(3, 3, grid);
        return sl.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, sl).map(r -> r.value().assemble(in)).orElse(ItemStack.EMPTY);
    }

    static void recipes(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        ItemStack dia = new ItemStack(Items.DIAMOND_BLOCK), ne = new ItemStack(Items.NETHERITE_INGOT), ib = new ItemStack(Items.IRON_BLOCK), nb = new ItemStack(Items.NETHERITE_BLOCK);
        h.assertTrue(craft(sl, dia, dia, dia, dia, new ItemStack(Items.GLASS_BOTTLE), dia, dia, dia, dia).is(ModItems.M0N5T3R.get()), "M0N5T3R from diamond blocks");
        h.assertTrue(craft(sl, ne, ne, ne, ne, new ItemStack(ModItems.M0N5T3R.get()), ne, ne, ne, ne).is(ModItems.M0N5T3R_THROWABLE.get()), "throwable from netherite");
        h.assertTrue(craft(sl, ib, ib, ib, ItemStack.EMPTY, nb, ItemStack.EMPTY, ItemStack.EMPTY, ib, ItemStack.EMPTY).is(ModItems.SATELLITE_DISH.get()), "satellite dish recipe");
        ItemStack beacon = new ItemStack(Items.BEACON);
        ItemStack zcu = craft(sl, beacon, ne, beacon, ne, ne, ne, beacon, ne, beacon);
        ItemStack scu = craft(sl, ne, beacon, ne, beacon, beacon, beacon, ne, beacon, ne);
        h.assertTrue(zcu.is(ModItems.ZCU_BEACON.get()), "ZCU beacon recipe: " + zcu);
        h.assertTrue(!scu.is(ModItems.ZCU_BEACON.get()), "SCU pattern is not the ZCU recipe");
        h.succeed();
    }

    static void content(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // (the GameTest server never creates datapack dimensions; the Simulation level itself is verified on the dedicated server)
        ServerLevel sim = sl.getServer().getLevel(SimulationDimension.LEVEL);
        if (sim != null) h.assertTrue(sim.getChunkSource().getGenerator() instanceof com.noctra.zuckerwars.simulation.SimulationChunkGenerator, "simulation generator");
        h.assertTrue(SimulationContent.SIM_OF_BLOCK.size() > 1000, "simulated blocks registered: " + SimulationContent.SIM_OF_BLOCK.size());
        h.assertTrue(SimulationContent.SIM_OF_ITEM.size() > 1000, "simulated items registered: " + SimulationContent.SIM_OF_ITEM.size());
        h.assertTrue(ZborgEntities.ZBORG_OF.size() >= 85, "zuckerborg mob variants: " + ZborgEntities.ZBORG_OF.size());
        var z = ZborgEntities.ZBORG_OF.get(EntityTypes.ZOMBIE).create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        h.assertTrue(z instanceof ZborgMob && ZborgFaction.affiliated(z), "zuckerborg zombie is affiliated");
        h.assertTrue(!ZborgFaction.affiliated(EntityTypes.ZOMBIE.create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND)), "vanilla zombie is not affiliated");
        for (EntityType<?> t : ZborgEntities.ZBORG_OF.values()) {
            var e = t.create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            h.assertTrue(e != null, "create " + t);
        }
        h.succeed();
    }

    static void zcuDisable(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos abs = h.absolutePos(new BlockPos(1, 2, 1));
        sl.setBlockAndUpdate(abs, ModBlocks.ZCU_BEACON.get().defaultBlockState());
        var cfg = ZuckerwarsConfig.DISABLE_ZCU_DIMENSION;
        boolean prev = cfg.get();
        try {
            cfg.set(true);
            ZcuPortals.Result r = ZcuPortals.open(sl, abs);
            h.assertTrue(r == ZcuPortals.Result.DISABLED, "disabled toggle refuses the portal: " + r);
            h.assertTrue(ZcuPortals.get(sl.getServer()).portalAt(sl, abs) == null, "no portal stored while disabled");
            cfg.set(false);
            ZcuPortals.Result r2 = ZcuPortals.open(sl, abs);
            h.assertTrue(r2 != ZcuPortals.Result.DISABLED, "enabled toggle does not report disabled: " + r2);
        } finally {
            cfg.set(prev);
            ZcuPortals.onBeaconRemoved(sl, abs);
            sl.removeBlock(abs, false);
        }
        h.succeed();
    }

    private Update7GameTests() {}
}
