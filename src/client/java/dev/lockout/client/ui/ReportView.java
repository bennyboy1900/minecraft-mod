package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Reads the report of a round and draws its two pages. The modes only differ in their columns and texts. */
public final class ReportView {
	private ReportView() {
	}

	public static CompoundTag report() {
		return ClientMatch.raw.getCompoundOrEmpty("result");
	}

	public static List<String[]> columns() {
		return report().getListOrEmpty("columns").stream().map(t -> t.asString().orElse("").split(":")).filter(c -> c.length == 2).toList();
	}

	public static List<CompoundTag> list(String name) {
		return report().getListOrEmpty(name).stream().map(t -> (CompoundTag) t).toList();
	}

	public static String number(int value) {
		return Math.abs(value) >= 10000 ? value / 1000 + "k" : Integer.toString(value);
	}

	/** Who won, in the words of the mode. */
	public static Component headline() {
		Integer winner = ClientMatch.winner;
		String mode = ClientMatch.settings.get("mode");
		boolean alone = ClientMatch.raw.getCompoundOrEmpty(mode).getBooleanOr("alone", false);
		if (alone) return Component.translatable("lockout." + mode + (winner == null ? ".alone_lost" : ".alone_won"));
		return winner == null ? Component.translatable("lockout.result.draw") : Component.translatable("lockout.result.winner", ClientMatch.teamName(winner));
	}

	static void table(BaseScreen screen, Draw d, float x, float y, float w, float h, float scroll) {
		List<String[]> columns = columns();
		float names = Math.min(130, w * 0.3F);
		float cw = (w - names - 16) / Math.max(1, columns.size());
		for (int i = 0; i < columns.size(); i++) {
			float cx = x + names + 8 + cw * i;
			d.item(columns.get(i)[1], cx + cw / 2, y + 14, 14);
			screen.widget("stat" + i, cx, y + 5, cw, 18, null, Component.translatable("lockout.stat." + columns.get(i)[0]));
		}
		float ry = y + 27 - scroll;
		int rank = 0;
		for (CompoundTag player : list("players")) {
			rank++;
			d.rect(x + 8, ry, w - 16, 16, Style.CARD);
			d.rect(x + 8, ry, 2.5F, 16, ClientMatch.teamColor(player.getIntOr("team", -1)));
			d.text(Component.literal(rank + "."), x + 15, ry + 4, 0.95F, rank == 1 ? Style.GOLD : Style.MUTED);
			d.fitted(Component.literal(player.getStringOr("name", "?")), x + 29, ry + 4, 1, names - 26, Style.WARM);
			for (int i = 0; i < columns.size(); i++) {
				d.fittedCentered(Component.literal(number(player.getIntOr(columns.get(i)[0], 0))), x + names + 8 + cw * (i + 0.5F), ry + 4, 1, cw - 2, i == 0 ? Style.GOLD : 0xFFC9CBD1);
			}
			ry += 18;
		}
		ry += 6;
		List<CompoundTag> awards = list("awards");
		float aw = (w - 16) / 2;
		for (int i = 0; i < awards.size(); i++) {
			CompoundTag award = awards.get(i);
			String id = award.getStringOr("id", "");
			float ax = x + 8 + (i % 2) * aw;
			float ay = ry + (i / 2) * 25;
			Component text = Component.translatable("lockout.award." + id + ".desc", award.getIntOr("value", 0));
			screen.widget("award" + id, ax, ay, aw - 3, 23, null, Component.translatable("lockout.award." + id), text);
			d.card(ax, ay, aw - 3, 23, 0, Style.GOLD, 1);
			d.rect(ax, ay, 2, 23, ClientMatch.teamColor(award.getIntOr("team", -1)));
			d.fitted(Component.translatable("lockout.award." + id), ax + 7, ay + 4, 0.9F, aw - 90, Style.GOLD);
			d.right(Component.literal(award.getStringOr("name", "")), ax + aw - 10, ay + 4, 0.85F, Style.WARM);
			d.fitted(text, ax + 7, ay + 14, 0.7F, aw - 16, Style.MUTED);
		}
		d.fitted(Component.translatable("lockout.result.duration", Style.time(ClientMatch.running)), x + 10, ry + (awards.size() + 1) / 2 * 25 + 3, 0.8F, w - 20, Style.MUTED);
	}

	/** @return height of everything */
	static float course(Draw d, float x, float y, float w, float h, float scroll) {
		List<CompoundTag> course = list("course");
		if (course.isEmpty()) d.centered(Component.translatable("lockout.result.nothing_happened"), x + w / 2, y + h / 2 - 4, 1, Style.MUTED);
		for (int i = 0; i < course.size(); i++) {
			float ry = y + 6 + i * 16 - scroll;
			if (ry < y - 16 || ry > y + h) continue;
			CompoundTag entry = course.get(i);
			int team = entry.getIntOr("team", -1);
			d.rect(x + 6, ry, w - 12, 14.5F, Style.CARD);
			d.rect(x + 6, ry, 2.5F, 14.5F, team < 0 ? Style.LINE : ClientMatch.teamColor(team));
			d.text(Component.literal(Style.time(entry.getIntOr("time", 0))), x + 13, ry + 3.5F, 0.85F, Style.MUTED);
			d.item(entry.getStringOr("icon", "paper"), x + 52, ry + 7, 12);
			d.fitted(text(entry), x + 63, ry + 3.5F, 0.9F, w - 80, team < 0 ? Style.MUTED : Style.WARM);
		}
		return course.size() * 16 + 12;
	}

	/** Words that are translation keys themselves are marked with @. */
	private static Component text(CompoundTag entry) {
		Object[] args = entry.getListOrEmpty("args").stream().map(t -> t.asString().orElse(""))
				.map(a -> a.startsWith("@") ? Component.translatable(a.substring(1)) : Component.literal(a)).toArray();
		return Component.translatable(entry.getStringOr("key", ""), args);
	}
}
