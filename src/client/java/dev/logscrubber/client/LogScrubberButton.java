package dev.logscrubber.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

final class LogScrubberButton extends Button {
    enum Variant {
        NORMAL,
        PRIMARY,
        DANGER
    }

    private final Variant variant;

    LogScrubberButton(int x, int y, int width, int height, Component message, OnPress onPress, Variant variant) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.variant = variant;
    }

    LogScrubberButton withTooltip(String text) {
        setTooltip(Tooltip.create(Component.literal(text)));
        return this;
    }

    @Override
    protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = getX();
        int top = getY();
        int right = getRight();
        int bottom = getBottom();
        boolean hover = active && isHoveredOrFocused();
        int background;
        int border;
        int accent;
        if (!active) {
            background = 0xFF181824;
            border = 0xFF262636;
            accent = 0xFF3A3A4C;
        } else if (variant == Variant.PRIMARY) {
            background = hover ? 0xFF2D7169 : 0xFF22544F;
            border = hover ? 0xFF5BE3CD : 0xFF35D0BA;
            accent = 0xFF35D0BA;
        } else if (variant == Variant.DANGER) {
            background = hover ? 0xFF5A2A33 : 0xFF43212A;
            border = hover ? 0xFFFF8A96 : 0xFF8A3B47;
            accent = 0xFFFF6B6B;
        } else {
            background = hover ? 0xFF2B2B40 : 0xFF202030;
            border = hover ? 0xFF4A4A68 : 0xFF323248;
            accent = 0xFF35D0BA;
        }
        graphics.fill(left, top, right, bottom, border);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, background);
        if (active && (variant != Variant.NORMAL || hover)) {
            graphics.fill(left + 2, top + 3, left + 4, bottom - 3, accent);
        }
        Font font = Minecraft.getInstance().font;
        int color = !active ? 0xFF707080 : (variant == Variant.PRIMARY ? 0xFFF2FFFC : 0xFFE9E9F2);
        String raw = message.getString();
        if (font.width(raw) <= width - 10) {
            graphics.drawCenteredString(font, message, left + width / 2, top + (height - 8) / 2, color);
        } else {
            String fitted = font.plainSubstrByWidth(raw, Math.max(0, width - 14)) + "...";
            graphics.drawCenteredString(font, fitted, left + width / 2, top + (height - 8) / 2, color);
        }
    }
}
