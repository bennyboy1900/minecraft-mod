package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** Blocks that a storm or a wave tears off one by one. The clients let them fly, and later every one of them is back in its place. */
final class Debris {
	/** So long a hole stays at most. When it is over they close sooner. */
	private static final int BACK = 20 * 90;
	private final Match match;
	private final ServerLevel level;
	private final List<BlockPos> holes = new ArrayList<>();
	private ListTag gone = new ListTag();

	Debris(Match match, ServerLevel level) {
		this.match = match;
		this.level = level;
	}

	/** How many have been torn off since the last time somebody asked for them. */
	int fresh() {
		return gone.size();
	}

	/** Takes the highest block of a column, if it is loose and not too far from this height. */
	void rip(int x, int z, double near, double reach) {
		if (!level.isLoaded(BlockPos.containing(x, near, z))) return;
		// From above, as the wind does it: leaves before trunks, roofs before floors.
		int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		if (Math.abs(y - near) > reach) return;
		BlockPos pos = new BlockPos(x, y, z);
		BlockState state = level.getBlockState(pos);
		// Never deeper than two blocks.
		if (!loose(state, pos) || match.temp.contains(level, pos.above()) && match.temp.contains(level, pos.above(2))) return;
		match.temp.put(level, pos, Blocks.AIR.defaultBlockState(), BACK);
		if (!level.getBlockState(pos).isAir()) return;
		holes.add(pos);
		CompoundTag tag = new CompoundTag();
		tag.putInt("x", x);
		tag.putInt("y", y);
		tag.putInt("z", z);
		tag.putInt("block", Block.getId(state));
		gone.add(tag);
	}

	/** What the clients have to know about the new ones, or null if there are none. */
	CompoundTag news() {
		if (gone.isEmpty()) return null;
		CompoundTag tag = new CompoundTag();
		tag.put("blocks", gone);
		gone = new ListTag();
		return tag;
	}

	private boolean loose(BlockState state, BlockPos pos) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
		float hard = state.getDestroySpeed(level, pos);
		if (hard < 0 || hard > 3) return false;
		// Doors, beds and tall flowers have two halves.
		return state.is(BlockTags.LEAVES) || state.isCollisionShapeFullBlock(level, pos) || state.canBeReplaced() && !(state.getBlock() instanceof DoublePlantBlock) || state.is(BlockTags.SMALL_FLOWERS);
	}

	/** Now everything grows back piece by piece. */
	void heal(RandomSource random) {
		for (BlockPos pos : holes) match.temp.until(level, pos, 100 + random.nextInt(400));
	}
}
