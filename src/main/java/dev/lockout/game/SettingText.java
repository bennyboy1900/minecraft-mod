package dev.lockout.game;

import dev.lockout.core.Settings;
import net.minecraft.network.chat.Component;

import java.util.List;

/** How settings are called, for the wall, the menu and the messages about changes. */
public final class SettingText {
	private SettingText() {
	}

	public static Component name(Settings.Def def) {
		return Component.translatable("lockout.setting." + def.id());
	}

	/** @param seed what stands for a custom seed */
	public static Component value(Settings.Def def, String value, String seed) {
		if (def.options().equals(List.of("off", "on"))) return Component.translatable("lockout.option." + value);
		if (def.id().equals("seed") && value.equals("custom")) return Component.literal(seed);
		if (def.id().equals("board_size")) return Component.literal(value + " × " + value);
		if (def.id().startsWith("cat_")) return Component.translatable("lockout.unit.percent", value);
		if (!(value.equals("0") && def.id().startsWith("mh_")) && value.chars().allMatch(Character::isDigit)) {
			return switch (def.id()) {
				case "time_limit", "rejoin_grace", "swap_first", "swap_limit", "market_time", "force_time", "pl_time", "mh_limit" -> Component.translatable("lockout.option.minutes", value);
				case "market_start" -> Component.translatable("lockout.option.coins", value);
				case "market_death", "pl_custom_rate", "pl_double", "pl_cooldown", "pl_knockback", "qz_time", "qz_crowd" -> Component.translatable("lockout.unit.percent", value);
				case "swap_interval", "market_events" -> Component.literal(String.format("%d:%02d", Integer.parseInt(value) / 60, Integer.parseInt(value) % 60));
				case "pl_height", "pl_width", "pl_spacing", "pl_limit", "mh_leash" -> Component.translatable("lockout.option.blocks", value);
				case "bid_time", "event_interval", "disease_time", "pl_interval", "pl_rotate", "mh_start", "mh_respawn" -> Component.translatable("lockout.option.seconds", value);
				default -> Component.literal(value);
			};
		}
		return Component.translatable("lockout.option." + def.id() + "." + value);
	}
}
