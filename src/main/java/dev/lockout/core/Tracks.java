package dev.lockout.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Plans the rails of several roller coasters in the same air. Every rider steers his own track with his eyes, and no
 * track ever comes closer to another one, or to itself, than the room its trains and its decoration need.
 *
 * <p>Directions count like in the game: 0 south, 1 west, 2 north, 3 east, so a yaw is a direction times 90.
 */
public final class Tracks {
	/** Rails of different tracks are further apart than this, sideways or in height. */
	public static final int BESIDE = 4, ABOVE = 6;
	/** Sideways room between a pillar and the rails of anybody. */
	private static final int PILLAR = 3;
	/** So many of the last own rails are simply the way here. Until {@link #NEAR} they may be one block closer. */
	private static final int HERE = 8, NEAR = 15;
	/** Degrees the track can turn with every rail. */
	private static final float TURN = 10;
	/** How far it looks for a way before it lays a rail, so that it does not lock itself in. */
	private static final int LOOK = 16;
	private static final float CIRCLE = 1e6F;
	/** Other directions to try when the one the rider wants is taken. */
	private static final int[] AROUND = {0, 30, -30, 60, -60, 100, -100, 140, -140, 180, (int) CIRCLE, (int) -CIRCLE};
	/** Two corners the same way need this many rails between them, or the track would run back beside itself. */
	private static final int CORNER = 4;
	/** The way into the air at the end. */
	private static final String RAMP = "ffuuuuuuuu";

	/** What the planner has to know about the world. */
	public interface World {
		/** The track climbs when it is below this. */
		int floor(int x, int z);

		/** Highest ground, for the end of the ride. */
		int land(int x, int z);

		int ceiling();

		/** Something is here that no track may go through. */
		boolean blocked(int x, int y, int z);
	}

	/**
	 * @param dir  where it comes from
	 * @param out  where it leads
	 * @param kind f flat, u up, d down, l left, r right
	 */
	public record Rail(int x, int y, int z, int dir, int out, char kind, int index) {
		/** Where a train is at its highest here. */
		int top() {
			return kind == 'u' || kind == 'd' ? y + 1 : y;
		}

		private boolean near(Rail r, int gap) {
			return Math.abs(x - r.x) <= gap && Math.abs(z - r.z) <= gap && y - r.top() <= ABOVE && r.y - top() <= ABOVE;
		}
	}

	private record Pillar(int x, int z, int top, int bottom, Track track, int index) {
	}

	private record Laid(Track track, Rail rail) {
	}

	private final World world;
	private final List<Track> tracks = new ArrayList<>();
	private final Map<Long, List<Laid>> rails = new HashMap<>();
	private final Map<Long, List<Pillar>> pillars = new HashMap<>();

	public Tracks(World world) {
		this.world = world;
	}

	public static int stepX(int dir) {
		return dir == 1 ? -1 : dir == 3 ? 1 : 0;
	}

	public static int stepZ(int dir) {
		return dir == 0 ? 1 : dir == 2 ? -1 : 0;
	}

	private static long key(int x, int z) {
		return (long) (x >> 3) << 32 | (z >> 3) & 0xFFFFFFFFL;
	}

	private static <T> List<T> around(Map<Long, List<T>> map, int x, int z) {
		List<T> all = new ArrayList<>();
		for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) all.addAll(map.getOrDefault(key(x + i * 8, z + j * 8), List.of()));
		return all;
	}

	/** @param through whether pillars may give way, for a track that has no other choice */
	private boolean free(Track track, Rail r, boolean through) {
		if (r.y > world.ceiling()) return false;
		for (Laid l : around(rails, r.x, r.z)) {
			int gap = BESIDE;
			if (l.track == track) {
				int ago = r.index - l.rail.index;
				if (ago < HERE) continue;
				if (ago < NEAR) gap--;
			}
			if (l.rail.near(r, gap)) return false;
		}
		// The next rails of the others are theirs already. So two who race towards each other both still get away.
		for (Track t : tracks) if (t != track) for (Rail next : t.ahead) {
			if (next.near(r, BESIDE)) return false;
		}
		if (!through) for (Pillar p : around(pillars, r.x, r.z)) {
			if (p.track == track && r.index - p.index < HERE) continue;
			if (Math.abs(p.x - r.x) <= PILLAR && Math.abs(p.z - r.z) <= PILLAR && p.top >= r.y - 2 && p.bottom <= r.y + 4) return false;
		}
		return !world.blocked(r.x, r.y, r.z);
	}

	/** The first track that finds room near a place: beside the others if there is no room right here. Null if there is none. */
	public Track begin(int x, int y, int z, int dir, String lift, java.util.function.IntBinaryOperator height) {
		int right = (dir + 1) % 4;
		for (int up = 0; up <= 40; up += ABOVE + 1) for (int ring = 0; ring <= 6; ring++) for (int side : ring == 0 ? new int[]{0} : new int[]{ring, -ring}) for (int back = 0; back <= 2; back++) {
			int away = side * (BESIDE + 4), px = x + stepX(right) * away - stepX(dir) * back * 6, pz = z + stepZ(right) * away - stepZ(dir) * back * 6;
			Track track = new Track(px, (ring == 0 && back == 0 ? y : height.applyAsInt(px, pz)) + up, pz, dir);
			if (!track.lay(lift)) continue;
			// Nobody may be walled in at the top of his hill, neither this one nor those who were here before.
			tracks.add(track);
			track.way = dir * 90;
			track.ahead = track.reach(track.way, 0, LOOK, false);
			if (tracks.stream().allMatch(t -> t.reach(t.way, 0, LOOK * 2, false).size() == LOOK * 2)) return track;
			tracks.remove(track);
			for (Rail r : track.all) rails.get(key(r.x, r.z)).removeIf(l -> l.track == track);
		}
		return null;
	}

	/** Where the next rail goes, and what the track still owes to the eyes of its rider. */
	private record State(int x, int y, int z, int dir, int index, float yaw, double grade, double ex, double ez, double ey, char slope, char corner, int since) {
	}

	public final class Track {
		private State now;
		private final List<Rail> all = new ArrayList<>();
		/** The rails that would come next if the rider kept looking the same way. */
		private List<Rail> ahead = List.of();
		/** Where those lead to. */
		private float way;
		private double slope;
		private boolean through;

		private Track(int x, int y, int z, int dir) {
			now = new State(x, y, z, dir, 0, dir * 90, 0, 0, 0, 0, 'f', 'f', 99);
		}

		public List<Rail> rails() {
			return all;
		}

		public int y() {
			return now.y;
		}

		private Rail rail(State s, char kind) {
			int out = kind == 'r' ? (s.dir + 1) % 4 : kind == 'l' ? (s.dir + 3) % 4 : s.dir;
			return new Rail(s.x, kind == 'd' ? s.y - 1 : s.y, s.z, s.dir, out, kind, s.index);
		}

		private State after(State s, Rail r) {
			boolean corner = r.kind == 'l' || r.kind == 'r';
			int dy = r.kind == 'u' ? 1 : r.kind == 'd' ? -1 : 0;
			return new State(r.x + stepX(r.out), r.y + (r.kind == 'u' ? 1 : 0), r.z + stepZ(r.out), r.out, s.index + 1, s.yaw, s.grade,
					Math.clamp(s.ex - stepX(r.out), -3, 3), Math.clamp(s.ez - stepZ(r.out), -3, 3), Math.clamp(s.ey - dy, -2, 2),
					corner ? s.slope : r.kind, corner ? r.kind : s.corner, corner ? 1 : s.since + 1);
		}

		/** Turns towards the eyes, but only as fast as a train can take it. */
		private State aim(State s, float yaw, double grade) {
			// Without a direction of its own it winds itself up or down in circles.
			if (Math.abs(yaw) >= CIRCLE) yaw = s.yaw + Math.signum(yaw) * 90;
			float turn = ((yaw - s.yaw) % 360 + 540) % 360 - 180;
			float now = s.yaw + Math.clamp(turn, -TURN, TURN);
			double slope = s.grade + Math.clamp(grade - s.grade, -0.25, 0.25);
			double x = -Math.sin(Math.toRadians(now)), z = Math.cos(Math.toRadians(now)), sum = Math.abs(x) + Math.abs(z);
			return new State(s.x, s.y, s.z, s.dir, s.index, now, slope, s.ex + x / sum, s.ez + z / sum, s.ey + slope, s.slope, s.corner, s.since);
		}

		private double cost(State s, Rail r) {
			State then = after(s, r);
			double ex = s.ex - stepX(r.out), ez = s.ez - stepZ(r.out), ey = s.ey - (r.kind == 'u' ? 1 : r.kind == 'd' ? -1 : 0);
			double cost = ex * ex + ez * ez + ey * ey * 1.5;
			if (r.kind != 'l' && r.kind != 'r' && r.kind != s.slope) cost += 0.3;
			// Up in time: twelve rails ahead there may be a lake or a mountain.
			int low = 0;
			for (int k = 0; k <= 12; k += 4) low = Math.max(low, world.floor(then.x + stepX(r.out) * k, then.z + stepZ(r.out) * k) - k - then.y);
			return cost + low * 20.0;
		}

		private List<Rail> choices(State s) {
			List<Rail> list = new ArrayList<>(5);
			for (char kind : "fudlr".toCharArray()) {
				if (kind == s.corner && s.since < CORNER) continue;
				// A rail that slopes needs a block at its upper end, and at a peak like this there is none.
				if (kind == 'd' && s.slope == 'u' && s.since > 1) continue;
				list.add(rail(s, kind));
			}
			Map<Rail, Double> costs = new HashMap<>();
			for (Rail r : list) costs.put(r, cost(s, r));
			list.sort(java.util.Comparator.comparingDouble(costs::get));
			return list;
		}

		/** The rails it gets on from here when it always takes the best one that is free. */
		private List<Rail> reach(float yaw, double grade, int far, boolean through) {
			List<Rail> list = new ArrayList<>(far);
			State s = now;
			while (list.size() < far) {
				State aimed = aim(s, yaw, grade);
				Rail next = best(aimed, through);
				if (next == null) break;
				list.add(next);
				s = after(aimed, next);
			}
			return list;
		}

		private Rail best(State aimed, boolean through) {
			for (Rail r : choices(aimed)) if (free(this, r, through)) return r;
			return null;
		}

		/** One rail towards where the rider looks, around everything that is in the way. False if there is no way at all. */
		public boolean steer(float yaw, double grade) {
			yaw %= 360;
			if (attempt(yaw, grade, LOOK, false, 0) == LOOK) return follow();
			// It would not get far like this. The way it had before, the one that is closest to the eyes, or else the longest one.
			int most = attempt(way, slope, LOOK * 2, through, 0);
			for (boolean weak : new boolean[]{false, true}) for (int off : AROUND) for (double g : new double[]{grade, 1, -1}) {
				if (most == LOOK * 2) return follow();
				most = Math.max(most, attempt(Math.abs(off) == CIRCLE ? off : yaw + off, g, LOOK * 2, weak, most));
			}
			return most > 0 && follow();
		}

		/** Makes this the way to go if it leads further than the best one so far. */
		private int attempt(float yaw, double grade, int far, boolean weak, int most) {
			List<Rail> list = reach(yaw, grade, far, weak);
			// Not good enough for now, but the way of before is still needed for comparison.
			if (list.size() <= most || far == LOOK && list.size() < far) return 0;
			ahead = list.size() > LOOK ? List.copyOf(list.subList(0, LOOK)) : list;
			way = yaw;
			slope = grade;
			through = weak;
			return list.size();
		}

		private boolean follow() {
			put(ahead.getFirst(), after(aim(now, way, slope), ahead.getFirst()));
			ahead = ahead.subList(1, ahead.size());
			return true;
		}

		/** A fixed piece, all of it or nothing. */
		private boolean lay(String what) {
			List<Rail> list = new ArrayList<>();
			State s = now;
			for (char kind : what.toCharArray()) {
				Rail r = rail(s, kind);
				if (!free(this, r, false)) return false;
				list.add(r);
				s = after(s, r);
			}
			for (Rail r : list) put(r, s);
			return true;
		}

		/** The ramp that ends in the air, if there is room for it here. */
		public boolean ramp() {
			int x = stepX(now.dir), z = stepZ(now.dir);
			for (int k = 0; k <= 40; k += 4) if (now.y < world.land(now.x + x * k, now.z + z * k) + (k < 12 ? 2 : -4)) return false;
			if (!lay(RAMP)) return false;
			ahead = List.of();
			return true;
		}

		/** Down to where one can be thrown out, or up out of the ground. */
		public double home() {
			return Math.clamp((world.land(now.x + stepX(now.dir) * 10, now.z + stepZ(now.dir) * 10) + 7 - now.y) / 4.0, -1, 1);
		}

		private void put(Rail r, State then) {
			now = then;
			all.add(r);
			rails.computeIfAbsent(key(r.x, r.z), k -> new ArrayList<>()).add(new Laid(this, r));
		}

		/** Takes the room for a pillar under a rail. False if a train passes there, then the rail has to hold without it. */
		public boolean pillar(Rail under, int bottom) {
			int top = under.y - 2;
			for (Laid l : around(rails, under.x, under.z)) {
				if (l.track == this && Math.abs(under.index - l.rail.index) < HERE) continue;
				if (Math.abs(l.rail.x - under.x) <= PILLAR && Math.abs(l.rail.z - under.z) <= PILLAR && top >= l.rail.y - 2 && bottom <= l.rail.y + 4) return false;
			}
			for (Track t : tracks) for (Rail next : t.ahead) {
				if (Math.abs(next.x - under.x) <= PILLAR && Math.abs(next.z - under.z) <= PILLAR && top >= next.y - 2 && bottom <= next.y + 4) return false;
			}
			pillars.computeIfAbsent(key(under.x, under.z), k -> new ArrayList<>()).add(new Pillar(under.x, under.z, top, bottom, this, under.index));
			return true;
		}
	}
}
