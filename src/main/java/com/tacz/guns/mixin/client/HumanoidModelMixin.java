package com.tacz.guns.mixin.client;

import com.tacz.guns.client.renderer.TaczRenderStateKeys;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import com.tacz.guns.client.animation.third.InnerThirdPersonManager;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public class HumanoidModelMixin {
    @Shadow
    @Final
    public ModelPart head;
    @Shadow
    @Final
    public ModelPart body;
    @Shadow
    @Final
    public ModelPart leftArm;
    @Shadow
    @Final
    public ModelPart rightArm;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At(value = "TAIL"))
    private void setRotationAnglesHead(HumanoidRenderState state, CallbackInfo ci) {
        // 26.3 的模型只拿到渲染状态，实体由提取阶段挂在状态上
        LivingEntity entity = state.getData(TaczRenderStateKeys.LIVING_ENTITY);
        if (entity != null) {
            InnerThirdPersonManager.setRotationAnglesHead(entity, rightArm, leftArm, body, head, state.walkAnimationSpeed);
        }
    }
}
