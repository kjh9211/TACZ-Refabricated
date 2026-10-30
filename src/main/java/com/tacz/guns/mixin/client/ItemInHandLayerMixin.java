package com.tacz.guns.mixin.client;

import cn.sh1rocu.tacz.client.render.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.model.functional.MuzzleFlashRender;
import com.tacz.guns.client.model.functional.ShellRender;
import com.tacz.guns.client.particle.ThirdPersonMuzzleParticleManager;
import com.tacz.guns.client.renderer.TaczRenderStateKeys;
import com.tacz.guns.client.renderer.other.HumanoidOffhandRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
public class ItemInHandLayerMixin {
    @Inject(method = "submit", at = @At("TAIL"))
    private void tacz$afterSubmit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, ArmedEntityRenderState state,
                                  float yRot, float xRot, CallbackInfo ci) {
        MuzzleFlashRender.isSelf = false;
        ShellRender.isSelf = false;
        // 第三人称持枪层提交结束，清除当前实体关联
        ThirdPersonMuzzleParticleManager.currentEntity = null;
        LivingEntity entity = state.getData(TaczRenderStateKeys.LIVING_ENTITY);
        if (entity != null) {
            HumanoidOffhandRender.renderGun(entity, poseStack, MultiBufferSource.of(collector), lightCoords);
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void tacz$beforeArmWithItem(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack itemStack, HumanoidArm arm,
                                        PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, CallbackInfo ci) {
        LivingEntity entity = state.getData(TaczRenderStateKeys.LIVING_ENTITY);
        if (entity == null) {
            return;
        }
        // 记录正在提交第三人称持枪层的实体，供物品渲染时捕获枪口世界坐标
        ThirdPersonMuzzleParticleManager.currentEntity = entity;
        if (entity.equals(Minecraft.getInstance().player)) {
            MuzzleFlashRender.isSelf = true;
            ShellRender.isSelf = true;
        }
        if (IGun.mainHandHoldGun(entity) && arm == HumanoidArm.LEFT) {
            ci.cancel();
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("TAIL"))
    private void tacz$afterArmWithItem(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack itemStack, HumanoidArm arm,
                                       PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, CallbackInfo ci) {
        MuzzleFlashRender.isSelf = false;
        ShellRender.isSelf = false;
    }
}
