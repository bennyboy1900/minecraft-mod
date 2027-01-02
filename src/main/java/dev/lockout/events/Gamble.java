package dev.lockout.events;

import dev.lockout.core.Casino;
import dev.lockout.market.Goods;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Four tables of a casino: upgrade, crates, rocket and contract. Sneaking opens the screen. What somebody puts in stays in
 * the pockets until the button is pressed, and the server decides everything at that moment. The rest is show.
 */
public abstract class Gamble extends Run {
	/** Ticks of the show between the button and the prize in the pocket. The screens use the same numbers. */
	public static final int SPIN = 92, REEL = 118, MIX = 76;
	/** From this value on everybody hears about it. */
	private static final double NEWS = 50;

	/** Part of a slot of the inventory. */
	record Cell(int slot, int count) {
	}

	private record Owed(UUID player, List<ItemStack> stacks, int due, Component news) {
	}

	private final List<Owed> owed = new ArrayList<>();
	private final Set<UUID> informed = new HashSet<>();

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		// The last channel is no patient one: when an event wants everybody for itself, all debts are settled first.
		g.add("gamble_upgrade", "netherite_ingot", "mixed", 3, 90, 1.5, "sneak card gamble", s -> true, Upgrade::new);
		g.add("gamble_cases", "chest", "mixed", 3, 90, 1.5, "sneak card gamble", s -> true, Crates::new);
		g.add("gamble_crash", "firework_rocket", "mixed", 3, 90, 1.5, "sneak card gamble", s -> true, Crash::new);
		g.add("gamble_tradeup", "diamond", "mixed", 3, 90, 1.5, "sneak card gamble", s -> true, TradeUp::new);
		return g.list;
	}

	protected Values values() {
		return Values.of(match.server.overworld());
	}

	@Override
	protected void join(ServerPlayer player) {
		if (informed.add(player.getUUID())) show(player, "gamble_values", values().write());
	}

	// ------------------------------------------------------------------ stakes

	/** Both sides add this up, so that nobody plays with something else than what is on the screen. */
	public static int check(List<ItemStack> stacks) {
		int sum = 17;
		for (ItemStack stack : stacks) sum = sum * 31 + Item.getId(stack.getItem()) * 67 + stack.getCount();
		return sum;
	}

	static List<Cell> cells(String code) {
		List<Cell> list = new ArrayList<>();
		for (String part : code.split(",")) {
			String[] numbers = part.split(":");
			list.add(new Cell(Integer.parseInt(numbers[0]), Integer.parseInt(numbers[1])));
		}
		return list;
	}

	/** What the cells point at, or null if any of it is not there or not allowed. */
	static List<ItemStack> look(ServerPlayer player, List<Cell> cells, int check) {
		Map<Integer, Integer> used = new HashMap<>();
		List<ItemStack> stacks = new ArrayList<>();
		for (Cell cell : cells) {
			if (cell.slot < 0 || cell.slot >= Inventory.INVENTORY_SIZE || cell.count < 1) return null;
			ItemStack stack = player.getInventory().getItem(cell.slot);
			if (!Values.takes(stack) || used.merge(cell.slot, cell.count, Integer::sum) > stack.getCount()) return null;
			stacks.add(stack.copyWithCount(cell.count));
		}
		return stacks.isEmpty() || check(stacks) != check ? null : stacks;
	}

	static void take(ServerPlayer player, List<Cell> cells) {
		for (Cell cell : cells) player.getInventory().removeItem(cell.slot, cell.count);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		String[] parts = what.split(" ");
		if (!player.isAlive() || !parts[0].startsWith("g_")) return;
		try {
			List<Cell> cells = parts.length > 1 ? cells(parts[1]) : List.of();
			List<ItemStack> stake = cells.isEmpty() ? List.of() : look(player, cells, value);
			// The pockets have changed in the meantime.
			if (stake == null || !play(player, parts[0], cells, stake, parts.length > 2 ? parts[2] : "")) show(player, "gamble_no", new CompoundTag());
		} catch (NumberFormatException | IndexOutOfBoundsException e) {
			show(player, "gamble_no", new CompoundTag());
		}
	}

	/** @return false if that is not possible right now */
	protected abstract boolean play(ServerPlayer player, String what, List<Cell> cells, List<ItemStack> stake, String target);

	protected double worth(List<ItemStack> stacks) {
		return stacks.stream().mapToDouble(values()::of).sum();
	}

	// ------------------------------------------------------------------ prizes

	protected boolean busy(ServerPlayer player) {
		return owed.stream().anyMatch(o -> o.player.equals(player.getUUID()));
	}

	/** Paid out when the show is over, however that comes about. */
	protected void owe(ServerPlayer player, List<ItemStack> stacks, int ticks, double stake) {
		double value = worth(stacks);
		boolean big = !stacks.isEmpty() && value >= NEWS && value >= stake * 3;
		owed.add(new Owed(player.getUUID(), stacks, time + ticks, big ? Component.translatable("event.lockout.gamble.news", player.getDisplayName(), stacks.stream().filter(s -> ItemStack.isSameItemSameComponents(s, stacks.getFirst())).mapToInt(ItemStack::getCount).sum(), stacks.getFirst().getHoverName()) : null));
	}

	private void pay(ServerPlayer player, Owed debt) {
		for (ItemStack stack : debt.stacks) {
			// The pockets of the dead are empty by the time they get up again.
			if (player.isAlive()) Gifts.hand(player, stack);
			else drop(player.level(), player.position(), stack.copy());
		}
		if (debt.news != null) party(player, debt.news);
	}

	protected void party(ServerPlayer player, Component news) {
		particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, player.position().add(0, 1, 0), 60, 0.4, 0.4);
		for (ServerPlayer p : match.online()) if (p != player) {
			p.sendOverlayMessage(news.copy().withColor(0xFFC83D));
			sound(p, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7F, 1.1F);
		}
	}

	@Override
	protected void tick() {
		if (owed.isEmpty()) return;
		for (Owed debt : List.copyOf(owed)) {
			ServerPlayer player = match.server.getPlayerList().getPlayer(debt.player);
			if (time < debt.due || player == null || !player.isAlive()) continue;
			owed.remove(debt);
			pay(player, debt);
		}
	}

	@Override
	protected void leave(ServerPlayer player) {
		informed.remove(player.getUUID());
		settle(player);
	}

	private void settle(ServerPlayer player) {
		for (Owed debt : List.copyOf(owed)) if (debt.player.equals(player.getUUID())) {
			owed.remove(debt);
			pay(player, debt);
		}
	}

	@Override
	protected void stop() {
		match.server.getPlayerList().getPlayers().forEach(this::settle);
	}

	// ------------------------------------------------------------------ upgrade

	/** A stack of something for a chance on something better, or on a lot of something cheaper. */
	static final class Upgrade extends Gamble {
		@Override
		protected boolean play(ServerPlayer player, String what, List<Cell> cells, List<ItemStack> stake, String wish) {
			Values values = values();
			String[] parts = wish.split("\\*", 2);
			String target = parts[1];
			int amount = Integer.parseInt(parts[0]);
			if (stake.isEmpty() || busy(player) || amount < 1 || amount > Casino.MOST || !values.prize(target)) return false;
			// One stack of one thing, wherever it was in the pockets.
			int count = stake.stream().mapToInt(ItemStack::getCount).sum();
			if (count > stake.getFirst().getMaxStackSize() || stake.stream().anyMatch(s -> !ItemStack.isSameItemSameComponents(s, stake.getFirst()))) return false;
			double worth = worth(stake), chance = Casino.chance(worth, values.all.get(target) * amount), roll = random.nextDouble();
			take(player, cells);
			owe(player, roll < chance ? stacks(target, amount) : List.of(), SPIN, worth);
			CompoundTag tag = new CompoundTag();
			tag.putDouble("chance", chance);
			tag.putDouble("roll", roll);
			tag.putString("target", target);
			tag.putInt("amount", amount);
			show(player, "gamble_spin", tag);
			return true;
		}

		private static List<ItemStack> stacks(String id, int amount) {
			int most = Goods.stack(id, 1).getMaxStackSize();
			List<ItemStack> list = new ArrayList<>();
			for (int left = amount; left > 0; left -= most) list.add(Goods.stack(id, Math.min(left, most)));
			return list;
		}
	}

	// ------------------------------------------------------------------ crates

	static final class Crates extends Gamble {
		@Override
		protected boolean play(ServerPlayer player, String what, List<Cell> cells, List<ItemStack> stake, String target) {
			Casino.Crate crate = Casino.crate(target);
			if (crate == null || stake.size() != 1 || busy(player) || stake.getFirst().getCount() != 1 || !Goods.id(stake.getFirst()).equals(crate.key())) return false;
			Casino.Table table = crate.table(values().all);
			int index = table.pick(random.nextDouble());
			Casino.Prize prize = table.prizes().get(index);
			take(player, cells);
			owe(player, List.of(Goods.stack(prize.item(), prize.count())), REEL, worth(stake));
			CompoundTag tag = new CompoundTag();
			tag.putString("crate", target);
			tag.putInt("index", index);
			show(player, "gamble_reel", tag);
			return true;
		}
	}

	// ------------------------------------------------------------------ contract

	static final class TradeUp extends Gamble {
		@Override
		protected void start() {
			data.putInt("seed", random.nextInt());
		}

		@Override
		protected boolean play(ServerPlayer player, String what, List<Cell> cells, List<ItemStack> stake, String target) {
			if (stake.size() != Casino.CONTRACT || busy(player) || stake.stream().anyMatch(s -> s.getCount() != 1)) return false;
			double worth = worth(stake);
			Casino.Table table = Casino.contract(values().pool, worth, seed(stake, data.getIntOr("seed", 0)));
			int index = table.pick(random.nextDouble());
			Casino.Prize prize = table.prizes().get(index);
			take(player, cells);
			owe(player, List.of(Goods.stack(prize.item(), prize.count())), MIX, worth);
			CompoundTag tag = new CompoundTag();
			tag.putInt("index", index);
			show(player, "gamble_mix", tag);
			return true;
		}
	}

	/** The order does not matter, the things do. */
	public static long seed(List<ItemStack> stake, int event) {
		long sum = event;
		for (ItemStack stack : stake) sum += Goods.id(stack).hashCode() * 0x9E3779B97F4A7C15L;
		return sum;
	}

	// ------------------------------------------------------------------ crash

	/** Everybody sits at the same table and watches the same rocket. */
	static final class Crash extends Gamble {
		private static final int COUNTDOWN = 120, HURRY = 40, AFTER = 70, HIGHEST = 50;

		private static final class Bet {
			final String name;
			final List<ItemStack> stacks;
			final double worth;
			/** For the flight after this one. */
			boolean later;
			/** Multiplier at which the player got out, 0 while still on board. */
			double out;

			Bet(String name, List<ItemStack> stacks, double worth, boolean later) {
				this.name = name;
				this.stacks = stacks;
				this.worth = worth;
				this.later = later;
			}
		}

		private final Map<UUID, Bet> bets = new LinkedHashMap<>();
		private String phase = "wait";
		/** Begin of the phase, or the end of the countdown. */
		private int at;
		private double crash;
		private int lastOut;

		@Override
		protected void start() {
			enter("wait", 0);
		}

		private void enter(String phase, int at) {
			this.phase = phase;
			this.at = at;
			data.putString("phase", phase);
			data.putInt("at", at);
			match.markDirty();
		}

		private double multiplier() {
			return Math.min(HIGHEST, Casino.multiplier(time - at));
		}

		/** A flight needs time, so the last one starts a while before the end. */
		private boolean closed() {
			return left() < 240;
		}

		@Override
		protected boolean play(ServerPlayer player, String what, List<Cell> cells, List<ItemStack> stake, String target) {
			Bet mine = bets.get(player.getUUID());
			boolean flying = phase.equals("fly");
			switch (what) {
				case "g_bet" -> {
					boolean over = mine != null && (mine.out > 0 || phase.equals("boom"));
					if (stake.isEmpty() || stake.size() > 5 || closed() || mine != null && !over) return false;
					take(player, cells);
					bets.put(player.getUUID(), new Bet(player.getGameProfile().name(), stake, worth(stake), flying || phase.equals("boom")));
				}
				case "g_back" -> {
					if (mine == null || mine.out > 0 || !mine.later && !phase.equals("wait") && !phase.equals("count")) return false;
					refund(player, mine);
					bets.remove(player.getUUID());
				}
				case "g_out" -> {
					if (mine == null || !flying || mine.later || mine.out > 0) return false;
					out(player, mine, multiplier());
				}
				default -> {
					return false;
				}
			}
			match.markDirty();
			return true;
		}

		private void refund(ServerPlayer player, Bet bet) {
			owe(player, bet.stacks, 0, bet.worth);
		}

		private void out(ServerPlayer player, Bet bet, double multiplier) {
			bet.out = multiplier;
			lastOut = time;
			List<ItemStack> all = new ArrayList<>();
			Values values = values();
			for (ItemStack stack : bet.stacks) all.addAll(values.payout(stack, multiplier, values.coins(stack)));
			owe(player, all, 0, bet.worth);
			CompoundTag tag = new CompoundTag();
			tag.putDouble("x", multiplier);
			tag.put("items", items(all.subList(0, Math.min(8, all.size()))));
			show(player, "gamble_out", tag);
			match.markDirty();
		}

		private ListTag items(List<ItemStack> stacks) {
			ListTag list = new ListTag();
			for (ItemStack stack : stacks) {
				CompoundTag t = new CompoundTag();
				t.store("item", ItemStack.CODEC, match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack);
				list.add(t);
			}
			return list;
		}

		private List<Map.Entry<UUID, Bet>> aboard() {
			return bets.entrySet().stream().filter(e -> !e.getValue().later && e.getValue().out == 0).toList();
		}

		@Override
		protected void tick() {
			super.tick();
			switch (phase) {
				case "wait" -> {
					if (!aboard().isEmpty()) enter("count", time + COUNTDOWN);
				}
				case "count" -> {
					if (aboard().isEmpty()) enter("wait", time);
					else if (at > time + HURRY && players().stream().allMatch(p -> bets.containsKey(p.getUUID()))) enter("count", time + HURRY);
					else if (time >= at) {
						crash = Casino.crashAt(random.nextDouble());
						lastOut = time;
						enter("fly", time);
					}
				}
				case "fly" -> {
					double now = multiplier();
					List<Map.Entry<UUID, Bet>> aboard = aboard();
					if (now >= crash) boom(crash, false);
					else if (now >= HIGHEST || left() < 25) {
						// Out of sight or out of time: whoever is still on board has made it.
						for (var e : aboard) {
							ServerPlayer player = match.server.getPlayerList().getPlayer(e.getKey());
							if (player != null) out(player, e.getValue(), now);
						}
						boom(now, true);
					} else if (aboard.isEmpty() && time > lastOut + 60) boom(crash, true);
				}
				default -> {
					if (time < at + AFTER) return;
					bets.values().removeIf(b -> !b.later);
					bets.values().forEach(b -> b.later = false);
					enter("wait", time);
				}
			}
		}

		/** @param gone nobody was hurt, the rocket only went out of sight */
		private void boom(double multiplier, boolean gone) {
			data.putDouble("x", Math.min(HIGHEST, multiplier));
			data.putBoolean("gone", gone);
			enter("boom", time);
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			ListTag seats = new ListTag();
			bets.forEach((id, bet) -> {
				CompoundTag t = new CompoundTag();
				t.putString("id", id.toString());
				t.putString("name", bet.name);
				t.putDouble("worth", bet.worth);
				t.putDouble("out", bet.out);
				t.putBoolean("later", bet.later);
				seats.add(t);
			});
			tag.put("seats", seats);
			tag.putBoolean("closed", closed());
			Bet mine = bets.get(viewer.getUUID());
			if (mine == null) return;
			ListTag items = items(mine.stacks);
			for (int i = 0; i < items.size(); i++) {
				ListTag coins = new ListTag();
				values().coins(mine.stacks.get(i)).forEach(c -> coins.add(StringTag.valueOf(c)));
				((CompoundTag) items.get(i)).put("coins", coins);
			}
			tag.put("mine", items);
		}

		/** Whoever is in the air gets what the rocket has made so far, everybody else gets the stake back. */
		private void leaveTable(ServerPlayer player) {
			Bet bet = bets.get(player.getUUID());
			if (bet == null || bet.out > 0) return;
			if (bet.later || phase.equals("wait") || phase.equals("count")) refund(player, bet);
			else if (phase.equals("fly") && multiplier() < crash) out(player, bet, multiplier());
			bets.remove(player.getUUID());
			match.markDirty();
		}

		@Override
		protected void leave(ServerPlayer player) {
			leaveTable(player);
			super.leave(player);
		}

		@Override
		protected void stop() {
			match.server.getPlayerList().getPlayers().forEach(this::leaveTable);
			super.stop();
		}
	}
}
