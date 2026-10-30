package com.tacz.guns.client.input;

import com.tacz.guns.GunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * 26.3 的按键分类改为注册的 {@link KeyMapping.Category}，翻译键为 key.category.tacz.tacz。
 */
@Environment(EnvType.CLIENT)
public final class TaczKeyCategory {
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(GunMod.MOD_ID, GunMod.MOD_ID));

    private TaczKeyCategory() {
    }
}
