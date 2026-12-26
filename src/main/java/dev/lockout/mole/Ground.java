package dev.lockout.mole;

import dev.lockout.Lockout;
import dev.lockout.world.Chunks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Owns the town in the world: puts it there, keeps it loaded, and takes back what a round has done to it. */
public final class Ground {
	static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
	private static final long BUSY = 34_000_000L, QUIET = 6_000_000L;
	private static final int R = Canvas.REACH >> 4;

	private final ServerLevel level;
	private final ArrayDeque<Runnable> steps = new ArrayDeque<>();
	private CompletableFuture<Canvas> painting;
	private Canvas canvas;
	private volatile Nav nav;
	private int total;
	private boolean loaded, standing;
	/** Ticks until an empty town is no longer kept in memory, or -1. */
	private int leaving = -1;

	public Ground(ServerLevel level) {
		this.level = level;
	}

	ServerLevel level() {
		return level;
	}

	Nav nav() {
		return nav;
	}

	/** Asking twice does no harm. */
	public void open() {
		leaving = -1;
		if (loaded) return;
		force(true);
		sweep();
		painting = CompletableFuture.supplyAsync(() -> {
			Canvas c = Builder.paint();
			nav = new Nav(c);
			return c;
		});
	}

	private void force(boolean on) {
		loaded = on;
		for (ChunkPos pos : chunks()) level.setChunkForced(pos.x(), pos.z(), on);
	}

	private static List<ChunkPos> chunks() {
		List<ChunkPos> list = new ArrayList<>();
		int cx = Town.ORIGIN.getX() >> 4, cz = Town.ORIGIN.getZ() >> 4;
		for (int z = -R; z < R; z++) for (int x = -R; x < R; x++) list.add(new ChunkPos(cx + x, cz + z));
		return list;
	}

	public boolean ready() {
		return standing && steps.isEmpty();
	}

	public float progress() {
		if (standing) return 1;
		return total == 0 ? 0.02F : 1 - steps.size() / (float) total;
	}

	public void tick() {
		if (leaving > 0 && --leaving == 0) {
			leaving = -1;
			sweep();
			force(false);
			canvas = null;
			painting = null;
			standing = false;
			steps.clear();
			total = 0;
			return;
		}
		if (painting != null && painting.isDone()) {
			canvas = painting.join();
			painting = null;
			for (ChunkPos pos : chunks()) steps.add(() -> write(pos));
			for (ChunkPos pos : chunks()) steps.add(() -> connect(pos));
			total = steps.size();
		}
		long end = System.nanoTime() + (standing ? QUIET : BUSY);
		while (!steps.isEmpty() && System.nanoTime() < end) steps.poll().run();
		if (canvas != null && steps.isEmpty()) standing = true;
	}

	private interface Cell {
		void at(int x, int y, int z);
	}

	private static void each(ChunkPos pos, Cell cell) {
		int x0 = pos.getMinBlockX() - Town.ORIGIN.getX(), z0 = pos.getMinBlockZ() - Town.ORIGIN.getZ();
		for (int y = Canvas.LOW; y < Canvas.HIGH; y++) for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) cell.at(x, y, z);
	}

	private void write(ChunkPos pos) {
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState[][] layers = new BlockState[level.getHeight()][256];
		for (BlockState[] layer : layers) java.util.Arrays.fill(layer, air);
		int base = Town.ORIGIN.getY() - level.getMinY();
		each(pos, (x, y, z) -> layers[y + base][(z & 15) << 4 | x & 15] = canvas.get(x, y, z));
		Chunks.biome(level.getChunk(pos.x(), pos.z()), "mole_mine", "mole_town", Town.ORIGIN.getY() - 4);
		Chunks.write(level, pos, new Chunks.Column(layers, Map.of()));
	}

	/** Fences, panes, walls and stairs look at their neighbours. The memory learns how they turned out. */
	private void connect(ChunkPos pos) {
		each(pos, (x, y, z) -> {
			BlockState state = canvas.get(x, y, z);
			Block block = state.getBlock();
			if (!(block instanceof FenceBlock || block instanceof IronBarsBlock || block instanceof WallBlock || block instanceof StairBlock)) return;
			BlockPos at = Town.pos(x, y, z);
			BlockState joined = Block.updateFromNeighbourShapes(state, level, at);
			if (joined == state || joined.getBlock() != block) return;
			level.setBlock(at, joined, FLAGS);
			canvas.put(x, y, z, joined);
		});
	}

	/** Everything back to where it belongs, a few chunks each tick. */
	void repair() {
		if (!standing) return;
		sweep();
		for (ChunkPos pos : chunks()) steps.add(() -> each(pos, (x, y, z) -> restore(x, y, z)));
	}

	void restore(int x, int y, int z) {
		BlockPos at = Town.pos(x, y, z);
		BlockState wanted = canvas.get(x, y, z);
		if (level.getBlockState(at) != wanted) level.setBlock(at, wanted, FLAGS);
	}

	/** How a place looks when nobody has touched it. */
	BlockState original(BlockPos at) {
		BlockPos p = at.subtract(Town.ORIGIN);
		return canvas == null ? Blocks.AIR.defaultBlockState() : canvas.get(p.getX(), p.getY(), p.getZ());
	}

	/** Everything that lives or lies around, but no players. */
	void sweep() {
		List<Entity> all = new ArrayList<>();
		level.getAllEntities().forEach(e -> {
			if (!(e instanceof ServerPlayer) && Town.inside(e.position())) all.add(e);
		});
		all.forEach(Entity::discard);
	}

	/** Nobody needs the town at the moment. It stays for a while, in case the next round begins right away. */
	public void leave() {
		if (loaded) leaving = 20 * 15;
	}

	static void warn(String text) {
		Lockout.LOGGER.warn("Mole: {}", text);
	}
}
