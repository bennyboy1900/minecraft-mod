package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Studio;
import dev.lockout.quiz.Tags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** The end: podium, cup, confetti, and a title for everybody. */
public final class Awards extends Base {
	/** x of the steps and their height in blocks: first, second, third. */
	private static final double[][] STEPS = {{0, 3}, {-3, 2}, {3, 1}};
	private final List<Candidate> order = new ArrayList<>();
	private boolean built;

	private record Title(String name, String why, String icon, ToDoubleFunction<Candidate> worth, double least) {
	}

	private static final List<Title> TITLES = List.of(
			new Title("Der wandelnde Minecraft-Wiki", "%d richtige Antworten", "enchanted_book", c -> c.stat("correct"), 5),
			new Title("Große Klappe", "%d Gebote abgegeben", "goat_horn", c -> c.stat("bids"), 3),
			new Title("Arenachampion", "%d Mal in der Arena gewonnen", "netherite_sword", c -> c.stat("arena"), 2),
			new Title("Herr der Schneebälle", "%d Volltreffer", "snowball", c -> c.stat("hits"), 5),
			new Title("Statistisch fragwürdig", "%d Mal völlig danebengeschätzt", "comparator", c -> c.stat("far"), 2),
			new Title("Hellseher", "%d Experimente vorausgesagt", "ender_eye", c -> c.stat("prophet"), 2),
			new Title("Meister der Fehleinschätzung", "%d Gebote nicht gehalten", "barrier", c -> c.stat("bid_lost"), 1),
			new Title("Maßarbeit", "%d Mal fast genau geschätzt", "spyglass", c -> c.stat("close"), 2),
			new Title("Berufszweifler", "%d Mal den Buzzer gedrückt", "bell", c -> c.stat("buzz"), 2),
			new Title("Lauf der Dinge", "%d richtige Antworten am Stück", "blaze_powder", c -> c.stat("streak"), 4),
			new Title("Alles auf eine Karte", "%d Punkte auf einmal riskiert und gewonnen", "gold_block", c -> c.stat("stake"), 80),
			new Title("Pechvogel", "%d Mal in die falsche Kiste gegriffen", "chest", c -> c.stat("unlucky"), 1),
			new Title("Schnellster Finger", "%d Duelle gewonnen", "iron_sword", c -> c.stat("duels"), 1),
			new Title("Rainer Zufalls persönlicher Albtraum", "%d falsche Antworten", "wither_rose", c -> c.stat("wrong"), 6),
			new Title("Bodenprobe", "%d Mal runtergefallen", "feather", c -> c.stat("falls"), 3));

	@Override
	public void play() {
		order.addAll(show.ranking());
		show.then(30, () -> {
			show.music("silence");
			show.light("dark", 0.2);
			show.card("title", "text", "Q U I Z", "sub", "Siegerehrung");
			show.cam("wide");
			show.props.up(1);
			podium(true);
			show.hostAt(-7.5, 2, 0);
			show.hostLook("stage", "talk");
		});
		show.then(show.pace(40), () -> {
			show.music("awards");
			show.light("gold", 0.8);
			show.cam("stage", "tall", 5.0);
			show.crowd("clap", 0.8);
		});
		// From behind: everybody below the podium is thanked by the table later.
		for (int place = Math.min(2, order.size() - 1); place >= 0; place--) {
			int at = place;
			Candidate c = order.get(place);
			if (place == 0) show.then(show.pace(60), () -> {
				show.music("silence");
				show.cue(Sounds.QZ_ROLL);
				show.light("dark", 0.3);
				show.crowd("count", 1);
				show.cam("orbit", "a", Studio.C.add(0, 3, 0), "radius", 11.0, "height", 3.5, "angle", 160.0, "speed", 1.2, "fov", 58.0);
			});
			show.then(show.pace(place == 0 ? 110 : 64), () -> {
				bring(c, at);
				show.card("podium", "place", at + 1, "seat", c.seat, "points", c.points);
				show.light("gold", 1);
				if (at == 0) {
					show.music("awards");
					show.cue(Sounds.QZ_FANFARE);
					show.effect("confetti", "power", 1.0);
					show.crowd("stand", 1);
					show.say("winner");
					fireworks();
				} else {
					show.cue(Sounds.QZ_NAME);
					show.crowd("clap", 0.8);
				}
			});
		}
		show.pause(show.pace(30));
		titles();
		show.then(show.pace(130), () -> {
			show.card("ranking");
			show.cam("screen", "wide", true);
			show.cue(Sounds.QZ_POINTS);
			show.crowd("clap", 1);
		});
		show.then(1, () -> show.cam("host", "far", true));
		show.talk("goodbye");
		show.then(show.pace(90), () -> {
			Vec3 c = Studio.C;
			show.card("title", "text", "Q U I Z", "sub", "Danke fürs Mitspielen");
			show.fly(100, c.add(0, 8, 14), c.add(0, 17, 25), c.add(0, 5, -10), c.add(0, 8, -20), 70);
			show.crowd("cheer", 1);
		});
	}

	/** Barriers the client covers with something nicer. */
	private void podium(boolean up) {
		built = up;
		for (double[] s : STEPS) for (int y = 1; y <= 3; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			BlockPos p = BlockPos.containing(Studio.C.x + s[0] + x, Studio.C.y + y, Studio.C.z + z);
			var state = show.level.getBlockState(p);
			if (up && y <= s[1] && state.isAir()) show.level.setBlock(p, Blocks.BARRIER.defaultBlockState(), 2);
			else if (!up && state.is(Blocks.BARRIER)) show.level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
		}
	}

	private final Map<Candidate, Vec3> places = new HashMap<>();

	private void bring(Candidate c, int place) {
		Vec3 at = Studio.C.add(STEPS[place][0], 1 + STEPS[place][1], 0);
		places.put(c, at);
		ServerPlayer p = show.player(c);
		if (p == null) return;
		p.teleportTo(show.level, at.x, at.y, at.z, java.util.Set.of(), 0, 0, true);
		if (place == 0) p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, Props.stack("totem_of_undying"));
	}

	/** Everybody gets the one that fits best and nobody else has. */
	private void titles() {
		Map<Candidate, Title> chosen = new HashMap<>();
		List<Title> free = new ArrayList<>(TITLES);
		boolean found = true;
		while (found) {
			found = false;
			double best = 1;
			Candidate who = null;
			Title what = null;
			for (Candidate c : show.candidates) {
				if (chosen.containsKey(c)) continue;
				for (Title t : free) {
					double w = t.worth.applyAsDouble(c);
					boolean leader = show.candidates.stream().allMatch(o -> t.worth.applyAsDouble(o) <= w);
					double rank = w / t.least * (leader ? 1.5 : 0.8);
					if (w >= t.least && rank > best) {
						best = rank;
						who = c;
						what = t;
					}
				}
			}
			if (who != null) {
				chosen.put(who, what);
				free.remove(what);
				found = true;
			}
		}
		List<String[]> spare = new ArrayList<>(List.of(new String[] {"Publikumsliebling", "Einfach so. Das Publikum mag dich.", "poppy"}, new String[] {"Stille Reserve", "War die ganze Zeit da. Ehrlich.", "clock"},
				new String[] {"Bestes Sitzfleisch", "Saß am schönsten hinter dem Pult.", "oak_stairs"}, new String[] {"Moralischer Sieger", "Dafür gibt es leider keinen Pokal.", "white_banner"},
				new String[] {"Geheimtipp", "So geheim, dass es keiner gemerkt hat.", "paper"}));
		java.util.Collections.shuffle(spare, show.random);
		int next = 0;
		for (Candidate c : show.candidates) {
			Title t = chosen.get(c);
			String[] other = spare.get(t == null ? next++ % spare.size() : 0);
			String name = t == null ? other[0] : t.name, why = t == null ? other[1] : String.format(t.why, (int) t.worth.applyAsDouble(c)), icon = t == null ? other[2] : t.icon;
			show.then(show.pace(show.candidates.size() > 5 ? 56 : 80), () -> {
				show.card("award", "seat", c.seat, "title", name, "why", why, "icon", icon, "points", c.points);
				show.cam("screen");
				show.cue(Sounds.QZ_NAME);
				show.crowd("clap", 0.6);
			});
		}
	}

	@Override
	public void write(CompoundTag tag, Candidate viewer, ServerPlayer player) {
		List<int[]> list = new ArrayList<>();
		for (int i = 0; i < Math.min(3, order.size()); i++) if (places.containsKey(order.get(i))) list.add(new int[] {order.get(i).seat, i});
		if (built) tag.put("podium", Tags.of("places", list));
	}

	@Override
	public boolean active(Candidate c) {
		return places.containsKey(c);
	}

	@Override
	public GameType gameType(Candidate c) {
		return GameType.ADVENTURE;
	}

	@Override
	public void tick() {
		if (show.now() % 20 != 0) return;
		places.forEach((c, at) -> {
			ServerPlayer p = show.player(c);
			if (p != null && p.position().distanceToSqr(at) > 3) p.teleportTo(show.level, at.x, at.y, at.z, java.util.Set.of(), 0, 0, true);
		});
	}

	@Override
	public void end() {
		podium(false);
		for (Candidate c : places.keySet()) {
			ServerPlayer p = show.player(c);
			if (p == null) continue;
			p.getInventory().clearContent();
			show.seat(p);
		}
		places.clear();
	}

	private void fireworks() {
		for (int i = 0; i < 8; i++) {
			Vec3 at = Studio.round(i * Math.PI / 4, 9, 1.2);
			Props.puff(show.level, ParticleTypes.FIREWORK, at, 60, 0.2, 0.35);
			Props.puff(show.level, ParticleTypes.TOTEM_OF_UNDYING, at.add(0, 3, 0), 30, 0.4, 0.4);
		}
	}
}
