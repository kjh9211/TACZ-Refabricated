package com.tacz.guns.client.renderer.scope;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.tacz.guns.client.resource.pojo.display.attachment.ScopeLensConfig;
import com.tacz.guns.compat.iris.IrisCompat;
import com.tacz.guns.config.client.RenderConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Util;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.Optional;

/**
 * 实验性镜片效果：畸变、色散、轮廓暗角及夜视/热成像。
 * 在眼框内对手部渲染前的世界画面重新采样，分划随后叠在其上。
 */
@Environment(EnvType.CLIENT)
public final class ScopeLensRenderer {
    private static final int CONTOUR_MAX_SIZE = 512;
    private static final ScopeGpu.ScreenTexture[] CONTOUR = {
            new ScopeGpu.ScreenTexture("contour A", GpuFormat.RGBA8_UNORM),
            new ScopeGpu.ScreenTexture("contour B", GpuFormat.RGBA8_UNORM)
    };
    private static final ScopeGpu.ScreenTexture BLACK = new ScopeGpu.ScreenTexture("black", GpuFormat.RGBA8_UNORM);
    private static final ScopeGpu.UniformPool LENS_UNIFORMS = new ScopeGpu.UniformPool("scope lens UBO",
            ScopePipelines.LENS_UBO_SIZE);
    private static final ScopeGpu.UniformPool CONTOUR_UNIFORMS = new ScopeGpu.UniformPool("scope contour UBO",
            ScopePipelines.CONTOUR_UBO_SIZE);
    private static boolean blackCleared;

    private ScopeLensRenderer() {
    }

    /**
     * 是否为该目镜启用镜片效果（否则只绘制普通分划）。
     */
    public static boolean enabled(float radius) {
        return RenderConfig.EXPERIMENTAL_SCOPE_LENS.get() && radius > 0.001f && !IrisCompat.isRenderShadow();
    }

    static void beginFrame() {
        LENS_UNIFORMS.beginFrame();
        CONTOUR_UNIFORMS.beginFrame();
    }

    static void draw(CommandEncoder encoder, GpuTextureView colorView, GpuTextureView mask, GpuTextureView world,
                     Matrix4f inverseProjection, ScopeRenderer.Lens lens, int width, int height) {
        Bounds bounds = lens.bounds();
        if (!bounds.isValid()) return;
        ScopeLensConfig config = lens.config();
        float centerU = (bounds.minU + bounds.maxU) * 0.5f;
        float centerV = (bounds.minV + bounds.maxV) * 0.5f;
        float radiusU = (bounds.maxU - bounds.minU) * 0.5f;
        float radiusV = (bounds.maxV - bounds.minV) * 0.5f;
        Contour contour = config.hasEdgeEffects()
                ? prepareContour(encoder, mask, lens.id(), width, height,
                centerU - radiusU, centerV - radiusV, centerU + radiusU, centerV + radiusV)
                : null;

        ScopeVisionMode mode = config.getVisionMode();
        if (mode.isThermal() && !RenderConfig.SCOPE_THERMAL_ENABLE.get()) mode = ScopeVisionMode.NORMAL;
        GpuTextureView thermal = ScopeThermalRenderer.view(width, height);
        int tint = config.getTint();
        float strength = config.getTintStrength();
        ScopeRenderer.EyeBox eyeBox = lens.eyeBox();
        GpuBuffer uniforms;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, ScopePipelines.LENS_UBO_SIZE)
                    .putMat4f(inverseProjection)
                    .putVec4(eyeBox.centerX(), eyeBox.centerY(), eyeBox.radius(), 1)
                    .putVec4(contour == null ? 0 : contour.x(), contour == null ? 0 : contour.y(),
                            contour == null ? 1 : contour.width(), contour == null ? 1 : contour.height())
                    .putVec4(1 + (((tint >> 16) & 0xFF) / 255f - 1) * strength,
                            1 + (((tint >> 8) & 0xFF) / 255f - 1) * strength,
                            1 + ((tint & 0xFF) / 255f - 1) * strength, 1)
                    .putVec2(width, height)
                    .putVec2(centerU, centerV)
                    .putVec2(radiusU, radiusV)
                    .putVec2(contour == null ? 1 : contour.mapWidth(), contour == null ? 1 : contour.mapHeight())
                    .putFloat(config.getDistortion())
                    .putFloat(config.getAberration())
                    .putFloat(config.getEdgeWidth())
                    .putFloat(config.getVignetteStrength())
                    .putFloat(config.getVignetteWidth())
                    .putFloat(config.getVisionGain())
                    .putFloat(config.getVisionNoise())
                    .putFloat((Util.getMillis() % 60000L) / 1000f)
                    .putInt(lens.id())
                    .putInt(contour != null ? 1 : 0)
                    .putInt(mode.ordinal())
                    .putInt(thermal != null ? 1 : 0)
                    .get();
            uniforms = LENS_UNIFORMS.write(encoder, data);
        }
        GpuTextureView black = black(encoder);
        try (RenderPass pass = encoder.createRenderPass(() -> "TACZ scope lens", colorView, Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(ScopePipelines.LENS));
            pass.setUniform("ScopeLens", uniforms);
            pass.setUniform("Sampler0", world, ScopeGpu.linear());
            pass.setUniform("Sampler1", thermal != null ? thermal : black, ScopeGpu.linear());
            pass.setUniform("Sampler2", contour != null ? contour.view() : black, ScopeGpu.nearest());
            pass.setUniform("MaskSampler", mask, ScopeGpu.nearest());
            pass.draw(3, 1, 0, 0);
        }
    }

    private static GpuTextureView black(CommandEncoder encoder) {
        if (!BLACK.matches(1, 1)) blackCleared = false;
        BLACK.ensure(1, 1);
        if (!blackCleared) {
            encoder.clearColorTexture(BLACK.texture(), new Vector4f(0, 0, 0, 1));
            blackCleared = true;
        }
        return BLACK.view();
    }

    private record Contour(GpuTextureView view, int x, int y, int width, int height, int mapWidth, int mapHeight) {
    }

    /**
     * 目镜轮廓的距离场（跳跃泛洪）。只覆盖镜片包围盒，尺寸上限 512。
     */
    private static @Nullable Contour prepareContour(CommandEncoder encoder, GpuTextureView mask, int id,
                                                    int screenWidth, int screenHeight,
                                                    float minU, float minV, float maxU, float maxV) {
        // 外扩两个像素，保证屏幕边缘/眼框以外也有外部种子
        int x = (int) Math.max(0, Math.min(screenWidth, Math.floor((double) minU * screenWidth) - 2));
        int y = (int) Math.max(0, Math.min(screenHeight, Math.floor((double) minV * screenHeight) - 2));
        int right = (int) Math.max(0, Math.min(screenWidth, Math.ceil((double) maxU * screenWidth) + 2));
        int top = (int) Math.max(0, Math.min(screenHeight, Math.ceil((double) maxV * screenHeight) + 2));
        int width = right - x;
        int height = top - y;
        if (width <= 0 || height <= 0) return null;
        float scale = Math.min(1f, (float) CONTOUR_MAX_SIZE / Math.max(width, height));
        int mapWidth = Math.min(CONTOUR_MAX_SIZE, Math.max(1, (int) Math.ceil(width * scale)));
        int mapHeight = Math.min(CONTOUR_MAX_SIZE, Math.max(1, (int) Math.ceil(height * scale)));
        for (ScopeGpu.ScreenTexture texture : CONTOUR) texture.ensure(CONTOUR_MAX_SIZE, CONTOUR_MAX_SIZE);

        contourPass(encoder, ScopePipelines.CONTOUR_SEED, "MaskSampler", mask, CONTOUR[0].view(),
                x, y, width, height, screenWidth, screenHeight, mapWidth, mapHeight, 0, id);
        int source = 0;
        for (int step = Integer.highestOneBit(Math.max(Math.max(mapWidth, mapHeight) - 1, 1)); step > 0; step >>= 1) {
            contourPass(encoder, ScopePipelines.CONTOUR_FLOOD, "Sampler0", CONTOUR[source].view(), CONTOUR[1 - source].view(),
                    x, y, width, height, screenWidth, screenHeight, mapWidth, mapHeight, step, id);
            source = 1 - source;
        }
        // JFA+1：减少多条边/角争夺最近种子时的误差
        contourPass(encoder, ScopePipelines.CONTOUR_FLOOD, "Sampler0", CONTOUR[source].view(), CONTOUR[1 - source].view(),
                x, y, width, height, screenWidth, screenHeight, mapWidth, mapHeight, 1, id);
        source = 1 - source;
        return new Contour(CONTOUR[source].view(), x, y, width, height, mapWidth, mapHeight);
    }

    private static void contourPass(CommandEncoder encoder, RenderPipeline pipeline,
                                    String samplerName, GpuTextureView input, GpuTextureView output,
                                    int x, int y, int width, int height, int screenWidth, int screenHeight,
                                    int mapWidth, int mapHeight, int step, int id) {
        GpuBuffer uniforms;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, ScopePipelines.CONTOUR_UBO_SIZE)
                    .putVec4(x, y, width, height)
                    .putVec2(screenWidth, screenHeight)
                    .putVec2(mapWidth, mapHeight)
                    .putVec2(CONTOUR_MAX_SIZE, CONTOUR_MAX_SIZE)
                    .putVec2((float) width / mapWidth, (float) height / mapHeight)
                    .putInt(step)
                    .putInt(id)
                    .get();
            uniforms = CONTOUR_UNIFORMS.write(encoder, data);
        }
        try (RenderPass pass = encoder.createRenderPass(() -> "TACZ scope contour", output, Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            pass.setUniform("ScopeContour", uniforms);
            pass.setUniform(samplerName, input, ScopeGpu.nearest());
            pass.draw(3, 1, 0, 0);
        }
    }

    static void close() {
        for (ScopeGpu.ScreenTexture texture : CONTOUR) texture.close();
        BLACK.close();
        blackCleared = false;
        LENS_UNIFORMS.close();
        CONTOUR_UNIFORMS.close();
    }

    /**
     * 把目镜几何投影到屏幕，求镜片的 UV 包围盒（与远大于目镜的眼框无关）。
     */
    public static final class Bounds implements VertexConsumer {
        private final Matrix4f transform;
        private final Vector4f point = new Vector4f();
        float minU = Float.POSITIVE_INFINITY;
        float minV = Float.POSITIVE_INFINITY;
        float maxU = Float.NEGATIVE_INFINITY;
        float maxV = Float.NEGATIVE_INFINITY;
        private boolean behindCamera;

        public Bounds(Matrix4f projection, Matrix4f modelView) {
            this.transform = new Matrix4f(projection).mul(modelView);
        }

        public boolean isValid() {
            return !behindCamera && Float.isFinite(minU) && Float.isFinite(minV)
                    && Float.isFinite(maxU) && Float.isFinite(maxV)
                    && maxU - minU > 0.00001f && maxV - minV > 0.00001f;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            point.set(x, y, z, 1).mul(transform);
            if (point.w <= 0.0001f || !Float.isFinite(point.w)) {
                behindCamera = true;
                return this;
            }
            float u = point.x / point.w * 0.5f + 0.5f;
            float v = point.y / point.w * 0.5f + 0.5f;
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }
}
