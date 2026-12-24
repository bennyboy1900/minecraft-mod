package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Stagecraft;
import dev.lockout.quiz.Tags;
import dev.lockout.quiz.arena.Dare;
import dev.lockout.quiz.arena.Dares;
import dev.lockout.quiz.arena.Game;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Everybody says what they can do. The one with the biggest mouth has to prove it. */
final class BigMouth extends Staged {
	private static final int SUCCESS = 100, BONUS = 50, AGAIN = 75, AGAIN_LOST = 35, ENCORE = 75, ENCORE_LOST = 50;
	private final Dare dare;
	private final Map<Candidate, Integer> bids = new HashMap<>();
	private final Set<Candidate> out = new LinkedHashSet<>();
	private final List<int[]> history = new ArrayList<>();
	private Candidate high, doubter;
	private int bid, until, botAt;
	/** "": nobody bids now, "open", or "last" after the buzzer. */
	private String phase = "";
	private final Set<Candidate> lastWord = new LinkedHashSet<>();

	BigMouth(String detail, Show show) {
		Dare wanted = Dares.of(detail);
		if (wanted == null) {
			// First what kind, then which one. Fights and speed are most fun to watch, tricks stay rare.
			String kinds = "AAAABBBCCCCDDE";
			List<Dare> open = List.of();
			while (open.isEmpty()) {
				char kind = kinds.charAt(show.random.nextInt(kinds.length()));
				open = Dares.open(show.settings).stream().filter(d -> d.group() == kind).toList();
			}
			wanted = Dares.of(show.bank.oldest(open.stream().map(d -> "dare:" + d.id()).toList(), show.random).substring(5));
		}
		dare = wanted;
	}

	/** The set only depends on the bid when somebody falls from it. */
	@Override
	public Stagecraft set() {
		return dare.game(dare.start()).set();
	}

	@Override
	public void play() {
		intro("Große Klappe", "Bieten, überbieten, beweisen.", "goat_horn", "f_klappe");
		show.then(show.pace(80), () -> {
			show.music("talk");
			board();
			show.cam("screen", "wide", true);
			show.tell(dare.question());
		});
		show.pause(show.pace(24));
		show.until(20 * 80, () -> phase.isEmpty(), this::open, this::auction);
		show.then(show.pace(30), this::bound);
	}

	/** The rules stay on the screen all the time, together with what is offered. */
	private void board() {
		List<String> gear = new ArrayList<>();
		if (!dare.gear().isEmpty()) for (String s : dare.gear().split(" ")) gear.add(s.replaceAll("[*{].*", ""));
		show.card("dare", "title", dare.question(), "rules", dare.rules(), "unit", dare.unit(), "icon", dare.icon(), "gear", gear.stream().distinct().toList(),
				"points", SUCCESS, "bonus", BONUS, "from", dare.bonusFrom(), "lower", dare.lower(), "luck", dare.luck(), "bids", List.of());
	}

	private void open() {
		phase = "open";
		until = show.now() + 20 * 20;
		botAt = show.now() + 50 + show.random.nextInt(50);
		show.music("think");
		show.light("red", 0.7);
		show.cam("own");
		show.cue(Sounds.QZ_QUESTION);
	}

	private boolean eligible(Candidate c) {
		return c.online && c != high && !out.contains(c) && (phase.equals("open") || phase.equals("last") && lastWord.contains(c));
	}

	private void auction() {
		int left = until - show.now();
		if (left > 0 && left <= 100 && left % 20 == 0) show.cue(Sounds.QZ_COUNT);
		if (show.now() >= botAt) {
			botAt = show.now() + 45 + show.random.nextInt(60);
			bots();
		}
		if (left > 0 && show.here().stream().anyMatch(this::eligible)) return;
		phase = "";
		show.dirty();
	}

	/** The computer talks big up to a point, and then it doubts. */
	private void bots() {
		List<Candidate> bots = show.here().stream().filter(Candidate::bot).filter(this::eligible).toList();
		if (bots.isEmpty()) return;
		Candidate c = show.pick(bots);
		int limit = limit(c);
		if (high == null) {
			if (show.now() < until - 20 * 12) return;
			offer(c, dare.start());
			return;
		}
		int next = dare.next(bid);
		// Against another computer nobody has to boast.
		boolean room = dare.lower() ? next >= limit : next <= limit;
		if (room && !high.bot() && dare.allowed(next) && show.random.nextDouble() < 0.75) {
			int jump = next + (dare.lower() ? -1 : 1) * dare.step() * show.random.nextInt(2);
			offer(c, dare.allowed(jump) ? jump : next);
		} else if (!high.bot() && !room && phase.equals("open") && show.random.nextDouble() < 0.6) {
			doubt(c);
		} else if (!high.bot() && !room) {
			drop(c);
		}
	}

	private void offer(Candidate c, int value) {
		value = dare.min() + Math.round((value - dare.min()) / (float) dare.step()) * dare.step();
		if (!eligible(c) || !dare.allowed(value) || high != null && !dare.beats(value, bid)) return;
		boolean first = high == null;
		boolean far = !first && Math.abs(value - bid) >= dare.step() * 5;
		high = c;
		bid = value;
		bids.put(c, value);
		history.add(new int[] {c.seat, value});
		c.count("bids", 1);
		until = Math.max(until, show.now() + 20 * (phase.equals("last") ? 6 : 10));
		if (phase.equals("last")) lastWord.remove(c);
		show.show("bids", history, "high", c.seat, "value", value, "hard", dare.hard(value), "bidAt", show.now());
		show.cue(Sounds.QZ_PLING, 1, 1 + Math.min(0.8F, history.size() * 0.08F));
		show.crowd(far || dare.hard(value) ? "gasp" : "clap", far ? 1 : 0.3);
		show.remark(first ? "bid_first" : far || dare.hard(value) ? "bid_extreme" : "bid_up", first ? 0.9 : 0.6);
	}

	private void drop(Candidate c) {
		if (!eligible(c)) return;
		out.add(c);
		lastWord.remove(c);
		show.cue(Sounds.QZ_NOPE);
		show.remark("bid_out", 0.3);
		show.dirty();
	}

	private void doubt(Candidate c) {
		if (!phase.equals("open") || !eligible(c) || high == null) return;
		doubter = c;
		c.count("buzz", 1);
		show.cue(Sounds.QZ_BUZZ);
		show.effect("buzz", "seat", c.seat);
		show.light("red", 1);
		show.crowd("gasp", 1);
		show.show("doubt", c.seat);
		show.say("buzz");
		// Everybody who is neither the one nor the other may raise once more.
		show.here().stream().filter(o -> o != c && o != high && !out.contains(o)).forEach(lastWord::add);
		if (lastWord.isEmpty()) {
			phase = "";
		} else {
			phase = "last";
			until = show.now() + 20 * 9;
			show.show("last", true);
		}
		show.dirty();
	}

	@Override
	public boolean action(Candidate c, String what, String target, int value) {
		if (phase.isEmpty()) return false;
		switch (what) {
			case "bid" -> offer(c, value);
			case "drop" -> drop(c);
			case "buzz" -> doubt(c);
			default -> {
				return false;
			}
		}
		return true;
	}

	private void bound() {
		show.music("silence");
		if (high == null) {
			// Nobody wanted to. Then the host decides.
			List<Candidate> humans = show.humans();
			if (humans.isEmpty()) return;
			high = show.pick(humans);
			bid = dare.start();
			doubter = null;
			show.say("bid_none");
			show.show("high", high.seat, "value", bid, "bidAt", show.now());
		} else if (high.bot()) {
			computer(high);
			return;
		}
		Candidate hero = high;
		show.pause(6);
		show.then(show.pace(70), () -> {
			show.cam("desk", "seat", hero.seat);
			show.hostTo(hero);
			show.show("fixed", true, "doubt", doubter == null ? -1 : doubter.seat);
			show.cue(Sounds.QZ_LOCK);
		});
		show.talk("prove");
		Game first = dare.game(bid);
		run(first, List.of(hero), hero.name + ": " + bid + " " + dare.unit(), dare.rules(), () -> judged(hero, first));
	}

	/** A computer has no legs. So its proof happens where no camera is. */
	private void computer(Candidate c) {
		int limit = limit(c), over = Math.max(0, (dare.lower() ? limit - bid : bid - limit) / dare.step());
		boolean good = show.random.nextDouble() < Math.max(0.1, 0.65 - over * 0.15);
		int missing = 1 + show.random.nextInt(Math.max(1, Math.abs(bid) / 4));
		int value = good ? bid : dare.lower() ? bid + missing : Math.max(0, bid - missing);
		show.pause(6);
		show.then(show.pace(80), () -> {
			show.cam("desk", "seat", c.seat);
			show.hostTo(c);
			show.show("fixed", true, "doubt", doubter == null ? -1 : doubter.seat);
			show.cue(Sounds.QZ_LOCK);
			show.tell(c.name + " tritt an. Leider haben wir in dieser Halle keine Kamera.");
		});
		show.then(show.pace(60), () -> {
			show.cam("gates");
			show.cue(Sounds.QZ_ROLL);
		});
		show.then(show.pace(70), () -> {
			show.card("verdict", "seat", c.seat, "good", good, "value", value, "target", bid, "unit", dare.lower() ? "geschafft" : dare.unit(), "text",
					good ? "+" + SUCCESS + " Punkte" : "Je 25 Punkte für alle, die mitgeboten haben");
			show.cam("screen");
			show.cue(good ? Sounds.QZ_JACKPOT : Sounds.QZ_WRONG);
			show.crowd(good ? "cheer" : "laugh", 1);
			if (good) show.score(c, SUCCESS);
			else show.others(c).forEach(o -> {
				if (bids.containsKey(o) || o == doubter) show.score(o, 25);
			});
			show.say(good ? "ch_win" : "ch_lose");
		});
		show.pause(show.pace(24));
	}

	private int limit(Candidate c) {
		return dare.middle() + (dare.lower() ? -1 : 1) * dare.step() * (int) Math.round((c.skill - 0.55) * 8);
	}

	private void result(Candidate c, Game game, boolean good, String text) {
		show.log("dare " + dare.id() + ": " + c.name + " " + game.score(c) + " of " + game.target + ", " + (good ? "done" : "failed"));
		show.card("verdict", "seat", c.seat, "good", good, "value", game.score(c), "target", game.target, "unit", dare.lower() ? "geschafft" : dare.unit(), "text", text);
		show.cam("screen");
		show.cue(good ? Sounds.QZ_JACKPOT : Sounds.QZ_WRONG);
		show.crowd(good ? "cheer" : "aww", 1);
	}

	private void judged(Candidate c, Game played) {
		boolean good = played.success();
		c.count("arena", good ? 1 : 0);
		if (good) {
			int points = SUCCESS + (dare.hard(bid) ? BONUS : 0);
			result(c, played, true, "+" + points + " Punkte");
			show.score(c, points);
			c.best("bid_won", dare.hard(bid) ? 2 : 1);
			show.say("ch_win");
			show.pause(show.pace(30));
			if (dare.encore() > 0 && show.random.nextDouble() < 0.45 && !c.bot() && c.online) encore(c);
		} else {
			List<Candidate> others = show.others(c);
			int share = others.isEmpty() ? 0 : Math.max(5, Math.round(SUCCESS / (float) others.size() / 5) * 5);
			result(c, played, false, others.isEmpty() ? "" : "Je " + share + " Punkte für alle anderen");
			others.forEach(o -> show.score(o, share));
			c.count("bid_lost", 1);
			show.say(played.target > 2 && played.score(c) >= played.target - Math.max(1, played.target / 8) ? "ch_close" : "ch_lose");
			show.pause(show.pace(30));
			if (doubter != null && !doubter.bot() && doubter.online && dare.again()) again(doubter);
		}
	}

	/** Two answers and a few seconds. No answer means no. */
	private void offer(Candidate c, String title, String yes, String no, String lines, Runnable accepted, Runnable declined) {
		show.then(1, () -> {
			show.cam("desk", "seat", c.seat);
			show.hostTo(c);
			show.card("offer", "seat", c.seat, "title", title, "yes", yes, "no", no);
		});
		show.talk(lines);
		show.question(() -> new Ask(Ask.Kind.CHOICE, List.of(c)).options(List.of(yes, no), List.of("lime_dye", "red_dye")), 20 * 8);
		show.then(1, () -> {
			if (show.ask().value(c) == 0) accepted.run();
			else declined.run();
		});
	}

	private void encore(Candidate c) {
		int more = dare.encore();
		offer(c, "Zugabe: noch " + more + " " + dare.unit(), "Weitermachen: +" + ENCORE + " oder −" + ENCORE_LOST, "Punkte sichern", "encore", () -> {
			show.say("encore_yes");
			show.crowd("cheer", 1);
			Game next = dare.game(more);
			run(next, List.of(c), "Zugabe: " + more + " " + dare.unit(), dare.rules(), () -> {
				boolean good = next.success();
				result(c, next, good, good ? "+" + ENCORE + " Punkte" : "−" + ENCORE_LOST + " Punkte");
				show.score(c, good ? ENCORE : -ENCORE_LOST);
				show.say(good ? "ch_win" : "ch_lose");
				show.pause(show.pace(24));
			});
		}, () -> show.say("encore_no"));
	}

	private void again(Candidate c) {
		int same = bid;
		offer(c, "Gegenprobe: " + same + " " + dare.unit(), "Antreten: +" + AGAIN + " oder −" + AGAIN_LOST, "Lieber nicht", "counter", () -> {
			show.say("counter_yes");
			show.crowd("cheer", 1);
			Game next = dare.game(same);
			run(next, List.of(c), "Gegenprobe: " + same + " " + dare.unit(), dare.rules(), () -> {
				boolean good = next.success();
				c.count("arena", good ? 1 : 0);
				result(c, next, good, good ? "+" + AGAIN + " Punkte" : "−" + AGAIN_LOST + " Punkte");
				show.score(c, good ? AGAIN : -AGAIN_LOST);
				show.say(good ? "ch_win" : "ch_lose");
				show.pause(show.pace(24));
			});
		}, () -> show.say("counter_no"));
	}

	@Override
	public void left(Candidate c) {
		super.left(c);
		out.add(c);
	}

	@Override
	public void write(CompoundTag tag, Candidate viewer, ServerPlayer player) {
		super.write(tag, viewer, player);
		if (phase.isEmpty()) return;
		int next = high == null ? dare.start() : dare.next(bid);
		tag.put("bid", Tags.of("phase", phase, "until", until, "min", dare.min(), "max", dare.max(), "step", dare.step(), "next", next, "lower", dare.lower(), "unit", dare.unit(),
				"high", high == null ? -1 : high.seat, "value", bid, "can", viewer != null && eligible(viewer) && dare.allowed(next), "doubt", viewer != null && phase.equals("open") && high != null && eligible(viewer), "from", dare.bonusFrom()));
	}

	@Override
	public String label(Candidate c) {
		if (game != null) return super.label(c);
		return out.contains(c) ? "raus" : bids.containsKey(c) ? bids.get(c) + "" : "";
	}
}
