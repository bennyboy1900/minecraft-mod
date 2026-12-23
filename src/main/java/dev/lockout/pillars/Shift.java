package dev.lockout.pillars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Moves blocks by one place the way pistons do, which carries whoever stands on them without any stutter. Server and
 * clients both run this, so that everybody sees the same movement at the same time.
 */
public final class Shift {
	/** Pistons take this long for one block. A second push has to wait until then. */
	public static final int TICKS = 4;

	private Shift() {
	}

	public static void run(Level level, Collection<BlockPos> blocks, Direction way) {
		List<BlockPos> order = new ArrayList<>(blocks);
		order.sort(Comparator.comparingInt((BlockPos p) -> p.getX() * way.getStepX() + p.getY() * way.getStepY() + p.getZ() * way.getStepZ()).reversed());
		Set<BlockPos> left = new HashSet<>();
		Set<BlockPos> filled = new HashSet<>();
		for (BlockPos pos : order) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.is(Blocks.MOVING_PISTON) || state.hasBlockEntity()) continue;
			BlockPos to = pos.relative(way);
			BlockState there = level.getBlockState(to);
			if (!there.isAir() && !left.contains(to) && !there.canBeReplaced()) continue;
			BlockState moving = Blocks.MOVING_PISTON.defaultBlockState().setValue(MovingPistonBlock.FACING, way);
			level.setBlock(to, moving, Block.UPDATE_INVISIBLE | Block.UPDATE_MOVE_BY_PISTON | Block.UPDATE_KNOWN_SHAPE);
			level.setBlockEntity(MovingPistonBlock.newMovingBlockEntity(to, moving, state, way, true, false));
			filled.add(to);
			left.add(pos);
		}
		for (BlockPos pos : left) {
			if (!filled.contains(pos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		}
	}
}
