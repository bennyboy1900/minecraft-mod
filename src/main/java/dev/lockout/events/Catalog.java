package dev.lockout.events;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** All events. Each category lives in its own class and registers here. */
public final class Catalog {
	public static final Map<String, EventDef> ALL = new LinkedHashMap<>();

	static {
		for (List<EventDef> group : List.of(PhysicsEvents.list(), BodyEvents.list(), MechanicsEvents.list(), ChallengeEvents.list(), WorldEvents.list(),
				LootEvents.list(), CameraEvents.list(), MobEvents.list(), MultiplayerEvents.list(), RuleEvents.list(), SpecialEvents.list())) {
			for (EventDef def : group) if (ALL.put(def.id(), def) != null) throw new IllegalStateException("Event " + def.id() + " exists twice");
		}
	}

	private Catalog() {
	}

	/** Collects the events of one category. */
	static final class Group {
		final java.util.List<EventDef> list = new java.util.ArrayList<>();
		private final String category;

		Group(String category) {
			this.category = category;
		}

		/** @param channels space separated */
		void add(String id, String icon, String mood, int warning, int seconds, double weight, String channels, Predicate<Scene> when, Supplier<Run> factory) {
			list.add(new EventDef(id, category, icon, mood, warning, seconds, weight, channels.isEmpty() ? Set.of() : Set.of(channels.split(" ")), when, factory));
		}
	}
}
