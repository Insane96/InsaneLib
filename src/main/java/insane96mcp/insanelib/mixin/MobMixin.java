package insane96mcp.insanelib.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import insane96mcp.insanelib.util.KillCredit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Chance to drop the equipment. See {@link KillCredit} and {@link EnchantmentHelperMixin}
 */
@Mixin(Mob.class)
public class MobMixin {
	@ModifyExpressionValue(method = "dropCustomDeathLoot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/damagesource/DamageSource;getEntity()Lnet/minecraft/world/entity/Entity;"))
	private Entity insanelib$creditLastHit(Entity attacker, @Local(argsOnly = true) DamageSource damageSource) {
		if (attacker != null || !KillCredit.isEnabled())
			return attacker;
		return KillCredit.creditLastHit((Mob) (Object) this, damageSource).getEntity();
	}

	@WrapOperation(method = "dropCustomDeathLoot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processEquipmentDropChance(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FLnet/minecraft/world/entity/EquipmentSlot;)F"))
	private float insanelib$useLastHitDamageSource(ServerLevel level, LivingEntity attacker, DamageSource damageSource, float dropChance, EquipmentSlot slot, Operation<Float> original) {
		if (KillCredit.isEnabled())
			damageSource = KillCredit.creditLastHit((Mob) (Object) this, damageSource);
		return original.call(level, attacker, damageSource, dropChance, slot);
	}
}
