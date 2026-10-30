package com.tacz.guns.compat.immediatelyfast;

import net.minecraft.world.item.ItemStack;

/**
 * 26.3 的 GUI 改为提取/提交式渲染，ImmediatelyFast 不再提供 HUD 批处理 API，也无需在绘制工作台物品时打断批处理。
 */
public class ImmediatelyFastCompat {
    public static void init() {
    }

    public static void renderHotbarItem(ItemStack stack, boolean pre) {
    }
}
