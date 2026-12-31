package dev.kilabor.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;

import java.util.ArrayList;
import java.util.List;

/** Where a portal stands or could stand. {@code corner} is the lowest block of the opening on the side of smaller coordinates. */
record Ring(BlockPos corner, Direction.Axis axis, int w, int h) {
	private BlockPos at(int along, int up) {
		return axis == Direction.Axis.X ? corner.offset(along, up, 0) : corner.offset(0, up, along);
	}

	/** The blocks that have to be obsidian, from the ground up. The corners do not matter. */
	List<BlockPos> frame() {
		List<BlockPos> all = new ArrayList<>();
		for (int i = 0; i < w; i++) all.add(at(i, -1));
		for (int k = 0; k < h; k++) {
			all.add(at(-1, k));
			all.add(at(w, k));
		}
		for (int i = 0; i < w; i++) all.add(at(i, h));
		return all;
	}

	List<BlockPos> inside() {
		List<BlockPos> all = new ArrayList<>();
		for (int k = h - 1; k >= 0; k--) for (int i = 0; i < w; i++) all.add(at(i, k));
		return all;
	}

	/** What is missing. */
	List<BlockPos> need(ServerLevel level) {
		List<BlockPos> all = frame();
		all.removeIf(p -> level.getBlockState(p).is(Blocks.OBSIDIAN));
		return all;
	}

	/** What has to be dug away first: everything in the opening, and what sits where obsidian belongs. */
	List<BlockPos> clutter(ServerLevel level) {
		List<BlockPos> all = new ArrayList<>();
		for (BlockPos p : inside()) if (!level.getBlockState(p).isAir()) all.add(p);
		for (BlockPos p : need(level)) if (!level.getBlockState(p).canBeReplaced()) all.add(p);
		return all;
	}

	int crying(ServerLevel level) {
		int n = 0;
		for (BlockPos p : clutter(level)) if (level.getBlockState(p).is(Blocks.CRYING_OBSIDIAN)) n++;
		return n;
	}

	/** Lights it, but only if the game itself takes it for a portal. */
	boolean light(ServerLevel level) {
		var shape = PortalShape.findEmptyPortalShape(level, corner, axis);
		shape.ifPresent(s -> s.createPortalBlocks(level));
		return shape.isPresent();
	}

	private static final int R = 9, SIZE = 2 * R + 1;

	/** The portal that takes the least work to finish with what stands around here, or null if there is not enough of it. */
	static Ring best(ServerLevel level, BlockPos near) {
		boolean[] solid = new boolean[SIZE * SIZE * SIZE];
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int y = 0; y < SIZE; y++) for (int z = 0; z < SIZE; z++) for (int x = 0; x < SIZE; x++)
			solid[(y * SIZE + z) * SIZE + x] = level.getBlockState(p.set(near.getX() + x - R, near.getY() + y - R, near.getZ() + z - R)).is(Blocks.OBSIDIAN);
		Ring best = null;
		double least = 1e9;
		for (int side = 0; side < 2; side++) for (int w = 2; w <= 5; w++) for (int h = 3; h <= 6; h++) {
			int along = side == 0 ? 1 : SIZE, up = SIZE * SIZE, all = 2 * w + 2 * h;
			for (int y = 1; y + h < SIZE; y++) for (int a = 1; a + w < SIZE; a++) for (int b = 0; b < SIZE; b++) {
				int at = y * up + (side == 0 ? b * SIZE + a : a * SIZE + b), have = 0;
				for (int i = 0; i < w; i++) {
					if (solid[at + i * along - up]) have++;
					if (solid[at + i * along + h * up]) have++;
				}
				for (int k = 0; k < h; k++) {
					if (solid[at - along + k * up]) have++;
					if (solid[at + w * along + k * up]) have++;
				}
				if (have < 3 || all - have > Math.min(9, least)) continue;
				Ring r = new Ring(new BlockPos(near.getX() - R + (side == 0 ? a : b), near.getY() - R + y, near.getZ() - R + (side == 0 ? b : a)), side == 0 ? Direction.Axis.X : Direction.Axis.Z, w, h);
				double work = all - have;
				for (BlockPos q : r.clutter(level)) work += level.getBlockState(q).is(Blocks.CRYING_OBSIDIAN) ? 1 : 0.4;
				for (BlockPos q : r.inside()) if (!level.getFluidState(q).isEmpty()) work += 100;
				if (work < least) {
					least = work;
					best = r;
				}
			}
		}
		return least > 40 ? null : best;
	}

	/** A place for a new one a few steps away from the lava, on solid ground where there is one. */
	static Ring site(ServerLevel level, BlockPos lava) {
		Ring best = null;
		double least = 1e9;
		for (int dy = 3; dy >= -3; dy--) for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
			int far = Math.max(Math.abs(dx), Math.abs(dz));
			if (far < 3) continue;
			for (Direction.Axis axis : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
				Ring r = new Ring(lava.offset(dx, dy, dz), axis, 2, 3);
				double work = far * 0.2 + Math.abs(dy) * 0.3;
				for (BlockPos p : r.inside()) {
					if (work >= least) break;
					work += cost(level.getBlockState(p));
				}
				if (work >= least) continue;
				// Somebody has to stand in front of it.
				Direction front = axis == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
				for (int i = 0; i < 2; i++) for (int k = -1; k < 2; k++) {
					BlockState b = level.getBlockState(r.at(i, k).relative(front));
					work += k >= 0 ? cost(b) * 0.5 : b.isSolidRender() ? 0 : b.getFluidState().isEmpty() ? 2 : 30;
				}
				for (BlockPos p : r.frame()) if (!level.getFluidState(p).isEmpty()) work += 3;
				if (work < least) {
					least = work;
					best = r;
				}
			}
		}
		return least > 30 ? null : best;
	}

	private static double cost(BlockState b) {
		return b.isAir() ? 0 : !b.getFluidState().isEmpty() || b.is(Blocks.BEDROCK) ? 40 : 1;
	}
}
