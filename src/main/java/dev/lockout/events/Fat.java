package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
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

	static final class Everybody extends Run {
		private final Set<UUID> known = new HashSet<>();
		private final Map<UUID, Double> fall = new HashMap<>();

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
			double before = fall.getOrDefault(p.getUUID(), 0.0);
			fall.put(p.getUUID(), p.fallDistance);
			if (p.onGround() && before > 1.1) {
				sound(p, SoundEvents.MACE_SMASH_GROUND, 0.6F, 0.7F);
				particles(level, dust(level.getBlockState(under(p))), p.position(), 40, 0.8, 0.1);
			}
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
