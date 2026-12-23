package dev.lockout.quiz;

import net.minecraft.nbt.CompoundTag;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the candidates can enter right now, and what they have entered so far. Only the server knows the answers of the others. */
public final class Ask {
	public enum Kind {
		/** One of up to nine options. */
		CHOICE,
		/** Any number of options, then confirm. */
		MULTI,
		/** A number between two limits. */
		NUMBER,
		/** All options, one after the other. */
		ORDER,
		/** Whoever presses first. */
		BUZZ
	}

	public record Given(int value, int[] order, int at) {
	}

	public final Kind kind;
	public final Set<Candidate> who = new LinkedHashSet<>();
	public final Map<Candidate, Given> given = new LinkedHashMap<>();
	public List<String> labels = List.of();
	public List<String> icons = List.of();
	public int min, max, start, decimals;
	public String unit = "";
	public int opened, until;
	/** What is right: the option, the number, or the bits of all right options. -1 when nothing is. */
	public int truth = -1;
	public int[] order = {};
	/** Jokers make sense here. */
	public boolean jokers;
	/** Changing an answer is not allowed. */
	public boolean once;
	/** Hint for the computer candidates: how far a guess may be off, as a share of the truth. */
	public double spread = 0.35;
	/** Options a joker has taken away, for each candidate. */
	final Map<Candidate, Integer> removed = new LinkedHashMap<>();
	/** When the computer candidates answer. */
	final Map<Candidate, Integer> botAt = new LinkedHashMap<>();
	public boolean closed;

	public Ask(Kind kind, Collection<Candidate> who) {
		this.kind = kind;
		this.who.addAll(who);
	}

	public Ask options(List<String> labels, List<String> icons) {
		this.labels = labels;
		this.icons = icons;
		return this;
	}

	public Ask range(int min, int max, int start, int decimals, String unit) {
		this.min = min;
		this.max = max;
		this.start = Math.clamp(start, min, max);
		this.decimals = decimals;
		this.unit = unit;
		return this;
	}

	public Ask truth(int truth) {
		this.truth = truth;
		return this;
	}

	public int size() {
		return Math.max(labels.size(), icons.size());
	}

	public boolean complete() {
		return who.stream().filter(c -> c.online).allMatch(given::containsKey);
	}

	public int value(Candidate candidate) {
		Given g = given.get(candidate);
		return g == null ? -1 : g.value;
	}

	public boolean right(Candidate candidate) {
		Given g = given.get(candidate);
		if (g == null) return false;
		return kind == Kind.ORDER ? java.util.Arrays.equals(g.order, order) : g.value == truth;
	}

	/** The three step widths of the number keys: fine, normal, large. They follow the size of the range. */
	public int[] steps() {
		int span = max - min;
		int large = 1;
		while (large * 25 <= span) large *= 10;
		if (large * 8 > span && large >= 10) large = large / 2;
		int middle = Math.max(1, large >= 10 ? large / 10 : 1);
		if (large == 5) middle = 1;
		return new int[] {Math.max(1, middle / 10), middle, Math.max(middle, large)};
	}

	CompoundTag write(Candidate viewer) {
		CompoundTag tag = Tags.of("kind", kind.name(), "at", opened, "until", until, "mine", who.contains(viewer) && !closed, "labels", labels, "icons", icons);
		if (kind == Kind.NUMBER) {
			Tags.put(tag, "min", min);
			Tags.put(tag, "max", max);
			Tags.put(tag, "start", start);
			Tags.put(tag, "decimals", decimals);
			Tags.put(tag, "unit", unit);
			Tags.put(tag, "steps", steps());
		}
		if (once) tag.putBoolean("once", true);
		if (jokers && viewer != null && who.contains(viewer)) {
			tag.putInt("jokers", (viewer.fifty ? 1 : 0) | (viewer.crowd ? 2 : 0) | (viewer.twice ? 4 : 0) | 8);
			tag.putBoolean("doubled", viewer.doubled);
		}
		tag.putInt("removed", removed.getOrDefault(viewer, 0));
		Given g = given.get(viewer);
		if (g != null) {
			tag.putInt("value", g.value);
			tag.putIntArray("order", g.order);
		}
		return tag;
	}
}
