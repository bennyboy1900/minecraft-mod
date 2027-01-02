package dev.kilabor.life;

import dev.kilabor.sim.Grid;

/** The world around a bot: one of the small practice worlds or the real game. What is allowed in it is the same in both. */
public interface Place extends Grid {
	@Override
	default float top(int x, int y, int z) {
		return Stuff.solid(get(x, y, z)) ? 1 : 0;
	}

	/** What eyes meet there. */
	default byte seen(int x, int y, int z) {
		return get(x, y, z);
	}

	default float hardness(int x, int y, int z) {
		return Stuff.hardness(get(x, y, z));
	}

	/** A bot has broken that. @return what it counts as, 0 if nothing is left of it */
	default byte broken(Life who, int x, int y, int z, byte what) {
		set(x, y, z, AIR);
		return what;
	}

	/** A bot has put that there. */
	default void placed(Life who, int x, int y, int z, Thing what) {
		set(x, y, z, what.block);
	}

	/** A bot takes the source away with its bucket. */
	default void scooped(Life who, int x, int y, int z) {
		set(x, y, z, AIR);
	}

	/** What lies in the chest at that place. It is empty afterwards. */
	default void loot(Life who, int x, int y, int z) {
	}

	/** Everybody who wants to hurt this bot. */
	default java.util.List<? extends Foe> foes(Life who) {
		return java.util.List.of();
	}

	/** Somebody who can be seen and hit. */
	interface Foe {
		double x();

		double y();

		double z();

		float wide();

		float high();

		boolean dead();

		/** @return whether it has hurt */
		boolean hit(Life by, float damage);
	}
}
