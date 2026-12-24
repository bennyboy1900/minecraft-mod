package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Rails that lay themselves around the landscape in one big circle, and everybody sits in the train. */
public final class RollerCoaster extends Run {
	/** Blocks between two carts. */
	public static final double GAP = 4;
	private static final double RADIUS = 88;

	private static final class Rider {
		final ServerPlayer player;
		final Vec3 home;
		final int place;
		Display.BlockDisplay seat;
		double off;
		int rings;
		int next;
		int streak;

		Rider(ServerPlayer player, int place) {
			this.player = player;
			this.place = place;
			home = player.position();
		}
	}

	/** A point of the track before it becomes one: along the circle, to its side, and how high. */
	private record Plan(double along, double side, double y) {
	}

	private final Track track = new Track();
	private final List<Rider> riders = new ArrayList<>();
	private final Deque<Plan> plans = new ArrayDeque<>();
	private final Set<BlockPos> carved = new HashSet<>();
	private ServerLevel level;
	private Vec3 begin;
	private Vec3 heart;
	private double angle;
	private int turn;
	private long seed;
	private double along;
	private double height;
	private double side;
	private int part;
	private int cleared;
	private double s;
	private double v = 0.05;
	private boolean arriving;

	@Override
	protected void warn(int left) {
		if (begin == null) prepare();
		if (begin != null) lay();
	}

	private void prepare() {
		List<ServerPlayer> all = players();
		if (all.isEmpty()) return;
		ServerPlayer first = all.getFirst();
		level = first.level();
		seed = random.nextInt(100000);
		turn = random.nextBoolean() ? 1 : -1;
		begin = first.position().add(0, 0.6, 0);
		double yaw = Math.toRadians(-first.getYRot());
		Vec3 ahead = new Vec3(Math.sin(yaw), 0, Math.cos(yaw)), right = new Vec3(-ahead.z, 0, ahead.x);
		heart = begin.add(right.scale(RADIUS * turn));
		Vec3 out = begin.subtract(heart);
		angle = Math.atan2(out.x, out.z);
		height = begin.y;
		// Behind the start, then straight on until the chain takes over.
		plan(-8, 0, height);
		plan(0, 0, height);
		plan(8, 0, height);
		plan(15, 0, height + 1);
		along = 15;
		data.putLong("seed", seed);
	}

	private void plan(double along, double side, double y) {
		plans.add(new Plan(along, side, y));
	}

	private Vec3 at(double along, double side) {
		double a = angle + turn * -along / RADIUS;
		// Side is positive towards the outside of the circle.
		return new Vec3(heart.x + Math.sin(a) * (RADIUS + side), 0, heart.z + Math.cos(a) * (RADIUS + side));
	}

	/** Highest ground around a point, or what it was before if nobody has been there yet. */
	private double ground(double along) {
		Vec3 p = at(along, 0);
		double best = -999;
		for (int d = -1; d <= 1; d++) {
			Vec3 q = at(along + d * 4, d * 2);
			BlockPos pos = BlockPos.containing(q.x, 0, q.z);
			if (level.isLoaded(pos)) best = Math.max(best, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()));
		}
		return best < -900 ? height - 6 : Math.max(best, level.getMinY() + 10);
	}

	private boolean known(double along) {
		Vec3 p = at(along, 0);
		return level.isLoaded(BlockPos.containing(p.x, 0, p.z));
	}

	/** Thinks of the next piece, and lays rails as far as the train will see. */
	private void lay() {
		boolean added = false;
		for (int i = 0; i < 3 && !track.closed() && track.length() < s + 150; i++) {
			if (plans.isEmpty()) {
				// Waits for the land in front, unless the train is already close.
				if (!known(along + 30) && track.length() > s + 60) break;
				imagine();
			}
			if (plans.isEmpty()) {
				track.close();
				added = true;
				break;
			}
			Plan p = plans.poll();
			Vec3 where = at(p.along, p.side);
			track.add(new Vec3(where.x, p.y, where.z));
			added = true;
		}
		if (!added) return;
		carve();
		match.markDirty();
	}

	private void imagine() {
		double full = Math.PI * 2 * RADIUS;
		if (part == 0) {
			// Up on the chain, and then the one thing everybody is afraid of.
			double land = height;
			for (int d = 0; d < 70; d += 10) if (known(along + d)) land = Math.max(land, ground(along + d));
			double top = Math.min(level.getMaxY() - 12, Math.max(height + 32, land + 26));
			int steps = (int) Math.ceil((top - height) / 6.5);
			for (int i = 1; i <= steps; i++) plan(along + i * 6.2, 0, height + 1 + (top - height) * i / steps);
			along += steps * 6.2;
			track.lift = 0;
			plan(along + 5, 0, top + 2.4);
			plan(along + 9.5, 0, top + 1.6);
			double floor = ground(along + 13) + 7;
			for (double y = top - 5; y > floor + 9; y -= 7) plan(along + 12, 0, y);
			plan(along + 12.4, 0, floor + 7);
			plan(along + 16, 0, floor + 1.4);
			plan(along + 24, 0, floor);
			along += 24;
			height = floor;
			part++;
			return;
		}
		double left = full - along;
		if (left < 74) {
			if (arriving) return;
			arriving = true;
			// Home again, from behind to where it all began.
			double from = height, to = begin.y;
			for (int i = 1; i <= 7; i++) {
				double t = i / 8.0;
				plan(along + (left - 1) * t, side * (1 - t), Math.max(from + (to - from) * t * t * (3 - 2 * t), Math.min(from, ground(along + left * t) + 4) * (1 - t) + to * t));
			}
			plan(full - 1, 0, to);
			plan(full + 5, 0, to);
			return;
		}
		int what = part++ == 2 ? 1 : random.nextInt(6);
		switch (what) {
			case 0 -> hill();
			case 1 -> loop();
			case 2, 3 -> swerve();
			default -> run(3 + random.nextInt(3));
		}
	}

	/** Follows the land. What is too steep to climb is a tunnel, and what falls away is a dive. */
	private void run(int pieces) {
		for (int i = 0; i < pieces; i++) {
			along += 8;
			double want = ground(along) + 5 + 4 * Math.sin(part * 1.7 + i);
			height = Math.clamp(want, height - 9, height + 2.6);
			side *= 0.6;
			plan(along, side, height);
		}
	}

	private void hill() {
		double low = Math.max(height, Math.min(height + 4, ground(along + 14) + 5));
		plan(along + 8, side, low + 6);
		plan(along + 15, side, low + 10);
		plan(along + 22, side, low + 6);
		along += 30;
		height = Math.max(low - 3, Math.min(low, ground(along) + 5));
		plan(along, side, height);
	}

	private void swerve() {
		double way = random.nextBoolean() ? 1 : -1;
		for (int i = 0; i < 4; i++) {
			along += 9.5;
			height = Math.clamp(ground(along) + 6, height - 4, height + 2);
			side = i == 3 ? 0 : way * (i % 2 == 0 ? 7.5 : -7.5);
			plan(along, side, height);
		}
	}

	private void loop() {
		double land = Math.max(ground(along + 12), ground(along + 20)) + 5;
		height = Math.clamp(land, height - 3, height + 3);
		plan(along + 9, side, height);
		double r = 8.5, middle = along + 18;
		// Moves aside while it turns, otherwise it would run into itself.
		for (int i = 0; i <= 8; i++) {
			double a = Math.PI * 2 * i / 8;
			plan(middle + Math.sin(a) * r * (i < 4 ? 1 : 0.95), side + i * 0.8 - 0.8, height + r * 1.12 * (1 - Math.cos(a)));
		}
		side += 5.6;
		along = middle + 10;
		plan(along, side, height);
		along += 9;
		side *= 0.4;
		plan(along, side, height);
	}

	/** Makes room. Everything comes back when the train is long gone. */
	private void carve() {
		int until = (int) (track.length() / Track.GRID);
		for (; cleared < until; cleared++) {
			double at = cleared * Track.GRID;
			Vec3 up = track.up(at), right = track.right(at), p = track.spot(at);
			for (double x = -4; x <= 4; x += 0.6) for (double y = -1; y <= 4.2; y += 0.6) {
				if (y > 3 && Math.abs(x) > 3) continue;
				BlockPos pos = BlockPos.containing(p.add(right.scale(x)).add(up.scale(y)));
				if (!carved.add(pos)) continue;
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) continue;
				place(level, pos, Blocks.AIR.defaultBlockState(), 2400);
			}
		}
		if (track.lift == 0 && part > 0) {
			// Highest point that is finished: that is where the chain lets go.
			double best = 0, high = -999;
			for (double d = 10; d < track.length(); d++) if (track.spot(d).y > high + 0.01) {
				high = track.spot(d).y;
				best = d;
			}
			if (best < track.length() - 6) track.lift = best + 1;
		}
	}

	@Override
	protected void start() {
		if (begin == null) prepare();
		if (begin == null) {
			endNow();
			return;
		}
		for (int i = 0; i < 14; i++) lay();
		int i = 0;
		for (ServerPlayer p : players()) {
			if (p.level() != level) continue;
			Rider r = new Rider(p, i++);
			riders.add(r);
			board(r);
			sound(p, SoundEvents.IRON_DOOR_CLOSE, 1, 0.8F);
		}
		s = 1 + (riders.size() - 1) * GAP;
		match.markDirty();
	}

	private void board(Rider r) {
		Vec3 at = place(r);
		if (r.seat == null || r.seat.isRemoved()) {
			r.seat = spawn(EntityTypes.BLOCK_DISPLAY, level, at, d -> d.setPosRotInterpolationDuration(2));
			if (r.seat == null) return;
		}
		if (r.player.level() != level || r.player.distanceToSqr(at) > 64) r.player.teleportTo(level, at.x, at.y, at.z, Set.of(), r.player.getYRot(), 0, true);
		r.player.stopRiding();
		r.player.startRiding(r.seat, true, false);
	}

	private double pos(Rider r) {
		return Math.max(0, s - r.place * GAP);
	}

	private Vec3 place(Rider r) {
		double d = pos(r);
		return track.spot(d).add(track.right(d).scale(r.off)).add(track.up(d).scale(0.55));
	}

	@Override
	protected void tick() {
		if (riders.isEmpty()) return;
		lay();
		v = track.roll(s, v);
		s = Math.min(s + v, track.length());
		for (Rider r : riders) {
			ServerPlayer p = r.player;
			if (!p.isAlive() || p.hasDisconnected()) continue;
			if (r.seat == null || r.seat.isRemoved() || p.getVehicle() != r.seat) board(r);
			Vec3 at = place(r);
			r.seat.setPos(at.x, at.y, at.z);
			p.fallDistance = 0;
			// The game would explain how to get off. There is no getting off.
			if (time < 12) p.sendOverlayMessage(net.minecraft.network.chat.Component.empty());
			rings(r);
		}
		if (track.closed() && s >= track.length() - 1.5) endNow();
	}

	private void rings(Rider r) {
		double d = pos(r);
		while (true) {
			Track.Ring ring = track.ring(r.next, seed);
			if (ring.s() > d || ring.s() > track.length() - 40) return;
			boolean hit = Math.abs(ring.off() - r.off) < 1.05;
			CompoundTag tag = new CompoundTag();
			tag.putInt("ring", r.next++);
			tag.putBoolean("hit", hit);
			if (hit) {
				r.rings++;
				r.streak++;
				// Every fourth one in a row is worth more.
				ItemStack gift = Gifts.roll(r.streak % 8 == 0 ? 3 : r.streak % 4 == 0 ? 2 : 1, random);
				tag.store("item", ItemStack.CODEC, match.server.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), gift);
				Gifts.hand(r.player, gift.copy());
				sound(r.player, SoundEvents.NOTE_BLOCK_CHIME.value(), 1, (float) Math.pow(2, Math.min(12, r.streak - 1) / 12.0));
				sound(r.player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.2F);
			} else r.streak = 0;
			tag.putInt("streak", r.streak);
			tag.putInt("count", r.rings);
			show(r.player, "ring", tag);
		}
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.equals("steer")) return;
		for (Rider r : riders) if (r.player == player) r.off = Math.clamp(value / 100.0, -Track.WIDE, Track.WIDE);
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return riders.stream().anyMatch(r -> r.player == player) ? 0 : amount;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		int[] points = new int[track.knots().size() * 3];
		for (int i = 0; i < track.knots().size(); i++) {
			Vec3 k = track.knots().get(i);
			points[i * 3] = (int) Math.round(k.x * 16);
			points[i * 3 + 1] = (int) Math.round(k.y * 16);
			points[i * 3 + 2] = (int) Math.round(k.z * 16);
		}
		tag.put("points", new IntArrayTag(points));
		tag.putBoolean("closed", track.closed());
		tag.putDouble("lift", track.lift);
		tag.putIntArray("riders", riders.stream().mapToInt(r -> r.player.getId()).toArray());
	}

	@Override
	protected void stop() {
		for (Rider r : riders) {
			ServerPlayer p = r.player;
			if (p.hasDisconnected() || !p.isAlive()) continue;
			p.stopRiding();
			p.teleportTo(level, r.home.x, r.home.y, r.home.z, Set.of(), p.getYRot(), 0, true);
			softLanding(p, 100);
			particles(level, ParticleTypes.POOF, r.home.add(0, 0.5, 0), 12, 0.3, 0.05);
		}
	}
}
