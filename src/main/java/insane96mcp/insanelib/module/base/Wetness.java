package insane96mcp.insanelib.module.base;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import insane96mcp.insanelib.core.feature.Feature;
import insane96mcp.insanelib.core.feature.LoadFeature;
import insane96mcp.insanelib.core.feature.config.Config;
import insane96mcp.insanelib.setup.ILAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Living entities stay wet for a while after touching water, rain, or being hit by a Splash or Lingering Water Bottle. Lava dries them.
 * <p>
 * Being wet does nothing on its own, it's up to other mods and data packs to use it: {@link #isWet(Entity)}, the {@code insanelib:wet} entity
 * sub predicate ({@link insane96mcp.insanelib.data.predicate.WetPredicate}) and the {@code /insanelib wetness} command.
 */
@LoadFeature(description = "Living entities stay wet for a while after touching water, rain, or being hit by a Splash or Lingering Water Bottle. Being wet does nothing on its own, but other mods and data packs can use it.", canBeDisabled = false)
public class Wetness extends Feature {
	@Config(min = 0d, max = 3600d, description = "How many seconds living entities stay wet after they're no longer touching water. If 0, they're wet only while touching it, unless made wet by other mods or commands.")
	public static Double duration = 5d;
	@Config(description = "If true, wet living entities drip water when no longer touching it. Client side only.")
	public static Boolean dripParticles = true;

	/**
	 * Works on both sides
	 *
	 * @return true if the entity is touching water or rain, or if it's a living entity that has not dried yet
	 */
	public static boolean isWet(Entity entity) {
		return isTouchingWater(entity) || (entity instanceof LivingEntity living && getTicks(living) > 0);
	}

	/**
	 * @return the ticks left before the entity dries, not counting the ones it will still be touching water for
	 */
	public static int getTicks(LivingEntity living) {
		Data data = living.getExistingDataOrNull(ILAttachments.WETNESS);
		return data == null ? 0 : (int) Math.clamp(data.wetUntil - living.level().getGameTime(), 0L, Integer.MAX_VALUE);
	}

	/**
	 * Sets the ticks left before the entity dries, regardless of the duration in the config. While the entity is touching water they can't go below that duration.
	 * Does nothing on the client.
	 */
	public static void setTicks(LivingEntity living, int ticks) {
		if (living.level().isClientSide())
			return;
		if (ticks <= 0) {
			dry(living);
			return;
		}
		long wetUntil = living.level().getGameTime() + ticks;
		Data data = living.getExistingDataOrNull(ILAttachments.WETNESS);
		if (data == null) {
			living.setData(ILAttachments.WETNESS, new Data(wetUntil));
			return;
		}
		data.wetUntil = wetUntil;
		living.syncData(ILAttachments.WETNESS);
	}

	/**
	 * Makes the entity wet as if it just stopped touching water. Doesn't shorten the time left if it's already wet for longer.
	 * Does nothing on the client.
	 */
	public static void wet(LivingEntity living) {
		int ticks = getDurationTicks();
		if (!living.isSpectator() && ticks > getTicks(living))
			setTicks(living, ticks);
	}

	/**
	 * Dries the entity. If it's touching water it gets wet again right after.
	 * Does nothing on the client.
	 */
	public static void dry(LivingEntity living) {
		//Removing the data sends a packet even if there's nothing to remove
		if (!living.level().isClientSide() && living.hasData(ILAttachments.WETNESS))
			living.removeData(ILAttachments.WETNESS);
	}

	private static boolean isTouchingWater(Entity entity) {
		return !entity.isSpectator() && entity.isInWaterOrRain();
	}

	private static int getDurationTicks() {
		return (int) (duration * 20d);
	}

	/**
	 * Called when a Splash or Lingering Water Bottle breaks. The area is the one vanilla extinguishes entities in.
	 */
	public static void onWaterSplash(AbstractThrownPotion potion) {
		AABB area = potion.getBoundingBox().inflate(4d, 2d, 4d);
		for (LivingEntity living : potion.level().getEntitiesOfClass(LivingEntity.class, area, living -> potion.distanceToSqr(living) < 16d))
			wet(living);
	}

	@SubscribeEvent
	public void onLivingTick(EntityTickEvent.Post event) {
		if (!(event.getEntity() instanceof LivingEntity living))
			return;
		if (living.level().isClientSide())
			drip(living);
		else
			updateWetness(living);
	}

	/**
	 * The time left is refreshed every tick while touching water, but clients are told only when the entity gets wet, leaves the water and dries
	 */
	private static void updateWetness(LivingEntity living) {
		Data data = living.getExistingDataOrNull(ILAttachments.WETNESS);
		int durationTicks = getDurationTicks();
		long gameTime = living.level().getGameTime();
		if (durationTicks > 0 && isTouchingWater(living)) {
			if (data == null) {
				data = new Data(gameTime + durationTicks);
				living.setData(ILAttachments.WETNESS, data);
			}
			data.wetUntil = Math.max(data.wetUntil, gameTime + durationTicks);
			data.touchingWater = true;
			return;
		}

		if (data == null)
			return;
		if (gameTime >= data.wetUntil || living.isInLava()) {
			dry(living);
		}
		else if (data.touchingWater) {
			data.touchingWater = false;
			living.syncData(ILAttachments.WETNESS);
		}
	}

	private static void drip(LivingEntity living) {
		if (!dripParticles
				|| living.getRandom().nextInt(5) != 0
				|| getTicks(living) <= 0
				|| living.isInvisible()
				|| living.isSpectator()
				|| isTouchingWater(living))
			return;
		//Not from the top, as it would be in front of the player's eyes in first person
		living.level().addParticle(ParticleTypes.FALLING_WATER, living.getRandomX(0.5d), living.getY(living.getRandom().nextDouble() * 0.75d), living.getRandomZ(0.5d), 0d, 0d, 0d);
	}

	/**
	 * Mutable, as it changes every tick while touching water. Use the methods in {@link Wetness} instead.
	 */
	public static class Data {
		public static final MapCodec<Data> CODEC = Codec.LONG.fieldOf("wet_until").xmap(Data::new, data -> data.wetUntil);
		public static final StreamCodec<ByteBuf, Data> STREAM_CODEC = ByteBufCodecs.VAR_LONG.map(Data::new, data -> data.wetUntil);

		/** Game time, so entities also dry while they're not loaded */
		private long wetUntil;
		/** Server side only, not saved */
		private boolean touchingWater;

		public Data(long wetUntil) {
			this.wetUntil = wetUntil;
		}
	}
}
