package dev.lockout.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * Server authoritative bidding of one auction. Time is counted in ticks. Bids are queued and settled at the end of the
 * tick, so that two teams bidding the same step in the same tick are drawn fairly.
 */
public final class Auction {
	public enum Phase { BIDDING, FINAL_CALL, SOLD, UNSOLD }

	public enum Refusal { NONE, CLOSED, PASSED, LEADING, TOO_LOW, NOT_ALLOWED, ALREADY_SEALED }

	public record Bid(int team, int step) {
	}

	public static final int FINAL_CALL_TICKS = 60;
	private static final int EXTENSION_TICKS = 60;

	private final boolean sealed;
	private final Map<Integer, Integer> maxStep;
	private final Random random;
	private final Set<Integer> passed = new HashSet<>();
	private final Map<Integer, Integer> sealedBids = new TreeMap<>();
	private final List<Bid> queue = new ArrayList<>();
	private final int hardLimit;
	private Phase phase = Phase.BIDDING;
	private Bid leading;
	private int remaining;
	private int elapsed;

	/** @param maxStep highest step each team may bid, -1 when it cannot take part */
	public Auction(Map<Integer, Integer> maxStep, int biddingTicks, boolean sealed, long seed) {
		this.maxStep = new HashMap<>(maxStep);
		this.sealed = sealed;
		this.remaining = biddingTicks + FINAL_CALL_TICKS;
		this.hardLimit = remaining * 3;
		this.random = Seeds.random(seed);
		maxStep.forEach((team, step) -> {
			if (step < 0) passed.add(team);
		});
	}

	public Refusal check(int team, int step) {
		if (phase == Phase.SOLD || phase == Phase.UNSOLD) return Refusal.CLOSED;
		if (passed.contains(team)) return Refusal.PASSED;
		if (step < 0 || step > maxStep.getOrDefault(team, -1)) return Refusal.NOT_ALLOWED;
		if (sealed) return sealedBids.containsKey(team) ? Refusal.ALREADY_SEALED : Refusal.NONE;
		if (leading != null && leading.team() == team) return Refusal.LEADING;
		if (leading != null && step <= leading.step()) return Refusal.TOO_LOW;
		return Refusal.NONE;
	}

	public Refusal bid(int team, int step) {
		Refusal refusal = check(team, step);
		if (refusal == Refusal.NONE) {
			queue.removeIf(b -> b.team() == team);
			queue.add(new Bid(team, step));
		}
		return refusal;
	}

	/** Passing is final. The leading team is bound to its bid and cannot pass. */
	public boolean pass(int team) {
		if (phase == Phase.SOLD || phase == Phase.UNSOLD || !maxStep.containsKey(team)) return false;
		if (leading != null && leading.team() == team || sealedBids.containsKey(team)) return false;
		queue.removeIf(b -> b.team() == team);
		return passed.add(team);
	}

	/** Advances one tick. Returns the bid that took the lead in this tick, or null. */
	public Bid tick() {
		if (phase == Phase.SOLD || phase == Phase.UNSOLD) return null;
		Bid accepted = settle();
		elapsed++;
		remaining--;
		if (accepted != null && !sealed && remaining < FINAL_CALL_TICKS && elapsed + EXTENSION_TICKS < hardLimit) {
			remaining += EXTENSION_TICKS;
		}
		if (everyoneDone()) remaining = Math.min(remaining, leading == null && sealedBids.isEmpty() ? 0 : FINAL_CALL_TICKS);
		phase = remaining <= FINAL_CALL_TICKS ? Phase.FINAL_CALL : Phase.BIDDING;
		if (remaining <= 0) close();
		return accepted;
	}

	private Bid settle() {
		if (queue.isEmpty()) return null;
		if (sealed) {
			for (Bid bid : queue) sealedBids.put(bid.team(), bid.step());
			Bid last = queue.getLast();
			queue.clear();
			return last;
		}
		int top = queue.stream().mapToInt(Bid::step).max().orElseThrow();
		List<Bid> best = queue.stream().filter(b -> b.step() == top).toList();
		queue.clear();
		leading = best.get(random.nextInt(best.size()));
		return leading;
	}

	/** Nobody can or wants to change the result any more. */
	private boolean everyoneDone() {
		for (Map.Entry<Integer, Integer> entry : maxStep.entrySet()) {
			int team = entry.getKey();
			if (passed.contains(team)) continue;
			if (sealed) {
				if (!sealedBids.containsKey(team)) return false;
			} else if (leading == null || leading.team() != team && entry.getValue() > leading.step()) {
				return false;
			}
		}
		return true;
	}

	private void close() {
		if (sealed && !sealedBids.isEmpty()) {
			int top = sealedBids.values().stream().mapToInt(Integer::intValue).max().orElseThrow();
			List<Integer> best = sealedBids.entrySet().stream().filter(e -> e.getValue() == top).map(Map.Entry::getKey).toList();
			leading = new Bid(best.get(random.nextInt(best.size())), top);
		}
		phase = leading == null ? Phase.UNSOLD : Phase.SOLD;
	}

	public Phase phase() {
		return phase;
	}

	public Bid leading() {
		return leading;
	}

	public int remainingTicks() {
		return Math.max(0, remaining);
	}

	public boolean hasPassed(int team) {
		return passed.contains(team);
	}

	public boolean hasSealed(int team) {
		return sealedBids.containsKey(team);
	}

	public boolean isSealed() {
		return sealed;
	}

	/** Sealed bids from low to high, for the reveal. Only meaningful after closing. */
	public List<Bid> sealedReveal() {
		return sealedBids.entrySet().stream().map(e -> new Bid(e.getKey(), e.getValue()))
				.sorted((a, b) -> Integer.compare(a.step(), b.step())).toList();
	}

	public int maxStep(int team) {
		return maxStep.getOrDefault(team, -1);
	}

	public Collection<Integer> teams() {
		return maxStep.keySet();
	}
}
