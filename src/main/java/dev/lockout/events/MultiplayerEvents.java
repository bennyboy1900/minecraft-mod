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


/** Events that only make sense together. Nobody plays against each other for long. */
final class MultiplayerEvents {
	private MultiplayerEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("multiplayer");
		g.add("swap", "chorus_fruit", "mixed", 4, 33, 1, "place", s -> s.group() && s.sameLevel(), Swap::new);
		g.add("tether", "lead", "mixed", 4, 45, 1, "push", s -> s.close(40), Tether::new);
		g.add("hot_potato", "baked_potato", "mixed", 5, 36, 1, "card", s -> s.close(50), HotPotato::new);
		g.add("shared_health", "redstone_block", "mixed", 3, 50, 1, "health", Scene::group, SharedHealth::new);
		g.add("crown", "golden_helmet", "mixed", 4, 45, 1, "mobs", s -> s.group() && s.sameLevel(), Crown::new);
		g.add("together", "campfire", "mixed", 5, 40, 1, "health card", s -> s.close(80), Together::new);
		g.add("race", "white_banner", "good", 5, 45, 1, "place", s -> s.close(24) && s.outside(), Race::new);
		g.add("assemble", "bell", "good", 3, 34, 1, "place", s -> s.group() && s.sameLevel() && !s.close(6), Assemble::new);
		g.add("inventory_swap", "hopper_minecart", "mixed", 4, 3, 0.6, "hotbar card", Scene::group, ToolEvents.InventorySwap::new);
		g.add("body_swap", "carved_pumpkin", "bad", 8, 30, 1, "camera picture input hotbar push", s -> s.group() && s.sameLevel() && s.grounded() && !s.end(), () -> new Remote(Remote.Part.BODY));
		g.add("mouse_swap", "lever", "bad", 6, 28, 1, "input camera", s -> s.group() && !s.end(), () -> new Remote(Remote.Part.MOUSE));
		g.add("legs_swap", "leather_boots", "bad", 6, 35, 1.2, "input push", s -> s.group() && !s.end(), () -> new Remote(Remote.Part.LEGS));
		g.add("hotbar_control", "tripwire_hook", "bad", 6, 40, 1.2, "hotbar", Scene::group, () -> new Remote(Remote.Part.HOTBAR));
		g.add("split_or_steal", "gold_ingot", "mixed", 5, 90, 1.2, "hotbar card input camera", Scene::group, () -> new SplitOrSteal(false));
		g.add("split_or_steal_extreme", "gold_block", "bad", 6, 90, 0.5, "hotbar card input camera", Scene::group, () -> new SplitOrSteal(true));
		g.add("musical_chairs", "jukebox", "mixed", 6, 600, 1.1, "place input camera hotbar card", Scene::group, MusicalChairs::new);
		g.add("shared_damage", "bone_meal", "bad", 4, 45, 0.9, "health", Scene::group, GroupEvents.SharedDamage::new);
		g.add("player_magnet", "iron_ingot", "mixed", 4, 35, 1, "push", s -> s.close(80), () -> new GroupEvents.Poles(true));
		g.add("player_repulsion", "slime_ball", "mixed", 4, 35, 1, "push", s -> s.close(40) && !s.end(), () -> new GroupEvents.Poles(false));
		g.add("random_pov", "ender_eye", "bad", 5, 30, 1, "camera", s -> s.group() && s.sameLevel() && !s.end(), GroupEvents.Eyes::new);
		g.add("teleport_chaos", "ender_pearl", "mixed", 6, 3, 0.9, "place push", s -> s.overworld(), GroupEvents.TeleportChaos::new);
		return g.list;
	}

	private static final class Swap extends Run {
		@Override
		protected void tick() {
			int phase = time % 200;
			if (phase >= 140 && phase < 200 && phase % 20 == 0) each(p -> {
				sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1, 0.6F + (phase - 140) / 60F);
				particles(p.level(), ParticleTypes.PORTAL, p.position().add(0, 1, 0), 30, 0.4, 0.4);
			});
			if (phase != 199) return;
			List<ServerPlayer> all = new ArrayList<>(players());
			if (all.size() < 2) return;
			Collections.shuffle(all, new Random(random.nextLong()));
			record Place(ServerLevel level, Vec3 pos, float yaw, float pitch) {
			}
			List<Place> places = all.stream().map(p -> new Place(p.level(), p.position(), p.getYRot(), p.getXRot())).toList();
			for (int i = 0; i < all.size(); i++) {
				ServerPlayer p = all.get(i);
				Place to = places.get((i + 1) % all.size());
				p.stopRiding();
				p.teleportTo(to.level, to.pos.x, to.pos.y, to.pos.z, Set.of(), to.yaw, to.pitch, true);
				p.fallDistance = 0;
				p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 40, 3, false, false));
				softLanding(p, 60);
				sound(p, SoundEvents.PLAYER_TELEPORT, 1, 1);
				show(p, "blink", new CompoundTag());
			}
		}
	}

	/** One rope through the whole group. */
	private static final class Tether extends Run {
		private static final double ROPE = 7;

		@Override
		protected void tick() {
			List<ServerPlayer> all = players();
			for (int i = 0; i + 1 < all.size(); i++) {
				ServerPlayer a = all.get(i);
				ServerPlayer b = all.get(i + 1);
				if (a.level() != b.level()) continue;
				Vec3 way = b.position().subtract(a.position());
				double stretch = way.length() - ROPE;
				if (stretch <= 0) {
					if (every(20)) {
						a.addEffect(new MobEffectInstance(MobEffects.SPEED, 30, 0, false, false));
						b.addEffect(new MobEffectInstance(MobEffects.SPEED, 30, 0, false, false));
					}
					continue;
				}
				double force = Math.min(0.32, stretch * 0.035);
				push(a, way.normalize().scale(force));
				push(b, way.normalize().scale(-force));
				a.fallDistance = 0;
				b.fallDistance = 0;
				softLanding(a, 60);
				softLanding(b, 60);
				if (every(15)) sound(a, SoundEvents.LEAD_TIED, 1, 0.6F);
			}
		}
	}

	/** Touch somebody to get rid of it before the fuse is over. */
	private static final class HotPotato extends Run {
		private ServerPlayer holder;
		private int locked;
		private int fuse;

		@Override
		protected void start() {
			fuse = 200;
			hand(choose(players()));
		}

		private void hand(ServerPlayer to) {
			holder = to;
			locked = time + 25;
			data.putString("holder", to.getGameProfile().name());
			data.putInt("holderId", to.getId());
			match.markDirty();
			sound(to, SoundEvents.ITEM_PICKUP, 1, 0.5F);
			say(to, "yours");
		}

		@Override
		protected void tick() {
			if (holder == null || !holder.isAlive()) {
				hand(choose(players()));
				return;
			}
			fuse--;
			if (fuse % (fuse < 60 ? 5 : fuse < 120 ? 10 : 20) == 0) sound(holder, SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 1 + (200 - fuse) / 200F);
			particles(holder.level(), fuse < 60 ? ParticleTypes.LAVA : ParticleTypes.FLAME, holder.position().add(0, holder.getBbHeight() + 0.5, 0), 2, 0.1, 0.02);
			each(p -> gauge(p, fuse, 200));
			if (time > locked) {
				for (ServerPlayer p : players()) {
					if (p != holder && p.level() == holder.level() && p.distanceTo(holder) < 1.9) {
						hand(p);
						return;
					}
				}
			}
			if (fuse > 0) return;
			Vec3 at = holder.position().add(0, 1, 0);
			particles(holder.level(), ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
			sound(holder, SoundEvents.GENERIC_EXPLODE.value(), 1.5F, 1);
			launch(holder, new Vec3(random.nextGaussian() * 0.3, 1.2, random.nextGaussian() * 0.3));
			softLanding(holder, 100);
			hurtBy(holder, holder.damageSources().explosion(null, null), 7 * power);
			ServerPlayer hit = holder;
			each(p -> {
				if (p != hit) reward(p, 1);
			});
			fuse = 200;
			if (left() < 200) endNow();
			else hand(choose(players()));
		}
	}

	/** One life bar for all. */
	private static final class SharedHealth extends Run {
		private boolean spreading;

		@Override
		protected void start() {
			double share = players().stream().mapToDouble(p -> p.getHealth() / p.getMaxHealth()).average().orElse(1);
			each(p -> p.setHealth((float) Math.max(2, share * p.getMaxHealth())));
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			if (spreading) return amount;
			float part = amount / Math.max(1, players().size());
			spreading = true;
			try {
				each(p -> {
					if (p == player) return;
					hurtBy(p, p.damageSources().magic(), part);
					particles(p.level(), ParticleTypes.DAMAGE_INDICATOR, p.position().add(0, 1, 0), 4, 0.2, 0.1);
				});
			} finally {
				spreading = false;
			}
			return part;
		}

		@Override
		protected void eat(ServerPlayer player, ItemStack food) {
			each(p -> {
				p.heal(3);
				particles(p.level(), ParticleTypes.HEART, p.position().add(0, 1.8, 0), 3, 0.3, 0);
			});
		}
	}

	/** One wears it, all want it. If it is still on the same head at the end, the whole group is paid. */
	private static final class Crown extends Run {
		private ServerPlayer king;
		private boolean lost;

		@Override
		protected void start() {
			king = choose(players());
			data.putString("holder", king.getGameProfile().name());
			data.putInt("holderId", king.getId());
			sound(king, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1, 1.2F);
			king.addEffect(new MobEffectInstance(MobEffects.GLOWING, length, 0, false, false));
			king.addEffect(new MobEffectInstance(MobEffects.STRENGTH, length, 1, false, false));
			king.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, length, 0, false, false));
			king.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, length, 1, false, false));
			for (int i = 0; i < 2 + players().size(); i++) {
				BlockPos spot = spot(king, 12, 18);
				if (spot != null) spawn(choose(List.of(EntityTypes.HUSK, EntityTypes.ZOMBIE, EntityTypes.SPIDER)), king.level(), center(spot), m -> m.setTarget(king));
			}
		}

		@Override
		protected void tick() {
			if (!king.isAlive()) {
				lost = true;
				endNow();
				return;
			}
			if (every(10)) monsters(king.level(), king.position(), 28).forEach(m -> m.setTarget(king));
			if (every(5)) particles(king.level(), ParticleTypes.WAX_ON, king.position().add(0, king.getBbHeight() + 0.4, 0), 2, 0.2, 0.05);
		}

		@Override
		protected void stop() {
			if (king == null) return;
			List.of(MobEffects.GLOWING, MobEffects.STRENGTH, MobEffects.RESISTANCE, MobEffects.ABSORPTION).forEach(king::removeEffect);
			if (!lost && time >= length) each(p -> reward(p, p == king ? 3 : 2));
		}
	}

	/** Warm in the circle, cold outside. */
	private static final class Together extends Run {
		@Override
		protected void tick() {
			List<ServerPlayer> all = players();
			for (ServerPlayer p : all) {
				boolean near = all.stream().anyMatch(o -> o != p && o.level() == p.level() && o.distanceTo(p) < 7) || all.size() < 2;
				number(p, Math.clamp(number(p) + (near ? 2 : -1), 0, 100));
				if (every(3)) gauge(p, number(p), 100);
				if (near) {
					if (every(20)) p.heal(1);
					if (every(8)) particles(p.level(), ParticleTypes.HEART, p.position().add(0, 2.1, 0), 1, 0.2, 0);
				} else {
					if (every(4)) particles(p.level(), ParticleTypes.SNOWFLAKE, p.position().add(0, 1, 0), 4, 0.4, 0.02);
					p.setTicksFrozen(Math.min(200, p.getTicksFrozen() + 5));
					if (time > 200 && number(p) == 0 && every(50)) hurtBy(p, p.damageSources().freeze(), 2 * power);
				}
			}
		}
	}

	private static final class Race extends Run {
		private BlockPos goal;
		private ServerLevel level;
		private int place;

		@Override
		protected void start() {
			ServerPlayer p = players().getFirst();
			level = p.level();
			for (int i = 0; i < 6 && goal == null; i++) goal = spot(p, 40 - i * 5, 48 - i * 5);
			if (goal == null) goal = p.blockPosition();
			data.put("spot", at(center(goal)));
			each(r -> sound(r, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1, 1));
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (hasWon(player) || player.level() != level) return;
			double distance = player.position().distanceTo(center(goal));
			if (every(5)) gauge(player, (int) distance, 0);
			if (distance > 3) return;
			place++;
			say(player, "place", place);
			particles(level, ParticleTypes.FIREWORK, player.position().add(0, 1, 0), 50, 0.3, 0.3);
			win(player, Math.max(1, 4 - place));
		}
	}

	/** Everyone has to stand at the bell when the time is over. */
	private static final class Assemble extends Run {
		private BlockPos goal;
		private ServerLevel level;

		@Override
		protected void start() {
			level = players().getFirst().level();
			Vec3 middle = Vec3.ZERO;
			for (ServerPlayer p : players()) middle = middle.add(p.position().scale(1.0 / players().size()));
			goal = spot(level, BlockPos.containing(middle), 0, 8);
			if (goal == null) goal = players().getFirst().blockPosition();
			data.put("spot", at(center(goal)));
			each(p -> p.addEffect(new MobEffectInstance(MobEffects.SPEED, length, 2, false, false)));
		}

		@Override
		protected void tick() {
			int here = (int) players().stream().filter(p -> p.level() == level && p.position().distanceTo(center(goal)) < 5).count();
			each(p -> gauge(p, here, players().size()));
			if (every(40)) sound(level, center(goal), SoundEvents.BELL_BLOCK, 4, 1);
			if (here < players().size()) return;
			particles(level, ParticleTypes.TOTEM_OF_UNDYING, center(goal).add(0, 1, 0), 120, 1, 0.4);
			each(p -> reward(p, 2));
			endNow();
		}

		@Override
		protected void stop() {
			each(p -> p.removeEffect(MobEffects.SPEED));
		}
	}
}
