package dev.lockout.events;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Who looks how good, from 0 to 10. All of it is made up. Knows nothing of the game, so that it can be tested alone. */
public final class MogStats {
	/** In the order in which they are revealed. */
	public static final List<String> CATEGORIES = List.of("tilt", "cheekbones", "jawline", "eyes", "symmetry", "proportions", "aura");
	public static final int COUNT = CATEGORIES.size();
	/** Best score there is, in tenths like all scores here. */
	public static final int BEST = 100;

	/** Looks of every creature, in the order of the categories. */
	private static final Map<String, double[]> LOOKS = new HashMap<>();

	static {
		looks("""
				allay 7.2 5.4 4.2 7.8 8 6.2 7.6
				armadillo 4.6 5.2 4.4 5 6.6 4.8 5.4
				axolotl 6.4 5 4.2 7.4 8.2 5.6 8.2
				bat 6.8 5.2 4.4 5.6 6.4 4.4 5.8
				bee 5.4 5.2 4.2 7.4 7.6 5.2 7
				blaze 6.6 5.8 6.2 7.4 7.2 5.6 8
				bogged 5.4 7.6 6.6 4.2 4.6 5.8 5.8
				breeze 7.2 6 5.8 7.4 7 5.6 7.8
				camel 6.6 7 7.4 7.8 6.4 6.2 7.2
				camel_husk 5.6 7.4 7.2 5 5.2 5.8 6
				cat 8.8 7.6 6 9 8 7.4 8.6
				cave_spider 6.4 5.4 4.8 7 6.4 4.6 6
				chicken 4.6 4.2 3.8 5.4 7 4.6 5.4
				cod 3.6 4.2 4.4 3.8 5.2 4.6 4
				copper_golem 5.6 6.4 7.4 6.2 7.6 6.2 7
				cow 4.8 6 7 6.4 6.8 6.2 5.8
				creaking 6.8 7.4 6.6 7.6 4.6 6.6 8
				creeper 3.4 6.4 5.8 5.2 8 4.8 8.2
				dolphin 6.8 6.2 7.2 6.8 7.6 7.4 7.8
				donkey 4.8 6.6 7.4 5.8 6.4 5.6 5
				drowned 4.8 6 6.2 5.6 5.4 5.8 5.8
				elder_guardian 5.4 6.6 7 8 7.6 5.4 8.6
				enderman 8.6 8.4 7.4 8.8 7.8 8 9.2
				endermite 4.4 4 3.6 4.6 5.4 3.8 4.6
				ender_dragon 9.4 9.2 9.6 9.2 8.8 8.6 10
				evoker 6.4 6.8 5.8 6.6 6.2 6 7.8
				fox 8.4 7.8 6.2 8.2 7.8 7.2 8.4
				frog 4.2 4.4 6.6 5.8 7.2 4.6 6.8
				frostbite 6.4 7.2 6.6 6.4 5.6 6.2 7
				ghast 3.8 5 5.2 4.2 6.4 4.8 7
				giant 5 6.8 7.8 5.6 6 5.4 8
				glow_squid 5.4 4.6 4 6.6 7 5 7.8
				goat 6 7 7.4 5.2 6 6.2 7.6
				guardian 5 6.2 6.4 7.4 7.4 5 6.8
				happy_ghast 6 5.6 5.2 7.4 7.6 5.6 8.4
				hoglin 4.6 6.8 8.4 4.6 5.8 5.4 7
				horse 7 8.8 8.6 7.6 7.2 8 8
				husk 5.4 6.8 6.8 5.2 5.6 6 6
				illusioner 7.2 7 6.2 7.2 6.6 6.6 8.4
				iron_golem 5.4 7.6 9.6 6.2 7.4 8 8.8
				llama 6.8 7.2 5.8 7.4 6.4 6 7.6
				magma_cube 5.8 4.8 5.6 7 7.4 4.4 6.8
				mooshroom 5 6.2 7 6.4 6.4 6.2 6.8
				mule 5 6.8 7.6 5.8 6.4 6 5.2
				nautilus 5 5.2 5.4 6 7 5.2 6.8
				ocelot 8.4 7.4 6 8.4 7.6 7.2 7.6
				panda 4.8 6.4 6.6 6.6 7.8 5.8 8.2
				parched 5.6 7.8 6.8 4.6 5 5.8 6
				parrot 6 5 4.8 7 7.4 5.8 7.8
				phantom 6.8 6 5.6 7.4 6.4 5.4 7
				pig 4.2 5 5.2 5.4 7.4 5 5.8
				piglin 5.6 6.4 7.6 5.8 6 5.8 7
				piglin_brute 6.2 7 8.6 6.2 6 6.8 8.2
				pillager 6 6.8 6.4 5.6 6 6.2 6.6
				polar_bear 5.6 7 8 6 7.2 7.4 8.2
				pufferfish 3 3.4 3.2 5.6 7.8 3 6.6
				rabbit 6 5 4 7.2 7 5.4 6.4
				ravager 4.8 7.4 9.2 5.2 6.6 6.8 8.6
				salmon 4 4.6 5.4 4 5.4 5.2 4.6
				sheep 4.6 5 5.2 6 7 5.4 5.8
				shulker 5 4.6 6.6 5.6 8.6 4.6 6.2
				silverfish 4.2 4.2 3.8 4.6 5.4 3.6 4.4
				skeleton 5.2 8.4 7.4 4.4 6.4 6.2 6.4
				skeleton_horse 6 9.2 8.2 4.8 6.2 6.6 8.2
				slime 4 4 4.2 6.2 8 4.2 5.8
				sniffer 4.4 5 7.6 6 6.6 5.2 7.4
				snow_golem 4.6 4.8 5 4.8 7 4.8 6.8
				spider 6.2 5.6 5.2 7.4 6.8 5 6.6
				squid 4.4 4.2 3.8 5.2 7 4.8 4.8
				stray 6 8 7.2 5.2 5.8 6.2 6.8
				strider 3.6 4.6 6.2 4.8 7 4 6.6
				sulfur_cube 4.6 4.4 5 6 7.8 4.4 7
				tadpole 4.8 3.8 3.2 5.6 7 4 5.2
				trader_llama 7 7.2 5.8 7.4 6.4 6 7.8
				tropical_fish 5.4 5 4.6 5.6 6.4 5.8 6.8
				turtle 5 5.4 6.6 6.8 7.2 5 7.2
				vex 7.4 6.2 5.4 7.2 6.8 5 7.4
				villager 4 4.6 4.4 5.4 6.6 4.2 4.8
				vindicator 6 7 7.2 5.4 6 6.6 7.6
				wandering_trader 4.8 5 4.6 6 6.4 4.8 6.4
				warden 5.2 8.2 9.4 5.8 7.8 8.4 9.8
				witch 5.4 6.4 5.6 5 4.4 4.8 6.8
				wither 7.8 9 8.4 7.8 8.2 7.4 9.6
				wither_skeleton 7 9 8.2 6.6 7 7.4 8.6
				wolf 7.8 7.4 7.6 8 7.6 7.4 8
				zoglin 4.8 7.2 8.4 4.4 4.6 5.2 7
				zombie 5 6 6.2 4.8 5.4 5.6 5.4
				zombie_horse 5.4 8.4 8 4.8 5 6.4 7
				zombie_nautilus 4.8 5.4 5.6 5 5.4 5 6.4
				zombie_villager 4 5 4.8 4.8 5 4.4 5
				zombified_piglin 5.4 7.2 7.4 4.6 4.4 5.6 6.4""");
	}

	private MogStats() {
	}

	private static void looks(String table) {
		for (String line : table.split("\n")) {
			String[] parts = line.strip().split(" ");
			double[] values = new double[COUNT];
			for (int i = 0; i < COUNT; i++) values[i] = Double.parseDouble(parts[i + 1]);
			LOOKS.put(parts[0], values);
		}
	}

	public static boolean known(String kind) {
		return LOOKS.containsKey(kind);
	}

	/** @param kind path of the type; creatures of other mods get looks of their own, always the same ones */
	public static double[] mob(String kind) {
		double[] known = LOOKS.get(kind);
		return known != null ? known.clone() : made(kind.hashCode() * 31L + 7, 5, 2.6);
	}

	/** Everybody is born with a face, and it stays the same in every round. */
	public static double[] player(UUID id) {
		return made(id.getMostSignificantBits() ^ id.getLeastSignificantBits(), 5.6, 2);
	}

	private static double[] made(long seed, double from, double wide) {
		java.util.Random random = new java.util.Random(seed);
		double[] values = new double[COUNT];
		for (int i = 0; i < COUNT; i++) values[i] = from + wide * random.nextDouble();
		return values;
	}

	/** The form of the day. @return scores in tenths */
	public static int[] roll(double[] looks, RandomGenerator random) {
		double form = random.nextGaussian() * 0.45;
		int[] scores = new int[COUNT];
		for (int i = 0; i < COUNT; i++) scores[i] = Math.clamp(Math.round((looks[i] + form + random.nextGaussian() * 1.1) * 10), 3, BEST);
		return scores;
	}

	public static int sum(int[] scores) {
		int sum = 0;
		for (int s : scores) sum += s;
		return sum;
	}

	/** Mean of all categories in tenths. */
	public static int total(int[] scores) {
		return Math.round(sum(scores) / (float) COUNT);
	}

	/** No draws: a hair decides, and the totals on the screen differ as well. */
	public static void settle(int[] a, int[] b, RandomGenerator random) {
		while (total(a) == total(b)) {
			int[] lucky = random.nextBoolean() ? a : b, other = lucky == a ? b : a;
			int i = random.nextInt(COUNT);
			if (lucky[i] < BEST) lucky[i]++;
			else if (other[i] > 0) other[i]--;
		}
	}
}
