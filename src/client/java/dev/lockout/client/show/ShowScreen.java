package dev.lockout.client.show;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Table;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A shelf with everybody who plays, like the one with the crates. Whoever is taken from it stands there in person, with his plan and his pockets. */
public final class ShowScreen extends Table {
	private static final float CELL = 25;
	private static final String[] SORTS = {"kills", "hp", "gear", "name"}, EMPTY = {"helmet", "chestplate", "leggings", "boots", "shield"};
	private static final int[] FLAMES = {0xFF5BD65B, GOLD, 0xFFFF9A3C, RED};
	private static int sort, side = -1;
	private static boolean living;

	private record Row(int id, int team, boolean out, int skill, String face, String role, String name, String state, float hp, int kills, int deaths, float gear) {
	}

	/** Nobody is -1, then the shelf is open. */
	private int selected;
	private float kept;
	/** In the order of the shelf, for the arrows. */
	private List<Row> rows = List.of();
	private final Figure figure = new Figure();
	private ItemStack pointed = ItemStack.EMPTY;

	ShowScreen(int id) {
		super(ShowView.t("roster"), "chest");
		selected = id;
		ClientMatch.send("show_look", "", id);
		ClientMatch.send("show_list", "", 1);
	}

	@Override
	protected Component corner() {
		return Component.literal(Style.time(ClientMatch.running));
	}

	private void refresh() {
		CompoundTag tag = ShowView.list;
		int[] data = tag.getIntArray("data").orElse(new int[0]);
		var names = tag.getListOrEmpty("names");
		var states = tag.getListOrEmpty("states");
		var faces = tag.getListOrEmpty("faces");
		var roles = tag.getListOrEmpty("roles");
		String text = query.strip().toLowerCase(Locale.ROOT);
		List<Row> all = new ArrayList<>();
		for (int i = 0; i * 4 + 3 < data.length; i++) {
			int a = data[i * 4], c = data[i * 4 + 2], e = data[i * 4 + 3];
			Row r = new Row(i, a & 1, (a & 2) != 0, a >> 2 & 3, faces.getStringOr(a >> 4 & 255, ""), roles.getStringOr(a >> 12, ""), names.getStringOr(i, "?"), states.getStringOr(e & 255, "wait"), data[i * 4 + 1] / 100F, c & 4095, c >> 12, (e >> 8) / 100F);
			if (side >= 0 && r.team != side || living && r.out) continue;
			if (!text.isEmpty() && !(r.name + " " + ShowView.role(r.role).getString() + " " + state(r).getString()).toLowerCase(Locale.ROOT).contains(text)) continue;
			all.add(r);
		}
		Comparator<Row> how = switch (SORTS[sort]) {
			case "hp" -> Comparator.comparingDouble(r -> r.hp);
			case "gear" -> Comparator.comparingDouble(r -> -r.gear);
			case "name" -> Comparator.comparing(r -> r.name);
			default -> Comparator.comparingInt(r -> -r.kills);
		};
		all.sort(Comparator.comparing(Row::out).thenComparing(how).thenComparingInt(Row::id));
		rows = all;
	}

	private static Component state(Row r) {
		return ShowView.state(r.out ? "dead" : r.state);
	}

	@Override
	protected void table() {
		refresh();
		pointed = ItemStack.EMPTY;
		if (selected < 0) shelf();
		else person();
		if (!pointed.isEmpty()) d.g.setTooltipForNextFrame(font, pointed, d.g.mouseX(), d.g.mouseY());
	}

	private void take(int id) {
		if (selected < 0) kept = scroll;
		selected = id;
		if (id < 0) scroll = shown = kept;
		ShowView.star = new CompoundTag();
		ClientMatch.send("show_look", "", id);
	}

	// ------------------------------------------------------------------ everybody

	private void shelf() {
		// Two armies as two bars. A click leaves only this one on the shelf.
		float half = (W - 2 * LEFT - 6) / 2;
		for (int i = 0; i < 2; i++) {
			CompoundTag t = ShowView.data().getCompoundOrEmpty(i == 0 ? "red" : "blue");
			int team = i, color = ShowView.team(i), all = t.getIntOr("all", 0), alive = t.getIntOr("alive", 0);
			float x = LEFT + i * (half + 6), hp = t.getFloatOr("hp", 0);
			boolean on = side == i, off = side >= 0 && !on;
			float o = widget("side" + i, x, TOP, half, 31, b -> {
				UiSounds.click();
				side = side == team ? -1 : team;
				scroll = 0;
			});
			d.round(x, TOP, half, 31, 3, Style.mix(on ? Style.mix(BOARD, color, 0.18F) : BOARD, HOT, o * 0.7F));
			Component name = ShowView.race() ? ShowView.t(i == 0 ? "hunters" : "runners") : ShowView.t("team." + i);
			d.fitted(name, x + 8, TOP + 6, 1.1F, 80, off ? GREY : color);
			Component count = ShowView.t("alive_of", alive, all);
			d.right(count, x + half - 8, TOP + 7, 0.95F, off ? GREY : TEXT);
			d.round(x + 8, TOP + 19, half - 16, 6, 1, HOLE);
			d.round(x + 8, TOP + 19, Math.max(0, (half - 16) * Math.clamp(hp, 0, 1)), 6, 1, off ? Style.mix(BOARD, color, 0.5F) : color);
		}
		float y = TOP + 36;
		search(LEFT, y, 130);
		float x = LEFT + 135;
		for (int i = 0; i < SORTS.length; i++) {
			int which = i;
			pill("sort" + i, ShowView.t("sort." + SORTS[i]), x, y, 48, 17, sort == i, GOLD, () -> {
				sort = which;
				scroll = 0;
			}, ShowView.t("sort", ShowView.t("sort." + SORTS[i])));
			x += 50;
		}
		pill("living", ShowView.t("living"), W - LEFT - 76, y, 76, 17, living, GREEN, () -> {
			living = !living;
			scroll = 0;
		});

		float gy = y + 22, gh = H - gy - 8, gw = W - 2 * LEFT;
		board(LEFT, gy, gw, gh);
		if (rows.isEmpty()) {
			d.centered(ShowView.t(ShowView.list.isEmpty() ? "loading" : "nobody_here"), W / 2, gy + gh / 2 - 4, 1, GREY);
			return;
		}
		// Few of them get big cards.
		int n = rows.size(), columns = n <= 3 ? 3 : n <= 8 ? 4 : 6, lines = (n + columns - 1) / columns;
		float room = gw - 8 - (n > columns * 2 ? 7 : 0), cw = room / columns, ch = n <= 4 ? gh - 8 : (gh - 8) / 2;
		float from = view(LEFT + 4, gy + 4, gw - 8, gh - 8, lines * ch);
		boolean inside = over(LEFT + 4, gy + 4, room, gh - 8);
		for (int i = (int) (from / ch) * columns; i < n; i++) {
			float cy = gy + 4 + i / columns * ch - from;
			if (cy > gy + gh - 4) break;
			float in = Style.easeBack((age - 0.05F - i % 12 * 0.02F) / 0.3F);
			card(rows.get(i), LEFT + 4 + i % columns * cw, cy, cw, ch, inside, in, n <= 4);
		}
		d.g.disableScissor();
	}

	private void card(Row r, float x, float y, float w, float h, boolean inside, float in, boolean great) {
		int color = r.out ? 0xFF4B5C68 : ShowView.team(r.team);
		float o = !inside ? 0 : widget("bot" + r.id, x + 1.5F, y + 1.5F, w - 3, h - 3, b -> {
			UiSounds.click();
			if (b > 0) take(r.id);
			else {
				ClientMatch.send("show_go", "", r.id);
				onClose();
			}
		});
		hole(x + 1.5F, y + 1.5F, w - 3, h - 3, o, Style.alpha(color, 0.6F + 0.4F * o));
		int size = great ? 48 : h > 60 ? 28 : 20;
		float mid = x + w / 2, s = size * Math.max(0.1F, in) * (1 + 0.08F * o), fy = y + (great ? 34 : 7 + size / 2F);
		d.fade(x + 3, y + 3, w - 6, h * 0.55F, Style.alpha(color, 0.05F + 0.16F * o), Style.alpha(color, 0));
		d.at(mid, fy, s / size, () -> ShowView.face(d, r.face, -size / 2F, -size / 2F, size, r.out ? 0xFF606060 : -1));
		if (r.kills > 0) {
			Component k = Component.literal("" + r.kills);
			d.item("iron_sword", x + w - 10 - font.width(k) * 0.85F, y + 9, 9);
			d.right(k, x + w - 5, y + 5.5F, 0.85F, GOLD);
		}
		flames(r.skill, x + 6, y + 6, 2.5F, r.out);
		float ty = great ? y + 64 : y + 10 + size;
		d.fittedCentered(Component.literal(r.name), mid, ty, great ? 1.2F : 0.9F, w - 10, r.out ? GREY : TEXT);
		d.fittedCentered(r.out ? ShowView.state("dead") : great ? state(r) : ShowView.role(r.role), mid, ty + (great ? 14 : 10), great ? 0.9F : 0.75F, w - 10, r.out ? RED : GREY);
		float by = y + h - (great ? 16 : 9.5F), bh = great ? 6 : 3;
		if (great) d.centered(Component.literal(Math.round(r.hp * 100) + " %"), mid, by - 11, 0.9F, r.out ? GREY : TEXT);
		d.rect(x + 7, by, w - 14, bh, 0xFF05090D);
		d.rect(x + 7, by, (w - 14) * Math.clamp(r.hp, 0, 1), bh, r.hp < 0.3F ? GOLD : color);
	}

	/** One to four little lights for easy to brutal. */
	private void flames(int skill, float x, float y, float size, boolean out) {
		for (int i = 0; i < 4; i++) d.rect(x, y + (3 - i) * (size + 1), size, size, i <= skill ? out ? 0xFF4B5C68 : FLAMES[skill] : 0xFF1E3040);
	}

	// ------------------------------------------------------------------ one of them

	private void arrow(String id, String sign, float x, float y, Runnable action) {
		float o = widget(id, x, y, 16, 15, b -> {
			UiSounds.click();
			action.run();
		});
		d.round(x, y, 16, 15, 2, Style.mix(HOLE, 0xFF2A475C, o));
		d.centered(Component.literal(sign), x + 8, y + 4, 1, TEXT);
	}

	private void turn(int by) {
		if (rows.isEmpty()) return;
		int now = 0;
		for (int i = 0; i < rows.size(); i++) if (rows.get(i).id == selected) now = i;
		take(rows.get(Math.floorMod(now + by, rows.size())).id);
	}

	private void person() {
		CompoundTag s = ShowView.star;
		boolean there = !s.isEmpty() && s.getIntOr("id", -1) == selected;
		float lw = 124, h = H - TOP - 10;
		board(LEFT, TOP, lw, h);
		float x = LEFT + lw + 6, w = W - LEFT - x;
		if (!there) {
			board(x, TOP, w, h);
			d.centered(ShowView.t("loading"), x + w / 2, TOP + h / 2 - 4, 1, GREY);
			arrows(lw);
			return;
		}
		int color = ShowView.team(s.getIntOr("team", 0));
		boolean out = s.getBooleanOr("out", false);
		String role = s.getStringOr("role", ""), face = s.getStringOr("face", "");
		var ops = minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		List<ItemStack> worn = new ArrayList<>();
		for (CompoundTag t : ShowView.list(s, "worn")) worn.add(t.contains("i") ? ItemStack.CODEC.parse(ops, t.get("i")).result().orElse(ItemStack.EMPTY) : ItemStack.EMPTY);

		// He himself, and the two ways to him.
		float fy = TOP + 24, fh = 92;
		hole(LEFT + 6, fy, lw - 12, fh, 0, out ? 0xFF4B5C68 : color);
		d.fade(LEFT + 7, fy + fh * 0.35F, lw - 14, fh * 0.65F - 3, Style.alpha(color, 0), Style.alpha(color, out ? 0.05F : 0.22F));
		if (!open() || !figure.draw(d, face, worn, out, left + (LEFT + 7) * scale, top + (fy + 1) * scale, (lw - 14) * scale, (fh - 4) * scale)) ShowView.face(d, face, LEFT + lw / 2 - 24, fy + 20, 48, out ? 0xFF606060 : -1);
		flames(s.getIntOr("skill", 0), LEFT + 11, fy + 6, 4, out);
		d.fittedCentered(ShowView.read(s, "name"), LEFT + lw / 2, fy + fh + 6, 1.05F, lw - 14, TEXT);
		float life = s.getFloatOr("life", 0), most = Math.max(1, s.getFloatOr("most", 20)), hp = out ? 0 : s.getFloatOr("hp", 0);
		float by = fy + fh + 19;
		d.round(LEFT + 8, by, lw - 16, 11, 1, HOLE);
		d.round(LEFT + 8, by, (lw - 16) * Math.clamp(hp, 0, 1), 11, 1, Style.mix(color, 0xFF000000, 0.15F));
		d.centeredShadowed(out ? ShowView.state("dead") : ShowView.t("hearts", String.format(Locale.ROOT, "%.1f", life / 2), Math.round(most / 2)), LEFT + lw / 2, by + 2, 0.9F, 0xFFFFFFFF);
		big("go", ShowView.t("follow"), LEFT + 8, by + 18, lw - 16, 24, GREEN, () -> go(false));
		pill("in", ShowView.t("inside"), LEFT + 8, by + 48, lw - 16, 18, false, color, () -> go(true));
		arrows(lw);

		// What he is up to.
		board(x, TOP, w, 98);
		d.fitted(ShowView.role(role), x + 9, TOP + 8, 1.2F, w - 18, color);
		d.wrapped(ShowView.t(role.startsWith("mob:") ? "role.beast.desc" : "role." + role + ".desc"), x + 9, TOP + 22, 0.8F, w - 18, GREY, false);
		String plan = s.getStringOr("plan", "");
		Component mark = ShowView.read(s, "mark");
		float third = (w - 18 - 8) / 3;
		fact("compass", ShowView.t("plan"), ShowView.t("plan." + plan), x + 9, TOP + 42, third, ShowView.t("plan." + plan), ShowView.t("plan." + plan + ".desc").copy().withColor(GREY));
		fact("spyglass", ShowView.t("now"), ShowView.state(out ? "dead" : s.getStringOr("state", "wait")), x + 13 + third, TOP + 42, third);
		fact("target", ShowView.t("mark"), mark.getString().isEmpty() ? ShowView.t("nobody") : mark, x + 17 + 2 * third, TOP + 42, third);
		float quarter = (w - 18) / 4;
		number("iron_sword", ShowView.t("n.kills"), "" + s.getIntOr("kills", 0), x + 9, TOP + 73, quarter);
		if (s.contains("dealt")) number("blaze_powder", ShowView.t("n.dealt"), "" + Math.round(s.getIntOr("dealt", 0) / 2F), x + 9 + quarter, TOP + 73, quarter);
		else number("skeleton_skull", ShowView.t("n.deaths"), "" + s.getIntOr("deaths", 0), x + 9 + quarter, TOP + 73, quarter);
		number("iron_chestplate", ShowView.t("n.armor"), "" + s.getIntOr("armor", 0), x + 9 + 2 * quarter, TOP + 73, quarter);
		number("anvil", ShowView.t("n.gear"), Math.round(s.getFloatOr("gear", 0) * 100) + " %", x + 9 + 3 * quarter, TOP + 73, quarter);

		// What he has with him: what he wears on the left, his bag beside it.
		float py = TOP + 104, ph = h - 104;
		board(x, py, w, ph);
		d.text(ShowView.t("wears"), x + 9, py + 7, 0.9F, GREY);
		float bx = x + w - 9 - 9 * 22.5F + 0.5F;
		d.text(ShowView.t("bag"), bx, py + 7, 0.9F, GREY);
		for (int i = 0; i < 6; i++) slot(i < worn.size() ? worn.get(i) : ItemStack.EMPTY, x + 8 + i % 2 * CELL, py + 19 + i / 2 * CELL, CELL, i < 5 ? EMPTY[i] : null, i == 5);
		var items = s.getListOrEmpty("items");
		if (items.size() > 36) d.right(ShowView.t("more", items.size() - 36), x + w - 9, py + 7, 0.85F, GREY);
		for (int i = 0; i < 36; i++) slot(i < items.size() ? ItemStack.CODEC.parse(ops, items.get(i)).result().orElse(ItemStack.EMPTY) : ItemStack.EMPTY, bx + i % 9 * 22.5F, py + 17 + i / 9 * 22.5F, 22.5F, null, false);
	}

	private void arrows(float lw) {
		arrow("shelf", "«", LEFT + 6, TOP + 5, () -> take(-1));
		arrow("before", "‹", LEFT + lw - 40, TOP + 5, () -> turn(-1));
		arrow("next", "›", LEFT + lw - 22, TOP + 5, () -> turn(1));
		d.fitted(ShowView.t("everybody"), LEFT + 26, TOP + 9, 0.95F, 50, GREY);
	}

	private void go(boolean inside) {
		ClientMatch.send("show_go", inside ? "in" : "", selected);
		onClose();
	}

	private void fact(String icon, Component what, Component value, float x, float y, float w, Component... lines) {
		float o = widget("fact_" + icon, x, y, w, 26, b -> {
		}, lines.length > 0 ? lines : new Component[]{value});
		hole(x, y, w, 26, o, 0);
		d.item(icon, x + 11, y + 13, 13);
		d.fitted(what, x + 21, y + 4.5F, 0.75F, w - 24, GREY);
		d.fitted(value, x + 21, y + 13.5F, 0.95F, w - 24, TEXT);
	}

	private void number(String icon, Component what, String value, float x, float y, float w) {
		d.item(icon, x + 7, y + 9, 12);
		d.fitted(Component.literal(value), x + 16, y + 1, 1.2F, w - 18, TEXT);
		d.fitted(what, x + 16, y + 12.5F, 0.7F, w - 18, GREY);
	}

	private void slot(ItemStack stack, float x, float y, float size, String empty, boolean hand) {
		boolean hit = over(x, y, size, size);
		d.rect(x + 0.5F, y + 0.5F, size - 1, size - 1, hit ? HOT : HOLE);
		if (hand) d.rect(x + 0.5F, y + size - 2, size - 1, 1.5F, GREEN);
		if (stack.isEmpty()) {
			if (empty != null) d.at(x + size / 2, y + size / 2, 1, () -> d.g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, net.minecraft.resources.Identifier.withDefaultNamespace("container/slot/" + empty), -8, -8, 16, 16));
			return;
		}
		thing(stack, x + size / 2, y + size / 2, hit ? 18 : 16);
		if (hit) pointed = stack;
	}

	// ------------------------------------------------------------------ keys

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (selected >= 0 && (event.isLeft() || event.isRight())) {
			turn(event.isLeft() ? -1 : 1);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ShowView.on() || !ClientMatch.state.isPlaying()) onClose();
	}

	@Override
	public void removed() {
		super.removed();
		ClientMatch.send("show_look", "", -1);
		ClientMatch.send("show_list", "", 0);
	}
}
