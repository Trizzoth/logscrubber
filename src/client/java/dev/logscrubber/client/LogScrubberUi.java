package dev.logscrubber.client;

import java.io.IOException;
import java.nio.file.Path;

import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.config.ScrubConfig;
import dev.logscrubber.i18n.Lang;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class LogScrubberUi {
    static final int PANEL_BG = 0xE8121220;
    static final int BORDER = 0xFF2C2C42;
    static final int ACCENT = 0xFF35D0BA;
    static final int ACCENT_DIM = 0x6635D0BA;
    static final int TEXT = 0xFFE9E9F2;
    static final int MUTED = 0xFF9BA0B4;
    static final int GOOD = 0xFF5BE38A;
    static final int WARN = 0xFFFFC857;
    static final int BAD = 0xFFFF6B6B;
    static final int ROW_ALT = 0x10FFFFFF;

    private LogScrubberUi() {
    }

    static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, BORDER);
        graphics.fill(x, y, x + width, y + height, PANEL_BG);
        graphics.fill(x, y, x + width, y + 2, ACCENT);
        graphics.fill(x, y, x + 3, y + height, 0x5535D0BA);
    }

    static Component bold(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withBold(true));
    }

    static Component colored(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(color));
    }

    static Component toggle(String label, boolean on) {
        return Component.literal(label).withStyle(style -> style.withColor(TEXT))
            .append(Component.literal(on ? "ON" : "OFF")
                .withStyle(style -> style.withColor(on ? GOOD : MUTED).withBold(true)));
    }

    static Component profile(String label, boolean active) {
        return Component.literal(label).withStyle(style -> style.withColor(active ? 0xFFF2FFFC : TEXT).withBold(active));
    }

    static void section(GuiGraphics graphics, Font font, String label, int x, int y, int width) {
        graphics.drawString(font, label, x, y, ACCENT);
        graphics.fill(x, y + 10, x + width, y + 11, ACCENT_DIM);
    }

    static LogScrubberButton button(int x, int y, int width, int height, Component label, Runnable action,
                                    LogScrubberButton.Variant variant) {
        return new LogScrubberButton(x, y, width, height, label, b -> action.run(), variant);
    }

    static LogScrubberButton languageButton(int x, int y, Runnable onCycle) {
        return button(x, y, 34, 16, colored(Lang.shortCode(), TEXT), onCycle, LogScrubberButton.Variant.NORMAL)
            .withTooltip(Lang.t("language.tooltip", Lang.nativeName()));
    }

    static String cycleLanguage(Path configDir, ScrubConfig config) {
        String next = Lang.next();
        if (config == null) {
            return null;
        }
        config.language = next;
        try {
            ConfigLoader.save(configDir, config);
            return null;
        } catch (IOException e) {
            return Lang.t("error.save", e.getMessage());
        }
    }

    static void pill(GuiGraphics graphics, Font font, String text, int x, int y, int background, int border, int color) {
        int width = font.width(text) + 12;
        int height = 14;
        graphics.fill(x, y, x + width, y + height, border);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, background);
        graphics.drawCenteredString(font, text, x + width / 2, y + 3, color);
    }

    static int pillWidth(Font font, String text) {
        return font.width(text) + 12;
    }

    static String truncate(Font font, String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - 6)) + "...";
    }

    static void centered(GuiGraphics graphics, Font font, String text, int centerX, int y, int color, int maxWidth) {
        graphics.drawCenteredString(font, truncate(font, text, maxWidth), centerX, y, color);
    }
}
