package dev.kilabor.sim;

/** A body with hands: health, weapons, shield, bow, blocks and a water bucket, all with the rules of the real game. */
public class Fighter extends Body {
	public static final int SWORD = 0, AXE = 1, BOW = 2, BLOCK = 3, BUCKET = 4, FOOD = 5, SPEAR = 6, MACE = 7, WIND = 8, CART = 9, SLOTS = 10;
	public static final int NONE = 0, ATTACK = 1, USE = 2;
	/** Of a spear: too close does not count either. */
	public static final float STAB_NEAR = 2, STAB_FAR = 4.625F;
	public static final float REACH = 3, BUILD_REACH = 4.5F;

	public int team;
	public boolean dead;
	public float health = 20, maxHealth = 20;
	public Kit kit = Kit.BARE;
	public int slot, arrows, blocks, apples;
	public boolean bucket;
	public int wind, carts, totems;
	/** Yellow hearts, and what is left of regeneration and fire, in ticks. */
	public float absorb;
	public int healing, burning, fireproof;
	/** Food and saturation. The lunge of a spear makes hungry, nobody can do it all the time. */
	public float food;
	/** Ticks until the next wind charge can be thrown, and until the next totem is in the hand. */
	public int windWait, totemWait;
	/** Whoever is hit by a charging spear has a moment of peace. */
	private int stabWait;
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
	public int swings, hits, crits, sprintHits, combo, bestCombo, shieldBlocks, shots, arrowHits, placed, placedSneaking, hitsTaken, dodged, smashes, lunges, stabs, blasts, saved;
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
		wind = k.arms().wind();
		carts = k.arms().carts();
		totems = k.arms().totems();
		absorb = healing = burning = fireproof = windWait = totemWait = stabWait = 0;
		food = 25;
		slot = k.sword() > 0 ? SWORD : k.axe() > 0 ? AXE : k.bow() ? BOW : blocks > 0 ? BLOCK : bucket ? BUCKET : k.arms().mace() ? MACE : k.arms().spear() ? SPEAR : SWORD;
		sinceHit = sinceHurt = 100;
		invulnerable = disabled = using = placeWait = hand = 0;
		lastDamage = 0;
		dead = released = wet = fumbled = false;
		jumps = strafes = blocking = closing = 0;
		lastStrafe = 0;
		swings = hits = crits = sprintHits = combo = bestCombo = shieldBlocks = shots = arrowHits = placed = placedSneaking = hitsTaken = dodged = smashes = lunges = stabs = blasts = saved = 0;
		dealt = taken = 0;
	}

	public boolean has(int s) {
		return switch (s) {
			case SWORD -> true;
			case AXE -> kit.axe() > 0;
			case BOW -> kit.bow() && arrows > 0;
			case BLOCK -> blocks > 0;
			case BUCKET -> bucket || wet;
			case SPEAR -> kit.arms().spear();
			case MACE -> kit.arms().mace();
			case WIND -> wind > 0;
			case CART -> carts > 0;
			default -> apples > 0;
		};
	}

	public boolean shielding() {
		return kit.shield() && using >= 5 && blade() && disabled == 0;
	}

	/** Whether the other hand is free for a shield. */
	private boolean blade() {
		return slot == SWORD || slot == AXE || slot == MACE;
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
		if (windWait > 0) windWait--;
		if (totemWait > 0) totemWait--;
		if (stabWait > 0) stabWait--;
		body(a);
		if (dead) return;
		boolean use = hand == USE;
		boolean item = slot == BOW && arrows > 0 || slot == FOOD && apples > 0 || slot == SPEAR || blade() && kit.shield() && disabled == 0;
		if (slot == BOW && !use && using > 3 && arrows > 0) shoot(a);
		if (use && item) {
			using++;
			if (slot == FOOD && using >= 32) {
				using = 0;
				apples--;
				ate();
			}
		} else using = 0;
		slowed = using > 0 && slot != SPEAR;
		if (slot == SPEAR && using > 8) charge(a);
		if (use && slot == WIND && windWait == 0) blow(a);
		if (use && slot == CART && carts > 0 && placeWait == 0) {
			if (a.cart(this, a.look(this, BUILD_REACH))) placeWait = 2;
			else fumbled = true;
		}
		if (use && slot == BLOCK && placeWait == 0) block(a);
		if (use && slot == BUCKET && placeWait == 0) pour(a);
		if (hand == ATTACK && !released) attack(a);
		// A click every other tick is as fast as anybody can.
		released = hand == ATTACK && !released;
	}

	/** What fire, magic and food do over time. */
	protected void body(Arena a) {
		if (fireproof > 0) {
			fireproof--;
			burning = 0;
		}
		if (healing > 0 && healing-- % 25 == 0) health = Math.min(maxHealth, health + 1);
		if (burning > 0 && burning-- % 20 == 0) lose(a, null, kit.magic(1));
		if (water) burning = 0;
	}

	/** A golden apple. */
	protected void ate() {
		absorb = Math.max(absorb, 4);
		healing = Math.max(healing, 100);
		food = Math.min(30, food + 10);
	}

	/** Any push, as from an explosion. */
	public void push(double x, double y, double z, boolean wind) {
		vx += x;
		vy += y;
		vz += z;
		if (y > 0) ground = false;
		if (wind) lifted = this.y;
	}

	private void blow(Arena a) {
		wind--;
		windWait = 10;
		double cp = Math.cos(pitch * DEG);
		Arrow w = new Arrow();
		w.wind = true;
		a.launch(w, this, x, eyeY() - 0.1, z, -Math.sin(yaw * DEG) * cp, -Math.sin(pitch * DEG), Math.cos(yaw * DEG) * cp, 1.5F, 0);
	}

	/** The blow with the tip hits everybody in the line, and Lunge pulls its owner along, in the air much further than on the ground. */
	private void stab(Arena a) {
		if (charge() < 1) return;
		swings++;
		sinceHit = 0;
		double sy = Math.sin(yaw * DEG), cy = Math.cos(yaw * DEG), cp = Math.cos(pitch * DEG);
		for (Fighter o : a.fighters) if (pierced(a, o) && o.hurt(a, this, kit.damage(SPEAR), x, z, false)) count(o);
		if (food < 12 || water) return;
		food -= 3;
		lunges++;
		vx -= sy * cp * 1.374;
		vz += cy * cp * 1.374;
	}

	private void count(Fighter o) {
		hits++;
		combo++;
		bestCombo = Math.max(bestCombo, combo);
	}

	private boolean pierced(Arena a, Fighter o) {
		if (o == this || o.dead || o.team == team) return false;
		double sy = Math.sin(yaw * DEG), cy = Math.cos(yaw * DEG), cp = Math.cos(pitch * DEG), lx = -sy * cp, ly = -Math.sin(pitch * DEG), lz = cy * cp;
		double t = ray(o, lx, ly, lz, STAB_FAR);
		// Somebody right in front of the nose is too close, but the tip still reaches the far side.
		return t >= 0 && Math.max(t, 0) + o.width > STAB_NEAR && !a.blocked(x, eyeY(), z, lx, ly, lz, t);
	}

	/** Held out in front, a spear hurts by nothing but speed. */
	private void charge(Arena a) {
		if (stabWait > 0 || using > 183) return;
		double sy = Math.sin(yaw * DEG), cy = Math.cos(yaw * DEG), cp = Math.cos(pitch * DEG), lx = -sy * cp, ly = -Math.sin(pitch * DEG), lz = cy * cp;
		double own = (lx * mx + ly * my + lz * mz) * 20;
		if (own < 2) return;
		for (Fighter o : a.fighters) {
			if (!pierced(a, o)) continue;
			double fast = own - (lx * o.mx + ly * o.my + lz * o.mz) * 20;
			if (fast < 4.6) continue;
			stabWait = 10;
			if (!o.hurt(a, this, 1 + (int) (fast * 1.2) + (kit.arms().enchanted() ? 3 : 0), x, z, false)) continue;
			stabs++;
			count(o);
		}
	}

	/** How high the ground below is. */
	double arenaFloor(Arena a) {
		int bx = floor(x), by = floor(y + 0.01), bz = floor(z);
		for (int k = 1; k < 24; k++) if (Grid.solid(a.grid.get(bx, by - k, bz))) return by - k + 1;
		return by - 24;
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

	/** Nobody strikes at thin air, or again before the weapon is ready. Only where somebody watches, not in the training. */
	public void sensible(Arena a) {
		if (hand != ATTACK || slot == SPEAR) return;
		if (charge() > 0.85F || slot == MACE && fallen > 1.5) for (Fighter o : a.fighters) {
			if (o == this || o.dead || o.team == team) continue;
			double dx = o.x - x, dz = o.z - z, dy = Math.max(0, Math.max(o.y - eyeY(), eyeY() - o.y - o.height)), flat = Math.sqrt(dx * dx + dz * dz);
			if (Math.sqrt(flat * flat + dy * dy) - o.width / 2 > REACH + 0.4) continue;
			if (flat < 1 || Math.abs(wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw)) < 45) return;
		}
		hand = 0;
	}

	private void attack(Arena a) {
		if (slot == SPEAR) {
			stab(a);
			return;
		}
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
		double drop = slot == MACE ? fallen : 0;
		// The weight of a fall counts even if the mace was only just taken out.
		float smash = Kit.smash(drop), damage = (kit.damage(slot) * (0.2F + charge * charge * 0.8F) + smash) * (crit ? 1.5F : 1);
		boolean landed = best.hurt(a, this, damage, x, z, slot == AXE);
		if (!landed) return;
		hits++;
		combo++;
		bestCombo = Math.max(bestCombo, combo);
		if (crit) crits++;
		if (smash > 0) {
			smashes++;
			vy = 0.01;
			fallen = 0;
			lifted = y;
			if (a.watcher != null) a.watcher.burst(best.x, best.y, best.z, Arena.Burst.SMASH);
			for (Fighter o : a.fighters) {
				double far = Math.hypot(o.x - best.x, o.z - best.z);
				if (o == best || o == this || o.dead || o.team == team || far > 3.5 || Math.abs(o.y - best.y) > 3) continue;
				double k = (3.5 - far) * 0.7 / (far + 1e-6);
				o.push((o.x - best.x) * k, 0.7, (o.z - best.z) * k, false);
			}
			if (kit.arms().burst() > 0) a.gust(x, y, z, 3.5F, 0.7F + 0.5F * kit.arms().burst());
		}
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
		strength *= kit.firm();
		vx = vx / 2 - dx / len * strength;
		vz = vz / 2 - dz / len * strength;
		if (ground) vy = Math.min(0.4, vy / 2 + strength);
	}

	/** An explosion. It does not push here, that is done for everybody at once. */
	public boolean blast(Arena a, Fighter by, float damage, double fromX, double fromZ) {
		return strike(a, by, damage, fromX, fromZ, false, false);
	}

	/** @return false if nothing happened, because of a shield or because the last blow is too fresh */
	public boolean hurt(Arena a, Fighter by, float damage, double fromX, double fromZ, boolean axe) {
		return strike(a, by, damage, fromX, fromZ, axe, true);
	}

	private boolean strike(Arena a, Fighter by, float damage, double fromX, double fromZ, boolean axe, boolean push) {
		if (dead) return false;
		double dx = fromX - x, dz = fromZ - z;
		if ((by != null || !push) && shielding()) {
			double len = Math.sqrt(dx * dx + dz * dz) + 1e-6, front = (-Math.sin(yaw * DEG) * dx + Math.cos(yaw * DEG) * dz) / len;
			if (front > 0) {
				shieldBlocks++;
				if (axe) {
					disabled = 100;
					using = 0;
				} else if (by != null && push) by.knock(0.25, x - by.x, z - by.z);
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
			if (by != null && push) knock(0.4, dx, dz);
		}
		lose(a, by, by == null && push ? real : kit.after(real));
		return true;
	}

	/** Damage that no armor stops. */
	public void lose(Arena a, Fighter by, float amount) {
		if (dead) return;
		float soft = Math.min(absorb, amount);
		absorb -= soft;
		amount = Math.min(amount - soft, health);
		boolean rescue = amount >= health - 0.001F && totems > 0 && totemWait == 0 && amount < 500;
		health -= amount;
		amount += soft;
		if (rescue) {
			totems--;
			saved++;
			totemWait = 10;
			health = 1;
			absorb = 8;
			healing = 900;
			fireproof = 800;
		}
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
		Arrow w = new Arrow();
		w.flame = kit.arms().enchanted();
		a.launch(w, this, x, eyeY() - 0.1, z, -Math.sin(yaw * DEG) * cp, -Math.sin(pitch * DEG), Math.cos(yaw * DEG) * cp, power * 3, (power >= 1 ? 2.5F : 2) + (w.flame ? 3 : 0));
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
