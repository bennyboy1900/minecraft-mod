package dev.lockout.world;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiPredicate;

/** Places blocks relative to an origin, described the way commands describe them. */
public final class Painter {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private final ServerLevel level;
	private final BlockPos origin;
	private final Map<String, BlockState> cache = new HashMap<>();

	public Painter(ServerLevel level, BlockPos origin) {
		this.level = level;
		this.origin = origin;
	}

	public BlockState state(String description) {
		return cache.computeIfAbsent(description, d -> {
			try {
				return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, d, false).blockState();
			} catch (CommandSyntaxException e) {
				throw new IllegalArgumentException("Bad block " + d, e);
			}
		});
	}

	public void set(int x, int y, int z, String block) {
		level.setBlock(origin.offset(x, y, z), state(block), FLAGS);
	}

	/** Water that hangs where it is put instead of flowing away. */
	public void still(int x, int y, int z, String block) {
		level.setBlock(origin.offset(x, y, z), state(block), FLAGS | Block.UPDATE_SKIP_ON_PLACE);
	}

	public boolean air(int x, int y, int z) {
		return level.getBlockState(origin.offset(x, y, z)).isAir();
	}

	public void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
			for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
				for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, block);
			}
		}
	}

	/** Fills every column of a square around the origin whose centre passes the test. */
	public void columns(int radius, int y0, int y1, BiPredicate<Integer, Integer> test, String block) {
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				if (!test.test(x, z)) continue;
				for (int y = y0; y <= y1; y++) set(x, y, z, block);
			}
		}
	}

	public static BiPredicate<Integer, Integer> ring(double inner, double outer) {
		return (x, z) -> {
			double d = Math.sqrt(x * x + z * z);
			return d >= inner && d < outer;
		};
	}
}
