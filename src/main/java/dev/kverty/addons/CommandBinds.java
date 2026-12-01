package dev.kverty.addons;

import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.events.meteor.KeyEvent;
import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;

public final class CommandBinds extends Module {
    private record Binding(String command, Keybind key) {}
    private record Legacy(Setting<String> command, Setting<Keybind> key) {}
    private final List<Binding> bindings = new ArrayList<>();
    private final List<Legacy> legacy = new ArrayList<>();
    private final KeybindSetting capture = new KeybindSetting.Builder().name("capture").build();

    public CommandBinds() {
        super(ExplorationAddon.CATEGORY, "command-binds", "Runs a chat command when a bound key is released.");
        addSlot("First", "", Keybind.none());
        addSlot("Second", "", Keybind.none());
        addSlot("Third", "", Keybind.none());
    }

    private void addSlot(String name, String initialCommand, Keybind initialKey) {
        var group = settings.createGroup(name);
        Setting<String> command = group.add(new StringSetting.Builder()
            .name("command")
            .description("A server command, with or without the leading slash.")
            .defaultValue(initialCommand).visible(() -> false).build());
        Setting<Keybind> key = group.add(new KeybindSetting.Builder()
            .name("key")
            .description("Key or mouse button that runs this command.")
            .defaultValue(initialKey)
            .visible(() -> false).build());
        legacy.add(new Legacy(command, key));
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        var list = theme.verticalList();
        var input = list.add(theme.textBox("", "/command")).expandX().widget();
        capture.get().reset();
        capture.widget = list.add(theme.keybind(capture.get())).widget();
        var status = list.add(theme.label("Enter a command and choose a key.")).widget();
        var rows = list.add(theme.verticalList()).expandX().widget();
        Runnable refresh = () -> refreshRows(rows, theme);
        list.add(theme.button("Add bind")).widget().action = () -> {
            String command = input.get().strip();
            String body = command.startsWith("/") ? command.substring(1).strip() : command;
            if (body.isEmpty() || command.chars().anyMatch(Character::isISOControl) || !capture.get().isSet()) {
                status.set("Enter a command and choose a key.");
                return;
            }
            bindings.removeIf(binding -> binding.key().equals(capture.get()));
            bindings.add(new Binding(command, capture.get().copy()));
            Modules.get().save();
            status.set("Saved " + capture.get() + "  " + command);
            refresh.run();
        };
        refresh.run();
        return list;
    }

    private void refreshRows(meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList rows, GuiTheme theme) {
        rows.clear();
        for (var binding : bindings) {
            var row = rows.add(theme.horizontalList()).widget();
            row.add(theme.label(binding.key() + "  " + binding.command()));
            row.add(theme.button("Remove")).widget().action = () -> {
                bindings.remove(binding);
                Modules.get().save();
                refreshRows(rows, theme);
            };
        }
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (event.action == KeyAction.Release) run(true, event.key(), event.modifiers());
    }

    @EventHandler
    private void onMouse(MouseClickEvent event) {
        if (event.action == KeyAction.Release) run(false, event.button(), 0);
    }

    private void run(boolean keyboard, int key, int modifiers) {
        if (mc.currentScreen != null || mc.player == null) return;
        for (var binding : bindings) {
            if (binding.key().matches(keyboard, key, modifiers)) {
                send(binding.command());
                return;
            }
        }
    }

    @Override
    public NbtCompound toTag() {
        var tag = super.toTag();
        if (tag == null) return null;
        var list = new NbtList();
        for (var binding : bindings) {
            var entry = new NbtCompound();
            entry.putString("command", binding.command());
            entry.put("key", binding.key().toTag());
            list.add(entry);
        }
        tag.put("bindings", list);
        return tag;
    }

    @Override
    public Module fromTag(NbtCompound tag) {
        super.fromTag(tag);
        bindings.clear();
        for (var element : tag.getListOrEmpty("bindings")) {
            if (element instanceof NbtCompound entry) {
                String command = entry.getString("command", "");
                var key = Keybind.none().fromTag(entry.getCompoundOrEmpty("key"));
                if (!command.isBlank() && key.isSet()) bindings.add(new Binding(command, key));
            }
        }
        for (var old : legacy) {
            String command = old.command().get();
            var key = old.key().get();
            if (key.isSet() && !command.isBlank() && bindings.stream().noneMatch(binding -> binding.key().equals(key))) {
                bindings.add(new Binding(command, key.copy()));
            }
            old.command().reset();
            old.key().reset();
        }
        return this;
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
