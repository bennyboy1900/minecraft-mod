package dev.kilabor.mc;

import dev.kilabor.sim.Grid;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2FloatOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.Deque;

/** Real blocks, seen the way the bots learned to see them. */
public final class McGrid implements Grid {
	private static final Reference2FloatOpenHashMap<BlockState> TOPS = new Reference2FloatOpenHashMap<>();
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
	private static final BlockState AIR_STATE = Blocks.AIR.defaultBlockState();

	private record Change(BlockPos pos, byte block) {
	}

	private final ServerLevel level;
	private final BlockPos origin;
	private final BlockState placed;
	/** What the ground is made of, so that places can be told apart. */
	private final BlockState[] ground;
	private static final BlockState[][] LOOKS = {{Blocks.SMOOTH_STONE.defaultBlockState(), Blocks.POLISHED_ANDESITE.defaultBlockState()}, {Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.CUT_SANDSTONE.defaultBlockState()},
			{Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.MOSS_BLOCK.defaultBlockState()}, {Blocks.PRISMARINE_BRICKS.defaultBlockState(), Blocks.DARK_PRISMARINE.defaultBlockState()},
			{Blocks.END_STONE_BRICKS.defaultBlockState(), Blocks.END_STONE.defaultBlockState()}, {Blocks.NETHER_BRICKS.defaultBlockState(), Blocks.RED_NETHER_BRICKS.defaultBlockState()},
			{Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState()}, {Blocks.OAK_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState()}};
	public static final int THEMES = LOOKS.length;
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	/** What an exercise has put here. Nothing else is ever removed. */
	private final Long2ByteOpenHashMap own = new Long2ByteOpenHashMap();
	/** The next build-up while it is being planned. */
	private Long2ByteOpenHashMap plan;
	private final Deque<Change> queue = new ArrayDeque<>();
	private LevelChunk chunk;
	private int chunkX = Integer.MIN_VALUE, chunkZ;

	public McGrid(ServerLevel level, BlockPos origin, BlockState placed) {
		this(level, origin, placed, 0);
	}

	public McGrid(ServerLevel level, BlockPos origin, BlockState placed, int theme) {
		ground = LOOKS[theme];
		this.level = level;
		this.origin = origin;
		this.placed = placed;
	}

	public BlockState state(int x, int y, int z) {
		int cx = x + origin.getX() >> 4, cz = z + origin.getZ() >> 4;
		if (cx != chunkX || cz != chunkZ || chunk == null) {
			chunk = level.getChunkSource().getChunkNow(cx, cz);
			chunkX = cx;
			chunkZ = cz;
		}
		return chunk == null ? Blocks.STONE.defaultBlockState() : chunk.getBlockState(at.set(x + origin.getX(), y + origin.getY(), z + origin.getZ()));
	}

	/** Chunks can come and go between two ticks. */
	public void fresh() {
		chunk = null;
	}

	static float top(BlockState s) {
		if (s.isAir()) return 0;
		float t = TOPS.getOrDefault(s, -1);
		if (t >= 0) return t;
		VoxelShape shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		t = shape.isEmpty() ? 0 : (float) shape.max(Direction.Axis.Y);
		TOPS.put(s, t);
		return t;
	}

	static byte code(BlockState s) {
		if (s.isAir()) return AIR;
		if (!s.getFluidState().isEmpty() && top(s) == 0) return s.getFluidState().is(FluidTags.LAVA) ? LAVA : WATER;
		return top(s) > 0 ? SOLID : AIR;
	}

	@Override
	public float top(int x, int y, int z) {
		if (plan != null) return Grid.solid(plan.get(BlockPos.asLong(x, y, z))) ? 1 : 0;
		return top(state(x, y, z));
	}

	@Override
	public byte get(int x, int y, int z) {
		return plan != null ? plan.get(BlockPos.asLong(x, y, z)) : code(state(x, y, z));
	}

	@Override
	public void set(int x, int y, int z, byte block) {
		long key = BlockPos.asLong(x, y, z);
		if (plan != null) {
			if (block == AIR) plan.remove(key);
			else plan.put(key, block);
			return;
		}
		if (block == AIR) own.remove(key);
		else own.put(key, block);
		put(new BlockPos(x, y, z), block);
	}

	private void put(BlockPos pos, byte block) {
		level.setBlock(pos.offset(origin), switch (block) {
			case AIR -> AIR_STATE;
			case WATER -> Blocks.WATER.defaultBlockState();
			case LAVA -> Blocks.LAVA.defaultBlockState();
			case PLACED -> placed;
			case GOAL -> Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState();
			case WALL -> Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE).defaultBlockState();
			default -> ((pos.getX() + pos.getZ()) & 1) == 0 ? ground[0] : ground[1];
		}, FLAGS);
	}

	/** From now on everything is only planned. */
	public void plan() {
		plan = new Long2ByteOpenHashMap();
	}

	/** Works out what is different and queues it. */
	public void commit() {
		queue.clear();
		for (Long2ByteMap.Entry e : own.long2ByteEntrySet()) if (plan.get(e.getLongKey()) != e.getByteValue()) {
			// Water that flowed out of its place goes together with its source.
			queue.addLast(new Change(BlockPos.of(e.getLongKey()), AIR));
		}
		for (Long2ByteMap.Entry e : plan.long2ByteEntrySet()) if (own.get(e.getLongKey()) != e.getByteValue()) queue.addLast(new Change(BlockPos.of(e.getLongKey()), e.getByteValue()));
		own.clear();
		own.putAll(plan);
		plan = null;
	}

	/** @return how many changes were made */
	public int build(int most) {
		int n = 0;
		while (n < most && !queue.isEmpty()) {
			Change c = queue.pollFirst();
			put(c.pos, c.block);
			n++;
		}
		return n;
	}

	/** Makes the world look like this simulation, as far as the budget reaches. @return how many changes were made */
	public int show(dev.kilabor.sim.Voxels v, int most) {
		byte[] now = v.cells();
		if (shown == null) shown = new byte[now.length];
		int n = 0, i = 0;
		while (n < most) {
			int k = java.util.Arrays.mismatch(now, i, now.length, shown, i, now.length);
			if (k < 0) break;
			i += k;
			int x = i % v.w, z = i / v.w % v.d, y = i / (v.w * v.d);
			set(x, y, z, now[i]);
			shown[i] = now[i];
			i++;
			n++;
		}
		return n;
	}

	private byte[] shown;

	public boolean ready() {
		return queue.isEmpty();
	}

	/** Takes everything away again. */
	public void remove() {
		for (long key : own.keySet()) put(BlockPos.of(key), AIR);
		own.clear();
		queue.clear();
	}

	@Override
	public void clear() {
		if (plan != null) plan.clear();
	}
}
