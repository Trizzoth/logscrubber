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
        "After restart, LogScrubber is hidden from",
        "Mod Menu, the mod list and its own logs.",
        "",
        "To show it again, edit",
        "config/logscrubber.json: set",
        "\"hideSelf\": false and restart."
    };

    private final Screen parent;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    public LogScrubberInfoScreen(Screen parent) {
        super(Component.literal("LogScrubber"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(width - 12, 340);
        panelH = Math.min(height - 6, 198);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        addRenderableWidget(LogScrubberUi.button(panelX + (panelW - 150) / 2, panelY + panelH - 30, 150, 20,
            LogScrubberUi.colored("Got it", LogScrubberUi.TEXT), this::onClose, LogScrubberButton.Variant.PRIMARY));
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        if (panelW > 0) {
            LogScrubberUi.panel(guiGraphics, panelX, panelY, panelW, panelH);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, LogScrubberUi.bold("LogScrubber", LogScrubberUi.ACCENT),
            width / 2, panelY + 9, 0xFFFFFF);
        guiGraphics.drawCenteredString(font, LogScrubberUi.colored("Hide self", LogScrubberUi.MUTED),
            width / 2, panelY + 21, 0xFFFFFF);
        guiGraphics.fill(panelX + 14, panelY + 35, panelX + panelW - 14, panelY + 36, LogScrubberUi.ACCENT_DIM);
        int innerW = panelW - 24;
        int startY = panelY + 49;
        for (int i = 0; i < LINES.length; i++) {
            if (!LINES[i].isEmpty()) {
                int color = i == 0 ? LogScrubberUi.WARN : LogScrubberUi.TEXT;
                LogScrubberUi.centered(guiGraphics, font, LINES[i], width / 2, startY + i * 12, color, innerW);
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
