package cn.sh1rocu.tacz.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.util.RenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * 与 {@link LegacyBlockEntityRenderer} 相同：把提取/提交两段式接回旧的 render(entity, yaw, partialTick, ...) 写法。
 */
@Environment(EnvType.CLIENT)
public abstract class LegacyEntityRenderer<T extends Entity> extends EntityRenderer<T, LegacyEntityRenderer.State<T>> {
    protected LegacyEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State<T> createRenderState() {
        return new State<>();
    }

    @Override
    public void extractRenderState(T entity, State<T> state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.entity = entity;
        state.partialTick = partialTicks;
        state.yaw = entity.getYRot(partialTicks);
    }

    @Override
    public void submit(State<T> state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.entity != null) {
            try (var ignored = RenderHelper.pushCollector(collector)) {
                render(state.entity, state.yaw, state.partialTick, poseStack, MultiBufferSource.of(collector), state.lightCoords);
            }
        }
        super.submit(state, poseStack, collector, camera);
    }

    public abstract void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                                MultiBufferSource buffer, int packedLight);

    public static class State<T extends Entity> extends EntityRenderState {
        public @Nullable T entity;
        public float partialTick;
        public float yaw;
    }
}
