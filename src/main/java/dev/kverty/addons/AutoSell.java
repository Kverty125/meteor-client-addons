package dev.kverty.addons;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;

final class AutoSell extends Module {
    private record Selected(int index, ItemStack stack) {}
    private final ArrayDeque<Selected> queue = new ArrayDeque<>();
    private final StringSetting title = new StringSetting.Builder().name("sell-title")
        .description("Exact title shown on the server's /sell window.")
        .defaultValue("Sell").build();
    private GenericContainerScreen sellScreen;
    private Selected pending;
    private int ticks;

    AutoSell() {
        super(ExplorationAddon.CATEGORY, "auto-sell", "Sell a one-time selection of inventory stacks.");
        settings.getDefaultGroup().add(title);
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        var open = theme.button("Select inventory slots");
        open.action = () -> mc.setScreen(new WindowScreen(theme, "Auto Sell") {
            @Override
            public void initWidgets() {
                if (mc.player == null || !isActive()) {
                    add(theme.label("Join a world and enable Auto Sell first."));
                    return;
                }
                List<Selected> selection = new ArrayList<>();
                var status = add(theme.label("Click stacks to select them.")).widget();
                for (int row = 0; row < 4; row++) {
                    var line = add(theme.horizontalList()).widget();
                    for (int col = 0; col < 9; col++) {
                        int index = ((row + 1) % 4) * 9 + col;
                        ItemStack stack = mc.player.getInventory().getStack(index).copy();
                        var choice = new Selected(index, stack);
                        String label = (index + 1) + (stack.isEmpty() ? "" : " ×" + stack.getCount());
                        var button = line.add(theme.button(label)).widget();
                        button.action = () -> {
                            if (stack.isEmpty()) return;
                            if (selection.remove(choice)) button.set(label);
                            else {
                                selection.add(choice);
                                button.set("✓ " + label);
                            }
                            status.set(stack.getName().getString() + " | selected: " + selection.size());
                        };
                    }
                }
                add(theme.button("Sell selected stacks")).widget().action = () -> {
                    if (selection.isEmpty() || mc.getNetworkHandler() == null) return;
                    clearBatch();
                    queue.addAll(selection);
                    mc.setScreen(null);
                    mc.getNetworkHandler().sendChatCommand("sell");
                };
            }
        });
        return open;
    }

    @Override
    public void onDeactivate() {
        clearBatch();
    }

    private void clearBatch() {
        queue.clear();
        pending = null;
        sellScreen = null;
        ticks = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (queue.isEmpty() && pending == null) return;
        if (mc.player == null || mc.interactionManager == null) {
            clearBatch();
            return;
        }
        ticks++;
        if (sellScreen == null) {
            if (mc.currentScreen instanceof GenericContainerScreen screen
                && screen.getTitle().getString().equalsIgnoreCase(title.get().strip())) {
                sellScreen = screen;
                ticks = 0;
            } else if (mc.currentScreen != null || ticks > 100) {
                warning("Expected /sell window not found. Check the Sell Title setting.");
                clearBatch();
            }
            return;
        }
        if (mc.currentScreen != sellScreen) {
            clearBatch();
            return;
        }
        if (ticks < 10) return;
        ticks = 0;
        var handler = sellScreen.getScreenHandler();
        if (pending != null) {
            if (!mc.player.getInventory().getStack(pending.index()).isEmpty()) {
                warning("Stack did not transfer fully. Review the open sale window.");
                clearBatch();
                return;
            }
            pending = null;
        }
        if (queue.isEmpty()) {
            mc.player.closeHandledScreen();
            clearBatch();
            return;
        }

        var next = queue.removeFirst();
        if (!ItemStack.areEqual(next.stack(), mc.player.getInventory().getStack(next.index()))
            || !handler.getCursorStack().isEmpty()) {
            warning("Inventory changed. Review the open sale window.");
            clearBatch();
            return;
        }
        for (var slot : handler.slots) {
            if (slot.inventory == mc.player.getInventory() && slot.getIndex() == next.index()) {
                pending = next;
                mc.interactionManager.clickSlot(handler.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
                return;
            }
        }
        warning("Selected slot is missing. Review the open sale window.");
        clearBatch();
    }
}
