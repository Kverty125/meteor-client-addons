package dev.kverty.addons;

import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

public final class DiscoveryGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.options.getViewDistance().setValue(3);
            client.options.getSimulationDistance().setValue(5);
            client.options.getMaxFps().setValue(20);
        });
        try (var singleplayer = context.worldBuilder().create()) {
            var server = singleplayer.getServer();
            server.runCommand("forceload add 0 0");
            server.runCommand("gamemode creative @a");
            server.runCommand("tp @a 5.5 220 4.5 0 9");
            context.waitTicks(25);
            server.runCommand("fill 1 219 1 12 219 13 minecraft:polished_deepslate");
            server.runCommand("setblock 5 220 8 minecraft:barrel");
            server.runCommand("setblock 6 220 8 minecraft:chest");
            server.runCommand("setblock 7 220 8 minecraft:shulker_box");
            server.runCommand("setblock 4 220 8 minecraft:furnace");
            server.runCommand("setblock 8 220 8 minecraft:hopper");
            server.runCommand("summon minecraft:armor_stand 4.5 220 9.5");
            server.runCommand("tp @a 5.5 220 4.5 0 9");
            context.runOnClient(client -> {
                Modules.get().get(StorageSurvey.class).enable();
                Hud.get().active = true;
                Hud.get().add(StorageHud.INFO, 10, 10);
            });
            singleplayer.getClientWorld().waitForChunksRender();
            context.waitTicks(45);
            context.runOnClient(client -> {
                boolean found = Modules.get().get(StorageSurvey.class).candidates().stream()
                    .anyMatch(candidate -> candidate.chunkX() == 0 && candidate.chunkZ() == 0 && candidate.clues() >= 6);
                if (!found) throw new AssertionError("Fixture chunk should contain at least six clues");
            });
            context.takeScreenshot("discovery-singleplayer");
        }
    }
}
