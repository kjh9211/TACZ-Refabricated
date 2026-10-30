package com.tacz.guns.client.renderer.scope;

import cn.sh1rocu.tacz.client.render.RecordingVertexConsumer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * 瞄具渲染共用的 GPU 资源：全屏尺寸的掩码/图层/世界副本/深度草稿纹理、按帧复用的 UBO 与顶点缓冲。
 * 全部只在渲染线程访问。
 */
@Environment(EnvType.CLIENT)
final class ScopeGpu {
    static final Vector4f TRANSPARENT = new Vector4f(0, 0, 0, 0);
    private static final int TEXTURE_USAGE = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC
            | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;

    /** 屏幕尺寸纹理。尺寸或格式变化时重建。 */
    static final class ScreenTexture {
        private final String label;
        private final GpuFormat format;
        private @Nullable GpuTexture texture;
        private @Nullable GpuTextureView view;

        ScreenTexture(String label, GpuFormat format) {
            this.label = label;
            this.format = format;
        }

        ScreenTexture ensure(int width, int height) {
            if (texture == null || texture.getWidth(0) != width || texture.getHeight(0) != height) {
                close();
                GpuDevice device = RenderSystem.getDevice();
                texture = device.createTexture(() -> "TACZ scope " + label, TEXTURE_USAGE, format, width, height, 1, 1);
                view = device.createTextureView(texture);
            }
            return this;
        }

        boolean matches(int width, int height) {
            return texture != null && texture.getWidth(0) == width && texture.getHeight(0) == height;
        }

        GpuTexture texture() {
            if (texture == null) throw new IllegalStateException("Scope texture " + label + " not allocated");
            return texture;
        }

        GpuTextureView view() {
            if (view == null) throw new IllegalStateException("Scope texture " + label + " not allocated");
            return view;
        }

        void close() {
            if (view != null) view.close();
            if (texture != null) texture.close();
            view = null;
            texture = null;
        }
    }

    /**
     * 每个 UBO 槽位每帧只写一次，避免同一帧内后写覆盖先前绘制仍要读取的数据。
     */
    static final class UniformPool {
        private final String label;
        private final int size;
        private final List<GpuBuffer> buffers = new ArrayList<>();
        private int next;

        UniformPool(String label, int size) {
            this.label = label;
            this.size = size;
        }

        void beginFrame() {
            next = 0;
        }

        GpuBuffer write(CommandEncoder encoder, ByteBuffer data) {
            if (next == buffers.size()) {
                int index = next;
                buffers.add(RenderSystem.getDevice().createBuffer(() -> "TACZ " + label + " #" + index,
                        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size));
            }
            GpuBuffer buffer = buffers.get(next++);
            encoder.writeToBuffer(buffer.slice(), data);
            return buffer;
        }

        int size() {
            return size;
        }

        void close() {
            buffers.forEach(GpuBuffer::close);
            buffers.clear();
            next = 0;
        }
    }

    /**
     * 本帧所有录制几何共用的顶点缓冲，按偏移追加；扩容时旧缓冲延迟到下一帧再释放。
     */
    static final class VertexArena {
        private static final int ALIGNMENT = 16;
        private final ByteBufferBuilder scratch = new ByteBufferBuilder(1 << 16);
        private final List<GpuBuffer> retired = new ArrayList<>();
        private @Nullable GpuBuffer buffer;
        private long offset;

        void beginFrame() {
            retired.forEach(GpuBuffer::close);
            retired.clear();
            offset = 0;
        }

        /**
         * 把录制的顶点按目标格式写入 GPU，返回可直接绘制的切片；没有顶点时返回 null。
         */
        @Nullable Mesh upload(CommandEncoder encoder, RecordingVertexConsumer vertices, VertexFormat format,
                              PrimitiveTopology topology) {
            BufferBuilder builder = new BufferBuilder(scratch, topology, format);
            vertices.replay(builder);
            try (MeshData mesh = builder.build()) {
                if (mesh == null) return null;
                ByteBuffer data = mesh.vertexBuffer();
                int length = data.remaining();
                long start = (offset + ALIGNMENT - 1) / ALIGNMENT * ALIGNMENT;
                if (buffer == null || start + length > buffer.size()) {
                    if (buffer != null) retired.add(buffer);
                    long capacity = Math.max(1 << 20, Long.highestOneBit(start + length) << 1);
                    buffer = RenderSystem.getDevice().createBuffer(() -> "TACZ scope vertices",
                            GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, capacity);
                    start = 0;
                }
                GpuBufferSlice slice = buffer.slice(start, length);
                encoder.writeToBuffer(slice, data);
                offset = start + length;
                return new Mesh(slice, mesh.drawState().indexCount(), topology);
            }
        }

        /** 只释放 GPU 缓冲；CPU 侧暂存区随类常驻，之后仍可继续使用。 */
        void close() {
            beginFrame();
            if (buffer != null) buffer.close();
            buffer = null;
        }
    }

    record Mesh(GpuBufferSlice vertices, int indexCount, PrimitiveTopology topology) {
        void draw(RenderPass pass) {
            RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(topology);
            pass.setVertexBuffer(0, vertices);
            pass.setIndexBuffer(indices.getBuffer(indexCount), indices.type());
            pass.drawIndexed(indexCount, 1, 0, 0, 0);
        }
    }

    static GpuSampler nearest() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    }

    static GpuSampler linear() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    /**
     * RenderType 的 Sampler0（实体贴图），用于只需要贴图 alpha 的掩码绘制。
     */
    static PreparedRenderType.@Nullable Texture sampler0(PreparedRenderType type) {
        for (PreparedRenderType.Texture texture : type.textures()) {
            if ("Sampler0".equals(texture.name())) return texture;
        }
        return null;
    }

    private ScopeGpu() {
    }
}
