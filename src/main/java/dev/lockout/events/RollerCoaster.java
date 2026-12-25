package dev.lockout.events;

import dev.lockout.core.Tracks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A roller coaster of one's own for everybody, made of real rails. It grows in front of the train, always to where its
 * rider looks. {@link Tracks} plans the way and keeps the tracks apart, {@link CoasterStyle} says what they look like.
 */
public final class RollerCoaster extends Run {
	/** Blocks between two carts. */
	private static final double GAP = 1.6;
	/** Ticks the track stands after the ride. */
	private static final int STAYS = 600;
	private static final double RAIL = 0.0625;
	/** What is beside a rail waits until so many more are laid. Until then nobody knows where the track leads. */
	private static final int LATER = 4;
	/** Ticks before the end in which the tracks look for a place to throw everybody out. */
	private static final int HOME = 260;
	/** So deep below the ground one can steer. */
	private static final int DEEP = 24;

	/** One rail, and the way a cart takes across it. */
	private record Cell(Tracks.Rail rail, BlockPos pos, Vec3 in, Vec3 out, double begin) {
		double length() {
			return in.distanceTo(out);
		}
	}

	private static final class Cart {
		/** Null for the guest. */
		final ServerPlayer player;
		final int place;
		Minecart cart;
		Vec3 flight;
		/** Already thrown out at the end. */
		boolean out;

		Cart(ServerPlayer player, int place) {
			this.player = player;
			this.place = place;
		}
	}

	private final List<Ride> rides = new ArrayList<>();
	private ServerLevel level;
	private Tracks tracks;
	private int flying;
	/** Every block of all tracks, in the order they were built. */
	private final Set<BlockPos> built = new LinkedHashSet<>();
	/** What may be taken away again when a track has to go through: windows and pillars. */
	private final Set<BlockPos> weak = new HashSet<>();

	@Override
	protected void warn(int left) {
		if (tracks == null) prepare();
		// Only the first hill. What comes after it is up to the rider.
		if (left % 4 == 0) rides.stream().filter(r -> r.cells.size() < r.track.rails().size()).forEach(r -> r.build(1));
	}

	private void prepare() {
		List<ServerPlayer> all = players();
		if (all.isEmpty()) return;
		level = all.getFirst().level();
		tracks = new Tracks(new Ground());
		List<CoasterStyle> styles = new ArrayList<>(List.of(CoasterStyle.values()));
		// Everybody gets another one, as long as there are enough of them.
		for (int i = styles.size() - 1; i > 0; i--) Collections.swap(styles, i, random.nextInt(i + 1));
		List<ServerPlayer> before = new ArrayList<>();
		for (ServerPlayer p : all) {
			if (p.level() != level) continue;
			// Who stands together starts side by side.
			Direction dir = Direction.fromYRot(p.getYRot());
			for (Ride r : rides) if (r.player.distanceToSqr(p) < 64 * 64) {
				dir = r.first;
				break;
			}
			BlockPos from = p.blockPosition().relative(dir, 2);
			int up = 18;
			for (int i = 0; i <= 40; i += 3) up = Math.max(up, land(from.getX() + dir.getStepX() * i, from.getZ() + dir.getStepZ() * i) + 18 - from.getY());
			// The one hill everybody is afraid of. From its top on it goes where one looks.
			up = Math.clamp(Math.min(up, level.getMaxY() - 40 - from.getY()), 6, 36);
			Tracks.Track track = tracks.begin(from.getX(), from.getY(), from.getZ(), dir.get2DDataValue(), "fffff" + "u".repeat(up) + "fff", this::land);
			if (track != null) rides.add(new Ride(p, dir, track, styles.get(rides.size() % styles.size())));
		}
	}

	private int land(int x, int z) {
		return level.isLoaded(new BlockPos(x, 64, z)) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : level.getMinY() + 8;
	}

	private final class Ground implements Tracks.World {
		@Override
		public int floor(int x, int z) {
			int land = RollerCoaster.this.land(x, z), lowest = level.getMinY() + 10;
			if (!level.isLoaded(new BlockPos(x, 64, z))) return lowest;
			return Math.max(lowest, level.getFluidState(new BlockPos(x, land - 1, z)).isEmpty() ? land - DEEP : land + 2);
		}

		@Override
		public int land(int x, int z) {
			return RollerCoaster.this.land(x, z);
		}

		@Override
		public int ceiling() {
			return level.getMaxY() - 20;
		}

		@Override
		public boolean blocked(int x, int y, int z) {
			BlockPos middle = new BlockPos(x, y, z);
			if (!level.getWorldBorder().isWithinBounds(middle) || y <= level.getMinY() + 6) return true;
			if (!level.isLoaded(middle)) return false;
			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 3, 1))) {
				BlockState there = level.getBlockState(pos);
				if (!there.isAir() && (there.hasBlockEntity() || there.getDestroySpeed(level, pos) < 0)) return true;
			}
			return false;
		}
	}

	private static RailShape straight(Direction d) {
		return d.getAxis() == Direction.Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
	}

	private static RailShape ascending(Direction d) {
		return switch (d) {
			case EAST -> RailShape.ASCENDING_EAST;
			case WEST -> RailShape.ASCENDING_WEST;
			case NORTH -> RailShape.ASCENDING_NORTH;
			default -> RailShape.ASCENDING_SOUTH;
		};
	}

	private static RailShape curve(Direction a, Direction b) {
		boolean south = a == Direction.SOUTH || b == Direction.SOUTH, east = a == Direction.EAST || b == Direction.EAST;
		return south ? east ? RailShape.SOUTH_EAST : RailShape.SOUTH_WEST : east ? RailShape.NORTH_EAST : RailShape.NORTH_WEST;
	}

	/** The track, the train and the rider who steers it. */
	private final class Ride {
		final ServerPlayer player;
		final Direction first;
		final Tracks.Track track;
		final CoasterStyle style;
		final List<Cell> cells = new ArrayList<>();
		final List<Cart> carts = new ArrayList<>();
		double laid;
		double s;
		double v = 0.05;
		/** No more rails after the last planned one. */
		boolean closed;
		private boolean finished;
		int gifts;
		int pillared;

		Ride(ServerPlayer player, Direction first, Tracks.Track track, CoasterStyle style) {
			this.player = player;
			this.first = first;
			this.track = track;
			this.style = style;
			carts.add(new Cart(player, 0));
			// The last cart is taken by somebody who did not ask for it.
			carts.add(new Cart(null, 1));
		}

		boolean gone() {
			return !player.isAlive() || player.hasDisconnected() || player.level() != level;
		}

		/** Everybody is out, or nobody is left who could be. */
		boolean over() {
			return gone() || closed && carts.stream().allMatch(c -> c.flight != null);
		}

		// -------------------------------------------------------------- building

		boolean complete() {
			return closed && cells.size() == track.rails().size();
		}

		void build(int count) {
			for (int i = 0; i < count && !complete(); i++) {
				if (cells.size() == track.rails().size()) plan();
				if (cells.size() < track.rails().size()) rail(track.rails().get(cells.size()));
			}
			if (!complete() || finished) return;
			finished = true;
			for (int i = Math.max(0, cells.size() - LATER); i < cells.size(); i++) beside(i);
			// The last rail points into the air and still has to lean on something.
			Cell end = cells.getLast();
			if (end.rail.kind() == 'u') put(end.pos.relative(Direction.from2DDataValue(end.rail.out())), state(style.wall));
		}

		private void plan() {
			boolean home = time > length - HOME;
			if (home && track.ramp()) {
				closed = true;
				return;
			}
			// Straight ahead means a little up and down as well, nobody holds his head that still.
			float pitch = player.getXRot();
			double grade = pitch < -8 ? (-pitch - 8) / 30 : pitch > 20 ? (20 - pitch) / 30 : 0;
			// Without a way out the ride ends here, and the train flies on without rails.
			if (!track.steer(player.getYRot(), home ? track.home() : Math.clamp(grade, -1, 1))) closed = true;
		}

		private void rail(Tracks.Rail r) {
			BlockPos pos = new BlockPos(r.x(), r.y(), r.z());
			Direction dir = Direction.from2DDataValue(r.dir()), out = Direction.from2DDataValue(r.out());
			char what = r.kind();
			RailShape shape = what == 'u' ? ascending(dir) : what == 'd' ? ascending(dir.getOpposite()) : out != dir ? curve(dir.getOpposite(), out) : straight(dir);
			// Room for heads, also through a mountain.
			for (BlockPos room : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 3, 1))) clear(room.immutable());
			for (BlockPos edge : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 4, 2))) seal(edge.immutable(), state(style.window));
			boolean powered = what == 'u';
			put(pos.below(), powered ? Blocks.REDSTONE_BLOCK.defaultBlockState() : state(out != dir ? style.wall : style.bed(r.index(), what == 'd')));
			put(pos, powered ? Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, shape).setValue(PoweredRailBlock.POWERED, true) : Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape));
			Vec3 middle = Vec3.atBottomCenterOf(pos).add(0, RAIL, 0);
			Vec3 in = middle.subtract(dir.getStepX() * 0.5, 0, dir.getStepZ() * 0.5).add(0, what == 'd' ? 1 : 0, 0);
			Vec3 end = middle.add(out.getStepX() * 0.5, what == 'u' ? 1 : 0, out.getStepZ() * 0.5);
			Cell cell = new Cell(r, pos, in, end, laid);
			cells.add(cell);
			laid += cell.length();
			if (style.step > 0 && r.index() - pillared >= style.step && what != 'l' && what != 'r') pillar(cell);
			if (cells.size() > LATER) beside(cells.size() - 1 - LATER);
			sound(level, middle, named("block.metal.place"), 1.2F, 0.8F + random.nextFloat() * 0.5F);
			sound(level, middle, named("block.wood.place"), 0.8F, 1.1F);
			farParticles(level, ParticleTypes.CLOUD, middle, 3, 0.25, 0.02);
			// Things hang over the rails now and then. Whoever drives through takes them along.
			if (cells.size() > 40 && cells.size() % 48 == 0) {
				var gift = Gifts.roll(++gifts % 3 == 0 ? 3 : 1 + random.nextInt(2), random);
				release(EntityTypes.ITEM, level, middle.add(0, 0.9, 0), item -> {
					item.setItem(gift);
					item.setNoGravity(true);
					item.setDeltaMovement(Vec3.ZERO);
					item.setGlowingTag(true);
				});
			}
		}

		private void pillar(Cell c) {
			int deep = 0;
			while (deep < 48 && open(c.pos.below(2 + deep))) deep++;
			if (deep == 0 || !track.pillar(c.rail, c.pos.getY() - 2 - deep)) return;
			pillared = c.rail.index();
			for (int i = 0; i < deep; i++) {
				int at = i;
				style.pillar(new Around(c) {
					@Override
					public void set(int side, int up, String block) {
						BlockPos pos = place(side, up - 2 - at);
						if (!open(pos)) return;
						put(pos, solid(block));
						weak.add(pos);
					}
				}, i);
			}
		}

		private boolean open(BlockPos pos) {
			return level.isInWorldBounds(pos) && level.getBlockState(pos).canBeReplaced() && !match.temp.contains(level, pos);
		}

		private void beside(int i) {
			Cell c = cells.get(i);
			if (c.rail.kind() == 'l' || c.rail.kind() == 'r') return;
			style.beside(new Around(c) {
				@Override
				public void set(int side, int up, String block) {
					BlockPos pos = place(side, up);
					if (open(pos) && !driven(pos, i)) put(pos, solid(block));
				}
			}, i);
		}

		/** Whether the train comes through here shortly before or after a rail. */
		private boolean driven(BlockPos pos, int i) {
			for (int k = Math.max(0, i - 8); k < Math.min(cells.size(), i + 9); k++) {
				BlockPos rail = cells.get(k).pos;
				int up = pos.getY() - rail.getY();
				if (Math.abs(pos.getX() - rail.getX()) <= 1 && Math.abs(pos.getZ() - rail.getZ()) <= 1 && up >= 0 && up <= 3) return true;
			}
			return false;
		}

		// -------------------------------------------------------------- the ride

		void begin() {
			build(24);
			s = 0.5 + GAP;
			carts.forEach(this::board);
			sound(player, SoundEvents.IRON_DOOR_CLOSE, 1, 0.8F);
		}

		private Vec3 spot(double at) {
			if (at <= 0) {
				Cell c = cells.getFirst();
				return c.in.add(c.out.subtract(c.in).normalize().scale(at));
			}
			for (int i = cell(at); i < cells.size(); i++) {
				Cell c = cells.get(i);
				if (at <= c.begin + c.length()) return c.in.lerp(c.out, (at - c.begin) / c.length());
			}
			return cells.getLast().out;
		}

		private int cell(double at) {
			int low = 0, high = cells.size() - 1;
			while (low < high) {
				int mid = (low + high + 1) / 2;
				if (cells.get(mid).begin <= at) low = mid;
				else high = mid - 1;
			}
			return low;
		}

		private double pos(Cart c) {
			return s - c.place * GAP;
		}

		private Vec3 ahead() {
			return Vec3.atLowerCornerOf(Direction.from2DDataValue(cells.getLast().rail.out()).getUnitVec3i());
		}

		private void board(Cart c) {
			Vec3 at = spot(pos(c));
			if (c.cart == null || c.cart.isRemoved()) {
				c.cart = spawn(EntityTypes.MINECART, level, at, m -> {
					m.setPermanentlyInvulnerable(true);
					m.setYRot(first.toYRot() + 90);
				});
				if (c.cart == null) return;
				if (c.player == null) {
					Entity guest = spawn(style.guest, level, at, e -> e.setPermanentlyInvulnerable(true));
					if (guest != null) guest.startRiding(c.cart, true, false);
				}
			}
			if (c.player == null) return;
			ServerPlayer p = c.player;
			if (p.level() != level || p.distanceToSqr(at) > 36) p.teleportTo(level, at.x, at.y, at.z, Set.of(), first.toYRot(), 5, true);
			p.stopRiding();
			p.startRiding(c.cart, true, false);
		}

		void tick() {
			if (gone()) return;
			// Only as far ahead as needed at this speed, so that it reacts quickly to the eyes.
			int need = cell(s) + 8 + (int) (v * 8) - cells.size();
			if (need > 0) build(Math.min(3, need));
			roll();
			for (Cart c : carts) {
				if (!c.out && (c.cart == null || c.cart.isRemoved() || c.player != null && c.player.getVehicle() != c.cart)) board(c);
				if (c.cart == null) continue;
				Vec3 at = spot(pos(c)), before = c.cart.position();
				if (complete() && pos(c) >= laid - 0.05) {
					if (c.flight == null) {
						c.flight = ahead().scale(Math.max(0.9, v)).add(0, 0.95, 0);
						sound(c.cart, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.5F, 0.8F);
						if (c.player != null) kick(c);
					}
					at = before.add(c.flight);
					c.flight = c.flight.multiply(0.99, 1, 0.99).add(0, -0.05, 0);
					farParticles(level, ParticleTypes.FIREWORK, before, 6, 0.2, 0.05);
				}
				c.cart.setDeltaMovement(Vec3.ZERO);
				c.cart.setPos(at);
				if (c.player != null && !c.out) {
					c.player.fallDistance = 0;
					// The game would explain how to get off. There is no getting off.
					if (time < 12) c.player.sendOverlayMessage(net.minecraft.network.chat.Component.empty());
					for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, c.cart.getBoundingBox().inflate(1.3, 1.5, 1.3), ItemEntity::isNoGravity)) {
						Gifts.hand(c.player, item.getItem().copy());
						item.discard();
						sound(c.player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.9F, 1.2F);
						particles(level, ParticleTypes.WAX_ON, item.position(), 10, 0.3, 0.6);
					}
				}
			}
			if (v > 0.9 && every(3)) for (int i = 0; i < 2; i++) farParticles(level, ParticleTypes.ELECTRIC_SPARK, spot(s - 0.4), 4, 0.35, 0.3);
		}

		/** Out of the seat, over the end of the rails and on in the same direction. The cart falls behind. */
		void kick(Cart c) {
			ServerPlayer p = c.player;
			c.out = true;
			Vec3 ahead = ahead(), at = c.cart.position().add(ahead.scale(0.8)).add(0, 0.8, 0);
			// Nobody is left behind in a tunnel that is about to close.
			int land = land((int) Math.floor(at.x), (int) Math.floor(at.z));
			if (land > at.y + 3) at = new Vec3(at.x, land + 1, at.z);
			p.stopRiding();
			p.teleportTo(level, at.x, at.y, at.z, Set.of(), p.getYRot(), p.getXRot(), true);
			launch(p, ahead.scale(Math.max(1.5, v * 1.35)).add(0, 0.95, 0));
			featherLanding(p, 300);
			sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7F, 1.2F);
			sound(p, named("block.slime_block.break"), 1, 0.7F);
		}

		/** Rolls down faster than up, and powered rails pull it over the top. */
		private void roll() {
			Cell c = cells.get(cell(s));
			double slope = (c.out.y - c.in.y) / c.length();
			v += -slope * 0.045 - (v - 0.78) * 0.014;
			boolean chain = s < 40 && slope > 0;
			v = Math.clamp(v, chain ? 0.42 : 0.55, 1.6);
			if (time < 20) v = 0.06;
			// The first cart flies on, the guest still has to get to the end.
			s = complete() ? s + v : Math.min(s + v, laid);
		}
	}

	/** Sideways and up from a rail, seen in the direction of travel. */
	private abstract class Around implements CoasterStyle.Site {
		private final Cell cell;

		Around(Cell cell) {
			this.cell = cell;
		}

		BlockPos place(int side, int up) {
			return cell.pos.above(up).relative(Direction.from2DDataValue(cell.rail.dir()).getClockWise(), side);
		}

		@Override
		public boolean chance(int of) {
			return random.nextInt(of) == 0;
		}
	}

	/** Leaves would wither without a tree. */
	private static BlockState solid(String block) {
		BlockState state = state(block);
		return state.hasProperty(LeavesBlock.PERSISTENT) ? state.setValue(LeavesBlock.PERSISTENT, true) : state;
	}

	private void clear(BlockPos pos) {
		BlockState there = level.getBlockState(pos);
		if (there.isAir() || there.hasBlockEntity() || there.getDestroySpeed(level, pos) < 0) return;
		if (match.temp.contains(level, pos) && !weak.remove(pos)) return;
		place(level, pos, Blocks.AIR.defaultBlockState(), 4000);
		built.add(pos);
	}

	/** Water and lava stay outside. */
	private void seal(BlockPos pos, BlockState window) {
		if (level.getFluidState(pos).isEmpty() || match.temp.contains(level, pos)) return;
		put(pos, window);
		weak.add(pos);
	}

	private void put(BlockPos pos, BlockState state) {
		if (level.getBlockState(pos).hasBlockEntity()) return;
		weak.remove(pos);
		place(level, pos, state, 4000);
		// A rail lays itself flat when nothing comes after it yet. It keeps the shape it was planned with.
		if (level.getBlockState(pos) != state && level.getBlockState(pos).is(state.getBlock())) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		built.add(pos);
	}

	// ------------------------------------------------------------------ the event

	@Override
	protected void start() {
		if (tracks == null) prepare();
		rides.removeIf(Ride::gone);
		if (rides.isEmpty()) {
			endNow();
			return;
		}
		rides.forEach(Ride::begin);
		match.markDirty();
	}

	@Override
	protected void tick() {
		if (rides.isEmpty()) return;
		rides.forEach(Ride::tick);
		// Over when the last one is out and has had a moment to fly.
		if (rides.stream().allMatch(Ride::over) && ++flying > 30) endNow();
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return ride(player) != null ? 0 : amount;
	}

	private Ride ride(ServerPlayer player) {
		for (Ride r : rides) if (r.player == player) return r;
		return null;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		Ride r = ride(viewer);
		if (r == null) return;
		tag.putString("style", r.style.name().toLowerCase(java.util.Locale.ROOT));
		if (r.carts.getFirst().cart != null) tag.putInt("cart", r.carts.getFirst().cart.getId());
	}

	@Override
	protected void stop() {
		// Half a minute to look at it, then it goes piece by piece, from the beginning to the end.
		int n = 0, last = STAYS;
		for (BlockPos pos : built) match.temp.until(level, pos, last = STAYS + n++ * 60 / Math.max(1, built.size()));
		for (Ride r : rides) {
			for (Cell c : r.cells) for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(c.pos).inflate(1), ItemEntity::isNoGravity)) item.discard();
			if (r.gone()) continue;
			// Stopped halfway: out as well, right where the train is.
			Cart c = r.carts.getFirst();
			if (!c.out && c.cart != null) r.kick(c);
			// Also for those who climb up again and stand on it when it goes.
			softLanding(r.player, last + 200);
		}
	}
}
