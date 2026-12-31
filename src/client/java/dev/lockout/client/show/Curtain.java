package dev.lockout.client.show;

import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Who has won, who did most for it, and how long until the lobby. */
final class Curtain {
	private Curtain() {
	}

	static void draw(Draw d, CompoundTag end, int age) {
		int team = end.getIntOr("team", -1), color = team < 0 ? Style.GOLD : ShowView.team(team);
		boolean race = end.getStringOr("kind", "").equals("race");
		float mid = d.width() / 2F, in = Style.easeBack(age / 10F), top = d.height() * 0.1F;
		d.fade(0, 0, d.width(), d.height() * 0.5F, 0xC80B0C0F, 0x000B0C0F);
		Component title = race ? ShowView.t(team == 1 ? "race_won" : team == 0 ? "race_lost" : "race_over") : team < 0 ? ShowView.t("draw") : ShowView.t("won", ShowView.t("team." + team));
		d.at(mid, top + 8, 0.6F + 0.4F * in, () -> d.centeredShadowed(title, 0, -8, 2.4F, color));
		if (race && end.contains("time")) d.centeredShadowed(Component.literal(Style.time(end.getIntOr("time", 0))), mid, top + 24, 1.4F, Style.WARM);
		CompoundTag best = end.getCompoundOrEmpty("best");
		float y = top + (race ? 42 : 30);
		if (!best.isEmpty() && age > 12) {
			float o = Style.easeOut((age - 12) / 10F), w = 170, x = mid - w / 2;
			d.plate(x, y + (1 - o) * 12, w, 38, race ? color : ShowView.team(best.getIntOr("team", 0)), o);
			if (o > 0.6F) {
				ShowView.face(d, best.getStringOr("face", ""), x + 7, y + 7, 24, -1);
				d.fitted(ShowView.t("best"), x + 38, y + 6, 0.7F, w - 44, Style.GOLD);
				d.fitted(ShowView.read(best, "name"), x + 38, y + 15, 0.95F, w - 44, Style.WARM);
				d.fitted(ShowView.t("kills", best.getIntOr("kills", 0)), x + 38, y + 27, 0.7F, w - 44, Style.MUTED);
			}
			y += 44;
		}
		List<CompoundTag> all = ShowView.list(end, "top");
		for (int i = 0; i < all.size(); i++) {
			if (age < 26 + i * 5) break;
			CompoundTag s = all.get(i);
			float o = Style.easeOut((age - 26 - i * 5) / 8F), w = 170, x = mid - w / 2 + (1 - o) * 30;
			d.rect(x, y, w, 14, Style.alpha(Style.PANEL, o));
			d.rect(x, y, 2, 14, ShowView.team(s.getIntOr("team", 0)));
			d.text(Component.literal(i + 1 + "."), x + 6, y + 3.5F, 0.8F, Style.MUTED);
			ShowView.face(d, s.getStringOr("face", ""), x + 18, y + 2, 10, -1);
			d.fitted(ShowView.read(s, "name"), x + 32, y + 3.5F, 0.8F, w - 62, Style.WARM);
			d.item("iron_sword", x + w - 20, y + 7, 9);
			d.right(Component.literal(s.getIntOr("kills", 0) + ""), x + w - 4, y + 3.5F, 0.8F, Style.GOLD);
			y += 15;
		}
		int left = Math.max(0, 25 - age / 20);
		d.centeredShadowed(ShowView.t("back_in", left), mid, d.height() - 24, 0.85F, Style.MUTED);
	}
}
