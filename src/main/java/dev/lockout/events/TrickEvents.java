package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.tags.DamageTypeTags;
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
		g.add("snowball", "snowball", "good", 3, 50, 1, "body sneak", s -> s.grounded() && s.room(2), Snowball::new);
		g.add("disguise", "hay_block", "good", 3, 45, 1, "body camera size", s -> s.grounded(), Disguise::new);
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
		g.add("narrator", "book", "mixed", 0, 70, 1, "narrator", s -> true, Narrator::new);
		g.add("missing_textures", "magenta_glazed_terracotta", "mixed", 0, 40, 0.9, "ground floor", s -> s.grounded(), MissingTextures::new);
		return g.list;
	}

	/** Grows while it is rolled. Sneaking lets it go. */
	private static final class Snowball extends Run {
		private static final int MOST = 100;
		private final Map<UUID, Vec3> last = new HashMap<>();

		private static final class Rolling {
			ServerLevel level;
			Vec3 pos;
			Vec3 dir;
			double size;
			int age;
			ServerPlayer owner;
			final Set<Entity> hit = new HashSet<>();
		}

		private final List<Rolling> loose = new ArrayList<>();

		private static double radius(int size) {
			return 0.25 + size / (double) MOST * 0.62;
		}

		private static Vec3 ahead(ServerPlayer p, double r) {
			return p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(r + 1)).add(0, r, 0);
		}

		@Override
		protected void tick(ServerPlayer p) {
			Vec3 now = p.position();
			Vec3 before = last.put(p.getUUID(), now);
			int size = number(p);
			double way = before == null || !p.onGround() ? 0 : now.subtract(before).horizontalDistance();
			if (way > 0.05 && way < 1.5 && size < MOST && time % 2 == 0) size = count(p, 1);
			gauge(p, size, MOST);
			double r = radius(size);
			Vec3 ball = ahead(p, r);
			if (every(3)) {
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", p.getId());
				tag.putFloat("size", size <= 0 ? 0 : (float) r);
				showAll("ball", tag);
			}
			if (way > 0.05 && every(3)) {
				particles(p.level(), dust(Blocks.SNOW_BLOCK.defaultBlockState()), ball.add(0, -r, 0), 3, r * 0.5, 0.02);
				sound(p, named("block.snow.step"), 0.4F + (float) r * 0.2F, 1.2F - (float) r * 0.3F);
			}
			if (size > 12 && every(4)) roll(p.level(), p, ball, r * 1.3, 2 + r * 6, null);
			if (!sneaked(p) || size < 15) return;
			Rolling ball2 = new Rolling();
			ball2.level = p.level();
			ball2.pos = ball;
			ball2.dir = Vec3.directionFromRotation(0, p.getYRot());
			ball2.size = r;
			ball2.owner = p;
			loose.add(ball2);
			number(p, 0);
			sound(p, SoundEvents.SNOW_GOLEM_SHOOT, 1.5F, 0.5F);
		}

		private void roll(ServerLevel level, ServerPlayer owner, Vec3 at, double r, double damage, Set<Entity> once) {
			for (Entity e : level.getEntities(owner, AABB.ofSize(at, r * 2, r * 2, r * 2))) {
				if (!(e instanceof Mob mob) || !mob.isAlive() || once != null && !once.add(e)) continue;
				mob.setInvulnerableTime(0);
				mob.hurtServer(level, owner.damageSources().playerAttack(owner), (float) damage);
				push(mob, mob.position().subtract(owner.position()).multiply(1, 0, 1).normalize().scale(0.5 + r * 0.6).add(0, 0.3, 0));
				particles(level, ParticleTypes.SNOWFLAKE, mob.position().add(0, 1, 0), 12, 0.4, 0.05);
			}
		}

		@Override
		protected void tick() {
			loose.removeIf(b -> {
				b.age++;
				Vec3 next = b.pos.add(b.dir.scale(0.85));
				BlockPos feet = BlockPos.containing(next.x, next.y - b.size + 0.2, next.z);
				// Follows the ground up a step and down any slope.
				BlockPos found = ground(b.level, feet.getX(), feet.getZ(), feet.getY(), 1, 4);
				boolean wall = found == null;
				if (!wall) b.pos = new Vec3(next.x, found.getY() + b.size, next.z);
				if (b.age % 2 == 1) {
					CompoundTag tag = at(b.pos);
					tag.putFloat("size", (float) b.size);
					tag.putInt("entity", b.owner.getId());
					showAll("loose", tag);
				}
				roll(b.level, b.owner, b.pos, b.size * 1.2, 5 + b.size * 14, b.hit);
				particles(b.level, dust(Blocks.SNOW_BLOCK.defaultBlockState()), b.pos.add(0, -b.size, 0), 5, b.size * 0.5, 0.05);
				if (!wall && b.age < 34) return false;
				particles(b.level, dust(Blocks.SNOW_BLOCK.defaultBlockState()), b.pos, (int) (60 + b.size * 80), b.size * 0.6, 0.2);
				particles(b.level, ParticleTypes.POOF, b.pos, 20, b.size * 0.5, 0.05);
				sound(b.level, b.pos, named("block.snow.break"), 2, 0.6F);
				int loot = (int) Math.round((b.size - 0.35) * 6) + b.hit.size();
				for (int i = 0; i < Math.min(6, loot); i++) drop(b.level, b.pos, Gifts.roll(random.nextInt(4) == 0 ? 2 : 1, random));
				CompoundTag tag = at(b.pos);
				tag.putInt("entity", b.owner.getId());
				showAll("burst", tag);
				return true;
			});
		}
	}

	/** A block among blocks. Whoever stands still does not exist. */
	private static final class Disguise extends Run {
		private static final List<String> LOOKS = List.of("hay_block", "melon", "crafting_table", "barrel", "beehive", "bookshelf", "mossy_cobblestone", "jack_o_lantern", "cake");
		private final Map<UUID, Vec3> last = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			CompoundTag looks = data.getCompoundOrEmpty("looks");
			looks.putString(Integer.toString(p.getId()), choose(LOOKS));
			data.put("looks", looks);
			match.markDirty();
			particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 30, 0.4, 0.05);
			sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.3F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			Vec3 before = last.put(p.getUUID(), p.position());
			boolean still = before != null && before.distanceTo(p.position()) < 0.01;
			int quiet = still ? count(p, 1) : 0;
			if (!still) number(p, 0);
			gauge(p, Math.min(20, quiet), 20);
			if (quiet == 20) sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6F, 1.6F);
			if (quiet < 20 || !every(5)) return;
			for (Mob mob : mobs(p.level(), p.position(), 24)) if (mob.getTarget() == p) {
				mob.setTarget(null);
				mob.getNavigation().stop();
				particles(p.level(), ParticleTypes.ANGRY_VILLAGER, mob.position().add(0, mob.getBbHeight() + 0.4, 0), 1, 0, 0);
			}
		}

		@Override
		protected double visibility(ServerPlayer player) {
			return number(player) >= 20 ? 0 : 1;
		}

		/** Nobody expects the melon. */
		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (number(player) < 20) return amount;
			sound(player, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.8F);
			particles(player.level(), ParticleTypes.CRIT, victim.position().add(0, 1, 0), 25, 0.4, 0.3);
			say(player, "ambush");
			return amount * 4;
		}

		@Override
		protected void stop() {
			each(p -> particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 30, 0.4, 0.05));
		}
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
		@Override
		protected void tick(ServerPlayer p) {
			p.fallDistance = 0;
			softLanding(p, 100);
			if (number(p) > 0) count(p, -1);
			if (!swung(p) || number(p) > 0) return;
			Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
			var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(p, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), 42);
			// Close blocks are meant to be mined.
			if (hit.getType() == HitResult.Type.MISS || hit instanceof BlockHitResult && hit.getLocation().distanceTo(eye) < 5) return;
			number(p, 7);
			Vec3 at = hit.getLocation();
			CompoundTag tag = at(at);
			tag.putInt("player", p.getId());
			tag.putInt("ticks", 9);
			match.effect("hook", tag);
			sound(p, SoundEvents.FISHING_BOBBER_THROW, 1, 0.7F);
			sound(p.level(), at, named("block.cobweb.place"), 1, 1.2F);
			if (hit instanceof EntityHitResult found) {
				Vec3 back = eye.subtract(found.getEntity().position());
				push(found.getEntity(), back.normalize().scale(Math.min(2.2, 0.5 + back.length() * 0.09)).add(0, 0.35, 0));
				return;
			}
			double far = at.distanceTo(eye);
			Vec3 pull = look.scale(Math.min(2.1, 0.75 + far * 0.045));
			launch(p, new Vec3(pull.x, Math.max(0.35, pull.y + 0.35), pull.z));
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 160));
		}
	}

	/** Zeus with a temperature problem. */
	private static final class ThunderHands extends Run {
		private final Set<UUID> hot = new HashSet<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (number(p) > 0 && every(2)) count(p, -1);
			gauge(p, number(p), 60);
			boolean over = hot.contains(p.getUUID());
			if (over && number(p) <= 0) hot.remove(p.getUUID());
			if (over && every(4)) particles(p.level(), ParticleTypes.LARGE_SMOKE, p.position().add(0, 1.2, 0), 3, 0.3, 0.02);
			if (!swung(p)) return;
			if (over) {
				sound(p, SoundEvents.FIRE_EXTINGUISH, 0.7F, 1.2F);
				return;
			}
			var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(p, e -> e instanceof LivingEntity && e.isAlive(), 36);
			Vec3 at = hit.getLocation();
			if (hit.getType() == HitResult.Type.MISS || hit instanceof BlockHitResult && at.distanceTo(p.getEyePosition()) < 4) return;
			ServerLevel level = p.level();
			var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
			if (bolt == null) return;
			bolt.snapTo(at.x, at.y, at.z);
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
			particles(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.5, 0), 40, 0.6, 0.6);
			for (Mob mob : mobs(level, at, 3)) {
				mob.setInvulnerableTime(0);
				mob.hurtServer(level, p.damageSources().playerAttack(p), 9);
				push(mob, mob.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.5, 0));
			}
			if (count(p, 17) < 60) return;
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

	/** Somebody comments everything. He is not impressed. */
	/** Watches somebody play and says what he thinks about it. What went wrong a moment ago always comes first. */
	private static final class Narrator extends Run {
		/** How many sentences there are for every occasion, see tools/lang/roasts.py. */
		private static final Map<String, Integer> LINES = new HashMap<>();

		static {
			for (String s : "start=4 end=4 wall=7 jump=6 drop=4 fall=5 beaten=7 hit=4 zombie=3 skeleton=3 creeper=3 burn=3 drown=2 low=4 dead=4 miss=5 punch=3 idle=5 sneak=3 sky=2 down=2 run=3 swim=2 kill=3 animal=3 eat=3 hungry=2 tool=3 mine=3 ore=2 diamond=2".split(" ")) LINES.put(s.substring(0, s.indexOf('=')), Integer.parseInt(s.substring(s.indexOf('=') + 1)));
		}

		/** What he has seen of one player. */
		private static final class Seen {
			Vec3 before;
			int spoken = -200;
			int weight;
			int still;
			int down;
			/** Where and when somebody jumped off, and whether something was in the way. */
			Vec3 jump;
			boolean bumped;
			double top;
			boolean air;
			double fast;
			int wall = -200;
			int fails;
			int swing = -1;
			int hit = -100;
			float pain;
			boolean dead;
		}

		private final Map<UUID, Seen> seen = new HashMap<>();
		private final Set<String> used = new HashSet<>();

		private Seen seen(ServerPlayer p) {
			return seen.computeIfAbsent(p.getUUID(), id -> new Seen());
		}

		/** @param weight 0 small talk, 1 something happened, 2 that was really bad. More important things may interrupt the others. */
		private void tell(ServerPlayer p, String about, int weight) {
			Seen s = seen(p);
			int quiet = time - s.spoken;
			if (quiet < (weight > s.weight ? weight == 2 ? 22 : 45 : weight == 0 ? 170 : 85)) return;
			List<String> lines = new ArrayList<>();
			for (int i = 0; i < LINES.get(about); i++) if (!used.contains(about + i)) lines.add(about + i);
			if (lines.isEmpty()) {
				// Everything has been said about that. Only the big moments are worth saying it twice.
				if (weight < 2) return;
				for (int i = 0; i < LINES.get(about); i++) lines.add(about + i);
				used.removeAll(lines);
			}
			String line = choose(lines);
			used.add(line);
			s.spoken = time;
			s.weight = weight;
			CompoundTag tag = new CompoundTag();
			tag.putString("line", line);
			show(p, "line", tag);
		}

		@Override
		protected void tick(ServerPlayer p) {
			Seen s = seen(p);
			if (!p.isAlive()) {
				if (!s.dead) tell(p, "dead", 2);
				s.dead = true;
				return;
			}
			s.dead = false;
			if (time == 20) tell(p, "start", 2);
			if (left() == 110) tell(p, "end", 2);
			if (time < 90 || left() < 110) {
				s.before = p.position();
				return;
			}
			Vec3 before = s.before == null ? p.position() : s.before, step = p.position().subtract(before);
			s.before = p.position();
			if (step.lengthSqr() > 16) {
				s.air = false;
				s.jump = null;
				return;
			}
			double pace = step.horizontalDistance();
			s.pain = Math.max(0, s.pain - 0.06F);
			// With full speed against something that does not give way.
			if (p.horizontalCollision && p.onGround() && s.fast > 0.2 && pace < 0.06 && time - s.wall > 60) {
				s.wall = time;
				tell(p, "wall", 1);
			}
			s.fast = Math.max(pace, s.fast * 0.7);
			flight(p, s, step);
			if (swung(p)) s.swing = time;
			// The blow has had its time to land.
			if (s.swing >= 0 && time - s.swing == 4) {
				if (time - s.hit > 6) {
					boolean enemy = p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(6), m -> m instanceof net.minecraft.world.entity.monster.Enemy && m.isAlive()).stream().anyMatch(p::hasLineOfSight);
					if (enemy) tell(p, "miss", 1);
					else if (p.level().getBlockState(BlockPos.containing(p.getEyePosition().add(p.getLookAngle().scale(2)))).isAir() && p.pick(4.5, 1, false).getType() == net.minecraft.world.phys.HitResult.Type.MISS) tell(p, "punch", 0);
				}
				s.swing = -1;
			}
			s.still = pace < 0.01 && Math.abs(step.y) < 0.01 ? s.still + 1 : 0;
			s.down = p.getXRot() > 75 && s.still > 0 ? s.down + 1 : 0;
			if (p.isOnFire() && every(10)) tell(p, "burn", 2);
			else if (p.getAirSupply() < 60) tell(p, "drown", 1);
			else if (p.getHealth() <= 5 && every(20)) tell(p, "low", 1);
			else if (sneaked(p)) tell(p, "sneak", 0);
			else if (s.down > 50) tell(p, "down", 0);
			else if (s.still > 90) tell(p, "idle", 0);
			else if (p.getXRot() < -65 && s.still > 15) tell(p, "sky", 0);
			else if (p.getFoodData().getFoodLevel() < 8) tell(p, "hungry", 0);
			else if (p.isInWater()) tell(p, "swim", 0);
			else if (p.isSprinting() && time % 40 == 0) tell(p, "run", 0);
		}

		/** Jumps that end where they began, or further down than somebody wanted. */
		private void flight(ServerPlayer p, Seen s, Vec3 step) {
			if (!p.onGround()) {
				if (!s.air) {
					s.air = true;
					s.jump = step.y > 0.1 ? p.position() : null;
					s.top = p.getY();
					s.bumped = false;
				}
				s.top = Math.max(s.top, p.getY());
				s.bumped |= p.horizontalCollision;
				return;
			}
			if (!s.air) return;
			s.air = false;
			double deep = s.top - p.getY();
			if (p.isInWater() || p.isPassenger()) return;
			if (s.jump != null && s.bumped && Math.abs(p.getY() - s.jump.y) < 0.6 && deep > 0.9) {
				// Up against something and back down. Once can happen.
				if (++s.fails >= 2) {
					s.fails = 0;
					tell(p, "jump", 1);
				}
			} else if (deep > 0.4 && deep < 1.4) s.fails = 0;
			if (deep > 2.4 && deep < 4) tell(p, s.jump != null ? "jump" : "drop", 1);
			else if (deep >= 4) tell(p, "fall", 2);
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			seen(p).hit = time;
			return amount;
		}

		@Override
		protected void hurt(ServerPlayer p, DamageSource source, float amount) {
			Seen s = seen(p);
			if (p.isDeadOrDying()) {
				s.dead = true;
				tell(p, "dead", 2);
				return;
			}
			if (time < 90 || left() < 110) return;
			if (source.is(DamageTypeTags.IS_FALL)) {
				tell(p, "fall", 2);
				return;
			}
			if (source.is(DamageTypeTags.IS_FIRE)) {
				tell(p, "burn", 2);
				return;
			}
			if (source.is(DamageTypeTags.IS_DROWNING)) {
				tell(p, "drown", 2);
				return;
			}
			if (!(source.getEntity() instanceof LivingEntity by)) return;
			s.pain += amount;
			if (s.pain > 8) {
				s.pain = 0;
				tell(p, "beaten", 2);
				return;
			}
			tell(p, random.nextInt(3) == 0 ? "hit" : by instanceof net.minecraft.world.entity.monster.Creeper ? "creeper" : by instanceof net.minecraft.world.entity.monster.zombie.Zombie ? "zombie"
					: by instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton ? "skeleton" : "hit", 1);
		}

		@Override
		protected void kill(ServerPlayer p, LivingEntity victim) {
			tell(p, victim instanceof net.minecraft.world.entity.animal.Animal ? "animal" : "kill", 1);
		}

		@Override
		protected void eat(ServerPlayer p, ItemStack food) {
			tell(p, "eat", 0);
		}

		@Override
		protected void broken(ServerPlayer p, BlockPos pos, BlockState state) {
			String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
			if (id.endsWith("diamond_ore")) tell(p, "diamond", 1);
			else if (state.requiresCorrectToolForDrops() && !p.getMainHandItem().isCorrectToolForDrops(state)) tell(p, "tool", 1);
			else if (id.endsWith("_ore")) tell(p, "ore", 0);
			else tell(p, "mine", 0);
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
