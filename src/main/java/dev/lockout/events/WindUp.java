package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Every moment without a blow makes the next one harder. Hitting the air wastes all of it. */
public final class WindUp extends BaseStats {
	/** So long until the arm is as far back as it goes. */
	public static final int FULL = 100;
	public static final double MOST = 10;

	/** When the arm last came down, and what the blow was worth that is being dealt right now. */
	private static final class Arm {
		int since, struck = -100;
		double worth;
	}

	private final Map<UUID, Arm> arms = new HashMap<>();

	/** Fast clicking is worth a little less than waiting, waiting to the end is worth the most. */
	public static double worth(double ticks) {
		return 0.3 + (MOST - 0.3) * Math.pow(Math.clamp(ticks / FULL, 0, 1), 1.6);
	}

	private Arm arm(ServerPlayer p) {
		return arms.computeIfAbsent(p.getUUID(), id -> {
			Arm a = new Arm();
			a.since = time;
			return a;
		});
	}

	@Override
	protected void join(ServerPlayer p) {
		arm(p);
	}

	/** A sword that sweeps through several hits all of them with the same strength. */
	@Override
	double strength(ServerPlayer p) {
		Arm a = arm(p);
		if (time - a.struck > 1) {
			a.worth = worth(time - a.since);
			a.struck = time;
			loosen(p, a, true);
		}
		return a.worth;
	}

	private void loosen(ServerPlayer p, Arm a, boolean hit) {
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putDouble("charge", Math.min(1, (time - a.since) / (double) FULL));
		tag.putBoolean("hit", hit);
		a.since = time;
		showAll("wind_loose", tag);
	}

	@Override
	protected void punch(ServerPlayer p) {
		Arm a = arm(p);
		// The blow itself has already been counted, and nobody loses anything by digging.
		if (time - a.struck <= 2 || p.pick(p.blockInteractionRange(), 1, false).getType() == HitResult.Type.BLOCK) return;
		int waited = time - a.since;
		loosen(p, a, false);
		if (waited > FULL / 3) sound(p, SoundEvents.PLAYER_ATTACK_NODAMAGE, 1, 0.7F);
	}

	@Override
	void landed(ServerPlayer p, LivingEntity victim, double strength) {
		if (strength < 2) return;
		ServerLevel level = p.level();
		double hard = Math.clamp((strength - 2) / (MOST - 2), 0, 1);
		Vec3 way = victim.position().subtract(p.position()).multiply(1, 0, 1);
		way = way.lengthSqr() < 0.01 ? p.getForward() : way.normalize();
		push(victim, way.scale(0.35 + hard * 1.5).add(0, 0.18 + hard * 0.4, 0));
		Vec3 middle = victim.position().add(0, victim.getBbHeight() * 0.6, 0);
		particles(level, ParticleTypes.CRIT, middle, (int) (6 + hard * 24), 0.25, 0.6);
		if (hard > 0.35) {
			CompoundTag tag = at(victim.position());
			tag.putDouble("hard", hard * 0.8);
			showAll("momentum_ring", tag);
			if (victim.onGround()) kick(level, victim.position(), (int) (14 + hard * 34), 0.4);
			sound(victim, hard > 0.85 ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND, 1, (float) (1.15 - hard * 0.25));
		} else sound(victim, SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.9F);
	}
}
