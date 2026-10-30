package com.tacz.guns.util;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.tacz.guns.client.animation.third.AnimationRenderContext;
import com.tacz.guns.client.animation.third.PlayerModelRenderState;
import com.tacz.guns.compat.ar.ARCompat;
import com.tacz.guns.compat.iris.IrisCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import cn.sh1rocu.tacz.client.render.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;

@Environment(EnvType.CLIENT)
public final class RenderHelper {
    public static void blit(PoseStack poseStack, float x, float y, float uOffset, float vOffset, float pWidth, float height, float textureWidth, float textureHeight) {
        blit(poseStack, x, y, pWidth, height, uOffset, vOffset, pWidth, height, textureWidth, textureHeight);
    }

    private static void blit(PoseStack poseStack, float x, float y, float pWidth, float height, float uOffset, float vOffset, float uWidth, float vHeight, float textureWidth, float textureHeight) {
        innerBlit(poseStack, x, x + pWidth, y, y + height, 0, uWidth, vHeight, uOffset, vOffset, textureWidth, textureHeight);
    }

    private static void innerBlit(PoseStack poseStack, float x1, float x2, float y1, float y2, float blitOffset, float uWidth, float vHeight, float uOffset, float vOffset, float textureWidth, float textureHeight) {
        innerBlit(poseStack.last().pose(), x1, x2, y1, y2, blitOffset, (uOffset + 0.0F) / textureWidth, (uOffset + uWidth) / textureWidth, (vOffset + 0.0F) / textureHeight, (vOffset + vHeight) / textureHeight);
    }

    private static void innerBlit(Matrix4f matrix, float x1, float x2, float y1, float y2, float blitOffset, float minU, float maxU, float minV, float maxV) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        BufferBuilder bufferbuilder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bufferbuilder.addVertex(matrix, x1, y2, blitOffset).setUv(minU, maxV);
        bufferbuilder.addVertex(matrix, x2, y2, blitOffset).setUv(maxU, maxV);
        bufferbuilder.addVertex(matrix, x2, y1, blitOffset).setUv(maxU, minV);
        bufferbuilder.addVertex(matrix, x1, y1, blitOffset).setUv(minU, minV);
        BufferUploader.draw(bufferbuilder.buildOrThrow());
    }

    private static final ThreadLocal<SubmitNodeCollector> CURRENT_COLLECTOR = new ThreadLocal<>();

    /**
     * 26.3 没有全局 bufferSource：渲染入口（实体/方块实体/物品/第一人称）在调用旧的无缓冲重载前，
     * 需用此方法登记本次提交所用的 collector。
     */
    public static SubmitScope pushCollector(SubmitNodeCollector collector) {
        SubmitNodeCollector previous = CURRENT_COLLECTOR.get();
        CURRENT_COLLECTOR.set(collector);
        return () -> CURRENT_COLLECTOR.set(previous);
    }

    /** Prefer passing the caller's buffer; old overloads must respect an active shader hand pass. */
    public static MultiBufferSource getBufferSource(ItemDisplayContext context) {
        if (context.firstPerson()) {
            MultiBufferSource handBuffer = IrisCompat.getHandBufferSource();
            if (handBuffer != null) {
                return handBuffer;
            }
        }
        SubmitNodeCollector collector = CURRENT_COLLECTOR.get();
        if (collector == null) {
            throw new IllegalStateException("No SubmitNodeCollector registered; wrap the render entry point with RenderHelper.pushCollector");
        }
        return MultiBufferSource.of(collector);
    }

    public static void renderFirstPersonArm(LocalPlayer player, HumanoidArm hand, PoseStack matrixStack, int combinedLight) {
        renderFirstPersonArm(player, hand, matrixStack, combinedLight, getBufferSource(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND));
    }

    public static void renderFirstPersonArm(LocalPlayer player, HumanoidArm hand, PoseStack matrixStack, int combinedLight, MultiBufferSource buffer) {
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher renderManager = mc.getEntityRenderDispatcher();
        AvatarRenderer renderer = (AvatarRenderer) renderManager.getRenderer(player);

        boolean accelerated = ARCompat.shouldAccelerate();
        if (accelerated) {
            ARCompat.setRenderingLevel();
        }
        // 在第一人称持枪渲染手臂期间，屏蔽我们自己的pa调用
        try (var state = new PlayerModelRenderState(renderer.getModel());
             var scope = AnimationRenderContext.hand(player)) {
            state.prepareArm(hand, !player.isSpectator());
            if (hand == HumanoidArm.RIGHT) {
                renderer.renderRightHand(matrixStack, buffer, combinedLight, player);
            } else {
                renderer.renderLeftHand(matrixStack, buffer, combinedLight, player);
            }
        } finally {
            if (accelerated) {
                ARCompat.resetRenderingLevel();
            }
        }

        // RenderSystem.setShaderTexture(0, oldId);
    }

    /**
     * 提交式渲染在提交阶段统一绘制，不再有可提前结束的批次；保留以兼容旧调用。
     */
    public static void endBatch(MultiBufferSource buffer, RenderType renderType) {
    }

    public static void endBatch(MultiBufferSource buffer) {
    }

    @FunctionalInterface
    public interface SubmitScope extends AutoCloseable {
        @Override
        void close();
    }
}
