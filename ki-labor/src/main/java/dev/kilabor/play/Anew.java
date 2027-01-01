package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.EndSpikeFeature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * There is only one dragon in every End. To practise that fight again and again the island is put back to how it was:
 * every block that has changed, the crystals on the towers, and the dragon herself.
 */
public final class Anew {
	private static final Map<ServerLevel, Map<BlockPos, BlockState>> BEFORE = new HashMap<>();
	private static boolean busy;

	/** What the fight itself has to forget. */
	public interface Fight {
		void kilabor$anew();
	}

	private Anew() {
	}

	/** Remembers what was there first. */
	public static void changed(ServerLevel level, BlockPos pos, BlockState old) {
		if (busy || Lane.kind(level) != Level.END || !Near.runs(level) || !level.getServer().isSameThread()) return;
		BEFORE.computeIfAbsent(level, k -> new HashMap<>()).putIfAbsent(pos.immutable(), old);
	}

	static void clear() {
		BEFORE.clear();
	}

	/** Whether anybody has been in there. */
	static boolean used(ServerLevel level) {
		return BEFORE.containsKey(level);
	}

	static void reset(ServerLevel level) {
		Map<BlockPos, BlockState> old = BEFORE.remove(level);
		if (old == null) return;
		busy = true;
		try {
			List<Entity> gone = new ArrayList<>();
			for (Entity e : level.getAllEntities()) if (!(e instanceof Player)) gone.add(e);
			for (Entity e : gone) e.discard();
			old.forEach((p, s) -> level.setBlock(p, s, 2 | 16));
			for (EndSpikeFeature.EndSpike s : EndSpikeFeature.getSpikesForLevel(level)) {
				var c = EntityTypes.END_CRYSTAL.create(level, EntitySpawnReason.EVENT);
				if (c == null) continue;
				level.getChunk(s.getCenterX() >> 4, s.getCenterZ() >> 4);
				c.snapTo(s.getCenterX() + 0.5, s.getHeight() + 1, s.getCenterZ() + 0.5, 0, 0);
				level.addFreshEntity(c);
			}
			if (level.getDragonFight() instanceof Fight f) f.kilabor$anew();
		} finally {
			busy = false;
		}
	}
}
