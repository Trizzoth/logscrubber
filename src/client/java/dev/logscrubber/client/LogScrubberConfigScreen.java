package dev.logscrubber.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.config.ScrubConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberConfigScreen extends Screen {
    private static final int BUTTON_WIDTH = 220;
    private static final int BUTTON_HEIGHT = 20;

    private final Screen parent;
    private final Path configDir;
    private ScrubConfig config;
    private String note;
    private String error;

    public LogScrubberConfigScreen(Screen parent) {
        super(Component.literal("LogScrubber Settings"));
        this.parent = parent;
        this.configDir = FabricLoader.getInstance().getGameDir().resolve("config");
    }

    @Override
    protected void init() {
        ConfigLoader.LoadResult result = ConfigLoader.load(configDir);
        config = result.config();
        error = null;
        int x = (width - BUTTON_WIDTH) / 2;
        int y = height / 2 - 55;

        if (config == null) {
            note = "Config file has errors; fix config/logscrubber.json";
        } else {
            addToggle(x, y, "Mod enabled: ", () -> config.enabled, () -> config.enabled = !config.enabled);
            addToggle(x, y + 26, "Case insensitive: ", () -> config.caseInsensitive,
                () -> config.caseInsensitive = !config.caseInsensitive);
            addToggle(x, y + 52, "Hide LogScrubber: ", () -> config.hideSelf,
                () -> config.hideSelf = !config.hideSelf);
            note = "Changes apply after restarting the game";
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
            .bounds(x, height - 40, BUTTON_WIDTH, BUTTON_HEIGHT).build());
    }

    private void addToggle(int x, int y, String label, BooleanSupplier getter, Runnable toggle) {
        Button button = Button.builder(Component.empty(), b -> {
            toggle.run();
            if (save()) {
                b.setMessage(label(label, getter.getAsBoolean()));
            } else {
                toggle.run();
            }
        }).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build();
        button.setMessage(label(label, getter.getAsBoolean()));
        addRenderableWidget(button);
    }

    private static Component label(String label, boolean value) {
        return Component.literal(label + (value ? "ON" : "OFF"));
    }

    private boolean save() {
        try {
            ConfigLoader.save(configDir, config);
            error = null;
            return true;
        } catch (IOException e) {
            error = "Could not save config: " + e.getMessage();
            return false;
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, width / 2, 24, 0xFFFFFF);
        if (note != null) {
            guiGraphics.drawCenteredString(font, note, width / 2, height / 2 + 55, 0xCCCCCC);
        }
        if (error != null) {
            guiGraphics.drawCenteredString(font, error, width / 2, height / 2 + 72, 0xFF5555);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
