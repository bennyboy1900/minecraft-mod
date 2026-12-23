package dev.lockout.pillars;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Where the pillars stand around the middle. Nobody is closer to the middle or to somebody else than the setting allows. */
final class Layouts {
	private Layouts() {
	}

	/**
	 * @param spacing from one pillar to the next
	 * @param least   from the centre to the nearest pillar
	 * @return x and z of every pillar
	 */
	static List<double[]> place(String layout, int players, double spacing, double least, Random random) {
		List<double[]> all = switch (layout) {
			case "star" -> star(players, spacing, least);
			case "rows" -> rows(players, spacing, least);
			case "scattered" -> scattered(players, spacing, least, random);
			default -> ring(players, spacing, least);
		};
		double turn = random.nextDouble() * Math.PI * 2, sin = Math.sin(turn), cos = Math.cos(turn);
		return all.stream().map(p -> new double[] {p[0] * cos - p[1] * sin, p[0] * sin + p[1] * cos}).toList();
	}

	private static double[] polar(double angle, double radius) {
		return new double[] {Math.sin(angle) * radius, Math.cos(angle) * radius};
	}

	/** A circle, and a second one inside for very many players. */
	private static List<double[]> ring(int players, double spacing, double least) {
		int outer = players <= 14 ? players : (players * 2 + 2) / 3;
		double needed = outer < 2 ? 0 : spacing / (2 * Math.sin(Math.PI / outer));
		int inner = players - outer;
		if (inner > 0) needed = Math.max(needed, Math.max(least, spacing / (2 * Math.sin(Math.PI / Math.max(2, inner)))) + spacing);
		double radius = Math.max(least, needed);
		List<double[]> list = new ArrayList<>();
		for (int i = 0; i < outer; i++) list.add(polar(Math.PI * 2 * i / outer, radius));
		for (int i = 0; i < inner; i++) list.add(polar(0.3 + Math.PI * 2 * i / inner, radius - spacing));
		return list;
	}

	/** Every second pillar stands farther out. */
	private static List<double[]> star(int players, double spacing, double least) {
		for (double radius = least; ; radius += 1) {
			List<double[]> list = new ArrayList<>();
			for (int i = 0; i < players; i++) list.add(polar(Math.PI * 2 * i / players, i % 2 == 0 ? radius : radius + spacing * 0.5));
			if (apart(list, spacing)) return list;
		}
	}

	/** Two lines that face each other, with the middle between them. */
	private static List<double[]> rows(int players, double spacing, double least) {
		List<double[]> list = new ArrayList<>();
		int first = (players + 1) / 2;
		for (int i = 0; i < players; i++) {
			int row = i < first ? 0 : 1, place = row == 0 ? i : i - first, size = row == 0 ? first : players - first;
			list.add(new double[] {(place - (size - 1) / 2.0) * spacing, row == 0 ? least : -least});
		}
		return list;
	}

	/** Anywhere, as long as there is enough room. */
	private static List<double[]> scattered(int players, double spacing, double least, Random random) {
		for (double far = least + spacing * 0.35; ; far += 1) {
			for (int round = 0; round < 12; round++) {
				List<double[]> list = new ArrayList<>();
				for (int tries = 0; tries < players * 60 && list.size() < players; tries++) {
					double[] p = polar(random.nextDouble() * Math.PI * 2, Math.sqrt(least * least + random.nextDouble() * (far * far - least * least)));
					list.add(p);
					if (!apart(list, spacing)) list.removeLast();
				}
				if (list.size() == players && (players == 1 || balanced(list))) return list;
			}
		}
	}

	/** The middle should be in the middle, not everybody on one side of it. */
	private static boolean balanced(List<double[]> list) {
		double x = 0, z = 0, r = 0;
		for (double[] p : list) {
			x += p[0];
			z += p[1];
			r += Math.hypot(p[0], p[1]);
		}
		return Math.hypot(x, z) < r * 0.3;
	}

	static boolean apart(List<double[]> list, double spacing) {
		for (int i = 0; i < list.size(); i++) for (int k = 0; k < i; k++) if (Math.hypot(list.get(i)[0] - list.get(k)[0], list.get(i)[1] - list.get(k)[1]) < spacing - 0.01) return false;
		return true;
	}
}
