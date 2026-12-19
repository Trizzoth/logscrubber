package dev.logscrubber.client;

import java.io.IOException;
import java.nio.file.Path;

import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.config.ScrubConfig;
import dev.logscrubber.i18n.Lang;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberInfoScreen extends Screen {
    private final Screen parent;
    private final Path configDir;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private String saveError;

    public LogScrubberInfoScreen(Screen parent) {
        super(Component.literal(Lang.t("info.title")));
        this.parent = parent;
        this.configDir = FabricLoader.getInstance().getGameDir().resolve("config");
    }

    @Override
    protected void init() {
        ScrubConfig config = ConfigLoader.load(configDir).config();
        if (config != null) {
            Lang.setLanguage(config.language);
        }
        panelW = Math.min(width - 12, 340);
        panelH = Math.min(height - 6, 198);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        addRenderableWidget(LogScrubberUi.languageButton(panelX + panelW - 40, panelY + 5, this::cycleLanguage));
        addRenderableWidget(LogScrubberUi.button(panelX + (panelW - 150) / 2, panelY + panelH - 30, 150, 20,
            LogScrubberUi.colored(Lang.t("button.gotIt"), LogScrubberUi.TEXT), this::onClose,
            LogScrubberButton.Variant.PRIMARY));
    }

    private void cycleLanguage() {
        String next = Lang.next();
        ScrubConfig config = ConfigLoader.load(configDir).config();
        if (config != null) {
            config.language = next;
            try {
                ConfigLoader.save(configDir, config);
                saveError = null;
            } catch (IOException e) {
                saveError = Lang.t("error.save", e.getMessage());
            }
        }
        rebuildWidgets();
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
        guiGraphics.drawCenteredString(font, LogScrubberUi.bold(Lang.t("info.title"), LogScrubberUi.ACCENT),
            width / 2, panelY + 9, 0xFFFFFF);
        guiGraphics.drawCenteredString(font, LogScrubberUi.colored(Lang.t("info.subtitle"), LogScrubberUi.MUTED),
            width / 2, panelY + 21, 0xFFFFFF);
        guiGraphics.fill(panelX + 14, panelY + 35, panelX + panelW - 14, panelY + 36, LogScrubberUi.ACCENT_DIM);
        int innerW = panelW - 24;
        int startY = panelY + 49;
        String[] lines = Lang.t("info.body").split("\\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (!lines[i].isEmpty()) {
                int color = i == 0 ? LogScrubberUi.WARN : LogScrubberUi.TEXT;
                LogScrubberUi.centered(guiGraphics, font, lines[i], width / 2, startY + i * 12, color, innerW);
            }
        }
        if (saveError != null) {
            LogScrubberUi.centered(guiGraphics, font, saveError, width / 2, panelY + panelH - 42,
                LogScrubberUi.BAD, innerW);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
