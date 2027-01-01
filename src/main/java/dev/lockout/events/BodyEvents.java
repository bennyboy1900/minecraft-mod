package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

/** Events that change the players themselves. */
final class BodyEvents {
	private BodyEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("body");
		g.add("tiny", "brown_mushroom", "mixed", 3, 50, 1.1, "size", s -> true, Tiny::new);
		g.add("giant", "red_mushroom", "good", 4, 40, 1.1, "size", s -> s.outside() && s.room(6) && s.grounded(), Giant::new);
		g.add("size_pulse", "pufferfish", "mixed", 3, 36, 0.8, "size", s -> s.room(3), SizePulse::new);
		g.add("mirror_controls", "recovery_compass", "bad", 5, 25, 1, "input", s -> !s.end(), Quiet::new);
		g.add("hiccups", "cookie", "bad", 2, 35, 1, "push", s -> s.grounded(), Hiccups::new);
		g.add("spider", "spider_eye", "good", 3, 50, 1, "climb", s -> true, Spider::new);
		g.add("frog", "slime_ball", "good", 3, 45, 1, "gravity sneak", s -> s.grounded(), Frog::new);
		g.add("ghost", "white_stained_glass", "good", 3, 30, 0.9, "body", s -> true, Ghost::new);
		g.add("phoenix", "blaze_powder", "good", 3, 45, 1, "body fire gravity", s -> s.room(4), Phoenix::new);
		g.add("long_arms", "bamboo", "good", 2, 45, 1, "reach", s -> true, LongArms::new);
		g.add("glass_bones", "bone", "mixed", 4, 35, 0.9, "health", s -> true, GlassBones::new);
		g.add("speed_boost", "leather_boots", "good", 2, 30, 0.9, "speed", s -> true, ClassicEvents.SpeedBoost::new);
		g.add("sonic", "diamond_boots", "mixed", 4, 20, 1, "speed push", s -> !s.end(), ClassicEvents.Sonic::new);
		g.add("super_jump", "piston", "good", 2, 40, 0.9, "gravity", s -> s.room(4), ClassicEvents.SuperJump::new);
		g.add("mystery_potion", "potion", "good", 2, 45, 0.9, "card", s -> true, ClassicEvents.MysteryPotion::new);
		g.add("sudden_hunger", "rotten_flesh", "bad", 2, 3, 0.8, "health", s -> s.players().stream().anyMatch(p -> p.getFoodData().getFoodLevel() > 8), ClassicEvents.SuddenHunger::new);
		g.add("levitation", "shulker_shell", "mixed", 3, 16, 0.9, "gravity", s -> s.room(6) && !s.end(), ClassicEvents.Float::new);
		g.add("frozen", "ice", "bad", 3, 8, 0.9, "blocks push", s -> s.grounded() && !s.end(), ClassicEvents.Frozen::new);
		return g.list;
	}

	private static final class Tiny extends Run {
		@Override
		protected void join(ServerPlayer player) {
			multiply(player, Attributes.SCALE, 0.12);
			multiply(player, Attributes.MOVEMENT_SPEED, 0.62);
			multiply(player, Attributes.JUMP_STRENGTH, 0.95);
			multiply(player, Attributes.STEP_HEIGHT, 0.35);
			multiply(player, Attributes.FALL_DAMAGE_MULTIPLIER, 0);
			add(player, Attributes.FALL_DAMAGE_MULTIPLIER, -1);
			particles(player.level(), ParticleTypes.WITCH, player.position().add(0, 1, 0), 40, 0.4, 0.1);
			sound(player, SoundEvents.PUFFER_FISH_BLOW_OUT, 1, 1.8F);
		}

		/** Hard to spot down there. */
		@Override
		protected double visibility(ServerPlayer player) {
			return 0.3;
		}

		@Override
		protected void stop() {
			each(p -> {
				particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 30, 0.5, 0.05);
				sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 1, 0.7F);
				BodyEvents.free(p);
			});
		}
	}

	/** Growing back inside a crack must not hurt: makes room by moving the player to the next free place. */
	static void free(ServerPlayer p) {
		AABB box = p.getDimensions(Pose.STANDING).makeBoundingBox(p.position()).deflate(0.05);
		if (p.level().noCollision(p, box)) return;
		for (int r = 1; r <= 6; r++) {
			for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-r, -r, -r), p.blockPosition().offset(r, r, r))) {
				if (!Run.standable(p.level(), pos)) continue;
				p.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				return;
			}
		}
		// Deep inside a mountain: up to where there is light, or at least to the next cave.
		for (BlockPos pos = p.blockPosition(); pos.getY() < p.level().getMaxY(); pos = pos.above()) if (Run.standable(p.level(), pos)) {
			p.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			return;
		}
	}

	/** Four blocks tall: walks over walls, tramples trees and shakes the ground. */
	private static final class Giant extends Run {
		/** How deep everybody has fallen since they last stood on something. */
		private final Map<UUID, Double> falls = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			multiply(player, Attributes.SCALE, 2.6);
			multiply(player, Attributes.STEP_HEIGHT, 3);
			multiply(player, Attributes.BLOCK_INTERACTION_RANGE, 2);
			multiply(player, Attributes.ENTITY_INTERACTION_RANGE, 2.2);
			multiply(player, Attributes.MOVEMENT_SPEED, 1.25);
			multiply(player, Attributes.JUMP_STRENGTH, 1.5);
			multiply(player, Attributes.SAFE_FALL_DISTANCE, 5);
			multiply(player, Attributes.ATTACK_DAMAGE, 2);
			add(player, Attributes.ATTACK_KNOCKBACK, 2);
			particles(player.level(), ParticleTypes.GUST_EMITTER_SMALL, player.position(), 1, 0, 0);
			sound(player, SoundEvents.RAVAGER_ROAR, 0.6F, 0.6F);
		}

		@Override
		protected void tick(ServerPlayer player) {
			ServerLevel level = player.level();
			if (every(3)) {
				for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(player.getBoundingBox().inflate(0.4).getMinPosition()).above(), BlockPos.containing(player.getBoundingBox().inflate(0.4).getMaxPosition()))) {
					if (level.getBlockState(pos).is(BlockTags.LEAVES)) level.destroyBlock(pos, random.nextInt(3) == 0, player);
				}
			}
			stomp(player, level);
			if (player.onGround() && player.getKnownMovement().horizontalDistanceSqr() > 0.01 && every(9)) {
				particles(level, dust(level.getBlockState(under(player))), player.position(), 24, 0.7, 0.1);
				sound(player, SoundEvents.IRON_GOLEM_STEP, 1.2F, 0.5F);
				for (Mob mob : monsters(level, player.position(), 3)) mob.hurtServer(level, level.damageSources().playerAttack(player), 4);
				match.online().stream().filter(o -> o.level() == level && o.distanceTo(player) < 20).forEach(o -> show(o, "step", new CompoundTag()));
			}
		}

		/** Whoever lands on a mob squashes it. The higher the jump, the flatter. */
		private void stomp(ServerPlayer player, ServerLevel level) {
			double fall = falls.getOrDefault(player.getUUID(), 0.0);
			if (!player.onGround()) {
				falls.put(player.getUUID(), Math.max(fall, player.fallDistance));
				return;
			}
			falls.remove(player.getUUID());
			if (fall < 0.6) return;
			List<Mob> below = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(0.7, 0, 0.7).expandTowards(0, -1, 0), m -> m.isAlive() && m.getY() < player.getY() + 1.5);
			if (below.isEmpty()) return;
			for (Mob mob : below) {
				mob.hurtServer(level, level.damageSources().playerAttack(player), (float) (8 + fall * 3));
				particles(level, ParticleTypes.CRIT, mob.position().add(0, mob.getBbHeight() * 0.6, 0), 14, 0.35, 0.3);
				if (mob.isAlive()) push(mob, mob.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.25, 0));
				else {
					CompoundTag tag = new CompoundTag();
					tag.putInt("entity", mob.getId());
					showAll("flat", tag);
				}
			}
			sound(player, SoundEvents.MACE_SMASH_GROUND, 1, 0.7F);
			particles(level, dust(level.getBlockState(under(player))), player.position(), 40, 1, 0.15);
			match.online().stream().filter(o -> o.level() == level && o.distanceTo(player) < 20).forEach(o -> show(o, "step", new CompoundTag()));
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 60));
		}
	}

	private static final class SizePulse extends Run {
		@Override
		protected void tick() {
			if (!every(2)) return;
			double wave = Math.sin(time / 28.0);
			double factor = wave > 0 ? 1 + wave * 0.7 : 1 + wave * 0.78;
			each(p -> {
				if (factor > 1 && !p.level().noCollision(p, p.getDimensions(Pose.STANDING).makeBoundingBox(p.position()).setMaxY(p.getY() + 1.8 * factor + 0.1).deflate(0.1, 0, 0.1).move(0, 0.05, 0))) return;
				multiply(p, Attributes.SCALE, factor);
				multiply(p, Attributes.MOVEMENT_SPEED, 0.7 + factor * 0.35);
				multiply(p, Attributes.JUMP_STRENGTH, 0.85 + factor * 0.2);
			});
			if (time % 88 == 0) each(p -> sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 0.8F, 1));
			if (time % 88 == 44) each(p -> sound(p, SoundEvents.PUFFER_FISH_BLOW_OUT, 0.8F, 1));
		}

		@Override
		protected void stop() {
			each(BodyEvents::free);
		}
	}

	private static final class Hiccups extends Run {
		private int next = 20;

		@Override
		protected void tick() {
			if (time < next) return;
			next = time + 30 + random.nextInt(60);
			each(p -> {
				if (!p.onGround() && !p.isInWater()) return;
				push(p, new Vec3(random.nextGaussian() * 0.12, 0.5 + random.nextDouble() * 0.25, random.nextGaussian() * 0.12));
				sound(p, SoundEvents.PLAYER_BURP, 1, 1.5F + random.nextFloat() * 0.4F);
				particles(p.level(), ParticleTypes.BUBBLE_POP, p.getEyePosition().add(p.getLookAngle().scale(0.5)), 6, 0.1, 0.02);
				show(p, "hic", new CompoundTag());
				// Once in a while something comes up.
				if (random.nextInt(5) == 0) drop(p.level(), p.getEyePosition(), Gifts.roll(1, random));
			});
		}
	}

	/** Climbing itself happens on the client, which owns the movement. */
	private static final class Spider extends Run {
		@Override
		protected void join(ServerPlayer player) {
			multiply(player, Attributes.SCALE, 0.7);
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, length + 20, 0, false, false));
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (player.horizontalCollision) player.fallDistance = 0;
			softLanding(player, 20);
		}

		@Override
		protected void hurt(ServerPlayer player, DamageSource source, float amount) {
			if (source.getEntity() instanceof LivingEntity attacker) attacker.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0));
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 100));
		}
	}

	/** Sneaking charges a giant leap. */
	private static final class Frog extends Run {
		@Override
		protected void join(ServerPlayer player) {
			add(player, Attributes.FALL_DAMAGE_MULTIPLIER, -0.9);
			sound(player, SoundEvents.FROG_AMBIENT, 1, 0.8F);
		}

		@Override
		protected void tick(ServerPlayer player) {
			int charge = number(player);
			if (player.isShiftKeyDown() && player.onGround()) {
				number(player, Math.min(20, charge + 1));
				gauge(player, number(player), 20);
				if (charge == 19) sound(player, SoundEvents.FROG_LONG_JUMP, 0.6F, 1.6F);
				return;
			}
			if (charge >= 5 && player.onGround()) {
				Vec3 look = player.getLookAngle();
				double force = 0.6 + charge * 0.075;
				launch(player, new Vec3(look.x * force, 0.35 + charge * 0.03 + Math.max(0, look.y) * force * 0.7, look.z * force));
				softLanding(player, 100);
				sound(player, SoundEvents.FROG_LONG_JUMP, 1, 0.9F);
				particles(player.level(), ParticleTypes.ITEM_SLIME, player.position(), 20, 0.4, 0.1);
			}
			if (charge != 0) {
				number(player, 0);
				gauge(player, 0, 20);
			}
			if (every(10)) {
				// The tongue: small things and careless insects within reach are pulled in.
				player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(7)).forEach(i -> push(i, player.getEyePosition().subtract(i.position()).normalize().scale(0.5)));
			}
		}
	}

	/** Nobody sees you, nothing hits you, but your own hands are just as powerless. */
	private static final class Ghost extends Run {
		@Override
		protected void join(ServerPlayer player) {
			player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, length, 0, false, false));
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, length + 20, 0, false, false));
			multiply(player, Attributes.GRAVITY, 0.4);
			multiply(player, Attributes.MOVEMENT_SPEED, 1.4);
			multiply(player, Attributes.STEP_HEIGHT, 2.5);
			sound(player, SoundEvents.SOUL_ESCAPE.value(), 1.5F, 0.8F);
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.getEntity() != null || source.getDirectEntity() != null ? 0 : amount;
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			return 0;
		}

		@Override
		protected double visibility(ServerPlayer player) {
			return 0;
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (every(10)) monsters(player.level(), player.position(), 24).forEach(m -> {
				if (m.getTarget() == player) m.setTarget(null);
			});
			if (every(4)) particles(player.level(), ParticleTypes.SOUL, player.position().add(0, 0.8, 0), 1, 0.3, 0.01);
		}

		@Override
		protected void stop() {
			each(p -> {
				p.removeEffect(MobEffects.INVISIBILITY);
				softLanding(p, 60);
			});
		}
	}

	/** Wings of fire: every jump in the air is a beat, holding jump glides. Monsters below catch fire, and a deadly hit is only a new beginning. */
	private static final class Phoenix extends Run {
		private static final int BEATS = 6;
		private final Set<UUID> risen = new HashSet<>();

		@Override
		protected void join(ServerPlayer player) {
			player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, left() + 60, 0, false, false));
			add(player, Attributes.FALL_DAMAGE_MULTIPLIER, -1);
			number(player, BEATS);
			gauge(player, BEATS, BEATS);
			sound(player, SoundEvents.BLAZE_SHOOT.value(), 1, 0.6F);
			particles(player.level(), ParticleTypes.FLAME, player.position().add(0, 1, 0), 60, 0.3, 0.15);
		}

		@Override
		protected void action(ServerPlayer player, String what, int value) {
			if (!what.equals("flap") || number(player) <= 0) return;
			gauge(player, count(player, -1), BEATS);
			player.fallDistance = 0;
			sound(player, SoundEvents.ENDER_DRAGON_FLAP, 0.5F, 1.5F);
			particles(player.level(), ParticleTypes.FLAME, player.position(), 14, 0.5, 0.04);
			for (Mob mob : monsters(player.level(), player.position().add(0, -4, 0), 6)) {
				mob.igniteForSeconds(5);
				push(mob, mob.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(0.7).add(0, 0.25, 0));
			}
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			if (amount < player.getHealth() + player.getAbsorptionAmount() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !risen.add(player.getUUID())) return amount;
			player.setHealth(player.getMaxHealth());
			ServerLevel level = player.level();
			particles(level, ParticleTypes.FLAME, player.position().add(0, 1, 0), 220, 0.5, 0.35);
			particles(level, ParticleTypes.TOTEM_OF_UNDYING, player.position().add(0, 1, 0), 80, 0.5, 0.5);
			sound(player, SoundEvents.TOTEM_USE, 1, 0.8F);
			sound(player, SoundEvents.FIRECHARGE_USE, 1, 0.5F);
			for (Mob mob : monsters(level, player.position(), 7)) {
				mob.igniteForSeconds(8);
				push(mob, mob.position().subtract(player.position()).normalize().scale(1.3).add(0, 0.5, 0));
			}
			launch(player, new Vec3(0, 1.1, 0));
			number(player, BEATS);
			gauge(player, BEATS, BEATS);
			say(player, "risen");
			return 0;
		}

		@Override
		protected void tick(ServerPlayer player) {
			player.fallDistance = 0;
			if (player.onGround()) {
				if (number(player) < BEATS && every(6)) gauge(player, count(player, 1), BEATS);
				return;
			}
			if (every(3)) particles(player.level(), ParticleTypes.SMALL_FLAME, player.position().add(0, 0.4, 0), 2, 0.25, 0.01);
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 200));
		}
	}

	private static final class LongArms extends Run {
		@Override
		protected void join(ServerPlayer player) {
			add(player, Attributes.BLOCK_INTERACTION_RANGE, 14);
			add(player, Attributes.ENTITY_INTERACTION_RANGE, 14);
			sound(player, SoundEvents.LEAD_TIED, 1, 0.6F);
		}

		/** What is broken far away still comes home. */
		@Override
		protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
			if (player.blockPosition().closerThan(pos, 4)) return drops;
			particles(player.level(), ParticleTypes.POOF, Vec3.atCenterOf(pos), 6, 0.2, 0.02);
			drops.forEach(d -> Gifts.hand(player, d.copy()));
			return List.of();
		}
	}

	private static final class GlassBones extends Run {
		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			particles(player.level(), ParticleTypes.CRIT, victim.position().add(0, victim.getBbHeight() / 2, 0), 24, 0.3, 0.4);
			return amount * 4;
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			sound(player, named("block.glass.break"), 1, 0.8F);
			particles(player.level(), dust(Blocks.GLASS.defaultBlockState()), player.position().add(0, 1, 0), 30, 0.3, 0.1);
			return Math.min(amount * 2, Math.max(amount, player.getHealth() - 1));
		}
	}
}
