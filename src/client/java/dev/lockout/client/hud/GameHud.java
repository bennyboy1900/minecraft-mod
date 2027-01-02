package dev.lockout.client.hud;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Keys;
import dev.lockout.client.Movement;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.core.RewardDef;
import dev.lockout.game.ObjectiveText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What is always visible during the LOCKOUT round. */
public final class GameHud {
	private static final List<Integer> PINS = new ArrayList<>();
	private static final Map<Integer, Float> SHOWN_SCORE = new HashMap<>();
	private static final Set<String> COOLING = new HashSet<>();
	private static double compassX;
	private static double compassZ;
	private static int compassEnd;
	private static String compassTask = "";

	private GameHud() {
	}

	public static void clear() {
		PINS.clear();
		SHOWN_SCORE.clear();
		COOLING.clear();
		compassEnd = 0;
	}

	public static boolean isPinned(int cell) {
		return PINS.contains(cell);
	}

	public static void unpin(int cell) {
		PINS.remove((Integer) cell);
	}

	/** At most three; pinning a fourth drops the oldest. */
	public static void togglePin(int cell) {
		if (PINS.remove((Integer) cell)) return;
		PINS.add(cell);
		if (PINS.size() > 3) PINS.removeFirst();
	}

	public static void compass(CompoundTag tag) {
		compassX = tag.getDoubleOr("x", 0);
		compassZ = tag.getDoubleOr("z", 0);
		compassEnd = ClientMatch.running + tag.getIntOr("ticks", 0);
		compassTask = tag.getStringOr("task", "");
	}

	static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying() && ClientMatch.state != GameState.COUNTDOWN && ClientMatch.state != GameState.FINISHED) return;
		Draw d = new Draw(g);
		Room.middle(d, 60, () -> clock(d));
		Room.right(d, 92, () -> scores(d));
		if (ClientMatch.state != GameState.COUNTDOWN) {
			if (ClientMatch.team >= 0) {
				abilities(d);
				Room.right(d, 120, () -> pins(d));
			}
			boolean top = ClientOptions.get().miniBoardPlace.startsWith("top"), left = ClientOptions.get().miniBoardPlace.endsWith("left");
			if (top) Room.aside(d, left ? 0 : d.width() - 100, 100, () -> miniBoard(d));
			else miniBoard(d);
		}
	}

	private static void clock(Draw d) {
		if (ClientMatch.timer < 0) return;
		boolean sudden = ClientMatch.state == GameState.SUDDEN_DEATH;
		int seconds = ClientMatch.state == GameState.COUNTDOWN ? 9999 : (ClientMatch.timer + 19) / 20;
		Component time = Component.literal(Style.time(ClientMatch.state == GameState.COUNTDOWN ? ClientMatch.settings.getInt("time_limit") * 1200 : ClientMatch.timer));
		int color = sudden || seconds <= 60 ? Style.BAD : seconds <= 300 ? Style.GOLD : Style.WARM;
		float w = d.font.width(time) * 1.2F + 16;
		float x = d.width() / 2F - w / 2;
		d.rect(x, 4, w, 15, Style.PANEL);
		d.centered(time, d.width() / 2F, 7, 1.2F, color);
		float total = sudden ? 12000 : ClientMatch.settings.getInt("time_limit") * 1200F;
		d.bar(x, 19, w, 2, ClientMatch.state == GameState.COUNTDOWN ? 1 : ClientMatch.timer / total, color);
		if (sudden) d.centeredShadowed(Component.translatable("lockout.special.sudden_death_begins"), d.width() / 2F, 24, 0.8F, Style.BAD);
		compassLine(d, sudden ? 34 : 24);
	}

	private static void compassLine(Draw d, float y) {
		var player = Minecraft.getInstance().player;
		if (compassEnd <= ClientMatch.running || player == null || player.level().dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
		double dx = compassX - player.getX();
		double dz = compassZ - player.getZ();
		float angle = (float) (Math.toDegrees(Math.atan2(-dx, dz)) - player.getViewYRot(1));
		// Deliberately vague: only the direction and a rounded distance.
		int distance = (int) (Math.round(Math.hypot(dx, dz) / 50) * 50);
		var task = Lockout.data().objectives.get(compassTask);
		Component text = Component.translatable("lockout.hud.compass", task == null ? "" : ObjectiveText.title(task), distance);
		float w = d.font.width(text) * 0.8F + 26;
		d.rect(d.width() / 2F - w / 2, y, w, 13, Style.PANEL);
		d.text(text, d.width() / 2F - w / 2 + 19, y + 3.4F, 0.8F, Style.WARM);
		d.g.pose().pushMatrix();
		d.g.pose().translate(d.width() / 2F - w / 2 + 10, y + 6.5F);
		d.g.pose().rotate((float) Math.toRadians(angle));
		d.g.text(d.font, Component.literal("▲"), -3, -4, Style.GOLD, false);
		d.g.pose().popMatrix();
	}

	static void scores(Draw d) {
		List<ClientMatch.TeamView> teams = ClientMatch.teams.stream().filter(t -> ClientMatch.scores.containsKey(t.id()))
				.sorted((a, b) -> ClientMatch.scores.get(b.id()) - ClientMatch.scores.get(a.id())).toList();
		int best = ClientMatch.scores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		float y = 5;
		for (ClientMatch.TeamView team : teams) {
			int score = ClientMatch.scores.get(team.id());
			float shown = SHOWN_SCORE.getOrDefault(team.id(), (float) score);
			shown = Math.abs(score - shown) < 0.02F ? score : Mth.lerp(0.12F, shown, score);
			SHOWN_SCORE.put(team.id(), shown);
			boolean own = team.id() == ClientMatch.team;
			Component name = team.displayName();
			float w = 92;
			float x = d.width() - w - 5;
			d.rect(x, y, w, 13, own ? 0xF02B2E37 : Style.PANEL);
			d.rect(x, y, 3, 13, team.color());
			d.fitted(name, x + 7, y + 3, 0.9F, 56, own ? Style.WARM : 0xFFC9CBD1);
			float grow = 1 + Math.min(0.6F, Math.abs(score - shown));
			d.right(Component.literal(Integer.toString(Math.round(shown))), x + w - 5, y + 3 - (grow - 1) * 3, grow, score == best && best > 0 ? Style.GOLD : Style.WARM);
			if (score == best && best > 0) d.rect(x + w - 1.5F, y, 1.5F, 13, Style.GOLD);
			y += 14;
		}
	}

	/** Active abilities on the left above the hotbar, everything else as a small icon. */
	static void abilities(Draw d) {
		float y = d.height() - 26;
		int slot = 0;
		List<CompoundTag> list = ClientMatch.raw.getListOrEmpty("abilities").stream().map(t -> (CompoundTag) t).toList();
		List<CompoundTag> active = list.stream().filter(a -> def(a).active()).toList();
		for (CompoundTag tag : active) {
			RewardDef def = def(tag);
			var key = !def.isAbility() || slot > 1 ? Keys.ABILITY_3 : slot == 0 ? Keys.ABILITY_1 : Keys.ABILITY_2;
			if (def.isAbility()) slot++;
			int wait = tag.getIntOr("ready", 0) - ClientMatch.running;
			int left = tag.getIntOr("until", 0) - ClientMatch.running;
			int uses = tag.getIntOr("uses", 0);
			boolean spent = def.uses() > 0 && uses <= 0;
			String id = def.id();
			if (wait > 0) COOLING.add(id);
			else if (COOLING.remove(id) && !spent && def.cooldown() >= 5) UiSounds.play(Sounds.ABILITY_READY, 1, 0.6F);
			d.rect(5, y, 21, 21, Style.PANEL);
			d.frame(5, y, 21, 21, left > 0 ? Style.GOOD : wait > 0 || spent ? Style.LINE : Texts.color(def));
			d.item(def.icon(), 15.5F, y + 10.5F, 16);
			if (wait > 0 || spent || tag.getBooleanOr("off", false)) {
				float part = spent ? 1 : tag.getBooleanOr("off", false) ? 1 : Math.clamp(wait / Math.max(20F, def.cooldown() * 20F), 0, 1);
				d.rect(6, y + 20 - 19 * part, 19, 19 * part, 0xB0101114);
			}
			if (wait > 20) d.centeredShadowed(Component.literal(Integer.toString((wait + 19) / 20)), 15.5F, y + 7, 1, Style.WARM);
			String note = tag.getStringOr("note", "");
			Component label = note.isEmpty() ? Texts.reward(id) : Component.translatable("lockout.hud.inside", Component.translatable(note));
			d.shadowed(label, 30, y + 2, 0.8F, spent ? Style.MUTED : Style.WARM);
			Component info = left > 0 ? Component.translatable("lockout.hud.active", (left + 19) / 20)
					: spent ? Component.translatable("lockout.hud.spent")
					: def.uses() > 0 ? Component.translatable("lockout.hud.key_uses", key.getTranslatedKeyMessage(), uses)
					: Component.translatable("lockout.hud.key", key.getTranslatedKeyMessage());
			boolean jammed = def.isAbility() && ClientMatch.raw.getIntOr("jammed", 0) > ClientMatch.running;
			if (jammed) {
				// Noise like on a dead channel.
				for (int i = 0; i < 9; i++) d.rect(6, y + 1 + i * 2.1F, 19, 1.2F, (ClientMatch.running * 7 + i * 13) % 5 < 3 ? 0xC0101114 : 0x90B8C0CC);
				info = Component.translatable("lockout.hud.jammed", (ClientMatch.raw.getIntOr("jammed", 0) - ClientMatch.running + 19) / 20);
			}
			d.shadowed(info, 30, y + 12, 0.7F, jammed ? Style.BAD : left > 0 ? Style.GOOD : Style.MUTED);
			y -= 24;
		}
		float x = 5;
		for (CompoundTag tag : list) {
			RewardDef def = def(tag);
			if (def.active() || def.kind().equals("kit") || def.kind().equals("item")) continue;
			d.rect(x, y + 7, 13, 13, Style.PANEL);
			d.item(def.icon(), x + 6.5F, y + 13.5F, 10);
			d.rect(x, y + 19, 13, 1, Texts.color(def));
			x += 15;
		}
		if (x > 5) y -= 16;
		limits(d, y);
	}

	private static RewardDef def(CompoundTag tag) {
		return Lockout.data().rewards.get(tag.getStringOr("id", ""));
	}

	private static void limits(Draw d, float y) {
		CompoundTag limits = ClientMatch.raw.getCompoundOrEmpty("limits");
		for (String id : limits.keySet()) {
			int left = limits.getIntOr(id, 0) - ClientMatch.running;
			if (left <= 0) continue;
			Component text = Component.translatable("lockout.hud.limit", Texts.handicap(id), Style.time(left));
			d.rect(5, y + 7, d.font.width(text) * 0.75F + 19, 13, Style.PANEL);
			d.rect(5, y + 7, 1.5F, 13, Style.BAD);
			d.item(Lockout.data().handicaps.get(id).icon(), 14, y + 13.5F, 10);
			d.text(text, 21, y + 10.6F, 0.75F, Style.WARM);
			y -= 15;
		}
		if (Movement.staminaVisible()) {
			d.shadowed(Component.translatable("lockout.hud.stamina"), 5, y + 7, 0.7F, Style.MUTED);
			d.bar(5, y + 15, 60, 3, Movement.stamina(), 0xFFE8F6FF);
			y -= 15;
		}
		double restless = ClientMatch.raw.getDoubleOr("restless", 0);
		if (restless > 0.3) {
			d.shadowed(Texts.handicap("restless"), 5, y + 7, 0.7F, restless > 0.75 ? Style.BAD : Style.MUTED);
			d.bar(5, y + 15, 60, 3, (float) restless, restless > 0.75 ? Style.BAD : Style.GOLD);
		}
	}

	private static void pins(Draw d) {
		float y = 5 + ClientMatch.scores.size() * 14 + 6;
		for (int cell : PINS) {
			if (cell >= ClientMatch.board.size()) continue;
			ClientMatch.CellView view = ClientMatch.board.get(cell);
			if (view.task() == null || !view.open()) continue;
			float x = d.width() - 125;
			d.rect(x, y, 120, 17, Style.PANEL);
			d.rect(x + 118.5F, y, 1.5F, 17, Style.GOLD);
			d.item(view.task().icon(), x + 10, y + 8.5F, 13);
			boolean counted = view.task().goal() > 1;
			d.fitted(ObjectiveText.title(view.task()), x + 20, y + (counted ? 2.5F : 5), 0.8F, 94, Style.WARM);
			if (counted) {
				d.bar(x + 20, y + 11.5F, 70, 2.5F, view.progress() / (float) view.task().goal(), Style.GOLD);
				d.right(Component.literal(Math.min(view.progress(), view.task().goal()) + "/" + view.task().goal()), x + 115, y + 10, 0.65F, Style.MUTED);
			}
			y += 19;
		}
		int bounty = ClientMatch.raw.getIntOr("bountyCell", -1);
		int left = ClientMatch.raw.getIntOr("bountyUntil", 0) - ClientMatch.running;
		if (bounty >= 0 && bounty < ClientMatch.board.size() && left > 0 && ClientMatch.board.get(bounty).task() != null) {
			float x = d.width() - 125;
			d.rect(x, y, 120, 17, Style.PANEL);
			d.frame(x, y, 120, 17, 0xFF6BD65F);
			d.item("emerald", x + 10, y + 8.5F, 12);
			d.fitted(ObjectiveText.title(ClientMatch.board.get(bounty).task()), x + 20, y + 5, 0.8F, 72, Style.WARM);
			d.right(Component.literal(Style.time(left)), x + 116, y + 5, 0.8F, Style.GOLD);
		}
	}

	private static void miniBoard(Draw d) {
		ClientOptions options = ClientOptions.get();
		int size = ClientMatch.boardSize();
		if (options.miniBoard.equals("off") || size == 0) return;
		float cell = options.miniBoard.equals("large") ? 17 : 12;
		float total = cell * size + 4;
		float x = options.miniBoardPlace.endsWith("left") ? 5 : d.width() - total - 5;
		float y = options.miniBoardPlace.startsWith("top") ? 5 : d.height() - total - 5;
		if (options.miniBoardPlace.equals("bottom_left")) x = Math.min(110, d.width() / 2F - 96 - total);
		d.rect(x, y, total, total, Style.PANEL);
		for (int i = 0; i < size * size; i++) cell(d, i, x + 2 + (i % size) * cell, y + 2 + (i / size) * cell, cell - 1, 0);
		d.right(Keys.BOARD.getTranslatedKeyMessage(), x + total, y - 8, 0.75F, Style.MUTED);
		if (ClientMatch.board.size() > size * size) {
			cell(d, size * size, x - cell - 5, y + total - cell - 1, cell, 0);
			d.frame(x - cell - 6, y + total - cell - 2, cell + 2, cell + 2, Style.BAD);
		}
	}

	/** One field; used by the mini board and by the big board. */
	public static void cell(Draw d, int index, float x, float y, float size, float hover) {
		ClientMatch.CellView view = ClientMatch.board.get(index);
		int color = view.open() ? Style.mix(Style.CARD, Style.CARD_HOVER, hover) : Style.mix(ClientMatch.teamColor(view.owner()), 0xFF000000, 0.35F);
		long since = Util.getMillis() - Announcements.lastCellTime;
		boolean fresh = index == Announcements.lastCell && since < 1500;
		if (fresh && !view.open()) {
			// Team colour runs through the field from the left.
			d.rect(x, y, size, size, Style.CARD);
			d.rect(x, y, size * Style.easeOut(since / 600F), size, color);
		} else {
			d.rect(x, y, size, size, color);
		}
		if (view.task() == null) {
			d.fittedCentered(Component.literal("?"), x + size / 2, y + size / 2 - 4.5F * size / 22, size / 22, size, Style.MUTED);
			return;
		}
		float pop = fresh ? 1 + 0.35F * Math.max(0, 1 - since / 500F) : 1;
		d.item(view.task().icon(), x + size / 2, y + size / 2, Math.min(size * 0.72F, 64) * pop + hover);
		if (view.open() && view.task().goal() > 1 && view.progress() > 0) {
			d.rect(x, y + size - Math.max(1, size / 16), size * Math.min(1, view.progress() / (float) view.task().goal()), Math.max(1, size / 16), Style.GOLD);
		}
		if (!view.open()) d.frame(x, y, size, size, ClientMatch.teamColor(view.owner()));
		else if (view.reserved() >= 0) d.frame(x, y, size, size, Mth.sin(Util.getMillis() / 150F) > 0 ? ClientMatch.teamColor(view.reserved()) : Style.WARM);
		else if (isPinned(index)) d.frame(x, y, size, size, Style.GOLD);
		else if (index == ClientMatch.raw.getIntOr("bountyCell", -1)) d.frame(x, y, size, size, Style.GOOD);
		if (view.joker() != null && view.open()) d.item(view.joker().icon(), x + size * 0.78F, y + size * 0.24F, size * 0.36F);
	}
}
