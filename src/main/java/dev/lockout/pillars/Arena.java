package dev.lockout.pillars;

import dev.lockout.Lockout;
import dev.lockout.world.Chunks;
import dev.lockout.world.Painter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The place of a round: an empty stretch of the stage dimension, far away from the lobby. Everything is built and wiped
 * here in small steps, so that the server never stands still. Coordinates are relative to the centre, heights are real.
 */
public final class Arena {
	/** Blocks from the lobby to the arena. The clients tell the two apart by this. */
	public static final int Z = 6000;
	public static final int NEAR = 4000;
	/** Behind this the studio of the quiz begins. */
	private static final int FAR = 9000;
	/** Height of the ground the players start on. */
	public static final int TOP = 120;
	/** Room between the outer pillars and the border. */
	public static final int MARGIN = 24;
	private static final int SCENERY = 96;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;

	public final ServerLevel level;
	public final Random random;
	/** Distance of the outermost pillar from the centre. */
	public final double ring;
	public final int height;
	public final int width;
	/** Feet of the players at the start. */
	public final List<BlockPos> pads = new ArrayList<>();
	private final Painter painter;
	private final ArrayDeque<Runnable> steps = new ArrayDeque<>();
	private final int[] perm = new int[512];
	private int total;

	Arena(ServerLevel level, long seed, int players, int spacing, int height, int width, double core, String layout) {
		this.level = level;
		this.random = new Random(seed);
		this.height = height;
		this.width = width;
		this.painter = new Painter(level, new BlockPos(0, 0, Z));
		for (double[] p : Layouts.place(layout, players, spacing, core + spacing * 0.6 + width / 2.0, random)) {
			pads.add(new BlockPos((int) Math.round(p[0]), TOP + 1, Z + (int) Math.round(p[1])));
		}
		ring = pads.stream().mapToDouble(p -> Math.hypot(p.getX(), p.getZ() - Z)).max().orElse(spacing);
		List<Integer> numbers = new ArrayList<>();
		for (int i = 0; i < 256; i++) numbers.add(i);
		java.util.Collections.shuffle(numbers, random);
		for (int i = 0; i < 512; i++) perm[i] = numbers.get(i & 255);
	}

	public static boolean inside(Vec3 pos) {
		return pos.z > NEAR && pos.z < FAR;
	}

	/** Lowest block of the pillars. */
	public int bottom() {
		return TOP - height;
	}

	public double border() {
		return ring + MARGIN;
	}

	/** Where scenery may begin without anybody ever reaching it. */
	public double outside() {
		return border() + 6;
	}

	public Vec3 centre(double y) {
		return new Vec3(0.5, y, Z + 0.5);
	}

	// ------------------------------------------------------------------ steps

	void step(Runnable step) {
		steps.add(step);
		total++;
	}

	/** Works for a few milliseconds. @return true when everything is done */
	boolean work(long budget) {
		long end = System.nanoTime() + budget;
		while (!steps.isEmpty() && System.nanoTime() < end) steps.poll().run();
		return steps.isEmpty();
	}

	float progress() {
		return total == 0 ? 1 : 1 - steps.size() / (float) total;
	}

	/** Chunks from the centre to the edge of the scenery. */
	int reach() {
		return ((int) outside() + SCENERY + 15) / 16;
	}

	private List<ChunkPos> chunks(int radius) {
		List<ChunkPos> list = new ArrayList<>();
		for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) list.add(new ChunkPos(x, (Z >> 4) + z));
		return list;
	}

	/** Leaves nothing behind, in small bites. Used before and after every round. */
	void wipe(String biome, int least) {
		for (ChunkPos pos : chunks(Math.max(least, reach()))) {
			step(() -> {
				AABB column = new AABB(pos.getMinBlockX(), level.getMinY() - 128, pos.getMinBlockZ(), pos.getMinBlockX() + 16, level.getMaxY() + 256, pos.getMinBlockZ() + 16);
				LevelChunk chunk = level.getChunk(pos.x(), pos.z());
				level.getEntities((Entity) null, column, e -> !(e instanceof Player)).forEach(Entity::discard);
				if (!empty(chunk)) Chunks.erase(level, pos);
				if (biome != null) paint(chunk, biome);
			});
		}
	}

	private static boolean empty(LevelChunk chunk) {
		for (LevelChunkSection section : chunk.getSections()) if (!section.hasOnlyAir()) return false;
		return true;
	}

	/** Sky, fog, light and floating particles of a map come from its biome. */
	private void paint(LevelChunk chunk, String biome) {
		Holder<Biome> holder = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(ResourceKey.create(Registries.BIOME, Lockout.id("pillars_" + biome)));
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			int y = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
			sections[i].fillBiome((x, by, z) -> holder, chunk.getPos().getMinBlockX(), y, chunk.getPos().getMinBlockZ());
		}
		chunk.markUnsaved();
	}

	// ------------------------------------------------------------------ building

	public BlockState state(String id) {
		return painter.state(id);
	}

	public BlockPos at(int x, int y, int z) {
		return new BlockPos(x, y, Z + z);
	}

	public void set(int x, int y, int z, String block) {
		set(x, y, z, painter.state(block));
	}

	public void set(int x, int y, int z, BlockState state) {
		if (y <= level.getMinY() || y >= level.getMaxY()) return;
		BlockPos pos = at(x, y, z);
		level.setBlock(pos, state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below())) ? firm(state) : state, FLAGS);
	}

	/** Loose blocks over nothing would all come down as soon as one next to them changes, and thousands of them stop the server. */
	private static BlockState firm(BlockState state) {
		String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		if (name.endsWith("_concrete_powder")) return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name.replace("_powder", ""))).defaultBlockState();
		return (state.is(Blocks.SAND) ? Blocks.SANDSTONE : state.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE : Blocks.ANDESITE).defaultBlockState();
	}

	public boolean air(int x, int y, int z) {
		return level.getBlockState(at(x, y, z)).isAir();
	}

	/** Only where nothing is yet. */
	public void add(int x, int y, int z, String block) {
		if (y > level.getMinY() && y < level.getMaxY() && air(x, y, z)) set(x, y, z, block);
	}

	public void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) mix(x, y, z, block);
	}

	/** A block out of "stone*3 andesite", chosen by weight. Nearby places prefer the same block, which reads as veins instead of noise. */
	public String pick(String palette, int x, int y, int z) {
		String[] parts = palette.split(" ");
		if (parts.length == 1 && parts[0].indexOf('*') < 0) return parts[0];
		double[] weights = new double[parts.length];
		double sum = 0;
		for (int i = 0; i < parts.length; i++) {
			int star = parts[i].indexOf('*');
			weights[i] = star < 0 ? 1 : Double.parseDouble(parts[i].substring(star + 1));
			if (star >= 0) parts[i] = parts[i].substring(0, star);
			sum += weights[i];
		}
		double value = Math.clamp((noise(x * 0.21, y * 0.33, z * 0.21) * 0.62 + 0.5) * 0.75 + hash(x, y, z) * 0.25, 0, 0.9999) * sum;
		for (int i = 0; i < parts.length; i++) if ((value -= weights[i]) < 0) return parts[i];
		return parts[parts.length - 1];
	}

	public void mix(int x, int y, int z, String palette) {
		set(x, y, z, pick(palette, x, y, z));
	}

	/** Always the same number from 0 to 1 for the same place. */
	public double hash(int x, int y, int z) {
		return perm[(perm[(perm[x & 255] + y) & 255] + z) & 255] / 256.0;
	}

	/** Smooth noise, about -1 to 1. */
	public double noise(double x, double y, double z) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
		double u = fade(x - xi), v = fade(y - yi), w = fade(z - zi);
		double value = 0;
		for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++) for (int dz = 0; dz < 2; dz++) {
			value += (dx == 0 ? 1 - u : u) * (dy == 0 ? 1 - v : v) * (dz == 0 ? 1 - w : w) * hash(xi + dx, yi + dy, zi + dz);
		}
		return value * 2 - 1;
	}

	private static double fade(double t) {
		return t * t * (3 - 2 * t);
	}

	/**
	 * A floating island: flat enough on top to walk on, ragged and pointed below.
	 *
	 * @param depth how far the tip hangs down
	 * @param top   palette of the surface, body the rest
	 */
	public void island(int cx, int y, int cz, double radius, double depth, String top, String body) {
		int r = (int) Math.ceil(radius * 1.35);
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			double d = Math.sqrt(x * x + z * z) / (radius * (1 + 0.32 * noise((cx + x) * 0.16, y * 0.1, (cz + z) * 0.16)));
			if (d >= 1) continue;
			double hang = Math.pow(1 - d, 0.75) * depth * (0.72 + 0.5 * noise((cx + x) * 0.35, 7, (cz + z) * 0.35)) + 1;
			int lift = radius > 5 && noise((cx + x) * 0.12, 3, (cz + z) * 0.12) > 0.15 && d < 0.75 ? 1 : 0;
			for (int k = 0; k <= hang; k++) mix(cx + x, y - k, cz + z, k == 0 && lift == 0 ? top : body);
			if (lift > 0) mix(cx + x, y + 1, cz + z, top);
		}
	}

	/** Rough rock that grows out of the ground and gets thinner towards its tip. */
	public void spike(int cx, int y0, int cz, double radius, int height, double leanX, double leanZ, String palette) {
		for (int k = 0; k <= height; k++) {
			double t = k / (double) height;
			double r = radius * Math.pow(1 - t, 0.7) + 0.35;
			double ox = cx + leanX * t * t, oz = cz + leanZ * t * t;
			int reach = (int) Math.ceil(r + 1);
			for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
				int bx = (int) Math.round(ox) + x, bz = (int) Math.round(oz) + z;
				double edge = r * (1 + 0.35 * noise(bx * 0.3, (y0 + k) * 0.22, bz * 0.3));
				if (x * x + z * z <= edge * edge) mix(bx, y0 + k, bz, palette);
			}
		}
	}

	/** Every column of a filled circle. */
	public void disc(int cx, int cz, double radius, java.util.function.BiConsumer<Integer, Integer> column) {
		int r = (int) Math.ceil(radius);
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (x * x + z * z <= radius * radius) column.accept(cx + x, cz + z);
	}

	/** The square a pillar stands on: how far it reaches to the lower and the upper side. */
	public int[] span() {
		return new int[] {-((width - 1) / 2), width / 2};
	}

	/** Runs for every column of every pillar with the pad and the place inside of it. */
	public void pillars(Pillar action) {
		int[] span = span();
		for (int i = 0; i < pads.size(); i++) {
			BlockPos pad = pads.get(i);
			int index = i;
			step(() -> {
				for (int dx = span[0]; dx <= span[1]; dx++) for (int dz = span[0]; dz <= span[1]; dz++) action.column(index, pad.getX(), pad.getZ() - Z, dx, dz);
			});
		}
	}

	public interface Pillar {
		void column(int index, int x, int z, int dx, int dz);
	}

	/** Points in the four corners around the arena. The sides belong to the {@link Backdrop}. */
	public void around(int wanted, double from, double to, java.util.function.BiConsumer<Integer, Integer> action) {
		// Only what stands between the large things of the backdrop.
		int count = Math.max(4, (int) Math.round(wanted * 0.5));
		for (int i = 0; i < count; i++) {
			double angle = Math.PI / 4 + Math.PI / 2 * i + (random.nextDouble() - 0.5) * 0.75;
			double r = outside() + from + random.nextDouble() * (to - from);
			int x = (int) Math.round(Math.sin(angle) * r), z = (int) Math.round(Math.cos(angle) * r);
			step(() -> action.accept(x, z));
		}
	}
}
