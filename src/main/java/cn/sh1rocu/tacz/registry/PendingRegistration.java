package cn.sh1rocu.tacz.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * 26.x 要求方块/物品的属性在构造前就带上注册 ID。TACZ 的方块和物品在自身构造器里创建属性，
 * 因此注册时先登记待注册 ID，再由 PropertiesIdMixin 在属性创建时写入。
 */
public final class PendingRegistration {
    private static final ThreadLocal<ResourceKey<Block>> BLOCK = new ThreadLocal<>();
    private static final ThreadLocal<ResourceKey<Item>> ITEM = new ThreadLocal<>();

    private PendingRegistration() {
    }

    public static <T extends Block> T block(Identifier id, Supplier<T> factory) {
        BLOCK.set(ResourceKey.create(Registries.BLOCK, id));
        try {
            return Registry.register(BuiltInRegistries.BLOCK, id, factory.get());
        } finally {
            BLOCK.remove();
        }
    }

    public static <T extends Item> T item(Identifier id, Supplier<T> factory) {
        ITEM.set(ResourceKey.create(Registries.ITEM, id));
        try {
            return Registry.register(BuiltInRegistries.ITEM, id, factory.get());
        } finally {
            ITEM.remove();
        }
    }

    public static @Nullable ResourceKey<Block> pendingBlock() {
        return BLOCK.get();
    }

    public static @Nullable ResourceKey<Item> pendingItem() {
        return ITEM.get();
    }
}
