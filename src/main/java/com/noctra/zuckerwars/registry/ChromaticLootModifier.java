package com.noctra.zuckerwars.registry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.config.ZuckerwarsConfig;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Adds the Chromatic Smithing Template to End City / End Ship chests using the server config chance. */
public final class ChromaticLootModifier extends LootModifier {
    public static final Identifier END_CITY = Identifier.withDefaultNamespace("chests/end_city_treasure");
    public static final MapCodec<ChromaticLootModifier> CODEC =
        RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, ChromaticLootModifier::new));

    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> SERIALIZERS =
        DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Zuckerwars.MODID);
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<ChromaticLootModifier>> TYPE =
        SERIALIZERS.register("chromatic_end_city_template", () -> CODEC);

    public ChromaticLootModifier(LootItemCondition[] conditions, int priority) {
        super(conditions, priority);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (END_CITY.equals(context.getQueriedLootTableId())) {
            double chance = ZuckerwarsConfig.endShipTemplateChance();
            if (chance >= 1.0 || (chance > 0.0 && context.getRandom().nextDouble() < chance)) {
                generatedLoot.add(new ItemStack(ModItems.CHROMATIC_UPGRADE_SMITHING_TEMPLATE.get()));
            }
        }
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
