package insane96mcp.insanelib.util;

import insane96mcp.insanelib.module.base.Fixes;
import insane96mcp.insanelib.setup.ILAttachments;
import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;

/**
 * Who killed an entity and the item that did it ({@link ItemStack#EMPTY} if it wasn't an item).
 * <p>
 * Vanilla reads Looting (and anything mimicking it) from what the killer is holding when the entity dies, even if it was killed by an arrow shot
 * before swapping items, and ignores it if there's no killer (e.g. burned to death). Mods can call {@link #enable()}, and users can set
 * {@link Fixes#fixLootingWeapon}, to make drops depend on the item returned by this class instead:
 * <ul>
 *     <li>Melee attacks: the item in the main hand</li>
 *     <li>Projectiles: the weapon that shot them. None if they weren't shot by a weapon (e.g. snowballs)</li>
 *     <li>Damage without an attacker (e.g. fire, fall): the weapon of the last hit, if taken in the last {@link #LAST_HIT_DURATION} ticks</li>
 *     <li>Anything else (e.g. TNT, potions, thorns): none</li>
 * </ul>
 * Damage caused by an item in other ways can declare it with {@link #setWeapon(Entity, ItemStack)} or {@link WeaponDamageSource}.
 */
public record KillCredit(LivingEntity killer, ItemStack weapon) {
	/** How long vanilla credits a kill to the last player that hit the entity */
	public static final int LAST_HIT_DURATION = 100;

	private static volatile boolean enabledByMod = false;

	/**
	 * Enables this regardless of the config ({@link Fixes#fixLootingWeapon}). Must be called in the mod's constructor.
	 * Affects drops for everyone, Looting included, so nothing changes unless a mod or the config asks for it.
	 * If not enabled, {@link #of(LivingEntity, DamageSource)} can't credit deaths without an attacker, as last hits aren't tracked.
	 */
	public static void enable() {
		enabledByMod = true;
	}

	public static boolean isEnabled() {
		return enabledByMod || Fixes.shouldFixLootingWeapon();
	}

	/**
	 * Called by InsaneLib. The listeners are always registered, as the config can change at any time
	 */
	public static void registerListeners(IEventBus eventBus) {
		eventBus.addListener(KillCredit::trackLastHit);
		//HIGHEST as it replaces the level, so that the ones added by other mods are kept
		eventBus.addListener(EventPriority.HIGHEST, KillCredit::modifyLootEnchantmentLevel);
	}

	/**
	 * @param source the damage that killed the entity
	 * @return null if the entity wasn't killed by a living entity
	 */
	@Nullable
	public static KillCredit of(LivingEntity killed, DamageSource source) {
		if (source.getEntity() instanceof LivingEntity killer)
			return new KillCredit(killer, getWeapon(source));
		//Killed by something that isn't alive (e.g. arrows without an owner are their own attacker)
		if (source.getEntity() != null)
			return null;

		LastHit lastHit = killed.getExistingDataOrNull(ILAttachments.LAST_HIT);
		if (lastHit == null || killed.level().getGameTime() - lastHit.gameTime() >= LAST_HIT_DURATION)
			return null;
		LivingEntity attacker = lastHit.attacker().get();
		return attacker == null ? null : new KillCredit(attacker, lastHit.weapon());
	}

	/**
	 * @return the same damage source, or one with the attacker and the weapon of the last hit if it has no attacker
	 */
	public static DamageSource creditLastHit(LivingEntity killed, DamageSource source) {
		if (source.getEntity() != null)
			return source;
		KillCredit credit = of(killed, source);
		return credit == null ? source : new WeaponDamageSource(source.typeHolder(), source.getDirectEntity(), credit.killer(), credit.weapon());
	}

	/**
	 * @return the item that dealt the damage, {@link ItemStack#EMPTY} if it wasn't dealt by an item
	 */
	public static ItemStack getWeapon(DamageSource source) {
		if (source instanceof WeaponDamageSource weaponDamageSource)
			return weaponDamageSource.getWeapon();
		if (source.getDirectEntity() != null) {
			ItemStack weapon = source.getDirectEntity().getExistingDataOrNull(ILAttachments.WEAPON);
			if (weapon != null)
				return weapon;
		}
		//Dealt directly by the entity, but not with the item in its hand
		if (source.is(DamageTypes.THORNS))
			return ItemStack.EMPTY;
		ItemStack weapon = source.getWeaponItem();
		return weapon == null ? ItemStack.EMPTY : weapon;
	}

	/**
	 * Sets the item credited for the kills of an entity that deals damage (e.g. a projectile). Unlike {@link Entity#getWeaponItem()}, the item has no
	 * effect on the damage dealt (e.g. Breach). Not needed for projectiles shot by a {@link net.minecraft.world.item.ProjectileWeaponItem}. Not saved.
	 */
	public static void setWeapon(Entity entity, ItemStack weapon) {
		entity.setData(ILAttachments.WEAPON, weapon.copy());
	}

	/**
	 * @return the item in the killer's slot, with the weapon in place of the item in the main hand
	 */
	public ItemStack getItemBySlot(EquipmentSlot slot) {
		return slot == EquipmentSlot.MAINHAND ? this.weapon : this.killer.getItemBySlot(slot);
	}

	/**
	 * Same as {@link EnchantmentHelper#getEnchantmentLevel(Holder, LivingEntity)}, with the weapon in place of the item in the main hand
	 */
	public int getEnchantmentLevel(Holder<Enchantment> enchantment) {
		int level = 0;
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (enchantment.value().matchingSlot(slot))
				level = Math.max(level, EnchantmentHelper.getItemEnchantmentLevel(enchantment, this.getItemBySlot(slot)));
		}
		return level;
	}

	/**
	 * @return true if the weapon is what the killer is holding, so vanilla already gives the right result
	 */
	public boolean isHoldingWeapon() {
		return this.weapon == this.killer.getMainHandItem();
	}

	private static void trackLastHit(LivingDamageEvent.Post event) {
		DamageSource source = event.getSource();
		if (!isEnabled()
				|| source.getEntity() == null
				//No damage dealt, e.g. snowballs
				|| event.getNewDamage() + event.getReduction(DamageContainer.Reduction.ABSORPTION) <= 0f)
			return;
		LivingEntity hurt = event.getEntity();
		if (source.getEntity() instanceof LivingEntity attacker)
			hurt.setData(ILAttachments.LAST_HIT, new LastHit(new WeakReference<>(attacker), getWeapon(source).copy(), hurt.level().getGameTime()));
		else
			hurt.removeData(ILAttachments.LAST_HIT);
	}

	/**
	 * Amount of items and chance of rare ones. The chance to drop the equipment is in {@link insane96mcp.insanelib.mixin.EnchantmentHelperMixin}
	 */
	private static void modifyLootEnchantmentLevel(EnchantedEntityLootEvent event) {
		if (!isEnabled()
				//The event is also fired for the conditions of enchantments, when an entity is damaged
				|| !event.getEntity().isDeadOrDying())
			return;
		KillCredit credit = of(event.getEntity(), event.getDamageSource());
		if (credit != null && !credit.isHoldingWeapon())
			event.setEnchantmentLevel(credit.getEnchantmentLevel(event.getEnchantment()));
	}

	/**
	 * @param attacker weak, as it's kept by the hurt entity until it's hit again
	 */
	public record LastHit(WeakReference<LivingEntity> attacker, ItemStack weapon, long gameTime) {
		public static final LastHit NONE = new LastHit(new WeakReference<>(null), ItemStack.EMPTY, 0L);
	}
}
