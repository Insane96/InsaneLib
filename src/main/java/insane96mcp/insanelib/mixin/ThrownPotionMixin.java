package insane96mcp.insanelib.mixin;

import insane96mcp.insanelib.module.base.Wetness;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownPotion.class)
public class ThrownPotionMixin {
	/**
	 * Splash and Lingering Water Bottles make living entities wet. Vanilla only looks for the ones sensitive to water or on fire.
	 */
	@Inject(method = "applyWater", at = @At("TAIL"))
	private void insanelib$wetEntities(CallbackInfo ci) {
		Wetness.onWaterSplash((ThrownPotion) (Object) this);
	}
}
