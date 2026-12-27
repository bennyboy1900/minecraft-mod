package dev.lockout.core;

import java.util.Arrays;

/**
 * How close a voice comes to the original, from 0 to 1. Compared is what an ear would notice: which pitches are in it at
 * which moment, how the loudness goes up and down, and how long it takes. How loud it is altogether does not matter, and
 * neither does being a little too early or too late.
 */
public final class Likeness {
	private static final int SIZE = 1024, HOP = 256, BANDS = 28;
	/** Decibels below the loudest moment that still count as sound. */
	private static final double DEPTH = 45;
	private static final int[] EDGES = edges();

	/** @param bands per moment, how much of each pitch there is, in decibels above silence */
	private record Picture(double[][] bands, double[] loud) {
	}

	private Likeness() {
	}

	public static float of(short[] original, short[] voice) {
		short[] first = Clip.polish(original), second = Clip.polish(voice);
		if (first == null || second == null) return 0;
		Picture a = picture(first), b = picture(second);
		double length = Math.min(first.length, second.length) / (double) Math.max(first.length, second.length);
		double raw = 0.6 * pitches(a, b) + 0.25 * course(a, b) + 0.15 * length;
		return (float) scale(raw);
	}

	/** Two sounds that have nothing to do with each other are still a bit alike. That is where the scale begins. */
	static double scale(double raw) {
		return Math.clamp((raw - 0.3) / 0.68, 0, 1);
	}

	/** Bands are narrow for low and wide for high tones, like in the ear. */
	private static int[] edges() {
		int[] edges = new int[BANDS + 2];
		double low = mel(90), high = mel(9000);
		for (int i = 0; i < edges.length; i++) {
			double hertz = 700 * (Math.pow(10, (low + (high - low) * i / (edges.length - 1)) / 2595) - 1);
			edges[i] = Math.max(i == 0 ? 1 : edges[i - 1] + 1, (int) Math.round(hertz * SIZE / Clip.RATE));
		}
		return edges;
	}

	private static double mel(double hertz) {
		return 2595 * Math.log10(1 + hertz / 700);
	}

	private static Picture picture(short[] pcm) {
		int frames = Math.max(1, (pcm.length + HOP - 1) / HOP);
		double[][] bands = new double[frames][BANDS];
		double[] loud = new double[frames];
		double most = 1e-9, loudest = 1e-9;
		double[] re = new double[SIZE], im = new double[SIZE];
		for (int f = 0; f < frames; f++) {
			Arrays.fill(im, 0);
			for (int i = 0; i < SIZE; i++) {
				int at = f * HOP + i - SIZE / 2;
				re[i] = at < 0 || at >= pcm.length ? 0 : pcm[at] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (SIZE - 1)));
			}
			fourier(re, im);
			for (int b = 0; b < BANDS; b++) {
				double sum = 0;
				for (int k = EDGES[b]; k < EDGES[b + 2]; k++) sum += re[k] * re[k] + im[k] * im[k];
				bands[f][b] = sum;
				loud[f] += sum;
				most = Math.max(most, sum);
			}
			loudest = Math.max(loudest, loud[f]);
		}
		for (int f = 0; f < frames; f++) {
			for (int b = 0; b < BANDS; b++) bands[f][b] = level(bands[f][b], most);
			loud[f] = level(loud[f], loudest);
		}
		return new Picture(bands, loud);
	}

	private static double level(double power, double most) {
		return Math.max(0, DEPTH + 10 * Math.log10(power / most + 1e-12));
	}

	private static void fourier(double[] re, double[] im) {
		int n = re.length;
		for (int i = 1, j = 0; i < n; i++) {
			int bit = n >> 1;
			for (; (j & bit) != 0; bit >>= 1) j ^= bit;
			j ^= bit;
			if (i < j) {
				double t = re[i];
				re[i] = re[j];
				re[j] = t;
			}
		}
		for (int len = 2; len <= n; len <<= 1) {
			for (int k = 0; k < len / 2; k++) {
				double c = Math.cos(-2 * Math.PI * k / len), s = Math.sin(-2 * Math.PI * k / len);
				for (int i = k; i < n; i += len) {
					int o = i + len / 2;
					double x = re[o] * c - im[o] * s, y = re[o] * s + im[o] * c;
					re[o] = re[i] - x;
					im[o] = im[i] - y;
					re[i] += x;
					im[i] += y;
				}
			}
		}
	}

	/** Lays both on top of each other so that they fit best, moment by moment. Loud moments count more. */
	private static double pitches(Picture a, Picture b) {
		int n = a.loud.length, m = b.loud.length;
		double[][] cost = new double[n + 1][m + 1], weight = new double[n + 1][m + 1];
		for (double[] row : cost) Arrays.fill(row, Double.MAX_VALUE);
		cost[0][0] = 0;
		for (int i = 1; i <= n; i++) for (int j = 1; j <= m; j++) {
			// Too far from the same moment of the other one.
			if (Math.abs(i / (double) n - j / (double) m) > 0.25 + 1.0 / Math.min(n, m)) continue;
			double w = 0.05 + Math.max(a.loud[i - 1], b.loud[j - 1]) / DEPTH, d = 1 - alike(a.bands[i - 1], b.bands[j - 1]);
			int pi = i - 1, pj = j - 1;
			double best = cost[pi][pj], extra = 0;
			if (cost[i - 1][j] + 0.04 < best + extra) {
				best = cost[i - 1][j];
				extra = 0.04;
				pj = j;
			}
			if (cost[i][j - 1] + 0.04 < best + extra) {
				best = cost[i][j - 1];
				extra = 0.04;
				pi = i;
				pj = j - 1;
			}
			if (best == Double.MAX_VALUE) continue;
			cost[i][j] = best + extra + d * w;
			weight[i][j] = weight[pi][pj] + w;
		}
		return cost[n][m] == Double.MAX_VALUE ? 0 : Math.max(0, 1 - cost[n][m] / weight[n][m]);
	}

	/** The same pitches at the same strength, 0 to 1. */
	private static double alike(double[] a, double[] b) {
		double both = 0, one = 0, two = 0, ma = 0, mb = 0;
		for (int i = 0; i < BANDS; i++) {
			ma += a[i] / BANDS;
			mb += b[i] / BANDS;
		}
		if (ma < 0.5 && mb < 0.5) return 1;
		for (int i = 0; i < BANDS; i++) {
			both += (a[i] - ma) * (b[i] - mb);
			one += (a[i] - ma) * (a[i] - ma);
			two += (b[i] - mb) * (b[i] - mb);
		}
		return Math.max(0, both / Math.sqrt(one * two + 1e-6));
	}

	/** Whether the loudness goes the same way, both stretched to the same length. */
	private static double course(Picture a, Picture b) {
		int steps = 40;
		double off = 0;
		for (int i = 0; i < steps; i++) off += Math.abs(at(a.loud, (i + 0.5) / steps) - at(b.loud, (i + 0.5) / steps));
		return Math.max(0, 1 - off / steps / (DEPTH * 0.45));
	}

	private static double at(double[] line, double t) {
		double x = Math.clamp(t * line.length - 0.5, 0, line.length - 1);
		int i = (int) x;
		return line[i] + (line[Math.min(line.length - 1, i + 1)] - line[i]) * (x - i);
	}
}
