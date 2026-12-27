package dev.lockout.client.ui.gamble;

import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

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

	/** Head: to the side, down, tilted, forward, up. */
	float yaw, pitch, roll, forward, up;
	/** The whole body, turned around the head. */
	float turn, bow, lean, hop, squash;
	/** Arms, as far as there are any, and how much they follow. */
	float rightX, rightZ, leftX, leftZ, arms;
	/** Eyebrows: angle, below zero is grim, and height. */
	float browRight, browLeft, liftRight, liftLeft;
	float zoom = 1, walk, special, glasses;

	/** Everything glides towards where it should be. */
	void follow(MogPose to, float dt) {
		float k = 1 - (float) Math.exp(-dt * 9), q = 1 - (float) Math.exp(-dt * 16), s = 1 - (float) Math.exp(-dt * 5);
		// A pirouette is a full turn, the way back is not another one.
		yaw = Mth.lerp(k, near(yaw, to.yaw), to.yaw);
		pitch = Mth.lerp(k, pitch, to.pitch);
		roll = Mth.lerp(k, roll, to.roll);
		forward = Mth.lerp(k, forward, to.forward);
		up = Mth.lerp(k, up, to.up);
		turn = Mth.lerp(k, near(turn, to.turn), to.turn);
		bow = Mth.lerp(k, near(bow, to.bow), to.bow);
		lean = Mth.lerp(k, lean, to.lean);
		hop = Mth.lerp(q, hop, to.hop);
		squash = Mth.lerp(q, squash, to.squash);
		rightX = Mth.lerp(k, rightX, to.rightX);
		rightZ = Mth.lerp(k, rightZ, to.rightZ);
		leftX = Mth.lerp(k, leftX, to.leftX);
		leftZ = Mth.lerp(k, leftZ, to.leftZ);
		arms = Mth.lerp(k, arms, to.arms);
		browRight = Mth.lerp(q, browRight, to.browRight);
		browLeft = Mth.lerp(q, browLeft, to.browLeft);
		liftRight = Mth.lerp(q, liftRight, to.liftRight);
		liftLeft = Mth.lerp(q, liftLeft, to.liftLeft);
		zoom = Mth.lerp(s, zoom, to.zoom);
		walk = Mth.lerp(k, walk, to.walk);
		special = Mth.lerp(k, special, to.special);
		glasses = to.glasses;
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
		this.rightX = rightX;
		this.rightZ = rightZ;
		this.leftX = leftX;
		this.leftZ = leftZ;
		arms = 1;
	}

	/**
	 * @param cue     what is going on
	 * @param t       seconds since it began
	 * @param age     seconds on the screen
	 * @param rival   1 if the other one is to the right, -1 if to the left, 0 if there is nobody
	 * @param variant which of the poses for this moment
	 */
	static MogPose aim(Style style, int cue, float t, float age, float rival, int variant, boolean calm) {
		MogPose p = new MogPose();
		if (style == Style.HEAVY || style == Style.BOSS) t *= 0.7F;
		if (style == Style.CRAWLER || style == Style.BIRD) t *= 1.35F;
		float r = rival == 0 ? 1 : rival;
		p.brows(-12, 0);
		switch (cue) {
			case MEET -> {
				// Turned away, then the head snaps around.
				boolean seen = t > 0.9F;
				p.turn = seen ? r * 22 : -r * 75;
				p.yaw = seen ? r * 38 : -r * 25;
				p.pitch = seen ? -8 : 14;
				p.forward = seen ? 1.5F : 0;
				p.brows(seen ? -24 : 0, seen ? -0.7F : 0);
			}
			case SCAN -> {
				p.yaw = 38 * wave(t, 2.3F);
				p.pitch = -7;
				p.brows(-14, -0.3F);
			}
			case 0 -> {
				// Canthal tilt: right into the camera, nothing but eyes.
				p.zoom = 1.42F;
				p.brows(-22, -0.6F);
				if (variant == 0) {
					p.pitch = 9;
					p.yaw = r * 12 * wave(t, 2.2F);
					p.roll = r * 7;
				} else if (variant == 1) {
					// Over the shoulder.
					p.turn = -r * 80;
					p.yaw = r * 62;
					p.pitch = -4;
					p.roll = -r * 6;
				} else {
					p.forward = 3 * Math.abs(wave(t, 3.6F));
					p.pitch = 4;
					p.roll = 10 * wave(t, 3);
				}
			}
			case 1 -> {
				// Cheekbones: from the side, cheeks sucked in.
				p.zoom = 1.18F;
				p.brows(-8, 0.4F);
				if (variant == 0) {
					p.turn = r * 34;
					p.yaw = r * 20;
					p.pitch = -5;
				} else if (variant == 1) {
					// Left, right, left.
					float side = t % 1.1F < 0.55F ? 1 : -1;
					p.yaw = side * 46;
					p.roll = -side * 7;
				} else {
					p.turn = -r * 38;
					p.yaw = -r * 14;
					p.roll = r * 13;
					p.pitch = -3;
				}
			}
			case 2 -> {
				// Jawline: chin up, as if the ceiling was interesting.
				p.pitch = -27 - 5 * wave(t, 3);
				p.zoom = 1.15F;
				p.brows(-10, 0.5F);
				if (variant == 0) {
					p.turn = r * 48;
					p.yaw = r * 14;
				} else if (variant == 1) p.yaw = 44 * wave(t, 2.6F);
				else {
					// A hand strokes the chin.
					p.turn = -r * 30;
					p.yaw = -r * 10;
					p.arms(-128 + 7 * wave(t, 8), -24, 0, -8);
				}
			}
			case 3 -> {
				// Eyes: one eyebrow after the other.
				p.zoom = 1.5F;
				p.pitch = 5;
				float beat = t % 0.9F;
				boolean first = beat < 0.45F;
				p.browRight = first ? 14 : -26;
				p.browLeft = first ? -26 : 14;
				p.liftRight = first ? 1.5F : -0.7F;
				p.liftLeft = first ? -0.7F : 1.5F;
				p.yaw = variant == 0 ? 0 : (variant == 1 ? r : -r) * 16;
				p.roll = (first ? 1 : -1) * 5;
			}
			case 4 -> {
				// Symmetry: dead straight, with a crack of the neck before.
				p.brows(-16, -0.2F);
				p.zoom = 1.25F;
				if (t < 0.7F) p.roll = (variant == 1 ? -1 : 1) * (t < 0.35F ? 22 : -22);
			}
			case 5 -> {
				// Proportions: once around, for everybody to see.
				p.zoom = 0.72F;
				float spin = Mth.sin(ramp(t, 0.1F, 0.85F) * Mth.HALF_PI);
				p.turn = r * (spin < 1 ? 360 * spin : 0) + (spin < 1 ? 0 : r * 14);
				p.pitch = -9;
				p.brows(-14, 0.3F);
				// Hands on the hips.
				p.arms(18, 42, 18, -42);
			}
			case 6 -> {
				p.zoom = 0.84F;
				p.pitch = -13;
				p.yaw = r * 14 * wave(t, 1.8F);
				p.brows(-22, -0.4F);
				p.special = 1;
				if (variant == 0) p.arms(-170 - 8 * wave(t, 11), -26, -170 + 8 * wave(t, 11), 26);
				else if (variant == 1) p.arms(-95, 74, -95, -74);
				else {
					// Dabs at the other one.
					p.arms(-105, r * 60, -120, r * 40);
					p.lean = r * 9;
					p.pitch = 18;
				}
			}
			case TENSION -> {
				p.turn = r * 20;
				p.yaw = r * 36;
				p.pitch = -9;
				p.forward = 2;
				p.zoom = 1.1F + 0.12F * ramp(t, 0, 2);
				p.brows(-28, -0.9F);
				if (!calm) p.roll = 1.6F * wave(age, 41) * ramp(t, 0.3F, 1.6F);
			}
			case WIN -> {
				p.zoom = 1.05F;
				p.pitch = -16 + 6 * wave(t, 6.4F);
				p.turn = 24 * wave(t, 1.6F);
				p.yaw = 14 * wave(t, 1.6F);
				p.hop = calm ? 0 : 1.6F * Math.abs(wave(t, 6.4F));
				p.brows(-18, 0.6F);
				p.special = 1;
				p.glasses = ramp(t, 0.35F, 0.9F);
				float pump = 14 * wave(t, 12.8F);
				p.arms(-160 + pump, -22, -160 - pump, 22);
			}
			default -> {
				// Lost: the head hangs, and the eyebrows as well.
				p.pitch = 34 + 3 * wave(t, 2);
				p.roll = -r * 13;
				p.yaw = -r * 16;
				p.turn = -r * 26;
				p.hop = -1;
				p.zoom = 0.86F;
				p.brows(28, 0.9F);
				if (!calm) p.yaw += 1.4F * wave(age, 34);
				p.arms(-14, 4, -14, -4);
			}
		}
		style(p, style, cue, t, age, r, calm);
		return p;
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
				// No muscles, nothing holds the skull back.
				if (show || won) p.yaw += spin(t, show ? 1.1F : 1.5F);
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
					p.pitch = -24 + 15 * wave(t, 7);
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
				if (cue == SCAN || show) p.yaw += 18 * wave(t, 9);
				if (show) p.pitch = -20;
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
				if (show) p.pitch = -20;
				p.brows(p.browRight - 4, p.liftRight);
			}
			case BOSS -> {
				p.zoom *= 1 + 0.05F * wave(age, 1.7F);
				p.pitch += lost ? 0 : -4;
				p.special = show || won ? 1 : 0;
				p.roll += 5 * wave(age, 1.3F);
			}
			default -> {
				// People can do everything they have seen in short videos.
				if (cue == SCAN) p.arms(4, 5, -72 - 6 * wave(t, 6), 14);
			}
		}
	}

	/** Around and around with a rest in between. */
	private static float spin(float t, float length) {
		return 360 * Mth.sin(ramp(t % length, 0, length * 0.75F) * Mth.HALF_PI);
	}
}
