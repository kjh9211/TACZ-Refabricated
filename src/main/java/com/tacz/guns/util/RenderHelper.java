package com.tacz.guns.util;

import org.jspecify.annotations.Nullable;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.resources.Identifier;
import net.minecraft.client.player.AbstractClientPlayer;
import cn.sh1rocu.tacz.client.render.SubmitBufferSource;
import com.mojang.blaze3d.vertex.*;
import com.tacz.guns.client.animation.third.AnimationRenderContext;
import com.tacz.guns.client.animation.third.PlayerModelRenderState;
import com.tacz.guns.compat.ar.ARCompat;
import com.tacz.guns.compat.iris.IrisCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import cn.sh1rocu.tacz.client.render.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;

@Environment(EnvType.CLIENT)
public final class RenderHelper {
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

    /**
     * 取出缓冲背后的 collector；原版模型（手臂等）只能直接提交到 collector。
     */
    public static SubmitNodeCollector collectorOf(MultiBufferSource buffer) {
        if (buffer instanceof SubmitBufferSource submit) {
            return submit.collector();
        }
        SubmitNodeCollector collector = CURRENT_COLLECTOR.get();
        if (collector == null) {
            throw new IllegalStateException("No SubmitNodeCollector registered; wrap the render entry point with RenderHelper.pushCollector");
        }
        return collector;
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
        @SuppressWarnings("unchecked")
        AvatarRenderer<AbstractClientPlayer> renderer = (AvatarRenderer<AbstractClientPlayer>) renderManager.getRenderer(player);
        SubmitNodeCollector collector = collectorOf(buffer);
        Identifier skinTexture = player.getSkin().body().texturePath();

        boolean accelerated = ARCompat.shouldAccelerate();
        if (accelerated) {
            ARCompat.setRenderingLevel();
        }
        // 在第一人称持枪渲染手臂期间，屏蔽我们自己的pa调用
        try (var state = new PlayerModelRenderState(renderer.getModel());
             var scope = AnimationRenderContext.hand(player)) {
            state.prepareArm(hand, !player.isSpectator());
            if (hand == HumanoidArm.RIGHT) {
                renderer.renderRightHand(matrixStack, collector, combinedLight, skinTexture, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
            } else {
                renderer.renderLeftHand(matrixStack, collector, combinedLight, skinTexture, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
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

    /**
     * 替代 26.3 移除的 LevelRenderer#renderLineBox：用 LINES 格式画出 AABB 的 12 条棱。
     */
    public static void renderLineBox(PoseStack.Pose pose, VertexConsumer buffer, AABB box, float red, float green, float blue, float alpha) {
        float x0 = (float) box.minX, y0 = (float) box.minY, z0 = (float) box.minZ;
        float x1 = (float) box.maxX, y1 = (float) box.maxY, z1 = (float) box.maxZ;
        line(pose, buffer, x0, y0, z0, x1, y0, z0, red, green, blue, alpha);
        line(pose, buffer, x0, y1, z0, x1, y1, z0, red, green, blue, alpha);
        line(pose, buffer, x0, y0, z1, x1, y0, z1, red, green, blue, alpha);
        line(pose, buffer, x0, y1, z1, x1, y1, z1, red, green, blue, alpha);
        line(pose, buffer, x0, y0, z0, x0, y1, z0, red, green, blue, alpha);
        line(pose, buffer, x1, y0, z0, x1, y1, z0, red, green, blue, alpha);
        line(pose, buffer, x0, y0, z1, x0, y1, z1, red, green, blue, alpha);
        line(pose, buffer, x1, y0, z1, x1, y1, z1, red, green, blue, alpha);
        line(pose, buffer, x0, y0, z0, x0, y0, z1, red, green, blue, alpha);
        line(pose, buffer, x1, y0, z0, x1, y0, z1, red, green, blue, alpha);
        line(pose, buffer, x0, y1, z0, x0, y1, z1, red, green, blue, alpha);
        line(pose, buffer, x1, y1, z0, x1, y1, z1, red, green, blue, alpha);
    }

    private static void line(PoseStack.Pose pose, VertexConsumer buffer, float xa, float ya, float za, float xb, float yb, float zb,
                             float red, float green, float blue, float alpha) {
        float nx = xb - xa, ny = yb - ya, nz = zb - za;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        nx /= length;
        ny /= length;
        nz /= length;
        buffer.addVertex(pose, xa, ya, za).setColor(red, green, blue, alpha).setNormal(pose, nx, ny, nz).setLineWidth(2.0F);
        buffer.addVertex(pose, xb, yb, zb).setColor(red, green, blue, alpha).setNormal(pose, nx, ny, nz).setLineWidth(2.0F);
    }

    /**
     * 替代 26.3 移除的 ItemRenderer#renderStatic：解析物品模型后提交到缓冲背后的 collector。
     */
    public static void renderItemStatic(ItemStack stack, ItemDisplayContext context, int light, int overlay, PoseStack poseStack,
                                        MultiBufferSource buffer, @Nullable Level level, int seed) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStackRenderState state = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, context, level, null, seed);
        state.submit(poseStack, collectorOf(buffer), light, overlay, 0);
    }
}
