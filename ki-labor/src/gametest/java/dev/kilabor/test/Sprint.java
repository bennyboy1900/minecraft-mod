package dev.kilabor.test;

import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Session;
import dev.kilabor.play.Run;
import dev.kilabor.play.RunSession;
import dev.kilabor.play.School;
import dev.kilabor.play.Stage;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Speedrun generations without a window, as fast as the computer can: gradlew runSprint -Plabor=folder.
 * The world folder needs a datapack with the dimensions of the lanes, see docs in the README.
 */
public final class Sprint implements ModInitializer {
	private RunSession race;
	private long clock;
	private int ticks = -100, rounds;
	private final Map<Integer, Vec3> spot = new HashMap<>();
	private final Map<Integer, Integer> since = new HashMap<>(), idle = new HashMap<>(), longest = new HashMap<>();

	@Override
	public void onInitialize() {
		if (System.getProperty("kilabor.sprint") == null) return;
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		if (++ticks < 0) return;
		if (race == null) {
			String scout = System.getProperty("kilabor.scout");
			if (scout != null) {
				for (String one : scout.split(",")) {
					long t = System.nanoTime();
					var site = dev.kilabor.play.Scout.rate(server, Long.parseLong(one), 1e9, true);
					var quick = dev.kilabor.play.Scout.rate(server, Long.parseLong(one), 1e9, false);
					KiLabor.LOGGER.info("SCOUT stronghold exact {} quick {}", site.stronghold(), quick.stronghold());
					KiLabor.LOGGER.info("SCOUT {} {} min, {} ms", site, Math.round(site.minutes() * 10) / 10.0, (System.nanoTime() - t) / 1000000);
				}
				for (int i = 0; i < 3; i++) dev.kilabor.play.Scout.search(server, 3, 2500);
				Runtime.getRuntime().halt(0);
			}
			int crowd = Integer.getInteger("kilabor.crowd", 0);
			String drill = System.getProperty("kilabor.drill");
			race = new RunSession(server, drill != null ? new RunSession.Free(School.bots(), false, 3, School.minutes(), dev.kilabor.play.Drill.valueOf(drill)) : crowd > 0 ? new RunSession.Free(crowd, true, 3, School.minutes(), null) : null);
			server.tickRateManager().requestGameToSprint(100_000_000);
		}
		race.tick();
		if (!race.started()) {
			ticks = 0;
			clock = System.currentTimeMillis();
			return;
		}
		for (int i = 0; i < race.runs().size(); i++) busy.computeIfAbsent(i, x -> new HashMap<>()).merge(race.busy(i), 1, Integer::sum);
		for (int i = 0; i < race.runs().size(); i++) manner(i);
		if (ticks % 20 == 0) for (Session.View v : race.views()) {
			Vec3 p = spot.get(v.bot());
			if (p == null || p.distanceTo(v.pos()) > 1.5 || race.over) {
				int stood = ticks - since.getOrDefault(v.bot(), ticks);
				longest.merge(v.bot(), stood, Math::max);
				if (stood > 300) {
					idle.merge(v.bot(), stood, Integer::sum);
					KiLabor.LOGGER.info("STEHT {} {} s bis {}: {}", v.name(), stood / 20, Stage.time(ticks), last.get(v.bot()));
				}
				spot.put(v.bot(), v.pos());
				since.put(v.bot(), ticks);
				last.put(v.bot(), "");
			} else if (!last.getOrDefault(v.bot(), "").endsWith(v.doing())) last.merge(v.bot(), v.doing(), (a, b) -> a.isEmpty() ? b : a + ", " + b);
		}
		if (ticks % 2400 == 0) for (Session.View v : race.views()) KiLabor.LOGGER.info("STAND {} {} {} {} {} {}", Stage.time(ticks), v.name(), v.way(), v.doing(), race.level(v.bot()).dimension().identifier(), v.pos());
		if (ticks % 6000 == 0) {
			StringBuilder h = new StringBuilder();
			for (dev.kilabor.play.Leg l : dev.kilabor.play.Leg.values()) h.append(l).append(' ').append(dev.kilabor.play.School.level(l)).append(", ");
			KiLabor.LOGGER.info("HAND {} {}", Stage.time(ticks), h);
		}
		if (ticks % 2400 == 0 || race.over) KiLabor.LOGGER.info("Land {} neu, {} geteilt, {} Ticks ausgesetzt", dev.kilabor.play.Terrain.MADE, dev.kilabor.play.Terrain.SHARED, race.frozen);
		if (ticks % 2400 == 0 || race.over) KiLabor.LOGGER.info("{} Ticks je Sekunde, {} ms Denken je Bot und Tick", ticks * 1000L / (System.currentTimeMillis() - clock), race.cost / 1e6 / ticks / race.runs().size());
		if (!race.over) return;
		List<Run> full = new java.util.ArrayList<>(race.past());
		full.addAll(race.runs());
		for (Run r : full) {
			StringBuilder s = new StringBuilder();
			for (Stage g : Stage.values()) if (r.at[g.ordinal()] >= 0) s.append(g.title).append(' ').append(Stage.time(r.at[g.ordinal()])).append(", ");
			int i = race.runs().indexOf(r);
			KiLabor.LOGGER.info("ENDE Gen {} {} Können {} Tode {} steht {} s, längstens {} s: {}", r.generation, r.name + (r.drill == null ? "" : "/" + r.drill) + (r.quit ? " quit" : ""), java.util.Arrays.toString(r.hands), r.deaths, i < 0 ? 0 : idle.getOrDefault(i, 0) / 20, i < 0 ? 0 : longest.getOrDefault(i, 0) / 20, s);
		}
		for (int i = 0; i < race.runs().size(); i++) {
			double[] m = manners.get(i);
			if (m != null) KiLabor.LOGGER.info(String.format("ART %s: %.0f Grad/s, %.1f Zucker/min, %.1f Sprünge umsonst/min", i, m[1] / m[0] * 20, m[2] / m[0] * 1200, m[3] / m[0] * 1200));
			KiLabor.LOGGER.info("ZEIT {}: {}", i, busy.get(i).entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(22).map(e -> e.getKey() + " " + e.getValue() / 20).toList());
		}
		where.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue()[2], a.getValue()[2])).limit(16).forEach(e -> {
			double[] w = e.getValue();
			KiLabor.LOGGER.info(String.format("WO %s %.0f s, %.0f Grad/s, %.0f Zucker, %.0f Sprünge umsonst", e.getKey(), w[0] / 20, w[1] / w[0] * 20, w[2], w[3]));
		});
		race.close();
		if (++rounds < Integer.getInteger("kilabor.rounds", 1)) {
			race = new RunSession(server);
			ticks = 0;
			for (Map<?, ?> m : List.of(spot, since, idle, longest, last, busy, manners, where, from)) m.clear();
			return;
		}
		System.out.flush();
		Runtime.getRuntime().halt(0);
	}

	/** How he moves: degrees his view turns in a second, how often it jerks back, and how often he jumps against something. Per minute. */
	private final Map<Integer, Vec3> from = new HashMap<>();
	private static final boolean LOUD = Boolean.getBoolean("kilabor.log");
	private final Map<String, double[]> where = new HashMap<>();
	private final Map<Integer, double[]> manners = new HashMap<>();

	private void manner(int i) {
		var b = race.body(i);
		double[] m = manners.computeIfAbsent(i, x -> new double[8]);
		if (b == null || race.runs().get(i).at[Stage.DRAGON.ordinal()] >= 0) {
			m[5] = 0;
			return;
		}
		double[] w = where.computeIfAbsent(race.busy(i).replaceAll(".*/", ""), x -> new double[4]);
		w[0]++;
		double d = net.minecraft.util.Mth.wrapDegrees(b.getYHeadRot() - (float) m[4]);
		if (m[5] > 0) {
			m[0]++;
			m[1] += Math.abs(d);
			w[1] += Math.abs(d);
			if (Math.abs(d) > 10 && Math.abs(m[6]) > 0 && Math.signum(d) != Math.signum(m[6]) && m[7] > 0) {
				m[2]++;
				w[2]++;
				if (LOUD) KiLabor.LOGGER.info("ZUCK {} {} {}", race.busy(i), Math.round(d), race.mind(i));
			}
			// A jump that has led nowhere.
			if (!b.onGround() && m[5] == 2 && b.getDeltaMovement().y > 0.1 && !b.isInWater()) from.put(i, b.position());
			else if (b.onGround() && m[5] == 1 && from.containsKey(i)) {
				Vec3 by = b.position().subtract(from.remove(i));
				if (by.y < 0.4 && by.y > -0.4 && by.horizontalDistance() < 1) {
					m[3]++;
					w[3]++;
				}
			}
		}
		if (Math.abs(d) > 10) {
			m[6] = d;
			m[7] = 20;
		} else if (m[7] > 0) m[7]--;
		m[4] = b.getYHeadRot();
		m[5] = b.onGround() ? 2 : 1;
	}

	private final Map<Integer, Map<String, Integer>> busy = new HashMap<>();
	private final Map<Integer, String> last = new HashMap<>();
}
