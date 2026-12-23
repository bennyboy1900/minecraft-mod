package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.hud.MarketHud;
import dev.lockout.client.market.MarketClient;
import dev.lockout.core.Market;
import dev.lockout.core.MarketDef;
import dev.lockout.market.Goods;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The market itself: sell, buy, the shop with its special items, and what is going on in the world. */
public class MarketScreen extends BaseScreen {
	private static final String[] TABS = {"sell", "buy", "shop", "news"};
	private static final String[] TAB_ICONS = {"gold_ingot", "chest", "emerald", "bell"};
	private static final String[] CATEGORIES = {"ores", "stone", "wood", "nature", "food", "mobs", "nether", "ocean", "end"};
	private static final String[] CATEGORY_ICONS = {"raw_iron", "stone", "oak_log", "wheat", "apple", "bone", "netherrack", "cod", "end_stone"};
	private static final String[] KINDS = {"special", "service", "goods", "book"};
	private static final String[] KIND_ICONS = {"lockout:star_pickaxe", "paper", "bread", "enchanted_book"};
	private static final int[] AMOUNTS = {1, 16, 64};

	/** One line of the sell page: everything of a kind, or a single tool. */
	private record Line(String id, ItemStack icon, int count, int slot, double all) {
	}

	private static String tab = "sell";
	private static String category = "ores";
	private static String kind = "special";
	private static String chosen = "";
	private float scroll;
	private float x;
	private float w;
	private float top;
	private float bottom;

	public MarketScreen() {
		super(Component.translatable("lockout.mode.market"));
	}

	@Override
	protected void draw() {
		w = Math.min(440, width - 12);
		x = width / 2F - w / 2;
		top = 36;
		bottom = height - 10;
		if (MarketClient.market == null) return;
		float tw = (w - 108) / TABS.length;
		for (int i = 0; i < TABS.length; i++) {
			String id = TABS[i];
			boolean on = id.equals(tab);
			float over = widget("tab_" + id, x + i * tw, 10, tw - 3, 20, b -> open(id));
			d.card(x + i * tw, 10, tw - 3, 20, on ? 1 : over, Style.GOLD, 1);
			d.rect(x + i * tw, 28.5F, tw - 3, 1.5F, on ? Style.GOLD : Style.LINE);
			d.item(TAB_ICONS[i], x + i * tw + 11, 20, 13);
			d.fitted(Component.translatable("lockout.market.tab." + id), x + i * tw + 21, 16, 0.95F, tw - 28, on ? Style.GOLD : Style.WARM);
		}
		d.rect(x + w - 105, 10, 105, 20, Style.PANEL);
		d.item("gold_ingot", x + w - 94, 20, 13);
		Component coins = Component.literal(MarketHud.coins(MarketClient.coins()));
		d.right(coins, x + w - 6, 15, d.fit(coins, 1.3F, 74), Style.GOLD);
		switch (tab) {
			case "buy" -> buy();
			case "shop" -> shop();
			case "news" -> news();
			default -> sell();
		}
	}

	private void open(String id) {
		UiSounds.click();
		tab = id;
		scroll = 0;
	}

	/** Widgets only react where the scrolled list can be seen. */
	private float inside(String id, float ix, float iy, float iw, float ih, Panel.Click action, Component... lines) {
		if (d.g.mouseY() < listTop() || d.g.mouseY() >= bottom) return 0;
		return widget(id, ix, iy, iw, ih, action, lines);
	}

	private float listTop() {
		return tab.equals("buy") || tab.equals("shop") ? top + 20 : top;
	}

	private void small(String id, Component label, float bx, float by, float bw, float bh, int accent, boolean enabled, Runnable action, Component... lines) {
		float over = inside(id, bx, by, bw, bh, b -> {
			if (!enabled) {
				UiSounds.play(dev.lockout.Sounds.DENY, 1, 0.6F);
				return;
			}
			action.run();
		}, lines);
		d.card(bx, by, bw, bh, enabled ? over : 0, accent, 1);
		d.rect(bx, by + bh - 1.5F, bw, 1.5F, enabled ? accent : Style.LINE);
		d.fittedCentered(label, bx + bw / 2, by + bh / 2 - 4, 0.85F, bw - 5, enabled ? Style.WARM : 0xFF6D707A);
	}

	private void clip(float height, Runnable content) {
		scroll = Math.clamp(scroll, 0, Math.max(0, height - (bottom - listTop())));
		d.g.enableScissor((int) x, (int) listTop(), (int) (x + w), (int) bottom);
		content.run();
		d.g.disableScissor();
		float view = bottom - listTop();
		if (height > view) {
			d.rect(x + w - 2, listTop(), 2, view, 0x60000000);
			d.rect(x + w - 2, listTop() + scroll / height * view, 2, view * view / height, Style.LINE);
		}
	}

	private static Component percent(double factor) {
		int change = (int) Math.round((factor - 1) * 100);
		return Component.literal((change > 0 ? "▲ +" : change < 0 ? "▼ −" : "") + Math.abs(change) + " %");
	}

	private static String price(double value) {
		return value >= 100 ? MarketHud.coins(value) : String.format(Locale.ROOT, value >= 10 ? "%.1f" : "%.2f", value);
	}

	// ------------------------------------------------------------------ sell

	private static List<Line> goods() {
		var player = Minecraft.getInstance().player;
		if (player == null) return List.of();
		Map<String, Line> kinds = new LinkedHashMap<>();
		List<Line> single = new ArrayList<>();
		Map<String, Double> units = new LinkedHashMap<>();
		for (int slot : MarketClient.pockets()) {
			ItemStack stack = player.getInventory().getItem(slot);
			Goods.Worth worth = Goods.of(MarketClient.market, stack);
			if (worth == null) continue;
			String id = Goods.id(stack);
			if (stack.isDamageableItem()) {
				single.add(new Line(id, stack, 1, slot, MarketClient.quote(stack)));
				continue;
			}
			units.merge(id, worth.units(), Double::sum);
			int count = stack.getCount() + (kinds.containsKey(id) ? kinds.get(id).count : 0);
			kinds.put(id, new Line(id, stack.copyWithCount(1), count, -1, MarketClient.quote(worth.good().id(), units.get(id))));
		}
		List<Line> all = new ArrayList<>(kinds.values());
		all.sort(Comparator.comparingDouble(l -> -l.all));
		single.sort(Comparator.comparingDouble(l -> -l.all));
		all.addAll(single);
		return all;
	}

	private void sell() {
		List<Line> lines = goods();
		if (lines.isEmpty()) {
			d.fittedCentered(Component.translatable("lockout.market.nothing"), width / 2F, height / 2F - 12, 1.1F, w, Style.WARM);
			d.fittedCentered(Component.translatable("lockout.market.nothing_hint"), width / 2F, height / 2F + 4, 0.85F, w, Style.MUTED);
			return;
		}
		int columns = w > 380 ? 2 : 1;
		float cw = (w - 4) / columns;
		clip((lines.size() + columns - 1) / columns * 29F, () -> {
			for (int i = 0; i < lines.size(); i++) {
				float cx = x + i % columns * cw;
				float cy = top + i / columns * 29F - scroll;
				if (cy > bottom || cy < top - 30) continue;
				line(lines.get(i), cx, cy, cw - 3);
			}
		});
	}

	private void line(Line line, float cx, float cy, float cw) {
		Market.Good good = Goods.of(MarketClient.market, line.icon).good();
		double factor = MarketClient.market.factor(good.root());
		String key = line.slot >= 0 ? "slot" + line.slot : line.id;
		d.rect(cx, cy, cw, 27, Style.CARD);
		d.rect(cx, cy, 2, 27, MarketHud.trend(factor));
		d.item(line.icon, cx + 14, cy + 13, 18);
		d.fitted(line.icon.getHoverName(), cx + 26, cy + 4, 0.9F, cw - 118, Style.WARM);
		Component each = Component.literal("×" + line.count + "  à " + price(MarketClient.market.price(good)));
		d.fitted(each, cx + 26, cy + 15, 0.75F, cw - 150, Style.MUTED);
		d.text(percent(factor), cx + 28 + Math.min(cw - 150, d.font.width(each) * 0.75F), cy + 15, 0.7F, MarketHud.trend(factor));
		float right = cx + cw - 3;
		Component all = Component.translatable("lockout.market.sell_all", MarketHud.coins(line.all));
		if (line.slot >= 0) {
			small("sell" + key, Component.literal("+" + MarketHud.coins(line.all)), right - 62, cy + 5, 60, 17, Style.GOLD, true, () -> ClientMatch.send("market_slot", line.slot));
			return;
		}
		small("sell" + key, all, right - 62, cy + 5, 60, 17, Style.GOLD, true, () -> ClientMatch.send("market_sell", line.id, 0));
		if (line.count > 1) {
			int some = line.count > 32 ? 32 : line.count > 8 ? 8 : 1;
			small("some" + key, Component.literal(Integer.toString(some)), right - 85, cy + 5, 21, 17, Style.WARM, true, () -> ClientMatch.send("market_sell", line.id, some),
					Component.translatable("lockout.market.sell_some", some, MarketHud.coins(MarketClient.quote(good.id(), some))));
		}
	}

	// ------------------------------------------------------------------ buy

	private void chips(String prefix, String[] ids, String[] icons, String current, float room, java.util.function.Consumer<String> choose) {
		float cw = room / ids.length;
		for (int i = 0; i < ids.length; i++) {
			String id = ids[i];
			boolean on = id.equals(current);
			Component name = Component.translatable("lockout.market." + prefix + "." + id);
			float over = widget(prefix + id, x + i * cw, top, cw - 2, 17, b -> {
				UiSounds.click();
				scroll = 0;
				choose.accept(id);
			}, name);
			d.card(x + i * cw, top, cw - 2, 17, on ? 1 : over, Style.GOLD, 1);
			d.item(icons[i], x + i * cw + 10, top + 8.5F, 12);
			if (cw > 30) d.fitted(name, x + i * cw + 18, top + 5, 0.8F, cw - 22, on ? Style.GOLD : 0xFFC9CBD1);
		}
	}

	private void buy() {
		chips("category", CATEGORIES, CATEGORY_ICONS, category, w, id -> category = id);
		Market market = MarketClient.market;
		List<Market.Good> goods = market.goods().values().stream().filter(g -> g.buy() && market.roots().get(g.root()).category.equals(category))
				.sorted(Comparator.comparingDouble((Market.Good g) -> market.roots().get(g.root()).base).thenComparingInt(Market.Good::root).thenComparing(Market.Good::id)).toList();
		if (goods.stream().noneMatch(g -> g.id().equals(chosen))) chosen = goods.isEmpty() ? "" : goods.getFirst().id();
		float side = Math.min(170, w * 0.42F);
		float room = w - side - 6;
		int columns = Math.max(3, (int) (room / 27));
		float cell = room / columns;
		clip((goods.size() + columns - 1) / columns * 32F, () -> {
			for (int i = 0; i < goods.size(); i++) {
				Market.Good good = goods.get(i);
				float cx = x + i % columns * cell;
				float cy = listTop() + i / columns * 32F - scroll;
				if (cy > bottom || cy < listTop() - 32) continue;
				double factor = market.factor(good.root());
				float over = inside("good" + good.id(), cx, cy, cell - 2, 30, b -> {
					UiSounds.click();
					chosen = good.id();
				}, Panel.stack(good.id()).getHoverName());
				d.card(cx, cy, cell - 2, 30, over, good.id().equals(chosen) ? Style.GOLD : Style.WARM, 1);
				if (good.id().equals(chosen)) d.frame(cx, cy, cell - 2, 30, Style.GOLD);
				d.item(good.id(), cx + cell / 2 - 1, cy + 11, 15 + 3 * over);
				d.fittedCentered(Component.literal(price(market.price(good))), cx + cell / 2 - 1, cy + 21, 0.7F, cell - 5, MarketHud.trend(factor));
			}
		});
		Market.Good good = market.good(chosen);
		if (good != null) detail(good, x + w - side, listTop(), side);
	}

	private void detail(Market.Good good, float dx, float dy, float dw) {
		Market market = MarketClient.market;
		double factor = market.factor(good.root());
		float dh = bottom - dy;
		d.rect(dx, dy, dw, dh, Style.PANEL);
		d.item(good.id(), dx + 17, dy + 17, 24);
		d.fitted(Panel.stack(good.id()).getHoverName(), dx + 33, dy + 6, 1, dw - 38, Style.GOLD);
		d.text(Component.literal(price(market.price(good))), dx + 33, dy + 18, 1.1F, Style.WARM);
		d.right(percent(factor), dx + dw - 6, dy + 19, 0.9F, MarketHud.trend(factor));
		float line = Math.max(28, dh - 122);
		sparkline(MarketClient.history(good.root()), dx + 6, dy + 34, dw - 12, line);
		float y = dy + 34 + line + 4;
		int owned = MarketClient.owned(good.id());
		d.fitted(Component.translatable("lockout.market.owned", owned), dx + 6, y, 0.8F, dw - 12, Style.MUTED);
		y += 11;
		int coins = MarketClient.coins();
		int stack = Panel.stack(good.id()).getMaxStackSize();
		for (int amount : AMOUNTS) {
			if (amount > 1 && stack == 1) break;
			int count = Math.min(amount, stack == 16 && amount == 64 ? 64 : amount);
			int cost = MarketClient.cost(good, count);
			if (y + 17 > bottom) break;
			button(dx + 6, y, dw - 12, good, count, cost, coins);
			y += 19;
		}
	}

	private void button(float bx, float by, float bw, Market.Good good, int count, int cost, int coins) {
		boolean enough = coins >= cost;
		float over = widget("buy" + count, bx, by, bw, 17, b -> {
			if (enough) ClientMatch.send("market_buy", good.id(), count);
			else UiSounds.play(dev.lockout.Sounds.DENY, 1, 0.6F);
		});
		d.card(bx, by, bw, 17, enough ? over : 0, Style.GOOD, 1);
		d.rect(bx, by + 15.5F, bw, 1.5F, enough ? Style.GOOD : Style.LINE);
		d.fitted(Component.translatable("lockout.market.buy", count), bx + 6, by + 4, 0.95F, bw * 0.5F, enough ? Style.WARM : 0xFF6D707A);
		d.right(Component.literal(MarketHud.coins(cost)), bx + bw - 6, by + 4, 0.95F, enough ? Style.GOLD : Style.BAD);
	}

	private void sparkline(float[] values, float sx, float sy, float sw, float sh) {
		d.rect(sx, sy, sw, sh, 0xFF15171B);
		float low = 0.8F;
		float high = 1.2F;
		for (float v : values) {
			low = Math.min(low, v);
			high = Math.max(high, v);
		}
		float normal = sy + sh - 2 - (1 - low) / (high - low) * (sh - 4);
		for (float dash = sx + 2; dash < sx + sw - 3; dash += 6) d.rect(dash, normal, 3, 1, Style.LINE);
		float before = Float.NaN;
		for (int px = 0; px < (int) sw - 2; px++) {
			float at = px / (sw - 3) * (values.length - 1);
			int i = (int) at;
			float v = values.length == 1 ? values[0] : values[i] + (values[Math.min(i + 1, values.length - 1)] - values[i]) * (at - i);
			float y = sy + sh - 2 - (v - low) / (high - low) * (sh - 4);
			float from = Float.isNaN(before) ? y : Math.min(before, y);
			float to = Float.isNaN(before) ? y : Math.max(before, y);
			d.rect(sx + 1 + px, from, 1, Math.max(1, to - from + 1), v >= 1 ? Style.GOOD : Style.BAD);
			before = y;
		}
	}

	// ------------------------------------------------------------------ shop

	private void shop() {
		chips("kind", KINDS, KIND_ICONS, kind, w, id -> kind = id);
		List<Integer> offers = new ArrayList<>();
		for (int i = 0; i < MarketClient.shop.size(); i++) if (MarketClient.shop.get(i).kind().equals(kind) && MarketClient.shopPrice(i) >= 0) offers.add(i);
		if (offers.isEmpty()) d.centered(Component.translatable("lockout.market.shop_closed"), width / 2F, height / 2F, 1, Style.MUTED);
		boolean text = kind.equals("special") || kind.equals("service");
		int columns = text ? w > 380 ? 2 : 1 : w > 380 ? 3 : 2;
		float cw = (w - 4) / columns;
		float ch = text ? 45 : 27;
		int coins = MarketClient.coins();
		clip((offers.size() + columns - 1) / columns * ch, () -> {
			for (int i = 0; i < offers.size(); i++) {
				float cx = x + i % columns * cw;
				float cy = listTop() + i / columns * ch - scroll;
				if (cy <= bottom && cy >= listTop() - ch) offer(offers.get(i), cx, cy, cw - 3, ch - 3, text, coins);
			}
		});
	}

	static Component name(MarketDef.Offer offer) {
		return switch (offer.kind()) {
			case "goods" -> Panel.stack(offer.id()).getHoverName();
			case "book" -> Component.translatable("enchantment.minecraft." + offer.enchantment()).append(offer.level() > 1 || offer.enchantment().equals("fortune") ? " " + offer.level() : "");
			default -> Component.translatable("shop.lockout." + offer.id());
		};
	}

	private void offer(int index, float cx, float cy, float cw, float ch, boolean text, int coins) {
		MarketDef.Offer offer = MarketClient.shop.get(index);
		int price = MarketClient.shopPrice(index);
		boolean enough = coins >= price;
		boolean cheaper = offer.kind().equals("special") && price < offer.price();
		float over = inside("offer" + offer.id(), cx, cy, cw, ch, b -> {
			if (enough) ClientMatch.send("market_shop", offer.id(), 0);
			else UiSounds.play(dev.lockout.Sounds.DENY, 1, 0.6F);
		});
		d.card(cx, cy, cw, ch, enough ? over : 0, Style.GOLD, 1);
		d.rect(cx, cy, 2, ch, !enough ? Style.LINE : cheaper ? Style.GOOD : Style.GOLD);
		d.item(offer.icon(), cx + 16, cy + ch / 2, (text ? 24 : 18) + 3 * over);
		Component name = name(offer);
		Component cost = Component.literal(MarketHud.coins(price));
		float left = cx + (text ? 32 : 29);
		if (text) {
			d.fitted(name, left, cy + 4, 0.95F, cw - 86, enough ? Style.WARM : Style.MUTED);
			d.wrapped(Component.translatable("shop.lockout." + offer.id() + ".desc"), left, cy + 15, 0.7F, cw - 38, 0xFFB4B7C0, false);
			d.right(cost, cx + cw - 5, cy + 4, 0.95F, !enough ? Style.BAD : cheaper ? Style.GOOD : Style.GOLD);
		} else {
			d.fitted(name, left, cy + 4, 0.85F, cw - 34, enough ? Style.WARM : Style.MUTED);
			d.text(cost, left, cy + 14, 0.85F, enough ? Style.GOLD : Style.BAD);
		}
		if (offer.count() > 1) d.right(Component.literal("×" + offer.count()), text ? cx + 28 : cx + cw - 5, cy + ch - (text ? 11 : 10), 0.8F, Style.WARM);
	}

	// ------------------------------------------------------------------ news

	private void news() {
		float half = w * 0.45F;
		float y = top;
		d.text(Component.translatable("lockout.market.orders"), x, y, 1, Style.GOLD);
		y += 13;
		List<CompoundTag> orders = MarketClient.list("orders");
		if (orders.isEmpty()) {
			boolean on = ClientMatch.settings.on("market_orders");
			y += d.wrapped(Component.translatable(on ? "lockout.market.no_orders" : "lockout.market.orders_off"), x, y, 0.8F, half - 8, Style.MUTED, false) + 6;
		}
		for (CompoundTag order : orders) {
			String id = order.getStringOr("item", "paper");
			int count = order.getIntOr("count", 1);
			int have = MarketClient.owned(id);
			d.rect(x, y, half - 6, 41, Style.CARD);
			d.rect(x, y, 2, 41, have >= count ? Style.GOOD : Style.GOLD);
			d.item(id, x + 15, y + 13, 20);
			d.fitted(Component.literal(count + "× ").append(Panel.stack(id).getHoverName()), x + 29, y + 4, 0.95F, half - 40, Style.WARM);
			d.text(Component.translatable("lockout.market.reward", MarketHud.coins(order.getIntOr("reward", 0))), x + 29, y + 15, 0.8F, Style.GOLD);
			d.text(Component.literal(Math.min(have, count) + "/" + count + "  ·  " + Style.time(Math.max(0, order.getIntOr("until", 0) - ClientMatch.running))), x + 6, y + 29, 0.8F, Style.MUTED);
			small("deliver" + id, Component.translatable("lockout.market.deliver"), x + half - 72, y + 24, 63, 14, Style.GOOD, have >= count, () -> ClientMatch.send("market_deliver", id, 0));
			y += 44;
		}
		for (CompoundTag event : MarketClient.list("events")) {
			var def = MarketClient.economy.get(event.getStringOr("id", ""));
			if (def == null || y > bottom - 34) continue;
			d.rect(x, y, half - 6, 36, 0xFF2B2718);
			d.item(def.icon(), x + 14, y + 17, 18);
			d.fitted(MarketHud.eventName(def.id()), x + 27, y + 4, 0.9F, half - 60, Style.GOLD);
			d.right(Component.literal(Style.time(Math.max(0, event.getIntOr("until", 0) - ClientMatch.running))), x + half - 10, y + 4, 0.8F, Style.WARM);
			d.wrapped(Component.translatable("economy.lockout." + def.id() + ".desc"), x + 27, y + 14, 0.68F, half - 38, 0xFFC9CBD1, false);
			y += 39;
		}
		List<CompoundTag> feed = new ArrayList<>(MarketClient.list("news")).reversed();
		float left = x + half;
		d.text(Component.translatable("lockout.market.tab.news"), left, top, 1, Style.GOLD);
		float ny = top + 13;
		for (CompoundTag entry : feed) {
			if (ny > bottom - 15) break;
			int team = entry.getIntOr("team", -1);
			Component text = ReportView.text(entry);
			d.rect(left, ny, w - half, 14, Style.CARD);
			d.rect(left, ny, 2, 14, team < 0 ? Style.LINE : ClientMatch.teamColor(team));
			d.item(entry.getStringOr("icon", "paper"), left + 11, ny + 7, 11);
			d.fitted(text, left + 20, ny + 3.5F, 0.8F, w - half - 52, team < 0 ? 0xFFC9CBD1 : Style.WARM);
			d.right(Component.literal(Style.time(entry.getIntOr("time", 0))), x + w - 4, ny + 3.5F, 0.75F, Style.MUTED);
			ny += 15.5F;
		}
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * 18;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.BOARD.matches(event) || Keys.LOADOUT.matches(event) || Minecraft.getInstance().options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		int index = event.key() - com.mojang.blaze3d.platform.InputConstants.KEY_1;
		if (index >= 0 && index < TABS.length) {
			open(TABS[index]);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ClientMatch.is("market") || !ClientMatch.state.isPlaying() || ClientMatch.team < 0) onClose();
	}
}
