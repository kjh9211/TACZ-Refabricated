package com.tacz.guns.client.renderer.scope;

import cn.sh1rocu.tacz.client.render.RecordingVertexConsumer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.resource.pojo.display.attachment.ScopeLensConfig;
import com.tacz.guns.compat.iris.IrisCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * 第一人称瞄具渲染。
 * <p>
 * 1.21.1 版在提交手部模型时直接改 GL 模板状态并立即绘制；26.3 的渲染是先提交、后统一执行，且渲染抽象没有模板缓冲。
 * 现在的做法：
 * <ol>
 *     <li>提交阶段（{@link Session}）只记录几何与步骤，不绘制；</li>
 *     <li>手部渲染前复制一份世界画面；</li>
 *     <li>手部渲染完成后按记录顺序执行：目镜编号写入掩码纹理（替代模板值），
 *     部件先画进图层纹理再按掩码/眼框合成到主画面，眼框内用世界画面盖住枪身（替代原先枪身的模板测试）。</li>
 * </ol>
 * 原先的模板值语义：目镜 i 写入 i+1（重叠处取较大值），眼框把对应目镜区域翻转为 ~(i+1)；
 * 这里眼框改在着色器里按视图空间圆盘解析判断，不再写入掩码。
 */
@Environment(EnvType.CLIENT)
public final class ScopeRenderer {
    /** 合成模式，需与 scope_composite.fsh 一致。 */
    static final int OUTSIDE_OCULARS = 0;
    static final int OCULAR_OUTSIDE_EYE_BOX = 1;
    static final int OCULAR = 2;
    static final int RESTORE_WORLD = 3;

    private static final List<Op> OPS = new ArrayList<>();
    private static final ScopeGpu.ScreenTexture MASK = new ScopeGpu.ScreenTexture("mask", ScopePipelines.MASK_FORMAT);
    private static final ScopeGpu.ScreenTexture LAYER = new ScopeGpu.ScreenTexture("layer", GpuFormat.RGBA8_UNORM);
    private static final ScopeGpu.ScreenTexture WORLD = new ScopeGpu.ScreenTexture("world", GpuFormat.RGBA8_UNORM);
    private static ScopeGpu.@Nullable ScreenTexture depth;
    private static final ScopeGpu.UniformPool COMPOSITE_UNIFORMS = new ScopeGpu.UniformPool("scope composite UBO",
            ScopePipelines.COMPOSITE_UBO_SIZE);
    static final ScopeGpu.VertexArena VERTICES = new ScopeGpu.VertexArena();
    private static @Nullable Matrix4f projection;
    private static boolean worldCaptured;

    private ScopeRenderer() {
    }

    public static void init() {
        ScopePipelines.init();
    }

    /**
     * 眼框：视图空间中 z = -90 平面上的圆盘。
     */
    public record EyeBox(float centerX, float centerY, float radius) {
    }

    /**
     * 每次在第一人称渲染瞄具时创建，按原模板流程的顺序登记各步骤。
     */
    public static Session session() {
        if (projection == null) {
            projection = Minecraft.getInstance().gameRenderer.hudProjection.getMatrix(new Matrix4f());
        }
        return new Session(RenderSystem.getModelViewMatrixCopy(), projection);
    }

    public static final class Session {
        private final Matrix4f modelView;
        private final Matrix4f projection;

        private Session(Matrix4f modelView, Matrix4f projection) {
            this.modelView = modelView;
            this.projection = projection;
        }

        public Matrix4f modelView() {
            return modelView;
        }

        public Matrix4f projection() {
            return projection;
        }

        /** 新的瞄具：清空目镜编号。 */
        public void clearMask() {
            OPS.add(new ClearMask());
        }

        /** 目镜 {@code id}（1~255）写入掩码，重叠处保留较大编号。 */
        public void stamp(ScopeGeometry geometry, int id) {
            if (!geometry.isEmpty()) OPS.add(new Stamp(geometry, id, modelView));
        }

        /** 只在没有目镜的位置绘制（镜身）。 */
        public void drawOutsideOculars(ScopeGeometry geometry) {
            draw(geometry, OUTSIDE_OCULARS, 0, null, true);
        }

        /** 目镜 {@code id} 眼框以外的部分（目镜黑色遮罩）。 */
        public void drawOcularOutsideEyeBox(ScopeGeometry geometry, int id, EyeBox eyeBox) {
            draw(geometry, OCULAR_OUTSIDE_EYE_BOX, id, eyeBox, true);
        }

        /** 目镜 {@code id} 范围内；有眼框时只在眼框内（分划）。 */
        public void drawInOcular(ScopeGeometry geometry, int id, @Nullable EyeBox eyeBox, boolean depthTest) {
            draw(geometry, OCULAR, id, eyeBox, depthTest);
        }

        /** 眼框内恢复手部渲染前的画面，即「镜内不渲染枪体」。 */
        public void restoreWorld(int id, EyeBox eyeBox) {
            OPS.add(new Restore(id, eyeBox));
        }

        /** 眼框内的镜片效果，之后再绘制的分划叠在其上。 */
        public void lens(int id, EyeBox eyeBox, ScopeLensConfig config, ScopeLensRenderer.Bounds bounds) {
            OPS.add(new Lens(id, eyeBox, config, bounds));
        }

        private void draw(ScopeGeometry geometry, int mode, int id, @Nullable EyeBox eyeBox, boolean depthTest) {
            if (!geometry.isEmpty()) OPS.add(new Draw(geometry, mode, id, eyeBox, depthTest, modelView));
        }
    }

    sealed interface Op permits ClearMask, Stamp, Draw, Restore, Lens {
    }

    record ClearMask() implements Op {
    }

    record Stamp(ScopeGeometry geometry, int id, Matrix4f modelView) implements Op {
    }

    record Draw(ScopeGeometry geometry, int mode, int id, @Nullable EyeBox eyeBox, boolean depthTest,
                Matrix4f modelView) implements Op {
    }

    record Restore(int id, EyeBox eyeBox) implements Op {
    }

    record Lens(int id, EyeBox eyeBox, ScopeLensConfig config, ScopeLensRenderer.Bounds bounds) implements Op {
    }

    /**
     * 每帧渲染世界前调用。热成像在主场景结束时、瞄具在手部之后上传顶点，共用同一帧的顶点缓冲。
     */
    public static void beginFrame() {
        VERTICES.beginFrame();
        ScopeThermalRenderer.beginFrame();
    }

    /**
     * 手部渲染前调用：持枪第一人称时保存当前（尚无手部的）画面，供眼框还原与镜片取样。
     */
    public static void beforeHands() {
        OPS.clear();
        projection = null;
        worldCaptured = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson() || IrisCompat.isRenderShadow()
                || IGun.getIGunOrNull(mc.player.getMainHandItem()) == null) {
            return;
        }
        GpuTexture color = mc.gameRenderer.mainRenderTarget().getColorTexture();
        if (color == null) return;
        int width = color.getWidth(0);
        int height = color.getHeight(0);
        WORLD.ensure(width, height);
        RenderSystem.getDevice().createCommandEncoder()
                .copyTextureToTexture(color, WORLD.texture(), 0, 0, 0, 0, 0, width, height);
        worldCaptured = true;
    }

    /**
     * 手部渲染完成后调用，此时深度缓冲中是手部深度，投影仍为手部投影。
     */
    public static void afterHands(GpuTextureView handDepth) {
        if (OPS.isEmpty()) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTextureView colorView = main.getColorTextureView();
        if (colorView == null || projection == null) {
            OPS.clear();
            return;
        }
        int width = colorView.getWidth(0);
        int height = colorView.getHeight(0);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        Matrix4f inverseProjection = new Matrix4f(projection).invert();
        try {
            MASK.ensure(width, height);
            LAYER.ensure(width, height);
            GpuTexture handDepthTexture = handDepth.texture();
            if (depth == null || handDepthTexture.getFormat() != depthFormat) {
                if (depth != null) depth.close();
                depthFormat = handDepthTexture.getFormat();
                depth = new ScopeGpu.ScreenTexture("depth", depthFormat);
            }
            depth.ensure(width, height);
            COMPOSITE_UNIFORMS.beginFrame();
            ScopeLensRenderer.beginFrame();
            boolean world = worldCaptured && WORLD.matches(width, height);
            encoder.clearColorTexture(MASK.texture(), ScopeGpu.TRANSPARENT);
            for (Op op : OPS) {
                switch (op) {
                    case ClearMask ignored -> encoder.clearColorTexture(MASK.texture(), ScopeGpu.TRANSPARENT);
                    case Stamp stamp -> stamp(encoder, stamp);
                    case Draw draw -> draw(encoder, draw, handDepthTexture, colorView, inverseProjection, world, width, height);
                    case Restore restore -> {
                        if (world) {
                            composite(encoder, colorView, RESTORE_WORLD, restore.id(), restore.eyeBox(), inverseProjection);
                        }
                    }
                    case Lens lens -> {
                        if (world) {
                            ScopeLensRenderer.draw(encoder, colorView, MASK.view(), WORLD.view(), inverseProjection,
                                    lens, width, height);
                        }
                    }
                }
            }
        } finally {
            OPS.clear();
            worldCaptured = false;
            projection = null;
        }
    }

    private static @Nullable GpuFormat depthFormat;

    private static void stamp(CommandEncoder encoder, Stamp stamp) {
        List<MaskDraw> draws = new ArrayList<>();
        withModelView(stamp.modelView(), () -> {
            for (Map.Entry<RenderType, RecordingVertexConsumer> part : stamp.geometry().parts().entrySet()) {
                RenderType type = part.getKey();
                if (type.primitiveTopology() != PrimitiveTopology.QUADS) continue;
                PreparedRenderType.Texture texture = ScopeGpu.sampler0(type.prepare());
                if (texture == null) continue;
                ScopeGpu.Mesh mesh = VERTICES.upload(encoder, part.getValue(), DefaultVertexFormat.POSITION_TEX, PrimitiveTopology.QUADS);
                if (mesh != null) draws.add(new MaskDraw(texture, mesh));
            }
        });
        if (draws.isEmpty()) return;
        var transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(stamp.modelView()),
                new Vector4f(stamp.id() / 255f, 0, 0, 1));
        try (RenderPass pass = encoder.createRenderPass(() -> "TACZ scope ocular mask", MASK.view(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(ScopePipelines.STAMP));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transform);
            for (MaskDraw draw : draws) {
                pass.setUniform("Sampler0", draw.texture().textureView(), draw.texture().sampler());
                draw.mesh().draw(pass);
            }
        }
    }

    record MaskDraw(PreparedRenderType.Texture texture, ScopeGpu.Mesh mesh) {
    }

    private record LayerDraw(PreparedRenderType type, ScopeGpu.Mesh mesh) {
    }

    private static void draw(CommandEncoder encoder, Draw draw, GpuTexture handDepth, GpuTextureView colorView,
                             Matrix4f inverseProjection, boolean world, int width, int height) {
        if (draw.mode() == OCULAR_OUTSIDE_EYE_BOX && draw.eyeBox() == null) return;
        List<LayerDraw> draws = new ArrayList<>();
        withModelView(draw.modelView(), () -> {
            for (Map.Entry<RenderType, RecordingVertexConsumer> part : draw.geometry().parts().entrySet()) {
                RenderType type = part.getKey();
                ScopeGpu.Mesh mesh = VERTICES.upload(encoder, part.getValue(), type.format(), type.primitiveTopology());
                if (mesh != null) draws.add(new LayerDraw(type.prepare(), mesh));
            }
        });
        if (draws.isEmpty()) return;
        // 每层用独立的深度副本：被掩码丢弃的像素不能把深度留给后续步骤。
        if (draw.depthTest()) {
            encoder.copyTextureToTexture(handDepth, depth.texture(), 0, 0, 0, 0, 0, width, height);
        }
        try (RenderPass pass = encoder.createRenderPass(() -> "TACZ scope layer", LAYER.view(),
                Optional.of(ScopeGpu.TRANSPARENT), depth.view(),
                draw.depthTest() ? OptionalDouble.empty() : OptionalDouble.of(0.0))) {
            RenderSystem.bindDefaultUniforms(pass);
            for (LayerDraw layerDraw : draws) {
                drawPrepared(pass, layerDraw.type(), layerDraw.mesh());
            }
        }
        composite(encoder, colorView, draw.mode(), draw.id(), draw.eyeBox(), inverseProjection);
    }

    /** 与 PreparedRenderType#draw 相同，只是顶点来自本类的缓冲。 */
    private static void drawPrepared(RenderPass pass, PreparedRenderType type, ScopeGpu.Mesh mesh) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(type.pipeline()));
        pass.setUniform("DynamicTransforms", type.dynamicTransforms());
        for (PreparedRenderType.Texture texture : type.textures()) {
            pass.setUniform(texture.name(), texture.textureView(), texture.sampler());
        }
        mesh.draw(pass);
    }

    private static void composite(CommandEncoder encoder, GpuTextureView colorView, int mode, int id,
                                  @Nullable EyeBox eyeBox, Matrix4f inverseProjection) {
        GpuBuffer uniforms;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, ScopePipelines.COMPOSITE_UBO_SIZE)
                    .putMat4f(inverseProjection)
                    .putVec4(eyeBox == null ? 0 : eyeBox.centerX(), eyeBox == null ? 0 : eyeBox.centerY(),
                            eyeBox == null ? 0 : eyeBox.radius(), eyeBox == null ? 0 : 1)
                    .putInt(mode)
                    .putInt(id)
                    .get();
            uniforms = COMPOSITE_UNIFORMS.write(encoder, data);
        }
        GpuTextureView world = WORLD.matches(colorView.getWidth(0), colorView.getHeight(0)) ? WORLD.view() : LAYER.view();
        try (RenderPass pass = encoder.createRenderPass(() -> "TACZ scope composite", colorView, Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(ScopePipelines.COMPOSITE));
            pass.setUniform("ScopeComposite", uniforms);
            pass.setUniform("LayerSampler", LAYER.view(), ScopeGpu.nearest());
            pass.setUniform("MaskSampler", MASK.view(), ScopeGpu.nearest());
            pass.setUniform("WorldSampler", world, ScopeGpu.nearest());
            pass.draw(3, 1, 0, 0);
        }
    }

    /** RenderType#prepare 取当前 ModelView 计算 DynamicTransforms，需临时换成录制时的矩阵。 */
    static void withModelView(Matrix4f modelView, Runnable action) {
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(modelView);
        try {
            action.run();
        } finally {
            stack.popMatrix();
        }
    }

    public static void close() {
        OPS.clear();
        MASK.close();
        LAYER.close();
        WORLD.close();
        if (depth != null) depth.close();
        depth = null;
        COMPOSITE_UNIFORMS.close();
        VERTICES.close();
        ScopeLensRenderer.close();
        ScopeThermalRenderer.close();
    }
}
