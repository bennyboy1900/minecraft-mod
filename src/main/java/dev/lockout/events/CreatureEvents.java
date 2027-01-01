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
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;

/** Creatures with character. */
final class CreatureEvents {
	private CreatureEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("mobs");
		g.add("pig_boss", "porkchop", "mixed", 6, 75, 0.9, "mobs place", s -> s.grounded() && s.sameLevel() && s.room(3) && s.players().stream().allMatch(p -> p.getHealth() > 8), PigBoss::new);
		g.add("pet_creeper", "gunpowder", "good", 3, 75, 1, "mobs", s -> s.grounded(), PetCreeper::new);
		g.add("talking_mobs", "oak_sign", "good", 2, 60, 1, "bubbles", s -> s.players().stream().anyMatch(p -> Run.mobs(p.level(), p.position(), 20).size() > 1), TalkingMobs::new);
		g.add("hydra", "slime_block", "mixed", 4, 50, 1, "mobs", s -> s.night() || s.nether() || s.underground(), Hydra::new);
		g.add("pinata", "lead", "good", 4, 40, 1, "place swing", s -> s.grounded() && s.sameLevel() && s.room(5), Pinata::new);
		return g.list;
	}

	/** Has a name, a bar and an opinion of itself. */
	private static final class PigBoss extends Run {
		private net.minecraft.server.level.ServerBossEvent bar;
		private Mob pig;
		private boolean angry;
		private boolean dead;
		private int attack;
		private String move = "";
		private Vec3 aim = Vec3.ZERO;
		private final Set<UUID> rammed = new HashSet<>();

		@Override
		protected void start() {
			ServerPlayer p = players().getFirst();
			BlockPos place = spot(p, 7, 11);
			if (place == null) place = p.blockPosition();
			pig = spawn(EntityTypes.PIG, p.level(), center(place), m -> {
				m.setAge(0);
				m.setCustomName(Component.translatable("event.lockout.pig_boss.boss"));
				m.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			});
			if (pig == null) return;
			change(pig, Attributes.SCALE, 2.6);
			change(pig, Attributes.MAX_HEALTH, 5 + players().size() * 2);
			change(pig, Attributes.MOVEMENT_SPEED, 1.25);
			change(pig, Attributes.STEP_HEIGHT, 2);
			pig.setHealth(pig.getMaxHealth());
			bar = new net.minecraft.server.level.ServerBossEvent(UUID.randomUUID(), Component.translatable("event.lockout.pig_boss.boss"), net.minecraft.world.BossEvent.BossBarColor.PINK, net.minecraft.world.BossEvent.BossBarOverlay.NOTCHED_10);
			match.online().forEach(bar::addPlayer);
			data.putInt("boss", pig.getId());
			match.markDirty();
			farParticles(p.level(), ParticleTypes.EXPLOSION_EMITTER, pig.position().add(0, 1, 0), 1, 0, 0);
			each(o -> {
				sound(o, SoundEvents.ENDER_DRAGON_GROWL, 0.6F, 1.8F);
				sound(o, named("entity.pig.death"), 2, 0.4F);
			});
			attack = 50;
		}

		@Override
		protected void tick() {
			if (pig == null || dead) return;
			if (!pig.isAlive()) return;
			ServerLevel level = (ServerLevel) pig.level();
			bar.setProgress(Math.clamp(pig.getHealth() / pig.getMaxHealth(), 0, 1));
			pig.fallDistance = 0;
			ServerPlayer target = players().stream().filter(p -> p.level() == level).min(Comparator.comparingDouble(p -> p.distanceToSqr(pig))).orElse(null);
			if (target == null) return;
			if (!angry && pig.getHealth() < pig.getMaxHealth() / 2) {
				angry = true;
				bar.setColor(net.minecraft.world.BossEvent.BossBarColor.RED);
				bar.setName(Component.translatable("event.lockout.pig_boss.angry"));
				change(pig, Attributes.MOVEMENT_SPEED, 1.6);
				each(p -> {
					sound(p, SoundEvents.WITHER_SPAWN, 0.4F, 1.9F);
					say(p, "phase");
				});
				for (int i = 0; i < 4; i++) spawn(EntityTypes.PIG, level, pig.position().add(random.nextGaussian(), 0.5, random.nextGaussian()), m -> m.setBaby(true));
			}
			if (angry && every(4)) particles(level, ParticleTypes.LAVA, pig.position().add(0, 2, 0), 1, 0.6, 0);
			if (move.isEmpty()) {
				if (every(6)) pig.getNavigation().moveTo(target, 1.3);
				if (--attack > 0) return;
				move = angry && random.nextInt(3) == 0 ? "carrots" : random.nextBoolean() ? "charge" : "stomp";
				attack = 0;
				aim = target.position();
				rammed.clear();
				pig.getNavigation().stop();
				sound(level, pig.position(), named("entity.pig.death"), 2, 0.5F);
				return;
			}
			attack++;
			switch (move) {
				case "charge" -> {
					Vec3 way = aim.subtract(pig.position()).multiply(1, 0, 1);
					if (attack < 18) {
						// Scrapes with the hooves first.
						particles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, pig.position(), 2, 0.4, 0.02);
						aim = target.position();
						pig.getLookControl().setLookAt(target);
						return;
					}
					if (attack == 18) aim = pig.position().add(way.normalize().scale(way.length() + 5));
					Vec3 go = way.normalize().scale(0.75);
					pig.setDeltaMovement(go.x, pig.horizontalCollision ? 0.5 : pig.getDeltaMovement().y, go.z);
					pig.needsSync = true;
					particles(level, ParticleTypes.CLOUD, pig.position().add(0, 0.4, 0), 3, 0.5, 0.02);
					for (ServerPlayer p : players()) if (p.level() == level && pig.getBoundingBox().inflate(0.5).intersects(p.getBoundingBox()) && rammed.add(p.getUUID())) {
						launch(p, way.normalize().scale(1).add(0, 0.55, 0));
						softLanding(p, 60);
						hurtBy(p, p.damageSources().mobAttack(pig), (angry ? 7 : 5) * power);
						sound(p, SoundEvents.GOAT_RAM_IMPACT, 1.5F, 0.7F);
					}
					if (way.length() < 1.5 || attack > 45) rest(30);
				}
				case "stomp" -> {
					if (attack == 8) {
						pig.setDeltaMovement(aim.subtract(pig.position()).multiply(0.07, 0, 0.07).add(0, 1.05, 0));
						pig.needsSync = true;
						sound(level, pig.position(), SoundEvents.SLIME_JUMP, 2, 0.5F);
					}
					if (attack < 16 || !pig.onGround() && attack < 70) return;
					farParticles(level, ParticleTypes.EXPLOSION, pig.position(), 10, 2.5, 0);
					particles(level, dust(level.getBlockState(under(pig))), pig.position(), 120, 2.4, 0.3);
					sound(level, pig.position(), SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.8F);
					CompoundTag tag = at(pig.position());
					tag.putDouble("size", 6);
					showAll("wave", tag);
					for (ServerPlayer p : players()) {
						double distance = p.distanceTo(pig);
						// Whoever jumps in time gets away.
						if (p.level() != level || distance > 6 || !p.onGround()) continue;
						launch(p, p.position().subtract(pig.position()).multiply(1, 0, 1).normalize().scale(0.5).add(0, 0.7, 0));
						softLanding(p, 60);
						hurtBy(p, p.damageSources().mobAttack(pig), (6 - distance * 0.6) * power);
					}
					rest(35);
				}
				default -> {
					if (attack % 5 == 0) for (ServerPlayer p : players()) if (p.level() == level) {
						Vec3 above = p.position().add(random.nextGaussian() * 2.5, 9, random.nextGaussian() * 2.5);
						drop(level, above, new ItemStack(Items.CARROT));
						sound(level, above, SoundEvents.CROP_BREAK, 1, 0.7F);
						if (random.nextInt(4) == 0) hurtBy(p, p.damageSources().mobAttack(pig), 2 * power);
					}
					if (attack > 40) rest(35);
				}
			}
		}

		private void rest(int ticks) {
			move = "";
			attack = angry ? ticks / 2 : ticks;
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (victim != pig || dead) return;
			dead = true;
			Vec3 at = pig.position().add(0, 1, 0);
			ServerLevel level = player.level();
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 3, 1, 0);
			showAll("confetti", at(at));
			sound(level, at, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.5F, 1);
			for (int i = 0; i < 14; i++) drop(level, at, new ItemStack(Items.COOKED_PORKCHOP));
			for (int i = 0; i < 2; i++) drop(level, at, Gifts.roll(3, random));
			each(p -> {
				say(p, "won");
				reward(p, 2);
			});
			length = Math.min(length, time + 40);
		}

		@Override
		protected void stop() {
			if (bar != null) bar.removeAllPlayers();
			if (!dead) each(p -> say(p, "bored"));
		}
	}

	/** His name is Bernd. He only explodes for friends. */
	private static final class PetCreeper extends Run {
		private final Map<UUID, Creeper> pets = new HashMap<>();
		private final Map<UUID, Integer> fuse = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			ServerLevel level = p.level();
			Creeper pet = pets.get(p.getUUID());
			if (pet == null || !pet.isAlive() || pet.level() != level || pet.distanceTo(p) > 28) {
				if (!every(20)) return;
				if (pet != null) pet.discard();
				BlockPos place = spot(p, 2, 4);
				pet = spawn(EntityTypes.CREEPER, level, place == null ? p.position() : center(place), c -> {
					c.removeAllGoals(g -> true);
					c.setPermanentlyInvulnerable(true);
					c.setCustomName(Component.translatable("event.lockout.pet_creeper.name"));
					c.setCustomNameVisible(true);
				});
				if (pet == null) return;
				change(pet, Attributes.SCALE, 0.75);
				change(pet, Attributes.MOVEMENT_SPEED, 1.4);
				pets.put(p.getUUID(), pet);
				particles(level, ParticleTypes.HEART, pet.position().add(0, 1.6, 0), 6, 0.3, 0);
				return;
			}
			pet.setTarget(null);
			Creeper bernd = pet;
			int rest = number(p);
			if (rest > 0) number(p, rest - 1);
			gauge(p, 60 - number(p), 60);
			Mob enemy = number(p) > 0 ? null : monsters(level, p.position(), 13).stream().filter(m -> m != bernd && !(m instanceof Creeper c && pets.containsValue(c))).min(Comparator.comparingDouble(m -> m.distanceToSqr(bernd))).orElse(null);
			if (enemy == null) {
				fuse.remove(p.getUUID());
				pet.setSwellDir(-1);
				if (!every(8)) return;
				pet.getLookControl().setLookAt(p);
				if (pet.distanceTo(p) > 3.2) pet.getNavigation().moveTo(p, 1.3);
				else pet.getNavigation().stop();
				return;
			}
			if (every(5)) pet.getNavigation().moveTo(enemy, 1.6);
			if (pet.distanceTo(enemy) > 3) return;
			pet.setSwellDir(1);
			int lit = fuse.merge(p.getUUID(), 1, Integer::sum);
			if (lit == 1) sound(pet, SoundEvents.CREEPER_PRIMED, 1, 1.2F);
			if (lit < 22) return;
			fuse.remove(p.getUUID());
			pet.setSwellDir(-1);
			number(p, 60);
			Vec3 at = pet.position().add(0, 0.8, 0);
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
			showAll("confetti", at(at));
			sound(pet, SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 1.3F);
			for (Mob m : monsters(level, at, 5)) {
				if (m == pet || m instanceof Creeper c && pets.containsValue(c)) continue;
				m.setInvulnerableTime(0);
				m.hurtServer(level, p.damageSources().playerAttack(p), 14);
				push(m, m.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.5, 0));
			}
			pet.setDeltaMovement(0, 0.6, 0);
			say(p, "boom" + random.nextInt(3));
		}

		/** He likes that. */
		@Override
		protected void interact(ServerPlayer player, Entity entity, ItemStack used) {
			if (!(entity instanceof Creeper c) || !pets.containsValue(c)) return;
			particles(player.level(), ParticleTypes.HEART, c.position().add(0, 1.6, 0), 5, 0.4, 0);
			sound(c, named("entity.cat.purr"), 1, 0.7F);
			player.heal(1);
			say(player, "pet");
		}
	}

	/** What they always wanted to say. Some of them know where ores are. */
	private static final class TalkingMobs extends Run {
		/** Lines for everybody, and for each of those that have their own. */
		private static final int ANY = 46, OWN = 7;
		private static final List<String> KNOWN = List.of("cow", "pig", "chicken", "sheep", "villager", "zombie", "skeleton", "creeper", "spider", "enderman", "slime", "bat", "wolf", "cat", "horse", "squid", "witch", "iron_golem", "piglin", "bee");
		/** What everybody has already heard. The good ones get old quickly. */
		private final Set<String> told = new HashSet<>();
		private final Map<Mob, Integer> spoken = new HashMap<>();

		@Override
		protected void tick() {
			if (!every(24)) return;
			each(p -> {
				List<Mob> near = mobs(p.level(), p.position(), 15).stream().filter(m -> time - spoken.getOrDefault(m, -400) > 130 && p.hasLineOfSight(m)).toList();
				if (near.isEmpty()) return;
				Mob mob = near.stream().max(Comparator.comparingDouble(m -> p.getLookAngle().dot(m.position().subtract(p.position()).normalize()))).orElseThrow();
				spoken.put(mob, time);
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", mob.getId());
				BlockPos ore = random.nextInt(6) == 0 ? ore(p.level(), mob.blockPosition()) : null;
				String line;
				if (ore != null) {
					line = "ore";
					tag.putString("block", p.level().getBlockState(ore).getBlock().getDescriptionId());
					tag.putInt("depth", mob.blockPosition().getY() - ore.getY());
				} else {
					String kind = EntityType.getKey(mob.getType()).getPath();
					int tries = 0;
					do line = KNOWN.contains(kind) && random.nextInt(3) > 0 ? kind + random.nextInt(OWN) : "any" + random.nextInt(ANY); while (!told.add(line) && ++tries < 20);
				}
				tag.putString("line", line);
				tag.putString("name", p.getName().getString());
				showAll("bubble", tag);
				mob.getLookControl().setLookAt(p);
				sound(mob, SoundEvents.VILLAGER_AMBIENT, 0.5F, mob.getBbHeight() > 1.5 ? 0.7F : 1.6F);
			});
		}

		/** Something valuable straight below. */
		private static BlockPos ore(ServerLevel level, BlockPos from) {
			for (int down = 2; down < 40; down++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				BlockPos pos = from.offset(x, -down, z);
				BlockState state = level.getBlockState(pos);
				if (state.is(BlockTags.IRON_ORES) || state.is(BlockTags.GOLD_ORES) || state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)) return pos;
			}
			return null;
		}
	}

	/** One falls, two rise. The third generation finally gives up and pays. */
	private static final class Hydra extends Run {
		private final Map<UUID, Integer> generation = new HashMap<>();

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (!(victim instanceof Mob mob) || !(victim instanceof Enemy)) return;
			int age = generation.getOrDefault(mob.getUUID(), 0);
			ServerLevel level = (ServerLevel) mob.level();
			Vec3 at = mob.position();
			if (age >= 2) {
				count(player, 1);
				drop(level, at.add(0, 0.5, 0), Gifts.roll(random.nextInt(3) == 0 ? 2 : 1, random));
				sound(level, at, SoundEvents.NOTE_BLOCK_BELL.value(), 1, 1 + number(player) * 0.08F);
				return;
			}
			if (generation.size() > 28) return;
			sound(level, at, named("block.slime_block.break"), 1.5F, 0.7F + age * 0.3F);
			particles(level, ParticleTypes.ITEM_SLIME, at.add(0, 1, 0), 40, 0.4, 0.2);
			for (int side = -1; side <= 1; side += 2) {
				Entity made = spawn((EntityType<?>) mob.getType(), level, at.add(0, 0.3, 0), e -> {
				});
				if (!(made instanceof Mob child)) continue;
				generation.put(child.getUUID(), age + 1);
				change(child, Attributes.SCALE, age == 0 ? 0.65 : 0.4);
				change(child, Attributes.MAX_HEALTH, age == 0 ? 0.5 : 0.25);
				change(child, Attributes.ATTACK_DAMAGE, age == 0 ? 0.6 : 0.35);
				change(child, Attributes.MOVEMENT_SPEED, age == 0 ? 1.15 : 1.35);
				child.setHealth(child.getMaxHealth());
				child.setTarget(player);
				Vec3 way = Vec3.directionFromRotation(0, player.getYRot() + 90).scale(side * 0.35);
				push(child, way.add(0, 0.4, 0));
			}
		}
	}

	/** Made of paper, hangs on a rope that nobody holds, and is full. */
	private static final class Pinata extends Run {
		private Vec3 spot;
		private ServerLevel level;
		private int hits;
		private int need;
		/** Where it hangs, seen from its place of rest, and where it is going. */
		private Vec3 swing = Vec3.ZERO, speed = Vec3.ZERO;
		private double height = 2.1;

		@Override
		protected void warn(int left) {
			if (spot != null) return;
			ServerPlayer p = players().getFirst();
			BlockPos place = spot(p, 3, 5);
			spot = place == null ? center(p.blockPosition()) : center(place);
			level = p.level();
			need = 12 + players().size() * 4;
			data.put("pinata", at(spot));
			// From the side and a little from the front it looks best.
			data.putFloat("yaw", p.getYRot() + 120);
			data.putInt("need", need);
			match.markDirty();
		}

		/** A pendulum on a long rope. The client counts exactly the same way. */
		@Override
		protected void tick() {
			speed = speed.subtract(swing.scale(0.035)).scale(0.95);
			swing = swing.add(speed);
		}

		private Vec3 body() {
			return spot.add(swing.x, height + swing.lengthSqr() * 0.12, swing.z);
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (!swung(p) || p.level() != level || hits >= need) return;
			Vec3 to = body().subtract(p.getEyePosition());
			if (to.length() > 5 || to.normalize().dot(p.getLookAngle()) < 0.85) {
				if (to.length() < 7) sound(p, SoundEvents.PLAYER_ATTACK_NODAMAGE, 1, 1);
				return;
			}
			hits++;
			// Away from whoever has hit it, and never around in circles.
			Vec3 way = p.getLookAngle().multiply(1, 0, 1).normalize();
			speed = speed.scale(0.25).add(way.scale(0.2));
			data.putInt("hits", hits);
			match.markDirty();
			CompoundTag tag = at(body());
			tag.putDouble("sx", swing.x);
			tag.putDouble("sz", swing.z);
			tag.putDouble("vx", speed.x);
			tag.putDouble("vz", speed.z);
			showAll("whack", tag);
			for (String wool : List.of("red_wool", "yellow_wool", "lime_wool", "light_blue_wool", "magenta_wool")) particles(level, dust(state(wool)), body(), 5, 0.35, 0.05);
			each(o -> gauge(o, hits, need));
			sound(level, body(), named("block.wool.hit"), 2, 0.8F);
			sound(level, body(), SoundEvents.PLAYER_ATTACK_STRONG, 1, 1.3F);
			if (hits < need) {
				if (hits % 3 == 0) drop(level, body(), new ItemStack(choose(List.of(Items.COOKIE, Items.SWEET_BERRIES, Items.APPLE, Items.GOLD_NUGGET, Items.HONEY_BOTTLE))));
				return;
			}
			showAll("confetti", at(body()));
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, body(), 1, 0, 0);
			sound(level, body(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 2, 1);
			sound(level, body(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1.2F);
			for (int i = 0; i < 10 + players().size() * 2; i++) drop(level, body(), i % 4 == 0 ? Gifts.roll(i == 0 ? 3 : 2, random) : Gifts.roll(1, random));
			each(o -> mode.succeeded(o));
			length = Math.min(length, time + 40);
		}

		@Override
		protected void stop() {
			if (hits < need) each(this::failed);
		}
	}
}
