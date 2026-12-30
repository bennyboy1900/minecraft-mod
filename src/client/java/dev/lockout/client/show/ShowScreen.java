package dev.lockout.client.show;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Everybody who plays on the left, and the pockets, the job and the plan of one of them on the right. */
public final class ShowScreen extends BaseScreen {
	private static final float ROW = 17, SLOT = 18;
	private static final String[] SORTS = {"kills", "hp", "gear", "name"}, EMPTY = {"helmet", "chestplate", "leggings", "boots", "shield"};
	private static int sort, side = -1;
	private static boolean living;

	private record Row(int id, int team, boolean out, int skill, String face, String role, String name, String state, float hp, int kills, int deaths, float gear) {
	}

	private int selected;
	/** Only this one, because somebody has clicked on him. */
	private boolean alone;
	private float scroll, shown;
	private EditBox search;
	private String wanted = "";

	ShowScreen(int id) {
		super(ShowView.t("roster"));
		selected = id;
		alone = id >= 0;
		ClientMatch.send("show_look", "", id);
		ClientMatch.send("show_list", "", alone ? 0 : 1);
	}

	@Override
	protected void init() {
		search = new EditBox(font, 0, 0, 80, 14, Component.translatable("lockout.codex.search"));
		search.setHint(Component.translatable("lockout.codex.search").withColor(Style.MUTED));
		search.setMaxLength(24);
		search.setValue(wanted);
		search.setResponder(x -> {
			wanted = x;
			scroll = 0;
		});
		addRenderableWidget(search);
	}

	private static List<Row> rows() {
		CompoundTag tag = ShowView.list;
		int[] data = tag.getIntArray("data").orElse(new int[0]);
		var names = tag.getListOrEmpty("names");
		var states = tag.getListOrEmpty("states");
		var faces = tag.getListOrEmpty("faces");
		var roles = tag.getListOrEmpty("roles");
		List<Row> all = new ArrayList<>();
		for (int i = 0; i * 4 + 3 < data.length; i++) {
			int a = data[i * 4], c = data[i * 4 + 2], e = data[i * 4 + 3];
			all.add(new Row(i, a & 1, (a & 2) != 0, a >> 2 & 3, faces.getStringOr(a >> 4 & 255, ""), roles.getStringOr(a >> 12, ""), names.getStringOr(i, "?"), states.getStringOr(e & 255, "wait"), data[i * 4 + 1] / 100F, c & 4095, c >> 12, (e >> 8) / 100F));
		}
		return all;
	}

	@Override
	protected void draw() {
		float h = Math.min(330, height - 16), y = (height - h) / 2;
		if (alone) {
			search.setPosition(-200, 0);
			float w = Math.min(210, width - 16);
			detail(width / 2F - w / 2, Math.max(8, height / 2F - 118), w, 236);
			return;
		}
		float w = Math.min(640, width - 16), x = (width - w) / 2, right = Math.min(210, w * 0.42F);
		d.rect(x, y, w, h, Style.INK);
		d.rect(x, y, w, 1.5F, Style.GOLD);
		roster(x + 6, y + 6, w - right - 16, h - 12);
		detail(x + w - right - 4, y + 5, right, h - 10);
	}

	// ------------------------------------------------------------------ everybody

	private void roster(float x, float y, float w, float h) {
		List<Row> all = rows();
		int[] alive = new int[2];
		for (Row r : all) if (!r.out) alive[r.team]++;
		float bx = x;
		for (int i = -1; i < 2; i++) {
			int which = i;
			Component label = i < 0 ? ShowView.t("everybody") : ShowView.t("side", ShowView.race() ? ShowView.t(i == 0 ? "hunters" : "runners") : ShowView.t("team." + i), alive[i]);
			float bw = i < 0 ? 34 : 58;
			tab("side" + i, label, bx, y, bw, side == i, i < 0 ? Style.GOLD : ShowView.team(i), () -> side = which);
			bx += bw + 3;
		}
		tab("living", ShowView.t("living"), bx, y, Math.min(60, x + w - 5 - bx), living, Style.GOOD, () -> living = !living);
		y += 17;
		h -= 17;
		tab("sort", ShowView.t("sort", ShowView.t("sort." + SORTS[sort])), x, y, 95, false, Style.MUTED, () -> sort = (sort + 1) % SORTS.length);
		search.setWidth((int) (w - 103));
		search.setPosition((int) x + 98, (int) y);
		String text = wanted.strip().toLowerCase(Locale.ROOT);
		List<Row> rows = new ArrayList<>(all.stream().filter(r -> (side < 0 || r.team == side) && (!living || !r.out)
				&& (text.isEmpty() || (r.name + " " + role(r.role).getString() + " " + state(r).getString()).toLowerCase(Locale.ROOT).contains(text))).toList());
		Comparator<Row> how = switch (SORTS[sort]) {
			case "hp" -> Comparator.comparingDouble(r -> r.hp);
			case "gear" -> Comparator.comparingDouble(r -> -r.gear);
			case "name" -> Comparator.comparing(r -> r.name);
			default -> Comparator.comparingInt(r -> -r.kills);
		};
		rows.sort(Comparator.comparing(Row::out).thenComparing(how).thenComparingInt(Row::id));
		float top = y + 19, view = h - 19 - 12, full = rows.size() * ROW;
		scroll = Math.clamp(scroll, 0, Math.max(0, full - view));
		shown += (scroll - shown) * 0.4F;
		if (all.isEmpty()) d.centered(ShowView.t("loading"), x + w / 2, top + 30, 0.9F, Style.MUTED);
		boolean inside = d.g.mouseY() >= top && d.g.mouseY() < top + view;
		d.g.enableScissor((int) x, (int) top, (int) (x + w), (int) (top + view));
		for (int i = Math.max(0, (int) (shown / ROW)); i < rows.size(); i++) {
			float ry = top + i * ROW - shown;
			if (ry > top + view) break;
			row(rows.get(i), x, ry, w - 5, inside);
		}
		d.g.disableScissor();
		if (full > view) {
			d.rect(x + w - 2, top, 2, view, Style.CARD);
			d.rect(x + w - 2, top + shown / full * view, 2, Math.max(8, view * view / full), Style.MUTED);
		}
		d.fitted(ShowView.t("roster.how"), x + 2, y + h - 8, 0.7F, w - 4, Style.MUTED);
	}

	private void tab(String id, Component label, float x, float y, float w, boolean on, int color, Runnable action) {
		float o = widget(id, x, y, w, 14, b -> {
			UiSounds.click();
			action.run();
			scroll = 0;
		});
		d.rect(x, y, w, 14, on ? Style.mix(Style.CARD, color, 0.3F) : Style.mix(Style.CARD, Style.CARD_HOVER, o));
		d.frame(x, y, w, 14, on ? color : Style.LINE);
		d.fittedCentered(label, x + w / 2, y + 3.5F, 0.8F, w - 6, on ? 0xFFFFFFFF : Style.WARM);
	}

	private void row(Row r, float x, float y, float w, boolean inside) {
		int color = ShowView.team(r.team);
		float o = !inside ? 0 : widget("bot" + r.id, x, y, w, ROW, b -> {
			UiSounds.click();
			if (b < 0) {
				ClientMatch.send("show_go", "", r.id);
				onClose();
				return;
			}
			ShowView.star = new CompoundTag();
			selected = r.id;
			ClientMatch.send("show_look", "", r.id);
		});
		boolean on = r.id == selected;
		d.rect(x, y, w, ROW - 1, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, o));
		d.rect(x, y, 2, ROW - 1, r.out ? Style.LINE : color);
		if (on) d.frame(x, y, w, ROW - 1, Style.GOLD);
		ShowView.face(d, r.face, x + 5, y + 2, 12, r.out ? 0xFF606060 : -1);
		float name = w * 0.3F;
		d.fitted(Component.literal(r.name), x + 21, y + 2, 0.8F, name - 4, r.out ? Style.MUTED : Style.WARM);
		d.fitted(role(r.role), x + 21, y + 9.5F, 0.6F, name - 4, Style.MUTED);
		stars(r.skill, x + 21 + name, y + 5);
		float bx = x + 21 + name + 24, bw = w - (21 + name + 24) - 76;
		d.bar(bx, y + 4, bw, 3, r.hp, color);
		d.fitted(state(r), bx, y + 9, 0.6F, bw, r.out ? Style.BAD : Style.MUTED);
		d.right(Component.literal(r.out ? "†" : Math.round(r.hp * 100) + " %"), x + w - 47, y + 4.5F, 0.8F, r.out ? Style.BAD : Style.WARM);
		d.item("iron_chestplate", x + w - 39, y + 8, 9);
		d.text(Component.literal(Math.round(r.gear * 100) + ""), x + w - 33, y + 5, 0.7F, Style.WARM);
		d.item("iron_sword", x + w - 15, y + 8, 9);
		d.text(Component.literal("" + r.kills), x + w - 9, y + 5, 0.7F, r.kills > 0 ? Style.GOLD : Style.MUTED);
	}

	/** One to four little flames for easy to brutal. */
	private void stars(int skill, float x, float y) {
		for (int i = 0; i < 4; i++) d.rect(x + i * 5, y + 1, 4, 5, i <= skill ? new int[]{Style.GOOD, Style.GOLD, 0xFFFF9A3C, Style.BAD}[skill] : Style.LINE);
	}

	private static Component role(String id) {
		return ShowView.role(id);
	}

	private static Component state(Row r) {
		return ShowView.state(r.out ? "dead" : r.state);
	}

	// ------------------------------------------------------------------ one of them

	private void detail(float x, float y, float w, float h) {
		CompoundTag s = ShowView.star;
		d.rect(x, y, w, h, Style.PANEL);
		if (s.isEmpty() || s.getIntOr("id", -1) != selected) {
			d.wrapped(ShowView.t(selected < 0 ? "roster.pick" : "loading"), x + w / 2, y + h / 2 - 12, 0.85F, w - 30, Style.MUTED, true);
			return;
		}
		int color = ShowView.team(s.getIntOr("team", 0));
		boolean out = s.getBooleanOr("out", false);
		d.rect(x, y, w, 2, color);
		ShowView.face(d, s.getStringOr("face", ""), x + 7, y + 8, 28, out ? 0xFF606060 : -1);
		d.fitted(ShowView.read(s, "name"), x + 41, y + 8, 1, w - 70, Style.WARM);
		stars(s.getIntOr("skill", 0), x + w - 27, y + 8);
		String role = s.getStringOr("role", "");
		d.wrapped(ShowView.t(role.startsWith("mob:") ? "role.beast.desc" : "role." + role + ".desc"), x + 41, y + 19, 0.65F, w - 47, Style.MUTED, false);

		float life = s.getFloatOr("life", 0), most = Math.max(1, s.getFloatOr("most", 20)), hp = s.getFloatOr("hp", 0);
		d.bar(x + 7, y + 41, w - 14, 9, out ? 0 : hp, color);
		Component text = out ? ShowView.t("state.dead") : ShowView.t("life", Math.round(hp * 100), String.format(Locale.ROOT, "%.1f", life / 2), Math.round(most / 2));
		d.centeredShadowed(text, x + w / 2, y + 42, 0.8F, 0xFFFFFFFF);

		float ty = y + 55;
		line("compass", ShowView.t("plan"), ShowView.t("plan." + s.getStringOr("plan", "")), ShowView.t("plan." + s.getStringOr("plan", "") + ".desc"), x + 7, ty, w - 14);
		line("spyglass", ShowView.t("now"), ShowView.state(s.getStringOr("state", "wait")), null, x + 7, ty + 12, w - 14);
		Component mark = ShowView.read(s, "mark");
		line("target", ShowView.t("mark"), mark.getString().isEmpty() ? ShowView.t("nobody") : mark, null, x + 7, ty + 24, w - 14);
		int[] at = s.getIntArray("at").orElse(new int[3]);
		line("filled_map", ShowView.t("place"), ShowView.t("spot", at[0], at[1], at[2]), null, x + 7, ty + 36, w - 14);

		// Four numbers side by side.
		float ny = ty + 50, nw = (w - 14) / 4;
		number("iron_sword", ShowView.t("n.kills"), s.getIntOr("kills", 0) + "", x + 7, ny, nw);
		if (s.contains("dealt")) number("blaze_powder", ShowView.t("n.dealt"), Math.round(s.getIntOr("dealt", 0) / 2F) + "", x + 7 + nw, ny, nw);
		else number("skeleton_skull", ShowView.t("n.deaths"), s.getIntOr("deaths", 0) + "", x + 7 + nw, ny, nw);
		number("iron_chestplate", ShowView.t("n.armor"), s.getIntOr("armor", 0) + "", x + 7 + 2 * nw, ny, nw);
		number("anvil", ShowView.t("n.gear"), Math.round(s.getFloatOr("gear", 0) * 100) + " %", x + 7 + 3 * nw, ny, nw);

		pockets(s, x + w / 2 - SLOT * 4.5F, ny + 25);
		float by = y + h - 18, bw = (w - 14 - 4) / 2;
		if (alone) {
			float third = (w - 14 - 8) / 3;
			button("go", ShowView.t("follow"), x + 7, by, third, 14, color, () -> go(false));
			button("in", ShowView.t("inside"), x + 11 + third, by, third, 14, color, () -> go(true));
			button("all", ShowView.t("all"), x + 15 + 2 * third, by, third, 14, Style.GOLD, () -> {
				alone = false;
				ClientMatch.send("show_list", "", 1);
			});
		} else {
			button("go", ShowView.t("follow"), x + 7, by, bw, 14, color, () -> go(false));
			button("in", ShowView.t("inside"), x + 11 + bw, by, bw, 14, color, () -> go(true));
		}
	}

	private void go(boolean inside) {
		ClientMatch.send("show_go", inside ? "in" : "", selected);
		onClose();
	}

	private void line(String icon, Component what, Component value, Component more, float x, float y, float w) {
		if (more != null) widget("line_" + icon, x, y, w, 11, b -> {
		}, value, more.copy().withColor(Style.MUTED));
		d.item(icon, x + 5, y + 5, 9);
		d.text(what, x + 13, y + 2, 0.75F, Style.MUTED);
		d.fitted(value, x + 58, y + 2, 0.75F, w - 58, Style.WARM);
	}

	private void number(String icon, Component what, String value, float x, float y, float w) {
		d.rect(x + 1, y, w - 2, 20, Style.CARD);
		d.item(icon, x + 8, y + 7, 9);
		d.fitted(Component.literal(value), x + 14, y + 3, 0.9F, w - 16, Style.WARM);
		d.fittedCentered(what, x + w / 2, y + 13, 0.55F, w - 4, Style.MUTED);
	}

	private void pockets(CompoundTag s, float x, float y) {
		var ops = minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		ItemStack[] over = {ItemStack.EMPTY};
		List<CompoundTag> worn = ShowView.list(s, "worn");
		for (int i = 0; i < 6 && i < worn.size(); i++) {
			ItemStack stack = worn.get(i).contains("i") ? ItemStack.CODEC.parse(ops, worn.get(i).get("i")).result().orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
			float sx = x + i * SLOT + (i > 3 ? 14 : 0) + (i > 4 ? 14 : 0);
			slot(stack, sx, y, i < 5 ? EMPTY[i] : null, i == 5, over);
		}
		var items = s.getListOrEmpty("items");
		for (int i = 0; i < 27; i++) {
			ItemStack stack = i < items.size() ? ItemStack.CODEC.parse(ops, items.get(i)).result().orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
			slot(stack, x + i % 9 * SLOT, y + SLOT + 3 + i / 9 * SLOT, null, false, over);
		}
		if (items.size() > 27) d.right(ShowView.t("more", items.size() - 27), x + 9 * SLOT, y + 6, 0.65F, Style.MUTED);
		if (!over[0].isEmpty()) d.g.setTooltipForNextFrame(font, over[0], d.g.mouseX(), d.g.mouseY());
	}

	private void slot(ItemStack stack, float x, float y, String empty, boolean hand, ItemStack[] over) {
		boolean hit = d.g.mouseX() >= x && d.g.mouseX() < x + SLOT && d.g.mouseY() >= y && d.g.mouseY() < y + SLOT;
		d.rect(x + 0.5F, y + 0.5F, SLOT - 1, SLOT - 1, hit ? 0xFF3A3E48 : 0xFF23262D);
		if (hand) d.frame(x + 0.5F, y + 0.5F, SLOT - 1, SLOT - 1, Style.GOLD);
		if (stack.isEmpty()) {
			if (empty != null) d.g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, net.minecraft.resources.Identifier.withDefaultNamespace("container/slot/" + empty), (int) x + 1, (int) y + 1, 16, 16);
			return;
		}
		d.g.item(stack, (int) x + 1, (int) y + 1);
		d.g.itemDecorations(font, stack, (int) x + 1, (int) y + 1);
		if (hit) over[0] = stack;
	}

	// ------------------------------------------------------------------ keys

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft.options.keyInventory.matches(event) && !search.isFocused()) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * ROW * 3;
		return true;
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
