package dev.kilabor.play;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The land around the runners and whoever watches them. Only there does everything move while a race goes on, which saves most of the time. */
public final class Near {
	private static final int CHUNKS = 3;
	private static volatile Map<ServerLevel, LongSet> hot;

	private Near() {
	}

	static void update(Iterable<Agent> agents, List<ServerPlayer> players) {
		Map<ServerLevel, LongSet> all = new HashMap<>();
		for (Agent a : agents) if (a != null) add(all, a.level, BlockPos.containing(a.pos));
		for (ServerPlayer p : players) add(all, p.level(), p.blockPosition());
		hot = all;
	}

	private static void add(Map<ServerLevel, LongSet> all, ServerLevel level, BlockPos at) {
		LongSet set = all.computeIfAbsent(level, l -> new LongOpenHashSet());
		int cx = at.getX() >> 4, cz = at.getZ() >> 4;
		for (int x = -CHUNKS; x <= CHUNKS; x++) for (int z = -CHUNKS; z <= CHUNKS; z++) set.add(ChunkPos.pack(cx + x, cz + z));
	}

	/** Somebody of the race is in that world. */
	public static boolean runs(ServerLevel level) {
		Map<ServerLevel, LongSet> all = hot;
		return all != null && all.containsKey(level);
	}

	/** Whether a race is going on at all. */
	static boolean busy() {
		return hot != null;
	}

	static void clear() {
		hot = null;
	}

	/** Always yes when nobody runs. */
	public static boolean hot(ServerLevel level, long chunk) {
		Map<ServerLevel, LongSet> all = hot;
		if (all == null) return true;
		LongSet set = all.get(level);
		return set != null && set.contains(chunk);
	}
}
