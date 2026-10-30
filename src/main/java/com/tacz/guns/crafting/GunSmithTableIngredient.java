package com.tacz.guns.crafting;

import net.fabricmc.fabric.impl.recipe.ingredient.CustomIngredientImpl;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.DataResult;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.Ingredient;

public class GunSmithTableIngredient {
    /**
     * 枪包配方里的自定义配料沿用旧写法 {"type": "tacz:nbt", ...}，Fabric 需要 "fabric:type" 才能识别。
     * 原先由 RecipeManager 的 mixin 改写 JSON；26.3 的配方加载改为直接走编解码器，这里在解码前补上该键。
     */
    private static final Codec<Ingredient> LEGACY_TYPE_INGREDIENT_CODEC = new Codec<>() {
        @Override
        public <T> DataResult<Pair<Ingredient, T>> decode(DynamicOps<T> ops, T input) {
            T value = ops.getMap(input).result().map(map -> {
                T type = map.get("type");
                if (type != null && map.get(CustomIngredientImpl.TYPE_KEY) == null) {
                    return ops.set(input, CustomIngredientImpl.TYPE_KEY, type);
                }
                return input;
            }).orElse(input);
            return Ingredient.CODEC.decode(ops, value);
        }

        @Override
        public <T> DataResult<T> encode(Ingredient input, DynamicOps<T> ops, T prefix) {
            return Ingredient.CODEC.encode(input, ops, prefix);
        }
    };

    public static final Codec<GunSmithTableIngredient> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            LEGACY_TYPE_INGREDIENT_CODEC.fieldOf("item").forGetter(GunSmithTableIngredient::getIngredient),
            Codec.INT.optionalFieldOf("count", 1).forGetter(GunSmithTableIngredient::getCount)
    ).apply(instance, GunSmithTableIngredient::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, GunSmithTableIngredient> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, GunSmithTableIngredient::getIngredient,
            ByteBufCodecs.INT, GunSmithTableIngredient::getCount,
            GunSmithTableIngredient::new
    );

    private final Ingredient ingredient;
    private final int count;

    public GunSmithTableIngredient(Ingredient ingredient, int count) {
        this.ingredient = ingredient;
        this.count = count;
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public int getCount() {
        return count;
    }
}