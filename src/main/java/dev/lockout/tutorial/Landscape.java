package dev.lockout.tutorial;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The film set: a valley with a lake, a forest and a cliff, high above the middle of the overworld where no round is
 * ever played. It is built once per world, a few columns per tick while everybody is still in the lobby.
 */
public final class Landscape extends FilmSet {
	/** Raise this when the valley changes, so that existing worlds build it again. */
	public static final int VERSION = 1;
	public static final BlockPos ORIGIN = new BlockPos(0, 212, 0);
	public static final Vec3 MIDDLE = new Vec3(0.5, 212, 0.5);
	private static final int RADIUS = 64;
	private static final int DEPTH = 10;
	private static final int COLUMNS_PER_TICK = 110;
	private static final SimplexNoise NOISE = new SimplexNoise(RandomSource.create(26));
	private final List<BlockPos> columns = new ArrayList<>();
	private final RandomSource random = RandomSource.create(4);
	private int next;
	private int trees;
	private boolean built;

	public Landscape(ServerLevel level, boolean built) {
		super(level, ORIGIN, -8, 34);
		this.built = built;
		if (built) return;
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) if (inside(x, z)) columns.add(new BlockPos(x, 0, z));
		}
		columns.sort(Comparator.comparingInt(c -> c.getX() * c.getX() + c.getZ() * c.getZ()));
		hold(true);
	}

	public boolean built() {
		return built;
	}

	@Override
	public boolean ready() {
		return built && loaded();
	}

	@Override
	public double ground(int x, int z) {
		return Math.max(-0.4, feet(x, z));
	}

	/** @return true once, in the moment the valley is complete */
	public boolean build() {
		if (built || !loaded()) return false;
		if (next == 0) biome();
		for (int i = 0; i < COLUMNS_PER_TICK && next < columns.size(); i++) column(columns.get(next++));
		if (next < columns.size()) return false;
		if (trees < columns.size()) {
			for (int i = 0; i < 700 && trees < columns.size(); i++) grow(columns.get(trees++));
			return false;
		}
		built = true;
		columns.clear();
		hold(false);
		Lockout.LOGGER.info("Built the valley for the trailers");
		return true;
	}

	private void biome() {
		Holder<Biome> biome = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.FLOWER_FOREST);
		for (int x = -CHUNKS; x <= CHUNKS; x++) {
			for (int z = -CHUNKS; z <= CHUNKS; z++) {
				BlockPos from = new BlockPos(x * 16, ORIGIN.getY() - 20, z * 16);
				FillBiomeCommand.fill(level, from, from.offset(15, 80, 15), biome);
			}
		}
	}

	private static double smooth(double from, double to, double value) {
		double t = Math.clamp((value - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	private static boolean inside(int x, int z) {
		double angle = Math.atan2(x, z);
		return Math.hypot(x, z) < 57 + 5 * NOISE.get(Math.sin(angle) * 1.6, Math.cos(angle) * 1.6);
	}

	/** Height of the ground relative to the origin: 0 means that feet stand at y 0. The middle is flat on purpose. */
	public static int feet(int x, int z) {
		// The place in front of the cliff, where people dig.
		if (Math.abs(x) < 18 && z < -20 && z > -30) return 0;
		double r = Math.hypot(x, z);
		double hills = smooth(25, 50, r) * (10 + 6 * NOISE.get(x / 34.0, z / 34.0) + 2 * NOISE.get(x / 11.0, z / 11.0));
		double back = Math.exp(-x * x / 700.0) * smooth(-27, -40, z) * (15 + 4 * NOISE.get(x / 9.0, z / 9.0));
		double height = hills + back;
		if (z <= -30 && Math.abs(x) < 17 - Math.abs(NOISE.get(x / 5.0, 3)) * 2) height = Math.max(height, 13 + 5 * NOISE.get(x / 8.0, z / 8.0));
		double lake = Math.hypot((x - 35) / 1.15, z - 5) + 1.6 * NOISE.get(x / 7.0, z / 7.0);
		if (lake < 18) height *= smooth(10, 18, lake);
		if (lake < 11) height = -Math.max(0, (11 - lake) * 0.45);
		return (int) Math.floor(height + 0.001);
	}

	private static boolean water(int x, int z) {
		return feet(x, z) < 0;
	}

	private void set(int x, int y, int z, Block block) {
		set(x, y, z, block.defaultBlockState());
	}

	private void set(int x, int y, int z, BlockState state) {
		BlockPos pos = ORIGIN.offset(x, y, z);
		if (level.getBlockState(pos) != state) level.setBlock(pos, state, FLAGS);
	}

	private void column(BlockPos at) {
		int x = at.getX();
		int z = at.getZ();
		int top = feet(x, z);
		int slope = 0;
		for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) slope = Math.max(slope, top - feet(x + d[0], z + d[1]));
		boolean lake = top < 0;
		boolean shore = !lake && (water(x + 2, z) || water(x - 2, z) || water(x, z + 2) || water(x, z - 2));
		boolean rock = slope > 2;
		for (int y = 40; y >= top; y--) set(x, y, z, lake && y < 0 ? Blocks.WATER : Blocks.AIR);
		int bottom = Math.min(top, 0) - DEPTH;
		for (int y = top - 1; y >= bottom; y--) {
			int deep = top - 1 - y;
			Block block;
			if (lake) block = deep < 2 ? (random.nextInt(4) == 0 ? Blocks.CLAY : Blocks.SAND) : Blocks.STONE;
			else if (shore) block = deep < 2 ? Blocks.SAND : Blocks.STONE;
			else if (rock || deep > 3) block = stone(x, y, z);
			else block = deep == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT;
			set(x, y, z, block);
		}
		if (lake || shore || rock || z < -25 && Math.abs(x) < 18) return;
		double wild = NOISE.get(x / 9.0, z / 9.0);
		double r = Math.hypot(x, z);
		int roll = random.nextInt(100);
		int grass = r < 22 ? 9 : 22;
		if (roll < grass) {
			set(x, top, z, roll % 9 == 0 ? Blocks.FERN : Blocks.SHORT_GRASS);
		} else if (roll > 100 - (wild > 0.25 ? 14 : 3)) {
			Block[] flowers = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.PINK_TULIP};
			set(x, top, z, flowers[Math.floorMod((int) Math.floor(NOISE.get(x / 14.0, z / 14.0) * 5 + random.nextInt(2)), flowers.length)]);
		}
	}

	private Block stone(int x, int y, int z) {
		double n = NOISE.get(x / 6.0 + y / 9.0, z / 6.0 - y / 4.0);
		if (n > 0.6) return Blocks.ANDESITE;
		if (n < -0.65) return Blocks.TUFF;
		int roll = random.nextInt(260);
		return roll == 0 ? Blocks.IRON_ORE : roll == 1 ? Blocks.COAL_ORE : roll == 2 ? Blocks.COPPER_ORE : Blocks.STONE;
	}

	private void grow(BlockPos at) {
		int x = at.getX();
		int z = at.getZ();
		double r = Math.hypot(x, z);
		if (r < 28 || r > 55 || random.nextInt(38) != 0) return;
		int top = feet(x, z);
		if (top < 0 || z < -24 && Math.abs(x) < 19) return;
		BlockPos pos = ORIGIN.offset(x, top, z);
		if (!level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) return;
		ResourceKey<Feature> kind;
		if (z > 18 && x > -20) kind = TreeFeatures.CHERRY;
		else if (z < -14) kind = random.nextBoolean() ? TreeFeatures.SPRUCE : TreeFeatures.PINE;
		else kind = random.nextInt(4) == 0 ? TreeFeatures.BIRCH : random.nextInt(3) == 0 ? TreeFeatures.FANCY_OAK : TreeFeatures.OAK;
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
		level.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(kind).value()
				.place(level, level.getChunkSource().getGenerator(), random, pos);
	}
}
