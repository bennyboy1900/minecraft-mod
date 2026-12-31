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
import java.util.Map;

/**
 * Speedrun generations without a window, as fast as the computer can: gradlew runSprint -Plabor=folder.
 * The world folder needs a datapack with the dimensions of the lanes, see docs in the README.
 */
public final class Sprint implements ModInitializer {
	private RunSession race;
	private long clock;
	private int ticks = -100;
	private final Map<Integer, Vec3> spot = new HashMap<>();
	private final Map<Integer, Integer> since = new HashMap<>(), idle = new HashMap<>(), longest = new HashMap<>();

	@Override
	public void onInitialize() {
		if (System.getProperty("kilabor.sprint") == null) return;
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((e, by) -> {
			if ((e instanceof net.minecraft.world.entity.monster.Blaze || e instanceof net.minecraft.world.entity.monster.Enderman) && by.getEntity() != null) KiLabor.LOGGER.info("BEUTE tot durch {}", by.getEntity().getName().getString());
		});
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((e, by, base, taken, blocked) -> {
			if (race == null || !race.started()) return;
			for (int i = 0; i < race.runs().size(); i++) if (race.views().get(i).name().equals(e.getName().getString())) {
				String how = by.getMsgId() + (by.getEntity() == null ? "" : " " + by.getEntity().getType().toShortString());
				pain.merge(how + (e instanceof net.minecraft.world.entity.LivingEntity l && l.isUsingItem() ? " [nutzt]" : "") + " @ " + race.busy(i), (double) taken, Double::sum);
				pain.merge("= " + how, (double) taken, Double::sum);
			}
		});
	}

	private void tick(MinecraftServer server) {
		if (++ticks < 0) return;
		if (race == null) {
			int crowd = Integer.getInteger("kilabor.crowd", 0);
			race = new RunSession(server, crowd > 0 ? new RunSession.Free(crowd, true, 3, School.minutes()) : null);
			server.tickRateManager().requestGameToSprint(100_000_000);
		}
		race.tick();
		if (!race.started()) {
			ticks = 0;
			clock = System.currentTimeMillis();
			return;
		}
		for (int i = 0; i < race.runs().size(); i++) busy.computeIfAbsent(i, x -> new HashMap<>()).merge(race.busy(i), 1, Integer::sum);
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
		if (ticks % 2400 == 0 || race.over) KiLabor.LOGGER.info("{} Ticks je Sekunde, {} ms Denken je Bot und Tick", ticks * 1000L / (System.currentTimeMillis() - clock), race.cost / 1e6 / ticks / race.runs().size());
		if (!race.over) return;
		for (Run r : race.runs()) {
			StringBuilder s = new StringBuilder();
			for (Stage g : Stage.values()) if (r.at[g.ordinal()] >= 0) s.append(g.title).append(' ').append(Stage.time(r.at[g.ordinal()])).append(", ");
			int i = race.runs().indexOf(r);
			KiLabor.LOGGER.info("ZEIT {}: {}", r.name, busy.get(i).entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(22).map(e -> e.getKey() + " " + e.getValue() / 20).toList());
			KiLabor.LOGGER.info("ENDE Gen {} {} Können {} Tode {} steht {} s, längstens {} s: {}", r.generation, r.name, r.genes.skill, r.deaths, idle.getOrDefault(i, 0) / 20, longest.getOrDefault(i, 0) / 20, s);
		}
		KiLabor.LOGGER.info("SCHADEN {}", pain.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(40).map(e -> e.getKey() + " " + e.getValue().intValue()).toList());
		race.close();
		System.out.flush();
		Runtime.getRuntime().halt(0);
	}

	private final Map<String, Double> pain = new HashMap<>();
	private final Map<Integer, Map<String, Integer>> busy = new HashMap<>();
	private final Map<Integer, String> last = new HashMap<>();
}
