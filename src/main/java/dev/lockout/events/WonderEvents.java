package dev.lockout.events;

import dev.lockout.events.Catalog.Group;

import java.util.List;

/** Powers that change the world on the way. */
final class WonderEvents {
	private WonderEvents() {
	}

	static List<EventDef> world() {
		Group g = new Group("world");
		g.add("walk_nether", "crimson_nylium", "mixed", 3, 60, 1, "ground biome", s -> !s.nether(), () -> new WorldWalker(WorldWalker.World.NETHER));
		g.add("walk_end", "end_stone", "mixed", 3, 60, 1, "ground biome", s -> !s.end(), () -> new WorldWalker(WorldWalker.World.END));
		g.add("walk_snow", "snow_block", "good", 3, 60, 1, "ground biome", Scene::overworld, () -> new WorldWalker(WorldWalker.World.SNOW));
		g.add("walk_mushroom", "mycelium", "good", 3, 60, 1, "ground biome", Scene::overworld, () -> new WorldWalker(WorldWalker.World.MUSHROOM));
		return g.list;
	}

	/** Nothing else runs meanwhile, and the countdown stands still. */
	static List<EventDef> heroes() {
		Group g = new Group("mechanics");
		String all = "sneak blocks push swing body gravity speed camera skin spawn time";
		for (Hero hero : Hero.values()) g.add("hero_" + hero.key(), hero.icon, "good", 3, 150, 1, all, s -> true, () -> new Heroes(hero));
		g.add("hero_lottery", "totem_of_undying", "good", 3, 150, 2, all, s -> true, () -> new Heroes(null));
		return g.list;
	}

	static List<EventDef> mechanics() {
		Group g = new Group("mechanics");
		g.add("ice_slide", "packed_ice", "good", 3, 45, 1.1, "sneak body gravity speed push", s -> true, IceSlide::new);
		g.add("mountain_walk", "iron_pickaxe", "good", 3, 60, 1.1, "body blocks", s -> s.grounded() && !s.end(), MountainWalk::new);
		g.add("vacuum", "breeze_rod", "good", 3, 60, 1.1, "sneak blocks push", s -> true, Vacuum::new);
		g.add("bend_earth", "grass_block", "good", 3, 75, 1, "sneak blocks push swing", s -> !s.end(), () -> new Bender(Bender.Element.EARTH));
		g.add("bend_air", "wind_charge", "good", 3, 75, 1, "sneak blocks push swing", s -> true, () -> new Bender(Bender.Element.AIR));
		g.add("bend_water", "water_bucket", "good", 3, 75, 1, "sneak blocks push swing", s -> true, () -> new Bender(Bender.Element.WATER));
		g.add("bend_fire", "fire_charge", "good", 3, 75, 1, "sneak blocks push swing", s -> true, () -> new Bender(Bender.Element.FIRE));
		g.add("avatar", "nether_star", "good", 3, 90, 1.3, "sneak blocks push swing", s -> true, () -> new Bender(null));
		return g.list;
	}
}
