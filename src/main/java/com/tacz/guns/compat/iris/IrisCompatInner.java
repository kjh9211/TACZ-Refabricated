package com.tacz.guns.compat.iris;

import cn.sh1rocu.tacz.client.render.MultiBufferSource;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shadows.ShadowRenderingState;

public class IrisCompatInner {
    /**
     * TODO(26.3): Iris 的手部渲染改走提交式管线，不再暴露可直接写入的 BufferSource。
     */
    public static MultiBufferSource getHandBufferSource() {
        return null;
    }

    public static boolean isPackInUseQuick() {
        return Iris.isPackInUseQuick();
    }

    public static boolean isRenderShadow() {
        return ShadowRenderingState.areShadowsCurrentlyBeingRendered();
    }

    /**
     * 26.3 版 Iris 移除了 batchedentityrendering，无需手动 flush。
     */
    public static boolean endBatch(MultiBufferSource bufferSource) {
        return false;
    }
}
