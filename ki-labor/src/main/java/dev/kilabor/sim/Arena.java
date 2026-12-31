package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

import java.util.ArrayList;
import java.util.List;

/** The place where something happens: blocks, fighters and arrows. What happens in it is up to the {@link Env}. */
public class Arena {
	public static final class Hit {
		public boolean hit;
		public int x, y, z, nx, ny, nz;
		public double dist;
	}

	public Grid grid;
	public final List<Fighter> fighters = new ArrayList<>();
	public final List<Arrow> arrows = new ArrayList<>();
	public final List<Cart> carts = new ArrayList<>();
	/** Where rails lie, x, y and z. */
	public final List<int[]> rails = new ArrayList<>();
	public final Rng rng;
	private final Hit look = new Hit();
	/** Told about everything that has to be shown in a real world, null in the fast simulation. */
	public Watcher watcher;
	public Env env;

	public interface Watcher {
		default void hurt(Fighter who, Fighter by, float amount) {
		}

		default void shot(Arrow arrow) {
		}

		default void rail(int x, int y, int z) {
		}

		default void cart(Cart cart) {
		}

		default void burst(double x, double y, double z, Burst kind) {
		}
	}

	public enum Burst {WIND, SMASH, TNT}

	public Arena(Grid grid, Rng rng) {
		this.grid = grid;
		this.rng = rng;
	}

	public void hurt(Fighter who, Fighter by, float amount) {
		if (env != null) env.hurt(who, by, amount);
		if (watcher != null) watcher.hurt(who, by, amount);
	}

	public void died(Fighter who, Fighter by) {
		if (env != null) env.died(who, by);
	}

	void built(Fighter who, int x, int y, int z) {
		if (env != null) env.built(who, x, y, z);
	}

	void poured(Fighter who, int x, int y, int z) {
	}

	public void arrow(Fighter by, double x, double y, double z, double dx, double dy, double dz, float speed, float power) {
		launch(new Arrow(), by, x, y, z, dx, dy, dz, speed, power);
	}

	void launch(Arrow a, Fighter by, double x, double y, double z, double dx, double dy, double dz, float speed, float power) {
		a.by = by;
		a.x = x;
		a.y = y;
		a.z = z;
		a.vx = dx * speed;
		a.vy = dy * speed;
		a.vz = dz * speed;
		a.power = power;
		arrows.add(a);
		if (watcher != null) watcher.shot(a);
	}

	public void arrows() {
		for (int i = arrows.size() - 1; i >= 0; i--) {
			Arrow a = arrows.get(i);
			if (a.ghost) continue;
			double speed = Math.sqrt(a.vx * a.vx + a.vy * a.vy + a.vz * a.vz);
			int parts = Math.max(1, (int) Math.ceil(speed / 0.45));
			fly:
			for (int k = 0; k < parts; k++) {
				a.x += a.vx / parts;
				a.y += a.vy / parts;
				a.z += a.vz / parts;
				if (grid.top(Body.floor(a.x), Body.floor(a.y), Body.floor(a.z)) > a.y - Body.floor(a.y)) {
					a.gone = true;
					if (a.wind) gust(a.x - a.vx / parts, a.y - a.vy / parts, a.z - a.vz / parts, 1.2F, 1.22F);
					break;
				}
				if (a.flame) for (Cart c : carts) if (!c.gone && !c.ghost && Math.abs(a.x - c.x) < 0.8 && Math.abs(a.z - c.z) < 0.8 && a.y > c.y - 0.3 && a.y < c.y + 1) {
					a.gone = true;
					c.by = a.by;
					explode(c, 4 + rng.unit() * 1.5F * (float) Math.min(5, speed));
					break fly;
				}
				for (Fighter f : fighters) {
					if (f.dead || f == a.by || a.by != null && f.team == a.by.team) continue;
					double r = f.width / 2 + 0.3;
					if (Math.abs(a.x - f.x) > r || Math.abs(a.z - f.z) > r || a.y < f.y - 0.3 || a.y > f.y + f.height + 0.3) continue;
					if (a.wind) {
						f.blast(this, a.by, 1, a.x, a.z);
						gust(a.x, a.y, a.z, 1.2F, 1.22F);
						a.gone = true;
						break fly;
					}
					float damage = a.fire ? a.power : (float) Math.ceil(speed * a.power);
					if (f.hurt(this, a.by, damage, a.x - a.vx * 4, a.z - a.vz * 4, false) && a.by != null) a.by.arrowHits++;
					if (a.flame && !f.dead) f.burning = Math.max(f.burning, 100);
					a.gone = true;
					break fly;
				}
			}
			if (!a.fire && !a.wind) {
				a.vx *= 0.99;
				a.vy = a.vy * 0.99 - 0.05;
				a.vz *= 0.99;
			}
			if (a.gone || ++a.age > 80) {
				a.gone = true;
				arrows.remove(i);
			}
		}
	}

	/** Moving air: throws everybody away from its middle, whoever stands right on it goes up. */
	public void gust(double x, double y, double z, float radius, float strength) {
		throwAll(x, y, z, radius, strength, true);
		if (watcher != null) watcher.burst(x, y, z, Burst.WIND);
	}

	private void throwAll(double x, double y, double z, float radius, float strength, boolean wind) {
		for (Fighter f : fighters) {
			if (f.dead) continue;
			double dx = f.x - x, dy = f.y - y, dz = f.z - z, dist = Math.sqrt(dx * dx + dy * dy + dz * dz) / (radius * 2);
			if (dist > 1) continue;
			double ey = f.eyeY() - y, len = Math.sqrt(dx * dx + ey * ey + dz * dz) + 1e-9;
			if (blocked(x, y, z, dx / len, ey / len, dz / len, len)) continue;
			double k = (1 - dist) * strength / len;
			f.push(dx * k, ey * k, dz * k, wind);
		}
	}

	/** With the numbers of the real game, only the ground stays whole. */
	private void explode(Cart c, float power) {
		if (c.gone) return;
		c.gone = true;
		double y = c.y + 0.06;
		for (Fighter f : fighters) {
			if (f.dead) continue;
			double dx = f.x - c.x, dy = f.y - y, dz = f.z - c.z, dist = Math.sqrt(dx * dx + dy * dy + dz * dz) / (power * 2);
			if (dist > 1) continue;
			double ey = f.y + f.height / 2 - y, len = Math.sqrt(dx * dx + ey * ey + dz * dz) + 1e-9;
			// Hiding behind something does not stop all of it.
			double hit = (1 - dist) * (blocked(c.x, y + 0.3, c.z, dx / len, ey / len, dz / len, len) ? 0.3 : 1);
			Fighter by = c.by == f || c.by != null && c.by.team == f.team ? null : c.by;
			boolean hurt = f.blast(this, by, (float) ((hit * hit + hit) / 2 * 7 * power * 2 + 1), c.x, c.z);
			if (hurt && by != null) by.blasts++;
		}
		throwAll(c.x, y, c.z, power, 1, false);
		for (Cart o : carts) if (o != c && !o.gone && o.fuse < 0 && Math.hypot(o.x - c.x, o.z - c.z) < power * 1.5) o.fuse = rng.below(20) + rng.below(20);
		if (watcher != null) watcher.burst(c.x, c.y, c.z, Burst.TNT);
	}

	public void carts() {
		for (int i = carts.size() - 1; i >= 0; i--) {
			Cart c = carts.get(i);
			if (c.ghost) continue;
			if (!c.gone && c.fuse >= 0 && c.fuse-- == 0) explode(c, 4);
			if (c.gone || ++c.age > 1200) {
				c.gone = true;
				carts.remove(i);
			}
		}
	}

	/** Puts down a rail or, where there already is one, the minecart. @return false if it can not be done here */
	boolean cart(Fighter by, Hit h) {
		if (!h.hit) return false;
		int x = h.x, y = h.y + 1, z = h.z;
		if (h.ny != 1 || grid.get(x, y, z) != Grid.AIR) return false;
		for (int[] r : rails) if (r[0] == x && r[1] == y && r[2] == z) {
			put(by, x + 0.5, y + 0.06, z + 0.5);
			return true;
		}
		if (rails.size() > 40) rails.removeFirst();
		rails.add(new int[]{x, y, z});
		if (watcher != null) watcher.rail(x, y, z);
		return true;
	}

	public void put(Fighter by, double x, double y, double z) {
		Cart c = new Cart();
		c.by = by;
		c.x = x;
		c.y = y;
		c.z = z;
		by.carts--;
		carts.add(c);
		if (watcher != null) watcher.cart(c);
	}

	/** The block in the line of sight and the side of it that is visible. */
	public Hit look(Body b, double reach) {
		double cp = Math.cos(b.pitch * Body.DEG);
		return ray(b.x, b.eyeY(), b.z, -Math.sin(b.yaw * Body.DEG) * cp, -Math.sin(b.pitch * Body.DEG), Math.cos(b.yaw * Body.DEG) * cp, reach);
	}

	public Hit ray(double px, double py, double pz, double dx, double dy, double dz, double reach) {
		Hit h = look;
		h.hit = false;
		h.dist = reach;
		int x = Body.floor(px), y = Body.floor(py), z = Body.floor(pz), sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double ix = Math.abs(1 / (dx == 0 ? 1e-12 : dx)), iy = Math.abs(1 / (dy == 0 ? 1e-12 : dy)), iz = Math.abs(1 / (dz == 0 ? 1e-12 : dz));
		double tx = (dx > 0 ? x + 1 - px : px - x) * ix, ty = (dy > 0 ? y + 1 - py : py - y) * iy, tz = (dz > 0 ? z + 1 - pz : pz - z) * iz;
		while (true) {
			double t;
			int nx = 0, ny = 0, nz = 0;
			if (tx < ty && tx < tz) {
				t = tx;
				tx += ix;
				x += sx;
				nx = -sx;
			} else if (ty < tz) {
				t = ty;
				ty += iy;
				y += sy;
				ny = -sy;
			} else {
				t = tz;
				tz += iz;
				z += sz;
				nz = -sz;
			}
			if (t > reach) return h;
			if (Grid.solid(grid.get(x, y, z))) {
				h.hit = true;
				h.x = x;
				h.y = y;
				h.z = z;
				h.nx = nx;
				h.ny = ny;
				h.nz = nz;
				h.dist = t;
				return h;
			}
		}
	}

	public boolean blocked(double px, double py, double pz, double dx, double dy, double dz, double reach) {
		return ray(px, py, pz, dx, dy, dz, reach).hit;
	}

	public boolean sees(Fighter a, Fighter b) {
		double dx = b.x - a.x, dy = b.y + b.height * 0.8 - a.eyeY(), dz = b.z - a.z, len = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-9;
		return !blocked(a.x, a.eyeY(), a.z, dx / len, dy / len, dz / len, len);
	}

	boolean occupied(int x, int y, int z) {
		for (Fighter f : fighters) {
			if (!f.dead && f.x + f.width / 2 > x && f.x - f.width / 2 < x + 1 && f.z + f.width / 2 > z && f.z - f.width / 2 < z + 1 && f.y + f.height > y && f.y < y + 1 - 1e-6) return true;
		}
		return false;
	}
}
