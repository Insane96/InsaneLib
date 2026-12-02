package insane96mcp.insanelib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import insane96mcp.insanelib.util.KillCredit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnchantmentHelper.class)
public class EnchantmentHelperMixin {
	/**
	 * Ordinal 0 is for the enchantments of the killed entity, 1 for the attacker's ones. See {@link KillCredit}
	 */
	@WrapOperation(method = "processEquipmentDropChance(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FLnet/minecraft/world/entity/EquipmentSlot;)F", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;runIterationOnEquipment(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V", ordinal = 1))
	private static void insanelib$useKillingWeapon(LivingEntity attacker, EnchantmentHelper.EnchantmentInSlotVisitor visitor, Operation<Void> original, @Local(argsOnly = true) DamageSource damageSource) {
		KillCredit credit = new KillCredit(attacker, KillCredit.getWeapon(damageSource));
		if (!KillCredit.isEnabled() || credit.isHoldingWeapon()) {
			original.call(attacker, visitor);
			return;
		}
		for (EquipmentSlot slot : EquipmentSlot.values())
			EnchantmentHelper.runIterationOnItem(credit.getItemBySlot(slot), slot, attacker, visitor);
	}
}
