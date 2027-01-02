package dev.lockout.client.hud;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.List;

/** Swap clock, lives, waiting choices and the moment of the swap itself. */
public final class SwapHud {
	private static final int PURPLE = 0xFFB45CFF;
	private static final int SHOW = 3200;
	private static final int ALARM = 200;
	private static long swapSince = -1;
	private static String swapFrom = "";
	private static int swapNumber;
	/** Match time at which a countdown runs out that somebody only made up. */
	private static int alarmEnd = -1;
	private static int alarmOver = -1;
	private static CompoundTag spy;
	private static int spyEnd;
	private static int lastSecond;

	private SwapHud() {
	}

	public static void clear() {
		swapSince = -1;
		alarmEnd = -1;
		alarmOver = -1;
		spyEnd = 0;
		lastSecond = 0;
	}

	public static CompoundTag swap() {
		return ClientMatch.raw.getCompoundOrEmpty("swap");
	}

	public static List<String> offer() {
		return swap().getListOrEmpty("offer").stream().map(t -> t.asString().orElse("")).filter(Lockout.data().rewards::containsKey).toList();
	}

	/** Out or never in: allowed to see what the others choose. */
	public static boolean watching() {
		return ClientMatch.team < 0 || swap().getBooleanOr("out", false);
	}

	public static void swapped(CompoundTag tag) {
		swapSince = Util.getMillis();
		swapFrom = tag.getStringOr("from", "");
		swapNumber = tag.getIntOr("number", 0);
		alarmEnd = -1;
	}

	public static void alarm() {
		alarmEnd = ClientMatch.running + ALARM;
	}

	public static void spy(CompoundTag tag) {
		spy = tag;
		spyEnd = ClientMatch.running + 200;
	}

	public static void death(CompoundTag tag) {
		Component victim = Component.literal(tag.getStringOr("victim", "?"));
		int lives = tag.getIntOr("lives", -1);
		Component below = lives < 0 ? Component.empty() : lives == 0 ? Component.translatable("lockout.swap.is_out") : Component.translatable("lockout.swap.lives_left", lives);
		if (tag.contains("builder")) {
			Announcements.banner(Component.translatable("lockout.swap.trapped", victim, tag.getStringOr("builder", "?")), below, ClientMatch.teamColor(tag.getIntOr("team", -1)));
			UiSounds.play(Sounds.SWAP_TRAP, 1, 0.9F);
		} else {
			Announcements.banner(Component.translatable("lockout.swap.died", victim), below, Style.BAD);
		}
	}

	/** Ticks left until the next swap as this player believes, or -1 when the clock is hidden. */
	private static int left() {
		if (alarmEnd > ClientMatch.running) return alarmEnd - ClientMatch.running;
		return swap().contains("next") ? Math.max(0, swap().getIntOr("next", 0) - ClientMatch.running) : -1;
	}

	public static void tick() {
		if (!ClientMatch.is("swap") || !ClientMatch.state.isPlaying()) return;
		if (alarmEnd >= 0 && alarmEnd <= ClientMatch.running) {
			alarmEnd = -1;
			alarmOver = ClientMatch.running + 50;
		}
		int left = left();
		int second = left < 0 ? 0 : (left + 19) / 20;
		if (second != lastSecond && second > 0 && second <= 10) UiSounds.play(second <= 3 ? Sounds.SWAP_WARN : Sounds.TICK, second <= 3 ? 1 + (3 - second) * 0.12F : 0.8F, second <= 3 ? 0.9F : 0.5F);
		lastSecond = second;
	}

	static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying() && ClientMatch.state != GameState.COUNTDOWN && ClientMatch.state != GameState.FINISHED) return;
		Draw d = new Draw(g);
		Room.right(d, 104, () -> players(d));
		if (!ClientMatch.state.isPlaying()) return;
		boolean in = ClientMatch.team >= 0 && !swap().getBooleanOr("out", false);
		tension(d, in);
		Room.middle(d, 112, () -> clock(d));
		if (in) {
			GameHud.abilities(d);
			offer(d);
		} else {
			if (ClientMatch.team >= 0) d.centeredShadowed(Component.translatable("lockout.swap.watching"), d.width() / 2F, d.height() - 72, 1, Style.MUTED);
			if (Minecraft.getInstance().gui.screen() == null) d.centeredShadowed(Component.translatable("lockout.swap.watch_key", Keys.BOARD.getTranslatedKeyMessage()), d.width() / 2F, d.height() - 60, 0.9F, Style.GOLD);
		}
		Room.middle(d, 150, () -> spy(d));
		moment(d);
	}

	private static void clock(Draw d) {
		int left = left();
		boolean soon = left >= 0 && left <= 200;
		float w = 112;
		float x = d.width() / 2F - w / 2;
		d.rect(x, 4, w, 20, Style.PANEL);
		d.item("ender_pearl", x + 11, 14, 13 + (soon ? 2 * Mth.sin(ClientMatch.running / 2F) : 0));
		boolean anchored = swap().getBooleanOr("anchored", false);
		d.fitted(Component.translatable(anchored ? "lockout.swap.sitting_out" : "lockout.swap.next"), x + 22, 10, 0.75F, w - 60, anchored ? PURPLE : Style.MUTED);
		Component time = left < 0 ? Component.literal("?:??") : Component.literal(Style.time(left));
		d.right(time, x + w - 6, 9, 1.2F, soon ? Style.BAD : Style.WARM);
		int interval = Math.max(1, swap().getIntOr("interval", 6000));
		if (left >= 0) d.bar(x, 24, w, 2, Math.min(1, left / (float) interval), soon ? Style.BAD : PURPLE);
		if (ClientMatch.timer >= 0 && ClientMatch.state.isPlaying()) {
			boolean last = ClientMatch.timer <= 1200;
			d.rect(x, 26, w, 10, Style.PANEL);
			d.fittedCentered(Component.translatable("lockout.swap.round_left", Style.time(ClientMatch.timer)), d.width() / 2F, 28, 0.75F, w - 6, last ? Style.GOLD : Style.MUTED);
		}
	}

	/** Everybody with lives and successful traps. */
	private static void players(Draw d) {
		float y = 5;
		float w = 104;
		float x = d.width() - w - 5;
		List<CompoundTag> list = swap().getListOrEmpty("players").stream().map(t -> (CompoundTag) t)
				.sorted((a, b) -> Boolean.compare(a.getBooleanOr("out", false), b.getBooleanOr("out", false))).toList();
		for (CompoundTag player : list) {
			boolean out = player.getBooleanOr("out", false);
			boolean me = player.getBooleanOr("me", false);
			int lives = player.getIntOr("lives", -1);
			d.rect(x, y, w, 15, me ? 0xF02B2E37 : Style.PANEL);
			d.rect(x, y, 3, 15, out ? Style.LINE : ClientMatch.teamColor(player.getIntOr("team", -1)));
			d.fitted(Component.literal(player.getStringOr("name", "?")), x + 7, y + 4, 0.9F, 46, out ? Style.MUTED : Style.WARM);
			if (out) {
				d.item("skeleton_skull", x + 62, y + 7.5F, 10);
			} else if (lives > 0) {
				d.item("totem_of_undying", x + 60, y + 7.5F, 10);
				d.text(Component.literal(Integer.toString(lives)), x + 67, y + 4, 0.9F, lives == 1 ? Style.BAD : Style.WARM);
			}
			d.item("tnt", x + w - 20, y + 7.5F, 10);
			d.right(Component.literal(Integer.toString(player.getIntOr("traps", 0))), x + w - 5, y + 4, 0.9F, player.getIntOr("traps", 0) > 0 ? Style.GOLD : Style.MUTED);
			y += 16;
		}
	}

	/** Three cards wait until there is a quiet second. */
	private static void offer(Draw d) {
		List<String> offer = offer();
		if (offer.isEmpty() || Minecraft.getInstance().gui.screen() != null) return;
		float w = 104;
		float x = d.width() - w - 5;
		float y = d.height() - 66;
		float glow = 0.5F + 0.5F * Mth.sin(Util.getMillis() / 240F);
		d.rect(x, y, w, 44, Style.PANEL);
		d.frame(x, y, w, 44, Style.mix(Style.LINE, PURPLE, glow));
		d.fittedCentered(Component.translatable("lockout.swap.choose_key", Keys.BOARD.getTranslatedKeyMessage()), x + w / 2, y + 5, 0.85F, w - 8, Style.GOLD);
		for (int i = 0; i < offer.size(); i++) {
			var def = Lockout.data().rewards.get(offer.get(i));
			float cx = x + w / 2 + (i - (offer.size() - 1) / 2F) * 30;
			d.rect(cx - 12, y + 16, 24, 23, Style.CARD);
			d.rect(cx - 12, y + 38, 24, 1.5F, Texts.rarityColor(def.rarity()));
			d.item(def.icon(), cx, y + 27, 15 + glow * 2);
		}
	}

	private static void spy(Draw d) {
		int left = spyEnd - ClientMatch.running;
		if (spy == null || left <= 0) return;
		float w = 150;
		float x = d.width() / 2F - w / 2;
		float y = 40;
		d.rect(x, y, w, 40, Style.PANEL);
		d.rect(x, y, w, 1.5F, PURPLE);
		d.item("ender_eye", x + 15, y + 20, 20);
		d.fitted(Component.literal(spy.getStringOr("name", "?")), x + 32, y + 6, 1, 70, Style.GOLD);
		d.right(Component.translatable("lockout.swap.spy.health", Mth.ceil(spy.getFloatOr("health", 0) / 2)), x + w - 6, y + 6, 0.85F, Style.BAD);
		String biome = spy.getStringOr("biome", "");
		d.fitted(Component.translatable("lockout.swap.spy.where", Component.translatable("lockout.dimension." + spy.getStringOr("dimension", "overworld")),
				biome.isEmpty() ? Component.literal("?") : Component.translatable(biome)), x + 32, y + 18, 0.8F, w - 38, Style.WARM);
		d.fitted(Component.translatable("lockout.swap.spy.height", spy.getIntOr("y", 0), Component.translatable(spy.getStringOr("ground", "block.minecraft.air"))), x + 32, y + 28, 0.8F, w - 38, Style.MUTED);
		d.bar(x, y + 40, w, 1.5F, left / 200F, PURPLE);
	}

	/** The edges close in while the last seconds run down. */
	private static void tension(Draw d, boolean in) {
		int left = left();
		if (!in || left < 0 || left > 200 || swap().getBooleanOr("anchored", false)) return;
		float t = 1 - left / 200F;
		float beat = ClientOptions.get().reducedMotion ? 0.7F : 0.6F + 0.4F * (1 - left % 20 / 20F);
		int edge = Style.alpha(PURPLE, t * 0.5F * beat);
		int none = Style.alpha(PURPLE, 0);
		int size = (int) (d.height() * 0.22F);
		d.g.fillGradient(0, 0, d.width(), size, edge, none);
		d.g.fillGradient(0, d.height() - size, d.width(), d.height(), none, edge);
		int seconds = (left + 19) / 20;
		if (seconds <= 0) return;
		float phase = 1 - (left % 20 == 0 ? 20 : left % 20) / 20F;
		float big = seconds <= 3 ? 5 : 3;
		float size2 = big * (1.2F - 0.2F * Style.easeOut(phase * 3));
		d.centeredShadowed(Component.literal(Integer.toString(seconds)), d.width() / 2F, d.height() * 0.3F - 4 * size2, size2, Style.alpha(seconds <= 3 ? Style.BAD : PURPLE, 1 - Math.max(0, phase - 0.75F) * 2));
	}

	private static void moment(Draw d) {
		if (alarmOver > ClientMatch.running) {
			float t = (alarmOver - ClientMatch.running) / 50F;
			d.centeredShadowed(Component.translatable("lockout.swap.false_alarm"), d.width() / 2F, d.height() * 0.3F, 1.8F, Style.alpha(Style.GOLD, Math.min(1, t * 3)));
		}
		long age = Util.getMillis() - swapSince;
		if (swapSince < 0 || age > SHOW) return;
		boolean calm = ClientOptions.get().reducedMotion;
		// The old place is torn away to both sides.
		float open = Style.easeInOut(age / 420F);
		if (!calm && open < 1) {
			float half = d.width() / 2F * (1 - open);
			d.rect(0, 0, half, d.height(), 0xFF1B0B2A);
			d.rect(d.width() - half, 0, half, d.height(), 0xFF1B0B2A);
			d.rect(half - 2, 0, 3, d.height(), PURPLE);
			d.rect(d.width() - half - 1, 0, 3, d.height(), PURPLE);
		}
		float flash = 1 - age / 500F;
		if (flash > 0) d.rect(0, 0, d.width(), d.height(), Style.alpha(0xFFE9D0FF, flash * (calm ? 0.2F : 0.6F)));
		float in = Math.min(1, Style.easeOut((age - 150) / 300F)) * Math.min(1, (SHOW - age) / 400F);
		if (in <= 0) return;
		float y = d.height() * 0.24F;
		d.centeredShadowed(Component.translatable("lockout.swap.swapped", swapNumber), d.width() / 2F, y - 20, 0.9F, Style.alpha(PURPLE, Math.max(0.05F, in)));
		Component text = Component.translatable("lockout.swap.place_of", swapFrom);
		float size = Math.min(1.9F, (d.width() - 40F) / Math.max(1, d.font.width(text)));
		d.centeredShadowed(text, d.width() / 2F, y - 7, size, Style.alpha(Style.GOLD, Math.max(0.05F, in)));
	}
}
