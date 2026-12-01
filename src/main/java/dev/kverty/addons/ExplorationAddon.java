package dev.kverty.addons;

import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class ExplorationAddon extends MeteorAddon {
    public static final Category CATEGORY = new Category("Donut");
    public static final HudGroup HUD_GROUP = new HudGroup("Donut");

    @Override
    public void onInitialize() {
        Modules.get().add(new StorageSurvey());
        Modules.get().add(new TradingDemo());
        Modules.get().add(new AuctionWatch());
        Modules.get().add(new AutoSell());
        Modules.get().add(new CommandBinds());
        Hud.get().register(StorageHud.INFO);
        Hud.get().register(ChunkMapHud.INFO);
        com.mojang.logging.LogUtils.getLogger().info("Meteor Client Addons initialized");
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "dev.kverty.addons";
    }
}
