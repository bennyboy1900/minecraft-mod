package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.hud.GameHud;
import dev.lockout.game.ObjectiveText;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.Comparator;
import java.util.List;

/** Statistics after a round, with everything the host can do next. */
public class ResultScreen extends BaseScreen {
	private static final List<String> STATS = List.of("fields", "distance", "mined", "ores", "kills", "deaths", "abilities", "biomes");
	private static final List<String> ICONS = List.of("gold_block", "leather_boots", "iron_pickaxe", "raw_gold", "iron_sword", "bone", "nether_star", "filled_map");
	private String tab = "overview";
	private int scroll;

	public ResultScreen() {
		super(Component.translatable("lockout.result.title"));
	}

	@Override
	protected void draw() {
		CompoundTag result = ClientMatch.raw.getCompoundOrEmpty("result");
		float w = Math.min(430, width - 16);
		float x = width / 2F - w / 2;
		Integer winner = ClientMatch.winner;
		Component head = winner == null ? Component.translatable("lockout.result.draw") : Component.translatable("lockout.result.winner", ClientMatch.teamName(winner));
		if (ClientMatch.isEvents()) head = Component.translatable("lockout.events." + (ClientMatch.raw.getCompoundOrEmpty("events").getBooleanOr("won", false) ? "won" : winner != null ? "survived" : "lost"));
		if (ClientMatch.isReport()) head = ReportView.headline();
		d.fittedCentered(head, width / 2F, 9, 1.6F, w, winner == null ? Style.GOLD : ClientMatch.teamColor(winner));
		if (ClientMatch.isEvents()) {
			run(result, x, w);
			buttons(x, height - 46, w);
			return;
		}
		String[] tabs = ClientMatch.isReport() ? result.contains("chart") ? new String[] {"overview", "chart", "log"} : new String[] {"overview", "log"} : new String[] {"overview", "log", "loadouts"};
		for (int i = 0; i < tabs.length; i++) {
			String id = tabs[i];
			button("tab_" + id, Component.translatable(id.equals("chart") ? result.getStringOr("chartName", "lockout.result.chart") : "lockout.result." + id), x + i * (w / tabs.length), 28, w / tabs.length - 3, 16, id.equals(tab) ? Style.GOLD : Style.LINE, () -> {
				tab = id;
				scroll = 0;
			});
		}
		float top = 49;
		float h = height - top - 52;
		d.rect(x, top, w - 3, h, Style.PANEL);
		d.g.enableScissor((int) x, (int) top, (int) (x + w), (int) (top + h));
		if (ClientMatch.isReport()) {
			if (tab.equals("log")) scroll = Math.clamp(scroll, 0, Math.max(0, (int) (ReportView.course(d, x, top, w - 3, h, scroll) - h)));
			else if (tab.equals("chart")) ReportView.chart(d, x, top, w - 3, h);
			else ReportView.table(this, d, x, top, w - 3, h, scroll = Math.clamp(scroll, 0, Math.max(0, ReportView.list("players").size() * 18 + (ReportView.list("awards").size() + 1) / 2 * 25 + 50 - (int) h)));
		} else switch (tab) {
			case "log" -> log(result, x, top, w - 3, h);
			case "loadouts" -> loadouts(x, top, w - 3, h);
			default -> overview(result, x, top, w - 3, h);
		}
		d.g.disableScissor();
		buttons(x, height - 46, w);
	}

	/** Result of a Random Events run. */
	private void run(CompoundTag result, float x, float w) {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		d.centered(Component.translatable("lockout.events.count", events.getIntOr("happened", 0), Style.time(ClientMatch.running)), width / 2F, 30, 1, Style.WARM);
		float top = 46;
		float h = height - top - 52;
		d.rect(x, top, w - 3, h, Style.PANEL);
		String[] stats = {"passed", "mined", "kills", "deaths"};
		String[] icons = {"golden_apple", "iron_pickaxe", "iron_sword", "bone"};
		float cw = (w - 150) / 4;
		for (int i = 0; i < 4; i++) {
			d.item(icons[i], x + 136 + cw * (i + 0.5F), top + 14, 14);
			widget("stat" + i, x + 136 + cw * i, top + 5, cw, 18, null, Component.translatable(i == 0 ? "lockout.events.stat.passed" : "lockout.stat." + stats[i]));
		}
		float y = top + 27;
		for (var entry : result.getListOrEmpty("players")) {
			CompoundTag player = (CompoundTag) entry;
			d.rect(x + 8, y, w - 19, 16, Style.CARD);
			d.rect(x + 8, y, 2.5F, 16, ClientMatch.teamColor(player.getIntOr("team", -1)));
			d.fitted(Component.literal(player.getStringOr("name", "?")), x + 16, y + 4, 1, 112, Style.WARM);
			for (int i = 0; i < 4; i++) d.centered(Component.literal(Integer.toString(player.getIntOr(stats[i], 0))), x + 136 + cw * (i + 0.5F), y + 4, 1, i == 0 ? Style.GOLD : 0xFFC9CBD1);
			y += 18;
			if (y > top + h - 18) break;
		}
	}

	private void overview(CompoundTag result, float x, float y, float w, float h) {
		int size = ClientMatch.boardSize();
		float board = Math.min(h - 16, w * 0.36F);
		if (size > 0) {
			float cell = board / size;
			for (int i = 0; i < size * size; i++) GameHud.cell(d, i, x + 8 + (i % size) * cell, y + 8 + (i / size) * cell, cell - 1, 0);
		}
		float left = x + board + 16;
		float room = w - board - 24;
		List<CompoundTag> players = result.getListOrEmpty("players").stream().map(t -> (CompoundTag) t)
				.sorted(Comparator.comparingInt((CompoundTag t) -> -ClientMatch.scores.getOrDefault(t.getIntOr("team", -1), 0)).thenComparingInt(t -> -t.getIntOr("fields", 0))).toList();
		float cw = (room - 82) / STATS.size();
		for (int i = 0; i < STATS.size(); i++) {
			d.item(ICONS.get(i), left + 82 + cw * (i + 0.5F), y + 14, 12);
			widget("stat" + i, left + 82 + cw * i, y + 6, cw, 16, null, Component.translatable("lockout.stat." + STATS.get(i)));
		}
		float ry = y + 25;
		for (CompoundTag player : players) {
			int team = player.getIntOr("team", -1);
			d.rect(left, ry, room, 13, Style.CARD);
			d.rect(left, ry, 2.5F, 13, ClientMatch.teamColor(team));
			d.fitted(Component.literal(player.getStringOr("name", "?")), left + 6, ry + 3, 0.85F, 72, Style.WARM);
			for (int i = 0; i < STATS.size(); i++) {
				String stat = STATS.get(i);
				int value = player.getIntOr(stat, 0);
				int most = players.stream().mapToInt(p -> p.getIntOr(stat, 0)).max().orElse(0);
				String text = value >= 10000 ? value / 1000 + "k" : Integer.toString(value);
				d.fittedCentered(Component.literal(text), left + 82 + cw * (i + 0.5F), ry + 3, 0.8F, cw - 2, value == most && value > 0 && !stat.equals("deaths") ? Style.GOLD : 0xFFC9CBD1);
			}
			ry += 14.5F;
		}
		ry += 6;
		List<CompoundTag> awards = result.getListOrEmpty("awards").stream().map(t -> (CompoundTag) t).toList();
		for (int i = 0; i < awards.size(); i++) {
			CompoundTag award = awards.get(i);
			float ax = left + (i % 2) * (room / 2);
			float ay = ry + (i / 2) * 23;
			String id = award.getStringOr("id", "");
			widget("award" + id, ax, ay, room / 2 - 3, 21, null, Component.translatable("lockout.award." + id), Component.translatable("lockout.award." + id + ".desc", award.getIntOr("value", 0)));
			d.card(ax, ay, room / 2 - 3, 21, 0, Style.GOLD, 1);
			d.rect(ax, ay, 2, 21, ClientMatch.teamColor(award.getIntOr("team", -1)));
			d.fitted(Component.translatable("lockout.award." + id), ax + 6, ay + 3, 0.85F, room / 2 - 12, Style.GOLD);
			d.fitted(Component.literal(award.getStringOr("name", "")), ax + 6, ay + 12, 0.75F, room / 2 - 12, Style.WARM);
		}
		float by = ry + (awards.size() + 1) / 2 * 23 + 3;
		d.fitted(Component.translatable("lockout.result.lead_changes", result.getIntOr("leadChanges", 0), Style.time(ClientMatch.running)), left, by, 0.8F, room, Style.MUTED);
	}

	private void log(CompoundTag result, float x, float y, float w, float h) {
		List<CompoundTag> claims = result.getListOrEmpty("claims").stream().map(t -> (CompoundTag) t).toList();
		if (claims.isEmpty()) d.centered(Component.translatable("lockout.result.no_claims"), x + w / 2, y + h / 2 - 4, 1, Style.MUTED);
		scroll = Math.clamp(scroll, 0, Math.max(0, (int) (claims.size() * 16 + 12 - h)));
		int fastest = 0;
		for (int i = 1; i < claims.size(); i++) if (gap(claims, i) < gap(claims, fastest)) fastest = i;
		for (int i = 0; i < claims.size(); i++) {
			CompoundTag claim = claims.get(i);
			float ry = y + 6 + i * 16 - scroll;
			var task = Lockout.data().objectives.get(claim.getStringOr("task", ""));
			int color = ClientMatch.teamColor(claim.getIntOr("team", -1));
			d.rect(x + 6, ry, w - 12, 14.5F, Style.CARD);
			d.rect(x + 6, ry, 2.5F, 14.5F, color);
			d.text(Component.literal(Style.time(claim.getIntOr("time", 0))), x + 13, ry + 3.5F, 0.85F, Style.MUTED);
			if (task == null) continue;
			d.item(task.icon(), x + 52, ry + 7, 12);
			d.fitted(ObjectiveText.title(task), x + 62, ry + 3.5F, 0.9F, w * 0.5F - 30, Style.WARM);
			String mark = i == 0 ? "first" : i == claims.size() - 1 ? "last" : i == fastest ? "fastest" : "";
			if (!mark.isEmpty()) d.right(Component.translatable("lockout.result." + mark), x + w - 90, ry + 4, 0.75F, Style.GOLD);
			d.right(Component.literal(claim.getStringOr("player", "")), x + w - 12, ry + 3.5F, 0.85F, color);
		}
	}

	private static int gap(List<CompoundTag> claims, int i) {
		return claims.get(i).getIntOr("time", 0) - (i == 0 ? 0 : claims.get(i - 1).getIntOr("time", 0));
	}

	private void loadouts(float x, float y, float w, float h) {
		float ry = y + 8 - scroll;
		for (var team : ClientMatch.activeTeams()) {
			var loadout = ClientMatch.loadout(team.id());
			d.text(team.displayName(), x + 10, ry, 1, team.color());
			d.right(Component.translatable("lockout.result.auctions_won", loadout.wins), x + w - 10, ry, 0.8F, Style.MUTED);
			ry += 13;
			for (var reward : loadout.defs()) {
				d.item(reward.icon(), x + 18, ry + 4, 11);
				d.text(Texts.reward(reward.id()), x + 28, ry, 0.9F, Style.GOOD);
				ry += 12;
			}
			for (var cost : loadout.handicaps.entrySet()) {
				d.item(Lockout.data().handicaps.get(cost.getKey()).icon(), x + 18, ry + 4, 11);
				d.text(Texts.handicap(cost.getKey()).append(" ").append(Texts.amount(cost.getKey(), cost.getValue())), x + 28, ry, 0.9F, 0xFFFF9A8F);
				ry += 12;
			}
			ry += 8;
		}
		scroll = Math.clamp(scroll, 0, Math.max(0, (int) (ry + scroll - y - h)));
	}

	private void buttons(float x, float y, float w) {
		if (!ClientMatch.host) {
			d.centered(Component.translatable("lockout.result.wait_host"), width / 2F, y + 4, 0.9F, Style.MUTED);
			button("watch", Component.translatable("lockout.result.ceremony"), width / 2F - 60, y + 20, 120, 18, Style.WARM, this::onClose);
			return;
		}
		float bw = w / 4;
		String[] ids = {"rematch", "new_board", "change_settings", "lobby"};
		int[] colors = {Style.GOOD, Style.GOLD, Style.WARM, Style.BAD};
		for (int i = 0; i < 4; i++) {
			String id = ids[i];
			String label = id.equals("new_board") && !ClientMatch.isLockout() ? "new_round" : id.equals("rematch") && !ClientMatch.isLockout() ? "same_seed" : id;
			button(id, Component.translatable("lockout.result." + label), x + i * bw, y, bw - 3, 20, colors[i], () -> {
				ClientMatch.send(id.equals("change_settings") ? "lobby" : id.equals("lobby") ? "leave" : id, 0);
				onClose();
			}, Component.translatable("lockout.result." + label + ".desc"));
		}
		button("watch", Component.translatable("lockout.result.ceremony"), width / 2F - 60, y + 23, 120, 16, Style.LINE, this::onClose);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll -= (int) (dy * 16);
		return true;
	}

	@Override
	public void tick() {
		if (!ClientMatch.raw.contains("result")) onClose();
	}
}
