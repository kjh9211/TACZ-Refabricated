package cn.sh1rocu.tacz.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.tacz.guns.GunMod;
import com.tacz.guns.util.RenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 物品模型类型 {@code tacz:legacy_renderer}：效果同原版 special 模型，但会把 ItemDisplayContext 一并交给渲染器
 * （原版 SpecialModelRenderer 拿不到显示上下文，而 TACZ 的枪械/配件渲染依赖它）。
 * <p>
 * 显示变换（display）与 gui_light 仍取自 {@code base} 指向的方块模型 JSON。
 */
@Environment(EnvType.CLIENT)
public final class LegacyItemModel implements ItemModel {
    public static final Identifier TYPE_ID = Identifier.fromNamespaceAndPath(GunMod.MOD_ID, "legacy_renderer");
    private static final Map<Item, DynamicItemRenderer> RENDERERS = new IdentityHashMap<>();
    private static final Vector3fc[] UNIT_CUBE_EXTENTS = {
            new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1),
            new Vector3f(1, 1, 0), new Vector3f(1, 0, 1), new Vector3f(0, 1, 1), new Vector3f(1, 1, 1)
    };

    private final ModelRenderProperties properties;
    private final Matrix4fc transformation;

    private LegacyItemModel(ModelRenderProperties properties, Matrix4fc transformation) {
        this.properties = properties;
        this.transformation = transformation;
    }

    public static void registerType() {
        ItemModels.ID_MAPPER.put(TYPE_ID, Unbaked.MAP_CODEC);
    }

    public static void register(Item item, DynamicItemRenderer renderer) {
        RENDERERS.put(item, renderer);
    }

    public static @Nullable DynamicItemRenderer getRenderer(Item item) {
        return RENDERERS.get(item);
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext displayContext,
                       @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        DynamicItemRenderer renderer = RENDERERS.get(item.getItem());
        if (renderer == null) {
            return;
        }
        // 枪械带动画，且渲染结果取决于物品数据，不能被 GUI 物品缓存复用
        output.setAnimated();
        output.appendModelIdentityElement(this);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setExtents(() -> UNIT_CUBE_EXTENTS);
        layer.setLocalTransform(this.transformation);
        layer.setupSpecialModel(Renderer.INSTANCE, new Argument(renderer, item.copy(), displayContext));
        this.properties.applyToLayer(layer, displayContext);
    }

    private record Argument(DynamicItemRenderer renderer, ItemStack stack, ItemDisplayContext displayContext) {
    }

    private enum Renderer implements SpecialModelRenderer<Argument> {
        INSTANCE;

        @Override
        public void submit(@Nullable Argument argument, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
                           int overlayCoords, boolean hasFoil, int outlineColor) {
            if (argument == null) {
                return;
            }
            try (var ignored = RenderHelper.pushCollector(collector)) {
                argument.renderer().render(argument.stack(), argument.displayContext(), poseStack,
                        MultiBufferSource.of(collector), lightCoords, overlayCoords);
            }
        }

        @Override
        public void getExtents(Consumer<Vector3fc> output) {
            for (Vector3fc point : UNIT_CUBE_EXTENTS) {
                output.accept(point);
            }
        }

        @Override
        public @Nullable Argument extractArgument(ItemStack stack) {
            return null;
        }
    }

    public record Unbaked(Identifier base) implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Identifier.CODEC.fieldOf("base").forGetter(Unbaked::base)
        ).apply(i, Unbaked::new));

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(this.base);
        }

        @Override
        public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
            ModelBaker baker = context.blockModelBaker();
            ResolvedModel model = baker.getModel(this.base);
            ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(baker, model, model.getTopTextureSlots());
            return new LegacyItemModel(properties, transformation);
        }

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }
    }
}
