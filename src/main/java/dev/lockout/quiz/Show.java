package dev.lockout.quiz;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.Settings;
import dev.lockout.game.Match;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Team;
import dev.lockout.game.TeamColors;
import dev.lockout.net.ActionPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * One evening on air. The show is a line of steps: every round adds its own when its turn comes. Everything the
 * clients draw (screen, camera, host, stage) is written down here as plain data and goes out with the next snapshot.
 */
public final class Show {
	/** @param max ticks after which the step is over in any case */
	private record Step(int max, Runnable start, Runnable tick, BooleanSupplier done) {
	}

	public final Match match;
	public final ServerLevel level;
	public final Settings settings;
	public final Random random;
	public final Bank bank;
	public final Hall hall;
	public final Props props;
	public final List<Candidate> candidates = new ArrayList<>();
	/** Points of the running round, for the table afterwards. */
	public final Map<Candidate, Integer> gains = new LinkedHashMap<>();
	/** Points for the last question alone. */
	private final Map<Candidate, Integer> won = new HashMap<>();
	private final ArrayDeque<Step> line = new ArrayDeque<>();
	/** Steps that were added while another one runs. They come right after it, before everything planned earlier. */
	private final List<Step> fresh = new ArrayList<>();
	private boolean running;
	private Step step;
	private int stepAt;
	private int now;
	private Round round;
	public int number, rounds;
	private Ask ask;

	private CompoundTag card = new CompoundTag();
	private CompoundTag cam = new CompoundTag();
	private CompoundTag host = new CompoundTag();
	private CompoundTag stage = new CompoundTag();
	private String music = "talk";
	private boolean gates, over;
	private int gatesAt = -100;
	private int speechEnd;
	private final Map<String, List<Integer>> spoken = new HashMap<>();
	private Candidate leader;
	/** Everybody is waiting for the hall right now. */
	public boolean hurry;
	private boolean dirty = true;

	public Show(Match match, Hall hall, Bank bank, long seed) {
		this(match, hall, bank, seed, false);
	}

	/** @param staged only computer candidates: this is the trailer */
	Show(Match match, Hall hall, Bank bank, long seed, boolean staged) {
		this.match = match;
		this.level = match.stage();
		this.settings = match.settings;
		this.hall = hall;
		this.bank = bank;
		random = new Random(seed);
		props = new Props(level);
		if (staged) {
			String[] names = {"Gisela", "Bernd", "Uschi", "Herbert", "Frau Knopf"};
			for (int i = 0; i < names.length; i++) {
				Candidate c = new Candidate(null, names[i], i, 0xFF000000 | TeamColors.rgb(i), 0.5);
				c.seat = i;
				candidates.add(c);
			}
		} else {
			cast();
		}
		hostAt(-6.5, -13.2, 0);
		light("gold", 1);
	}

	// ------------------------------------------------------------------ candidates

	private void cast() {
		for (Team team : match.activeTeams()) for (PlayerData data : match.players()) {
			if (data.team != team.id) continue;
			Candidate c = new Candidate(data.id, data.name, team.id, 0xFF000000 | TeamColors.rgb(team.id), 0);
			c.online = data.online;
			candidates.add(c);
		}
		int bots = switch (settings.get("qz_bots")) {
			case "auto" -> candidates.size() < 2 ? 2 : 0;
			default -> settings.getInt("qz_bots");
		};
		List<String> names = new ArrayList<>(List.of("Gisela", "Bernd", "Uschi", "Klaus-Dieter", "Frau Knopf", "Herbert"));
		java.util.Collections.shuffle(names, random);
		List<Integer> free = new ArrayList<>();
		for (int i = 0; i < 12; i++) if (!match.team(i).active()) free.add(i);
		for (int i = 0; i < bots && !free.isEmpty(); i++) {
			int team = free.removeFirst();
			candidates.add(new Candidate(null, names.get(i), team, 0xFF000000 | TeamColors.rgb(team), 0.35 + random.nextDouble() * 0.3));
		}
		for (int i = 0; i < candidates.size(); i++) candidates.get(i).seat = i;
	}

	public Candidate of(ServerPlayer player) {
		return candidates.stream().filter(c -> player.getUUID().equals(c.id)).findFirst().orElse(null);
	}

	public ServerPlayer player(Candidate c) {
		return c.id == null ? null : match.server.getPlayerList().getPlayer(c.id);
	}

	/** Everybody who is here right now, computer candidates included. */
	public List<Candidate> here() {
		return candidates.stream().filter(c -> c.online).toList();
	}

	public List<Candidate> humans() {
		return candidates.stream().filter(c -> c.online && !c.bot()).toList();
	}

	public List<Candidate> others(Candidate c) {
		return here().stream().filter(o -> o != c).toList();
	}

	public boolean teams() {
		return candidates.stream().map(c -> c.team).distinct().count() < candidates.size();
	}

	public List<Candidate> ranking() {
		return candidates.stream().sorted(Comparator.comparingInt((Candidate c) -> -c.points)).toList();
	}

	/** Teams of different sizes are compared by the average of their members. */
	public double teamPoints(int team) {
		return candidates.stream().filter(c -> c.team == team).mapToInt(c -> c.points).average().orElse(0);
	}

	public Vec3 place(Candidate c) {
		return Studio.place(c.seat, candidates.size());
	}

	/** Back behind the desk. */
	public void seat(ServerPlayer player) {
		Candidate c = of(player);
		player.stopRiding();
		Vec3 at = c == null ? Studio.C.add(Math.floorMod(player.getId(), 7) - 3, 14.2, 31.6) : place(c);
		Vec3 look = Studio.C.add(0, 6, -20);
		player.teleportTo(level, at.x, at.y, at.z, java.util.Set.of(), Studio.yawTo(at, look), c == null ? 20 : -12, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0;
	}

	/** @return points that were really added */
	public int score(Candidate c, int points) {
		if (points > 0 && c.doubled) {
			points *= 2;
			c.doubled = false;
		}
		if (c.points + points < 0) points = -c.points;
		c.points += points;
		gains.merge(c, points, Integer::sum);
		won.merge(c, points, Integer::sum);
		if (points > 0) c.count("won", points);
		dirty = true;
		return points;
	}

	// ------------------------------------------------------------------ line of steps

	public int now() {
		return now;
	}

	/** Ticks since the running step began. */
	public int age() {
		return now - stepAt;
	}

	public void then(int ticks, Runnable start) {
		add(new Step(ticks, start, null, null));
	}

	public void until(int max, BooleanSupplier done, Runnable start, Runnable tick) {
		add(new Step(max, start, tick, done));
	}

	private void add(Step next) {
		if (running) fresh.add(next);
		else line.add(next);
	}

	private void run(Runnable action) {
		if (action == null) return;
		running = true;
		action.run();
		running = false;
		for (int i = fresh.size() - 1; i >= 0; i--) line.addFirst(fresh.get(i));
		fresh.clear();
	}

	/** The host says something, and nothing else happens until he is done. */
	public void talk(String category, Object... args) {
		until(20 * 12, () -> now >= speechEnd, () -> say(category, args), null);
	}

	/** Waits until the host is silent, then this many ticks. */
	public void pause(int ticks) {
		until(20 * 12, () -> now >= speechEnd, null, null);
		if (ticks > 0) then(ticks, null);
	}

	/** Drops everything that was still planned. */
	public void clearLine() {
		line.clear();
		fresh.clear();
		step = null;
	}

	/** Comments and pauses are shorter on the fast setting. */
	public int pace(int ticks) {
		return switch (settings.get("qz_pace")) {
			case "short" -> ticks * 7 / 10;
			case "long" -> ticks * 13 / 10;
			default -> ticks;
		};
	}

	void tick() {
		now++;
		boolean idle = step == null;
		if (step != null) {
			run(step.tick);
			if (step != null && (now - stepAt >= step.max || step.done != null && now > stepAt && step.done.getAsBoolean())) step = null;
		}
		int safety = 0;
		while (step == null && !line.isEmpty() && safety++ < 50) {
			step = line.poll();
			stepAt = now;
			Step current = step;
			run(step.start);
			if (step == current && current.max <= 0) step = null;
		}
		if (idle && step == null && !over) next.run();
		if (ask != null && !ask.closed) tickAsk();
		if (round != null) round.tick();
		props.tick();
	}

	/** What happens when the line is empty: the director decides. */
	Runnable next = () -> {
	};

	private String title = "", icon = "gold_block";

	void finishRound() {
		if (round != null) round.end();
		round = null;
		closeAsk();
		ask = null;
	}

	void setRound(Round round) {
		this.round = round;
		title = round instanceof dev.lockout.quiz.rounds.Finale ? "Finale" : "";
		icon = "gold_block";
		gains.clear();
	}

	/** What the format calls itself, for the course of the show in the results. */
	public void titled(String title, String icon) {
		if (!this.title.isEmpty()) return;
		this.title = title;
		this.icon = icon;
	}

	String title() {
		return title;
	}

	String icon() {
		return icon;
	}

	public Round round() {
		return round;
	}

	// ------------------------------------------------------------------ the host

	/** @return ticks until he is done */
	public int say(String category, Object... args) {
		List<Bank.Line> lines = bank.lines(category);
		if (lines.isEmpty()) return 0;
		List<Integer> used = spoken.computeIfAbsent(category, k -> new ArrayList<>());
		if (used.size() >= lines.size()) {
			int last = used.getLast();
			used.clear();
			if (lines.size() > 1) used.add(last);
		}
		int pick;
		do pick = random.nextInt(lines.size()); while (used.contains(pick));
		used.add(pick);
		Bank.Line line = lines.get(pick);
		String text = args.length == 0 ? line.text() : String.format(line.text(), args);
		return speak(text, line.voice(), line.ticks());
	}

	/** Something only this moment needs. It is written, not spoken. */
	public int tell(String text) {
		return speak(text, "", 0);
	}

	private int speak(String text, String voice, int ticks) {
		int length = ticks > 0 ? ticks + 6 : Math.clamp(24 + text.length() * 11 / 10, 40, 150);
		speechEnd = now + length;
		match.effect("quiz", Tags.of("what", "say", "text", text, "voice", voice, "ticks", length));
		return length;
	}

	/** A remark that is not needed. How many there are is a setting. */
	public void remark(String category, double chance) {
		double talk = switch (settings.get("qz_talk")) {
			case "few" -> 0.4;
			case "many" -> 1.5;
			default -> 1;
		};
		if (now >= speechEnd && random.nextDouble() < chance * talk) say(category);
	}

	public boolean speaking() {
		return now < speechEnd;
	}

	/** Sends the host somewhere. He walks there by himself. Relative to the middle of the studio. */
	public void hostAt(double x, double z, double lookAngle) {
		host = Tags.of("x", x, "z", z, "at", now, "look", "desks", "pose", "talk");
		dirty = true;
	}

	/** @param look desks, screen, stage, gate, or desk:number */
	public void hostLook(String look, String pose) {
		host.putString("look", look);
		host.putString("pose", pose);
		host.putInt("poseAt", now);
		dirty = true;
	}

	public void hostTo(Candidate c) {
		Vec3 at = Studio.round(Studio.deskAngle(c.seat, candidates.size()), 8.6, 1).subtract(Studio.C);
		hostAt(at.x, at.z, 0);
		hostLook("desk:" + c.seat, "talk");
	}

	public void hostHome() {
		hostAt(-6.5, -13.2, 0);
	}

	// ------------------------------------------------------------------ screen, camera, stage

	/** Puts something new on the big screen. */
	public CompoundTag card(String type, Object... pairs) {
		card = Tags.of(pairs);
		card.putString("type", type);
		card.putInt("at", now);
		dirty = true;
		return card;
	}

	/** Changes a detail of what is already there. */
	public void show(Object... pairs) {
		for (int i = 0; i < pairs.length; i += 2) Tags.put(card, (String) pairs[i], pairs[i + 1]);
		dirty = true;
	}

	public CompoundTag card() {
		return card;
	}

	/** One of the prepared shots of the studio: wide, screen, host, desks, desk (index), stage, audience, gates, own. */
	public void cam(String shot, Object... pairs) {
		cam = Tags.of(pairs);
		cam.putString("shot", shot);
		cam.putInt("at", now);
		cam.putInt("pick", random.nextInt(100));
		dirty = true;
	}

	/** A flight from one point to another, looking from one target to another. */
	public void fly(int ticks, Vec3 from, Vec3 to, Vec3 lookFrom, Vec3 lookTo, double fov) {
		cam("fly", "ticks", ticks, "a", from, "b", to, "c", lookFrom, "d", lookTo, "fov", fov);
	}

	/** Circles around a point. */
	public void orbit(Vec3 around, double radius, double height, double angle, double speed, double fov) {
		cam("orbit", "a", around, "radius", radius, "height", height, "angle", angle, "speed", speed, "fov", fov);
	}

	/** Stays with something that moves. */
	public void follow(int entity, Vec3 offset, double fov) {
		cam("follow", "entity", entity, "a", offset, "fov", fov);
	}

	/** Colour of the light and how bright it is, 0 to 1. */
	public void light(String mood, double bright) {
		stage.putString("mood", mood);
		stage.putDouble("bright", bright);
		dirty = true;
	}

	public void light(int color, double bright) {
		stage.putString("mood", "color");
		stage.putInt("color", color);
		stage.putDouble("bright", bright);
		dirty = true;
	}

	/** "host" leaves nothing but one lamp above him, an empty word is the usual light. */
	public void spotlight(String on) {
		stage.putString("spot", on);
		dirty = true;
	}

	public void gates(boolean open) {
		if (gates == open) return;
		gates = open;
		gatesAt = now;
		cue(open ? Sounds.QZ_GATE_OPEN : Sounds.QZ_GATE_CLOSE);
		dirty = true;
	}

	/** Closed long enough that nobody sees what is being built. */
	public boolean gatesShut() {
		return !gates && now - gatesAt > 55;
	}

	public void music(String state) {
		if (!music.equals(state)) dirty = true;
		music = state;
	}

	/** clap, cheer, gasp, laugh, aww, count, wave, stand */
	public void crowd(String mood, double strength) {
		match.effect("quiz", Tags.of("what", "crowd", "mood", mood, "power", strength));
	}

	public void cue(SoundEvent sound) {
		match.sound(sound, 1, 1);
	}

	public void cue(SoundEvent sound, float volume, float pitch) {
		match.sound(sound, volume, pitch);
	}

	public void effect(String what, Object... pairs) {
		CompoundTag tag = Tags.of(pairs);
		tag.putString("what", what);
		match.effect("quiz", tag);
	}

	public void dirty() {
		dirty = true;
	}

	boolean takeDirty() {
		boolean was = dirty || props.takeDirty();
		dirty = false;
		return was;
	}

	// ------------------------------------------------------------------ answers

	public Ask ask(Ask next, int ticks) {
		ask = next;
		won.clear();
		ask.opened = now;
		ask.until = now + ticks;
		dirty = true;
		for (Candidate c : ask.who) {
			if (!c.bot()) continue;
			int early = Math.min(30, ticks / 5);
			ask.botAt.put(c, now + early + random.nextInt(Math.max(1, ticks * 6 / 10)));
		}
		return ask;
	}

	public Ask ask() {
		return ask;
	}

	/** The usual question: opens the answers now and waits until everybody has one or the time is up. */
	public void question(java.util.function.Supplier<Ask> create, int ticks) {
		until(ticks + 5, () -> ask.closed || ask.kind != Ask.Kind.BUZZ && ask.complete() && now - lastAnswer > 16, () -> {
			ask(create.get(), ticks);
			music("think");
		}, () -> {
			int left = ask.until - now;
			if (left == 100 && !ask.complete()) remark("hurry", 0.25);
			if (left > 0 && left <= 100 && left % 20 == 0) cue(Sounds.QZ_TICK, 0.8F, left <= 60 ? 1.25F : 1);
			if (left <= 0) closeAsk();
		});
		then(1, this::closeAsk);
	}

	/** The answer in words, and for everybody what they said, what it brought and what they have now. */
	public void recap(String truth) {
		String text = card.getStringOr("text", ""), info = card.getStringOr("info", ""), cat = card.getStringOr("cat", card.getStringOr("title", ""));
		List<CompoundTag> rows = new ArrayList<>();
		for (Candidate c : here()) {
			int points = won.getOrDefault(c, 0);
			boolean answered = ask != null && ask.given.containsKey(c), good = points > 0 || answered && ask.kind != Ask.Kind.NUMBER && ask.right(c);
			rows.add(Tags.of("seat", c.seat, "said", answered ? ask.said(c) : "", "good", good, "won", points, "total", c.points));
		}
		card("result", "text", text, "truth", truth, "info", info, "cat", cat, "rows", rows);
		cam("screen");
		light("gold", 1);
		cue(Sounds.QZ_POINTS, 0.7F, 1);
	}

	private int lastAnswer;

	public void closeAsk() {
		if (ask == null || ask.closed) return;
		ask.closed = true;
		dirty = true;
		for (Candidate c : ask.who) {
			if (ask.given.containsKey(c)) c.asleep = 0;
			else if (!c.bot() && ask.kind != Ask.Kind.BUZZ) c.asleep++;
		}
	}

	private void tickAsk() {
		for (var entry : ask.botAt.entrySet()) {
			if (now != entry.getValue() || ask.given.containsKey(entry.getKey())) continue;
			botAnswer(entry.getKey());
		}
	}

	/** Computer candidates are neither clairvoyant nor stupid. */
	private void botAnswer(Candidate c) {
		boolean knows = random.nextDouble() < c.skill;
		switch (ask.kind) {
			case CHOICE -> give(c, knows && ask.truth >= 0 ? ask.truth : random.nextInt(Math.max(1, ask.size())), new int[0]);
			case MULTI -> give(c, knows ? ask.truth : 1 + random.nextInt((1 << ask.size()) - 1), new int[0]);
			case NUMBER -> {
				double off = random.nextGaussian() * ask.spread * (1.3 - c.skill);
				int guess = (int) Math.round(ask.truth * (1 + off));
				int step = ask.steps()[0];
				give(c, Math.clamp(Math.round(guess / (double) step) * step, ask.min, ask.max), new int[0]);
			}
			case ORDER -> {
				int[] order = ask.order.clone();
				if (!knows && order.length > 1) for (int i = 0; i < 2; i++) {
					int a = random.nextInt(order.length), b = random.nextInt(order.length), t = order[a];
					order[a] = order[b];
					order[b] = t;
				}
				give(c, 0, order);
			}
			case BUZZ -> {
				if (knows) give(c, 0, new int[0]);
			}
		}
	}

	private void give(Candidate c, int value, int[] order) {
		if (ask.once && ask.given.containsKey(c)) return;
		ask.given.put(c, new Ask.Given(value, order, now));
		lastAnswer = now;
		dirty = true;
		effect("answered", "seat", c.seat);
		if (round != null) round.answered(c, ask);
	}

	boolean action(ServerPlayer player, ActionPayload action) {
		Candidate c = of(player);
		if (!action.action().startsWith("quiz_")) return false;
		String what = action.action().substring(5);
		if (what.equals("skip")) {
			if (match.isHost(player) && round != null && round.skippable()) skip();
			return true;
		}
		if (c == null) return true;
		c.asleep = 0;
		if (round != null && round.action(c, what, action.target(), action.value())) return true;
		if (ask == null || ask.closed || !ask.who.contains(c)) return true;
		int value = action.value();
		switch (what) {
			case "pick" -> {
				if (ask.kind == Ask.Kind.CHOICE && value >= 0 && value < ask.size() && (ask.removed.getOrDefault(c, 0) >> value & 1) == 0) give(c, value, new int[0]);
				else if (ask.kind == Ask.Kind.MULTI && value > 0 && value < 1 << ask.size()) give(c, value, new int[0]);
			}
			case "number" -> {
				if (ask.kind == Ask.Kind.NUMBER) give(c, Math.clamp(value, ask.min, ask.max), new int[0]);
			}
			case "order" -> {
				if (ask.kind != Ask.Kind.ORDER) return true;
				int[] order = parse(action.target(), ask.size());
				if (order != null) give(c, 0, order);
			}
			case "buzz" -> {
				if (ask.kind == Ask.Kind.BUZZ) give(c, 0, new int[0]);
			}
			case "joker" -> joker(c, value);
			default -> {
			}
		}
		return true;
	}

	/** Every option exactly once, or null. */
	private static int[] parse(String text, int size) {
		if (text.length() != size) return null;
		int[] order = new int[size];
		int seen = 0;
		for (int i = 0; i < size; i++) {
			order[i] = text.charAt(i) - '0';
			if (order[i] < 0 || order[i] >= size || (seen >> order[i] & 1) == 1) return null;
			seen |= 1 << order[i];
		}
		return order;
	}

	/** 0 takes two wrong answers away, 1 asks the audience, 2 doubles the points. */
	private void joker(Candidate c, int which) {
		if (!ask.jokers || ask.kind != Ask.Kind.CHOICE || ask.truth < 0 || ask.given.containsKey(c)) return;
		if (which == 0 && c.fifty && ask.size() > 2) {
			c.fifty = false;
			List<Integer> wrong = new ArrayList<>();
			for (int i = 0; i < ask.size(); i++) if (i != ask.truth) wrong.add(i);
			java.util.Collections.shuffle(wrong, random);
			int bits = 0;
			for (int i = 0; i < ask.size() - 2; i++) bits |= 1 << wrong.get(i);
			ask.removed.put(c, bits);
		} else if (which == 1 && c.crowd) {
			c.crowd = false;
			ServerPlayer player = player(c);
			if (player != null) match.effect(player, "quiz", Tags.of("what", "poll", "shares", poll(ask.size(), ask.truth)));
		} else if (which == 2 && c.twice && !c.doubled) {
			c.twice = false;
			c.doubled = true;
		} else {
			return;
		}
		c.count("jokers", 1);
		cue(Sounds.QZ_JOKER);
		effect("joker", "seat", c.seat, "which", which);
		remark("joker", 0.6);
		dirty = true;
	}

	/** The audience is right most of the time. */
	private int[] poll(int size, int truth) {
		double[] weight = new double[size];
		double sum = 0;
		int favourite = random.nextDouble() < 0.8 ? truth : random.nextInt(size);
		for (int i = 0; i < size; i++) sum += weight[i] = 0.3 + random.nextDouble() + (i == favourite ? 1.6 + random.nextDouble() : 0);
		int[] shares = new int[size];
		int left = 100;
		for (int i = 0; i < size; i++) left -= shares[i] = (int) (weight[i] / sum * 100);
		shares[favourite] += left;
		return shares;
	}

	/** Jumps over talk, never over a decision. */
	private void skip() {
		if (step != null && ask != null && !ask.closed) return;
		speechEnd = now;
		if (step != null && step.done == null) stepAt = now - step.max;
	}

	// ------------------------------------------------------------------ comings and goings

	void joined(ServerPlayer player) {
		Candidate c = of(player);
		if (c != null && !c.online) {
			c.online = true;
			remark("rejoin", 1);
		}
		dirty = true;
	}

	void left(ServerPlayer player) {
		Candidate c = of(player);
		if (c == null) return;
		c.online = false;
		if (round != null) round.left(c);
		remark("leave", 1);
		dirty = true;
	}

	/** Checked now and then, because a player can also vanish without saying goodbye. */
	void roll() {
		for (Candidate c : candidates) {
			if (c.bot()) continue;
			boolean online = player(c) != null;
			if (c.online && !online) {
				c.online = false;
				if (round != null) round.left(c);
				remark("leave", 1);
				dirty = true;
			} else if (!c.online && online) {
				c.online = true;
				dirty = true;
			}
		}
	}

	/** Somebody new in front. Asked once after every round. */
	Candidate newLeader() {
		Candidate first = ranking().getFirst();
		if (first.points == 0 || first == leader || leader != null && leader.points == first.points) return null;
		boolean change = leader != null;
		leader = first;
		return change ? first : null;
	}

	void close() {
		over = true;
		finishRound();
		clearLine();
		props.clear();
	}

	// ------------------------------------------------------------------ snapshot

	void write(CompoundTag all, ServerPlayer viewer) {
		Candidate me = of(viewer);
		CompoundTag tag = Tags.of("now", now, "round", round instanceof dev.lockout.quiz.rounds.Awards ? 0 : round instanceof dev.lockout.quiz.rounds.Finale ? rounds + 1 : number, "rounds", rounds, "music", music, "card", card.copy(), "host", host.copy(), "stage", stage.copy(),
				"gates", gates, "gatesAt", gatesAt, "me", me == null ? -1 : me.seat, "set", hall.title(), "lift", props.lift());
		CompoundTag view = round == null ? null : round.camFor(me, viewer);
		tag.put("cam", view == null ? cam.copy() : view);
		List<CompoundTag> list = new ArrayList<>();
		for (Candidate c : candidates) {
			CompoundTag t = Tags.of("name", c.name, "team", c.team, "color", c.color, "points", c.points, "gain", gains.getOrDefault(c, 0), "online", c.online,
					"in", ask != null && !ask.closed && ask.who.contains(c), "done", ask != null && ask.given.containsKey(c));
			if (c.id != null) t.putIntArray("id", net.minecraft.core.UUIDUtil.uuidToIntArray(c.id));
			if (round != null) {
				String label = round.label(c);
				if (!label.isEmpty()) t.putString("label", label);
			}
			list.add(t);
		}
		Tags.put(tag, "candidates", list);
		if (ask != null) tag.put("ask", ask.write(me));
		if (round != null) round.write(tag, me, viewer);
		all.put("quiz", tag);
	}

	public void log(String text) {
		Lockout.LOGGER.info("Quiz: {}", text);
	}

	public <T> T pick(List<T> list) {
		return list.get(random.nextInt(list.size()));
	}

	public Collection<ServerPlayer> watchers() {
		return match.online();
	}
}
