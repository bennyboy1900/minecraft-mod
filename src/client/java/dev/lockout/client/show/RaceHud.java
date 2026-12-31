package dev.lockout.client.show;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Table;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The clock of the run and how far everybody has come, split by split. */
final class RaceHud {
	static final List<String> SPLITS = List.of("tools", "iron", "portal", "nether", "rods", "strong", "end", "dragon");

	private RaceHud() {
	}

	static String icon(String split) {
		return switch (split) {
			case "tools" -> "stone_pickaxe";
			case "iron" -> "iron_ingot";
			case "portal" -> "obsidian";
			case "nether" -> "netherrack";
			case "rods" -> "blaze_rod";
			case "strong" -> "ender_eye";
			case "end" -> "end_portal_frame";
			default -> "dragon_head";
		};
	}

	static void draw(Draw d) {
		CompoundTag data = ShowView.data();
		float w = 118, mid = d.width() / 2F, x = mid - w / 2, y = 5;
		Table.plate(d, x, y - 1, w, 21, ShowView.BLUE);
		d.item("clock", x + 12, y + 9.5F, 13);
		d.text(Component.literal(Style.time(ClientMatch.running)), x + 24, y + 5, 1.3F, Table.TEXT);
		CompoundTag red = data.getCompoundOrEmpty("red");
		if (red.getIntOr("all", 0) > 0) {
			d.item("iron_sword", x + w - 24, y + 9.5F, 10);
			d.right(Component.literal(red.getIntOr("kills", 0) + ""), x + w - 6, y + 6, 0.95F, ShowView.RED);
		}
		int pace = data.getIntOr("pace", 3);
		if (pace != 3) ShowView.pace(d, mid, y + 22, pace);

		float pw = 132, px = d.width() - pw - 5, py = 5;
		List<CompoundTag> runs = ShowView.list(data, "runs");
		for (int i = 0; i < runs.size(); i++) {
			CompoundTag r = runs.get(i);
			boolean out = r.getBooleanOr("out", false), wide = runs.size() < 4;
			float h = wide ? 45 : 27;
			if (py + h > d.height() * 0.72F) break;
			Table.plate(d, px, py, pw, h, out ? 0 : ShowView.BLUE);
			ShowView.face(d, r.getStringOr("face", ""), px + 5, py + 3, 10, out ? 0xFF606060 : -1);
			d.fitted(ShowView.read(r, "name"), px + 18, py + 4, 0.75F, pw - 46, out ? Table.GREY : Table.TEXT);
			d.right(Component.literal(out ? "†" : Math.round(r.getFloatOr("hp", 0) * 100) + " %"), px + pw - 4, py + 4, 0.75F, Table.TEXT);
			CompoundTag splits = r.getCompoundOrEmpty("splits");
			float sw = (pw - 8) / SPLITS.size();
			String last = null;
			for (int k = 0; k < SPLITS.size(); k++) {
				String id = SPLITS.get(k);
				boolean done = splits.contains(id);
				if (done) last = id;
				d.rect(px + 5 + k * sw, py + 15, sw - 1.5F, 10, done ? 0xFF1C4A2C : Table.HOLE);
				d.item(icon(id), px + 4.5F + k * sw + sw / 2, py + 20, 9);
				if (!done) d.rect(px + 5 + k * sw, py + 15, sw - 1.5F, 10, 0xA00B141B);
			}
			if (wide) {
				Component now = ShowView.state(r.getStringOr("state", "wait"));
				d.fitted(now, px + 5, py + 27.5F, 0.7F, pw - 10, ShowView.BLUE);
				if (last != null) d.fitted(ShowView.t("split_at", ShowView.t("split." + last), Style.time(splits.getIntOr(last, 0))), px + 5, py + 35.5F, 0.65F, pw - 10, Table.GREY);
			}
			py += h + 4;
		}
	}
}
