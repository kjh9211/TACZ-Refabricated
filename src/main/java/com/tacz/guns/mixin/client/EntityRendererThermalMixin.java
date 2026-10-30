package com.tacz.guns.mixin.client;

import net.minecraft.world.entity.LivingEntity;
import com.tacz.guns.client.renderer.TaczRenderStateKeys;
import com.tacz.guns.client.renderer.scope.ScopeThermalRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererThermalMixin<T extends Entity, S extends EntityRenderState> {
    /**
     * 渲染状态不持有实体，提取时先判定是否为热源。
     */
    @Inject(method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
            at = @At("RETURN"))
    private void tacz$markHeatSource(T entity, float partialTicks, CallbackInfoReturnable<S> cir) {
        ScopeThermalRenderer.markHeatSource(entity, cir.getReturnValue());
        if (entity instanceof LivingEntity living) {
            cir.getReturnValue().setData(TaczRenderStateKeys.LIVING_ENTITY, living);
        }
    }
}
