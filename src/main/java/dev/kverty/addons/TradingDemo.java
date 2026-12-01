package dev.kverty.addons;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

public final class TradingDemo extends Module {
    private final Setting<Integer> maximumPrice = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("max-price").description("Maximum simulated purchase price.")
        .defaultValue(1000).min(1).sliderRange(1, 2000).build());

    private final Setting<Integer> minimumProfit = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("min-profit").description("Minimum simulated profit per trade.")
        .defaultValue(100).min(0).sliderRange(0, 500).build());

    private AuctionSimulation simulation = new AuctionSimulation();
    private int elapsed;

    public TradingDemo() {
        super(ExplorationAddon.CATEGORY, "trading-demo", "Simulates an auction scanner in single-player.");
    }

    @Override
    public void onActivate() {
        elapsed = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.getServer() == null || mc.world == null || ++elapsed < 100) return;
        elapsed = 0;
        info("%s | Balance: %d", step(), simulation.balance());
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        var list = theme.verticalList();
        var summary = list.add(theme.label(summary())).widget();
        var result = list.add(theme.label("Sample listings. All balances are simulated.")).widget();
        list.add(theme.button("Scan next listing")).widget().action = () -> {
            result.set(mc.getServer() == null ? "Open a single-player world" : step());
            summary.set(summary());
        };
        list.add(theme.button("Reset demo")).widget().action = () -> {
            simulation = new AuctionSimulation();
            elapsed = 0;
            result.set("Demo reset");
            summary.set(summary());
        };
        return list;
    }

    private String step() {
        return simulation.step(maximumPrice.get(), minimumProfit.get());
    }

    private String summary() {
        return "Demo balance: " + simulation.balance() + " | Orders: " + simulation.orders();
    }

}
