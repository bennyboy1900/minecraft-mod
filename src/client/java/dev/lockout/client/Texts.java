package dev.lockout.client;

import dev.lockout.Lockout;
import dev.lockout.core.HandicapDef;
import dev.lockout.core.RewardDef;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Wording that several screens share. */
public final class Texts {
	private Texts() {
	}

	/** Name of the selected mode as it stands on the letter tiles. Auction and classic are both LOCKOUT. */
	public static String wordMark() {
		return ClientMatch.isLockout() ? "LOCKOUT" : Component.translatable("lockout.mode." + ClientMatch.settings.get("mode")).getString().toUpperCase(java.util.Locale.ROOT);
	}

	/** The golden tiles: every O of LOCKOUT, and the first letter of each word in all other names. */
	public static boolean lit(String word, int index) {
		return word.equals("LOCKOUT") ? word.charAt(index) == 'O' : index == 0 || word.charAt(index - 1) == ' ';
	}

	public static String number(double value) {
		return value == Math.rint(value) ? Integer.toString((int) value) : String.format(java.util.Locale.ROOT, "%.1f", value);
	}

	public static MutableComponent reward(String id) {
		return Component.translatable("reward.lockout." + id);
	}

	public static MutableComponent handicap(String id) {
		return Component.translatable("handicap.lockout." + id);
	}

	/** "2.5 hearts", "15 %", "30 s" */
	public static MutableComponent amount(String handicap, double value) {
		return Component.translatable("lockout.unit." + Lockout.data().handicaps.get(handicap).unit(), number(value));
	}

	/** What the player would be left with, in the most telling form for this handicap. */
	public static MutableComponent outcome(String handicap, double total) {
		HandicapDef def = Lockout.data().handicaps.get(handicap);
		if (handicap.equals("max_health")) return Component.translatable("lockout.bid.hearts_left", number(10 - total));
		if (handicap.equals("start_delay")) return Component.translatable("lockout.bid.start_later", number(total));
		return Component.translatable(def.unit().equals("seconds") ? "lockout.bid.total_time" : "lockout.bid.total", handicap(handicap), amount(handicap, total));
	}

	public static int color(RewardDef reward) {
		return 0xFF000000 | Integer.parseInt(reward.color().substring(1), 16);
	}

	public static int rarityColor(String rarity) {
		return switch (rarity) {
			case "legendary" -> Style.GOLD;
			case "epic" -> 0xFFC77DFF;
			case "rare" -> 0xFF6FB7FF;
			default -> 0xFFC9CBD1;
		};
	}
}
