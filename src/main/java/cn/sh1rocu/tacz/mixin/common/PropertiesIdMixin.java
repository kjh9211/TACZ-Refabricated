package cn.sh1rocu.tacz.mixin.common;

import cn.sh1rocu.tacz.registry.PendingRegistration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public final class PropertiesIdMixin {
    private PropertiesIdMixin() {
    }

    @Mixin(BlockBehaviour.Properties.class)
    public static abstract class BlockProperties {
        @Inject(method = "of", at = @At("RETURN"))
        private static void tacz$setPendingId(CallbackInfoReturnable<BlockBehaviour.Properties> cir) {
            var key = PendingRegistration.pendingBlock();
            if (key != null) {
                cir.getReturnValue().setId(key);
            }
        }
    }

    @Mixin(Item.Properties.class)
    public static abstract class ItemProperties {
        @Inject(method = "<init>", at = @At("RETURN"))
        private void tacz$setPendingId(CallbackInfo ci) {
            var key = PendingRegistration.pendingItem();
            if (key != null) {
                Item.Properties self = (Item.Properties) (Object) this;
                self.setId(key);
                // 方块物品沿用 block.* 翻译键
                if (BuiltInRegistries.BLOCK.containsKey(key.identifier())) {
                    self.useBlockDescriptionPrefix();
                }
            }
        }
    }
}
