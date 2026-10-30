package com.tacz.guns.client.event;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.config.client.RenderConfig;
import com.tacz.guns.config.util.HeadShotAABBConfigRead;
import com.tacz.guns.util.RenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 在原版实体碰撞箱调试显示开启时，额外画出爆头判定框。
 * 26.3 的实体渲染改为提取/提交，不再有逐实体的渲染后事件，改为在收集提交阶段遍历实体。
 */
@Environment(EnvType.CLIENT)
public class RenderHeadShotAABB {
    public static void onCollectSubmits(LevelRenderContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.showOnlyReducedInfo() || !RenderConfig.HEAD_SHOT_DEBUG_HITBOX.get()
                || !minecraft.debugEntries.isCurrentlyEnabled(DebugScreenEntries.ENTITY_HITBOXES)) {
            return;
        }
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        PoseStack poseStack = context.poseStack();
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || (entity == minecraft.getCameraEntity() && minecraft.options.getCameraType().isFirstPerson())) {
                continue;
            }
            AABB aabb = getHeadShotAabb(living);
            Vec3 pos = entity.getPosition(partialTick).subtract(camera);
            AABB box = aabb.move(pos);
            context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.lines(),
                    (pose, buffer) -> RenderHelper.renderLineBox(pose, buffer, box, 1.0F, 1.0F, 0.0F, 1.0F));
        }
    }

    private static AABB getHeadShotAabb(LivingEntity entity) {
        Identifier entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        AABB aabb = HeadShotAABBConfigRead.getAABB(entityId);
        if (aabb == null) {
            float width = entity.getBbWidth();
            float eyeHeight = entity.getEyeHeight();
            // 扩张 0.01，避免和原版显示重合
            aabb = new AABB(-width / 2, eyeHeight - 0.25, -width / 2, width / 2, eyeHeight + 0.25, width / 2).inflate(0.01);
        }
        return aabb;
    }
}
