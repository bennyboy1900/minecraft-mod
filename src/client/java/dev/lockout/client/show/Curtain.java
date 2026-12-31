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
		int left = Math.max(0, 25 - age / 20);
		d.centeredShadowed(ShowView.t("back_in", left), mid, d.height() - 24, 0.85F, Table.GREY);
	}
}
