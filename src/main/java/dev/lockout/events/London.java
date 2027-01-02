package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** London, UK. Every zombie carries a knife and every skeleton a Glock, and a few of them already stand around you. */
public final class London extends Run {
	public static final Set<EntityType<?>> KNIVES = Set.of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.DROWNED, EntityTypes.ZOMBIE_VILLAGER, EntityTypes.FROSTBITE);
	public static final Set<EntityType<?>> GUNS = Set.of(EntityTypes.SKELETON, EntityTypes.STRAY, EntityTypes.BOGGED, EntityTypes.PARCHED);
	/** Ticks of one stab: when the blade arrives, and when the arm is back. The client moves the arm to the same numbers. */
	public static final int THRUST = 7, STAB = 22;
	public static final int RELOAD = 46;
	private static final ResourceKey<DamageType> STABBED = ResourceKey.create(Registries.DAMAGE_TYPE, Lockout.id("stabbed")), SHOT = ResourceKey.create(Registries.DAMAGE_TYPE, Lockout.id("shot"));
	private static final double DROP = 0.3, REACH = 1.9;
	/** The bells of Big Ben. */
	private static final float[] CHIME = {0.945F, 0.842F, 0.75F, 0.56F};

	private final Map<Mob, Goal> gang = new HashMap<>();
	private final Set<Mob> capped = new HashSet<>();
	/** Those who came with the event. */
	private final List<Mob> squad = new ArrayList<>();
	private boolean rain;

	/** Same answer on both sides. Puppets of other events keep their own look. */
	public static boolean member(Entity e) {
		return e instanceof Mob m && (KNIVES.contains(m.getType()) || GUNS.contains(m.getType())) && !m.isNoAi() && !m.getMainHandItem().is(Marks.SNIPER);
	}

	@Override
	protected void warn(int left) {
		if (left % 10 == 9 && left >= 69 && left <= 99) each(p -> sound(p, SoundEvents.BELL_BLOCK, 1.2F, CHIME[(99 - left) / 10]));
		if (left == 50) pour();
	}

	private void pour() {
		if (rain || match.server.overworld().isRaining()) return;
		rain = true;
		match.server.setWeatherParameters(0, 20 * 120, true, false);
	}

	@Override
	protected void start() {
		pour();
		each(p -> {
			sound(p, SoundEvents.BELL_BLOCK, 1.6F, 0.5F);
			arrive(p);
		});
	}

	/** One or two with a knife close by, one or two with a gun a bit further away. */
	private void arrive(ServerPlayer p) {
		if (p.level().getDifficulty() == Difficulty.PEACEFUL || p.level().dimension() == Lockout.STAGE) return;
		int knives = 1 + random.nextInt(2), guns = 1 + random.nextInt(2);
		for (int i = 0; i < knives + guns; i++) {
			boolean knife = i < knives;
			BlockPos at = knife ? spot(p, 5, 9) : spot(p, 8, 13);
			if (at == null) at = spot(p, 2, 6);
			if (at == null) continue;
			Mob mob = knife ? spawn(EntityTypes.ZOMBIE, p.level(), center(at), m -> m.setBaby(false))
					: spawn(EntityTypes.SKELETON, p.level(), center(at), m -> m.setDropChance(EquipmentSlot.MAINHAND, 0));
			if (mob == null) continue;
			mob.setTarget(p);
			squad.add(mob);
			recruit(mob);
			particles(p.level(), ParticleTypes.LARGE_SMOKE, center(at).add(0, 1, 0), 16, 0.35, 0.02);
		}
	}

	private void recruit(Mob m) {
		if (gang.containsKey(m)) return;
		Goal goal = KNIVES.contains(m.getType()) ? new Stab(m) : new Shoot(m);
		m.goalSelector.addGoal(0, goal);
		gang.put(m, goal);
		// The cap keeps the sun away.
		if (m.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
			boolean silent = m.isSilent();
			m.setSilent(true);
			m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
			m.setSilent(silent);
			m.setDropChance(EquipmentSlot.HEAD, 0);
			capped.add(m);
		}
	}

	@Override
	protected void tick() {
		if (every(4)) {
			gang.keySet().removeIf(Entity::isRemoved);
			capped.removeIf(Entity::isRemoved);
			squad.removeIf(m -> !m.isAlive());
			each(p -> {
				for (Mob m : mobs(p.level(), p.position(), 64)) if (member(m)) recruit(m);
			});
		}
		if (every(20)) for (Mob m : squad) if (m.getTarget() == null || !m.getTarget().isAlive()) {
			ServerPlayer next = players().stream().filter(p -> p.level() == m.level() && !p.isCreative() && !p.isSpectator() && p.distanceToSqr(m) < 48 * 48).min(java.util.Comparator.comparingDouble(m::distanceToSqr)).orElse(null);
			if (next != null) m.setTarget(next);
		}
		// Whoever has dealt with all of them gets new company after a while.
		if (every(300) && left() > 200) each(p -> {
			if (squad.stream().noneMatch(m -> m.level() == p.level() && m.distanceToSqr(p) < 48 * 48)) arrive(p);
		});
		if (left() == 120) showAll("london_siren", new CompoundTag());
	}

	@Override
	protected void fallen(LivingEntity victim) {
		if (!GUNS.contains(victim.getType()) || !member(victim) || !(victim.level() instanceof ServerLevel level) || random.nextDouble() >= DROP) return;
		ItemEntity item = new ItemEntity(level, victim.getX(), victim.getY() + 0.8, victim.getZ(), new ItemStack(Marks.GLOCK));
		item.setDefaultPickUpDelay();
		// Nobody should walk past it in the grass.
		item.setGlowingTag(true);
		level.addFreshEntity(item);
	}

	private DamageSource source(ResourceKey<DamageType> type, Mob by) {
		return new DamageSource(match.server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), by);
	}

	private void wound(Mob by, LivingEntity victim, ResourceKey<DamageType> type, double amount) {
		if (victim instanceof ServerPlayer p) {
			if (match.isPlaying(p)) hurtBy(p, source(type, by), amount * Math.min(1.3, 0.4 + 0.6 * power));
		} else victim.hurtServer((ServerLevel) by.level(), source(type, by), (float) amount);
	}

	private void tell(String what, Mob m) {
		CompoundTag tag = at(m.position());
		tag.putInt("entity", m.getId());
		for (ServerPlayer o : match.online()) if (o.level() == m.level() && o.distanceToSqr(m) < 64 * 64) show(o, what, tag.copy());
	}

	private static boolean fair(LivingEntity target) {
		return target != null && target.isAlive() && !(target instanceof Player p && (p.isCreative() || p.isSpectator()));
	}

	/** Takes the place of whatever the mob would do with its target. */
	private abstract static class Job extends Goal {
		final Mob mob;

		Job(Mob mob) {
			this.mob = mob;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return fair(mob.getTarget());
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			mob.setAggressive(true);
			mob.stopUsingItem();
		}

		@Override
		public void stop() {
			mob.setAggressive(false);
			mob.getNavigation().stop();
		}
	}

	/** Comes as close as it gets, and then the blade goes in from below. */
	private final class Stab extends Job {
		private int since = STAB, pause, path;

		Stab(Mob mob) {
			super(mob);
		}

		@Override
		public void tick() {
			LivingEntity prey = mob.getTarget();
			if (prey == null) return;
			mob.getLookControl().setLookAt(prey, 40, 40);
			double far = prey.position().subtract(mob.position()).horizontalDistance() - prey.getBbWidth() / 2, high = Math.abs(prey.getY() - mob.getY());
			if (far > 0.55) {
				if (--path <= 0) {
					path = 5;
					mob.getNavigation().moveTo(prey, 1.4);
				}
				// The last step, closer than the path finder would go.
				if (far < 1.6 && high < 1.2) mob.getMoveControl().setWantedPosition(prey.getX(), prey.getY(), prey.getZ(), 1.3);
			} else mob.getNavigation().stop();
			pause--;
			if (since < STAB) {
				if (++since == THRUST) {
					boolean in = far < REACH - 0.4 && high < 1.7 && mob.hasLineOfSight(prey);
					tell(in ? "london_in" : "london_miss", mob);
					if (in) {
						wound(mob, prey, STABBED, 7);
						prey.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 1, false, false));
						particles((ServerLevel) mob.level(), dust(net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState()), prey.position().add(0, prey.getBbHeight() * 0.5, 0), 14, 0.12, 0.05);
					}
				}
			} else if (pause <= 0 && far < 0.95 && high < 1.2 && mob.hasLineOfSight(prey)) {
				since = 0;
				pause = STAB + 12;
				tell("london_stab", mob);
			}
		}

		@Override
		public void stop() {
			super.stop();
			since = STAB;
		}
	}

	/** Keeps its distance, aims where somebody was a moment ago, and has to load after seven shots. */
	private final class Shoot extends Job {
		private final Deque<Vec3> seen = new ArrayDeque<>();
		private int rounds = Glock.ROUNDS, wait = 16, side = 1, path;

		Shoot(Mob mob) {
			super(mob);
		}

		@Override
		public void start() {
			super.start();
			seen.clear();
			wait = Math.max(wait, 16);
		}

		@Override
		public void tick() {
			LivingEntity prey = mob.getTarget();
			if (prey == null) return;
			seen.addLast(prey.position().add(0, prey.getBbHeight() * 0.6, 0));
			if (seen.size() > 3) seen.removeFirst();
			double far = mob.distanceTo(prey);
			boolean clear = mob.hasLineOfSight(prey);
			mob.getLookControl().setLookAt(prey, 40, 40);
			if (!clear || far > 13) {
				if (--path <= 0) {
					path = 8;
					mob.getNavigation().moveTo(prey, 1.1);
				}
			} else {
				mob.getNavigation().stop();
				if (random.nextInt(30) == 0) side = -side;
				mob.getMoveControl().strafe(far < 6 ? -0.6F : far > 10 ? 0.5F : 0, side * 0.45F);
				mob.setYRot(mob.getYHeadRot());
			}
			if (--wait > 0 || !clear || far > 24) return;
			if (rounds == 0) rounds = Glock.ROUNDS;
			shoot(prey);
			if (--rounds > 0) wait = 16 + random.nextInt(7);
			else {
				wait = RELOAD;
				tell("london_load", mob);
			}
		}

		private void shoot(LivingEntity prey) {
			Vec3 eye = mob.getEyePosition().add(0, -0.15, 0), way = seen.getFirst().subtract(eye).normalize();
			way = way.add(random.nextGaussian() * 0.03, random.nextGaussian() * 0.025, random.nextGaussian() * 0.03).normalize();
			// They know each other.
			Glock.Hit hit = Glock.fly(mob, eye, way, e -> e == prey || !member(e));
			if (hit.victim() instanceof LivingEntity victim) wound(mob, victim, SHOT, 3.5);
			Glock.tell(match, mob, eye.add(way.scale(0.9)).add(way.cross(new Vec3(0, 1, 0)).normalize().scale(0.3)), hit.end());
		}
	}

	@Override
	protected void stop() {
		gang.forEach((m, goal) -> {
			m.goalSelector.removeGoal(goal);
			if (owns(m) && m.isAlive() && m.level() instanceof ServerLevel level) particles(level, ParticleTypes.LARGE_SMOKE, m.position().add(0, 1, 0), 14, 0.3, 0.02);
		});
		for (Mob m : capped) if (m.getItemBySlot(EquipmentSlot.HEAD).is(Items.LEATHER_HELMET)) {
			m.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
			m.setDropChance(EquipmentSlot.HEAD, 0.085F);
		}
		gang.clear();
		if (rain) match.server.setWeatherParameters(20 * 600, 0, false, false);
	}
}
