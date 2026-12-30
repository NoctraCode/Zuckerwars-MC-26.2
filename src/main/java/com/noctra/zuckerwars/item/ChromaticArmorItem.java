package com.noctra.zuckerwars.item;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

/** update17: Chromatic Aberration armor piece. Netherite stats, custom equipment asset (transparent vanilla layers; the 3D model is drawn by ChromaticArmorLayer). */
public class ChromaticArmorItem extends Item {
    public static final ResourceKey<EquipmentAsset> ASSET = ResourceKey.create(EquipmentAssets.ROOT_ID,
        Identifier.fromNamespaceAndPath("zuckerwars", "chromatic_aberration"));

    public static final ArmorMaterial MATERIAL = new ArmorMaterial(
        ArmorMaterials.NETHERITE.durability(), ArmorMaterials.NETHERITE.defense(), ArmorMaterials.NETHERITE.enchantmentValue(),
        ArmorMaterials.NETHERITE.equipSound(), ArmorMaterials.NETHERITE.toughness(), ArmorMaterials.NETHERITE.knockbackResistance(),
        ArmorMaterials.NETHERITE.repairIngredient(), ASSET);

    public final ArmorType type;

    public ChromaticArmorItem(ArmorType type, Properties props) {
        super(props);
        this.type = type;
    }

    public static Properties properties(Properties p, ArmorType type) {
        return p.humanoidArmor(MATERIAL, type).fireResistant();
    }

    public String tooltipKey() {
        return switch (this.type) {
            case HELMET -> "tooltip.zuckerwars.chromatic_aberration_helmet.desc";
            case CHESTPLATE -> "tooltip.zuckerwars.chromatic_aberration_chestplate.desc";
            case LEGGINGS -> "tooltip.zuckerwars.chromatic_aberration_leggings.desc";
            case BOOTS -> "tooltip.zuckerwars.chromatic_aberration_rocket_boots.desc";
            default -> "tooltip.zuckerwars.chromatic_aberration_helmet.desc";
        };
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        out.accept(Component.translatable(tooltipKey()).withStyle(ChatFormatting.AQUA));
    }

    /** Smithing template item with Chromatic Aberration tooltips. */
    public static SmithingTemplateItem template(Properties props) {
        return new SmithingTemplateItem(
            Component.translatable("item.zuckerwars.chromatic_upgrade_smithing_template.applies_to"),
            Component.translatable("item.zuckerwars.chromatic_upgrade_smithing_template.ingredients"),
            Component.translatable("item.zuckerwars.chromatic_upgrade_smithing_template.base_slot"),
            Component.translatable("item.zuckerwars.chromatic_upgrade_smithing_template.additions_slot"),
            List.of(Identifier.withDefaultNamespace("container/slot/helmet"), Identifier.withDefaultNamespace("container/slot/chestplate"),
                Identifier.withDefaultNamespace("container/slot/leggings"), Identifier.withDefaultNamespace("container/slot/boots")),
            List.of(Identifier.withDefaultNamespace("container/slot/diamond")),
            props);
    }
}
