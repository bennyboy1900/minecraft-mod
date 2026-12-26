package dev.lockout.mole;

import dev.lockout.Sounds;
import dev.lockout.quiz.Tags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everybody around the big table: who was where, who saw what, and who has to go. */
final class Meeting {
	static final int ALARM = 74, BALLOT = 16, VERDICT = 190;
	/** Nobody in particular. */
	static final int SKIP = -1;

	private final MoleMode mode;
	final Miner caller, victim;
	final List<Miner> seats = new ArrayList<>();
	private final Map<Miner, Integer> votes = new HashMap<>();
	/** Voices in the order they are laid on the table. */
	private final List<int[]> ballots = new ArrayList<>();
	private String phase = "alarm";
	private int since, until;
	private Miner out;
	private boolean tie;

	Meeting(MoleMode mode, Miner caller, Miner victim) {
		this.mode = mode;
		this.caller = caller;
		this.victim = victim;
		for (Miner m : mode.miners) if (m.alive && m.body() != null) seats.add(m);
		go("alarm", ALARM);
	}

	String phase() {
		return phase;
	}

	private void go(String next, int ticks) {
		phase = next;
		since = mode.now();
		until = since + ticks;
		mode.dirty();
	}

	void vote(Miner m, int choice) {
		if (!phase.equals("vote") && !phase.equals("talk") || !m.alive || votes.containsKey(m) || phase.equals("talk")) return;
		if (choice != SKIP && (choice < 0 || choice >= mode.miners.size() || !mode.miners.get(choice).alive)) return;
		votes.put(m, choice);
		mode.sound(Sounds.QZ_LOCK, 0.6F, 1 + votes.size() * 0.05F);
		mode.dirty();
	}

	void tick() {
		int now = mode.now(), age = now - since;
		switch (phase) {
			case "alarm" -> {
				if (age == 30) mode.seat(this);
				if (now >= until) {
					go("talk", Math.max(1, mode.setting("mo_talk") * 20));
					mode.talk(this);
				}
			}
			case "talk" -> {
				if (now >= until) {
					go("vote", mode.setting("mo_vote") * 20);
					mode.sound(Sounds.QZ_GONG, 0.8F, 1.1F);
				}
			}
			case "vote" -> {
				mode.apprenticesVote(this, age);
				boolean all = seats.stream().filter(m -> m.alive && m.body() != null).allMatch(votes::containsKey);
				if (all && until > now + 20) until = now + 20;
				int left = until - now;
				if (left <= 200 && left > 0 && left % 20 == 0) mode.sound(Sounds.TICK, 0.8F, left <= 60 ? 1.4F : 1);
				if (now >= until) count();
			}
			case "count" -> {
				if (age >= 20 && (age - 20) % BALLOT == 0 && (age - 20) / BALLOT < ballots.size()) mode.sound(Sounds.QZ_COUNT, 0.7F, 0.8F + (age - 20F) / BALLOT * 0.06F);
				if (now >= until) verdict();
			}
			case "verdict" -> {
				if (out != null) {
					if (age == 64) trap(true);
					if (age == 66) mode.sound(table(), SoundEvents.IRON_TRAPDOOR_OPEN, 2, 0.6F);
					if (age == 92) mode.sound(table(), SoundEvents.LAVA_EXTINGUISH, 2, 0.7F);
					if (age == 130) trap(false);
				}
				if (now >= until) mode.dismiss(this);
			}
			default -> {
			}
		}
	}

	private static Vec3 table() {
		return Town.vec(Town.TABLE);
	}

	private void trap(boolean open) {
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			BlockPos at = Town.pos(Town.TABLE[0] + x, -1, Town.TABLE[2] + z);
			BlockState state = mode.level().getBlockState(at);
			if (state.getBlock() instanceof TrapDoorBlock) mode.level().setBlock(at, state.setValue(TrapDoorBlock.OPEN, open), Ground.FLAGS);
		}
	}

	private void count() {
		Map<Integer, Integer> sums = new HashMap<>();
		for (Miner m : seats) {
			if (!m.alive) continue;
			int choice = votes.getOrDefault(m, SKIP);
			// Whoever says nothing counts as undecided, but lays nothing on the table.
			if (votes.containsKey(m)) ballots.add(new int[] {mode.on("mo_secret") ? -1 : m.index, choice});
			sums.merge(choice, 1, Integer::sum);
			if (choice != SKIP && mode.miners.get(choice).mole && !m.mole) m.rightVotes++;
		}
		ballots.sort((a, b) -> Integer.compare(a[1], b[1]));
		int most = sums.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		List<Integer> top = sums.entrySet().stream().filter(e -> e.getValue() == most).map(Map.Entry::getKey).toList();
		tie = top.size() > 1;
		if (top.size() == 1 && top.getFirst() != SKIP) out = mode.miners.get(top.getFirst());
		go("count", 20 + ballots.size() * BALLOT + 50);
	}

	private void verdict() {
		if (out != null) mode.throwOut(out);
		go("verdict", out == null ? 90 : VERDICT);
		mode.sound(Sounds.QZ_REVEAL, 0.6F, 0.8F);
	}

	/** Moles still alive after this evening, told to everybody when the settings allow it. */
	CompoundTag write(Miner viewer) {
		int[] seated = seats.stream().mapToInt(m -> m.index).toArray();
		int[] voted = votes.keySet().stream().mapToInt(m -> m.index).toArray();
		CompoundTag tag = Tags.of("phase", phase, "since", since, "until", until, "caller", caller == null ? -1 : caller.index, "victim", victim == null ? -1 : victim.index, "seats", seated, "voted", voted);
		if (viewer != null && votes.containsKey(viewer)) tag.putInt("mine", votes.get(viewer));
		if (phase.equals("count") || phase.equals("verdict")) tag.put("ballots", Tags.of("l", ballots).getListOrEmpty("l"));
		if (phase.equals("verdict")) {
			tag.putInt("out", out == null ? -1 : out.index);
			tag.putBoolean("tie", tie);
			if (mode.on("mo_reveal")) {
				if (out != null) tag.putBoolean("was", out.mole);
				tag.putInt("left", (int) mode.miners.stream().filter(m -> m.alive && m.mole).count());
			}
		}
		return tag;
	}
}
