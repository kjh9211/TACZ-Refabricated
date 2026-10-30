package com.tacz.guns.util;

import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/**
 * 26.3 移除了 CompoundTag#contains(String, int) 与 Tag#TAG_ANY_NUMERIC，这里保留旧的按类型判断语义。
 */
public final class NbtCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final int TAG_ANY_NUMERIC = 99;

    private NbtCompat() {
    }

    public static boolean contains(CompoundTag tag, String key, int type) {
        Tag value = tag.get(key);
        if (value == null) {
            return false;
        }
        if (value.getId() == type) {
            return true;
        }
        return type == TAG_ANY_NUMERIC && value instanceof NumericTag;
    }

    /**
     * 替代已移除的 ItemStack#saveOptional / save(Provider)；空物品写为空 CompoundTag。
     */
    public static Tag saveItem(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) {
            return new CompoundTag();
        }
        return ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow();
    }

    /**
     * 替代已移除的 ItemStack#parseOptional；无法解析时返回空物品。
     */
    public static ItemStack parseItem(HolderLookup.Provider registries, Tag tag) {
        if (tag instanceof CompoundTag compound && compound.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                .resultOrPartial(error -> LOGGER.error("Tried to load invalid item: '{}'", error))
                .orElse(ItemStack.EMPTY);
    }
}
