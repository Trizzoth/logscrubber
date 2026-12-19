package dev.logscrubber.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import dev.logscrubber.LogScrubberMod;
import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.config.ScrubConfig;
import dev.logscrubber.i18n.Lang;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberPreviewScreen extends Screen {
    private static final String SAMPLE_LOG = """
        [12:00:00] [Render thread/INFO]: Setting user: Alex
        [12:00:01] [main/INFO]: Found graphics adapter: AdapterInfo{vendor=AMD, description='AMD Example GPU', adapterType=0x0000230B, openglIcdFilePath='C:\\Windows\\System32\\DriverStore\\FileRepository\\u0000000.inf_amd64_0000000000000000\\B000000\\example_gpu.dll', openglIcdVersion=30.0.1000.2000}
        [12:00:02] [Render thread/INFO]: OpenGL Renderer: AMD Example GPU
        [12:00:03] [Render thread/INFO]: OpenAL initialized on device OpenAL Soft on Example Headset (Wireless)
        [12:00:04] [Render thread/INFO]: [voicechat] Connecting to voice chat server: '11111111-1111-4111-8111-111111111111.ipv4.voice.example.net:24454'
        [12:00:05] [VoicechatSoundManagerThread/WARN]: [voicechat] Failed to open audio device 'OpenAL Soft on Example USB Headset', falling back to default
        [12:00:06] [MicrophoneThread/WARN]: [voicechat] Failed to open microphone 'Example Headset Mono', falling back to default microphone
        [12:00:07] [Render thread/INFO]: Environment: Environment[sessionHost=https://sessionserver.mojang.com, servicesHost=https://api.minecraftservices.com, profilesHost=https://api.mojang.com, name=PROD]
        [12:00:08] [Render thread/INFO]: Loaded resource pack from C:\\Users\\ExampleUser\\AppData\\Roaming\\.minecraft\\resourcepacks\\pack.zip
        [12:00:09] [main/WARN]: Reference map 'yet_another_config_lib_v3.refmap.json' for yacl.mixins.json could not be read.
        [12:00:10] [main/INFO]: \t- meteor-client 1.21.11-82
        [12:00:11] [main/INFO]: keep this normal line
        """;

    private final Screen parent;
    private final Path configDir;
    private Scrubber scrubber;
    private ScrubConfig config;
    private List<Scrubber.PreviewLine> entries = List.of();
    private List<Scrubber.PreviewLine> latestEntries = List.of();
    private List<Scrubber.PreviewLine> sampleEntries = List.of();
    private boolean sampleMode;
    private String error;
    private String saveError;
    private int page;
    private int pageSize;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int innerX;
    private int innerW;
    private Button prevButton;
    private Button nextButton;
    private Button sourceButton;

    public LogScrubberPreviewScreen(Screen parent) {
        super(Component.literal(Lang.t("preview.title")));
        this.parent = parent;
        this.configDir = FabricLoader.getInstance().getGameDir().resolve("config");
    }

    @Override
    protected void init() {
        ConfigLoader.LoadResult result = ConfigLoader.load(configDir);
        config = result.config();
        if (config != null) {
            Lang.setLanguage(config.language);
            scrubber = config.enabled ? result.scrubber() : Scrubber.empty();
        } else {
            scrubber = result.scrubber();
        }
        page = 0;
        sampleMode = false;
        error = null;

        panelW = Math.min(width - 12, 430);
        panelH = Math.min(height - 8, 320);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        innerX = panelX + 12;
        innerW = panelW - 24;
        pageSize = Math.max(1, (panelH - 96) / 22);

        latestEntries = List.of();
        sampleEntries = List.of();
        if (config == null) {
            error = Lang.t("error.config");
            entries = List.of();
        } else {
            String latestText = readLatestLog();
            latestEntries = scrubber.preview(latestText, 200);
            sampleEntries = scrubber.preview(SAMPLE_LOG, 200);
            if (latestEntries.isEmpty() && !sampleEntries.isEmpty()) {
                sampleMode = true;
            }
            entries = sampleMode ? sampleEntries : latestEntries;
        }

        addRenderableWidget(LogScrubberUi.languageButton(panelX + panelW - 40, panelY + 5, this::cycleLanguage));

        int gap = 3;
        int buttonWidth = (innerW - gap * 3) / 4;
        int buttonY = panelY + panelH - 26;
        prevButton = addRenderableWidget(LogScrubberUi.button(innerX, buttonY, buttonWidth, 20,
            LogScrubberUi.colored(Lang.t("button.prev"), LogScrubberUi.TEXT), () -> changePage(-1),
            LogScrubberButton.Variant.NORMAL));
        nextButton = addRenderableWidget(LogScrubberUi.button(innerX + buttonWidth + gap, buttonY, buttonWidth, 20,
            LogScrubberUi.colored(Lang.t("button.next"), LogScrubberUi.TEXT), () -> changePage(1),
            LogScrubberButton.Variant.NORMAL));
        sourceButton = addRenderableWidget(LogScrubberUi.button(innerX + (buttonWidth + gap) * 2, buttonY,
            buttonWidth, 20, sourceLabel(), this::toggleSource, LogScrubberButton.Variant.NORMAL)
            .withTooltip(Lang.t("tip.previewSource")));
        addRenderableWidget(LogScrubberUi.button(innerX + (buttonWidth + gap) * 3, buttonY, buttonWidth, 20,
            LogScrubberUi.colored(Lang.t("button.back"), LogScrubberUi.TEXT), this::onClose,
            LogScrubberButton.Variant.PRIMARY));
        updateButtons();
    }

    private void cycleLanguage() {
        String next = Lang.next();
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

    private Component sourceLabel() {
        return LogScrubberUi.colored(Lang.t(sampleMode ? "button.latest" : "button.sample"), LogScrubberUi.TEXT);
    }

    private String readLatestLog() {
        Path latest = FabricLoader.getInstance().getGameDir().resolve("logs").resolve("latest.log");
        if (!Files.isRegularFile(latest)) {
            return "";
        }
        try {
            return new String(Files.readAllBytes(latest), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    private void toggleSource() {
        sampleMode = !sampleMode;
        entries = sampleMode ? sampleEntries : latestEntries;
        page = 0;
        if (sourceButton != null) {
            sourceButton.setMessage(sourceLabel());
        }
        updateButtons();
    }

    private void changePage(int delta) {
        int pages = pageCount();
        page = Math.max(0, Math.min(pages - 1, page + delta));
        updateButtons();
    }

    private int pageCount() {
        return Math.max(1, (entries.size() + pageSize - 1) / pageSize);
    }

    private void updateButtons() {
        if (prevButton != null) {
            prevButton.active = page > 0;
        }
        if (nextButton != null) {
            nextButton.active = page < pageCount() - 1;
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
        guiGraphics.drawCenteredString(font, LogScrubberUi.bold(Lang.t("preview.title"), LogScrubberUi.TEXT),
            width / 2, panelY + 7, 0xFFFFFF);
        if (error != null) {
            LogScrubberUi.centered(guiGraphics, font, error, width / 2, panelY + 70, LogScrubberUi.BAD, innerW);
            return;
        }
        if (saveError != null) {
            LogScrubberUi.centered(guiGraphics, font, saveError, width / 2, panelY + 19, LogScrubberUi.BAD, innerW);
        } else {
            String source = Lang.t(sampleMode ? "preview.source.sample" : "preview.source.latest", entries.size());
            LogScrubberUi.centered(guiGraphics, font, source, width / 2, panelY + 19, LogScrubberUi.MUTED, innerW);
        }
        String stats = config != null && config.stats
            ? LogScrubberConfigScreen.statsLine(LogScrubberMod.stats())
            : Lang.t("stats.off");
        LogScrubberUi.centered(guiGraphics, font, stats, width / 2, panelY + 31, LogScrubberUi.MUTED, innerW);
        guiGraphics.fill(panelX + 10, panelY + 43, panelX + panelW - 10, panelY + 44, LogScrubberUi.ACCENT_DIM);

        int startY = panelY + 49;
        int maxWidth = innerW - 8;
        if (entries.isEmpty()) {
            String message;
            if (scrubber == null || scrubber.isEmpty()) {
                message = Lang.t("preview.empty.noRules");
            } else if (!sampleMode) {
                message = Lang.t("preview.empty.latest");
            } else {
                message = Lang.t("preview.empty.sample");
            }
            LogScrubberUi.centered(guiGraphics, font, message, width / 2, panelY + panelH / 2 - 10,
                LogScrubberUi.MUTED, innerW);
        } else {
            int from = page * pageSize;
            int to = Math.min(entries.size(), from + pageSize);
            for (int i = from; i < to; i++) {
                Scrubber.PreviewLine entry = entries.get(i);
                int row = i - from;
                int y = startY + row * 22;
                if ((row & 1) == 0) {
                    guiGraphics.fill(panelX + 7, y - 1, panelX + panelW - 7, y + 20, LogScrubberUi.ROW_ALT);
                }
                guiGraphics.fill(innerX - 4, y - 1, innerX - 2, y + 20,
                    entry.dropped() ? LogScrubberUi.BAD : LogScrubberUi.WARN);
                if (entry.dropped()) {
                    guiGraphics.drawString(font,
                        LogScrubberUi.truncate(font, "DROP  " + entry.original(), maxWidth),
                        innerX + 2, y + 4, LogScrubberUi.BAD);
                } else {
                    guiGraphics.drawString(font,
                        LogScrubberUi.truncate(font, "- " + entry.original(), maxWidth),
                        innerX + 2, y, 0xFFFF9A9A);
                    guiGraphics.drawString(font,
                        LogScrubberUi.truncate(font, "+ " + entry.scrubbed(), maxWidth),
                        innerX + 2, y + 10, LogScrubberUi.GOOD);
                }
            }
        }
        LogScrubberUi.centered(guiGraphics, font, Lang.t("preview.page", page + 1, pageCount()), width / 2,
            panelY + panelH - 40, LogScrubberUi.MUTED, innerW);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
