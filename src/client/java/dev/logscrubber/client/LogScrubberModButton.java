package dev.logscrubber.client;

import dev.logscrubber.i18n.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

final class LogScrubberModButton extends Button {
    private String modName = "";
    private boolean hidden;

    LogScrubberModButton(int x, int y, int width, int height, OnPress onPress) {
        super(x, y, width, height, Component.empty(), onPress, DEFAULT_NARRATION);
    }

    void setMod(String name, boolean hidden, String tooltip) {
        this.modName = name == null ? "" : name;
        this.hidden = hidden;
        setMessage(Component.literal(this.modName));
        setTooltip(Tooltip.create(Component.literal(tooltip)));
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
        if (!active) {
            background = 0xFF181824;
            border = 0xFF242434;
        } else if (hover) {
            background = hidden ? 0xFF3A2028 : 0xFF272B3C;
            border = hidden ? 0xFFFF6B6B : 0xFF35D0BA;
        } else {
            background = hidden ? 0xFF2C1B22 : 0xFF1D1D2C;
            border = hidden ? 0xFF6A303C : 0xFF2C2C42;
        }
        graphics.fill(left, top, right, bottom, border);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, background);
        graphics.fill(left + 1, top + 1, left + 4, bottom - 1, hidden ? 0xFFFF6B6B : 0xFF35D0BA);

        Font font = Minecraft.getInstance().font;
        String pillText = hidden ? Lang.t("mods.hidden") : Lang.t("mods.shown");
        int pillWidth = font.width(pillText) + 12;
        int pillHeight = 12;
        int pillX = right - pillWidth - 6;
        int pillY = top + (height - pillHeight) / 2;
        int nameMax = Math.max(0, pillX - (left + 10) - 4);
        String name = font.width(modName) <= nameMax ? modName : font.plainSubstrByWidth(modName, Math.max(0, nameMax - 3)) + "...";
        graphics.drawString(font, name, left + 10, top + (height - 8) / 2, hidden ? 0xFFFFD0D0 : 0xFFE9E9F2);

        graphics.fill(pillX, pillY, pillX + pillWidth, pillY + pillHeight, hidden ? 0xFFFF6B6B : 0x8835D0BA);
        graphics.fill(pillX + 1, pillY + 1, pillX + pillWidth - 1, pillY + pillHeight - 1, hidden ? 0xFF401C24 : 0xFF1A2F30);
        graphics.drawCenteredString(font, pillText, pillX + pillWidth / 2, pillY + 2,
            hidden ? 0xFFFF9AA2 : 0xFF9BA0B4);
    }
}
