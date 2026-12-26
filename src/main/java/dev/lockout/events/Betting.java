package dev.lockout.events;

import dev.lockout.core.Wager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Friends against friends: one question about the next three minutes, everybody puts something in, and whoever is closest
 * gets what the others have risked. Items and pieces of oneself count by their value.
 */
public final class Betting extends Parlour {
	/**
	 * @param who   true: which player, false: a number for all players together
	 * @param count what is counted, see {@link #add}
	 * @param usual first suggestion per player
	 */
	record Question(String id, String icon, boolean who, String count, int usual, Predicate<Betting> when) {
	}

	private static final Predicate<Betting> ALWAYS = b -> true;
	static final List<Question> QUESTIONS = List.of(
			new Question("who_death", "skeleton_skull", true, "deaths", 0, Betting::mortal), new Question("who_jumps", "rabbit_foot", true, "jumps", 0, ALWAYS),
			new Question("who_mined", "iron_pickaxe", true, "mined", 0, ALWAYS), new Question("who_walked", "leather_boots", true, "walked", 0, ALWAYS),
			new Question("who_hurt", "shield", true, "hurt", 0, ALWAYS), new Question("who_kills", "iron_sword", true, "kills", 0, ALWAYS),
			new Question("who_placed", "bricks", true, "placed", 0, ALWAYS), new Question("who_sneaked", "leather_leggings", true, "sneaked", 0, ALWAYS), new Question("who_punches", "piston", true, "punches", 0, ALWAYS),
			new Question("all_jumps", "slime_ball", false, "jumps", 40, ALWAYS), new Question("all_mined", "diamond_pickaxe", false, "mined", 50, ALWAYS),
			new Question("all_walked", "compass", false, "walked", 350, ALWAYS), new Question("all_hurt", "poppy", false, "hurt", 8, ALWAYS),
			new Question("all_kills", "zombie_head", false, "kills", 5, ALWAYS), new Question("all_placed", "oak_planks", false, "placed", 15, ALWAYS), new Question("all_punches", "bone", false, "punches", 100, ALWAYS));

	/** Whoever risks nothing cannot win anything either. */
	public static final int LEAST = 5;
	public static final int SLOTS = 5, STATS = 3, HIGHEST = 9999;
	private static final int THINK = 75, REVEAL = 110, RESULT = 200;

	private static final class Bet {
		final UUID owner;
		final String name;
		final int number;
		final UUID player;
		final List<ItemStack> items;
		final Map<Fortune.Stat, Integer> stats;
		final double worth;

		Bet(UUID owner, String name, int number, UUID player, List<ItemStack> items, Map<Fortune.Stat, Integer> stats, double worth) {
			this.owner = owner;
			this.name = name;
			this.number = number;
			this.player = player;
			this.items = items;
			this.stats = stats;
			this.worth = worth;
		}
	}

	private record Owed(UUID player, List<ItemStack> stacks) {
	}

	private Question question = QUESTIONS.get(1);
	private final Map<UUID, Bet> bets = new LinkedHashMap<>();
	private final List<Owed> owed = new ArrayList<>();
	private final Map<UUID, Double> counted = new HashMap<>();
	/** Kept for those who have left, their jumps still count for the result. */
	private final Map<UUID, String> names = new HashMap<>();
	private boolean settled;
	private boolean changed;
	private CompoundTag result;

	/** Somebody may die without that being the end of everything. */
	private boolean mortal() {
		return !match.settings.on("event_death_ends") && mode.lives() != 1;
	}

	@Override
	protected void start() {
		if (players().size() < 2) {
			endNow();
			return;
		}
		question = choose(QUESTIONS.stream().filter(q -> q.when.test(this)).toList());
		each(p -> names.put(p.getUUID(), p.getGameProfile().name()));
		each(p -> show(p, "gamble_values", values().write()));
		open(THINK);
	}

	private Values values() {
		return Values.of(match.server.overworld());
	}

	@Override
	protected void join(ServerPlayer player) {
		names.put(player.getUUID(), player.getGameProfile().name());
		if (asking()) show(player, "gamble_values", values().write());
	}

	// ------------------------------------------------------------------ stakes

	/** bet [slot:count,...] tip/stat:count,... */
	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.startsWith("bet")) return;
		String[] parts = what.split(" ");
		if (!asking() || !player.isAlive()) return;
		switch (parts[0]) {
			case "bet_pass" -> {
				if (!bets.containsKey(player.getUUID())) done(player, true);
			}
			case "bet_back" -> {
				Bet mine = bets.remove(player.getUUID());
				if (mine != null) refund(mine);
				done(player, false);
				sync(player);
			}
			case "bet_place" -> {
				boolean fine;
				try {
					fine = place(player, parts, value);
				} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
					fine = false;
				}
				if (!fine) show(player, "gamble_no", new CompoundTag());
			}
			default -> {
			}
		}
	}

	private boolean place(ServerPlayer player, String[] parts, int check) {
		if (bets.containsKey(player.getUUID())) return false;
		boolean items = parts.length > 2;
		List<Gamble.Cell> cells = items ? Gamble.cells(parts[1]) : List.of();
		List<ItemStack> stake = items ? Gamble.look(player, cells, check) : List.of();
		if (stake == null || stake.size() > SLOTS) return false;
		String[] rest = parts[parts.length - 1].split("/", -1);
		int number = -1;
		if (question.who) {
			if (!names.containsKey(UUID.fromString(rest[0]))) return false;
		} else {
			number = Integer.parseInt(rest[0]);
			if (number < 0 || number > HIGHEST) return false;
		}
		Map<Fortune.Stat, Integer> stats = new EnumMap<>(Fortune.Stat.class);
		double worth = stake.stream().mapToDouble(values()::of).sum();
		if (rest.length > 1 && !rest[1].isEmpty()) for (String part : rest[1].split(",")) {
			String[] pair = part.split(":");
			Fortune.Stat stat = Fortune.Stat.values()[Integer.parseInt(pair[0])];
			int count = Integer.parseInt(pair[1]);
			if (count < 1 || count > STATS || count > mode.fortune().spare(player, stat) || stats.put(stat, count) != null) return false;
			worth += stat.value * count;
		}
		if (worth < LEAST) return false;
		Gamble.take(player, cells);
		stats.forEach((stat, count) -> mode.fortune().add(player.getUUID(), stat, -count));
		bets.put(player.getUUID(), new Bet(player.getUUID(), player.getGameProfile().name(), number, question.who ? UUID.fromString(rest[0]) : null, stake, stats, worth));
		sync(player);
		each(p -> sound(p, named("block.chain.place"), 1, 1.2F));
		done(player, true);
		return true;
	}

	/** While the world stands still nobody else tells the player what is left in the pockets. */
	private static void sync(ServerPlayer player) {
		player.inventoryMenu.broadcastChanges();
	}

	private void refund(Bet bet) {
		UUID id = bet.owner;
		bet.stats.forEach((stat, count) -> mode.fortune().add(id, stat, count));
		if (!bet.items.isEmpty()) owed.add(new Owed(id, bet.items));
		pay();
	}

	/** To whoever is on their feet. The dead have to get up first, their pockets would be emptied. */
	private void pay() {
		for (Owed debt : List.copyOf(owed)) {
			ServerPlayer player = match.server.getPlayerList().getPlayer(debt.player);
			if (player == null || !player.isAlive()) continue;
			owed.remove(debt);
			debt.stacks.forEach(s -> Gifts.hand(player, s));
			sync(player);
		}
	}

	private void payNow(ServerPlayer player) {
		for (Owed debt : List.copyOf(owed)) if (debt.player.equals(player.getUUID())) {
			owed.remove(debt);
			for (ItemStack stack : debt.stacks) {
				if (player.isAlive()) Gifts.hand(player, stack);
				else drop(player.level(), player.position(), stack.copy());
			}
		}
	}

	/** The bet of somebody who leaves is off. */
	@Override
	protected void leave(ServerPlayer player) {
		Bet bet = settled ? null : bets.get(player.getUUID());
		if (bet != null) {
			refund(bet);
			bets.remove(player.getUUID());
			match.markDirty();
		}
		payNow(player);
	}

	@Override
	protected int decide() {
		if (bets.size() >= 2) {
			each(p -> sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.5F, 1.2F));
			return REVEAL;
		}
		callOff("few");
		return 60;
	}

	@Override
	protected void closed() {
		if (settled) endNow();
	}

	private void callOff(String why) {
		settled = true;
		List.copyOf(bets.values()).forEach(this::refund);
		result = new CompoundTag();
		result.putString("why", why);
		rows(new boolean[bets.size()], new double[bets.size()], null);
	}

	// ------------------------------------------------------------------ counting

	private void add(ServerPlayer player, String what, double amount) {
		if (settled || halts() || !question.count.equals(what)) return;
		counted.merge(player.getUUID(), amount, Double::sum);
		changed = true;
	}

	@Override
	protected void stat(ServerPlayer player, Stat<?> stat, int amount) {
		if (stat == Stats.CUSTOM.get(Stats.JUMP)) add(player, "jumps", amount);
		else if (stat == Stats.CUSTOM.get(Stats.CROUCH_TIME)) add(player, "sneaked", amount / 20.0);
		else if (stat == Stats.CUSTOM.get(Stats.WALK_ONE_CM) || stat == Stats.CUSTOM.get(Stats.SPRINT_ONE_CM) || stat == Stats.CUSTOM.get(Stats.CROUCH_ONE_CM)) add(player, "walked", amount / 100.0);
		else if (stat.getType() == Stats.ITEM_USED && stat.getValue() instanceof Item item && item instanceof BlockItem) add(player, "placed", amount);
	}

	@Override
	protected void broken(ServerPlayer player, BlockPos pos, BlockState state) {
		add(player, "mined", 1);
	}

	@Override
	protected void kill(ServerPlayer player, LivingEntity victim) {
		if (victim != player) add(player, "kills", 1);
	}

	@Override
	protected void hurt(ServerPlayer player, DamageSource source, float amount) {
		// In hearts, as everybody sees it.
		add(player, "hurt", Math.min(amount, player.getMaxHealth()) / 2.0);
	}

	@Override
	protected void punch(ServerPlayer player) {
		add(player, "punches", 1);
	}

	@Override
	protected void fallen(LivingEntity victim) {
		if (victim instanceof ServerPlayer player && match.isPlaying(player)) add(player, "deaths", 1);
	}

	private double sum() {
		return counted.values().stream().mapToDouble(d -> d).sum();
	}

	@Override
	protected void tick() {
		if (!owed.isEmpty()) pay();
		if (settled || halts()) return;
		if (changed && every(10)) {
			changed = false;
			match.markDirty();
		}
		int end = length - RESULT;
		if (time >= end - 100 && time < end && (end - time) % 20 == 0) each(p -> sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1, 1.3F));
		// The first death decides at once.
		if (time >= end || question.id.equals("who_death") && !counted.isEmpty()) settle();
	}

	// ------------------------------------------------------------------ result

	private void settle() {
		if (bets.size() < 2) {
			callOff("few");
			finishSoon();
			return;
		}
		List<Bet> all = new ArrayList<>(bets.values());
		boolean[] right = new boolean[all.size()];
		double[] off = new double[all.size()];
		if (question.who) {
			double most = counted.values().stream().mapToDouble(d -> d).max().orElse(0);
			for (int i = 0; i < right.length; i++) {
				off[i] = most - counted.getOrDefault(all.get(i).player, 0.0);
				right[i] = most > 0 && off[i] < 1e-6;
			}
		} else {
			long number = Math.round(sum());
			right = Wager.closest(all.stream().mapToDouble(b -> b.number).toArray(), number);
			for (int i = 0; i < right.length; i++) off[i] = Math.abs(all.get(i).number - number);
		}
		int winners = 0;
		for (boolean r : right) if (r) winners++;
		if (winners == 0 || winners == right.length) {
			callOff(winners == 0 ? "nobody" : "all");
			// The table still shows who was how close.
			rows(right, off, null);
		} else {
			settled = true;
			result = new CompoundTag();
			rows(right, off, share(all, right));
		}
		finishSoon();
	}

	private void finishSoon() {
		length = Math.min(length, time + RESULT);
		match.markDirty();
	}

	/** @return what every winner has gained in value */
	private double[] share(List<Bet> all, boolean[] right) {
		double[] gained = new double[all.size()];
		List<Integer> winners = new ArrayList<>();
		for (int i = 0; i < right.length; i++) if (right[i]) winners.add(i);
		List<Wager.Piece> pieces = new ArrayList<>();
		List<ItemStack> stacks = new ArrayList<>();
		List<Fortune.Stat> stats = new ArrayList<>();
		for (int i = 0; i < right.length; i++) if (!right[i]) {
			Bet bet = all.get(i);
			gained[i] = -bet.worth;
			for (ItemStack stack : bet.items) {
				pieces.add(new Wager.Piece(values().each(stack), stack.getCount()));
				stacks.add(stack);
				stats.add(null);
			}
			bet.stats.forEach((stat, count) -> {
				pieces.add(new Wager.Piece(stat.value, count));
				stacks.add(ItemStack.EMPTY);
				stats.add(stat);
			});
		}
		int[][] shares = Wager.share(pieces, winners.stream().mapToDouble(i -> all.get(i).worth).toArray());
		for (int w = 0; w < winners.size(); w++) {
			Bet bet = all.get(winners.get(w));
			UUID id = bet.owner;
			List<ItemStack> won = new ArrayList<>();
			for (int i = 0; i < pieces.size(); i++) {
				int count = shares[i][w];
				if (count == 0) continue;
				gained[winners.get(w)] += pieces.get(i).value() * count;
				if (stats.get(i) != null) mode.fortune().add(id, stats.get(i), count);
				else won.add(stacks.get(i).copyWithCount(count));
			}
			refund(bet);
			if (!won.isEmpty()) owed.add(new Owed(id, won));
		}
		pay();
		for (int i = 0; i < right.length; i++) {
			ServerPlayer player = match.server.getPlayerList().getPlayer(all.get(i).owner);
			if (player == null) continue;
			if (right[i]) {
				mode.succeeded(player);
				sound(player, SoundEvents.PLAYER_LEVELUP, 1, 1.2F);
				particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, player.position().add(0, 1, 0), 50, 0.4, 0.4);
			} else sound(player, SoundEvents.VILLAGER_NO, 1, 0.8F);
		}
		return gained;
	}

	/** The table at the end, the closest first. */
	private void rows(boolean[] right, double[] off, double[] gained) {
		List<Bet> all = new ArrayList<>(bets.values());
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) order.add(i);
		order.sort((a, b) -> Double.compare(off[a], off[b]));
		ListTag rows = new ListTag();
		for (int i : order) {
			CompoundTag t = describe(all.get(i).owner, all.get(i));
			t.putDouble("off", off[i]);
			t.putBoolean("right", right[i]);
			if (gained != null) t.putDouble("gained", gained[i]);
			rows.add(t);
		}
		result.put("rows", rows);
		match.markDirty();
	}

	private CompoundTag describe(UUID id, Bet bet) {
		CompoundTag t = new CompoundTag();
		t.putString("id", id.toString());
		t.putString("name", bet.name);
		t.putDouble("worth", bet.worth);
		if (bet.player == null) t.putInt("number", bet.number);
		else {
			t.putString("who", names.getOrDefault(bet.player, "?"));
			t.putString("whoId", bet.player.toString());
		}
		return t;
	}

	// ------------------------------------------------------------------ what the players see

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		tag.putString("question", question.id);
		tag.putString("icon", question.icon);
		tag.putBoolean("who", question.who);
		tag.putString("count", question.count);
		tag.putInt("seconds", (length - RESULT) / 20);
		tag.putInt("result_at", match.runningTicks() - time + length - RESULT);
		tag.putDouble("sum", sum());
		ListTag people = new ListTag();
		names.forEach((id, name) -> {
			if (match.server.getPlayerList().getPlayer(id) == null && !counted.containsKey(id)) return;
			CompoundTag t = new CompoundTag();
			t.putString("id", id.toString());
			t.putString("name", name);
			t.putDouble("count", counted.getOrDefault(id, 0.0));
			people.add(t);
		});
		tag.put("people", people);
		if (result != null) tag.put("result", result.copy());
		CompoundTag menu = menu();
		boolean secret = menu != null && asking();
		if (!secret) {
			ListTag list = new ListTag();
			bets.forEach((id, bet) -> list.add(stake(describe(id, bet), bet)));
			tag.put("bets", list);
		}
		if (menu == null) return;
		// How much somebody risks is for all to see, on whom stays a secret until the end.
		for (var seat : menu.getListOrEmpty("seats")) {
			Bet bet = bets.get(UUID.fromString(((CompoundTag) seat).getStringOr("id", "")));
			if (bet != null) stake((CompoundTag) seat, bet).putDouble("worth", bet.worth);
		}
		int[] spare = new int[Fortune.Stat.values().length];
		Bet mine = bets.get(viewer.getUUID());
		for (Fortune.Stat stat : Fortune.Stat.values()) spare[stat.ordinal()] = Math.min(STATS, mode.fortune().spare(viewer, stat));
		menu.putIntArray("spare", spare);
		menu.putInt("suggest", question.usual * Math.max(1, names.size()));
		menu.putBoolean("placed", mine != null);
		if (mine != null) menu.put("mine", stake(describe(viewer.getUUID(), mine), mine));
		tag.put("menu", menu);
	}

	private CompoundTag stake(CompoundTag tag, Bet bet) {
		ListTag items = new ListTag();
		for (ItemStack stack : bet.items) {
			CompoundTag t = new CompoundTag();
			t.store("item", ItemStack.CODEC, match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack);
			items.add(t);
		}
		tag.put("items", items);
		int[] stats = new int[Fortune.Stat.values().length];
		bet.stats.forEach((stat, count) -> stats[stat.ordinal()] = count);
		tag.putIntArray("stats", stats);
		return tag;
	}

	/** Cut short: everybody gets back what is theirs. */
	@Override
	protected void stop() {
		if (!settled) {
			settled = true;
			List.copyOf(bets.values()).forEach(this::refund);
		}
		match.server.getPlayerList().getPlayers().forEach(this::payNow);
	}
}
