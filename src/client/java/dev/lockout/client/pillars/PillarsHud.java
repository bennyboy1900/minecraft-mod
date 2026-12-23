package dev.lockout.client.pillars;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.pillars.ItemPool;
import dev.lockout.pillars.Skills;
import dev.lockout.pillars.Toy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** The small signs around the edge of a Lucky Pillars round. The middle stays free, except for the moment of a special item. */
public final class PillarsHud {
	public static final int EVENT = 0xFFFF9A3D, QUEST = 0xFF6FE0FF;
	private static final int[] TIERS = {Style.WARM, 0xFF7BE07B, 0xFF5CC8FF, 0xFFE58BFF};
	private static final long FEED = 6500, TITLE = 5200;

	private record Death(Component text, ItemStack icon, String skill, int color, boolean mine, long since) {
	}

	private static final List<Death> DEATHS = new ArrayList<>();
	private static ItemStack got = ItemStack.EMPTY;
	private static int gotCount, gotTier;
	private static long gotSince;
	private static String title = "";
	private static long titleSince;
	private static int lastReady, lastSecond;
	private static long readySince, refusedSince;
	private static List<String> asked = List.of();
	private static List<ItemStack> reel = List.of();

	private PillarsHud() {
	}

	static void clear() {
		DEATHS.clear();
		got = ItemStack.EMPTY;
		title = "";
		lastReady = 0;
		asked = List.of();
	}

	private static CompoundTag data() {
		return ClientMatch.raw.getCompoundOrEmpty("pillars");
	}

	public static String map() {
		return data().getStringOr("map", "");
	}

	/** How much of the arena stands, or -1 when that is not the question. */
	public static float built() {
		return ClientMatch.is("pillars") && ClientMatch.state == GameState.WORLD_PREPARATION ? data().getFloatOr("built", 0) : -1;
	}

	static CompoundTag skill() {
		return data().getCompoundOrEmpty("skill");
	}

	static List<String> offer() {
		return skill().getListOrEmpty("offer").stream().map(t -> t.asString().orElse("")).toList();
	}

	private static boolean in() {
		return ClientMatch.team >= 0 && !data().getBooleanOr("out", false);
	}

	// ------------------------------------------------------------------ what the server tells

	static void accept(CompoundTag tag) {
		switch (tag.getStringOr("what", "")) {
			case "item" -> {
				var level = Minecraft.getInstance().level;
				if (level == null) return;
				got = tag.read("item", ItemStack.CODEC, level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE)).orElse(ItemStack.EMPTY).copyWithCount(1);
				gotCount = tag.getIntOr("count", 1);
				gotTier = Math.clamp(tag.getIntOr("tier", 0), 0, 3);
				gotSince = Util.getMillis();
				if (gotTier == 0) UiSounds.play(SoundEvents.ITEM_PICKUP, 0.9F, 0.5F);
				else UiSounds.play(gotTier == 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value() : SoundEvents.PLAYER_LEVELUP, gotTier == 3 ? 1.25F : 1.1F + gotTier * 0.15F, 0.5F);
			}
			case "map" -> {
				title = tag.getStringOr("map", "");
				titleSince = Util.getMillis();
			}
			case "death" -> died(tag);
			default -> {
			}
		}
	}

	private static void died(CompoundTag tag) {
		String how = tag.getStringOr("how", "other");
		int team = tag.getIntOr("team", -1), by = tag.getIntOr("killerTeam", -1);
		MutableComponent victim = Component.literal(tag.getStringOr("victim", "?")).withColor(ClientMatch.teamColor(team));
		MutableComponent killer = Component.literal(tag.getStringOr("killer", "?")).withColor(tag.contains("killer") ? ClientMatch.teamColor(by) : Style.MUTED);
		boolean toy = Toy.ALL.stream().anyMatch(t -> t.id().equals(how));
		boolean skill = Skills.ALL.stream().anyMatch(s -> s.id().equals(how));
		String icon = toy ? "lockout:" + how : switch (how) {
			case "pushed" -> "wind_charge";
			case "killed" -> "iron_sword";
			case "fire" -> "blaze_powder";
			case "blast" -> "tnt";
			case "ice" -> "snowball";
			case "water" -> "water_bucket";
			case "ground" -> "bone";
			default -> "feather";
		};
		if (DEATHS.size() > 4) DEATHS.removeFirst();
		boolean mine = team == ClientMatch.team || tag.contains("killer") && by == ClientMatch.team;
		DEATHS.add(new Death(Component.translatable("lockout.pillars.death." + how, victim, killer), Panel.stack(icon), skill ? how : "", ClientMatch.teamColor(tag.contains("killer") ? by : team), mine, Util.getMillis()));
	}

	/** @param board the key that opens things, instead of the one of the ability */
	public static void press(boolean board) {
		if (!offer().isEmpty()) {
			Minecraft.getInstance().gui.setScreen(new SkillScreen());
			return;
		}
		if (board || !ClientMatch.state.isPlaying() || skill().getStringOr("id", "").isEmpty()) return;
		if (skill().getIntOr("ready", 0) > ClientMatch.running) {
			refusedSince = Util.getMillis();
			UiSounds.play(SoundEvents.DISPENSER_FAIL, 1.2F, 0.35F);
			return;
		}
		ClientMatch.send("skill", 0);
	}

	static void tick() {
		if (!ClientMatch.is("pillars")) return;
		List<String> offer = offer();
		if (!offer.isEmpty() && !offer.equals(asked) && Minecraft.getInstance().gui.screen() == null && PillarsView.here()) {
			asked = offer;
			Minecraft.getInstance().gui.setScreen(new SkillScreen());
		}
		int ready = skill().getIntOr("ready", 0);
		if (ready != lastReady) lastReady = ready;
		if (ready > 0 && ready == ClientMatch.running) {
			readySince = Util.getMillis();
			if (in()) UiSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.5F);
		}
		int left = data().getIntOr("next", 0) - ClientMatch.running;
		int second = (left + 19) / 20;
		if (second != lastSecond && second > 0 && second <= 3 && in() && ClientMatch.state.isPlaying() && data().getIntOr("interval", 100) > 80) UiSounds.play(SoundEvents.HUD_BUBBLE_POP, 0.9F + (3 - second) * 0.15F, 0.35F);
		lastSecond = second;
	}

	// ------------------------------------------------------------------ drawing

	public static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying() && ClientMatch.state != GameState.COUNTDOWN && ClientMatch.state != GameState.FINISHED) return;
		if (!PillarsView.here()) return;
		Draw d = new Draw(g);
		title(d);
		players(d);
		if (!ClientMatch.state.isPlaying()) {
			if (in()) skillTile(d);
			return;
		}
		clock(d);
		float y = quest(d, event(d, 5));
		feed(d, y);
		if (in()) {
			skillTile(d);
			won(d);
			back(d);
		} else if (ClientMatch.team >= 0) {
			d.centeredShadowed(Component.translatable("lockout.pillars.watching"), d.width() / 2F, d.height() - 60, 1, Style.MUTED);
		}
	}

	/** Next item as a little slot machine: the closer it comes, the faster the pictures change. */
	private static void clock(Draw d) {
		float x = d.width() / 2F;
		int next = data().getIntOr("next", 0), interval = Math.max(1, data().getIntOr("interval", 100));
		float left = Math.max(0, next - ClientMatch.running);
		float done = 1 - Math.min(1, left / interval);
		boolean soon = left <= 60;
		d.rect(x - 32, 4, 64, 22, Style.PANEL);
		d.rect(x - 32, 24.5F, 64 * done, 1.5F, soon ? Style.GOLD : 0xFFB98A2E);
		if (in()) {
			if (reel.isEmpty()) reel = ItemPool.all().stream().filter(e -> e.worth() > 0).map(e -> new ItemStack(e.item())).toList();
			long pace = soon ? 90 + (long) left * 4 : 900;
			float jump = ClientOptions.get().reducedMotion ? 0 : soon ? Math.abs(Mth.sin(left / 3F)) * 1.6F : 0;
			if (!reel.isEmpty()) d.item(reel.get((int) (Util.getMillis() / pace * 7919 % reel.size())), x - 20, 14 - jump, 14);
			d.fittedCentered(Component.literal(left >= 1200 ? Style.time((int) left) : Integer.toString((int) Math.ceil(left / 20))), x + 9, 9, 1.25F, 40, soon ? Style.GOLD : Style.WARM);
		} else {
			d.fittedCentered(Component.translatable("lockout.pillars.left", data().getListOrEmpty("players").stream().filter(t -> !((CompoundTag) t).getBooleanOr("out", false)).count()), x, 11, 0.9F, 58, Style.WARM);
		}
		if (ClientMatch.timer < 0) return;
		boolean sudden = data().contains("sudden");
		Component time = sudden ? Component.translatable("lockout.pillars.sudden") : Component.literal(Style.time(ClientMatch.timer));
		float beat = sudden ? 0.65F + 0.35F * Mth.sin(Util.getMillis() / 180F) : 1;
		d.centeredShadowed(time, x, 29, 0.8F, sudden ? Style.mix(Style.MUTED, Style.BAD, beat) : ClientMatch.timer <= 1200 ? Style.GOLD : Style.MUTED);
	}

	private static void players(Draw d) {
		var list = data().getListOrEmpty("players").stream().map(t -> (CompoundTag) t)
				.sorted((a, b) -> Boolean.compare(a.getBooleanOr("out", false), b.getBooleanOr("out", false))).toList();
		float w = 88, x = d.width() - w - 5, y = 5;
		boolean small = list.size() > 8;
		float high = small ? 11 : 14;
		for (CompoundTag p : list) {
			if (y > d.height() * 0.6F) break;
			boolean out = p.getBooleanOr("out", false), me = p.getBooleanOr("me", false);
			d.rect(x, y, w, high - 1, me ? 0xF02B2E37 : Style.alpha(Style.PANEL, out ? 0.55F : 0.9F));
			d.rect(x, y, 2.5F, high - 1, out ? Style.LINE : ClientMatch.teamColor(p.getIntOr("team", -1)));
			float ty = y + high / 2 - 4;
			d.fitted(Component.literal(p.getStringOr("name", "?")), x + 6, ty, 0.85F, 46, out ? Style.MUTED : Style.WARM);
			if (out) d.rect(x + 6, y + high / 2 - 0.5F, Math.min(46, d.font.width(p.getStringOr("name", "?")) * 0.85F), 1, Style.MUTED);
			int lives = p.getIntOr("lives", 1);
			for (int i = 0; !out && lives > 1 && i < Math.min(5, lives); i++) d.rect(x + 56 + i * 3.4F, y + high / 2 - 1.5F, 2.4F, 2.4F, Style.BAD);
			int kills = p.getIntOr("kills", 0);
			if (kills > 0) {
				d.item("iron_sword", x + w - 15, y + high / 2 - 0.5F, 8);
				d.right(Component.literal(Integer.toString(kills)), x + w - 3, ty, 0.85F, Style.GOLD);
			}
			y += high;
		}
		int dummies = data().getIntOr("dummies", 0);
		if (dummies > 0) d.right(Component.translatable("lockout.pillars.dummies", dummies), x + w, y + 2, 0.75F, Style.MUTED);
	}

	private static float event(Draw d, float y) {
		CompoundTag event = data().getCompoundOrEmpty("event");
		String id = event.getStringOr("id", "");
		if (id.isEmpty()) return y;
		int start = event.getIntOr("start", 0), until = event.getIntOr("until", 0);
		boolean coming = start > ClientMatch.running;
		float part = coming ? 1 : 1 - (ClientMatch.running - start) / (float) Math.max(1, until - start);
		float blink = coming ? 0.5F + 0.5F * Mth.sin(Util.getMillis() / 110F) : 1;
		return card(d, y, event.getStringOr("icon", "clock"), Component.translatable("lockout.pillars.event." + id), Component.translatable("lockout.pillars.event." + id + ".desc"),
				Style.mix(Style.LINE, EVENT, blink), part, 0, coming ? Component.literal(Integer.toString((start - ClientMatch.running + 19) / 20)) : null);
	}

	private static float quest(Draw d, float y) {
		CompoundTag quest = data().getCompoundOrEmpty("quest");
		String id = quest.getStringOr("id", "");
		if (id.isEmpty()) return y;
		String icon = questIcon(id);
		String wanted = quest.getStringOr("wanted", "");
		Component text = Component.translatable("lockout.pillars.quest." + id + ".desc", wanted.isEmpty() ? Component.empty() : Component.translatable("lockout.setting.plk_" + wanted));
		int left = Math.max(0, quest.getIntOr("until", 0) - ClientMatch.running);
		float bottom = card(d, y, icon, Component.translatable("lockout.pillars.quest." + id), text, QUEST, quest.getFloatOr("done", 0), quest.getIntOr("steps", 0),
				Component.literal(Style.time(left)));
		String leader = quest.getStringOr("leader", "");
		if (!leader.isEmpty()) {
			d.shadowed(Component.translatable("lockout.pillars.leads", leader), 8, bottom - 2, 0.75F, Style.MUTED);
			bottom += 9;
		}
		return bottom;
	}

	public static String questIcon(String id) {
		return switch (id) {
		case "hold" -> "beacon";
		case "switches" -> "lockout:quest_switch";
		case "deliver" -> "lockout:quest_altar";
		case "targets" -> "lockout:quest_target";
		case "chest" -> "lockout:sealed_chest";
		case "cells" -> "lockout:energy_cell";
		case "lamps" -> "lockout:quest_lamp";
		default -> "lockout:sky_crown";
	};
	}

	public static int color(Toy.Tier tier) {
		return TIERS[tier.ordinal() + 1];
	}

	private static float card(Draw d, float y, String icon, Component name, Component text, int color, float part, int steps, Component corner) {
		float w = 128;
		int lines = Math.min(3, d.font.split(text, (int) ((w - 30) / 0.72F)).size());
		float h = 17 + lines * 7.4F;
		d.rect(5, y, w, h, Style.PANEL);
		d.rect(5, y, 2, h, color);
		d.item(icon, 18, y + 12, 15);
		d.fitted(name, 30, y + 4, 0.9F, w - (corner == null ? 30 : 52), color);
		if (corner != null) d.right(corner, 5 + w - 4, y + 4.4F, 0.75F, Style.MUTED);
		d.wrapped(text, 30, y + 14, 0.72F, w - 30, Style.WARM, false);
		if (steps > 1) {
			float sw = (w - 2) / steps;
			for (int i = 0; i < steps; i++) d.rect(7 + i * sw, y + h, sw - 1, 2.4F, part * steps > i + 0.01F ? color : 0xFF1B1D22);
		} else {
			d.bar(7, y + h, w - 2, 2.4F, part, color);
		}
		return y + h + 7;
	}

	private static void feed(Draw d, float top) {
		long now = Util.getMillis();
		DEATHS.removeIf(e -> now - e.since > FEED);
		float y = top + 2;
		for (Death e : DEATHS) {
			long age = now - e.since;
			float in = Math.min(Style.easeOut(age / 260F), Math.clamp((FEED - age) / 400F, 0, 1));
			float text = Math.min(Math.min(190, d.width() / 2F - 66), d.font.width(e.text) * 0.78F);
			float w = text + 24, x = 5 - (1 - in) * (w + 8);
			d.rect(x, y, w, 14, e.mine ? 0xF02B2E37 : Style.PANEL);
			d.rect(x, y, 2, 14, e.color);
			if (e.skill.isEmpty()) d.item(e.icon, x + 11, y + 7, 11);
			else icon(d, e.skill, x + 11, y + 7, 11, -1);
			d.fitted(e.text, x + 20, y + 4, 0.78F, text + 1, Style.WARM);
			y += 15.5F * in;
		}
	}

	public static void icon(Draw d, String skill, float x, float y, float size, int color) {
		if (Skills.ALL.stream().noneMatch(s -> s.id().equals(skill))) return;
		d.at(x, y, size / 32, () -> d.g.blit(GuiPipeline.TEXTURED, Skills.icon(skill), -16, -16, 0, 0, 32, 32, 32, 32, color));
	}

	/** Next to the hotbar: picture, key and the shadow that runs off while it recharges. */
	private static void skillTile(Draw d) {
		CompoundTag s = skill();
		if (s.isEmpty()) return;
		String id = s.getStringOr("id", "");
		float size = 24, x = d.width() / 2F - 91 - size - 12, y = d.height() - size - 2;
		if (Minecraft.getInstance().player != null && !Minecraft.getInstance().player.getOffhandItem().isEmpty()) x -= 26;
		if (id.isEmpty()) {
			if (offer().isEmpty()) return;
			float glow = 0.5F + 0.5F * Mth.sin(Util.getMillis() / 240F);
			d.rect(x, y, size, size, Style.PANEL);
			d.frame(x, y, size, size, Style.mix(Style.LINE, Style.GOLD, glow));
			d.centered(Component.literal("?"), x + size / 2, y + 5, 1.8F, Style.GOLD);
			d.right(Component.translatable("lockout.pillars.pick_key", Keys.SKILL.getTranslatedKeyMessage()), x - 4, y + 8, 0.8F, Style.GOLD);
			return;
		}
		int left = Math.max(0, s.getIntOr("ready", 0) - ClientMatch.running);
		float rest = Math.min(1, left / (float) Math.max(1, s.getIntOr("rest", 1)));
		long now = Util.getMillis();
		float flash = Math.max(0, 1 - (now - readySince) / 500F);
		float no = Math.max(0, 1 - (now - refusedSince) / 300F);
		float dx = ClientOptions.get().reducedMotion ? 0 : Mth.sin(now / 18F) * 2 * no;
		d.rect(x + dx, y, size, size, Style.PANEL);
		icon(d, id, x + dx + size / 2, y + size / 2, 20 + 5 * flash, left > 0 ? 0xFF6D7078 : -1);
		if (left > 0) {
			d.rect(x + dx, y, size, size * rest, 0x90101114);
			d.rect(x + dx, y + size * rest, size, 1, Style.GOLD);
			d.centeredShadowed(Component.literal(Integer.toString((left + 19) / 20)), x + dx + size / 2, y + 7, 1.2F, Style.WARM);
		}
		d.frame(x + dx, y, size, size, left > 0 ? Style.mix(Style.LINE, Style.BAD, no) : Style.mix(Style.GOLD, 0xFFFFFFFF, flash));
		if (flash > 0) d.frame(x - 3 * (1 - flash) - 1, y - 3 * (1 - flash) - 1, size + 6 * (1 - flash) + 2, size + 6 * (1 - flash) + 2, Style.alpha(Style.GOLD, flash));
		Component key = Keys.SKILL.getTranslatedKeyMessage();
		float kw = Math.min(30, d.font.width(key) * 0.75F) + 5;
		d.rect(x + size / 2 - kw / 2, y - 6, kw, 9, 0xFF2B2E37);
		d.fittedCentered(key, x + size / 2, y - 4.4F, 0.75F, 30, left > 0 ? Style.MUTED : Style.GOLD);
		if (s.contains("rotation")) d.fittedCentered(Component.literal(Style.time(Math.max(0, s.getIntOr("rotation", 0) - ClientMatch.running))), x + size / 2, y - 14, 0.7F, 40, Style.MUTED);
	}

	/** Vanilla items hop into the hotbar. Own items get their moment: light, model, name and what they do. */
	private static void won(Draw d) {
		if (got.isEmpty()) return;
		long age = Util.getMillis() - gotSince;
		int color = TIERS[gotTier];
		float x = d.width() / 2F;
		MutableComponent name = got.getHoverName().copy();
		if (gotCount > 1) name = Component.literal(gotCount + "× ").append(name);
		if (gotTier == 0) {
			if (age > 1300) return;
			float t = age / 1300F, rise = Style.easeOut(Math.min(1, age / 300F)), out = Math.clamp((1300 - age) / 300F, 0, 1);
			float y = d.height() - 66 - 8 * rise + 26 * (1 - out);
			d.item(got, x, y, 20 * Style.easeBack(Math.min(1, age / 220F)) * (0.6F + 0.4F * out));
			d.centeredShadowed(name, x, y + 11, 0.8F, Style.alpha(color, Math.min(rise, out)));
			return;
		}
		long total = 1700 + gotTier * 450L;
		if (age > total) return;
		float in = Style.easeOut(age / 260F), out = Math.clamp((total - age) / 260F, 0, 1), light = Math.min(in, out);
		float y = d.height() * 0.62F;
		if (!ClientOptions.get().reducedMotion) {
			int rays = 8 + gotTier * 2;
			for (int i = 0; i < rays; i++) {
				float angle = (float) (Math.PI * 2 * i / rays + age / 1400F);
				d.g.pose().pushMatrix();
				d.g.pose().translate(x, y);
				d.g.pose().rotate(angle);
				d.g.fillGradient(-2 - gotTier, 8, 2 + gotTier, (int) (18 + (16 + gotTier * 7) * in), Style.alpha(color, 0.5F * light), Style.alpha(color, 0));
				d.g.pose().popMatrix();
			}
		}
		float pop = age < 130 ? age / 130F * 1.35F : 1.35F - 0.35F * Style.easeOut((age - 130) / 240F);
		ItemStack shown = got;
		d.at(x, y, 1, () -> {
			d.g.pose().rotate(ClientOptions.get().reducedMotion ? 0 : 0.10F * Mth.sin(age / 260F));
			d.item(shown, 0, 0, (28 + gotTier * 3) * pop * out);
		});
		float half = 78 * in;
		d.g.fillGradient((int) (x - half), (int) y + 22, (int) (x + half), (int) y + 46, Style.alpha(0xD0101114, light), Style.alpha(0xD0101114, light));
		d.rect(x - half, y + 22, half * 2, 1.2F, Style.alpha(color, light));
		if (in > 0.6F) {
			d.fittedCentered(name, x, y + 26, 1.1F, half * 2 - 8, Style.alpha(color, light));
			Toy toy = Toy.of(got);
			Component hint = toy == null ? Component.empty() : Component.translatable("item.lockout." + toy.id() + ".hint");
			d.fittedCentered(hint, x, y + 37, 0.75F, half * 2 - 8, Style.alpha(Style.WARM, light));
		}
	}

	private static void back(Draw d) {
		int left = data().getIntOr("back", -1) - ClientMatch.running;
		if (left <= 0) return;
		int second = (left + 19) / 20;
		float phase = 1 - (left % 20 == 0 ? 20 : left % 20) / 20F;
		d.centeredShadowed(Component.translatable("lockout.pillars.back", data().getIntOr("lives", 1)), d.width() / 2F, d.height() * 0.4F - 20, 1, Style.WARM);
		float size = 3.4F * (1.2F - 0.2F * Style.easeOut(phase * 3));
		d.centeredShadowed(Component.literal(Integer.toString(second)), d.width() / 2F, d.height() * 0.4F, size, Style.GOLD);
	}

	/** Name of the place while everybody looks around for the first time. */
	private static void title(Draw d) {
		long age = Util.getMillis() - titleSince;
		if (title.isEmpty() || age > TITLE) return;
		float in = Style.easeOut(Math.clamp((age - 300) / 700F, 0, 1)), out = Math.clamp((TITLE - age) / 500F, 0, 1);
		float light = Math.min(in, out);
		if (light <= 0) return;
		Component name = Component.translatable("lockout.option.pl_map." + title);
		float size = Math.min(2.6F, d.width() * 0.7F / d.font.width(name));
		float w = d.font.width(name) * size, x = 18, y = d.height() * 0.70F;
		d.rect(x - 6, y - 3, 2, 34 * in, Style.alpha(Style.GOLD, light));
		d.shadowed(name, x + 10 * (1 - in), y, size, Style.alpha(Style.GOLD, light));
		d.shadowed(Component.translatable("lockout.option.pl_map." + title + ".desc"), x + 18 * (1 - in), y + size * 9 + 2, 0.9F, Style.alpha(Style.WARM, light));
		d.rect(x, y + size * 9 - 1, w * in, 0.8F, Style.alpha(Style.GOLD, light * 0.6F));
	}
}
