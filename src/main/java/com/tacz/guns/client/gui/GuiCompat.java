package com.tacz.guns.client.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;

/**
 * 1.21.1 → 26.3 GUI 行为差异的小工具。
 */
@Environment(EnvType.CLIENT)
public final class GuiCompat {
    private GuiCompat() {
    }

    /**
     * 旧版 drawString 把 alpha 为 0 的颜色当作不透明；26.3 的 text 要求完整 ARGB，alpha 为 0 时不绘制。
     */
    public static int textColor(int color) {
        return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
    }

    /**
     * 替代已移除的 ChatFormatting#getColor（仅颜色格式有值）。
     */
    public static int legacyColor(ChatFormatting formatting) {
        TextColor color = TextColor.fromLegacyFormat(formatting);
        return color == null ? 0xFFFFFF : color.getValue();
    }
}
