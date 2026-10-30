package com.tacz.guns.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.tacz.guns.init.ModItems;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class AmmoStorageUpgradeRecipe extends CustomRecipe {
    private final boolean diamond;
    private final Item from;
    private final Item material;
    private final Item to;

    public AmmoStorageUpgradeRecipe(boolean diamond) {
        this.diamond = diamond;
        if (diamond) {
            from = ModItems.AMMO_STORAGE_GOLD;
            material = Items.DIAMOND;
            to = ModItems.AMMO_STORAGE_DIAMOND;
        } else {
            from = ModItems.AMMO_STORAGE;
            material = Items.GOLD_INGOT;
            to = ModItems.AMMO_STORAGE_GOLD;
        }
    }

    @Override
    public boolean matches(CraftingInput container, Level level) {
        if (container.width() != 3 || container.height() != 3) {
            return false;
        }
        for (int slot = 0; slot < container.size(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (slot == 4) {
                if (!stack.is(from)) {
                    return false;
                }
            } else if (!stack.is(material)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack assemble(CraftingInput container) {
        ItemStack result = getResultItem();
        var blockEntityData = container.getItem(4).get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        if (blockEntityData != null)
            result.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, blockEntityData);
        return result;
    }

    /**
     * 3x3 配方各槽位的材料，供配方查看器展示（26.3 的 Recipe 不再提供 getIngredients）。
     */
    public List<Ingredient> getIngredients() {
        Ingredient materialIngredient = Ingredient.of(material);
        List<Ingredient> ingredients = new ArrayList<>(9);
        for (int slot = 0; slot < 9; slot++) {
            ingredients.add(slot == 4 ? Ingredient.of(from) : materialIngredient);
        }
        return ingredients;
    }

    public ItemStack getResultItem() {
        return new ItemStack(to);
    }

    public int getRecipeWidth() {
        return 3;
    }

    public int getRecipeHeight() {
        return 3;
    }

    @Override
    public RecipeSerializer<AmmoStorageUpgradeRecipe> getSerializer() {
        return SERIALIZER;
    }

    private static final MapCodec<AmmoStorageUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("diamond", false).forGetter(recipe -> recipe.diamond)
    ).apply(instance, AmmoStorageUpgradeRecipe::new));
    private static final StreamCodec<RegistryFriendlyByteBuf, AmmoStorageUpgradeRecipe> STREAM_CODEC =
            ByteBufCodecs.BOOL.<RegistryFriendlyByteBuf>cast().map(AmmoStorageUpgradeRecipe::new, recipe -> recipe.diamond);
    public static final RecipeSerializer<AmmoStorageUpgradeRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);
}
