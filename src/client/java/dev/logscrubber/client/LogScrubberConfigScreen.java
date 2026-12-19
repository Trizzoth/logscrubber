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
import dev.logscrubber.i18n.Lang;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberConfigScreen extends Screen {
    private static final int ROW_STEP = 21;

    private final Screen parent;
    private final Path configDir;
    private ScrubConfig config;
    private String note;
    private String error;
    private String saveError;
    private String status;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int innerX;
    private int innerW;

    public LogScrubberConfigScreen(Screen parent) {
        super(Component.literal(Lang.t("config.title")));
        this.parent = parent;
        this.configDir = FabricLoader.getInstance().getGameDir().resolve("config");
    }

    @Override
    protected void init() {
        ConfigLoader.LoadResult result = ConfigLoader.load(configDir);
        config = result.config();
        if (config != null) {
            Lang.setLanguage(config.language);
        }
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

        addRenderableWidget(LogScrubberUi.languageButton(panelX + panelW - 40, panelY + 5, this::cycleLanguage));

        if (config == null) {
            note = Lang.t("error.config");
        } else {
            addToggle(leftX, startY, columnWidth, Lang.t("toggle.enabled"), () -> config.enabled,
                () -> config.enabled = !config.enabled, false, null);
            addToggle(leftX, startY + ROW_STEP, columnWidth, Lang.t("toggle.caseInsensitive"),
                () -> config.caseInsensitive,
                () -> config.caseInsensitive = !config.caseInsensitive, false, null);
            addToggle(leftX, startY + ROW_STEP * 2, columnWidth, Lang.t("toggle.liveFilter"), () -> config.liveFilter,
                () -> config.liveFilter = !config.liveFilter, true, Lang.t("tip.liveFilter"));
            addToggle(leftX, startY + ROW_STEP * 3, columnWidth, Lang.t("toggle.hideSelf"), () -> config.hideSelf,
                () -> config.hideSelf = !config.hideSelf, true, Lang.t("tip.hideSelf"));
            addToggle(leftX, startY + ROW_STEP * 4, columnWidth, Lang.t("toggle.crashReports"),
                () -> config.scrubCrashReports,
                () -> config.scrubCrashReports = !config.scrubCrashReports, true, Lang.t("tip.crashReports"));

            addToggle(rightX, startY, columnWidth, Lang.t("toggle.userPaths"), () -> config.redactUserPaths,
                () -> config.redactUserPaths = !config.redactUserPaths, true, Lang.t("tip.userPaths"));
            addToggle(rightX, startY + ROW_STEP, columnWidth, Lang.t("toggle.identity"), () -> config.redactIdentity,
                () -> config.redactIdentity = !config.redactIdentity, true, Lang.t("tip.identity"));
            addToggle(rightX, startY + ROW_STEP * 2, columnWidth, Lang.t("toggle.network"),
                () -> config.redactNetwork,
                () -> config.redactNetwork = !config.redactNetwork, true, Lang.t("tip.network"));
            addToggle(rightX, startY + ROW_STEP * 3, columnWidth, Lang.t("toggle.hardware"),
                () -> config.hideHardware,
                () -> config.hideHardware = !config.hideHardware, true, Lang.t("tip.hardware"));
            addToggle(rightX, startY + ROW_STEP * 4, columnWidth, Lang.t("toggle.stats"), () -> config.stats,
                () -> config.stats = !config.stats, true, Lang.t("tip.stats"));

            int profileY = panelY + 156;
            int profileGap = 4;
            int profileWidth = (innerW - profileGap * 3) / 4;
            addProfileButton(innerX, profileY, profileWidth, Lang.t("profile.default"),
                ScrubConfig.PROFILE_DEFAULT, Lang.t("tip.profile.default"));
            addProfileButton(innerX + (profileWidth + profileGap), profileY, profileWidth,
                Lang.t("profile.daily"), ScrubConfig.PROFILE_DAILY, Lang.t("tip.profile.daily"));
            addProfileButton(innerX + (profileWidth + profileGap) * 2, profileY, profileWidth,
                Lang.t("profile.privacy"), ScrubConfig.PROFILE_PRIVACY, Lang.t("tip.profile.privacy"));
            addProfileButton(innerX + (profileWidth + profileGap) * 3, profileY, profileWidth,
                Lang.t("profile.ghost"), ScrubConfig.PROFILE_GHOST, Lang.t("tip.profile.ghost"));

            int actionY = panelY + 181;
            int actionGap = 4;
            int actionWidth = (innerW - actionGap * 3) / 4;
            addRenderableWidget(LogScrubberUi.button(innerX, actionY, actionWidth, 20,
                LogScrubberUi.colored(Lang.t("button.preview"), LogScrubberUi.TEXT), this::openPreview,
                LogScrubberButton.Variant.NORMAL)
                .withTooltip(Lang.t("tip.preview")));
            addRenderableWidget(LogScrubberUi.button(innerX + (actionWidth + actionGap), actionY, actionWidth, 20,
                LogScrubberUi.colored(Lang.t("button.export"), LogScrubberUi.TEXT), this::exportCleanLog,
                LogScrubberButton.Variant.NORMAL)
                .withTooltip(Lang.t("tip.export")));
            int hiddenCount = LogScrubberModsScreen.hiddenLoadedCount(config);
            addRenderableWidget(LogScrubberUi.button(innerX + (actionWidth + actionGap) * 2, actionY,
                actionWidth, 20, LogScrubberUi.colored(Lang.t("button.mods", hiddenCount), LogScrubberUi.TEXT),
                this::openMods, LogScrubberButton.Variant.NORMAL)
                .withTooltip(Lang.t("tip.mods")));
            addRenderableWidget(LogScrubberUi.button(innerX + (actionWidth + actionGap) * 3, actionY, actionWidth, 20,
                LogScrubberUi.colored(Lang.t("button.done"), LogScrubberUi.TEXT), this::onClose,
                LogScrubberButton.Variant.PRIMARY));
        }

        if (config == null) {
            addRenderableWidget(LogScrubberUi.button((width - 160) / 2, panelY + panelH - 34, 160, 20,
                LogScrubberUi.colored(Lang.t("button.done"), LogScrubberUi.TEXT), this::onClose,
                LogScrubberButton.Variant.PRIMARY));
        }
    }

    private void cycleLanguage() {
        saveError = LogScrubberUi.cycleLanguage(configDir, config);
        rebuildWidgets();
    }

    private void addProfileButton(int x, int y, int width, String label, String profile, String tooltip) {
        boolean active = config != null && profile.equals(config.profile);
        addRenderableWidget(LogScrubberUi.button(x, y, width, 20, LogScrubberUi.profile(label, active),
            () -> applyProfile(profile), active ? LogScrubberButton.Variant.PRIMARY : LogScrubberButton.Variant.NORMAL)
            .withTooltip(tooltip));
    }

    private void addToggle(int x, int y, int width, String label, BooleanSupplier getter, Runnable toggle,
                           boolean profileControlled, String tooltipText) {
        LogScrubberButton button = new LogScrubberButton(x, y, width, 20,
            LogScrubberUi.toggle(label, getter.getAsBoolean()), b -> {
            String previousProfile = config.profile;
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
                        status = Lang.t("status.saved");
                        rebuildWidgets();
                    }
                }
            } else {
                toggle.run();
                config.profile = previousProfile;
            }
        }, LogScrubberButton.Variant.NORMAL);
        if (tooltipText != null) {
            button.withTooltip(tooltipText);
        }
        addRenderableWidget(button);
    }

    private void applyProfile(String profile) {
        config.useProfile(profile);
        if (save()) {
            status = Lang.t("status.profile", config.profile);
            error = null;
            rebuildWidgets();
            if (config.hideSelf && minecraft != null) {
                minecraft.setScreen(new LogScrubberInfoScreen(this));
            }
        } else {
            config = ConfigLoader.load(configDir).config();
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
        if (!config.enabled) {
            status = null;
            error = Lang.t("error.exportDisabled");
            return;
        }
        try {
            Scrubber scrubber = Scrubber.compile(config, null);
            Path gameDir = FabricLoader.getInstance().getGameDir();
            LogCleaner.ExportResult result = LogCleaner.exportCleanLog(gameDir, scrubber);
            error = null;
            saveError = null;
            status = Lang.t("status.exported", result.removedLines(), result.redactedLines());
        } catch (IOException e) {
            status = null;
            error = Lang.t("error.export", e.getMessage());
        }
    }

    private boolean save() {
        try {
            ConfigLoader.save(configDir, config);
            error = null;
            saveError = null;
            return true;
        } catch (IOException e) {
            error = Lang.t("error.save", e.getMessage());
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
        guiGraphics.drawCenteredString(font, LogScrubberUi.bold(Lang.t("config.title"), LogScrubberUi.TEXT),
            width / 2, panelY + 7, 0xFFFFFF);
        if (config == null) {
            LogScrubberUi.centered(guiGraphics, font, note == null ? Lang.t("error.configShort") : note, width / 2,
                panelY + 64, LogScrubberUi.BAD, innerW);
            return;
        }
        String notice;
        int noticeColor;
        if (ScrubConfig.PROFILE_GHOST.equals(config.profile)) {
            notice = Lang.t("notice.ghost");
            noticeColor = LogScrubberUi.ACCENT;
        } else if (config.hideSelf) {
            notice = Lang.t("notice.restart");
            noticeColor = LogScrubberUi.MUTED;
        } else {
            notice = Lang.t("notice.hideSelfOff");
            noticeColor = LogScrubberUi.WARN;
        }
        LogScrubberUi.centered(guiGraphics, font, notice, width / 2, panelY + 19, noticeColor, innerW);

        int columnGap = 10;
        int columnWidth = (innerW - columnGap) / 2;
        int leftX = innerX;
        int rightX = innerX + columnWidth + columnGap;
        LogScrubberUi.section(guiGraphics, font, Lang.t("section.general"), leftX, panelY + 32, columnWidth);
        LogScrubberUi.section(guiGraphics, font, Lang.t("section.privacy"), rightX, panelY + 32, columnWidth);

        String stats = config.stats ? statsLine(LogScrubberMod.stats()) : Lang.t("stats.off");
        LogScrubberUi.centered(guiGraphics, font, stats, width / 2, panelY + 207, LogScrubberUi.MUTED, innerW);
        if (saveError != null) {
            LogScrubberUi.centered(guiGraphics, font, saveError, width / 2, panelY + 220, LogScrubberUi.BAD, innerW);
        } else if (error != null) {
            LogScrubberUi.centered(guiGraphics, font, error, width / 2, panelY + 220, LogScrubberUi.BAD, innerW);
        } else if (status != null) {
            LogScrubberUi.centered(guiGraphics, font, status, width / 2, panelY + 220, LogScrubberUi.GOOD, innerW);
        }
    }

    static String statsLine(ScrubStats stats) {
        return Lang.t("stats.line",
            stats.get(ScrubStats.Category.DROPPED),
            stats.get(ScrubStats.Category.PATHS),
            stats.get(ScrubStats.Category.IDENTITY),
            stats.get(ScrubStats.Category.NETWORK),
            stats.get(ScrubStats.Category.HARDWARE));
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
