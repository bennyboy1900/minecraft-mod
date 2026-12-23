package dev.lockout.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/** Chooses which rewards meet which handicaps, matched to the board. */
public final class AuctionPlanner {
	public enum Format { NORMAL, MYSTERY, DOUBLE, CHOICE, SEALED, WILDCARD, FINAL }

	/** @param handicaps one entry, two for WILDCARD where the winner chooses */
	public record Lot(Format format, List<RewardDef> rewards, List<HandicapDef> handicaps) {
	}

	/** Shares of the three reward pools, from balancing.json. */
	public record Balance(double matching, double universal, double wild, Map<String, Double> formats,
			Map<String, List<Double>> rarityWeights) {
	}

	public record Request(int count, List<ObjectiveDef> board, boolean boardHidden, String rewardStrength,
			double specialChance, boolean chaosHandicaps, boolean visionEffects, Set<String> rewardKinds, int teams,
			long seed) {
	}

	private final List<RewardDef> rewards;
	private final List<HandicapDef> handicaps;
	private final Balance balance;

	public AuctionPlanner(Collection<RewardDef> rewards, Collection<HandicapDef> handicaps, Balance balance) {
		this.rewards = List.copyOf(rewards);
		this.handicaps = List.copyOf(handicaps);
		this.balance = balance;
	}

	public List<Lot> plan(Request request) {
		Random random = Seeds.random(request.seed());
		Set<String> usedRewards = new HashSet<>();
		List<String> usedHandicaps = new ArrayList<>();
		List<Lot> lots = new ArrayList<>();
		for (int i = 0; i < request.count(); i++) {
			boolean last = i == request.count() - 1 && request.count() > 1;
			Format format = last && request.specialChance() > 0 ? Format.FINAL : format(request, random);
			int wanted = switch (format) {
				case DOUBLE -> 2;
				case CHOICE -> 3;
				default -> 1;
			};
			List<RewardDef> picked = new ArrayList<>();
			for (int n = 0; n < wanted; n++) {
				RewardDef reward = reward(request, usedRewards, picked, format == Format.FINAL, random);
				if (reward == null) break;
				picked.add(reward);
				usedRewards.add(reward.id());
			}
			if (picked.isEmpty()) break;
			if (picked.size() < wanted) format = Format.NORMAL;
			if (format == Format.NORMAL) picked = List.of(picked.getFirst());
			List<HandicapDef> currency = new ArrayList<>();
			for (int n = 0; n < (format == Format.WILDCARD ? 2 : 1); n++) {
				HandicapDef handicap = handicap(request, usedHandicaps, picked, random);
				if (handicap == null) break;
				currency.add(handicap);
				usedHandicaps.add(handicap.id());
			}
			if (currency.size() < 2 && format == Format.WILDCARD) format = Format.NORMAL;
			lots.add(new Lot(format, List.copyOf(picked), List.copyOf(currency)));
		}
		return lots;
	}

	private Format format(Request request, Random random) {
		if (random.nextDouble() >= request.specialChance()) return Format.NORMAL;
		List<Format> options = new ArrayList<>(List.of(Format.MYSTERY, Format.DOUBLE, Format.CHOICE, Format.WILDCARD));
		if (request.teams() > 1) options.add(Format.SEALED);
		return weighted(options, f -> balance.formats().getOrDefault(f.name().toLowerCase(java.util.Locale.ROOT), 1.0), random);
	}

	private RewardDef reward(Request request, Set<String> used, List<RewardDef> together, boolean finale, Random random) {
		List<RewardDef> open = rewards.stream()
				.filter(r -> !r.pool().equals("swap") && !used.contains(r.id()) && request.rewardKinds().contains(r.kind()))
				.filter(r -> request.teams() > 1 || !r.versus())
				.filter(r -> trivialised(r, request.board()) < 2)
				.filter(r -> together.stream().noneMatch(t -> t.conflicts().contains(r.id()) || r.conflicts().contains(t.id())))
				.toList();
		if (open.isEmpty()) return null;
		double roll = random.nextDouble() * (balance.matching() + balance.universal() + balance.wild());
		List<RewardDef> pool;
		if (roll < balance.matching()) {
			pool = open.stream().filter(r -> affinity(r, request.board()) > 0).toList();
		} else if (roll < balance.matching() + balance.universal()) {
			pool = open.stream().filter(r -> r.pool().equals("universal")).toList();
		} else {
			pool = open.stream().filter(r -> r.pool().equals("wild")).toList();
		}
		if (pool.isEmpty()) pool = open;
		List<Double> rarity = balance.rarityWeights().get(finale ? "final" : request.rewardStrength());
		return weighted(pool, r -> {
			// A hidden board must not be readable from the lots, so the match only nudges the odds.
			double match = 1 + affinity(r, request.board()) * (request.boardHidden() ? 0.08 : 0.5);
			double easy = trivialised(r, request.board()) > 0 ? 0.35 : 1;
			return r.weight() * rarity.get(r.rarityLevel()) * match * easy;
		}, random);
	}

	private HandicapDef handicap(Request request, List<String> used, List<RewardDef> rewards, Random random) {
		Set<String> boardTags = new HashSet<>();
		request.board().forEach(o -> boardTags.addAll(o.tags()));
		List<HandicapDef> open = handicaps.stream()
				.filter(h -> request.chaosHandicaps() || !h.chaos())
				.filter(h -> request.visionEffects() || !h.visionEffect())
				.filter(h -> h.conflicts().stream().noneMatch(boardTags::contains))
				.filter(h -> rewards.stream().noneMatch(r -> r.conflicts().contains(h.id())))
				.toList();
		List<HandicapDef> fresh = open.stream().filter(h -> !used.contains(h.id())).toList();
		return weighted(fresh.isEmpty() ? open : fresh, HandicapDef::weight, random);
	}

	static int affinity(RewardDef reward, List<ObjectiveDef> board) {
		return (int) board.stream().filter(o -> o.tags().stream().anyMatch(reward.tags()::contains)).count();
	}

	/** How many tasks on the board ask for exactly what this reward hands out. */
	static int trivialised(RewardDef reward, List<ObjectiveDef> board) {
		return (int) board.stream().filter(o -> {
			if (!o.trigger().has("items")) return false;
			for (var item : o.trigger().getAsJsonArray("items")) {
				if (reward.grants().contains(item.getAsString())) return true;
			}
			return false;
		}).count();
	}

	static <T> T weighted(List<T> options, ToDoubleFunction<T> weight, Random random) {
		if (options.isEmpty()) return null;
		double total = options.stream().mapToDouble(weight).sum();
		double roll = random.nextDouble() * total;
		for (T option : options) {
			roll -= weight.applyAsDouble(option);
			if (roll < 0) return option;
		}
		return options.getLast();
	}
}
