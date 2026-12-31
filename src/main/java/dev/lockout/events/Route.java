package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Finds ways for {@link Human}. All costs are ticks a player needs, so that a detour, a bridge and a hole in the wall
 * can be weighed against each other the way people do it.
 */
final class Route {
	static final double NEVER = 1e9;
	private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	private static final double RUN = 3.6, SWIM = 7.5, PILLAR = 15;
	private static final int NODES = 2600;

	/** How one gets to the place, seen from the one before. */
	enum Move { WALK, UP, DROP, PILLAR, BRIDGE, LEAP, SWIM, CLIMB, DOWN }

	record Step(BlockPos pos, Move move) {
	}

	/** What the body and its pockets allow. */
	record Skill(boolean dig, boolean build, int drop, boolean water, int patience, java.util.function.ToDoubleBiFunction<BlockPos, BlockState> digging, Predicate<BlockPos> bad, double bridge, int under, boolean dry) {
	}

	private static final class Node {
		final BlockPos pos;
		Node from;
		Move move;
		double cost = NEVER;
		double guess;
		boolean done;
		/** Stands on something he has only just built up. */
		boolean raised;
		/** Blocks under water since the last breath. */
		int under;

		Node(BlockPos pos) {
			this.pos = pos;
		}
	}

	private record Open(Node node, double rank) {
	}

	private final ServerLevel level;
	private final Skill skill;
	private final BlockPos end;
	private final Map<Long, Node> known = new HashMap<>();
	private final PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.rank, b.rank));
	private final Map<Long, BlockState> seen = new HashMap<>();
	private final Set<Long> liked = new HashSet<>();
	private LevelChunk chunk;
	/** Whether the search has really arrived. If not, the way ends as close as he could get. */
	boolean arrived;
	List<Step> steps;

	private Route(ServerLevel level, Skill skill, BlockPos end) {
		this.level = level;
		this.skill = skill;
		this.end = end;
	}

	/**
	 * @param there whether a place is good enough
	 * @param old   the way so far. It is a little cheaper, otherwise he would change his mind all the time.
	 */
	static Route find(ServerLevel level, BlockPos start, BlockPos end, Skill skill, Predicate<BlockPos> there, List<Step> old) {
		Route r = new Route(level, skill, end);
		for (Step s : old) r.liked.add(s.pos.asLong());
		r.steps = r.search(start, there);
		return r;
	}

	@Override
	public String toString() {
		return (arrived ? "arrived " : "short ") + steps.size() + " of " + known.size() + " under " + spent;
	}

	private int spent;

	private List<Step> search(BlockPos start, Predicate<BlockPos> there) {
		Node first = new Node(start), best = first;
		first.cost = 0;
		first.under = skill.under;
		first.guess = guess(start);
		known.put(start.asLong(), first);
		open.add(new Open(first, first.guess));
		for (int i = 0; i < NODES && !open.isEmpty(); i++) {
			Node n = open.poll().node;
			if (n.done) {
				i--;
				continue;
			}
			n.done = true;
			spent++;
			if (n.guess < best.guess) best = n;
			if (there.test(n.pos)) {
				best = n;
				arrived = true;
				break;
			}
			expand(n);
		}
		List<Step> way = new ArrayList<>();
		for (Node n = best; n.from != null; n = n.from) way.add(new Step(n.pos, n.move));
		Collections.reverse(way);
		// Only a lot of flat land seen and nothing that is nearer. Then straight down, as far as that goes.
		if (way.isEmpty() && !arrived && skill.dig && end.getY() < start.getY() - 1 && !water(start)) {
			for (BlockPos p = start.below(); way.size() < 6 && p.getY() > end.getY() && solid(p) && enter(p) < NEVER && !lava(p.below()); p = p.below()) {
				int air = 0;
				for (BlockPos q = p.below(); air <= skill.drop && enter(q) == 0 && !solid(q); q = q.below()) air++;
				if (air > skill.drop || water(p.below())) break;
				way.add(new Step(p.immutable(), Move.DOWN));
			}
		}
		return way;
	}

	/** Never loads or creates a chunk. What is not there counts as rock. */
	private BlockState state(BlockPos pos) {
		return seen.computeIfAbsent(pos.asLong(), k -> {
			int x = pos.getX() >> 4, z = pos.getZ() >> 4;
			if (chunk == null || chunk.getPos().x() != x || chunk.getPos().z() != z) {
				LevelChunk c = level.getChunkSource().getChunkNow(x, z);
				if (c == null) return Blocks.BEDROCK.defaultBlockState();
				chunk = c;
			}
			return chunk.getBlockState(pos);
		});
	}

	static double top(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.isAir()) return 0;
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
	}

	static boolean opens(BlockState state) {
		return state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() || state.getBlock() instanceof FenceGateBlock;
	}

	/** Hurts or holds whoever walks into it. */
	static boolean nasty(BlockState state) {
		return state.is(BlockTags.FIRE) || state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE) || state.is(BlockTags.CAMPFIRES)
				|| state.is(Blocks.POWDER_SNOW) || state.is(Blocks.CACTUS) || state.getFluidState().is(FluidTags.LAVA);
	}

	private boolean solid(BlockPos pos) {
		BlockState s = state(pos);
		double top = top(level, pos, s);
		return top > 0.4 && top <= 1.01 && !s.is(Blocks.MAGMA_BLOCK) && !s.is(Blocks.CACTUS) && !s.is(BlockTags.CAMPFIRES);
	}

	private boolean water(BlockPos pos) {
		return state(pos).getFluidState().is(FluidTags.WATER);
	}

	private boolean lava(BlockPos pos) {
		return state(pos).getFluidState().is(FluidTags.LAVA);
	}

	/** Ticks until one can be in this block: 0 if it is free. */
	private double enter(BlockPos pos) {
		BlockState s = state(pos);
		if (s.isAir()) return 0;
		if (nasty(s)) return s.is(Blocks.COBWEB) && skill.dig ? 12 : NEVER;
		double top = top(level, pos, s);
		if (top == 0) return 0;
		if (opens(s)) return 3;
		// Carpets and slabs one simply walks over.
		if (top <= 0.6) return 0;
		if (!skill.dig || s.hasBlockEntity()) return NEVER;
		// Never opens a wall that holds back lava.
		for (Direction d : Direction.values()) if (d != Direction.DOWN && lava(pos.relative(d))) return NEVER;
		boolean flood = false;
		for (Direction d : Direction.values()) if (d != Direction.DOWN && water(pos.relative(d))) flood = true;
		double ticks = skill.digging.applyAsDouble(pos, s) + (flood ? skill.dry ? 90 : 30 : 0);
		return ticks > skill.patience ? NEVER : ticks + 5 + (state(pos.above()).getBlock() instanceof net.minecraft.world.level.block.FallingBlock ? 15 : 0);
	}

	private double guess(BlockPos a) {
		int dx = Math.abs(a.getX() - end.getX()), dy = end.getY() - a.getY(), dz = Math.abs(a.getZ() - end.getZ());
		return (Math.max(dx, dz) + 0.41 * Math.min(dx, dz)) * RUN + (dy > 0 ? dy * (skill.build ? 11 : 6) : -dy * 2.5);
	}

	private void reach(Node from, BlockPos to, double cost, Move move) {
		if (from.cost + cost >= NEVER || !level.isInWorldBounds(to) || skill.bad.test(to)) return;
		// Keeps his distance from lava, and does not swim deeper than he has to.
		if (move != Move.BRIDGE) for (Direction d : SIDES) if (nasty(state(to.relative(d))) || lava(to.relative(d).below())) cost += 5;
		int under = 0;
		if (move == Move.SWIM && water(to.above())) {
			cost += skill.dry ? 14 : 2.5;
			under = from.under + 1;
			// That far nobody holds his breath.
			if (under > (skill.dry ? 15 : 22)) return;
		}
		Node n = known.computeIfAbsent(to.asLong(), k -> new Node(to.immutable()));
		// Bends in a bridge are a nuisance.
		if (move == Move.BRIDGE && from.from != null && from.move == Move.BRIDGE && (to.getX() - from.pos.getX() != from.pos.getX() - from.from.pos.getX() || to.getZ() - from.pos.getZ() != from.pos.getZ() - from.from.pos.getZ())) cost += 9;
		if (liked.contains(to.asLong())) cost *= 0.8;
		if (n.done || from.cost + cost >= n.cost) return;
		n.cost = from.cost + cost;
		n.from = from;
		n.under = under;
		n.move = move;
		n.raised = move == Move.PILLAR || move == Move.BRIDGE && from.raised;
		n.guess = guess(to);
		open.add(new Open(n, n.cost + n.guess * 1.4));
	}

	private void expand(Node n) {
		BlockPos at = n.pos;
		boolean wet = water(at);
		boolean[] flat = new boolean[4];
		for (int i = 0; i < 4; i++) {
			BlockPos to = at.relative(SIDES[i]), under = to.below();
			double body = enter(to) + enter(to.above());
			if (body < NEVER) {
				if (water(to)) reach(n, to, body + SWIM, Move.SWIM);
				else if (solid(under) || top(level, to, state(to)) > 0.2 && top(level, to, state(to)) <= 0.6) {
					flat[i] = body == 0;
					reach(n, to, body + RUN + (state(under).is(Blocks.SOUL_SAND) ? 4 : 0), Move.WALK);
				} else {
					// Over water one swims, everything else gets a bridge.
					if (skill.build && !wet && (state(under).canBeReplaced()) && (solid(at.below()) || n.move == Move.BRIDGE || n.move == Move.PILLAR)) reach(n, to, body + (n.raised ? Math.max(13, skill.bridge) : skill.bridge) + (n.move == Move.BRIDGE ? 0 : skill.bridge + 1), Move.BRIDGE);
					if (!lava(under)) fall(n, to, body);
					if (body == 0 && !wet && solid(at.below())) leap(n, i);
				}
			}
			// One up. Fences are too high, and so is a bank that stands a block out of the water.
			if ((wet || !water(at.below()) || solid(at.below())) && solid(to) && !nasty(state(to))) {
				double high = enter(at.above(2)) + enter(to.above()) + enter(to.above(2));
				if (high < NEVER) reach(n, to.above(), high + RUN + 4, Move.UP);
			}
		}
		for (int i = 0; i < 4; i++) {
			if (!flat[i] || !flat[(i + 1) % 4]) continue;
			BlockPos to = at.relative(SIDES[i]).relative(SIDES[(i + 1) % 4]);
			if (enter(to) + enter(to.above()) == 0 && solid(to.below()) && !water(to)) reach(n, to, RUN * 1.42, Move.WALK);
		}
		BlockPos up = at.above(), down = at.below();
		double head = enter(at.above(2));
		if (wet) reach(n, up, head + (water(up) ? SWIM : 5), Move.SWIM);
		// From the bottom of the sea one can build as well.
		if (wet && skill.build && end.getY() > at.getY() && (solid(down) || n.move == Move.PILLAR)) reach(n, up, head + PILLAR + 5, Move.PILLAR);
		else if (state(at).is(BlockTags.CLIMBABLE)) reach(n, up, head + 8.5, Move.CLIMB);
		else if (skill.build && end.getY() > at.getY() && (solid(down) || n.move == Move.BRIDGE || n.move == Move.PILLAR)) reach(n, up, head + PILLAR, Move.PILLAR);
		if (water(down)) reach(n, down, enter(down) + SWIM, Move.SWIM);
		else if (state(down).is(BlockTags.CLIMBABLE)) reach(n, down, 7, Move.CLIMB);
		else if (skill.dig && !wet && end.getY() < at.getY() && solid(down) && !lava(down.below())) {
			// Looks before he digs: nobody wants to open the roof of a cave right under his feet.
			int air = 0;
			for (BlockPos p = down.below(); air <= skill.drop && enter(p) == 0 && !solid(p); p = p.below()) air++;
			// With a bucket for the landing he does, if he can see where that is.
			if (air <= skill.drop) reach(n, down, enter(down) + 4, Move.DOWN);
			else if (skill.water && lands(down.below())) reach(n, down, enter(down) + 40, Move.DOWN);
		} else if (n.move == Move.DOWN && !wet && !solid(down) && skill.water) fall(n, at, 0);
	}

	/** Whether there is a floor or water at the bottom of this hole and nothing that hurts on the way. */
	private boolean lands(BlockPos from) {
		BlockPos.MutableBlockPos p = from.mutable();
		for (int h = 0; h < 46; h++, p.move(Direction.DOWN)) {
			BlockState s = state(p);
			if (s.getFluidState().is(FluidTags.WATER)) return true;
			if (nasty(s) || enter(p) != 0) return false;
			if (solid(p.below())) return state(p.below()).isCollisionShapeFullBlock(level, p.below());
		}
		return false;
	}

	/** Deep enough to jump into it from anywhere. */
	static boolean carries(BlockState s) {
		return s.getFluidState().is(FluidTags.WATER) && s.getFluidState().getAmount() >= 6;
	}

	private void fall(Node n, BlockPos to, double body) {
		BlockPos.MutableBlockPos p = to.below().mutable();
		for (int h = 1; h <= (skill.water ? 50 : skill.drop); h++, p.move(Direction.DOWN)) {
			BlockState s = state(p);
			if (s.getFluidState().is(FluidTags.WATER)) {
				// A puddle catches nobody who comes from up there. That costs the bucket as well.
				reach(n, p.immutable(), body + RUN + 4 + h * 1.3 + (h > skill.drop && !carries(s) ? 30 : 0), Move.DROP);
				return;
			}
			if (nasty(s) || enter(p) != 0) return;
			if (solid(p.below())) {
				// Deep falls cost courage and a moment with the bucket.
				if (h <= skill.drop) reach(n, p.immutable(), body + RUN + 2 + h * 1.6, Move.DROP);
				else if (state(p.below()).isCollisionShapeFullBlock(level, p.below())) reach(n, p.immutable(), body + RUN + 34 + h, Move.DROP);
				return;
			}
		}
	}

	/** Over a hole of one or two blocks with a jump. */
	private void leap(Node n, int side) {
		// Nobody jumps over a lake of lava when a few stones do it as well.
		if (skill.build && level.dimension() == net.minecraft.world.level.Level.NETHER) return;
		BlockPos at = n.pos;
		if (enter(at.above(2)) != 0) return;
		for (int far = 2; far <= 3; far++) {
			BlockPos to = at.relative(SIDES[side], far);
			for (int y = 0; y < 3; y++) if (enter(to.above(y)) != 0 || enter(at.relative(SIDES[side], far - 1).above(y)) != 0) return;
			if (!solid(to.below())) continue;
			if (water(to)) return;
			// Not off a slab and not out of a corner.
			if (far == 3 && !solid(at.relative(SIDES[side].getOpposite()).below())) return;
			reach(n, to, far * RUN + 3 + (far == 3 ? 5 : 0), Move.LEAP);
			return;
		}
	}
}
