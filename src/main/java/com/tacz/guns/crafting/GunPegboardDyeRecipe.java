package com.tacz.guns.crafting;

import com.mojang.serialization.MapCodec;
import com.tacz.guns.item.GunPegboardItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class GunPegboardDyeRecipe extends CustomRecipe {
    public static final GunPegboardDyeRecipe INSTANCE = new GunPegboardDyeRecipe();
    public static final RecipeSerializer<GunPegboardDyeRecipe> SERIALIZER = new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public boolean matches(CraftingInput container, Level level) {
        boolean pegboard = false;
        boolean dye = false;
        for (int slot = 0; slot < container.size(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof GunPegboardItem) {
                if (pegboard) return false;
                pegboard = true;
            } else if (stack.has(DataComponents.DYE)) {
                dye = true;
            } else {
                return false;
            }
        }
        return pegboard && dye;
    }

    @Override
    public ItemStack assemble(CraftingInput container) {
        ItemStack pegboard = ItemStack.EMPTY;
        List<DyeColor> dyes = new ArrayList<>();
        for (int slot = 0; slot < container.size(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof GunPegboardItem && pegboard.isEmpty()) {
                pegboard = stack;
            } else if (stack.has(DataComponents.DYE)) {
                dyes.add(stack.get(DataComponents.DYE));
            } else {
                return ItemStack.EMPTY;
            }
        }
        return pegboard.isEmpty() || dyes.isEmpty() ? ItemStack.EMPTY : DyedItemColor.applyDyes(pegboard, dyes);
    }

    @Override
    public RecipeSerializer<GunPegboardDyeRecipe> getSerializer() {
        return SERIALIZER;
    }
}