package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Stagecraft;
import dev.lockout.quiz.arena.Arenas;
import dev.lockout.quiz.arena.Game;

import java.util.Comparator;
import java.util.List;

/** Everybody into the arena. */
final class ArenaRound extends Staged {
	private static final int[] SHARE = {120, 90, 70, 55, 45, 35, 30, 25};
	private final Arenas.Entry entry;
	private final Game next;

	ArenaRound(String detail, Show show) {
		Arenas.Entry wanted = Arenas.of(detail);
		if (wanted == null) {
			List<Arenas.Entry> open = Arenas.open(show.settings, Math.max(1, show.humans().size()));
			wanted = Arenas.of(show.bank.oldest(open.stream().map(e -> "arena:" + e.id()).toList(), show.random).substring(6));
		}
		entry = wanted;
		next = entry.make().get();
	}

	@Override
	public Stagecraft set() {
		return next.set();
	}

	@Override
	public void play() {
		intro(entry.title(), entry.rule(), entry.icon(), "f_arena");
		show.then(show.pace(90), () -> {
			show.card("rules", "title", entry.title(), "icon", entry.icon(), "lines", entry.lines());
			show.cam("screen");
			show.cue(Sounds.QZ_PLING);
		});
		show.then(1, () -> {
			List<Candidate> who = show.humans();
			if (who.isEmpty()) return;
			run(next, who, entry.title(), entry.rule(), () -> verdict(who));
		});
	}

	private void verdict(List<Candidate> who) {
		List<Candidate> order = who.stream().sorted(Comparator.comparingInt((Candidate c) -> -next.score(c))).toList();
		List<int[]> table = new java.util.ArrayList<>();
		for (Candidate c : order) {
			int points;
			if (who.size() == 1) {
				// Nobody to compete with, so a good result is the measure.
				points = (int) Math.round(Math.clamp(next.score(c) / (double) next.par(), 0, 1.25) * 100 / 5) * 5;
			} else {
				int rank = 0;
				for (Candidate o : who) if (next.score(o) > next.score(c)) rank++;
				points = next.score(c) <= 0 ? 10 : SHARE[Math.min(SHARE.length - 1, rank)];
				if (rank == 0 && next.score(c) > 0) c.count("arena", 1);
			}
			if (who.size() == 1 && points >= 100) c.count("arena", 1);
			table.add(new int[] {c.seat, next.score(c), show.score(c, points)});
			next.stat(c);
		}
		show.log("arena " + entry.id() + ": " + table.stream().map(r -> show.candidates.get(r[0]).name + " " + r[1] + " (+" + r[2] + ")").toList());
		show.card("table", "title", entry.title(), "unit", next.unit(), "rows", table);
		show.cam("screen");
		show.light("gold", 1);
		show.cue(Sounds.QZ_JACKPOT);
		show.crowd("cheer", 1);
		show.say("arena_end");
		show.pause(show.pace(70));
	}
}
