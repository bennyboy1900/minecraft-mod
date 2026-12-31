package dev.lockout.game;

import dev.lockout.core.Settings;
import net.minecraft.network.chat.Component;

import java.util.List;

/** How settings are called, for the wall, the menu and the messages about changes. */
public final class SettingText {
	private SettingText() {
	}

	/** Settings that exist once for every bot share their words. */
	public static Component about(Settings.Def def) {
		return Component.translatable("lockout.setting." + (def.id().matches("sr_[rh]\\d+_.*") ? def.id().replaceAll("\\d", "") : def.id().matches("bt_[rb]_.*") ? "bt_x_" + def.id().substring(5) : def.id()) + ".desc");
	}

	public static Component name(Settings.Def def) {
		if (def.id().matches("sr_[rh]\\d+_.*")) return Component.translatable("lockout.setting.sr_" + def.id().charAt(3) + "_" + def.id().substring(def.id().lastIndexOf('_') + 1), def.id().replaceAll("\\D", ""));
		if (def.id().matches("bt_[rb]_.*")) return Component.translatable("lockout.setting.bt_x_" + def.id().substring(5));
		return Component.translatable("lockout.setting." + def.id());
	}

	/** @param seed what stands for a custom seed */
	public static Component value(Settings.Def def, String value, String seed) {
		if (def.options().equals(List.of("off", "on"))) return Component.translatable("lockout.option." + value);
		if (def.id().equals("seed") && value.equals("custom")) return Component.literal(seed);
		if (def.id().equals("board_size")) return Component.literal(value + " × " + value);
		if (def.id().startsWith("cat_")) return Component.translatable("lockout.unit.percent", value);
		if (def.id().matches("sr_[rh]\\d+_.*") || def.id().matches("bt_[rb]_.*") || def.id().endsWith("level")) {
			String shared = def.id().substring(def.id().lastIndexOf('_') + 1);
			if (shared.equals("size") || shared.startsWith("count")) return Component.literal(value);
			if (shared.startsWith("beast") && !value.equals("none")) return Component.translatable("entity.minecraft." + value);
			if (List.of("life", "power", "speed", "scale").contains(shared)) return Component.translatable("lockout.unit.percent", value);
			if (shared.equals("weapon") && !value.equals("standard")) return Component.translatable("item.minecraft." + value);
			if (List.of("beast1", "beast2", "beast3").contains(shared) || List.of("weapon", "armor", "spells", "off").contains(shared)) return Component.translatable("lockout.extras." + (shared.startsWith("beast") ? "beast" : shared) + "." + value);
			if (shared.equals("level") || shared.equals("hlevel")) return Component.translatable("lockout.extras.level." + value);
			if (shared.equals("gear")) return Component.translatable("lockout.extras.gear." + value);
			if (shared.equals("tactic")) return Component.translatable("lockout.show.plan." + value);
			if (shared.equals("kind")) return Component.translatable("lockout.show.role." + value);
		}
		if (!(value.equals("0") && (def.id().startsWith("mh_") || def.id().equals("sr_hunters") || def.id().equals("sr_start") || def.id().equals("bt_prep") || def.id().equals("bt_respawn"))) && value.chars().allMatch(Character::isDigit)) {
			return switch (def.id()) {
				case "time_limit", "rejoin_grace", "swap_first", "swap_limit", "market_time", "force_time", "pl_time", "mh_limit", "sr_limit", "bt_limit", "wl_beds" -> Component.translatable("lockout.option.minutes", value);
				case "market_start" -> Component.translatable("lockout.option.coins", value);
				case "market_death", "pl_custom_rate", "pl_double", "pl_cooldown", "pl_knockback", "qz_time", "qz_crowd", "bt_extent", "bt_gravity" -> Component.translatable("lockout.unit.percent", value);
				case "swap_interval", "market_events" -> Component.literal(String.format("%d:%02d", Integer.parseInt(value) / 60, Integer.parseInt(value) % 60));
				case "pl_height", "pl_width", "pl_spacing", "pl_limit", "mh_leash", "bt_distance", "wl_distance" -> Component.translatable("lockout.option.blocks", value);
				case "bid_time", "event_interval", "disease_time", "pl_interval", "pl_rotate", "mh_start", "mh_respawn", "sr_start", "sr_respawn", "bt_prep", "bt_respawn", "bt_events", "wl_prep" -> Component.translatable("lockout.option.seconds", value);
				default -> Component.literal(value);
			};
		}
		// Both kinds of battles have the same places.
		if (def.id().equals("wl_map") || def.id().equals("wl_look")) return Component.translatable("lockout.option.bt" + def.id().substring(2) + "." + value);
		return Component.translatable("lockout.option." + def.id() + "." + value);
	}
}
