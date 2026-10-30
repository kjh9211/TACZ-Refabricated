package com.tacz.guns.client.renderer.scope;

import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendEquation;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.BlendOp;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.tacz.guns.GunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Optional;

/**
 * 瞄具渲染管线。26.3 的渲染抽象（OpenGL/Vulkan 后端共用）没有模板缓冲，
 * 原先的模板逻辑改为：目镜编号写入掩码纹理（MAX 混合），各部件先画到图层纹理，再按掩码与眼框合成。
 */
@Environment(EnvType.CLIENT)
final class ScopePipelines {
    /** 掩码与 RGBA8 主画面同格式，编号存于 R 通道（id / 255）。 */
    static final GpuFormat MASK_FORMAT = GpuFormat.RGBA8_UNORM;

    static final int COMPOSITE_UBO_SIZE = new Std140SizeCalculator()
            .putMat4f().putVec4().putInt().putInt().get();
    static final int LENS_UBO_SIZE = new Std140SizeCalculator()
            .putMat4f().putVec4().putVec4().putVec4()
            .putVec2().putVec2().putVec2().putVec2()
            .putFloat().putFloat().putFloat().putFloat().putFloat().putFloat().putFloat().putFloat()
            .putInt().putInt().putInt().putInt().get();
    static final int CONTOUR_UBO_SIZE = new Std140SizeCalculator()
            .putVec4().putVec2().putVec2().putVec2().putVec2().putInt().putInt().get();

    /**
     * 目镜轮廓写入掩码：编号取自 DynamicTransforms.ColorModulator.r，保留贴图镂空，不测深度。
     */
    static final RenderPipeline STAMP = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(id("pipeline/scope_stamp"))
            .withVertexShader(id("core/scope_geometry"))
            .withFragmentShader(id("core/scope_geometry"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(
                    new BlendEquation(BlendFactor.ONE, BlendFactor.ONE, BlendOp.MAX),
                    new BlendEquation(BlendFactor.ONE, BlendFactor.ONE, BlendOp.MAX))),
                    MASK_FORMAT, ColorTargetState.WRITE_RED))
            .build());

    /**
     * 热源实体剪影：测场景深度、不写深度，并向相机方向偏移以免与实体自身深度冲突。
     */
    static final RenderPipeline THERMAL_MASK = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(id("pipeline/scope_thermal_mask"))
            .withVertexShader(id("core/scope_geometry"))
            .withFragmentShader(id("core/scope_geometry"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0F, 2.0F))
            .build());

    private static final BindGroupLayout COMPOSITE_LAYOUT = BindGroupLayout.builder()
            .withUniform("ScopeComposite", UniformType.UNIFORM_BUFFER)
            .withUniform("LayerSampler", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("MaskSampler", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("WorldSampler", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    /**
     * 把图层（预乘 alpha）按掩码/眼框合成到主画面，或在眼框内还原手部渲染前的世界画面。
     */
    static final RenderPipeline COMPOSITE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(id("pipeline/scope_composite"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/scope_composite"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withBindGroupLayout(COMPOSITE_LAYOUT)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .build());

    private static final BindGroupLayout LENS_LAYOUT = BindGroupLayout.builder()
            .withUniform("ScopeLens", UniformType.UNIFORM_BUFFER)
            .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("MaskSampler", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    /**
     * 镜片：畸变、色散、边缘暗角与夜视/热成像，仅作用于目镜眼框内。
     */
    static final RenderPipeline LENS = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(id("pipeline/scope_lens"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/scope_lens"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withBindGroupLayout(LENS_LAYOUT)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .build());

    /**
     * 目镜轮廓距离场（跳跃泛洪）的种子与泛洪步骤。
     */
    static final RenderPipeline CONTOUR_SEED = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(id("pipeline/scope_contour_seed"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/scope_contour_seed"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("ScopeContour", UniformType.UNIFORM_BUFFER)
                    .withUniform("MaskSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .build())
            .withColorTargetState(ColorTargetState.DEFAULT)
            .build());

    static final RenderPipeline CONTOUR_FLOOD = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(id("pipeline/scope_contour_flood"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/scope_contour_flood"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("ScopeContour", UniformType.UNIFORM_BUFFER)
                    .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
                    .build())
            .withColorTargetState(ColorTargetState.DEFAULT)
            .build());

    /** 类加载即完成注册；在客户端初始化时调用以确保管线随资源一起预编译。 */
    static void init() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(GunMod.MOD_ID, path);
    }

    private ScopePipelines() {
    }
}
