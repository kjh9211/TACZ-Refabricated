package cn.sh1rocu.tacz.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.HashMap;
import java.util.Map;

/**
 * 每个 RenderType 首次取缓冲时登记一次 submitCustomGeometry，返回记录顶点的缓冲；
 * 提交阶段回放时顶点早已写完，因此不需要 flush。
 * <p>
 * 调用方写入的顶点已经过自身 PoseStack 变换，所以以单位矩阵提交、原样回放。
 */
@Environment(EnvType.CLIENT)
public final class SubmitBufferSource implements MultiBufferSource {
    private static final PoseStack IDENTITY = new PoseStack();

    private final SubmitNodeCollector collector;
    private final Map<RenderType, RecordingVertexConsumer> buffers = new HashMap<>();

    SubmitBufferSource(SubmitNodeCollector collector) {
        this.collector = collector;
    }

    public SubmitNodeCollector collector() {
        return collector;
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        return buffers.computeIfAbsent(renderType, type -> {
            RecordingVertexConsumer buffer = new RecordingVertexConsumer();
            collector.submitCustomGeometry(IDENTITY, type, (pose, target) -> buffer.replay(target));
            return buffer;
        });
    }
}
