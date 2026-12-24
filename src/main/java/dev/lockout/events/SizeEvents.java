package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bodies grow, shrink, get fat and thin, or carry a head that is far too big. */
final class SizeEvents {
	private SizeEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("body");
		g.add("diet", "cake", "mixed", 3, 180, 1.2, "body size food health speed", s -> true, Diet::new);
		g.add("size_theft", "ghast_tear", "mixed", 3, 60, 1.1, "size scale", s -> true, Theft::new);
		g.add("big_heads", "carved_pumpkin", "mixed", 3, 60, 1.1, "head", s -> true, Heads::new);
		return g.list;
	}

	// ------------------------------------------------------------------ diet

	/** Every meal makes you rounder, every sprint thinner. Fat is strong and slow, thin is fast and fragile. */
	private static final class Diet extends Run {
		private static final int FATTEST = 10, THINNEST = -6;
		private final Map<UUID, Integer> run = new HashMap<>();
		private final Map<UUID, Double> fall = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			if (run.putIfAbsent(p.getUUID(), 0) == null) {
				Gifts.hand(p, Gifts.parse("cooked_beef 6"));
				Gifts.hand(p, Gifts.parse("pumpkin_pie 6"));
				Gifts.hand(p, Gifts.parse("sweet_berries 8"));
				sound(p, SoundEvents.PLAYER_BURP, 1, 0.7F);
			}
			weigh(p, 0);
		}

		private void weigh(ServerPlayer p, int change) {
			int n = Math.clamp(number(p) + change, THINNEST, FATTEST);
			boolean changed = n != number(p);
			number(p, n);
			double width = n >= 0 ? 1 + n * 0.17 : 1 + n * 0.095;
			Shape.set(p, (float) width);
			multiply(p, Attributes.SCALE, n >= 0 ? 1 + n * 0.022 : 1 - n * 0.012);
			multiply(p, Attributes.MOVEMENT_SPEED, n >= 0 ? 1 - n * 0.05 : 1 - n * 0.16);
			multiply(p, Attributes.JUMP_STRENGTH, n >= 0 ? 1 - n * 0.015 : 1 - n * 0.05);
			add(p, Attributes.MAX_HEALTH, n >= 0 ? n * 2 : Math.max(n * 2, -(p.getMaxHealth() - 6)));
			add(p, Attributes.KNOCKBACK_RESISTANCE, Math.max(0, n) * 0.1);
			if (n < 0) add(p, Attributes.FALL_DAMAGE_MULTIPLIER, n * 0.12);
			if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
			// Heads and hands grow less than the belly, otherwise nobody looks fat, only big.
			showAll("shape", Shape.tag(p, width, 1, n > 0 ? 0.55 + 0.45 / width : 1.25 - 0.25 * width));
			gauge(p, n - THINNEST, FATTEST - THINNEST);
			if (!changed) return;
			sound(p, change > 0 ? SoundEvents.PUFFER_FISH_BLOW_UP : SoundEvents.PUFFER_FISH_BLOW_OUT, 0.9F, (float) (1.3 - n * 0.05));
			if (n == FATTEST) say(p, "fat");
			else if (n == THINNEST) say(p, "thin");
		}

		@Override
		protected void eat(ServerPlayer p, ItemStack food) {
			if (number(p) == FATTEST) {
				sound(p, SoundEvents.PLAYER_BURP, 1.4F, 0.5F);
				return;
			}
			p.heal(3);
			weigh(p, number(p) < 0 ? 2 : 1);
			particles(p.level(), ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 1, 0), 8, 0.5, 0);
		}

		@Override
		protected void tick(ServerPlayer p) {
			// Always room for one more.
			if (p.getFoodData().getFoodLevel() > 18) p.getFoodData().setFoodLevel(18);
			if (p.isSprinting() && p.getKnownMovement().horizontalDistanceSqr() > 0.01) {
				if (every(4)) particles(p.level(), ParticleTypes.SPLASH, p.getEyePosition(), 2, 0.25, 0.02);
				if (run.merge(p.getUUID(), 1, Integer::sum) >= 34) {
					run.put(p.getUUID(), 0);
					weigh(p, -1);
				}
			}
			// Somebody that heavy is heard when landing.
			double before = fall.getOrDefault(p.getUUID(), 0.0);
			fall.put(p.getUUID(), p.fallDistance);
			if (number(p) >= 5 && p.onGround() && before > 1.1) {
				sound(p, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.8F, 0.8F);
				particles(p.level(), dust(p.level().getBlockState(under(p))), p.position(), 50, 1.2, 0.1);
				for (Mob mob : mobs(p.level(), p.position(), 4)) {
					push(mob, mob.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.5).add(0, 0.45, 0));
					if (mob instanceof net.minecraft.world.entity.monster.Enemy) mob.hurtServer(p.level(), p.damageSources().playerAttack(p), number(p));
				}
				match.online().stream().filter(o -> o.level() == p.level() && o.distanceTo(p) < 16).forEach(o -> show(o, "step", new CompoundTag()));
			}
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			return number(p) > 0 && source.getDirectEntity() == p ? amount * (1 + number(p) * 0.08F) : amount;
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				Shape.set(p, 1);
				if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
				softLanding(p, 60);
			}
			Shape.forget(false);
		}
	}

	// ------------------------------------------------------------------ theft

	/** What one loses the other gains. Works in both directions. */
	private static final class Theft extends Run {
		private final Map<UUID, Double> sizes = new HashMap<>();

		private double size(LivingEntity e) {
			return sizes.getOrDefault(e.getUUID(), 1.0);
		}

		private void resize(LivingEntity e, double size) {
			sizes.put(e.getUUID(), size);
			if (e instanceof ServerPlayer p) {
				multiply(p, Attributes.SCALE, size);
				multiply(p, Attributes.MOVEMENT_SPEED, 0.6 + 0.4 * size);
				multiply(p, Attributes.JUMP_STRENGTH, 0.8 + 0.2 * size);
				multiply(p, Attributes.STEP_HEIGHT, Math.max(1, size));
				multiply(p, Attributes.BLOCK_INTERACTION_RANGE, Math.max(1, size));
				multiply(p, Attributes.ENTITY_INTERACTION_RANGE, Math.max(1, size));
				multiply(p, Attributes.ATTACK_DAMAGE, Math.max(0.7, size));
				multiply(p, Attributes.SAFE_FALL_DISTANCE, Math.max(1, size * 1.5));
				gauge(p, (int) (size * 20), 60);
			} else {
				change(e, Attributes.SCALE, size);
				change(e, Attributes.ATTACK_DAMAGE, size);
				change(e, Attributes.MOVEMENT_SPEED, 0.7 + 0.3 * size);
			}
		}

		private void steal(LivingEntity thief, LivingEntity victim) {
			double have = size(victim), take = Math.min(have - 0.2, Math.max(0.1, have * 0.2));
			if (take <= 0.01) return;
			resize(victim, have - take);
			double grown = Math.min(3, size(thief) + take * 0.7);
			AABB room = thief.getBoundingBox().setMaxY(thief.getY() + thief.getBbHeight() * grown / size(thief)).deflate(0.1, 0.05, 0.1);
			// Under a low ceiling nobody grows into the stone.
			if (!(thief instanceof ServerPlayer) || thief.level().noBlockCollision(thief, room)) resize(thief, grown);
			var level = (net.minecraft.server.level.ServerLevel) victim.level();
			Vec3 from = victim.position().add(0, victim.getBbHeight() * 0.6, 0), way = thief.position().add(0, thief.getBbHeight() * 0.6, 0).subtract(from);
			for (int i = 0; i < 12; i++) particles(level, ParticleTypes.WITCH, from.add(way.scale(i / 11.0)), 2, 0.12, 0);
			sound(victim, SoundEvents.PUFFER_FISH_BLOW_OUT, 0.9F, (float) (2 - Math.min(1.2, have * 0.5)));
			sound(thief, SoundEvents.PUFFER_FISH_BLOW_UP, 0.9F, (float) (1.7 - Math.min(1, size(thief) * 0.35)));
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			if (victim != p) steal(p, victim);
			return amount;
		}

		@Override
		protected void hurt(ServerPlayer p, DamageSource source, float amount) {
			// Between players the attacker has already taken its share.
			if (source.getEntity() instanceof LivingEntity thief && !(thief instanceof ServerPlayer)) steal(thief, p);
		}

		@Override
		protected void stop() {
			each(p -> {
				softLanding(p, 60);
				BodyEvents.free(p);
			});
		}
	}

	// ------------------------------------------------------------------ heads

	/** Heads as big as barrels, and every hit on one counts three times. */
	private static final class Heads extends Run {
		static final double SIZE = 2.7;
		private final java.util.Set<UUID> marked = new java.util.HashSet<>();

		@Override
		protected void join(ServerPlayer p) {
			sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 1, 0.6F);
		}

		/** The game only knows the small heads, so shots that fly through a big one get pulled into the body. */
		@Override
		protected void tick() {
			each(p -> {
				for (Projectile shot : p.level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(48))) {
					Vec3 v = shot.getDeltaMovement(), from = shot.position();
					if (v.lengthSqr() < 0.05 || marked.contains(shot.getUUID())) continue;
					for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(v)).inflate(2.5))) {
						if (e == shot.getOwner() || !e.isAlive() || !head(e).contains(from) && head(e).clip(from, from.add(v)).isEmpty()) continue;
						marked.add(shot.getUUID());
						Vec3 middle = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.8, e.getZ());
						Vec3 way = v.normalize();
						shot.setPos(middle.subtract(way.scale(e.getBbWidth() * 0.5 + 0.4)));
						shot.setDeltaMovement(way.scale(Math.max(1, v.length())));
						break;
					}
				}
			});
		}

		/** Where the head is that everybody sees. */
		private static AABB head(LivingEntity e) {
			double r = Math.clamp(e.getBbWidth() * 0.4, 0.2, 1) * SIZE * 0.85;
			Vec3 neck = new Vec3(e.getX(), e.getEyeY() - 0.2 * e.getScale(), e.getZ());
			if (e.getBbHeight() < e.getBbWidth() * 1.7) neck = neck.add(Vec3.directionFromRotation(0, e.getYHeadRot()).scale(e.getBbWidth() * 0.7));
			return new AABB(neck.x - r, neck.y - r * 0.15, neck.z - r, neck.x + r, neck.y + r * 1.9, neck.z + r);
		}

		private boolean hit(DamageSource source, LivingEntity victim) {
			AABB head = head(victim);
			if (source.getDirectEntity() instanceof Projectile shot) return marked.contains(shot.getUUID()) || head.inflate(0.15).clip(shot.position().subtract(shot.getDeltaMovement()), shot.position().add(shot.getDeltaMovement())).isPresent() || head.contains(shot.position());
			if (!(source.getDirectEntity() instanceof ServerPlayer p)) return false;
			Vec3 eye = p.getEyePosition();
			var up = head.clip(eye, eye.add(p.getLookAngle().scale(p.entityInteractionRange() + 2)));
			if (up.isEmpty() && !head.contains(eye)) return false;
			// The body in front of it counts first.
			var body = victim.getBoundingBox().setMaxY(head.minY).clip(eye, eye.add(p.getLookAngle().scale(p.entityInteractionRange() + 2)));
			return body.isEmpty() || up.isEmpty() || body.get().distanceToSqr(eye) >= up.get().distanceToSqr(eye);
		}

		private void bonk(LivingEntity victim, ServerPlayer shooter) {
			var level = (net.minecraft.server.level.ServerLevel) victim.level();
			Vec3 at = head(victim).getCenter();
			particles(level, ParticleTypes.CRIT, at, 30, 0.4, 0.5);
			particles(level, ParticleTypes.ENCHANTED_HIT, at, 20, 0.4, 0.4);
			sound(level, at, SoundEvents.ANVIL_LAND, 0.35F, 1.8F);
			sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.8F);
			if (shooter != null) show(shooter, "headshot", at(at));
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			if (victim == p || !hit(source, victim)) return amount;
			bonk(victim, p);
			return amount * 3;
		}

		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			Entity from = source.getEntity();
			// Hits by players have been counted on their side.
			if (from == null || from instanceof ServerPlayer || !(source.getDirectEntity() instanceof Projectile) || !hit(source, p)) return amount;
			bonk(p, null);
			return amount * 3;
		}
	}
}
