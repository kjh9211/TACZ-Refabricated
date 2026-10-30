package com.tacz.guns.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.renderer.scope.ScopeThermalRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    /**
     * 热源实体提交期间，其模型提交同时记录到热成像掩码（见 SubmitNodeCollectionMixin）。
     */
    @WrapMethod(method = "submit")
    private <S extends EntityRenderState> void tacz$captureThermalVertices(S state, CameraRenderState camera,
                                                                         double x, double y, double z,
                                                                         PoseStack poseStack, SubmitNodeCollector collector,
                                                                         Operation<Void> original) {
        boolean began = ScopeThermalRenderer.beginEntity(state);
        try {
            original.call(state, camera, x, y, z, poseStack, collector);
        } finally {
            ScopeThermalRenderer.endEntity(began);
        }
    }
}
