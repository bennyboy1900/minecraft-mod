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
	}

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
		Arrow a = new Arrow();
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
					break;
				}
				for (Fighter f : fighters) {
					if (f.dead || f == a.by || a.by != null && f.team == a.by.team) continue;
					double r = f.width / 2 + 0.3;
					if (Math.abs(a.x - f.x) > r || Math.abs(a.z - f.z) > r || a.y < f.y - 0.3 || a.y > f.y + f.height + 0.3) continue;
					float damage = a.fire ? a.power : (float) Math.ceil(speed * a.power);
					if (f.hurt(this, a.by, damage, a.x - a.vx * 4, a.z - a.vz * 4, false) && a.by != null) a.by.arrowHits++;
					a.gone = true;
					break fly;
				}
			}
			if (!a.fire) {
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
