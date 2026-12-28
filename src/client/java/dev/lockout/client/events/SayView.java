package dev.lockout.client.events;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.speech.Listener;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.client.ui.gamble.MicScreen;
import dev.lockout.core.Spoken;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Everything you say goes away: listens to the player, and shows the words that have just cost everybody a block. */
public final class SayView {
	public static final String ID = "say_gone";
	/** Longest text of a packet, without the word in front. */
	private static final int ROOM = 58;
	private static final int STAYS = 1300, FALLS = 1100, OWN = 2600, BEST = 7000;
	private static final int MOST = 3;

	private record Word(String who, String name, String text, String block, int count, long since, int seed) {
	}

	private static final List<Word> WORDS = new ArrayList<>();
	private static List<CompoundTag> best = List.of();
	private static long bestSince, goSince = -10000, ownSince = -10000;
	private static String own = "";
	private static boolean missed;
	private static boolean mute;

	private SayView() {
	}

	/** Without a microphone one only watches. */
	public static void mute(boolean on) {
		mute = on;
		if (on) Listener.stop();
	}

	private static boolean menu(EventView.Live l) {
		return l.data().contains("menu");
	}

	/** Not yet revealed: another name and another picture. */
	static boolean veiled(EventView.Live l) {
		return l.id().equals(ID) && l.data().contains("variant");
	}

	public static void tick(Minecraft client) {
		boolean plays = ClientMatch.isEvents() && ClientMatch.state.isPlaying() && ClientMatch.team >= 0;
		// Fetched at the beginning of the round, so that nobody has to wait for it later.
		if (plays) Listener.prepare(false);
		EventView.Live l = plays ? EventView.get(ID) : null;
		if (l == null || !l.started()) {
			mute = false;
			own = "";
			Listener.stop();
			return;
		}
		MicScreen.tick(client);
		if (mute) return;
		Listener.start(ClientOptions.get().microphone);
		if (menu(l) || veiled(l) || l.left() <= 0) return;
		for (Listener.Utterance u; (u = Listener.current().next()) != null; ) {
			own = u.text();
			missed = false;
			ownSince = Util.getMillis();
			String packed = Spoken.pack(u.options(), ROOM);
			if (!packed.isEmpty() && client.player.isAlive()) ClientMatch.send("event", "say " + packed, 0);
		}
	}

	static boolean accept(String what, CompoundTag tag) {
		switch (what) {
			case "say_word" -> {
				WORDS.add(new Word(tag.getStringOr("who", ""), tag.getStringOr("name", ""), tag.getStringOr("word", ""), tag.getStringOr("block", "stone"), tag.getIntOr("count", 0), Util.getMillis(), (int) System.nanoTime()));
				while (WORDS.size() > MOST) WORDS.removeFirst();
				// It was meant that way, whatever the ears wrote down at first.
				var me = Minecraft.getInstance().player;
				if (me != null && me.getUUID().toString().equals(tag.getStringOr("who", ""))) own = tag.getStringOr("word", "");
				UiSounds.play(Sounds.GAMBLE_BOOM, 1.3F, 0.55F);
			}
			case "say_miss" -> {
				own = tag.getStringOr("word", "");
				missed = true;
				ownSince = Util.getMillis();
				UiSounds.play(Sounds.DENY, 1, 0.4F);
			}
			case "say_go" -> goSince = Util.getMillis();
			case "say_end" -> {
				best = tag.getListOrEmpty("best").stream().map(t -> (CompoundTag) t).toList();
				bestSince = Util.getMillis();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void clear() {
		WORDS.clear();
		best = List.of();
		own = "";
		mute = false;
		Listener.stop();
	}

	private static Component word(String key, Object... args) {
		return Component.translatable("event.lockout." + ID + "." + key, args);
	}

	private static Component number(int value) {
		return Component.literal("-" + NumberFormat.getIntegerInstance(Locale.getDefault()).format(value));
	}

	/** Also when the event is over, the last word still has to fall. */
	static void draw(Draw d) {
		long now = Util.getMillis();
		WORDS.removeIf(w -> now - w.since > STAYS + FALLS);
		float y = d.height() * 0.2F;
		for (int i = WORDS.size() - 1; i >= 0; i--) {
			word(d, WORDS.get(i), y, now);
			y += 40;
		}
		winners(d, now);
		EventView.Live l = EventView.get(ID);
		if (l == null || !l.started() || menu(l) || veiled(l) || ClientMatch.team < 0) return;
		float go = (now - goSince) / 1400F;
		if (go < 1) d.at(d.width() / 2F, d.height() * 0.42F, EventView.calm() ? 1.6F : 2.2F * Style.easeBack(Math.min(1, go * 5)), () -> d.centeredShadowed(word("go"), 0, -4, 1, Style.alpha(0xFFFF7A66, Math.max(0.05F, Math.min(1, (1 - go) * 4)))));
		mine(d, now);
	}

	/** Slams in, gets struck through, and falls apart letter by letter. */
	private static void word(Draw d, Word w, float y, long now) {
		long age = now - w.since;
		boolean calm = EventView.calm();
		float in = calm ? 1 : 1 + 1.4F * (1 - Style.easeOut(age / 170F));
		float fall = Math.max(0, (age - STAYS) / (float) FALLS), fade = 1 - fall;
		float shake = calm || age > 420 ? 0 : Mth.sin(age / 14F) * 2.5F * (1 - age / 420F);
		Component text = Component.literal(w.text.toUpperCase(Locale.ROOT));
		float size = Math.min(2.6F, (d.width() * 0.6F) / Math.max(1, d.font.width(text))), wide = d.font.width(text) * size;
		d.at(d.width() / 2F + shake, y, in, () -> {
			float x = -wide / 2;
			for (int i = 0; i < w.text.length(); i++) {
				Component letter = Component.literal(w.text.substring(i, i + 1).toUpperCase(Locale.ROOT));
				float each = d.font.width(letter) * size, r = noise(w.seed, i), late = Math.max(0, fall * 1.3F - 0.3F * noise(w.seed, i + 40));
				float dy = calm ? 0 : late * late * 150, dx = calm ? 0 : (r - 0.5F) * 50 * late, turn = calm ? 0 : (r - 0.5F) * 5 * late;
				d.g.pose().pushMatrix();
				d.g.pose().translate(x + each / 2 + dx, dy);
				d.g.pose().rotate(turn);
				d.centeredShadowed(letter, 0, -4 * size, size, Style.alpha(0xFFFFFFFF, Math.max(0.03F, fade)));
				d.g.pose().popMatrix();
				x += each;
			}
			float strike = Style.easeOut((age - 330) / 180F);
			if (strike > 0 && fade > 0.05F) d.rect(-wide / 2 - 5, -1.5F, (wide + 10) * strike, 3, Style.alpha(0xFFFF4A45, fade * fade));
			if (fade < 0.35F) return;
			float show = Math.min(1, (fade - 0.35F) * 4);
			Component line = Component.literal(w.name).append("  ").append(number(w.count));
			float lw = d.font.width(line) * 0.9F;
			d.face(w.who, -lw / 2 - 16, 13, 10);
			d.shadowed(line, -lw / 2 - 2, 14, 0.9F, Style.alpha(Style.GOLD, show));
			d.item(w.block, lw / 2 + 10, 18, 12);
		});
	}

	private static float noise(int seed, int i) {
		int h = (seed + i * 374761393) * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535F;
	}

	/** Above the hotbar: whether the microphone hears something and what it has understood. */
	private static void mine(Draw d, long now) {
		Listener ear = Listener.current();
		float x = d.width() / 2F, y = d.height() - 78;
		if (mute) {
			d.centeredShadowed(word("mute"), x, y, 0.8F, Style.MUTED);
			return;
		}
		if (ear == null) return;
		if (ear.broken() || Listener.files() == Listener.Files.FAILED) {
			d.centeredShadowed(word(ear.broken() ? "mic.broken" : "deaf"), x, y, 0.8F, Style.BAD);
			return;
		}
		if (!ear.able()) {
			d.centeredShadowed(word("mic.loading", Math.round(Listener.progress() * 100)), x, y, 0.8F, Style.MUTED);
			return;
		}
		float level = ear.level();
		for (int i = -3; i <= 3; i++) {
			float high = 1 + level * (10 - Math.abs(i) * 2) * (EventView.calm() ? 1 : 0.7F + 0.3F * Mth.sin(now / 60F + i * 1.7F));
			d.rect(x + i * 4 - 1, y + 4 - high, 2, high * 2, ear.speaking() ? 0xFFB57BFF : Style.alpha(0xFFFFFFFF, 0.55F));
		}
		float age = (now - ownSince) / (float) OWN;
		if (age < 1 && !own.isEmpty()) d.fittedCentered(missed ? word("miss", own) : Component.literal("„" + own + "“"), x, y - 14, 0.85F, d.width() * 0.6F, Style.alpha(missed ? 0xFFFFA08A : Style.WARM, Math.max(0.05F, Math.min(1, (1 - age) * 4))));
	}

	private static void winners(Draw d, long now) {
		float age = (now - bestSince) / (float) BEST;
		if (best.isEmpty() || age >= 1) return;
		float in = EventView.calm() ? 1 : Math.min(Style.easeBack((now - bestSince) / 320F), Style.easeOut((BEST - now + bestSince) / 250F)), h = 24 + best.size() * 15;
		if (in <= 0.02F) return;
		d.at(d.width() / 2F, d.height() * 0.3F, in, () -> {
			d.plate(-85, -h / 2, 170, h, 0xFFB57BFF, 1);
			d.fittedCentered(word("best"), 0, -h / 2 + 7, 1, 156, Style.GOLD);
			for (int i = 0; i < best.size(); i++) {
				float y = -h / 2 + 20 + i * 15;
				d.face(best.get(i).getStringOr("id", ""), -76, y, 12);
				d.fitted(Component.literal(best.get(i).getStringOr("name", "")), -59, y + 2.5F, 0.95F, 80, Style.WARM);
				d.right(number(best.get(i).getIntOr("count", 0)), 76, y + 2.5F, 0.95F, 0xFFFF9A8A);
			}
		});
	}
}
