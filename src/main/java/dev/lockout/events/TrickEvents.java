package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.*;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*;

import java.util.*;

/** New bodies, new hands and two pictures that nobody explains. */
final class TrickEvents {
	private TrickEvents() {
	}

	static List<EventDef> body() {
		Group g = new Group("body");
		g.add("chicken_hat", "feather", "good", 2, 60, 1, "ride gravity", s -> s.room(2), ChickenHat::new);
		return g.list;
	}

	static List<EventDef> mechanics() {
		Group g = new Group("mechanics");
		g.add("telekinesis", "amethyst_shard", "good", 3, 45, 1, "sneak swing", s -> true, Telekinesis::new);
		g.add("web_swing", "cobweb", "good", 3, 50, 1, "swing push", s -> s.room(3), WebSwing::new);
		g.add("thunder_hands", "lightning_rod", "good", 3, 40, 1, "swing", s -> s.anyOutside(), ThunderHands::new);
		g.add("home_run", "stick", "good", 2, 45, 1, "swing", s -> s.grounded(), HomeRun::new);
		return g.list;
	}

	static List<EventDef> camera() {
		Group g = new Group("camera");
		g.add("missing_textures", "magenta_glazed_terracotta", "mixed", 0, 40, 0.9, "ground floor", s -> s.grounded(), MissingTextures::new);
		return g.list;
	}

	/** Drawn by the clients, because the game lets nothing ride on players. Sits on the head, flutters on every fall and has an eye on the surroundings. */
	private static final class ChickenHat extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			boolean falling = !p.onGround() && p.getDeltaMovement().y < 0 && !p.isInWater() && !p.isFallFlying();
			if (falling && p.fallDistance > 1.2) {
				if (!p.hasEffect(MobEffects.SLOW_FALLING)) sound(p, named("entity.chicken.hurt"), 1, 1.2F);
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 12, 0, false, false));
				if (every(3)) particles(p.level(), ParticleTypes.CLOUD, p.position().add(0, 2.4, 0), 2, 0.3, 0.02);
			}
			if (every(30)) {
				Mob danger = monsters(p.level(), p.position(), 12).stream().filter(m -> !m.hasLineOfSight(p) || p.getLookAngle().dot(m.position().subtract(p.position()).normalize()) < 0.3).findFirst().orElse(null);
				if (danger != null) {
					// Clucks from where the danger is.
					sound(p.level(), p.position().lerp(danger.position(), 0.5), named("entity.chicken.hurt"), 1, 0.8F);
					danger.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
					return;
				}
			}
			if (random.nextInt(170) == 0) {
				sound(p, SoundEvents.CHICKEN_EGG, 1, 1);
				drop(p.level(), p.position().add(0, 2.2, 0), random.nextInt(4) == 0 ? Gifts.roll(2, random) : new ItemStack(Items.EGG));
			} else if (random.nextInt(140) == 0) sound(p, named("entity.chicken.ambient"), 0.8F, 1);
		}
	}

	/** Holds whatever is in view in the air. Letting go drops it, a punch throws it. */
	private static final class Telekinesis extends Run {
		private final Map<UUID, Entity> held = new HashMap<>();
		private final Map<Entity, ServerPlayer> flying = new HashMap<>();
		private final Map<Entity, Integer> flown = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			ServerLevel level = p.level();
			Entity e = held.get(p.getUUID());
			boolean throwing = swung(p);
			if (e != null && (!e.isAlive() || e.level() != level)) held.remove(p.getUUID());
			else if (e != null) {
				Vec3 goal = p.getEyePosition().add(p.getLookAngle().scale(4 + e.getBbWidth())).add(0, -e.getBbHeight() / 2, 0);
				Vec3 way = goal.subtract(e.position());
				e.setDeltaMovement(way.scale(0.35));
				e.fallDistance = 0;
				e.needsSync = true;
				if (e instanceof Mob mob) mob.getNavigation().stop();
				if (every(2)) particles(level, ParticleTypes.WITCH, e.position().add(0, e.getBbHeight() / 2, 0), 3, e.getBbWidth() / 2, 0);
				if (every(12)) sound(level, e.position(), SoundEvents.BEACON_AMBIENT, 1, 1.9F);
				if (throwing) {
					e.setDeltaMovement(p.getLookAngle().scale(2.4).add(0, 0.2, 0));
					e.needsSync = true;
					held.remove(p.getUUID());
					flying.put(e, p);
					flown.put(e, 0);
					sound(p, SoundEvents.BREEZE_SHOOT, 1, 0.8F);
				} else if (!p.isShiftKeyDown()) held.remove(p.getUUID());
				return;
			}
			if (!p.isShiftKeyDown()) return;
			Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
			Entity best = null;
			double score = 0.965;
			for (Entity o : level.getEntities(p, p.getBoundingBox().inflate(16))) {
				if (o instanceof ServerPlayer || !(o instanceof Mob || o instanceof ItemEntity) || held.containsValue(o)) continue;
				Vec3 to = o.position().add(0, o.getBbHeight() / 2, 0).subtract(eye);
				double fit = to.normalize().dot(look);
				if (to.length() < 16 && fit > score && p.hasLineOfSight(o)) {
					best = o;
					score = fit;
				}
			}
			if (best == null) return;
			held.put(p.getUUID(), best);
			sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.8F, 1.6F);
		}

		@Override
		protected void tick() {
			flying.entrySet().removeIf(entry -> {
				Entity e = entry.getKey();
				ServerPlayer p = entry.getValue();
				int age = flown.merge(e, 1, Integer::sum);
				if (!e.isAlive() || !(e.level() instanceof ServerLevel level) || age > 60) return true;
				particles(level, ParticleTypes.CLOUD, e.position().add(0, e.getBbHeight() / 2, 0), 1, 0.1, 0);
				Mob target = mobs(level, e.position(), 1 + e.getBbWidth()).stream().filter(m -> m != e).findFirst().orElse(null);
				boolean impact = age > 2 && (e.horizontalCollision || e.onGround());
				if (target == null && !impact) return false;
				particles(level, ParticleTypes.EXPLOSION, e.position().add(0, 0.5, 0), 2, 0.3, 0);
				sound(level, e.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.4F, 0.7F);
				DamageSource source = p.damageSources().playerAttack(p);
				if (target != null) {
					target.setInvulnerableTime(0);
					target.hurtServer(level, source, 9);
					push(target, e.getDeltaMovement().multiply(0.5, 0, 0.5).add(0, 0.4, 0));
				}
				if (e instanceof Mob mob) {
					mob.setInvulnerableTime(0);
					mob.hurtServer(level, source, 9);
				}
				return true;
			});
		}
	}

	/** A punch shoots a line. It pulls the player to walls and animals to the player. */
	private static final class WebSwing extends Run {
		private static final double REACH = 46, AIR = 30;
		/** Who is being pulled in by whose web. */
		private final Map<UUID, LivingEntity> caught = new HashMap<>();

		@Override
		protected void action(ServerPlayer p, String what, int value) {
			if (!what.equals("web") || !p.isAlive() || p.isSpectator()) return;
			release(p);
			if (value == 0) return;
			Vec3 eye = p.getEyePosition();
			var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(p, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), REACH);
			boolean miss = hit.getType() == HitResult.Type.MISS;
			// Close blocks are meant to be mined.
			if (hit instanceof BlockHitResult && !miss && hit.getLocation().distanceTo(eye) < 5) return;
			// Up in the air there is always something to hold on to, like in every film.
			Vec3 at = miss ? eye.add(p.getLookAngle().scale(AIR)) : hit.getLocation();
			if (hit instanceof EntityHitResult found && found.getEntity() instanceof LivingEntity victim) caught.put(p.getUUID(), victim);
			else show(p, "web", at(at));
			rope(p, at, 2000);
			sound(p, SoundEvents.FISHING_BOBBER_THROW, 0.8F, 0.7F);
			if (!miss) sound(p.level(), at, named("block.cobweb.place"), 1, 1.2F);
		}

		private void release(ServerPlayer p) {
			caught.remove(p.getUUID());
			rope(p, p.position(), 0);
		}

		private void rope(ServerPlayer p, Vec3 at, int ticks) {
			CompoundTag tag = at(at);
			tag.putInt("player", p.getId());
			tag.putInt("ticks", ticks);
			tag.putBoolean("web", true);
			match.effect("hook", tag);
			number(p, 0);
		}

		@Override
		protected void tick(ServerPlayer p) {
			p.fallDistance = 0;
			featherLanding(p, 60);
			LivingEntity victim = caught.get(p.getUUID());
			if (victim == null) return;
			Vec3 way = p.position().subtract(victim.position());
			if (!victim.isAlive() || victim.level() != p.level() || way.length() < 2.5 || way.length() > REACH + 20) {
				release(p);
				return;
			}
			int held = count(p, 1);
			Vec3 goal = way.normalize().scale(Math.min(1.6, 0.35 + held * 0.05)).add(0, 0.12, 0);
			if (victim instanceof ServerPlayer other) launch(other, goal);
			else {
				victim.setDeltaMovement(goal);
				victim.needsSync = true;
			}
			if (every(3)) {
				rope(p, victim.position().add(0, victim.getBbHeight() * 0.6, 0), 2000);
				number(p, held);
			}
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				release(p);
				featherLanding(p, 200);
			}
		}
	}


	/** Zeus with a temperature problem. */
	private static final class ThunderHands extends Run {
		/** A full bar, and how much of it one bolt takes. */
		private static final int FULL = 60, BOLT = 12;

		private final Set<UUID> hot = new HashSet<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (number(p) > 0 && every(2)) count(p, -1);
			gauge(p, number(p), FULL);
			boolean over = hot.contains(p.getUUID());
			if (over && number(p) <= 0) hot.remove(p.getUUID());
			if (over && every(4)) particles(p.level(), ParticleTypes.LARGE_SMOKE, p.position().add(0, 1.2, 0), 3, 0.3, 0.02);
		}

		/** Every click counts, however fast they come. */
		@Override
		protected void punch(ServerPlayer p) {
			if (p.isSpectator()) return;
			if (hot.contains(p.getUUID())) {
				sound(p, SoundEvents.FIRE_EXTINGUISH, 0.7F, 1.2F);
				return;
			}
			var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(p, e -> e instanceof LivingEntity && e.isAlive(), 36);
			Vec3 at = hit.getLocation();
			ServerLevel level = p.level();
			// Somebody on the ground with a block right in front of them wants to mine it.
			if (hit.getType() == HitResult.Type.BLOCK && p.onGround() && at.distanceTo(p.getEyePosition()) < 4 && mobs(level, at, 3).isEmpty()) return;
			var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
			if (bolt == null) return;
			bolt.snapTo(at.x, at.y, at.z);
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
			particles(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.5, 0), 40, 0.6, 0.6);
			for (Mob mob : mobs(level, at, 3)) {
				// The fist has just hit it, and so has the bolt before.
				mob.damageCooldownTime = 0;
				mob.hurtServer(level, p.damageSources().playerAttack(p), 9);
				push(mob, mob.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.5, 0));
			}
			int heat = count(p, Math.min(BOLT, FULL - number(p)));
			gauge(p, heat, FULL);
			if (heat < FULL) return;
			hot.add(p.getUUID());
			sound(p, SoundEvents.LAVA_EXTINGUISH, 1, 0.8F);
			say(p, "hot");
			punish(p, 2, 0.6);
		}
	}

	/** Every hit sends somebody over the fence. The distance is measured. */
	private static final class HomeRun extends Run {
		private record Flight(ServerPlayer player, Vec3 from, Vec3 motion, int at) {
		}

		private final Map<LivingEntity, Flight> flights = new HashMap<>();
		private int best;

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (victim instanceof ServerPlayer || source.getDirectEntity() != player) return amount;
			Vec3 look = player.getLookAngle();
			double force = 2.2 + random.nextDouble() * 2.4;
			Vec3 way = look.multiply(1, 0, 1).normalize().scale(force);
			flights.put(victim, new Flight(player, victim.position(), new Vec3(way.x, 0.75 + random.nextDouble() * 0.6, way.z), time));
			sound(player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.5F, 1.4F);
			sound(player, named("block.wood.break"), 1.5F, 1.7F);
			particles(player.level(), ParticleTypes.SWEEP_ATTACK, victim.position().add(0, 1, 0), 1, 0, 0);
			return amount * 0.5F;
		}

		@Override
		protected void tick() {
			flights.entrySet().removeIf(entry -> {
				LivingEntity e = entry.getKey();
				Flight f = entry.getValue();
				int age = time - f.at;
				// One tick later, because the attack itself still adds its own, much smaller push.
				if (age == 1) {
					e.setDeltaMovement(f.motion);
					e.needsSync = true;
				}
				if (e.level() instanceof ServerLevel level) farParticles(level, ParticleTypes.CLOUD, e.position().add(0, e.getBbHeight() / 2, 0), 2, 0.15, 0.01);
				if (age < 5 || !e.onGround() && !e.isInWater() && age < 120 && e.isAlive()) return false;
				int distance = (int) e.position().subtract(f.from).horizontalDistance();
				if (distance < 3) return true;
				boolean record = distance > best;
				CompoundTag tag = at(e.position().add(0, e.getBbHeight() + 1, 0));
				tag.putInt("distance", distance);
				tag.putBoolean("record", record);
				showAll("distance", tag);
				if (record) {
					best = distance;
					data.putInt("best", best);
					match.markDirty();
				}
				sound(f.player, SoundEvents.NOTE_BLOCK_BELL.value(), 1, record ? 1.6F : 1);
				if (distance >= 25 && number(f.player) < 3) {
					count(f.player, 1);
					reward(f.player, 1);
				}
				return true;
			});
		}
	}

	/** Purple and black, wherever somebody goes. */
	private static final class MissingTextures extends Run {
		private final Map<Mob, Optional<Component>> names = new HashMap<>();

		@Override
		protected void tick() {
			if (!every(4)) return;
			int radius = Math.min(7, 2 + time / 40);
			each(p -> {
				ServerLevel level = p.level();
				BlockPos middle = p.blockPosition();
				for (BlockPos spot : BlockPos.betweenClosed(middle.offset(-radius, -2, -radius), middle.offset(radius, 3, radius))) {
					if (spot.distSqr(middle) > radius * radius || random.nextInt(3) > 0) continue;
					BlockState state = level.getBlockState(spot);
					if (!natural(state) && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) continue;
					boolean dark = (spot.getX() + spot.getY() + spot.getZ() & 1) == 0;
					match.temp.paint(level, spot.immutable(), state(dark ? "black_concrete" : "magenta_concrete"), Math.min(left() + 10, 160));
				}
				for (Mob mob : mobs(level, p.position(), 20)) if (names.size() < 40 && !names.containsKey(mob)) {
					names.put(mob, Optional.ofNullable(mob.getCustomName()));
					mob.setCustomName(Component.literal(choose(List.of("entity.null.name", "ERROR 404", "missingno", "undefined", "TODO: Name", "NaN"))));
					mob.setCustomNameVisible(true);
				}
			});
		}

		@Override
		protected void stop() {
			names.forEach((mob, name) -> {
				mob.setCustomName(name.orElse(null));
				mob.setCustomNameVisible(false);
			});
		}
	}
}
