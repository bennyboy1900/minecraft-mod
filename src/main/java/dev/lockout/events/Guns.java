package dev.lockout.events;

import java.util.List;

/** Weapons whose recoil is worth more than their shots. */
final class Guns {
	private Guns() {
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("gatling_bow", "lockout:gatling_bow", "good", 3, 60, 1.4, "bow push", s -> true, GatlingBow::new);
		g.add("shotgun", "lockout:shotgun", "good", 3, 75, 1.4, "hotbar push", s -> true, Shotgun::new);
		return g.list;
	}
}
