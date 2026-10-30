package com.tacz.guns.client.model;

import com.mojang.blaze3d.vertex.*;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.client.model.bedrock.BedrockCube;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.model.bedrock.ModelRendererWrapper;
import com.tacz.guns.client.model.functional.BeamRenderer;
import com.tacz.guns.client.model.functional.RangefinderImpactPredictionRender;
import com.tacz.guns.client.model.functional.TextShowRender;
import com.tacz.guns.client.renderer.scope.ScopeGeometry;
import com.tacz.guns.client.renderer.scope.ScopeLensRenderer;
import com.tacz.guns.client.renderer.scope.ScopeRenderer;
import com.tacz.guns.client.resource.pojo.display.attachment.ScopeLensConfig;
import com.tacz.guns.client.resource.pojo.display.gun.TextShow;
import com.tacz.guns.client.resource.pojo.model.BedrockModelPOJO;
import com.tacz.guns.client.resource.pojo.model.BedrockVersion;
import com.tacz.guns.client.util.FirstPersonRenderMath;
import com.tacz.guns.util.RenderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import cn.sh1rocu.tacz.client.render.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BedrockAttachmentModel extends BedrockAnimatedModel {
    private static final String SCOPE_VIEW_NODE = "scope_view";
    private static final String SCOPE_BODY_NODE = "scope_body";
    private static final String OCULAR_RING_NODE = "ocular_ring";
    private static final String DIVISION_NODE = "division";
    private static final String OCULAR_NODE = "ocular";
    private static final String OCULAR_SIGHT_NODE = "ocular_sight";
    private static final String OCULAR_SCOPE_NODE = "ocular_scope";
    private static final String RANGEFINDER_IMPACT_PREDICTION_NODE = "rangefinder_impact_prediction_pos";
    private static final Pattern LASER_BEAM_PATTERN = Pattern.compile("^laser_beam(_(\\d+))?$");

    protected List<List<BedrockPart>> scopeViewPaths;
    protected @Nullable List<BedrockPart> scopeBodyPath;
    protected @Nullable List<BedrockPart> ocularRingPath;
    protected List<List<BedrockPart>> ocularNodePaths;
    protected List<Boolean> isScopeOcular;
    protected List<List<BedrockPart>> divisionNodePaths;
    protected @Nullable List<List<BedrockPart>> laserBeamPaths;

    private @Nullable ItemStack currentGunItem;
    private @Nullable ItemStack attachmentItem;

    private boolean isScope = false;
    private boolean isSight = false;
    private ScopeLensConfig scopeLens = new ScopeLensConfig();
    private float scopeViewRadiusModifier = 1;

    public BedrockAttachmentModel(BedrockModelPOJO pojo, BedrockVersion version) {
        super(pojo, version);
        scopeViewPaths = new ArrayList<>();
        ocularNodePaths = new ArrayList<>();
        isScopeOcular = new ArrayList<>();
        divisionNodePaths = new ArrayList<>();
        laserBeamPaths = new ArrayList<>();
        // 初始化 view 的 node path
        List<BedrockPart> path = getPath(modelMap.get(SCOPE_VIEW_NODE));
        int i = 2;
        while (path != null) {
            scopeViewPaths.add(path);
            path = getPath(modelMap.get(SCOPE_VIEW_NODE + '_' + i++));
        }
        // 初始化 ocular 的 node path
        String ocularRegex = "^(" + OCULAR_NODE + "|" + OCULAR_SIGHT_NODE + "|" + OCULAR_SCOPE_NODE + ")(_(\\d+))?$";
        Pattern ocularPattern = Pattern.compile(ocularRegex);
        TreeMap<Integer, OcularWrapper> map = new TreeMap<>();
        for (Map.Entry<String, ModelRendererWrapper> entry : modelMap.entrySet()) {
            Matcher matcher = ocularPattern.matcher(entry.getKey());
            if (matcher.matches()) {
                int num = 1;
                String numStr = matcher.group(3);
                if (numStr != null) {
                    num = Integer.parseInt(numStr);
                }
                String type = matcher.group(1);
                boolean isScope = OCULAR_SCOPE_NODE.equals(type);
                map.put(num, new OcularWrapper(entry.getValue(), isScope));
            }
            if (LASER_BEAM_PATTERN.matcher(entry.getKey()).find()) {
                laserBeamPaths.add(getPath(entry.getValue()));
            }
        }
        for (OcularWrapper wrapper : map.values()) {
            ocularNodePaths.add(getPath(wrapper.renderer));
            isScopeOcular.add(wrapper.isScope);
        }
        // 初始化 division 的 node path
        ModelRendererWrapper divisionModel = modelMap.get(DIVISION_NODE);
        path = getPath(modelMap.get(DIVISION_NODE));
        i = 2;
        while (path != null) {
            divisionNodePaths.add(path);
            divisionModel.setHidden(true);
            divisionModel = modelMap.get(DIVISION_NODE + '_' + i++);
            path = getPath(divisionModel);
        }

        scopeBodyPath = getPath(modelMap.get(SCOPE_BODY_NODE));
        ocularRingPath = getPath(modelMap.get(OCULAR_RING_NODE));
    }

    @Nullable
    public List<BedrockPart> getScopeViewPath(int viewSwitchCount) {
        if (scopeViewPaths.isEmpty()) {
            return null;
        }
        if (viewSwitchCount >= scopeViewPaths.size()) {
            return scopeViewPaths.get(0);
        }
        return scopeViewPaths.get(viewSwitchCount);
    }

    public void setIsScope(boolean isScope) {
        this.isScope = isScope;
    }

    public void setIsSight(boolean isSight) {
        this.isSight = isSight;
    }

    public boolean isScope() {
        return isScope;
    }

    public boolean isSight() {
        return isSight;
    }

    public void setScopeLens(ScopeLensConfig scopeLens) {
        this.scopeLens = scopeLens;
    }

    public void setScopeViewRadiusModifier(float scopeViewRadiusModifier) {
        this.scopeViewRadiusModifier = scopeViewRadiusModifier;
    }

    /**
     * 添加枪械自定义的文本显示
     */
    public void setTextShowList(Map<String, TextShow> textShowList) {
        textShowList.forEach((name, textShow) -> this.setFunctionalRenderer(name,
                bedrockPart -> new TextShowRender(this, textShow, currentGunItem)));
        boolean hasRangefinder = textShowList.values().stream().anyMatch(textShow -> textShow.getRangefinder() != null);
        if (hasRangefinder && modelMap.containsKey(RANGEFINDER_IMPACT_PREDICTION_NODE)) {
            this.setFunctionalRenderer(RANGEFINDER_IMPACT_PREDICTION_NODE,
                    bedrockPart -> new RangefinderImpactPredictionRender(this));
        }
    }

    public void render(@Nullable ItemStack attachmentItem, ItemStack currentGunItem, PoseStack matrixStack, ItemDisplayContext transformType, RenderType renderType, int light, int overlay) {
        render(attachmentItem, currentGunItem, matrixStack, transformType, renderType, light, overlay, 1.0F);
    }

    public void render(@Nullable ItemStack attachmentItem, ItemStack currentGunItem, PoseStack matrixStack, ItemDisplayContext transformType, RenderType renderType, int light, int overlay, float alpha) {
        render(attachmentItem, currentGunItem, matrixStack, transformType, renderType, light, overlay, alpha, RenderHelper.getBufferSource(transformType));
    }

    public void render(@Nullable ItemStack attachmentItem, ItemStack currentGunItem, PoseStack matrixStack, ItemDisplayContext transformType, RenderType renderType, int light, int overlay, float alpha, MultiBufferSource bufferSource) {
        this.currentGunItem = currentGunItem;
        this.attachmentItem = attachmentItem;
        if (transformType.firstPerson()) {
            if (isScope && isSight) {
                renderBoth(matrixStack, transformType, renderType, light, overlay, bufferSource);
            } else if (isScope) {
                renderScope(matrixStack, transformType, renderType, light, overlay, bufferSource);
            } else if (isSight) {
                renderSight(matrixStack, transformType, renderType, light, overlay, bufferSource);
            }
        } else {
            if (scopeBodyPath != null) {
                renderTempPart(matrixStack, transformType, renderType, light, overlay, scopeBodyPath, alpha, bufferSource);
            }
            if (ocularRingPath != null) {
                renderTempPart(matrixStack, transformType, renderType, light, overlay, ocularRingPath, alpha, bufferSource);
            }
        }
        if (!isScope && !isSight && laserBeamPaths != null) {
            for (var entry : laserBeamPaths) {
                BeamRenderer.renderLaserBeam(attachmentItem, matrixStack, transformType, entry, bufferSource);
            }
        }
        super.render(matrixStack, transformType, renderType, light, overlay, 1.0F, 1.0F, 1.0F, alpha, bufferSource);
        if ((isScope || isSight) && laserBeamPaths != null) {
            for (var entry : laserBeamPaths) {
                BeamRenderer.renderLaserBeam(attachmentItem, matrixStack, transformType, entry, bufferSource);
            }
        }
    }

    private Vector3f getBedrockPartCenter(PoseStack poseStack, @Nonnull List<BedrockPart> path, Matrix4f modelView) {
        poseStack.pushPose();
        for (BedrockPart part : path) {
            part.translateAndRotateAndScale(poseStack);
        }
        Vector3f result = FirstPersonRenderMath.viewPosition(modelView, poseStack.last().pose());
        poseStack.popPose();
        return result;
    }

    private void renderTempPart(PoseStack poseStack, ItemDisplayContext transformType, RenderType renderType,
                                int light, int overlay, @Nonnull List<BedrockPart> path, MultiBufferSource bufferSource) {
        renderTempPart(poseStack, transformType, renderType, light, overlay, path, 1.0F, bufferSource);
    }

    private void renderTempPart(PoseStack poseStack, ItemDisplayContext transformType, RenderType renderType,
                                int light, int overlay, @Nonnull List<BedrockPart> path, float alpha, MultiBufferSource bufferSource) {
        poseStack.pushPose();
        for (int i = 0; i < path.size() - 1; ++i) {
            path.get(i).translateAndRotateAndScale(poseStack);
        }
        BedrockPart part = path.get(path.size() - 1);
        part.visible = true;
        VertexConsumer vertexConsumer = bufferSource.getBuffer(renderType);
        part.render(poseStack, transformType, vertexConsumer, light, overlay, 1.0F, 1.0F, 1.0F, alpha, bufferSource);
        part.visible = false;
        poseStack.popPose();
    }

    /** 记录部件几何，留给 ScopeRenderer 在手部渲染之后按掩码绘制。 */
    private ScopeGeometry capturePart(PoseStack poseStack, ItemDisplayContext transformType, RenderType renderType,
                                      int light, int overlay, @Nonnull List<BedrockPart> path) {
        ScopeGeometry geometry = new ScopeGeometry();
        renderTempPart(poseStack, transformType, renderType, light, overlay, path, geometry);
        return geometry;
    }

    /**
     * 原 renderOcularStencil：目镜 i 写入编号 i+1（GL_GREATER + REPLACE，倒序绘制），重叠处保留较大编号；
     * 现由掩码纹理的 MAX 混合实现。
     */
    private void stampOculars(ScopeRenderer.Session session, PoseStack matrixStack, ItemDisplayContext transformType,
                              RenderType renderType, int light, int overlay, boolean isScope) {
        for (int i = ocularNodePaths.size() - 1; i >= 0; i--) {
            if (isScope == isScopeOcular.get(i)) {
                session.stamp(capturePart(matrixStack, transformType, renderType, light, overlay, ocularNodePaths.get(i)), i + 1);
            }
        }
    }

    /** 原 renderDivisionOnly：准镜分划只画在对应目镜内，且不做深度测试。 */
    private void drawSightDivisions(ScopeRenderer.Session session, PoseStack matrixStack, ItemDisplayContext transformType,
                                    RenderType renderType, int light, int overlay) {
        for (int i = 0; i < divisionNodePaths.size(); i++) {
            session.drawInOcular(capturePart(matrixStack, transformType, renderType, light, overlay, divisionNodePaths.get(i)),
                    i + 1, null, false);
        }
    }

    /**
     * 原 renderOcularAndDivision：眼框（视图空间圆盘）把目镜分为内外两部分，
     * 外侧画目镜黑色遮罩，内侧画分划（可选镜片效果），且眼框内不显示枪体。
     */
    private void drawOcularsAndDivisions(ScopeRenderer.Session session, PoseStack matrixStack, ItemDisplayContext transformType,
                                         RenderType renderType, int light, int overlay, boolean selective) {
        if (ocularNodePaths.isEmpty()) {
            return;
        }
        // 80是一个随便找的大小合适的数值。
        float rad = 80 * scopeViewRadiusModifier;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            rad *= IClientPlayerGunOperator.fromLocalPlayer(player).getClientAimingProgress(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        }
        ScopeRenderer.EyeBox[] eyeBoxes = new ScopeRenderer.EyeBox[ocularNodePaths.size()];
        for (int i = 0; i < ocularNodePaths.size(); i++) {
            if (selective && !isScopeOcular.get(i)) {
                continue;
            }
            Vector3f ocularCenter = getBedrockPartCenter(matrixStack, ocularNodePaths.get(i), session.modelView());
            eyeBoxes[i] = new ScopeRenderer.EyeBox(ocularCenter.x() * 16 * 90, ocularCenter.y() * 16 * 90, rad);
            // 眼框内不渲染枪体
            session.restoreWorld(i + 1, eyeBoxes[i]);
        }
        for (int i = 0; i < ocularNodePaths.size() && i < divisionNodePaths.size(); i++) {
            if (i > Byte.MAX_VALUE) {
                throw new IllegalArgumentException("Index of oculus is out of range for 127");
            }
            List<BedrockPart> division = divisionNodePaths.get(i);
            if (selective && !isScopeOcular.get(i)) {
                session.drawInOcular(capturePart(matrixStack, transformType, renderType, light, overlay, division), i + 1, null, true);
                continue;
            }
            ScopeRenderer.EyeBox eyeBox = eyeBoxes[i];
            List<BedrockPart> ocular = ocularNodePaths.get(i);
            // 渲染目镜黑色遮罩
            session.drawOcularOutsideEyeBox(capturePart(matrixStack, transformType, renderType, light, overlay, ocular), i + 1, eyeBox);
            // 渲染划分（镜片效果开启时，分划与功能读数叠在镜片之上）
            if (ScopeLensRenderer.enabled(rad)) {
                ScopeLensRenderer.Bounds bounds = new ScopeLensRenderer.Bounds(session.projection(), session.modelView());
                captureLensBounds(matrixStack, ocular, bounds);
                if (bounds.isValid()) {
                    session.lens(i + 1, eyeBox, scopeLens, bounds);
                    ScopeGeometry reticle = new ScopeGeometry();
                    captureLensDivision(matrixStack, transformType, renderType, light, overlay, division, reticle);
                    session.drawInOcular(reticle, i + 1, eyeBox, true);
                    continue;
                }
            }
            session.drawInOcular(capturePart(matrixStack, transformType, renderType, light, overlay, division), i + 1, eyeBox, true);
        }
    }

    private void captureLensBounds(PoseStack poseStack, List<BedrockPart> path, VertexConsumer bounds) {
        poseStack.pushPose();
        try {
            for (int i = 0; i < path.size() - 1; i++) path.get(i).translateAndRotateAndScale(poseStack);
            captureLensPartBounds(poseStack, path.get(path.size() - 1), bounds);
        } finally {
            poseStack.popPose();
        }
    }

    /** Inspect geometry only; functional renderers must not run a second time for the bounds probe. */
    private void captureLensPartBounds(PoseStack poseStack, BedrockPart part, VertexConsumer bounds) {
        poseStack.pushPose();
        part.translateAndRotateAndScale(poseStack);
        for (BedrockCube cube : part.cubes) cube.compile(poseStack.last(), bounds, 0, 0, 1, 1, 1, 1);
        for (BedrockPart child : part.children) captureLensPartBounds(poseStack, child, bounds);
        poseStack.popPose();
    }

    /** Resolve functional readouts now, before the shared model is animated/reset for another draw. */
    private void captureLensDivision(PoseStack poseStack, ItemDisplayContext context, RenderType type,
                                     int light, int overlay, List<BedrockPart> division, MultiBufferSource buffers) {
        List<IFunctionalRenderer> previous = delegateRenderers;
        delegateRenderers = new ArrayList<>();
        try {
            renderTempPart(poseStack, context, type, light, overlay, division, buffers);
            for (int i = 0; i < delegateRenderers.size(); i++) {
                delegateRenderers.get(i).render(poseStack, buffers.getBuffer(type), context, light, overlay, buffers);
            }
        } finally {
            delegateRenderers = previous;
        }
    }

    // 以下三种第一人称流程与 1.21.1 版的模板流程一一对应，各步骤由 ScopeRenderer 在手部渲染之后执行。

    private void renderBoth(PoseStack matrixStack, ItemDisplayContext transformType, RenderType renderType, int light, int overlay, MultiBufferSource bufferSource) {
        ScopeRenderer.Session session = ScopeRenderer.session();
        session.clearMask();
        if (ocularRingPath != null) {
            // 渲染目镜外环（不受模板影响）
            renderTempPart(matrixStack, transformType, renderType, light, overlay, ocularRingPath, bufferSource);
        }
        // 渲染目镜以写入模板桓冲值 (暂时只渲染 ocular_scope)
        stampOculars(session, matrixStack, transformType, renderType, light, overlay, true);
        // 渲染镜身
        if (scopeBodyPath != null) {
            session.drawOutsideOculars(capturePart(matrixStack, transformType, renderType, light, overlay, scopeBodyPath));
        }
        // 渲染目镜以写入模板桓冲值 (渲染其他的目镜)
        stampOculars(session, matrixStack, transformType, renderType, light, overlay, false);
        // 渲染目镜遮罩和划分
        drawOcularsAndDivisions(session, matrixStack, transformType, renderType, light, overlay, true);
        // 渲染其他部分
        super.render(matrixStack, transformType, renderType, light, overlay, bufferSource);
    }

    private void renderSight(PoseStack matrixStack, ItemDisplayContext transformType, RenderType renderType, int light, int overlay, MultiBufferSource bufferSource) {
        ScopeRenderer.Session session = ScopeRenderer.session();
        session.clearMask();
        // 渲染目镜以写入模板桓冲值
        stampOculars(session, matrixStack, transformType, renderType, light, overlay, false);
        // 渲染划分
        drawSightDivisions(session, matrixStack, transformType, renderType, light, overlay);
        // 渲染其他部分
        if (scopeBodyPath != null) {
            renderTempPart(matrixStack, transformType, renderType, light, overlay, scopeBodyPath, bufferSource);
        }
        super.render(matrixStack, transformType, renderType, light, overlay, bufferSource);
    }

    private void renderScope(PoseStack matrixStack, ItemDisplayContext transformType, RenderType renderType, int light, int overlay, MultiBufferSource bufferSource) {
        ScopeRenderer.Session session = ScopeRenderer.session();
        session.clearMask();
        // 渲染目镜外环
        if (ocularRingPath != null) {
            renderTempPart(matrixStack, transformType, renderType, light, overlay, ocularRingPath, bufferSource);
        }
        // 渲染目镜以写入模板桓冲值
        stampOculars(session, matrixStack, transformType, renderType, light, overlay, false);
        // 渲染镜身
        if (scopeBodyPath != null) {
            session.drawOutsideOculars(capturePart(matrixStack, transformType, renderType, light, overlay, scopeBodyPath));
        }
        // 渲染目镜遮罩和划分
        drawOcularsAndDivisions(session, matrixStack, transformType, renderType, light, overlay, false);
        // 渲染其他部分
        super.render(matrixStack, transformType, renderType, light, overlay, bufferSource);
    }

    private static class OcularWrapper{
        public ModelRendererWrapper renderer;
        public boolean isScope;

        public OcularWrapper (ModelRendererWrapper renderer, boolean isScope){
            this.renderer = renderer;
            this.isScope = isScope;
        }
    }
}
