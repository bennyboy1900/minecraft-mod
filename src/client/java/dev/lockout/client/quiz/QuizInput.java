package dev.lockout.client.quiz;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The keys 1 to 9, a wheel and two mouse buttons for every kind of question. They are always the digits, above the letters or
 * on the number pad, wherever the hotbar is. While somebody plays in an arena, the keyboard belongs to the game again.
 */
public final class QuizInput {
	private static String current = "";
	private static int number, bits, bid, held = -1, heldFor;
	private static boolean touched, sent;
	private static final List<Integer> ORDER = new ArrayList<>();
	private static final int[] CLICKS = new int[9];
	private static final boolean[] DOWN = new boolean[9];

	private QuizInput() {
	}

	static void clear() {
		current = "";
		ORDER.clear();
		bits = 0;
	}

	static int bits() {
		return bits;
	}

	static int number() {
		return number;
	}

	static boolean sent() {
		return sent;
	}

	static List<Integer> order() {
		return ORDER;
	}

	static int bid() {
		return bid;
	}

	static CompoundTag bidding() {
		return QuizView.data().getCompoundOrEmpty("bid");
	}

	/** What the keys do right now: CHOICE, MULTI, ORDER, NUMBER, BUZZ, BID, or nothing. */
	static String kind() {
		if (!bidding().isEmpty() && QuizView.me() >= 0 && bidding().getIntOr("until", 0) > QuizView.now()) return "BID";
		CompoundTag ask = QuizView.ask();
		return ask.getBooleanOr("mine", false) ? ask.getStringOr("kind", "") : "";
	}

	private static boolean listening() {
		return QuizView.active() && !QuizView.playing() && Minecraft.getInstance().gui.screen() == null;
	}

	/** @return true when the key was meant for the show, and nothing else may react to it */
	public static boolean key(int key, int action) {
		int i = key >= InputConstants.KEY_1 && key <= InputConstants.KEY_9 ? key - InputConstants.KEY_1
				: key >= InputConstants.KEY_NUMPAD1 && key <= InputConstants.KEY_NUMPAD9 ? key - InputConstants.KEY_NUMPAD1 : -1;
		if (i < 0) return false;
		if (action == InputConstants.PRESS) {
			if (!listening()) return false;
			CLICKS[i]++;
			DOWN[i] = true;
			return true;
		}
		// Whoever got the press also gets the rest of it.
		boolean ours = DOWN[i];
		if (action == InputConstants.RELEASE) DOWN[i] = false;
		return ours;
	}

	/** Before the game sees the keys. */
	public static void keys(Minecraft client) {
		if (!QuizView.active() || QuizView.playing()) {
			current = "";
			Arrays.fill(CLICKS, 0);
			return;
		}
		begin();
		String kind = kind();
		for (int i = 0; i < 9; i++) {
			while (client.options.keyHotbarSlots[i].consumeClick()) {
				// Wherever the hotbar is, it has a break.
			}
			for (; CLICKS[i] > 0; CLICKS[i]--) press(kind, i, client.options.keyShift.isDown());
			// Holding a key counts on by itself, faster and faster.
			if (kind.equals("NUMBER") || kind.equals("BID")) {
				if (DOWN[i]) {
					if (held != i) {
						held = i;
						heldFor = 0;
					} else if (++heldFor > 8 && (heldFor % 2 == 0 || heldFor > 40) && i < (kind.equals("BID") ? 6 : 8)) press(kind, i, false);
				} else if (held == i) {
					held = -1;
				}
			}
		}
		boolean use = false, attack = false, jump = false;
		while (client.options.keyUse.consumeClick()) use = true;
		while (client.options.keyAttack.consumeClick()) attack = true;
		while (client.options.keyJump.consumeClick()) jump = true;
		while (client.options.keySwapOffhand.consumeClick() || client.options.keyDrop.consumeClick()) {
			// Nothing to hold, nothing to throw away.
		}
		if (kind.equals("BUZZ")) {
			if (use || attack || jump) buzz();
		} else if (kind.equals("NUMBER")) {
			if (use) confirm();
		} else if (kind.equals("BID")) {
			if (use) offer();
		} else if (use || attack) {
			QuizCamera.cycle(use ? 1 : -1);
		}
	}

	/** A new question starts with empty hands. */
	private static void begin() {
		CompoundTag ask = QuizView.ask();
		String kind = kind(), id = kind + (kind.equals("BID") ? QuizView.card().getIntOr("at", 0) : ask.getIntOr("at", 0));
		if (kind.isEmpty()) id = "";
		if (kind.equals("BID")) bid = limit(id.equals(current) ? bid : bidding().getIntOr("next", 0));
		if (id.equals(current)) return;
		current = id;
		ORDER.clear();
		bits = 0;
		touched = sent = false;
		held = -1;
		number = ask.getIntOr("start", 0);
		// Whoever comes back sees what they had already given.
		if (ask.contains("value")) {
			number = bits = ask.getIntOr("value", 0);
			sent = true;
		}
	}

	static void tick() {
		CompoundTag ask = QuizView.ask();
		// The last moment: a number that was set but not confirmed still counts.
		if (kind().equals("NUMBER") && touched && !sent && ask.getIntOr("until", 0) - QuizView.now() < 8) confirm();
	}

	private static void sound(SoundEvent sound, float pitch) {
		UiSounds.play(sound, pitch, 0.7F);
	}

	private static void press(String kind, int i, boolean shift) {
		CompoundTag ask = QuizView.ask();
		int size = Tags.strings(ask, "labels").size();
		switch (kind) {
			case "CHOICE" -> {
				if (i >= size) {
					if (i >= 6 && (ask.getIntOr("jokers", 0) >> i - 6 & 1) == 1 && !ask.contains("value")) ClientMatch.send("quiz_joker", i - 6);
					return;
				}
				if ((ask.getIntOr("removed", 0) >> i & 1) == 1 || ask.getBooleanOr("once", false) && ask.contains("value")) return;
				ClientMatch.send("quiz_pick", i);
				if (!ask.getBooleanOr("quick", false)) sound(Sounds.QZ_LOCK, 1.2F);
			}
			case "MULTI" -> {
				if (i >= size) return;
				bits ^= 1 << i;
				if (bits != 0) ClientMatch.send("quiz_pick", bits);
				sound(Sounds.QZ_STEP, (bits >> i & 1) == 1 ? 1.2F : 0.9F);
			}
			case "ORDER" -> {
				if (i >= size) return;
				if (ORDER.size() == size) ORDER.clear();
				if (ORDER.contains(i)) ORDER.subList(ORDER.indexOf(i), ORDER.size()).clear();
				else ORDER.add(i);
				sound(Sounds.QZ_STEP, 0.9F + 0.1F * ORDER.size());
				// With all but one there is nothing left to choose.
				if (ORDER.size() == size - 1) for (int k = 0; k < size; k++) if (!ORDER.contains(k)) {
					ORDER.add(k);
					break;
				}
				if (ORDER.size() == size) {
					StringBuilder text = new StringBuilder();
					ORDER.forEach(text::append);
					ClientMatch.send("quiz_order", text.toString(), 0);
					sound(Sounds.QZ_LOCK, 1.2F);
				}
			}
			case "NUMBER" -> {
				if (i == 8) {
					confirm();
					return;
				}
				if (i != 4) change(steps()[i] * (shift ? 10 : 1));
			}
			case "BUZZ" -> {
				if (i == 0) buzz();
			}
			case "BID" -> bidKey(i);
			default -> {
			}
		}
	}

	/** Steps of the keys 1 to 9: large, middle, small, finest down, the value itself, and the same way up. */
	static int[] steps() {
		int[] s = Tags.ints(QuizView.ask(), "steps");
		if (s.length < 4) s = new int[] {1, 2, 5, 10};
		return new int[] {-s[3], -s[2], -s[1], -s[0], 0, s[0], s[1], s[2], 0};
	}

	private static void change(int by) {
		CompoundTag ask = QuizView.ask();
		int next = Math.clamp((long) number + by, ask.getIntOr("min", 0), ask.getIntOr("max", 100));
		if (next == number) return;
		number = next;
		touched = true;
		sent = false;
		sound(Sounds.QZ_STEP, by > 0 ? 1.15F : 0.95F);
	}

	private static void confirm() {
		ClientMatch.send("quiz_number", number);
		sent = true;
		sound(Sounds.QZ_LOCK, 1.2F);
	}

	private static void buzz() {
		ClientMatch.send("quiz_buzz", 0);
	}

	// ---- bids

	private static int limit(int value) {
		CompoundTag b = bidding();
		int next = b.getIntOr("next", 0);
		return b.getBooleanOr("lower", false) ? Math.clamp(value, Math.min(b.getIntOr("min", 0), next), next) : Math.clamp(value, next, Math.max(next, b.getIntOr("max", 0)));
	}

	private static void bidKey(int i) {
		CompoundTag b = bidding();
		int step = Math.max(1, b.getIntOr("step", 1)), better = b.getBooleanOr("lower", false) ? -step : step;
		switch (i) {
			case 0 -> raise(-better);
			case 1 -> raise(better);
			case 2 -> raise(better * 5);
			case 6 -> {
				if (b.getBooleanOr("doubt", false)) ClientMatch.send("quiz_buzz", 0);
			}
			case 7 -> ClientMatch.send("quiz_drop", 0);
			case 8 -> offer();
			default -> {
			}
		}
	}

	private static void raise(int by) {
		int next = limit(bid + by);
		if (next != bid) sound(Sounds.QZ_STEP, 1);
		bid = next;
	}

	private static void offer() {
		if (bidding().getBooleanOr("can", false)) ClientMatch.send("quiz_bid", bid);
	}

	/** @return true when the wheel was meant for the show */
	public static boolean scroll(double way) {
		if (way == 0 || !QuizView.active() || QuizView.playing() || Minecraft.getInstance().gui.screen() != null) return false;
		int up = way > 0 ? 1 : -1;
		switch (kind()) {
			case "NUMBER" -> change(up * steps()[Minecraft.getInstance().options.keyShift.isDown() ? 7 : 5]);
			case "BID" -> raise((bidding().getBooleanOr("lower", false) ? -up : up) * Math.max(1, bidding().getIntOr("step", 1)));
			default -> QuizCamera.cycle(up);
		}
		return true;
	}
}
