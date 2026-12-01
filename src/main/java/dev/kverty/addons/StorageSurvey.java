package dev.kverty.addons;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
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
    public record Candidate(int chunkX, int chunkZ, int containers, long distanceSquared, BlockPos marker) {}

    private record Chunk(int x, int z) {}

    private static final Color MARKER_FILL = new Color(77, 212, 200, 30);
    private static final Color MARKER_LINE = new Color(77, 212, 200, 210);

    private final Setting<Boolean> worldMarkers = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("world-markers")
        .description("Highlight a representative container in each matching chunk.")
        .defaultValue(false).build());

    private final Setting<Integer> minimum = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("min-containers")
        .description("Minimum number of storage blocks in a chunk.")
        .defaultValue(3).range(1, 128).sliderRange(1, 32).build());

    private List<Candidate> candidates = List.of();
    private ClientWorld scannedWorld;
    private int delay;

    public StorageSurvey() {
        super(ExplorationAddon.CATEGORY, "storage-survey", "Ranks loaded chunks by known storage blocks.");
    }

    public List<Candidate> candidates() {
        return isActive() && mc.world != null && mc.world == scannedWorld ? candidates : List.of();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!worldMarkers.get()) return;
        for (Candidate candidate : candidates()) {
            event.renderer.box(new Box(candidate.marker()), MARKER_FILL, MARKER_LINE, ShapeMode.Both, 0);
        }
    }

    private void reset() {
        candidates = List.of();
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
        Map<Chunk, BlockPos> markers = new HashMap<>();
        for (var entity : Utils.blockEntities()) {
            if (!(entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity
                || entity instanceof ShulkerBoxBlockEntity)) continue;
            BlockPos pos = entity.getPos();
            Chunk chunk = new Chunk(pos.getX() >> 4, pos.getZ() >> 4);
            counts.merge(chunk, 1, Integer::sum);
            markers.merge(chunk, pos.toImmutable(), (first, second) ->
                first.getSquaredDistance(player) <= second.getSquaredDistance(player) ? first : second);
        }

        List<Candidate> matches = new ArrayList<>();
        for (var entry : counts.entrySet()) {
            if (entry.getValue() < minimum.get()) continue;
            Chunk chunk = entry.getKey();
            long dx = (long) chunk.x() * 16 + 8 - player.getX();
            long dz = (long) chunk.z() * 16 + 8 - player.getZ();
            matches.add(new Candidate(chunk.x(), chunk.z(), entry.getValue(), dx * dx + dz * dz, markers.get(chunk)));
        }

        matches.sort(Comparator.comparingInt(Candidate::containers).reversed()
            .thenComparingLong(Candidate::distanceSquared)
            .thenComparingInt(Candidate::chunkX).thenComparingInt(Candidate::chunkZ));
        candidates = List.copyOf(matches.subList(0, Math.min(5, matches.size())));
        scannedWorld = world;
    }
}
