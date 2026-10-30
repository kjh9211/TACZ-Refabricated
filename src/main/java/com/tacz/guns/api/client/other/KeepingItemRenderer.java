package com.tacz.guns.api.client.other;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * 用来在收物品时，让其保持一段时间渲染的接口
 */
public interface KeepingItemRenderer {
    /**
     * 物品保持渲染的时间
     *
     * @param itemStack 保持的物品
     * @param timeMs    时间，单位毫秒
     */
    void keep(ItemStack itemStack, long timeMs);

    /**
     * 获取当前主手正在渲染的物品
     */
    ItemStack getCurrentItem();

    /**
     * 26.3 起由本地玩家的 FirstPersonHandsAndItems 通过 Mixin 实现此接口；没有玩家时返回空实现。
     */
    static KeepingItemRenderer getRenderer() {
        var player = Minecraft.getInstance().player;
        return player == null ? NONE : (KeepingItemRenderer) player.firstPersonHandsAndItems();
    }

    KeepingItemRenderer NONE = new KeepingItemRenderer() {
        @Override
        public void keep(ItemStack itemStack, long timeMs) {
        }

        @Override
        public ItemStack getCurrentItem() {
            return ItemStack.EMPTY;
        }
    };
}
