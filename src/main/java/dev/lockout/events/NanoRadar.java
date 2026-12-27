package dev.lockout.events;

import dev.lockout.game.Tracker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What lies around a player, found out a few thousand blocks per tick, the nearest first. */
final class NanoRadar {
	static final int WIDE = 32;
	static final int HIGH = 20;
	private static final int PER_TICK = 5000;
	/** All offsets, sorted by distance, packed into one number each. */
	private static final int[] ORDER = order();

	/** One look around. */
	static final class Finds {
		final List<BlockPos> ores = new ArrayList<>();
		final List<BlockPos> logs = new ArrayList<>();
		final List<BlockPos> crops = new ArrayList<>();
		final List<BlockPos> boxes = new ArrayList<>();
		/** Stone that can be seen, for those who have found no ore. */
		final List<BlockPos> rock = new ArrayList<>();
		/** The nearest ones of every kind of block. */
		final Map<Block, List<BlockPos>> kinds = new HashMap<>();
		boolean whole;
	}

	private Finds last;
	private Finds now = new Finds();
	private BlockPos center;
	private ServerLevel level;
	private int next;

	private static int[] order() {
		long[] all = new long[(WIDE * 2 + 1) * (WIDE * 2 + 1) * (HIGH * 2 + 1)];
		int n = 0;
		for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) for (int y = -HIGH; y <= HIGH; y++) {
			if (x * x + z * z <= WIDE * WIDE) all[n++] = (long) (x * x + y * y + z * z) << 32 | (x + 64) << 16 | (y + 64) << 8 | (z + 64);
		}
		Arrays.sort(all, 0, n);
		int[] sorted = new int[n];
		for (int i = 0; i < n; i++) sorted[i] = (int) all[i];
		return sorted;
	}

	/** The last whole look around, or as much of the first one as there is. */
	Finds finds() {
		return last != null ? last : now;
	}

	/** Everything has changed. */
	void forget() {
		last = null;
		now = new Finds();
		center = null;
	}

	void tick(ServerLevel level, BlockPos around) {
		if (this.level != level) forget();
		this.level = level;
		if (center == null) {
			center = around.immutable();
			next = 0;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int end = Math.min(ORDER.length, next + PER_TICK); next < end; next++) {
			int o = ORDER[next];
			pos.set(center.getX() + (o >> 16) - 64, center.getY() + (o >> 8 & 255) - 64, center.getZ() + (o & 255) - 64);
			if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) continue;
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) look(pos, state);
		}
		if (next < ORDER.length) return;
		now.whole = true;
		last = now;
		now = new Finds();
		center = null;
	}

	private void look(BlockPos pos, BlockState state) {
		if (Tracker.isOre(state)) keep(now.ores, pos, 160);
		else if (state.is(BlockTags.LOGS)) keep(now.logs, pos, 200);
		else if (ripe(state)) keep(now.crops, pos, 200);
		else if (state.hasBlockEntity() && level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) keep(now.boxes, pos, 40);
		else if (now.rock.size() < 30 && (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(Blocks.END_STONE)) && bare(pos)) now.rock.add(pos.immutable());
		keep(now.kinds.computeIfAbsent(state.getBlock(), b -> new ArrayList<>()), pos, 24);
	}

	private boolean bare(BlockPos pos) {
		for (var d : net.minecraft.core.Direction.values()) if (level.getBlockState(pos.relative(d)).isAir()) return true;
		return false;
	}

	private static void keep(List<BlockPos> list, BlockPos pos, int most) {
		if (list.size() < most) list.add(pos.immutable());
	}

	/** Something to eat, ready to be harvested. */
	static boolean ripe(BlockState state) {
		if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
		if (state.is(Blocks.SWEET_BERRY_BUSH)) return state.getValue(SweetBerryBushBlock.AGE) >= 2;
		if (state.is(Blocks.COCOA)) return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
		if (state.is(Blocks.NETHER_WART)) return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
		return state.is(Blocks.MELON) || state.is(Blocks.CAVE_VINES) && CaveVines.hasGlowBerries(state) || state.is(Blocks.CAVE_VINES_PLANT) && CaveVines.hasGlowBerries(state);
	}
}
