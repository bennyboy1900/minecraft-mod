package dev.lockout.pillars;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.border.WorldBorder;

import java.util.ArrayList;
import java.util.List;

/** Owns the one arena of the server between and during rounds: builds it, waits for it and clears it away again. */
public final class Grounds {
	/** While the screen is black the server may take most of a tick, later only a little. */
	private static final long BUILDING = 38_000_000L, CLEARING = 9_000_000L;

	private final ServerLevel level;
	private Arena arena;
	private ArenaMap map;
	private String mapId = "";
	private int round = -1;
	private boolean clearing;
	/** Chunks around the centre that may still hold something. Unknown after a restart, so better too many. */
	private int covered = 9;

	public Grounds(ServerLevel level) {
		this.level = level;
		level.getWorldBorder().setSize(WorldBorder.MAX_SIZE);
	}

	/** Starts to build. Asking twice for the same round does no harm. */
	public void prepare(int round, long seed, String id, int players, int spacing, int height, int width, String layout) {
		if (this.round == round && arena != null && !clearing) return;
		this.round = round;
		clearing = false;
		mapId = id;
		map = Maps.create(id);
		arena = new Arena(level, seed, players, spacing, map.height(height), width, map.core(), layout.equals("map") ? map.layout() : layout);
		map.a = arena;
		sweep();
		// The last arena may have been larger than this one.
		covered = Math.max(covered, arena.reach());
		arena.wipe(id, covered);
		covered = arena.reach();
		map.build();
		Backdrop.build(id, arena);
	}

	public boolean ready() {
		return arena != null && !clearing && arena.progress() >= 1;
	}

	public float progress() {
		return arena == null ? 1 : arena.progress();
	}

	public Arena arena() {
		return arena;
	}

	ArenaMap map() {
		return map;
	}

	public String mapId() {
		return mapId;
	}

	public void tick() {
		if (arena == null) return;
		boolean done = arena.work(clearing ? CLEARING : BUILDING);
		if (clearing && done) {
			arena = null;
			map = null;
			clearing = false;
		}
	}

	/** Takes everything away in the background. Entities go at once, while their chunks are still loaded. */
	public void clear() {
		sweep();
		level.getWorldBorder().setSize(WorldBorder.MAX_SIZE);
		if (arena == null || clearing) return;
		clearing = true;
		round = -1;
		arena.wipe(null, 0);
	}

	private void sweep() {
		List<Entity> all = new ArrayList<>();
		level.getAllEntities().forEach(all::add);
		for (Entity entity : all) if (!(entity instanceof ServerPlayer) && Arena.inside(entity.position())) entity.discard();
	}
}
