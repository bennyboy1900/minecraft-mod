package dev.kilabor.lab;

import dev.kilabor.sim.Kit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Knockout: whoever loses a pairing is out. */
public final class Tournament {
	public static final class Pair {
		public final Exam.Side a, b;
		public volatile Exam.Score score;
		public volatile Exam.Side winner;

		Pair(Exam.Side a, Exam.Side b) {
			this.a = a;
			this.b = b;
		}
	}

	public final List<List<Pair>> rounds = new CopyOnWriteArrayList<>();
	public final Kit.Preset kit;
	public final int fights;
	public volatile Exam.Side champion;
	public volatile String problem = "";
	private final List<Exam.Side> sides;

	Tournament(List<Exam.Side> sides, Kit.Preset kit, int fights) {
		this.sides = sides;
		this.kit = kit;
		this.fights = fights;
	}

	void run(Lab lab) {
		try {
			List<Exam.Side> in = new ArrayList<>(sides);
			java.util.Collections.shuffle(in);
			while (in.size() > 1) {
				List<Pair> round = new ArrayList<>();
				for (int i = 0; i < in.size(); i += 2) round.add(new Pair(in.get(i), i + 1 < in.size() ? in.get(i + 1) : null));
				rounds.add(round);
				List<Exam.Side> next = new ArrayList<>();
				for (Pair p : round) {
					if (p.b == null) p.winner = p.a;
					else {
						Exam.Score s = Exam.compare(p.a, p.b, kit, fights, lab.pool(), lab.threads);
						p.score = s;
						// In a tie the one that did more damage goes on.
						p.winner = s.a != s.b ? s.a > s.b ? p.a : p.b : s.dealt[0] >= s.dealt[1] ? p.a : p.b;
					}
					next.add(p.winner);
				}
				in = next;
			}
			champion = in.isEmpty() ? null : in.getFirst();
		} catch (RuntimeException e) {
			problem = "Turnier abgebrochen, bitte noch einmal starten";
		}
	}
}
