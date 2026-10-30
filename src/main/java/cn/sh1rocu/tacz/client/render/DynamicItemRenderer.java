package cn.sh1rocu.tacz.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 替代已移除的 Fabric BuiltinItemRendererRegistry.DynamicItemRenderer，签名保持一致。
 * 由 {@link LegacyItemModel} 在物品渲染提交阶段调用。
 */
@Environment(EnvType.CLIENT)
@FunctionalInterface
public interface DynamicItemRenderer {
    void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource vertexConsumers,
                int light, int overlay);
}
