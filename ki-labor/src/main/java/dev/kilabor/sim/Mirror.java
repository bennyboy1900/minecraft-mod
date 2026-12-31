package dev.kilabor.sim;

/**
 * What a bot would have seen and done if left and right were swapped. A trick that works to the right works to the left
 * as well, so every experience counts twice.
 */
public final class Mirror {
	private static final int[] FROM = new int[Senses.SIZE];
	private static final boolean[] MINUS = new boolean[Senses.SIZE];

	static {
		for (int i = 0; i < FROM.length; i++) FROM[i] = i;
		minus(0, 1);
		int blocks = Senses.SELF + 4;
		for (int f = 0; f < 7; f++) for (int y = 0; y < 5; y++) swap(blocks + f * 15 + y, blocks + f * 15 + 10 + y);
		swap(blocks + 105 + 7, blocks + 105 + 8);
		int at = Senses.SELF + Senses.BLOCKS;
		minus(at, 1, 4, 7);
		at += Senses.TASK;
		for (int k = 0; k < 2; k++, at += Senses.FOE) minus(at, 2, 6, 7, 12);
		minus(at, 2);
		at += Senses.FRIEND;
		minus(at, 2, 5);
		minus(Senses.SIZE - 12, 2, 4);
	}

	private Mirror() {
	}

	private static void swap(int a, int b) {
		FROM[a] = b;
		FROM[b] = a;
	}

	private static void minus(int at, int... which) {
		for (int w : which) MINUS[at + w] = true;
	}

	public static void senses(float[] x, int at, float[] to) {
		for (int i = 0; i < to.length; i++) {
			float v = x[at + FROM[i]];
			to[i] = MINUS[i] ? -v : v;
		}
	}

	/** Which option of a choice is the same one on the other side. */
	public static int act(int head, int option) {
		return head == 1 || head == 5 ? Act.HEADS[head] - 1 - option : option;
	}
}
