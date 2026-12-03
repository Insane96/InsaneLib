package insane96mcp.insanelib.mixin;

import insane96mcp.insanelib.module.base.Wetness;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractThrownPotion.class)
public class AbstractThrownPotionMixin {
	/**
	 * Splash and Lingering Water Bottles make living entities wet. Vanilla only looks for the ones sensitive to water or on fire.
	 */
	@Inject(method = "onHitAsWater", at = @At("TAIL"))
	private void insanelib$wetEntities(CallbackInfo ci) {
		Wetness.onWaterSplash((AbstractThrownPotion) (Object) this);
	}
}
