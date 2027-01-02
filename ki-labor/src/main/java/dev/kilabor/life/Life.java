package dev.kilabor.life;

import dev.kilabor.sim.Body;

import java.util.Arrays;

/**
 * A body with hands and pockets that does nothing unless somebody presses its keys. There is no plan, no path and no
 * trick in here, only what the keys do in the game.
 */
public class Life extends Body {
	/** Ticks that one decision lasts. */
	public static final int HOLD = 3;
	private static final float[] YAW = {0, -60, -20, -5, 5, 20, 60}, PITCH = {0, -25, -6, 6, 25};
	/** The keys: where to walk, up or down, looking sideways, looking up, the two mouse buttons, what to hold, the recipe book. */
	public static final int[] KEYS = {6, 3, YAW.length, PITCH.length, 3, Thing.HELD.length + 1, Recipe.ALL.length + 1};
	public static final double REACH = 4.5;

	public final int[] bag = new int[Thing.COUNT];
	/** Everything he has ever had in his hands in this life. */
	public final int[] got = new int[Thing.COUNT];
	public final boolean[] made = new boolean[Recipe.ALL.length];
	public final int[] keys = new int[KEYS.length];
	public Thing hand;
	public float health = 20;
	public boolean dead;
	public int age, blows, kills, dug, built;
	public float taken, dealt;
	/** Blocks of a table or furnace he has put down. */
	public boolean tabled, stoked;
	/** What the crosshair is on. */
	public byte aim;
	public int ax, ay, az, fx, fy, fz;
	public double far;
	public Place.Foe foe;
	/** How much of the block under the crosshair is done. */
	public float crack;
	private int cx, cy, cz, digWait, useWait, sinceBlow, hurtWait, breath, cook;
	/** For the picture of him. */
	public int swings;
	/** What became of the last block he broke. */
	public byte broke;
	private float ty, tp;

	public void born(double x, double y, double z, float yaw) {
		place(x, y, z, yaw);
		Arrays.fill(bag, 0);
		Arrays.fill(got, 0);
		Arrays.fill(made, false);
		Arrays.fill(keys, 0);
		hand = null;
		health = 20;
		dead = tabled = stoked = false;
		age = blows = kills = dug = built = 0;
		taken = dealt = crack = 0;
		digWait = useWait = hurtWait = breath = cook = 0;
		sinceBlow = 100;
		aim = broke = 0;
		foe = null;
		ty = tp = 0;
	}

	public int has(Thing t) {
		return bag[t.ordinal()];
	}

	public void give(Thing t, int n) {
		bag[t.ordinal()] += n;
	}

	private void gain(Thing t, int n) {
		bag[t.ordinal()] += n;
		got[t.ordinal()] += n;
	}

	/** Presses the keys until the next decision. */
	public void press(int[] act, int at) {
		System.arraycopy(act, at, keys, 0, keys.length);
		forward = keys[0] == 1 || keys[0] == 5 ? 1 : keys[0] == 2 ? -1 : 0;
		strafe = keys[0] == 3 ? 1 : keys[0] == 4 ? -1 : 0;
		wantSprint = keys[0] == 5;
		if (keys[0] != 5) sprint = false;
		jump = keys[1] == 1;
		wantSneak = keys[1] == 2;
		ty = YAW[keys[2]] / HOLD;
		tp = PITCH[keys[3]] / HOLD;
		if (keys[5] > 0) {
			Thing t = Thing.HELD[keys[5] - 1];
			if (has(t) > 0) {
				if (hand != t) sinceBlow = 0;
				hand = t;
			}
		}
	}

	/** Everything that happens in a twentieth of a second. */
	public void tick(Place w) {
		age++;
		broke = 0;
		turn(ty, tp);
		if (hand != null && has(hand) <= 0) hand = null;
		if (age % HOLD == 1 && keys[6] > 0) craft(w, Recipe.ALL[keys[6] - 1]);
		if (cook > 0 && --cook % 200 == 0) gain(Thing.INGOT, 1);
		look(w);
		hands(w);
		physics(w);
		body(w);
	}

	private void craft(Place w, Recipe r) {
		if (!r.pays(bag) || r.at != 0 && !near(w, r.at)) return;
		r.pay(bag);
		made[r.ordinal()] = true;
		if (r == Recipe.SMELT) cook += 200;
		else gain(r.out, r.many);
	}

	/** Whether something like that is in the furnace right now. */
	public boolean cooks() {
		return cook > 0;
	}

	public boolean near(Place w, byte what) {
		int bx = floor(x), by = floor(y), bz = floor(z);
		for (int j = -2; j <= 3; j++) for (int i = -3; i <= 3; i++) for (int k = -3; k <= 3; k++) if (w.get(bx + i, by + j, bz + k) == what) return true;
		return false;
	}

	/** Where the crosshair ends. */
	void look(Place w) {
		double cp = Math.cos(pitch * DEG), dx = -Math.sin(yaw * DEG) * cp, dy = -Math.sin(pitch * DEG), dz = Math.cos(yaw * DEG) * cp;
		double ex = x, ey = eyeY(), ez = z;
		int px = floor(ex), py = floor(ey), pz = floor(ez), sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double ix = dx == 0 ? 1e9 : Math.abs(1 / dx), iy = dy == 0 ? 1e9 : Math.abs(1 / dy), iz = dz == 0 ? 1e9 : Math.abs(1 / dz);
		double tx = (dx > 0 ? px + 1 - ex : ex - px) * ix, ty = (dy > 0 ? py + 1 - ey : ey - py) * iy, tz = (dz > 0 ? pz + 1 - ez : ez - pz) * iz, t = 0;
		aim = 0;
		far = REACH;
		fx = fy = fz = 0;
		while (t <= REACH) {
			byte b = w.get(px, py, pz);
			if (t > 0 && (Stuff.touch(b) || b == Stuff.WATER && hand == Thing.BUCKET)) {
				aim = b;
				ax = px;
				ay = py;
				az = pz;
				far = t;
				break;
			}
			fx = fy = fz = 0;
			if (tx < ty && tx < tz) {
				px += sx;
				t = tx;
				tx += ix;
				fx = -sx;
			} else if (ty < tz) {
				py += sy;
				t = ty;
				ty += iy;
				fy = -sy;
			} else {
				pz += sz;
				t = tz;
				tz += iz;
				fz = -sz;
			}
		}
		foe = null;
		for (Place.Foe f : w.foes(this)) {
			if (f.dead()) continue;
			double d = Sight.box(ex, ey, ez, dx, dy, dz, f);
			if (d >= 0 && d < Math.min(3, far)) {
				far = d;
				foe = f;
			}
		}
		if (foe != null) aim = Stuff.MONSTER;
	}

	/** Part of a block that one tick takes, as the game works it out. */
	private float bite(Place w) {
		float hard = w.hardness(ax, ay, az);
		if (hard < 0) return 0;
		if (hard == 0) return 1;
		float tool = hand == null ? 0 : hand.pick();
		boolean rock = Stuff.rock(aim), fits = !rock || tool > 0 && (aim != Stuff.IRON || tool >= 4) && (aim != Stuff.DIAMOND || tool >= 6);
		float v = (rock && tool > 0 ? tool : 1) / hard / (fits ? 30 : 100);
		if (!ground) v /= 5;
		return v;
	}

	/** Whether the block under the crosshair would also leave something behind. */
	public boolean yields() {
		float tool = hand == null ? 0 : hand.pick();
		return !Stuff.rock(aim) || tool > 0 && (aim != Stuff.IRON || tool >= 4) && (aim != Stuff.DIAMOND || tool >= 6);
	}

	private void hands(Place w) {
		sinceBlow++;
		if (digWait > 0) digWait--;
		if (useWait > 0) useWait--;
		boolean left = keys[4] == 1, right = keys[4] == 2;
		if (left && foe != null) {
			crack = 0;
			if (age % HOLD != 1) return;
			swings++;
			float c = Math.min(1, (sinceBlow + 0.5F) / (hand == null ? 5 : hand.rest())), d = (hand == null ? 1 : hand.blow()) * (0.2F + 0.8F * c * c);
			if (!ground && vy < 0 && c > 0.9F && !sprint) d *= 1.5F;
			sinceBlow = 0;
			if (foe.hit(this, d)) {
				blows++;
				dealt += d;
				if (foe.dead()) kills++;
			}
			return;
		}
		if (left && aim != 0 && aim != Stuff.WATER) {
			if (age % 5 == 0) swings++;
			if (ax != cx || ay != cy || az != cz) {
				crack = 0;
				cx = ax;
				cy = ay;
				cz = az;
			}
			if (digWait > 0) return;
			crack += bite(w);
			if (crack < 1) return;
			crack = 0;
			digWait = 5;
			dug++;
			boolean yields = yields();
			byte what = aim;
			broke = what;
			what = w.broken(this, ax, ay, az, what);
			if (yields) switch (what) {
				case Stuff.LOG -> gain(Thing.LOG, 1);
				case Stuff.PLANKS -> gain(Thing.PLANKS, 1);
				case Stuff.GROUND -> gain(Thing.DIRT, 1);
				case Stuff.STONE -> gain(Thing.COBBLE, 1);
				case Stuff.COAL -> gain(Thing.COAL, 1);
				case Stuff.IRON -> gain(Thing.RAW, 1);
				case Stuff.DIAMOND -> gain(Thing.DIAMOND, 1);
				case Stuff.TABLE -> gain(Thing.TABLE, 1);
				case Stuff.FURNACE -> gain(Thing.FURNACE, 1);
				default -> {
				}
			}
			return;
		}
		crack = 0;
		if (!right || useWait > 0 || aim == 0 || foe != null) return;
		if (aim == Stuff.CHEST) {
			w.loot(this, ax, ay, az);
			useWait = 4;
			swings++;
			return;
		}
		if (hand == Thing.BUCKET) {
			if (aim != Stuff.WATER) return;
			w.scooped(this, ax, ay, az);
			give(Thing.BUCKET, -1);
			gain(Thing.WATER, 1);
			hand = Thing.WATER;
			useWait = 4;
			swings++;
			return;
		}
		if (hand == null || hand.block < 0 || fx == 0 && fy == 0 && fz == 0) return;
		int px = ax + fx, py = ay + fy, pz = az + fz;
		byte there = w.get(px, py, pz);
		if (there != Stuff.AIR && there != Stuff.PLANT && there != Stuff.WATER) return;
		if (hand != Thing.WATER && hits(px, py, pz)) return;
		Thing t = hand;
		w.placed(this, px, py, pz, t);
		give(t, -1);
		if (t == Thing.WATER) {
			give(Thing.BUCKET, 1);
			hand = Thing.BUCKET;
		}
		if (t == Thing.TABLE) tabled = true;
		if (t == Thing.FURNACE) stoked = true;
		built++;
		swings++;
		useWait = 4;
	}

	/** Nobody can put a block into himself. */
	private boolean hits(int px, int py, int pz) {
		double r = width / 2;
		return px < x + r && px + 1 > x - r && pz < z + r && pz + 1 > z - r && py < y + height && py + 1 > y + 1e-6;
	}

	/** Whether the world or monsters hurt him. In the real game that is up to the game. */
	protected void body(Place w) {
		if (hurtWait > 0) hurtWait--;
		if (landed > 3) hurt((float) Math.ceil(landed - 3));
		if (lava && age % 10 == 0) hurt(4);
		breath = w.get(floor(x), floor(eyeY()), floor(z)) == Stuff.WATER ? breath + 1 : 0;
		if (breath > 300 && breath % 20 == 0) hurt(2);
	}

	/** Seconds of air that are left, from 1 to 0. */
	public float air() {
		return Math.max(0, 1 - breath / 300F);
	}

	public void hurt(float much) {
		health -= much;
		taken += much;
		if (health <= 0) dead = true;
	}

	/** A blow of a monster, with a moment of peace after it. */
	public boolean struck(float much, double fromX, double fromZ) {
		if (hurtWait > 0) return false;
		hurtWait = 10;
		hurt(much);
		double dx = x - fromX, dz = z - fromZ, l = Math.max(0.01, Math.hypot(dx, dz));
		vx = vx / 2 + dx / l * 0.4;
		vz = vz / 2 + dz / l * 0.4;
		if (ground) vy = Math.min(0.4, vy / 2 + 0.4);
		return true;
	}

	/** How strong the next blow would be, 0 to 1. */
	public float charge() {
		return Math.min(1, sinceBlow / (hand == null ? 5 : hand.rest()));
	}
}
