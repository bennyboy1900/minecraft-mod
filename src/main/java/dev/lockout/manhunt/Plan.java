package dev.lockout.manhunt;

import net.minecraft.util.RandomSource;

import java.util.EnumMap;
import java.util.Map;

/** What somebody has made up his mind to do. Decides what he packs and how he comes, and lasts until something better turns up. */
enum Plan {
	/** Right behind, with whatever is in his hand. */
	RUSH,
	/** Iron first, then nobody stops him. */
	GEAR,
	/** Collects beds for the nether. */
	BOMBER,
	/** A spear, for whoever falls, sails or runs. */
	LANCER,
	/** Pulls people off things with a rod. */
	ANGLER,
	/** Keeps away and shoots. */
	SNIPER,
	/** Lava and fire. */
	COOK,
	/** Does not run after somebody but to where he will be. */
	AHEAD;

	static Plan of(String id) {
		for (Plan p : values()) if (p.name().equalsIgnoreCase(id)) return p;
		return GEAR;
	}

	/** Draws one. Whoever he is shows, but nobody can count on it. */
	static Plan draw(Kind kind, RandomSource random, Map<Plan, Double> now) {
		Map<Plan, Double> all = new EnumMap<>(Plan.class);
		for (Plan p : values()) all.put(p, 1.0);
		switch (kind) {
			case BLITZER -> {
				all.put(RUSH, 3.0);
				all.put(LANCER, 1.6);
			}
			case KONTROLLEUR -> all.put(GEAR, 2.4);
			case HAUSMEISTER -> all.put(ANGLER, 2.0);
			case FINANZAMT -> all.put(BOMBER, 2.4);
			case TUEV -> {
				all.put(SNIPER, 2.2);
				all.put(AHEAD, 1.6);
			}
			case PRAKTIKANT -> all.put(COOK, 2.0);
		}
		now.forEach((p, w) -> all.merge(p, w, (a, b) -> a * b));
		double sum = all.values().stream().mapToDouble(d -> d).sum(), at = random.nextDouble() * sum;
		for (var e : all.entrySet()) if ((at -= e.getValue()) <= 0) return e.getKey();
		return GEAR;
	}
}
