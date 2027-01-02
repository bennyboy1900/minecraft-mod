package dev.kilabor.life;

import dev.kilabor.learn.Rng;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A small practice world, different every time: hills, trees, ponds, caves and ores, or a course for one single skill. */
public final class Patch implements Place {
	public static final int W = 40, H = 48;
	private final byte[] cells = new byte[W * W * H];
	private final int[] top = new int[W * W];
	public final List<Ghoul> ghouls = new ArrayList<>();
	/** Where to go, or NaN. */
	public double gx, gy, gz;
	/** Where the bot begins. */
	public double sx, sy, sz;
	public float face;
	/** The border can be seen. Otherwise it only stops. */
	private boolean fence;
	/** Falling below that is the end. */
	public int pit;
	/** Counts up with every change, for whoever shows this world. */
	public int version;
	private int lootSeed;
	/** Somebody will need everything that can be found here, and not only for one task. */
	private boolean whole;

	@Override
	public byte get(int x, int y, int z) {
		if ((x | z) < 0 || x >= W || z >= W || y < 0) return WALL;
		return y >= H ? AIR : cells[(y * W + z) * W + x];
	}

	@Override
	public byte seen(int x, int y, int z) {
		if ((x | z) < 0 || x >= W || z >= W || y < 0) return fence ? WALL : AIR;
		return y >= H ? AIR : cells[(y * W + z) * W + x];
	}

	@Override
	public void set(int x, int y, int z, byte b) {
		if ((x | y | z) < 0 || x >= W || z >= W || y >= H) return;
		cells[(y * W + z) * W + x] = b;
		version++;
	}

	@Override
	public byte broken(Life who, int x, int y, int z, byte what) {
		set(x, y, z, AIR);
		if (get(x, y + 1, z) == Stuff.PLANT) set(x, y + 1, z, AIR);
		return what;
	}

	@Override
	public List<? extends Foe> foes(Life who) {
		return ghouls;
	}

	@Override
	public void loot(Life who, int x, int y, int z) {
		set(x, y, z, Stuff.PLANKS);
		Rng r = new Rng(lootSeed * 31L + x * 91L + z);
		Thing[] in = {Thing.LOG, Thing.PLANKS, Thing.STICK, Thing.COAL, Thing.RAW, Thing.INGOT, Thing.WOOD_PICK, Thing.STONE_PICK, Thing.STONE_SWORD, Thing.COBBLE};
		for (int i = 0; i < 3; i++) {
			Thing t = in[r.below(in.length)];
			int n = t.pick() > 0 || t.blow() > 1 ? 1 : 1 + r.below(4);
			who.give(t, n);
			who.got[t.ordinal()] += n;
		}
	}

	/** Only to look at. */
	public byte[] cells() {
		return cells;
	}

	private int ground(int x, int z) {
		return top[z * W + x];
	}

	private void begin(Rng r) {
		Arrays.fill(cells, AIR);
		ghouls.clear();
		gx = gy = gz = Double.NaN;
		pit = -5;
		fence = r.chance(0.3);
		lootSeed = r.below(1 << 20);
	}

	/** Makes the world for a task. @param hard from 0, where it is almost done already, to 1 */
	public void make(Task t, boolean run, float hard, Rng r, Life b) {
		whole = run;
		begin(r);
		face = r.range(-180, 180);
		switch (t) {
			case WALK -> walk(hard, r);
			case JUMP -> jump(hard, r);
			case FIGHT -> fight(hard, r);
			case BUILD -> build(hard, r);
			case WATER -> water(hard, r);
			default -> wild(t, hard, r);
		}
		b.born(sx, sy, sz, face);
		if (t.step >= 0) pack(t, hard, r, b);
		switch (t) {
			case BUILD -> b.give(r.chance(0.5) ? Thing.COBBLE : r.chance(0.5) ? Thing.DIRT : Thing.PLANKS, 24);
			case WATER -> {
				b.give(Thing.WATER, 1);
				if (hard < 0.5F || r.chance(0.5)) b.hand = Thing.WATER;
				b.pitch = r.range(90 - 130 * hard, 90);
			}
			case FIGHT -> {
				if (r.chance(0.7)) {
					Thing s = r.chance(0.5) ? Thing.WOOD_SWORD : Thing.STONE_SWORD;
					b.give(s, 1);
					if (r.chance(1 - hard)) b.hand = s;
				}
			}
			default -> {
			}
		}
		System.arraycopy(b.bag, 0, b.got, 0, b.bag.length);
	}

	private void land(Rng r, float rough, int dirt) {
		int n = 7;
		float[] a = new float[n * n], c = new float[n * n];
		for (int i = 0; i < a.length; i++) {
			a[i] = r.unit();
			c[i] = r.unit();
		}
		for (int z = 0; z < W; z++) for (int x = 0; x < W; x++) {
			float u = x / 7F, v = z / 7F;
			int i = (int) u, j = (int) v;
			u -= i;
			v -= j;
			u = u * u * (3 - 2 * u);
			v = v * v * (3 - 2 * v);
			int k = j * n + i;
			float h = (a[k] * (1 - u) + a[k + 1] * u) * (1 - v) + (a[k + n] * (1 - u) + a[k + n + 1] * u) * v, s = (c[k] * (1 - u) + c[k + 1] * u) * (1 - v) + (c[k + n] * (1 - u) + c[k + n + 1] * u) * v;
			int y = 14 + Math.round((h - 0.5F) * rough), deep = s > 0.72F ? 0 : dirt;
			top[z * W + x] = y;
			for (int q = 0; q < y; q++) cells[(q * W + z) * W + x] = q == 0 ? WALL : q < y - deep ? Stuff.STONE : Stuff.GROUND;
		}
	}

	private void tree(Rng r, int x, int z) {
		int y = ground(x, z), h = 4 + r.below(3);
		if (get(x, y, z) != AIR) return;
		for (int j = h - 2; j <= h + 1; j++) {
			int q = j > h - 1 ? 1 : 2;
			for (int i = -q; i <= q; i++) for (int k = -q; k <= q; k++)
				if ((Math.abs(i) < q || Math.abs(k) < q || r.chance(0.5)) && get(x + i, y + j, z + k) == AIR) set(x + i, y + j, z + k, Stuff.LEAVES);
		}
		for (int j = 0; j < h; j++) set(x, y + j, z, Stuff.LOG);
	}

	private void decorate(Rng r, int trees) {
		if (r.chance(0.4)) {
			int px = 6 + r.below(W - 12), pz = 6 + r.below(W - 12), q = 2 + r.below(3), low = 99;
			for (int i = -q; i <= q; i++) for (int k = -q; k <= q; k++) low = Math.min(low, ground(px + i, pz + k));
			for (int i = -q; i <= q; i++) for (int k = -q; k <= q; k++) if (i * i + k * k <= q * q + 1) {
				for (int y = low - 2; y < H && y < low + 20; y++) set(px + i, y, pz + k, y < low ? WATER : AIR);
				top[(pz + k) * W + px + i] = low;
			}
		}
		for (int i = 0; i < trees; i++) {
			int x = 3 + r.below(W - 6), z = 3 + r.below(W - 6);
			if (Stuff.solid(get(x, ground(x, z) - 1, z))) tree(r, x, z);
		}
		for (int i = r.below(120); i > 0; i--) {
			int x = r.below(W), z = r.below(W), y = ground(x, z);
			if (get(x, y, z) == AIR && get(x, y - 1, z) == Stuff.GROUND) set(x, y, z, Stuff.PLANT);
		}
		if (r.chance(0.25)) {
			int x = 3 + r.below(W - 6), z = 3 + r.below(W - 6), y = ground(x, z);
			if (get(x, y, z) == AIR) set(x, y, z, Stuff.CHEST);
		}
	}

	private void hole(double x, double y, double z, double q) {
		for (int j = (int) (y - q); j <= y + q; j++) for (int k = (int) (z - q); k <= z + q; k++) for (int i = (int) (x - q); i <= x + q; i++)
			if (j > 1 && (i + 0.5 - x) * (i + 0.5 - x) + (j + 0.5 - y) * (j + 0.5 - y) * 1.3 + (k + 0.5 - z) * (k + 0.5 - z) < q * q && get(i, j, k) != WALL && get(i, j, k) != WATER) set(i, j, k, AIR);
	}

	private void caves(Rng r, int many) {
		for (int c = 0; c < many; c++) {
			double x = r.range(6, W - 6), z = r.range(6, W - 6), y = ground((int) x, (int) z) + 1, a = r.range(0, 6.28F), down = -0.45;
			for (int i = 0; i < 45; i++) {
				hole(x, y, z, r.range(1.5F, 2.3F));
				a += r.range(-0.5F, 0.5F);
				x = Math.clamp(x + Math.cos(a), 3, W - 3);
				z = Math.clamp(z + Math.sin(a), 3, W - 3);
				y = Math.max(4, y + down + r.range(-0.3F, 0.3F));
				if (y < 6) down = 0.05;
			}
		}
		for (int z = 0; z < W; z++) for (int x = 0; x < W; x++) {
			int y = ground(x, z);
			while (y > 1 && get(x, y - 1, z) == AIR) y--;
			top[z * W + x] = y;
		}
	}

	private void ore(Rng r, byte what, int many, int size, boolean open) {
		for (int i = 0, tries = 0; i < many && tries < 4000; tries++) {
			int x = 1 + r.below(W - 2), y = 2 + r.below(18), z = 1 + r.below(W - 2);
			if (get(x, y, z) != Stuff.STONE || open && get(x + 1, y, z) != 0 && get(x - 1, y, z) != 0 && get(x, y + 1, z) != 0 && get(x, y - 1, z) != 0 && get(x, y, z + 1) != 0 && get(x, y, z - 1) != 0) continue;
			i++;
			for (int j = 0; j < size; j++) {
				if (get(x, y, z) == Stuff.STONE) set(x, y, z, what);
				switch (r.below(6)) {
					case 0 -> x++;
					case 1 -> x--;
					case 2 -> y = Math.max(2, y - 1);
					case 3 -> y++;
					case 4 -> z++;
					default -> z--;
				}
			}
		}
	}

	private boolean bare(int x, int y, int z) {
		return get(x + 1, y, z) == AIR || get(x - 1, y, z) == AIR || get(x, y + 1, z) == AIR || get(x, y, z + 1) == AIR || get(x, y, z - 1) == AIR;
	}

	private boolean stand(int x, int z) {
		int y = ground(x, z);
		return y > 1 && Stuff.solid(get(x, y - 1, z)) && get(x, y - 1, z) != Stuff.LEAVES && !Stuff.solid(get(x, y, z)) && !Stuff.solid(get(x, y + 1, z)) && get(x, y, z) != WATER;
	}

	private void start(Rng r) {
		for (int i = 0; i < 500; i++) {
			int x = 3 + r.below(W - 6), z = 3 + r.below(W - 6);
			if (!stand(x, z)) continue;
			sx = x + 0.5;
			sy = ground(x, z);
			sz = z + 0.5;
			return;
		}
		sx = sz = W / 2 + 0.5;
		sy = H - 10;
	}

	/** Puts the start so that the wanted block is as near as the difficulty says. */
	private void near(Rng r, byte what, float hard) {
		if (r.chance(hard * hard)) {
			start(r);
			return;
		}
		int q = 2 + Math.round(hard * 14), off = r.below(cells.length);
		for (int i = 0; i < cells.length; i++) {
			int at = (int) ((off + i * 7919L) % cells.length);
			if (cells[at] != what) continue;
			int x = at % W, z = at / W % W, y = at / W / W;
			// For a start it is something one can see.
			if (i < cells.length / 2 && hard < 0.5F && !bare(x, y, z)) continue;
			for (int t = 0; t < 12; t++) {
				int px = x + r.below(2 * q + 1) - q, pz = z + r.below(2 * q + 1) - q;
				if (px < 1 || pz < 1 || px >= W - 1 || pz >= W - 1 || px == x && pz == z) continue;
				for (int py = Math.min(H - 3, y + 2); py > Math.max(1, y - 3); py--) {
					if (!Stuff.solid(get(px, py - 1, pz)) || get(px, py - 1, pz) == Stuff.LEAVES || get(px, py, pz) != 0 || get(px, py + 1, pz) != 0) continue;
					sx = px + 0.5;
					sy = py;
					sz = pz + 0.5;
					face = (float) (Math.atan2(-(x - px), z - pz) / dev.kilabor.sim.Body.DEG) + r.range(-1, 1) * 180 * Math.min(1, hard * 1.5F);
					return;
				}
			}
		}
		start(r);
	}

	/** The world of a whole run. */
	private void wild(Task t, float hard, Rng r) {
		boolean deep = whole || t == Task.IRON || t == Task.DIAMOND;
		land(r, t == Task.WOOD && hard < 0.3F ? 2 : r.range(2, 14), 1 + r.below(3));
		if (deep || r.chance(0.6)) caves(r, 2 + r.below(4));
		ore(r, Stuff.COAL, 8, 6, false);
		ore(r, Stuff.IRON, t == Task.IRON ? Math.round(30 - 12 * hard) : whole ? 18 : 14, 5, r.chance(0.7));
		if (t == Task.DIAMOND) ore(r, Stuff.DIAMOND, Math.round(24 - 18 * hard), 4, r.chance(0.7));
		else ore(r, Stuff.DIAMOND, whole ? 7 : 4, 4, whole && r.chance(0.7));
		decorate(r, t == Task.WOOD ? 14 - Math.round(8 * hard) : 4 + r.below(8));
		switch (t) {
			case WOOD -> near(r, Stuff.LOG, hard);
			case STONE -> near(r, Stuff.STONE, hard);
			case IRON -> near(r, Stuff.IRON, hard);
			case DIAMOND -> near(r, Stuff.DIAMOND, hard);
			default -> start(r);
		}
		if (hard > 0.5F && r.chance(0.2)) ghoul(r, 20, 1, 3, 8, 14);
	}

	/** Puts something down next to the start. */
	private void beside(Rng r, byte what) {
		int x = (int) sx, y = (int) sy, z = (int) sz;
		for (int i = 0; i < 40; i++) {
			int px = x + r.below(5) - 2, pz = z + r.below(5) - 2, py = y + r.below(3) - 1;
			if (px == x && pz == z || Stuff.solid(get(px, py, pz)) || !Stuff.solid(get(px, py - 1, pz))) continue;
			set(px, py, pz, what);
			return;
		}
	}

	/** What somebody who has come this far would have in the pockets. */
	private void pack(Task t, float hard, Rng r, Life b) {
		int s = t.step;
		if (s == 0) return;
		boolean raw = r.chance(hard);
		b.give(Thing.LOG, raw || t == Task.TABLE && r.chance(0.5) ? 2 + r.below(4) : r.below(2));
		if (!raw) b.give(Thing.PLANKS, 5 + r.below(8));
		if (r.chance(1 - hard * 0.7)) b.give(Thing.STICK, 2 + r.below(3));
		boolean table = t == Task.WOOD_PICK || t == Task.STONE_PICK || t == Task.FURNACE || t == Task.IRON_PICK;
		if (table && !r.chance(hard * 0.4)) beside(r, Stuff.TABLE);
		else if (table && r.chance(0.5)) b.give(Thing.TABLE, 1);
		if (s >= 3) b.give(Thing.WOOD_PICK, 1);
		if (t == Task.STONE && r.chance(1 - hard)) b.hand = Thing.WOOD_PICK;
		if (s >= 4) b.give(Thing.COBBLE, t == Task.FURNACE && r.chance(hard * 0.4) ? 3 + r.below(6) : 8 + r.below(12));
		if (s >= 5) b.give(Thing.STONE_PICK, 1);
		if (t == Task.IRON && r.chance(1 - hard)) b.hand = Thing.STONE_PICK;
		if (r.chance(0.5)) b.give(Thing.DIRT, r.below(8));
		if (s >= 4 && r.chance(0.4)) b.give(Thing.COAL, 1 + r.below(5));
		if (s == 6 || s == 7) b.give(Thing.RAW, 3 + r.below(3));
		if (s == 7) {
			if (r.chance(hard * 0.3)) b.give(Thing.FURNACE, 1);
			else beside(r, Stuff.FURNACE);
		}
		if (s == 8) b.give(Thing.INGOT, 3 + r.below(2));
		if (s >= 9) b.give(Thing.IRON_PICK, 1);
		if (t == Task.DIAMOND && r.chance(1 - hard)) b.hand = Thing.IRON_PICK;
	}

	private void ghoul(Rng r, float health, float pace, float fist, double from, double to) {
		for (int i = 0; i < 30; i++) {
			double a = r.range(0, 6.28F), d = r.range((float) from, (float) to);
			int x = (int) (sx + Math.cos(a) * d), z = (int) (sz + Math.sin(a) * d);
			if (x < 1 || z < 1 || x >= W - 1 || z >= W - 1 || !stand(x, z)) continue;
			ghouls.add(new Ghoul().born(x + 0.5, ground(x, z), z + 0.5, health, pace, fist));
			return;
		}
	}

	private void walk(float hard, Rng r) {
		land(r, hard * 12, 2);
		if (hard > 0.3F) decorate(r, Math.round(hard * 12));
		start(r);
		for (int i = 0; i < 300; i++) {
			double a = r.range(0, 6.28F), d = 3 + hard * r.range(4, 26);
			int x = (int) (sx + Math.cos(a) * d), z = (int) (sz + Math.sin(a) * d);
			if (x < 1 || z < 1 || x >= W - 1 || z >= W - 1 || !stand(x, z)) continue;
			aimAt(x, ground(x, z), z, r, hard);
			return;
		}
		aimAt((int) sx, (int) sy, (int) sz, r, hard);
	}

	private void aimAt(int x, int y, int z, Rng r, float hard) {
		gx = x + 0.5;
		gy = y;
		gz = z + 0.5;
		// The block below the goal shines, so it can be seen as well.
		set(x, y - 1, z, GOAL);
		face = (float) (Math.atan2(-(gx - sx), gz - sz) / dev.kilabor.sim.Body.DEG) + r.range(-1, 1) * 180 * Math.min(1, hard * 2);
	}

	private void plate(int x, int y, int z, int q, byte b) {
		for (int i = -q; i <= q; i++) for (int k = -q; k <= q; k++) set(x + i, y, z + k, b);
	}

	private void jump(float hard, Rng r) {
		int y = 10, x = W / 2 + r.below(7) - 3, z = 4, q = hard < 0.7F ? 1 : r.below(2);
		plate(x, y, z, 1, Stuff.STONE);
		sx = x + 0.5;
		sy = y + 1;
		sz = z + 0.5;
		pit = y - 4;
		int n = 1 + Math.round(hard * 4);
		for (int i = 0; i < n; i++) {
			int gap = 1 + r.below(1 + Math.round(hard * 2)), up = gap < 3 && r.chance(hard) ? r.below(3) - 1 : 0;
			z += gap + 1 + q + (i == 0 ? 1 : q);
			x = Math.clamp(x + r.below(3) - 1, 3, W - 4);
			y += up;
			if (z > W - 3) break;
			plate(x, y, z, q, r.chance(0.5) ? Stuff.STONE : Stuff.GROUND);
			gx = x;
			gy = y + 1;
			gz = z;
		}
		turned(r);
		aimAt((int) gx, (int) gy, (int) gz, r, hard * 0.5F);
	}

	/** Not every course leads the same way. */
	private void turned(Rng r) {
		if (r.chance(0.5)) return;
		for (int y = 0; y < H; y++) for (int z = 0; z < W; z++) for (int x = 0; x < z; x++) {
			int a = (y * W + z) * W + x, b = (y * W + x) * W + z;
			byte t = cells[a];
			cells[a] = cells[b];
			cells[b] = t;
		}
		double t = sx;
		sx = sz;
		sz = t;
		t = gx;
		gx = gz;
		gz = t;
	}

	private void fight(float hard, Rng r) {
		land(r, hard * 5, 2);
		if (hard > 0.5F) decorate(r, 3);
		start(r);
		int n = hard > 0.6F ? 1 + r.below(3) : 1;
		for (int i = 0; i < n; i++) ghoul(r, 2 + 18 * Math.min(1, hard * 1.6F), 0.5F + 0.5F * Math.min(1, hard * 2), 1 + 2 * Math.min(1, hard * 1.5F), 2.5 + hard * 3, 4 + hard * 12);
		if (ghouls.isEmpty()) ghoul(r, 20, 1, 3, 1, 20);
		if (!ghouls.isEmpty()) {
			Ghoul g = ghouls.getFirst();
			face = (float) (Math.atan2(-(g.x - sx), g.z - sz) / dev.kilabor.sim.Body.DEG) + r.range(-1, 1) * 180 * Math.min(1, hard * 2);
		}
	}

	private void build(float hard, Rng r) {
		int x = W / 2, z = 6;
		if (r.chance(0.5)) {
			// Across a gap that nobody can jump.
			int y = 10, gap = 1 + Math.round(hard * r.range(4, 10));
			plate(x, y, z, 2, Stuff.STONE);
			plate(x, y, z + 5 + gap, 2, Stuff.STONE);
			pit = y - 4;
			sx = x + 0.5;
			sy = y + 1;
			sz = z + 1.5;
			gx = x + r.below(3) - 1;
			gy = y + 1;
			gz = z + 4 + gap;
		} else {
			// Onto a tower that nobody can climb.
			int y = 6, up = 1 + Math.round(hard * r.range(1, 7));
			for (int k = 0; k < W; k++) for (int i = 0; i < W; i++) set(i, y - 1, k, Stuff.GROUND);
			sx = x + 0.5;
			sy = y;
			sz = z + 0.5;
			z += 4 + r.below(4);
			for (int j = 0; j < up; j++) plate(x, y + j, z, 1, Stuff.WALL);
			gx = x;
			gy = y + up;
			gz = z;
		}
		turned(r);
		aimAt((int) gx, (int) gy, (int) gz, r, hard * 0.4F);
	}

	private void water(float hard, Rng r) {
		land(r, hard * 6, 2);
		for (int i = 0; i < W * W; i++) top[i] = Math.max(2, top[i] - 9);
		byte[] old = cells.clone();
		for (int y = 0; y < H; y++) for (int i = 0; i < W * W; i++) cells[y * W * W + i] = y == 0 ? WALL : y + 9 < H ? old[(y + 9) * W * W + i] : AIR;
		start(r);
		sy += 5 + hard * r.range(5, 34);
	}
}
