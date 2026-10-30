package com.tacz.guns.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.tacz.guns.GunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.Optional;
import java.util.function.Function;

/**
 * 26.3 起 RenderType 由 RenderPipeline（着色器、混合、深度等固定状态）+ RenderSetup（纹理、光照图等）组成，
 * 原先分散在各处的 RenderStateShard 子类统一定义在此。
 */
@Environment(EnvType.CLIENT)
public final class TaczRenderTypes {
    private static final String SAMPLER0 = "Sampler0";

    /**
     * 原 POSITION_COLOR_TEX_LIGHTMAP 着色器在 26.3 已移除；激光本身全亮，改用 position_tex_color，光照图数据被忽略。
     * 加色混合（SRC_ALPHA, ONE），双面，写深度。
     */
    public static final RenderPipeline ADDITIVE_TEXTURED_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(id("pipeline/additive_textured"))
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .withCull(false)
                    .build());

    /**
     * 实体格式的加色发光（原 RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER + 加色混合）。
     */
    public static final RenderPipeline ADDITIVE_ENTITY_EMISSIVE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
                    .withLocation(id("pipeline/additive_entity_emissive"))
                    .withShaderDefine("ALPHA_CUTOUT", 0.1F)
                    .withShaderDefine("PER_FACE_LIGHTING")
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .withCull(false)
                    .build());

    /**
     * 展示柜枪械发光层：energy swirl 着色器，不偏移 UV、不透明、背面剔除。
     */
    public static final RenderPipeline OPAQUE_EMISSIVE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.ENERGY_SWIRL_SNIPPET)
                    .withLocation(id("pipeline/opaque_emissive"))
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .withCull(true)
                    .build());

    /**
     * 不做深度测试、不写深度的线框，用于方块高亮。
     */
    public static final RenderPipeline LINES_NO_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                    .withLocation(id("pipeline/lines_no_depth"))
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withDepthStencilState(Optional.empty())
                    .build());

    public static final Identifier LASER_BEAM_TEXTURE = Identifier.fromNamespaceAndPath(GunMod.MOD_ID, "textures/entity/beam.png");

    private static final RenderType LASER_BEAM = RenderType.create("tacz_laser_beam",
            RenderSetup.builder(ADDITIVE_TEXTURED_PIPELINE)
                    .withTexture(SAMPLER0, LASER_BEAM_TEXTURE)
                    .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                    .sortOnUpload()
                    .createRenderSetup());

    private static final RenderType LASER_BEAM_ENTITY = RenderType.create("tacz_laser_beam_entity",
            RenderSetup.builder(ADDITIVE_ENTITY_EMISSIVE_PIPELINE)
                    .withTexture(SAMPLER0, LASER_BEAM_TEXTURE)
                    .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup());

    private static final RenderType LINES_NO_DEPTH = RenderType.create("tacz_lines_no_depth",
            RenderSetup.builder(LINES_NO_DEPTH_PIPELINE)
                    .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                    .createRenderSetup());

    private static final Function<Identifier, RenderType> DISPLAY_GUN_EMISSIVE = Util.memoize(texture ->
            RenderType.create("tacz_display_gun_emissive",
                    RenderSetup.builder(OPAQUE_EMISSIVE_PIPELINE)
                            .withTexture(SAMPLER0, texture)
                            .useLightmap()
                            .useOverlay()
                            .createRenderSetup()));

    private TaczRenderTypes() {
    }

    /**
     * POSITION_TEX_COLOR 格式，加色混合（激光、测距仪落点框）。
     */
    public static RenderType laserBeam() {
        return LASER_BEAM;
    }

    /**
     * ENTITY 格式，加色混合（激光实体面）。
     */
    public static RenderType laserBeamEntity() {
        return LASER_BEAM_ENTITY;
    }

    /**
     * POSITION_COLOR_NORMAL_LINE_WIDTH 格式，无深度测试的线框。
     */
    public static RenderType linesNoDepth() {
        return LINES_NO_DEPTH;
    }

    public static RenderType displayGunEmissive(Identifier texture) {
        return DISPLAY_GUN_EMISSIVE.apply(texture);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(GunMod.MOD_ID, path);
    }
}
