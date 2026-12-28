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
	/** Not announced at all. Only events that nobody has to prepare for and that never kill by themselves. */
	static final Set<String> QUIET = Set.of("mirror_world", "mirror_controls", "drunk", "upside_down", "old_movie", "eight_bit", "comic", "flat_world", "third_person", "dynamic_zoom",
			"vertigo", "delayed_vision", "bodycam", "ice_rink", "hiccups", "moon", "bouncy", "tiny", "size_pulse", "slow_motion", "fast_forward", "wrong_drops", "butter_fingers",
			"creeper_party", "parachute", "hotbar_shuffle", "xray_floor", "recoil", "force_fists", "midas", "mob_scale", "long_arms", "opposite_day",
			"chicken_hat", "talking_mobs", "narrator", "missing_textures", "oil_painting", "matrix", "thermal", "synthwave", "lag",
			"little_planet", "breathing_world", "toy_world", "face_cam", "sound_swap",
			"doppelganger", "vape_kid", "cow_cannon", "big_dig", "bulldozer", "item_rain", "mob_tower");
	static final Set<String> DEADLY = Set.of("rift", "lava_floor", "bomb", "minefield", "falling_moon", "ghost_train", "snail", "hunter", "mlg", "waterdrop", "anvil_rain", "tnt_snake",
			"meteor_shower", "chunk_delete", "statue", "kaiju_chicken", "titan", "volcano", "pig_boss", "boulder", "tsunami",
			"crumbling_floor", "spikes", "arrow_rain", "thunderstorm", "hole_wall", "sniper", "railgun", "prism", "land_shark", "creeper_rain", "tnt_chickens", "mini_wither", "one_hit", "trapped_blocks", "sahur", "self_duel", "backrooms", "be_wither", "percent", "say_gone");

	static {
		for (List<EventDef> group : List.of(PhysicsEvents.list(), BodyEvents.list(), MechanicsEvents.list(), ChallengeEvents.list(), WorldEvents.list(),
				LootEvents.list(), CameraEvents.list(), MobEvents.list(), MultiplayerEvents.list(), RuleEvents.list(), SpecialEvents.list(),
				GameEvents.challenges(), GameEvents.rules(), TwistEvents.together(), TwistEvents.rules(), TrickEvents.body(), TrickEvents.mechanics(), TrickEvents.camera(), CreatureEvents.list(), StageEvents.list(), StageEvents.world(),
				CarnivalEvents.world(), CarnivalEvents.body(), CarnivalEvents.challenges(), CarnivalEvents.rules(),
				DangerEvents.world(), DangerEvents.challenges(), PowerEvents.mechanics(), PowerEvents.loot(), PowerEvents.mobs(), PowerEvents.rules(),
				ViewEvents.list(), GearEvents.loot(), GearEvents.mechanics(), GearEvents.rules(), OddEvents.mechanics(), OddEvents.rules(), OddEvents.mobs(), Dealer.list(), Machine.events(), GroundEvents.list(), DreamEvents.world(), DreamEvents.mechanics(), CrewEvents.list(), Dealer.figures(),
				BagEvents.list(), SizeEvents.list(), RushEvents.list(), MobForms.list(), WonderEvents.world(), WonderEvents.mechanics(), WonderEvents.heroes(), Gamble.list(), VapeSeller.list(), DoenerStand.list(), Nanobots.list(), SayGone.list(), Silvester.list(), Parlour.multiplayer(), Parlour.rules(), Hardware.list(), FriendEvents.list(), Regrowth.list(), HitEvents.list(), ShieldSurf.list(), Crawl.list(), HighFive.list(), Guns.list(), GrowingTools.list(), ChainStrike.list(), BunnyHop.list(), ArrowRide.list(), Drone.list(), Exoskeleton.list(), MogBattle.list(), GeneLab.list(), Supersonic.list(), SportsCars.list(), Ragdoll.list(), Sick.list(), BaseStats.body(), BaseStats.loot(), BaseStats.habits())) {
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
