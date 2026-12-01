package dev.kverty.addons;

import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import org.lwjgl.glfw.GLFW;

public final class CommandBinds extends Module {
    public CommandBinds() {
        super(ExplorationAddon.CATEGORY, "command-binds", "Runs a chat command when a bound key is released.");
        addSlot("First", "/rtp", Keybind.fromKey(GLFW.GLFW_KEY_R));
        addSlot("Second", "", Keybind.none());
        addSlot("Third", "", Keybind.none());
    }

    private void addSlot(String name, String initialCommand, Keybind initialKey) {
        var group = settings.createGroup(name);
        Setting<String> command = group.add(new StringSetting.Builder()
            .name("command")
            .description("A server command, with or without the leading slash.")
            .defaultValue(initialCommand).build());
        group.add(new KeybindSetting.Builder()
            .name("key")
            .description("Key or mouse button that runs this command.")
            .defaultValue(initialKey)
            .action(() -> send(command.get())).build());
    }

    private void send(String value) {
        if (mc.currentScreen != null || mc.player == null) return;
        var connection = mc.getNetworkHandler();
        if (connection == null) return;

        String command = value.strip();
        if (command.startsWith("/")) command = command.substring(1).stripLeading();
        if (command.isEmpty() || command.chars().anyMatch(Character::isISOControl)) return;
        connection.sendChatCommand(command);
    }
}
