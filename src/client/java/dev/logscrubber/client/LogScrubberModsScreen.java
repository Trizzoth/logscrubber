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
import dev.logscrubber.i18n.Lang;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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
    private String saveError;
    private String notice;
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
    private final List<LogScrubberModButton> modButtons = new ArrayList<>();
    private String[] slotIds = new String[0];
    private Button prevButton;
    private Button nextButton;
    private Button clearButton;

    private record ModEntry(String id, String name) {
    }

    public LogScrubberModsScreen(Screen parent) {
        super(Component.literal(Lang.t("mods.title")));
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
        notice = null;
        query = "";
        page = 0;

        panelW = Math.min(width - 12, 390);
        panelH = Math.min(height - 6, 242);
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

        int rows = Math.max(1, (panelH - 108) / 22);
        pageSize = rows * 2;
        slotIds = new String[pageSize];

        searchBox = new EditBox(font, innerX + 8, panelY + 38, innerW - 16, 16, Component.literal(Lang.t("mods.searchHint")));
        searchBox.setHint(LogScrubberUi.colored(Lang.t("mods.searchHint"), LogScrubberUi.MUTED));
        searchBox.setMaxLength(40);
        searchBox.setBordered(false);
        searchBox.setTextColor(0xFFE9E9F2);
        searchBox.setTextColorUneditable(LogScrubberUi.MUTED);
        searchBox.setResponder(text -> {
            query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
            page = 0;
            refreshFilter();
        });
        addRenderableWidget(searchBox);

        addRenderableWidget(LogScrubberUi.languageButton(panelX + panelW - 40, panelY + 5, this::cycleLanguage));

        for (int slot = 0; slot < pageSize; slot++) {
            final int index = slot;
            int column = slot % 2;
            int row = slot / 2;
            LogScrubberModButton button = new LogScrubberModButton(
                innerX + column * (columnWidth + 6), panelY + 64 + row * 22, columnWidth, 20,
                b -> toggleMod(slotIds[index]));
            modButtons.add(addRenderableWidget(button));
        }

        int gap = 3;
        int buttonWidth = (innerW - gap * 3) / 4;
        int buttonY = panelY + panelH - 26;
        prevButton = addRenderableWidget(LogScrubberUi.button(innerX, buttonY, buttonWidth, 20,
            LogScrubberUi.colored(Lang.t("button.prev"), LogScrubberUi.TEXT), () -> changePage(-1),
            LogScrubberButton.Variant.NORMAL));
        nextButton = addRenderableWidget(LogScrubberUi.button(innerX + buttonWidth + gap, buttonY, buttonWidth, 20,
            LogScrubberUi.colored(Lang.t("button.next"), LogScrubberUi.TEXT), () -> changePage(1),
            LogScrubberButton.Variant.NORMAL));
        clearButton = addRenderableWidget(LogScrubberUi.button(innerX + (buttonWidth + gap) * 2, buttonY,
            buttonWidth, 20, LogScrubberUi.colored(Lang.t("button.clear"), LogScrubberUi.TEXT), this::clearHidden,
            LogScrubberButton.Variant.DANGER).withTooltip(Lang.t("tip.clearMods")));
        addRenderableWidget(LogScrubberUi.button(innerX + (buttonWidth + gap) * 3, buttonY, buttonWidth, 20,
            LogScrubberUi.colored(Lang.t("button.back"), LogScrubberUi.TEXT), this::onClose,
            LogScrubberButton.Variant.NORMAL));

        refreshFilter();
    }

    private static ModEntry toEntry(ModContainer container) {
        return new ModEntry(container.getMetadata().getId(), container.getMetadata().getName());
    }

    private void cycleLanguage() {
        saveError = LogScrubberUi.cycleLanguage(configDir, config);
        rebuildWidgets();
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
        return config != null && indexOfMod(config.hiddenMods, modId) >= 0;
    }

    private static int indexOfMod(List<String> mods, String modId) {
        if (mods == null || modId == null) {
            return -1;
        }
        for (int i = 0; i < mods.size(); i++) {
            String entry = mods.get(i);
            if (entry != null && entry.trim().equalsIgnoreCase(modId)) {
                return i;
            }
        }
        return -1;
    }

    static int hiddenLoadedCount(ScrubConfig config) {
        if (config == null || config.hiddenMods == null || config.hiddenMods.isEmpty()) {
            return 0;
        }
        int hidden = 0;
        for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
            String id = container.getMetadata().getId();
            if (!BUILT_IN.contains(id) && indexOfMod(config.hiddenMods, id) >= 0) {
                hidden++;
            }
        }
        return hidden;
    }

    private void updateRows() {
        int from = page * pageSize;
        for (int slot = 0; slot < modButtons.size(); slot++) {
            LogScrubberModButton button = modButtons.get(slot);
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
            button.setMod(entry.name(), hidden,
                Lang.t(hidden ? "mods.tipShow" : "mods.tipHide", entry.name(), entry.id()));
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
            clearButton.active = hiddenLoadedCount(config) > 0;
        }
    }

    private void toggleMod(String modId) {
        if (config == null || modId == null) {
            return;
        }
        if (config.hiddenMods == null) {
            config.hiddenMods = new ArrayList<>();
        }
        int existing = indexOfMod(config.hiddenMods, modId);
        String previous = existing >= 0 ? config.hiddenMods.remove(existing) : null;
        if (existing < 0) {
            config.hiddenMods.add(modId);
        }
        if (!save()) {
            if (existing >= 0) {
                config.hiddenMods.add(existing, previous);
            } else {
                config.hiddenMods.remove(config.hiddenMods.size() - 1);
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
            saveError = null;
            notice = Lang.t("status.saved");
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
            int sx = innerX;
            int sy = panelY + 37;
            int sw = innerW;
            int sh = 18;
            int border = searchBox != null && searchBox.isFocused() ? LogScrubberUi.ACCENT : LogScrubberUi.BORDER;
            guiGraphics.fill(sx - 1, sy - 1, sx + sw + 1, sy + sh + 1, border);
            guiGraphics.fill(sx, sy, sx + sw, sy + sh, 0xFF181826);
            guiGraphics.fill(sx, sy, sx + 3, sy + sh, searchBox != null && searchBox.isFocused()
                ? LogScrubberUi.ACCENT : 0xFF2C2C42);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, LogScrubberUi.bold(Lang.t("mods.title"), LogScrubberUi.TEXT),
            width / 2, panelY + 7, 0xFFFFFF);
        if (saveError != null) {
            LogScrubberUi.centered(guiGraphics, font, saveError, width / 2, panelY + 19,
                LogScrubberUi.BAD, innerW);
        } else if (error != null) {
            LogScrubberUi.centered(guiGraphics, font, error, width / 2, panelY + 19,
                LogScrubberUi.BAD, innerW);
        } else if (notice != null) {
            LogScrubberUi.centered(guiGraphics, font, notice, width / 2, panelY + 19,
                LogScrubberUi.WARN, innerW);
        } else {
            LogScrubberUi.centered(guiGraphics, font, Lang.t("mods.subtitle"), width / 2, panelY + 19,
                LogScrubberUi.MUTED, innerW);
        }
        guiGraphics.fill(panelX + 10, panelY + 31, panelX + panelW - 10, panelY + 32, LogScrubberUi.ACCENT_DIM);

        if (config == null) {
            LogScrubberUi.centered(guiGraphics, font, Lang.t("error.config"), width / 2, panelY + 110,
                LogScrubberUi.BAD, innerW);
        } else if (filtered.isEmpty()) {
            LogScrubberUi.centered(guiGraphics, font, Lang.t("mods.empty"), width / 2,
                panelY + 122, LogScrubberUi.MUTED, innerW);
        }

        int hidden = hiddenLoadedCount(config);
        String pageText = Lang.t("mods.page", page + 1, pageCount());
        String hiddenText = Lang.t("mods.hiddenCount", hidden);
        int pageWidth = LogScrubberUi.pillWidth(font, pageText);
        int hiddenWidth = LogScrubberUi.pillWidth(font, hiddenText);
        int total = pageWidth + 6 + hiddenWidth;
        int px = (width - total) / 2;
        int py = panelY + panelH - 43;
        LogScrubberUi.pill(guiGraphics, font, pageText, px, py, 0xFF1B1B2B, 0xFF323248, LogScrubberUi.MUTED);
        LogScrubberUi.pill(guiGraphics, font, hiddenText, px + pageWidth + 6, py,
            hidden > 0 ? 0xFF34202A : 0xFF1B1B2B, hidden > 0 ? 0xFF8A3B47 : 0xFF323248,
            hidden > 0 ? LogScrubberUi.BAD : LogScrubberUi.MUTED);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
