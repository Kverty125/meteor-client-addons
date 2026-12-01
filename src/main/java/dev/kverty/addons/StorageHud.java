package dev.kverty.addons;

import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.Color;

public final class StorageHud extends HudElement {
    public static final HudElementInfo<StorageHud> INFO = new HudElementInfo<>(
        ExplorationAddon.HUD_GROUP, "storage-survey", "Displays nearby storage clusters.", StorageHud::new);

    private static final Color BACKGROUND = new Color(12, 22, 34, 225);
    private static final Color ACCENT = new Color(77, 212, 200);
    private static final int PADDING = 6;

    public StorageHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        StorageSurvey survey = Modules.get().get(StorageSurvey.class);
        List<String> lines = new ArrayList<>();
        lines.add("Storage Survey");
        for (StorageSurvey.Candidate candidate : survey.candidates()) {
            int x = candidate.chunkX() * 16 + 8;
            int z = candidate.chunkZ() * 16 + 8;
            lines.add(x + ", " + z + "  |  " + candidate.containers()
                + " storage  |  " + Math.round(Math.sqrt(candidate.distanceSquared())) + " m");
        }
        if (lines.size() == 1) lines.add(survey.isActive() ? "No clusters found" : "Module disabled");

        double width = 0;
        for (String line : lines) width = Math.max(width, renderer.textWidth(line, true));
        double lineHeight = renderer.textHeight(true) + 2;
        setSize(width + PADDING * 2, lines.size() * lineHeight + PADDING * 2);
        renderer.quad(x, y, getWidth(), getHeight(), BACKGROUND);
        renderer.quad(x, y, 2, getHeight(), ACCENT);
        for (int i = 0; i < lines.size(); i++) {
            renderer.text(lines.get(i), x + PADDING, y + PADDING + i * lineHeight,
                i == 0 ? ACCENT : Color.WHITE, true);
        }
    }
}
