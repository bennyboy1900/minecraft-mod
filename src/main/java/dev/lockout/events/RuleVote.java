package dev.lockout.events;

import dev.lockout.core.Wager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Everybody votes on a new rule, up to four times. What has won stays until the end of the round, see {@link Rulebook}. The more players, the fewer votes, so that the pile does not get too strong. */
final class RuleVote extends Parlour {
	private static final int SHORTEST = 600, THINK = 20, SHOW = 60;
	static final int OPTIONS = 3;

	/** Votes of this event so far. */
	private int held;
	/** Ticks from one vote to the next, spread evenly over the event. */
	private int every;
	private final Set<String> offered = new HashSet<>();
	private List<Rulebook.Rule> options = List.of();
	private final Map<UUID, Integer> votes = new HashMap<>();
	private int winner = -1;

	// ------------------------------------------------------------------ vote

	@Override
	protected void tick() {
		if (every == 0) every = Math.max(SHORTEST, length / Wager.rounds(players().size()));
		if (time % every == 0 && time < length) ask();
	}

	private void ask() {
		List<Rulebook.Rule> free = new ArrayList<>(mode.rules().free());
		// Everything is decided.
		if (free.isEmpty()) {
			endNow();
			return;
		}
		Collections.shuffle(free, new Random(random.nextLong()));
		// What has just been turned down does not come right back.
		free.sort((a, b) -> Boolean.compare(offered.contains(a.id()), offered.contains(b.id())));
		List<Rulebook.Rule> list = new ArrayList<>();
		for (Rulebook.Rule r : free) if (list.size() < OPTIONS && list.stream().noneMatch(o -> o.group().equals(r.group()))) list.add(r);
		options = list;
		list.forEach(r -> offered.add(r.id()));
		votes.clear();
		winner = -1;
		open(THINK);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.equals("vote") || !asking() || !player.isAlive() || value < 0 || value >= options.size()) return;
		votes.put(player.getUUID(), value);
		done(player, true);
		match.markDirty();
	}

	@Override
	protected void leave(ServerPlayer player) {
		votes.remove(player.getUUID());
	}

	@Override
	protected int decide() {
		int[] count = new int[options.size()];
		votes.values().forEach(v -> count[v]++);
		winner = Wager.elect(count, new Random(random.nextLong()));
		each(p -> sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.5F, 1.3F));
		return SHOW;
	}

	@Override
	protected void closed() {
		held++;
		mode.rules().add(options.get(winner).id());
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		tag.putInt("every", every);
		CompoundTag menu = menu();
		if (menu == null) return;
		ListTag cards = new ListTag();
		for (int i = 0; i < options.size(); i++) {
			CompoundTag t = Rulebook.entry(options.get(i));
			ListTag voters = new ListTag();
			int index = i;
			votes.forEach((id, v) -> {
				if (v == index) voters.add(StringTag.valueOf(id.toString()));
			});
			t.put("voters", voters);
			cards.add(t);
		}
		menu.put("cards", cards);
		menu.putInt("choice", votes.getOrDefault(viewer.getUUID(), -1));
		menu.putInt("winner", winner);
		menu.putInt("round", held + 1);
		menu.putInt("rounds", length / Math.max(1, every));
		tag.put("menu", menu);
	}

}
