package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Two people, one question. Both share: both get a present. One steals: it is theirs. Both steal: gone for both. */
final class SplitOrSteal extends Run {
	static final int SHOWN = 10;
	private static final int INTRO = 40;
	private static final int THINK = 20 * 20;
	/** Suspense, then the truth, then time to be angry. */
	private static final int TRUTH = 70;
	private static final int ANGER = 95;
	static final int SHARE = -1;

	private static final class Duel {
		final ServerPlayer a;
		final ServerPlayer b;
		final int[] slotsA;
		final int[] slotsB;
		final int round;
		Integer choiceA;
		Integer choiceB;
		int revealed = -1;
		boolean settled;
		/** Kept for the show, the real things are long gone by then. */
		ItemStack lootA = ItemStack.EMPTY;
		ItemStack lootB = ItemStack.EMPTY;

		Duel(ServerPlayer a, ServerPlayer b, int round, int[] slotsA, int[] slotsB) {
			this.a = a;
			this.b = b;
			this.round = round;
			this.slotsA = slotsA;
			this.slotsB = slotsB;
		}

		boolean has(ServerPlayer p) {
			return p == a || p == b;
		}
	}

	private final boolean all;
	private final List<Duel> duels = new ArrayList<>();
	private int round;
	private int begun;
	private List<ServerPlayer> order = List.of();

	SplitOrSteal(boolean all) {
		this.all = all;
	}

	@Override
	protected void start() {
		order = new ArrayList<>(players());
		Collections.shuffle(order, new Random(random.nextLong()));
		if (order.size() < 2) {
			endNow();
			return;
		}
		begin(0);
	}

	/** Somebody left over plays against one who has already been. */
	private void begin(int number) {
		round = number;
		begun = time;
		List<ServerPlayer> alive = order.stream().filter(p -> p.isAlive() && !p.hasDisconnected()).toList();
		if (alive.size() < 2 || number > 0 && alive.size() % 2 == 0) {
			endNow();
			return;
		}
		if (number == 0) for (int i = 0; i + 1 < alive.size(); i += 2) add(alive.get(i), alive.get(i + 1));
		else if (number == 1) add(alive.getLast(), alive.get(random.nextInt(alive.size() - 1)));
		else {
			endNow();
			return;
		}
		match.markDirty();
	}

	private void add(ServerPlayer a, ServerPlayer b) {
		duels.add(new Duel(a, b, round, slots(a), slots(b)));
		for (ServerPlayer p : List.of(a, b)) {
			p.closeContainer();
			sound(p, SoundEvents.BELL_BLOCK, 1, 0.8F);
		}
	}

	/** Ten pockets out of all, full ones first. In the extreme version simply everything. */
	private int[] slots(ServerPlayer p) {
		Inventory inv = p.getInventory();
		List<Integer> full = new ArrayList<>(), empty = new ArrayList<>();
		for (int i = 0; i < Math.min(41, inv.getContainerSize()); i++) (takeable(inv.getItem(i)) ? full : empty).add(i);
		if (all) return full.stream().mapToInt(i -> i).toArray();
		Collections.shuffle(full, new Random(random.nextLong()));
		Collections.shuffle(empty, new Random(random.nextLong()));
		full.addAll(empty);
		return full.stream().limit(SHOWN).mapToInt(i -> i).toArray();
	}

	private static boolean takeable(ItemStack stack) {
		return !stack.isEmpty() && !Marks.borrowed(stack) && !Marks.locked(stack);
	}

	private Duel duel(ServerPlayer p) {
		for (Duel d : duels) if (d.round == round && d.has(p)) return d;
		return null;
	}

	private int end() {
		return begun + INTRO + THINK;
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		Duel d = duel(player);
		if (!what.equals("steal") || d == null || time < begun + INTRO || d.revealed >= 0) return;
		int[] theirs = player == d.a ? d.slotsB : d.slotsA;
		int choice = value < 0 || !all && (value >= theirs.length || !takeable((player == d.a ? d.b : d.a).getInventory().getItem(theirs[value]))) ? SHARE : all ? 0 : value;
		if (player == d.a && d.choiceA == null) d.choiceA = choice;
		else if (player == d.b && d.choiceB == null) d.choiceB = choice;
		else return;
		sound(player, SoundEvents.UI_BUTTON_CLICK, 0.6F, 0.8F);
		match.markDirty();
	}

	@Override
	protected void tick() {
		boolean over = true;
		for (Duel d : duels) {
			if (d.round != round) continue;
			boolean gone = !d.a.isAlive() || !d.b.isAlive() || d.a.hasDisconnected() || d.b.hasDisconnected();
			if (gone) {
				if (!d.settled) match.markDirty();
				d.settled = true;
				d.revealed = Math.max(d.revealed, 0);
				continue;
			}
			if (d.revealed < 0 && (d.choiceA != null && d.choiceB != null || time >= end())) {
				if (d.choiceA == null) d.choiceA = SHARE;
				if (d.choiceB == null) d.choiceB = SHARE;
				d.revealed = time;
				match.markDirty();
			}
			if (d.revealed >= 0 && !d.settled && time >= d.revealed + TRUTH) {
				settle(d);
				match.markDirty();
			}
			if (d.revealed < 0 || time < d.revealed + TRUTH + ANGER) over = false;
			else if (time == d.revealed + TRUTH + ANGER) match.markDirty();
		}
		if (over && time > begun + 5) begin(round + 1);
	}

	private void settle(Duel d) {
		d.settled = true;
		boolean a = d.choiceA >= 0, b = d.choiceB >= 0;
		if (!a && !b) {
			reward(d.a, all ? 2 : 1);
			reward(d.b, all ? 2 : 1);
			return;
		}
		List<ItemStack> fromB = a ? take(d.b, d.slotsB, d.choiceA) : List.of(), fromA = b ? take(d.a, d.slotsA, d.choiceB) : List.of();
		if (!fromB.isEmpty()) d.lootA = fromB.getFirst().copy();
		if (!fromA.isEmpty()) d.lootB = fromA.getFirst().copy();
		if (a && b) {
			for (ServerPlayer p : List.of(d.a, d.b)) {
				sound(p, SoundEvents.ITEM_BREAK, 1, 0.7F);
				sound(p, SoundEvents.GENERIC_EXPLODE, 0.35F, 1.5F);
				particles(p.level(), ParticleTypes.LARGE_SMOKE, p.position().add(0, 1, 0), 30, 0.4, 0.03);
			}
		} else {
			ServerPlayer thief = a ? d.a : d.b, victim = a ? d.b : d.a;
			deliver(thief, a ? fromB : fromA);
			sound(thief, SoundEvents.VAULT_EJECT_ITEM, 1, 1.1F);
			sound(victim, SoundEvents.VILLAGER_NO, 1, 0.8F);
		}
		Component news = Component.translatable(a && b ? "event.lockout.split_or_steal.news.both" : "event.lockout.split_or_steal.news.one", (a ? d.a : d.b).getDisplayName(), (a ? d.b : d.a).getDisplayName());
		for (ServerPlayer p : match.online()) if (!d.has(p)) p.sendOverlayMessage(news.copy().withColor(0xFFC83D));
	}

	private List<ItemStack> take(ServerPlayer from, int[] slots, int choice) {
		List<ItemStack> list = new ArrayList<>();
		Inventory inv = from.getInventory();
		for (int slot : all ? slots : new int[] {slots[choice]}) {
			ItemStack stack = inv.getItem(slot);
			if (!takeable(stack)) continue;
			list.add(stack.copy());
			inv.setItem(slot, ItemStack.EMPTY);
		}
		return list;
	}

	/** Everything at once does not fit into any pocket, so it comes in a box. Two, if one is too small. */
	private void deliver(ServerPlayer to, List<ItemStack> loot) {
		if (!all) {
			loot.forEach(s -> Gifts.hand(to, s));
			return;
		}
		List<ItemStack> packed = new ArrayList<>(), loose = new ArrayList<>();
		// A box does not go into a box.
		for (ItemStack s : loot) (s.getItem().canFitInsideContainerItems() ? packed : loose).add(s);
		for (int i = 0; i < packed.size(); i += 27) {
			ItemStack box = new ItemStack(i == 0 ? Items.SHULKER_BOX : Items.SHULKER_BOX);
			box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(packed.subList(i, Math.min(packed.size(), i + 27))));
			Gifts.hand(to, box);
		}
		loose.forEach(s -> Gifts.hand(to, s));
	}

	/** Nobody can do anything to somebody who is thinking. */
	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return busy(player) ? 0 : amount;
	}

	private boolean busy(ServerPlayer p) {
		Duel d = duel(p);
		return d != null && (d.revealed < 0 || time < d.revealed + TRUTH + ANGER);
	}

	@Override
	protected double visibility(ServerPlayer player) {
		return busy(player) ? 0 : 1;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		tag.putBoolean("all", all);
		tag.putInt("round", round);
		ListTag names = new ListTag();
		Map<UUID, Integer> twice = new HashMap<>();
		for (Duel d : duels) if (d.round == round) {
			CompoundTag t = new CompoundTag();
			t.putString("a", d.a.getGameProfile().name());
			t.putString("b", d.b.getGameProfile().name());
			names.add(t);
		}
		tag.put("duels", names);
		Duel d = duel(viewer);
		if (d == null || !busy(viewer)) return;
		boolean first = viewer == d.a;
		ServerPlayer other = first ? d.b : d.a;
		int base = match.runningTicks() - time;
		CompoundTag t = new CompoundTag();
		t.putString("name", other.getGameProfile().name());
		t.putString("id", other.getUUID().toString());
		t.putInt("open", base + begun + INTRO);
		t.putInt("until", base + end());
		t.put("theirs", items(other, first ? d.slotsB : d.slotsA));
		t.put("mine", items(viewer, first ? d.slotsA : d.slotsB));
		Integer mine = first ? d.choiceA : d.choiceB, theirs = first ? d.choiceB : d.choiceA;
		if (mine != null) t.putInt("choice", mine);
		t.putBoolean("ready", theirs != null);
		if (d.revealed >= 0) {
			t.putInt("revealed", base + d.revealed);
			t.putInt("their", theirs);
			if (d.settled) {
				store(t, "got", first ? d.lootA : d.lootB);
				store(t, "lost", first ? d.lootB : d.lootA);
			}
		}
		tag.put("duel", t);
	}

	private void store(CompoundTag tag, String key, ItemStack stack) {
		if (!stack.isEmpty()) tag.store(key, ItemStack.CODEC, match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack);
	}

	private ListTag items(ServerPlayer owner, int[] slots) {
		ListTag list = new ListTag();
		for (int slot : slots) {
			CompoundTag t = new CompoundTag();
			t.putInt("slot", slot);
			ItemStack stack = owner.getInventory().getItem(slot);
			if (takeable(stack)) store(t, "item", stack);
			list.add(t);
		}
		return list;
	}
}
