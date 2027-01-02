package dev.lockout.client.render;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The ground under the own feet is drawn as if it were made of glass. Only the picture changes: every block is still there
 * and is mined like always. What stands much higher than the feet looks normal, so a shaft has normal walls.
 */
public final class GlassFloor {
	/**
	 * @param level the highest block that is see-through
	 * @param top the one that is drawn as glass, however deep it is
	 * @param shell one bit for each block from the level downwards that borders on open space. Those are glass as well, otherwise one would bump into nothing in a cave.
	 */
	private record Column(int level, int top, int shell) {
	}

	private static final int RADIUS = 6, DEEP = 40, SHELL = 10, NONE = Integer.MIN_VALUE;
	private static volatile Map<Long, Column> shown;
	private static volatile int minX, maxX, minZ, maxZ;
	private static ClientLevel level;
	private static int height, px, pz;
	/** Pieces of the world that look different since the last tick. Each is built once, however many columns in it have changed. */
	private static final LongSet DIRTY = new LongOpenHashSet();

	private GlassFloor() {
	}

	public static boolean active() {
		return shown != null;
	}

	/** Whether a piece of the world reaches into the circle. */
	public static boolean near(int x0, int z0, int x1, int z1) {
		return shown != null && x1 >= minX && x0 <= maxX && z1 >= minZ && z0 <= maxZ;
	}

	/** Asked while chunks are built, from several threads. */
	public static BlockState see(BlockState state, int x, int y, int z) {
		Map<Long, Column> map = shown;
		if (map == null || state.isAir() || !near(x, z, x, z)) return state;
		Column c = map.get(key(x, z));
		if (c == null || y > c.level + 1 || y < c.level - DEEP) return state;
		// Snow that lies on the ground goes with it.
		if (state.is(Blocks.SNOW)) return Blocks.AIR.defaultBlockState();
		if (y > c.level || !clear(state)) return state;
		int down = c.level - y;
		return (y == c.top || down < SHELL && (c.shell >> down & 1) != 0 ? Blocks.GLASS : Blocks.AIR).defaultBlockState();
	}

	/** What the world itself is made of. Ores, liquids and what somebody has built stay. */
	private static boolean clear(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.SUBSTRATE_OVERWORLD)
				|| state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.ICE) || state.is(BlockTags.SNOW) || state.is(BlockTags.NYLIUM) || state.is(Blocks.GRAVEL) || state.is(Blocks.END_STONE)
				|| state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.CLAY) || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL) || state.is(Blocks.TUFF)
				|| state.is(Blocks.DRIPSTONE_BLOCK) || state.is(Blocks.CALCITE) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND);
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	public static void clear() {
		Map<Long, Column> map = shown;
		if (map == null) return;
		shown = null;
		if (level == Minecraft.getInstance().level && level != null) map.forEach((k, c) -> dirty((int) (k >> 32), (int) (long) k, c.level + 1));
		flush();
		level = null;
	}

	/** @param age ticks since it began. It opens from the middle. */
	public static void tick(float age) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer p = client.player;
		if (p == null || client.level == null) return;
		if (shown != null && level != client.level) shown = null;
		int feet = Mth.floor(p.getY() - 0.2);
		Map<Long, Column> map = shown;
		if (map == null) {
			map = new ConcurrentHashMap<>();
			level = client.level;
			height = feet;
			px = p.getBlockX();
			pz = p.getBlockZ();
		}
		// A jump changes nothing, only where one lands.
		if (p.onGround() || p.isInWater() || p.onClimbable() || Math.abs(feet - height) > 2) height = feet;
		// It comes along in steps of two blocks, because every step means work for the graphics.
		if (Math.max(Math.abs(p.getBlockX() - px), Math.abs(p.getBlockZ() - pz)) > 1) {
			px = p.getBlockX();
			pz = p.getBlockZ();
		}
		float r = Math.min(RADIUS, 1 + age / 4);
		// The ones behind stay a little, so that going back and forth costs nothing.
		minX = px - RADIUS - 2;
		maxX = px + RADIUS + 2;
		minZ = pz - RADIUS - 2;
		maxZ = pz + RADIUS + 2;
		shown = map;
		map.entrySet().removeIf(e -> {
			int x = (int) (e.getKey() >> 32), z = (int) (long) e.getKey();
			if (Mth.square(x - px) + Mth.square(z - pz) <= Mth.square(RADIUS + 1.6)) return false;
			dirty(x, z, e.getValue().level + 1);
			return true;
		});
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = px - RADIUS - 1; x <= px + RADIUS + 1; x++) for (int z = pz - RADIUS - 1; z <= pz + RADIUS + 1; z++) {
			Column before = map.get(key(x, z));
			if (before == null && Mth.square(x - px) + Mth.square(z - pz) > r * r + 2) continue;
			int high = surface(pos, x, z);
			Column now = new Column(high, top(pos, x, z, high), shell(pos, x, z, high));
			if (now.equals(before)) continue;
			map.put(key(x, z), now);
			if (before == null) dirty(x, z, high + 1);
			else {
				// Only where something looks different now.
				range(x, z, Math.min(high, before.level), Math.max(high, before.level) + 1);
				if (high != before.level) range(x, z, Math.min(high, before.level) - DEEP, Math.max(high, before.level) - DEEP);
				if (before.shell != now.shell) range(x, z, high - SHELL, high);
				if (before.top != now.top) for (int y : new int[]{before.top, now.top}) if (y != NONE) range(x, z, y, y);
			}
		}
		flush();
	}

	/** The ground next to one may be a step or two higher, like on a hill. The walls of a shaft are higher than that and stay. */
	private static int surface(BlockPos.MutableBlockPos pos, int x, int z) {
		for (int y = height + 1; y <= height + 3; y++) if (!level.getBlockState(pos.set(x, y, z)).isSolidRender()) return y - 1;
		return height;
	}

	/** The surface, if nothing solid lies on it. */
	private static int top(BlockPos.MutableBlockPos pos, int x, int z, int high) {
		if (level.getBlockState(pos.set(x, high + 1, z)).isSolidRender()) return NONE;
		for (int y = high; y >= Math.max(level.getMinY(), high - DEEP); y--) {
			BlockState state = level.getBlockState(pos.set(x, y, z));
			if (state.is(Blocks.SNOW)) continue;
			if (clear(state)) return y;
			if (state.isSolidRender()) return NONE;
		}
		return NONE;
	}

	private static int shell(BlockPos.MutableBlockPos pos, int x, int z, int high) {
		int bits = 0;
		for (int i = 0; i < SHELL; i++) {
			if (!clear(level.getBlockState(pos.set(x, high - i, z)))) continue;
			for (Direction d : Direction.values()) {
				BlockState next = level.getBlockState(pos.set(x + d.getStepX(), high - i + d.getStepY(), z + d.getStepZ()));
				if (next.isSolidRender() || !next.getFluidState().isEmpty()) continue;
				bits |= 1 << i;
				break;
			}
		}
		return bits;
	}

	private static void dirty(int x, int z, int high) {
		range(x, z, high - 1 - DEEP, high);
	}

	private static void range(int x, int z, int low, int high) {
		for (int sx = x - 1 >> 4; sx <= x + 1 >> 4; sx++) for (int sz = z - 1 >> 4; sz <= z + 1 >> 4; sz++)
			for (int sy = Math.max(level.getMinY(), low - 1) >> 4; sy <= high + 1 >> 4; sy++) DIRTY.add(SectionPos.asLong(sx, sy, sz));
	}

	private static void flush() {
		DIRTY.forEach(s -> level.setSectionRangeDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s), SectionPos.x(s), SectionPos.y(s), SectionPos.z(s)));
		DIRTY.clear();
	}
}
