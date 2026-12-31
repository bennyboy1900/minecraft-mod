package dev.kilabor.play;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** How somebody plays. Whoever gets further passes it on, with small changes. Nothing in here says what would be good. */
public final class Genes {
	/** 0 to 3: how sure his hands are when he fights, builds and jumps. */
	public int skill = 3;
	public int rods = 7, pearls = 14, beds = 8, stones = 36, meals = 8;
	/** Pieces of armour he makes before he goes to the blazes, and boats against the endermen. */
	public int mail = 1, boats = 1;
	public Tactics fight = new Tactics();
	/** Leaves out everything he can do without. */
	public boolean hurry = true;
	public boolean village = true, bow = true;

	/** Somebody who knows the way to the dragon, but not yet what is best on it. */
	public static Genes first(Random r) {
		Genes g = new Genes();
		g.skill = r.nextInt(4) == 0 ? 2 : 3;
		g.rods = 6 + r.nextInt(2);
		g.pearls = 12 + r.nextInt(5);
		g.beds = 5 + r.nextInt(6);
		g.stones = 24 + r.nextInt(30);
		g.meals = 8 + r.nextInt(4);
		g.mail = 1 + r.nextInt(2);
		g.boats = r.nextInt(2);
		g.hurry = r.nextInt(3) > 0;
		g.village = r.nextBoolean();
		g.bow = r.nextBoolean();
		return g;
	}

	public Genes copy() {
		Genes g = new Genes();
		g.skill = skill;
		g.rods = rods;
		g.pearls = pearls;
		g.beds = beds;
		g.stones = stones;
		g.meals = meals;
		g.mail = mail;
		g.fight = Tactics.of(fight.values());
		g.boats = boats;
		g.hurry = hurry;
		g.village = village;
		g.bow = bow;
		return g;
	}

	/** A bit of both, and something new in it. */
	static Genes child(Genes a, Genes b, Random r) {
		Genes g = a.copy();
		if (r.nextBoolean()) g.rods = b.rods;
		if (r.nextBoolean()) g.pearls = b.pearls;
		if (r.nextBoolean()) g.beds = b.beds;
		if (r.nextBoolean()) g.stones = b.stones;
		if (r.nextBoolean()) g.meals = b.meals;
		g.mail = Math.max(a.mail, b.mail);
		g.boats = Math.max(a.boats, b.boats);
		if (r.nextBoolean()) g.hurry = b.hurry;
		if (r.nextBoolean()) g.village = b.village;
		if (r.nextBoolean()) g.bow = b.bow;
		// Practice makes better more often than worse.
		int hand = r.nextInt(10);
		g.skill = Math.clamp(Math.max(a.skill, b.skill) + (hand < 4 ? 1 : hand == 9 ? -1 : 0), 0, 3);
		if (r.nextInt(3) == 0) g.rods = Math.clamp(g.rods + r.nextInt(3) - 1, 6, 8);
		if (r.nextInt(3) == 0) g.pearls = Math.clamp(g.pearls + r.nextInt(3) - 1, 12, 17);
		if (r.nextInt(3) == 0) g.beds = Math.clamp(g.beds + r.nextInt(5) - 2, 0, 11);
		if (r.nextInt(3) == 0) g.stones = Math.clamp(g.stones + r.nextInt(25) - 12, 12, 80);
		if (r.nextInt(3) == 0) g.meals = Math.clamp(g.meals + r.nextInt(3) - 1, 6, 14);
		if (r.nextInt(6) == 0) g.hurry = !g.hurry;
		if (r.nextInt(6) == 0) g.village = !g.village;
		if (r.nextInt(6) == 0) g.bow = !g.bow;
		return g;
	}

	public static final String[] HANDS = {"Anfänger", "Okay", "Gut", "Profi"};

	/** In words, for the screens. */
	public List<String> words() {
		List<String> w = new ArrayList<>();
		w.add("Können: " + HANDS[skill]);
		w.add(hurry ? "Nimmt nur das Nötigste mit" : "Rüstet sich erst aus");
		w.add(village ? "Holt Betten und Eisen im Dorf" : "Lässt Dörfer links liegen");
		w.add(bow ? "Besorgt sich einen Bogen" : "Kämpft ohne Bogen");
		w.add("Will " + beds + " Betten, " + rods + " Ruten, " + pearls + " Perlen");
		w.add("Packt " + meals + " Mahlzeiten ein" + (boats > 0 ? ", " + boats + (boats == 1 ? " Boot" : " Boote") : ""));
		w.add(mail == 0 ? "Geht ohne Rüstung in den Nether" : mail == 1 ? "Nimmt eine Brustplatte mit" : mail == 2 ? "Nimmt Brustplatte und Hose mit" : mail == 3 ? "Nimmt Brustplatte, Hose, Helm und Eisenschwert mit" : "Geht mit voller Eisenrüstung und Eisenschwert in den Nether");
		return w;
	}
}
