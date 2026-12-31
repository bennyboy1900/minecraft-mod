package dev.lockout.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Blocks that disappear again. Real ones remember what was there before; painted ones are only shown to the players and
 * never touch the world at all. Everything is put back when the round ends or the server stops.
 */
public final class TempBlocks {
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private static final class Entry {
		final BlockState before;
		BlockState now;
		int until;

		Entry(BlockState before, BlockState now, int until) {
			this.before = before;
			this.now = now;
			this.until = until;
		}
	}

	private final MinecraftServer server;
	private final Map<GlobalPos, Entry> placed = new HashMap<>();
	private final Map<GlobalPos, Integer> painted = new HashMap<>();
	private int time;

	public TempBlocks(MinecraftServer server) {
		this.server = server;
	}

	/** Replaces a block for a while. Placing the same block again only extends its time. */
	public boolean put(ServerLevel level, BlockPos pos, BlockState state, int ticks) {
		GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
		BlockState current = level.getBlockState(pos);
		Entry entry = placed.get(key);
		if (entry != null && current == entry.now) {
			entry.until = Math.max(entry.until, time + ticks);
			if (current != state) {
				entry.now = state;
				level.setBlock(pos, state, flags(state));
			}
			return true;
		}
		if (current == state || current.hasBlockEntity() && !current.is(Blocks.POTENT_SULFUR) || !level.isInWorldBounds(pos)) return false;
		placed.put(key, new Entry(current, state, time + ticks));
		level.setBlock(pos, state, flags(state));
		return true;
	}

	/** From now on it stays exactly this long, also if it was meant to stay longer. */
	public void until(ServerLevel level, BlockPos pos, int ticks) {
		Entry entry = placed.get(GlobalPos.of(level.dimension(), pos.immutable()));
		if (entry != null) entry.until = time + ticks;
	}

	/** Water that was only put there must not run on when the grass next to it changes. */
	public static boolean still(net.minecraft.world.level.Level level, BlockPos pos) {
		dev.lockout.game.Match match = level instanceof ServerLevel l ? dev.lockout.game.Match.of(l.getServer()) : null;
		return match != null && level instanceof ServerLevel server && !match.temp.placed.isEmpty() && match.temp.contains(server, pos);
	}

	/** Water and lava stand where they are put. Otherwise they would run on and stay behind. */
	private static int flags(BlockState state) {
		return state.getFluidState().isEmpty() ? QUIET : QUIET | Block.UPDATE_SKIP_ON_PLACE;
	}

	public boolean contains(ServerLevel level, BlockPos pos) {
		return placed.containsKey(GlobalPos.of(level.dimension(), pos.immutable()));
	}

	/** Shows a different block to everyone nearby. */
	public void paint(ServerLevel level, BlockPos pos, BlockState look, int ticks) {
		BlockState real = level.getBlockState(pos);
		if (real.hasBlockEntity() || real.isAir()) return;
		painted.put(GlobalPos.of(level.dimension(), pos.immutable()), time + ticks);
		show(level, new ClientboundBlockUpdatePacket(pos.immutable(), look), pos);
	}

	public void tick() {
		time++;
		if (!placed.isEmpty()) {
			List<GlobalPos> over = new ArrayList<>();
			placed.forEach((pos, entry) -> {
				if (entry.until <= time) over.add(pos);
			});
			over.forEach(this::restore);
		}
		if (!painted.isEmpty()) {
			for (Iterator<Map.Entry<GlobalPos, Integer>> it = painted.entrySet().iterator(); it.hasNext(); ) {
				var entry = it.next();
				if (entry.getValue() > time) continue;
				unpaint(entry.getKey());
				it.remove();
			}
		}
	}

	/** What stands here when it is over, or null if nothing was changed here. */
	public BlockState before(ServerLevel level, BlockPos pos) {
		Entry entry = placed.get(GlobalPos.of(level.dimension(), pos.immutable()));
		return entry == null ? null : entry.before;
	}

	/** It stays the way it is now. */
	public void forget(ServerLevel level, BlockPos pos) {
		placed.remove(GlobalPos.of(level.dimension(), pos.immutable()));
	}

	/** Puts the original block back before its time. */
	public void back(ServerLevel level, BlockPos pos) {
		restore(GlobalPos.of(level.dimension(), pos.immutable()));
	}

	private void restore(GlobalPos key) {
		Entry entry = placed.remove(key);
		ServerLevel level = server.getLevel(key.dimension());
		if (entry == null || level == null) return;
		BlockState current = level.getBlockState(key.pos());
		// A player may have built something else here in the meantime. That stays. A fence that only reaches out to a new neighbour is still ours.
		if (current.is(entry.now.getBlock()) || current.isAir()) level.setBlock(key.pos(), entry.before, QUIET);
	}

	private void unpaint(GlobalPos key) {
		ServerLevel level = server.getLevel(key.dimension());
		if (level != null) show(level, new ClientboundBlockUpdatePacket(level, key.pos()), key.pos());
	}

	private static void show(ServerLevel level, ClientboundBlockUpdatePacket packet, BlockPos pos) {
		for (ServerPlayer player : level.players()) {
			// Only the way on the map counts. From up here one may look down to the bedrock.
			double x = player.getX() - pos.getX(), z = player.getZ() - pos.getZ();
			if (x * x + z * z < 96 * 96) player.connection.send(packet);
		}
	}

	public void restoreAll() {
		List.copyOf(placed.keySet()).forEach(this::restore);
		painted.keySet().forEach(this::unpaint);
		painted.clear();
	}
}
