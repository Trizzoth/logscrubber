package dev.logscrubber.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.config.ScrubConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LogScrubberModsScreen extends Screen {
    private static final Set<String> BUILT_IN = Set.of("minecraft", "java", "fabricloader");

    private final Screen parent;
    private final Path configDir;
    private ScrubConfig config;
    private List<ModEntry> allMods = List.of();
    private List<ModEntry> filtered = List.of();
    private String query = "";
    private String error;
    private int page;
    private int pageSize;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int innerX;
    private int innerW;
    private int columnWidth;
    private EditBox searchBox;
    private final List<Button> modButtons = new ArrayList<>();
    private String[] slotIds = new String[0];
    private Button prevButton;
    private Button nextButton;
    private Button clearButton;

    private record ModEntry(String id, String name) {
    }

    public LogScrubberModsScreen(Screen parent) {
        super(Component.literal("Hidden Mods"));
        this.parent = parent;
        this.configDir = FabricLoader.getInstance().getGameDir().resolve("config");
    }

    @Override
    protected void init() {
        ConfigLoader.LoadResult result = ConfigLoader.load(configDir);
        config = result.config();
        error = null;
        query = "";
        page = 0;

        panelW = Math.min(width - 12, 380);
        panelH = Math.min(height - 6, 238);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        innerX = panelX + 12;
        innerW = panelW - 24;
        columnWidth = (innerW - 6) / 2;

        allMods = FabricLoader.getInstance().getAllMods().stream()
            .filter(container -> !BUILT_IN.contains(container.getMetadata().getId()))
            .map(LogScrubberModsScreen::toEntry)
            .sorted(Comparator.comparing((ModEntry entry) -> entry.name().toLowerCase(Locale.ROOT))
                .thenComparing(ModEntry::id))
            .toList();

        int rows = Math.max(1, (panelH - 106) / 22);
        pageSize = rows * 2;
        slotIds = new String[pageSize];

        searchBox = new EditBox(font, innerX, panelY + 37, innerW, 18, Component.literal("Search mods..."));
        searchBox.setHint(LogScrubberUi.colored("Search mods...", LogScrubberUi.MUTED));
        searchBox.setMaxLength(40);
        searchBox.setResponder(text -> {
            query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
            page = 0;
            refreshFilter();
        });
        addRenderableWidget(searchBox);

        for (int slot = 0; slot < pageSize; slot++) {
            final int index = slot;
            int column = slot % 2;
            int row = slot / 2;
            Button button = Button.builder(Component.empty(), b -> toggleMod(slotIds[index]))
                .bounds(innerX + column * (columnWidth + 6), panelY + 62 + row * 22, columnWidth, 20)
                .build();
            modButtons.add(addRenderableWidget(button));
        }

        int gap = 3;
        int buttonWidth = (innerW - gap * 3) / 4;
        int buttonY = panelY + panelH - 26;
        prevButton = addRenderableWidget(Button.builder(LogScrubberUi.colored("Prev", LogScrubberUi.TEXT),
                b -> changePage(-1))
            .bounds(innerX, buttonY, buttonWidth, 20).build());
        nextButton = addRenderableWidget(Button.builder(LogScrubberUi.colored("Next", LogScrubberUi.TEXT),
                b -> changePage(1))
            .bounds(innerX + buttonWidth + gap, buttonY, buttonWidth, 20).build());
        clearButton = addRenderableWidget(Button.builder(LogScrubberUi.colored("Clear", LogScrubberUi.TEXT),
                b -> clearHidden())
            .bounds(innerX + (buttonWidth + gap) * 2, buttonY, buttonWidth, 20)
            .tooltip(Tooltip.create(Component.literal("Unhide all mods")))
            .build());
        addRenderableWidget(Button.builder(LogScrubberUi.colored("Back", LogScrubberUi.TEXT), b -> onClose())
            .bounds(innerX + (buttonWidth + gap) * 3, buttonY, buttonWidth, 20).build());

        refreshFilter();
    }

    private static ModEntry toEntry(ModContainer container) {
        return new ModEntry(container.getMetadata().getId(), container.getMetadata().getName());
    }

    private void refreshFilter() {
        filtered = allMods.stream()
            .filter(entry -> query.isEmpty()
                || entry.id().toLowerCase(Locale.ROOT).contains(query)
                || entry.name().toLowerCase(Locale.ROOT).contains(query))
            .toList();
        int pages = pageCount();
        page = Math.max(0, Math.min(pages - 1, page));
        updateRows();
        updatePageButtons();
    }

    private int pageCount() {
        return Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
    }

    private void changePage(int delta) {
        page = Math.max(0, Math.min(pageCount() - 1, page + delta));
        updateRows();
        updatePageButtons();
    }

    private boolean isHidden(String modId) {
        return config != null && config.hiddenMods != null && config.hiddenMods.contains(modId);
    }

    private void updateRows() {
        int from = page * pageSize;
        for (int slot = 0; slot < modButtons.size(); slot++) {
            Button button = modButtons.get(slot);
            int index = from + slot;
            if (index >= filtered.size()) {
                slotIds[slot] = null;
                button.visible = false;
                button.active = false;
                continue;
            }
            ModEntry entry = filtered.get(index);
            boolean hidden = isHidden(entry.id());
            slotIds[slot] = entry.id();
            String label = hidden ? "HIDDEN  " + entry.name() : entry.name();
            button.setMessage(LogScrubberUi.colored(
                LogScrubberUi.truncate(font, label, columnWidth - 14),
                hidden ? LogScrubberUi.BAD : LogScrubberUi.TEXT));
            button.setTooltip(Tooltip.create(Component.literal(
                entry.name() + " (" + entry.id() + ") - click to " + (hidden ? "show" : "hide") + " in logs")));
            button.visible = true;
            button.active = true;
        }
    }

    private void updatePageButtons() {
        if (prevButton != null) {
            prevButton.active = page > 0;
        }
        if (nextButton != null) {
            nextButton.active = page < pageCount() - 1;
        }
        if (clearButton != null) {
            clearButton.active = config != null && config.hiddenMods != null && !config.hiddenMods.isEmpty();
        }
    }

    private void toggleMod(String modId) {
        if (config == null || modId == null) {
            return;
        }
        if (config.hiddenMods == null) {
            config.hiddenMods = new ArrayList<>();
        }
        boolean removed = config.hiddenMods.remove(modId);
        if (!removed) {
            config.hiddenMods.add(modId);
        }
        if (!save()) {
            if (removed) {
                config.hiddenMods.add(modId);
            } else {
                config.hiddenMods.remove(modId);
            }
        }
        updateRows();
        updatePageButtons();
    }

    private void clearHidden() {
        if (config == null) {
            return;
        }
        if (config.hiddenMods == null) {
            config.hiddenMods = new ArrayList<>();
        }
        List<String> backup = new ArrayList<>(config.hiddenMods);
        config.hiddenMods.clear();
        if (!save()) {
            config.hiddenMods = backup;
        }
        updateRows();
        updatePageButtons();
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
        guiGraphics.drawCenteredString(font, LogScrubberUi.bold("Hidden Mods", LogScrubberUi.TEXT),
            width / 2, panelY + 7, 0xFFFFFF);
        LogScrubberUi.centered(guiGraphics, font,
            "Pick mods to hide their lines from logs and crash reports", width / 2, panelY + 19,
            LogScrubberUi.MUTED, innerW);
        if (config == null) {
            LogScrubberUi.centered(guiGraphics, font,
                "Config file has errors; fix config/logscrubber.json", width / 2, panelY + 100,
                LogScrubberUi.BAD, innerW);
        } else if (filtered.isEmpty()) {
            LogScrubberUi.centered(guiGraphics, font, "No mods match your search", width / 2,
                panelY + 120, LogScrubberUi.MUTED, innerW);
        }
        int hidden = config == null || config.hiddenMods == null ? 0 : config.hiddenMods.size();
        LogScrubberUi.centered(guiGraphics, font,
            "Page " + (page + 1) + "/" + pageCount() + "  |  Hidden: " + hidden, width / 2,
            panelY + panelH - 40, LogScrubberUi.MUTED, innerW);
        if (error != null) {
            LogScrubberUi.centered(guiGraphics, font, error, width / 2, panelY + panelH - 53,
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
