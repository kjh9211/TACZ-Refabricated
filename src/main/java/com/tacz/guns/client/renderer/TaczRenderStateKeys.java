package com.tacz.guns.client.renderer;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.world.entity.LivingEntity;

/**
 * 26.3 的实体渲染状态不再持有实体；提取阶段把实体挂到渲染状态上，供第三人称持枪层等提交阶段代码使用。
 */
@Environment(EnvType.CLIENT)
public final class TaczRenderStateKeys {
    public static final RenderStateDataKey<LivingEntity> LIVING_ENTITY = RenderStateDataKey.create(() -> "tacz:living_entity");

    private TaczRenderStateKeys() {
    }
}
