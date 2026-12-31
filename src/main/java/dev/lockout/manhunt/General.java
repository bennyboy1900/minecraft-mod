package dev.lockout.manhunt;

import dev.lockout.core.Wares;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The computer in charge of an army. It sees what a commander sees, has the same coins and thinks once every few seconds. */
final class General {
	private final Camp camp;
	private final Warlord war;
	private final int level;
	private int next, busy;
	private boolean planned;
	/** What it saves for. */
	private String wants;
	private int squad = 1;

	General(Camp camp) {
		this(camp, false);
	}

	/** @param planned whether somebody has already told everybody what to do */
	General(Camp camp, boolean planned) {
		this.planned = planned;
		this.camp = camp;
		war = camp.war;
		level = List.of("easy", "normal", "hard").indexOf(war.match().settings.get("wl_ai"));
	}

	private Camp enemy() {
		return war.camps[1 - camp.team];
	}

	void tick() {
		if (!planned) {
			planned = true;
			war.plan(camp, Wares.PLANS.get(war.random.nextInt(level == 0 ? 1 : Wares.PLANS.size())));
		}
		if (++next < new int[]{160, 90, 50}[level]) return;
		next = 0;
		spend();
		if (war.open()) {
			command();
			if (level > 0) powers();
		}
	}

	// ------------------------------------------------------------------ where everybody goes

	private List<Troop> men(int squad) {
		return war.army(camp.team).stream().filter(t -> t.alive() && war.duty(t).squad == squad).toList();
	}

	private double hearts(List<Troop> men) {
		return men.stream().mapToDouble(Troop::health).average().orElse(1);
	}

	private void tell(int squad, String order) {
		if (!camp.squads[squad].order.id().equals(order)) war.order(camp, squad, Camp.Order.of(order));
	}

	private void command() {
		int mine = war.strong[camp.team], theirs = Math.max(1, war.strong[1 - camp.team]);
		boolean danger = camp.bed > 0 && war.match().runningTicks() - camp.alarm < 20 * 8;
		// Nothing left to lose, or nobody left on the other side.
		if (enemy().bed <= 0 || camp.bed <= 0 || mine > theirs * 1.7) {
			for (int i = 1; i <= 3; i++) if (!(danger && i == 3)) tell(i, "bed");
			if (danger) tell(3, "defend");
			return;
		}
		tell(3, "defend");
		for (int i = 1; i <= 2; i++) {
			List<Troop> men = men(i);
			if (level > 0 && !men.isEmpty() && hearts(men) < 0.4) {
				tell(i, "back");
				continue;
			}
			if (camp.squads[i].order.kind() == Camp.Kind.BACK && hearts(men) < 0.85) continue;
			if (danger && i == 2) {
				tell(2, "defend");
				continue;
			}
			// Something to get, and it is not far for either of them.
			if (level > 0 && i == 2 && war.prize.is("drop") && !men.isEmpty()) {
				if (camp.squads[2].order.kind() != Camp.Kind.HOLD || camp.squads[2].order.to() != war.prize.at) war.order(camp, 2, new Camp.Order(Camp.Kind.HOLD, 0, war.prize.at, null));
				continue;
			}
			if (level > 0 && i == 2 && war.prize.is("rich")) {
				tell(2, "flag" + war.prize.flag);
				continue;
			}
			int flag = nearest(i);
			// The first squad goes for the bed as soon as there is something to gain from it.
			if (i == 1 && (flag < 0 || war.time() > 20 * 100 && mine >= theirs - 1)) tell(1, "bed");
			else if (flag >= 0) tell(i, "flag" + flag);
			else if (i == 2) tell(2, "flag1");
		}
	}

	/** A flag that is not ours yet and that the other squad has not been sent to. */
	private int nearest(int squad) {
		int best = -1;
		double least = 1e9;
		Vec3 at = men(squad).stream().map(t -> t.pos).findFirst().orElse(camp.mid);
		for (int i = 0; i < war.flags.size(); i++) {
			if (war.flags.get(i).owner == camp.team || camp.squads[3 - squad].order.id().equals("flag" + i)) continue;
			double d = war.flags.get(i).mid().distanceTo(at);
			if (d >= least) continue;
			least = d;
			best = i;
		}
		return best;
	}

	// ------------------------------------------------------------------ coins

	private void spend() {
		if (wants == null) {
			squad = 1 + war.random.nextInt(3);
			List<String> list = war.time() < 0 ? List.of("wage", "armor", "armor", "weapon", "wage", "guard") : List.of("armor", "weapon", "armor", "sharp", "guard", "soldier", "soldier", "sniper", "medic", "gapple", "iron_golem", "bed", "speed", "mace", "back", "wrecker", "wage");
			String id = list.get(war.random.nextInt(list.size()));
			int price = war.price(camp, Wares.ALL.get(id), squad);
			// Too few of them left: people first.
			if (war.time() > 0 && war.strong[camp.team] < 6 && level > 0) id = "soldier";
			if (price < 0) return;
			wants = id;
		}
		if (camp.coins < war.price(camp, Wares.ALL.get(wants), squad)) {
			if (busy++ > 20) {
				wants = null;
				busy = 0;
			}
			return;
		}
		war.buy(camp, wants, squad);
		wants = null;
		busy = 0;
	}

	private void powers() {
		if (war.random.nextInt(3) > 0) return;
		Troop where = null;
		int most = 2;
		for (Troop t : war.all) {
			if (t.team == camp.team || !t.alive()) continue;
			int[] odds = war.odds(t.pos, camp.team, 5);
			// Not on the heads of its own people.
			if (odds[1] <= most || odds[0] > 1) continue;
			most = odds[1];
			where = t;
		}
		if (where != null && camp.coins >= 80) {
			war.cast(camp, camp.coins > 160 ? "meteors" : war.random.nextBoolean() ? "tnt" : "freeze", where.pos);
			return;
		}
		for (Troop t : war.all) {
			if (t.team != camp.team || !t.alive() || t.health() > 0.4F || war.odds(t.pos, camp.team, 5)[0] < 3 || camp.coins < 60) continue;
			war.cast(camp, "heal", t.pos);
			return;
		}
	}
}
