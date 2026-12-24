package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Legs, hands and sense of direction for a body without a brain of its own. Finds ways like a player would: walks,
 * jumps, swims, opens doors and, if allowed, digs through walls, builds bridges and towers up. Everything it changes
 * in the world grows back later.
 */
final class Bot {
	private static final double NEVER = 1e9;
	private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

	private static final class Node {
		final BlockPos pos;
		Node from;
		double cost = NEVER;
		double guess;
		boolean done;

		Node(BlockPos pos) {
			this.pos = pos;
		}
	}

	private record Open(Node node, double rank) {
	}

	final LivingEntity body;
	private final Run run;
	/** 0.1 walks and 0.13 sprints like a player. */
	double speed = 0.1;
	boolean dig;
	/** What it builds with, null if it can not. */
	BlockState material;
	/** Blocks left to build with. */
	int blocks = Integer.MAX_VALUE;
	int drop = 3;
	int digging = 6;
	/** Ticks until the world is as it was. */
	int heals = 900;

	private Vec3 goal;
	private double near;
	private List<BlockPos> path = List.of();
	private int step;
	private int planned = -100;
	private Vec3 plannedFor = Vec3.ZERO;
	private Vec3 mark = Vec3.ZERO;
	private int stuck;
	private BlockPos breaking;
	private int progress;
	private int time;
	private Vec3 look;
	/** Degrees the head turns per tick at most. */
	float turn = 28;

	Bot(Run run, LivingEntity body) {
		this.run = run;
		this.body = body;
		var water = body.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
		if (water != null) water.setBaseValue(0.6);
	}

	ServerLevel level() {
		return (ServerLevel) body.level();
	}

	void go(Vec3 to, double near) {
		goal = to;
		this.near = near;
	}

	void stay() {
		goal = null;
		path = List.of();
		body.zza = 0;
		body.xxa = 0;
		body.setJumping(false);
	}

	boolean idle() {
		return goal == null;
	}

	/** Looks there instead of where it walks. */
	void look(Vec3 at) {
		look = at;
	}

	void swing() {
		body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
	}

	boolean sees(LivingEntity other) {
		return body.hasLineOfSight(other);
	}

	/** Once per tick. */
	void tick() {
		time++;
		body.setSpeed((float) speed);
		body.setSprinting(speed > 0.115 && goal != null);
		if (goal != null) walk();
		if (look != null) face(look, false);
		look = null;
	}

	/** Turns head and body smoothly, like somebody with a mouse. */
	private void face(Vec3 at, boolean walking) {
		Vec3 d = at.subtract(body.getEyePosition());
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
		float turn = Math.clamp(Mth.wrapDegrees(yaw - body.getYHeadRot()), -this.turn, this.turn);
		body.setYHeadRot(body.getYHeadRot() + turn);
		body.setXRot(body.getXRot() + Math.clamp((walking ? 5 : pitch) - body.getXRot(), -this.turn * 0.45F, this.turn * 0.45F));
		if (goal == null || walking) {
			body.setYRot(body.getYHeadRot());
			body.setYBodyRot(body.getYHeadRot());
		}
	}

	private void walk() {
		Vec3 pos = body.position();
		if (pos.distanceTo(goal) <= near) {
			body.zza = 0;
			body.setJumping(body.isInWater() && goal.y >= pos.y - 0.3);
			return;
		}
		// Nothing in between: simply run there, like anybody would.
		if (Math.abs(goal.y - pos.y) < 0.6 && !body.isInWater() && straight(pos, goal)) {
			path = List.of();
			step = 0;
			breaking = null;
			stuck = 0;
			move(goal, false);
			return;
		}
		boolean over = step >= path.size();
		if (time - planned > (over ? 8 : 14) && (over || plannedFor.distanceTo(goal) > 1.5) || stuck > 30) plan();
		if (time % 10 == 0) {
			stuck = breaking == null && pos.distanceTo(mark) < 0.35 ? stuck + 10 : 0;
			mark = pos;
		}
		if (step < path.size()) follow(path.get(step));
		else {
			// Last metre, or no way at all: straight on.
			move(goal, goal.y > pos.y + 0.6);
			if (body.isInWater()) swim(goal.y);
		}
	}

	/** Can one run in a straight line on this height? */
	private boolean straight(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1);
		double far = way.length();
		if (far > 24) return false;
		if (far < 0.01) return true;
		Vec3 dir = way.scale(1 / far), side = new Vec3(-dir.z, 0, dir.x).scale(0.32);
		int y = Mth.floor(from.y + 0.2);
		for (double d = 0.3; d <= far; d += 0.45) for (int s = -1; s <= 1; s += 2) {
			Vec3 at = from.add(dir.scale(d)).add(side.scale(s));
			BlockPos feet = BlockPos.containing(at.x, y, at.z);
			if (!open(feet) || !open(feet.above()) || !floor(feet.below()) || !level().getFluidState(feet).isEmpty()) return false;
		}
		return true;
	}

	private boolean open(BlockPos pos) {
		BlockState state = level().getBlockState(pos);
		return !state.is(Blocks.FIRE) && !state.is(Blocks.COBWEB) && top(level(), pos, state) == 0;
	}

	private void follow(BlockPos next) {
		Vec3 pos = body.position();
		// Cuts corners and never goes back for a spot it has already run past.
		if (!body.isInWater()) for (int i = Math.min(path.size() - 1, step + 9); i > step; i--) {
			BlockPos later = path.get(i);
			Vec3 there = Vec3.atBottomCenterOf(later);
			double flat = pos.subtract(there).horizontalDistance();
			if (Math.abs(pos.y - later.getY()) < 0.3 && flat > 0.3 && straight(pos, there) || i == step + 1 && flat < 0.8 && Math.abs(pos.y - later.getY()) < 0.6 && later.getX() * 31 + later.getZ() != next.getX() * 31 + next.getZ()) {
				step = i;
				next = later;
				break;
			}
		}
		Vec3 center = Vec3.atBottomCenterOf(next);
		BlockPos feet = body.blockPosition();
		double flat = pos.subtract(center).horizontalDistance();
		if (flat < 0.42 && Math.abs(pos.y - next.getY()) < 0.95 && (pos.y >= next.getY() - 0.1 || body.isInWater())) {
			step++;
			return;
		}
		if (flat > 12 || Math.abs(pos.y - next.getY()) > 5 && drop < 6) {
			path = List.of();
			return;
		}
		BlockPos from = step == 0 ? feet : path.get(step - 1);
		// Whatever is in the way has to go first.
		int top = Math.max(next.getY(), from.getY()) + 1;
		if (next.getY() > from.getY() && !clear(from.above(2)) && mine(from.above(2))) return;
		for (int y = top; y >= next.getY(); y--) {
			BlockPos p = new BlockPos(next.getX(), y, next.getZ());
			if (!clear(p) && mine(p)) return;
		}
		breaking = null;
		BlockState door = level().getBlockState(next);
		if (door.getBlock() instanceof DoorBlock block && !door.getValue(DoorBlock.OPEN) && flat < 1.6) {
			block.setOpen(body, level(), door, next, true);
			swing();
		}
		boolean up = next.getX() == from.getX() && next.getZ() == from.getZ() && next.getY() > from.getY();
		if (up && !body.isInWater()) {
			move(center, true);
			if (flat < 0.3) body.zza = 0;
			if (pos.y > from.getY() + 0.95 && !floor(from)) {
				build(from);
				// Lands at once instead of falling the rest, so that a tower grows quickly.
				body.setDeltaMovement(body.getDeltaMovement().multiply(1, 0, 1).add(0, -0.2, 0));
			}
			return;
		}
		BlockPos below = next.below();
		if (level().getFluidState(below).is(FluidTags.LAVA) || level().getFluidState(next).is(FluidTags.LAVA)) {
			if (flat < 2.6) quench(level().getFluidState(next).is(FluidTags.LAVA) ? next : below);
		} else if (next.getY() == from.getY() && material != null && !floor(below) && level().getFluidState(below).isEmpty() && level().getFluidState(next).isEmpty() && flat < 1.5) build(below);
		move(center, next.getY() > pos.y + 0.55 && flat < 1.5);
		if (body.isInWater()) swim(next.getY() + 0.2);
	}

	private void swim(double y) {
		boolean up = y > body.getY() - 0.15 || body.horizontalCollision;
		body.setJumping(up);
		if (!up) body.setDeltaMovement(body.getDeltaMovement().add(0, -0.05, 0));
	}

	private void move(Vec3 to, boolean jump) {
		Vec3 d = to.subtract(body.position());
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		body.setYRot(yaw);
		body.setYBodyRot(yaw);
		if (look == null) face(new Vec3(to.x, body.getEyeY(), to.z), false);
		body.zza = 1;
		body.setJumping(jump || body.horizontalCollision && body.onGround());
	}

	/** @return true while the block is still there */
	private boolean mine(BlockPos pos) {
		BlockState state = level().getBlockState(pos);
		if (cost(pos, state) >= NEVER) return false;
		body.zza = 0;
		body.setJumping(false);
		look(Vec3.atCenterOf(pos));
		if (!pos.equals(breaking)) {
			if (breaking != null) level().destroyBlockProgress(body.getId(), breaking, -1);
			breaking = pos.immutable();
			progress = 0;
		}
		int need = (int) Math.min(digging * 6, digging + state.getDestroySpeed(level(), pos) * digging * 0.6);
		if (progress % 5 == 0) {
			swing();
			noise(pos, state.getSounds(level()).hitSound(), 0.5F, 0.7F);
		}
		level().destroyBlockProgress(body.getId(), pos, Math.min(9, progress * 10 / Math.max(1, need)));
		if (++progress < need) return true;
		level().destroyBlockProgress(body.getId(), pos, -1);
		take(pos);
		breaking = null;
		return false;
	}

	private void noise(BlockPos pos, java.util.Optional<net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent>> sound, float volume, float pitch) {
		sound.ifPresent(s -> level().playSound(null, pos, s.value(), SoundSource.BLOCKS, volume, pitch));
	}

	/** Breaks a block at once, with all the noise. */
	void take(BlockPos pos) {
		BlockState state = level().getBlockState(pos);
		level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 24, 0.3, 0.3, 0.3, 0.05);
		noise(pos, state.getSounds(level()).breakSound(), 1, 0.8F);
		run.place(level(), pos, Blocks.AIR.defaultBlockState(), heals);
	}

	boolean build(BlockPos pos) {
		if (material == null || blocks <= 0 || !level().getBlockState(pos).canBeReplaced()) return false;
		blocks--;
		run.place(level(), pos, material, heals);
		noise(pos, material.getSounds(level()).placeSound(), 1, 0.8F);
		swing();
		return true;
	}

	/** Water on lava. */
	void quench(BlockPos pos) {
		if (!level().getFluidState(pos).is(FluidTags.LAVA)) return;
		run.place(level(), pos, Blocks.OBSIDIAN.defaultBlockState(), heals);
		level().playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 1);
		level().playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 1.6F);
		level().sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 14, 0.4, 0.2, 0.4, 0.02);
		swing();
	}

	// ------------------------------------------------------------------ the map in its head

	private static double top(ServerLevel level, BlockPos pos, BlockState state) {
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
	}

	private boolean clear(BlockPos pos) {
		BlockState state = level().getBlockState(pos);
		return state.isAir() || top(level(), pos, state) <= 0.6 || door(state);
	}

	private static boolean door(BlockState state) {
		return state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand();
	}

	private boolean floor(BlockPos pos) {
		double top = top(level(), pos, level().getBlockState(pos));
		return top > 0.4 && top <= 1.01;
	}

	private double cost(BlockPos pos, BlockState state) {
		if (state.isAir() || top(level(), pos, state) <= 0.6 || door(state)) return state.is(Blocks.FIRE) || state.is(Blocks.COBWEB) ? 6 : 0;
		if (!dig || state.hasBlockEntity()) return NEVER;
		float hard = state.getDestroySpeed(level(), pos);
		return hard < 0 ? NEVER : 1.6 + Math.min(8, hard * 0.8);
	}

	private double cost(BlockPos pos) {
		return cost(pos, level().getBlockState(pos));
	}

	private double guess(BlockPos a, BlockPos b) {
		int dx = Math.abs(a.getX() - b.getX()), dy = Math.abs(a.getY() - b.getY()), dz = Math.abs(a.getZ() - b.getZ());
		return Math.max(dx, dz) + 0.41 * Math.min(dx, dz) + dy * (material != null && blocks > 0 && b.getY() > a.getY() ? 2.4 : 1.2);
	}

	private void plan() {
		planned = time;
		plannedFor = goal;
		stuck = 0;
		step = 0;
		breaking = null;
		BlockPos start = body.blockPosition(), end = BlockPos.containing(goal);
		if (!body.isInWater() && !floor(start.below()) && floor(start.below(2)) && !body.onGround()) start = start.below();
		Map<Long, Node> known = new HashMap<>();
		PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.rank, b.rank));
		Node first = new Node(start), best = first;
		first.cost = 0;
		first.guess = guess(start, end);
		known.put(start.asLong(), first);
		open.add(new Open(first, first.guess));
		for (int i = 0; i < 1600 && !open.isEmpty(); i++) {
			Node n = open.poll().node;
			if (n.done) {
				i--;
				continue;
			}
			n.done = true;
			if (n.guess < best.guess) best = n;
			if (n.pos.closerThan(end, Math.max(1.1, near))) break;
			expand(n, end, known, open);
		}
		List<BlockPos> way = new ArrayList<>();
		for (Node n = best; n != null && n.from != null; n = n.from) way.add(n.pos);
		Collections.reverse(way);
		path = way;
	}

	private void reach(Node from, BlockPos to, double cost, BlockPos end, Map<Long, Node> known, PriorityQueue<Open> open) {
		if (cost >= NEVER || !level().isLoaded(to) || !level().isInWorldBounds(to)) return;
		Node n = known.computeIfAbsent(to.asLong(), k -> new Node(to.immutable()));
		if (n.done || from.cost + cost >= n.cost) return;
		n.cost = from.cost + cost;
		n.from = from;
		n.guess = guess(to, end);
		open.add(new Open(n, n.cost + n.guess * 1.35));
	}

	private void expand(Node n, BlockPos end, Map<Long, Node> known, PriorityQueue<Open> open) {
		ServerLevel level = level();
		BlockPos at = n.pos;
		boolean wet = !level.getFluidState(at).isEmpty(), builds = material != null && blocks > 0;
		boolean[] flat = new boolean[4];
		for (int i = 0; i < 4; i++) {
			BlockPos to = at.relative(SIDES[i]);
			double body = cost(to) + cost(to.above());
			BlockPos under = to.below();
			var fluid = level.getFluidState(to);
			boolean lava = fluid.is(FluidTags.LAVA) || level.getFluidState(under).is(FluidTags.LAVA);
			if (body < NEVER) {
				if (lava) {
					if (builds && dig) reach(n, to, body + 5, end, known, open);
				} else if (!fluid.isEmpty()) reach(n, to, body + 1.6, end, known, open);
				else if (floor(under) || top(level, to, level.getBlockState(to)) > 0.2) {
					flat[i] = body == 0;
					reach(n, to, body + 1, end, known, open);
				} else {
					if (builds) reach(n, to, body + 3.5, end, known, open);
					BlockPos.MutableBlockPos down = under.mutable();
					for (int h = 1; h <= drop; h++, down.move(Direction.DOWN)) {
						if (!level.getFluidState(down).isEmpty()) {
							if (!level.getFluidState(down).is(FluidTags.LAVA)) reach(n, down.immutable(), body + 1 + h * 0.3, end, known, open);
							break;
						}
						if (!clear(down)) break;
						if (floor(down.below())) {
							reach(n, down.immutable(), body + 1 + h * 0.3, end, known, open);
							break;
						}
					}
				}
			}
			// One up. Fences are too high.
			if (floor(to)) {
				double high = cost(at.above(2)) + cost(to.above()) + cost(to.above(2));
				if (high < NEVER) reach(n, to.above(), high + 1.5, end, known, open);
			}
		}
		for (int i = 0; i < 4; i++) {
			if (!flat[i] || !flat[(i + 1) % 4]) continue;
			BlockPos to = at.relative(SIDES[i]).relative(SIDES[(i + 1) % 4]);
			if (cost(to) + cost(to.above()) == 0 && floor(to.below()) && level.getFluidState(to).isEmpty()) reach(n, to, 1.42, end, known, open);
		}
		BlockPos up = at.above();
		double head = cost(at.above(2));
		if (wet || level.getBlockState(at).is(net.minecraft.tags.BlockTags.CLIMBABLE)) reach(n, up, head + 1.3, end, known, open);
		else if (builds && end.getY() > at.getY()) reach(n, up, head + 3, end, known, open);
		BlockPos down = at.below();
		if (!level.getFluidState(down).isEmpty() && !level.getFluidState(down).is(FluidTags.LAVA)) reach(n, down, cost(down) + 1.3, end, known, open);
		else if (dig && end.getY() < at.getY() && !level.getFluidState(down.below()).is(FluidTags.LAVA)) reach(n, down, cost(down) + 1, end, known, open);
	}
}
