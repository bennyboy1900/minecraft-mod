package dev.lockout.quiz;

import dev.lockout.game.Match;
import dev.lockout.quiz.arena.Arenas;
import dev.lockout.quiz.arena.Sets;
import dev.lockout.tutorial.FilmSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the trailer of the quiz is filmed: in the real studio, with a show in which only the script has a say. The
 * colosseum stands in the hall behind the gates, six arenas stand around the studio, near enough to be seen from there.
 */
public final class Backlot extends FilmSet {
	/** Middle of each arena, seen from the middle of the studio. */
	public static final int[] HALL = {0, -64}, WINTER = {-80, -64}, SPLEEF = {80, -64}, TNTRUN = {-80, 0}, BOATS = {80, 0}, RANGE = {-80, 64}, DISCO = {80, 64};

	private final Match match;
	private final Hall hall;
	private Show show;
	private List<int[]> podium = List.of();
	private boolean ordered;

	public Backlot(Match match) {
		super(match.stage(), Studio.ORIGIN, 0, 0);
		this.match = match;
		hall = match.hall;
		show = new Show(match, hall, Bank.of(match.server), 28, true);
		// The first picture is black, and when the light goes on he already stands there.
		show.hostAt(0, 6.6, 0);
		show.light("dark", 0);
		show.spotlight("host");
		show.card("dark");
		show.music("silence");
	}

	@Override
	public Show show() {
		return show;
	}

	@Override
	public boolean ready() {
		hall.open();
		hall.tick(true);
		if (!hall.standing()) return false;
		if (!ordered) {
			ordered = true;
			hall.prepare(Sets.of("colosseum"));
			arena(WINTER, "snowball");
			arena(SPLEEF, "spleef");
			arena(BOATS, "boats");
			arena(TNTRUN, "tntrun");
			arena(RANGE, "targets");
			arena(DISCO, "blocks");
		}
		return hall.site().idle() && hall.sideReady();
	}

	private void arena(int[] at, String id) {
		hall.beside(at[0], at[1], Arenas.of(id).make().get().set());
	}

	@Override
	public int patience() {
		return 20 * 60;
	}

	@Override
	public double ground(int x, int z) {
		return 0;
	}

	@Override
	public void hold(boolean on) {
		if (on) return;
		show.close();
		podium(List.of());
		// Whoever comes next builds what they need, so nobody has to wait for the clearing up.
		hall.sweep();
		hall.used();
		hall.strike();
	}

	@Override
	public void remember() {
	}

	/** The arenas keep their holes, every one is used only once. */
	@Override
	public void restore() {
		show.props.clear();
		hall.sweep();
		podium(List.of());
	}

	@Override
	public void tick() {
		show.tick();
		if (show.takeDirty()) match.markDirty();
	}

	/** Pairs of seat and place, 0 is the first. An empty list takes the podium away. */
	public void podium(List<int[]> places) {
		podium = new ArrayList<>(places);
		show.dirty();
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer) {
		if (!ordered) {
			tag.putFloat("built", hall.progress());
			return;
		}
		show.write(tag, viewer);
		if (!podium.isEmpty()) tag.getCompoundOrEmpty("quiz").put("podium", Tags.of("places", podium));
	}

	/** Everybody sees all arenas from the studio, whatever the server allows. */
	@Override
	public void arrived(ServerPlayer player) {
		player.connection.send(new ClientboundSetChunkCacheRadiusPacket(Math.max(Studio.VIEW, match.server.getPlayerList().getViewDistance())));
	}
}
