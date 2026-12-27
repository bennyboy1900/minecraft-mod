package dev.lockout.client.events;

import dev.lockout.client.Style;
import dev.lockout.events.Gene;
import net.minecraft.util.Mth;

/** What grows on somebody with new genes. Pixels in the space of the part it hangs on: y down, minus z to the front, the right arm at minus x. */
final class GeneBody {
	enum Bone {
		HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG
	}

	/** @param air 1 while falling or flying  @param step how the legs swing  @param blink eyes shut */
	record Mood(float time, float air, float step, boolean blink) {
	}

	private static final int BONE = 0xF4ECD8, SHADE = 0xD8C8A0, PINK = 0xF0A0B0, BLACK = 0x1A1418, WHITE = 0xFFFFFF;

	private GeneBody() {
	}

	static boolean grows(Gene gene, Bone bone) {
		return switch (gene) {
			case MUSCLES -> false;
			case FROG -> bone == Bone.HEAD || bone == Bone.RIGHT_LEG || bone == Bone.LEFT_LEG;
			case TURTLE -> bone == Bone.BODY;
			case GORILLA -> bone == Bone.HEAD || arm(bone);
			case MOLE, OWL -> bone == Bone.HEAD || gene == Gene.MOLE && arm(bone);
			case ELEPHANT, BRAIN -> bone == Bone.HEAD;
			case SHARK -> bone == Bone.BODY || arm(bone);
			case SCORPION -> bone == Bone.BODY;
			case YETI -> true;
			default -> bone == Bone.HEAD || bone == Bone.BODY;
		};
	}

	private static boolean arm(Bone bone) {
		return bone == Bone.RIGHT_ARM || bone == Bone.LEFT_ARM;
	}

	/** @param g how far it has grown, a little more than 1 for a moment */
	static void draw(Gene gene, Bone bone, Pen p, float g, Mood m) {
		float side = bone == Bone.LEFT_ARM || bone == Bone.LEFT_LEG ? 1 : -1;
		switch (gene) {
			case CHEETAH -> cheetah(bone, p, g, m);
			case FROG -> frog(bone, p, g, m);
			case TURTLE -> turtle(p, g);
			case SHARK -> shark(bone, p, g, m, side);
			case GORILLA -> gorilla(bone, p, g, side);
			case MOLE -> mole(bone, p, g, side);
			case ELEPHANT -> elephant(p, g, m);
			case MOUSE -> mouse(bone, p, g, m);
			case GIRAFFE -> giraffe(bone, p, g, m);
			case BIRD -> bird(bone, p, g, m);
			case YETI -> yeti(bone, p, g, side);
			case SCORPION -> scorpion(p, g, m);
			case BRAIN -> brain(p, g, m);
			case RHINO -> rhino(bone, p, g);
			case OWL -> owl(p, g, m);
			case AXOLOTL -> axolotl(bone, p, g, m);
			default -> {
			}
		}
	}

	private interface Paint {
		int of(int segment);
	}

	/** A row of pieces, each a little thinner and turned a little further than the one before. Starts downwards. */
	private static void chain(Pen p, int many, float length, float from, float to, float first, float each, float sway, Paint paint) {
		p.turn(first, 0, sway);
		for (int i = 0; i < many; i++) {
			float r = Mth.lerp(i / (float) Math.max(1, many - 1), from, to) / 2;
			p.box(-r, 0, -r, r, length + r * 0.5F, r, paint.of(i));
			p.move(0, length, 0).turn(each, 0, sway * 0.7F);
		}
	}

	private static float sway(Mood m, float fast, float far) {
		return Mth.sin(m.time * fast) * far;
	}

	private static void ear(Pen p, float x, float y, float r, int color, int inside) {
		for (int i = -1; i <= 1; i += 2) {
			p.push().move(i * x, y, 0).turn(0, -i * 0.25F, i * 0.12F);
			p.box(-r, -r * 0.7F, -0.6F, r, r * 0.7F, 0.6F, color).box(-r * 0.7F, -r, -0.6F, r * 0.7F, r, 0.6F, color);
			p.box(-r * 0.6F, -r * 0.6F, -0.85F, r * 0.6F, r * 0.65F, -0.5F, inside).pop();
		}
	}

	private static void whiskers(Pen p, int color) {
		for (int i = -1; i <= 1; i += 2) for (int j = 0; j < 2; j++) {
			p.push().move(i * 1.6F, -2.4F + j * 0.9F, -4.2F).turn(0, i * 0.3F, i * (j == 0 ? -0.14F : 0.14F));
			p.box(0, -0.12F, -0.12F, i * 4.6F, 0.12F, 0.12F, color).pop();
		}
	}

	private static void cheetah(Bone bone, Pen p, float g, Mood m) {
		int fur = 0xF2B33D, spot = 0x4A2C10;
		if (bone == Bone.HEAD) {
			p.move(0, -8, 0).size(g);
			ear(p, 3.3F, -1.2F, 1.9F, fur, 0xFBE9C8);
			p.move(0, 8, 0);
			p.box(-1, -3.6F, -4.8F, 1, -2.5F, -3.9F, spot);
			whiskers(p, WHITE);
			return;
		}
		p.move(0, 11, 1.8F).size(g);
		chain(p, 8, 2.7F, 2, 1.5F, 0.85F, 0.16F + sway(m, 0.05F, 0.05F), sway(m, 0.11F, 0.16F), i -> i > 5 ? BLACK : i % 2 == 0 ? fur : 0xC98A2A);
	}

	private static void frog(Bone bone, Pen p, float g, Mood m) {
		int skin = 0x6CC644, dark = 0x4C9A2C;
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) {
				p.push().move(i * 2.7F, -7.6F, -1.6F).size(g);
				p.box(-1.9F, -3.4F, -1.9F, 1.9F, 0.4F, 1.9F, skin);
				if (m.blink) p.box(-1.4F, -2.9F, -2.2F, 1.4F, -0.4F, -1.8F, dark);
				else p.box(-1.4F, -2.9F, -2.3F, 1.4F, -0.4F, -1.8F, 0xFFF8D8).box(-1.1F, -2.1F, -2.6F, 1.1F, -1.1F, -2.2F, BLACK);
				p.pop();
			}
			return;
		}
		// Feet to paddle with.
		p.move(0, 11.9F, -1).size(g);
		p.box(-2.6F, -1, -2.6F, 2.6F, 0.15F, 1.6F, skin);
		for (int i = -1; i <= 1; i++) p.push().turn(0, -i * 0.32F, 0).box(-0.7F + i * 1.5F, -0.7F, -5.4F, 0.7F + i * 1.5F, 0.14F, -2, i == 0 ? skin : dark).box(-0.9F + i * 1.5F, -0.9F, -6.4F, 0.9F + i * 1.5F, 0.14F, -5, 0xA8E07C).pop();
	}

	private static void turtle(Pen p, float g) {
		int rim = 0xD8C078, shell = 0x4E9A5B, plate = 0x67B874, dark = 0x2F6B40;
		p.move(0, 6, 2).size(g).move(0, -6, -2);
		p.box(-5.4F, -0.6F, 1.9F, 5.4F, 12.6F, 3.1F, rim);
		p.box(-5, 0, 3, 5, 12, 4.6F, dark).box(-4.2F, 1, 4.5F, 4.2F, 11, 5.8F, shell).box(-3, 2.4F, 5.7F, 3, 9.6F, 6.7F, dark);
		p.box(-1.6F, 3, 6.5F, 1.6F, 5.7F, 7.2F, plate).box(-1.6F, 6.3F, 6.5F, 1.6F, 9, 7.2F, plate);
		for (int i = -1; i <= 1; i += 2) for (int j = 0; j < 3; j++) p.cube(i * 3.6F, 2.6F + j * 3.4F, 5.4F, 1.5F, 2.7F, 1.3F, plate);
		p.box(-1.5F, 0.4F, 4.4F, 1.5F, 1.7F, 5.6F, plate).box(-1.5F, 10.3F, 4.4F, 1.5F, 11.6F, 5.6F, plate);
		// And one for the belly.
		p.box(-3.6F, 0.8F, -2.7F, 3.6F, 11.4F, -2, rim);
		for (int j = 0; j < 3; j++) p.box(-3.2F, 1.2F + j * 3.4F, -2.95F, -0.2F, 4.2F + j * 3.4F, -2.5F, 0xEBD9A0).box(0.2F, 1.2F + j * 3.4F, -2.95F, 3.2F, 4.2F + j * 3.4F, -2.5F, 0xEBD9A0);
	}

	private static void shark(Bone bone, Pen p, float g, Mood m, float side) {
		int skin = 0x3F7EA8, light = 0x6FB4DA;
		if (bone != Bone.BODY) {
			p.move(side * 2.6F, 4, 0.4F).size(g);
			for (int i = 0; i < 4; i++) p.box(side * i * 0.9F, i * 0.9F, -0.5F + i * 0.5F, side * (i * 0.9F + 1), 4.4F, 1.3F + i * 0.4F, i == 3 ? light : skin);
			return;
		}
		p.push().move(0, 2, 2).size(g);
		for (int i = 0; i < 6; i++) p.box(-0.75F + i * 0.06F, i * 1.15F - 0.5F, i * 1.05F - 0.2F, 0.75F - i * 0.06F, 6.6F - i * 0.12F, i * 1.05F + 0.95F, i == 5 ? light : skin);
		p.pop().move(0, 10.6F, 1.6F).size(g);
		float beat = sway(m, 0.16F, 0.2F);
		p.turn(0.9F, 0, 0);
		for (int i = 0; i < 4; i++) {
			float r = 1.7F - i * 0.28F;
			p.box(-r, 0, -r, r, 2.9F, r, skin).move(0, 2.6F, 0).turn(0.1F, 0, beat * 0.6F);
		}
		p.push().turn(0.75F, 0, 0).box(-0.4F, -0.5F, -1, 0.4F, 5, 1, skin).box(-0.3F, 4.8F, -0.6F, 0.3F, 6.2F, 0.7F, light).pop();
		p.turn(-0.75F, 0, 0).box(-0.4F, -0.5F, -0.9F, 0.4F, 3.6F, 0.9F, skin);
	}

	/** Uneven hair around a limb. */
	private static void fringe(Pen p, float wide, float deep, float y, float length, int seed, int... colors) {
		int n = 0;
		for (int s = 0; s < 4; s++) {
			float half = s % 2 == 0 ? wide : deep, out = s % 2 == 0 ? deep : wide;
			int many = Math.max(2, Math.round(half * 2 / 1.5F));
			p.push().turn(0, s * Mth.HALF_PI, 0);
			for (int i = 0; i < many; i++, n++) {
				float x = -half + (i + 0.5F) * 2 * half / many, r = half / many + 0.12F, more = ((n * 37 + seed * 17) % 11) / 11F;
				p.push().move(x, y, -out).turn(-0.16F - 0.2F * more, 0, 0).box(-r, 0, -0.55F, r, length * (0.6F + 0.6F * more), 0.4F, colors[(n * 5 + seed) % colors.length]).pop();
			}
			p.pop();
		}
	}

	private static void gorilla(Bone bone, Pen p, float g, float side) {
		int fur = 0x3C2C26, light = 0x574239;
		if (bone == Bone.HEAD) {
			p.move(0, -5.4F, -4).size(g).box(-4.4F, -1, -0.9F, 4.4F, 0.3F, 0.4F, fur);
			return;
		}
		p.move(side, -2, 0).size(g);
		fringe(p, 2.3F, 2.3F, 0.4F, 3.2F, 3, fur, light);
		fringe(p, 2.2F, 2.2F, 5.4F, 3.4F, 5, fur, light, fur);
	}

	private static void mole(Bone bone, Pen p, float g, float side) {
		if (bone == Bone.HEAD) {
			p.move(0, -3, -4).size(g).box(-1.7F, -1.2F, -1.4F, 1.7F, 1.3F, 0.4F, 0x5C4A50).box(-1.1F, -1, -2.6F, 1.1F, 0.7F, -1.2F, 0xF07888);
			p.move(0, 3, 4);
			whiskers(p, 0x2A2024);
			return;
		}
		p.move(side, 9, 0).size(g);
		p.box(-2.5F, -0.6F, -3, 2.5F, 2.4F, 3, PINK);
		for (int i = 0; i < 4; i++) p.push().move(0, 2, -2.25F + i * 1.5F).turn(0, 0, side * 0.22F).box(-0.8F, 0, -0.55F, 0.8F, 2.2F, 0.55F, BONE).box(-0.4F, 2, -0.35F, 0.4F, 3.6F, 0.35F, SHADE).pop();
	}

	private static void elephant(Pen p, float g, Mood m) {
		int skin = 0x8E9AB0, dark = 0x76829A;
		float flap = 0.32F + sway(m, 0.07F, 0.1F) + (Mth.sin(m.time * 0.021F) > 0.93F ? 0.35F * Mth.sin(m.time * 0.9F) : 0);
		for (int i = -1; i <= 1; i += 2) {
			p.push().move(i * 3.9F, -5.4F, 0.6F).size(g).turn(0, -i * flap, i * 0.06F);
			p.box(0, -3.4F, -0.5F, i * 5, 4.6F, 0.6F, skin).box(i * 4.8F, -2.6F, -0.5F, i * 6.6F, 3, 0.6F, skin).box(i * 1, 4.4F, -0.5F, i * 4.2F, 6, 0.6F, dark);
			p.box(i * 0.8F, -2.4F, -0.8F, i * 4.9F, 3.8F, -0.4F, 0xE0A8B8).pop();
			p.push().move(i * 2.3F, -1.8F, -3.8F).size(g);
			chain(p, 4, 1.5F, 1.3F, 0.6F, -0.95F, -0.22F, i * -0.1F, n -> n == 3 ? WHITE : BONE);
			p.pop();
		}
		p.move(0, -3.4F, -3.6F).size(g);
		chain(p, 8, 1.7F, 2.8F, 1.6F, -1.05F, 0.2F + sway(m, 0.06F, 0.05F), sway(m, 0.045F, 0.12F), i -> i % 2 == 0 ? skin : dark);
	}

	private static void mouse(Bone bone, Pen p, float g, Mood m) {
		if (bone == Bone.HEAD) {
			p.move(0, -8, 0).size(g);
			ear(p, 4, -1.6F, 3, 0xB8ACA4, PINK);
			p.move(0, 8, 0).box(-0.8F, -3.4F, -4.9F, 0.8F, -2.2F, -3.9F, 0xF07C98).box(-0.7F, -1.2F, -4.4F, 0.7F, 0, -3.9F, WHITE);
			whiskers(p, 0x4A4044);
			return;
		}
		p.move(0, 11.2F, 1.8F).size(g);
		chain(p, 11, 2, 1.1F, 0.5F, 1.15F, 0.1F + sway(m, 0.05F, 0.07F), sway(m, 0.13F, 0.17F), i -> i % 2 == 0 ? PINK : 0xE08C9C);
	}

	/** How far the head goes up. */
	static final float NECK = 9;

	private static void giraffe(Bone bone, Pen p, float g, Mood m) {
		int fur = 0xF0C878, patch = 0xA05C1C;
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) {
				p.push().move(i * 1.8F, -8, -0.5F).size(g).turn(-0.1F, 0, i * 0.12F).box(-0.5F, -3, -0.5F, 0.5F, 0.2F, 0.5F, fur).box(-0.9F, -4.2F, -0.9F, 0.9F, -2.8F, 0.9F, 0x5A3414).pop();
				p.push().move(i * 3.9F, -6.6F, 0.8F).size(g).turn(0, i * 0.3F, -i * (0.1F + sway(m, 0.09F, 0.1F))).box(0, -0.9F, -0.5F, i * 3.4F, 0.9F, 0.5F, fur).pop();
			}
			return;
		}
		float up = NECK * g;
		p.box(-2.3F, -up - 0.6F, -2.1F, 2.3F, 0.4F, 2.1F, fur);
		p.box(-0.6F, -up - 0.4F, 2, 0.6F, 1.5F, 3, 0x7A4418);
		int n = 0;
		for (float y = -up + 0.4F; y < -1.4F; y += 2.5F, n++) {
			float x = n % 2 == 0 ? -1 : 0.9F;
			p.cube(x, y + 0.9F, -2.1F, 1.9F, 1.8F, 0.3F, patch).cube(-x, y + 1.9F, 2.1F, 1.7F, 1.7F, 0.3F, patch);
			p.cube(-2.3F, y + 1.4F, x * 0.8F, 0.3F, 1.9F, 1.7F, patch).cube(2.3F, y + 0.7F, -x * 0.8F, 0.3F, 1.9F, 1.7F, patch);
		}
		p.move(0, 11, 1.8F).size(g);
		chain(p, 5, 2, 0.9F, 0.7F, 0.5F, -0.08F, sway(m, 0.1F, 0.14F), i -> i == 4 ? 0x3A2010 : fur);
	}

	private static void bird(Bone bone, Pen p, float g, Mood m) {
		int feather = 0x8FD3F4, tip = 0xE8F8FF, dark = 0x5FA8D0;
		if (bone == Bone.HEAD) {
			p.move(0, -3, -4).size(g).box(-1.5F, -1, -1.2F, 1.5F, 0.7F, 0.3F, 0xF5A02C).box(-1, -0.8F, -2.4F, 1, 0.6F, -1, 0xF5A02C).box(-0.6F, -0.4F, -3.3F, 0.6F, 0.9F, -2.2F, 0xD87C18);
			p.move(0, -5, 4).push().turn(-0.35F, 0, 0).box(-0.4F, -3, -1, 0.4F, 0, 0.2F, feather).pop().push().turn(-0.8F, 0, 0).box(-0.4F, -2.6F, -0.4F, 0.4F, 0, 0.6F, dark).pop();
			return;
		}
		// Folded on the ground, beating in the air.
		float beat = m.air * Mth.sin(m.time * 1.1F) * 0.75F, open = 0.35F + 0.8F * m.air + sway(m, 0.06F, 0.05F);
		for (int i = -1; i <= 1; i += 2) {
			p.push().move(i * 1.6F, 1.6F, 2.1F).size(g * 1.15F).turn(0, -i * (1.25F - open), i * (0.75F - 0.95F * m.air + beat));
			p.box(0, -0.8F, -0.5F, i * 7, 0.9F, 0.6F, dark);
			for (int f = 0; f < 5; f++) p.push().move(i * (0.8F + f * 1.5F), 0.4F, 0.05F * f).turn(0, 0, -i * f * 0.11F).box(-0.85F, 0, -0.3F, 0.85F, 4.2F + f * 0.85F, 0.35F, f % 2 == 0 ? feather : 0xA8E0FA).box(-0.7F, 4 + f * 0.85F, -0.25F, 0.7F, 5.2F + f * 0.85F, 0.3F, tip).pop();
			p.pop();
		}
		p.move(0, 11, 2).size(g);
		for (int i = -1; i <= 1; i++) p.push().turn(0.8F, 0, i * -0.35F).box(-0.9F, 0, -0.25F, 0.9F, 4.6F, 0.25F, i == 0 ? feather : dark).box(-0.7F, 4.4F, -0.2F, 0.7F, 5.6F, 0.2F, tip).pop();
	}

	private static void yeti(Bone bone, Pen p, float g, float side) {
		int[] fur = {WHITE, 0xE4EEF6, 0xCBDCE8};
		switch (bone) {
			case HEAD -> {
				for (int i = -1; i <= 1; i += 2) {
					p.push().move(i * 3.3F, -7.4F, -0.6F).size(g).turn(0, 0, i * 2.2F);
					p.box(-1.1F, 0, -1.1F, 1.1F, 2.3F, 1.1F, SHADE).move(0, 2, 0).turn(0, 0, i * 0.6F).box(-0.8F, 0, -0.8F, 0.8F, 2.2F, 0.8F, BONE).move(0, 2, 0).turn(0, 0, i * 0.4F).box(-0.45F, 0, -0.45F, 0.45F, 1.6F, 0.45F, WHITE).pop();
				}
				// Around the chin, and a tuft on top.
				for (int n = 0; n < 6; n++) p.push().move(-3.4F + n * 1.36F, -1.6F, -4).size(g).turn(-0.12F, 0, 0).box(-0.75F, 0, -0.6F, 0.75F, 2.2F + (n * 7 % 4) * 0.5F, 0.3F, fur[n % 3]).pop();
				for (int n = 0; n < 5; n++) p.push().move(-2.4F + n * 1.2F, -7.8F, -1 + (n * 5 % 3)).size(g).turn(0.3F - n % 2 * 0.5F, 0, (n - 2) * 0.22F).box(-0.7F, -2.2F, -0.6F, 0.7F, 0, 0.6F, fur[n % 3]).pop();
			}
			case BODY -> {
				p.move(0, 6, 0).size(g).move(0, -6, 0);
				fringe(p, 4.2F, 2.2F, 0.5F, 3.6F, 2, fur);
				fringe(p, 4.2F, 2.2F, 7.6F, 4.2F, 7, fur);
			}
			case RIGHT_ARM, LEFT_ARM -> {
				p.move(side, -2, 0).size(g);
				fringe(p, 2.3F, 2.3F, 0.3F, 3.6F, 4, fur);
				fringe(p, 2.2F, 2.2F, 6.2F, 3.4F, 9, fur);
			}
			default -> {
				p.move(0, 6, 0).size(g);
				fringe(p, 2.2F, 2.2F, 0, 5.4F, 6, fur);
			}
		}
	}

	private static void scorpion(Pen p, float g, Mood m) {
		int shell = 0x7A3FB0, light = 0xA45BD6;
		p.move(0, 10.6F, 1.6F).size(g);
		float curl = 0.33F + sway(m, 0.05F, 0.018F), side = sway(m, 0.035F, 0.06F);
		p.turn(1.72F, 0, side);
		for (int i = 0; i < 8; i++) {
			float r = 1.75F - i * 0.09F;
			p.box(-r, 0, -r, r, 3.4F, r, shell).box(-r - 0.25F, 2.6F, -r - 0.25F, r + 0.25F, 3.9F, r + 0.25F, light).move(0, 3.7F, 0).turn(curl, 0, side * 0.4F);
		}
		p.box(-2, 0, -2, 2, 3.6F, 2, light).box(-1.4F, 3.4F, -1.4F, 1.4F, 4.4F, 1.4F, shell).move(0, 4.2F, 0).turn(0.35F, 0, 0);
		p.box(-0.8F, 0, -0.8F, 0.8F, 1.8F, 0.8F, BONE).move(0, 1.6F, 0).turn(0.3F, 0, 0).box(-0.45F, 0, -0.45F, 0.45F, 1.9F, 0.45F, SHADE);
		float drop = m.time * 0.03F % 1;
		p.glow(true).cube(0, 2 + drop * 0.6F, 0, 0.7F * drop + 0.3F, 0.9F * drop + 0.3F, 0.7F * drop + 0.3F, 0x8CF060).glow(false);
	}

	private static void brain(Pen p, float g, Mood m) {
		float beat = 1 + 0.035F * Mth.sin(m.time * 0.22F);
		int pink = 0xF58BB8, dark = 0xD8699A, light = 0xFFB0D0;
		p.move(0, -7.6F, 0).size(g * beat, g * beat, g * beat);
		for (int i = -1; i <= 1; i += 2) {
			p.box(i * 0.25F, -2.6F, -3.4F, i * 3.5F, 0.6F, 3.4F, pink);
			for (int j = 0; j < 4; j++) {
				p.cube(i * (1.1F + j % 2 * 0.5F), -2.7F, -2.6F + j * 1.75F, 1.7F, 1.3F, 1.35F, j % 2 == 0 ? light : pink);
				p.cube(i * 3.1F, -1.6F + j % 2 * 0.5F, -2.5F + j * 1.7F, 1.5F, 1.5F, 1.35F, j % 2 == 0 ? pink : light);
			}
		}
		p.box(-0.3F, -2.4F, -3.3F, 0.3F, 0.5F, 3.3F, dark);
		p.box(-4.15F, 0, -4.15F, 4.15F, 0.7F, 4.15F, dark);
	}

	private static void rhino(Bone bone, Pen p, float g) {
		if (bone != Bone.HEAD) {
			// Armour over the shoulders.
			p.move(0, 0, 0).size(g).box(-4.5F, -0.4F, -2.5F, 4.5F, 3.2F, 2.6F, 0x737E8E).box(-4.3F, 3, 1.6F, 4.3F, 7.6F, 2.5F, 0x626D7D);
			return;
		}
		p.push().move(0, -2.7F, -3.6F).size(g);
		p.box(-2.1F, -1.6F, -1, 2.1F, 1.8F, 0.5F, 0x8A95A5).move(0, 0, -0.6F);
		chain(p, 6, 1.7F, 2.9F, 0.7F, -1.75F, -0.17F, 0, i -> i < 1 ? 0xB8A070 : i < 4 ? SHADE : BONE);
		p.pop().push().move(0, -6, -3.8F).size(g);
		chain(p, 3, 1.2F, 1.8F, 0.8F, -1.9F, -0.2F, 0, i -> i == 0 ? 0xB8A070 : SHADE);
		p.pop();
		for (int i = -1; i <= 1; i += 2) p.push().move(i * 3.2F, -8, 1).size(g).turn(0, 0, i * 0.35F).box(-0.9F, -2.4F, -0.5F, 0.9F, 0.2F, 0.5F, 0x8A95A5).box(-0.5F, -2, -0.7F, 0.5F, -0.2F, -0.3F, 0xC89AA0).pop();
	}

	private static void owl(Pen p, float g, Mood m) {
		int down = 0x9A7448;
		for (int i = -1; i <= 1; i += 2) {
			p.push().move(i * 2.05F, -4, -4).size(g);
			p.box(-2, -1.5F, -0.35F, 2, 1.5F, 0.3F, down).box(-1.5F, -2, -0.35F, 1.5F, 2, 0.3F, down);
			if (m.blink) p.box(-1.5F, -0.3F, -0.6F, 1.5F, 0.3F, -0.2F, 0x5A4024);
			else {
				p.glow(true).box(-1.6F, -1.2F, -0.65F, 1.6F, 1.2F, -0.2F, 0xF5D547).box(-1.2F, -1.6F, -0.65F, 1.2F, 1.6F, -0.2F, 0xFFE45C).glow(false);
				p.box(-0.75F, -0.85F, -0.9F, 0.75F, 0.85F, -0.5F, BLACK).glow(true).box(-0.7F, -0.8F, -1, -0.15F, -0.25F, -0.8F, WHITE).glow(false);
			}
			p.pop().push().move(i * 3, -7.8F, -2.4F).size(g).turn(-0.25F, 0, i * 0.45F).box(-1, -2.4F, -0.5F, 1, 0.3F, 0.6F, down).box(-0.6F, -3.8F, -0.4F, 0.6F, -2.2F, 0.5F, 0x6E5030).pop();
		}
		p.move(0, -2.6F, -4).size(g).box(-0.7F, -0.6F, -1, 0.7F, 0.7F, 0.2F, 0xF09030).box(-0.4F, 0.4F, -1.1F, 0.4F, 1.3F, -0.2F, 0xD87820);
	}

	private static void axolotl(Bone bone, Pen p, float g, Mood m) {
		int skin = 0xFF9EC4, red = 0xE84880, light = 0xFF7FA8;
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) for (int j = 0; j < 3; j++) {
				float wave = Mth.sin(m.time * 0.09F + j * 0.9F + i) * 0.1F;
				p.push().move(i * 3.8F, -6.6F + j * 2, 1.2F).size(g).turn(0, i * 0.35F, i * (-0.62F + j * 0.5F + wave));
				p.box(0, -0.45F, -0.45F, i * 5.2F, 0.45F, 0.45F, skin);
				for (int k = 0; k < 4; k++) p.box(i * (1 + k * 1.15F), -1.7F + k * 0.18F, -0.25F, i * (1.75F + k * 1.15F), 1.7F - k * 0.18F, 0.25F, k % 2 == 0 ? red : light);
				p.pop();
			}
			return;
		}
		p.move(0, 10.8F, 1.7F).size(g).turn(0.95F, 0, 0);
		for (int i = 0; i < 6; i++) {
			float r = 1.3F - i * 0.16F;
			p.box(-r, 0, -r, r, 2.2F, r, skin).box(-0.2F, 0, r, 0.2F, 2.2F, r + 1.7F - i * 0.12F, light).box(-0.2F, 0, -r - 1.2F + i * 0.1F, 0.2F, 2.2F, -r, light).move(0, 2, 0).turn(0.07F, 0, sway(m, 0.1F, 0.13F));
		}
	}

	/** Overshoots a little, like everything that has waited for this. */
	static float grown(float ticks) {
		return ticks <= 0 ? 0 : Math.max(0.01F, Style.easeBack(ticks / 24));
	}
}
