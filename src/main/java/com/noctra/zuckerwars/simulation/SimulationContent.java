package com.noctra.zuckerwars.simulation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * update7 "the simulation": simulated variants of the vanilla blocks and items, registered programmatically.
 * Every vanilla minecraft: block (except air) gets zuckerwars:simulated_<name>, built from the same block class with a copy of
 * its properties, so shapes, state properties and behaviour match. Blocks with block entities (chests, furnaces, signs...) become
 * plain blocks with the same properties and a copied collision shape (no inventory / text), which keeps them crash-free.
 * Every vanilla minecraft: item gets zuckerwars:simulated_<name> (block items place the simulated block).
 * All of them carry the hidden "the simulation" tag (tags block/item zuckerwars:the_simulation).
 */
public final class SimulationContent {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String PREFIX = "simulated_";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Zuckerwars.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Zuckerwars.MODID);

    /** vanilla block -> simulated block (filled during registration). */
    public static final Map<Block, Block> SIM_OF_BLOCK = new IdentityHashMap<>();
    public static final Map<Block, Block> VANILLA_OF_SIM = new IdentityHashMap<>();
    public static final Map<Item, Item> SIM_OF_ITEM = new IdentityHashMap<>();
    public static final List<String> BLOCK_NAMES = new ArrayList<>();
    public static final List<String> ITEM_NAMES = new ArrayList<>();
    static final Map<String, Integer> FALLBACKS = new LinkedHashMap<>();

    public static void register(IEventBus bus) {
        for (Block b : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(b);
            if (id == null || !id.getNamespace().equals("minecraft")) continue;
            if (b == Blocks.AIR || b == Blocks.CAVE_AIR || b == Blocks.VOID_AIR) continue;
            String name = PREFIX + id.getPath();
            BLOCKS.register(name, () -> createBlock(b, id));
            BLOCK_NAMES.add(name);
        }
        for (Item it : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(it);
            if (id == null || !id.getNamespace().equals("minecraft")) continue;
            if (it == net.minecraft.world.item.Items.AIR) continue;
            String name = PREFIX + id.getPath();
            ITEMS.register(name, () -> createItem(it, id));
            ITEM_NAMES.add(name);
        }
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(SimulationContent::link));
    }

    static void link() {
        for (Block b : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(b);
            if (id == null || !id.getNamespace().equals("minecraft") || b == Blocks.AIR || b == Blocks.CAVE_AIR || b == Blocks.VOID_AIR) continue;
            Block sim = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, PREFIX + id.getPath()));
            if (sim == null || sim == Blocks.AIR) continue;
            SIM_OF_BLOCK.put(b, sim);
            VANILLA_OF_SIM.put(sim, b);
        }
        for (Item it : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(it);
            if (id == null || !id.getNamespace().equals("minecraft")) continue;
            Item sim = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, PREFIX + id.getPath()));
            if (sim != null && sim != net.minecraft.world.item.Items.AIR) SIM_OF_ITEM.put(it, sim);
        }
        LOGGER.info("[Zuckerwars] Simulation content: {} simulated blocks, {} simulated items, fallbacks {}", SIM_OF_BLOCK.size(), SIM_OF_ITEM.size(), FALLBACKS);
    }

    /** Simulated version of a block state (same state properties when the class matches), or the state itself. */
    public static BlockState simulated(BlockState s) {
        Block sim = SIM_OF_BLOCK.get(s.getBlock());
        if (sim == null) return s;
        try {
            BlockState out = sim.defaultBlockState();
            for (var p : s.getProperties()) {
                if (out.hasProperty(p)) out = copyProp(out, s, p);
            }
            return out;
        } catch (Throwable t) {
            return sim.defaultBlockState();
        }
    }

    static <T extends Comparable<T>> BlockState copyProp(BlockState out, BlockState in, net.minecraft.world.level.block.state.properties.Property<T> p) {
        return out.setValue(p, in.getValue(p));
    }

    public static boolean isSimulated(BlockState s) { return VANILLA_OF_SIM.containsKey(s.getBlock()); }

    // ------------------------------------------------------------------ construction

    static BlockBehaviour.Properties copyBlockProps(Block b, ResourceKey<Block> newId) {
        try {
            BlockBehaviour.Properties src = b.properties();
            Constructor<BlockBehaviour.Properties> c = BlockBehaviour.Properties.class.getDeclaredConstructor();
            c.setAccessible(true);
            BlockBehaviour.Properties dst = c.newInstance();
            for (Field f : BlockBehaviour.Properties.class.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                f.set(dst, f.get(src));
            }
            dst.setId(newId);
            sanitize(dst, b.defaultBlockState());
            // simulated blocks drop themselves (their vanilla loot tables point at vanilla items)
            dst.overrideLootTable(java.util.Optional.of(ResourceKey.create(Registries.LOOT_TABLE,
                Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "blocks/" + newId.identifier().getPath()))));
            return dst;
        } catch (Throwable t) {
            return BlockBehaviour.Properties.of().setId(newId);
        }
    }


    /**
     * Property callbacks copied from the vanilla block read vanilla-only state properties (e.g. LIT) off the state they get.
     * Evaluate them on the vanilla default state instead so a simulated state never throws.
     */
    @SuppressWarnings("unchecked")
    static void sanitize(BlockBehaviour.Properties dst, BlockState def) {
        try {
            for (Field f : BlockBehaviour.Properties.class.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                Object v = f.get(dst);
                if (v instanceof java.util.function.ToIntFunction<?> fn) {
                    int val;
                    try { val = ((java.util.function.ToIntFunction<BlockState>) fn).applyAsInt(def); } catch (Throwable t) { val = 0; }
                    final int fv = val;
                    f.set(dst, (java.util.function.ToIntFunction<BlockState>) st -> fv);
                } else if (v instanceof java.util.function.Function<?, ?> fn && f.getName().equals("mapColor")) {
                    Object val;
                    try { val = ((java.util.function.Function<BlockState, Object>) fn).apply(def); } catch (Throwable t) { val = net.minecraft.world.level.material.MapColor.NONE; }
                    final Object fv = val;
                    f.set(dst, (java.util.function.Function<BlockState, Object>) st -> fv);
                } else if (v instanceof java.util.function.Predicate<?> fn && f.getName().equals("emissiveRendering")) {
                    boolean val;
                    try { val = ((java.util.function.Predicate<BlockState>) fn).test(def); } catch (Throwable t) { val = false; }
                    final boolean fv = val;
                    f.set(dst, (java.util.function.Predicate<BlockState>) st -> fv);
                } else if (f.getType() == BlockBehaviour.StatePredicate.class && v != null) {
                    BlockBehaviour.StatePredicate sp = (BlockBehaviour.StatePredicate) v;
                    f.set(dst, (BlockBehaviour.StatePredicate) (st, l, pos) -> { try { return sp.test(def, l, pos); } catch (Throwable t) { return false; } });
                } else if (f.getType() == BlockBehaviour.StateArgumentPredicate.class && v != null) {
                    BlockBehaviour.StateArgumentPredicate<Object> sp = (BlockBehaviour.StateArgumentPredicate<Object>) v;
                    f.set(dst, (BlockBehaviour.StateArgumentPredicate<Object>) (st, l, pos, a) -> { try { return sp.test(def, l, pos, a); } catch (Throwable t) { return false; } });
                } else if (f.getType() == BlockBehaviour.PostProcess.class) {
                    f.set(dst, (BlockBehaviour.PostProcess) (st, l, pos) -> null);
                } else if (f.getType().getSimpleName().equals("OffsetFunction")) {
                    f.set(dst, null);
                }
            }
        } catch (Throwable ignored) {}
    }

    static Block createBlock(Block vanilla, Identifier vid) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, PREFIX + vid.getPath()));
        BlockBehaviour.Properties props = copyBlockProps(vanilla, key);
        Class<?> cls = vanilla.getClass();
        if (!(vanilla instanceof EntityBlock) && !(vanilla instanceof net.minecraft.world.level.block.FlowerPotBlock) && !cls.isAnonymousClass()) {
            Block made = tryConstruct(cls, vanilla, props);
            if (made != null) return made;
        }
        FALLBACKS.merge(cls.getSimpleName(), 1, Integer::sum);
        return new SimulatedPlainBlock(props, vanilla);
    }

    static Block tryConstruct(Class<?> cls, Block vanilla, BlockBehaviour.Properties props) {
        for (Constructor<?> c : cls.getDeclaredConstructors()) {
            Class<?>[] pt = c.getParameterTypes();
            if (pt.length == 0 || pt[pt.length - 1] != BlockBehaviour.Properties.class) continue;
            Object[] args = new Object[pt.length];
            args[pt.length - 1] = props;
            boolean ok = true;
            for (int i = 0; i < pt.length - 1 && ok; i++) {
                Object v = findField(vanilla, pt[i]);
                if (v == null && !pt[i].isPrimitive()) ok = false;
                if (v == null && pt[i].isPrimitive()) v = defaultPrim(pt[i]);
                args[i] = v;
            }
            if (!ok) continue;
            try {
                c.setAccessible(true);
                return (Block) c.newInstance(args);
            } catch (Throwable t) {
                // try next constructor
            }
        }
        return null;
    }

    static Object defaultPrim(Class<?> t) {
        if (t == boolean.class) return false;
        if (t == float.class) return 0f;
        if (t == double.class) return 0d;
        if (t == long.class) return 0L;
        return 0;
    }

    /** A field of the wanted type (or subtype) on the object or its superclasses. Stairs store a Block; give its default state. */
    static Object findField(Object o, Class<?> want) {
        for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(o);
                    if (v == null) continue;
                    if (want.isInstance(v)) return v;
                    if (want == BlockState.class && v instanceof Block b) return b.defaultBlockState();
                } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    static Item createItem(Item vanilla, Identifier vid) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Zuckerwars.MODID, PREFIX + vid.getPath()));
        try {
            if (vanilla instanceof BlockItem bi) {
                Block vb = bi.getBlock();
                Block sim = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Zuckerwars.MODID, PREFIX + BuiltInRegistries.BLOCK.getKey(vb).getPath()));
                Item.Properties p = new Item.Properties().setId(key).useBlockDescriptionPrefix();
                if (sim != null && sim != Blocks.AIR && sim != vb) return new BlockItem(sim, p);
                return new Item(new Item.Properties().setId(key));
            }
            Item.Properties p = copyItemProps(vanilla, key);
            Class<?> cls = vanilla.getClass();
            if (!cls.isAnonymousClass()) {
                for (Constructor<?> c : cls.getDeclaredConstructors()) {
                    Class<?>[] pt = c.getParameterTypes();
                    if (pt.length >= 1 && pt[pt.length - 1] == Item.Properties.class) {
                        Object[] args = new Object[pt.length];
                        args[pt.length - 1] = p;
                        boolean ok = true;
                        for (int i = 0; i < pt.length - 1 && ok; i++) {
                            Object v = findField(vanilla, pt[i]);
                            if (v == null) { if (pt[i].isPrimitive()) v = defaultPrim(pt[i]); else ok = false; }
                            args[i] = v;
                        }
                        if (!ok) continue;
                        try { c.setAccessible(true); return (Item) c.newInstance(args); } catch (Throwable ignored) {}
                    }
                }
            }
            return new Item(p);
        } catch (Throwable t) {
            return new Item(new Item.Properties().setId(key));
        }
    }

    static Item.Properties copyItemProps(Item vanilla, ResourceKey<Item> key) {
        Item.Properties p = new Item.Properties().setId(key);
        try {
            var comps = vanilla.components();
            Integer stack = comps.get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE);
            if (stack != null) p.stacksTo(stack);
            var rarity = comps.get(net.minecraft.core.component.DataComponents.RARITY);
            if (rarity != null) p.rarity(rarity);
            Integer dmg = comps.get(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
            if (dmg != null) p.durability(dmg);
            var food = comps.get(net.minecraft.core.component.DataComponents.FOOD);
            if (food != null) p.food(food);
        } catch (Throwable ignored) {}
        return p;
    }

    private SimulationContent() {}
}
