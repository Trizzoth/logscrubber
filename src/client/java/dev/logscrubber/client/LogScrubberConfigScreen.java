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
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberConfigScreen extends Screen {
    private static final int ROW_STEP = 21;

    private final Screen parent;
    private final Path configDir;
    private ScrubConfig config;
    private String note;
    private String error;
    private String status;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int innerX;
    private int innerW;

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

        panelW = Math.min(width - 12, 360);
        panelH = Math.min(height - 6, 238);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        innerX = panelX + 12;
        innerW = panelW - 24;
        int columnGap = 10;
        int columnWidth = (innerW - columnGap) / 2;
        int leftX = innerX;
        int rightX = innerX + columnWidth + columnGap;
        int startY = panelY + 46;

        if (config == null) {
            note = "Config file has errors; fix config/logscrubber.json";
        } else {
            addToggle(leftX, startY, columnWidth, "Mod enabled: ", () -> config.enabled,
                () -> config.enabled = !config.enabled, false, null);
            addToggle(leftX, startY + ROW_STEP, columnWidth, "Case insensitive: ", () -> config.caseInsensitive,
                () -> config.caseInsensitive = !config.caseInsensitive, false, null);
            addToggle(leftX, startY + ROW_STEP * 2, columnWidth, "Live filter: ", () -> config.liveFilter,
                () -> config.liveFilter = !config.liveFilter, true, "Drop and redact every line before it is written");
            addToggle(leftX, startY + ROW_STEP * 3, columnWidth, "Hide self: ", () -> config.hideSelf,
                () -> config.hideSelf = !config.hideSelf, true, "Hide LogScrubber from Mod Menu and logs");
            addToggle(leftX, startY + ROW_STEP * 4, columnWidth, "Crash reports: ", () -> config.scrubCrashReports,
                () -> config.scrubCrashReports = !config.scrubCrashReports, true,
                "Scrub crash-reports/*.txt with the same rules");

            addToggle(rightX, startY, columnWidth, "User paths: ", () -> config.redactUserPaths,
                () -> config.redactUserPaths = !config.redactUserPaths, true, "Replace C:\\Users\\<name> with <user>");
            addToggle(rightX, startY + ROW_STEP, columnWidth, "Identity: ", () -> config.redactIdentity,
                () -> config.redactIdentity = !config.redactIdentity, true, "Hide nick, UUID and session names");
            addToggle(rightX, startY + ROW_STEP * 2, columnWidth, "IPs/ports: ", () -> config.redactNetwork,
                () -> config.redactNetwork = !config.redactNetwork, true,
                "Hide URLs, APIs, IPs and local ports");
            addToggle(rightX, startY + ROW_STEP * 3, columnWidth, "Hardware: ", () -> config.hideHardware,
                () -> config.hideHardware = !config.hideHardware, true,
                "Hide audio devices, GPU names, drivers and OpenGL info");
            addToggle(rightX, startY + ROW_STEP * 4, columnWidth, "Stats: ", () -> config.stats,
                () -> config.stats = !config.stats, true, "Count redacted lines per category");

            int profileY = panelY + 156;
            int profileGap = 4;
            int profileWidth = (innerW - profileGap * 3) / 4;
            addProfileButton(innerX, profileY, profileWidth, "Default", ScrubConfig.PROFILE_DEFAULT,
                "Reset toggles to default");
            addProfileButton(innerX + (profileWidth + profileGap), profileY, profileWidth, "Daily",
                ScrubConfig.PROFILE_DAILY, "Paths and identity/UUID only; keeps common data");
            addProfileButton(innerX + (profileWidth + profileGap) * 2, profileY, profileWidth, "Privacy",
                ScrubConfig.PROFILE_PRIVACY, "All redactions + crash report scrubbing");
            addProfileButton(innerX + (profileWidth + profileGap) * 3, profileY, profileWidth, "Ghost",
                ScrubConfig.PROFILE_GHOST, "For cheat clients: hides LogScrubber traces so logs look normal to staff");

            int actionY = panelY + 181;
            int actionGap = 4;
            int actionWidth = (innerW - actionGap * 3) / 4;
            Button preview = Button.builder(LogScrubberUi.colored("Preview", LogScrubberUi.TEXT), b -> openPreview())
                .bounds(innerX, actionY, actionWidth, 20)
                .tooltip(Tooltip.create(Component.literal("See which lines would be dropped or redacted")))
                .build();
            addRenderableWidget(preview);
            Button export = Button.builder(LogScrubberUi.colored("Export", LogScrubberUi.TEXT), b -> exportCleanLog())
                .bounds(innerX + (actionWidth + actionGap), actionY, actionWidth, 20)
                .tooltip(Tooltip.create(Component.literal("Write a fully filtered copy to logs/latest-clean.log")))
                .build();
            addRenderableWidget(export);
            int hiddenCount = config.hiddenMods == null ? 0 : config.hiddenMods.size();
            Button mods = Button.builder(LogScrubberUi.colored("Mods (" + hiddenCount + ")", LogScrubberUi.TEXT),
                    b -> openMods())
                .bounds(innerX + (actionWidth + actionGap) * 2, actionY, actionWidth, 20)
                .tooltip(Tooltip.create(Component.literal("Choose mods to hide from logs")))
                .build();
            addRenderableWidget(mods);
            addRenderableWidget(Button.builder(LogScrubberUi.colored("Done", LogScrubberUi.TEXT), b -> onClose())
                .bounds(innerX + (actionWidth + actionGap) * 3, actionY, actionWidth, 20).build());
        }

        if (config == null) {
            addRenderableWidget(Button.builder(LogScrubberUi.colored("Done", LogScrubberUi.TEXT), b -> onClose())
                .bounds((width - 160) / 2, panelY + panelH - 34, 160, 20).build());
        }
    }

    private void addProfileButton(int x, int y, int width, String label, String profile, String tooltip) {
        boolean active = config != null && profile.equals(config.profile);
        Button button = Button.builder(LogScrubberUi.profile(label, active), b -> applyProfile(profile))
            .bounds(x, y, width, 20)
            .tooltip(Tooltip.create(Component.literal(tooltip)))
            .build();
        addRenderableWidget(button);
    }

    private void addToggle(int x, int y, int width, String label, BooleanSupplier getter, Runnable toggle,
                           boolean profileControlled, String tooltipText) {
        Button.Builder builder = Button.builder(LogScrubberUi.toggle(label, getter.getAsBoolean()), b -> {
            if (profileControlled) {
                config.profile = ScrubConfig.PROFILE_CUSTOM;
            }
            boolean wasHideSelf = config.hideSelf;
            toggle.run();
            if (save()) {
                b.setMessage(LogScrubberUi.toggle(label, getter.getAsBoolean()));
                if (profileControlled) {
                    if (config.hideSelf && !wasHideSelf && minecraft != null) {
                        minecraft.setScreen(new LogScrubberInfoScreen(this));
                    } else {
                        status = "Config saved";
                        rebuildWidgets();
                    }
                }
            } else {
                toggle.run();
            }
        }).bounds(x, y, width, 20);
        if (tooltipText != null) {
            builder.tooltip(Tooltip.create(Component.literal(tooltipText)));
        }
        addRenderableWidget(builder.build());
    }

    private void applyProfile(String profile) {
        config.useProfile(profile);
        if (save()) {
            status = "Profile applied: " + config.profile + " (restart to apply)";
            error = null;
            rebuildWidgets();
            if (config.hideSelf && minecraft != null) {
                minecraft.setScreen(new LogScrubberInfoScreen(this));
            }
        }
    }

    private void openPreview() {
        if (minecraft != null) {
            minecraft.setScreen(new LogScrubberPreviewScreen(this));
        }
    }

    private void openMods() {
        if (minecraft != null) {
            minecraft.setScreen(new LogScrubberModsScreen(this));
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
            status = "Exported latest-clean.log (removed " + result.removedLines()
                + ", redacted " + result.redactedLines() + ")";
        } catch (IOException e) {
            status = null;
            error = "Export failed: " + e.getMessage();
        }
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
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        if (panelW > 0) {
            LogScrubberUi.panel(guiGraphics, panelX, panelY, panelW, panelH);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, LogScrubberUi.bold("LogScrubber Settings", LogScrubberUi.TEXT),
            width / 2, panelY + 7, 0xFFFFFF);
        if (config == null) {
            LogScrubberUi.centered(guiGraphics, font, note == null ? "Config error" : note, width / 2,
                panelY + 64, LogScrubberUi.BAD, innerW);
            return;
        }
        String notice;
        int noticeColor;
        if (ScrubConfig.PROFILE_GHOST.equals(config.profile)) {
            notice = "Ghost (cheat clients): logs look normal for staff";
            noticeColor = LogScrubberUi.ACCENT;
        } else if (config.hideSelf) {
            notice = "Changes apply after restarting Minecraft";
            noticeColor = LogScrubberUi.MUTED;
        } else {
            notice = "Hide self is OFF: turn it ON to hide LogScrubber";
            noticeColor = LogScrubberUi.WARN;
        }
        LogScrubberUi.centered(guiGraphics, font, notice, width / 2, panelY + 19, noticeColor, innerW);

        int columnGap = 10;
        int columnWidth = (innerW - columnGap) / 2;
        int leftX = innerX;
        int rightX = innerX + columnWidth + columnGap;
        LogScrubberUi.section(guiGraphics, font, "GENERAL", leftX, panelY + 32, columnWidth);
        LogScrubberUi.section(guiGraphics, font, "PRIVACY & REDACTION", rightX, panelY + 32, columnWidth);

        String stats = config.stats ? statsLine(LogScrubberMod.stats()) : "Stats: OFF";
        LogScrubberUi.centered(guiGraphics, font, stats, width / 2, panelY + 207, LogScrubberUi.MUTED, innerW);
        if (error != null) {
            LogScrubberUi.centered(guiGraphics, font, error, width / 2, panelY + 220, LogScrubberUi.BAD, innerW);
        } else if (status != null) {
            LogScrubberUi.centered(guiGraphics, font, status, width / 2, panelY + 220, LogScrubberUi.GOOD, innerW);
        }
    }

    static String statsLine(ScrubStats stats) {
        return "Stats  drop " + stats.get(ScrubStats.Category.DROPPED)
            + "  path " + stats.get(ScrubStats.Category.PATHS)
            + "  id " + stats.get(ScrubStats.Category.IDENTITY)
            + "  net " + stats.get(ScrubStats.Category.NETWORK)
            + "  hw " + stats.get(ScrubStats.Category.HARDWARE);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
