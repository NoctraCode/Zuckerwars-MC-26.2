package com.noctra.zuckerwars.client;

import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Entry screen for NeoForge's built-in config UI. update4: exactly two files - Client (zuckerwars-client.toml: graphics and audio,
 * this computer only) first, then Server (zuckerwars-server.toml: every gameplay value, per world, synced to clients). Each button
 * opens the stock {@link ConfigurationScreen.ConfigurationSectionScreen} (editing, per-option reset/undo, validation, saving; in
 * singleplayer the server file is the world's serverconfig). Server values are read-only while connected to a remote server
 * (the server owns them). "Reset all" restores the client file and, when editable, the server file.
 */
public class ZuckerwarsConfigScreen extends OptionsSubScreen {
    private static final String LANG = "neoforge.configuration.uitext.";
    private final ModContainer mod;

    public ZuckerwarsConfigScreen(ModContainer mod, Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable(mod.getModId() + ".configuration.title"));
        this.mod = mod;
    }

    static Component tr(ModConfig c, String suffix, String fallback) {
        String key = c.getModId() + ".configuration.section." + c.getFileName().replaceAll("[^a-zA-Z0-9]+", ".").replaceFirst("^\\.", "").replaceFirst("\\.$", "").toLowerCase(Locale.ENGLISH) + suffix;
        return Component.translatableWithFallback(key, Component.translatable(fallback).getString());
    }

    /** True while playing on a remote server: its synced server config is read-only here. */
    static boolean remoteServer(Minecraft mc) { return mc.getSingleplayerServer() == null && mc.getConnection() != null; }

    @Override
    protected void addOptions() {
        if (list == null) return;
        for (ModConfig.Type type : new ModConfig.Type[] {ModConfig.Type.CLIENT, ModConfig.Type.SERVER}) {
            for (ModConfig modConfig : ModConfigs.getConfigSet(type)) {
                if (!modConfig.getModId().equals(mod.getModId())) continue;
                String t = type.name().toLowerCase(Locale.ROOT);
                Component title = tr(modConfig, ".title", LANG + "title." + t);
                Button btn = Button.builder(Component.translatable(LANG + "section", tr(modConfig, "", LANG + "type." + t)),
                        b -> minecraft.gui.setScreen(new ConfigurationScreen.ConfigurationSectionScreen(this, type, modConfig, title)))
                    .width(ConfigurationScreen.BIG_BUTTON_WIDTH).build();
                MutableComponent tip = Component.empty();
                if (type == ModConfig.Type.SERVER && remoteServer(minecraft)) {
                    tip.append(Component.translatable("zuckerwars.configuration.server_read_only")).append(Component.literal("\n\n"));
                    btn.active = false;
                } else if (!((ModConfigSpec) modConfig.getSpec()).isLoaded()) {
                    tip.append(type == ModConfig.Type.SERVER ? Component.translatable("zuckerwars.configuration.server_not_loaded") : ConfigurationScreen.TOOLTIP_CANNOT_EDIT_NOT_LOADED).append(Component.literal("\n\n"));
                    btn.active = false;
                }
                tip.append(Component.translatable("zuckerwars.configuration.section_tip." + t)).append(Component.literal("\n\n"));
                tip.append(Component.translatable(LANG + "filenametooltip", modConfig.getFileName()).withStyle(ChatFormatting.GRAY));
                btn.setTooltip(Tooltip.create(tip));
                list.addSmall(btn, null);
            }
        }
        Button reset = Button.builder(Component.translatable("zuckerwars.configuration.reset_all_button"), b -> {
                boolean c = com.noctra.zuckerwars.config.ZuckerwarsClientConfig.resetAllIfLoaded();
                boolean s = !remoteServer(minecraft) && com.noctra.zuckerwars.config.ZuckerwarsConfig.resetAllIfLoaded();
                b.setMessage(Component.translatable(s ? "zuckerwars.configuration.reset_done_both" : c ? "zuckerwars.configuration.reset_done_client" : "zuckerwars.configuration.reset_all_button"));
            }).width(ConfigurationScreen.BIG_BUTTON_WIDTH).build();
        reset.setTooltip(Tooltip.create(Component.translatable("zuckerwars.configuration.reset_all_button.tooltip")));
        list.addSmall(reset, null);
    }
}
