package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Farm animals hunt, monsters graze. Each has the voice of the other, and drops what the other would drop. */
public final class RoleSwap extends Run {
	/** What a creature drops at the moment instead of its own things. */
	private static final Map<UUID, ResourceKey<LootTable>> LOOT = new ConcurrentHashMap<>();
	private static final int WIDE = 40;

	/** How an animal attacks. The bull gives a long warning, the ram a short one. */
	private enum Kind {
		COW(EntityTypes.COW, EntityTypes.ENDERMAN, "enderman", 1.45, 4.5, 13, 26, 0.62, 26, 8),
		SHEEP(EntityTypes.SHEEP, EntityTypes.SKELETON, "skeleton", 1.3, 3, 8, 16, 0.55, 15, 5),
		PIG(EntityTypes.PIG, EntityTypes.CREEPER, "zombified_piglin", 1.35, 0, 0, 0, 0, 0, 0),
		CHICKEN(EntityTypes.CHICKEN, EntityTypes.SPIDER, "spider", 1.5, 0, 4.5, 7, 0, 16, 2.5F);

		final EntityType<? extends Mob> type;
		final EntityType<?> loot;
		final String voice;
		final double pace, near, far, speed;
		final int warning, run;
		final float hurt;

		Kind(EntityType<? extends Mob> type, EntityType<?> loot, String voice, double pace, double near, double far, int warning, double speed, int run, float hurt) {
			this.type = type;
			this.loot = loot;
			this.voice = voice;
			this.pace = pace;
			this.near = near;
			this.far = far;
			this.warning = warning;
			this.speed = speed;
			this.run = run;
			this.hurt = hurt;
		}
	}

	private enum Act {
		HUNT, WARN, CHARGE, STUN, BUTT, FUSE
	}

	/** A creature without a will of its own, which gets it back afterwards. */
	private abstract class Role {
		final Mob mob;
		final String voice;
		private final Map<GoalSelector, List<WrappedGoal>> goals = new LinkedHashMap<>();
		private final boolean silent;
		/** Whether it has given up its whole will, or only its anger. */
		final boolean led;

		Role(Mob mob, String voice, EntityType<?> loot, boolean all) {
			this.mob = mob;
			this.voice = voice;
			led = all;
			silent = mob.isSilent();
			mob.setSilent(true);
			mob.setTarget(null);
			if (all) take(mob.getGoalSelector());
			take(mob.targetSelector);
			mob.getNavigation().stop();
			loot.getDefaultLootTable().ifPresent(key -> LOOT.put(mob.getUUID(), key));
		}

		private void take(GoalSelector from) {
			List<WrappedGoal> list = from.getAvailableGoals().stream().filter(g -> !(g.getGoal() instanceof FloatGoal)).toList();
			for (WrappedGoal g : list) from.removeGoal(g.getGoal());
			goals.put(from, list);
		}

		void restore() {
			LOOT.remove(mob.getUUID());
			if (mob.isRemoved() || mob.isDeadOrDying()) return;
			mob.setSilent(silent);
			mob.getNavigation().stop();
			goals.forEach((to, list) -> list.forEach(g -> to.addGoal(g.getPriority(), g.getGoal())));
		}

		boolean gone() {
			return mob.isRemoved() || mob.isDeadOrDying();
		}

		void speak(String what, float loud) {
			sound(mob, named("entity." + voice + "." + what), loud, 0.9F + random.nextFloat() * 0.2F);
		}

		void tell(String act, int ticks) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", mob.getId());
			tag.putString("act", act);
			tag.putInt("ticks", ticks);
			showAll("roles", tag);
		}

		void turn(Vec3 to, float most) {
			float yaw = (float) Math.toDegrees(Math.atan2(-(to.x - mob.getX()), to.z - mob.getZ()));
			yaw = Mth.approachDegrees(mob.getYRot(), yaw, most);
			mob.setYRot(yaw);
			mob.setYHeadRot(yaw);
			mob.setYBodyRot(yaw);
		}

		abstract void tick();
	}

	// ------------------------------------------------------------------ animals

	private final class Beast extends Role {
		final Kind kind;
		final Set<LivingEntity> met = new HashSet<>();
		Act act = Act.HUNT;
		int since = time, rest = time + 20;
		Vec3 way = Vec3.ZERO;

		Beast(Mob mob, Kind kind) {
			super(mob, kind.voice, kind.loot, true);
			this.kind = kind;
			change(mob, Attributes.STEP_HEIGHT, 1.8);
			change(mob, Attributes.FALL_DAMAGE_MULTIPLIER, 0.3);
		}

		void go(Act next, int ticks) {
			act = next;
			since = time;
			tell(next.name().toLowerCase(java.util.Locale.ROOT), ticks);
		}

		void calm(int pause) {
			go(Act.HUNT, 0);
			rest = time + pause;
		}

		@Override
		void tick() {
			ServerLevel level = (ServerLevel) mob.level();
			int age = time - since;
			ServerPlayer p = players().stream().filter(o -> o.level() == level && o.isAlive() && !o.isCreative() && !o.isSpectator() && o.distanceTo(mob) < WIDE)
					.min(Comparator.comparingDouble(o -> o.distanceToSqr(mob))).orElse(null);
			if (random.nextInt(130) == 0 && act == Act.HUNT) speak("ambient", 1);
			switch (act) {
				case HUNT -> {
					if (p == null) {
						mob.getNavigation().stop();
						return;
					}
					hunt(level, p);
				}
				case WARN -> warn(level, p, age);
				case CHARGE -> {
					if (kind == Kind.CHICKEN) leap(age);
					else charge(level, age);
				}
				case STUN -> {
					if (age % 14 == 0) sound(mob, SoundEvents.RAVAGER_STUNNED, 0.4F, 1.6F);
					if (age > 45) calm(15);
				}
				case BUTT -> {
					if (p != null) turn(p.position(), 25);
					if (age == 5 && p != null && mob.getBoundingBox().inflate(0.9, 0.4, 0.9).intersects(p.getBoundingBox())) {
						sound(mob, SoundEvents.GOAT_RAM_IMPACT, 0.7F, 1.4F);
						hurtBy(p, p.damageSources().mobAttack(mob), kind.hurt * 0.5);
					}
					if (age > 11) calm(8);
				}
				case FUSE -> fuse(level, p, age);
			}
		}

		private void hunt(ServerLevel level, ServerPlayer p) {
			double far = mob.distanceTo(p);
			// Not into the body of the player, that looks silly.
			if (far < 1.3) mob.getNavigation().stop();
			else if ((time + mob.getId()) % 8 == 0) mob.getNavigation().moveTo(p, kind.pace);
			mob.getLookControl().setLookAt(p, 30, 30);
			if (time < rest || !mob.hasLineOfSight(p)) return;
			boolean level0 = Math.abs(p.getY() - mob.getY()) < 2.2 && mob.onGround() && !mob.isInWater();
			if (kind == Kind.PIG) {
				if (far < 3) {
					go(Act.FUSE, 30);
					mob.getNavigation().stop();
					sound(mob, SoundEvents.CREEPER_PRIMED, 1, 0.75F);
				}
			} else if (kind != Kind.CHICKEN && far < 2.1 && Math.abs(p.getY() - mob.getY()) < 1.5) {
				mob.getNavigation().stop();
				go(Act.BUTT, 12);
			} else if (level0 && far > kind.near && far < kind.far) {
				mob.getNavigation().stop();
				go(Act.WARN, kind.warning);
				if (kind == Kind.COW) {
					sound(mob, SoundEvents.ENDERMAN_STARE, 0.5F, 1.1F);
					sound(mob, SoundEvents.HORSE_BREATHE, 1.2F, 0.7F);
				} else if (kind == Kind.SHEEP) sound(mob, SoundEvents.GOAT_PREPARE_RAM, 0.9F, 1);
				else speak("ambient", 0.8F);
			}
		}

		/** Head down, eyes on the target, and only at the end there is no going back. */
		private void warn(ServerLevel level, ServerPlayer p, int age) {
			if (p == null) {
				calm(20);
				return;
			}
			Vec3 to = p.position().subtract(mob.position()).multiply(1, 0, 1);
			if (age < kind.warning - 5) {
				turn(p.position(), 20);
				way = to.lengthSqr() < 0.01 ? mob.getForward() : to.normalize();
			}
			if (kind == Kind.COW && age % 9 == 6 && age < kind.warning - 3) {
				// The front hoof throws the ground back.
				Vec3 hoof = mob.position().add(way.scale(0.35)).add(way.yRot((float) Math.PI / 2).scale(-0.25));
				BlockState below = level.getBlockState(BlockPos.containing(hoof.add(0, -0.2, 0)));
				for (int i = 0; i < 9 && !below.isAir(); i++) level.sendParticles(dust(below), hoof.x, hoof.y + 0.08, hoof.z, 0, -way.x + random.nextGaussian() * 0.25, 0.7, -way.z + random.nextGaussian() * 0.25, 0.22);
				below.getSounds(level).breakSound().ifPresent(s -> sound(level, hoof, s, 0.7F, 0.8F));
			}
			if (kind == Kind.COW && age == 12) {
				Vec3 nose = mob.getEyePosition().add(way.scale(0.9)).add(0, -0.45, 0);
				for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 4; i++) {
					Vec3 out = way.yRot(side * 0.5F).add(0, -0.25, 0);
					level.sendParticles(ParticleTypes.WHITE_SMOKE, nose.x, nose.y, nose.z, 0, out.x, out.y, out.z, 0.05 + i * 0.03);
				}
			}
			// A ram takes a few steps back first.
			if (kind == Kind.SHEEP && age > 1 && age < 9) mob.setDeltaMovement(way.scale(-0.09).add(0, mob.getDeltaMovement().y, 0));
			if (age < kind.warning) return;
			met.clear();
			if (kind == Kind.CHICKEN) {
				Vec3 jump = p.getEyePosition().add(p.getDeltaMovement().multiply(4, 0, 4)).subtract(mob.position());
				mob.setDeltaMovement(jump.x * 0.13, 0.42 + Math.max(0, jump.y - 1) * 0.12, jump.z * 0.13);
				mob.needsSync = true;
				speak("ambient", 1);
			} else if (kind == Kind.COW) sound(mob, SoundEvents.ENDERMAN_SCREAM, 1, 1.1F);
			go(Act.CHARGE, kind.run);
		}

		private void charge(ServerLevel level, int age) {
			// Heavy: it takes a moment, and at the end it runs out.
			double speed = kind.speed * Math.min(1, 0.3 + age * 0.14) * Math.min(1, (kind.run + 5 - age) / 6.0);
			mob.setDeltaMovement(way.x * speed, mob.getDeltaMovement().y, way.z * speed);
			turn(mob.position().add(way.scale(5)), 40);
			mob.needsSync = true;
			if (age % 3 == 0 && mob.onGround()) {
				sound(mob, SoundEvents.HORSE_GALLOP, kind == Kind.COW ? 0.7F : 0.35F, kind == Kind.COW ? 0.75F : 1.3F);
				BlockState below = level.getBlockState(under(mob));
				if (!below.isAir()) particles(level, dust(below), mob.position().subtract(way.scale(0.4)).add(0, 0.1, 0), kind == Kind.COW ? 7 : 3, 0.2, 0.05);
			}
			AABB front = mob.getBoundingBox().move(way.scale(0.35)).inflate(0.12, 0, 0.12);
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, front, o -> o != mob && o.isAlive() && !o.isSpectator())) {
				if (beasts.containsKey(e.getUUID()) || !met.add(e)) continue;
				ram(level, e);
				if (e instanceof ServerPlayer) {
					calm(30);
					return;
				}
			}
			if (age > 3 && mob.horizontalCollision && level.getBlockStates(mob.getBoundingBox().move(way.scale(0.4)).deflate(0.1, 0, 0.1).setMinY(mob.getY() + 1.1)).anyMatch(s -> s.isSolid())) {
				sound(mob, SoundEvents.GOAT_RAM_IMPACT, 1.4F, 0.7F);
				particles(level, ParticleTypes.CRIT, mob.getEyePosition().add(way.scale(0.7)), 14, 0.25, 0.3);
				BlockState wall = level.getBlockState(BlockPos.containing(mob.getEyePosition().add(way.scale(1.1))));
				if (!wall.isAir()) particles(level, dust(wall), mob.getEyePosition().add(way.scale(0.7)), 16, 0.25, 0.1);
				mob.setDeltaMovement(way.x * -0.25, 0.2, way.z * -0.25);
				go(Act.STUN, 45);
				return;
			}
			if (age > kind.run) calm(25);
		}

		private void ram(ServerLevel level, LivingEntity e) {
			Vec3 throwing = way.scale(kind == Kind.COW ? 0.95 : 0.7).add(0, kind == Kind.COW ? 0.62 : 0.38, 0);
			sound(mob, SoundEvents.GOAT_RAM_IMPACT, 1.2F, kind == Kind.COW ? 0.75F : 1.1F);
			particles(level, ParticleTypes.CLOUD, e.position().add(0, 0.6, 0), 6, 0.2, 0.05);
			if (e instanceof ServerPlayer p) {
				if (p.isCreative()) return;
				if (p.isBlocking() && p.getLookAngle().multiply(1, 0, 1).dot(way) < -0.3) {
					// Straight into the shield. Hurts the one with the horns.
					sound(p, SoundEvents.SHIELD_BLOCK, 1, 0.8F);
					push(p, way.scale(0.4));
					mob.hurtServer(level, p.damageSources().playerAttack(p), 4);
					return;
				}
				hurtBy(p, p.damageSources().mobAttack(mob), kind.hurt);
				launch(p, throwing);
			} else {
				e.hurtServer(level, level.damageSources().mobAttack(mob), kind.hurt);
				e.setDeltaMovement(throwing);
				e.needsSync = true;
			}
		}

		private void leap(int age) {
			for (ServerPlayer p : players()) {
				if (p.level() != mob.level() || p.isCreative() || p.isSpectator() || !p.isAlive() || !mob.getBoundingBox().inflate(0.15).intersects(p.getBoundingBox())) continue;
				hurtBy(p, p.damageSources().mobAttack(mob), kind.hurt);
				particles(p.level(), dust(state("white_wool")), mob.position().add(0, 0.4, 0), 6, 0.2, 0.05);
				Vec3 off = mob.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.3);
				mob.setDeltaMovement(off.x, 0.3, off.z);
				mob.needsSync = true;
				calm(25);
				return;
			}
			if (age > 4 && mob.onGround() || age > 40) calm(20);
		}

		/** Like a creeper: keep your distance and it calms down again. */
		private void fuse(ServerLevel level, ServerPlayer p, int age) {
			if (p != null) turn(p.position(), 20);
			if (p == null || p.distanceTo(mob) > 7) {
				calm(20);
				return;
			}
			if (age < 30) return;
			mob.discard();
			particles(level, dust(state("pink_wool")), mob.position().add(0, 0.5, 0), 40, 0.4, 0.2);
			level.explode(mob, mob.getX(), mob.getY() + 0.4, mob.getZ(), power < 1 ? 1.6F : 2.4F, power < 1 ? net.minecraft.world.level.Level.ExplosionInteraction.NONE : net.minecraft.world.level.Level.ExplosionInteraction.MOB);
			drop(level, mob.position().add(0, 0.5, 0), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COOKED_PORKCHOP));
		}
	}

	// ------------------------------------------------------------------ monsters

	/** A little walk, a little grass, and off when something hurts. */
	private final class Grazer extends Role {
		int until = time + random.nextInt(50), flee, eats;

		Grazer(Mob mob, String voice, EntityType<?> loot) {
			super(mob, voice, loot, walks(mob));
			mob.setAggressive(false);
		}

		@Override
		void tick() {
			ServerLevel level = (ServerLevel) mob.level();
			mob.setTarget(null);
			// Piglins and the like decide with their memory.
			mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
			mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
			if (random.nextInt(170) == 0) speak("ambient", 1);
			if (!led) return;
			if (eats > 0) {
				eats--;
				if (eats % 9 == 4 && mob.onGround()) {
					BlockState below = level.getBlockState(under(mob));
					Vec3 mouth = mob.position().add(Vec3.directionFromRotation(0, mob.yBodyRot).scale(0.65)).add(0, 0.1, 0);
					if (!below.isAir()) particles(level, dust(below), mouth, 4, 0.1, 0.02);
					sound(level, mouth, SoundEvents.HORSE_EAT, 0.35F, 0.9F + random.nextFloat() * 0.3F);
				}
				return;
			}
			if (time < until && !mob.getNavigation().isDone()) return;
			if (time < flee) {
				step(level, 1.5, 6, 10);
				return;
			}
			if (time < until) return;
			until = time + 40 + random.nextInt(60);
			if (random.nextInt(5) < 3 && mob.onGround() && !mob.isInWater()) {
				mob.getNavigation().stop();
				eats = 50 + random.nextInt(30);
				tell("graze", eats);
			} else step(level, 0.7, 2, 7);
		}

		private void step(ServerLevel level, double pace, double min, double max) {
			BlockPos to = spot(level, mob.blockPosition(), min, max);
			if (to != null) mob.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, pace);
			until = time + 60;
		}

		void scare() {
			flee = time + 90;
			if (eats > 0) tell("none", 0);
			eats = 0;
			until = 0;
			if (led) {
				mob.getNavigation().stop();
				step((ServerLevel) mob.level(), 1.5, 6, 10);
			}
		}
	}

	private static boolean walks(Mob mob) {
		return mob instanceof PathfinderMob && !(mob instanceof Blaze || mob instanceof Vex || mob instanceof Guardian) && !mob.getGoalSelector().getAvailableGoals().isEmpty();
	}

	// ------------------------------------------------------------------ event

	private final Map<UUID, Beast> beasts = new LinkedHashMap<>();
	private final Map<UUID, Grazer> grazers = new LinkedHashMap<>();

	/** Called when somebody dies. */
	public static Optional<ResourceKey<LootTable>> loot(Mob mob, Optional<ResourceKey<LootTable>> original) {
		if (LOOT.isEmpty()) return original;
		ResourceKey<LootTable> other = LOOT.get(mob.getUUID());
		return other == null ? original : Optional.of(other);
	}

	private boolean free(Mob mob) {
		return !beasts.containsKey(mob.getUUID()) && !grazers.containsKey(mob.getUUID()) && (!mob.entityTags().contains(TAG) || owns(mob)) && !mob.isNoAi() && !mob.isPassenger();
	}

	private static Kind kind(Mob mob) {
		for (Kind k : Kind.values()) if (k.type == mob.getType()) return k;
		return null;
	}

	private void graze(Mob mob) {
		String name = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
		Kind like = name.contains("skeleton") || name.equals("stray") || name.equals("bogged") || name.equals("parched") ? Kind.SHEEP
				: name.contains("spider") || name.contains("silverfish") || name.contains("endermite") ? Kind.CHICKEN
				: name.contains("creeper") || name.contains("pig") || name.contains("hog") ? Kind.PIG : Kind.COW;
		grazers.put(mob.getUUID(), new Grazer(mob, like.name().toLowerCase(java.util.Locale.ROOT), like.type));
	}

	private boolean peaceful(ServerPlayer p) {
		return p.level().getDifficulty() == Difficulty.PEACEFUL || Rooms.inside(p.position()) && p.level().dimension() == Lockout.STAGE;
	}

	@Override
	protected void tick(ServerPlayer p) {
		ServerLevel level = p.level();
		if (time % 5 == 1) for (Mob mob : mobs(level, p.position(), 32)) {
			if (!free(mob)) continue;
			Kind kind = kind(mob);
			if (kind != null && !mob.isBaby() && !mob.hasCustomName() && !mob.isLeashed()) beasts.put(mob.getUUID(), new Beast(mob, kind));
			else if (mob instanceof Enemy && !(mob instanceof EnderDragon || mob instanceof WitherBoss || mob instanceof Warden)) graze(mob);
		}
		if (peaceful(p) || time % 110 != 8 || left() < 140) return;
		int there = (int) beasts.values().stream().filter(b -> b.mob.level() == level && b.mob.distanceTo(p) < WIDE).count();
		boolean first = time < 20;
		for (int i = 0; i < Math.min(first ? 4 : 2, (power > 1 ? 10 : power < 1 ? 5 : 7) - there); i++) {
			// Everybody gets to see the bull.
			Kind kind = first && i == 0 ? Kind.COW : choose(List.of(Kind.COW, Kind.COW, Kind.SHEEP, Kind.PIG, Kind.PIG, Kind.CHICKEN));
			BlockPos spot = spot(p, 9, 18);
			if (spot == null) continue;
			for (int n = kind == Kind.CHICKEN ? 3 : 1; n > 0; n--) {
				Mob mob = spawn(kind.type, level, center(spot).add(n * 0.2 - 0.2, 0, 0), m -> m.setBaby(false));
				if (mob != null) particles(level, ParticleTypes.POOF, mob.position().add(0, 0.7, 0), 14, 0.4, 0.03);
			}
		}
		// Nobody understands the joke without a grazing zombie.
		if (monsters(level, p.position(), 26).size() < 4) reinforce(p, first ? 4 : 1, 4, level.dimension() == net.minecraft.world.level.Level.NETHER ? List.of(EntityTypes.WITHER_SKELETON, EntityTypes.ZOMBIFIED_PIGLIN)
				: level.dimension() == net.minecraft.world.level.Level.END ? List.of(EntityTypes.ENDERMAN) : List.of(EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.CREEPER, EntityTypes.SPIDER));
	}

	@Override
	protected void tick() {
		for (var list : List.of(beasts, grazers)) for (Role role : new ArrayList<Role>(list.values())) {
			if (role.gone()) {
				// The dead still have to drop their things.
				if (role.mob.isRemoved()) {
					list.remove(role.mob.getUUID());
					LOOT.remove(role.mob.getUUID());
				}
			} else role.tick();
		}
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return source.getEntity() instanceof Mob mob && grazers.containsKey(mob.getUUID()) ? 0 : amount;
	}

	@Override
	protected void harmed(LivingEntity victim, DamageSource source, float taken) {
		Role role = role(victim);
		if (role == null) return;
		if (role instanceof Beast b && b.kind == Kind.PIG) sound(victim, SoundEvents.CREEPER_HURT, 1, 1);
		else role.speak("hurt", 1);
		if (role instanceof Grazer g) g.scare();
	}

	@Override
	protected void fallen(LivingEntity victim) {
		Role role = role(victim);
		if (role != null) role.speak("death", 1);
	}

	private Role role(LivingEntity e) {
		Role beast = beasts.get(e.getUUID());
		return beast != null ? beast : grazers.get(e.getUUID());
	}

	@Override
	protected void stop() {
		beasts.values().forEach(Role::restore);
		grazers.values().forEach(Role::restore);
		LOOT.clear();
	}
}
