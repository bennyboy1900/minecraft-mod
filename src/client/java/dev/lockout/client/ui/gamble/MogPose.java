package dev.lockout.client.ui.gamble;

import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * How somebody holds the face into the camera. Every moment of a battle has poses of its own, and every kind of creature
 * has its own way to strike them. Angles in degrees, lengths in pixels of the model.
 */
final class MogPose {
	/** What a moment of the battle is about. The seven categories lie in between, in their order. */
	static final int MEET = -2, SCAN = -1, TENSION = 7, WIN = 8, LOSE = 9;

	enum Style {
		HUMAN, UNDEAD, BONES, CREEPER, ENDER, CRAWLER, BEAST, HORSE, BIRD, JELLY, FLYER, HEAVY, VILLAGER, FISH, CAT, BOSS
	}

	/** What kind of a person somebody is in this battle. Two who meet are never the same, so they never move the same way. */
	enum Temper {
		/** Takes its time and leans back. */
		COOL(0.2F, 0.85F, 0.8F),
		/** Can not stand still and is always the first. */
		WILD(0, 1.15F, 1.25F),
		/** Hardly moves and looks down on everybody. */
		PROUD(0.12F, 0.95F, 0.9F),
		/** Ducks, lurks and rubs its hands. */
		SLY(0.27F, 1.05F, 1.08F);

		/** Seconds it takes to begin, how fast it goes through its poses, and how fast it gets from one into the other. */
		final float delay, pace, spring;

		Temper(float delay, float pace, float spring) {
			this.delay = delay;
			this.pace = pace;
			this.spring = spring;
		}

		/** @param first one of the two, everybody who watches has to pick the same one */
		static Temper of(int battle, boolean first) {
			SplittableRandom dice = new SplittableRandom(battle);
			int one = dice.nextInt(4), other = (one + 1 + dice.nextInt(3)) % 4;
			return values()[first ? one : other];
		}

		/** Seconds in the pose instead of seconds in the category. Below zero it has not begun. */
		float own(float t) {
			return (t - delay) * pace * SLOW;
		}

		/** Which of the four ways to strike a pose. Different for different tempers. */
		private int variant(int battle, int cue) {
			// Rolled for every moment, so that no two battles run off the same way.
			return (ordinal() + new SplittableRandom(battle * 31L + cue).nextInt(4)) % 4;
		}
	}

	private static final Map<String, Style> STYLES = new HashMap<>();

	static {
		is(Style.UNDEAD, "zombie husk drowned zombie_villager zombified_piglin giant zoglin frostbite");
		is(Style.BONES, "skeleton stray bogged wither_skeleton parched");
		is(Style.CREEPER, "creeper");
		is(Style.ENDER, "enderman creaking");
		is(Style.CRAWLER, "spider cave_spider silverfish endermite armadillo rabbit");
		is(Style.BEAST, "cow mooshroom pig sheep goat hoglin polar_bear panda sniffer turtle strider frog wolf");
		is(Style.HORSE, "horse donkey mule skeleton_horse zombie_horse llama trader_llama camel camel_husk");
		is(Style.BIRD, "chicken parrot");
		is(Style.JELLY, "slime magma_cube sulfur_cube shulker snow_golem");
		is(Style.FLYER, "allay vex bee bat phantom blaze breeze ghast happy_ghast");
		is(Style.HEAVY, "iron_golem copper_golem ravager warden");
		is(Style.VILLAGER, "villager wandering_trader witch evoker illusioner pillager vindicator");
		is(Style.FISH, "cod salmon tropical_fish pufferfish tadpole squid glow_squid dolphin axolotl guardian elder_guardian nautilus zombie_nautilus");
		is(Style.CAT, "cat ocelot fox");
		is(Style.BOSS, "wither ender_dragon");
	}

	private static void is(Style style, String kinds) {
		for (String kind : kinds.split(" ")) STYLES.put(kind, style);
	}

	static Style style(String kind) {
		return STYLES.getOrDefault(kind, kind.equals("player") ? Style.HUMAN : Style.BEAST);
	}

	/** Head: to the side, down, tilted, forward, up. To the right of the picture is above zero. */
	float yaw, pitch, roll, forward, up;
	/** The whole body, turned around the head, and how far it leans out of the middle in hundredths of the picture. */
	float turn, bow, lean, hop, squash, shift;
	/** Arms, as far as there are any, and how much they follow. */
	float rightX, rightY, rightZ, leftX, leftY, leftZ, arms;
	/** Chest against the hips, and shoulders. */
	float twist, shrug;
	/** Eyebrows: angle, below zero is grim, and height. Eyelids: 0 is open, 1 is shut. */
	float browRight, browLeft, liftRight, liftLeft, shutRight, shutLeft;
	/** Mouth, wings, tail and front paw, from 0 to 1. Not everybody has everything. */
	float jaw, flap, wag, paw;
	/** Sucked in cheeks and a chin that gets longer. */
	float pinch, stretch;
	float zoom = 1, walk, special, glasses;
	/** What hangs loose drags behind the head: to the side and up and down. */
	float sway, nod;
	private float swaying, nodding;

	/** Everything goes at its leisure: poses stay long enough to be seen, and nothing bounces. */
	private static final float SLOW = 0.55F, SOFT = 0.68F, STILL = 0.4F;

	private static final int YAW = 0, PITCH = 1, ROLL = 2, TURN = 3, BOW = 4, HOP = 5, SQUASH = 6, ZOOM = 7, FIELDS = 35;
	/** How stiff the springs are and how soon they come to rest. Little damping means a lot of swing. */
	private static final float[] STIFF = new float[FIELDS], REST = new float[FIELDS];

	static {
		java.util.Arrays.fill(STIFF, 15);
		java.util.Arrays.fill(REST, 0.55F);
		spring(16, 0.5F, YAW, PITCH, ROLL);
		spring(12, 0.62F, TURN, BOW);
		spring(24, 0.42F, HOP);
		spring(23, 0.24F, SQUASH);
		spring(12, 0.58F, ZOOM);
		// Eyebrows and eyelids are quick.
		spring(30, 0.6F, 8, 9, 10, 11);
		spring(48, 0.95F, 12, 13);
		// Mouth and wings do not swing past their end.
		spring(26, 0.9F, 14, 15, 16, 17);
		// Walking, and what only one kind can do.
		spring(10, 1, 18, 19);
	}

	private static void spring(float stiff, float rest, int... fields) {
		for (int i : fields) {
			STIFF[i] = stiff;
			REST[i] = rest;
		}
	}

	private final float[] speed = new float[FIELDS];

	private float[] pack() {
		return new float[]{yaw, pitch, roll, turn, bow, hop, squash, zoom, browRight, browLeft, liftRight, liftLeft, shutRight, shutLeft, jaw, flap, wag, paw, walk, special,
				forward, up, lean, shift, rightX, rightY, rightZ, leftX, leftY, leftZ, arms, twist, shrug, pinch, stretch};
	}

	private void unpack(float[] v) {
		int i = 0;
		yaw = v[i++];
		pitch = v[i++];
		roll = v[i++];
		turn = v[i++];
		bow = v[i++];
		hop = v[i++];
		squash = v[i++];
		zoom = v[i++];
		browRight = v[i++];
		browLeft = v[i++];
		liftRight = v[i++];
		liftLeft = v[i++];
		shutRight = v[i++];
		shutLeft = v[i++];
		jaw = v[i++];
		flap = v[i++];
		wag = v[i++];
		paw = v[i++];
		walk = v[i++];
		special = v[i++];
		forward = v[i++];
		up = v[i++];
		lean = v[i++];
		shift = v[i++];
		rightX = v[i++];
		rightY = v[i++];
		rightZ = v[i++];
		leftX = v[i++];
		leftY = v[i++];
		leftZ = v[i++];
		arms = v[i++];
		twist = v[i++];
		shrug = v[i++];
		pinch = v[i++];
		stretch = v[i];
	}

	/**
	 * Everything hangs on springs: it starts softly, shoots over the goal and swings back.
	 *
	 * @param pace above 1 for the nimble, below 1 for the heavy
	 */
	void follow(MogPose to, float dt, float pace, boolean calm) {
		glasses = to.glasses;
		float[] now = pack(), goal = to.pack();
		// A pirouette is a full turn, the way back is not another one.
		for (int i : new int[]{YAW, TURN, BOW}) now[i] = near(now[i], goal[i]);
		if (dt > 1) {
			unpack(goal);
			return;
		}
		int steps = Math.max(1, (int) Math.ceil(dt / 0.006F));
		float h = dt / steps;
		for (int n = 0; n < steps; n++) {
			for (int i = 0; i < FIELDS; i++) {
				float k = STIFF[i] * pace * SOFT, rest = calm ? 1 : Math.max(0.9F, REST[i]);
				speed[i] += (k * k * (goal[i] - now[i]) - 2 * rest * k * speed[i]) * h;
				now[i] += speed[i] * h;
			}
			swaying += (190 * (Math.clamp((speed[YAW] + speed[TURN]) * 0.0022F, -1.3F, 1.3F) - sway) - 6.5F * swaying) * h;
			nodding += (190 * (Math.clamp(speed[PITCH] * 0.0035F - speed[HOP] * 0.03F, -1.3F, 1.3F) - nod) - 6.5F * nodding) * h;
			sway += swaying * h;
			nod += nodding * h;
		}
		unpack(now);
		shutRight = Math.clamp(shutRight, 0, 1);
		shutLeft = Math.clamp(shutLeft, 0, 1);
		jaw = Math.clamp(jaw, 0, 1.2F);
		arms = Math.clamp(arms, 0, 1);
		zoom = Math.max(0.3F, zoom);
	}

	/** Long when it shoots up, flat when it lands. */
	float stretched() {
		return Math.clamp(squash - speed[HOP] * 0.0015F, -0.12F, 0.2F);
	}

	/** Something hits, from outside of the pose. */
	void kick(float pitch, float squash) {
		speed[PITCH] += pitch * STILL;
		speed[SQUASH] += squash * STILL;
	}

	/** Nobody who lives stands really still. */
	void alive(Style style, float age, int seed, boolean calm) {
		float slow = age * 0.6F;
		float breath = wave(age, style == Style.HEAVY || style == Style.BOSS ? 1.7F : 2.6F);
		squash += 0.012F * breath;
		shrug += 0.35F * breath;
		pitch -= 1.1F * breath;
		if (style != Style.BONES && style != Style.BOSS) {
			// Eyes blink now and then, sometimes twice.
			float slot = 2.3F + (seed & 7) * 0.11F, since = (age + (seed & 31) * 0.2F) % slot;
			int turn = (int) ((age + (seed & 31) * 0.2F) / slot);
			if (since < 0.11F || turn % 3 == 1 && since > 0.24F && since < 0.35F) shutRight = shutLeft = 1;
		}
		if (calm) return;
		// The head is never really still, but the eyes stay with the camera.
		yaw += 1.6F * wave(slow, 0.9F) + 0.8F * wave(slow, 2.3F);
		roll += 1.3F * wave(slow, 1.3F) + 0.8F * wave(slow, 2.9F);
		lean += 0.8F * wave(slow, 1.1F);
		twist += 1.5F * wave(slow, 1.3F);
	}

	/**
	 * The moment after a score. Everybody is glad in their own way, and everybody takes it badly in their own way.
	 *
	 * @param t     seconds since then
	 * @param ahead whether it was the better one
	 */
	void react(Temper temper, float t, boolean ahead, float rival, boolean calm) {
		float e = 1 - ramp(t, 0.45F, 0.25F);
		if (e <= 0) return;
		if (ahead) {
			wag = Math.max(wag, e);
			flap = Math.max(flap, 0.7F * e);
			switch (temper) {
				case COOL -> {
					// One slow nod. Of course.
					pitch += (-12 + 20 * Mth.sin(ramp(t, 0.1F, 0.4F) * Mth.PI)) * e;
					shut(Mth.lerp(e, shutRight, 0.55F));
					brows(Mth.lerp(e, browRight, -4), Mth.lerp(e, liftRight, 0.8F));
				}
				case WILD -> {
					// Laughs out loud.
					pitch += (-12 + 9 * wave(t, 24)) * e;
					hop += calm ? 0 : 2.2F * Math.abs(wave(t, 13)) * e;
					roll += 9 * wave(t, 12) * e;
					brows(Mth.lerp(e, browRight, 8), Mth.lerp(e, liftRight, 1.8F));
					jaw = Math.max(jaw, 0.9F * e);
				}
				case PROUD -> {
					// Not worth a look.
					pitch -= 15 * e;
					yaw -= rival * 16 * e;
					roll -= rival * 6 * e;
					shut(Mth.lerp(e, shutRight, 1));
					brows(Mth.lerp(e, browRight, 6), Mth.lerp(e, liftRight, 1.5F));
				}
				case SLY -> {
					// One eyebrow up, and a look across.
					yaw += rival * 14 * e;
					shift += rival * 6 * e;
					roll += rival * 8 * e;
					browRight = Mth.lerp(e, browRight, 12);
					browLeft = Mth.lerp(e, browLeft, -26);
					liftRight = Mth.lerp(e, liftRight, 1.7F);
					liftLeft = Mth.lerp(e, liftLeft, -0.5F);
					shutLeft = Math.max(shutLeft, 0.4F * e);
				}
			}
			return;
		}
		switch (temper) {
			case COOL -> {
				// Leans back and does not believe a word.
				forward -= 3 * e;
				pitch -= 6 * e;
				roll += rival * 13 * e;
				browRight = Mth.lerp(e, browRight, 18);
				browLeft = Mth.lerp(e, browLeft, -10);
				liftRight = Mth.lerp(e, liftRight, 2.4F);
				liftLeft = Mth.lerp(e, liftLeft, -0.4F);
			}
			case WILD -> {
				// Did that really just happen?
				forward -= 3.5F * e;
				shift -= rival * 9 * e;
				pitch -= 9 * e;
				yaw += calm ? 0 : 7 * wave(t, 26) * e;
				brows(Mth.lerp(e, browRight, 24), Mth.lerp(e, liftRight, 2.4F));
				shut(0);
				jaw = Math.max(jaw, e);
				shrug += 1.8F * e;
			}
			case PROUD -> {
				// Offended.
				yaw -= rival * 20 * e;
				pitch -= 11 * e;
				shift -= rival * 4 * e;
				shut(Mth.lerp(e, shutRight, 0.6F));
				brows(Mth.lerp(e, browRight, -22), Mth.lerp(e, liftRight, 0.8F));
				jaw = Math.max(jaw, 0.25F * e);
			}
			case SLY -> {
				// Ducks and shakes the head.
				pitch += 12 * e;
				hop -= 1.8F * e;
				yaw += calm ? 0 : 13 * wave(t, 15) * e;
				shut(Mth.lerp(e, shutRight, 0.7F));
				brows(Mth.lerp(e, browRight, -26), Mth.lerp(e, liftRight, -0.8F));
				shrug += 1.6F * e;
			}
		}
	}

	private static float near(float angle, float goal) {
		return Math.abs(goal - angle) > 200 ? angle + 360 * Math.signum(goal - angle) : angle;
	}

	private static float wave(float t, float speed) {
		return Mth.sin(t * speed);
	}

	/** From 0 to 1 and there it stays. */
	private static float ramp(float t, float from, float length) {
		return Math.clamp((t - from) / length, 0, 1);
	}

	private void brows(float angle, float lift) {
		browRight = browLeft = angle;
		liftRight = liftLeft = lift;
	}

	private void arms(float rightX, float rightZ, float leftX, float leftZ) {
		arms(rightX, 0, rightZ, leftX, 0, leftZ);
	}

	private void arms(float rightX, float rightY, float rightZ, float leftX, float leftY, float leftZ) {
		this.rightX = rightX;
		this.rightY = rightY;
		this.rightZ = rightZ;
		this.leftX = leftX;
		this.leftY = leftY;
		this.leftZ = leftZ;
		arms = 1;
	}

	/** Stretches the arm on the side of the other one out towards them, the other arm rests on the hip. */
	private void point(float r, float shake) {
		if (r > 0) arms(18, 0, 40, -92 + shake, -62, 0);
		else arms(-92 + shake, 62, 0, 18, 0, -40);
	}

	private void shut(float share) {
		shutRight = shutLeft = share;
	}

	/** Which of several poses it is time for, each one is held for so long. */
	private static int beat(float t, float length, int count) {
		return Math.min(count - 1, (int) (Math.max(0, t) / length));
	}

	/**
	 * @param cue     what is going on
	 * @param t       seconds since it began
	 * @param age     seconds on the screen
	 * @param rival   1 if the other one is to the right, -1 if to the left, 0 if there is nobody
	 * @param battle  the same number for everybody who sees this battle
	 */
	static MogPose aim(Style style, Temper temper, int battle, int cue, float t, float age, float rival, boolean calm) {
		if (cue < TENSION) {
			// Not both at the same moment: who has not begun yet is still busy with the pose before.
			float own = temper.own(t);
			if (own < 0 && cue > MEET) return aim(style, temper, battle, cue - 1, cue == SCAN ? 2.2F : cue == 0 ? 2.5F : 1.6F, age, rival, calm);
			t = Math.max(0, own);
		}
		if (cue >= TENSION) t *= 0.75F;
		age *= SLOW;
		int variant = temper.variant(battle, cue);
		MogPose p = new MogPose();
		if (style == Style.HEAVY || style == Style.BOSS) t *= 0.7F;
		if (style == Style.CRAWLER || style == Style.BIRD) t *= 1.35F;
		float r = rival == 0 ? 1 : rival;
		p.brows(-12, 0);
		p.shut(0.15F);
		switch (cue) {
			case MEET -> meet(p, t, r, variant);
			case SCAN -> scan(p, t, r, variant);
			case 0 -> tilt(p, t, r, variant);
			case 1 -> cheekbones(p, t, r, variant);
			case 2 -> jawline(p, t, r, variant);
			case 3 -> eyes(p, t, r, variant);
			case 4 -> symmetry(p, t, variant);
			case 5 -> proportions(p, t, r, variant);
			case 6 -> aura(p, t, age, r, variant, calm);
			case TENSION -> tension(p, t, age, r, calm);
			case WIN -> win(p, t, r, variant, calm);
			default -> lose(p, t, age, r, calm);
		}
		style(p, style, cue, t, age, r, calm);
		if (cue < TENSION) p.posture(temper, cue, age, r, calm);
		// A jump around and a blow to the head go wherever they want.
		boolean free = cue == 5 && t < 0.88F || cue == WIN && t < 0.8F || cue == LOSE && t < 0.7F;
		if (!free) p.camera(cue, style == Style.FISH ? 24 : 0);
		p.hop *= cue == MEET ? 1 : STILL;
		p.squash *= STILL;
		// The camera stands on a tripod. Only somebody who comes closer gets a little bigger.
		p.zoom = 0.9F + 0.12F * (p.zoom - 1);
		// No muscles, nothing holds the skull back.
		if (style == Style.BONES && cue == WIN && t > 1.5F) p.yaw += spin(t, 1.5F);
		return p;
	}

	/** How somebody stands there, whatever the pose is. Ends when the two of them stare at each other. */
	private void posture(Temper temper, int cue, float age, float r, boolean calm) {
		boolean idle = arms == 0 && cue != MEET;
		float move = calm ? 0 : 1;
		switch (temper) {
			case COOL -> {
				pitch -= 6;
				forward -= 1;
				lean -= r * 4;
				roll += move * 4 * wave(age, 1.6F);
				browLeft += 14;
				liftLeft += 0.9F;
				// Arms crossed.
				if (idle) arms(-52, -48, 0, -60, 52, 0);
			}
			case WILD -> {
				hop += move * 1.3F * Math.abs(wave(age, 5.6F));
				roll += move * 6 * wave(age, 5.6F);
				twist += move * 9 * wave(age, 5.6F);
				jaw = Math.max(jaw, 0.22F);
				// Fists up, ready to go.
				if (idle) arms(-74 + 12 * wave(age, 11.2F), 6, 0, -74 - 12 * wave(age, 11.2F), -6, 0);
			}
			case PROUD -> {
				pitch -= 9;
				turn -= r * 16;
				yaw -= r * 5;
				up += 0.5F;
				shut(Math.max(shutRight, 0.35F));
				// One hand on the hip, the other one behind the back.
				if (idle) arms(18, 0, 42, 34, 0, -6);
			}
			case SLY -> {
				pitch += 8;
				forward += 1.4F;
				hop -= 0.7F;
				roll += r * 8;
				shrug += 0.9F;
				browRight -= 6;
				browLeft -= 6;
				// Rubs its hands.
				if (idle) arms(-62 + 7 * wave(age, 9), -34, 0, -62 - 7 * wave(age, 9), 34, 0);
			}
		}
	}

	/**
	 * Who wants to be the most beautiful one looks into the camera. The body may turn away, the face stays where everybody can
	 * see it.
	 *
	 * @param more degrees that somebody may look further to the side
	 */
	private void camera(int cue, float more) {
		float most = (cue == TENSION ? 24 : cue == 1 || cue == 2 ? 20 : 13) + more;
		float side = most * (float) Math.tanh((turn + yaw) * 0.6F / most);
		turn = 24 * (float) Math.tanh(turn / 40);
		if (more > 0) turn = side;
		yaw = side - turn;
		pitch = pitch < 0 ? -19 * (float) Math.tanh(-pitch / 24) : 15 * (float) Math.tanh(pitch / 20);
		roll = 17 * (float) Math.tanh(roll / 22);
	}

	/** Everybody has an entrance of their own. */
	private static void meet(MogPose p, float t, float r, int variant) {
		p.brows(-24, -0.7F);
		p.shut(0.4F);
		if (variant == 0) {
			// The head hangs down, comes up with a jump, a neck cracks, and the collar gets straightened.
			if (t < 0.4F) {
				p.pitch = 40;
				p.zoom = 0.8F;
				p.shut(1);
				return;
			}
			p.turn = r * 24;
			p.pitch = -8;
			if (t < 0.7F) {
				p.hop = 3;
				p.yaw = r * 32;
				p.arms(-20, 60, -20, -60);
			} else if (t < 1.2F) {
				p.roll = t < 0.95F ? 27 : -27;
				p.yaw = r * 10;
				p.shrug = 1.5F;
				p.arms(-30, -45, -10, -30, 45, 10);
			} else {
				p.yaw = r * 32;
				p.arms(-62 + 6 * wave(t, 16), -34, -8, -62 - 6 * wave(t, 16), 34, 8);
				p.pitch = -14;
				p.forward = 1.5F;
			}
		} else if (variant == 1) {
			// Strolls in from the side, and greets with the chin.
			float in = Mth.sin(ramp(t, 0, 0.8F) * Mth.HALF_PI);
			p.shift = -r * 75 * (1 - in);
			p.lean = -r * 10 * (1 - in);
			p.turn = r * 34 * (1 - in);
			p.hop = in < 1 ? 1.4F * Math.abs(wave(t, 11)) : 0;
			p.arms(in < 1 ? 26 * wave(t, 11) : 14, 6, in < 1 ? -26 * wave(t, 11) : 14, -6);
			if (t > 1) {
				p.pitch = t < 1.25F || t > 1.5F && t < 1.75F ? -26 : 2;
				p.yaw = r * 18;
				p.brows(4, 1.5F);
			}
		} else if (variant == 2) {
			// Falls into the picture, and points at the other one right away.
			if (t < 0.28F) {
				p.hop = 24 * (1 - t / 0.28F);
				p.arms(-165, 25, -165, -25);
				p.brows(10, 2);
				p.shut(0);
			} else if (t < 0.6F) {
				p.squash = 0.3F;
				p.hop = -2.5F;
				p.pitch = 24;
				p.arms(40, 40, 40, -40);
			} else {
				p.point(r, 9 * wave(t, 14));
				p.forward = 2;
				p.shift = r * 5;
				p.yaw = r * 26;
				p.roll = -r * 7;
			}
		} else {
			// Rises from below, eyes shut, and wipes the dust off both shoulders.
			float in = Mth.sin(ramp(t, 0, 0.75F) * Mth.HALF_PI);
			p.hop = -13 * (1 - in);
			p.pitch = 12 - 22 * in;
			p.shut(t < 0.9F ? 1 : 0.35F);
			if (t < 0.9F) p.arms(8, 8, 8, -8);
			else if (t < 1.5F) {
				p.arms(-78 + 14 * wave(t, 20), -70, 0, 10, 0, -10);
				p.yaw = -20;
				p.roll = -6;
			} else {
				p.arms(10, 0, 10, -78 + 14 * wave(t, 20), 70, 0);
				p.yaw = 20;
				p.roll = 6;
			}
		}
	}

	/** Which pictures everybody shows, and how long each of them stays. No two show the same one at the same time. */
	private static final int[][] SHOOTING = {{0, 5, 3, 1}, {6, 1, 7, 2, 8}, {2, 9, 4, 0}, {8, 3, 9, 6, 5}};
	private static final float[] HOLD = {0.62F, 0.48F, 0.7F, 0.53F};

	/** One picture after the other, like at a shooting. */
	private static void scan(MogPose p, float t, float r, int variant) {
		p.brows(-16, -0.3F);
		p.shut(0.35F);
		int[] pictures = SHOOTING[variant];
		switch (pictures[beat(t, HOLD[variant], pictures.length)]) {
			case 0 -> {
				p.pitch = -20;
				p.zoom = 1.12F;
				p.arms(16, 34, 16, -34);
			}
			case 1 -> {
				p.turn = 46;
				p.yaw = 20;
				p.roll = 8;
				p.pitch = -6;
			}
			case 2 -> {
				p.turn = -46;
				p.yaw = -20;
				p.roll = -8;
				p.pitch = -6;
			}
			case 3 -> {
				p.zoom = 1.35F;
				p.pitch = 11;
				p.roll = r * 14;
				p.shut(0.55F);
				p.brows(-24, -0.8F);
			}
			case 4 -> {
				// One hand behind the head.
				p.turn = r * 26;
				p.yaw = -r * 12;
				p.lean = r * 7;
				p.arms(-178, 0, -38, 8, 0, -16);
			}
			case 5 -> {
				p.point(r, 6 * wave(t, 18));
				p.yaw = r * 30;
				p.twist = r * 14;
				p.shift = r * 4;
			}
			case 6 -> {
				// Seen in short videos.
				p.arms(4, 5, -72 - 6 * wave(t, 6), 14);
				p.pitch = 4;
				p.yaw = -r * 14;
			}
			case 7 -> {
				// Both arms up, look at those muscles.
				p.arms(-20, 118, -20, -118);
				p.twist = 10 * wave(t, 8);
				p.pitch = -10;
				p.jaw = 0.5F;
			}
			case 8 -> {
				// Thinks, very deeply.
				p.arms(-102, -20, 0, -44, 52, 0);
				p.pitch = 9;
				p.roll = -9;
				p.yaw = -14;
				p.liftLeft = 1.8F;
			}
			default -> {
				// Shoulders, left and right.
				p.twist = 24 * wave(t, 10);
				p.lean = 6 * wave(t, 10);
				p.shrug = 1.2F * Math.abs(wave(t, 10));
				p.roll = -8 * wave(t, 10);
				p.arms(10, 14, 10, -14);
			}
		}
	}

	/** Canthal tilt: nothing but eyes, and they get narrower. */
	private static void tilt(MogPose p, float t, float r, int variant) {
		float in = ramp(t, 0.1F, 0.7F);
		p.zoom = 1.3F + 0.3F * in;
		p.brows(-20 - 12 * in, -0.4F - 0.5F * in);
		p.shut(0.25F + 0.4F * in);
		if (variant == 0) {
			p.pitch = 13;
			p.yaw = -r * 16 + r * 32 * in;
			p.roll = r * 9;
			p.forward = 2.5F * in;
		} else if (variant == 1) {
			// Over the shoulder.
			p.turn = -r * 60;
			p.yaw = r * 52;
			p.pitch = -5;
			p.roll = -r * 9;
			p.shrug = 1.4F;
		} else if (variant == 2) {
			// Comes up from below, inch by inch.
			p.hop = -5 + 5 * in;
			p.pitch = 22 - 24 * in;
			p.zoom = 1.6F - 0.3F * in;
			p.roll = 4 * wave(t, 6);
		} else {
			// Draws the line from the eye up to the temple.
			p.roll = t < 0.7F ? -r * 12 : r * 12;
			p.pitch = 5;
			p.arms(-128 - 34 * in, 0, -22 + 34 * in, -128 - 34 * in, 0, 22 - 34 * in);
		}
	}

	/** Cheekbones: from the side, cheeks sucked in. */
	private static void cheekbones(MogPose p, float t, float r, int variant) {
		p.zoom = 1.2F;
		p.brows(-8, 0.6F);
		p.pinch = 0.17F * ramp(t, 0.15F, 0.2F) + 0.03F * wave(t, 13);
		p.stretch = p.pinch * 0.4F;
		p.shut(0.45F);
		if (variant == 0) {
			boolean first = t < 0.55F;
			p.turn = (first ? -r : r) * 42;
			p.yaw = (first ? -r : r) * 24;
			p.pitch = -7;
			p.roll = first ? 8 : -8;
		} else if (variant == 1) {
			// Left, right, left, right.
			float side = beat(t, 0.6F, 20) % 2 == 0 ? 1 : -1;
			p.yaw = side * 52;
			p.roll = -side * 13;
			p.twist = -side * 16;
			p.shift = side * 3;
			p.hop = 1;
		} else if (variant == 2) {
			// Chin on the shoulder, then slowly around to the other one.
			float way = -Mth.cos(ramp(t, 0.1F, 1.2F) * Mth.PI);
			p.yaw = r * 44 * way;
			p.turn = -r * 20 * way;
			p.pitch = 7 - 12 * (1 - way * way);
			p.shrug = 1.3F * way * way;
			p.shut(0.6F);
		} else {
			// Both hands frame the face, first upright, then across.
			boolean up = t < 0.6F;
			p.arms(-138, 0, up ? 4 : 18, -138, 0, up ? -4 : -18);
			p.roll = r * (up ? 15 : -15);
			p.yaw = r * (up ? 20 : -20);
			p.lean = -r * 5;
		}
	}

	/** Jawline: the chin goes up, and up, and chews. */
	private static void jawline(MogPose p, float t, float r, int variant) {
		float chew = Math.max(0, wave(t, 15)) * ramp(t, 0.35F, 0.1F);
		p.pitch = t < 0.16F ? 16 : -31 + 4 * chew;
		p.zoom = 1.2F;
		p.stretch = 0.09F + 0.07F * chew;
		p.jaw = 0.35F * chew;
		p.brows(-12, 0.7F);
		p.shut(0.5F);
		if (variant == 0) {
			p.turn = r * 56;
			p.yaw = r * 16;
			p.roll = -r * 5;
		} else if (variant == 1) {
			p.yaw = 52 * Mth.sin(-1.3F + 3 * t);
			p.turn = 12 * Mth.sin(-1.3F + 3 * t);
			p.arms(20, 48, 20, -48);
		} else if (variant == 2) {
			// Bites the air, with the chin pushed forward.
			float bite = Math.max(0, wave(t, 10));
			p.pitch = -14 - 12 * bite;
			p.forward = 3 - 1.5F * bite;
			p.jaw = 0.9F * bite;
			p.stretch = 0.06F + 0.12F * bite;
			p.roll = r * 10;
			p.arms(-20, 30, -20, -30);
		} else {
			// A hand strokes the chin.
			p.turn = -r * 34;
			p.yaw = -r * 12;
			p.arms(-124 + 13 * wave(t, 9), 0, -25, 22, 0, -36);
			p.shrug = 0.6F;
		}
	}

	/** Eyes: some let the eyebrows dance, some stare, and most of them wink. */
	private static void eyes(MogPose p, float t, float r, int variant) {
		p.zoom = 1.45F;
		p.pitch = 5;
		p.shut(0);
		if (variant == 2) {
			// Wide open, closer and closer, then narrow all of a sudden.
			float in = ramp(t, 0, 0.8F);
			p.forward = 4 * in;
			p.pitch = 9 * in;
			p.yaw = r * 5;
			if (t < 0.85F) p.brows(8, 2.3F);
			else {
				p.brows(-30, -1);
				p.shut(0.65F);
			}
			return;
		}
		if (variant == 3) {
			// A look to the left, a look to the right, and two slow blinks.
			float side = t < 0.4F ? -1 : t < 0.8F ? 1 : 0;
			p.yaw = side * 30;
			p.roll = -side * 6;
			p.brows(-6, side == 0 ? 1.2F : 0.3F);
			p.shut(side != 0 ? 0.3F : t % 0.4F < 0.17F ? 1 : 0.2F);
			p.pitch = side == 0 ? -7 : 3;
			return;
		}
		if (t > (variant == 0 ? 0.95F : 0.6F)) {
			boolean right = variant == 0;
			// The second one winks twice.
			boolean shut = right ? t < 1.3F : t < 0.8F || t > 0.95F && t < 1.15F;
			p.shutRight = right && shut ? 1 : 0;
			p.shutLeft = !right && shut ? 1 : 0;
			p.browRight = right ? 10 : -20;
			p.browLeft = right ? -20 : 10;
			p.liftRight = right ? -1.1F : 1.6F;
			p.liftLeft = right ? 1.6F : -1.1F;
			p.roll = right ? 13 : -13;
			p.yaw = r * 14;
			p.zoom = 1.6F;
			if (right) p.point(r, 0);
			return;
		}
		boolean first = beat(t, variant == 0 ? 0.19F : 0.3F, 99) % 2 == 0;
		p.browRight = first ? 16 : -28;
		p.browLeft = first ? -28 : 16;
		p.liftRight = first ? 2.1F : -0.8F;
		p.liftLeft = first ? -0.8F : 2.1F;
		p.roll = first ? 7 : -7;
		p.yaw = variant == 0 ? 0 : -r * 18;
	}

	/** Symmetry: gets everything into place, everybody in another way, and freezes. */
	private static void symmetry(MogPose p, float t, int variant) {
		p.brows(-16, -0.2F);
		p.zoom = 1.28F;
		if (t < 0.44F) {
			float side = t < 0.22F ? 1 : -1;
			switch (variant) {
				case 0 -> p.roll = side * 28;
				case 1 -> p.yaw = side * 50;
				case 2 -> p.pitch = side * 26;
				default -> {
					p.lean = side * 10;
					p.shift = side * 8;
				}
			}
			return;
		}
		p.shut(0.4F);
		switch (variant) {
			case 0 -> {
				p.arms(-16, 74, -16, -74);
				p.pitch = -4;
			}
			// Palms together in the middle.
			case 1 -> p.arms(-82, -32, 0, -82, 32, 0);
			// The hands show where the middle is.
			case 2 -> p.arms(-150, 0, -14, -150, 0, 14);
			default -> {
				// Stands like a statue.
				p.arms(0, 0, 0, 0);
				p.pitch = -9;
				p.shut(1);
			}
		}
	}

	/** Proportions: a jump, once around, for everybody to see. */
	private static void proportions(MogPose p, float t, float r, int variant) {
		p.zoom = 0.72F;
		p.pitch = -9;
		p.brows(-14, 0.3F);
		p.flap = 1;
		if (variant == 3) {
			// Does not jump. Shows itself from head to toe, one hand after the other.
			float down = ramp(t, 0.1F, 0.9F);
			p.turn = r * 22 * wave(t, 5);
			p.yaw = -r * 14 * wave(t, 5);
			p.lean = 9 * wave(t, 5);
			p.arms(-150 + 150 * down, 30 + 14 * wave(t, 5), -150 + 150 * down, -30 + 14 * wave(t, 5));
			p.pitch = down < 1 ? 8 : -14;
			p.paw = down;
			return;
		}
		if (t < 0.18F) {
			p.squash = 0.24F;
			p.hop = -2;
			p.arms(40, 20, 40, -20);
			return;
		}
		float spin = Mth.sin(ramp(t, 0.18F, 0.7F) * Mth.HALF_PI);
		p.turn = spin < 1 ? (variant == 1 ? -r : r) * 360 * spin : r * 16;
		p.hop = 4.5F * Mth.sin(ramp(t, 0.18F, 0.55F) * Mth.PI);
		if (spin < 1) p.arms(-10, 95, -10, -95);
		else if (variant == 0) p.arms(18, 48, 18, -48);
		else if (variant == 1) p.arms(-170, -30, 18, -48);
		else p.arms(-90, -78, -16, -90, 78, 16);
		if (spin >= 1) p.twist = 7 * wave(t, 9);
		p.paw = spin >= 1 ? 1 : 0;
	}

	/** Aura: rises from the ground, trembles, and lets go. */
	private static void aura(MogPose p, float t, float age, float r, int variant, boolean calm) {
		float in = ramp(t, 0, 0.75F);
		boolean burst = t > 0.85F;
		p.special = 1;
		p.flap = 1;
		p.wag = 1;
		p.zoom = burst ? 0.92F : 0.84F;
		p.brows(-26, -0.6F);
		if (!burst) {
			p.shut(1);
			if (variant % 2 == 0) {
				p.hop = 3 * in;
				p.pitch = 14 - 32 * in;
				p.arms(-14, 24 + 66 * in, -14, -24 - 66 * in);
			} else {
				// Gathers all of it between the hands first, deep down.
				p.hop = -1.2F * in;
				p.pitch = 4 + 12 * in;
				p.squash = 0.08F * in;
				p.arms(-20 - 40 * in, -44 * in, 0, -20 - 40 * in, 44 * in, 0);
			}
			if (!calm) {
				p.roll = 2.6F * in * wave(age, 47);
				p.shift = 0.8F * in * wave(age, 39);
			}
			return;
		}
		p.shut(0.3F);
		p.jaw = 1;
		p.paw = 1;
		p.hop = 2 + 0.9F * wave(t, 6);
		if (variant == 0) {
			p.arms(-168, 38, -168, -38);
			p.pitch = -24;
		} else if (variant == 1) {
			// Arms wide, the oldest way to show who is in charge here.
			p.arms(0, 92, 0, -92);
			p.pitch = -10;
			p.yaw = r * 20;
		} else if (variant == 3) {
			// Lets go of it, right at the other one.
			p.arms(-92, r * 26, 0, -92, r * 26, 0);
			p.shift = -r * 5;
			p.forward = 2;
			p.yaw = r * 24;
			p.pitch = -4;
		} else {
			// Dabs at the other one.
			p.arms(-105, 0, r * 66, -122, 0, r * 44);
			p.lean = r * 12;
			p.pitch = 24;
			p.yaw = r * 24;
		}
	}

	/** Nose to nose, and nobody blinks. */
	private static void tension(MogPose p, float t, float age, float r, boolean calm) {
		float in = ramp(t, 0, 1.7F), shove = Math.max(0, wave(t + (r > 0 ? 0 : 0.55F), 5.7F));
		p.turn = r * 34;
		p.yaw = r * 40;
		p.pitch = -4 + 9 * shove;
		p.forward = 2 + 3 * shove;
		p.shift = r * (5 + 9 * in + 5 * shove);
		p.zoom = 1.05F + 0.25F * in;
		p.brows(-30, -1);
		p.shut(0.5F + 0.15F * in);
		p.jaw = 0.25F * shove;
		p.shrug = 1.4F * in;
		p.arms(34, 24, 34, -24);
		p.special = in;
		if (calm) return;
		p.roll = 2.4F * wave(age, 43) * in;
		p.hop = 0.35F * wave(age, 51) * in;
	}

	/** Down, up, once around with a fist in the air. Then the glasses, and then it dances. */
	private static void win(MogPose p, float t, float r, int variant, boolean calm) {
		p.special = 1;
		p.flap = 1;
		p.wag = 1;
		p.brows(-18, 0.6F);
		p.shut(0.3F);
		p.glasses = ramp(t, 0.75F, 0.6F);
		if (t < 0.17F) {
			p.squash = 0.3F;
			p.hop = -2;
			p.pitch = 18;
			p.arms(50, 14, 50, -14);
			return;
		}
		if (t < 0.8F) {
			float air = ramp(t, 0.17F, 0.6F);
			p.hop = calm ? 2 : 6 * Mth.sin(air * Mth.PI);
			p.turn = calm ? 0 : -r * 360 * Mth.sin(air * Mth.HALF_PI);
			p.zoom = 0.8F;
			p.pitch = -26;
			p.jaw = 1;
			p.arms(-178, 6, -20, -58);
			return;
		}
		if (t < 1.5F) {
			// Waits for the glasses, arms wide. They land, and the head nods.
			p.zoom = 1.12F;
			p.pitch = t < 1.35F ? -22 : 9;
			p.arms(-24, 82, -24, -82);
			p.jaw = 0.3F;
			return;
		}
		float beat = t - 1.5F, step = wave(beat, 7.6F), bounce = Math.abs(wave(beat, 7.6F));
		p.zoom = 0.94F;
		p.hop = calm ? 0 : 1.6F * bounce;
		p.squash = 0.07F * (1 - bounce);
		p.paw = bounce;
		p.pitch = -10 + 9 * (1 - bounce);
		if (variant == 0) {
			// Hips one way, arms the other way.
			float side = step > 0 ? 1 : -1;
			p.lean = side * 11;
			p.twist = side * 22;
			p.shift = side * 4;
			p.yaw = -side * 14;
			p.arms(beat % 1.65F < 0.82F ? -28 : 28, side * 34, beat % 1.65F < 0.82F ? -28 : 28, side * 34);
		} else if (variant == 1) {
			// Raise the roof.
			p.arms(-158 + 20 * step, 0, -14, -158 + 20 * step, 0, 14);
			p.turn = 26 * wave(beat, 1.9F);
			p.yaw = 18 * wave(beat, 1.9F);
			p.roll = 11 * step;
		} else if (variant == 3) {
			// Runs on the spot, fists first.
			p.arms(-95 + 45 * step, -10, 0, -95 - 45 * step, 10, 0);
			p.twist = -16 * step;
			p.roll = 7 * step;
			p.yaw = 10 * wave(beat, 1.9F);
		} else {
			// Points at the other one and laughs.
			p.point(r, 16 * step);
			p.turn = r * 24;
			p.yaw = r * 26;
			p.shift = r * 5;
			p.jaw = bounce;
			p.pitch = -18 + 15 * bounce;
			p.shrug = 1.2F * bounce;
		}
	}

	/** Shock, a blow nobody has seen, and then it all sinks in. */
	private static void lose(MogPose p, float t, float age, float r, boolean calm) {
		p.jaw = 1;
		if (t < 0.24F) {
			p.zoom = 1.3F;
			p.brows(24, 2.6F);
			p.shut(0);
			p.yaw = r * 14;
			p.pitch = -6;
			p.forward = -2;
			return;
		}
		if (t < 0.46F) {
			// The head flies to the side.
			p.yaw = -r * 78;
			p.turn = -r * 40;
			p.roll = r * 34;
			p.pitch = -26;
			p.shift = -r * 15;
			p.lean = -r * 16;
			p.zoom = 0.9F;
			p.shut(1);
			p.brows(26, 1.5F);
			p.arms(-70, 60, -70, -60);
			return;
		}
		if (t < 0.7F) {
			// And there comes the stamp from above.
			p.squash = 0.36F;
			p.hop = -2.5F;
			p.pitch = 40;
			p.zoom = 0.9F;
			p.shut(1);
			p.brows(30, 1);
			return;
		}
		float sob = Math.max(0, wave(t, 11)), no = wave(t, 3.1F);
		p.pitch = 11 - 9 * sob;
		p.roll = -r * 12;
		p.yaw = -r * 6 + 15 * no;
		p.turn = -r * 12;
		// High enough that nobody misses the tears behind the stamp.
		p.hop = 1.5F + 0.6F * sob;
		p.shrug = 2.2F * sob;
		p.zoom = 0.8F;
		p.brows(30, 1);
		p.shut(0.75F);
		p.jaw = 0.4F + 0.5F * sob;
		// Hands over the face, or what is left of it.
		if (t > 2) p.arms(-118 - 5 * sob, 0, -30, -118 - 5 * sob, 0, 30);
		else p.arms(-14, 4, -14, -4);
		if (!calm) p.shift = 0.5F * wave(age, 41);
	}

	/** The accent every kind of creature has. */
	private static void style(MogPose p, Style style, int cue, float t, float age, float r, boolean calm) {
		boolean show = cue == 6, lost = cue == LOSE, won = cue == WIN;
		float shake = calm ? 0 : 1;
		switch (style) {
			case UNDEAD -> {
				// Nothing about it is smooth, and the neck has seen better days.
				p.yaw = Math.round(p.yaw / 13) * 13;
				p.roll += 9;
				if (show) p.arms(-90 + 9 * wave(t, 9), 0, -90 - 9 * wave(t, 9), 0);
				else if (p.arms == 0) p.arms(-34, 6, -52, -6);
			}
			case BONES -> {
				p.roll += shake * 2.2F * wave(age, 37);
				if (show) p.lean += 9 * wave(t, 6);
			}
			case CREEPER -> {
				p.special = show || won ? 0.5F + 0.5F * wave(t, 9) : cue == TENSION ? ramp(t, 0.2F, 2) : 0;
				p.squash += shake * p.special * 0.05F * wave(age, 45);
				if (cue == 2) p.pitch -= 8;
			}
			case ENDER -> {
				p.up = lost ? 0 : 1.5F;
				if (show || won || cue == TENSION) p.up = 5;
				p.special = show || won ? 1 : 0;
				float flicker = wave(age, 53) * wave(age, 7.3F);
				p.yaw += shake * (p.special > 0 ? 5 : 1.2F) * flicker;
			}
			case CRAWLER -> {
				p.lean += 7 * wave(age, 6.5F);
				p.yaw += shake * 7 * wave(age, 19) * Math.max(0, wave(age, 2.1F));
				p.walk = lost ? 0 : show ? 1.4F : 0.5F;
			}
			case BEAST -> {
				// Chews on, whatever happens.
				p.pitch += lost ? 0 : 3.5F * wave(age, 7);
				p.roll += 4 * wave(age, 3.1F);
				if (show) {
					p.pitch += 14 * wave(t, 9);
					p.walk = 0.9F;
				}
			}
			case HORSE -> {
				p.pitch += lost ? 6 : -6 + 5 * wave(age, 2.4F);
				// The mane has to fly.
				if (cue == 1 || show || won) p.roll += 20 * wave(t, 5.4F);
				p.walk = show ? 0.8F : 0;
			}
			case BIRD -> {
				float peck = Math.max(0, wave(age, 8.5F));
				p.forward += lost ? 0 : 3 * peck;
				p.pitch += 7 * peck;
				p.special = show || won ? 1 : 0;
				p.hop += show ? 2.5F * Math.abs(wave(t, 9)) : 0;
			}
			case JELLY -> {
				p.squash += (show || won ? 0.24F : lost ? 0.03F : 0.09F) * wave(age, show || won ? 9 : 5) + (lost ? 0.28F : 0);
				p.hop += show || won ? 5 * Math.abs(wave(age, 4.5F)) : 0;
			}
			case FLYER -> {
				p.hop += lost ? 0 : 1.5F * wave(age, 2.8F);
				p.lean += 9 * wave(age, 1.9F);
				p.special = show || won || cue == TENSION ? 1 : 0;
				if (show && !calm) p.bow = 360 * Mth.sin(ramp(t, 0.1F, 0.9F) * Mth.HALF_PI) % 360;
			}
			case HEAVY -> {
				// The ground feels it.
				float stomp = Math.abs(wave(t, 4.2F));
				if (show || won) {
					p.hop += 2.2F * stomp;
					p.lean += 8 * wave(t, 4.2F);
				}
				p.special = show ? 1 : 0;
				p.brows(p.browRight - 5, p.liftRight - 0.3F);
			}
			case VILLAGER -> {
				// Hmm.
				p.forward += lost ? 0 : 1.1F * Math.max(0, wave(age, 5));
				if (show) p.yaw += 18 * wave(t, 9);
			}
			case FISH -> {
				// The good side is always the side.
				if (cue != 4 && cue != 5) p.turn += r * 42;
				p.lean += (show || won ? 30 : lost ? 0 : 8) * wave(age, show || won ? 11 : 4) + (lost ? r * 62 : 0);
				p.special = show || won ? 1 : 0.5F;
				p.walk = 0.8F;
			}
			case CAT -> {
				if (cue < 5) p.roll += 15 * wave(age, 1.7F);
				p.brows(p.browRight - 4, p.liftRight);
			}
			case BOSS -> {
				p.zoom *= 1 + 0.05F * wave(age, 1.7F);
				p.pitch += lost ? 0 : -4;
				p.special = show || won ? 1 : 0;
				p.roll += 5 * wave(age, 1.3F);
			}
			default -> {
			}
		}
	}

	/** Around and around with a rest in between. */
	private static float spin(float t, float length) {
		return 360 * Mth.sin(ramp(t % length, 0, length * 0.75F) * Mth.HALF_PI);
	}
}
