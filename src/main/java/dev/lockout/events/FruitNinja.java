package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Played on the screen. The server only counts and makes sure that nobody is eaten meanwhile. */
final class FruitNinja extends Run {
	private static final int MOST_BOMBS = 6;

	@Override
	protected void start() {
		data.putInt("seed", random.nextInt());
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (what.equals("slice")) {
			// Nobody cuts more than a screen full at once.
			gauge(player, count(player, Math.clamp(value, 0, 6)), 40);
		} else if (what.equals("bomb") && number(player) > -1 && bombs(player) < MOST_BOMBS) {
			mode.loseHeart(player);
			sound(player, SoundEvents.GENERIC_EXPLODE.value(), 1, 1.2F);
			particles(player.level(), ParticleTypes.EXPLOSION, player.getEyePosition(), 2, 0.3, 0);
		}
	}

	private final java.util.Map<java.util.UUID, Integer> bombs = new java.util.HashMap<>();

	private int bombs(ServerPlayer player) {
		return bombs.merge(player.getUUID(), 1, Integer::sum) - 1;
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return source.getEntity() instanceof LivingEntity ? 0 : amount;
	}

	@Override
	protected double visibility(ServerPlayer player) {
		return 0;
	}

	@Override
	protected void stop() {
		if (time < length) return;
		each(p -> {
			int cut = number(p);
			if (cut >= 12) reward(p, cut >= 40 ? 3 : cut >= 25 ? 2 : 1);
			else failed(p);
		});
	}
}
