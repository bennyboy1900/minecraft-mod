package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** More events that need, or bring together, several players. */
final class GroupEvents {
	private GroupEvents() {
	}

	/** Not a part of the damage, all of it. */
	static final class SharedDamage extends Run {
		private boolean spreading;

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			if (spreading || amount <= 0) return amount;
			spreading = true;
			try {
				each(p -> {
					if (p == player) return;
					hurtBy(p, p.damageSources().magic(), amount);
					particles(p.level(), ParticleTypes.DAMAGE_INDICATOR, p.position().add(0, 1, 0), 6, 0.3, 0.1);
					show(p, "zap", new CompoundTag());
					say(p, "by", player.getGameProfile().name());
				});
			} finally {
				spreading = false;
			}
			return amount;
		}
	}

	/** Everybody is a magnet. Equal poles or not, that is the question. */
	static final class Poles extends Run {
		private final boolean attract;

		Poles(boolean attract) {
			this.attract = attract;
		}

		@Override
		protected void tick(ServerPlayer p) {
			Vec3 sum = Vec3.ZERO;
			for (ServerPlayer other : players()) {
				if (other == p || other.level() != p.level()) continue;
				Vec3 way = other.position().subtract(p.position());
				double d = way.length();
				if (d < 0.01) way = new Vec3(random.nextGaussian(), 0, random.nextGaussian());
				if (attract) {
					if (d < 1.6 || d > 80) continue;
					double force = 0.05 + 0.07 * Math.min(1, d / 12);
					sum = sum.add(way.normalize().scale(force)).add(0, way.y > 1.5 && p.onGround() ? 0.25 : 0, 0);
				} else if (d < 14) {
					double force = 0.45 * (1 - d / 14) * (1 - d / 14) + (d < 3 ? 0.35 : 0);
					sum = sum.add(way.normalize().scale(-force)).add(0, d < 3 && p.onGround() ? 0.3 : 0, 0);
				}
			}
			if (sum.lengthSqr() < 1.0E-4) return;
			push(p, sum.scale(power));
			softLanding(p, 60);
			if (every(3)) particles(p.level(), attract ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.GUST, p.position().add(0, 1, 0), attract ? 3 : 1, 0.4, 0.1);
			if (!attract && sum.length() > 0.4) sound(p, SoundEvents.WIND_CHARGE_BURST.value(), 0.6F, 1.2F);
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) softLanding(p, 100);
		}
	}

	/** Whose eyes you see with is written into the snapshot, the rest is up to the screens. */
	static final class Eyes extends Run {
		@Override
		protected void tick() {
			if (every(200)) {
				match.markDirty();
				if (players().size() > 2) each(p -> show(p, "blink", new CompoundTag()));
			}
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			List<ServerPlayer> others = new ArrayList<>(players());
			// Who is too far away comes and goes for the game of the viewer, and the picture would jump back and forth.
			others.removeIf(p -> p == viewer || p.level() != viewer.level() || p.distanceTo(viewer) > 80);
			if (others.isEmpty()) return;
			ServerPlayer friend = others.get(time / 200 % others.size());
			tag.putInt("eyes", friend.getId());
			tag.putString("holder", friend.getGameProfile().name());
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return amount * 0.5F;
		}
	}

	/** Everybody to one place, and nobody knows which. */
	static final class TeleportChaos extends Run {
		@Override
		protected void warn(int left) {
			if (left % 10 == 0) each(p -> {
				sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 2 - left / 120F);
				particles(p.level(), ParticleTypes.PORTAL, p.position().add(0, 1, 0), 40, 0.4, 0.6);
			});
		}

		@Override
		protected void start() {
			ServerPlayer first = choose(players());
			ServerLevel level = first.level();
			for (int i = 0; i < 16; i++) {
				double angle = random.nextDouble() * Math.PI * 2;
				double distance = 60 + random.nextDouble() * 90;
				int x = (int) (first.getX() + Math.sin(angle) * distance);
				int z = (int) (first.getZ() + Math.cos(angle) * distance);
				level.getChunk(x >> 4, z >> 4);
				var to = new net.minecraft.core.BlockPos(x, surface(level, x, z), z);
				if (!standable(level, to) || !level.getWorldBorder().isWithinBounds(to)) continue;
				each(p -> {
					sound(p, SoundEvents.PLAYER_TELEPORT, 1, 0.8F);
					p.stopRiding();
					p.teleportTo(level, to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.of(), random.nextFloat() * 360, 0, true);
					p.fallDistance = 0;
					softLanding(p, 100);
					show(p, "blink", new CompoundTag());
				});
				farParticles(level, ParticleTypes.REVERSE_PORTAL, Vec3.atBottomCenterOf(to).add(0, 1, 0), 120, 0.6, 0.3);
				sound(level, Vec3.atBottomCenterOf(to), SoundEvents.PLAYER_TELEPORT, 1, 1.2F);
				return;
			}
			each(this::failed);
		}
	}
}
