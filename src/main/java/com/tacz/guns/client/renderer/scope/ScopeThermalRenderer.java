package com.tacz.guns.client.renderer.scope;

import cn.sh1rocu.tacz.client.render.RecordingVertexConsumer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.item.IAttachment;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.client.util.ClientRegistryAccess;
import com.tacz.guns.compat.iris.IrisCompat;
import com.tacz.guns.config.client.RenderConfig;
import com.tacz.guns.util.ThermalImagingHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * 热成像目标掩码：在实体提交时顺带记录热源实体的几何（不额外动画或渲染实体），
 * 主场景渲染结束时以场景深度绘制为白色剪影，供热成像镜片使用。
 */
@Environment(EnvType.CLIENT)
public final class ScopeThermalRenderer {
    public static final RenderStateDataKey<Boolean> HEAT_SOURCE = RenderStateDataKey.create(() -> "tacz:heat_source");
    private static final ScopeGpu.ScreenTexture TARGET = new ScopeGpu.ScreenTexture("thermal", GpuFormat.RGBA8_UNORM);
    private static final Map<RenderType, RecordingVertexConsumer> CAPTURED = new LinkedHashMap<>();
    private static final Vector4f WHITE = new Vector4f(1, 1, 1, 1);
    private static @Nullable Matrix4f modelView;
    private static int capturing;
    private static boolean ready;
    private static @Nullable Boolean thermalScope;

    private ScopeThermalRenderer() {
    }

    public static void beginFrame() {
        CAPTURED.clear();
        modelView = null;
        capturing = 0;
        ready = false;
        thermalScope = null;
    }

    public static boolean enabled() {
        Minecraft mc = Minecraft.getInstance();
        if (!RenderConfig.EXPERIMENTAL_SCOPE_LENS.get() || !RenderConfig.SCOPE_THERMAL_ENABLE.get()
                || mc.level == null || mc.player == null || mc.getCameraEntity() != mc.player
                || !mc.options.getCameraType().isFirstPerson() || mc.gameRenderer.gameRenderState().guiRenderState.isHudHidden
                || IClientPlayerGunOperator.fromLocalPlayer(mc.player)
                .getClientAimingProgress(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true)) <= 0.001f
                || IrisCompat.isRenderShadow()) return false;
        // 每帧只解析一次配件，而不是每个实体一次
        if (thermalScope == null) thermalScope = hasThermalScope(mc.player.getMainHandItem());
        return thermalScope;
    }

    private static boolean hasThermalScope(ItemStack gunItem) {
        IGun gun = IGun.getIGunOrNull(gunItem);
        if (gun == null) return false;
        ItemStack scope = gun.getAttachment(ClientRegistryAccess.registries(), gunItem, AttachmentType.SCOPE);
        if (scope.isEmpty()) scope = gun.getBuiltinAttachment(gunItem, AttachmentType.SCOPE);
        IAttachment attachment = IAttachment.getIAttachmentOrNull(scope);
        if (attachment == null) return false;
        var index = TimelessAPI.getClientAttachmentIndex(attachment.getAttachmentId(scope)).orElse(null);
        if (index == null) return false;
        var variant = TimelessAPI.getClientAttachmentVariantIndex(scope).orElse(null);
        // 与 AttachmentRender 的替换/叠加选择一致，包括模型不可用时的回退
        if (variant != null && variant.getAttachmentModel() != null && variant.getModelTexture() != null) {
            boolean variantThermal = variant.isScope() && variant.getScopeLens().getVisionMode().isThermal();
            if (variant.isReplaceMode()) return variantThermal;
            if (variantThermal) return true;
        }
        return index.isScope() && index.getScopeLens().getVisionMode().isThermal();
    }

    /**
     * 提取实体渲染状态时标记热源，供提交阶段判断。
     */
    public static void markHeatSource(Entity entity, EntityRenderState state) {
        boolean heat = entity.isAlive() && !entity.isInvisible() && !entity.isSpectator()
                && entity != Minecraft.getInstance().getCameraEntity() && ThermalImagingHelper.isHeatSource(entity);
        state.setData(HEAT_SOURCE, heat);
    }

    /**
     * 包住单个实体的提交；嵌套实体（乘客等）按自身标记判断，不继承外层。
     */
    public static boolean beginEntity(EntityRenderState state) {
        boolean heat = Boolean.TRUE.equals(state.getData(HEAT_SOURCE)) && enabled();
        if (heat) {
            if (modelView == null) modelView = RenderSystem.getModelViewMatrixCopy();
            capturing++;
        }
        return heat;
    }

    public static void endEntity(boolean began) {
        if (began) capturing--;
    }

    /**
     * 与 ModelFeatureRenderer 渲染单个模型提交的方式相同（含 UV 映射），只是写入掩码记录。
     */
    public static <S> void captureModel(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType,
                                        int lightCoords, int overlayCoords, int tintedColor, @Nullable UvMapping uvMapping) {
        VertexConsumer buffer = buffer(renderType);
        if (buffer == null) return;
        if (uvMapping != null) buffer = uvMapping.wrap(buffer);
        model.setupAnim(state);
        model.renderToBuffer(poseStack, buffer, lightCoords, overlayCoords, tintedColor);
    }

    public static void captureCustom(PoseStack poseStack, RenderType renderType, SubmitNodeCollector.CustomGeometryRenderer renderer) {
        VertexConsumer buffer = buffer(renderType);
        if (buffer != null) renderer.render(poseStack.last(), buffer);
    }

    private static @Nullable VertexConsumer buffer(RenderType renderType) {
        // 只取会参与实体描边的材质（即实体本体），与原版描边生成器一致
        if (capturing <= 0 || renderType.isOutline() || renderType.outline().isEmpty()
                || renderType.primitiveTopology() != PrimitiveTopology.QUADS) return null;
        return CAPTURED.computeIfAbsent(renderType, type -> new RecordingVertexConsumer());
    }

    /**
     * 主场景结束时调用：深度缓冲中是完整的场景深度，投影为世界投影。
     */
    public static void onLevelEnd(LevelRenderContext context) {
        capturing = 0;
        if (CAPTURED.isEmpty() || modelView == null || IrisCompat.isRenderShadow()) return;
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTextureView depth = main.getDepthTextureView();
        GpuTextureView color = main.getColorTextureView();
        if (depth == null || color == null) return;
        int width = color.getWidth(0);
        int height = color.getHeight(0);
        TARGET.ensure(width, height);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        List<ScopeRenderer.MaskDraw> draws = new ArrayList<>();
        ScopeRenderer.withModelView(modelView, () -> {
            for (Map.Entry<RenderType, RecordingVertexConsumer> part : CAPTURED.entrySet()) {
                PreparedRenderType.Texture texture = ScopeGpu.sampler0(part.getKey().prepare());
                if (texture == null) continue;
                ScopeGpu.Mesh mesh = ScopeRenderer.VERTICES.upload(encoder, part.getValue(),
                        DefaultVertexFormat.POSITION_TEX, PrimitiveTopology.QUADS);
                if (mesh != null) draws.add(new ScopeRenderer.MaskDraw(texture, mesh));
            }
        });
        var transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(modelView), WHITE);
        try (RenderPass pass = encoder.createRenderPass(() -> "TACZ thermal mask", TARGET.view(),
                Optional.of(ScopeGpu.TRANSPARENT), depth, OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(ScopePipelines.THERMAL_MASK));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transform);
            for (ScopeRenderer.MaskDraw draw : draws) {
                pass.setUniform("Sampler0", draw.texture().textureView(), draw.texture().sampler());
                draw.mesh().draw(pass);
            }
        }
        CAPTURED.clear();
        ready = true;
    }

    static @Nullable GpuTextureView view(int width, int height) {
        return ready && TARGET.matches(width, height) ? TARGET.view() : null;
    }

    static void close() {
        beginFrame();
        TARGET.close();
    }
}
