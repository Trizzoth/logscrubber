package dev.logscrubber.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberInfoScreen extends Screen {
    private static final String[] LINES = {
        "Hide LogScrubber is now ON.",
        "Restart Minecraft for it to take effect.",
        "",
        "After restarting, LogScrubber disappears from",
        "Mod Menu, the Fabric mod list",
        "and its own log lines.",
        "",
        "To show it again later, edit",
        "config/logscrubber.json and set",
        "\"hideSelf\": false, then restart."
    };

    private final Screen parent;

    public LogScrubberInfoScreen(Screen parent) {
        super(Component.literal("LogScrubber"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("OK"), b -> onClose())
            .bounds((width - 150) / 2, height - 38, 150, 20).build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, width / 2, 24, 0xFFFFFF);
        int startY = Math.max(46, height / 2 - LINES.length * 6);
        for (int i = 0; i < LINES.length; i++) {
            if (!LINES[i].isEmpty()) {
                int color = i == 0 ? 0xFFAA00 : 0xDDDDDD;
                guiGraphics.drawCenteredString(font, LINES[i], width / 2, startY + i * 12, color);
            }
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
