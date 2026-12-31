package dev.lockout.client.show;

import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Table;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Who has won, who did most for it, and how long until the lobby. */
final class Curtain {
	private Curtain() {
	}

	static void draw(Draw d, CompoundTag end, int age) {
		int team = end.getIntOr("team", -1), color = team < 0 ? Table.GOLD : ShowView.team(team);
		boolean race = end.getStringOr("kind", "").equals("race");
		float mid = d.width() / 2F, in = Style.easeBack(age / 10F), top = d.height() * 0.1F;
		d.fade(0, 0, d.width(), d.height() * 0.5F, 0xD006101A, 0x0006101A);
		Component title = race ? ShowView.t(team == 1 ? "race_won" : team == 0 ? "race_lost" : "race_over") : team < 0 ? ShowView.t("draw") : ShowView.t("won", ShowView.t("team." + team));
		d.at(mid, top + 8, 0.6F + 0.4F * in, () -> d.centeredShadowed(title, 0, -8, 2.4F, color));
		if (race && end.contains("time")) d.centeredShadowed(Component.literal(Style.time(end.getIntOr("time", 0))), mid, top + 24, 1.4F, Table.TEXT);
		CompoundTag best = end.getCompoundOrEmpty("best");
		String names = end.getStringOr("names" + team, "");
		boolean war = end.getStringOr("kind", "").equals("warlord") && team >= 0;
		if (war) d.centeredShadowed(names.isEmpty() ? WarView.t("computer") : Component.literal(names), mid, top + 22, 1.1F, Table.TEXT);
		if (war) {
			sums(d, end, age, mid, top + 38);
			return;
		}
		float y = top + (race || war ? 42 : 30);
		if (!best.isEmpty() && age > 12) {
			float o = Style.easeOut((age - 12) / 10F), w = 170, x = mid - w / 2;
			if (o > 0.4F) Table.plate(d, x, y + (1 - o) * 12, w, 38, race ? color : ShowView.team(best.getIntOr("team", 0)));
			if (o > 0.6F) {
				ShowView.face(d, best.getStringOr("face", ""), x + 7, y + 7, 24, -1);
				d.fitted(ShowView.t("best"), x + 38, y + 6, 0.7F, w - 44, Table.GOLD);
				d.fitted(ShowView.read(best, "name"), x + 38, y + 15, 0.95F, w - 44, Table.TEXT);
				d.fitted(ShowView.t("kills", best.getIntOr("kills", 0)), x + 38, y + 27, 0.7F, w - 44, Table.GREY);
			}
			y += 44;
		}
		List<CompoundTag> all = ShowView.list(end, "top");
		for (int i = 0; i < all.size(); i++) {
			if (age < 26 + i * 5) break;
			CompoundTag s = all.get(i);
			float o = Style.easeOut((age - 26 - i * 5) / 8F), w = 170, x = mid - w / 2 + (1 - o) * 30;
			d.round(x, y, w, 14, 2, Style.alpha(Table.BOARD, 0.94F * o));
			d.rect(x, y + 2, 2, 10, ShowView.team(s.getIntOr("team", 0)));
			d.text(Component.literal(i + 1 + "."), x + 6, y + 3.5F, 0.8F, Table.GREY);
			ShowView.face(d, s.getStringOr("face", ""), x + 18, y + 2, 10, -1);
			d.fitted(ShowView.read(s, "name"), x + 32, y + 3.5F, 0.8F, w - 62, Table.TEXT);
			d.item("iron_sword", x + w - 20, y + 7, 9);
			d.right(Component.literal(s.getIntOr("kills", 0) + ""), x + w - 4, y + 3.5F, 0.8F, Table.GOLD);
			y += 15;
		}
		back(d, age, mid);
	}

	private static void back(Draw d, int age, float mid) {
		d.centeredShadowed(ShowView.t("back_in", Math.max(0, 25 - age / 20)), mid, d.height() - 13, 0.85F, Table.GREY);
	}

	private static final String[] SUMS = {"kills", "coins", "flags", "bed", "dug", "shots"}, ICONS = {"iron_sword", "gold_ingot", "white_banner", "red_bed", "raw_iron", "fire_charge"};

	/** Both armies side by side, so that everybody sees where it was won, and the best of the bots below. */
	private static void sums(Draw d, CompoundTag end, int age, float mid, float y) {
		int[] red = end.getIntArray("sums0").orElse(new int[6]), blue = end.getIntArray("sums1").orElse(new int[6]);
		float w = Math.min(300, d.width() - 40), x = mid - w / 2, bar = w / 2 - 50;
		float o = Style.easeOut((age - 10) / 10F);
		if (o < 0.05F) return;
		Table.plate(d, x, y + (1 - o) * 14, w, 22 + 6 * 16, 0);
		for (int team = 0; team < 2; team++) {
			String names = end.getStringOr("names" + team, "");
			Component who = names.isEmpty() ? WarView.t("computer") : Component.literal(names);
			if (team == 0) d.fitted(who, x + 8, y + 6, 0.95F, w / 2 - 30, ShowView.team(0));
			else d.right(who, x + w - 8, y + 6, d.fit(who, 0.95F, w / 2 - 30), ShowView.team(1));
		}
		for (int i = 0; i < 6 && i < Math.min(red.length, blue.length); i++) {
			float grow = Style.easeOut((age - 16 - i * 4) / 14F), ry = y + 20 + i * 16;
			if (grow <= 0) break;
			int most = Math.max(1, Math.max(red[i], blue[i]));
			d.item(ICONS[i], mid, ry + 4.5F, 10);
			d.fittedCentered(WarView.t("sum." + SUMS[i]), mid, ry + 9.5F, 0.55F, 60, Table.GREY);
			d.rect(mid - 24 - bar, ry + 3, bar, 7, 0xFF05090D);
			d.rect(mid + 24, ry + 3, bar, 7, 0xFF05090D);
			d.rect(mid - 24 - bar * red[i] / most * grow, ry + 3, bar * red[i] / most * grow, 7, Style.alpha(ShowView.team(0), red[i] >= blue[i] ? 1 : 0.5F));
			d.rect(mid + 24, ry + 3, bar * blue[i] / most * grow, 7, Style.alpha(ShowView.team(1), blue[i] >= red[i] ? 1 : 0.5F));
			d.right(Component.literal(Integer.toString(Math.round(red[i] * grow))), mid - 27 - bar, ry + 3, 0.8F, red[i] >= blue[i] ? Table.TEXT : Table.GREY);
			d.text(Component.literal(Integer.toString(Math.round(blue[i] * grow))), mid + 27 + bar, ry + 3, 0.8F, blue[i] >= red[i] ? Table.TEXT : Table.GREY);
		}
		// The three best of them on a row of their own.
		List<CompoundTag> all = ShowView.list(end, "top");
		float cw = (w - 8) / 3, cy = y + 124;
		for (int i = 0; i < Math.min(3, all.size()); i++) {
			float in = Style.easeOut((age - 46 - i * 6) / 10F);
			if (in <= 0.05F) break;
			CompoundTag s = all.get(i);
			float cx = x + i * (cw + 4), at = cy + (1 - in) * 12;
			Table.plate(d, cx, at, cw, 30, ShowView.team(s.getIntOr("team", 0)));
			ShowView.face(d, s.getStringOr("face", ""), cx + 5, at + 5, 19, -1);
			d.fitted(i == 0 ? ShowView.t("best") : Component.literal(i + 1 + "."), cx + 28, at + 4, 0.65F, cw - 32, i == 0 ? Table.GOLD : Table.GREY);
			d.fitted(ShowView.read(s, "name"), cx + 28, at + 11, 0.8F, cw - 32, Table.TEXT);
			d.fitted(ShowView.t("kills", s.getIntOr("kills", 0)), cx + 28, at + 20, 0.65F, cw - 32, Table.GREY);
		}
		back(d, age, mid);
	}
}
