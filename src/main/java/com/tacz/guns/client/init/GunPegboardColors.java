package com.tacz.guns.client.init;

import com.tacz.guns.block.entity.GunPegboardBlockEntity;
import com.tacz.guns.init.ModBlocks;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

/**
 * 物品染色与「已染色」外观改由 assets/tacz/items/(glow_)gun_pegboard.json 的 dye 着色与 has_component 条件声明。
 */
@Environment(EnvType.CLIENT)
public final class GunPegboardColors {
    public static void blockColors() {
        ColorProviderRegistry.BLOCK.register((state, level, pos, tint) -> level != null && pos != null
                && level.getBlockEntity(pos) instanceof GunPegboardBlockEntity pegboard && pegboard.getColor() >= 0
                ? pegboard.getColor() : -1, ModBlocks.GUN_PEGBOARD, ModBlocks.GLOW_GUN_PEGBOARD);
    }
}
