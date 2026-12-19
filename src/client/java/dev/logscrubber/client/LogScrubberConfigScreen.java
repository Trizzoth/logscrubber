package dev.logscrubber.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

import dev.logscrubber.LogScrubberMod;
import dev.logscrubber.clean.LogCleaner;
import dev.logscrubber.clean.ScrubStats;
import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.config.ScrubConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberConfigScreen extends Screen {
    private static final int COLUMN_WIDTH = 150;
    private static final int GAP = 10;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ROW_STEP = 21;

    private final Screen parent;
    private final Path configDir;
    private ScrubConfig config;
    private String note;
    private String error;
    private String status;
    private int statsY;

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
        int totalWidth = COLUMN_WIDTH * 2 + GAP;
        int leftX = (width - totalWidth) / 2;
        int rightX = leftX + COLUMN_WIDTH + GAP;
        int startY = Math.max(36, height / 2 - 92);

        if (config == null) {
            note = "Config file has errors; fix config/logscrubber.json";
        } else {
            addToggle(leftX, startY, "Mod enabled: ", () -> config.enabled, () -> config.enabled = !config.enabled, false);
            addToggle(leftX, startY + ROW_STEP, "Case insensitive: ", () -> config.caseInsensitive,
                () -> config.caseInsensitive = !config.caseInsensitive, false);
            addToggle(leftX, startY + ROW_STEP * 2, "Live filter: ", () -> config.liveFilter,
                () -> config.liveFilter = !config.liveFilter, false);
            addHideSelfToggle(leftX, startY + ROW_STEP * 3);
            addToggle(leftX, startY + ROW_STEP * 4, "Crash reports: ", () -> config.scrubCrashReports,
                () -> config.scrubCrashReports = !config.scrubCrashReports, false);

            addToggle(rightX, startY, "Redact user paths: ", () -> config.redactUserPaths,
                () -> config.redactUserPaths = !config.redactUserPaths, true);
            addToggle(rightX, startY + ROW_STEP, "Redact identity: ", () -> config.redactIdentity,
                () -> config.redactIdentity = !config.redactIdentity, true);
            addToggle(rightX, startY + ROW_STEP * 2, "Redact IPs/ports: ", () -> config.redactNetwork,
                () -> config.redactNetwork = !config.redactNetwork, true);
            addToggle(rightX, startY + ROW_STEP * 3, "Hide hardware: ", () -> config.hideHardware,
                () -> config.hideHardware = !config.hideHardware, true);
            addToggle(rightX, startY + ROW_STEP * 4, "Stats: ", () -> config.stats,
                () -> config.stats = !config.stats, false);

            int profileY = startY + ROW_STEP * 5 + 4;
            addRenderableWidget(Button.builder(Component.literal(profileLabel("Daily profile", ScrubConfig.PROFILE_DAILY)),
                b -> applyProfile(ScrubConfig.PROFILE_DAILY)).bounds(leftX, profileY, COLUMN_WIDTH, BUTTON_HEIGHT).build());
            addRenderableWidget(Button.builder(Component.literal(profileLabel("Support profile", ScrubConfig.PROFILE_SUPPORT)),
                b -> applyProfile(ScrubConfig.PROFILE_SUPPORT)).bounds(rightX, profileY, COLUMN_WIDTH, BUTTON_HEIGHT).build());

            int actionY = profileY + BUTTON_HEIGHT + 6;
            int actionWidth = (totalWidth - GAP) / 3;
            addRenderableWidget(Button.builder(Component.literal("Preview"), b -> openPreview())
                .bounds(leftX, actionY, actionWidth, BUTTON_HEIGHT).build());
            addRenderableWidget(Button.builder(Component.literal("Export clean log"), b -> exportCleanLog())
                .bounds(leftX + actionWidth + GAP / 2, actionY, actionWidth, BUTTON_HEIGHT).build());
            addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(leftX + (actionWidth + GAP / 2) * 2, actionY, actionWidth, BUTTON_HEIGHT).build());
            statsY = Math.min(actionY + 26, height - 27);
        }

        if (config == null) {
            addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds((width - COLUMN_WIDTH * 2) / 2, height - 40, COLUMN_WIDTH * 2, BUTTON_HEIGHT).build());
        }
    }

    private void addHideSelfToggle(int x, int y) {
        Button button = Button.builder(Component.empty(), b -> {
            boolean previous = config.hideSelf;
            config.hideSelf = !previous;
            if (save()) {
                b.setMessage(label("Hide LogScrubber: ", config.hideSelf));
                if (config.hideSelf && minecraft != null) {
                    minecraft.setScreen(new LogScrubberInfoScreen(this));
                }
            } else {
                config.hideSelf = previous;
            }
        }).bounds(x, y, COLUMN_WIDTH, BUTTON_HEIGHT).build();
        button.setMessage(label("Hide LogScrubber: ", config.hideSelf));
        addRenderableWidget(button);
    }

    private void addToggle(int x, int y, String label, BooleanSupplier getter, Runnable toggle, boolean redaction) {
        Button button = Button.builder(Component.empty(), b -> {
            if (redaction) {
                config.profile = ScrubConfig.PROFILE_CUSTOM;
            }
            toggle.run();
            if (save()) {
                b.setMessage(label(label, getter.getAsBoolean()));
                if (redaction) {
                    refreshProfileButtons();
                }
            } else {
                toggle.run();
            }
        }).bounds(x, y, COLUMN_WIDTH, BUTTON_HEIGHT).build();
        button.setMessage(label(label, getter.getAsBoolean()));
        addRenderableWidget(button);
    }

    private void refreshProfileButtons() {
        status = "Config saved";
        rebuildWidgets();
    }

    private void applyProfile(String profile) {
        config.useProfile(profile);
        if (save()) {
            status = "Profile applied: " + config.profile + " (restart to apply)";
            rebuildWidgets();
        }
    }

    private void openPreview() {
        if (minecraft != null) {
            minecraft.setScreen(new LogScrubberPreviewScreen(this));
        }
    }

    private void exportCleanLog() {
        if (config == null) {
            return;
        }
        try {
            Scrubber scrubber = LogScrubberMod.activeScrubber();
            if (scrubber == null) {
                scrubber = Scrubber.compile(config, null);
            }
            Path gameDir = FabricLoader.getInstance().getGameDir();
            LogCleaner.ExportResult result = LogCleaner.exportCleanLog(gameDir, scrubber);
            error = null;
            status = "Exported logs/latest-clean.log (removed " + result.removedLines()
                + ", redacted " + result.redactedLines() + ")";
        } catch (IOException e) {
            status = null;
            error = "Export failed: " + e.getMessage();
        }
    }

    private String profileLabel(String base, String profile) {
        return base + (config != null && profile.equals(config.profile) ? " *" : "");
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
        guiGraphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        if (config == null) {
            if (note != null) {
                guiGraphics.drawCenteredString(font, note, width / 2, 24, 0xFF5555);
            }
            return;
        }
        if (!config.hideSelf) {
            guiGraphics.drawCenteredString(font,
                "hideSelf is OFF: turn it ON to hide LogScrubber", width / 2, 24, 0xFFAA00);
        } else {
            guiGraphics.drawCenteredString(font,
                "Changes apply after restarting Minecraft", width / 2, 24, 0xAAAAAA);
        }
        if (config.stats) {
            guiGraphics.drawCenteredString(font, statsLine(LogScrubberMod.stats()), width / 2, statsY, 0xAAAAAA);
        } else {
            guiGraphics.drawCenteredString(font, "Stats: OFF", width / 2, statsY, 0xAAAAAA);
        }
        if (error != null) {
            guiGraphics.drawCenteredString(font, error, width / 2, height - 14, 0xFF5555);
        } else if (status != null) {
            guiGraphics.drawCenteredString(font, status, width / 2, height - 14, 0x55FF55);
        }
    }

    static String statsLine(ScrubStats stats) {
        return "Stats: drop " + stats.get(ScrubStats.Category.DROPPED)
            + " | path " + stats.get(ScrubStats.Category.PATHS)
            + " | id " + stats.get(ScrubStats.Category.IDENTITY)
            + " | net " + stats.get(ScrubStats.Category.NETWORK)
            + " | hw " + stats.get(ScrubStats.Category.HARDWARE);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
