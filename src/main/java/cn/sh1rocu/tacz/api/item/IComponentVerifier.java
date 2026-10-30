package cn.sh1rocu.tacz.api.item;

import net.minecraft.world.item.ItemStack;

/**
 * 26.3 移除了 Item#verifyComponentsAfterLoad；由 ItemStackMixin 在带组件补丁的构造函数末尾回调。
 */
public interface IComponentVerifier {
    void verifyComponentsAfterLoad(ItemStack stack);
}
