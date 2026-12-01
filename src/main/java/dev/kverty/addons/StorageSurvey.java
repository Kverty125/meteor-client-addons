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
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.utils.render.NametagUtils;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import org.joml.Vector3d;
import net.minecraft.item.Items;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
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
    public record Candidate(int chunkX, int chunkZ, int clues, long distanceSquared, boolean cached) {}

    private record Chunk(int x, int z) {
        static Chunk at(BlockPos pos) {
            return new Chunk(pos.getX() >> 4, pos.getZ() >> 4);
        }
    }

    private enum Kind { STORAGE, MACHINE, DISPLAY }
    private record Clue(BlockPos pos, Kind kind, String label) {}
    private record Discovery(Clue clue, String breakdown) {}

    private static final Color CARD_BACKGROUND = new Color(12, 22, 34, 235);
    private static final Color MARKER_FILL = new Color(77, 212, 200, 30);
    private static final Color MARKER_LINE = new Color(77, 212, 200, 210);

    private final Setting<Boolean> worldMarkers = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("world-markers")
        .description("Highlight each known storage block within 96 blocks.")
        .defaultValue(false).build());

    private final Setting<Integer> minimum = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("min-containers")
        .description("Minimum number of storage blocks, machines and displays in a chunk.")
        .defaultValue(3).range(1, 128).sliderRange(1, 32).build());

    private final Setting<Boolean> discoveryCards = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("discovery-cards")
        .description("Show one floating card beside an on-screen clue.")
        .defaultValue(true).build());

    private final Setting<Boolean> includeMachines = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("include-machines")
        .description("Count furnaces, hoppers, and dispensers as clues.")
        .defaultValue(true).build());

    private final Setting<Boolean> includeDisplays = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("include-displays")
        .description("Count item frames and armor stands as clues.")
        .defaultValue(true).build());

    private final Setting<Boolean> showHistory = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("show-cached-chunks")
        .description("Include the last known contents of chunks unloaded in this session.")
        .defaultValue(true).build());

    private final LinkedHashMap<Chunk, Integer> history = new LinkedHashMap<>(128, 0.75f, true);
    private final ArrayDeque<String> journal = new ArrayDeque<>();
    private Set<Chunk> loaded = Set.of();
    private List<Discovery> discoveries = List.of();
    private final Vector3d projected = new Vector3d();
    private List<BlockPos> renderPositions = List.of();
    private List<Candidate> candidates = List.of();
    private ClientWorld scannedWorld;
    private int delay;

    public StorageSurvey() {
        super(ExplorationAddon.CATEGORY, "storage-survey", "Ranks observed chunks by storage blocks, machines and displays.");
    }

    public List<Candidate> candidates() {
        return isActive() && mc.world != null && mc.world == scannedWorld ? candidates : List.of();
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        var list = theme.verticalList();
        var findings = list.add(theme.button("Open findings")).widget();
        findings.action = () -> mc.setScreen(new FindingsScreen(theme, this));
        var summary = list.add(theme.label("Session journal")).widget();
        var copyStatus = list.add(theme.label("Copy a candidate's X/Z coordinates.")).widget();
        var rows = list.add(theme.verticalList()).widget();
        Runnable refresh = () -> {
            summary.set("Session journal | " + history.size() + " tracked chunks");
            rows.clear();
            for (Candidate candidate : candidates()) {
                String coordinates = (candidate.chunkX() * 16 + 8) + " " + (candidate.chunkZ() * 16 + 8);
                var button = rows.add(theme.button("Copy " + coordinates
                    + (candidate.cached() ? " (cached)" : ""))).widget();
                button.action = () -> {
                    mc.keyboard.setClipboard(coordinates);
                    copyStatus.set("Copied " + coordinates);
                };
            }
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

    @EventHandler
    private void onCard(Render2DEvent event) {
        if (!discoveryCards.get() || mc.world != scannedWorld || mc.player == null) return;
        for (Discovery discovery : discoveries) {
            Clue clue = discovery.clue();
            BlockPos pos = clue.pos();
            projected.set(pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5);
            if (!NametagUtils.to2D(projected, 0.9, false)) continue;
            if (projected.x < 12 || projected.x > event.screenWidth - 12
                || projected.y < 30 || projected.y > event.screenHeight - 15) continue;

            long distance = Math.round(Math.sqrt(pos.getSquaredDistance(mc.player.getBlockPos())));
            drawCard(event, clue, distance, discovery.breakdown());
            break;
        }
    }

    private void drawCard(Render2DEvent event, Clue clue, long distance, String detail) {
        String title = clue.label() + "  |  " + distance + " m";
        TextRenderer text = TextRenderer.get();
        double width = Math.max(text.getWidth(title, true), text.getWidth(detail, true)) + 34;
        double line = text.getHeight(true) + 2;
        double x = -width / 2;
        double y = -2 * line - 12;
        NametagUtils.begin(projected, event.drawContext);
        Renderer2D.COLOR.begin();
        Renderer2D.COLOR.quad(x, y, width, 2 * line + 8, CARD_BACKGROUND);
        Renderer2D.COLOR.quad(x, y, 2, 2 * line + 8, MARKER_LINE);
        Renderer2D.COLOR.render();
        text.beginBig();
        text.render(title, x + 26, y + 4, MARKER_LINE, true);
        text.render(detail, x + 26, y + 4 + line, Color.WHITE, true);
        text.end();
        var icon = switch (clue.label()) {
            case "Chest" -> Items.CHEST;
            case "Barrel" -> Items.BARREL;
            case "Shulker Box" -> Items.SHULKER_BOX;
            case "Hopper" -> Items.HOPPER;
            case "Dispenser" -> Items.DISPENSER;
            case "Furnace" -> Items.FURNACE;
            case "Item Frame" -> Items.ITEM_FRAME;
            default -> Items.ARMOR_STAND;
        };
        RenderUtils.drawItem(event.drawContext, icon.getDefaultStack(), (int) x + 6, (int) y + 5, 1, false);
        NametagUtils.end(event.drawContext);
    }

    private static void addClue(List<Clue> clues, Map<Chunk, Integer> counts, BlockPos pos,
                                BlockPos player, Kind kind, String label) {
        counts.merge(Chunk.at(pos), 1, Integer::sum);
        if (pos.getSquaredDistance(player) <= 96 * 96) {
            clues.add(new Clue(pos.toImmutable(), kind, label));
        }
    }

    private void updateCards(List<Clue> clues, BlockPos player) {
        Map<Chunk, int[]> breakdowns = new HashMap<>();
        for (Clue clue : clues) {
            breakdowns.computeIfAbsent(Chunk.at(clue.pos()), key -> new int[3])[clue.kind().ordinal()]++;
        }
        clues.sort(Comparator.comparingDouble(clue -> clue.pos().getSquaredDistance(player)));
        Set<Chunk> seen = new HashSet<>();
        List<Discovery> cards = new ArrayList<>();
        for (Clue clue : clues) {
            Chunk chunk = Chunk.at(clue.pos());
            if (!seen.add(chunk)) continue;
            int[] totals = breakdowns.get(chunk);
            cards.add(new Discovery(clue, totals[0] + " storage  |  " + totals[1]
                + " machines  |  " + totals[2] + " displays"));
            if (cards.size() == 24) break;
        }
        discoveries = cards;
    }

    private void reset() {
        candidates = List.of();
        renderPositions = List.of();
        discoveries = List.of();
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
        List<Clue> clues = new ArrayList<>();
        for (var entity : Utils.blockEntities()) {
            switch (entity) {
                case ChestBlockEntity chest -> addClue(clues, counts, chest.getPos(), player, Kind.STORAGE, "Chest");
                case BarrelBlockEntity barrel -> addClue(clues, counts, barrel.getPos(), player, Kind.STORAGE, "Barrel");
                case ShulkerBoxBlockEntity box -> addClue(clues, counts, box.getPos(), player, Kind.STORAGE, "Shulker Box");
                case AbstractFurnaceBlockEntity furnace when includeMachines.get() -> addClue(clues, counts, furnace.getPos(), player, Kind.MACHINE, "Furnace");
                case HopperBlockEntity hopper when includeMachines.get() -> addClue(clues, counts, hopper.getPos(), player, Kind.MACHINE, "Hopper");
                case DispenserBlockEntity dispenser when includeMachines.get() -> addClue(clues, counts, dispenser.getPos(), player, Kind.MACHINE, "Dispenser");
                default -> {}
            }
        }
        for (var entity : world.getEntities()) {
            switch (entity) {
                case ItemFrameEntity frame when includeDisplays.get() -> addClue(clues, counts, frame.getBlockPos(), player, Kind.DISPLAY, "Item Frame");
                case ArmorStandEntity stand when includeDisplays.get() -> addClue(clues, counts, stand.getBlockPos(), player, Kind.DISPLAY, "Armor Stand");
                default -> {}
            }
        }

        updateCards(clues, player);
        renderPositions = worldMarkers.get()
            ? clues.stream().filter(clue -> clue.kind() == Kind.STORAGE).map(Clue::pos).distinct().limit(256).toList()
            : List.of();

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
            .thenComparing(Comparator.comparingInt(Candidate::clues).reversed())
            .thenComparingLong(Candidate::distanceSquared)
            .thenComparingInt(Candidate::chunkX).thenComparingInt(Candidate::chunkZ));
        candidates = List.copyOf(matches.subList(0, Math.min(5, matches.size())));
        scannedWorld = world;
    }
}
