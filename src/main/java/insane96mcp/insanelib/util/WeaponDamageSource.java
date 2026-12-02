package insane96mcp.insanelib.util;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * Damage caused by an item without an entity that can hold it (e.g. an explosion), see {@link KillCredit}.
 * The item is only credited for the kill: {@link #getWeaponItem()} is unchanged, so the item has no effect on the damage dealt (e.g. Breach).
 */
public class WeaponDamageSource extends DamageSource {
	private final ItemStack weapon;

	public WeaponDamageSource(Holder<DamageType> type, @Nullable Entity directEntity, @Nullable Entity causingEntity, ItemStack weapon) {
		super(type, directEntity, causingEntity);
		this.weapon = weapon;
	}

	public ItemStack getWeapon() {
		return this.weapon;
	}
}
