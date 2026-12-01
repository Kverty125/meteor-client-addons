package dev.kverty.addons;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import java.util.Map;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class StorageSurvey extends Module {
    public record Candidate(int chunkX, int chunkZ, int containers, long distanceSquared, boolean cached) {}

    private record Chunk(int x, int z) {}

    private static final Color MARKER_FILL = new Color(77, 212, 200, 30);
    private static final Color MARKER_LINE = new Color(77, 212, 200, 210);

    private final Setting<Boolean> worldMarkers = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("world-markers")
        .description("Highlight each known storage block within 96 blocks.")
        .defaultValue(false).build());

    private final Setting<Integer> minimum = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("min-containers")
        .description("Minimum number of storage blocks in a chunk.")
        .defaultValue(3).range(1, 128).sliderRange(1, 32).build());

    private final Setting<Boolean> showHistory = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("show-cached-chunks")
        .description("Include the last known contents of chunks unloaded in this session.")
        .defaultValue(true).build());

    private final LinkedHashMap<Chunk, Integer> history = new LinkedHashMap<>(128, 0.75f, true);
    private final ArrayDeque<String> journal = new ArrayDeque<>();
    private Set<Chunk> loaded = Set.of();
    private List<BlockPos> renderPositions = List.of();
    private List<Candidate> candidates = List.of();
    private ClientWorld scannedWorld;
    private int delay;

    public StorageSurvey() {
        super(ExplorationAddon.CATEGORY, "storage-survey", "Ranks loaded chunks by known storage blocks.");
    }

    public List<Candidate> candidates() {
        return isActive() && mc.world != null && mc.world == scannedWorld ? candidates : List.of();
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        var list = theme.verticalList();
        var summary = list.add(theme.label("Session journal")).widget();
        var rows = list.add(theme.verticalList()).widget();
        Runnable refresh = () -> {
            summary.set("Session journal | " + history.size() + " tracked chunks");
            rows.clear();
            journal.forEach(line -> rows.add(theme.label(line)));
        };
        list.add(theme.button("Refresh journal")).widget().action = refresh;
        refresh.run();
        return list;
    }

    private void log(String action, Chunk chunk) {
        if (journal.size() == 12) journal.removeLast();
        journal.addFirst(action + " " + chunk.x() + ", " + chunk.z());
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!worldMarkers.get() || mc.world != scannedWorld) return;
        for (BlockPos pos : renderPositions) {
            event.renderer.box(new Box(pos), MARKER_FILL, MARKER_LINE, ShapeMode.Both, 0);
        }
    }

    private void reset() {
        candidates = List.of();
        renderPositions = List.of();
        loaded = Set.of();
        journal.clear();
        history.clear();
        scannedWorld = null;
        delay = 0;
    }

    @Override
    public void onDeactivate() {
        reset();
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        reset();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        ClientWorld world = mc.world;
        if (world == null || mc.player == null) {
            reset();
            return;
        }
        if (world != scannedWorld) reset();
        if (delay-- > 0) return;
        delay = 19;

        BlockPos player = mc.player.getBlockPos();
        Map<Chunk, Integer> counts = new HashMap<>();
        Set<Chunk> current = new HashSet<>();
        for (var chunk : Utils.chunks()) {
            var pos = chunk.getPos();
            current.add(new Chunk(pos.x, pos.z));
        }
        List<BlockPos> positions = new ArrayList<>();
        for (var entity : Utils.blockEntities()) {
            if (!(entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity
                || entity instanceof ShulkerBoxBlockEntity)) continue;
            BlockPos pos = entity.getPos();
            Chunk chunk = new Chunk(pos.getX() >> 4, pos.getZ() >> 4);
            counts.merge(chunk, 1, Integer::sum);
            if (worldMarkers.get() && pos.getSquaredDistance(player) <= 96 * 96) positions.add(pos.toImmutable());
        }

        positions.sort(Comparator.comparingDouble(pos -> pos.getSquaredDistance(player)));
        renderPositions = List.copyOf(positions.subList(0, Math.min(256, positions.size())));

        for (Chunk chunk : loaded) {
            if (!current.contains(chunk)) log("Unloaded", chunk);
        }
        for (Chunk chunk : current) {
            if (!loaded.contains(chunk)) log("Loaded", chunk);
            history.put(chunk, counts.getOrDefault(chunk, 0));
        }
        while (history.size() > 4096) history.pollFirstEntry();
        loaded = current;

        List<Candidate> matches = new ArrayList<>();
        for (var entry : (showHistory.get() ? history : counts).entrySet()) {
            if (entry.getValue() < minimum.get()) continue;
            Chunk chunk = entry.getKey();
            boolean cached = !current.contains(chunk);
            long dx = (long) chunk.x() * 16 + 8 - player.getX();
            long dz = (long) chunk.z() * 16 + 8 - player.getZ();
            matches.add(new Candidate(chunk.x(), chunk.z(), entry.getValue(), dx * dx + dz * dz, cached));
        }

        matches.sort(Comparator.comparing(Candidate::cached)
            .thenComparing(Comparator.comparingInt(Candidate::containers).reversed())
            .thenComparingLong(Candidate::distanceSquared)
            .thenComparingInt(Candidate::chunkX).thenComparingInt(Candidate::chunkZ));
        candidates = List.copyOf(matches.subList(0, Math.min(5, matches.size())));
        scannedWorld = world;
    }
}
