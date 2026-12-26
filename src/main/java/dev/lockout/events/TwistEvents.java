package dev.lockout.events;

import net.minecraft.core.component.DataComponents;

import java.util.List;

/** Events that change one rule everybody has always relied on. */
final class TwistEvents {
	private TwistEvents() {
	}

	static List<EventDef> together() {
		Catalog.Group g = new Catalog.Group("multiplayer");
		// "belongings" is there so that it ends instead of waiting when an event wants everybody for itself.
		g.add("one_hotbar", "bundle", "mixed", 5, 60, 1.2, "hotbar inventory card belongings", Scene::group, SharedBar::new);
		g.add("piggyback", "saddle", "mixed", 6, 90, 1.2, "camera input push hotbar", s -> s.group() && s.sameLevel() && s.grounded(), Piggyback::new);
		return g.list;
	}

	static List<EventDef> rules() {
		Catalog.Group g = new Catalog.Group("rules");
		g.add("percent", "mace", "mixed", 5, 90, 1.2, "health push mobs", s -> true, Percent::new);
		g.add("mixed_recipes", "crafting_table", "mixed", 3, 60, 1.1, "crafting", s -> true, MixedRecipes::new);
		g.add("one_enchant", "enchanted_book", "good", 3, 60, 1.2, "inventory drops items belongings", s -> s.players().stream().anyMatch(p -> {
			for (int i = 0; i < 41; i++) if (p.getInventory().getItem(i).has(DataComponents.ENCHANTABLE)) return true;
			return false;
		}), Surge::new);
		return g.list;
	}
}
