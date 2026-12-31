package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.core.GameState;
import dev.lockout.core.Settings;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Map;

/**
 * How the modes are shown to choose from, on the wall in the lobby and in the menu. Auction and classic share the card
 * of LOCKOUT, which one it is gets chosen on its page. A new mode turns up here by itself, it only needs a picture from
 * tools/make_modes.py and maybe a colour.
 */
public final class Modes {
	private static final Map<String, Integer> COLORS = Map.ofEntries(Map.entry("speedrun", 0xFF5CC8FF), Map.entry("battle", 0xFFFF5C48), Map.entry("lockout", 0xFFFFC830), Map.entry("events", 0xFFA054F0), Map.entry("swap", 0xFF34D0C4), Map.entry("market", 0xFF54C84A), Map.entry("force", 0xFFEC403A), Map.entry("pillars", 0xFFFF9A3C), Map.entry("quiz", 0xFF388CFF), Map.entry("mole", 0xFFFF5C9E), Map.entry("manhunt", 0xFFE8663C), Map.entry("warlord", 0xFF14D67A));
	/** The way LOCKOUT was last played or looked at, so that its card leads back there. */
	private static String variant = "auction";

	private Modes() {
	}

	/** One entry per card. */
	public static List<String> cards() {
		return Settings.def("mode").options().stream().filter(m -> !Settings.EXTRAS.contains(m)).map(Modes::card).distinct().toList();
	}

	public static boolean extra(String card) {
		return card != null && Settings.EXTRAS.contains(card);
	}

	public static String card(String mode) {
		return lockout(mode) ? "lockout" : mode;
	}

	public static boolean lockout(String mode) {
		return mode.equals("auction") || mode.equals("classic");
	}

	/** The mode behind a card. */
	public static String mode(String card) {
		return card.equals("lockout") ? variant : card;
	}

	public static void looked(String mode) {
		if (lockout(mode)) variant = mode;
	}

	/** Picture of a card, of a mode or of a way to play LOCKOUT, 16 by 16. */
	public static Identifier icon(String id) {
		return Lockout.id("textures/gui/mode/" + id + ".png");
	}

	public static int color(String card) {
		return COLORS.getOrDefault(card, Style.GOLD);
	}

	public static Component name(String id) {
		return Component.translatable("lockout.mode." + id);
	}

	/** Whoever opens a mode in the lobby as the host wants to play it. During a round it is only looked at. */
	public static void open(String mode) {
		looked(mode);
		if (ClientMatch.host && ClientMatch.state == GameState.LOBBY && !ClientMatch.settings.get("mode").equals(mode)) {
			ClientMatch.send("option", "mode", Settings.def("mode").options().indexOf(mode));
		}
	}

	/** Heading of a group of settings. The main one of a mode would only repeat its name. */
	public static Component heading(String mode, String section) {
		return Component.translatable("lockout.group." + (section.equals("objectives") ? "shares" : section.equals(mode) && !lockout(mode) && !mode.equals("quiz") ? "main" : section));
	}

	/** Item next to the heading of a group of settings. */
	public static String sectionIcon(String mode, String section) {
		return switch (section) {
			case "presets" -> "book";
			case "game" -> "iron_sword";
			case "world" -> "grass_block";
			case "teams", "quiz_show" -> "player_head";
			case "objectives" -> "painting";
			case "auction" -> "bell";
			case "quiz" -> "clock";
			case "events_kinds", "force_kinds", "pillars_kinds", "quiz_mix" -> "hopper";
			case "quiz_formats" -> "bookshelf";
			case "pillars_arena" -> "filled_map";
			case "pillars_items" -> "bundle";
			case "pillars_powers" -> "blaze_powder";
			case "pillars_rules" -> "totem_of_undying";
			case "speedrun_runners" -> "leather_boots";
			case "speedrun_hunters" -> "compass";
			case "battle_red" -> "redstone";
			case "battle_blue" -> "lapis_lazuli";
			case "battle_place" -> "filled_map";
			case "battle_red_kit", "battle_blue_kit" -> "chest";
			case "show" -> "spyglass";
			case "manhunt_rules" -> "compass";
			case "manhunt_bots" -> "armor_stand";
			case "mole_roles" -> "netherite_shovel";
			case "mole_quests" -> "writable_book";
			case "mole_meetings" -> "bell";
			case "mole_sabotage" -> "tnt";
			default -> section.equals(mode) ? "comparator" : "book";
		};
	}

	/** Place of a card. */
	public record Spot(float x, float y, float w, float h) {
	}

	/** Shares an area evenly between all cards. The last row is centred. */
	public static Spot spot(int index, int count, float x, float y, float w, float h, float gap) {
		// As few columns as possible without the cards getting much wider than high.
		int columns = 1;
		while (columns < count && columns < 6 && w / columns > 2.1F * h / ((count + columns - 1) / columns)) columns++;
		int rows = (count + columns - 1) / columns, row = index / columns;
		int inRow = Math.min(columns, count - row * columns);
		float cw = (w - (columns - 1) * gap) / columns, ch = (h - (rows - 1) * gap) / rows;
		float left = x + (w - inRow * cw - (inRow - 1) * gap) / 2;
		return new Spot(left + index % columns * (cw + gap), y + row * (ch + gap), cw, ch);
	}
}
