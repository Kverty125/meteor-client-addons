package dev.kverty.addons;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.systems.waypoints.Waypoint;
import meteordevelopment.meteorclient.systems.waypoints.Waypoints;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

final class FindingsScreen extends WindowScreen {
    private final GuiTheme gui;
    private final StorageSurvey survey;

    FindingsScreen(GuiTheme gui, StorageSurvey survey) {
        super(gui, "Survey Findings");
        this.gui = gui;
        this.survey = survey;
    }

    @Override
    public void initWidgets() {
        var client = MinecraftClient.getInstance();
        var world = client.world;
        var name = add(gui.textBox("", "Waypoint name")).expandX().widget();
        var status = add(gui.label("Waypoints use the chunk center and your current height.")).widget();
        var rows = add(gui.verticalList()).expandX().widget();
        Runnable refresh = () -> {
            rows.clear();
            var candidates = survey.candidates();
            if (candidates.isEmpty()) rows.add(gui.label("No findings. Enable Storage Survey and explore."));
            for (var candidate : candidates) {
                int x = candidate.chunkX() * 16 + 8;
                int z = candidate.chunkZ() * 16 + 8;
                String coordinates = x + " " + z;
                rows.add(gui.label(coordinates + "  |  " + candidate.clues() + " clues"
                    + (candidate.cached() ? "  |  cached" : "")));
                var actions = rows.add(gui.horizontalList()).widget();
                actions.add(gui.button("Copy X/Z")).widget().action = () -> {
                    client.keyboard.setClipboard(coordinates);
                    status.set("Copied " + coordinates);
                };
                actions.add(gui.button("Save waypoint")).widget().action = () -> {
                    if (world == null || client.world != world || client.player == null) {
                        status.set("Reopen findings in the current world.");
                        return;
                    }
                    String label = name.get().strip();
                    if (label.isEmpty()) label = "Survey " + coordinates;
                    Waypoints.get().add(new Waypoint.Builder().name(label).icon("diamond")
                        .pos(new BlockPos(x, client.player.getBlockPos().getY(), z))
                        .dimension(PlayerUtils.getDimension()).build());
                    status.set("Saved " + label);
                };
            }
        };
        add(gui.button("Refresh")).widget().action = refresh;
        refresh.run();
    }
}
