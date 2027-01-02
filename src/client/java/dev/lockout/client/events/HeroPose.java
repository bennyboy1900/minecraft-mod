package dev.lockout.client.events;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * All angles of a body at one moment, and the way to write them down. Degrees as the models of the game use them: a limb hangs
 * down at 0, -90 points it forward and -180 up; the second number turns it outwards when it points forward, the third spreads it.
 * The number after that bends the elbow or the knee. Everything that is not mentioned stays as it was.
 */
final class HeroPose {
	/** Right arm, elbow, left arm, elbow, right leg, knee, left leg, knee, head, chest, whole body, offset in pixels, feet on the ground. */
	static final int RA = 0, RE = 3, LA = 4, LE = 7, RL = 8, RK = 11, LL = 12, LK = 15, HD = 16, TO = 19, RO = 22, OF = 25, PL = 28, SIZE = 29;
	private static final Map<String, int[]> PARTS = Map.of("ra", new int[]{RA, 4}, "la", new int[]{LA, 4}, "rl", new int[]{RL, 4}, "ll", new int[]{LL, 4}, "hd", new int[]{HD, 3}, "to", new int[]{TO, 3},
			"ro", new int[]{RO, 3}, "of", new int[]{OF, 3}, "pl", new int[]{PL, 1});
	/** Turning left into right: these change their sign. */
	private static final int[] FLIPPED = {RA + 1, RA + 2, LA + 1, LA + 2, RL + 1, RL + 2, LL + 1, LL + 2, HD + 1, HD + 2, TO + 1, TO + 2, RO + 1, RO + 2, OF};

	private HeroPose() {
	}

	static float[] parse(String text) {
		float[] p = new float[SIZE];
		java.util.Arrays.fill(p, Float.NaN);
		for (String piece : text.split(";")) {
			String[] words = piece.trim().split("\\s+");
			int[] part = PARTS.get(words[0]);
			if (part == null) continue;
			// A dash gives the limb back to whatever it would do without the clip.
			boolean back = words.length > 1 && words[1].equals("-");
			for (int i = 0; i < part[1]; i++) p[part[0] + i] = back ? Float.NaN : i + 1 < words.length ? Float.parseFloat(words[i + 1]) : 0;
			if (back) p[part[0]] = Float.NEGATIVE_INFINITY;
		}
		return p;
	}

	static float[] full(String text) {
		float[] p = parse(text);
		for (int i = 0; i < SIZE; i++) if (!Float.isFinite(p[i])) p[i] = 0;
		return p;
	}

	static float[] mirror(float[] p) {
		float[] m = p.clone();
		for (int i = 0; i < 4; i++) {
			m[RA + i] = p[LA + i];
			m[LA + i] = p[RA + i];
			m[RL + i] = p[LL + i];
			m[LL + i] = p[RL + i];
		}
		for (int i : FLIPPED) m[i] = -m[i];
		return m;
	}

	static void mix(float[] to, float[] goal, float t) {
		if (t <= 0) return;
		for (int i = 0; i < SIZE; i++) to[i] += (goal[i] - to[i]) * Math.min(1, t);
	}

	/** A movement with a beginning and an end. */
	static final class Clip {
		final float length;
		private final float[] at;
		/** How a key is reached: 0 soft, 1 like a blow, 2 like something that slows down. */
		private final int[] how;
		private final float[][] keys;

		private Clip(float[] at, int[] how, float[][] keys) {
			this.at = at;
			this.how = how;
			this.keys = keys;
			this.length = at[at.length - 1];
		}

		private static Clip read(String text) {
			String[] parts = text.split("\\|");
			float[] at = new float[parts.length], before = null;
			int[] how = new int[parts.length];
			float[][] keys = new float[parts.length][];
			for (int i = 0; i < parts.length; i++) {
				String head = parts[i].substring(0, parts[i].indexOf(':')).trim();
				how[i] = head.endsWith("!") ? 1 : head.endsWith("~") ? 2 : 0;
				at[i] = Float.parseFloat(how[i] == 0 ? head : head.substring(0, head.length() - 1));
				float[] p = parse(parts[i].substring(parts[i].indexOf(':') + 1));
				for (int[] part : PARTS.values()) {
					if (p[part[0]] == Float.NEGATIVE_INFINITY) p[part[0]] = Float.NaN;
					else if (before != null && Float.isNaN(p[part[0]])) System.arraycopy(before, part[0], p, part[0], part[1]);
				}
				keys[i] = before = p;
			}
			return new Clip(at, how, keys);
		}

		private Clip mirrored() {
			float[][] other = new float[keys.length][];
			for (int i = 0; i < keys.length; i++) other[i] = mirror(keys[i]);
			return new Clip(at, how, other);
		}

		/** How fast something moves while it passes a key, so that it does not stop at each of them. */
		private float pass(int i, int k) {
			if (i <= 0 || i >= at.length - 1 || how[i] != 0 || how[i + 1] == 1) return 0;
			float a = keys[i - 1][k], b = keys[i][k], c = keys[i + 1][k];
			if (Float.isNaN(a) || Float.isNaN(b) || Float.isNaN(c) || (b - a) * (c - b) <= 0) return 0;
			float in = (b - a) / (at[i] - at[i - 1]), out = (c - b) / (at[i + 1] - at[i]);
			// Never more than what both sides can take without turning back.
			return 2 * in * out / (in + out);
		}

		/** Writes the moment over a pose that is already there. */
		void apply(float age, float strong, float[] pose) {
			int i = 0;
			while (i < at.length - 1 && age >= at[i + 1]) i++;
			int next = Math.min(i + 1, at.length - 1);
			float long_ = at[next] - at[i], t = next == i ? 1 : Math.clamp((age - at[i]) / long_, 0, 1), u = t * t, w = u * t;
			// Whatever hits something swings on for a moment.
			float since = age - at[i], ring = how[i] == 1 && i > 0 ? 0.13F * (float) Math.exp(-since * 0.5F) * Mth.sin(since * 1.35F) : 0;
			for (int k = 0; k < SIZE; k++) {
				float a = keys[i][k], b = keys[next][k];
				if (Float.isNaN(a) && Float.isNaN(b)) continue;
				a = Float.isNaN(a) ? pose[k] : a;
				b = Float.isNaN(b) ? pose[k] : b;
				float value = switch (how[next]) {
					case 1 -> a + (b - a) * w;
					case 2 -> a + (b - a) * (1 - (1 - t) * (1 - t) * (1 - t));
					default -> next == i ? b : (2 * w - 3 * u + 1) * a + (w - 2 * u + t) * long_ * pass(i, k) + (3 * u - 2 * w) * b + (w - u) * long_ * pass(next, k);
				};
				if (ring != 0 && (k < RO || k > OF && k < PL) && !Float.isNaN(keys[i - 1][k])) value += Math.clamp(keys[i][k] - keys[i - 1][k], -90, 90) * ring;
				pose[k] += (value - pose[k]) * strong;
			}
		}

		/** The blows of this movement: from when to when, and which limb does it (0 right hand, 1 left hand, 2 right foot, 3 left foot). */
		private List<float[]> blows;

		List<float[]> blows() {
			if (blows != null) return blows;
			List<float[]> list = new ArrayList<>();
			for (int i = 1; i < at.length; i++) {
				if (how[i] != 1) continue;
				float[] a = keys[i - 1], b = keys[i];
				float turned = Math.abs(diff(a, b, RO)) + Math.abs(diff(a, b, RO + 1));
				int[] parts = {RA, LA, RL, LL};
				float[] far = new float[4];
				float most = 0;
				for (int n = 0; n < 4; n++) {
					far[n] = Math.abs(diff(a, b, parts[n])) + Math.abs(diff(a, b, parts[n] + 1)) * 0.6F + Math.abs(diff(a, b, parts[n] + 2)) * 0.5F;
					// Only what gets stretched hits anything.
					if (b[parts[n] + 3] > 60) far[n] *= 0.3F;
					most = Math.max(most, far[n]);
				}
				for (int n = 0; n < 4; n++) if (far[n] > 45 && far[n] > most * 0.6F || turned > 120 && n > 1 && b[parts[n] + 3] < 40) list.add(new float[]{at[i - 1], at[i], n});
			}
			return blows = list;
		}

		private static float diff(float[] a, float[] b, int k) {
			return Float.isNaN(a[k]) || Float.isNaN(b[k]) ? 0 : b[k] - a[k];
		}
	}

	private static final Map<String, Clip> CLIPS = new HashMap<>();

	static Clip clip(String name) {
		return CLIPS.get(name);
	}

	/** One line each: name, then the keys. "= name" takes another one, "~ name" its mirror image. */
	private static void clips(String text) {
		List<String[]> later = new ArrayList<>();
		for (String line : text.split("\n")) {
			line = line.trim();
			if (line.isEmpty() || line.startsWith("#")) continue;
			String name = line.substring(0, line.indexOf(' ')), rest = line.substring(name.length()).trim();
			if (rest.startsWith("~") || rest.startsWith("=")) later.add(new String[]{name, rest.substring(0, 1), rest.substring(1).trim()});
			else CLIPS.put(name, Clip.read(rest));
		}
		for (String[] l : later) CLIPS.put(l[0], l[1].equals("~") ? CLIPS.get(l[2]).mirrored() : CLIPS.get(l[2]));
	}

	static {
		clips("""
				# spider: boxing like a dancer
				spider_0 0: to 6 34 0; ra 30 -20 40 110; la -50 20 -10 90; rl 20 8 10 40; ll -45 -5 -8 45; pl 1; of 0 0 -1 | 2!: to 16 -46 0; ra -92 -10 6 4; la 10 10 -20 120; rl 35 10 8 20; ll -50 -5 -8 62; of 0 0 5 | 4: | 9: to 8 0 0; ra -40 0 14 80; la -30 0 -10 90; of 0 0 0
				spider_1 0: to 8 -40 0; la 20 20 -40 110; ra -40 -20 10 100; rl -40 5 8 50; ll 24 -8 -10 35; pl 1 | 2!: to 14 50 4; la -96 -34 -10 14; ra 14 -10 24 115; of 1 0 5 | 4: | 9: to 8 0 0; la -40 0 -14 80; ra -30 0 10 90; of 0 0 0
				spider_2 0: rl -70 0 6 110; ll 4 0 -4 12; to -8 10 0; ra -20 10 40 60; la -30 -10 -40 60; pl 1 | 2!: rl -104 0 4 4; to -26 18 0; ll 14 0 -6 6; of 0 0 6; ra 20 0 50 40; la -40 0 -56 40 | 4.5: | 9: rl -20 0 4 40; to 6 0 0; of 0 0 0
				spider_3 0: ro 0 0 0; rl -30 0 6 80; ll 20 0 -4 30; ra -50 0 30 70; la -50 0 -30 70 | 2.4!: ro 0 200 0; rl -84 0 34 6; ll 26 0 -6 30; to 10 0 14 | 5: ro 0 330 0; rl -40 0 20 50 | 9~: ro 0 360 0; to 6 0 0
				spider_4 0: ra -150 0 20 40; la -150 0 -20 40; to -14 0 0 | 3!: ra 20 0 16 10; la 20 0 -16 10; to 34 0 0; rl -40 0 6 80; ll 20 0 -6 60 | 9: to 8 0 0
				spider_5 0: ro 0 0 0; rl -150 0 6 20; ll -20 0 -6 60; ra -120 0 40 20; la -120 0 -40 20 | 4!: ro 180 0 0; rl -120 0 6 0 | 7: ro 330 0 0; rl -20 0 6 30 | 12~: ro 360 0 0; ra -20 0 30 40; la -20 0 -30 40
				spider_dive 0: ro -10 0 0; pl 0; rl -100 0 6 110; ll -100 0 -6 110; to 30 0 0; ra -140 0 20 30; la -140 0 -20 30 | 2!: ro -44 0 0; rl -92 0 7 2; ll -86 0 -7 6; to 4 0 0; ra -30 0 70 20; la -30 0 -70 20; hd 36 | 5: | 12: ro -200 0 0; rl -60 0 14 90; ll -30 0 -12 70; ra -70 0 40 40; la -70 0 -40 40; hd 0
				spider_shoot 0: ra -40 10 10 100; to 0 24 0 | 1.6!: ra -92 -4 0 0; to 10 -34 0; la 30 0 -26 60; rl 22 6 8 22; ll -34 -6 -8 40 | 5: ra -88 -4 2 6 | 10: ra -30 0 12 60; la -; to 6 0 0
				spider_zip 0: ra -100 0 4 10; la -100 0 -4 10; to 20 0 0; pl 0 | 3!: ro 62 0 0; hd -50; ra 40 0 14 20; la 40 0 -14 20; rl 26 0 6 40; ll 46 0 -6 60 | 9: ro 40 0 0; rl -60 0 10 110; ll -50 0 -10 100; ra -30 0 40 40; la -30 0 -40 40 | 16: ro 0 0 0; hd -; rl -; ll -
				spider_yank 0: ra -94 0 0 0; la -80 -30 -4 30; to 10 -20 0 | 3!: ra 20 -20 34 118; la 0 20 -30 110; to -20 40 0; rl -30 0 10 50; ll 26 0 -8 30; pl 1 | 6: | 12: to 6 0 0; ra -20 0 14 60; la -20 0 -14 60
				spider_flip 0: ro 0 0 0; rl -110 0 8 120; ll -110 0 -8 120; ra -60 0 20 90; la -60 0 -20 90; to 26 0 0; pl 0 | 4: ro -190 0 0 | 8: ro -330 0 0 | 10~: ro -360 0 0; rl -30 0 16 40; ll 10 0 -14 30; ra -120 0 50 20; la -120 0 -50 20; to -10 0 0 | 14: ra -60 0 40 30; la -60 0 -40 30
				spider_swing_r 0: ra -60 0 10 80; to 0 20 0 | 2!: ra -160 -6 4 0; to -6 -30 6 | 12: ra -172 0 4 4
				spider_swing_l ~ spider_swing_r
				spider_back 0: ro 0 0 0; pl 0; rl -60 0 6 90; ll -60 0 -6 90; ra -150 0 20 20; la -150 0 -20 20 | 4: ro -110 0 0; to -30 0 0; rl -20 0 10 40; ll 20 0 -10 60 | 9: ro -270 0 0; rl -100 0 6 110; ll -100 0 -6 110; to 20 0 0 | 13~: ro -360 0 0; to 10 0 0; rl -60 20 18 80; ll 6 -20 -18 60; pl 1 | 18: to 14 0 0
				spider_twist 0: ro 0 0 0; pl 0; to -10 20 0; ra -150 0 30 20; la -60 0 -40 30; rl -20 0 8 30; ll 20 0 -8 40 | 3: ro -40 100 0; ra -30 -50 20 90; la -30 50 -20 90; rl -40 0 4 70; ll -20 0 -4 60 | 9: ro -40 460 0 | 13~: ro 0 720 0; ra -120 30 60 20; la -90 -30 -70 20; rl -70 20 24 80; ll 10 -10 -14 40; to 6 0 0 | 17:
				spider_star 0: ro 0 0 0; pl 0; rl -100 0 8 110; ll -100 0 -8 110; ra -60 0 20 100; la -60 0 -20 100; to 30 0 0 | 4: ro -110 0 0; ra -110 60 80 0; la -110 -60 -80 0; rl -20 0 44 4; ll -20 0 -44 4; to -18 0 0; hd -14 | 9: ro -170 0 0 | 14~: ro -360 0 0; rl -80 20 20 100; ll -50 -20 -20 80; ra -80 30 50 40; la -80 -30 -50 40; to 14 0 0; hd 0 | 17:
				spider_roll 0: ro 0 0 0; pl 0; of 0 0 0; to 40 0 0; ra -110 -10 10 30; la -110 10 -10 30; rl -90 0 8 90; ll -50 0 -8 70 | 3: ro 110 0 0; of 0 -5 0; to 56 0 0; ra -70 0 10 110; la -70 0 -10 110; rl -120 0 8 130; ll -120 0 -8 130; hd 40 | 6: ro 260 0 0; of 0 -5 0 | 9~: ro 360 0 0; of 0 0 0; to 40 0 0; rl -90 0 10 90; ll 10 0 -8 60; ra -40 0 20 60; la 20 0 -20 60; hd 0; pl 1 | 12: to 24 0 0
				spider_ulti 0: ra -40 -30 10 110; la -40 30 -10 110; rl -90 0 14 110; ll -90 0 -14 110; to 30 0 0; pl 0 | 8!: ra -100 60 40 0; la -100 -60 -40 0; rl 6 0 34 10; ll 6 0 -34 10; to -24 0 0; hd -20 | 20: ra -120 70 60 10; la -80 -70 -60 10 | 34: ra -80 80 60 10; la -120 -70 -60 10 | 48: ra -110 60 50 0; la -110 -60 -50 0 | 54!: ra -30 -50 10 120; la -30 50 -10 120; to 40 0 0; rl -80 0 10 110; ll -60 0 -10 100; ro 0 180 0 | 66: ro 0 360 0; to 10 0 0; hd -
				spider_finish 0: ro 180 0 0; ra 120 0 14 60; la 120 0 -14 60; rl -60 40 50 100; ll -60 -40 -50 100; hd 20; pl 0 | 30: ro 180 0 0 | 38!: ro 180 -60 0; ra -20 -40 20 90 | 46!: ro 180 20 0; ra -96 -10 0 0; to 10 -40 0 | 84: | 120: ro 180 0 0; to 0 0 0
				# iron: a machine that aims
				iron_shot_r 0: ra -84 -6 4 26; to 0 10 0; la 20 0 -24 60; rl 14 6 8 18; ll -26 -6 -8 34 | 1!: ra -78 -4 6 46; to -8 24 0; of 0 0 -1 | 3~: ra -90 -4 2 4; to 4 -14 0; of 0 0 0 | 8: ra -86 -4 2 10; to 0 -6 0
				iron_shot_l ~ iron_shot_r
				iron_both 0: ra -60 -10 8 96; la -60 10 -8 96; to -10 0 0; rl -14 0 8 30; ll 8 0 -8 24 | 2!: ra -90 -7 0 2; la -90 7 0 2; to 14 0 0; rl 24 0 8 18; ll -34 0 -8 42; of 0 0 2 | 3.4~: ra -104 -4 8 40; la -104 4 -8 40; to -16 0 0; of 0 0 -2 | 7: ra -92 -6 4 16; la -92 6 -4 16; to 2 0 0; of 0 0 0 | 12: ra -40 0 10 24; la -40 0 -10 24
				iron_lock 0: rl 14 6 8 18; ll -26 -6 -8 34; ra -30 0 10 60; la -30 0 -10 60 | 4: ra -70 30 10 60; la -20 0 -16 50; to 4 -10 0; hd 4 | 16: ra -84 14 6 40
				iron_missiles 0: ra 20 0 40 50; la 20 0 -40 50; to 20 0 0; rl -26 0 12 40; ll -26 0 -12 40; pl 1 | 3!: ra 26 0 62 30; la 26 0 -62 30; to -16 0 0; hd 6 | 6: to 6 0 0 | 9!: to -14 0 0 | 12: to 6 0 0 | 15!: to -12 0 0 | 22: ra 6 0 20 20; la 6 0 -20 20; to 0 0 0
				iron_roll_r 0: ro 0 0 20; ra 20 0 20 20; la -40 0 -60 20; rl 10 0 8 30; ll 20 0 -8 50; pl 0 | 5: ro 0 0 190 | 9~: ro 0 0 360 | 12: ro 0 0 360
				iron_roll_l ~ iron_roll_r
				iron_thrust 0: ro 20 0 0; pl 0; ra 30 0 20 10; la 30 0 -20 10 | 2!: ro 76 0 0; hd -66; ra 24 0 14 0; la 24 0 -14 0; rl 10 0 3 6; ll 14 0 -3 10 | 9: | 12: ro 10 0 0; hd -
				iron_guard 0: ra -60 -30 6 100; la -60 30 -6 100; to 22 0 0; rl -44 0 12 60; ll 14 0 -12 40; pl 1; hd 6 | 4!: ra -88 -44 0 96; la -80 44 0 100 | 36: | 40: ra -20 0 10 30; la -20 0 -10 30; to 0 0 0
				iron_charge 0: ra 10 0 30 40; la 10 0 -30 40; to 20 0 0; hd 20; pl 0; rl -30 0 8 60; ll -20 0 -8 50 | 14: ra 36 0 70 30; la 36 0 -70 30; to -26 0 0; hd -14; rl 14 0 10 30; ll 24 0 -10 40 | 24: ra 40 0 76 20; la 40 0 -76 20
				iron_beam 0: ra 40 0 76 20; la 40 0 -76 20; to -20 0 0; pl 0; rl 14 0 10 30; ll 24 0 -10 40 | 3!: to -30 0 0; ra 60 0 60 10; la 60 0 -60 10; of 0 0 -3; rl -20 0 12 50; ll -6 0 -12 40 | 50: to -26 0 0 | 102: to -28 0 0
				iron_lift 0: ra -80 0 10 20; to 0 0 0; pl 0 | 10: ra -170 0 6 4; hd -50; la 20 0 -26 20; rl 6 0 6 16; ll 16 0 -6 30 | 82: ra -176 0 6 0
				fist_land 0: ro 24 0 0; ra -20 0 30 90; la -160 0 -30 10; pl 0; rl -40 0 10 90; ll 20 0 -10 70 | 4!: ro 0 0 0; pl 1; to 66 -30 0; ra -46 0 -4 6; la 50 0 -60 10; rl -112 14 14 100; ll 18 -10 -14 98; hd 20 | 34: to 64 -30 0
				fist_land_hold 0: pl 1; to 66 -30 0; ra -46 0 -4 6; la 50 0 -60 10; rl -112 14 14 100; ll 18 -10 -14 98; hd 20 | 8: hd -30 | 24: to 0 0 0; rl 0 0 5 0; ll 0 0 -5 0; ra 0 0 10 10; la 0 0 -10 10; hd 0
				# hulk: heavy, everything goes through the whole body
				hulk_0 0: to 14 40 0; ra 40 0 60 70; la -30 0 -30 50; rl 24 6 12 30; ll -36 -4 -10 40; pl 1 | 3: to 4 62 0; ra 50 0 90 60 | 5!: to 34 -56 0; ra -84 -30 10 20; la 40 0 -50 60; of 0 0 6 | 8: ra -70 -60 10 30; to 36 -70 0 | 13: to 18 0 0; ra -10 0 28 40; of 0 0 0
				hulk_1 0: to 14 -40 0; la 40 0 -60 70; ra -30 0 30 50; rl -36 4 10 40; ll 24 -6 -12 30; pl 1 | 3: to 4 -60 0; la -100 -60 -40 60 | 5!: to 30 60 0; la -84 40 -10 14; ra 40 0 50 60; of 0 0 6 | 8: la -70 66 -10 24; to 32 72 0 | 13: to 18 0 0; la -10 0 -28 40; of 0 0 0
				hulk_2 0: to -10 0 0; ra -150 0 20 70; la -150 0 -20 70; rl -10 0 12 20; ll -10 0 -12 20; pl 1 | 3: to -30 0 0; ra -196 0 16 60; la -196 0 -16 60; hd -20 | 5!: to 66 0 0; ra -50 -10 4 6; la -50 10 -4 6; rl -60 0 16 70; ll 10 0 -16 60; hd 10 | 9: | 13: to 20 0 0; ra 0 0 28 36; la 0 0 -28 36; hd 0
				hulk_3 0: ra -60 0 30 40; to 20 30 0; pl 1 | 4!: ra -92 -10 6 10; to 26 -40 0; la 20 0 -40 60; rl 20 0 12 30; ll -40 0 -12 50; of 0 0 5 | 13: ra -120 0 20 20; to 0 -10 0; of 0 0 0
				hulk_dive 0: ro 0 0 0; pl 0; to -14 0 0; ra -150 0 30 60; la -150 0 -30 60; rl -60 0 14 90; ll -30 0 -14 80; hd -10 | 5: to -34 0 0; ra -200 0 14 50; la -200 0 -14 50; rl -20 0 16 100; ll -10 0 -16 110; ro -14 0 0 | 8!: ro 52 0 0; to 26 0 0; ra -150 0 6 4; la -150 0 -6 4; rl 24 0 10 50; ll 34 0 -10 70; hd -50 | 60:
				hulk_slam 0: ro 0 0 0; pl 1; to 78 0 0; ra -62 -8 6 0; la -62 8 -6 0; rl -112 10 22 116; ll -84 -10 -22 112; hd 0 | 6: to 74 0 0; hd -20 | 12: to 40 0 0; hd -30; ra -20 0 24 30; la -20 0 -24 30; rl -60 0 16 70; ll -44 0 -16 64 | 18: to 22 0 0; hd 0; rl -20 12 12 30; ll -10 -12 -12 24
				hulk_hold 0: ra -104 0 8 12; to -4 -6 0; la 10 0 -40 50; rl -10 0 12 16; ll -10 0 -12 16; pl 1 | 20: ra -108 2 8 8; to -8 -10 0; hd -4 | 60:
				hulk_throw 0: ra -190 0 20 60; la -190 0 -20 60; to -30 20 0; rl 16 0 12 30; ll -40 0 -10 30; pl 1 | 3!: ra -60 -10 10 8; la -60 10 -10 8; to 50 -20 0; of 0 0 5 | 7: ra -20 -20 10 20; la -20 20 -10 20 | 14: to 18 0 0; ra -5 0 28 36; la -5 0 -28 36; of 0 0 0
				hulk_lift 0: to 70 0 0; ra -50 0 10 10; la -50 0 -10 10; rl -70 0 18 90; ll -70 0 -18 90; pl 1; hd -20 | 8: ra -56 0 20 0; la -56 0 -20 0 | 16: to 0 0 0; ra -166 0 26 30; la -166 0 -26 30; rl -20 0 14 26; ll -20 0 -14 26; hd -10 | 70: ra -170 0 24 26; la -170 0 -24 26 | 130:
				hulk_crouch 0: pl 1 | 5: to 56 0 0; ra 40 0 40 20; la 40 0 -40 20; rl -96 0 20 110; ll -96 0 -20 110; hd -44 | 32: to 64 0 0; ra 54 0 46 10; la 54 0 -46 10; rl -112 0 24 122; ll -112 0 -24 122 | 200:
				hulk_leap 0: ro 30 0 0; to -10 0 0; ra 40 0 30 10; la 40 0 -30 10; rl 26 0 8 10; ll 36 0 -8 20; pl 0; hd -30 | 10: ro 24 0 0; ra -150 0 40 40; la -30 0 -50 60; rl -40 0 12 80; ll 20 0 -10 50 | 300:
				hulk_clap 0: ra -90 80 20 10; la -90 -80 -20 10; to -20 0 0; rl 14 0 14 20; ll -30 0 -14 30; pl 1 | 3: ra -90 96 20 10; la -90 -96 -20 10; to -28 0 0 | 5!: ra -90 -8 4 6; la -90 8 -4 6; to 26 0 0; of 0 0 4 | 9: | 16: ra -20 0 28 40; la -20 0 -28 40; to 16 0 0; of 0 0 0
				hulk_fall 0: ro 40 0 0; ra -190 0 20 40; la -190 0 -20 40; rl 10 0 10 60; ll 30 0 -10 80; pl 0 | 22: ro 60 0 0
				hulk_finish 0: to 10 0 0; ra -20 0 28 40; la -20 0 -28 40; pl 1 | 9: to 40 -20 0; ra -70 0 10 10; la 20 0 -40 60; rl -30 0 14 50; ll -20 0 -14 40 | 24: ra -200 0 20 20; to -24 30 0 | 31: ra -204 0 20 20; to -28 34 0 | 36!: ra -10 -50 20 10; to 60 -30 0; rl -60 0 14 80; ll 14 0 -14 60 | 45: to 58 -28 0 | 56: ra -200 0 60 20; to -24 40 0 | 62: ra -204 0 60 20; to -28 42 0 | 68!: ra -10 30 30 10; to 60 30 0 | 77: to 58 28 0 | 90: to -24 50 0; ra -150 0 60 60; la -60 0 -30 20 | 94: to -28 54 0 | 98!: to 30 -50 0; ra -100 -20 10 6; rl -40 0 14 50; ll 20 0 -14 20 | 114: to 10 -30 0; ra -70 -20 14 10 | 130: to -14 0 0; ra -60 0 80 100; la -60 0 -80 100; hd -20; rl -6 0 16 14; ll -6 0 -16 14 | 190:
				land_big 0: pl 1; to 60 0 0; ra -20 0 20 6; la -60 0 -20 6; rl -110 8 20 114; ll -60 -8 -20 100; hd 0 | 10: to 58 0 0; hd -30 | 16: to 30 0 0; rl -40 0 14 50; ll -30 0 -14 50; ra 0 0 24 30; la 0 0 -24 30
				# flash: over before one has seen it
				flash_kick_r 0: rl -40 0 6 100; to -10 20 0; ra 30 0 30 80; la -30 0 -30 80 | 1.6!: rl -96 0 6 2; to -20 -20 0; ll 20 0 -4 20 | 4: | 7: rl - ; ll -; to 20 0 0
				flash_kick_l ~ flash_kick_r
				flash_rush 0: to 40 40 0; ra 60 0 16 110; la -70 0 -10 80; rl -70 0 6 70; ll 40 0 -6 30; pl 1; hd -20 | 3!: to 22 -58 0; ra -94 -14 2 0; la 50 0 -24 100; rl 34 0 8 14; ll -64 0 -8 60; of 0 0 6 | 6: | 13: to 14 0 0; ra -; la -; rl -; ll -; hd 0; of 0 0 0
				flash_bolt 0: ra -120 40 30 90; la -60 0 -20 80; to -10 40 0; pl 1 | 4: ra -190 30 40 70; to -20 60 0; rl 20 0 8 20; ll -30 0 -8 30 | 6!: ra -92 -6 4 0; to 24 -46 0; la 40 0 -30 60; of 0 0 4 | 10: | 16: ra -; la -; to 10 0 0; of 0 0 0
				flash_carry 0: ra -84 -10 4 40; la -84 10 -4 40; to 10 0 0 | 200:
				flash_phase 0: to 20 0 0; ra 20 0 10 60; la -20 0 -10 60 | 400:
				flash_vortex 0: ro 0 0 0; ra -90 80 40 0; la -90 -80 -40 0; pl 1; to 6 0 0 | 4: ro 0 360 0 | 8: ro 0 1080 0 | 16: ro 0 2160 0 | 22~: ro 0 2520 0; ra -30 0 20 50; la -30 0 -20 50
				flash_start 0: to 60 0 0; ra -40 0 6 4; la -40 0 -6 4; rl -110 0 8 100; ll -20 0 -8 70; hd -30; pl 1 | 11: to 50 0 0; rl -90 0 8 80; ll 10 0 -8 30; hd -40 | 16!: to 30 0 0; ra 50 0 10 90; la -70 0 -10 90
				flash_finish 0: ro 0 0 0; pl 1; to 20 0 0; ra -90 0 6 60; la 30 0 -10 90 | 4!: ra 40 0 10 100; la -90 0 -6 4 | 8!: ra -90 0 6 4; la 40 0 -10 100 | 12!: ra 40 0 10 100; la -90 0 -6 4 | 19: ro 0 180 0; to 0 0 0; ra 0 0 10 10; la 0 0 -10 10 | 32: ra -20 -80 40 110; la 0 0 -10 10; hd 0 -40 0 | 92:
				# batman: short and exact
				bat_throw_r 0: ra -70 -50 -10 110; to 6 -34 0; la 20 0 -20 60 | 2: ra -84 -80 -20 100; to 8 -50 0 | 3.4!: ra -90 40 10 4; to 10 40 0 | 6: ra -80 60 10 10 | 10: ra -20 0 14 40; to 4 0 0; la -
				bat_throw_l ~ bat_throw_r
				bat_melee_0 0: ra -70 -60 20 130; la -60 30 -10 100; to 4 36 0; rl 14 8 10 26; ll -30 -4 -8 40; pl 1 | 2!: ra -84 40 50 128; to 14 -44 0; la -40 30 -14 110; rl 28 8 10 20; ll -44 -4 -8 54; of 0 0 4 | 4.5: | 11: ra -50 -14 6 80; la -50 14 -6 90; to 6 0 0; of 0 0 0
				bat_melee_1 0: la -50 30 -10 120; ra -60 -20 10 110; to 6 -40 0; pl 1 | 2!: la -94 -10 -2 2; ra -50 -30 14 120; to 16 46 0; rl -44 4 8 54; ll 28 -8 -10 20; of 0 0 5 | 4.5: | 11: ra -50 -14 6 80; la -50 14 -6 90; to 6 0 0; of 0 0 0
				bat_melee_2 0: ro 0 0 0; to 10 40 0; ra -50 -20 20 90; la -50 20 -20 90; rl -40 0 6 90; ll -10 0 -6 30; pl 1 | 2: ro 0 150 0; to 20 20 -10; rl -60 0 20 110 | 4!: ro 0 250 0; to 22 0 -26; rl -30 0 88 4; ll 4 0 -8 14; ra -20 0 50 50; la -40 0 -50 60 | 6.5: | 11~: ro 0 360 0; to 4 0 0; rl 0 8 6 10; ll 0 -8 -6 10; ra -50 -14 6 80; la -50 14 -6 90
				bat_melee_3 0: to 44 30 0; ra 30 0 16 100; la -40 20 -10 100; rl -70 0 12 90; ll -30 0 -12 80; pl 1; hd -20 | 2!: to -18 -34 0; ra -168 -14 6 24; la 20 0 -40 40; rl -6 0 8 4; ll 12 0 -8 14; hd -26; of 0 3 2 | 5: | 11: to 4 0 0; ra -50 -14 6 80; la -50 14 -6 90; hd 0; of 0 0 0
				bat_bat 0: ra -60 -50 -6 100; la -40 30 -10 100; to 10 -30 0 | 2!: ra -96 70 30 20; to 0 46 0; la 30 0 -30 60 | 5: | 10: ra -; la -; to 4 0 0
				bat_boost 0: ra -90 80 60 10; la -90 -80 -60 10 | 3!: ra 20 0 70 0; la 20 0 -70 0; rl 20 0 6 40; ll 30 0 -6 50 | 7: ra -140 70 60 10; la -140 -70 -60 10 | 14: ra -90 84 70 6; la -90 -84 -70 6
				bat_hook 0: ra -60 0 10 60; to 0 20 0 | 2!: ra -96 0 2 0; to 6 -30 0; la 20 0 -24 50 | 6: ra -130 0 4 10; to 0 -20 0; ro 26 0 0; pl 0; rl 24 0 6 40; ll 40 0 -6 60 | 40:
				bat_kick 0: rl -80 0 6 110; ll -60 0 -6 120; to -10 0 0; ro -10 0 0 | 2!: rl -96 0 4 0; ro -30 0 0; ra 10 0 50 40; la 10 0 -50 40 | 5: | 10: ro 0 0 0; rl -; ll -; to 4 0 0
				bat_guard 0: ra -90 -30 -10 80; la -50 20 -10 90; to 10 -20 0; rl 20 0 10 30; ll -40 0 -10 50; pl 1 | 2!: ra -120 -50 -20 70; to 4 -30 0 | 13: ra -110 -46 -16 76
				bat_counter 0: ra -60 -60 -10 110; to 16 -50 0; rl -30 0 10 50; ll 20 0 -10 30; pl 1 | 3: ro 0 0 0 | 5!: ra -110 60 20 0; to 6 60 0; ro 0 -40 0; of 0 0 5 | 9!: ra 10 -30 20 0; to 30 -40 0; ro 0 0 0 | 14: ra -; to 4 0 0; of 0 0 0
				bat_night 0: ra -20 -40 20 100; la -20 40 -20 100; to 40 0 0; rl -60 0 14 90; ll -20 0 -14 70; hd 30; pl 1 | 8: hd 10 | 12!: ra -120 70 60 4; la -120 -70 -60 4; to -10 0 0; rl -10 0 14 16; ll -6 0 -14 10; hd -10 | 26:
				bat_tap 0: ra -80 10 10 90; to 4 10 0; pl 0 | 6!: ra -96 0 4 16; to 8 -10 0 | 9: ra -90 0 4 40 | 12!: ra -96 0 4 16 | 22:
				bat_tap_low 0: ra -60 10 10 40; to 40 10 0; rl -60 0 12 90; ll 0 0 -12 60; pl 1 | 6!: ra -66 0 4 6; to 46 -10 0 | 9: ra -60 0 4 24 | 12!: ra -66 0 4 6 | 22:
				bat_slice 0: ra -110 -70 -20 80; to 4 -60 0; pl 0 | 8: ra -120 -90 -30 90; to 4 -70 0 | 10!: ra -90 80 20 0; to 10 70 0; ro 0 -30 0 | 48:
				bat_slice_low 0: ra -110 -70 -20 80; to 30 -60 0; rl -60 0 12 90; ll 0 0 -12 60; pl 1 | 8: ra -120 -90 -30 90; to 34 -70 0 | 10!: ra -70 80 20 0; to 40 70 0; rl 10 0 14 40; ll -50 0 -10 60 | 48:
				# superman: no effort at all until it hits
				super_0 0: ra 40 0 24 110; to 4 40 0; la -40 0 -14 90; rl 16 0 8 16; ll -26 0 -6 26; pl 1 | 3!: ra -92 -8 4 0; to 18 -50 0; la 30 0 -20 100; of 0 0 6 | 6.5: | 12: ra 0 0 10 20; la 0 0 -10 20; to 0 0 0; of 0 0 0
				super_1 ~ super_0
				super_2 0: ra 50 0 20 100; to 40 40 0; rl -60 0 10 80; ll -30 0 -10 60; pl 1 | 3!: ra -176 0 6 10; to -20 -40 0; rl 6 0 6 0; ll -50 0 -4 90; hd -30; of 0 3 3 | 7: | 12: ra 0 0 10 20; to 0 0 0; rl -; ll -; hd -; of 0 0 0
				super_ram 0: ro 60 0 0; pl 0; hd -56; ra 30 0 20 100; la 20 0 -16 10; to 0 34 0; rl 4 0 3 10; ll 12 0 -3 30 | 2!: ro 84 0 0; ra -178 0 2 0; la 14 0 -10 0; to 0 -34 0; rl 2 0 2 0; ll 6 0 -2 6; hd -78 | 11: ro 84 160 0 | 16: ro 80 360 0; ra -170 0 4 6
				super_eyes 0: to 0 0 0; hd 10; ra 10 0 20 20; la 10 0 -20 20 | 3!: to 16 0 0; hd 0; ra 24 0 26 60; la 24 0 -26 60 | 90:
				super_shout 0: to -20 0 0; ra 20 0 40 50; la 20 0 -40 50; hd -16; pl 1 | 3!: to 30 0 0; ra 44 0 46 30; la 44 0 -46 30; hd 0; rl 20 0 10 20; ll -36 0 -10 40; of 0 0 3 | 12: | 16: to 0 0 0; ra -; la -; of 0 0 0
				super_ice 0: to -16 0 0; hd -14; ra 10 0 20 20; la 10 0 -20 20 | 5: to 22 0 0; hd 4; ra 30 0 24 40; la 30 0 -24 40 | 26:
				super_grab 0: ra -60 0 20 50; la -60 0 -20 50; to 10 0 0 | 8!: ra -86 -10 4 40; la -86 10 -4 40; to 16 0 0 | 14:
				super_rise 0: ra -88 -10 4 50; la -88 10 -4 50; to 0 0 0; hd -40; rl 10 0 3 10; ll 24 0 -3 30; pl 0 | 6!: rl 4 0 2 0; ll 10 0 -2 10; hd -60 | 54:
				super_still 0: hd -20; ra -80 -10 4 50; la -80 10 -4 50; rl 4 0 5 6; ll 16 0 -5 30; pl 0; ro 0 0 0 | 12: hd 4 | 28: ro 0 0 0
				super_dive 0: ro 0 0 0; pl 0 | 6: ro 168 0 0; hd -76; ra -168 0 6 0; la -168 0 -6 0; rl 4 0 2 0; ll 8 0 -2 6 | 28: ro 172 0 0
				super_float 0: ra 10 -80 34 80; la 10 80 -34 80; rl 2 0 4 4; ll 14 0 -4 34; to -6 0 0; hd 0; pl 0 | 64:
				# ant: quick, low, in bursts
				ant_0 0: ra 20 0 20 120; la -60 10 -10 100; to 10 30 0; rl 20 0 6 30; ll -40 0 -6 50; pl 1 | 3!: ra -94 -8 4 0; to 20 -50 0; of 0 0 5 | 6: | 11: ra -45 -20 10 95; to 8 0 0; of 0 0 0
				ant_1 0: ra 60 0 10 80; to 46 30 0; rl -80 0 10 90; ll -30 0 -10 70; pl 1 | 3!: ra -160 -10 4 30; to -20 -30 0; rl 4 0 6 0; ll -60 0 -6 100; of 0 5 3 | 7: | 11: ra -45 -20 10 95; to 8 0 0; rl -; ll -; of 0 0 0
				ant_2 0: ro 0 0 0; pl 0; rl -100 0 8 110; ll -100 0 -8 110; to 30 0 0 | 3!: ro 250 0 0; rl -110 0 6 0 | 7~: ro 360 0 0; rl -10 0 6 20; ll 10 0 -6 30; to 6 0 0 | 11:
				ant_3 0: ra -100 0 20 90; la -100 0 -20 90; ro 0 0 0; pl 0 | 3!: ra -70 -10 4 0; la -70 10 -4 0; to 30 0 0; ro 60 0 0; hd -50 | 11: ro 0 0 0; to 6 0 0; ra -45 -20 10 95; la -60 25 -10 95; hd -
				ant_slap 0: to 20 60 0; ra -60 60 70 30; la -30 0 -40 70; rl -20 0 14 40; ll 4 0 -14 20; pl 1 | 3: to 10 80 0; ra -70 80 90 20 | 5!: to 44 -70 0; ra -40 -60 20 4; la 30 0 -60 40; rl 16 0 14 30; ll -50 0 -14 60 | 8: | 14: to 8 0 0; ra -45 -20 10 95; la -60 25 -10 95
				ant_send 0: la -30 30 -10 120; ra -10 0 14 30; to 0 -20 0 | 3!: ra -92 -4 0 0; to 6 -20 0; la -20 60 -10 130; hd 0 14 0 | 14: ra -45 -20 10 95; la -; hd -
				ant_leap 0: ra 40 0 20 20; la 40 0 -20 20; rl -90 0 8 110; ll -90 0 -8 110; to 40 0 0; pl 0 | 3!: ro 60 0 0; ra -170 0 6 0; la 20 0 -10 20; rl 10 0 4 4; ll 20 0 -4 20; hd -56 | 9: | 14: ro 0 0 0; hd -; ra -45 -20 10 95; la -60 25 -10 95
				ant_stomp 0: rl -30 0 8 60; to -4 0 0; ra -30 0 50 30; la -30 0 -50 30 | 6: rl -100 0 8 70; to -14 0 0; ll 0 0 -4 4 | 8!: rl -20 0 8 10; to 26 0 0; pl 1; ra 20 0 60 20; la 20 0 -60 20 | 14: | 20: rl 0 0 6 4; to 0 0 0; ra -45 -20 10 95; la -60 25 -10 95
				ant_pose 0: ra -80 40 20 90; la 0 0 -20 20; rl -10 0 10 20; ll -4 0 -10 10; pl 1; to 4 0 0 | 8: ra -14 0 14 10; la -40 -30 -20 100; hd 0 -20 0 | 30:
				# venom: claws, and everything drips behind it
				venom_0 0: ra -130 60 60 40; to 0 50 0; la 0 0 -40 60; rl 20 0 14 40; ll -40 0 -12 50; pl 1 | 3!: ra -70 -60 0 6; to 40 -56 0; of 0 0 5; la 40 0 -60 40 | 7: ra -40 -70 0 20 | 13: ra 5 20 30 50; to 26 0 0; la 5 -20 -30 50; of 0 0 0
				venom_1 ~ venom_0
				venom_2 0: ra -170 30 30 50; la -170 -30 -30 50; to -30 0 0; hd -20; rl -10 0 14 30; ll 10 0 -14 30; pl 1 | 3!: ra -60 -20 4 4; la -60 20 -4 4; to 56 0 0; hd 0; rl 20 0 12 30; ll -60 0 -12 70; of 0 0 6 | 8: ra -30 10 10 10; la -30 -10 -10 10 | 13: to 26 0 0; ra 5 20 30 50; la 5 -20 -30 50; of 0 0 0
				venom_bite 0: to 10 -30 0; la -90 -10 -10 10; ra 10 0 40 60; rl 20 0 14 40; ll -40 0 -12 50; pl 1; hd 0 | 6: to -20 20 0; la -70 -40 -30 90; ra -100 40 50 60; hd -34; rl -20 0 16 40; ll 14 0 -14 40 | 9: to -34 0 0; ra -120 30 60 50; la -120 -30 -60 50; hd -46 | 11!: to 58 0 0; hd 14; ra -70 -30 10 50; la -70 30 -10 50; rl 20 0 14 40; ll -56 0 -14 70; of 0 0 5 | 14: | 24: to 26 0 0; hd 0; ra 5 20 30 50; la 5 -20 -30 50; of 0 0 0
				venom_flinch 0: to -20 30 14; ra -100 40 60 90; la -80 -40 -60 90; hd -20 30 20; pl 1; rl -30 0 14 50; ll 10 0 -14 40 | 4: to 40 -30 -14; hd 30 -40 -20 | 8: to -10 20 10; hd -30 20 10 | 14: to 24 0 0; hd 0; ra 5 20 30 50; la 5 -20 -30 50
				venom_tentacles 0: ra 20 0 60 40; la 20 0 -60 40; to 50 0 0; rl -50 0 18 80; ll -40 0 -18 70; hd -20; pl 1 | 4!: to 6 0 0; ra -70 50 40 30; la -70 -50 -40 30 | 24: ra -80 70 50 30; la -80 -70 -50 30; to -14 0 0 | 29!: ra -80 -20 0 50; la -80 20 0 50; to 34 0 0 | 40: to 26 0 0; ra 5 20 30 50; la 5 -20 -30 50; hd 0
				venom_rise 0: to 80 0 0; ra -170 0 30 20; la -170 0 -30 20; rl -20 0 10 30; ll -20 0 -10 30; pl 0 | 6!: to -24 0 0; ra -190 10 50 20; la -190 -10 -50 20; hd -30 | 18: to 26 0 0; ra 5 20 30 50; la 5 -20 -30 50; hd 0
				venom_shield 0: ra -40 0 20 60; la -40 0 -20 60; to 10 0 0; pl 1 | 4!: ra -92 40 20 10; la -92 -40 -20 10; to 14 0 0; rl 24 0 14 30; ll -40 0 -14 50 | 60:
				venom_spit 0: to -20 0 0; hd -30; ra 20 0 40 40; la 20 0 -40 40 | 3!: to 40 0 0; hd 20; ra 50 0 50 20; la 50 0 -50 20 | 12: to 26 0 0; hd 0; ra -; la -
				venom_giant 0: to 60 0 0; ra -40 0 40 40; la -40 0 -40 40; hd 20; rl -40 0 20 60; ll -40 0 -20 60; pl 1 | 8!: to -20 0 0; ra -140 40 70 40; la -140 -40 -70 40; hd -30 | 14!: to 50 0 0; ra -50 10 10 10; la -50 -10 -10 10; hd 10 | 26: to 26 0 0; hd 0
				venom_swallow 0: to 44 0 0; ra -70 -6 16 10; la -70 6 -16 10; hd -24; rl -50 0 18 66; ll -36 0 -18 54; pl 1 | 8!: to 50 0 0; ra -64 -12 8 6; la -64 12 -8 6; hd -28 | 20: to -8 0 0; ra -84 -14 6 34; la -84 14 -6 34; hd 2; rl -16 0 16 30; ll -10 0 -16 26 | 27: to -16 0 0; hd -6; ra -92 -12 6 30; la -92 12 -6 30 | 36!: to 26 0 0; hd -8; ra -84 -18 6 74; la -84 18 -6 74 | 39: to 20 0 0; hd 2; ra -50 -20 20 90; la -50 20 -20 90 | 46: to 8 0 0; hd 0; ra -10 -10 26 50; la -10 10 -26 50 | 54: to -18 0 0; hd -40; ra 16 0 36 26; la 16 0 -36 26 | 64: to 14 0 0; hd 6; ra -96 -52 20 104; la 0 0 -30 40 | 72: to 20 -10 0; ra -84 -30 34 96 | 84: to 26 0 0; hd 0; ra 5 20 30 50; la 5 -20 -30 50
				# ten a second
				flurry_r 0: ra -94 -8 4 4; la 20 10 -14 120; to 14 -30 0 | 2.6: ra -20 0 14 100
				flurry_l ~ flurry_r
				""");
	}

	/** What a hero does when nothing happens, when it jumps and so on. Order as in {@link dev.lockout.events.Hero}. */
	static final float[][] STAND = all("to 26 6 0; ra 4 10 26 46; la -20 -10 -20 60; rl -58 16 18 82; ll -26 -20 -20 66; pl 1",
			"to 0 0 0; ra 4 -10 13 16; la 4 10 -13 16; rl 0 8 6 2; ll 0 -8 -6 2; pl 1",
			"to 22 0 0; ra -4 -10 30 38; la -4 10 -30 38; rl -20 12 12 30; ll -10 -12 -12 24; pl 1",
			"to 14 10 0; ra 26 0 10 84; la -26 0 -10 84; rl 14 4 5 22; ll -30 -4 -5 32; pl 1",
			"to 2 0 0; ra 2 0 5 6; la 2 0 -5 6; rl 0 8 4 2; ll 0 -8 -4 2; pl 1",
			"to -5 0 0; ra 12 -78 36 78; la 12 78 -36 78; rl 0 8 7 0; ll 0 -8 -7 0; pl 1",
			"to 10 20 0; ra -44 -14 10 96; la -62 24 -8 92; rl 16 10 8 26; ll -26 -6 -6 32; pl 1",
			"to 32 0 0; ra 2 20 32 52; la 2 -20 -32 52; rl -38 14 16 56; ll -18 -14 -16 46; pl 1");
	static final float[][] JUMP = all("to -8 0 0; ra -130 0 40 20; la 30 0 -30 30; rl -80 0 8 100; ll 24 0 -6 30",
			"to 0 0 0; ra 16 0 16 6; la 16 0 -16 6; rl 6 0 4 10; ll 16 0 -4 26", "to 4 0 0; ra -150 0 36 50; la -110 0 -40 60; rl -40 0 12 80; ll 20 0 -10 50",
			"to 14 0 0; ra -70 0 10 90; la 50 0 -10 80; rl -70 0 6 80; ll 34 0 -4 40", "to 6 0 0; ra 10 0 40 10; la 10 0 -40 10; rl -60 0 6 90; ll 10 0 -4 40",
			"to 0 0 0; ra -160 0 6 6; la 14 0 -10 10; rl -36 0 4 56; ll 10 0 -3 6", "to 16 0 0; ra -120 0 14 60; la 10 0 -14 90; rl -80 0 8 110; ll -30 0 -8 80",
			"to 20 0 0; ra -110 30 40 50; la -110 -30 -40 50; rl -60 0 14 90; ll 14 0 -12 60");
	static final float[][] FALL = all("to 16 0 0; ra -100 50 60 30; la -100 -50 -60 30; rl -60 20 26 80; ll -20 -20 -24 70",
			"to 4 0 0; ra -20 0 40 10; la -20 0 -40 10; rl -16 0 8 30; ll 8 0 -8 40", "to 10 0 0; ra -160 0 40 30; la -160 0 -40 30; rl -40 0 16 60; ll -20 0 -16 60",
			"to 8 0 0; ra -110 40 50 40; la -110 -40 -50 40; rl -50 0 8 70; ll 10 0 -8 50", "to 10 0 0; ra -30 0 64 6; la -30 0 -64 6; rl -30 0 10 60; ll 6 0 -8 50",
			"to 0 0 0; ra 4 0 26 10; la 4 0 -26 10; rl -6 0 5 12; ll 10 0 -5 34", "to 20 0 0; ra -60 0 50 40; la -60 0 -50 40; rl -80 0 10 100; ll -60 0 -10 90",
			"to 26 0 0; ra -120 40 50 40; la -120 -40 -50 40; rl -50 0 18 80; ll -20 0 -18 70");
	static final float[][] LAND = all("to 74 -16 0; ra -52 -6 6 0; la 60 0 -70 10; rl -116 26 26 112; ll -30 -30 -40 100; hd 0; pl 1; of 0 0 -2",
			"to 34 0 0; ra 20 0 40 20; la 20 0 -40 20; rl -70 0 14 90; ll -40 0 -14 80; pl 1", "to 60 0 0; ra -30 0 20 4; la -44 0 -20 4; rl -100 8 20 110; ll -70 -8 -20 100; pl 1",
			"to 40 0 0; ra 40 0 20 60; la -40 0 -20 60; rl -80 0 8 90; ll 0 0 -8 50; pl 1", "to 50 0 0; ra -10 0 30 10; la 40 0 -50 10; rl -100 0 14 104; ll 0 0 -14 90; pl 1",
			"to 14 0 0; ra 20 0 30 20; la 20 0 -30 20; rl -34 0 6 44; ll -20 0 -6 40; pl 1", "to 50 0 0; ra -60 0 10 20; la 30 0 -40 20; rl -100 0 12 110; ll -40 0 -12 90; pl 1",
			"to 66 0 0; ra -50 20 20 10; la -50 -20 -20 10; rl -100 14 24 110; ll -70 -14 -24 104; pl 1");
	static final float[] HOVER_IRON = full("to -4 0 0; ra 12 0 22 8; la 12 0 -22 8; rl 6 0 5 14; ll 18 0 -5 34; ro 6 0 0");
	static final float[] SLOW_IRON = full("to 4 0 0; ra 22 0 20 6; la 22 0 -20 6; rl 8 0 4 12; ll 16 0 -4 22; ro 42 0 0; hd -38");
	static final float[] FAST_IRON = full("to 0 0 0; ra 12 0 10 0; la 12 0 -10 0; rl 3 0 2 2; ll 6 0 -2 6; ro 82 0 0; hd -76");
	static final float[] HOVER_SUPER = full("to -4 0 0; ra 8 -70 30 70; la 8 70 -30 70; rl 2 0 4 4; ll 12 0 -3 36");
	static final float[] SLOW_SUPER = full("to -8 0 0; ra 20 0 12 4; la 20 0 -12 4; rl 6 0 3 6; ll 14 0 -3 30; ro 52 0 0; hd -46");
	static final float[] FAST_SUPER = full("to 0 -14 0; ra -176 0 4 0; la 10 0 -8 0; rl 2 0 2 0; ll 8 0 -2 10; ro 84 0 0; hd -78");
	static final float[] GLIDE = full("to -6 0 0; ra -90 86 74 4; la -90 -86 -74 4; rl 10 0 10 10; ll 10 0 -10 10; ro 70 0 0; hd -62");
	/** The bottom of the bow, the way down and the way up. The right hand has the web. */
	static final float[] SWING = full("to 6 -10 2; ra -176 0 2 2; la -20 0 -52 24; rl -44 6 8 74; ll -16 -4 -6 62; hd -6");
	static final float[] SWING_DOWN = full("to -16 -8 2; ra -174 0 2 0; la -150 -16 -14 34; rl 22 4 6 30; ll 38 -4 -5 46; hd 4");
	static final float[] SWING_UP = full("to 14 -20 2; ra -178 0 4 6; la 30 0 -46 30; rl -84 6 12 16; ll -62 -8 -10 44; hd -4");
	/** Between two webs: thrown open, then small like a spider, then head first. */
	static final float[] RISE = full("to -18 14 0; ra -150 0 58 14; la -28 0 -74 26; rl -34 10 12 74; ll 30 -6 -10 38; ro -8 0 0");
	static final float[] APEX = full("to 22 0 0; ra -96 34 64 46; la -76 -34 -58 54; rl -94 34 30 104; ll -66 -34 -28 92; ro 6 0 0; hd -8");
	static final float[] DIVE = full("to -6 0 0; ra 20 0 44 12; la 20 0 -44 12; rl -8 6 8 26; ll 14 -6 -8 50; ro 58 0 0; hd -46");
	static final float[] TUCKED = full("to 20 0 0; ra -60 0 20 90; la -60 0 -20 90; rl -100 0 10 120; ll -100 0 -10 120");
	static final float[] SLIDE = full("to -24 20 0; ra 20 0 50 30; la -40 0 -50 40; rl -70 0 6 20; ll -10 0 -8 70; pl 1; hd 10; of 0 0 -3");
	static final float[] IRON_LANDS = full("to -8 0 0; ra 24 0 30 4; la 24 0 -30 4; rl 2 0 6 6; ll 6 0 -6 10");

	private static float[][] all(String... texts) {
		float[][] list = new float[texts.length][];
		for (int i = 0; i < list.length; i++) list[i] = full(texts[i]);
		return list;
	}

	/** Running, step by step. @param fast 0 walking, 1 as fast as this one usually gets */
	static float[] run(int hero, float phase, float fast) {
		float c = Mth.cos(phase), s = Mth.sin(phase);
		float[] p = new float[SIZE];
		p[PL] = 0.7F;
		// Bent while the leg comes forward, stretched while it pushes.
		float bendR = Math.max(0, -s), bendL = Math.max(0, s);
		boolean beast = (hero == 2 || hero == 7) && fast > 0.55F;
		if (beast) {
			// On all fours: the arms reach and pull, the legs follow half a step later.
			float a = Mth.cos(phase * 0.8F), b = Mth.cos(phase * 0.8F - 1.9F), k = Math.max(0, Mth.sin(phase * 0.8F - 1.9F));
			set(p, RA, -62 - 48 * a, 0, 12, 10 + 34 * Math.max(0, Mth.sin(phase * 0.8F)));
			set(p, LA, -62 - 48 * Mth.cos(phase * 0.8F - 0.5F), 0, -12, 10 + 34 * Math.max(0, Mth.sin(phase * 0.8F - 0.5F)));
			set(p, RL, -46 - 50 * b, 4, 12, 40 + 60 * k);
			set(p, LL, -46 - 50 * Mth.cos(phase * 0.8F - 2.3F), -4, -12, 40 + 60 * Math.max(0, Mth.sin(phase * 0.8F - 2.3F)));
			set(p, TO, 62 + 12 * a, 0, 4 * s, 0);
			p[HD] = -6;
			p[OF + 1] = 1.6F * Math.max(0, a);
			p[PL] = 0.9F;
			return p;
		}
		float[] style = STYLE[hero];
		float leg = Mth.lerp(fast, 27, style[0]), knee = Mth.lerp(fast, 38, style[1]), arm = Mth.lerp(fast, 24, style[2]);
		// The foot comes forward with a bent knee, reaches out, lands almost straight and gives way a little under the weight.
		float upR = (float) Math.pow(Math.max(0, Mth.sin(-phase + 0.35F)), 1.3), upL = (float) Math.pow(Math.max(0, Mth.sin(phase + 0.35F)), 1.3);
		float giveR = Math.max(0, Mth.sin(phase + 0.5F)), giveL = Math.max(0, -Mth.sin(phase + 0.5F));
		set(p, RL, -leg * c - 10 * fast - 14 * fast * upR, 0, 3, 5 + knee * upR + 12 * giveR * fast);
		set(p, LL, leg * c - 10 * fast - 14 * fast * upL, 0, -3, 5 + knee * upL + 12 * giveL * fast);
		// The arms are a little late, and the elbow closes when the hand comes to the front.
		float late = Mth.cos(phase - 0.3F);
		set(p, RA, arm * late + style[6], -8 * fast * Math.max(0, -late), style[5], style[4] + 16 * fast * Math.max(0, -late));
		set(p, LA, -arm * late + style[6], 8 * fast * Math.max(0, late), -style[5], style[4] + 16 * fast * Math.max(0, late));
		// Shoulders against the hips, and the weight over the foot that stands.
		set(p, TO, 4 + style[3] * fast + 3 * fast * Mth.cos(phase * 2), -13 * late * (0.4F + 0.8F * fast), -3.5F * s * (0.5F + fast), 0);
		p[RO + 1] = 5 * c * fast;
		p[OF] = 0.5F * s * (1 - fast * 0.5F);
		p[OF + 1] = (Math.abs(c) - 0.35F) * 2 * fast;
		return p;
	}

	/** Swing of the legs, of the knees, of the arms, how far it leans, elbows, arms away from the body, arms further back. */
	private static final float[][] STYLE = {{58, 96, 44, 34, 60, 22, 6}, {40, 60, 26, 8, 28, 12, 4}, {48, 70, 46, 26, 50, 30, 0}, {74, 124, 78, 36, 96, 6, 0}, {54, 92, 10, 40, 14, 16, 46},
			{46, 74, 40, 10, 56, 8, 0}, {60, 100, 52, 26, 86, 12, -14}, {50, 80, 40, 34, 60, 30, 0}};

	/** In the water and not on the ground. @param stroke goes round once for every pull of the arms @param ahead 0 keeps the head above water, 1 swims forward */
	static float[] swim(float stroke, float ahead) {
		float c = Mth.cos(stroke), s = Mth.sin(stroke), reach = 0.5F + 0.5F * c, pull = Math.max(0, s), back = Math.max(0, -s);
		float[] still = new float[SIZE], p = new float[SIZE];
		// Hands push the water down and out, the feet tread it in turn.
		set(still, RA, -46 - 10 * s, -18 + 30 * c, 40 + 14 * c, 34);
		set(still, LA, -46 - 10 * s, 18 - 30 * c, -40 - 14 * c, 34);
		set(still, RL, -30 - 26 * s, 0, 8, 44 + 24 * c);
		set(still, LL, -30 + 26 * s, 0, -8, 44 - 24 * c);
		still[TO] = 6;
		still[OF + 1] = 0.7F * s;
		// Both hands reach out, part the water and come back under the chest. The feet beat.
		float kick = 24 * Mth.sin(stroke * 2);
		set(p, RA, -80 - 88 * reach, 0, 6 + 58 * pull, 8 + 78 * back);
		set(p, LA, -80 - 88 * reach, 0, -6 - 58 * pull, 8 + 78 * back);
		set(p, RL, 6 + kick, 0, 4, 12 + Math.max(0, kick));
		set(p, LL, 6 - kick, 0, -4, 12 + Math.max(0, -kick));
		p[RO] = 56 + 5 * s;
		p[HD] = -44 - 6 * s;
		mix(still, p, ahead);
		return still;
	}

	/** Up a wall, one hand and the other foot at a time. @param phase grows with the way along the wall */
	static float[] climb(float phase) {
		float s = Mth.sin(phase);
		float[] p = new float[SIZE];
		set(p, RA, -128 - 34 * s, 10, 40 - 10 * s, 46 + 26 * s);
		set(p, LA, -128 + 34 * s, -10, -40 - 10 * s, 46 - 26 * s);
		set(p, RL, -58 + 34 * s, 46, 40, 84 - 24 * s);
		set(p, LL, -58 - 34 * s, -46, -40, 84 + 24 * s);
		set(p, TO, 8, 14 * s, 8 * s, 0);
		p[HD] = -20;
		return p;
	}

	private static void set(float[] p, int part, float x, float y, float z, float bend) {
		p[part] = x;
		p[part + 1] = y;
		p[part + 2] = z;
		if (part < HD) p[part + 3] = bend;
	}
}
