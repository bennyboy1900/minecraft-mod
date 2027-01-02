package dev.lockout.client.hud;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.market.MarketClient;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.market.Goods;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Purse, closing time, running economy events, ranking and what the held stack would bring. */
public final class MarketHud {
	private record Trade(String item, int count, int coins, String how, long since) {
	}

	private static final int POP = 2200;
	private static final int TIP = 14000;
	private static final List<Trade> TRADES = new ArrayList<>();
	private static float shown = -1;
	private static long last;
	private static String tip;
	private static String tipIcon;
	private static long tipSince;
	private static int tipAt;
	private static long confirmUntil;
	private static int confirmSlot = -1;
	private static long eventSince = -1;

	private MarketHud() {
	}

	public static void clear() {
		TRADES.clear();
		shown = -1;
		tip = null;
		confirmSlot = -1;
		eventSince = -1;
		MarketClient.clear();
	}

	public static Component eventName(String id) {
		return Component.translatable("economy.lockout." + id);
	}

	/** Always with a thousands separator, because the sums get long. */
	public static String coins(double value) {
		return String.format(Locale.GERMAN, "%,d", Math.round(value)).replace('.', '\u2009');
	}

	public static void trade(CompoundTag tag) {
		int coins = tag.getIntOr("coins", 0);
		TRADES.add(new Trade(tag.getStringOr("item", "gold_nugget"), tag.getIntOr("count", 1), coins, tag.getStringOr("how", ""), Util.getMillis()));
		if (TRADES.size() > 4) TRADES.removeFirst();
		if (coins >= 0) UiSounds.play(coins >= 400 ? Sounds.MARKET_JACKPOT : Sounds.MARKET_COIN, 0.95F + (float) Math.random() * 0.1F, 0.8F);
		else UiSounds.play(Sounds.MARKET_BUY, 1, 0.7F);
	}

	public static void event(CompoundTag tag) {
		String id = tag.getStringOr("id", "");
		eventSince = Util.getMillis();
		Announcements.banner(eventName(id), Component.translatable("economy.lockout." + id + ".desc"), Style.GOLD);
		UiSounds.play(Sounds.MARKET_BELL, 1, 0.9F);
	}

	public static void tip(CompoundTag tag) {
		tip = tag.getStringOr("id", "");
		tipIcon = tag.getStringOr("icon", "paper");
		tipSince = Util.getMillis();
		tipAt = ClientMatch.running + tag.getIntOr("seconds", 0) * 20;
	}

	/** Sells what is in the hand. Tools need a second press, so that no pickaxe is gone by accident. */
	public static void quickSell(boolean all) {
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		int slot = player.getInventory().getSelectedSlot();
		ItemStack stack = player.getInventory().getItem(slot);
		if (MarketClient.quote(stack) < 0) {
			UiSounds.play(Sounds.DENY, 1, 0.6F);
			return;
		}
		if (stack.isDamageableItem() && (confirmSlot != slot || Util.getMillis() > confirmUntil)) {
			confirmSlot = slot;
			confirmUntil = Util.getMillis() + 2500;
			UiSounds.click();
			return;
		}
		confirmSlot = -1;
		if (all && !stack.isDamageableItem()) ClientMatch.send("market_sell", Goods.id(stack), 0);
		else ClientMatch.send("market_slot", slot);
	}

	static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying() && ClientMatch.state != GameState.COUNTDOWN && ClientMatch.state != GameState.FINISHED) return;
		// The market screen shows all of this itself.
		if (Minecraft.getInstance().gui.screen() instanceof dev.lockout.client.ui.MarketScreen) return;
		Draw d = new Draw(g);
		long now = Util.getMillis();
		float seconds = Math.min(0.1F, (now - last) / 1000F);
		last = now;
		if (ClientMatch.team >= 0) Room.left(d, 90, () -> purse(d, seconds, now));
		Room.right(d, 104, () -> ranking(d));
		if (!ClientMatch.state.isPlaying()) return;
		Room.middle(d, 116, () -> clock(d));
		if (ClientMatch.team >= 0 && Minecraft.getInstance().gui.screen() == null) hand(d);
		tipCard(d, now);
	}

	private static void purse(Draw d, float seconds, long now) {
		int coins = MarketClient.coins();
		if (shown < 0) shown = coins;
		shown += (coins - shown) * Math.min(1, seconds * 9);
		if (Math.abs(coins - shown) < 0.6F) shown = coins;
		boolean moving = shown != coins;
		int color = !moving ? Style.GOLD : coins > shown ? Style.GOOD : Style.BAD;
		Component text = Component.literal(coins(shown));
		float w = Math.max(90, d.font.width(text) * 1.6F + 32);
		d.rect(5, 5, w, 24, Style.PANEL);
		d.rect(5, 5, 2.5F, 24, ClientMatch.teamColor(ClientMatch.team));
		d.item("gold_ingot", 18, 17, 14 + (moving && !ClientOptions.get().reducedMotion ? 2 * Mth.sin(now / 60F) : 0));
		d.text(text, 28, 11, 1.6F, color);
		CompoundTag data = MarketClient.data();
		int toll = data.getIntOr("tollUntil", 0) - ClientMatch.running;
		float y = 31;
		if (toll > 0) {
			int team = data.getIntOr("tollTeam", -1);
			boolean own = team == ClientMatch.team;
			d.rect(5, y, w, 12, Style.PANEL);
			d.item("iron_bars", 13, y + 6, 9);
			d.fitted(Component.translatable(own ? "lockout.market.toll_own" : "lockout.market.toll", Style.time(toll)), 20, y + 3, 0.8F, w - 18, own ? Style.GOOD : Style.BAD);
			y += 14;
		}
		TRADES.removeIf(t -> now - t.since > POP);
		for (int i = TRADES.size() - 1; i >= 0; i--) {
			Trade trade = TRADES.get(i);
			float age = (now - trade.since) / (float) POP;
			float in = Style.easeOut(Math.min(1, age * 7));
			float alpha = Math.min(1, (1 - age) * 4);
			Component line = Component.literal((trade.coins >= 0 ? "+" : "−") + coins(Math.abs(trade.coins)));
			d.item(trade.item, 13 - 14 * (1 - in), y + 7, 12 * Math.min(1, alpha + 0.2F));
			d.shadowed(line, 22 - 14 * (1 - in), y + 3, 1.1F, Style.alpha(trade.coins >= 0 ? Style.GOOD : Style.BAD, Math.max(0.05F, alpha)));
			if (trade.count > 1) d.shadowed(Component.literal("×" + trade.count), 26 + d.font.width(line) * 1.1F - 14 * (1 - in), y + 4, 0.8F, Style.alpha(Style.MUTED, Math.max(0.05F, alpha)));
			y += 14;
		}
	}

	private static void clock(Draw d) {
		float w = 116;
		float x = d.width() / 2F - w / 2;
		boolean soon = ClientMatch.timer >= 0 && ClientMatch.timer <= 1200;
		d.rect(x, 4, w, 18, Style.PANEL);
		d.item("bell", x + 11, 13, 12 + (soon ? 1.5F * Mth.sin(ClientMatch.running / 2F) : 0));
		d.fitted(Component.translatable("lockout.market.closing"), x + 21, 9.5F, 0.75F, w - 64, Style.MUTED);
		d.right(Component.literal(Style.time(Math.max(0, ClientMatch.timer))), x + w - 6, 8, 1.2F, soon ? Style.BAD : Style.WARM);
		float y = 23;
		CompoundTag data = MarketClient.data();
		for (CompoundTag event : MarketClient.list("events")) {
			var def = MarketClient.economy.get(event.getStringOr("id", ""));
			int left = event.getIntOr("until", 0) - ClientMatch.running;
			if (def == null || left <= 0) continue;
			float flash = eventSince < 0 ? 0 : Math.max(0, 1 - (Util.getMillis() - eventSince) / 1500F);
			d.rect(x, y, w, 13, Style.mix(Style.PANEL, 0xFF6B5210, flash));
			d.item(def.icon(), x + 9, y + 6.5F, 10);
			d.fitted(eventName(def.id()), x + 17, y + 3, 0.8F, w - 44, Style.GOLD);
			d.right(Component.literal(Style.time(left)), x + w - 5, y + 3, 0.8F, Style.WARM);
			d.bar(x, y + 13, w, 1, left / (def.seconds() * 20F), Style.GOLD);
			y += 15;
		}
		if (data.contains("rumour")) {
			float pulse = 0.6F + 0.4F * Mth.sin(ClientMatch.running / 6F);
			Component text = Component.translatable("economy.lockout." + data.getStringOr("rumour", "") + ".rumour");
			d.centeredShadowed(Component.translatable("lockout.market.rumour", Style.time(Math.max(0, data.getIntOr("rumourAt", 0) - ClientMatch.running))), d.width() / 2F, y + 3, 0.75F, Style.alpha(Style.MUTED, 1));
			float size = d.fit(text, 0.95F, d.width() * 0.5F);
			d.centeredShadowed(text, d.width() / 2F, y + 12, size, Style.alpha(Style.WARM, pulse));
		}
	}

	private static void ranking(Draw d) {
		List<CompoundTag> players = MarketClient.list("players").stream().sorted(Comparator.comparingInt((CompoundTag p) -> -p.getIntOr("coins", -1))).toList();
		if (players.size() < 2) return;
		float w = 104;
		float x = d.width() - w - 5;
		float y = 5;
		int rank = 0;
		for (CompoundTag player : players) {
			rank++;
			boolean me = player.getBooleanOr("me", false);
			if (rank > 6 && !me) continue;
			int coins = player.getIntOr("coins", -1);
			d.rect(x, y, w, 14, me ? 0xF02B2E37 : Style.PANEL);
			d.rect(x, y, 3, 14, ClientMatch.teamColor(player.getIntOr("team", -1)));
			d.fitted(Component.literal(player.getStringOr("name", "?")), x + 7, y + 3.5F, 0.9F, 54, Style.WARM);
			d.right(Component.literal(coins < 0 ? "?" : coins(coins)), x + w - 5, y + 3.5F, 0.9F, coins < 0 ? Style.MUTED : rank == 1 ? Style.GOLD : 0xFFC9CBD1);
			y += 15;
		}
	}

	/** What the stack in the hand is worth, right above the hotbar. */
	private static void hand(Draw d) {
		var player = Minecraft.getInstance().player;
		if (player == null || player.isSpectator()) return;
		int slot = player.getInventory().getSelectedSlot();
		ItemStack stack = player.getInventory().getItem(slot);
		double quote = stack.isEmpty() ? -1 : MarketClient.quote(stack);
		if (quote < 0) return;
		Goods.Worth worth = Goods.of(MarketClient.market, stack);
		double factor = MarketClient.market.factor(worth.good().root());
		boolean confirm = confirmSlot == slot && Util.getMillis() < confirmUntil;
		Component text = confirm ? Component.translatable("lockout.market.confirm", Keys.ABILITY_2.getTranslatedKeyMessage(), coins(quote))
				: Component.translatable("lockout.market.hand", Keys.ABILITY_2.getTranslatedKeyMessage(), quote < 10 ? String.format(Locale.ROOT, "%.1f", quote) : coins(quote));
		float w = d.font.width(text) * 0.9F + 30;
		float x = d.width() / 2F + 98;
		float y = d.height() - 19;
		if (x + w > d.width() - 4) x = d.width() - 4 - w;
		d.rect(x, y, w, 15, Style.PANEL);
		d.rect(x, y + 14, w, 1, confirm ? Style.BAD : trend(factor));
		d.item("gold_nugget", x + 8, y + 7, 9);
		d.text(text, x + 15, y + 4, 0.9F, confirm ? Style.BAD : Style.WARM);
		d.right(Component.literal(factor > 1.08 ? "▲" : factor < 0.92 ? "▼" : "•"), x + w - 4, y + 4, 0.8F, trend(factor));
	}

	public static int trend(double factor) {
		return factor > 1.08 ? Style.GOOD : factor < 0.92 ? Style.BAD : Style.MUTED;
	}

	private static void tipCard(Draw d, long now) {
		if (tip == null || now - tipSince > TIP) return;
		float in = Style.easeOut(Math.min(1, (now - tipSince) / 300F)) * Math.min(1, (TIP - (now - tipSince)) / 400F);
		float w = 170;
		float x = 5 - (1 - in) * (w + 10);
		float y = d.height() / 2F - 28;
		d.rect(x, y, w, 52, Style.PANEL);
		d.rect(x, y, 2.5F, 52, Style.GOLD);
		d.item(tipIcon, x + 16, y + 18, 20);
		d.fitted(Component.translatable("lockout.market.tip", Style.time(Math.max(0, tipAt - ClientMatch.running))), x + 30, y + 5, 0.75F, w - 36, Style.MUTED);
		d.fitted(eventName(tip), x + 30, y + 14, 1, w - 36, Style.GOLD);
		d.wrapped(Component.translatable("economy.lockout." + tip + ".desc"), x + 30, y + 26, 0.75F, w - 36, Style.WARM, false);
	}
}
