package dev.lockout.market;

import com.google.gson.Gson;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.GameState;
import dev.lockout.core.Market;
import dev.lockout.core.MarketDef;
import dev.lockout.core.Seeds;
import dev.lockout.game.Abilities;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import dev.lockout.game.Team;
import dev.lockout.game.Tracker;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Market. Everybody starts with the same purse and sells what the world gives. Prices follow supply, the news of the
 * world and the mood of the traders. Whoever owns the most coins when the market closes wins.
 */
public final class MarketMode extends Mode {
	private static final Gson GSON = new Gson();
	private static final int RUMOUR = 20 * 20;
	private static final int FIRST_ORDER = 20 * 60 * 3;
	private static final int ORDER_TIME = 20 * 60 * 6;
	private static final int TOLL_TIME = 20 * 120;
	private static final double TOLL = 0.2;
	private static final double BLACK_MARKET = 0.65;
	private static final double SCALE = 1.1;
	private static final int TAX_FREE = 1000;
	private static final int CHART_STEP = 20 * 20;
	/** Sales of this size are worth a line in the news. */
	private static final int BIG_SALE = 400;
	/** Slots of the inventory that take part in trading: everything but armor. */
	private static final int[] POCKETS = IntStream.concat(IntStream.range(0, 36), IntStream.of(40)).toArray();

	private record Running(MarketDef.Economy event, int until) {
	}

	/** A villager who pays well for a certain amount of something. */
	private record Order(String item, int count, int reward, int until) {
	}

	private Market market;
	/** Saved prices that wait until the market can be built. */
	private CompoundTag stored;
	private final List<Running> running = new ArrayList<>();
	private final List<String> recent = new ArrayList<>();
	private final List<Order> orders = new ArrayList<>();
	private final Map<Integer, Integer> tolls = new HashMap<>();
	private final Map<UUID, Map<String, Integer>> soldBy = new HashMap<>();
	private final Map<UUID, List<Integer>> chart = new HashMap<>();
	/** Parts of coins that did not make a whole one yet. */
	private final Map<UUID, Double> change = new HashMap<>();
	private final Map<UUID, Set<Item>> carried = new HashMap<>();
	private final Set<UUID> chaining = new HashSet<>();
	private final Map<BlockPos, Runnable> fuses = new HashMap<>();
	private final Report report = new Report();
	private final Random random;
	private String next = "";
	private int nextAt = -1;
	private int nextOrder;
	private boolean alone;

	public MarketMode(Match match) {
		super(match);
		random = Seeds.random(match.roundSeed() ^ 0x3A9);
	}

	/** Prices need the recipes of the running world, so the market is built when it is asked for first. */
	private Market market() {
		if (market != null) return market;
		market = Goods.build(match.server.overworld(), switch (match.settings.get("market_swing")) {
			case "calm" -> 0.6;
			case "wild" -> 1.6;
			default -> 1;
		});
		if (stored != null) {
			for (String root : stored.keySet()) {
				int index = market.indexOf(root);
				ListTag values = stored.getListOrEmpty(root);
				if (index >= 0) market.restore(index, values.getDoubleOr(0, 1), values.getDoubleOr(1, 1), values.getDoubleOr(2, 1));
			}
			stored = null;
		}
		return market;
	}

	// ------------------------------------------------------------------ flow

	@Override
	public int roundTicks() {
		return match.settings.getInt("market_time") * 60 * 20;
	}

	@Override
	public void begin() {
		alone = match.activeTeams().size() < 2;
		int purse = match.settings.getInt("market_start");
		for (PlayerData data : match.players()) if (data.team != PlayerData.SPECTATOR) data.stats.put("coins", purse);
		sample();
		market();
		nextOrder = FIRST_ORDER;
		planEvent(0);
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	@Override
	public void tick(GameState state) {
		if (!state.isPlaying()) return;
		int now = match.runningTicks();
		for (ServerPlayer player : match.playing()) {
			if (now % 10 == 0) carried.put(player.getUUID(), pocketsOf(player));
			if (carries(player, Specials.MAGNET_CHARM)) magnet(player);
		}
		if (!fuses.isEmpty()) burn();
		if (now % 20 != 0) return;
		market().second(running.stream().map(Running::event).toList(), random);
		if (now % CHART_STEP == 0) sample();
		events(now);
		orders(now);
		tolls.values().removeIf(until -> until <= now);
		if (match.timer() == 5 * 60 * 20 || match.timer() == 60 * 20) {
			CompoundTag tag = new CompoundTag();
			tag.putString("key", match.timer() == 60 * 20 ? "lockout.market.last_minute" : "lockout.market.last_minutes");
			match.effect("announce", tag);
			match.sound(Sounds.EVENT_WARN, 0.8F, 1);
		}
		if (now % 40 == 0) match.markDirty();
	}

	private static Set<Item> pocketsOf(ServerPlayer player) {
		Set<Item> items = new HashSet<>();
		for (int slot : POCKETS) items.add(player.getInventory().getItem(slot).getItem());
		return items;
	}

	private boolean carries(ServerPlayer player, Item item) {
		return carried.getOrDefault(player.getUUID(), Set.of()).contains(item);
	}

	private void sample() {
		for (PlayerData data : match.players()) if (data.team != PlayerData.SPECTATOR) chart.computeIfAbsent(data.id, k -> new ArrayList<>()).add(data.stat("coins"));
	}

	private void news(int team, String icon, String key, String... args) {
		report.log(match.runningTicks(), team, icon, key, args);
	}

	// ------------------------------------------------------------------ economy events

	private int interval() {
		String value = match.settings.get("market_events");
		return value.equals("off") ? -1 : Integer.parseInt(value) * 20;
	}

	/** Decides early what happens next, so that rumours and tips can be true. */
	private void planEvent(int now) {
		if (interval() < 0) {
			nextAt = -1;
			return;
		}
		List<MarketDef.Economy> pool = Lockout.data().economy.values().stream()
				.filter(e -> !recent.contains(e.id()) && running.stream().noneMatch(r -> r.event.id().equals(e.id())))
				.filter(e -> !e.special().equals("tax") || now > 20 * 60 * 8)
				.filter(e -> !e.id().equals("portal_quake") || match.settings.on("nether")).toList();
		double roll = random.nextDouble() * pool.stream().mapToDouble(MarketDef.Economy::weight).sum();
		int index = 0;
		while (index < pool.size() - 1 && (roll -= pool.get(index).weight()) > 0) index++;
		next = pool.get(index).id();
		nextAt = now + (int) (interval() * (0.85 + random.nextDouble() * 0.3));
	}

	private void events(int now) {
		for (Iterator<Running> all = running.iterator(); all.hasNext(); ) {
			Running r = all.next();
			if (r.until > now) continue;
			all.remove();
			news(-1, r.event.icon(), "lockout.market.news.over", "@economy.lockout." + r.event.id());
			match.markDirty();
		}
		if (nextAt < 0) return;
		// Nothing new shortly before closing time that nobody could react to.
		if (match.timer() < 45 * 20 && nextAt > now) return;
		if (nextAt - now <= RUMOUR && nextAt - now > RUMOUR - 20) {
			match.sound(Sounds.EVENT_WARN, 0.5F, 1.3F);
			match.markDirty();
		}
		if (nextAt <= now) startEvent(next);
	}

	/** Also used by the test command. */
	public boolean startEvent(String id) {
		MarketDef.Economy event = Lockout.data().economy.get(id);
		if (event == null) return false;
		int now = match.runningTicks();
		running.removeIf(r -> r.event.id().equals(id));
		running.add(new Running(event, now + event.seconds() * 20));
		recent.add(id);
		if (recent.size() > 9) recent.removeFirst();
		news(-1, event.icon(), "lockout.market.news.event", "@economy.lockout." + id);
		if (event.special().equals("tax")) tax();
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		tag.putString("icon", event.icon());
		match.effect("market_event", tag);
		planEvent(now);
		match.markDirty();
		return true;
	}

	private void tax() {
		for (PlayerData data : match.players()) {
			int due = Math.max(0, data.stat("coins") - TAX_FREE) / 10;
			if (data.team == PlayerData.SPECTATOR || due == 0) continue;
			data.count("coins", -due);
			news(data.team, "paper", "lockout.market.news.tax", data.name, Integer.toString(due));
		}
	}

	private boolean runs(String special) {
		return running.stream().anyMatch(r -> r.event.special().equals(special));
	}

	// ------------------------------------------------------------------ orders

	private void orders(int now) {
		if (orders.removeIf(o -> o.until <= now)) match.markDirty();
		if (!match.settings.on("market_orders") || now < nextOrder) return;
		nextOrder = now + 20 * (150 + random.nextInt(120));
		if (orders.size() >= 2 || match.timer() < 20 * 180) return;
		List<Market.Good> pool = market().goods().values().stream().filter(g -> g.buy() && g.base() >= 1 && g.base() <= 30)
				.filter(g -> orders.stream().noneMatch(o -> o.item.equals(g.id())))
				.filter(g -> match.settings.on("nether") || !market().roots().get(g.root()).category.equals("nether"))
				.filter(g -> !market().roots().get(g.root()).category.equals("end")).sorted(Comparator.comparing(Market.Good::id)).toList();
		Market.Good good = pool.get(random.nextInt(pool.size()));
		double worth = 200 + random.nextInt(250) + now / 1200.0 * 14;
		int most = Goods.stack(good.id(), 1).getMaxStackSize();
		int count = Math.max(1, (int) (worth / good.base()));
		// Round numbers look like somebody thought about them.
		count = count > 160 ? 192 : count > 96 ? 128 : count > 48 ? 64 : count > 24 ? 32 : count > 12 ? 16 : count;
		if (most < 64) count = Math.min(count, most * 6);
		Order order = new Order(good.id(), count, (int) Math.round(count * good.base() * 1.7 / 5) * 5 + 40, now + ORDER_TIME);
		orders.add(order);
		news(-1, order.item, "lockout.market.news.order", Integer.toString(count), "@" + nameKey(order.item), Integer.toString(order.reward));
		match.sound(SoundEvents.VILLAGER_TRADE, 0.7F, 1);
		match.markDirty();
	}

	private static String nameKey(String item) {
		return Goods.stack(item, 1).getItem().getDescriptionId();
	}

	private void deliver(ServerPlayer player, PlayerData data, String item) {
		Order order = orders.stream().filter(o -> o.item.equals(item)).findFirst().orElse(null);
		if (order == null) return;
		int have = 0;
		for (int slot : POCKETS) if (Goods.id(player.getInventory().getItem(slot)).equals(item)) have += player.getInventory().getItem(slot).getCount();
		if (have < order.count) {
			match.deny(player, "lockout.error.not_enough_goods");
			return;
		}
		int open = order.count;
		for (int slot : POCKETS) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (open == 0 || !Goods.id(stack).equals(item)) continue;
			int taken = Math.min(open, stack.getCount());
			stack.shrink(taken);
			open -= taken;
		}
		orders.remove(order);
		data.count("coins", order.reward);
		data.count("earned", order.reward);
		data.count("orders", 1);
		news(data.team, order.item, "lockout.market.news.delivered", data.name, Integer.toString(order.count), "@" + nameKey(order.item), Integer.toString(order.reward));
		received(player, order.item, order.count, order.reward, "order");
	}

	// ------------------------------------------------------------------ trading

	private double saleFactor(ServerPlayer player, PlayerData data) {
		double factor = carries(player, Specials.GOLDEN_SCALE) ? SCALE : 1;
		return tollOn(data.team) != null ? factor * (1 - TOLL) : factor;
	}

	/** The team that collects toll from this one. */
	private Integer tollOn(int team) {
		return tolls.keySet().stream().filter(t -> t != team).findFirst().orElse(null);
	}

	/** Turns goods into coins and pays the one who is standing at the toll gate. */
	private double pay(ServerPlayer player, PlayerData data, Goods.Worth worth) {
		double gross = market().sell(worth.good(), worth.units());
		Integer collector = tollOn(data.team);
		double scale = carries(player, Specials.GOLDEN_SCALE) ? SCALE : 1;
		if (collector != null) {
			double share = gross * scale * TOLL / 2;
			List<PlayerData> team = match.team(collector).members.stream().map(match::data).filter(d -> d != null).toList();
			for (PlayerData d : team) credit(d, share / team.size());
		}
		soldBy.computeIfAbsent(data.id, k -> new HashMap<>()).merge(market().roots().get(worth.good().root()).id, (int) Math.ceil(gross), Integer::sum);
		return gross * saleFactor(player, data);
	}

	/** Adds coins and keeps the part that is less than a whole one. */
	private int credit(PlayerData data, double coins) {
		double all = change.getOrDefault(data.id, 0.0) + coins;
		int whole = (int) Math.floor(all + 1e-9);
		change.put(data.id, all - whole);
		data.count("coins", whole);
		return whole;
	}

	private void sold(ServerPlayer player, PlayerData data, String item, int count, double coins, String how) {
		int whole = credit(data, coins);
		data.count("earned", whole);
		data.count("sold", count);
		if (whole > data.stat("best")) data.stats.put("best", whole);
		if (whole >= BIG_SALE && how.equals("chest")) news(data.team, "chest", "lockout.market.news.chest_sale", data.name, Integer.toString(count), Integer.toString(whole));
		else if (whole >= BIG_SALE) news(data.team, item, "lockout.market.news.big_sale", data.name, Integer.toString(count), "@" + nameKey(item), Integer.toString(whole));
		received(player, item, count, whole, how);
	}

	private void received(ServerPlayer player, String item, int count, int coins, String how) {
		CompoundTag tag = new CompoundTag();
		tag.putString("item", item);
		tag.putInt("count", count);
		tag.putInt("coins", coins);
		tag.putString("how", how);
		match.effect(player, "market_trade", tag);
		player.inventoryMenu.broadcastChanges();
		match.markDirty();
	}

	/** Sells up to that many of an item from the pockets. */
	private void sell(ServerPlayer player, PlayerData data, String item, int most) {
		double coins = 0;
		int count = 0;
		// From the back, so that the hotbar is emptied last.
		for (int i = POCKETS.length - 1; i >= 0 && count < most; i--) {
			ItemStack stack = player.getInventory().getItem(POCKETS[i]);
			if (!Goods.id(stack).equals(item) || stack.isDamageableItem()) continue;
			ItemStack part = stack.copyWithCount(Math.min(most - count, stack.getCount()));
			Goods.Worth worth = Goods.of(market(), part);
			if (worth == null) continue;
			coins += pay(player, data, worth);
			count += part.getCount();
			stack.shrink(part.getCount());
		}
		if (count > 0) sold(player, data, item, count, coins, "sale");
		else match.deny(player, "lockout.error.not_sellable");
	}

	private void sellSlot(ServerPlayer player, PlayerData data, int slot) {
		if (Arrays.stream(POCKETS).noneMatch(s -> s == slot)) return;
		ItemStack stack = player.getInventory().getItem(slot);
		Goods.Worth worth = Goods.of(market(), stack);
		if (worth == null) {
			match.deny(player, "lockout.error.not_sellable");
			return;
		}
		String item = Goods.id(stack);
		int count = stack.getCount();
		double coins = pay(player, data, worth);
		player.getInventory().setItem(slot, ItemStack.EMPTY);
		sold(player, data, item, count, coins, "sale");
	}

	/** Sells everything in a container. */
	boolean sellChest(ServerPlayer player, BlockPos pos) {
		Container container = HopperBlockEntity.getContainerAt(player.level(), pos);
		if (container == null || !container.stillValid(player)) return false;
		PlayerData data = match.data(player);
		double coins = 0;
		int count = 0;
		String item = "";
		double most = -1;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			Goods.Worth worth = Goods.of(market(), stack);
			if (worth == null) continue;
			double value = worth.good().base() * worth.units();
			if (value > most) {
				most = value;
				item = Goods.id(stack);
			}
			count += stack.getCount();
			coins += pay(player, data, worth);
			container.setItem(slot, ItemStack.EMPTY);
		}
		if (count == 0) {
			match.deny(player, "lockout.error.nothing_to_sell");
			return false;
		}
		container.setChanged();
		player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 12, 0.4, 0.2, 0.4, 0);
		sold(player, data, item, count, coins, "chest");
		return true;
	}

	private void buy(ServerPlayer player, PlayerData data, String item, int count) {
		Market.Good good = market().good(item);
		if (good == null || !good.buy()) return;
		count = Math.clamp(count, 1, 256);
		double surcharge = runs("free_trade") ? 1 : 1 + Market.SURCHARGE;
		int cost = (int) Math.ceil(market().quotePurchase(good, count) * surcharge);
		if (!charge(player, data, cost)) return;
		market().buy(good, count);
		data.count("bought", count);
		give(player, Goods.stack(item, 1), count);
		received(player, item, count, -cost, "purchase");
	}

	private boolean charge(ServerPlayer player, PlayerData data, int cost) {
		if (data.stat("coins") < cost) {
			match.deny(player, "lockout.error.too_expensive");
			return false;
		}
		data.count("coins", -cost);
		data.count("spent", cost);
		return true;
	}

	private static void give(ServerPlayer player, ItemStack one, int count) {
		while (count > 0) {
			ItemStack stack = one.copyWithCount(Math.min(count, one.getMaxStackSize()));
			count -= stack.getCount();
			if (!player.getInventory().add(stack)) player.drop(stack, false, Prediction.SERVER_ONLY);
		}
	}

	// ------------------------------------------------------------------ shop

	/** What this player pays right now, or -1 when it is not for sale. */
	private int shopPrice(PlayerData data, MarketDef.Offer offer) {
		if (offer.rivalry() && (alone || !match.settings.on("market_rivalry"))) return -1;
		String mode = match.settings.get("market_shop");
		if (mode.equals("off") || mode.equals("simple") && !offer.kind().equals("goods")) return -1;
		if (offer.id().equals("tip") || offer.id().equals("bribe")) {
			if (interval() < 0) return -1;
		}
		double price = offer.price();
		switch (offer.kind()) {
			case "special" -> price *= runs("discount") ? BLACK_MARKET : 1;
			// The mayor gets greedy.
			case "service" -> price *= 1 + 0.5 * data.stat("shop:" + offer.id());
			case "goods" -> {
				// Never cheaper than on the market, or buying here and selling there would pay.
				Market.Good good = market().good(offer.id());
				if (good != null) price = Math.max(price, market().price(good) * offer.count() * 1.4);
			}
			default -> {
			}
		}
		return (int) Math.ceil(price);
	}

	private void shop(ServerPlayer player, PlayerData data, String id) {
		MarketDef.Offer offer = Lockout.data().shop.get(id);
		if (offer == null) return;
		int price = shopPrice(data, offer);
		if (price < 0) return;
		if (offer.kind().equals("service") && data.stat("coins") >= price && !service(player, data, id)) return;
		if (!charge(player, data, price)) return;
		data.count("shop:" + id, 1);
		data.count("shopped", 1);
		String name = "@" + (offer.kind().equals("special") || offer.kind().equals("service") ? "shop.lockout." + id : nameKey(offer.icon()));
		switch (offer.kind()) {
			case "special" -> give(player, Goods.stack("lockout:" + id, 1), offer.count());
			case "goods" -> give(player, Goods.stack(id, 1), offer.count());
			case "book" -> {
				ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
				player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
						.get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(offer.enchantment()))).ifPresent(e -> book.enchant(e, offer.level()));
				give(player, book, 1);
			}
			default -> {
			}
		}
		// Insider knowledge stays between the two who made the deal.
		if (offer.kind().equals("special") || offer.kind().equals("service") && !id.equals("tip")) news(data.team, offer.icon(), "lockout.market.news.shop", data.name, name);
		received(player, offer.icon(), offer.kind().equals("goods") || offer.kind().equals("special") ? offer.count() : 1, -price, "shop");
	}

	/** @return false when there is nothing to do right now, so nothing gets charged */
	private boolean service(ServerPlayer player, PlayerData data, String id) {
		int now = match.runningTicks();
		switch (id) {
			case "tip" -> {
				CompoundTag tag = new CompoundTag();
				tag.putString("id", next);
				tag.putString("icon", Lockout.data().economy.get(next).icon());
				tag.putInt("seconds", Math.max(1, (nextAt - now) / 20));
				match.effect(player, "market_tip", tag);
			}
			case "bribe" -> startEvent(next);
			case "toll" -> {
				if (!tolls.isEmpty()) {
					match.deny(player, "lockout.error.toll_active");
					return false;
				}
				tolls.put(data.team, now + TOLL_TIME);
				match.sound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.8F, 0.7F);
			}
			case "rumour" -> {
				String root = match.players().stream().filter(d -> d.team != data.team && d.team != PlayerData.SPECTATOR && soldBy.containsKey(d.id))
						.max(Comparator.comparingInt(d -> d.stat("coins"))).map(d -> soldBy.get(d.id).entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey()).orElse(null);
				if (root == null) {
					match.deny(player, "lockout.error.no_sales_yet");
					return false;
				}
				market().shock(market().indexOf(root), 0.5);
				String icon = root.contains("*") ? "paper" : root;
				news(-1, icon, "lockout.market.news.rumour", root.contains("*") ? "?" : "@" + nameKey(root));
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (!match.isPlaying(player) || !match.state().isPlaying()) return false;
		switch (action.action()) {
			case "market_sell" -> sell(player, data, action.target(), action.value() <= 0 ? Integer.MAX_VALUE : action.value());
			case "market_slot" -> sellSlot(player, data, action.value());
			case "market_buy" -> buy(player, data, action.target(), action.value());
			case "market_shop" -> shop(player, data, action.target());
			case "market_deliver" -> deliver(player, data, action.target());
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ special items

	private void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	boolean use(ServerPlayer player, ItemStack stack) {
		if (player.getCooldowns().isOnCooldown(stack)) return false;
		if (stack.is(Specials.DOWSING_ROD)) {
			BlockPos center = player.blockPosition();
			long[] found = BlockPos.betweenClosedStream(center.offset(-12, -12, -12), center.offset(12, 12, 12))
					.filter(p -> p.closerThan(center, 12) && Tracker.isOre(player.level().getBlockState(p))).limit(500).mapToLong(BlockPos::asLong).toArray();
			CompoundTag tag = new CompoundTag();
			tag.putLongArray("ores", found);
			tag.putInt("ticks", 200);
			match.effect(player, "ores", tag);
			player.sendOverlayMessage(Component.translatable("lockout.market.ores_found", found.length).withColor(0xFFC83D));
			player.getCooldowns().addCooldown(stack, 600);
			play(player, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.7F);
			return true;
		}
		if (stack.is(Specials.ENDER_BAG)) {
			player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory, player.getEnderChestInventory()), Component.translatable("item.lockout.ender_bag")));
			play(player, SoundEvents.ENDER_CHEST_OPEN, 0.6F, 1.1F);
			return true;
		}
		if (stack.is(Specials.HOME_SCROLL)) {
			ServerLevel from = player.level();
			Vec3 left = player.position();
			player.stopRiding();
			player.teleport(player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
			player.fallDistance = 0;
			from.sendParticles(ParticleTypes.REVERSE_PORTAL, left.x, left.y + 1, left.z, 50, 0.3, 0.7, 0.3, 0.08);
			player.getCooldowns().addCooldown(stack, 100);
			stack.shrink(1);
			play(player, SoundEvents.PLAYER_TELEPORT, 1, 1.2F);
			return true;
		}
		return false;
	}

	/** Puts a charge on a surface. It eats seven by seven blocks and five deep and leaves everything that drops. */
	boolean blast(ServerPlayer player, BlockPos on, Direction face, ItemStack stack) {
		ServerLevel level = player.level();
		BlockPos start = on.immutable();
		if (fuses.containsKey(start)) return false;
		stack.shrink(1);
		int fire = match.runningTicks() + 40;
		level.playSound(null, start, SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 1, 1.3F);
		Vec3 spot = Vec3.atCenterOf(start).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.6));
		fuses.put(start, () -> {
			level.sendParticles(ParticleTypes.FLAME, spot.x, spot.y, spot.z, 2, 0.1, 0.1, 0.1, 0.01);
			level.sendParticles(ParticleTypes.SMOKE, spot.x, spot.y, spot.z, 2, 0.1, 0.1, 0.1, 0.01);
			if (match.runningTicks() < fire) return;
			fuses.remove(start);
			explode(player, level, start, face.getOpposite());
		});
		return true;
	}

	private void burn() {
		new ArrayList<>(fuses.values()).forEach(Runnable::run);
	}

	private void explode(ServerPlayer player, ServerLevel level, BlockPos start, Direction into) {
		ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
		List<ItemStack> loot = new ArrayList<>();
		for (int depth = 0; depth < 5; depth++) {
			for (int a = -3; a <= 3; a++) {
				for (int b = -3; b <= 3; b++) {
					BlockPos pos = switch (into.getAxis()) {
						case X -> start.offset(into.getStepX() * depth, a, b);
						case Y -> start.offset(a, into.getStepY() * depth, b);
						case Z -> start.offset(a, b, into.getStepZ() * depth);
					};
					BlockState state = level.getBlockState(pos);
					float hardness = state.getDestroySpeed(level, pos);
					if (state.isAir() || hardness < 0 || hardness > 30 || state.hasBlockEntity() || !state.getFluidState().isEmpty()) continue;
					for (ItemStack drop : Block.getDrops(state, level, pos, null, player, tool)) merge(loot, drop);
					level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
		}
		Vec3 center = Vec3.atCenterOf(start);
		for (ItemStack drop : loot) level.addFreshEntity(new ItemEntity(level, center.x, center.y, center.z, drop));
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
		level.playSound(null, start, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.6F, 0.9F);
	}

	private static void merge(List<ItemStack> all, ItemStack more) {
		for (ItemStack stack : all) {
			if (more.isEmpty()) return;
			if (!ItemStack.isSameItemSameComponents(stack, more)) continue;
			int moved = Math.min(more.getCount(), stack.getMaxStackSize() - stack.getCount());
			stack.grow(moved);
			more.shrink(moved);
		}
		if (!more.isEmpty()) all.add(more.copy());
	}

	/** Harvests ripe fields around and plants them again. */
	boolean harvest(ServerPlayer player, BlockPos center, ItemStack tool) {
		ServerLevel level = player.level();
		int fields = 0;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2))) {
			BlockState state = level.getBlockState(pos);
			if (!Specials.ripe(state)) continue;
			boolean seed = false;
			Item own = state.getBlock().asItem();
			for (ItemStack drop : Block.getDrops(state, level, pos, null, player, tool)) {
				if (!seed && drop.is(own)) {
					drop.shrink(1);
					seed = true;
				}
				if (!drop.isEmpty()) Block.popResource(level, pos, drop);
			}
			level.levelEvent(2001, pos, Block.getId(state));
			level.setBlock(pos, state.getBlock() instanceof CropBlock crop ? crop.getStateForAge(0) : state.setValue(NetherWartBlock.AGE, 0), Block.UPDATE_ALL);
			fields++;
		}
		if (fields > 0) {
			tool.hurtAndBreak(fields, level, player, i -> {
			});
			match.data(player).count("harvested", fields);
		}
		return fields > 0;
	}

	private void magnet(ServerPlayer player) {
		for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8))) {
			if (item.hasPickUpDelay() || item.getOwner() != null && item.getOwner() != player && item.tickCount < 100) continue;
			Vec3 way = player.position().add(0, 0.7, 0).subtract(item.position());
			item.setDeltaMovement(item.getDeltaMovement().scale(0.8).add(way.normalize().scale(Math.min(0.25, 0.7 / Math.max(1, way.length())))));
			item.needsSync = true;
		}
	}

	@Override
	public void onBlockBroken(ServerPlayer player, BlockPos pos, BlockState state) {
		ItemStack tool = player.getMainHandItem();
		boolean tree = tool.is(Specials.STAR_AXE) && state.is(BlockTags.LOGS) && !player.isShiftKeyDown();
		if (!tree && !Specials.wide(tool, state) || !chaining.add(player.getUUID())) return;
		try {
			if (tree) {
				Abilities.breakConnected(player, pos, s -> s.is(BlockTags.LOGS), 200, true);
				return;
			}
			for (BlockPos next : Specials.around(player, pos, state, tool)) {
				if (player.getMainHandItem() != tool) break;
				player.gameMode.destroyBlock(next);
			}
		} finally {
			chaining.remove(player.getUUID());
		}
	}

	@Override
	public List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		return carries(player, Specials.SMELT_CHARM) ? Abilities.smelt(player.level(), drops) : drops;
	}

	@Override
	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		PlayerData data = match.data(player);
		data.count("kills", 1);
		if (!(victim instanceof Enemy) || !carries(player, Specials.BOUNTY_COIN)) return;
		int coins = 4 + Math.round(Math.min(200, victim.getMaxHealth()) * 0.5F);
		data.count("coins", coins);
		data.count("earned", coins);
		received(player, "lockout:bounty_coin", 1, coins, "bounty");
	}

	@Override
	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
		if (stat.getType() == Stats.BLOCK_MINED && Tracker.isOre(((Block) stat.getValue()).defaultBlockState())) match.data(player).count("ores", amount);
	}

	@Override
	public void onDeath(ServerPlayer player, DamageSource source) {
		PlayerData data = match.data(player);
		data.count("deaths", 1);
		int lost = data.stat("coins") * match.settings.getInt("market_death") / 100;
		if (lost <= 0) return;
		data.count("coins", -lost);
		if (source.getEntity() instanceof ServerPlayer killer && killer != player && match.isPlaying(killer)) {
			match.data(killer).count("coins", lost);
			news(data.team, "bone", "lockout.market.news.robbed", data.name, match.data(killer).name, Integer.toString(lost));
			received(killer, "gold_nugget", 1, lost, "bounty");
		} else {
			news(data.team, "bone", "lockout.market.news.death", data.name, Integer.toString(lost));
		}
		received(player, "bone", 1, -lost, "death");
	}

	// ------------------------------------------------------------------ end

	@Override
	public void timeUp(GameState state) {
		if (!state.isPlaying()) return;
		if (match.settings.get("market_wealth").equals("all")) match.playing().forEach(this::liquidate);
		sample();
		List<Team> ranking = match.activeTeams().stream().sorted(Comparator.comparingInt(this::coins).reversed()).toList();
		boolean draw = ranking.isEmpty() || ranking.size() > 1 && coins(ranking.get(0)) == coins(ranking.get(1));
		match.finish(draw ? null : ranking.getFirst().id);
	}

	/** At closing time everything in the pockets counts too, at the price of the moment. */
	private void liquidate(ServerPlayer player) {
		double value = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			Goods.Worth worth = Goods.of(market(), player.getInventory().getItem(slot));
			if (worth != null) value += market().quoteSale(worth.good(), worth.units());
		}
		PlayerData data = match.data(player);
		data.count("stock", (int) value);
		data.count("coins", (int) value);
	}

	private int coins(Team team) {
		return team.members.stream().map(match::data).filter(d -> d != null).mapToInt(d -> d.stat("coins")).sum();
	}

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		match.effect(player, "market_catalog", catalog());
	}

	// ------------------------------------------------------------------ snapshot

	/** Everything that stays the same for the whole round. */
	private CompoundTag catalog() {
		CompoundTag tag = new CompoundTag();
		ListTag roots = new ListTag();
		market().roots().forEach(r -> roots.add(StringTag.valueOf(r.id + "|" + r.category + "|" + r.base)));
		tag.put("roots", roots);
		ListTag goods = new ListTag();
		market().goods().values().forEach(g -> goods.add(StringTag.valueOf(g.id() + "|" + g.base() + "|" + g.root() + "|" + (g.buy() ? 1 : 0))));
		tag.put("goods", goods);
		ListTag shop = new ListTag();
		Lockout.data().shop.values().forEach(o -> shop.add(StringTag.valueOf(GSON.toJson(o))));
		tag.put("shop", shop);
		ListTag economy = new ListTag();
		Lockout.data().economy.values().forEach(e -> economy.add(StringTag.valueOf(GSON.toJson(e))));
		tag.put("economy", economy);
		tag.putDouble("swing", switch (match.settings.get("market_swing")) {
			case "calm" -> 0.6;
			case "wild" -> 1.6;
			default -> 1;
		});
		return tag;
	}

	private boolean othersVisible() {
		return switch (match.settings.get("market_board")) {
			case "hidden" -> false;
			case "late" -> match.timer() > 10 * 60 * 20 || !match.state().isPlaying();
			default -> true;
		};
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		int now = match.runningTicks();
		CompoundTag m = new CompoundTag();
		m.putBoolean("alone", alone);
		boolean open = othersVisible() || data.team == PlayerData.SPECTATOR || !match.state().isPlaying();
		ListTag people = new ListTag();
		for (PlayerData p : match.players()) {
			if (p.team == PlayerData.SPECTATOR) continue;
			CompoundTag t = new CompoundTag();
			t.putString("name", p.name);
			t.putInt("team", p.team);
			t.putInt("coins", open || p.team == data.team ? p.stat("coins") : -1);
			t.putBoolean("me", p == data);
			people.add(t);
		}
		m.put("players", people);
		if (market != null) m.putIntArray("prices", market.snapshot());
		ListTag active = new ListTag();
		for (Running r : running) {
			CompoundTag t = new CompoundTag();
			t.putString("id", r.event.id());
			t.putInt("until", r.until);
			active.add(t);
		}
		m.put("events", active);
		if (nextAt >= 0 && nextAt - now <= RUMOUR && !next.isEmpty()) {
			m.putString("rumour", next);
			m.putInt("rumourAt", nextAt);
		}
		ListTag wanted = new ListTag();
		for (Order o : orders) {
			CompoundTag t = new CompoundTag();
			t.putString("item", o.item);
			t.putInt("count", o.count);
			t.putInt("reward", o.reward);
			t.putInt("until", o.until);
			wanted.add(t);
		}
		m.put("orders", wanted);
		tolls.forEach((team, until) -> {
			m.putInt("tollTeam", team);
			m.putInt("tollUntil", until);
		});
		m.putBoolean("free", runs("free_trade"));
		if (data.team != PlayerData.SPECTATOR) {
			m.putDouble("sale", saleFactor(viewer, data));
			if (market != null) m.putIntArray("shop", Lockout.data().shop.values().stream().mapToInt(o -> shopPrice(data, o)).toArray());
		}
		ListTag feed = new ListTag();
		List<Report.Entry> course = report.course();
		course.subList(Math.max(0, course.size() - 24), course.size()).forEach(e -> feed.add(e.save()));
		m.put("news", feed);
		tag.put("market", m);
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", result());
	}

	private CompoundTag result() {
		List<PlayerData> ranking = match.players().stream().filter(d -> d.team != PlayerData.SPECTATOR)
				.sorted(Comparator.comparingInt((PlayerData d) -> -d.stat("coins")).thenComparingInt(d -> -d.stat("earned"))).toList();
		ListTag awards = new ListTag();
		Report.award(awards, "big_deal", ranking, "best", 100);
		Report.award(awards, "supplier", ranking, "orders", 1);
		Report.award(awards, "big_spender", ranking, "spent", 200);
		Report.award(awards, "miner", ranking, "ores", 1);
		Report.award(awards, "farmer", ranking, "harvested", 10);
		CompoundTag tag = report.write(List.of("coins:gold_ingot", "earned:emerald", "best:diamond", "sold:chest", "spent:bundle", "orders:bell", "deaths:bone"), ranking, awards);
		CompoundTag lines = new CompoundTag();
		ranking.forEach(d -> lines.putIntArray(d.name, chart.getOrDefault(d.id, List.of()).stream().mapToInt(Integer::intValue).toArray()));
		tag.put("chart", lines);
		tag.putInt("chartStep", CHART_STEP);
		return tag;
	}

	// ------------------------------------------------------------------ storage

	@Override
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		CompoundTag prices = new CompoundTag();
		for (int i = 0; i < market().roots().size(); i++) {
			ListTag values = new ListTag();
			for (double value : market.state(i)) values.add(net.minecraft.nbt.DoubleTag.valueOf(value));
			prices.put(market.roots().get(i).id, values);
		}
		tag.put("prices", prices);
		CompoundTag active = new CompoundTag();
		running.forEach(r -> active.putInt(r.event.id(), r.until));
		tag.put("events", active);
		ListTag before = new ListTag();
		recent.forEach(id -> before.add(StringTag.valueOf(id)));
		tag.put("recent", before);
		tag.putString("next", next);
		tag.putInt("nextAt", nextAt);
		tag.putInt("nextOrder", nextOrder);
		tag.putBoolean("alone", alone);
		ListTag wanted = new ListTag();
		for (Order o : orders) wanted.add(StringTag.valueOf(o.item + "|" + o.count + "|" + o.reward + "|" + o.until));
		tag.put("orders", wanted);
		CompoundTag gates = new CompoundTag();
		tolls.forEach((team, until) -> gates.putInt(Integer.toString(team), until));
		tag.put("tolls", gates);
		CompoundTag sales = new CompoundTag();
		soldBy.forEach((id, all) -> {
			CompoundTag own = new CompoundTag();
			all.forEach(own::putInt);
			sales.put(id.toString(), own);
		});
		tag.put("sold", sales);
		CompoundTag lines = new CompoundTag();
		chart.forEach((id, list) -> lines.putIntArray(id.toString(), list.stream().mapToInt(Integer::intValue).toArray()));
		tag.put("chart", lines);
		tag.put("course", report.save());
		return tag;
	}

	@Override
	public void load(CompoundTag tag) {
		stored = tag.getCompoundOrEmpty("prices");
		CompoundTag active = tag.getCompoundOrEmpty("events");
		active.keySet().forEach(id -> {
			MarketDef.Economy event = Lockout.data().economy.get(id);
			if (event != null) running.add(new Running(event, active.getIntOr(id, 0)));
		});
		tag.getListOrEmpty("recent").forEach(t -> t.asString().ifPresent(recent::add));
		next = tag.getStringOr("next", "");
		nextAt = tag.getIntOr("nextAt", -1);
		if (!Lockout.data().economy.containsKey(next)) planEvent(match.runningTicks());
		nextOrder = tag.getIntOr("nextOrder", FIRST_ORDER);
		alone = tag.getBooleanOr("alone", false);
		tag.getListOrEmpty("orders").forEach(t -> t.asString().map(s -> s.split("\\|")).ifPresent(p ->
				orders.add(new Order(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])))));
		CompoundTag gates = tag.getCompoundOrEmpty("tolls");
		gates.keySet().forEach(k -> tolls.put(Integer.parseInt(k), gates.getIntOr(k, 0)));
		CompoundTag sales = tag.getCompoundOrEmpty("sold");
		sales.keySet().forEach(k -> {
			CompoundTag own = sales.getCompoundOrEmpty(k);
			Map<String, Integer> all = new HashMap<>();
			own.keySet().forEach(root -> all.put(root, own.getIntOr(root, 0)));
			soldBy.put(UUID.fromString(k), all);
		});
		CompoundTag lines = tag.getCompoundOrEmpty("chart");
		lines.keySet().forEach(k -> chart.put(UUID.fromString(k), new ArrayList<>(Arrays.stream(lines.getIntArray(k).orElse(new int[0])).boxed().toList())));
		report.load(tag.getListOrEmpty("course"));
	}
}
