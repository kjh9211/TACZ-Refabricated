package com.tacz.guns.client.renderer.item;

import com.mojang.serialization.MapCodec;
import com.tacz.guns.item.AmmoBoxItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * 弹药盒外观序号（材质等级 × 开合状态），供 assets/tacz/items/ammo_box.json 的 range_dispatch 使用，
 * 替代原先的 ItemProperties 谓词 {@code tacz:ammo_statue}。
 */
@Environment(EnvType.CLIENT)
public record AmmoStatueProperty() implements RangeSelectItemModelProperty {
    public static final MapCodec<AmmoStatueProperty> MAP_CODEC = MapCodec.unit(new AmmoStatueProperty());

    public static void register() {
        RangeSelectItemModelProperties.ID_MAPPER.put(AmmoBoxItem.PROPERTY_NAME, MAP_CODEC);
    }

    @Override
    public float get(ItemStack itemStack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        return AmmoBoxItem.getStatue(itemStack, level, owner == null ? null : owner.asLivingEntity(), seed);
    }

    @Override
    public MapCodec<AmmoStatueProperty> type() {
        return MAP_CODEC;
    }
}
