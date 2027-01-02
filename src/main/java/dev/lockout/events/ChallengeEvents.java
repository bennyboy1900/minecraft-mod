package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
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
import dev.lockout.game.Marks;
import net.minecraft.world.level.Level;

/** Events with a task and a reward. */
final class ChallengeEvents {
	private ChallengeEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("challenge");
		g.add("mlg", "water_bucket", "mixed", 7, 16, 1.1, "push gravity hotbar", Mlg::possible, Mlg::new);
		g.add("lava_floor", "lava_bucket", "bad", 8, 30, 1, "ground floor", s -> s.grounded() && !s.end(), LavaFloor::new);
		g.add("red_light", "redstone_lamp", "bad", 5, 32, 1, "push input", s -> true, RedLight::new);
		g.add("treasure_dash", "filled_map", "good", 4, 42, 1, "place", s -> s.grounded(), TreasureDash::new);
		g.add("sky_parkour", "quartz_block", "good", 4, 50, 1, "blocks place", s -> s.outside() && s.grounded(), SkyParkour::new);
		g.add("quiz", "writable_book", "mixed", 2, 16, 1, "hotbar card", s -> true, Quiz::new);
		g.add("bounty", "wither_skeleton_skull", "mixed", 4, 50, 1, "mobs", s -> !s.calm() || s.players().stream().allMatch(p -> p.getHealth() > 10), Bounty::new);
		g.add("scavenger", "bundle", "good", 3, 50, 1, "card", Scene::overworld, Scavenger::new);
		g.add("silence", "sculk_sensor", "bad", 5, 26, 1, "noise", s -> true, Silence::new);
		g.add("laser_rope", "redstone_torch", "mixed", 5, 26, 1, "place push", s -> s.grounded() && s.sameLevel() && LaserRope.flat(s.players().getFirst()), LaserRope::new);
		g.add("waterdrop", "powder_snow_bucket", "mixed", 5, 16, 1.1, "push gravity hotbar", s -> s.outside() && s.grounded(), WaterDrop::new);
		g.add("fruit_ninja", "melon_slice", "mixed", 5, 30, 1, "camera picture input hotbar card", s -> s.grounded(), FruitNinja::new);
		return g.list;
	}

	/** Thrown into the sky with nothing but a bucket of water. */
	private static final class Mlg extends Run {
		private final Map<UUID, Boolean> flying = new HashMap<>();
		private final Map<UUID, BlockPos> landed = new HashMap<>();

		/** Only with open sky far up, solid level ground all around and a free slot for the bucket. */
		static boolean possible(Scene s) {
			return s.outside() && s.grounded() && s.players().stream().allMatch(p -> p.getInventory().getFreeSlot() >= 0 && flat(p));
		}

		private static boolean flat(ServerPlayer p) {
			for (int x = -4; x <= 4; x += 2) {
				for (int z = -4; z <= 4; z += 2) {
					BlockPos pos = p.blockPosition().offset(x, 0, z);
					int top = surface(p.level(), pos.getX(), pos.getZ());
					if (Math.abs(top - p.getY()) > 2 || !p.level().getFluidState(new BlockPos(pos.getX(), top - 1, pos.getZ())).isEmpty()) return false;
				}
			}
			return true;
		}

		@Override
		protected void warn(int left) {
			if (left % 20 == 0) each(p -> {
				sound(p, SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 1, 0.6F + (140 - left) / 200F);
				particles(p.level(), ParticleTypes.CLOUD, p.position(), 5, 0.6, 0.02);
			});
			if (left != 60) return;
			each(p -> {
				Inventory inv = p.getInventory();
				int slot = inv.getSelectedSlot();
				if (inv.getItem(slot).is(Items.WATER_BUCKET)) return;
				int free = inv.getFreeSlot();
				if (free < 0) return;
				inv.setItem(free, inv.getItem(slot));
				ItemStack bucket = new ItemStack(Items.WATER_BUCKET);
				bucket.set(Marks.BORROWED, true);
				inv.setItem(slot, bucket);
				sound(p, SoundEvents.BUCKET_FILL, 1, 1);
			});
		}

		@Override
		protected void start() {
			each(p -> {
				if (!p.level().canSeeSky(p.blockPosition().above())) return;
				launch(p, new Vec3(0, 5, 0));
				hardLanding(p);
				flying.put(p.getUUID(), false);
				particles(p.level(), ParticleTypes.GUST_EMITTER_LARGE, p.position(), 1, 0, 0);
				particles(p.level(), ParticleTypes.CAMPFIRE_COSY_SMOKE, p.position(), 30, 0.4, 0.08);
				sound(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1, 0.6F);
				sound(p, SoundEvents.WIND_CHARGE_BURST.value(), 1, 0.7F);
			});
		}

		@Override
		protected void tick(ServerPlayer player) {
			Boolean up = flying.get(player.getUUID());
			if (up == null) return;
			if (!up) {
				if (time > 15 && !player.onGround()) flying.put(player.getUUID(), true);
				else if (time > 60) flying.remove(player.getUUID());
				return;
			}
			if (player.isInWater() && player.level().dimension() == Level.OVERWORLD) {
				flying.remove(player.getUUID());
				landed.put(player.getUUID(), player.blockPosition());
				particles(player.level(), ParticleTypes.SPLASH, player.position(), 120, 1.2, 0.4);
				sound(player, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1, 1);
				passed(player);
			} else if (player.onGround()) {
				crash(player);
				flying.remove(player.getUUID());
			}
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			if (!source.is(DamageTypeTags.IS_FALL)) return amount;
			// A missed bucket is a missed bucket.
			return falls(player) ? splat(player, amount) : amount;
		}

		@Override
		protected boolean falls(ServerPlayer player) {
			return flying.getOrDefault(player.getUUID(), false);
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				Inventory inv = p.getInventory();
				BlockPos wet = landed.get(p.getUUID());
				for (int i = 0; i < inv.getContainerSize(); i++) if (Marks.borrowed(inv.getItem(i)) && (inv.getItem(i).is(Items.WATER_BUCKET) || inv.getItem(i).is(Items.BUCKET))) {
					inv.setItem(i, ItemStack.EMPTY);
				}
				if (wet == null) continue;
				for (BlockPos pos : BlockPos.betweenClosed(wet.offset(-1, -1, -1), wet.offset(1, 1, 1))) {
					if (p.level().getBlockState(pos).is(Blocks.WATER) && p.level().getFluidState(pos).isSource()) p.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				}
			}
		}
	}

	/** The oldest game of all. Whatever somebody steps on turns to basalt, a second later to magma, and then to lava that stays where it is. Everybody leaves a road of it. */
	private static final class LavaFloor extends Run {
		private static final int STEP = 20;

		/** @param since when somebody first stood there */
		private record Patch(ServerLevel level, BlockPos pos, int since) {
		}

		private final Map<GlobalPos, Patch> road = new HashMap<>();
		private final Set<UUID> failures = new HashSet<>();

		@Override
		protected void warn(int left) {
			if (left % 40 == 0) each(p -> sound(p, SoundEvents.LAVA_AMBIENT, 1, 0.6F));
		}

		@Override
		protected void tick() {
			for (var it = road.values().iterator(); it.hasNext(); ) {
				Patch patch = it.next();
				int age = time - patch.since;
				if (age != STEP && age != STEP * 2) continue;
				BlockState now = patch.level.getBlockState(patch.pos);
				// Somebody has dug it up or built something else there.
				if (!now.is(age == STEP ? Blocks.BASALT : Blocks.MAGMA_BLOCK)) continue;
				Vec3 top = Vec3.atCenterOf(patch.pos).add(0, 0.6, 0);
				if (age == STEP) {
					place(patch.level, patch.pos, Blocks.MAGMA_BLOCK.defaultBlockState(), rest());
					if (random.nextInt(3) == 0) particles(patch.level, ParticleTypes.SMOKE, top, 3, 0.3, 0.01);
					if (random.nextInt(5) == 0) sound(patch.level, top, SoundEvents.FIRE_EXTINGUISH, 0.25F, 0.7F);
					continue;
				}
				it.remove();
				// Next to water it would turn to stone, and then it would stay.
				if (wet(patch.level, patch.pos)) continue;
				place(patch.level, patch.pos, Blocks.LAVA.defaultBlockState(), rest());
				particles(patch.level, ParticleTypes.LAVA, top, 1, 0.2, 0);
				if (random.nextInt(4) == 0) sound(patch.level, top, SoundEvents.LAVA_POP, 0.7F, 0.8F + random.nextFloat() * 0.4F);
			}
		}

		/** It all goes back shortly after the end, here and there a little earlier. */
		private int rest() {
			return left() + 10 + random.nextInt(50);
		}

		private static boolean wet(ServerLevel level, BlockPos pos) {
			for (Direction side : Direction.values()) if (level.getFluidState(pos.relative(side)).is(FluidTags.WATER)) return true;
			return false;
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (player.isInLava()) burn(player);
			if (!player.onGround() || player.isPassenger() || left() < 2) return;
			ServerLevel level = player.level();
			BlockPos under = under(player);
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				// As wide as a body with its elbows out.
				double dx = Math.max(0, Math.abs(under.getX() + x + 0.5 - player.getX()) - 0.5), dz = Math.max(0, Math.abs(under.getZ() + z + 0.5 - player.getZ()) - 0.5);
				if (dx > 0.55 || dz > 0.55) continue;
				for (int y = 1; y >= -1; y--) if (take(level, under.offset(x, y, z))) break;
			}
		}

		/** @return true if this is the ground here, whatever becomes of it */
		private boolean take(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			var shape = state.getCollisionShape(level, pos);
			if (shape.isEmpty() || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) return false;
			if (shape.max(Direction.Axis.Y) < 0.9 || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || match.temp.contains(level, pos)) return true;
			GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
			if (road.containsKey(key)) return true;
			road.put(key, new Patch(level, key.pos(), time));
			place(level, pos, Blocks.BASALT.defaultBlockState(), rest());
			if (random.nextInt(3) == 0) sound(level, Vec3.atCenterOf(pos), named("block.basalt.place"), 0.4F, 0.8F);
			return true;
		}

		/** One deep breath of lava hurts enough. It throws everybody out again before they drown in it. */
		private void burn(ServerPlayer player) {
			failures.add(player.getUUID());
			player.setRemainingFireTicks(Math.min(player.getRemainingFireTicks(), 30));
			if (count(player, 1) % 12 == 1) {
				push(player, new Vec3(0, 0.55, 0));
				sound(player, SoundEvents.LAVA_POP, 1, 1);
			}
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(net.minecraft.world.damagesource.DamageTypes.LAVA) ? amount * 0.75F * (float) power : amount;
		}

		@Override
		protected void stop() {
			each(p -> {
				// The ground comes back in a moment, nobody should stand inside of it.
				if (p.isInLava()) push(p, new Vec3(0, 0.7, 0));
				p.setRemainingFireTicks(Math.min(p.getRemainingFireTicks(), 10));
				if (time >= length && !failures.contains(p.getUUID())) reward(p, 1);
			});
		}
	}

	/** A huge watchman turns his head. Amber warns, but sometimes it is only a feint. */
	private static final class RedLight extends Run {
		private static final int GREEN = 0, AMBER = 1, RED = 2;
		private int phase = GREEN;
		private int change = 70;
		private int since;
		private int rounds;
		private final Map<UUID, float[]> look = new HashMap<>();
		private final Map<UUID, Integer> caught = new HashMap<>();

		@Override
		protected void warn(int left) {
			if (left != 60) return;
			// Only where there is room for somebody of his size. Elsewhere the lights have to do.
			ServerPlayer p = players().getFirst();
			Vec3 ahead = p.position().add(Vec3.directionFromRotation(0, p.getYRot() + 32).scale(17));
			int x = (int) Math.floor(ahead.x), z = (int) Math.floor(ahead.z), y = surface(p.level(), x, z);
			if (p.level().dimension() == Level.NETHER || Math.abs(y - p.getY()) > 14 || !p.level().canSeeSky(p.blockPosition().above())) return;
			data.put("watch", at(new Vec3(x + 0.5, y, z + 0.5)));
			match.markDirty();
			each(o -> sound(o, SoundEvents.IRON_GOLEM_STEP, 1.5F, 0.5F));
		}

		@Override
		protected void start() {
			signal();
		}

		private void signal() {
			data.putInt("phase", phase);
			data.putInt("since", match.runningTicks());
			data.putInt("change", match.runningTicks() + change - time);
			match.markDirty();
			each(p -> {
				if (phase == AMBER) sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1, 1);
				else sound(p, phase == RED ? SoundEvents.NOTE_BLOCK_BASS.value() : SoundEvents.NOTE_BLOCK_PLING.value(), 1, phase == RED ? 0.5F : 1.4F);
				if (phase == RED) sound(p, SoundEvents.GRINDSTONE_USE, 0.7F, 0.5F);
			});
		}

		@Override
		protected void tick() {
			if (phase == AMBER && every(5)) each(p -> sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, 1.5F));
			if (time < change) return;
			since = time;
			switch (phase) {
				case GREEN -> phase = AMBER;
				case AMBER -> phase = rounds++ > 0 && random.nextInt(4) == 0 ? GREEN : RED;
				default -> phase = GREEN;
			}
			change = time + switch (phase) {
				case GREEN -> 30 + random.nextInt(50);
				case AMBER -> 18;
				default -> 45 + random.nextInt(40);
			};
			look.clear();
			signal();
		}

		@Override
		protected void tick(ServerPlayer player) {
			// Reaction time and the way to the ground are free.
			if (phase != RED || time - since < 8 || !player.onGround() && !player.isInWater()) return;
			float[] now = {(float) player.getX(), (float) player.getZ(), player.getYRot(), player.getXRot()};
			float[] before = look.putIfAbsent(player.getUUID(), now);
			if (before == null) return;
			boolean moved = Math.hypot(now[0] - before[0], now[1] - before[1]) > 0.12 || Math.abs(now[2] - before[2]) > 9 || Math.abs(now[3] - before[3]) > 9;
			if (!moved) return;
			look.put(player.getUUID(), now);
			if (time - caught.getOrDefault(player.getUUID(), -100) < 20) return;
			caught.put(player.getUUID(), time);
			number(player, 1);
			punish(player, 2, 0.75);
			particles(player.level(), ParticleTypes.ELECTRIC_SPARK, player.position().add(0, 1, 0), 40, 0.4, 0.4);
			sound(player, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6F, 1.5F);
			CompoundTag tag = at(player.position().add(0, 1, 0));
			showAll("beam", tag);
			show(player, "zap", new CompoundTag());
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
			});
		}
	}

	private static final class TreasureDash extends Run {
		private final Map<UUID, BlockPos> chests = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			if (chests.containsKey(player.getUUID())) return;
			BlockPos spot = null;
			for (int i = 0; i < 4 && spot == null; i++) spot = spot(player, 24 - i * 5, 38 - i * 6);
			if (spot == null) spot = player.blockPosition();
			chests.put(player.getUUID(), spot);
			place(player.level(), spot, Blocks.ENDER_CHEST.defaultBlockState(), length + 20);
			player.addEffect(new MobEffectInstance(MobEffects.SPEED, length, 1, false, false));
			match.markDirty();
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			BlockPos pos = chests.get(viewer.getUUID());
			if (pos != null && !hasWon(viewer)) tag.put("spot", at(center(pos)));
		}

		@Override
		protected void tick(ServerPlayer player) {
			BlockPos pos = chests.get(player.getUUID());
			if (pos == null || hasWon(player)) return;
			double distance = player.position().distanceTo(center(pos));
			if (every(5)) {
				particles(player.level(), ParticleTypes.ENCHANT, center(pos).add(0, 1.4, 0), 14, 0.4, 0.5);
				gauge(player, (int) distance, 0);
			}
			if (distance > 2.6) return;
			particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, center(pos).add(0, 1, 0), 60, 0.3, 0.4);
			sound(player, SoundEvents.ENDER_CHEST_OPEN, 1, 1);
			win(player, left() > length / 2 ? 3 : 2);
			player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			match.markDirty();
		}

		@Override
		protected void stop() {
			each(p -> p.removeEffect(MobEffects.SPEED));
			chests.forEach((id, pos) -> match.online().stream().filter(p -> p.getUUID().equals(id)).forEach(p -> {
				if (p.level().getBlockState(pos).is(Blocks.ENDER_CHEST) && match.temp.contains(p.level(), pos)) p.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}));
		}
	}

	/** A staircase of floating islands grows next to the group. */
	private static final class SkyParkour extends Run {
		private final List<BlockPos> steps = new ArrayList<>();
		private ServerLevel level;

		@Override
		protected void start() {
			ServerPlayer first = players().getFirst();
			level = first.level();
			double angle = random.nextDouble() * Math.PI * 2;
			Vec3 at = first.position().add(Math.sin(angle) * 3, 1, Math.cos(angle) * 3);
			for (int i = 0; i < 9; i++) {
				steps.add(BlockPos.containing(at));
				angle += (random.nextDouble() - 0.5) * 1.5;
				double reach = 3.2 + random.nextDouble() * 0.7;
				at = at.add(Math.sin(angle) * reach, 1, Math.cos(angle) * reach);
			}
			data.put("spot", at(center(steps.getLast().above())));
		}

		@Override
		protected void tick() {
			int index = time / 6;
			if (time % 6 != 0 || index >= steps.size()) return;
			BlockPos pos = steps.get(index);
			boolean last = index == steps.size() - 1;
			int size = last ? 1 : 0;
			for (int x = -size; x <= size; x++) {
				for (int z = -size; z <= size; z++) {
					place(level, pos.offset(x, 0, z), last ? Blocks.GOLD_BLOCK.defaultBlockState() : state(index % 2 == 0 ? "quartz_block" : "amethyst_block"), length - time + 40);
				}
			}
			if (!last) place(level, pos.offset(random.nextInt(2), 0, 1), state("quartz_block"), length - time + 40);
			particles(level, ParticleTypes.CLOUD, Vec3.atCenterOf(pos), 12, 0.5, 0.03);
			sound(level, Vec3.atCenterOf(pos), SoundEvents.NOTE_BLOCK_CHIME.value(), 2, 0.6F + index * 0.13F);
		}

		@Override
		protected void tick(ServerPlayer player) {
			softLanding(player, 60);
			if (hasWon(player) || player.level() != level || time < 60) return;
			if (player.onGround() && Math.abs(player.getY() - steps.getLast().getY() - 1) < 0.3 && player.position().distanceTo(center(steps.getLast().above())) < 2.6) {
				particles(level, ParticleTypes.FIREWORK, player.position().add(0, 1, 0), 60, 0.3, 0.3);
				win(player, 3);
			}
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 100));
		}
	}

	/** Answers are given with the selected hotbar slot, so nothing has to be opened or typed. */
	private static final class Quiz extends Run {
		/** As many as there are in tools/lang/ui_events.py. From 24 on they are the harder ones. */
		private static final int QUESTIONS = 54;
		private static final List<Integer> asked = new ArrayList<>();
		private int right;

		@Override
		protected void start() {
			if (asked.size() > QUESTIONS - 4) asked.clear();
			int question;
			do question = random.nextInt(QUESTIONS); while (asked.contains(question));
			asked.add(question);
			// In the texts the first answer is always the correct one.
			List<Integer> order = new ArrayList<>(List.of(0, 1, 2));
			for (int i = 2; i > 0; i--) Collections.swap(order, i, random.nextInt(i + 1));
			right = order.indexOf(0);
			data.putInt("question", question);
			data.putString("order", "" + order.get(0) + order.get(1) + order.get(2));
			each(p -> p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(3)));
			each(p -> p.getInventory().setSelectedSlot(3));
		}

		/** What somebody has chosen last. Going back to the sword afterwards does not take the answer back. */
		private final Map<UUID, Integer> answers = new HashMap<>();
		private final Map<UUID, Boolean> verdicts = new HashMap<>();

		@Override
		protected void tick(ServerPlayer player) {
			int slot = player.getInventory().getSelectedSlot();
			if (left() < 50 || slot > 2) return;
			Integer before = answers.put(player.getUUID(), slot);
			if (before == null || before != slot) {
				sound(player, SoundEvents.UI_BUTTON_CLICK.value(), 0.5F, 1.4F);
				CompoundTag tag = new CompoundTag();
				tag.putInt("slot", slot);
				show(player, "answer", tag);
			}
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			Boolean verdict = verdicts.get(viewer.getUUID());
			if (verdict != null) tag.putBoolean("correct", verdict);
		}

		@Override
		protected void tick() {
			if (left() <= 100 && left() > 50 && every(10)) each(p -> sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1, 1));
			if (left() != 49) return;
			data.putInt("right", right);
			each(p -> {
				boolean correct = answers.getOrDefault(p.getUUID(), -1) == right;
				verdicts.put(p.getUUID(), correct);
				if (correct) {
					particles(p.level(), ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 2, 0), 30, 0.5, 0);
					sound(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1, 1.5F);
					reward(p, 2);
				} else {
					sound(p, SoundEvents.VILLAGER_NO, 1, 0.8F);
					// A soft penalty: a shower of the wrong knowledge.
					for (int i = 0; i < 3; i++) spawn(EntityTypes.CHICKEN, p.level(), p.position().add(0, 3 + i, 0), c -> c.setBaby(true));
					failed(p);
				}
			});
			match.markDirty();
		}
	}

	/** A named target with a crown somewhere nearby. */
	private static final class Bounty extends Run {
		private Mob target;

		@Override
		protected void start() {
			ServerPlayer near = choose(players());
			BlockPos spot = spot(near, 10, 18);
			if (spot == null) spot = near.blockPosition().relative(near.getDirection(), 2);
			EntityType<? extends Mob> type = choose(List.of(EntityTypes.VINDICATOR, EntityTypes.HUSK, EntityTypes.WITHER_SKELETON, EntityTypes.PILLAGER));
			int name = random.nextInt(8);
			target = spawn(type, near.level(), center(spot), m -> {
				m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
				m.setCustomName(Component.translatable("event.lockout.bounty.name" + name));
				m.setCustomNameVisible(true);
				m.setGlowingTag(true);
				m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30 + 10 * players().size());
				m.setHealth(m.getMaxHealth());
				m.setDropChance(EquipmentSlot.HEAD, 0);
			});
			change(target, Attributes.SCALE, 1.25);
			change(target, Attributes.ATTACK_DAMAGE, 0.6 * power);
			sound(target, SoundEvents.RAID_HORN.value(), 6, 1);
		}

		@Override
		protected void tick() {
			if (target == null || target.isRemoved() && !target.isDeadOrDying()) {
				endNow();
				return;
			}
			if (every(20)) {
				if (target.getTarget() == null) target.setTarget(choose(players()));
				each(p -> gauge(p, Math.round(target.getHealth()), Math.round(target.getMaxHealth())));
			}
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (victim != target) return;
			particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, victim.position().add(0, 1, 0), 60, 0.3, 0.4);
			each(p -> reward(p, p == player ? 3 : 1));
			endNow();
		}
	}

	private static final class Scavenger extends Run {
		private static final List<String> WANTED = List.of("dirt", "oak_log", "wheat_seeds", "cobblestone", "stick", "oak_planks", "oak_sapling", "torch", "crafting_table", "gravel", "sand", "white_wool", "beef", "dandelion", "furnace", "oak_leaves", "chest", "leather", "birch_log", "spruce_log");
		private Item wanted;

		@Override
		protected void start() {
			List<Item> open = new ArrayList<>();
			for (String id : WANTED) {
				Item item = Gifts.parse(id).getItem();
				if (players().stream().noneMatch(p -> p.getInventory().hasAnyOf(Set.of(item))) && reachable(id)) open.add(item);
			}
			wanted = open.isEmpty() ? Items.STICK : choose(open);
			data.putString("item", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(wanted).toString());
		}

		/** Blocks and plants must exist nearby, everything else can be crafted from what is always there. */
		private boolean reachable(String id) {
			ServerPlayer p = players().getFirst();
			if (Set.of("stick", "cobblestone", "torch", "crafting_table", "furnace", "chest", "oak_planks").contains(id)) return true;
			if (id.equals("beef") || id.equals("leather")) return !p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, p.getBoundingBox().inflate(24)).isEmpty();
			if (id.equals("white_wool")) return !p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.sheep.Sheep.class, p.getBoundingBox().inflate(24)).isEmpty();
			Block look = switch (id) {
				case "wheat_seeds" -> Blocks.SHORT_GRASS;
				case "oak_sapling" -> Blocks.OAK_LEAVES;
				case "dirt" -> Blocks.GRASS_BLOCK;
				default -> block(id);
			};
			for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(p.blockPosition(), 14, 6, 14)) if (p.level().getBlockState(pos).is(look)) return true;
			return false;
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (hasWon(player) || !player.getMainHandItem().is(wanted)) return;
			boolean first = players().stream().noneMatch(this::hasWon);
			player.getMainHandItem().shrink(1);
			particles(player.level(), ParticleTypes.ENCHANT, player.getEyePosition().add(player.getLookAngle()), 30, 0.2, 0.5);
			win(player, first ? 2 : 1);
		}

		@Override
		protected void stop() {
			each(p -> {
				if (!hasWon(p)) failed(p);
			});
		}
	}

	/** Something listens. Noise fills the bar, and a full bar gets an answer. */
	private static final class Silence extends Run {
		private final Set<UUID> heard = new HashSet<>();

		@Override
		protected void start() {
			each(p -> sound(p, SoundEvents.WARDEN_NEARBY_CLOSEST, 2, 0.8F));
		}

		@Override
		protected void tick(ServerPlayer player) {
			double speed = player.getKnownMovement().horizontalDistance();
			int noise = player.isShiftKeyDown() ? 0 : player.isSprinting() ? 4 : speed > 0.05 ? 2 : 0;
			if (player.isSwinging()) noise += 3;
			if (!player.onGround() && !player.isShiftKeyDown() && !player.isInWater()) noise += 2;
			number(player, Math.clamp(number(player) + (noise == 0 ? -2 : noise), 0, 200));
			if (every(3)) gauge(player, number(player), 200);
			int beat = 40 - number(player) / 7;
			if (every(Math.max(8, beat))) sound(player, SoundEvents.WARDEN_HEARTBEAT, 1, 0.9F + number(player) / 400F);
			if (number(player) < 200) return;
			number(player, 0);
			heard.add(player.getUUID());
			ServerLevel level = player.level();
			Vec3 back = player.getEyePosition().subtract(player.getLookAngle().scale(7));
			for (int i = 0; i < 12; i++) particles(level, ParticleTypes.SONIC_BOOM, back.lerp(player.getEyePosition(), i / 12.0), 1, 0, 0);
			sound(player, SoundEvents.WARDEN_SONIC_BOOM, 1.5F, 1);
			sound(player, SoundEvents.WARDEN_ROAR, 1, 1);
			punish(player, 5, 0.6);
			launch(player, player.getLookAngle().multiply(1, 0, 1).normalize().scale(1.4).add(0, 0.45, 0));
			player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
			show(player, "shake", new CompoundTag());
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (!heard.contains(p.getUUID())) reward(p, 2);
			});
		}
	}

	/** A turning beam at ankle height. Whoever stays in the circle and jumps in time is paid. */
	static final class LaserRope extends Run {
		static final double RADIUS = 9;
		private Vec3 middle;
		private ServerLevel level;
		private double angle;

		static boolean flat(ServerPlayer p) {
			for (int i = 0; i < 12; i++) {
				double a = i * Math.PI / 6;
				for (double r = 3; r <= 8; r += 2.5) {
					BlockPos pos = BlockPos.containing(p.getX() + Math.sin(a) * r, p.getY(), p.getZ() + Math.cos(a) * r);
					if (!standable(p.level(), pos)) return false;
				}
			}
			return true;
		}

		@Override
		protected void warn(int left) {
			if (middle == null) {
				middle = players().getFirst().position();
				level = players().getFirst().level();
				data.put("spot", at(middle));
				data.putDouble("radius", RADIUS);
				match.markDirty();
			}
		}

		@Override
		protected void tick() {
			double before = angle;
			// Faster and faster, at the end in the other direction. The client uses the same formula.
			angle = angle(time);
			for (ServerPlayer p : players()) {
				if (p.level() != level) continue;
				Vec3 to = p.position().subtract(middle);
				double distance = to.horizontalDistance();
				if (distance > RADIUS || distance < 0.8 || p.getY() - middle.y > 0.55 || p.getY() - middle.y < -1.5) continue;
				double own = Math.atan2(to.x, to.z);
				for (int beam = 0; beam < 2; beam++) {
					double off = wrap(own - before - beam * Math.PI);
					double step = angle - before;
					if (step > 0 ? off < 0 || off > step : off > 0 || off < step) continue;
					count(p, 1);
					gauge(p, Math.max(0, 3 - number(p)), 3);
					punish(p, 3, 0.7);
					particles(level, ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 0.4, 0), 30, 0.3, 0.3);
					sound(p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5F, 1.8F);
				}
			}
			if (every(10)) sound(level, middle, SoundEvents.BEACON_AMBIENT, 1.5F, 1.8F);
		}

		static double angle(int t) {
			double turn = t < 340 ? t * 0.045 + t * t * 0.00009 : 340 * 0.045 + 340 * 340 * 0.00009 - (t - 340) * 0.1;
			return turn;
		}

		private static double wrap(double a) {
			while (a > Math.PI) a -= Math.PI * 2;
			while (a < -Math.PI) a += Math.PI * 2;
			return a;
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (p.level() == level && p.position().subtract(middle).horizontalDistance() <= RADIUS && number(p) < 3) reward(p, number(p) == 0 ? 3 : 1);
			});
		}
	}
}
