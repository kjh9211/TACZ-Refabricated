package cn.sh1rocu.tacz.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.util.RenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 把 26.3 的「提取状态 → 提交」两段式渲染接回旧的 render(blockEntity, partialTick, ...) 写法。
 * <p>
 * 提取与提交在同一帧的渲染线程上先后执行，因此状态里直接持有方块实体引用；
 * 渲染器只读取它，不应在提交阶段修改世界数据。
 */
@Environment(EnvType.CLIENT)
public abstract class LegacyBlockEntityRenderer<T extends BlockEntity>
        implements BlockEntityRenderer<T, LegacyBlockEntityRenderer.State<T>> {

    @Override
    public State<T> createRenderState() {
        return new State<>();
    }

    @Override
    public void extractRenderState(T blockEntity, State<T> state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        state.blockEntity = blockEntity;
        state.partialTick = partialTicks;
    }

    @Override
    public void submit(State<T> state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.blockEntity == null) {
            return;
        }
        try (var ignored = RenderHelper.pushCollector(collector)) {
            render(state.blockEntity, state.partialTick, poseStack, MultiBufferSource.of(collector),
                    state.lightCoords, OverlayTexture.NO_OVERLAY);
        }
    }

    public abstract void render(T blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                                int packedLight, int packedOverlay);

    public static class State<T extends BlockEntity> extends BlockEntityRenderState {
        public @Nullable T blockEntity;
        public float partialTick;
    }
}
