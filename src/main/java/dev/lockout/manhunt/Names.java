package dev.lockout.manhunt;

import java.util.List;

/** Everybody in a battle has a name. It hurts more when Horst falls than when number 47 does. */
public final class Names {
	private static final List<String> ALL = List.of("Horst", "Gisela", "Kevin", "Uschi", "Dieter", "Chantal", "Günther", "Heike", "Ralf", "Mandy", "Jürgen", "Sabine", "Detlef", "Jacqueline", "Manni", "Birgit", "Torben", "Renate", "Ronny", "Helga",
			"Klausi", "Petra", "Uwe", "Doris", "Marvin", "Ingrid", "Norbert", "Tanja", "Rüdiger", "Moni", "Justin", "Elke", "Werner", "Silke", "Bernd", "Gabi", "Olaf", "Hilde", "Sven", "Karin",
			"Lothar", "Anke", "Achim", "Biggi", "Maik", "Traudl", "Egon", "Conny", "Volker", "Steffi", "Herbert", "Nicole", "Kalle", "Margot", "Enrico", "Babsi", "Willi", "Yvonne", "Siggi", "Erna");

	private Names() {
	}

	public static String of(int id) {
		int round = id / ALL.size();
		String name = ALL.get((id * 37 + 11) % ALL.size());
		return round == 0 ? name : name + " " + roman(round + 1);
	}

	private static String roman(int n) {
		StringBuilder s = new StringBuilder();
		int[] v = {10, 9, 5, 4, 1};
		String[] r = {"X", "IX", "V", "IV", "I"};
		for (int i = 0; i < v.length; i++) while (n >= v[i]) {
			s.append(r[i]);
			n -= v[i];
		}
		return s.toString();
	}
}
