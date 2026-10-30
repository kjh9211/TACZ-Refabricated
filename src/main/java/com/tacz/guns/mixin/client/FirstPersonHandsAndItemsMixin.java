package com.tacz.guns.mixin.client;

import com.tacz.guns.api.client.other.KeepingItemRenderer;
import com.tacz.guns.util.time.GunTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 26.3 把第一人称手持物品的状态从 ItemInHandRenderer 挪到了 LocalPlayer 上的 FirstPersonHandsAndItems。
 */
@Mixin(FirstPersonHandsAndItems.class)
public class FirstPersonHandsAndItemsMixin implements KeepingItemRenderer {
    @Shadow
    private ItemStack mainHandItem;
    @Unique
    private ItemStack tacz$KeepItem;
    @Unique
    private long tacz$KeepTimeMs;
    @Unique
    private long tacz$KeepTimestamp;
    @Unique
    private long tacz$KeepEpoch = -1;

    @Unique
    @Override
    public void keep(ItemStack itemStack, long timeMs) {
        if (tacz$KeepItem != null && tacz$KeepEpoch == GunTime.epoch()
                && GunTime.isWithin(tacz$KeepTimestamp, tacz$KeepTimeMs)) {
            return;
        }
        this.tacz$KeepTimeMs = timeMs;
        this.tacz$KeepTimestamp = GunTime.nowMillis();
        this.tacz$KeepEpoch = GunTime.epoch();
        this.tacz$KeepItem = itemStack;
        this.mainHandItem = itemStack;
    }

    @Override
    public ItemStack getCurrentItem() {
        if (Minecraft.getInstance().player == null) {
            return mainHandItem;
        }
        if (tacz$KeepItem != null) {
            if (tacz$KeepEpoch == GunTime.epoch() && GunTime.isWithin(tacz$KeepTimestamp, tacz$KeepTimeMs)) {
                return tacz$KeepItem;
            } else {
                tacz$KeepItem = null;
            }
        }
        return mainHandItem;
    }
}
