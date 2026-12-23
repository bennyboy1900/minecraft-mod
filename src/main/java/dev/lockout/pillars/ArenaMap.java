package dev.lockout.pillars;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * One of the maps. It builds itself into an {@link Arena} step by step and then takes part in the round: whatever makes a
 * map play differently happens in {@link #tick}. A new map only needs a subclass, an entry in {@link Maps} and a biome.
 */
abstract class ArenaMap {
	protected Arena a;
	/** Set once the round is about to begin. */
	protected PillarsMode round;
	/** Middle of the arena, where the loot is: the block to stand on. */
	public BlockPos hub;
	/** Blocks nobody can break. */
	public final Set<BlockPos> guarded = new HashSet<>();
	/** Chests of the map: feet of the chest and how good it is, from 0 to 2. */
	public final List<Loot> loot = new ArrayList<>();

	record Loot(BlockPos pos, int tier, BlockState block) {
	}

	/** Radius of whatever stands in the middle. The pillars keep their distance from it. */
	public double core() {
		return 5;
	}

	/** How the pillars stand, unless a setting says otherwise. */
	public String layout() {
		return "ring";
	}

	/** How high the pillars are on this map, whatever the setting asks for at least. */
	public int height(int wanted) {
		return wanted;
	}

	/** Queues everything with {@link Arena#step}. */
	public abstract void build();

	/** Whoever sinks below this height is out. */
	public double floor() {
		return a.bottom() - 14;
	}

	/** Everything stands and the players are about to come. */
	public void start() {
	}

	/** Whether the map needs its {@link #tick} even when its dangers are switched off. */
	public boolean essential() {
		return false;
	}

	/** Runs while the round is on. */
	public void tick(int now) {
	}

	/** Runs in addition when the end game has begun. @param since ticks since then */
	public void sudden(int since) {
	}

	/** Height that the end game sinks towards. */
	public int limit() {
		return Arena.TOP + 4;
	}

	/** Pace of whatever moves on this map: higher is faster. */
	protected double pace() {
		return switch (round.settings().get("pl_pace")) {
			case "off", "calm" -> 0.65;
			case "wild" -> 1.6;
			default -> 1;
		};
	}

	protected void chest(int x, int y, int z, int tier) {
		BlockState block = a.state(tier > 1 ? "chest[facing=north]" : "barrel[facing=up]");
		a.set(x, y, z, block);
		loot.add(new Loot(a.at(x, y, z), tier, block));
	}

	protected void hub(int x, int y, int z) {
		hub = a.at(x, y, z);
	}

	/** Everything between two heights that is no solid block becomes lava or water, a slice per call. */
	protected void flood(int y, double radius, int part, int parts, String liquid) {
		int r = (int) radius;
		for (int x = -r; x <= r; x++) {
			if (Math.floorMod(x, parts) != part) continue;
			for (int z = -r; z <= r; z++) {
				if (x * x + z * z > radius * radius) continue;
				var there = a.level.getBlockState(a.at(x, y, z));
				if (there.isAir() || there.canBeReplaced() && !there.liquid()) a.set(x, y, z, liquid);
			}
		}
	}

	protected Kit kit() {
		return round.kit();
	}

	/** Builds plain pillars, with a different palette for the platform, the shaft and the foot. */
	protected void pillars(String top, String rim, String shaft, String foot) {
		int[] span = a.span();
		a.pillars((i, x, z, dx, dz) -> {
			boolean edge = a.width > 2 && (dx == span[0] || dx == span[1] || dz == span[0] || dz == span[1]);
			for (int y = a.bottom(); y <= Arena.TOP; y++) {
				a.mix(x + dx, y, z + dz, y == Arena.TOP ? edge ? rim : top : y < a.bottom() + a.height / 3 ? foot : shaft);
			}
		});
	}
}
