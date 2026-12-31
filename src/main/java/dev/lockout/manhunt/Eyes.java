package dev.lockout.manhunt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.function.Predicate;

/** Looks around in the chunks that are there anyway. */
final class Eyes {
	private Eyes() {
	}

	/** What a place is worth to him, the less the better, or a negative number for not at all. */
	interface Price {
		double of(BlockPos pos, BlockState state);
	}

	static BlockPos find(ServerLevel level, BlockPos from, int chunks, int up, int down, Predicate<BlockState> what, Price price) {
		BlockPos best = null;
		double least = Double.MAX_VALUE;
		int cx = from.getX() >> 4, cz = from.getZ() >> 4;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int r = 0; r <= chunks; r++) {
			// Nothing in this ring can be nearer than what he has.
			if (least < (r - 1) * 16) break;
			for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
				if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx + dx, cz + dz);
				if (chunk == null) continue;
				LevelChunkSection[] sections = chunk.getSections();
				for (int i = 0; i < sections.length; i++) {
					int base = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
					if (base > from.getY() + up || base + 15 < from.getY() - down || sections[i].hasOnlyAir() || !sections[i].maybeHas(what)) continue;
					for (int y = 0; y < 16; y++) {
						if (base + y > from.getY() + up || base + y < from.getY() - down) continue;
						for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
							BlockState s = sections[i].getBlockState(x, y, z);
							if (!what.test(s)) continue;
							p.set((cx + dx << 4) + x, base + y, (cz + dz << 4) + z);
							// The way counts more than the price, so most places need no closer look.
							if (Math.sqrt(p.distSqr(from)) * 0.7 >= least) continue;
							double now = price.of(p, s);
							if (now < 0 || now >= least) continue;
							least = now;
							best = p.immutable();
						}
					}
				}
			}
		}
		return best;
	}

	/** Air on one side: somebody who walks through a cave would see it. */
	static boolean open(ServerLevel level, BlockPos pos) {
		for (Direction d : Direction.values()) if (state(level, pos.relative(d)).isAir()) return true;
		return false;
	}

	/** Nobody wants what lava runs out behind. */
	static boolean safe(ServerLevel level, BlockPos pos) {
		for (Direction d : Direction.values()) if (state(level, pos.relative(d)).getFluidState().is(FluidTags.LAVA)) return false;
		return true;
	}

	/** Under water everything takes five times as long, and that is longer than anybody can hold his breath. */
	static boolean dry(ServerLevel level, BlockPos pos) {
		for (Direction d : Direction.values()) if (!state(level, pos.relative(d)).getFluidState().isEmpty()) return false;
		return true;
	}

	static BlockState state(ServerLevel level, BlockPos pos) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		return chunk == null ? net.minecraft.world.level.block.Blocks.VOID_AIR.defaultBlockState() : chunk.getBlockState(pos);
	}

	private static int roof(ServerLevel level, BlockPos p) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
		return chunk == null ? p.getY() : chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX() & 15, p.getZ() & 15) + 1;
	}

	/** How long the way there takes, a quarter of it in ticks: a step in the sun is nothing, one through rock costs a lot, and down goes faster than along. */
	static double toil(ServerLevel level, BlockPos from, BlockPos to) {
		double flat = Math.hypot(from.getX() - to.getX(), from.getZ() - to.getZ());
		int in = Math.max(0, roof(level, from) - from.getY()), down = Math.max(0, roof(level, to) - to.getY() - 1), dy = Math.abs(from.getY() - to.getY());
		double through = flat * (Math.max(in, down) > 3 ? 25 : 4) + dy * (Math.max(in, down) > 3 ? 20 : 6), over = in * 11 + flat * 4 + down * 20;
		return Math.min(through, over) / 4;
	}

	static double way(BlockPos a, BlockPos b) {
		double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
		return Math.sqrt(dx * dx + dz * dz) + Math.abs(a.getY() - b.getY()) * 1.6;
	}
}
