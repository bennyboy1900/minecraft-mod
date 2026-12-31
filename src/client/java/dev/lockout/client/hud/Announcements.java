package dev.lockout.client.hud;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.ui.Draw;
import dev.lockout.core.GameState;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.game.ObjectiveText;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Claims, big moments, countdown and fades. */
public final class Announcements {
	private record Claim(ObjectiveDef task, int team, String by, int points, int cell, boolean pinned) {
	}

	private record Banner(Component text, Component below, int color) {
	}

	private static final Deque<List<Claim>> CLAIMS = new ArrayDeque<>();
	private static final Deque<Banner> BANNERS = new ArrayDeque<>();
	private static final int CLAIM_TIME = 3400;
	private static final int BANNER_TIME = 2400;
	private static long claimSince;
	private static long bannerSince;
	private static long fadeSince = -1;
	private static long goSince = -1;
	/** Cell that was claimed last and when, so that boards can flash it. */
	public static int lastCell = -1;
	public static long lastCellTime;

	private Announcements() {
	}

	public static void clear() {
		CLAIMS.clear();
		BANNERS.clear();
		fadeSince = -1;
		goSince = -1;
		lastCell = -1;
	}

	public static void fadeOut() {
		fadeSince = Util.getMillis();
	}

	public static void go() {
		goSince = Util.getMillis();
		fadeSince = -1;
	}

	public static void claim(CompoundTag tag) {
		ObjectiveDef task = Lockout.data().objectives.get(tag.getStringOr("task", ""));
		if (task == null) return;
		int team = tag.getIntOr("team", -1);
		int cell = tag.getIntOr("cell", -1);
		lastCell = cell;
		lastCellTime = Util.getMillis();
		Claim claim = new Claim(task, team, tag.getStringOr("by", ""), tag.getIntOr("points", 1), cell, GameHud.isPinned(cell));
		GameHud.unpin(cell);
		// Fields that fall almost together share one message, unless they belong to different teams.
		List<Claim> last = CLAIMS.peekLast();
		if (last != null && last.getFirst().team == team && last.size() < 4 && (CLAIMS.size() > 1 || Util.getMillis() - claimSince < 900)) {
			last.add(claim);
		} else {
			if (CLAIMS.isEmpty()) claimSince = Util.getMillis();
			CLAIMS.add(new ArrayList<>(List.of(claim)));
		}
		String special = tag.getStringOr("special", "");
		if (!special.isEmpty()) {
			banner(Component.translatable("lockout.special." + special, ClientMatch.teamName(team)), Component.empty(),
					special.equals("last_five") ? Style.GOLD : ClientMatch.teamColor(team));
		}
	}

	public static void suddenDeath() {
		banner(Component.translatable("lockout.special.sudden_death_begins"), Component.translatable("lockout.special.sudden_death_begins.desc"), Style.BAD);
	}

	public static void strategic(CompoundTag tag) {
		ObjectiveDef task = Lockout.data().objectives.get(tag.getStringOr("task", ""));
		if (task == null) return;
		int team = tag.getIntOr("team", -1);
		simple(Component.translatable("lockout.strategic." + tag.getStringOr("what", ""), ClientMatch.teamName(team), ObjectiveText.title(task)), ClientMatch.teamColor(team));
	}

	/** A strategic reward that has nothing to do with a field. */
	public static void trick(CompoundTag tag) {
		int team = tag.getIntOr("team", -1);
		String what = "lockout.trick." + tag.getStringOr("what", "");
		boolean own = team == ClientMatch.team;
		Component title = what.endsWith("jammer") && own ? Component.translatable(what + ".own") : Component.translatable(what, ClientMatch.teamName(team));
		banner(title, tag.contains("name") ? Component.translatable(what + ".below", tag.getStringOr("name", "")) : Component.translatable(what + ".below", tag.getIntOr("number", 0)), ClientMatch.teamColor(team));
	}

	public static void simple(Component text, int color) {
		banner(text, Component.empty(), color);
	}

	public static void banner(Component text, Component below, int color) {
		if (BANNERS.isEmpty()) bannerSince = Util.getMillis();
		if (BANNERS.size() < 5) BANNERS.add(new Banner(text, below, color));
	}

	static void draw(GuiGraphicsExtractor g) {
		Draw d = new Draw(g);
		claims(d);
		banners(d);
		countdown(d);
		fade(d);
	}

	private static float inOut(long age, int total) {
		return Math.min(Style.easeBack(age / 260F), Style.easeOut((total - age) / 260F));
	}

	private static void claims(Draw d) {
		List<Claim> group = CLAIMS.peek();
		if (group == null) return;
		long age = Util.getMillis() - claimSince;
		if (age > CLAIM_TIME) {
			CLAIMS.poll();
			claimSince = Util.getMillis();
			return;
		}
		Claim first = group.getFirst();
		boolean own = first.team == ClientMatch.team;
		int color = ClientMatch.teamColor(first.team);
		float in = Math.max(0, inOut(age, CLAIM_TIME));
		int points = group.stream().mapToInt(Claim::points).sum();
		boolean pinned = group.stream().anyMatch(Claim::pinned);
		Component title = own ? Component.translatable("lockout.claim.own") : Component.translatable("lockout.claim.other", ClientMatch.teamName(first.team));
		Component task = group.size() == 1 ? ObjectiveText.title(first.task) : Component.translatable("lockout.claim.many", group.size());
		float w = Math.min(d.width() - 20, Math.max(130, Math.max(d.font.width(title), d.font.width(task)) + 70));
		float h = 38;
		float y = 27 - (1 - Math.min(1, in)) * 40;
		boolean calm = ClientOptions.get().reducedMotion;
		d.at(d.width() / 2F, y + h / 2, calm ? 1 : 0.85F + 0.15F * in, () -> {
			d.rect(-w / 2, -h / 2, w, h, Style.alpha(Style.PANEL, Math.min(1, in)));
			d.rect(-w / 2, -h / 2, w * Style.easeOut(age / 500F), 2, color);
			d.rect(-w / 2, -h / 2, 3, h, color);
			if (pinned) d.frame(-w / 2 - 1, -h / 2 - 1, w + 2, h + 2, Style.GOLD);
			float pop = calm ? 1 : 1 + 0.5F * Math.max(0, 1 - age / 350F);
			d.item(first.task.icon(), -w / 2 + 21, 0, 24 * pop);
			d.fitted(title, -w / 2 + 38, -10, 1, w - 74, own ? Style.GOLD : color);
			d.fitted(task, -w / 2 + 38, 3, 1, w - 74, Style.WARM);
			if (own) d.right(Component.literal("+" + points), w / 2 - 8, -7, 1.6F * Math.max(0.01F, Style.easeBack((age - 250) / 300F)), Style.GOLD);
			else if (!first.by.isEmpty()) d.right(Component.literal(first.by), w / 2 - 6, 9, 0.6F, Style.MUTED);
		});
		if (own && !calm) sparks(d, d.width() / 2F - w / 2 + 21, y + h / 2, age, Style.GOLD, 16);
	}

	/** Small squares that fly outwards and fall. */
	static void sparks(Draw d, float x, float y, long age, int color, int count) {
		float t = age / 900F;
		if (t > 1) return;
		for (int i = 0; i < count; i++) {
			double angle = i * 2.399;
			double speed = 26 + (i * 37 % 23);
			float px = (float) (x + Math.cos(angle) * speed * t);
			float py = (float) (y + Math.sin(angle) * speed * t + 34 * t * t);
			d.rect(px, py, 2, 2, Style.alpha(Style.mix(color, 0xFFFFFFFF, i % 3 * 0.3F), 1 - t));
		}
	}

	private static void banners(Draw d) {
		Banner banner = BANNERS.peek();
		if (banner == null || !ClientMatch.state.isPlaying() && ClientMatch.state != GameState.FINISHED) {
			BANNERS.clear();
			return;
		}
		long age = Util.getMillis() - bannerSince;
		if (age > BANNER_TIME) {
			BANNERS.poll();
			bannerSince = Util.getMillis();
			return;
		}
		float in = Math.clamp(inOut(age, BANNER_TIME), 0, 1.2F);
		float size = Math.min(1.7F, (d.width() - 30F) / Math.max(1, d.font.width(banner.text)));
		float y = Math.max(86, d.height() * 0.34F);
		float half = (d.font.width(banner.text) * size / 2 + 26) * Style.easeOut(age / 350F);
		d.g.fillGradient((int) (d.width() / 2F - half), (int) y - 9, (int) (d.width() / 2F + half), (int) y + 21, Style.alpha(0x50101114, Math.min(1, in)), Style.alpha(0xC0101114, Math.min(1, in)));
		d.rect(d.width() / 2F - half, y + 21, half * 2, 1.4F, Style.alpha(banner.color, Math.min(1, in)));
		d.at(d.width() / 2F, y + 6, size * in, () -> d.g.text(d.font, banner.text, -d.font.width(banner.text) / 2, -4, banner.color, true));
		if (!banner.below.getString().isEmpty()) d.centeredShadowed(banner.below, d.width() / 2F, y + 26, 0.9F, Style.WARM);
	}

	private static void countdown(Draw d) {
		if (goSince >= 0) {
			long age = Util.getMillis() - goSince;
			if (age > 1300) {
				goSince = -1;
				return;
			}
			// Without time to prepare the battle announces the fight itself.
			if (ClientMatch.is("battle") && ClientMatch.settings.getInt("bt_prep") == 0) return;
			float t = age / 1300F;
			int flash = Style.alpha(0xFFFFFFFF, Math.max(0, 0.35F - t * 1.6F));
			if (!ClientOptions.get().reducedMotion) d.rect(0, 0, d.width(), d.height(), flash);
			Component text = ClientMatch.isLockout() ? Component.literal("LOCKOUT!") : Component.translatable("lockout.countdown." + ClientMatch.settings.get("mode"));
			float size = Math.min(5, d.width() * 0.7F / d.font.width(text)) * (0.8F + 0.3F * Style.easeOut(t * 2));
			d.centeredShadowed(text, d.width() / 2F, d.height() * 0.4F - 4 * size, size, Style.alpha(Style.GOLD, 1 - Math.max(0, t - 0.6F) * 2.5F));
			return;
		}
		int ticks = 0;
		boolean late = false;
		if (ClientMatch.state == GameState.COUNTDOWN) {
			ticks = ClientMatch.timer;
		} else if (ClientMatch.state.isPlaying() && ClientMatch.team >= 0 && ClientMatch.startsAt > ClientMatch.running) {
			ticks = ClientMatch.startsAt - ClientMatch.running;
			late = true;
		} else if (ClientMatch.state.isPlaying() && ClientMatch.raw.getIntOr("wait", 0) > 0) {
			ticks = ClientMatch.raw.getIntOr("wait", 0);
			late = true;
		}
		// The airship counts down by itself.
		if (ticks <= 0 || dev.lockout.client.mole.MoleView.gathering()) return;
		// First who somebody is, then how long they have to wait.
		if (late && ClientMatch.is("manhunt") && ClientMatch.running < 80) return;
		int number = (ticks + 19) / 20;
		float phase = 1 - (ticks % 20 == 0 ? 20 : ticks % 20) / 20F;
		float size = 6 * (1.25F - 0.25F * Style.easeOut(phase * 3));
		int color = number == 1 ? Style.BAD : number == 2 ? 0xFFFF9A3D : Style.GOLD;
		d.centeredShadowed(Component.literal(Integer.toString(number)), d.width() / 2F, d.height() * 0.4F - 4 * size, size, Style.alpha(color, 1 - Math.max(0, phase - 0.75F) * 2));
		Component below = Component.translatable(late ? (ClientMatch.raw.getIntOr("wait", 0) > 0 ? "lockout.countdown.penalty" : "lockout.countdown.late") : "lockout.countdown.ready");
		d.centeredShadowed(below, d.width() / 2F, d.height() * 0.4F + 34, 1.1F, Style.WARM);
	}

	/** Dark with flashing team colours and the logo, then back to the game. Always ends on its own. */
	private static void fade(Draw d) {
		if (fadeSince < 0) return;
		float t = (Util.getMillis() - fadeSince) / 1000F;
		boolean waiting = ClientMatch.state == GameState.WORLD_PREPARATION || ClientMatch.state == GameState.BOARD_GENERATION;
		if (waiting && t > 1.2F) {
			// Stays dark until the next phase is there.
			t = 1.2F;
			fadeSince = Util.getMillis() - 1200;
		}
		float alpha = t < 0.5F ? t * 2 : 1 - Math.max(0, t - 1.2F) / 0.8F;
		if (alpha <= 0) {
			fadeSince = -1;
			return;
		}
		alpha = Math.min(1, alpha);
		d.rect(0, 0, d.width(), d.height(), Style.alpha(Style.INK, alpha));
		var teams = ClientMatch.activeTeams();
		for (int i = 0; i < teams.size(); i++) {
			float w = d.width() / (float) teams.size();
			float glow = 0.12F + 0.12F * Mth.sin(Util.getMillis() / 130F + i * 1.7F);
			if (ClientOptions.get().reducedMotion) glow = 0.12F;
			d.g.fillGradient((int) (i * w), d.height() * 2 / 3, (int) ((i + 1) * w), d.height(), 0, Style.alpha(teams.get(i).color(), alpha * glow * 2.4F));
		}
		logo(d, d.width() / 2F, d.height() / 2F - 20, Math.min(4, d.width() * 0.85F / (9 * Texts.wordMark().length())), alpha);
		float built = Math.max(Math.max(dev.lockout.client.pillars.PillarsHud.built(), dev.lockout.client.quiz.QuizView.built()), dev.lockout.client.mole.MoleView.built());
		if (built < 0) return;
		float x = d.width() / 2F - 60, y = d.height() / 2F + 40;
		d.rect(x, y, 120, 3, Style.alpha(0xFF24262D, alpha));
		d.rect(x, y, 120 * Math.clamp(built, 0, 1), 3, Style.alpha(Style.GOLD, alpha));
	}

	/** The name of the mode, one tile per letter. */
	public static void logo(Draw d, float x, float y, float size, float alpha) {
		String word = Texts.wordMark();
		float step = 9 * size;
		d.at(x - step * word.length() / 2, y, 1, () -> {
			for (int i = 0; i < word.length(); i++) {
				if (word.charAt(i) == ' ') continue;
				boolean lit = Texts.lit(word, i);
				float left = i * step;
				d.rect(left, 0, step - size * 0.8F, 11 * size, Style.alpha(lit ? Style.GOLD : 0xFF24262D, alpha));
				Component letter = Component.literal(word.substring(i, i + 1));
				d.centered(letter, left + (step - size * 0.8F) / 2 + size * 0.5F, 2 * size, size, Style.alpha(lit ? Style.INK : Style.WARM, alpha));
			}
		});
	}
}
