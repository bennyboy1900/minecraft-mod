package dev.lockout.game;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Finds a fresh area for every round, loads it while the show is still running and picks comparable starting points. */
final class Spawns {
	private static final int RADIUS = 2;
	/** After this long the best position so far is used, even if the area is not perfect. */
	private static final int PATIENCE = 20 * 60;
	/** How far from the start a respawn may be moved to find firm ground. */
	private static final int SEARCH = 40;

	private final ServerLevel level;
	private final List<ChunkPos> areas = new ArrayList<>();
	private BlockPos center = BlockPos.ZERO;
	private int waited;

	Spawns(ServerLevel level) {
		this.level = level;
	}

	/**
	 * Chooses the region from the biome map alone, which is fast because no terrain has to exist yet.
	 *
	 * @param minDistance keeps rounds apart from each other
	 */
	void choose(long seed, int teams, String type, int minDistance, int maxDistance) {
		release();
		Random random = dev.lockout.core.Seeds.random(seed);
		int spacing = switch (type) {
			case "same" -> 0;
			case "nearby" -> 48;
			case "spread" -> 320;
			default -> 160;
		};
		NoiseBiomeResolver biomes = level.getChunkSource().getGenerator().getBiomeSource()
				.createUncachedResolver(level.getChunkSource().randomState());
		double bestScore = -1;
		List<ChunkPos> best = List.of();
		for (int attempt = 0; attempt < 60 && bestScore < 1; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double distance = minDistance + random.nextDouble() * (maxDistance - minDistance);
			int x = (int) (Math.cos(angle) * distance);
			int z = (int) (Math.sin(angle) * distance);
			List<ChunkPos> spots = new ArrayList<>();
			double score = 0;
			int count = spacing == 0 ? 1 : teams;
			double turn = random.nextDouble() * Math.PI * 2;
			double ring = count == 1 ? 0 : Math.max(spacing, spacing / (2 * Math.sin(Math.PI / count)));
			for (int i = 0; i < count; i++) {
				double a = turn + Math.PI * 2 * i / count;
				int sx = x + (int) (Math.cos(a) * ring);
				int sz = z + (int) (Math.sin(a) * ring);
				spots.add(new ChunkPos(sx >> 4, sz >> 4));
				score += biomeScore(biomes, sx, sz);
			}
			score /= count;
			if (score > bestScore) {
				bestScore = score;
				best = spots;
				center = new BlockPos(x, 64, z);
			}
		}
		areas.addAll(best);
		areas.forEach(c -> level.getChunkSource().addTicketWithRadius(TicketType.FORCED, c, RADIUS + 1));
		waited = 0;
		Lockout.LOGGER.info("Next round starts around {} {} (area score {})", center.getX(), center.getZ(), bestScore);
	}

	/** Everybody together somewhere else in the same region. */
	void move(BlockPos to) {
		if (to.equals(center)) return;
		release();
		center = to;
		ChunkPos area = ChunkPos.containing(to);
		areas.add(area);
		level.getChunkSource().addTicketWithRadius(TicketType.FORCED, area, RADIUS + 1);
		Lockout.LOGGER.info("Next round starts around {} {} instead", to.getX(), to.getZ());
	}

	private double biomeScore(NoiseBiomeResolver biomes, int x, int z) {
		double score = 0;
		int samples = 0;
		for (int dx = -48; dx <= 48; dx += 24) {
			for (int dz = -48; dz <= 48; dz += 24) {
				Holder<Biome> biome = biomes.getNoiseBiome(QuartPos.fromBlock(x + dx), QuartPos.fromBlock(72), QuartPos.fromBlock(z + dz));
				samples++;
				if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(Biomes.DEEP_DARK)) return 0;
				if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE)) score += 1.5;
				else if (biome.is(Biomes.PLAINS) || biome.is(BiomeTags.IS_SAVANNA) || biome.is(Biomes.MEADOW)) score += 1;
				else if (biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_BADLANDS) || biome.is(BiomeTags.IS_MOUNTAIN)) score += 0.2;
				else score += 0.5;
			}
		}
		return Math.min(1, score / samples);
	}

	BlockPos center() {
		return center;
	}

	/** Asked every tick while waiting. Generation runs on worker threads, so nothing stalls here. */
	boolean ready() {
		waited++;
		for (ChunkPos area : areas) {
			for (int dx = -RADIUS; dx <= RADIUS; dx++) {
				for (int dz = -RADIUS; dz <= RADIUS; dz++) {
					if (level.getChunkSource().getChunkNow(area.x() + dx, area.z() + dz) == null) return waited > PATIENCE;
				}
			}
		}
		return true;
	}

	/** One position per team; with "same" everyone shares the first one. */
	List<BlockPos> positions(int teams) {
		List<BlockPos> found = new ArrayList<>();
		for (ChunkPos area : areas) found.add(bestColumn(area));
		while (found.size() < teams) found.add(found.getFirst());
		return found;
	}

	private BlockPos bestColumn(ChunkPos area) {
		BlockPos best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		int middleX = area.getMiddleBlockX();
		int middleZ = area.getMiddleBlockZ();
		int logs = 0;
		for (int dx = -24; dx <= 24; dx += 3) {
			for (int dz = -24; dz <= 24; dz += 3) {
				BlockPos ground = ground(middleX + dx, middleZ + dz);
				if (ground == null) continue;
				if (level.getBlockState(ground.above()).is(BlockTags.LOGS)) logs++;
				double score = safety(ground) - Math.hypot(dx, dz) * 0.05;
				if (score > bestScore) {
					bestScore = score;
					best = ground.above();
				}
			}
		}
		if (best == null || bestScore < -50) {
			// Nothing solid here, for example a lake. A small raft is fairer than drowning.
			int y = Math.max(level.getSeaLevel(), level.getHeight(Heightmap.Types.WORLD_SURFACE, middleX, middleZ));
			best = new BlockPos(middleX, y + 1, middleZ);
			for (BlockPos pos : BlockPos.betweenClosed(best.offset(-1, -1, -1), best.offset(1, -1, 1))) {
				level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
			}
		}
		Lockout.LOGGER.debug("Spawn {} with score {} and {} trees around", best, bestScore, logs);
		return best.immutable();
	}

	/** The given start, or the closest safe surface if somebody built there or an event took the ground away. Null if there is none. */
	BlockPos near(BlockPos start) {
		if (free(start)) return start;
		for (int ring = 0; ring <= SEARCH; ring++) {
			for (int dx = -ring; dx <= ring; dx++) {
				for (int dz = -ring; dz <= ring; dz += Math.abs(dx) == ring ? 1 : Math.max(1, ring * 2)) {
					int x = start.getX() + dx;
					int z = start.getZ() + dz;
					level.getChunk(x >> 4, z >> 4);
					BlockPos feet = ground(x, z).above();
					if (free(feet)) return feet;
				}
			}
		}
		return null;
	}

	/** Room for a player, with firm ground below. */
	private boolean free(BlockPos feet) {
		BlockPos below = feet.below();
		BlockState floor = level.getBlockState(below);
		return floor.isFaceSturdy(level, below, Direction.UP) && !floor.is(Blocks.MAGMA_BLOCK) && open(feet) && open(feet.above());
	}

	private boolean open(BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty() && !state.is(BlockTags.FIRE);
	}

	private BlockPos ground(int x, int z) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk == null) return null;
		int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
		return new BlockPos(x, y, z);
	}

	private double safety(BlockPos ground) {
		double score = 0;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				BlockPos at = ground(ground.getX() + dx, ground.getZ() + dz);
				if (at == null) return -100;
				BlockState state = level.getBlockState(at);
				if (state.getFluidState().is(FluidTags.LAVA)) return -100;
				if (state.getFluidState().is(FluidTags.WATER)) score -= 8;
				score -= Math.abs(at.getY() - ground.getY()) * 1.5;
				if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) score -= 3;
			}
		}
		if (!level.getBlockState(ground.above()).isAir() && !level.getBlockState(ground.above()).canBeReplaced()) score -= 40;
		if (!level.getBlockState(ground.above(2)).isAir()) score -= 20;
		return score;
	}

	void release() {
		areas.forEach(c -> level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, c, RADIUS + 1));
		areas.clear();
	}
}
