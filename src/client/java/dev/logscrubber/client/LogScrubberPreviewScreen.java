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
    private boolean sampleMode;
    private String error;
    private int page;
    private int pageSize;
    private Button prevButton;
    private Button nextButton;

    public LogScrubberPreviewScreen(Screen parent) {
        super(Component.literal("LogScrubber Preview"));
        this.parent = parent;
        this.configDir = FabricLoader.getInstance().getGameDir().resolve("config");
    }

    @Override
    protected void init() {
        ConfigLoader.LoadResult result = ConfigLoader.load(configDir);
        config = result.config();
        scrubber = result.scrubber();
        page = 0;
        sampleMode = false;
        error = null;
        pageSize = Math.max(1, (height - 100) / 22);

        if (config == null) {
            error = "Config file has errors; fix config/logscrubber.json";
            entries = List.of();
        } else {
            String text = readLatestLog();
            List<Scrubber.PreviewLine> preview = scrubber.preview(text, 200);
            if (preview.isEmpty()) {
                sampleMode = true;
                preview = scrubber.preview(SAMPLE_LOG, 200);
            }
            entries = preview;
        }

        int totalWidth = 310;
        int leftX = (width - totalWidth) / 2;
        int buttonY = height - 28;
        int buttonWidth = 100;
        int step = buttonWidth + 5;
        prevButton = addRenderableWidget(Button.builder(Component.literal("Prev"), b -> changePage(-1))
            .bounds(leftX, buttonY, buttonWidth, 20).build());
        nextButton = addRenderableWidget(Button.builder(Component.literal("Next"), b -> changePage(1))
            .bounds(leftX + step, buttonY, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
            .bounds(leftX + step * 2, buttonY, buttonWidth, 20).build());
        updatePageButtons();
    }

    private String readLatestLog() {
        Path latest = FabricLoader.getInstance().getGameDir().resolve("logs").resolve("latest.log");
        if (!Files.isRegularFile(latest)) {
            return "";
        }
        try {
            byte[] bytes = Files.readAllBytes(latest);
            int length = Math.min(bytes.length, 300_000);
            return new String(bytes, 0, length, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private void changePage(int delta) {
        int pages = pageCount();
        page = Math.max(0, Math.min(pages - 1, page + delta));
        updatePageButtons();
    }

    private int pageCount() {
        return Math.max(1, (entries.size() + pageSize - 1) / pageSize);
    }

    private void updatePageButtons() {
        if (prevButton != null) {
            prevButton.active = page > 0;
        }
        if (nextButton != null) {
            nextButton.active = page < pageCount() - 1;
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        if (error != null) {
            guiGraphics.drawCenteredString(font, error, width / 2, height / 2, 0xFF5555);
            return;
        }
        String source = sampleMode
            ? "No changes in latest.log; showing sample lines"
            : "From logs/latest.log: " + entries.size() + " censored line(s)";
        guiGraphics.drawCenteredString(font, source, width / 2, 24, 0xCCCCCC);
        if (config != null && config.stats) {
            guiGraphics.drawCenteredString(font, LogScrubberConfigScreen.statsLine(LogScrubberMod.stats()),
                width / 2, 36, 0xAAAAAA);
        } else {
            guiGraphics.drawCenteredString(font, "Stats: OFF", width / 2, 36, 0xAAAAAA);
        }

        int startY = 48;
        int maxWidth = width - 24;
        if (entries.isEmpty()) {
            guiGraphics.drawCenteredString(font, "No lines would be censored with the current config",
                width / 2, height / 2, 0xAAAAAA);
        } else {
            int from = page * pageSize;
            int to = Math.min(entries.size(), from + pageSize);
            for (int i = from; i < to; i++) {
                Scrubber.PreviewLine entry = entries.get(i);
                int y = startY + (i - from) * 22;
                if (entry.dropped()) {
                    guiGraphics.drawString(font, truncate("DROP  " + entry.original(), maxWidth), 12, y, 0xFF5555);
                } else {
                    guiGraphics.drawString(font, truncate("- " + entry.original(), maxWidth), 12, y, 0xFF8888);
                    guiGraphics.drawString(font, truncate("+ " + entry.scrubbed(), maxWidth), 12, y + 10, 0x55FF55);
                }
            }
        }
        guiGraphics.drawCenteredString(font, "Page " + (page + 1) + "/" + pageCount(), width / 2, height - 40, 0xAAAAAA);
    }

    private String truncate(String text, int maxWidth) {
        return font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, maxWidth - 3) + "...";
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
