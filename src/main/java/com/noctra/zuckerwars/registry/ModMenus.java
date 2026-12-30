package com.noctra.zuckerwars.registry;

import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.block.scu.ScuBeaconMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Zuckerwars.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<ScuBeaconMenu>> SCU_BEACON = MENUS.register("scu_beacon",
        () -> new MenuType<>(ScuBeaconMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredHolder<MenuType<?>, MenuType<com.noctra.zuckerwars.block.turret.SentryTurretMenu>> SENTRY_TURRET = MENUS.register("sentry_turret",
        () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(com.noctra.zuckerwars.block.turret.SentryTurretMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<com.noctra.zuckerwars.entity.airship.AirshipMenu>> AIRSHIP = MENUS.register("airship",
        () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(com.noctra.zuckerwars.entity.airship.AirshipMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<com.noctra.zuckerwars.entity.airship.AirshipNavMenu>> AIRSHIP_NAV = MENUS.register("airship_nav",
        () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(com.noctra.zuckerwars.entity.airship.AirshipNavMenu::new));

    private ModMenus() {}
}
