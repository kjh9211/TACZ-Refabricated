package com.tacz.guns.client.renderer.scope;

import cn.sh1rocu.tacz.client.render.MultiBufferSource;
import cn.sh1rocu.tacz.client.render.RecordingVertexConsumer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 瞄具某一步要绘制的几何：按 RenderType 记录已变换的顶点，留到手部渲染之后由 {@link ScopeRenderer} 回放。
 */
@Environment(EnvType.CLIENT)
public final class ScopeGeometry implements MultiBufferSource {
    private final Map<RenderType, RecordingVertexConsumer> parts = new LinkedHashMap<>();

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        return parts.computeIfAbsent(renderType, type -> new RecordingVertexConsumer());
    }

    Map<RenderType, RecordingVertexConsumer> parts() {
        return parts;
    }

    public boolean isEmpty() {
        return parts.isEmpty();
    }
}
