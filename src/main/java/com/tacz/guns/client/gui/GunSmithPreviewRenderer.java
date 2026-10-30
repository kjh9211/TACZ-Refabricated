package com.tacz.guns.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * 枪械工作台的旋转 3D 预览。26.3 的 GUI 不能直接改 ModelView 绘制物品，改为画中画（PiP）渲染到纹理。
 */
@Environment(EnvType.CLIENT)
public final class GunSmithPreviewRenderer extends PictureInPictureRenderer<GunSmithPreviewRenderer.State> {
    public static void register() {
        PictureInPictureRendererRegistry.register(context -> new GunSmithPreviewRenderer());
    }

    /**
     * 在 (x0, y0)-(x1, y1) 区域内绘制物品：先绕 X 轴俯仰 {@code pitch}，再绕 Y 轴旋转 {@code yaw}，{@code scale} 为每格像素数。
     */
    public static void draw(GuiGraphicsExtractor graphics, ItemStack stack, int x0, int y0, int x1, int y1,
                            float scale, float pitch, float yaw) {
        ItemStackRenderState item = new ItemStackRenderState();
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.FIXED, mc.level, null, 0);
        if (item.isEmpty()) return;
        ScreenRectangle scissor = graphics.scissorStack.peek();
        graphics.guiRenderState.addPicturesInPictureState(new State(item, pitch, yaw, x0, y0, x1, y1, scale, scissor,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissor)));
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected void renderToTexture(State state, PoseStack poseStack, SubmitNodeCollector collector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_FLAT);
        // 纹理坐标 Y 向下，物品模型 Y 向上
        poseStack.scale(1.0F, -1.0F, 1.0F);
        poseStack.rotate(Axis.XP.rotationDegrees(state.pitch()));
        poseStack.rotate(Axis.YP.rotationDegrees(state.yaw()));
        state.item().submit(poseStack, collector, 0xF000F0, OverlayTexture.NO_OVERLAY, 0);
    }

    @Override
    protected String getTextureLabel() {
        return "tacz gun smith preview";
    }

    public record State(ItemStackRenderState item, float pitch, float yaw, int x0, int y0, int x1, int y1, float scale,
                        @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds)
            implements PictureInPictureRenderState {
    }
}
