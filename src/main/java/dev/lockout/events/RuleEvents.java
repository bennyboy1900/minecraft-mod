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
import net.minecraft.world.entity.monster.Enemy;

/** Events that add a rule for a while. */
final class RuleEvents {
	private RuleEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("rules");
		g.add("jump_tax", "rabbit_foot", "bad", 4, 40, 1, "card", s -> true, JumpTax::new);
		g.add("keep_moving", "leather_boots", "bad", 5, 32, 1, "card", s -> s.grounded(), KeepMoving::new);
		g.add("karma", "totem_of_undying", "mixed", 3, 45, 1, "health", s -> true, Karma::new);
		g.add("only_forward", "spectral_arrow", "bad", 5, 30, 1, "input", s -> !s.end(), Quiet::new);
		g.add("vampire", "red_dye", "mixed", 5, 45, 0.9, "health", s -> true, Vampire::new);
		g.add("cursed_slot", "wither_rose", "bad", 3, 40, 1, "hotbar", s -> true, CursedSlot::new);
		g.add("opposite_day", "repeating_command_block", "mixed", 3, 40, 1, "health", s -> true, OppositeDay::new);
		return g.list;
	}

	/** Every jump costs experience, and without experience half a heart. */
	private static final class JumpTax extends Run {
		@Override
		protected void stat(ServerPlayer player, Stat<?> stat, int amount) {
			if (stat != Stats.CUSTOM.get(Stats.JUMP)) return;
			int bill = 1 + count(player, 1) / 4;
			sound(player, named("block.chain.hit"), 1, 1.6F);
			particles(player.level(), ParticleTypes.WAX_OFF, player.position(), 6, 0.3, 0.1);
			boolean blood = player.experienceLevel < 1 && player.totalExperience < bill * 3;
			CompoundTag tag = new CompoundTag();
			tag.putInt("amount", blood ? 1 : bill * 3);
			tag.putBoolean("blood", blood);
			show(player, "toll", tag);
			if (blood) punish(player, 1, 0.5);
			else player.giveExperiencePoints(-bill * 3);
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
			});
		}
	}

	/** Standing still heats up. Running builds a small reward. */
	private static final class KeepMoving extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			boolean moving = player.getKnownMovement().horizontalDistanceSqr() > 0.004;
			number(player, Math.clamp(number(player) + (moving ? -4 : 2), 0, 100));
			if (every(2)) gauge(player, number(player), 100);
			int heat = number(player);
			if (heat > 50 && every(5)) particles(player.level(), ParticleTypes.SMOKE, player.position().add(0, 0.2, 0), 4, 0.3, 0.02);
			if (heat == 60 && !moving) sound(player, SoundEvents.TNT_PRIMED, 0.7F, 1.4F);
			if (heat < 100) return;
			particles(player.level(), ParticleTypes.EXPLOSION, player.position(), 2, 0.3, 0);
			particles(player.level(), ParticleTypes.FLAME, player.position(), 30, 0.4, 0.1);
			sound(player, SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 1.4F);
			punish(player, 3, 0.6);
			launch(player, player.getLookAngle().multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.6, 0));
			softLanding(player, 60);
			number(player, 20);
			failed.add(player.getUUID());
		}

		private final Set<UUID> failed = new HashSet<>();

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (!failed.contains(p.getUUID())) reward(p, 1);
			});
		}
	}

	/** Blows against the peaceful come back, monsters slain and kindness heal. */
	private static final class Karma extends Run {
		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (victim instanceof Enemy) return amount * 1.5F;
			hurtBy(player, player.damageSources().thorns(victim), Math.min(amount, 6));
			particles(player.level(), ParticleTypes.ANGRY_VILLAGER, player.position().add(0, 2, 0), 5, 0.3, 0);
			sound(player, SoundEvents.VILLAGER_NO, 1, 0.8F);
			return 0;
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (!(victim instanceof Enemy)) return;
			player.heal(6);
			good(player);
		}

		@Override
		protected void interact(ServerPlayer player, Entity entity, ItemStack used) {
			if (!(entity instanceof net.minecraft.world.entity.animal.Animal) || used.isEmpty() || count(player, 1) > 4) return;
			player.heal(2);
			Gifts.hand(player, Gifts.roll(1, random));
			good(player);
		}

		private void good(ServerPlayer player) {
			particles(player.level(), ParticleTypes.HEART, player.position().add(0, 2, 0), 6, 0.4, 0);
			sound(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1.4F);
		}
	}

	/** The sun burns, but every bite gives life. */
	private static final class Vampire extends Run {
		@Override
		protected void join(ServerPlayer player) {
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, length + 20, 0, false, false));
			multiply(player, Attributes.MOVEMENT_SPEED, 1.25);
			multiply(player, Attributes.JUMP_STRENGTH, 1.2);
			sound(player, SoundEvents.BAT_TAKEOFF, 1, 0.7F);
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			player.heal(Math.min(6, amount * 0.6F));
			Vec3 from = victim.position().add(0, victim.getBbHeight() * 0.7, 0);
			for (double d = 0; d < 1; d += 0.12) particles(player.level(), new DustParticleOptions(0xC01020, 1), from.lerp(player.position().add(0, 1.2, 0), d), 2, 0.04, 0);
			sound(player, SoundEvents.HONEY_DRINK.value(), 0.7F, 0.6F);
			return amount;
		}

		@Override
		protected float healing(ServerPlayer player, float amount) {
			return 0;
		}

		@Override
		protected void tick(ServerPlayer player) {
			ServerLevel level = player.level();
			boolean sun = level.dimension() == net.minecraft.world.level.Level.OVERWORLD && level.isBrightOutside() && level.canSeeSky(player.blockPosition().above()) && !level.isRaining();
			number(player, sun ? number(player) + 1 : 0);
			if (sun && every(6)) particles(level, ParticleTypes.SMOKE, player.position().add(0, 1.4, 0), 5, 0.25, 0.02);
			if (number(player) < 60 || number(player) % 40 != 0) return;
			if (!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return;
			punish(player, 2, 0.35);
			sound(player, SoundEvents.FIRE_EXTINGUISH, 0.6F, 1.4F);
		}

		@Override
		protected void stop() {
			each(p -> p.removeEffect(MobEffects.NIGHT_VISION));
		}
	}

	/** One slot bites. After a while the curse moves on. */
	private static final class CursedSlot extends Run {
		private int slot = -1;

		@Override
		protected void tick() {
			if (!every(160)) return;
			int before = slot;
			do slot = random.nextInt(9); while (slot == before);
			data.putInt("slot", slot);
			match.markDirty();
			each(p -> sound(p, SoundEvents.SOUL_ESCAPE.value(), 2, 0.7F));
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (time % 160 < 40 || player.getInventory().getSelectedSlot() != slot || time % 10 != 0) return;
			punish(player, 1.5, 0.5);
			particles(player.level(), ParticleTypes.SCULK_SOUL, player.position().add(0, 1, 0), 10, 0.3, 0.04);
			sound(player, SoundEvents.WITHER_HURT, 0.4F, 1.5F);
			int next = (slot + 1 + random.nextInt(8)) % 9;
			player.getInventory().setSelectedSlot(next);
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(next));
		}
	}

	/** What hurts heals. What heals hurts. */
	private static final class OppositeDay extends Run {
		private boolean busy;

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			if (busy || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
			player.heal(Math.min(4, amount));
			// It fills one up as well. Saturation never goes above the food, so both rise.
			player.getFoodData().eat(1, 1);
			particles(player.level(), ParticleTypes.HEART, player.position().add(0, 2, 0), 4, 0.4, 0);
			sound(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F, 1.2F);
			return 0;
		}

		@Override
		protected void eat(ServerPlayer player, ItemStack food) {
			busy = true;
			hurtBy(player, player.damageSources().magic(), 3 * power);
			busy = false;
		}

		@Override
		protected float healing(ServerPlayer player, float amount) {
			return 0;
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (victim instanceof Enemy) return amount;
			victim.heal(amount);
			particles(player.level(), ParticleTypes.HEART, victim.position().add(0, victim.getBbHeight(), 0), 4, 0.3, 0);
			return 0;
		}
	}
}
