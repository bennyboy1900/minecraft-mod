package dev.kilabor.learn;

/** The usual optimiser, with the gradient cut to a sensible length. */
public final class Adam {
	public final float[] m, v;
	public int t;

	public Adam(int size) {
		m = new float[size];
		v = new float[size];
	}

	public void step(Net net, float[] g, float rate, float longest) {
		double sum = 0;
		for (float x : g) sum += (double) x * x;
		if (!Double.isFinite(sum)) return;
		float cut = (float) Math.min(1, longest / (Math.sqrt(sum) + 1e-8));
		t++;
		float c1 = (float) (1 - Math.pow(0.9, t)), c2 = (float) (1 - Math.pow(0.999, t));
		float[] p = net.p;
		for (int i = 0; i < g.length; i++) {
			float x = g[i] * cut;
			m[i] = 0.9F * m[i] + 0.1F * x;
			v[i] = 0.999F * v[i] + 0.001F * x * x;
			p[i] -= rate * (m[i] / c1) / ((float) Math.sqrt(v[i] / c2) + 1e-5F);
		}
		net.turn();
	}
}
