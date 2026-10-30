package com.tacz.guns.item;

import java.util.LinkedHashSet;
import net.minecraft.world.item.component.TooltipDisplay;
import com.tacz.guns.util.NbtCompat;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public enum GunTooltipPart {
    DESCRIPTION,
    AMMO_INFO,
    BASE_INFO,
    EXTRA_DAMAGE_INFO,
    UPGRADES_TIP,
    PACK_INFO;

    private final int mask = 1 << this.ordinal();

    public int getMask() {
        return this.mask;
    }

    public static int getHideFlags(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (NbtCompat.contains(tag, "HideFlags", NbtCompat.TAG_ANY_NUMERIC)) {
            return tag.getIntOr("HideFlags", 0);
        }
        return /*stack.getItem().getDefaultTooltipHideFlags(stack)*/ 0;
    }

    public static void setHideFlags(ItemStack stack, int mask) {
        // 26.3 只剩整体隐藏（TooltipDisplay.hideTooltip），原 HIDE_ADDITIONAL_TOOLTIP 已无对应组件
        if ((mask & 1) == 1) stack.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
    }
}
