package dev.kilabor.client;

import dev.kilabor.lab.Bot;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Mode;
import dev.kilabor.lab.Skill;
import dev.kilabor.macro.Quest;
import dev.kilabor.mc.ArenaSession;
import dev.kilabor.mc.Live;
import dev.kilabor.sim.Kit;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.function.Consumer;

/** Watching with a single click: one bot at normal speed, and the camera goes with it. */
final class Watch {
	private Watch() {
	}

	/** One bot does what the group is training for. */
	static void goal(LabScreen t) {
		Group g = LabScreen.group();
		if (g.config.quest != Quest.PVP) {
			go(t, p -> Live.wild(List.of(g), Live.modeOf(Mode.SPEEDRUN), 1, p));
			return;
		}
		Bot best = g.best(Skill.DUEL), other = null;
		for (Bot b : g.bots) if (b != best && (other == null || b.kills > other.kills)) other = b;
		var foe = new ArenaSession.Versus(g.index(best), g, g.index(other == null ? best : other), Kit.Preset.ALL);
		arena(t, new ArenaSession.Setup(Mode.PVP, Skill.DUEL, 2, 0, Kit.Preset.ALL, null, null, 1, foe));
	}

	/** One bot, or two if it takes two, with a single exercise. */
	static void skill(LabScreen t, Skill s) {
		Mode m = s == Skill.DUEL ? Mode.PVP : s == Skill.BOSS ? Mode.BOSS : Mode.MOVEMENT;
		arena(t, new ArenaSession.Setup(m, s, m == Mode.PVP ? 2 : 1, Math.clamp(LabScreen.group().levels.level[s.ordinal()] * 0.85F, 0, 1), Kit.Preset.ALL, null, null, 1));
	}

	/** Many bots with a bit of everything. */
	static void camp(LabScreen t) {
		arena(t, new ArenaSession.Setup(null, null, 40, -1, Kit.Preset.ALL, null, null, 1));
	}

	private static void arena(LabScreen t, ArenaSession.Setup s) {
		Group g = LabScreen.group();
		go(t, p -> Live.arena(List.of(g), s, p));
	}

	private static void go(LabScreen t, Consumer<ServerPlayer> what) {
		Follow.stop();
		// Only in the world of the laboratory, so that nobody digs up what the player has built elsewhere.
		String no = Order.lab(p -> {
			Live.speed(20);
			what.accept(p);
			Follow.wanted = true;
		});
		if (no != null) t.say(no, Look.GOLD);
	}
}
