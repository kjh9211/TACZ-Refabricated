package cn.sh1rocu.tacz.mixin.common;

import cn.sh1rocu.tacz.api.item.IComponentVerifier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/DataComponentPatch;)V", at = @At("RETURN"))
    private void tacz$verifyComponentsAfterLoad(Holder<Item> item, int count, DataComponentPatch components, CallbackInfo ci) {
        if (item.value() instanceof IComponentVerifier verifier) {
            verifier.verifyComponentsAfterLoad((ItemStack) (Object) this);
        }
    }
}
