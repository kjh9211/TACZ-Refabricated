package com.tacz.guns.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.api.client.event.RenderItemInHandBobEvent;
import com.tacz.guns.api.client.event.RenderLevelBobEvent;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.client.renderer.other.GunHurtBobTweak;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.tacz.guns.client.renderer.scope.ScopeRenderer;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import com.tacz.guns.config.client.RenderConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /**
     * 26.3 的手部与世界共用 bobHurt/bobView；手部渲染期间置位，用来区分两类事件。
     */
    @Unique
    private boolean tacz$renderingHand;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void tacz$beginScopeFrame(CallbackInfo ci) {
        ScopeRenderer.beginFrame();
    }

    /**
     * 瞄具：手部渲染前保存世界画面，手部渲染后（屏幕效果之前）按记录执行掩码与合成。
     */
    @WrapOperation(method = "render3dHud", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
    private void tacz$renderScopesAroundHands(GameRenderer renderer, CameraRenderState camera, PlayerRenderState player,
                                              GpuTextureView depth, Operation<Void> original) {
        ScopeRenderer.beforeHands();
        tacz$renderingHand = true;
        try {
            original.call(renderer, camera, player, depth);
        } finally {
            tacz$renderingHand = false;
        }
        ScopeRenderer.afterHands(depth);
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    public void onBobHurt(CameraRenderState cameraState, PoseStack pMatrixStack, CallbackInfo ci) {
        float pPartialTicks = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        // 取消受伤导致的视角摇晃
        if (Minecraft.getInstance().getCameraEntity() instanceof LocalPlayer player && !player.isDeadOrDying()) {
            if (GunHurtBobTweak.onHurtBobTweak(player, pMatrixStack, pPartialTicks)) {
                ci.cancel();
                return;
            }
        }
        // 触发其他事件
        boolean cancel;
        if (tacz$renderingHand) {
            var event = new RenderItemInHandBobEvent.BobHurt();
            RenderItemInHandBobEvent.HURT.invoker().post(event);
            cancel = event.isCanceled();
        } else {
            var event = new RenderLevelBobEvent.BobHurt();
            RenderLevelBobEvent.HURT.invoker().post(event);
            cancel = event.isCanceled();
        }
        if (cancel) {
            ci.cancel();
        }
    }

    // 第三个旋转是受伤倾斜；保持死亡旋转及受击方向的前后旋转不变。
    @ModifyArg(method = "bobHurt", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V", ordinal = 2), index = 1)
    private float tacz$scaleHeldGunHurtTilt(float angle) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.getCameraType().isFirstPerson()
                && minecraft.getCameraEntity() instanceof LocalPlayer player
                && !player.isDeadOrDying()
                && player.getMainHandItem().getItem() instanceof AbstractGunItem) {
            // 正面和背面受击以俯仰为主，额外减半；侧面保持配置倍率，斜向平滑过渡。
            float frontBackWeight = Math.abs(Mth.sin(player.getHurtDir() * Mth.DEG_TO_RAD));
            float directionMultiplier = 1.0F - 0.5F * frontBackWeight;
            return angle * RenderConfig.GUN_HURT_BOB_MULTIPLIER.get().floatValue() * directionMultiplier;
        }
        return angle;
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBobView(CameraRenderState cameraState, PoseStack pMatrixStack, CallbackInfo ci) {
        boolean cancel;
        if (tacz$renderingHand) {
            var event = new RenderItemInHandBobEvent.BobView();
            RenderItemInHandBobEvent.VIEW.invoker().post(event);
            cancel = event.isCanceled();
        } else {
            var event = new RenderLevelBobEvent.BobView();
            RenderLevelBobEvent.VIEW.invoker().post(event);
            cancel = event.isCanceled();
        }
        if (cancel) {
            ci.cancel();
        }
    }

}
