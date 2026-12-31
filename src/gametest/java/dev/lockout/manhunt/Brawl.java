package dev.lockout.manhunt;

import dev.lockout.core.GameState;
import dev.lockout.game.Match;
import dev.lockout.net.ActionPayload;
import dev.lockout.test.Sweep;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Two armies, and somebody who watches. gradlew runEventSweep -Ptrial=battle.txt, BATTLE=bt_map=ant,bt_r_size=10 for
 * the settings, EVENTS=tick:id,... for what happens to them.
 */
public final class Brawl implements ModInitializer {
	private static final int MOST = Integer.getInteger("lockout.trial.ticks", 12000);
	private final String report = System.getProperty("lockout.trial");
	private int ticks, wait, done;
	private boolean ended;
	private long start, cost, longest, brain;

	@Override
	public void onInitialize() {
		if (report == null || !report.contains("battle")) return;
		ServerTickEvents.START_SERVER_TICK.register(s -> start = System.nanoTime());
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		long took = System.nanoTime() - start;
		Match match = Match.of(server);
		if (match == null || done > 0 && ++done < 40) return;
		if (done > 0) {
			server.halt(false);
			return;
		}
		if (ticks == 0 && wait == 0) {
			Sweep.company(server, 1);
			match.settings.set("mode", "battle");
			match.settings.set("tutorial", "off");
			for (String s : Objects.requireNonNullElse(System.getenv("BATTLE"), "").split(",")) if (s.contains("=")) match.settings.set(s.substring(0, s.indexOf('=')), s.substring(s.indexOf('=') + 1));
		}
		if (match.state() == GameState.LOBBY && !ended) {
			if (++wait % 60 == 0 && !match.online().isEmpty()) match.onAction(match.online().getFirst(), new ActionPayload("start", "", 0));
			if (wait > 2000) finish(match, "never started");
			return;
		}
		if (!(match.mode() instanceof War war) || !match.state().isPlaying()) {
			if (++wait % 100 == 0) say("  waiting in " + match.state() + (match.mode() instanceof War w && w.field() != null ? " " + w.field().progress() : ""));
			if (ended || wait > 6000) finish(match, "stopped");
			return;
		}
		if (ticks == 0) {
			server.tickRateManager().requestGameToSprint(1000000);
			say("== " + System.getenv("BATTLE") + " map " + war.field().map + " " + war.field().look() + " plans " + war.tactic(0) + " " + war.tactic(1));
		}
		// CLEVER=0 leaves red as dumb as they used to be, CLEVER=1 blue.
		String clever = System.getenv("CLEVER");
		if (clever != null) war.clever[Integer.parseInt(clever)] = false;
		ticks++;
		cost += took;
		brain += war.cost() * 1000L;
		longest = Math.max(longest, took);
		for (String e : Objects.requireNonNullElse(System.getenv("EVENTS"), "").split(",")) if (e.startsWith(ticks + ":")) war.fate.event(match.online().getFirst(), e.substring(e.indexOf(':') + 1));
		if (ticks % Integer.parseInt(Objects.requireNonNullElse(System.getenv("EVERY"), "400")) == 0) {
			line(war, ticks);
			cost = brain = longest = 0;
		}
		if (war.curtain == 40) {
			line(war, ticks);
			for (Star s : war.stars().stream().sorted(java.util.Comparator.comparingInt((Star s) -> -s.kills())).limit(5).toList()) say("  top " + s.team() + " " + s.role() + " kills " + s.kills() + " hp " + s.health());
			finish(match, "over");
		}
		// GENERALS=1 lets the computer play for both sides.
		if (ticks == 1 && war instanceof Warlord w && System.getenv("GENERALS") != null) for (Camp c : w.camps) { c.names.clear(); c.general = new General(c); };
		if (ticks >= MOST) finish(match, "time");
	}

	private void line(War war, int ticks) {
		int every = Math.max(1, ticks % 400 == 0 ? 400 : ticks % 400);
		StringBuilder b = new StringBuilder(String.format("%6d %5.1f ms (brain %.1f, worst %.0f)", ticks, cost / 1e6 / every, brain / 1e6 / every, longest / 1e6));
		for (int team = 0; team < 2; team++) {
			Map<String, Integer> states = new TreeMap<>();
			Map<String, Integer> gear = new TreeMap<>();
			int alive = 0, kills = 0;
			double hp = 0, worth = 0;
			int fights = 0, looks = 0, tight = 0;
			for (Troop t : war.stars()) {
				if (t.team != team) continue;
				kills += t.kills();
				if (!t.alive()) continue;
				alive++;
				hp += t.health();
				if (war.around(t.pos, 1.3).stream().anyMatch(o -> o != t && o.team == t.team)) tight++;
				worth += t.gear();
				if (t.state().equals("fight") && t.foe != null && t.foe.body != null) {
					fights++;
					if (t.body.getLookAngle().multiply(1, 0, 1).normalize().dot(t.foe.body.position().subtract(t.body.position()).multiply(1, 0, 1).normalize()) > 0.7) looks++;
				}
				states.merge(t.state(), 1, Integer::sum);
				gear.merge(t.worn(net.minecraft.world.entity.EquipmentSlot.MAINHAND).getItem().toString().replace("minecraft:", ""), 1, Integer::sum);
				gear.merge(t.worn(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem().toString().replace("minecraft:", ""), 1, Integer::sum);
			}
			b.append(String.format("\n      %s %s tight %d eyes %d/%d alive %d kills %d hp %.2f gear %.2f %s %s", team == 0 ? "RED " : "BLUE", war.tactic(team), tight, looks, fights, alive, kills, alive == 0 ? 0 : hp / alive, alive == 0 ? 0 : worth / alive, states, gear));
		}
		if (war instanceof Warlord w) {
			for (Camp c : w.camps) {
				b.append("\n      camp " + c.team + " bed " + (int) c.bed + " coins " + c.coins + " earned " + c.earned + " store " + java.util.Arrays.toString(c.store) + " brought " + java.util.Arrays.toString(c.brought) + " sold " + c.sold + " forged " + c.forged + " walls " + c.walled() + " " + c.levels);
				for (int i = 1; i < 4; i++) b.append(" | " + c.squads[i].order.id() + " a" + c.squads[i].armor + " w" + c.squads[i].weapon + " [" + c.bands[i] + "]");
			}
			b.append("\n      shots " + w.camps[0].shots + ":" + w.camps[1].shots + " drowned " + w.drowned + " loaded " + w.posts.loaded() + " kills " + w.camps[0].kills + ":" + w.camps[1].kills + " taken " + w.camps[0].taken + ":" + w.camps[1].taken);
			b.append("\n      flags");
			for (Warlord.Flag f : w.flags) b.append(" " + f.owner + "(" + Math.round(f.pull * 100) + ") " + f.at.toShortString());
		}
		b.append("\n      given " + war.crew.given + " saved " + war.crew.saved);
		say(b.toString());
		String one = System.getenv("ONE");
		if (one != null) for (String o : one.split("/")) {
			Troop t = war.stars().get(Integer.parseInt(o));
			if (t.body != null) say("      #" + o + " " + t.role() + " " + t.state() + " at " + t.body.blockPosition().toShortString() + " hp " + t.body.getHealth() + " " + t.pack.items);
		}
	}

	private void finish(Match match, String how) {
		if (match.mode() instanceof Warlord w && System.getenv("DRAW") != null) say(w.paths.draw(-80, -28, 5, 28));
		if (match.mode() instanceof War war) for (var t : war.said) say("  news " + t);
		say("END " + how + " after " + ticks);
		ended = true;
		done = 1;
		if (match.state().isPlaying()) match.leaveReview();
	}

	private void say(String line) {
		try {
			Files.writeString(Path.of(report), line + "\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Puts whoever watches beside the middle, with one army on the left and one on the right. */
	public static void stand(net.minecraft.server.MinecraftServer server, double far, double high, double at) {
		if (!(dev.lockout.game.Match.of(server).mode() instanceof War w)) return;
		var mid = net.minecraft.world.phys.Vec3.atCenterOf(w.field().mid);
		for (var p : server.getPlayerList().getPlayers()) {
			p.setCamera(p);
			// Over whatever mountain there is in between.
			double y = mid.y + high;
			for (int i = 0; i <= far; i += 4) for (int x = -12; x < 13; x += 6) if (w.field().map.equals("world")) y = Math.max(y, w.field().level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) mid.x + x, (int) mid.z + i) + 7);
			float pitch = (float) Math.toDegrees(Math.atan2(y - mid.y - at, far));
			p.teleportTo(w.field().level, mid.x, y - p.getEyeHeight(), mid.z + far, java.util.Set.of(), 180, pitch, true);
		}
	}

	/** For filming: where everything is in a round of Warlord, and a bed that is nearly gone. */
	public static String war(net.minecraft.server.MinecraftServer server, String what, float value) {
		if (!(Match.of(server).mode() instanceof Warlord w)) return "no war";
		if (what.equals("bed")) w.camps[1].bed = value;
		if (what.equals("coins")) w.camps[0].coins = (int) value;
		StringBuilder b = new StringBuilder("time " + w.time() + " loaded " + w.posts.loaded());
		for (Warlord.Flag f : w.flags) b.append(" flag ").append(f.at.toShortString()).append(" ").append(f.owner);
		for (Camp c : w.camps) b.append(" bed ").append(c.foot.toShortString()).append(" ").append((int) c.bed);
		return b.toString();
	}
}
