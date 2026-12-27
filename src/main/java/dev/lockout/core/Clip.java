package dev.lockout.core;

import java.util.Arrays;

/**
 * A short recording of a voice: 16 bit mono at {@link #RATE}. On its way to the others every sample is squeezed into
 * four bits (IMA ADPCM), so that a whole recording fits into one packet.
 */
public final class Clip {
	public static final int RATE = 22050;
	/** 2.8 seconds. */
	public static final int LONGEST = 61740;
	private static final int HEAD = 3;
	public static final int MOST_BYTES = HEAD + LONGEST / 2;
	/** Shorter than this is a slip of the finger. */
	private static final int SHORTEST = RATE / 20;
	private static final int WINDOW = RATE / 100;
	/** Loudness of a window below which a microphone hears nothing but itself. */
	private static final double SILENCE = 120;

	private static final int[] STEPS = {7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371,
			408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487,
			12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767};
	private static final int[] TURNS = {-1, -1, -1, -1, 2, 4, 6, 8};

	private Clip() {
	}

	public static boolean valid(byte[] data) {
		return data.length <= MOST_BYTES && samples(data) >= SHORTEST;
	}

	public static int samples(byte[] data) {
		return Math.max(0, data.length - HEAD) * 2;
	}

	public static float seconds(byte[] data) {
		return samples(data) / (float) RATE;
	}

	public static byte[] pack(short[] pcm) {
		int length = Math.min(pcm.length, LONGEST) / 2 * 2;
		byte[] out = new byte[HEAD + length / 2];
		int value = length == 0 ? 0 : pcm[0], index = 0;
		out[0] = (byte) value;
		out[1] = (byte) (value >> 8);
		for (int i = 0; i < length; i++) {
			int step = STEPS[index], diff = pcm[i] - value, code = 0;
			if (diff < 0) {
				code = 8;
				diff = -diff;
			}
			if (diff >= step) {
				code |= 4;
				diff -= step;
			}
			if (diff >= step >> 1) {
				code |= 2;
				diff -= step >> 1;
			}
			if (diff >= step >> 2) code |= 1;
			value = next(value, step, code);
			index = Math.clamp(index + TURNS[code & 7], 0, STEPS.length - 1);
			out[HEAD + i / 2] |= (byte) (i % 2 == 0 ? code : code << 4);
		}
		return out;
	}

	/** Takes whatever comes over the network, in the worst case it is noise. */
	public static short[] unpack(byte[] data) {
		short[] pcm = new short[samples(data)];
		if (pcm.length == 0) return pcm;
		int value = (short) (data[0] & 0xFF | data[1] << 8), index = Math.clamp(data[2], 0, STEPS.length - 1);
		for (int i = 0; i < pcm.length; i++) {
			int code = data[HEAD + i / 2] >> (i % 2 == 0 ? 0 : 4) & 15;
			value = next(value, STEPS[index], code);
			index = Math.clamp(index + TURNS[code & 7], 0, STEPS.length - 1);
			pcm[i] = (short) value;
		}
		return pcm;
	}

	private static int next(int value, int step, int code) {
		int diff = step >> 3;
		if ((code & 4) != 0) diff += step;
		if ((code & 2) != 0) diff += step >> 1;
		if ((code & 1) != 0) diff += step >> 2;
		return Math.clamp((code & 8) != 0 ? value - diff : value + diff, Short.MIN_VALUE, Short.MAX_VALUE);
	}

	/**
	 * Cuts off the silence before and after the voice and makes it as loud as everybody else's.
	 *
	 * @return null if there is nothing to hear
	 */
	public static short[] polish(short[] raw) {
		int windows = raw.length / WINDOW;
		if (windows == 0) return null;
		double mean = 0;
		for (short s : raw) mean += s;
		mean /= raw.length;
		double[] loud = new double[windows];
		double most = 0;
		for (int w = 0; w < windows; w++) {
			double sum = 0;
			for (int i = w * WINDOW; i < (w + 1) * WINDOW; i++) sum += (raw[i] - mean) * (raw[i] - mean);
			loud[w] = Math.sqrt(sum / WINDOW);
			most = Math.max(most, loud[w]);
		}
		if (most < SILENCE) return null;
		double enough = Math.max(most * 0.07, SILENCE * 0.6);
		int first = 0, last = windows - 1;
		while (loud[first] < enough) first++;
		while (loud[last] < enough) last--;
		int from = Math.max(0, first - 1) * WINDOW, to = Math.min(raw.length, (last + 6) * WINDOW);
		if (to - from < SHORTEST) to = Math.min(raw.length, from + SHORTEST + 2);
		short[] cut = Arrays.copyOfRange(raw, from, to);
		if (cut.length < SHORTEST) return null;
		double peak = 1;
		for (short s : cut) peak = Math.max(peak, Math.abs(s - mean));
		double gain = Math.min(25, 29000 / peak);
		int in = RATE / 400, out = RATE / 50;
		for (int i = 0; i < cut.length; i++) {
			double fade = Math.min(1, Math.min((i + 1.0) / in, (cut.length - i) / (double) out));
			cut[i] = (short) Math.round((cut[i] - mean) * gain * fade);
		}
		return cut;
	}

	/** Other rates and more channels become what everything here works with. */
	public static short[] convert(short[] pcm, int channels, float rate) {
		int frames = pcm.length / channels, length = (int) (frames * (double) RATE / rate);
		double step = rate / RATE;
		short[] out = new short[length];
		for (int i = 0; i < length; i++) {
			// The average of everything in between, otherwise high sounds turn into whistling.
			int from = (int) (i * step), to = Math.min(frames, Math.max(from + 1, (int) ((i + 1) * step)));
			long sum = 0;
			for (int f = from; f < to; f++) for (int c = 0; c < channels; c++) sum += pcm[f * channels + c];
			out[i] = (short) (sum / Math.max(1, (to - from) * channels));
		}
		return out;
	}
}
