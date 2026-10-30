package com.tacz.guns.client.tooltip;

import com.tacz.guns.client.gui.GuiCompat;

import com.tacz.guns.inventory.tooltip.AmmoStorageTooltip;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import cn.sh1rocu.tacz.client.render.MultiBufferSource;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

public class ClientAmmoStorageTooltip implements ClientTooltipComponent {
    private static final int ENTRY_HEIGHT = 28;
    private final AmmoStorageTooltip tooltip;

    public ClientAmmoStorageTooltip(AmmoStorageTooltip tooltip) {
        this.tooltip = tooltip;
    }

    @Override
    public int getHeight(Font font) {
        int height = tooltip.getEntries().size() * ENTRY_HEIGHT;
        return tooltip.getHidden() > 0 ? height + 10 : height;
    }

    @Override
    public int getWidth(Font font) {
        int width = 0;
        for (AmmoStorageTooltip.Entry entry : tooltip.getEntries()) {
            width = Math.max(width, font.width(entry.getAmmoName()));
            width = Math.max(width, font.width(getCount(entry)));
        }
        if (tooltip.getHidden() > 0) {
            width = Math.max(width, font.width(getHidden()));
        }
        return width + 22;
    }

    @Override
    public void extractText(GuiGraphicsExtractor graphics, Font font, int x, int y) {
        int yOffset = y;
        for (AmmoStorageTooltip.Entry entry : tooltip.getEntries()) {
            graphics.text(font, entry.getAmmoName(), (int) (x + 20), (int) (yOffset + 4), GuiCompat.textColor(0xffaa00), false);
            graphics.text(font, getCount(entry), (int) (x + 20), (int) (yOffset + 15), GuiCompat.textColor(0x666666), false);
            yOffset += ENTRY_HEIGHT;
        }
        if (tooltip.getHidden() > 0) {
            graphics.text(font, getHidden(), (int) (x), (int) (yOffset), GuiCompat.textColor(0x9e9e9e), false);
        }
    }

    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor guiGraphics) {
        int yOffset = y;
        for (AmmoStorageTooltip.Entry entry : tooltip.getEntries()) {
            guiGraphics.item(entry.ammo(), x, yOffset + 5);
            yOffset += ENTRY_HEIGHT;
        }
    }

    private static Component getCount(AmmoStorageTooltip.Entry entry) {
        return Component.translatable("tooltip.tacz.ammo_box.count", entry.count());
    }

    private Component getHidden() {
        return Component.translatable("container.shulkerBox.more", tooltip.getHidden()).withStyle(ChatFormatting.ITALIC);
    }
}
