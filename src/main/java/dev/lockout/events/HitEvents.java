package dev.lockout.events;

import dev.lockout.events.Catalog.Group;

import java.util.List;

/** Mobs that are not what they were after the first hit, or simply far too fat. */
final class HitEvents {
	private HitEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("mobs");
		g.add("fat_mobs", "cooked_porkchop", "mixed", 3, 60, 1.2, "body size scale health speed", s -> true, Fat.Everybody::new);
		g.add("double_mobs", "slime_ball", "mixed", 3, 60, 1.2, "mobs victim", s -> true, Clones::new);
		g.add("surprise_mob", "wandering_trader_spawn_egg", "mixed", 3, 60, 1.2, "mobs victim", s -> true, Surprises::new);
		return g.list;
	}
}
