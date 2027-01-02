package dev.lockout.client.hud;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.game.ObjectiveText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.List;

/** The current quest with its clock on top, points on the right. A new quest is shown big once and then moves up. */
public final class ForceHud {
	private static final int DONE = 1300;
	private static final int REVEAL = 1500;
	private static final int MOVE = 450;
	private static final float W = 196;
	private static final float H = 45;
	private static CompoundTag done;
	private static long doneSince = -1;
	private static long revealSince = -1;
	private static String revealed = "";
	private static int lastSecond;

	private ForceHud() {
	}

	public static void clear() {
		done = null;
		doneSince = -1;
		revealSince = -1;
		revealed = "";
	}

	public static CompoundTag data() {
		return ClientMatch.raw.getCompoundOrEmpty("force");
	}

	/** Null while the next quest is being chosen. */
	public static ObjectiveDef quest() {
		return Lockout.data().force.get(data().getStringOr("quest", ""));
	}

	public static int color(String kind) {
		return switch (kind) {
			case "item" -> 0xFFFFC83D;
			case "block" -> 0xFF8FCB6B;
			case "mob" -> 0xFFFF7A59;
			case "craft" -> 0xFFE0A06A;
			case "biome" -> 0xFF4FD0A5;
			case "structure" -> 0xFFB8A5FF;
			case "height" -> 0xFF6FC3FF;
			case "death" -> 0xFFE5484D;
			case "advancement" -> 0xFFF38BE0;
			default -> 0xFFE8E4DA;
		};
	}

	public static Component kind(ObjectiveDef quest) {
		return Component.translatable("lockout.force.kind." + quest.category());
	}

	public static void opened(CompoundTag tag) {
		String id = tag.getStringOr("id", "");
		revealed = id;
		// The point of the last quest gets its moment first.
		boolean waits = done != null && Util.getMillis() - doneSince < DONE;
		revealSince = waits ? doneSince + DONE : Util.getMillis();
		if (!waits) UiSounds.play(Sounds.FORCE_QUEST, 1, 0.9F);
	}

	public static void done(CompoundTag tag) {
		done = tag;
		doneSince = Util.getMillis();
		int team = tag.getIntOr("team", -1);
		if (team < 0) UiSounds.play(tag.getBooleanOr("skipped", false) ? Sounds.FORCE_SKIPPED : Sounds.PASSED, 1, 0.9F);
		else UiSounds.play(team == ClientMatch.team ? Sounds.FORCE_POINT : Sounds.FORCE_LOST, 1, 0.9F);
	}

	public static void decider() {
		Announcements.banner(Component.translatable("lockout.force.decider"), Component.translatable("lockout.force.decider.below"), Style.GOLD);
	}

	private static int left() {
		return Math.max(0, data().getIntOr("until", 0) - ClientMatch.running);
	}

	public static void tick() {
		if (!ClientMatch.is("force") || !ClientMatch.state.isPlaying() || quest() == null) return;
		int second = (left() + 19) / 20;
		if (second != lastSecond && second > 0 && second <= 10) UiSounds.play(Sounds.TICK, second <= 3 ? 1.2F : 0.9F, second <= 3 ? 0.8F : 0.45F);
		lastSecond = second;
	}

	static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying() && ClientMatch.state != GameState.COUNTDOWN && ClientMatch.state != GameState.FINISHED) return;
		if (Minecraft.getInstance().gui.screen() instanceof dev.lockout.client.ui.ForceScreen) return;
		Draw d = new Draw(g);
		Room.right(d, 97, () -> {
			GameHud.scores(d);
			past(d);
		});
		long now = Util.getMillis();
		// The point that ends the round has nothing after it to make room for.
		int shown = ClientMatch.state == GameState.FINISHED ? 3 * DONE : DONE;
		if (done != null && now - doneSince < shown) {
			Room.middle(d, W, () -> point(d, (now - doneSince) / (float) shown));
			return;
		}
		if (!ClientMatch.state.isPlaying()) return;
		if (done != null) {
			done = null;
			if (revealSince >= 0) UiSounds.play(Sounds.FORCE_QUEST, 1, 0.9F);
		}
		ObjectiveDef quest = quest();
		if (quest == null) return;
		float move = 1;
		float pop = 1;
		if (revealSince >= 0 && quest.id().equals(revealed)) {
			long age = now - revealSince;
			if (age > REVEAL + MOVE) revealSince = -1;
			else if (!ClientOptions.get().reducedMotion) {
				move = Style.easeInOut(Math.clamp((age - REVEAL) / (float) MOVE, 0, 1));
				pop = 0.6F + 0.4F * Style.easeBack(Math.min(1, age / 320F));
			}
		}
		float big = Math.min(1.5F, (d.width() - 220) / W);
		float size = Mth.lerp(move, Math.max(1, big) * pop, 1);
		float y = Mth.lerp(move, d.height() * 0.3F, 4 + H / 2 + Room.below(d, d.width() / 2F - W / 2, W));
		d.at(d.width() / 2F, y, size, () -> card(d, quest));
		if (move >= 1) Room.middle(d, W, () -> below(d, 4 + H + 2));
	}

	/** Drawn around its own middle, so that it can be scaled. */
	private static void card(Draw d, ObjectiveDef quest) {
		float x = -W / 2;
		float y = -H / 2;
		int color = color(quest.category());
		int left = left();
		boolean soon = left <= 200;
		d.rect(x, y, W, H, Style.PANEL);
		d.rect(x, y, W, 1.5F, color);
		d.g.fillGradient((int) x, (int) y + 2, (int) x + 38, (int) (y + H) - 3, Style.alpha(color, 0.34F), Style.alpha(color, 0.08F));
		d.item(quest.icon(), x + 19, y + 21, 25);
		d.fitted(kind(quest), x + 43, y + 5, 0.75F, 88, color);
		stars(d, x + W - 47, y + 5.5F, quest.difficulty(), color);
		d.fitted(ObjectiveText.title(quest), x + 43, y + 14, 1.05F, W - 48, Style.WARM);
		Component time = Component.literal(Style.time(left));
		d.right(time, x + W - 6, y + 26, 1.25F, soon && ClientMatch.running / 5 % 2 == 0 ? Style.BAD : soon ? 0xFFFF9A8F : Style.WARM);
		detail(d, quest, x + 43, y + 27, W - 94);
		int whole = Math.max(1, data().getIntOr("until", 0) - data().getIntOr("since", 0));
		d.bar(x, y + H - 3, W, 3, left / (float) whole, soon ? Style.BAD : color);
	}

	public static void stars(Draw d, float x, float y, int count, int color) {
		for (int i = 0; i < 5; i++) d.rect(x + i * 8.5F, y, 6, 4, i < count ? color : 0xFF3A3D45);
	}

	/** Progress, or what helps to find the way. */
	private static void detail(Draw d, ObjectiveDef quest, float x, float y, float w) {
		int progress = Math.min(quest.goal(), data().getIntOr("progress", 0));
		if (quest.goal() > 1 && !quest.category().equals("height")) {
			d.rect(x - 1, y + 1.5F, w - 32, 6, 0xFF3A3D45);
			d.bar(x, y + 2.5F, w - 34, 4, progress / (float) quest.goal(), Style.GOLD);
			d.fitted(Component.literal(progress + "/" + quest.goal()), x + w - 31, y + 1.5F, 0.8F, 32, Style.WARM);
			// Where the others are, as small marks on the same bar.
			CompoundTag others = data().getCompoundOrEmpty("others");
			for (String team : others.keySet()) {
				int id = Integer.parseInt(team);
				int value = others.getIntOr(team, 0);
				if (id != ClientMatch.team && value > 0) d.rect(x + (w - 34) * Math.min(1, value / (float) quest.goal()) - 1, y + 1, 2, 7, ClientMatch.teamColor(id));
			}
			return;
		}
		Component hint = hint(quest);
		if (hint != null) d.wrapped(hint, x, y, d.font.width(hint) * 0.7F > w ? 0.6F : 0.7F, w, Style.MUTED, false);
	}

	public static Component hint(ObjectiveDef quest) {
		Component detail = ObjectiveText.detail(quest);
		if (detail != null) return detail;
		var player = Minecraft.getInstance().player;
		if (quest.category().equals("height") && player != null) return Component.translatable("lockout.force.distance_now", player.getBlockY());
		CompoundTag data = data();
		if (!data.contains("distance")) return null;
		int far = Math.max(50, Math.round(data.getIntOr("distance", 0) / 50F) * 50);
		return Component.translatable(data.getBooleanOr("target", false) ? "lockout.force.target" : "lockout.force.nearby", far);
	}

	private static void below(Draw d, float y) {
		CompoundTag data = data();
		float x = d.width() / 2F - W / 2;
		if (data.getBooleanOr("decider", false)) {
			boolean watching = data.getBooleanOr("watching", false);
			d.centeredShadowed(Component.translatable(watching ? "lockout.force.watching" : "lockout.force.decider"), d.width() / 2F, y + 1, 0.85F, watching ? Style.MUTED : Style.GOLD);
			return;
		}
		boolean last = ClientMatch.timer <= 1200;
		Component round = Component.translatable("lockout.force.round_left", Style.time(Math.max(0, ClientMatch.timer)));
		float rw = d.font.width(round) * 0.8F + 10;
		d.rect(x, y, rw, 11, Style.PANEL);
		d.text(round, x + 5, y + 2.5F, 0.8F, last ? Style.GOLD : 0xFFC9CBD1);
		if (!data.getBooleanOr("skippable", false) || ClientMatch.team < 0) return;
		int votes = data.getIntOr("votes", 0);
		boolean voted = data.getBooleanOr("voted", false);
		Component skip = voted ? Component.translatable("lockout.force.skip_voted", votes, data.getIntOr("needed", 1))
				: Component.translatable("lockout.force.skip", Keys.ABILITY_2.getTranslatedKeyMessage(), votes, data.getIntOr("needed", 1));
		float sw = d.font.width(skip) * 0.7F + 10;
		d.rect(x + W - sw, y, sw, 11, Style.PANEL);
		d.text(skip, x + W - sw + 5, y + 3, 0.7F, voted || votes > 0 ? Style.GOLD : Style.MUTED);
	}

	/** Takes the place of the card for a moment: who was first, or that nobody was. */
	private static void point(Draw d, float t) {
		ObjectiveDef quest = Lockout.data().force.get(done.getStringOr("id", ""));
		if (quest == null) return;
		int team = done.getIntOr("team", -1);
		int color = team < 0 ? Style.LINE : ClientMatch.teamColor(team);
		float in = Style.easeOut(Math.min(1, t * 6));
		float out = Math.min(1, (1 - t) * 6);
		float x = d.width() / 2F - W / 2;
		d.rect(x, 4, W, H, Style.PANEL);
		d.rect(x, 4, W * in, H, Style.alpha(Style.mix(color, 0xFF000000, 0.35F), 0.35F + 0.6F * out));
		d.rect(x, 4 + H - 3, W * in, 3, color);
		d.item(quest.icon(), x + 21, 4 + 22, 24 + (team < 0 ? 0 : 6 * Mth.sin(Math.min(1, t * 3) * Mth.PI)));
		boolean own = team >= 0 && team == ClientMatch.team;
		boolean me = own && Minecraft.getInstance().player != null && done.getStringOr("name", "").equals(Minecraft.getInstance().player.getGameProfile().name());
		Component head = team < 0 ? Component.translatable(done.getBooleanOr("skipped", false) ? "lockout.force.skipped" : "lockout.force.expired")
				: me ? Component.translatable("lockout.force.you_score") : own ? Component.translatable("lockout.force.team_scores")
				: Component.translatable("lockout.force.scores", done.getStringOr("name", "?"));
		d.fitted(head, x + 43, 11, 1.25F, W - 50, team < 0 ? 0xFFC9CBD1 : 0xFFFFFFFF);
		d.fitted(ObjectiveText.title(quest), x + 43, 25, 0.85F, W - 50, team < 0 ? Style.MUTED : 0xFFE9E6DD);
		if (team < 0) return;
		Component time = Component.translatable("lockout.force.in_time", Style.time(done.getIntOr("ticks", 0)));
		d.text(time, x + 43, 35, 0.75F, Style.GOLD);
		int streak = done.getIntOr("streak", 1);
		if (streak >= 2) d.right(Component.translatable("lockout.force.streak", streak), x + W - 6, 35, 0.75F, Style.GOLD);
	}

	/** The last quests with the colour of whoever got the point. */
	private static void past(Draw d) {
		List<CompoundTag> list = history();
		int count = Math.min(6, list.size());
		float x = d.width() - 97;
		float y = 5 + ClientMatch.scores.size() * 14 + 4;
		for (int i = 0; i < count; i++) {
			CompoundTag entry = list.get(list.size() - 1 - i);
			ObjectiveDef quest = Lockout.data().force.get(entry.getStringOr("id", ""));
			if (quest == null) continue;
			int team = entry.getIntOr("team", -1);
			float px = x + i * 15.4F;
			d.rect(px, y, 14.5F, 14.5F, Style.PANEL);
			d.item(quest.icon(), px + 7.2F, y + 6.5F, 10);
			d.rect(px, y + 13, 14.5F, 1.5F, team < 0 ? Style.LINE : ClientMatch.teamColor(team));
			if (team < 0) d.rect(px, y, 14.5F, 13, 0x99101114);
		}
	}

	public static List<CompoundTag> history() {
		return data().getListOrEmpty("history").stream().map(t -> (CompoundTag) t).toList();
	}
}
