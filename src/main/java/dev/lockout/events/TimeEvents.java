package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Events that hold or turn back the clock. */
final class TimeEvents {
	private TimeEvents() {
	}

	/** What the last quarter of a minute looked like. Runs along all the time, because nobody knows when it will be needed. */
	static final class History {
		static final int TICKS = 300;
		private static final int STEP = 2;

		private record Body(float health, int food, float saturation) {
		}

		private record Beast(Mob mob, Vec3 at, float yaw) {
		}

		private record Moment(Map<UUID, Body> bodies, List<Beast> beasts) {
		}

		private final Moment[] ring = new Moment[TICKS / STEP];
		private int ticks;

		void record(List<ServerPlayer> players) {
			if (++ticks % STEP != 0) return;
			Map<UUID, Body> bodies = new HashMap<>();
			Map<UUID, Beast> beasts = new HashMap<>();
			for (ServerPlayer p : players) {
				bodies.put(p.getUUID(), new Body(p.getHealth(), p.getFoodData().getFoodLevel(), p.getFoodData().getSaturationLevel()));
				for (Mob mob : Run.mobs(p.level(), p.position(), 32)) if (beasts.size() < 80) beasts.putIfAbsent(mob.getUUID(), new Beast(mob, mob.position(), mob.getYRot()));
			}
			ring[ticks / STEP % ring.length] = new Moment(bodies, new ArrayList<>(beasts.values()));
		}

		void clear() {
			java.util.Arrays.fill(ring, null);
		}

		private Moment before(int ago) {
			int at = ticks / STEP - ago / STEP;
			return at <= 0 || ago >= TICKS ? null : ring[at % ring.length];
		}
	}

	/** Everything stands still, only players do not. */
	static final class Stop extends Run {
		@Override
		protected void start() {
			match.server.tickRateManager().setFrozen(true);
			each(p -> {
				sound(p, SoundEvents.BEACON_DEACTIVATE, 1.4F, 0.5F);
				sound(p, SoundEvents.TRIDENT_THUNDER.value(), 0.5F, 0.5F);
			});
		}

		@Override
		protected void tick() {
			// The clock comes to a halt again and again.
			if (every(20)) each(p -> sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, left() < 80 ? 1.6F : time % 40 == 0 ? 0.6F : 0.75F));
		}

		@Override
		protected void stop() {
			match.server.tickRateManager().setFrozen(false);
			for (ServerPlayer p : match.online()) sound(p, SoundEvents.BEACON_ACTIVATE, 1.2F, 1.6F);
		}
	}

	/** The clients walk their own way back. The server gives back health and food and moves the animals. */
	static final class Rewind extends Run {
		@Override
		protected void start() {
			each(p -> {
				p.stopRiding();
				sound(p, SoundEvents.WARDEN_SONIC_CHARGE, 1, 1.6F);
				// Keeps the server from taking somebody on the way back through the air for a cheater.
				p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, length + 5, 0, false, false, false));
			});
		}

		@Override
		protected void tick() {
			History.Moment moment = mode.history().before(time);
			if (moment == null) return;
			for (ServerPlayer p : players()) {
				p.fallDistance = 0;
				History.Body body = moment.bodies.get(p.getUUID());
				if (body == null) continue;
				if (body.health > 0 && Math.abs(p.getHealth() - body.health) > 0.01F) p.setHealth(body.health);
				p.getFoodData().setFoodLevel(body.food);
				p.getFoodData().setSaturation(body.saturation);
			}
			if (time % 2 == 0) for (History.Beast beast : moment.beasts) {
				Mob mob = beast.mob;
				if (mob.isRemoved() || !mob.isAlive() || mob.isPassenger()) continue;
				mob.getNavigation().stop();
				mob.setDeltaMovement(Vec3.ZERO);
				mob.fallDistance = 0;
				mob.teleportTo(beast.at.x, beast.at.y, beast.at.z);
				mob.setYRot(beast.yaw);
				mob.setYHeadRot(beast.yaw);
			}
			if (every(10)) each(p -> {
				sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.6F, 2 - time / 300F);
				particles(p.level(), ParticleTypes.REVERSE_PORTAL, p.position().add(0, 0.2, 0), 3, 0.5, 0.02);
			});
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return 0;
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				p.removeEffect(MobEffects.LEVITATION);
				p.fallDistance = 0;
				softLanding(p, 100);
				sound(p, SoundEvents.PLAYER_TELEPORT, 1, 0.7F);
			}
			mode.history().clear();
		}
	}
}
