package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.speech.Listener;
import dev.lockout.client.speech.Vocabulary;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Spell;
import dev.lockout.core.SpokenSpells;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Spells by voice: what was said, the book of everything found so far, and the light that comes out of the eyes. */
final class SpellView {
	static final String ID = "spells";
	private static final int SHOW = 1500, FRIEND = 2600, NOTE = 1300, BEST = 7000, HINT = 14000;
	private static final Identifier BEAM = Identifier.withDefaultNamespace("textures/entity/beacon/beacon_beam.png");
	private static final int ROW = 8, CELL = 13;

	/** @param into what hocus-pocus has turned into, otherwise null */
	private record Cast(String who, String name, Spell spell, Spell into, boolean first, long since) {
	}

	private record Wait(float from, int ticks) {
	}

	private record Laser(float since, float until) {
	}

	private static final Map<Spell, Wait> WAITS = new EnumMap<>(Spell.class);
	private static final List<Cast> FRIENDS = new ArrayList<>();
	private static final Map<Integer, Laser> LASERS = new HashMap<>();
	private static Cast own;
	/** Why nothing has happened. */
	private static Component note;
	private static int noteColor;
	private static Spell noteSpell;
	private static long noteSince = -10000, goSince = -10000, bestSince, freshSince = -10000;
	private static Spell fresh;
	private static List<CompoundTag> best = List.of();
	private static int bestFound;
	private static SpokenSpells spoken;
	private static Vocabulary words;

	private SpellView() {
	}

	private static SpokenSpells spoken() {
		if (spoken == null) spoken = new SpokenSpells();
		return spoken;
	}

	static Vocabulary words() {
		if (words == null) words = spoken()::vocabulary;
		return words;
	}

	static void said(Listener.Utterance u) {
		List<Spell> spells = spoken().understand(u.heard());
		if (!spells.isEmpty()) ClientMatch.send("event", "say " + SpokenSpells.pack(spells), 0);
	}

	private static Component word(String key, Object... args) {
		return Component.translatable("event.lockout." + ID + "." + key, args);
	}

	private static Component name(Spell spell) {
		return word("spell." + spell.key());
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		Spell spell = Spell.of(tag.getIntOr("spell", -1));
		switch (what) {
			case "spell_go" -> goSince = Util.getMillis();
			case "spell_cast" -> {
				if (spell == null) return true;
				String who = tag.getStringOr("who", "");
				Cast cast = new Cast(who, tag.getStringOr("name", ""), spell, Spell.of(tag.getIntOr("into", -1)), tag.getBooleanOr("first", false), Util.getMillis());
				if (who.equals(Minecraft.getInstance().player.getStringUUID())) {
					own = cast;
					noteSince = -10000;
					WAITS.put(spell, new Wait(now, Math.max(1, tag.getIntOr("ticks", 20))));
				} else {
					FRIENDS.add(cast);
					while (FRIENDS.size() > 3) FRIENDS.removeFirst();
				}
				if (cast.first) {
					fresh = spell;
					freshSince = Util.getMillis();
					UiSounds.play(SoundEvents.PLAYER_LEVELUP, 1.7F, 0.35F);
				}
			}
			case "spell_wait", "spell_fizzle" -> {
				if (spell == null) return true;
				boolean wait = what.equals("spell_wait");
				int ticks = tag.getIntOr("ticks", 0);
				note = wait ? word("wait", (ticks + 19) / 20) : word("fizzle");
				noteColor = wait ? 0xFFB9B2C8 : 0xFFFF9A8A;
				noteSpell = spell;
				noteSince = Util.getMillis();
				if (wait) UiSounds.play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.5F);
			}
			case "spell_laser" -> LASERS.put(tag.getIntOr("entity", -1), new Laser(now, now + tag.getIntOr("ticks", 20)));
			case "spell_end" -> {
				best = tag.getListOrEmpty("best").stream().map(t -> (CompoundTag) t).toList();
				bestFound = tag.getIntOr("found", 0);
				bestSince = Util.getMillis();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void clear() {
		WAITS.clear();
		FRIENDS.clear();
		LASERS.clear();
		own = null;
		note = null;
		best = List.of();
		fresh = null;
	}

	// ------------------------------------------------------------------ screen

	static void draw(Draw d) {
		long now = Util.getMillis();
		winners(d, now);
		EventView.Live l = EventView.get(ID);
		if (l == null || !l.started() || l.data().contains("menu")) {
			if (l == null) WAITS.clear();
			return;
		}
		float go = (now - goSince) / 1800F;
		if (go < 1) d.at(d.width() / 2F, d.height() * 0.36F, EventView.calm() ? 1.6F : 2 * Style.easeBack(Math.min(1, go * 6)), () -> d.centeredShadowed(word("go"), 0, -4, 1, Style.alpha(0xFFE9A8FF, Math.max(0.05F, Math.min(1, (1 - go) * 4)))));
		book(d, l, now);
		if (own != null && now - own.since < SHOW) cast(d, now);
		else if (note != null && now - noteSince < NOTE) note(d, now);
		FRIENDS.removeIf(c -> now - c.since > FRIEND);
		float y = d.height() * 0.2F + 24;
		for (Cast c : FRIENDS) {
			float fade = Math.min(1, (FRIEND - now + c.since) / 300F);
			Component text = Component.literal(c.name).append(": ").append(name(c.spell));
			if (c.into != null) text = text.copy().append(" (").append(name(c.into)).append(")");
			float w = d.font.width(text) * 0.85F;
			d.face(c.who, d.width() / 2F - w / 2 - 7, y - 1, 9);
			d.shadowed(text, d.width() / 2F - w / 2 + 6, y, 0.85F, Style.alpha(c.spell.color, Math.max(0.05F, fade)));
			y += 12;
		}
	}

	/** The word jumps out at the player, in the colour of the spell. */
	private static void cast(Draw d, long now) {
		long age = now - own.since;
		boolean calm = EventView.calm();
		float in = calm ? 1 : Style.easeBack(Math.min(1, age / 200F)), fade = Math.clamp((SHOW - age) / 350F, 0.04F, 1);
		Spell shown = own.into == null ? own.spell : own.into;
		Component text = Component.empty().append(name(shown)).append("!");
		d.at(d.width() / 2F, d.height() * 0.2F - (calm ? 0 : (1 - fade) * 10), in, () -> {
			// It may not run into the book.
			float room = d.width() < 300 ? d.width() * 0.8F : Math.max(d.width() * 0.3F, d.width() - 2 * (ROW * CELL + 20) - 24);
			float size = Math.min(2.2F, Math.min(room, d.width() * 0.5F) / d.font.width(text)), w = d.font.width(text) * size;
			if (fade > 0.3F) d.item(shown.icon, -w / 2 - 6, 0, 22);
			d.shadowed(text, -w / 2 + 9, -4.5F * size + 1, size, Style.alpha(shown.color, fade));
			if (own.into != null) d.centeredShadowed(name(own.spell), 0, -24, 0.9F, Style.alpha(Spell.MAGIC.color, fade));
			if (own.first) d.centeredShadowed(word("found"), 0, 13, 0.9F, Style.alpha(Style.GOLD, fade));
		});
	}

	private static void note(Draw d, long now) {
		float fade = Math.clamp((NOTE - now + noteSince) / 300F, 0.05F, 1);
		Component text = Component.empty().append(name(noteSpell)).append(" ").append(note);
		float shake = EventView.calm() ? 0 : Mth.sin((now - noteSince) / 20F) * Math.max(0, 3 - (now - noteSince) / 70F);
		d.centeredShadowed(text, d.width() / 2F + shake, d.height() * 0.2F - 4, 1.1F, Style.alpha(noteColor, fade));
	}

	/** At the right edge: everything found so far, and something that could be next. */
	private static void book(Draw d, EventView.Live l, long now) {
		int[] found = l.data().getIntArray("found").orElse(new int[0]);
		int rows = (found.length + ROW - 1) / ROW;
		float w = ROW * CELL + 8, h = 15 + rows * CELL + (rows > 0 ? 4 : 0), x = d.width() - w - 5, size = Math.min(1, (d.height() - 130F) / Math.max(1, h + 24));
		// Whoever plays with huge letters still wants to see something of the world.
		if (d.width() < 300) return;
		d.at(d.width() - 5, 34, size, () -> {
			float left = -w;
			d.plate(left, 0, w, h, 0xFFE070FF, 1);
			d.item("enchanted_book", left + 10, 7.5F, 11);
			d.fitted(word("book"), left + 18, 4, 0.85F, w - 52, Style.WARM);
			d.right(Component.literal(found.length + "/" + Spell.values().length), -5, 4, 0.85F, Style.GOLD);
			float time = EventView.now();
			for (int i = 0; i < found.length; i++) {
				Spell s = Spell.of(found[i]);
				if (s == null) continue;
				float cx = left + 4 + i % ROW * CELL + CELL / 2F, cy = 15 + i / ROW * CELL + CELL / 2F;
				if (s == fresh && now - freshSince < 1500) d.rect(cx - 6, cy - 6, 12, 12, Style.alpha(s.color, 0.7F * (1 - (now - freshSince) / 1500F)));
				d.item(s.icon, cx, cy, 11);
				Wait wait = WAITS.get(s);
				float rest = wait == null ? 0 : 1 - (time - wait.from) / wait.ticks;
				if (rest > 0 && rest <= 1) d.rect(cx - 6, cy + 6 - 12 * rest, 12, 12 * rest, 0xB0101014);
			}
			hint(d, found, left, h + 4, w, now);
		});
	}

	private static void hint(Draw d, int[] found, float x, float y, float w, long now) {
		Set<Integer> known = new java.util.HashSet<>(Arrays.stream(found).boxed().toList());
		List<Spell> rest = Arrays.stream(Spell.values()).filter(s -> !known.contains(s.ordinal())).toList();
		if (rest.isEmpty() || VoiceView.muted()) return;
		// Everybody gets other hints, and the same one for a while, also when something else has been found meanwhile.
		long turn = now / HINT;
		Spell spell = rest.stream().min(java.util.Comparator.comparingInt(s -> Math.floorMod((int) (s.ordinal() * 37 + turn * 23 + Minecraft.getInstance().player.getId() * 11L), 97))).orElseThrow();
		String language = Minecraft.getInstance().getLanguageManager().getSelected().startsWith("de") ? "de" : "en";
		d.plate(x, y, w, 13, 1);
		String say = spell.words(language).getFirst();
		d.fittedCentered(word("hint", Character.toUpperCase(say.charAt(0)) + say.substring(1)), x + w / 2, y + 3.5F, 0.8F, w - 8, Style.MUTED);
	}

	private static void winners(Draw d, long now) {
		float age = (now - bestSince) / (float) BEST;
		if (best.isEmpty() || age >= 1) return;
		float in = EventView.calm() ? 1 : Math.min(Style.easeBack((now - bestSince) / 320F), Style.easeOut((BEST - now + bestSince) / 250F)), h = 36 + best.size() * 15;
		if (in <= 0.02F) return;
		d.at(d.width() / 2F, d.height() * 0.3F, in, () -> {
			d.plate(-90, -h / 2, 180, h, 0xFFE070FF, 1);
			d.fittedCentered(word("best"), 0, -h / 2 + 7, 1, 166, Style.GOLD);
			for (int i = 0; i < best.size(); i++) {
				float y = -h / 2 + 20 + i * 15;
				d.face(best.get(i).getStringOr("id", ""), -81, y, 12);
				d.fitted(Component.literal(best.get(i).getStringOr("name", "")), -64, y + 2.5F, 0.95F, 90, Style.WARM);
				d.right(Component.literal(String.valueOf(best.get(i).getIntOr("count", 0))), 81, y + 2.5F, 0.95F, 0xFFE9A8FF);
			}
			d.fittedCentered(word("total", bestFound, Spell.values().length), 0, h / 2 - 12, 0.85F, 166, Style.MUTED);
		});
	}

	// ------------------------------------------------------------------ light

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		LASERS.values().removeIf(l -> now > l.until);
		if (LASERS.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, RenderTypes.eyes(BEAM), (p, buffer) -> LASERS.forEach((id, l) -> {
			Entity by = client.level.getEntity(id);
			if (by == null) return;
			Vec3 eye = by.getEyePosition(partial), look = by.getViewVector(partial), up = by.getUpVector(partial), side = look.cross(up).normalize();
			Vec3 end = client.level.clip(new ClipContext(eye, eye.add(look.scale(40)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by)).getLocation();
			boolean mine = by == client.player && client.options.getCameraType().isFirstPerson();
			float on = Math.min(1, (now - l.since) / 3) * Math.clamp((l.until - now) / 4, 0, 1), beat = EventView.calm() ? 1 : 1 + 0.2F * Mth.sin(now * 2.3F);
			float wide = on * beat * (mine ? 0.5F : 1);
			for (int s = -1; s <= 1; s += 2) {
				Vec3 from = eye.add(side.scale(s * 0.13)).add(look.scale(mine ? 1.1 : 0.28)).subtract(up.scale(mine ? 0.3 : 0));
				// Thin and almost white inside, red around it.
				beam(p, buffer, from, end, side, up, 0.03F * wide, now, 0xFFFFB0A0);
				beam(p, buffer, from, end, side, up, 0.055F * wide, now, 0xFFFF2018);
				beam(p, buffer, from, end, side, up, 0.085F * wide, -now, 0xFFA01008);
			}
		}));
		pose.popPose();
	}

	/** A square beam with the picture of the one over a beacon, which runs along it. */
	private static void beam(PoseStack.Pose p, VertexConsumer buffer, Vec3 from, Vec3 to, Vec3 side, Vec3 up, float wide, float now, int color) {
		float far = (float) from.distanceTo(to), run = -now * 0.35F;
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 2 * i + Math.PI / 4, b = a + Math.PI / 2;
			Vec3 one = side.scale(Math.cos(a) * wide * 1.41).add(up.scale(Math.sin(a) * wide * 1.41)), two = side.scale(Math.cos(b) * wide * 1.41).add(up.scale(Math.sin(b) * wide * 1.41));
			Vec3 normal = one.add(two).normalize();
			corner(p, buffer, from.add(one), 0, run, color, normal);
			corner(p, buffer, from.add(two), 1, run, color, normal);
			corner(p, buffer, to.add(two), 1, run + far, color, normal);
			corner(p, buffer, to.add(one), 0, run + far, color, normal);
		}
	}

	private static void corner(PoseStack.Pose p, VertexConsumer buffer, Vec3 at, float u, float v, int color, Vec3 normal) {
		buffer.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, (float) normal.x, (float) normal.y, (float) normal.z);
	}
}
