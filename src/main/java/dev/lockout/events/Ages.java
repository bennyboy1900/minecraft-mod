package dev.lockout.events;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which events came when, so that the newest can be listed first. Whoever adds events puts one batch at the top.
 * Events that are missing here count as newer than all others, so forgetting it does no harm.
 */
public final class Ages {
	private record Batch(String date, String ids) {
	}

	/** Newest first. */
	private static final List<Batch> BATCHES = List.of(
			new Batch("2026-12-28", """
					wind_up trex_arms out_of_breath bleeding turtle bullseye variety"""),
			new Batch("2026-12-28", """
					last_heart momentum level_up"""),
			new Batch("2026-12-28", """
					hunter
					say_gone prism
					railgun"""),
			new Batch("2026-12-27", """
					nanobots"""),
			new Batch("2026-12-27", """
					gene_lab"""),
			new Batch("2026-12-27", """
					exoskeleton"""),
			new Batch("2026-12-27", """
					mog_battle"""),
			new Batch("2026-12-27", """
					diseases"""),
			new Batch("2026-12-27", """
					supersonic"""),
			new Batch("2026-12-27", """
					voice_over"""),
			new Batch("2026-12-27", """
					drone"""),
			new Batch("2026-12-27", """
					ragdoll"""),
			new Batch("2026-12-26", """
					sports_cars"""),
			new Batch("2026-12-26", """
					bunny_hop arrow_rider"""),
			new Batch("2026-12-26", """
					growing_tools chain_strike"""),
			new Batch("2026-12-26", """
					gatling_bow shotgun"""),
			new Batch("2026-12-26", """
					throw_homies tether goofy_pack shield_surf all_fours"""),
			new Batch("2026-12-26", """
					look_at_me take_that swap_bow regrow
					doener_stand silvester e_scooter fire_drill jackhammer
					betting rule_vote bans mixer one_hotbar piggyback percent mixed_recipes one_enchant"""),
			new Batch("2026-12-25", """
					hero_lottery hero_spider hero_iron hero_hulk hero_flash hero_batman hero_superman hero_ant hero_venom tickspeed"""),
			new Batch("2026-12-25", """
					vape_stand"""),
			new Batch("2026-12-24", """
					homing_bow"""),
			new Batch("2026-12-24", """
					gamble_upgrade gamble_cases gamble_crash gamble_tradeup"""),
			new Batch("2026-12-24", """
					vape_kid"""),
			new Batch("2026-12-24", """
					be_illusionist be_headless be_sulfur be_witch"""),
			new Batch("2026-12-24", """
					cube_planet atlantis lego_world boomerang bubblegum shrink_ray echo two_in_one one_for_all splitscreen dont_look heart_theft who_is_who"""),
			new Batch("2026-12-24", """
					ice_slide walk_nether walk_end walk_snow walk_mushroom mountain_walk vacuum bend_earth bend_air bend_water bend_fire avatar vending trash_press fortune_wheel chunk_flip chunk_fly replace_ground rift block_virus"""),
			new Batch("2026-12-24", """
					be_enderman be_ghast be_warden be_puffer be_slime be_silverfish be_anything be_wither be_blaze be_mage"""),
			new Batch("2026-12-24", """
					shaken_bag pocket_hole number_swap next_item no_limit dash wall_run diet size_theft big_heads"""),
			new Batch("2026-12-24", """
					wide"""),
			new Batch("2026-12-24", """
					rollercoaster super_rod sahur backrooms self_duel doppelganger"""),
			new Batch("2026-12-24", """
					dealer legs_swap hotbar_control split_or_steal split_or_steal_extreme musical_chairs"""),
			new Batch("2026-12-24", """
					armor_upgrade material_roulette oven_pickaxe lumberjack double_craft heavy_load combo all_edible sound_swap baby_alarm inception
					little_planet tube_world loading_world breathing_world panorama toy_world only_red face_cam"""),
			new Batch("2026-12-23", """
					boulder tsunami crumbling_floor spikes arrow_rain thunderstorm hole_wall sniper land_shark tnt_throw cow_cannon be_creeper bulldozer
					big_dig item_rain double_or_nothing loot_llama creeper_rain tnt_chickens killer_bunnies bee_swarm ghast_tennis mini_wither mob_tower one_hit"""),
			new Batch("2026-12-23", """
					oil_painting matrix synthwave thermal tornado volcano hamster_ball cannonball whack_a_mole talent_show tax_inspector ad_break lag"""),
			new Batch("2026-12-23", """
					pig_boss pet_creeper talking_mobs hydra pinata simon speed_limit piano shell_game bomb minefield red_button fake_news falling_moon
					ghost_train orbital snowball disguise chicken_hat telekinesis web_swing thunder_hands home_run narrator missing_textures"""),
			new Batch("2026-12-22", """
					speed_boost sonic super_jump mystery_potion sudden_hunger levitation frozen bodycam google_maps top_down third_person delayed_vision
					tunnel_vision flat_world dynamic_zoom waterdrop fruit_ninja food_drop xp_rain lucky_minute portal_gun multi_jump random_enchants
					inventory_upgrade random_durability time_stop time_rewind zombie_swarm inventory_swap body_swap mouse_swap shared_damage player_magnet
					player_repulsion random_pov teleport_chaos snail chunk_shuffle chunk_delete anvil_rain tnt_snake healing_rain fireworks total_darkness
					web_trap chicken_rain"""),
			new Batch("2026-12-22", """
					tiny giant size_pulse mirror_controls hiccups spider frog ghost phoenix long_arms glass_bones drunk upside_down director old_movie eight_bit
					vertigo keyhole mirror_world comic mlg lava_floor red_light treasure_dash sky_parkour quiz bounty scavenger silence laser_rope airdrop
					black_market slot_machine presents midas enchant_fairy master_smith devils_pact magnet hotbar_shuffle jackpot_drops wrong_drops
					butter_fingers chain_reaction falling_world rainbow_bridge hot_hand trapped_blocks force_fists blink chicken_army mob_scale cavalry
					creeper_party statue bodyguard parachute hunters chameleon thief swap hot_potato shared_health crown together race assemble
					gravity_flip moon jupiter bouncy ice_rink wind_storm gravity_pulse tilted_world recoil balloon slow_motion fast_forward jump_tax keep_moving
					karma only_forward vampire cursed_slot opposite_day ufo black_hole titan kaiju_chicken sky_island shadow frozen_ground meteor_shower
					acid_rain dense_fog time_lapse beanstalk fish_rain earthquake geysers xray_floor ore_bloom disco_floor"""));
	private static final Map<String, Integer> RANK = new HashMap<>();

	static {
		for (int i = 0; i < BATCHES.size(); i++) for (String id : BATCHES.get(i).ids.split("\\s+")) RANK.put(id, i);
	}

	private Ages() {
	}

	/** Newest first; events of one batch keep their order. */
	public static Comparator<EventDef> newest() {
		return Comparator.comparingInt(e -> RANK.getOrDefault(e.id(), -1));
	}

	/** Came on the latest day something was added. */
	public static boolean fresh(EventDef event) {
		int rank = RANK.getOrDefault(event.id(), -1);
		return rank < 0 || BATCHES.get(rank).date.equals(BATCHES.getFirst().date);
	}
}
