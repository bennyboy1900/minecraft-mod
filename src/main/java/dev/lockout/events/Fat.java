package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everybody and everything is enormously fat: more health, slower, and twice the loot. What it looks like is up to the clients. */
public final class Fat {
	/** A player still fits through a door, everything else hardly does. */
	private static final float WIDTH = 1.5F;
	private static final double MOB_HEALTH = 2, PLAYER_HEALTH = 1.5, MOB_SPEED = 0.62, PLAYER_SPEED = 0.75, FLIGHT = 0.55;

	private static MinecraftServer server;
	private static boolean client;

	private Fat() {
	}

	/** The rooms of other events are built for people of the usual size. */
	public static boolean is(Entity entity) {
		Level level = entity.level();
		if (level == null || !(entity instanceof LivingEntity) || entity instanceof ArmorStand) return false;
		if (level.isClientSide() ? !client : server == null || level.getServer() != server) return false;
		return !level.dimension().identifier().getNamespace().equals(Lockout.MOD_ID);
	}

	/** How much wider than usual, 1 while nobody is fat. */
	static float width(Entity entity) {
		return is(entity) && !(entity instanceof EnderDragon) ? WIDTH : 1;
	}

	/** @return whether something changed, then everybody needs to be measured again */
	public static boolean client(boolean on) {
		boolean changed = client != on;
		client = on;
		return changed;
	}

	/** Whether this client thinks that everybody is fat. */
	public static boolean client() {
		return client;
	}

	private static boolean flies(Entity entity) {
		return entity instanceof Ghast || entity instanceof HappyGhast || entity instanceof Phantom || entity instanceof Vex || entity instanceof Blaze || entity instanceof Bat
				|| entity instanceof Bee || entity instanceof Allay || entity instanceof Parrot || entity instanceof WitherBoss || entity instanceof EnderDragon;
	}

	/** Most of what flies does not ask any attribute how fast it is, so its steps are cut short. */
	public static double flight(Entity entity) {
		return (client || server != null) && flies(entity) && !entity.onGround() && is(entity) ? FLIGHT : 1;
	}

	/** Twice the body, twice the loot. */
	public static void loot(LivingEntity victim, ServerLevel level, DamageSource source, boolean byPlayer) {
		if (server == null || victim instanceof Player || !is(victim)) return;
		victim.getLootTable().ifPresent((net.minecraft.resources.ResourceKey<LootTable> table) -> victim.dropFromLootTable(level, source, byPlayer, table));
	}

	/** Damage of a body that comes down on somebody: that of a mace, but from great heights it keeps growing just as fast. */
	static float weight(double height) {
		double bonus = height <= 3 ? 4 * height : 12 + 2 * (height - 3);
		return (float) (6 + bonus);
	}

	static final class Everybody extends Run {
		/** From here on a fall counts, a mere jump does not. Then heavier, and then like a meteor. */
		private static final double SMASH = 1.5, AGAIN = 2.5, HEAVY = 5, METEOR = 12;
		private final Set<UUID> known = new HashSet<>();
		private final Map<UUID, Double> fall = new HashMap<>();
		/** Where somebody was a tick ago, and until when the last smash keeps the next one away. */
		private final Map<UUID, Double> height = new HashMap<>();
		private final Map<UUID, Integer> smashed = new HashMap<>();
		/** Who was thrown back up and has not been on the ground since. Small hops do not count for them, otherwise one jump would hit forever. */
		private final Set<UUID> bouncing = new HashSet<>();

		@Override
		protected void start() {
			server = match.server;
			fatten();
		}

		/** Keeps the share of health, so that nobody seems hurt all of a sudden. */
		private static void rescale(LivingEntity e, Runnable change) {
			if (!e.isAlive()) return;
			float share = e.getHealth() / Math.max(1, e.getMaxHealth());
			change.run();
			e.setHealth(Math.max(1, share * e.getMaxHealth()));
		}

		private List<LivingEntity> everybody() {
			List<LivingEntity> list = new ArrayList<>();
			for (ServerLevel level : match.server.getAllLevels()) for (Entity e : level.getAllEntities()) if (e instanceof LivingEntity living && living.isAlive() && is(living)) list.add(living);
			return list;
		}

		private void fatten() {
			for (LivingEntity e : everybody()) {
				if (!(e instanceof EnderDragon) && e.getBbWidth() < e.getDimensions(e.getPose()).width() - 0.01F) e.refreshDimensions();
				if (e instanceof ServerPlayer || isChanged(e)) continue;
				rescale(e, () -> change(e, Attributes.MAX_HEALTH, MOB_HEALTH));
				if (!flies(e)) change(e, Attributes.MOVEMENT_SPEED, MOB_SPEED);
				if (known.add(e.getUUID()) && random.nextInt(4) == 0) sound(e, SoundEvents.PUFFER_FISH_BLOW_UP, 0.8F, 0.5F + random.nextFloat() * 0.3F);
			}
		}

		@Override
		protected void join(ServerPlayer p) {
			rescale(p, () -> multiply(p, Attributes.MAX_HEALTH, PLAYER_HEALTH));
			multiply(p, Attributes.MOVEMENT_SPEED, PLAYER_SPEED);
			if (known.add(p.getUUID())) sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 1, 0.6F);
		}

		@Override
		protected void tick() {
			// Whoever is new here, or came back from another world.
			if (every(10)) fatten();
		}

		@Override
		protected void tick(ServerPlayer p) {
			ServerLevel level = p.level();
			if (p.isSprinting() && every(5)) particles(level, ParticleTypes.SPLASH, p.getEyePosition(), 2, 0.3, 0.02);
			// Somebody that heavy is heard when landing.
			double before = fall.getOrDefault(p.getUUID(), 0.0), step = Math.clamp(height.getOrDefault(p.getUUID(), p.getY()) - p.getY(), 0, 4);
			height.put(p.getUUID(), p.getY());
			// A small hop ends softly on whoever it came from, and does not count on while sinking through them.
			if (rebounds(p) || bouncing.contains(p.getUUID()) && p.fallDistance > 0 && p.fallDistance <= AGAIN && below(p, step) != null) p.resetFallDistance();
			fall.put(p.getUUID(), p.fallDistance);
			if (canSmash(p, p.fallDistance) && !p.onGround()) {
				LivingEntity below = below(p, step);
				if (below != null) smash(p, below, p.fallDistance);
			} else if (p.onGround() && canSmash(p, before + step) && before > 1.1) land(p, before + step);
			else if (p.onGround() && before > 1.1 && !rebounds(p)) {
				sound(p, SoundEvents.MACE_SMASH_GROUND, 0.6F, 0.7F);
				particles(level, dust(level.getBlockState(under(p))), p.position(), 40, 0.8, 0.1);
			}
			if (p.onGround() && !rebounds(p)) bouncing.remove(p.getUUID());
			if ((time + p.getId() * 7) % 45 != 0) return;
			List<Mob> near = mobs(level, p.position(), 14);
			if (near.isEmpty()) return;
			Mob mob = choose(near);
			// Belches, wheezes and wobbles.
			switch (random.nextInt(3)) {
				case 0 -> sound(mob, SoundEvents.PLAYER_BURP, 0.9F, 0.45F + random.nextFloat() * 0.25F);
				case 1 -> sound(mob, SoundEvents.SLIME_SQUISH, 0.8F, 0.5F);
				default -> sound(mob, named("entity.panda.worried_ambient"), 1, 0.6F);
			}
			particles(level, ParticleTypes.FALLING_WATER, mob.position().add(0, mob.getBbHeight() * 0.8, 0), 10, mob.getBbWidth() * 0.35, 0);
		}

		/** The client still falls for a moment before it hears that it has bounced off. */
		private boolean rebounds(ServerPlayer p) {
			return smashed.getOrDefault(p.getUUID(), 0) > time;
		}

		private boolean canSmash(ServerPlayer p, double height) {
			return height > (bouncing.contains(p.getUUID()) ? AGAIN : SMASH) && !rebounds(p) && is(p) && p.isAlive() && !p.isSpectator() && !p.isFallFlying() && !p.getAbilities().flying && !p.isInWater() && !p.isPassenger();
		}

		private boolean canBeSmashed(ServerPlayer p, LivingEntity e) {
			return e != p && e.isAlive() && is(e) && !e.isSpectator() && !p.isAlliedTo(e) && !Friends.is(e) && !(e instanceof OwnableEntity pet && pet.getOwnerReference() != null)
					&& !(e instanceof Player other && other.isCreative() && other.getAbilities().flying);
		}

		/** Whoever is about to be hit by the feet, looking as far down as the next step of the fall goes. */
		private LivingEntity below(ServerPlayer p, double step) {
			AABB feet = p.getBoundingBox().inflate(0.15, 0, 0.15).expandTowards(0, -Math.max(0.3, step), 0);
			// The box of the dragon is mostly air.
			return p.level().getEntitiesOfClass(LivingEntity.class, feet, e -> !(e instanceof EnderDragon) && canBeSmashed(p, e) && p.hasLineOfSight(e)).stream()
					.min(Comparator.comparingDouble(e -> e.position().subtract(p.position()).horizontalDistanceSqr())).orElse(null);
		}

		/** Down on the ground. @return whether somebody was under the feet */
		private boolean land(ServerPlayer p, double height) {
			LivingEntity below = below(p, 0.3);
			smash(p, below, height);
			return below != null;
		}

		/**
		 * The whole weight comes down. Everything about it grows with the height: damage, shock wave, noise, and how high it throws the player back up.
		 *
		 * @param target who was hit, or null for the bare ground
		 */
		private void smash(ServerPlayer p, LivingEntity target, double height) {
			ServerLevel level = p.level();
			smashed.put(p.getUUID(), time + 8);
			fall.put(p.getUUID(), 0.0);
			Vec3 at = target == null ? p.position() : target.position();
			DamageSource source = p.damageSources().mace(p);
			float damage = weight(height);
			if (target != null) target.hurtServer(level, source, damage);

			double radius = Math.min(9, 3.5 + Math.max(0, height - HEAVY) * 0.25);
			for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, radius * 2, radius * 2, radius * 2), e -> e != target && canBeSmashed(p, e))) {
				Vec3 away = near.position().subtract(at);
				double share = 1 - away.length() / radius;
				if (share <= 0) continue;
				// Only monsters are hurt by the wave, the cows of the neighbour just fly.
				if (near instanceof Enemy) near.hurtServer(level, source, (float) (damage * 0.5 * share));
				double power = (0.3 + 0.7 * share) * (1 - near.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
				if (power > 0) push(near, away.multiply(1, 0, 1).normalize().scale(power * Math.min(2.2, 0.7 + height * 0.06)).add(0, power * Math.min(1.1, 0.45 + height * 0.03), 0));
			}

			if (target != null) {
				p.resetFallDistance();
				bouncing.add(p.getUUID());
				featherLanding(p, 45);
				// Back up to about a third of the height, so that it hits again more softly and then comes to rest.
				launch(p, p.getKnownMovement().multiply(0.5, 0, 0.5).add(0, Math.clamp(Math.sqrt(height * 0.06), 0.4, 1.4), 0));
			}
			BlockPos ground = target == null ? under(p) : target.getOnPos();
			level.levelEvent(LevelEvent.PARTICLES_SMASH_ATTACK, ground, (int) Math.min(2500, 300 + height * 110));
			sound(p, height > HEAVY ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND, (float) Math.min(3, 0.8 + height * 0.08), (float) Math.max(0.5, 1 - height * 0.02));
			if (height > HEAVY) {
				farParticles(level, dust(level.getBlockState(ground)), at.add(0, 0.3, 0), (int) Math.min(300, height * 14), radius * 0.35, 0.3);
				farParticles(level, ParticleTypes.EXPLOSION, at.add(0, 0.5, 0), (int) Math.min(12, height / 2), radius * 0.2, 0);
			}
			if (height > METEOR) {
				farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at.add(0, 0.5, 0), 1, 0, 0);
				sound(p, SoundEvents.GENERIC_EXPLODE, 2, 0.6F);
			}
			if (height > HEAVY) for (ServerPlayer o : players()) if (o.level() == level && o.distanceToSqr(at) < 20 * 20) show(o, height > METEOR ? "shake" : "rumble", new CompoundTag());
		}

		/** A click on the way down is a smash as well, a real mace does that on its own. */
		@Override
		protected void struck(ServerPlayer p, Entity hit) {
			Entity whole = hit instanceof EnderDragonPart part ? part.parentMob : hit;
			if (whole instanceof LivingEntity target && canSmash(p, p.fallDistance) && canBeSmashed(p, target) && !(p.getMainHandItem().getItem() instanceof MaceItem)) smash(p, target, p.fallDistance);
		}

		/** The ground is often reached between two ticks. Whoever lands on somebody soft is not hurt. */
		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			if (!source.is(DamageTypeTags.IS_FALL)) return amount;
			if (rebounds(p)) return p.fallDistance < 6 ? 0 : amount;
			return canSmash(p, p.fallDistance) && land(p, p.fallDistance) ? 0 : amount;
		}

		@Override
		protected void stop() {
			List<LivingEntity> all = everybody();
			server = null;
			for (LivingEntity e : all) {
				// The extra health is already gone by now, and with it the same share of what was left.
				if (e.isAlive() && known.contains(e.getUUID())) e.setHealth(Math.max(1, (float) (e.getHealth() / (e instanceof Player ? PLAYER_HEALTH : MOB_HEALTH))));
				if (!(e instanceof EnderDragon)) e.refreshDimensions();
			}
			for (ServerPlayer p : players()) sound(p, SoundEvents.PUFFER_FISH_BLOW_OUT, 1, 0.8F);
		}
	}
}
