package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Bank;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Tags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything that happens on the big screen: pictures, sounds and small games for the number keys. */
public final class Screens {
	private Screens() {
	}

	// ------------------------------------------------------------------ which sound

	static final class Listening extends Base {
		/** Sound, name, item for the solution. */
		private static final String[][] NOISES = {
				{"entity.creeper.primed", "Ein Creeper zündet", "mob:creeper"}, {"block.chest.open", "Eine Truhe geht auf", "block:chest"}, {"entity.ender_pearl.throw", "Eine Enderperle fliegt", "item:ender_pearl"},
				{"block.anvil.land", "Ein Amboss landet", "block:anvil"}, {"entity.experience_orb.pickup", "Erfahrung einsammeln", "item:experience_bottle"}, {"block.enchantment_table.use", "Etwas wird verzaubert", "block:enchanting_table"},
				{"entity.ghast.scream", "Ein Ghast schießt", "mob:ghast"}, {"entity.enderman.teleport", "Ein Enderman teleportiert", "mob:enderman"}, {"block.brewing_stand.brew", "Ein Trank ist fertig", "item:brewing_stand"},
				{"item.totem.use", "Ein Totem rettet Leben", "item:totem_of_undying"}, {"entity.zombie_villager.cure", "Ein Zombie wird geheilt", "item:golden_apple"}, {"block.portal.travel", "Reise durchs Portal", "block:obsidian"},
				{"entity.arrow.hit_player", "Ein Pfeil trifft", "item:arrow"}, {"item.shield.block", "Ein Schild blockt", "item:shield"}, {"entity.blaze.shoot", "Eine Lohe schießt", "mob:blaze"},
				{"entity.witch.celebrate", "Eine Hexe feiert", "mob:witch"}, {"entity.panda.sneeze", "Ein Panda niest", "mob:panda"}, {"entity.wolf.shake", "Ein Wolf schüttelt sich", "mob:wolf"},
				{"block.beacon.activate", "Ein Leuchtfeuer startet", "block:beacon"}, {"entity.iron_golem.death", "Ein Eisengolem fällt", "mob:iron_golem"}, {"block.respawn_anchor.charge", "Ein Seelenanker lädt", "block:respawn_anchor"},
				{"entity.villager.no", "Ein Dorfbewohner lehnt ab", "mob:villager"}, {"entity.villager.yes", "Ein Dorfbewohner ist zufrieden", "mob:villager"}, {"block.smithing_table.use", "Schmiedetisch wird benutzt", "block:smithing_table"},
				{"entity.sheep.shear", "Ein Schaf wird geschoren", "mob:sheep"}, {"item.bucket.fill_lava", "Lava in den Eimer", "item:lava_bucket"}, {"block.lava.extinguish", "Lava wird zu Stein", "block:obsidian"},
				{"entity.firework_rocket.launch", "Eine Rakete startet", "item:firework_rocket"}, {"entity.fishing_bobber.splash", "Ein Fisch beißt an", "item:fishing_rod"}, {"block.sculk_shrieker.shriek", "Ein Sculk-Schreier", "block:sculk_shrieker"},
				{"entity.warden.sonic_boom", "Schallwelle des Wärters", "mob:warden"}, {"entity.goat.ram_impact", "Eine Ziege rammt", "mob:goat"}, {"item.elytra.flying", "Fliegen mit Elytren", "item:elytra"},
				{"block.bell.use", "Die Dorfglocke", "block:bell"}, {"entity.parrot.ambient", "Ein Papagei", "mob:parrot"}, {"entity.dolphin.play", "Ein Delfin spielt", "mob:dolphin"},
				{"block.end_portal.spawn", "Das Endportal öffnet sich", "item:ender_eye"}, {"entity.wither.spawn", "Der Wither erscheint", "item:wither_skeleton_skull"}, {"entity.ender_dragon.growl", "Der Enderdrache", "item:dragon_head"},
				{"block.composter.ready", "Kompost ist fertig", "block:composter"}, {"entity.bee.sting", "Eine Biene sticht", "mob:bee"}, {"item.crossbow.loading_end", "Die Armbrust ist geladen", "item:crossbow"}};

		@Override
		public void play() {
			intro("Welcher Sound?", "Ihr hört ein Geräusch. Drückt, was es war.", "note_block", "f_sound");
			for (int i = 0; i < times(2); i++) {
				if (i == 1) sequence();
				else one();
			}
		}

		private String[] noise() {
			String id = bank().oldest(Arrays.stream(NOISES).map(n -> "s_" + n[0]).toList(), show.random);
			return Arrays.stream(NOISES).filter(n -> id.equals("s_" + n[0])).findFirst().orElseThrow();
		}

		private void one() {
			String[] noise = noise();
			List<String> answers = new ArrayList<>(List.of(noise[1]));
			while (answers.size() < 4) {
				String other = show.pick(List.of(NOISES))[1];
				if (!answers.contains(other)) answers.add(other);
			}
			Mixed m = mix(answers, List.of(), 1);
			boolean brief = level() == 3;
			show.then(30, () -> dark(1));
			for (int k = 0; k < 2; k++) show.then(k == 0 ? 60 : 30, () -> play(noise[0], brief ? 1.5 : 1));
			ask(() -> show.card("listen", "text", brief ? "Etwas schneller abgespielt. Was war das?" : "Was war das?", "answers", m.labels(), "points", 60, "bars", 1),
					() -> {
						play(noise[0], brief ? 1.5 : 1);
						return choice(players(), m);
					}, time(12), 60, "", noise[2], () -> play(noise[0], 1));
		}

		/** Three sounds in a row, and which came first, second and third. */
		private void sequence() {
			List<String[]> three = new ArrayList<>();
			while (three.size() < 3) {
				String[] n = noise();
				if (!three.contains(n)) three.add(n);
			}
			Bank.Question q = new Bank.Question("heard", "Geräusche", 2, "order", "Drei Geräusche: Welches kam zuerst, welches danach, welches zuletzt?", three.stream().map(n -> n[1]).toList(), 1, "", List.of(), "");
			show.then(30, () -> dark(3));
			for (String[] n : three) show.then(48, () -> play(n[0], 1));
			Quizzes.order(this, q, 16, 70);
		}

		private void dark(int bars) {
			show.light("dark", 0.1);
			show.music("silence");
			show.card("listen", "text", bars == 1 ? "Pssst." : "Merkt euch die Reihenfolge der drei Geräusche", "bars", bars);
			show.cam("screen");
		}

		private void play(String sound, double pitch) {
			for (ServerPlayer p : show.watchers()) Props.sound(show.level, p.position(), sound, 1, pitch);
			show.show("heard", show.now());
		}
	}

	// ------------------------------------------------------------------ zoom out

	/** One picture, extremely close at first. The sooner the answer, the more it is worth. */
	static final class Zoom extends Base {
		private static final String BLOCKS = "crafting_table_front bookshelf tnt_side pumpkin_side melon_side hay_block_side cactus_side diamond_ore iron_ore gold_ore emerald_ore lapis_ore redstone_ore coal_ore copper_ore nether_quartz_ore obsidian glowstone sea_lantern "
				+ "prismarine sponge netherrack soul_sand end_stone purpur_block bricks mossy_cobblestone furnace_front observer_front piston_top jukebox_side note_block bee_nest_front honeycomb_block shroomlight ancient_debris_side respawn_anchor_side0 loom_front smithing_table_front barrel_top "
				+ "cartography_table_top fletching_table_front beehive_front lodestone_top target_top oak_log_top birch_log spawner sculk_shrieker_top amethyst_block magma_block gilded_blackstone crying_obsidian";
		private static final String ITEMS = "diamond_pickaxe golden_apple ender_pearl blaze_rod totem_of_undying trident elytra saddle compass_00 clock_00 fishing_rod shears cake cookie sweet_berries melon_slice nautilus_shell heart_of_the_sea spyglass ghast_tear magma_cream "
				+ "music_disc_cat rabbit_foot turtle_scute amethyst_shard echo_shard recovery_compass_00 goat_horn name_tag lead bundle mace shield_base";
		private boolean open;
		private int began;
		private final Map<Candidate, Integer> when = new HashMap<>();

		@Override
		public void play() {
			intro("Zoom Out", "Was ist auf dem Bild? Je früher ihr es wisst, desto mehr Punkte. Nur ein Versuch!", "spyglass", "f_zoom");
			for (int i = 0; i < times(2); i++) one(i % 2 == 0);
		}

		private static String item(String texture) {
			String id = texture.replaceAll("_(front|side0|side|top|00|base)$", "");
			return id.equals("shield") ? "shield" : id;
		}

		private void one(boolean blocks) {
			List<String> all = Arrays.stream((blocks ? BLOCKS : ITEMS).split(" ")).filter(t -> !Facts.id(Facts.item(item(t))).equals("air")).toList();
			String texture = bank().oldest(all.stream().map(t -> "z_" + t).toList(), show.random).substring(2);
			List<String> answers = new ArrayList<>(List.of(item(texture)));
			while (answers.size() < 6) {
				String other = item(show.pick(all));
				if (!answers.contains(other)) answers.add(other);
			}
			Mixed m = mix(answers.stream().map(Base::name).toList(), List.of(), 1);
			double x = 0.3 + show.random.nextDouble() * 0.4, y = 0.3 + show.random.nextDouble() * 0.4;
			int ticks = time(17);
			show.then(1, () -> {
				show.card("zoom", "texture", (blocks ? "block/" : "item/") + texture, "x", x, "y", y, "answers", m.labels(), "ticks", ticks, "points", 100);
				open(show.card());
				when.clear();
			});
			show.question(() -> {
				open = true;
				began = show.now();
				show.show("start", began);
				Ask ask = choice(players(), m);
				ask.once = true;
				return ask;
			}, ticks);
			hush(16);
			show.then(show.pace(80), () -> {
				open = false;
				solve(m.truth());
				int right = 0;
				for (Candidate c : show.ask().who) {
					boolean good = show.ask().right(c);
					mark(c, good, show.ask().given.containsKey(c));
					if (!good) continue;
					right++;
					double t = (when.getOrDefault(c, show.now()) - began) / (double) ticks;
					show.score(c, Math.clamp((int) Math.round((100 - 75 * t) / 5) * 5, 25, 100));
				}
				react(right, show.ask().who.size(), show.ask().given.size());
			});
			recap(0);
			show.pause(0);
		}

		@Override
		public void answered(Candidate c, Ask ask) {
			if (open) when.putIfAbsent(c, show.now());
		}
	}

	// ------------------------------------------------------------------ games

	public static final List<String> GAMES = List.of("pixel", "shuffle", "count", "reaction", "difference", "inventory", "sequence", "bar", "shadow", "puzzle", "recipes", "minefield", "streak", "race", "stopwatch", "cards", "crowds", "colors");
	private static final List<String> THINGS = List.of("diamond", "emerald", "gold_ingot", "iron_ingot", "golden_apple", "apple", "ender_pearl", "slime_ball", "cookie", "bread", "bone", "feather", "redstone", "lapis_lazuli", "blaze_rod",
			"egg", "carrot", "cake", "clock", "compass", "saddle", "bucket", "poppy", "totem_of_undying", "ghast_tear", "honey_bottle", "arrow", "book", "string", "snowball");

	/** One game out of eighteen. */
	static final class Game extends Base {
		private final String game;
		/** Own numbers of every candidate, for the games everybody plays at their own speed. */
		private final Map<Candidate, int[]> own = new LinkedHashMap<>();
		private boolean running;
		private int began, end;
		private Input input;
		private java.util.function.BiConsumer<Candidate, int[]> bot;

		private interface Input {
			/** @return the answers this candidate can choose from right now, or null for a single key */
			List<String> keys(Candidate c, int[] state);
		}

		Game(String detail, Show show) {
			this.game = GAMES.contains(detail) ? detail : show.bank.oldest(GAMES.stream().map(g -> "x_" + g).toList(), show.random).substring(2);
		}

		private void title(String title, String rule, String icon) {
			intro(title, rule, icon, "f_schirm");
		}

		@Override
		public void play() {
			switch (game) {
				case "pixel" -> pixel();
				case "shuffle" -> shuffle();
				case "count" -> count();
				case "reaction" -> reaction();
				case "difference" -> difference();
				case "inventory" -> inventory();
				case "sequence" -> sequence();
				case "bar" -> bar();
				case "shadow" -> shadow();
				case "puzzle" -> puzzle();
				case "recipes" -> recipes();
				case "minefield" -> minefield();
				case "streak" -> streak();
				case "race" -> race();
				case "stopwatch" -> stopwatch();
				case "cards" -> cards();
				case "crowds" -> crowds();
				default -> colors();
			}
		}

		private void watch(Object... card) {
			show.card("game", card);
			show.show("game", game);
			show.cam("screen", "low", true);
			show.light("violet", 0.55);
			show.cue(Sounds.QZ_WHOOSH);
		}

		private void result(int points, int seconds, Runnable solve) {
			hush(16);
			show.then(show.pace(seconds * 20), () -> {
				solve.run();
				judge(show.ask(), points);
			});
			recap(null, 0, 60);
			show.pause(0);
		}

		// ---- remember a pattern

		private void pixel() {
			title("Pixel Memory", "Merkt euch die leuchtenden Felder. Danach drückt ihr genau diese Felder.", "painting");
			for (int i = 0; i < 3; i++) {
				int bits = 0, wanted = 3 + i;
				while (Integer.bitCount(bits) < wanted) bits |= 1 << show.random.nextInt(9);
				int pattern = bits, round = i;
				show.then(20, () -> watch("text", "Durchgang " + (round + 1)));
				show.then(Math.max(26, 50 - 8 * i), () -> show.show("bits", pattern));
				show.question(() -> {
					show.show("bits", 0, "hide", true);
					return new Ask(Ask.Kind.MULTI, players()).options(numbers(9), List.of()).truth(pattern);
				}, time(9 + i));
				hush(10);
				show.then(show.pace(60), () -> {
					show.show("truth", pattern, "solved", show.now());
					int good = 0;
					for (Candidate c : show.ask().who) {
						int off = show.ask().given.containsKey(c) ? Integer.bitCount(show.ask().value(c) ^ pattern) : 9;
						mark(c, off == 0, off < 9);
						if (off == 0) good++;
						int points = off == 0 ? 35 : off == 1 ? 15 : 0;
						if (points > 0) show.score(c, points);
					}
					react(good, show.ask().who.size(), show.ask().given.size());
				});
				recap(null, 0, 60);
			}
		}

		private static List<String> numbers(int count) {
			List<String> list = new ArrayList<>();
			for (int i = 1; i <= count; i++) list.add(Integer.toString(i));
			return list;
		}

		// ---- under which chest

		private void shuffle() {
			title("Hütchenspiel", "Unter einer Truhe liegt etwas. Drückt am Ende die Truhe, unter der es liegt.", "chest");
			for (int i = 0; i < 2; i++) {
				int boxes = 4 + i, start = show.random.nextInt(boxes), moves = 7 + 4 * i, each = 13 - 3 * i;
				List<int[]> swaps = new ArrayList<>();
				int at = start;
				for (int k = 0; k < moves; k++) {
					int a = show.random.nextInt(boxes), b;
					do b = show.random.nextInt(boxes); while (b == a);
					swaps.add(new int[] {a, b});
					at = at == a ? b : at == b ? a : at;
				}
				int truth = at;
				String thing = show.pick(THINGS);
				show.then(50, () -> watch("boxes", boxes, "item", thing, "start", start));
				show.then(moves * each + 12, () -> {
					show.show("swaps", swaps, "each", each, "swapAt", show.now());
					show.music("fast");
				});
				show.question(() -> new Ask(Ask.Kind.CHOICE, players()).options(numbers(boxes), List.of()).truth(truth), time(8));
				result(50, 3, () -> solve(truth));
			}
		}

		// ---- count them

		private void count() {
			title("Zähl mit", "Gleich fliegen viele Sachen vorbei. Zählt nur die eine Sorte, die wir nennen.", "golden_apple");
			String wanted = show.pick(THINGS);
			int seed = show.random.nextInt(10000), number = 9 + show.random.nextInt(12), all = 46;
			List<String> flying = new ArrayList<>(Collections.nCopies(number, wanted));
			List<String> rest = new ArrayList<>(THINGS);
			rest.remove(wanted);
			while (flying.size() < all) flying.add(show.pick(rest));
			Collections.shuffle(flying, show.random);
			show.then(60, () -> watch("text", "Zählt nur das: " + name(wanted), "item", wanted));
			show.then(20 * 11, () -> {
				show.show("flying", flying, "seed", seed, "flyAt", show.now(), "flyTicks", 200);
				show.music("fast");
			});
			show.question(() -> {
				Ask ask = new Ask(Ask.Kind.NUMBER, players()).range(0, 50, 10, 0, "").truth(number);
				ask.spread = 0.15;
				return ask;
			}, time(10));
			hush(14);
			show.then(show.pace(80), () -> {
				show.light("gold", 1);
				show.show("truth", number, "solved", show.now(), "tips", picks(show.ask()));
				numbersJudge(number);
			});
			recap(0);
			show.pause(0);
		}

		private void numbersJudge(int truth) {
			int good = 0;
			for (Candidate c : show.ask().who) {
				int off = show.ask().given.containsKey(c) ? Math.abs(show.ask().value(c) - truth) : 99;
				mark(c, off == 0, off < 99);
				if (off == 0) good++;
				int points = off == 0 ? 80 : off == 1 ? 50 : off == 2 ? 25 : 0;
				if (points > 0) show.score(c, points);
			}
			react(good, show.ask().who.size(), show.ask().given.size());
		}

		// ---- one key, right moment

		/** Ticks this player's key press was on its way. Nobody is judged by less than two ticks anyway. */
		private int delay(Candidate c) {
			ServerPlayer p = show.player(c);
			return p == null ? 0 : Math.clamp(p.connection.latency() / 100, 0, 4);
		}

		private void reaction() {
			title("Reaktion", "Bei Grün drücken. Wer zu früh drückt, geht leer aus.", "redstone_lamp");
			for (int i = 0; i < 3; i++) {
				int wait = 40 + show.random.nextInt(90);
				boolean trick = i == 2;
				show.then(wait, () -> {
					watch("lamp", trick ? "blue" : "red");
					single(show.now() + wait);
					bot = (c, s) -> {
						if (s[0] == 0 && show.now() == began + 7 + (int) (show.random.nextInt(4) + (1 - c.skill) * 8)) press(c, s);
					};
				});
				show.until(50, () -> own.values().stream().allMatch(s -> s[0] != 0), () -> {
					show.show("lamp", "green", "lampAt", show.now());
					began = show.now();
					show.cue(Sounds.QZ_PLING, 1, 1.4F);
				}, null);
				show.then(show.pace(56), () -> {
					running = false;
					rank(new int[] {40, 25, 15, 10}, 2, "ms", 50);
				});
			}
		}

		/** Everybody has one press. State 0 is when, or -1 for too early. */
		private void single(int from) {
			own.clear();
			for (Candidate c : players()) own.put(c, new int[1]);
			began = from;
			running = true;
			input = null;
			show.dirty();
		}

		private void press(Candidate c, int[] s) {
			if (s[0] != 0) return;
			int late = show.now() - delay(c) - began;
			s[0] = game.equals("reaction") && late < 2 ? -1 : Math.max(1, show.now() - delay(c));
			show.effect("answered", "seat", c.seat);
			show.dirty();
		}

		/** Points by place. Whoever is within a few ticks of the one before shares the place. */
		private void rank(int[] prizes, int same, String unit, int factor) {
			List<Map.Entry<Candidate, int[]>> order = own.entrySet().stream().filter(e -> e.getValue()[0] > 0).sorted(java.util.Comparator.comparingInt(e -> value(e.getValue()))).toList();
			List<int[]> rows = new ArrayList<>();
			int place = 0, before = -100;
			for (int i = 0; i < order.size(); i++) {
				int v = value(order.get(i).getValue());
				if (v - before > same) place = i;
				before = v;
				rows.add(new int[] {order.get(i).getKey().seat, v * factor});
				if (place < prizes.length) show.score(order.get(i).getKey(), prizes[place]);
				if (place == 0) order.get(i).getKey().count("fast", 1);
			}
			own.forEach((c, s) -> {
				if (s[0] <= 0) rows.add(new int[] {c.seat, s[0] < 0 ? -1 : -2});
			});
			show.show("rows", rows, "unit", unit, "solved", show.now());
			show.cue(order.isEmpty() ? Sounds.QZ_WRONG : Sounds.QZ_RIGHT);
			show.crowd(order.isEmpty() ? "laugh" : "clap", 0.7);
		}

		private int value(int[] s) {
			return game.equals("reaction") ? s[0] - began : game.equals("stopwatch") ? Math.abs(s[0] - began - 200) : s[1];
		}

		private void bar() {
			title("Stopp!", "Ein Strich läuft hin und her. Drückt, wenn er im grünen Bereich ist.", "lever");
			for (int i = 0; i < 3; i++) {
				int period = 70 - 18 * i, middle = 25 + show.random.nextInt(50);
				show.then(30, () -> watch("period", period, "middle", middle, "text", "Bereit?"));
				show.until(20 * 8, () -> own.values().stream().allMatch(s -> s[0] != 0), () -> {
					single(show.now());
					show.show("barAt", show.now(), "text", null);
					bot = (c, s) -> {
						if (s[0] == 0 && show.now() > began + 50 && Math.abs(position(show.now() - began, period) - middle) < 4 + (1 - c.skill) * 12 && show.random.nextInt(4) == 0) press(c, s);
					};
				}, null);
				show.then(show.pace(64), () -> {
					running = false;
					List<int[]> rows = new ArrayList<>();
					int good = 0;
					for (var e : own.entrySet()) {
						int[] s = e.getValue();
						if (s[0] == 0) continue;
						int at = position(s[0] - began, period), off = Math.abs(at - middle);
						rows.add(new int[] {e.getKey().seat, at});
						int points = off <= 2 ? 40 : off <= 6 ? 30 : off <= 14 ? 15 : 0;
						if (points > 0) {
							show.score(e.getKey(), points);
							good++;
						}
					}
					show.show("rows", rows, "solved", show.now());
					react(good, own.size(), rows.size());
				});
			}
		}

		/** Where the marker is, 0 to 100, there and back again. The client uses the same line. */
		static int position(int age, int period) {
			double t = (age % (2.0 * period)) / period;
			double p = t < 1 ? t : 2 - t;
			return (int) Math.round(p * p * (3 - 2 * p) * 100);
		}

		private void stopwatch() {
			title("Zeitgefühl", "Drückt genau zehn Sekunden nach dem Start. Die Uhr geht vorher aus, also zählt im Kopf.", "clock");
			show.then(40, () -> watch("text", "Zehn Sekunden. Genau."));
			show.until(20 * 17, () -> own.values().stream().allMatch(s -> s[0] != 0), () -> {
				single(show.now());
				show.show("clockAt", show.now(), "text", null);
				show.music("silence");
				bot = (c, s) -> {
					if (s[0] == 0 && show.now() > began + 200 + show.random.nextGaussian() * 30 && show.random.nextInt(6) == 0) press(c, s);
				};
			}, null);
			show.then(show.pace(100), () -> {
				running = false;
				List<int[]> rows = new ArrayList<>();
				own.forEach((c, s) -> {
					if (s[0] > 0) rows.add(new int[] {c.seat, (s[0] - began) * 5});
				});
				rank(new int[] {80, 55, 35, 20}, 1, "s", 1);
				show.show("rows", rows);
			});
		}

		// ---- spot it

		private void difference() {
			title("Finde den Unterschied", "Zwei fast gleiche Bilder. Drückt alle Felder, die anders sind.", "spyglass");
			for (int i = 0; i < 2; i++) {
				List<String> left = new ArrayList<>(), right;
				for (int k = 0; k < 9; k++) left.add(show.pick(THINGS));
				right = new ArrayList<>(left);
				int bits = 0, wanted = 2 + i;
				while (Integer.bitCount(bits) < wanted) {
					int k = show.random.nextInt(9);
					if ((bits >> k & 1) == 1) continue;
					String other;
					do other = show.pick(THINGS); while (other.equals(left.get(k)));
					right.set(k, other);
					bits |= 1 << k;
				}
				int truth = bits;
				show.then(20, () -> watch("left", left, "right", right, "text", "Findet " + wanted + " Unterschiede"));
				show.question(() -> new Ask(Ask.Kind.MULTI, players()).options(numbers(9), List.of()).truth(truth), time(14));
				result(50, 3, () -> show.show("truth", truth, "solved", show.now()));
			}
		}

		private void inventory() {
			title("Inventur", "Ihr seht fünf Sekunden lang eine Truhe. Danach fragen wir, was drin war.", "bundle");
			for (int i = 0; i < 2; i++) {
				List<String> slots = new ArrayList<>();
				int[] counts = new int[27];
				List<String> kinds = new ArrayList<>(THINGS);
				Collections.shuffle(kinds, show.random);
				kinds = kinds.subList(0, 9);
				for (int k = 0; k < 27; k++) {
					boolean empty = show.random.nextInt(3) == 0;
					slots.add(empty ? "" : show.pick(kinds));
					counts[k] = empty ? 0 : 1 + show.random.nextInt(9);
				}
				List<String> present = slots.stream().filter(s -> !s.isEmpty()).distinct().toList();
				String text;
				List<String> answers = new ArrayList<>();
				List<String> icons = List.of();
				if (i == 0) {
					String asked = show.pick(present);
					int number = (int) slots.stream().filter(asked::equals).count();
					text = "In wie vielen Slots lag das: " + name(asked) + "?";
					answers.add(Integer.toString(number));
					for (int d : new int[] {1, 2, -1, 3}) if (answers.size() < 4 && number + d >= 0) answers.add(Integer.toString(number + d));
				} else {
					text = "Was war nicht dabei?";
					String missing;
					do missing = show.pick(THINGS); while (present.contains(missing));
					answers.add(missing);
					List<String> some = new ArrayList<>(present);
					Collections.shuffle(some, show.random);
					answers.addAll(some.subList(0, 3));
					icons = List.copyOf(answers);
				}
				Mixed m = mix(i == 0 ? answers : answers.stream().map(Base::name).toList(), icons, 1);
				show.then(20 * 5, () -> watch("slots", slots, "counts", counts, "until", show.now() + 100));
				show.question(() -> {
					watch("slots", slots, "counts", counts, "covered", true, "text", text, "answers", m.labels(), "icons", m.icons());
					return choice(players(), m);
				}, time(11));
				result(50, 4, () -> {
					solve(m.truth());
					show.show("covered", false);
				});
			}
		}

		private void shadow() {
			title("Schattenquiz", "Ihr seht nur den Umriss. Drückt, was es ist.", "black_dye");
			List<String> things = List.of("mob:cow", "mob:enderman", "mob:creeper", "mob:ghast", "mob:chicken", "mob:iron_golem", "mob:rabbit", "mob:llama", "mob:spider", "mob:turtle", "mob:fox", "mob:goat", "mob:frog", "mob:camel", "mob:strider", "mob:ravager", "mob:wolf", "mob:bee", "mob:sniffer", "mob:armadillo", "mob:witch", "mob:parrot",
					"item:anvil", "item:lantern", "item:trident", "item:elytra", "item:shears", "item:fishing_rod", "item:bell", "item:brewing_stand", "item:saddle", "item:goat_horn", "item:lead", "item:mace");
			for (int i = 0; i < 3; i++) {
				String right = bank().oldest(things, show.random);
				List<String> answers = new ArrayList<>(List.of(right));
				while (answers.size() < 4) {
					String other = show.pick(things);
					if (!answers.contains(other) && other.substring(0, 3).equals(right.substring(0, 3))) answers.add(other);
				}
				Mixed m = mix(answers.stream().map(t -> t.startsWith("mob:") ? Facts.mob(t.substring(4)) : name(t.substring(5))).toList(), List.of(), 1);
				show.then(6, () -> watch("shape", right, "answers", m.labels()));
				show.question(() -> choice(players(), m), time(8));
				result(35, 3, () -> solve(m.truth()));
			}
		}

		private void puzzle() {
			title("Puzzle", "Ein Bild erscheint Stück für Stück. Welcher Block ist das? Nur ein Versuch, früher gibt mehr Punkte.", "item_frame");
			List<String> pictures = List.of("crafting_table_front", "bookshelf", "pumpkin_side", "furnace_front", "beehive_front", "melon_side", "tnt_side", "jukebox_side", "loom_front", "smoker_front", "diamond_ore", "observer_front", "dispenser_front", "hay_block_side", "barrel_top", "sea_lantern", "target_top", "lodestone_top", "cartography_table_top", "carved_pumpkin");
			for (int i = 0; i < 2; i++) {
				String texture = bank().oldest(pictures.stream().map(p -> "p_" + p).toList(), show.random).substring(2);
				List<String> answers = new ArrayList<>(List.of(Zoom.item(texture)));
				while (answers.size() < 6) {
					String other = Zoom.item(show.pick(pictures));
					if (!answers.contains(other)) answers.add(other);
				}
				Mixed m = mix(answers.stream().map(Base::name).toList(), List.of(), 1);
				int seed = show.random.nextInt(10000);
				int[] openedAt = {0};
				show.then(6, () -> watch("texture", "block/" + texture, "seed", seed, "answers", m.labels()));
				show.question(() -> {
					openedAt[0] = show.now();
					show.show("start", show.now(), "ticks", time(16));
					Ask ask = choice(players(), m);
					ask.once = true;
					return ask;
				}, time(16));
				hush(12);
				show.then(show.pace(70), () -> {
					solve(m.truth());
					int good = 0;
					for (Candidate c : show.ask().who) {
						Ask.Given g = show.ask().given.get(c);
						boolean right = show.ask().right(c);
						mark(c, right, g != null);
						if (!right) continue;
						good++;
						show.score(c, Math.clamp(75 - (g.at() - openedAt[0]) * 60 / time(16) / 5 * 5, 15, 75));
					}
					react(good, show.ask().who.size(), show.ask().given.size());
				});
				recap(null, 0, 70);
				show.pause(0);
			}
		}

		private void recipes() {
			title("Falsches Rezept", "Drei Rezepte. In einem steckt eine falsche Zutat. Drückt dieses Rezept.", "crafting_table");
			List<Facts.Recipe> all = Facts.get().recipes.stream().filter(r -> r.grid().stream().filter(s -> !s.isEmpty()).distinct().count() >= 2).toList();
			for (int i = 0; i < 2; i++) {
				List<Facts.Recipe> three = new ArrayList<>();
				while (three.size() < 3) {
					Facts.Recipe r = show.pick(all);
					if (three.stream().noneMatch(t -> t.result().equals(r.result()))) three.add(r);
				}
				int truth = show.random.nextInt(3);
				List<List<String>> grids = new ArrayList<>(three.stream().map(r -> (List<String>) new ArrayList<>(r.grid())).toList());
				List<String> bad = grids.get(truth);
				List<Integer> full = new ArrayList<>();
				for (int k = 0; k < 9; k++) if (!bad.get(k).isEmpty()) full.add(k);
				String old;
				do {
					Collections.copy(bad, three.get(truth).grid());
					int k = show.pick(full);
					old = bad.get(k);
					bad.set(k, show.pick(show.pick(all).grid().stream().filter(s -> !s.isEmpty()).toList()));
				} while (!Facts.get().craft(bad).isEmpty() || bad.contains(old) && three.get(truth).grid().equals(bad));
				List<String> cells = grids.stream().flatMap(List::stream).toList();
				show.then(6, () -> watch("cells", cells, "results", three.stream().map(Facts.Recipe::result).toList(), "text", "Welches Rezept ist falsch?"));
				show.question(() -> new Ask(Ask.Kind.CHOICE, players()).options(three.stream().map(r -> name(r.result())).toList(), three.stream().map(Facts.Recipe::result).toList()).truth(truth), time(13));
				result(50, 4, () -> {
					solve(truth);
					show.show("fixed", three.get(truth).grid());
				});
			}
		}

		private void cards() {
			title("Merkkarten", "Merkt euch, wo welche Karte liegt. Danach fragen wir nach drei davon.", "filled_map");
			List<String> eight = new ArrayList<>(THINGS);
			Collections.shuffle(eight, show.random);
			List<String> cards = List.copyOf(eight.subList(0, 8));
			show.then(20 * 7, () -> watch("cards", cards, "until", show.now() + 140));
			List<Integer> asked = new ArrayList<>();
			for (int i = 0; i < 3; i++) {
				int k;
				do k = show.random.nextInt(8); while (asked.contains(k));
				asked.add(k);
				int truth = k;
				show.question(() -> {
					watch("cards", cards, "hidden", true, "text", "Wo liegt das: " + name(cards.get(truth)) + "?", "item", cards.get(truth));
					return new Ask(Ask.Kind.CHOICE, players()).options(numbers(8), List.of()).truth(truth);
				}, time(8));
				result(30, 2, () -> solve(truth));
			}
		}

		private void crowds() {
			title("Überblick", "Ganz kurz seht ihr zwei Haufen. Drückt die Seite mit mehr Sachen.", "scaffolding");
			for (int i = 0; i < 4; i++) {
				int few = 11 + show.random.nextInt(10) + 4 * i, more = few + Math.max(2, 6 - i);
				int truth = show.random.nextInt(2), seed = show.random.nextInt(10000);
				String item = show.pick(THINGS);
				show.then(18, () -> watch("text", "Links oder rechts?"));
				show.question(() -> {
					show.show("item", item, "seed", seed, "left", truth == 0 ? more : few, "right", truth == 0 ? few : more, "until", show.now() + 40);
					return new Ask(Ask.Kind.CHOICE, players()).options(List.of("Links", "Rechts"), List.of()).truth(truth);
				}, time(5));
				hush(8);
				show.then(show.pace(40), () -> {
					solve(truth);
					judge(show.ask(), 25);
				});
				recap(null, 0, 40);
			}
		}

		// ---- everybody at their own speed

		private void free(int seconds, String text, int size, Input input, java.util.function.BiConsumer<Candidate, int[]> bot) {
			show.then(40, () -> {
				watch("text", "Achtung ...");
				show.cue(Sounds.QZ_COUNT);
				show.crowd("count", 0.8);
			});
			show.until(seconds * 20, () -> own.values().stream().allMatch(s -> s[1] == 1), () -> {
				own.clear();
				for (Candidate c : players()) own.put(c, new int[size]);
				this.input = input;
				this.bot = bot;
				began = show.now();
				end = began + seconds * 20;
				running = true;
				show.music("fast");
				show.show("text", text, "start", began, "until", end);
				rows();
			}, () -> {
				if (show.now() % 10 == 0) rows();
			});
			show.then(show.pace(70), () -> {
				running = false;
				rows();
				show.light("gold", 1);
				show.cue(Sounds.QZ_GONG);
				show.crowd("cheer", 0.8);
				show.show("solved", show.now());
			});
		}

		/** Seat, progress, finished or not. */
		private void rows() {
			List<int[]> rows = new ArrayList<>();
			own.forEach((c, s) -> rows.add(new int[] {c.seat, s[0], s[1]}));
			show.show("rows", rows);
		}

		private void sound(Candidate c, boolean good, int n) {
			ServerPlayer p = show.player(c);
			if (p != null) show.match.sound(p, good ? Sounds.QZ_PLING : Sounds.QZ_NOPE, 0.8F, good ? 1 + Math.min(0.8F, n * 0.04F) : 1);
		}

		private int[] list = {};

		/** State: length reached, out, position in the row. The row gets longer for everybody at the same time. */
		private void sequence() {
			title("Kettenreaktion", "Merkt euch die Farben und drückt sie in derselben Reihenfolge. Es werden immer mehr.", "red_glazed_terracotta");
			list = new int[12];
			for (int i = 0; i < list.length; i++) list[i] = show.random.nextInt(4);
			for (int n = 3; n <= 7; n += 1) {
				int length = n;
				show.then(20 + length * 14, () -> {
					if (own.isEmpty()) for (Candidate c : players()) own.put(c, new int[3]);
					running = false;
					watch("colors", Arrays.copyOf(list, length), "playAt", show.now() + 12, "each", 14, "text", length + " Farben");
				});
				show.until(20 * 3 + length * 20, () -> own.values().stream().allMatch(s -> s[1] == 1 || s[0] >= length), () -> {
					own.values().forEach(s -> s[2] = 0);
					input = (c, s) -> s[1] == 1 || s[0] >= length ? List.of() : List.of("Rot", "Blau", "Grün", "Gelb");
					bot = (c, s) -> {
						if (s[1] == 0 && s[0] < length && show.now() % 16 == c.seat % 16) picked(c, s, show.random.nextDouble() < 0.86 + c.skill * 0.15 ? list[s[2]] : 3 - list[s[2]]);
					};
					began = show.now();
					running = true;
					show.show("colors", null, "input", length);
					rows();
				}, null);
				show.then(show.pace(24), () -> {
					running = false;
					for (var e : own.entrySet()) {
						int[] s = e.getValue();
						if (s[1] == 0 && s[0] >= length) show.score(e.getKey(), 10 + 5 * (length - 3));
						else s[1] = 1;
					}
					rows();
					show.crowd("clap", 0.4);
				});
			}
		}

		/** Row reached, finished, falls, blocked until. */
		private void minefield() {
			title("Minenfeld", "Merkt euch den sicheren Weg. Danach drückt ihr in jeder Reihe das sichere Feld.", "tnt");
			int[] path = new int[7];
			path[0] = show.random.nextInt(5);
			for (int i = 1; i < 7; i++) path[i] = Math.clamp(path[i - 1] + show.random.nextInt(3) - 1, 0, 4);
			list = path;
			show.then(20 * 4, () -> watch("path", path, "until", show.now() + 80));
			free(28, "Welches Feld in dieser Reihe ist sicher?", 4, (c, s) -> s[1] == 1 ? List.of() : numbers(5), (c, s) -> {
				if (s[1] == 0 && show.now() % 22 == c.seat * 3 % 22) picked(c, s, show.random.nextDouble() < 0.45 + c.skill / 2 ? path[s[0]] : show.random.nextInt(5));
			});
			show.then(1, () -> {
				show.show("path", path);
				byProgress(own, 7, 100);
			});
			show.talk("bravo");
		}

		/** The faster and the further, the more points. */
		private void byProgress(Map<Candidate, int[]> states, int goal, int top) {
			for (var e : states.entrySet()) {
				int points = Math.min(top, e.getValue()[0] * top * 3 / 4 / goal / 5 * 5 + (e.getValue()[1] == 1 ? top / 4 : 0));
				if (points > 0) show.score(e.getKey(), points);
			}
		}

		private List<Facts.Thing> row = List.of();
		private Facts.Scale scale;

		/** Right in a row, finished, best, blocked until, position. */
		private void streak() {
			title("Mehr oder weniger?", "Links und rechts steht je eine Sache. Hat die rechte mehr oder weniger als die linke?", "comparator");
			scale = show.pick(List.of(Facts.get().scales.get("life"), Facts.get().scales.get("height"), Facts.get().scales.get("durability"), Facts.get().scales.get("food")));
			List<Facts.Thing> all = new ArrayList<>();
			for (int k = 0; k < 40; k++) {
				Facts.Thing t = show.pick(scale.things());
				if (all.isEmpty() || Math.abs(all.getLast().value() - t.value()) > Math.max(1, all.getLast().value() / 10)) all.add(t);
			}
			row = all;
			free(35, switch (scale.id()) {
				case "life" -> "Hat der rechte Mob mehr oder weniger Herzen?";
				case "height" -> "Ist der rechte Mob größer (mehr) oder kleiner (weniger)?";
				case "food" -> "Füllt das rechte Essen den Hunger mehr oder weniger auf?";
				default -> "Hat das rechte Item mehr oder weniger Haltbarkeit?";
			}, 5, (c, s) -> List.of("Mehr", "Weniger"), (c, s) -> {
				if (show.now() % 40 == c.seat * 7 % 40) picked(c, s, show.random.nextDouble() < c.skill + 0.25 ? truth(s) : 1 - truth(s));
			});
			show.then(1, () -> byProgress(own, 14, 90));
		}

		private int truth(int[] s) {
			return row.get(s[4] + 1).value() > row.get(s[4]).value() ? 0 : 1;
		}

		/** Steps, finished, mistakes, blocked until. */
		private void race() {
			title("Tastenrennen", "Immer die Zahl drücken, die da steht. Wer zuerst im Ziel ist, gewinnt.", "golden_horse_armor");
			list = new int[24];
			for (int i = 0; i < list.length; i++) do list[i] = show.random.nextInt(4); while (i > 0 && list[i] == list[i - 1]);
			free(30, "Los!", 4, (c, s) -> s[1] == 1 ? List.of() : numbers(4), (c, s) -> {
				if (s[1] == 0 && show.random.nextDouble() < 0.05 + 0.05 * c.skill) picked(c, s, list[s[0]]);
			});
			show.then(1, () -> {
				show.show("goal", list.length);
				List<Candidate> order = own.entrySet().stream().sorted(java.util.Comparator.comparingInt(e -> e.getValue()[1] == 1 ? e.getValue()[2] : 100000 - e.getValue()[0])).map(Map.Entry::getKey).toList();
				int[] prizes = {80, 55, 35, 20};
				for (int i = 0; i < order.size(); i++) {
					int points = i < 4 ? prizes[i] : 10;
					if (own.get(order.get(i))[0] > 4) show.score(order.get(i), points);
				}
			});
		}

		/** Colour names in the wrong colour. */
		private void colors() {
			title("Farbsalat", "Drückt die Farbe der Schrift, nicht das Wort!", "magenta_dye");
			list = new int[80];
			for (int i = 0; i < list.length; i++) {
				int word = show.random.nextInt(4), ink;
				do ink = show.random.nextInt(4); while (ink == word || i > 0 && ink == list[i - 1] % 4);
				list[i] = word * 4 + ink;
			}
			free(25, "Welche Farbe hat die Schrift?", 4, (c, s) -> List.of("Rot", "Blau", "Grün", "Gelb"), (c, s) -> {
				if (show.now() % 24 == c.seat * 5 % 24) picked(c, s, show.random.nextDouble() < 0.75 ? list[s[0]] % 4 : show.random.nextInt(4));
			});
			show.then(1, () -> {
				for (var e : own.entrySet()) {
					int points = Math.min(100, e.getValue()[0] * 6 / 5 * 5);
					if (points > 0) show.score(e.getKey(), points);
				}
			});
		}

		private void picked(Candidate c, int[] s, int value) {
			if (s.length > 3 && show.now() < s[3]) return;
			switch (game) {
				case "sequence" -> {
					if (s[1] == 1 || list[s[2]] != value) {
						if (s[1] == 0) {
							s[1] = 1;
							sound(c, false, 0);
						}
						break;
					}
					s[2]++;
					sound(c, true, value * 4);
					if (s[2] >= show.card().getIntOr("input", 3)) s[0] = s[2];
				}
				case "minefield" -> {
					boolean good = list[s[0]] == value;
					if (good) s[0]++;
					else {
						s[0] = Math.max(0, s[0] - 1);
						s[2]++;
						s[3] = show.now() + 20;
					}
					if (s[0] >= list.length) s[1] = 1;
					sound(c, good, s[0]);
				}
				case "streak" -> {
					boolean good = truth(s) == value;
					if (good) s[0]++;
					else s[3] = show.now() + 25;
					s[4] = (s[4] + 1) % (row.size() - 1);
					sound(c, good, s[0]);
				}
				case "race" -> {
					boolean good = list[s[0]] == value;
					if (good) s[0]++;
					else s[3] = show.now() + 14;
					if (s[0] >= list.length) {
						s[1] = 1;
						s[2] = show.now() - began;
					}
					sound(c, good, s[0]);
				}
				default -> {
					boolean good = list[s[0]] % 4 == value;
					if (good) s[0]++;
					else s[3] = show.now() + 20;
					sound(c, good, s[0]);
				}
			}
			show.dirty();
		}

		@Override
		public boolean action(Candidate c, String what, String target, int value) {
			int[] s = own.get(c);
			if (!running || s == null) return false;
			if (input == null) {
				if (what.equals("buzz") || what.equals("pick")) press(c, s);
				return true;
			}
			if (what.equals("pick") && value >= 0 && value < input.keys(c, s).size()) picked(c, s, value);
			return true;
		}

		@Override
		public void tick() {
			if (!running || bot == null) return;
			for (var e : own.entrySet()) if (e.getKey().bot()) bot.accept(e.getKey(), e.getValue());
		}

		@Override
		public void write(CompoundTag tag, Candidate viewer, ServerPlayer player) {
			int[] s = viewer == null ? null : own.get(viewer);
			if (!running || s == null) return;
			if (input == null) {
				tag.put("ask", Tags.of("kind", "BUZZ", "mine", s[0] == 0, "at", began, "until", 0));
				return;
			}
			List<String> keys = input.keys(viewer, s);
			CompoundTag ask = Tags.of("kind", "CHOICE", "mine", !keys.isEmpty(), "at", began, "until", end, "labels", keys, "icons", List.of(), "quick", true, "blocked", s.length > 3 ? s[3] : 0, "own", s.clone());
			switch (game) {
				case "streak" -> Tags.put(Tags.put(ask, "pair", List.of(row.get(s[4]).icon(), row.get(s[4] + 1).icon())), "names", List.of(row.get(s[4]).name(), row.get(s[4] + 1).name(), scale.shown(row.get(s[4]).value())));
				case "race" -> ask.putInt("next", s[0] < list.length ? list[s[0]] : -1);
				case "colors" -> ask.putInt("next", list[s[0]]);
				default -> {
				}
			}
			tag.put("ask", ask);
		}

		@Override
		public String label(Candidate c) {
			int[] s = own.get(c);
			if (s == null) return "";
			if (input == null) return s[0] == 0 ? "" : s[0] < 0 ? "zu früh" : "gedrückt";
			return Integer.toString(s[0]);
		}

		@Override
		public boolean skippable() {
			return !running;
		}
	}
}
