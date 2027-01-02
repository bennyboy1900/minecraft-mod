package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.speech.Listener;
import dev.lockout.client.speech.Vocabulary;
import dev.lockout.client.ui.Draw;
import dev.lockout.core.SpokenMobs;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Say a creature and it is there: finds the creatures in what was said, and shows who has just called what. */
public final class MobCallView {
	static final String ID = "mob_call";
	private static final int STAYS = 2200, FADES = 350, BEST = 7000, MOST = 4;
	/** Those without an egg of their own. */
	private static final Map<String, String> PICTURES = Map.of("giant", "zombie_head", "illusioner", "bow", "?any", "egg", "?monster", "zombie_head", "?animal", "wheat");

	private record Call(String who, String name, String mob, int count, long since) {
	}

	private static final List<Call> CALLS = new ArrayList<>();
	private static List<CompoundTag> best = List.of();
	private static long bestSince, goSince = -10000;
	private static SpokenMobs spoken;
	private static Vocabulary words;

	private MobCallView() {
	}

	private static SpokenMobs spoken() {
		if (spoken == null) spoken = new SpokenMobs();
		return spoken;
	}

	static Vocabulary words() {
		if (words == null) words = spoken()::vocabulary;
		return words;
	}

	static void said(Listener.Utterance u) {
		List<SpokenMobs.Call> calls = spoken().understand(u.heard());
		if (!calls.isEmpty()) ClientMatch.send("event", "say " + spoken().pack(calls), 0);
	}

	static boolean accept(String what, CompoundTag tag) {
		switch (what) {
			case "mob_word" -> {
				CALLS.add(new Call(tag.getStringOr("who", ""), tag.getStringOr("name", ""), tag.getStringOr("mob", "pig"), tag.getIntOr("count", 1), Util.getMillis()));
				while (CALLS.size() > MOST) CALLS.removeFirst();
			}
			case "mob_go" -> goSince = Util.getMillis();
			case "mob_end" -> {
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
		CALLS.clear();
		best = List.of();
	}

	private static Component word(String key) {
		return Component.translatable("event.lockout." + ID + "." + key);
	}

	private static Component name(String mob) {
		return mob.startsWith("?") ? word(mob.substring(1)) : BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(mob)).getDescription();
	}

	static void draw(Draw d) {
		long now = Util.getMillis();
		CALLS.removeIf(c -> now - c.since > STAYS + FADES);
		// Below the bars of the withers.
		int bars = Minecraft.getInstance().gui.hud.getBossOverlay().events.size();
		float y = Math.max(d.height() * 0.2F, Math.min(d.height() / 3F, bars * 19) + 18);
		for (int i = CALLS.size() - 1; i >= 0; i--) {
			call(d, CALLS.get(i), y, now);
			y += 34;
		}
		winners(d, now);
		EventView.Live l = EventView.get(ID);
		if (l == null || !l.started() || l.data().contains("menu") || ClientMatch.team < 0) return;
		float go = (now - goSince) / 1600F;
		if (go < 1) d.at(d.width() / 2F, d.height() * 0.42F, EventView.calm() ? 1.6F : 2.2F * Style.easeBack(Math.min(1, go * 5)), () -> d.centeredShadowed(word("go"), 0, -4, 1, Style.alpha(Style.GOLD, Math.max(0.05F, Math.min(1, (1 - go) * 4)))));
	}

	/** The egg, how many and what, and below who it was. The more there are, the more it shakes. */
	private static void call(Draw d, Call c, float y, long now) {
		long age = now - c.since;
		boolean calm = EventView.calm();
		float in = calm ? 1 : Math.max(0.05F, Style.easeBack(age / 260F)), fade = Math.max(0.04F, Math.min(1, (STAYS + FADES - age) / (float) FADES));
		float strong = Math.min(1, c.count / 50F), shake = calm || age > 500 ? 0 : Mth.sin(age / 13F) * (0.5F + 3 * strong) * (1 - age / 500F);
		Component text = c.count > 1 ? Component.literal(c.count + "x ").append(name(c.mob)) : name(c.mob);
		float size = Math.min(1.8F + 0.5F * strong, d.width() * 0.5F / Math.max(1, d.font.width(text))), wide = d.font.width(text) * size;
		d.at(d.width() / 2F + shake, y, in, () -> {
			if (fade > 0.5F) d.item(PICTURES.getOrDefault(c.mob, c.mob + "_spawn_egg"), -wide / 2 - 4, 0, 18);
			d.shadowed(text, -wide / 2 + 9, -4 * size, size, Style.alpha(0xFFFFFFFF, fade));
			float lw = d.font.width(c.name) * 0.85F;
			if (fade > 0.5F) d.face(c.who, -lw / 2 - 7, 11, 9);
			d.shadowed(Component.literal(c.name), -lw / 2 + 5, 12, 0.85F, Style.alpha(Style.GOLD, fade));
		});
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
				d.right(Component.literal(String.valueOf(best.get(i).getIntOr("count", 0))), 76, y + 2.5F, 0.95F, 0xFF8CF0A0);
			}
		});
	}
}
