package dev.kilabor.play;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** How somebody plays: one choice for everything he may decide. */
public final class Genes {
	/** 0 to 3: how sure his hands are when he fights, builds and jumps. */
	public int skill = 3;
	/** Place in the list of values of every {@link Gene}. */
	public int[] pick = new int[Gene.COUNT];

	public static Genes random(Random r) {
		Genes g = new Genes();
		for (Gene k : Gene.values()) g.pick[k.ordinal()] = r.nextInt(k.size());
		return g;
	}

	public Genes copy() {
		Genes g = new Genes();
		g.skill = skill;
		g.pick = pick.clone();
		return g;
	}

	int of(Gene g) {
		return g.values[choice(g)];
	}

	public int choice(Gene g) {
		return g.ordinal() < pick.length ? Math.clamp(pick[g.ordinal()], 0, g.size() - 1) : 0;
	}

	boolean yes(Gene g) {
		return of(g) > 0;
	}

	public static final String[] HANDS = {"Anfänger", "Okay", "Gut", "Profi"};

	/** In words, for the screens. */
	public List<String> words() {
		List<String> w = new ArrayList<>();
		if (skill < 3) w.add("Können: " + HANDS[skill]);
		for (Gene g : Gene.values()) if (g.open()) w.add(g.title + ": " + g.word(choice(g)));
		return w;
	}
}
