package dev.lockout.manhunt;

import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A squad that moves as one: shields in front, bows and doctors behind them, the quick ones on the wings. There is one
 * spot that walks the way ahead of everybody, and everybody has his own place beside it. Where it gets narrow they go one
 * behind the other, and when the enemy comes they form a line before they charge.
 */
final class Band {
	/** How long a line holds at most, and how long it takes until there is another one. */
	private static final int LINE = 60, PAUSE = 20 * 14;

	private final Warlord war;
	private final Camp camp;
	private final int number;
	private final Paths.Way way = new Paths.Way();
	/** Where the spot has been, the newest last. */
	private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
	private final Map<Troop, Vec3> places = new IdentityHashMap<>();
	private Vec3 at, ahead = new Vec3(1, 0, 0);
	private int line, calm, waited, patience;
	private Troop foe;
	/** Nobody knows a way there, so everybody has to find one for himself. */
	private boolean lost, busy;
	/** How many of ten are where they belong. */
	private int share;
	/** Whether they are where they were sent. */
	boolean there;

	Band(Camp camp, int number) {
		this.camp = camp;
		this.number = number;
		war = camp.war;
		ahead = new Vec3(-camp.sign(), 0, 0);
	}

	/** Whether they stand in a row and wait for the enemy. */
	boolean lines() {
		return line > 0;
	}

	/** For the report of a test. */
	@Override
	public String toString() {
		return at == null ? "-" : (int) at.x + "," + (int) at.z + (there ? " there" : "") + (line > 0 ? " line" : "") + (lost ? " lost" : "") + (busy ? " busy" : "") + " " + share;
	}

	/** Whether some of them fight. */
	boolean busy() {
		return busy;
	}

	/** Where somebody belongs right now, or null. */
	Vec3 place(Troop t) {
		return places.get(t);
	}

	Vec3 ahead() {
		return ahead;
	}

	private static boolean shoots(Troop t) {
		return t.role == Role.SNIPER || !t.pack.first(s -> s.is(Items.BOW)).isEmpty() && t.arrows > 8 && t.role != Role.BOUNCER && t.role != Role.SOLDIER;
	}

	/** 0 in front, 1 on the wings, 2 behind. */
	private static int row(Troop t) {
		return shoots(t) || t.role == Role.MEDIC || t.role == Role.BLASTER ? 2 : t.role == Role.NINJA || t.role == Role.TRAPPER ? 1 : 0;
	}

	void tick(int now) {
		List<Troop> men = new ArrayList<>(), near = new ArrayList<>();
		int total = 0;
		for (Troop t : war.all) if (t.team == camp.team && t.left() && war.duty(t).squad == number) {
			if (t.alive()) men.add(t);
			if (t.alive() || t.away < 20 * 8) total++;
		}
		places.clear();
		if (men.isEmpty()) {
			at = null;
			line = 0;
			return;
		}
		if (at != null) for (Troop t : men) if (t.pos.distanceTo(at) < 20) near.add(t);
		if (at == null || near.isEmpty() || lost && now % 20 == 0) {
			// Around whoever has the most of the others beside him.
			Troop best = men.getFirst();
			long most = -1;
			for (Troop t : men) {
				long n = men.stream().filter(o -> o.pos.distanceTo(t.pos) < 10).count();
				if (n <= most) continue;
				most = n;
				best = t;
			}
			at = best.pos;
			trail.clear();
			Troop middle = best;
			near.clear();
			for (Troop t : men) if (t.pos.distanceTo(middle.pos) < 20) near.add(t);
		}
		Camp.Order order = camp.squads[number].order;
		Vec3 goal = goal(order);
		foe = null;
		double close = 1e9;
		boolean hurt = false;
		busy = false;
		for (Troop t : near) {
			hurt |= t.body.hurtTime > 0;
			if (t.foe == null || !t.foe.alive()) continue;
			double d = t.foe.pos.distanceTo(at);
			busy |= t.foe.pos.distanceTo(t.pos) < 9;
			if (d >= close) continue;
			close = d;
			foe = t.foe;
		}
		if (line > 0) {
			line -= 2;
			if (foe == null || close < 7 || hurt || line <= 0) {
				line = 0;
				calm = now + PAUSE;
			}
		} else if (foe != null && close < 21 && close > 8 && now > calm && near.size() > 2 && !hurt && order.kind() != Camp.Kind.BACK) line = LINE;
		double far = goal.subtract(at).horizontalDistance();
		there = far < (order.kind() == Camp.Kind.BED ? 6 : order.kind() == Camp.Kind.FLAG ? 3.4 : 1.6);
		if (line > 0) ahead = flat(foe.pos.subtract(at), ahead);
		else if (busy) {
			// The spot stays with those who fight, so that nobody loses the others.
			Vec3 sum = Vec3.ZERO;
			for (Troop t : near) sum = sum.add(t.pos);
			Vec3 to = war.paths.stand(sum.scale(1.0 / near.size()), 3);
			if (to != null) at = at.lerp(to, 0.2);
			if (foe != null) ahead = flat(foe.pos.subtract(at), ahead);
		} else if (there) {
			ahead = order.kind() == Camp.Kind.DEFEND || order.kind() == Camp.Kind.BACK ? new Vec3(-camp.sign(), 0, 0) : flat(war.camps[1 - camp.team].mid.subtract(at), ahead);
		} else walk(now, goal, near, total);
		if (!lost || there) lay(men, order);
	}

	private Vec3 goal(Camp.Order o) {
		if (o.kind() == Camp.Kind.BED && war.camps[1 - camp.team].bed <= 0) {
			Vec3 best = null;
			for (Troop t : war.all) if (t.team != camp.team && t.alive() && (best == null || t.pos.distanceTo(at) < best.distanceTo(at))) best = t.pos;
			return best == null ? at : best;
		}
		// In the middle of an outpost stands a pillar, so right beside it.
		Vec3 to = war.point(camp.team, o), spot = war.paths.stand(to, 4);
		return spot == null ? to : spot;
	}

	private static Vec3 flat(Vec3 v, Vec3 or) {
		Vec3 f = v.multiply(1, 0, 1);
		return f.length() < 0.3 ? or : f.normalize();
	}

	private void walk(int now, Vec3 goal, List<Troop> near, int total) {
		// Out of the castle together, not one by one.
		if (at.distanceTo(camp.mid) < 15 && near.size() < Math.ceil(total * 0.65) && now > patience) {
			waited += 2;
			if (waited < 20 * 7) return;
			waited = 0;
			patience = now + 20 * 20;
		}
		if (near.size() >= Math.ceil(total * 0.65)) waited = 0;
		int fits = 0;
		double last = 1e9;
		for (Troop t : near) {
			Vec3 p = kept.getOrDefault(t, at);
			double d = t.pos.distanceTo(p);
			if (d < 4.5) fits++;
			last = Math.min(last, t.pos.distanceTo(at));
		}
		if (last > 9) return;
		share = 10 * fits / near.size();
		double speed = 0.23 * (share < 4 ? 0.55 : share < 7 ? 0.8 : 1) * (1 + 0.1 * camp.level("speed"));
		Vec3 next = war.paths.next(way, at, goal, now);
		if (next == null) {
			lost = !war.paths.straight(at, goal);
			next = goal;
			if (lost) return;
		} else lost = false;
		Vec3 d = next.subtract(at).multiply(1, 0, 1);
		if (d.length() < 0.05) return;
		Vec3 to = at.add(d.normalize().scale(Math.min(d.length(), speed * 2)));
		Vec3 ground = war.paths.stand(to, 1);
		at = new Vec3(to.x, ground == null ? next.y : ground.y, to.z);
		ahead = flat(ahead.scale(0.86).add(d.normalize().scale(0.14)), ahead);
		if (trail.isEmpty() || trail.peekLast().distanceTo(at) > 1) trail.addLast(at);
		if (trail.size() > 40) trail.pollFirst();
	}

	/** The places from last time, to see who has kept up. */
	private Map<Troop, Vec3> kept = Map.of();

	private void lay(List<Troop> men, Camp.Order order) {
		List<List<Troop>> rows = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		for (Troop t : men) rows.get(row(t)).add(t);
		List<Troop> front = rows.get(0), wings = rows.get(1), back = rows.get(2);
		// Somebody has to be in front.
		if (front.isEmpty()) {
			front.addAll(wings);
			wings.clear();
		}
		boolean guards = there && line == 0 && order.kind() != Camp.Kind.BED && order.kind() != Camp.Kind.HUNT;
		int k = 0;
		if (guards) {
			Vec3 mid = order.kind() == Camp.Kind.FLAG ? war.point(camp.team, order) : at;
			// Around the place, everybody looks somewhere else, the shields where the enemy comes from.
			List<Troop> ring = new ArrayList<>(front);
			ring.addAll(wings);
			for (int i = 0; i < ring.size(); i++) {
				double turn = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.min(0.85, Math.PI * 2 / Math.max(3, ring.size()));
				put(ring.get(i), mid.add(turned(turn).scale(5.2)), k++);
			}
			List<net.minecraft.core.BlockPos> high = order.kind() == Camp.Kind.DEFEND && war.field().fort != null ? war.field().fort.ramparts(camp.sign()) : List.of();
			for (int i = 0; i < back.size(); i++) {
				Troop t = back.get(i);
				if (shoots(t) && i < high.size()) {
					Vec3 up = war.paths.stand(Vec3.atBottomCenterOf(high.get(i)), 1);
					if (up != null) {
						places.put(t, up);
						continue;
					}
				}
				put(t, mid.add(turned(Math.PI + (i - (back.size() - 1) / 2.0) * 0.8).scale(3.4)), k++);
			}
		} else {
			Vec3 right = new Vec3(-ahead.z, 0, ahead.x);
			int wide = Math.clamp((front.size() + 1) / 2 + 1, 2, 5);
			for (int i = 0; i < front.size(); i++) {
				int r = i / wide, in = Math.min(wide, front.size() - r * wide);
				double side = (i % wide - (in - 1) / 2.0) * 2.5 + (r % 2 == 0 ? 0 : 1.2);
				put(front.get(i), at.add(right.scale(side)).subtract(ahead.scale(r * 2.6)), k++);
			}
			double half = Math.min(wide, front.size()) * 1.25;
			for (int i = 0; i < wings.size(); i++) {
				int m = i % 2 == 0 ? 1 : -1;
				// In a wide arc while the others keep them busy.
				Vec3 p = line > 0 ? at.add(right.scale(m * (half + 8))).add(ahead.scale(4 - i / 2 * 2.5)) : at.add(right.scale(m * (half + 2.8 + i / 2 * 2))).subtract(ahead.scale(1.5));
				put(wings.get(i), p, k++);
			}
			int deep = (front.size() + wide - 1) / wide;
			for (int i = 0; i < back.size(); i++) put(back.get(i), at.add(right.scale((i - (back.size() - 1) / 2.0) * 2.7)).subtract(ahead.scale(deep * 2.6 + 1.6)), k++);
		}
		kept = new IdentityHashMap<>(places);
	}

	private Vec3 turned(double by) {
		double c = Math.cos(by), s = Math.sin(by);
		return new Vec3(ahead.x * c - ahead.z * s, 0, ahead.x * s + ahead.z * c);
	}

	/** Where there is no room for it, one behind the other. */
	private void put(Troop t, Vec3 to, int turn) {
		Vec3 p = war.paths.stand(to, 1);
		if (p != null && (there || war.paths.straight(at, p) || p.distanceTo(at) < 1.5)) {
			places.put(t, p);
			return;
		}
		int back = (int) (turn * 1.6), i = trail.size() - 1 - back;
		if (i >= 0) {
			int n = 0;
			for (Vec3 v : trail) if (n++ == i) {
				places.put(t, v);
				return;
			}
		}
		places.put(t, at);
	}
}
