package com.tacz.guns.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.renderer.scope.ScopeThermalRenderer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 所有模型/自定义几何提交最终都落到 SubmitNodeCollection；热源实体提交期间顺带记录其几何。
 */
@Mixin(SubmitNodeCollection.class)
public abstract class SubmitNodeCollectionMixin {
    @Inject(method = "submitModel", at = @At("HEAD"))
    private <S> void tacz$captureThermalModel(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType,
                                             int lightCoords, int overlayCoords, int tintedColor,
                                             @Nullable UvMapping uvMapping, int outlineColor, CallbackInfo ci) {
        ScopeThermalRenderer.captureModel(model, state, poseStack, renderType, lightCoords, overlayCoords, tintedColor, uvMapping);
    }

    @Inject(method = "submitCustomGeometry", at = @At("HEAD"))
    private void tacz$captureThermalGeometry(PoseStack poseStack, RenderType renderType,
                                             SubmitNodeCollector.CustomGeometryRenderer renderer, CallbackInfo ci) {
        ScopeThermalRenderer.captureCustom(poseStack, renderType, renderer);
    }
}
