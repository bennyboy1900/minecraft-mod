package dev.lockout.core;

/**
 * A flexible arm out of many short pieces, solved backwards from where its hand has to be. The pieces have weight of their own:
 * they want to lie on a clean bow between shoulder and hand, but they lag behind, swing past it and settle again.
 */
public final class Tendril {
	/** Joints, shoulder and hand included. */
	public static final int JOINTS = 15;
	/** Longest step of the calculation, in ticks. */
	private static final double STEP = 0.5;
	private static final int ROUNDS = 5;

	private final double[] at = new double[JOINTS * 3], speed = new double[JOINTS * 3], bow = new double[JOINTS * 3], old = new double[JOINTS * 3];
	private double length;
	private boolean placed;

	public double x(int joint) {
		return at[joint * 3];
	}

	public double y(int joint) {
		return at[joint * 3 + 1];
	}

	public double z(int joint) {
		return at[joint * 3 + 2];
	}

	public double length() {
		return length;
	}

	/** Folded up in one place. */
	public void rest(double x, double y, double z) {
		for (int i = 0; i < JOINTS; i++) {
			at[i * 3] = x;
			at[i * 3 + 1] = y;
			at[i * 3 + 2] = z;
		}
		java.util.Arrays.fill(speed, 0);
		length = 0;
		placed = true;
	}

	/** Everything at once somewhere else, for example through a portal or because the whole player has moved. */
	public void shift(double x, double y, double z) {
		for (int i = 0; i < JOINTS; i++) {
			at[i * 3] += x;
			at[i * 3 + 1] += y;
			at[i * 3 + 2] += z;
		}
	}

	/** Around an upright axis, as far as a body has turned. */
	public void turn(double x, double z, double angle) {
		double c = Math.cos(angle), s = Math.sin(angle);
		for (int i = 0; i < at.length; i += 3) {
			double a = at[i] - x, b = at[i + 2] - z;
			at[i] = x + a * c - b * s;
			at[i + 2] = z + a * s + b * c;
		}
	}

	/**
	 * @param ticks how much time has passed
	 * @param root  the shoulder
	 * @param out   the way the arm leaves the shoulder, as long as 1
	 * @param tip   the hand
	 * @param in    the way the hand points, as long as 1
	 * @param want  how long the arm should be; never shorter than the way to the hand
	 * @param avoid middle of a ball no piece may be in, and its radius, or null
	 */
	public void move(double ticks, double[] root, double[] out, double[] tip, double[] in, double want, double[] avoid) {
		if (!placed) rest(root[0], root[1], root[2]);
		double far = Math.sqrt(sq(tip[0] - root[0]) + sq(tip[1] - root[1]) + sq(tip[2] - root[2]));
		length = Math.max(want, far * 1.002 + 1e-4);
		curve(root, out, tip, in);
		int steps = Math.clamp((int) Math.ceil(ticks / STEP), 1, 8);
		double dt = Math.min(ticks, STEP * 8) / steps;
		for (int s = 0; s < steps && dt > 1e-6; s++) {
			System.arraycopy(at, 0, old, 0, at.length);
			double keep = Math.exp(-dt * 0.55), pull = 1 - Math.exp(-dt * 0.95);
			for (int i = 3; i < at.length - 3; i++) {
				speed[i] *= keep;
				at[i] += speed[i] * dt;
				at[i] += (bow[i] - at[i]) * pull;
			}
			if (avoid != null) outside(avoid);
			solve(root, tip);
			for (int i = 0; i < at.length; i++) speed[i] = Math.clamp((at[i] - old[i]) / dt, -3, 3);
		}
	}

	private static double sq(double a) {
		return a * a;
	}

	/** A bow that leaves the shoulder and reaches the hand in the right direction and is exactly as long as the arm. */
	private void curve(double[] root, double[] out, double[] tip, double[] in) {
		double low = 0, high = length * 2.2;
		for (int k = 0; k < 9; k++) {
			double mid = (low + high) / 2;
			bend(root, out, tip, in, mid);
			double sum = 0;
			for (int i = 1; i < JOINTS; i++) sum += Math.sqrt(sq(bow[i * 3] - bow[i * 3 - 3]) + sq(bow[i * 3 + 1] - bow[i * 3 - 2]) + sq(bow[i * 3 + 2] - bow[i * 3 - 1]));
			if (sum > length) high = mid;
			else low = mid;
		}
		bend(root, out, tip, in, low);
	}

	private void bend(double[] root, double[] out, double[] tip, double[] in, double handle) {
		for (int i = 0; i < JOINTS; i++) {
			double t = i / (JOINTS - 1.0), u = 1 - t, a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
			for (int k = 0; k < 3; k++) bow[i * 3 + k] = a * root[k] + b * (root[k] + out[k] * handle) + c * (tip[k] - in[k] * handle * 0.7) + d * tip[k];
		}
	}

	private void outside(double[] ball) {
		for (int i = 1; i < JOINTS - 1; i++) {
			double x = at[i * 3] - ball[0], y = at[i * 3 + 1] - ball[1], z = at[i * 3 + 2] - ball[2], d = Math.sqrt(x * x + y * y + z * z);
			if (d >= ball[3] || d < 1e-6) continue;
			double k = ball[3] / d;
			at[i * 3] = ball[0] + x * k;
			at[i * 3 + 1] = ball[1] + y * k;
			at[i * 3 + 2] = ball[2] + z * k;
		}
	}

	/** Forward and backward along the arm until every piece has its length again. */
	private void solve(double[] root, double[] tip) {
		double piece = length / (JOINTS - 1);
		for (int r = 0; r < ROUNDS; r++) {
			set(JOINTS - 1, tip);
			for (int i = JOINTS - 2; i >= 0; i--) hold(i, i + 1, piece);
			set(0, root);
			for (int i = 1; i < JOINTS; i++) hold(i, i - 1, piece);
		}
		// What is left over is spread over all pieces, so that the hand is exactly where it belongs.
		for (int k = 0; k < 3; k++) {
			double miss = tip[k] - at[(JOINTS - 1) * 3 + k];
			for (int i = 1; i < JOINTS; i++) at[i * 3 + k] += miss * i / (JOINTS - 1);
		}
	}

	private void set(int joint, double[] to) {
		System.arraycopy(to, 0, at, joint * 3, 3);
	}

	private void hold(int joint, int by, double piece) {
		int i = joint * 3, j = by * 3;
		double x = at[i] - at[j], y = at[i + 1] - at[j + 1], z = at[i + 2] - at[j + 2], d = Math.sqrt(x * x + y * y + z * z);
		if (d < 1e-9) {
			y = d = 1e-9;
		}
		double k = piece / d;
		at[i] = at[j] + x * k;
		at[i + 1] = at[j + 1] + y * k;
		at[i + 2] = at[j + 2] + z * k;
	}
}
