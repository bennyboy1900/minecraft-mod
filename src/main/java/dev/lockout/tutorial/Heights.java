package dev.lockout.tutorial;

import dev.lockout.Lockout;
import dev.lockout.world.Chunks;
import dev.lockout.world.Painter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** The set for Lucky Pillars: six pillars around a small island, nothing below. Built anew for every trailer, far away from the arena. */
public final class Heights extends FilmSet {
	public static final BlockPos ORIGIN = new BlockPos(0, 120, -6000);
	public static final Vec3 MIDDLE = Vec3.atBottomCenterOf(ORIGIN);
	/** Feet of the players on their pillars, starting in the south. */
	static final int[][] PILLARS = {{0, 22}, {19, 11}, {19, -11}, {0, -22}, {-19, -11}, {-19, 11}};
	/** Feet on the island in the middle. */
	static final int ISLAND = 1;
	private static final int DEPTH = 38;
	private static final int CHUNKS_PER_TICK = 16;
	private static final int[][] FAR = {{58, -34, 6, 7}, {-62, -20, -4, 8}, {-48, -56, 10, 6}, {30, -66, -2, 9}, {66, 26, -6, 6}, {-60, 40, 3, 7}, {8, 70, -8, 8}};

	private final Painter paint;
	private final RandomSource random = RandomSource.create(9);
	private int step;

	public Heights(ServerLevel level) {
		super(level, ORIGIN, -44, 24);
		paint = new Painter(level, ORIGIN);
	}

	@Override
	public boolean ready() {
		if (!loaded()) return false;
		int side = CHUNKS * 2 + 1;
		if (step < side * side) {
			ChunkPos centre = ChunkPos.containing(ORIGIN);
			for (int i = 0; i < CHUNKS_PER_TICK && step < side * side; i++, step++) {
				Chunks.erase(level, new ChunkPos(centre.x() + step % side - CHUNKS, centre.z() + step / side - CHUNKS));
			}
			return false;
		}
		int next = step++ - side * side;
		if (next == 0) sky("classic");
		else if (next <= PILLARS.length) pillar(PILLARS[next - 1][0], PILLARS[next - 1][1]);
		else if (next == PILLARS.length + 1) middle();
		else if (next < PILLARS.length + 2 + FAR.length) {
			int[] far = FAR[next - PILLARS.length - 2];
			island(far[0], far[2], far[1], far[3], "grass_block", "dirt", "stone");
			tree(far[0], far[2] + 1, far[1]);
		} else return true;
		return false;
	}

	@Override
	public double ground(int x, int z) {
		return Math.hypot(x, z) < 7 ? ISLAND : 0;
	}

	/** Sky and light of one of the maps. */
	void sky(String map) {
		var biome = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(ResourceKey.create(Registries.BIOME, Lockout.id("pillars_" + map)));
		for (int x = -CHUNKS; x <= CHUNKS; x++) {
			for (int z = -CHUNKS; z <= CHUNKS; z++) {
				BlockPos from = ORIGIN.offset(x * 16, -48, z * 16);
				FillBiomeCommand.fill(level, from, from.offset(15, 95, 15), biome);
			}
		}
	}

	private String brick() {
		return switch (random.nextInt(9)) {
			case 0, 1 -> "cracked_stone_bricks";
			case 2, 3 -> "mossy_stone_bricks";
			case 4 -> "andesite";
			default -> "stone_bricks";
		};
	}

	private void pillar(int cx, int cz) {
		for (int y = -DEPTH; y < 0; y++) {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					boolean corner = x != 0 && z != 0;
					// Broken off at the bottom instead of cut.
					if (y < -DEPTH + 9 && random.nextInt(9) > y + DEPTH + (corner ? -3 : 2)) continue;
					paint.set(cx + x, y, cz + z, y == -1 ? x == 0 && z == 0 ? "chiseled_stone_bricks" : corner ? "polished_andesite" : "smooth_stone" : y == -2 ? "stone_bricks" : brick());
				}
			}
		}
	}

	private void island(int cx, int top, int cz, double radius, String surface, String below, String body) {
		int r = (int) Math.ceil(radius) + 1;
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				double d = Math.hypot(x, z) / (radius + Math.sin(Math.atan2(x, z) * 5 + cx) * 0.8);
				if (d >= 1) continue;
				double hang = Math.pow(1 - d, 0.7) * radius * 1.5 + random.nextDouble() * 1.6;
				for (int k = 0; k <= hang; k++) paint.set(cx + x, top - k, cz + z, k == 0 ? surface : k < 3 ? below : body);
			}
		}
	}

	private void middle() {
		island(0, ISLAND - 1, 0, 6.2, "stone_bricks", "stone", "stone");
		for (int x = -6; x <= 6; x++) {
			for (int z = -6; z <= 6; z++) {
				double d = Math.hypot(x, z);
				if (d < 5) paint.set(x, ISLAND - 1, z, d < 2.4 ? "polished_andesite" : brick());
			}
		}
		for (int[] c : new int[][] {{4, -3}, {-4, -3}, {4, 3}, {-4, 3}}) {
			int height = 2 + random.nextInt(3);
			for (int y = 0; y < height; y++) paint.set(c[0], ISLAND + y, c[1], y == 0 ? "chiseled_stone_bricks" : brick());
			paint.set(c[0], ISLAND + height, c[1], "lantern");
		}
		paint.set(0, ISLAND - 1, 0, "sea_lantern");
		paint.set(0, ISLAND, 0, "chest[facing=south]");
		paint.set(2, ISLAND, -2, "barrel[facing=up]");
		paint.set(-3, ISLAND, 0, "barrel[facing=up]");
	}

	private void tree(int x, int y, int z) {
		for (int h = 0; h < 5; h++) paint.set(x, y + h, z, "oak_log");
		for (int dx = -2; dx <= 2; dx++) for (int dy = 0; dy < 4; dy++) for (int dz = -2; dz <= 2; dz++) {
			if (Math.abs(dx) + Math.abs(dz) + Math.max(0, dy - 1) * 2 > 3 + random.nextInt(2) || dx == 0 && dz == 0 && dy < 2) continue;
			paint.set(x + dx, y + 3 + dy, z + dz, "oak_leaves[persistent=true]");
		}
	}
}
