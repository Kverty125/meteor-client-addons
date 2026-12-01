package dev.kverty.addons;

import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import net.minecraft.client.MinecraftClient;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.Color;

public final class StorageHud extends HudElement {
    public static final HudElementInfo<StorageHud> INFO = new HudElementInfo<>(
        ExplorationAddon.HUD_GROUP, "storage-survey", "Displays nearby storage clusters.", StorageHud::new);

    private static final Color BACKGROUND = new Color(12, 22, 34, 225);
    private static final Color ACCENT = new Color(77, 212, 200);
    private static final Color CACHED = new Color(225, 160, 70);
    private static final Color GRID = new Color(32, 49, 65, 230);
    private static final Color PLAYER = new Color(255, 255, 255);
    private static final int PADDING = 6;
    private static final int CELL = 7;
    private static final int RADIUS = 5;
    private static final int GRID_SIZE = (RADIUS * 2 + 1) * CELL;

    public StorageHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        StorageSurvey survey = Modules.get().get(StorageSurvey.class);
        List<String> lines = new ArrayList<>();
        lines.add("Storage Survey");
        List<StorageSurvey.Candidate> candidates = survey.candidates();
        for (StorageSurvey.Candidate candidate : candidates) {
            int x = candidate.chunkX() * 16 + 8;
            int z = candidate.chunkZ() * 16 + 8;
            lines.add(x + ", " + z + "  |  " + candidate.containers()
                + " storage  |  " + Math.round(Math.sqrt(candidate.distanceSquared())) + " m"
                + (candidate.cached() ? " | cached" : ""));
        }
        if (lines.size() == 1) lines.add(survey.isActive() ? "No clusters found" : "Module disabled");

        double width = 0;
        for (String line : lines) width = Math.max(width, renderer.textWidth(line, true));
        double lineHeight = renderer.textHeight(true) + 2;
        setSize(width + GRID_SIZE + PADDING * 3, Math.max(lines.size() * lineHeight, GRID_SIZE) + PADDING * 2);
        renderer.quad(x, y, getWidth(), getHeight(), BACKGROUND);
        renderer.quad(x, y, 2, getHeight(), ACCENT);
        drawGrid(renderer, candidates);
        for (int i = 0; i < lines.size(); i++) {
            renderer.text(lines.get(i), x + GRID_SIZE + PADDING * 2, y + PADDING + i * lineHeight,
                i == 0 ? ACCENT : Color.WHITE, true);
        }
    }

    private void drawGrid(HudRenderer renderer, List<StorageSurvey.Candidate> candidates) {
        int left = x + PADDING;
        int top = y + PADDING;
        for (int row = 0; row <= RADIUS * 2; row++) {
            for (int column = 0; column <= RADIUS * 2; column++) {
                renderer.quad(left + column * CELL, top + row * CELL, CELL - 1, CELL - 1, GRID);
            }
        }

        var player = MinecraftClient.getInstance().player;
        if (player == null) return;
        int centerX = player.getBlockPos().getX() >> 4;
        int centerZ = player.getBlockPos().getZ() >> 4;
        for (StorageSurvey.Candidate candidate : candidates) {
            int dx = candidate.chunkX() - centerX;
            int dz = candidate.chunkZ() - centerZ;
            if (Math.abs(dx) > RADIUS || Math.abs(dz) > RADIUS) continue;
            renderer.quad(left + (dx + RADIUS) * CELL, top + (dz + RADIUS) * CELL,
                CELL - 1, CELL - 1, candidate.cached() ? CACHED : ACCENT);
        }
        renderer.quad(left + RADIUS * CELL + 2, top + RADIUS * CELL + 2, 2, 2, PLAYER);
    }
}
