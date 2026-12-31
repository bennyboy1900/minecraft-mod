package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

import java.util.*;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/** Games with rules: words, wires, cups and one button. */
final class GameEvents {
	private GameEvents() {
	}

	static List<EventDef> challenges() {
		Group g = new Group("challenge");
		g.add("simon", "goat_horn", "mixed", 5, 34, 1, "push input card", s -> s.grounded(), Simon::new);
		g.add("speed_limit", "minecart", "mixed", 4, 45, 1, "speed card", s -> !s.end(), SpeedLimit::new);
		g.add("piano", "note_block", "good", 4, 50, 1, "place floor", s -> s.grounded() && s.sameLevel() && ChallengeEvents.LaserRope.flat(s.players().getFirst()), Piano::new);
		g.add("shell_game", "ender_pearl", "mixed", 2, 16, 1, "hotbar card", s -> true, ShellGame::new);
		g.add("bomb", "tnt", "bad", 3, 28, 1, "hotbar card sneak", s -> true, Bomb::new);
		g.add("minefield", "light_weighted_pressure_plate", "bad", 5, 32, 1, "place sneak", s -> s.grounded() && !s.calm(), Minefield::new);
		g.add("red_button", "stone_button", "mixed", 3, 32, 1, "place", s -> s.grounded(), RedButton::new);
		return g.list;
	}

	static List<EventDef> rules() {
		Group g = new Group("rules");
		g.add("fake_news", "bell", "bad", 8, 6, 0.8, "card", s -> true, FakeNews::new);
		return g.list;
	}

	/** Questions answered with the hotbar slots 1 to 3. The last one of them counts, other slots change nothing. */
	private abstract static class Pick extends Run {
		private final Map<UUID, Integer> answers = new HashMap<>();
		private final Map<UUID, Boolean> verdicts = new HashMap<>();

		protected abstract boolean open();

		protected int answer(ServerPlayer player) {
			return answers.getOrDefault(player.getUUID(), -1);
		}

		protected void verdict(ServerPlayer player, boolean correct) {
			verdicts.put(player.getUUID(), correct);
			match.markDirty();
		}

		protected boolean judged(ServerPlayer player) {
			return verdicts.containsKey(player.getUUID());
		}

		@Override
		protected void tick(ServerPlayer player) {
			int slot = player.getInventory().getSelectedSlot();
			if (!open() || slot > 2 || judged(player)) return;
			Integer before = answers.put(player.getUUID(), slot);
			if (before != null && before == slot) return;
			if (before != null) sound(player, SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.4F);
			CompoundTag tag = new CompoundTag();
			tag.putInt("slot", slot);
			show(player, "answer", tag);
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			Boolean verdict = verdicts.get(viewer.getUUID());
			if (verdict != null) tag.putBoolean("correct", verdict);
		}
	}

	/** Obey, but only if Simon says so. */
	private static final class Simon extends Run {
		private static final List<String> ORDERS = List.of("jump", "sneak", "punch", "up", "down", "spin", "freeze");
		private static final int PAUSE = 22;
		private String order = "";
		private boolean says;
		private int from;
		private int until;
		private int round;
		private final Map<UUID, Integer> state = new HashMap<>();
		private final Map<UUID, double[]> pose = new HashMap<>();

		@Override
		protected void tick() {
			if (!order.isEmpty() && time == until) judge();
			if (time < until + PAUSE && round > 0 || left() < 60) return;
			String before = order;
			round++;
			// The first two are honest, so that everybody gets the idea.
			says = round < 3 || random.nextInt(5) > 1;
			do order = choose(ORDERS); while (order.equals(before) || !says && order.equals("freeze"));
			from = time;
			until = time + Math.max(42, 74 - round * 5);
			state.clear();
			pose.clear();
			data.putString("order", order);
			data.putBoolean("says", says);
			data.putInt("from", match.runningTicks());
			data.putInt("until", match.runningTicks() + until - time);
			match.markDirty();
			each(p -> sound(p, says ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_AMBIENT, 1, says ? 1 : 1.3F));
		}

		private void judge() {
			each(p -> {
				int s = state.getOrDefault(p.getUUID(), 0);
				if (s != 0) return;
				if (says && !order.equals("freeze")) {
					say(p, "slow");
					wrong(p);
				} else right(p);
			});
		}

		private void right(ServerPlayer p) {
			state.put(p.getUUID(), 1);
			gauge(p, count(p, 1), 9);
			sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1, 1 + number(p) * 0.1F);
			match.markDirty();
		}

		private void wrong(ServerPlayer p) {
			state.put(p.getUUID(), 2);
			sound(p, SoundEvents.VILLAGER_NO, 1, 0.8F);
			punish(p, 2, 0.75);
			match.markDirty();
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			tag.putInt("state", state.getOrDefault(viewer.getUUID(), 0));
		}

		@Override
		protected void tick(ServerPlayer p) {
			boolean punched = swung(p);
			if (order.isEmpty() || time >= until || state.containsKey(p.getUUID())) return;
			double[] old = pose.get(p.getUUID());
			double[] now = {p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), 0, p.isShiftKeyDown() ? 1 : 0};
			if (old == null || order.equals("freeze") && time - from < 12) {
				pose.put(p.getUUID(), now);
				return;
			}
			old[5] += net.minecraft.util.Mth.wrapDegrees(now[3] - old[3]);
			old[3] = now[3];
			if (now[6] == 0) old[6] = 0;
			boolean did = switch (order) {
				case "jump" -> !p.onGround() && now[1] - old[1] > 0.35;
				case "sneak" -> now[6] == 1 && (says || old[6] == 0);
				case "punch" -> punched;
				case "up" -> now[4] < -55 && (says || old[4] > -45);
				case "down" -> now[4] > 55 && (says || old[4] < 45);
				case "spin" -> Math.abs(old[5]) > 300;
				default -> Math.hypot(now[0] - old[0], now[2] - old[2]) > 0.35 || Math.abs(old[5]) > 12;
			};
			if (!did || time - from < 5) return;
			if (says != order.equals("freeze")) right(p);
			else {
				if (!says) say(p, "trick");
				wrong(p);
			}
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (mistakes(p) == 0) reward(p, 3);
				else if (mistakes(p) == 1) reward(p, 1);
				else failed(p);
			});
		}
	}

	/** Signs change, cameras flash, points are collected. */
	private static final class SpeedLimit extends Run {
		private int limit = -1;
		private int next;
		private int since;
		private final Map<UUID, Deque<Vec3>> tracks = new HashMap<>();
		private final Map<UUID, Integer> caught = new HashMap<>();

		@Override
		protected void tick() {
			if (time < next) return;
			int before = limit;
			do limit = choose(List.of(7, 17, 17, 0, 7)); while (limit == before);
			since = time;
			next = time + (limit == 0 ? 80 : 130) + random.nextInt(50);
			data.putInt("limit", limit);
			data.putInt("since", match.runningTicks());
			match.markDirty();
			each(p -> sound(p, SoundEvents.ITEM_FRAME_ADD_ITEM, 1, 0.8F));
		}

		@Override
		protected void tick(ServerPlayer p) {
			Deque<Vec3> track = tracks.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
			Vec3 at = p.position().multiply(1, 0, 1);
			track.addLast(at);
			if (track.size() > 11) track.removeFirst();
			// Metres per second in km/h, over half a second.
			double speed = at.distanceTo(track.getFirst()) / Math.max(1, track.size() - 1) * 72;
			if (speed > 90) track.clear();
			if (limit <= 0 || time - since < 34 || speed < limit + 1.5 || speed > 90 || time - caught.getOrDefault(p.getUUID(), -100) < 45) return;
			caught.put(p.getUUID(), time);
			CompoundTag tag = new CompoundTag();
			tag.putInt("speed", (int) Math.round(speed));
			tag.putInt("limit", limit);
			tag.putInt("points", count(p, 1));
			show(p, "photo", tag);
			sound(p, SoundEvents.SPYGLASS_USE, 1, 1.6F);
			sound(p, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.6F, 1.8F);
			punish(p, 1.5, 0.7);
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
				else say(p, "points", number(p));
			});
		}
	}

	/** Five big keys around the players. Together they play the Ode to Joy. */
	static final class Piano extends Run {
		private static final int[] TUNE = {2, 2, 3, 4, 4, 3, 2, 1, 0, 0, 1, 2, 2, 1, 1};
		/** Half tones above the lowest C of the note block scale that sounds good with a harp. */
		private static final int[] TONES = {6, 8, 10, 11, 13};
		private Vec3 middle;
		private ServerLevel level;
		private int at;
		private final Map<UUID, Integer> on = new HashMap<>();
		private final Map<UUID, Boolean> ground = new HashMap<>();

		@Override
		protected void warn(int left) {
			if (middle != null) return;
			ServerPlayer p = players().getFirst();
			level = p.level();
			middle = center(p.blockPosition());
			data.put("spot", at(middle));
			data.putInt("at", 0);
			match.markDirty();
		}

		/** Which key is under these feet, -1 for none. */
		private int key(ServerPlayer p) {
			Vec3 way = p.position().subtract(middle);
			double r = way.horizontalDistance();
			if (p.level() != level || r < 2 || r > 5.6 || Math.abs(way.y) > 2) return -1;
			double part = Math.toDegrees(Math.atan2(way.x, way.z)) / 72 + 0.5;
			int key = Math.floorMod((int) Math.floor(part), 5);
			return Math.abs(part - Math.floor(part) - 0.5) > 0.44 ? -1 : key;
		}

		private static float pitch(int key) {
			return (float) Math.pow(2, (TONES[key] - 12) / 12.0);
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (at >= TUNE.length) return;
			int key = key(p);
			boolean landed = p.onGround() && !ground.getOrDefault(p.getUUID(), true);
			ground.put(p.getUUID(), p.onGround());
			Integer before = on.put(p.getUUID(), key);
			if (key < 0 || !p.onGround() || before != null && before == key && !landed) return;
			Vec3 pos = p.position();
			sound(level, pos, SoundEvents.NOTE_BLOCK_HARP.value(), 2, pitch(key));
			CompoundTag tag = new CompoundTag();
			tag.putInt("key", key);
			tag.putBoolean("good", key == TUNE[at]);
			showAll("key", tag);
			if (key != TUNE[at]) {
				sound(level, pos, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 1, 0.6F);
				return;
			}
			particles(level, ParticleTypes.NOTE, pos.add(0, 2.2, 0), 4, 0.5, 1);
			data.putInt("at", ++at);
			match.markDirty();
			each(o -> gauge(o, at, TUNE.length));
			if (at < TUNE.length) return;
			length = Math.min(length, time + 50);
			each(o -> reward(o, 3));
			showAll("confetti", at(middle.add(0, 2, 0)));
		}

		/** The house plays the last chords itself. */
		@Override
		protected void tick() {
			if (at < TUNE.length) return;
			int left = left();
			if (left == 40 || left == 30 || left == 20) for (int k : left == 20 ? new int[]{0, 2, 4} : new int[]{1, 3}) sound(level, middle, SoundEvents.NOTE_BLOCK_HARP.value(), 2, pitch(k));
		}

		@Override
		protected void stop() {
			if (at < TUNE.length) each(this::failed);
		}
	}

	private static final class ShellGame extends Pick {
		private static final int SHOW = 40;
		private int prize;
		private int end;

		@Override
		protected void start() {
			prize = random.nextInt(3);
			data.putInt("prize", prize);
			StringBuilder moves = new StringBuilder();
			int count = 9 + random.nextInt(3);
			int last = -1;
			for (int i = 0; i < count; i++) {
				int pair;
				do pair = random.nextInt(3); while (pair == last && random.nextInt(3) > 0);
				last = pair;
				moves.append(pair);
				// 0 swaps left and middle, 1 middle and right, 2 the outer two.
				int a = pair == 1 ? 1 : 0, b = pair == 0 ? 1 : 2;
				if (prize == a) prize = b;
				else if (prize == b) prize = a;
			}
			data.putString("moves", moves.toString());
			end = SHOW;
			for (int i = 0; i < count; i++) end += pace(i);
			data.putInt("shuffled", end);
			match.markDirty();
		}

		/** Ticks of one swap, faster every time. The client uses the same. */
		static int pace(int move) {
			return Math.max(7, 16 - move);
		}

		@Override
		protected boolean open() {
			return time > end && time < end + 90;
		}

		@Override
		protected void tick() {
			int t = SHOW;
			for (int i = 0; t < end; t += pace(i++)) if (t == time) each(p -> sound(p, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 1.2F));
			if (time > end && open() && every(10)) each(p -> sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, 1));
			if (time != end + 90) return;
			data.putInt("right", prize);
			length = Math.min(length, time + 60);
			each(p -> {
				boolean correct = answer(p) == prize;
				verdict(p, correct);
				if (correct) reward(p, 2);
				else {
					sound(p, SoundEvents.VILLAGER_NO, 1, 0.8F);
					release(EntityTypes.SILVERFISH, p.level(), p.position().add(p.getLookAngle().multiply(1.5, 0, 1.5)), m -> m.setCustomName(Component.translatable("event.lockout.shell_game.guest")));
				}
			});
		}
	}

	/** Three wires, one hint, not much time. */
	private static final class Bomb extends Pick {
		private static final List<String> COLORS = List.of("red", "blue", "green", "yellow", "white");
		private int right;
		private Vec3 spot;
		private boolean blown;

		@Override
		protected boolean open() {
			return !blown;
		}

		@Override
		protected void warn(int left) {
			if (left % 10 == 0) each(p -> sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.8F, 1.6F));
		}

		@Override
		protected void start() {
			List<String> wires = new ArrayList<>(COLORS);
			Collections.shuffle(wires, new Random(random.nextLong()));
			wires = wires.subList(0, 3);
			right = random.nextInt(3);
			String clue = choose(List.of("not", "liar", "beside", "riddle", "labels"));
			int a = (right + 1) % 3, b = (right + 2) % 3;
			switch (clue) {
				case "not" -> {
					data.putString("a", wires.get(Math.min(a, b)));
					data.putString("b", wires.get(Math.max(a, b)));
				}
				// Exactly one label is true. With "here" on x, "not here" on the right one and "not on x" on the third only the right wire fits.
				case "liar" -> {
					int x = random.nextBoolean() ? a : b;
					data.putInt("here", x);
					data.putString("a", wires.get(x));
				}
				case "beside" -> {
					if (right == 0) {
						data.putString("side", "left");
						data.putString("a", wires.get(1));
					} else {
						data.putString("side", "right");
						data.putString("a", wires.get(right - 1));
					}
				}
				case "riddle" -> data.putString("a", wires.get(right));
				// All labels lie.
				default -> {
					data.putInt("here", a);
					data.putInt("there", b);
				}
			}
			data.putString("clue", clue);
			data.putString("wires", String.join(",", wires));
			data.putInt("solution", right);
			ServerPlayer p = players().getFirst();
			BlockPos place = spot(p, 2.5, 4.5);
			spot = place == null ? p.position() : center(place);
			data.put("bomb", at(spot));
			match.markDirty();
		}

		@Override
		protected void tick() {
			int left = left();
			int pace = left > 300 ? 20 : left > 140 ? 10 : left > 50 ? 5 : 2;
			if (left % pace == 0) each(p -> sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.7F, left > 140 ? 1.4F : 1.9F));
			if (players().stream().allMatch(this::judged)) length = Math.min(length, time + 40);
			else if (left <= 1) each(p -> {
				if (!judged(p)) boom(p, 15);
			});
		}

		@Override
		protected void tick(ServerPlayer player) {
			super.tick(player);
			if (!sneaked(player) || judged(player) || answer(player) < 0 || time < 10) return;
			sound(player, SoundEvents.SHEARS_SNIP, 1.5F, 1);
			if (answer(player) == right) {
				verdict(player, true);
				sound(player, SoundEvents.BEACON_DEACTIVATE, 1, 1.4F);
				reward(player, 3);
			} else boom(player, 11);
		}

		private void boom(ServerPlayer p, double damage) {
			verdict(p, false);
			Vec3 from = spot.distanceTo(p.position()) < 12 ? spot : p.position().add(p.getLookAngle().multiply(2, 0, 2));
			farParticles(p.level(), ParticleTypes.EXPLOSION_EMITTER, from.add(0, 1, 0), 2, 0.5, 0);
			particles(p.level(), ParticleTypes.CAMPFIRE_COSY_SMOKE, from.add(0, 1, 0), 40, 1, 0.08);
			sound(p, SoundEvents.GENERIC_EXPLODE.value(), 3, 0.8F);
			show(p, "shake", new CompoundTag());
			launch(p, p.position().subtract(from).multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.6, 0));
			softLanding(p, 60);
			deadly(p, damage);
		}
	}

	/** Beeps tell the distance. Sneaking next to a mine defuses it. */
	private static final class Minefield extends Run {
		private static final int GOAL = 3;
		private static final int WORK = 24;

		private static final class Mine {
			final Vec3 pos;
			final ServerLevel level;
			int work;

			Mine(ServerLevel level, Vec3 pos) {
				this.level = level;
				this.pos = pos;
			}
		}

		private final List<Mine> mines = new ArrayList<>();

		@Override
		protected void warn(int left) {
			if (left % 25 == 0) each(p -> sound(p, named("block.lever.click"), 1, 0.6F));
		}

		@Override
		protected void start() {
			each(p -> {
				for (int i = 0; i < 26 && mines.stream().filter(m -> m.level == p.level() && m.pos.distanceTo(p.position()) < 14).count() < 14; i++) {
					BlockPos spot = spot(p.level(), p.blockPosition(), 3, 13);
					if (spot == null) continue;
					Vec3 pos = center(spot);
					if (mines.stream().anyMatch(m -> m.level == p.level() && m.pos.distanceTo(pos) < 2.6) || players().stream().anyMatch(o -> o.level() == p.level() && o.position().distanceTo(pos) < 2.8)) continue;
					mines.add(new Mine(p.level(), pos));
				}
			});
			sync();
		}

		private void sync() {
			ListTag list = new ListTag();
			mines.forEach(m -> list.add(at(m.pos)));
			data.put("mines", list);
			match.markDirty();
		}

		@Override
		protected void tick(ServerPlayer p) {
			Mine near = mines.stream().filter(m -> m.level == p.level()).min(Comparator.comparingDouble(m -> m.pos.distanceTo(p.position()))).orElse(null);
			if (near == null) return;
			double distance = near.pos.distanceTo(p.position());
			int danger = (int) Math.round(Math.clamp((7.5 - distance) / 6.5, 0, 1) * 20);
			gauge(p, danger, 20);
			if (danger > 0 && every(Math.max(3, 26 - danger))) sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.7F, 0.8F + danger * 0.055F);
			if (distance < 2.3 && p.isShiftKeyDown() && distance > 0.4) {
				if (++near.work % 6 == 0) sound(p, SoundEvents.REDSTONE_TORCH_BURNOUT, 0.3F, 2);
				CompoundTag tag = new CompoundTag();
				tag.putFloat("work", near.work / (float) WORK);
				if (near.work % 3 == 0) show(p, "work", tag);
				if (near.work < WORK) return;
				mines.remove(near);
				sync();
				sound(p, SoundEvents.TRIPWIRE_CLICK_OFF, 1.2F, 1.4F);
				sound(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1, 1.4F);
				particles(p.level(), ParticleTypes.HAPPY_VILLAGER, near.pos.add(0, 0.4, 0), 14, 0.3, 0);
				drop(p.level(), near.pos.add(0, 0.5, 0), Gifts.roll(1, random));
				say(p, "defused", Math.min(GOAL, count(p, 1)), GOAL);
				if (number(p) == GOAL) reward(p, 3);
				return;
			}
			near.work = 0;
			if (distance > 0.95 || !p.onGround()) return;
			mines.remove(near);
			sync();
			sound(p, SoundEvents.TRIPWIRE_CLICK_ON, 1.5F, 0.8F);
			sound(p, SoundEvents.GENERIC_EXPLODE.value(), 2, 1.1F);
			farParticles(p.level(), ParticleTypes.EXPLOSION_EMITTER, near.pos.add(0, 0.5, 0), 1, 0, 0);
			particles(p.level(), dust(p.level().getBlockState(under(p))), near.pos.add(0, 0.5, 0), 60, 0.6, 0.3);
			show(p, "shake", new CompoundTag());
			launch(p, new Vec3(random.nextGaussian() * 0.2, 0.85, random.nextGaussian() * 0.2));
			softLanding(p, 80);
			deadly(p, 7 + 3 * mistakesHere.merge(p.getUUID(), 1, Integer::sum));
		}

		private final Map<UUID, Integer> mistakesHere = new HashMap<>();

		/** Whatever is left goes up as fireworks. */
		@Override
		protected void stop() {
			for (Mine m : mines) {
				farParticles(m.level, ParticleTypes.FIREWORK, m.pos.add(0, 1, 0), 25, 0.2, 0.18);
				if (random.nextInt(3) == 0) sound(m.level, m.pos, SoundEvents.FIREWORK_ROCKET_BLAST, 1, 0.8F + random.nextFloat() * 0.5F);
			}
		}
	}

	/** It says do not press. It would be so easy. Everybody has one right in front of them. */
	private static final class RedButton extends Run {
		/** @param rise tick in which it comes out of the ground */
		private record Spot(ServerLevel level, Vec3 at, int rise) {
		}

		private static final int[] ANGLES = {0, 12, -12, 25, -25, 40, -40, 60, -60, 90, -90, 130, -130, 180};
		private static final double[] FAR = {2.8, 2.4, 3.1, 2, 1.7};

		private final Map<UUID, Spot> spots = new HashMap<>();
		private final Map<UUID, Vec3> before = new HashMap<>();
		private boolean pressed;

		@Override
		protected void warn(int left) {
			if (left <= 50) each(p -> {
				if (!spots.containsKey(p.getUUID())) raise(p);
			});
		}

		/** Who has walked on since the warning gets it in front of them again. */
		@Override
		protected void start() {
			each(p -> {
				if (!handy(p, spots.get(p.getUUID()))) raise(p);
			});
		}

		/** Whether somebody only has to click. */
		private static boolean handy(ServerPlayer p, Spot s) {
			if (s == null || s.level != p.level()) return false;
			Vec3 to = s.at.add(0, 1, 0).subtract(p.getEyePosition());
			return to.length() < 4 && level(p, s) && to.multiply(1, 0, 1).normalize().dot(Vec3.directionFromRotation(0, p.getYRot())) > 0.6 && seen(p, s.at);
		}

		/** Whether it is neither over the head nor far below, as it soon is for somebody who sinks. */
		private static boolean level(ServerPlayer p, Spot s) {
			double above = s.at.y - p.getY();
			return above > -2.2 && above < 1.05;
		}

		private static boolean seen(ServerPlayer p, Vec3 at) {
			return p.level().clip(new ClipContext(p.getEyePosition(), at.add(0, 1.1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
		}

		private void raise(ServerPlayer p) {
			// Two who stand together share one.
			Spot s = spots.values().stream().filter(o -> handy(p, o)).findFirst().orElse(null);
			if (s == null) {
				s = new Spot(p.level(), ahead(p), match.runningTicks());
				sound(s.level, s.at, SoundEvents.PISTON_EXTEND, 1, 0.7F);
			}
			spots.put(p.getUUID(), s);
			ListTag list = new ListTag();
			for (Spot o : new HashSet<>(spots.values())) {
				CompoundTag tag = at(o.at);
				tag.putInt("rise", o.rise);
				tag.putString("dim", o.level.dimension().identifier().toString());
				list.add(tag);
			}
			data.put("spots", list);
			match.markDirty();
		}

		/** The best place within reach: straight ahead, on the ground somebody stands on, never on a tree or a roof above. */
		private static Vec3 ahead(ServerPlayer p) {
			for (int round = 0; round < 4; round++) for (int angle : ANGLES) {
				// Better a tight place in view than a roomy one behind the back.
				if (Math.abs(angle) > (round < 2 ? 25 : round == 2 ? 45 : 180)) continue;
				for (double far : FAR) {
					Vec3 to = p.position().add(Vec3.directionFromRotation(0, p.getYRot() + angle).scale(far));
					for (int up : new int[]{0, 1, -1, -2}) {
						Vec3 floor = floor(p.level(), BlockPos.containing(to.x, p.getY() + 0.01 + up, to.z), to);
						if (floor != null && (round % 2 == 1 || roomy(p.level(), floor)) && seen(p, floor)) return floor;
					}
				}
			}
			// In water, in the air or in a hole: then it hovers.
			Vec3 way = Vec3.directionFromRotation(0, p.getYRot()), eye = p.getEyePosition();
			HitResult wall = p.level().clip(new ClipContext(eye, eye.add(way.scale(3.2)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			return p.position().add(way.scale(Math.max(1.1, Math.min(2.6, wall.getLocation().distanceTo(eye) - 0.6))));
		}

		private static Vec3 floor(ServerLevel level, BlockPos feet, Vec3 to) {
			if (!standable(level, feet) || !level.getWorldBorder().isWithinBounds(feet)) return null;
			BlockPos below = feet.below();
			return new Vec3(to.x, below.getY() + level.getBlockState(below).getCollisionShape(level, below).max(Direction.Axis.Y), to.z);
		}

		private static boolean roomy(ServerLevel level, Vec3 at) {
			return level.noCollision(new AABB(at.x - 0.65, at.y + 0.05, at.z - 0.65, at.x + 0.65, at.y + 1.3, at.z + 0.65));
		}

		@Override
		protected void tick() {
			if (pressed) return;
			boolean talk = every(75), shine = every(40);
			if (talk) {
				data.putInt("line", time / 75 % 8);
				match.markDirty();
			}
			if (talk || shine) for (Spot s : new HashSet<>(spots.values())) {
				if (talk) sound(s.level, s.at, SoundEvents.VILLAGER_AMBIENT, 0.8F, 1.7F);
				if (shine) particles(s.level, ParticleTypes.END_ROD, s.at.add(0, 1.6, 0), 3, 0.3, 0.01);
			}
		}

		@Override
		protected void tick(ServerPlayer p) {
			boolean hit = swung(p);
			if (pressed) return;
			Spot mine = spots.get(p.getUUID());
			if (every(10)) {
				// Nobody gets away from it. As soon as they stop, it is there again.
				Vec3 last = before.put(p.getUUID(), p.position());
				if (mine == null || (mine.level != p.level() || p.position().distanceTo(mine.at) > 5 || !level(p, mine)) && last != null && last.distanceTo(p.position()) < 0.7) raise(p);
			}
			for (Spot s : new HashSet<>(spots.values())) {
				if (s.level != p.level()) continue;
				Vec3 to = s.at.add(0, 1, 0).subtract(p.getEyePosition());
				boolean on = p.position().subtract(s.at).horizontalDistance() < 0.6 && p.getY() - s.at.y < 2 && p.getY() >= s.at.y;
				if (!on && !(hit && to.length() < 4.2 && to.normalize().dot(p.getLookAngle()) > 0.86)) continue;
				pressed = true;
				data.putBoolean("pressed", true);
				data.putString("by", p.getName().getString());
				match.markDirty();
				sound(s.level, s.at, SoundEvents.STONE_BUTTON_CLICK_ON, 2, 0.7F);
				length = Math.min(length, time + 70);
				press(p, s.level, s.at);
				return;
			}
		}

		private void press(ServerPlayer p, ServerLevel level, Vec3 spot) {
			int what = random.nextInt(6);
			each(o -> say(o, "result" + what, p.getName()));
			Vec3 top = spot.add(0, 1.5, 0);
			switch (what) {
				case 0 -> each(o -> {
					launch(o, new Vec3(0, 2.3, 0));
					softLanding(o, 200);
					sound(o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 2, 0.7F);
				});
				case 1 -> {
					each(o -> {
						for (int i = 0; i < 16; i++) release(EntityTypes.CHICKEN, o.level(), o.position().add(random.nextGaussian() * 4, 7 + random.nextInt(8), random.nextGaussian() * 4), c -> {
						});
					});
					sound(level, spot, SoundEvents.PLAYER_LEVELUP, 1, 0.6F);
				}
				case 2 -> {
					showAll("confetti", at(top));
					for (int i = 0; i < 4; i++) drop(level, top, Gifts.roll(3, random));
					sound(level, spot, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
				}
				case 3 -> each(o -> {
					// The light switch.
					o.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0, false, false));
					o.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0, false, false));
				});
				case 4 -> {
					farParticles(level, ParticleTypes.EXPLOSION_EMITTER, top, 1, 0, 0);
					sound(level, spot, SoundEvents.GENERIC_EXPLODE.value(), 3, 0.9F);
					if (p.level() == level) {
						launch(p, p.position().subtract(spot).multiply(1, 0, 1).normalize().scale(1.2).add(0, 0.8, 0));
						softLanding(p, 80);
						hurtBy(p, p.damageSources().magic(), 9 * power);
					}
				}
				default -> sound(level, spot, SoundEvents.VILLAGER_CELEBRATE, 1, 0.6F);
			}
		}

		@Override
		protected void stop() {
			if (!pressed && time >= length) each(p -> {
				say(p, "respect");
				reward(p, 2);
			});
		}
	}

	/** Announces the worst and brings cake. */
	private static final class FakeNews extends Run {
		@Override
		protected void warn(int left) {
			if (!data.contains("variant")) {
				data.putInt("variant", random.nextInt(4));
				match.markDirty();
			}
			if (left % 20 == 0) each(p -> {
				sound(p, named("block.bell.use"), 1.5F, 0.6F);
				if (left <= 80) sound(p, SoundEvents.WARDEN_HEARTBEAT, 2, 1);
			});
			if (left == 30) each(p -> p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false)));
		}

		@Override
		protected void start() {
			data.putBoolean("fooled", true);
			each(p -> {
				p.removeEffect(MobEffects.DARKNESS);
				sound(p, SoundEvents.PUFFER_FISH_BLOW_OUT, 2, 0.6F);
				sound(p, SoundEvents.VILLAGER_CELEBRATE, 1, 1.2F);
				Vec3 ahead = p.position().add(p.getLookAngle().multiply(2, 0, 2)).add(0, 1.6, 0);
				showAll("confetti", at(ahead));
				drop(p.level(), ahead, new ItemStack(Items.CAKE));
				drop(p.level(), ahead, Gifts.roll(2, random));
			});
		}
	}
}
