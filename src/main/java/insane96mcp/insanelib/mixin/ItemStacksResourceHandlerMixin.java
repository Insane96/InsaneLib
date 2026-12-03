package insane96mcp.insanelib.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import insane96mcp.insanelib.module.base.items.ItemComponentsFeature;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Handler for multiple slots
 */
@Mixin(ItemStacksResourceHandler.class)
public abstract class ItemStacksResourceHandlerMixin {
    @ModifyExpressionValue(method = "getCapacity(ILnet/neoforged/neoforge/transfer/item/ItemResource;)I", at = @At(value = "CONSTANT", args = "intValue=99"), remap = false)
    private int insanelib$capacity(int original) {
        return ItemComponentsFeature.getStackLimit();
    }
}
