package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Speed is damage. Whoever stands still only tickles, whoever comes running or falling hits like a truck. */
public final class Momentum extends BaseStats {
	/** Running makes faster and faster, up to this many times. */
	private static final double FASTEST = 2;
	private static final int RAMP = 70;
	public static final double MOST = 15;

	private static final class Runner {
		final double[] speeds = new double[5];
		int run, still;
		double given = 1;
		Vec3 way = Vec3.ZERO;
		int struck = -100;
	}

	private final Map<UUID, Runner> runners = new HashMap<>();

	/** @param speed blocks per tick. Walking is worth about as much as usual. */
	public static double worth(double speed) {
		return speed < 0.06 ? 0.3 : Math.min(MOST, 0.3 + Math.pow(speed / 0.216, 1.7) * 0.8);
	}

	/** The jump up counts for nothing, the way down for all of it. */
	public static double speed(Vec3 v) {
		double down = Math.max(0, -v.y - 0.1);
		return Math.sqrt(v.horizontalDistanceSqr() + down * down);
	}

	@Override
	protected void join(ServerPlayer p) {
		runners.put(p.getUUID(), new Runner());
	}

	/** The fastest of the last moments: a blow already brakes before the server hears of it. */
	@Override
	double strength(ServerPlayer p) {
		Runner r = runners.get(p.getUUID());
		double best = 0;
		if (r != null) for (double s : r.speeds) best = Math.max(best, s);
		return worth(best);
	}

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		Runner r = runners.computeIfAbsent(p.getUUID(), id -> new Runner());
		Vec3 v = p.getKnownMovement();
		// Whoever is carried or thrown somewhere else has not run there.
		double speed = v.lengthSqr() > 30 ? 0 : speed(p.onGround() ? v.multiply(1, 0, 1) : v), flat = v.horizontalDistance();
		r.speeds[time % r.speeds.length] = speed;
		if (flat > 0.1) r.way = v.multiply(1, 0, 1).normalize();
		if (flat > 0.2) {
			r.run = Math.min(RAMP, r.run + 1);
			r.still = 0;
		} else if (++r.still > 5) r.run = Math.max(0, r.run - 12);
		double wanted = Math.round((1 + (FASTEST - 1) * r.run / RAMP) * 25) / 25.0;
		if (wanted != r.given || time % 40 == 1) {
			r.given = wanted;
			multiply(p, Attributes.MOVEMENT_SPEED, wanted);
			add(p, Attributes.STEP_HEIGHT, wanted > 1.3 ? 0.5 : 0);
		}
		if (p.onGround() && flat > 0.38 && every(4)) kick(p.level(), p.position().subtract(r.way.scale(0.4)), 3 + (int) (flat * 6), 0.15);
	}

	@Override
	void landed(ServerPlayer p, LivingEntity victim, double strength) {
		Runner r = runners.get(p.getUUID());
		if (r == null) return;
		ServerLevel level = p.level();
		if (strength < 0.5) {
			sound(victim, SoundEvents.PLAYER_ATTACK_WEAK, 0.8F, 1.6F);
			return;
		}
		if (strength < 2.2) return;
		double hard = Math.clamp((strength - 2) / 9, 0, 1);
		Vec3 to = victim.position().subtract(p.position()).multiply(1, 0, 1), way = r.way.add(to.lengthSqr() < 0.01 ? Vec3.ZERO : to.normalize());
		way = way.lengthSqr() < 0.01 ? p.getForward() : way.normalize();
		push(victim, way.scale(0.45 + hard * 1.5).add(0, 0.22 + hard * 0.42, 0));
		boolean falling = p.fallDistance > 2.5 && !p.onGround();
		particles(level, ParticleTypes.CRIT, victim.position().add(0, victim.getBbHeight() * 0.6, 0), (int) (8 + hard * 26), 0.25, 0.6);
		if (strength > 3.4) {
			// The same blow a mace makes, with the dust of the ground it goes through.
			CompoundTag tag = at(victim.position());
			tag.putDouble("hard", hard);
			showAll("momentum_ring", tag);
			if (victim.onGround()) {
				level.levelEvent(2013, victim.getOnPos(), (int) (200 + hard * 550));
				kick(level, victim.position(), (int) (20 + hard * 40), 0.5);
			}
			sound(victim, !victim.onGround() ? SoundEvents.MACE_SMASH_AIR : strength > 7 ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND, 1, (float) (1.1 - hard * 0.25));
			for (LivingEntity o : level.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(1.5 + hard * 2), e -> e != victim && e != p && !(e instanceof ServerPlayer) && e.isAlive())) {
				Vec3 off = o.position().subtract(victim.position()).multiply(1, 0, 1);
				push(o, (off.lengthSqr() < 0.01 ? way : off.normalize()).scale(0.3 + hard * 0.6).add(0, 0.25 + hard * 0.2, 0));
			}
		}
		if (falling && time - r.struck > 4) {
			// All of the fall went into the other one.
			r.struck = time;
			p.fallDistance = 0;
			featherLanding(p, 30);
			CompoundTag tag = new CompoundTag();
			tag.putDouble("up", 0.55 + hard * 0.25);
			show(p, "momentum_bounce", tag);
		}
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) softLanding(p, 60);
	}
}
