package dev.kilabor.sim;

/** A body with hands: health, weapons, shield, bow, blocks and a water bucket, all with the rules of the real game. */
public class Fighter extends Body {
	public static final int SWORD = 0, AXE = 1, BOW = 2, BLOCK = 3, BUCKET = 4, FOOD = 5, SLOTS = 6;
	public static final int NONE = 0, ATTACK = 1, USE = 2;
	public static final float REACH = 3, BUILD_REACH = 4.5F;

	public int team;
	public boolean dead;
	public float health = 20, maxHealth = 20;
	public Kit kit = Kit.BARE;
	public int slot, arrows, blocks, apples;
	public boolean bucket;
	/** Ticks since the last blow. */
	public int sinceHit = 100;
	public int invulnerable, disabled, using, sinceHurt = 100;
	private float lastDamage;
	public int hand;
	/** How far the head turns in each tick of this decision. */
	public float turnYaw, turnPitch;
	/** Character of the bot, an input of its network. */
	public float[] genes;
	private int placeWait;
	private boolean released;

	// What the bot notices about the habits of this fighter, averages over the last seconds.
	public float jumps, strafes, blocking, closing;
	private int lastStrafe;

	// Marks for the evaluation, reset by whoever reads them.
	public int swings, hits, crits, sprintHits, combo, bestCombo, shieldBlocks, shots, arrowHits, placed, placedSneaking, hitsTaken, dodged;
	public float dealt, taken;
	public boolean wet;
	/** Whether the hand did something that can not work, for a tiny penalty. */
	public boolean fumbled;

	// Mobs: what kind of enemy this is, 0 for players and bots.
	public int kind;

	public void equip(Kit k) {
		kit = k;
		health = maxHealth;
		arrows = k.arrows();
		blocks = k.blocks();
		bucket = k.bucket();
		apples = k.apples();
		slot = k.sword() > 0 ? SWORD : k.axe() > 0 ? AXE : k.bow() ? BOW : blocks > 0 ? BLOCK : bucket ? BUCKET : SWORD;
		sinceHit = sinceHurt = 100;
		invulnerable = disabled = using = placeWait = hand = 0;
		lastDamage = 0;
		dead = released = wet = fumbled = false;
		jumps = strafes = blocking = closing = 0;
		lastStrafe = 0;
		swings = hits = crits = sprintHits = combo = bestCombo = shieldBlocks = shots = arrowHits = placed = placedSneaking = hitsTaken = dodged = 0;
		dealt = taken = 0;
	}

	public boolean has(int s) {
		return switch (s) {
			case SWORD -> true;
			case AXE -> kit.axe() > 0;
			case BOW -> kit.bow() && arrows > 0;
			case BLOCK -> blocks > 0;
			case BUCKET -> bucket || wet;
			default -> apples > 0;
		};
	}

	public boolean shielding() {
		return kit.shield() && using >= 5 && (slot == SWORD || slot == AXE) && disabled == 0;
	}

	public float charge() {
		return Math.min(1, (sinceHit + 0.5F) / kit.cooldown(slot));
	}

	public void select(int s) {
		if (s == slot || !has(s)) return;
		slot = s;
		using = 0;
		sinceHit = 0;
	}

	/** Everything the hands do in this tick. Moving comes afterwards. */
	public void hands(Arena a) {
		sinceHit++;
		sinceHurt++;
		if (invulnerable > 0) invulnerable--;
		if (disabled > 0) disabled--;
		if (placeWait > 0) placeWait--;
		boolean use = hand == USE;
		boolean item = slot == BOW && arrows > 0 || slot == FOOD && apples > 0 || (slot == SWORD || slot == AXE) && kit.shield() && disabled == 0;
		if (slot == BOW && !use && using > 3 && arrows > 0) shoot(a);
		if (use && item) {
			using++;
			if (slot == FOOD && using >= 32) {
				using = 0;
				apples--;
				health = Math.min(maxHealth, health + 8);
			}
		} else using = 0;
		slowed = using > 0;
		if (use && slot == BLOCK && placeWait == 0) block(a);
		if (use && slot == BUCKET && placeWait == 0) pour(a);
		if (hand == ATTACK && !released) attack(a);
		// A click every other tick is as fast as anybody can.
		released = hand == ATTACK && !released;
	}

	/** The habits are what an opponent can see and use. */
	public void habits() {
		jumps += ((jump ? 1 : 0) - jumps) * 0.03F;
		blocking += ((shielding() ? 1 : 0) - blocking) * 0.03F;
		if (strafe != 0) {
			strafes += ((lastStrafe != 0 && strafe != lastStrafe ? 1 : 0) - strafes) * 0.03F;
			lastStrafe = strafe;
		}
		closing += ((forward > 0 ? 1 : forward < 0 ? -1 : 0) - closing) * 0.03F;
	}

	private void attack(Arena a) {
		swings++;
		Fighter best = null;
		double near = REACH;
		double sy = Math.sin(yaw * DEG), cy = Math.cos(yaw * DEG), cp = Math.cos(pitch * DEG), lx = -sy * cp, ly = -Math.sin(pitch * DEG), lz = cy * cp;
		for (Fighter o : a.fighters) {
			if (o == this || o.dead || o.team == team) continue;
			double t = ray(o, lx, ly, lz, near);
			if (t >= 0 && t < near) {
				near = t;
				best = o;
			}
		}
		float charge = charge();
		sinceHit = 0;
		if (best == null || a.blocked(x, eyeY(), z, lx, ly, lz, near)) return;
		boolean full = charge > 0.9F, crit = full && fallen > 0 && !ground && !water && !sprint && vy < 0, dash = full && sprint;
		float damage = kit.damage(slot) * (0.2F + charge * charge * 0.8F) * (crit ? 1.5F : 1);
		boolean landed = best.hurt(a, this, damage, x, z, slot == AXE);
		if (!landed) return;
		hits++;
		combo++;
		bestCombo = Math.max(bestCombo, combo);
		if (crit) crits++;
		if (dash) {
			// The harder push only comes from a fresh sprint, that is what W-tapping is about.
			sprintHits++;
			best.knock(0.5, sy, -cy);
			vx *= 0.6;
			vz *= 0.6;
			sprint = false;
		}
	}

	/** @return distance to the box of the other one along the look, or -1 */
	public double ray(Fighter o, double lx, double ly, double lz, double max) {
		double r = o.width / 2, t0 = 0, t1 = max;
		double[] from = {x - o.x, eyeY() - o.y, z - o.z}, dir = {lx, ly, lz}, lo = {-r, 0, -r}, hi = {r, o.height, r};
		for (int i = 0; i < 3; i++) {
			if (Math.abs(dir[i]) < 1e-9) {
				if (from[i] < lo[i] || from[i] > hi[i]) return -1;
				continue;
			}
			double p = (lo[i] - from[i]) / dir[i], q = (hi[i] - from[i]) / dir[i];
			t0 = Math.max(t0, Math.min(p, q));
			t1 = Math.min(t1, Math.max(p, q));
		}
		return t0 <= t1 ? t0 : -1;
	}

	/** Pushed away as in the game: half of the own speed stays. The direction points towards the attacker. */
	public void knock(double strength, double dx, double dz) {
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1e-6) return;
		vx = vx / 2 - dx / len * strength;
		vz = vz / 2 - dz / len * strength;
		if (ground) vy = Math.min(0.4, vy / 2 + strength);
	}

	/** @return false if nothing happened, because of a shield or because the last blow is too fresh */
	public boolean hurt(Arena a, Fighter by, float damage, double fromX, double fromZ, boolean axe) {
		if (dead) return false;
		double dx = fromX - x, dz = fromZ - z;
		if (by != null && shielding()) {
			double len = Math.sqrt(dx * dx + dz * dz) + 1e-6, front = (-Math.sin(yaw * DEG) * dx + Math.cos(yaw * DEG) * dz) / len;
			if (front > 0) {
				shieldBlocks++;
				if (axe) {
					disabled = 100;
					using = 0;
				} else by.knock(0.25, x - by.x, z - by.z);
				return false;
			}
		}
		float real = damage;
		if (invulnerable > 10) {
			if (damage <= lastDamage) return false;
			real = damage - lastDamage;
			lastDamage = damage;
		} else {
			lastDamage = damage;
			invulnerable = 20;
			if (by != null) knock(0.4, dx, dz);
		}
		lose(a, by, by == null ? real : kit.after(real));
		return true;
	}

	/** Damage that no armor stops. */
	public void lose(Arena a, Fighter by, float amount) {
		if (dead) return;
		amount = Math.min(amount, health);
		health -= amount;
		taken += amount;
		sinceHurt = 0;
		combo = 0;
		if (by != null) {
			hitsTaken++;
			by.dealt += amount;
		}
		a.hurt(this, by, amount);
		if (health <= 0.001F) {
			dead = true;
			a.died(this, by);
		}
	}

	private void shoot(Arena a) {
		float t = using / 20F, power = Math.min(1, (t * t + t * 2) / 3);
		if (power < 0.1F) return;
		arrows--;
		shots++;
		double cp = Math.cos(pitch * DEG);
		a.arrow(this, x, eyeY() - 0.1, z, -Math.sin(yaw * DEG) * cp, -Math.sin(pitch * DEG), Math.cos(yaw * DEG) * cp, power * 3, power >= 1 ? 2.5F : 2);
	}

	private void block(Arena a) {
		Arena.Hit h = a.look(this, BUILD_REACH);
		int px = h.x + h.nx, py = h.y + h.ny, pz = h.z + h.nz;
		if (!h.hit || Grid.solid(a.grid.get(px, py, pz)) || a.occupied(px, py, pz)) {
			fumbled = true;
			return;
		}
		a.grid.set(px, py, pz, Grid.PLACED);
		blocks--;
		placed++;
		if (sneak) placedSneaking++;
		placeWait = 3;
		a.built(this, px, py, pz);
	}

	private void pour(Arena a) {
		Arena.Hit h = a.look(this, BUILD_REACH);
		if (wet) return;
		int px = h.x + h.nx, py = h.y + h.ny, pz = h.z + h.nz;
		if (!h.hit || a.grid.get(px, py, pz) != Grid.AIR) {
			fumbled = true;
			return;
		}
		a.grid.set(px, py, pz, Grid.WATER);
		bucket = false;
		wet = true;
		a.poured(this, px, py, pz);
	}
}
