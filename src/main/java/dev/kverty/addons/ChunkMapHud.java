package dev.kverty.addons;

import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.MinecraftClient;

public final class ChunkMapHud extends HudElement {
    public static final HudElementInfo<ChunkMapHud> INFO = new HudElementInfo<>(
        ExplorationAddon.HUD_GROUP, "chunk-map", "Shows nearby chunks observed by Storage Survey.", ChunkMapHud::new);

    private static final Color BACKGROUND = new Color(12, 22, 34, 225);
    private static final Color UNKNOWN = new Color(32, 49, 65, 230);
    private static final Color LOADED = new Color(72, 131, 203);
    private static final Color CLUES = new Color(77, 212, 200);
    private static final Color CACHED = new Color(225, 160, 70);
    private static final int PADDING = 6;
    private static final int RADIUS = 5;
    private static final int CELL = 11;
    private static final int MAP_SIZE = (RADIUS * 2 + 1) * CELL;

    public ChunkMapHud() {
        super(INFO);
        setSize(MAP_SIZE + PADDING * 2, MAP_SIZE + PADDING * 2);
    }

    @Override
    public void render(HudRenderer renderer) {
        StorageSurvey survey = Modules.get().get(StorageSurvey.class);
        var player = MinecraftClient.getInstance().player;
        String title = player == null ? "Chunk Map"
            : "Chunk Map  " + (player.getBlockX() >> 4) + ", " + (player.getBlockZ() >> 4);
        String status = player == null ? "Join a world"
            : survey.isActive() ? "" : "Enable Storage Survey";
        double line = renderer.textHeight(true) + 2;
        double width = Math.max(MAP_SIZE, Math.max(renderer.textWidth(title, true), renderer.textWidth(status, true)));
        int left = x + PADDING;
        double top = y + PADDING + line;
        double legend = top + MAP_SIZE + PADDING;
        setSize(width + PADDING * 2, MAP_SIZE + PADDING * 3 + line * (status.isEmpty() ? 3 : 4));
        renderer.quad(x, y, getWidth(), getHeight(), BACKGROUND);
        renderer.text(title, left, y + PADDING, Color.WHITE, true);

        int centerX = player == null ? 0 : player.getBlockX() >> 4;
        int centerZ = player == null ? 0 : player.getBlockZ() >> 4;
        for (int dz = -RADIUS; dz <= RADIUS; dz++) {
            for (int dx = -RADIUS; dx <= RADIUS; dx++) {
                Color color = player == null ? UNKNOWN : switch (survey.chunkStatus(centerX + dx, centerZ + dz)) {
                    case UNKNOWN -> UNKNOWN;
                    case LOADED -> LOADED;
                    case CLUES -> CLUES;
                    case CACHED -> CACHED;
                };
                renderer.quad(left + (dx + RADIUS) * CELL, top + (dz + RADIUS) * CELL, CELL - 1, CELL - 1, color);
            }
        }
        if (player != null) {
            renderer.quad(left + RADIUS * CELL + 3, top + RADIUS * CELL + 3, 4, 4, Color.WHITE);
        }
        drawLegend(renderer, left, legend, LOADED, "Loaded");
        drawLegend(renderer, left + 63, legend, CLUES, "Clues");
        drawLegend(renderer, left, legend + line, CACHED, "Cached");
        drawLegend(renderer, left + 63, legend + line, UNKNOWN, "Unknown");
        if (!status.isEmpty()) renderer.text(status, left, legend + line * 2, Color.WHITE, true);
    }

    private static void drawLegend(HudRenderer renderer, double x, double y, Color color, String label) {
        renderer.quad(x, y + 3, 6, 6, color);
        renderer.text(label, x + 9, y, Color.WHITE, true);
    }
}
