package com.tacz.guns.util;

import com.tacz.guns.crafting.GunSmithTableRecipe;
import com.tacz.guns.init.ModRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 26.3 起原版不再把配方同步到客户端。服务端直接读 RecipeManager，
 * 客户端读 Fabric 同步过来的配方（见 {@link ModRecipe#init()} 中的 synchronizeRecipeSerializer）。
 */
public final class RecipeCompat {
    private RecipeCompat() {
    }

    public static <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> getAllOfType(RecipeAccess access, RecipeType<T> type) {
        if (access instanceof RecipeManager manager) {
            return List.copyOf(manager.getAllOfType(type));
        }
        return List.copyOf(access.getSynchronizedRecipes().getAllOfType(type));
    }

    public static <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> getAllOfType(Level level, RecipeType<T> type) {
        return getAllOfType(level.recipeAccess(), type);
    }

    public static List<RecipeHolder<GunSmithTableRecipe>> getGunSmithTableRecipes(Level level) {
        return getAllOfType(level, ModRecipe.GUN_SMITH_TABLE_CRAFTING);
    }

    @Nullable
    public static RecipeHolder<?> byKey(RecipeAccess access, Identifier id) {
        ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, id);
        if (access instanceof RecipeManager manager) {
            return manager.byKey(key).orElse(null);
        }
        return access.getSynchronizedRecipes().get(key);
    }

    /**
     * 替代已移除的 Ingredient#getItems：按配料的展示内容解析出物品（含自定义配料的 NBT 变体）。
     */
    public static ItemStack[] displayStacks(Ingredient ingredient, Level level) {
        return ingredient.display().resolveForStacks(SlotDisplayContext.fromLevel(level)).toArray(ItemStack[]::new);
    }

    @Nullable
    public static RecipeHolder<?> byKey(Level level, Identifier id) {
        return byKey(level.recipeAccess(), id);
    }
}
