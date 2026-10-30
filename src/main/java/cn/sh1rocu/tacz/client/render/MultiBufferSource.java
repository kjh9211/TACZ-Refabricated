package cn.sh1rocu.tacz.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * 26.3 移除了原版 MultiBufferSource，渲染改为向 {@link SubmitNodeCollector} 提交。
 * 此接口保留旧的 getBuffer 写法，供 TACZ 大量按 RenderType 取缓冲的代码继续使用；
 * 继承 SBM 的同名接口，可直接传给 SBM 的渲染 API。
 */
@Environment(EnvType.CLIENT)
@FunctionalInterface
public interface MultiBufferSource extends cn.sh1rocu.simplebedrockmodel.api.render.MultiBufferSource {
    @Override
    VertexConsumer getBuffer(RenderType renderType);

    /**
     * 写入的顶点在本帧提交阶段由 submitCustomGeometry 回放，调用方无需手动结束批次。
     */
    static MultiBufferSource of(SubmitNodeCollector collector) {
        return new SubmitBufferSource(collector);
    }

    /** SBM 事件等交给 TACZ 的缓冲。 */
    static MultiBufferSource of(cn.sh1rocu.simplebedrockmodel.api.render.MultiBufferSource source) {
        return source instanceof MultiBufferSource tacz ? tacz : source::getBuffer;
    }
}
