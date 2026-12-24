package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/** A roller coaster like everybody has built one before: rails, planks, fences and minecarts. It grows in front of the train. */
public final class RollerCoaster extends Run {
	/** Blocks between two carts. */
	private static final double GAP = 1.6;
	/** How many rails lie in front of the train. */
	private static final int AHEAD = 30;
	private static final double RAIL = 0.0625;

	/** One rail, and the way a cart takes across it. */
	private record Cell(BlockPos rail, Vec3 in, Vec3 out, double begin) {
		double length() {
			return in.distanceTo(out);
		}
	}

	private static final class Cart {
		final ServerPlayer player;
		final Vec3 home;
		final int place;
		Minecart cart;
		Vec3 flight;

		Cart(ServerPlayer player, int place) {
			this.player = player;
			this.place = place;
			home = player == null ? null : player.position();
		}
	}

	private final List<Cell> track = new ArrayList<>();
	private final Deque<Character> plan = new ArrayDeque<>();
	private final List<Cart> carts = new ArrayList<>();
	private ServerLevel level;
	private BlockPos cursor;
	private Direction dir;
	private Direction first;
	/** -1 left of the first direction, 1 right of it. Never further, so the rails can not run into themselves. */
	private int turned;
	private double laid;
	private double s;
	private double v = 0.05;
	private boolean closed;
	private int flying;
	private int gifts;

	@Override
	protected void warn(int left) {
		if (cursor == null) prepare();
		if (cursor != null && every(4)) lay(1);
	}

	private void prepare() {
		List<ServerPlayer> all = players();
		if (all.isEmpty()) return;
		ServerPlayer p = all.getFirst();
		level = p.level();
		dir = first = Direction.fromYRot(p.getYRot());
		cursor = p.blockPosition().relative(dir, 2);
		plan("fffff");
		// The one hill everybody is afraid of.
		int up = Math.clamp(land(cursor, 40) + 22 - cursor.getY(), 22, Math.max(22, Math.min(40, level.getMaxY() - 20 - cursor.getY())));
		plan("u".repeat(up) + "fff" + "d".repeat(up - 7) + "ff");
	}

	private void plan(String what) {
		for (char c : what.toCharArray()) plan.add(c);
	}

	/** Highest ground on the next blocks. */
	private int land(BlockPos from, int far) {
		int best = level.getMinY() + 8;
		for (int i = 0; i <= far; i += 3) {
			BlockPos pos = from.relative(dir, i);
			if (level.isLoaded(pos)) best = Math.max(best, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()));
		}
		return best;
	}

	private void imagine() {
		int high = cursor.getY() - land(cursor, 26);
		if (high < 5) {
			plan("u".repeat(Math.min(24, 14 - high)) + "ff");
			return;
		}
		if (high > 26) {
			plan("d".repeat(high - 9) + "ff");
			return;
		}
		switch (random.nextInt(5)) {
			// Hops that lift one out of the seat.
			case 0 -> plan("uuuufddddfuuufdddf");
			case 1 -> turn();
			case 2 -> plan(random.nextBoolean() ? "lrlrlrlrff" : "rlrlrlrlff");
			case 3 -> plan("u".repeat(10) + "f" + "d".repeat(Math.min(high + 6, 16)) + "f");
			default -> {
				plan("ff");
				turn();
				plan("uuufddd");
			}
		}
	}

	/** Around the corner in small steps, that is what a wide curve looks like with rails. */
	private void turn() {
		int way = turned != 0 ? -turned : random.nextBoolean() ? 1 : -1;
		turned += way;
		plan(way > 0 ? "rlrlrlrf" : "lrlrlrlf");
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

	private void lay(int count) {
		for (int i = 0; i < count && !(closed && plan.isEmpty()); i++) {
			if (plan.isEmpty()) imagine();
			rail(plan.poll());
		}
	}

	private void rail(char what) {
		BlockPos pos = what == 'd' ? cursor.below() : cursor;
		Direction out = what == 'r' ? dir.getClockWise() : what == 'l' ? dir.getCounterClockWise() : dir;
		RailShape shape = what == 'u' ? ascending(dir) : what == 'd' ? ascending(dir.getOpposite()) : out != dir ? curve(dir.getOpposite(), out) : straight(dir);
		// Rooms for heads, also through a mountain.
		for (int up = 0; up <= 3; up++) for (int side = -1; side <= 1; side++) clear(pos.above(up).relative(out.getClockWise(), side));
		boolean powered = what == 'u';
		BlockState under = powered ? Blocks.REDSTONE_BLOCK.defaultBlockState() : what == 'd' || out != dir ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
		put(pos.below(), under);
		put(pos, powered ? Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, shape).setValue(PoweredRailBlock.POWERED, true) : Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape));
		if (track.size() % 6 == 0) support(pos.below(2));
		Vec3 middle = Vec3.atBottomCenterOf(pos).add(0, RAIL, 0);
		Vec3 in = middle.subtract(dir.getStepX() * 0.5, 0, dir.getStepZ() * 0.5).add(0, what == 'd' ? 1 : 0, 0);
		Vec3 end = middle.add(out.getStepX() * 0.5, what == 'u' ? 1 : 0, out.getStepZ() * 0.5);
		Cell cell = new Cell(pos, in, end, laid);
		track.add(cell);
		laid += cell.length();
		cursor = pos.relative(out).above(what == 'u' ? 1 : 0);
		dir = out;
		sound(level, middle, named("block.metal.place"), 1.2F, 0.8F + random.nextFloat() * 0.5F);
		sound(level, middle, named("block.wood.place"), 0.8F, 1.1F);
		farParticles(level, ParticleTypes.CLOUD, middle, 3, 0.25, 0.02);
		// Things hang over the rails now and then. Whoever drives through takes them along.
		if (track.size() > 40 && track.size() % 17 == 0) {
			var gift = Gifts.roll(++gifts % 5 == 0 ? 3 : 1 + random.nextInt(2), random);
			release(EntityTypes.ITEM, level, middle.add(0, 0.9, 0), item -> {
				item.setItem(gift);
				item.setNoGravity(true);
				item.setDeltaMovement(Vec3.ZERO);
				item.setGlowingTag(true);
			});
		}
	}

	private void clear(BlockPos pos) {
		BlockState there = level.getBlockState(pos);
		if (there.isAir() || there.hasBlockEntity() || there.getDestroySpeed(level, pos) < 0 || match.temp.contains(level, pos)) return;
		place(level, pos, Blocks.AIR.defaultBlockState(), 4000);
	}

	private void put(BlockPos pos, BlockState state) {
		if (level.getBlockState(pos).hasBlockEntity()) return;
		place(level, pos, state, 4000);
	}

	private void support(BlockPos top) {
		for (int i = 0; i < 48; i++) {
			BlockPos pos = top.below(i);
			BlockState there = level.getBlockState(pos);
			if (!level.isInWorldBounds(pos) || !there.canBeReplaced() || match.temp.contains(level, pos)) return;
			put(pos, Blocks.SPRUCE_FENCE.defaultBlockState());
		}
	}

	// ------------------------------------------------------------------ the ride

	@Override
	protected void start() {
		if (cursor == null) prepare();
		if (cursor == null) {
			endNow();
			return;
		}
		while (track.size() < AHEAD) lay(1);
		List<ServerPlayer> riders = players().stream().filter(p -> p.level() == level).toList();
		for (ServerPlayer p : riders) {
			carts.add(new Cart(p, carts.size()));
			sound(p, SoundEvents.IRON_DOOR_CLOSE, 1, 0.8F);
		}
		// The last cart is taken by somebody who did not ask for it.
		carts.add(new Cart(null, carts.size()));
		s = Math.min(4, 0.5 + (carts.size() - 1) * GAP);
		carts.forEach(this::board);
		match.markDirty();
	}

	private Vec3 spot(double at) {
		if (at <= 0) {
			Cell c = track.getFirst();
			return c.in.add(c.out.subtract(c.in).normalize().scale(at));
		}
		for (int i = cell(at); i < track.size(); i++) {
			Cell c = track.get(i);
			if (at <= c.begin + c.length()) return c.in.lerp(c.out, (at - c.begin) / c.length());
		}
		return track.getLast().out;
	}

	private int cell(double at) {
		int low = 0, high = track.size() - 1;
		while (low < high) {
			int mid = (low + high + 1) / 2;
			if (track.get(mid).begin <= at) low = mid;
			else high = mid - 1;
		}
		return low;
	}

	private double pos(Cart c) {
		return s - c.place * GAP;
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
				List<EntityType<? extends Entity>> guests = List.of(EntityTypes.PIG, EntityTypes.VILLAGER, EntityTypes.CHICKEN, EntityTypes.GOAT);
				Entity guest = spawn(choose(guests), level, at, e -> e.setPermanentlyInvulnerable(true));
				if (guest != null) guest.startRiding(c.cart, true, false);
			}
		}
		if (c.player == null) return;
		ServerPlayer p = c.player;
		if (p.level() != level || p.distanceToSqr(at) > 36) p.teleportTo(level, at.x, at.y, at.z, Set.of(), first.toYRot(), 5, true);
		p.stopRiding();
		p.startRiding(c.cart, true, false);
	}

	@Override
	protected void tick() {
		if (carts.isEmpty()) return;
		if (!closed && time > length - 190) {
			// The last ramp ends in the air.
			closed = true;
			plan.clear();
			plan("ff" + "d".repeat(Math.clamp(cursor.getY() - land(cursor, 26) - 4, 0, 14)) + "ff" + "uuuuuuuu");
		}
		if (cell(s) + AHEAD > track.size()) lay(3);
		roll();
		for (Cart c : carts) {
			if (c.player != null && (!c.player.isAlive() || c.player.hasDisconnected())) continue;
			if (c.cart == null || c.cart.isRemoved() || c.player != null && c.player.getVehicle() != c.cart) board(c);
			if (c.cart == null) continue;
			Vec3 at = spot(pos(c)), before = c.cart.position();
			if (closed && pos(c) >= laid - 0.05) {
				if (c.flight == null) {
					c.flight = Vec3.atLowerCornerOf(dir.getUnitVec3i()).scale(Math.max(0.9, v)).add(0, 0.95, 0);
					sound(c.cart, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.5F, 0.8F);
				}
				at = before.add(c.flight);
				c.flight = c.flight.multiply(0.99, 1, 0.99).add(0, -0.05, 0);
				farParticles(level, ParticleTypes.FIREWORK, before, 6, 0.2, 0.05);
			}
			c.cart.setDeltaMovement(Vec3.ZERO);
			c.cart.setPos(at);
			if (c.player != null) {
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
		if (closed && s >= laid - 0.05 && ++flying > 46) endNow();
	}

	/** Rolls down faster than up, and powered rails pull it over the top. */
	private void roll() {
		Cell c = track.get(cell(s));
		double slope = (c.out.y - c.in.y) / c.length();
		v += -slope * 0.045 - (v - 0.78) * 0.014;
		boolean chain = s < 40 && slope > 0;
		v = Math.clamp(v, chain ? 0.42 : 0.55, 1.6);
		if (time < 20) v = 0.06;
		s = Math.min(s + v, laid);
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return carts.stream().anyMatch(c -> c.player == player) ? 0 : amount;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		for (Cart c : carts) if (c.player == viewer && c.cart != null) tag.putInt("cart", c.cart.getId());
	}

	@Override
	protected void stop() {
		if (level != null && cursor != null) for (Cell c : track)
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(c.rail).inflate(1), ItemEntity::isNoGravity)) item.discard();
		for (Cart c : carts) {
			ServerPlayer p = c.player;
			if (p == null || p.hasDisconnected() || !p.isAlive()) continue;
			p.stopRiding();
			p.teleportTo(level, c.home.x, c.home.y, c.home.z, Set.of(), p.getYRot(), 0, true);
			softLanding(p, 100);
			particles(level, ParticleTypes.POOF, c.home.add(0, 0.5, 0), 12, 0.3, 0.05);
			sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7F, 1.2F);
		}
	}
}
