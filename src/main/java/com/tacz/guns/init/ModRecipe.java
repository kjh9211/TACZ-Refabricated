package com.tacz.guns.init;

import com.tacz.guns.GunMod;
import com.tacz.guns.crafting.AmmoStorageUpgradeRecipe;
import com.tacz.guns.crafting.GunPegboardDyeRecipe;
import com.tacz.guns.crafting.GunSmithTableRecipe;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

public class ModRecipe {
    public static void init() {
        // 26.3 不再同步配方到客户端；工作台界面与配方查看器需要客户端持有这些配方
        RecipeSynchronization.synchronizeRecipeSerializer(GUN_SMITH_TABLE_RECIPE_SERIALIZER);
        RecipeSynchronization.synchronizeRecipeSerializer(AMMO_STORAGE_UPGRADE_RECIPE_SERIALIZER);
    }

    public static final RecipeSerializer<GunPegboardDyeRecipe> GUN_PEGBOARD_DYE_RECIPE_SERIALIZER = registerSerializer("gun_pegboard_dye", GunPegboardDyeRecipe.SERIALIZER);

    public static RecipeSerializer<GunSmithTableRecipe> GUN_SMITH_TABLE_RECIPE_SERIALIZER = registerSerializer("gun_smith_table_crafting", GunSmithTableRecipe.SERIALIZER);
    public static RecipeSerializer<AmmoStorageUpgradeRecipe> AMMO_STORAGE_UPGRADE_RECIPE_SERIALIZER = registerSerializer("ammo_storage_upgrade", AmmoStorageUpgradeRecipe.SERIALIZER);
    public static RecipeType<GunSmithTableRecipe> GUN_SMITH_TABLE_CRAFTING = registerRecipe("gun_smith_table_crafting", new RecipeType<>() {
        @Override
        public String toString() {
            return GunMod.MOD_ID + ":gun_smith_table_crafting";
        }
    });

    /**
     * 26.3 的配方必须声明配方书分类；工作台配方不进入原版配方书，仅作占位。
     */
    public static final RecipeBookCategory GUN_SMITH_TABLE_BOOK_CATEGORY = Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY,
            Identifier.fromNamespaceAndPath(GunMod.MOD_ID, "gun_smith_table"), new RecipeBookCategory());

    private static <T extends Recipe<?>> RecipeSerializer<T> registerSerializer(String name, RecipeSerializer<T> serializer) {
        return Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Identifier.fromNamespaceAndPath(GunMod.MOD_ID, name), serializer);
    }

    private static <T extends Recipe<?>> RecipeType<T> registerRecipe(String name, RecipeType<T> type) {
        return Registry.register(BuiltInRegistries.RECIPE_TYPE, Identifier.fromNamespaceAndPath(GunMod.MOD_ID, name), type);
    }
}
