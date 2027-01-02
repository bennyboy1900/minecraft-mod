package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.speech.Listener;
import dev.lockout.client.speech.Vocabulary;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Forbidden;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Everybody has a word they must not say: the words of the others above their heads and in a list, and what happens when somebody says theirs. */
final class ForbiddenView {
	static final String ID = "forbidden_word";
	static final Vocabulary WORDS = Forbidden::vocabulary;
	private static final int RED = 0xFFFF5A50, SHOWN = 2600, NEWS = 4200, END = 9000, POP = 420;
	private static final float WIDTH = 124, ROW = 14;

	private record Hit(CompoundTag tag, long since) {
	}

	/** A word, and since when it has been there. */
	private record Seen(String word, long since) {
	}

	private static final Map<String, Seen> SEEN = new HashMap<>();
	private static final List<Hit> HITS = new ArrayList<>();
	private static Hit own;
	private static List<CompoundTag> rows = List.of();
	private static long endSince, goSince = -10000;

	private ForbiddenView() {
	}

	static void clear() {
		SEEN.clear();
		HITS.clear();
		own = null;
		rows = List.of();
		goSince = -10000;
	}

	/** Sends every word of the list. Which one is the own one is only known to the server. */
	static void said(Listener.Utterance u) {
		Set<Integer> words = Forbidden.find(u.heard());
		if (!words.isEmpty()) ClientMatch.send("event", "say " + Forbidden.pack(words), 0);
	}

	static boolean accept(String what, CompoundTag tag) {
		long now = Util.getMillis();
		switch (what) {
			case "forbidden_go" -> goSince = now;
			case "forbidden_hit" -> {
				if (me(tag)) {
					own = new Hit(tag, now);
					EventsHud.flash(0xFFFFFFFF, 420);
					EventCamera.shake(1);
				} else HITS.add(new Hit(tag, now));
				while (HITS.size() > 3) HITS.removeFirst();
			}
			case "forbidden_end" -> {
				rows = tag.getListOrEmpty("rows").stream().map(t -> (CompoundTag) t).toList();
				endSince = now;
				UiSounds.play(Sounds.GAMBLE_PLING, 1, 0.7F);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static boolean me(CompoundTag tag) {
		var player = Minecraft.getInstance().player;
		return player != null && tag.getStringOr("who", "").equals(player.getUUID().toString());
	}

	private static Component word(String key, Object... args) {
		return Component.translatable("event.lockout." + ID + "." + key, args);
	}

	private static String loud(CompoundTag tag) {
		return tag.getStringOr("word", "").toUpperCase(Locale.ROOT);
	}

	/** The words while the event runs, otherwise nothing. */
	private static List<CompoundTag> words() {
		EventView.Live l = EventView.get(ID);
		if (l == null || !l.started() || l.left() <= 0 || l.data().contains("menu")) return List.of();
		return l.data().getListOrEmpty("words").stream().map(t -> (CompoundTag) t).toList();
	}

	/** 1, and more for a moment when the word is new. */
	private static float pop(CompoundTag tag) {
		String who = tag.getStringOr("who", ""), word = tag.getStringOr("word", "");
		long now = Util.getMillis();
		Seen seen = SEEN.get(who);
		if (seen == null || !seen.word.equals(word)) SEEN.put(who, seen = new Seen(word, now));
		float t = (now - seen.since) / (float) POP;
		return t >= 1 || EventView.calm() ? 1 : 1 + 0.6F * (1 - Style.easeOut(t));
	}

	// ------------------------------------------------------------------ in the world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		List<CompoundTag> words = words();
		if (words.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		for (AbstractClientPlayer p : client.level.players()) {
			if (p == client.player || !p.isAlive() || p.isInvisible() || p.isSpectator()) continue;
			for (CompoundTag tag : words) {
				if (!tag.contains("word") || !tag.getStringOr("who", "").equals(p.getUUID().toString())) continue;
				Vec3 at = p.getPosition(partial);
				double far = at.distanceTo(camera);
				// Stays readable from far away. The name has its place below.
				float size = 0.045F * (1 + (float) Math.min(far, 70) / 16) * pop(tag);
				sign(pose, out, camera, at.add(0, p.getBbHeight() + 0.7 + size * 6, 0), loud(tag), size);
			}
		}
	}

	private static void sign(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, String word, float size) {
		Minecraft client = Minecraft.getInstance();
		Component text = Component.literal(" " + word + " ");
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(client.gameRenderer.mainCamera().rotation());
		pose.scale(size, -size, size);
		out.order(2).submitText(pose, -client.font.width(text) / 2F, -4, text.getVisualOrderText(), false, Font.DisplayMode.NORMAL, LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0xE0B3201C, 0);
		pose.popPose();
	}

	// ------------------------------------------------------------------ on the screen

	static void draw(Draw d) {
		long now = Util.getMillis();
		List<CompoundTag> words = words();
		if (!words.isEmpty()) list(d, words);
		HITS.removeIf(h -> now - h.since > NEWS);
		float y = 24;
		for (Hit h : HITS) {
			news(d, h, y, now);
			y += 20;
		}
		float go = (now - goSince) / 2600F;
		if (go < 1 && !words.isEmpty()) {
			float in = EventView.calm() ? 1 : Style.easeBack(Math.min(1, go * 8)), fade = Math.max(0.05F, Math.min(1, (1 - go) * 5));
			d.at(d.width() / 2F, d.height() * 0.3F, in, () -> {
				d.centeredShadowed(word("go"), 0, -10, 2, Style.alpha(RED, fade));
				d.centeredShadowed(word("go.more"), 0, 12, 1, Style.alpha(Style.WARM, fade));
			});
		}
		own(d, now);
		end(d, now);
	}

	/** Not everybody stands next to each other, but everybody hears each other. */
	private static void list(Draw d, List<CompoundTag> words) {
		float x = d.width() - WIDTH - 5, h = 17 + words.size() * ROW, y = Math.max(40, Math.min(Math.max(88, d.height() * 0.45F - h / 2), d.height() - 26 - h));
		d.plate(x, y, WIDTH, h, RED, 1);
		d.fitted(word("list"), x + 7, y + 5, 0.8F, WIDTH - 14, Style.MUTED);
		y += 15;
		for (CompoundTag tag : words) {
			boolean known = tag.contains("word");
			d.face(tag.getStringOr("who", ""), x + 7, y, 11);
			int hits = tag.getIntOr("hits", 0);
			float right = x + WIDTH - 6;
			if (hits > 0) {
				Component count = Component.literal(hits + "×");
				d.right(count, right, y + 2, 0.8F, Style.GOLD);
				right -= d.font.width(count) * 0.8F + 4;
			}
			Component text = known ? Component.literal(loud(tag)) : word("secret");
			float cy = y + 5.5F, pop = known ? pop(tag) : 1, room = right - x - 23;
			d.at(x + 23, cy, 1 + (pop - 1) * 0.5F, () -> d.fitted(text, 0, -4, 1, room, known ? 0xFFFFFFFF : RED));
			y += ROW;
		}
	}

	private static void news(Draw d, Hit h, float y, long now) {
		float t = (now - h.since) / (float) NEWS, in = EventView.calm() ? 1 : Math.min(Style.easeOut(t * 14), Style.easeOut((1 - t) * 14));
		Component text = word("said", h.tag.getStringOr("name", ""), loud(h.tag));
		float w = Math.min(d.width() * 0.5F, d.font.width(text) + 34);
		d.at(d.width() / 2F, y + 8, Math.max(0.05F, in), () -> {
			d.plate(-w / 2, -8, w, 17, RED, 1);
			d.face(h.tag.getStringOr("who", ""), -w / 2 + 6, -5, 11);
			d.fitted(text, -w / 2 + 22, -3.5F, 1, w - 28, Style.WARM);
		});
	}

	/** Now one may finally know it. */
	private static void own(Draw d, long now) {
		if (own == null) return;
		float t = (now - own.since) / (float) SHOWN;
		if (t >= 1) {
			own = null;
			return;
		}
		boolean calm = EventView.calm();
		long age = now - own.since;
		float fade = Math.max(0.05F, Math.min(1, (1 - t) * 6)), in = calm ? 1 : 1 + 1.6F * (1 - Style.easeOut(age / 180F)), shake = calm || age > 450 ? 0 : Mth.sin(age / 13F) * 3 * (1 - age / 450F);
		Component text = Component.literal(loud(own.tag));
		float size = Math.min(3.4F, d.width() * 0.6F / Math.max(1, d.font.width(text)));
		d.centeredShadowed(word("yours"), d.width() / 2F, d.height() * 0.24F - 14, 1, Style.alpha(Style.WARM, fade));
		d.at(d.width() / 2F + shake, d.height() * 0.24F + 4 * size, in, () -> d.centeredShadowed(text, 0, -4 * size, size, Style.alpha(RED, fade)));
		if (age > 700) d.centeredShadowed(word("next"), d.width() / 2F, d.height() * 0.24F + 8 * size + 6, 1, Style.alpha(Style.GOLD, Math.min(fade, Math.max(0.05F, (age - 700) / 250F))));
	}

	/** Who was hit how often, and which word everybody still had. */
	private static void end(Draw d, long now) {
		float age = (now - endSince) / (float) END;
		if (rows.isEmpty() || age >= 1) return;
		float in = EventView.calm() ? 1 : Math.min(Style.easeBack((now - endSince) / 320F), Style.easeOut((END - now + endSince) / 250F)), w = 210, h = 36 + rows.size() * 15;
		if (in <= 0.02F) return;
		d.at(d.width() / 2F, Math.max(h / 2 + 24, d.height() * 0.34F), in, () -> {
			d.plate(-w / 2, -h / 2, w, h, RED, 1);
			d.fittedCentered(word("end"), 0, -h / 2 + 7, 1, w - 16, Style.GOLD);
			d.fitted(word("end.word"), -w / 2 + 98, -h / 2 + 20, 0.75F, 70, Style.MUTED);
			d.right(word("end.hits"), w / 2 - 9, -h / 2 + 20, 0.75F, Style.MUTED);
			for (int i = 0; i < rows.size(); i++) {
				CompoundTag row = rows.get(i);
				float y = -h / 2 + 30 + i * 15;
				d.face(row.getStringOr("who", ""), -w / 2 + 9, y, 12);
				d.fitted(Component.literal(row.getStringOr("name", "")), -w / 2 + 25, y + 2.5F, 0.95F, 69, Style.WARM);
				d.fitted(Component.literal(loud(row)), -w / 2 + 98, y + 2.5F, 0.95F, 76, 0xFFFFFFFF);
				d.right(Component.literal(row.getIntOr("hits", 0) + "×"), w / 2 - 9, y + 2.5F, 0.95F, RED);
			}
		});
	}
}
