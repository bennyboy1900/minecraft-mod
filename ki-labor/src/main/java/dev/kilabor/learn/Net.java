package dev.kilabor.learn;

/**
 * Fully connected network with two hidden layers. All weights lie in one array, which makes copying, saving and
 * averaging trivial. For calculating there is a copy with one array per row: the JIT only turns loops into vector
 * instructions if all arrays are read at the same index, with an offset it has to assume that they overlap. That
 * makes a factor of three to four.
 */
public final class Net {
	public final int in, h1, h2, out;
	private final int w1, b1, w2, b2, w3, b3;
	public final float[] p;
	/** The same weights the other way round, for the way back. */
	private final float[][] r1, r2, r3, t2, t3;

	/** Sums up gradients. Each thread needs its own. */
	public final class Slopes {
		private final float[][] g1 = new float[in][h1], g2 = new float[h1][h2], g3 = new float[h2][out];
		private final float[] c1 = new float[h1], c2 = new float[h2], c3 = new float[out];

		public void clear() {
			for (float[][] g : new float[][][]{g1, g2, g3}) for (float[] r : g) java.util.Arrays.fill(r, 0);
			java.util.Arrays.fill(c1, 0);
			java.util.Arrays.fill(c2, 0);
			java.util.Arrays.fill(c3, 0);
		}

		/** Adds everything to an array in the order of the weights. */
		public void to(float[] g) {
			lay(g1, g, w1, h1);
			lay(g2, g, w2, h2);
			lay(g3, g, w3, out);
			for (int i = 0; i < h1; i++) g[b1 + i] += c1[i];
			for (int i = 0; i < h2; i++) g[b2 + i] += c2[i];
			for (int i = 0; i < out; i++) g[b3 + i] += c3[i];
		}

		private void lay(float[][] from, float[] g, int base, int width) {
			for (int i = 0; i < from.length; i++) {
				float[] r = from[i];
				for (int j = 0; j < width; j++) g[base + i * width + j] += r[j];
			}
		}
	}

	public Slopes slopes() {
		return new Slopes();
	}

	/** Activations of one pass. Each thread needs its own. */
	public final class Pass {
		final float[] a1 = new float[h1], a2 = new float[h2], z1 = new float[h1], z2 = new float[h2], d1 = new float[h1], d2 = new float[h2], d3 = new float[out];
		private final int[] on = new int[Math.max(in, Math.max(h1, Math.max(h2, out)))];
		private float[] x;
		private int at;
		public final float[] y = new float[out];
	}

	public Net(int in, int h1, int h2, int out) {
		this.in = in;
		this.h1 = h1;
		this.h2 = h2;
		this.out = out;
		w1 = 0;
		b1 = in * h1;
		w2 = b1 + h1;
		b2 = w2 + h1 * h2;
		w3 = b2 + h2;
		b3 = w3 + h2 * out;
		p = new float[b3 + out];
		r1 = new float[in][h1];
		r2 = new float[h1][h2];
		r3 = new float[h2][out];
		t2 = new float[h2][h1];
		t3 = new float[out][h2];
	}

	/** @param last size of the weights of the output, small means that nothing is preferred at the beginning */
	public Net init(Rng rng, float last) {
		fill(rng, w1, in * h1, (float) (1.4 / Math.sqrt(in)));
		fill(rng, w2, h1 * h2, (float) (1.4 / Math.sqrt(h1)));
		fill(rng, w3, h2 * out, (float) (last / Math.sqrt(h2)));
		turn();
		return this;
	}

	private void fill(Rng rng, int from, int count, float size) {
		for (int i = 0; i < count; i++) p[from + i] = rng.gauss() * size;
	}

	public Pass pass() {
		return new Pass();
	}

	public Net copy() {
		return new Net(in, h1, h2, out).set(p);
	}

	public Net set(float[] from) {
		System.arraycopy(from, 0, p, 0, p.length);
		turn();
		return this;
	}

	/** Has to be called after the weights changed. */
	public void turn() {
		for (int i = 0; i < in; i++) System.arraycopy(p, w1 + i * h1, r1[i], 0, h1);
		for (int i = 0; i < h1; i++) System.arraycopy(p, w2 + i * h2, r2[i], 0, h2);
		for (int i = 0; i < h2; i++) System.arraycopy(p, w3 + i * out, r3[i], 0, out);
		for (int j = 0; j < h2; j++) for (int i = 0; i < h1; i++) t2[j][i] = r2[i][j];
		for (int j = 0; j < out; j++) for (int i = 0; i < h2; i++) t3[j][i] = r3[i][j];
	}

	private static void add(float[] to, float[] from, float by, int n) {
		for (int i = 0; i < n; i++) to[i] += from[i] * by;
	}

	/** Very close to tanh and much cheaper. */
	private static void squash(float[] z, float[] a, int n) {
		for (int i = 0; i < n; i++) {
			float x = Math.max(-3, Math.min(3, z[i])), q = x * x;
			a[i] = x * (27 + q) / (27 + 9 * q);
		}
	}

	private static void add4(float[] to, float[] p, float[] q, float[] r, float[] s, float a, float b, float c, float d, int n) {
		for (int i = 0; i < n; i++) to[i] += p[i] * a + q[i] * b + r[i] * c + s[i] * d;
	}

	/** Eight rows at once, because fetching and storing the sum is what takes the time. */
	private static void add8(float[] to, float[] p, float[] q, float[] r, float[] s, float[] t, float[] u, float[] v, float[] w, float a, float b, float c, float d, float e, float f, float g, float h, int n) {
		for (int i = 0; i < n; i++) to[i] += p[i] * a + q[i] * b + r[i] * c + s[i] * d + (t[i] * e + u[i] * f + v[i] * g + w[i] * h);
	}

	/** to = to + v * rows of w, zeros are skipped. */
	private static void times(float[] to, float[][] w, int width, float[] v, int at, int n, int[] on) {
		int k = 0;
		for (int i = 0; i < n; i++) if (v[at + i] != 0) on[k++] = i;
		int i = 0;
		for (; i + 7 < k; i += 8) {
			int a = on[i], b = on[i + 1], c = on[i + 2], d = on[i + 3], e = on[i + 4], f = on[i + 5], g = on[i + 6], h = on[i + 7];
			add8(to, w[a], w[b], w[c], w[d], w[e], w[f], w[g], w[h], v[at + a], v[at + b], v[at + c], v[at + d], v[at + e], v[at + f], v[at + g], v[at + h], width);
		}
		if (i + 3 < k) {
			int a = on[i], b = on[i + 1], c = on[i + 2], d = on[i + 3];
			add4(to, w[a], w[b], w[c], w[d], v[at + a], v[at + b], v[at + c], v[at + d], width);
			i += 4;
		}
		for (; i < k; i++) add(to, w[on[i]], v[at + on[i]], width);
	}

	/** The same for values that are practically never zero, as between the layers. */
	private static void dense(float[] to, float[][] w, int width, float[] v, int n) {
		int i = 0;
		for (; i + 7 < n; i += 8) add8(to, w[i], w[i + 1], w[i + 2], w[i + 3], w[i + 4], w[i + 5], w[i + 6], w[i + 7], v[i], v[i + 1], v[i + 2], v[i + 3], v[i + 4], v[i + 5], v[i + 6], v[i + 7], width);
		for (; i < n; i++) add(to, w[i], v[i], width);
	}

	public float[] forward(float[] x, int at, Pass s) {
		s.x = x;
		s.at = at;
		System.arraycopy(p, b1, s.z1, 0, h1);
		times(s.z1, r1, h1, x, at, in, s.on);
		squash(s.z1, s.a1, h1);
		System.arraycopy(p, b2, s.z2, 0, h2);
		dense(s.z2, r2, h2, s.a1, h1);
		squash(s.z2, s.a2, h2);
		System.arraycopy(p, b3, s.y, 0, out);
		dense(s.y, r3, out, s.a2, h2);
		return s.y;
	}

	/** Sends the slope of the loss for each output back through the last forward pass. {@link #gather} turns it into a gradient. */
	public void backward(Pass s, float[] dy) {
		java.util.Arrays.fill(s.d2, 0);
		java.util.Arrays.fill(s.d1, 0);
		System.arraycopy(dy, 0, s.d3, 0, out);
		dense(s.d2, t3, h2, dy, out);
		slope(s.z2, s.d2, h2);
		dense(s.d1, t2, h1, s.d2, h2);
		slope(s.z1, s.d1, h1);
	}

	/** How many passes {@link #gather} takes at once. */
	public static final int TOGETHER = 8;

	/** Adds the gradients of exactly eight passes. */
	public void gather(Pass[] s, Slopes g) {
		float[][] v = new float[TOGETHER][], d = new float[TOGETHER][];
		int[] at = new int[TOGETHER];
		for (int i = 0; i < TOGETHER; i++) {
			v[i] = s[i].x;
			at[i] = s[i].at;
			d[i] = s[i].d1;
		}
		rows(g.g1, h1, in, v, at, d);
		for (int i = 0; i < TOGETHER; i++) {
			v[i] = s[i].a1;
			at[i] = 0;
			d[i] = s[i].d2;
		}
		rows(g.g2, h2, h1, v, at, d);
		for (int i = 0; i < TOGETHER; i++) {
			v[i] = s[i].a2;
			d[i] = s[i].d3;
		}
		rows(g.g3, out, h2, v, at, d);
		for (int i = 0; i < TOGETHER; i++) {
			add(g.c1, s[i].d1, 1, h1);
			add(g.c2, s[i].d2, 1, h2);
			add(g.c3, s[i].d3, 1, out);
		}
	}

	private static void rows(float[][] g, int width, int n, float[][] x, int[] at, float[][] d) {
		float[] x0 = x[0], x1 = x[1], x2 = x[2], x3 = x[3], x4 = x[4], x5 = x[5], x6 = x[6], x7 = x[7];
		int a0 = at[0], a1 = at[1], a2 = at[2], a3 = at[3], a4 = at[4], a5 = at[5], a6 = at[6], a7 = at[7];
		for (int i = 0; i < n; i++) {
			float a = x0[a0 + i], b = x1[a1 + i], c = x2[a2 + i], e = x3[a3 + i], f = x4[a4 + i], h = x5[a5 + i], k = x6[a6 + i], l = x7[a7 + i];
			if (a != 0 || b != 0 || c != 0 || e != 0 || f != 0 || h != 0 || k != 0 || l != 0) add8(g[i], d[0], d[1], d[2], d[3], d[4], d[5], d[6], d[7], a, b, c, e, f, h, k, l, width);
		}
	}

	private static void slope(float[] z, float[] d, int n) {
		for (int i = 0; i < n; i++) {
			float x = Math.max(-3, Math.min(3, z[i])), q = x * x, u = (q - 9) / (q + 3);
			d[i] *= u * u / 9;
		}
	}
}
