package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Hall;
import dev.lockout.quiz.Tags;
import dev.lockout.quiz.arena.Game;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Rounds in which somebody leaves the desk and goes through the gates. */
abstract class Staged extends Base {
	/** The game that is being played, or null while everybody is at the desks. */
	Game game;
	int startsAt, endsAt;
	private int remarkAt;

	/** Waits until the hall looks as the game needs it. The gates are shut meanwhile. */
	void hall(Game next) {
		show.until(20 * 45, () -> show.hall.ready(next.set()), () -> show.gates(false), () -> {
			show.hurry = true;
			if (show.gatesShut() && show.hall.site().idle() && !show.hall.ready(next.set())) show.hall.prepare(next.set());
			if (show.age() > 80 && !show.speaking()) show.remark("idle", 0.2);
		});
		show.then(1, () -> show.hurry = false);
	}

	/** Gates open, a flight over the set, the players step in, three, two, one, and the game runs. */
	void run(Game next, List<Candidate> who, String title, String rule, Runnable after) {
		hall(next);
		int flight = show.pace(92);
		show.then(flight, () -> {
			next.prepare(show, who);
			show.music("arena");
			show.gates(true);
			show.light("violet", 0.6);
			show.hostAt(6.5, -13.2, 0);
			show.hostLook("gate", "point");
			show.fly(flight, dev.lockout.quiz.Studio.C.add(0, 9, 4), Hall.at(0, 13, 24), Hall.at(0, 6, 10), Hall.at(0, 1, -4), 68);
			show.crowd("cheer", 0.7);
		});
		show.then(66, () -> {
			game = next;
			startsAt = show.now() + 66;
			endsAt = startsAt + next.length();
			for (Candidate c : who) c.count("arena_games", 1);
			next.enter();
			show.card("live", "title", title, "rule", rule, "unit", next.unit(), "target", next.target, "starts", startsAt, "ends", endsAt, "scores", List.of());
			show.crowd("count", 1);
			show.dirty();
		});
		for (int i = 3; i > 0; i--) {
			int at = i;
			// The count runs next to the step above, which waits exactly as long.
			ticks[i] = () -> startsAt - at * 20;
		}
		show.until(next.length() + 40, () -> game == null || game.done(), () -> {
			next.start();
			show.cue(Sounds.QZ_GONG);
			show.remark("arena_go", 0.8);
			remarkAt = show.now() + 260;
		}, () -> {
			if (show.now() % 10 == 0) scores();
			int left = endsAt - show.now();
			if (left <= 100 && left > 0 && left % 20 == 0) show.cue(Sounds.QZ_COUNT);
			if (show.now() > remarkAt) {
				remarkAt = show.now() + 300;
				show.remark("arena_mid", 0.6);
				show.crowd(show.random.nextBoolean() ? "cheer" : "gasp", 0.4);
			}
		});
		show.then(34, () -> {
			next.stop();
			scores();
			show.cue(Sounds.QZ_GONG);
			show.show("over", show.now());
			show.crowd("clap", 0.7);
		});
		show.then(1, () -> {
			next.end();
			game = null;
			show.hall.used();
			show.gates(false);
			show.hostHome();
			show.music("talk");
			show.light("gold", 0.9);
			show.cam("wide");
			after.run();
		});
	}

	private final java.util.function.IntSupplier[] ticks = new java.util.function.IntSupplier[4];

	private void scores() {
		if (game == null) return;
		List<int[]> list = new java.util.ArrayList<>();
		game.score.forEach((c, s) -> list.add(new int[] {c.seat, s}));
		show.show("scores", list);
	}

	@Override
	public void tick() {
		if (game == null) return;
		for (int i = 1; i < 4; i++) if (ticks[i] != null && ticks[i].getAsInt() == show.now()) show.cue(Sounds.QZ_COUNT);
		game.tick();
	}

	@Override
	public void end() {
		if (game != null) {
			game.end();
			game = null;
			show.hall.used();
		}
		show.hurry = false;
	}

	@Override
	public boolean active(Candidate c) {
		return game != null && game.players.contains(c);
	}

	@Override
	public GameType gameType(Candidate c) {
		return game == null ? GameType.ADVENTURE : game.isAway(c) ? GameType.SPECTATOR : game.type();
	}

	@Override
	public CompoundTag camFor(Candidate c, ServerPlayer viewer) {
		if (game == null) return null;
		if (c != null && active(c)) return Tags.of("shot", "own");
		return Tags.of("shot", "arena", "ids", game.players.stream().map(show::player).filter(java.util.Objects::nonNull).mapToInt(Entity::getId).toArray());
	}

	@Override
	public void write(CompoundTag tag, Candidate viewer, ServerPlayer player) {
		if (game != null && viewer != null && active(viewer)) tag.put("play", Tags.put(Tags.put(game.hud(viewer, Math.max(0, endsAt - Math.max(startsAt, show.now()))), "target", game.target), "unit", game.unit()));
	}

	@Override
	public String label(Candidate c) {
		return game != null && game.score.containsKey(c) ? game.score(c) + "" : "";
	}

	@Override
	public boolean skippable() {
		return game == null;
	}

	@Override
	public void left(Candidate c) {
		if (game != null && game.players.contains(c) && show.humans().stream().noneMatch(game.players::contains)) game.stop();
	}

	@Override
	public boolean allowHurt(Candidate c, ServerPlayer player, DamageSource source) {
		return game != null && game.allowHurt(c, player, source);
	}

	@Override
	public void hit(Candidate c, ServerPlayer player, DamageSource source, float damage) {
		if (game != null) game.hit(c, player, source, damage);
	}

	@Override
	public void down(Candidate c, ServerPlayer player, DamageSource source) {
		if (game != null) game.down(c, player);
	}

	@Override
	public void kill(Candidate c, LivingEntity victim) {
		if (game != null && game.running()) game.onKill(c, victim);
	}

	@Override
	public boolean allowBreak(Candidate c, BlockPos pos, BlockState state) {
		return game != null && game.running() && game.onBreak(c, show.player(c), pos, state);
	}

	@Override
	public boolean allowPlace(Candidate c, BlockPos pos) {
		return game != null && game.running() && game.mayPlace(c, show.player(c), pos);
	}

	@Override
	public boolean use(Candidate c, Entity target) {
		return game != null && game.running() && game.onUse(c, show.player(c), target);
	}

	@Override
	public boolean useBlock(Candidate c, BlockPos pos, BlockState state) {
		return game != null && game.running() && game.onUseBlock(c, show.player(c), pos, state);
	}

	@Override
	public boolean attack(Candidate c, Entity target) {
		return game != null && game.running() && game.onAttack(c, show.player(c), target);
	}

	static Vec3 middle() {
		return Hall.at(0, 0, 0);
	}
}
