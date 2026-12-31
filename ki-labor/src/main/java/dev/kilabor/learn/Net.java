package dev.kilabor.learn;

/**
 * Fully connected network with two hidden layers. All weights lie in one array, which makes copying, saving and
 * averaging trivial. The inner loops only ever add a scaled row to another row, because that is the form the JIT
 * turns into vector instructions without any special flags.
 */
public final class Net {
	public final int in, h1, h2, out;
	private final int w1, b1, w2, b2, w3, b3;
	public final float[] p;
	/** The same weights the other way round, for the way back. */
	private final float[] t2, t3;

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
		t2 = new float[h1 * h2];
		t3 = new float[h2 * out];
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
		for (int i = 0; i < h1; i++) for (int j = 0; j < h2; j++) t2[j * h1 + i] = p[w2 + i * h2 + j];
		for (int i = 0; i < h2; i++) for (int j = 0; j < out; j++) t3[j * h2 + i] = p[w3 + i * out + j];
	}

	private static void add(float[] to, int ti, float[] from, int fi, float by, int n) {
		for (int i = 0; i < n; i++) to[ti + i] += from[fi + i] * by;
	}

	/** Very close to tanh and much cheaper. */
	private static void squash(float[] z, float[] a, int n) {
		for (int i = 0; i < n; i++) {
			float x = Math.max(-3, Math.min(3, z[i])), q = x * x;
			a[i] = x * (27 + q) / (27 + 9 * q);
		}
	}

	/** Four rows at once, because fetching and storing the sum is what takes the time. */
	private static void add4(float[] to, int ti, float[] w, int f0, int f1, int f2, int f3, float a, float b, float c, float d, int n) {
		for (int i = 0; i < n; i++) to[ti + i] += w[f0 + i] * a + w[f1 + i] * b + w[f2 + i] * c + w[f3 + i] * d;
	}

	/** to = to + v * rows of w, zeros are skipped. */
	private static void times(float[] to, float[] w, int base, int width, float[] v, int at, int n, int[] on) {
		int k = 0;
		for (int i = 0; i < n; i++) if (v[at + i] != 0) on[k++] = i;
		int i = 0;
		for (; i + 3 < k; i += 4) {
			int p = on[i], q = on[i + 1], r = on[i + 2], s = on[i + 3];
			add4(to, 0, w, base + p * width, base + q * width, base + r * width, base + s * width, v[at + p], v[at + q], v[at + r], v[at + s], width);
		}
		for (; i < k; i++) add(to, 0, w, base + on[i] * width, v[at + on[i]], width);
	}

	public float[] forward(float[] x, int at, Pass s) {
		s.x = x;
		s.at = at;
		System.arraycopy(p, b1, s.z1, 0, h1);
		times(s.z1, p, w1, h1, x, at, in, s.on);
		squash(s.z1, s.a1, h1);
		System.arraycopy(p, b2, s.z2, 0, h2);
		times(s.z2, p, w2, h2, s.a1, 0, h1, s.on);
		squash(s.z2, s.a2, h2);
		System.arraycopy(p, b3, s.y, 0, out);
		times(s.y, p, w3, out, s.a2, 0, h2, s.on);
		return s.y;
	}

	/** Sends the slope of the loss for each output back through the last forward pass. {@link #gather} turns it into a gradient. */
	public void backward(Pass s, float[] dy) {
		java.util.Arrays.fill(s.d2, 0);
		java.util.Arrays.fill(s.d1, 0);
		System.arraycopy(dy, 0, s.d3, 0, out);
		times(s.d2, t3, 0, h2, dy, 0, out, s.on);
		slope(s.z2, s.d2, h2);
		times(s.d1, t2, 0, h1, s.d2, 0, h2, s.on);
		slope(s.z1, s.d1, h1);
	}

	/** Adds the gradients of exactly four passes. */
	public void gather(Pass[] s, float[] g) {
		rows(g, w1, h1, in, s[0].x, s[0].at, s[1].x, s[1].at, s[2].x, s[2].at, s[3].x, s[3].at, s[0].d1, s[1].d1, s[2].d1, s[3].d1);
		rows(g, w2, h2, h1, s[0].a1, 0, s[1].a1, 0, s[2].a1, 0, s[3].a1, 0, s[0].d2, s[1].d2, s[2].d2, s[3].d2);
		rows(g, w3, out, h2, s[0].a2, 0, s[1].a2, 0, s[2].a2, 0, s[3].a2, 0, s[0].d3, s[1].d3, s[2].d3, s[3].d3);
		for (int i = 0; i < 4; i++) {
			add(g, b1, s[i].d1, 0, 1, h1);
			add(g, b2, s[i].d2, 0, 1, h2);
			add(g, b3, s[i].d3, 0, 1, out);
		}
	}

	private static void rows(float[] g, int base, int width, int n, float[] x0, int a0, float[] x1, int a1, float[] x2, int a2, float[] x3, int a3, float[] d0, float[] d1, float[] d2, float[] d3) {
		for (int i = 0; i < n; i++) {
			float a = x0[a0 + i], b = x1[a1 + i], c = x2[a2 + i], d = x3[a3 + i];
			if (a != 0 || b != 0 || c != 0 || d != 0) mix(g, base + i * width, d0, a, d1, b, d2, c, d3, d, width);
		}
	}

	private static void mix(float[] g, int at, float[] d0, float a, float[] d1, float b, float[] d2, float c, float[] d3, float d, int n) {
		for (int i = 0; i < n; i++) g[at + i] += d0[i] * a + d1[i] * b + d2[i] * c + d3[i] * d;
	}

	private static void slope(float[] z, float[] d, int n) {
		for (int i = 0; i < n; i++) {
			float x = Math.max(-3, Math.min(3, z[i])), q = x * x, u = (q - 9) / (q + 3);
			d[i] *= u * u / 9;
		}
	}
}
