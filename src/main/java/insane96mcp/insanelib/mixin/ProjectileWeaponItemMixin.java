package insane96mcp.insanelib.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import insane96mcp.insanelib.module.base.NbtTags;
import insane96mcp.insanelib.util.KillCredit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileWeaponItem.class)
public class ProjectileWeaponItemMixin {
    @WrapOperation(method = "useAmmo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;split(I)Lnet/minecraft/world/item/ItemStack;"))
	private static ItemStack insanelib$onUseAmmo(ItemStack instance, int amount, Operation<ItemStack> original, ItemStack weapon, ItemStack ammo, LivingEntity shooter, boolean intangable) {
        if (!(shooter instanceof Mob) || !NbtTags.isNoAmmoConsumption(shooter))
 	       return original.call(instance, amount);
		return instance.copyWithCount(1);
    }

    /**
     * Only arrows know the weapon that shot them, not the other projectiles (e.g. fireworks shot by crossbows)
     */
    @ModifyExpressionValue(method = "shoot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ProjectileWeaponItem;createProjectile(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/projectile/Projectile;"))
    private Projectile insanelib$setKillCreditWeapon(Projectile projectile, @Local(argsOnly = true) ItemStack weapon) {
        if (KillCredit.isEnabled() && projectile.getWeaponItem() == null)
            KillCredit.setWeapon(projectile, weapon);
        return projectile;
    }
}
