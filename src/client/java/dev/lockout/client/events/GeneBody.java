package dev.lockout.client.events;

import dev.lockout.client.Style;
import dev.lockout.client.events.Pen.Curve;
import dev.lockout.client.events.Pen.Skin;
import dev.lockout.events.Gene;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** What grows on somebody with new genes. Small, but finely made. Pixels in the space of the part it hangs on: y down, minus z to the front, the right arm at minus x. */
final class GeneBody {
	enum Bone {
		HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG
	}

	/** @param air 1 while falling or flying  @param step how the legs swing  @param blink eyes shut */
	record Mood(float time, float air, float step, boolean blink) {
	}

	private static final int WHITE = 0xFFFFFF, IVORY = 0xFFF6E0, OLD = 0xB89C70, PINK = 0xF2A8B4;

	private GeneBody() {
	}

	static boolean grows(Gene gene, Bone bone) {
		return switch (gene) {
			case MUSCLES, HANDS, HEAD, LEGS, ARMS, EMBER, GLOW -> false;
			case FROG, ELEPHANT, BRAIN, RHINO, OWL, EYE, HORNS, ANTLERS, STORM -> bone == Bone.HEAD;
			case TURTLE, BIRD, SCORPION, DRAGON, TENTACLES, SPIDER -> bone == Bone.BODY;
			case GORILLA -> arm(bone);
			case MOLE -> bone == Bone.HEAD || arm(bone);
			case SHARK -> bone == Bone.BODY || arm(bone);
			case CRYSTAL -> bone == Bone.BODY || arm(bone);
			case PLANT -> bone == Bone.HEAD || bone == Bone.LEFT_ARM;
			case METAL -> bone == Bone.RIGHT_ARM;
			case BONES -> bone == Bone.BODY || arm(bone);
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
			case FROG -> frog(p, g, m);
			case TURTLE -> turtle(p, g);
			case SHARK -> shark(bone, p, g, side);
			case GORILLA -> gorilla(p, g, side);
			case MOLE -> mole(bone, p, g, side);
			case ELEPHANT -> elephant(p, g, m);
			case MOUSE -> mouse(bone, p, g, m);
			case GIRAFFE -> giraffe(bone, p, g, m);
			case BIRD -> bird(p, g, m);
			case YETI -> yeti(bone, p, g, side);
			case SCORPION -> scorpion(p, g, m);
			case BRAIN -> brain(p, g, m);
			case RHINO -> rhino(p, g);
			case OWL -> owl(p, g, m);
			case AXOLOTL -> axolotl(bone, p, g, m);
			case EYE -> eye(p, g, m);
			case HORNS -> horns(p, g);
			case CRYSTAL -> crystal(bone, p, g, m, side);
			case PLANT -> plant(bone, p, g, m);
			case DRAGON -> dragon(p, g, m);
			case TENTACLES -> tentacles(p, g, m);
			case METAL -> metal(p, g, m);
			case SPIDER -> spider(p, g, m);
			case ANTLERS -> antlers(p, g);
			case FOX -> fox(bone, p, g, m);
			case BONES -> bones(bone, p, g, side);
			case STORM -> storm(p, g, m);
			default -> {
			}
		}
	}

	private static float sway(Mood m, float fast, float far) {
		return Mth.sin(m.time * fast) * far;
	}

	/** From one colour to another along the way. */
	private static Pen.Shade fade(int from, int to) {
		return (u, v) -> Pen.mix(from, to, v);
	}

	/** A line that starts at nothing and bends as it goes. @param bend 0 is down, a quarter turn is backwards, half a turn is up  @param side how far to the left */
	private static Vector3f[] line(int steps, float length, Curve bend, Curve side) {
		Vector3f[] line = new Vector3f[steps + 1];
		line[0] = new Vector3f();
		for (int i = 0; i < steps; i++) {
			float t = (i + 0.5F) / steps, a = bend.at(t), b = side.at(t), l = length / steps;
			line[i + 1] = new Vector3f(line[i]).add(Mth.sin(b) * l, Mth.cos(a) * Mth.cos(b) * l, Mth.sin(a) * Mth.cos(b) * l);
		}
		return line;
	}

	/** How wide something is that is round at the top. */
	private static float round(float v) {
		float a = (v - 0.45F) / 0.55F;
		return Mth.sqrt(Math.max(0, 1 - a * a));
	}

	/** And how wide something like a leaf. */
	private static float leaf(float v) {
		return (float) (Math.pow(Math.max(0, 1 - v), 0.75) * Math.min(1, 0.62 + 1.6 * v) * 1.18);
	}

	/** An ear that stands up from where the pen is: thick in the middle, thin at the edge and hollow in front. @param cup how far the edges come forward */
	private static void ear(Pen p, float wide, float high, float thick, float cup, Curve form, int root, int tip, int inside) {
		Pen.Shade fur = fade(root, tip);
		for (int s = -1; s <= 1; s += 2) {
			int back = s;
			p.sheet(Skin.HAIR, 8, 10, (u, v) -> {
				float x = u * 2 - 1, w = form.at(v) * wide / 2, full = (1 - x * x) * Mth.sqrt(Math.max(0, 1 - v)) * thick / 2;
				return new Vector3f(x * w, -v * high, -cup * x * x * form.at(v) + back * full);
			}, fur);
		}
		p.sheet(Skin.SOFT, 8, 10, (u, v) -> {
			float x = u * 2 - 1, w = form.at(v) * wide / 2 * 0.74F, full = (1 - x * x * 0.5F) * Mth.sqrt(Math.max(0, 1 - v)) * thick / 2;
			return new Vector3f(x * w, -0.06F * high - v * high * 0.8F, -cup * x * x * 0.55F * form.at(v) - full - 0.07F);
		}, (u, v) -> Pen.mix(Pen.mix(inside, 0x7A3A44, 0.55F), inside, 0.25F + v * 1.1F));
	}

	private static void whiskers(Pen p, int color) {
		for (int i = -1; i <= 1; i += 2) for (int j = 0; j < 3; j++) {
			float x = i, up = (1 - j) * 0.16F;
			Vector3f[] line = new Vector3f[7];
			for (int k = 0; k < 7; k++) line[k] = new Vector3f(x * (1.5F + k * 0.55F), -2.2F + j * 0.45F - up * k * 0.55F + 0.018F * k * k, -4.25F + 0.03F * k * k);
			p.tube(Skin.SOFT, line, t -> 0.065F * (1 - 0.7F * t), 1, (u, v) -> color);
		}
	}

	private static void cheetah(Bone bone, Pen p, float g, Mood m) {
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) {
				float twitch = Mth.sin(m.time * 0.031F + i) > 0.96F ? 0.2F * Mth.sin(m.time * 1.3F) : 0;
				p.push().move(i * 2.75F, -7.8F, -0.4F).size(g).turn(0, -i * (0.4F + twitch), i * 0.3F);
				ear(p, 2.9F, 2.5F, 0.9F, 0.7F, GeneBody::round, 0xE9AE4C, 0x3A2412, 0xF8E2C4);
				p.pop();
			}
			return;
		}
		p.move(0, 10.9F, 1.7F).size(g);
		p.tube(Skin.CAT, line(20, 15.5F, t -> 0.75F + 0.35F * t + 1.5F * t * t * t + sway(m, 0.05F, 0.05F), t -> 0.3F * Mth.sin(m.time * 0.09F - t * 2.6F) * t), t -> 0.68F + 0.1F * Mth.sin(t * Mth.PI), 1, (u, v) -> WHITE);
	}

	private static void frog(Pen p, float g, Mood m) {
		int skin = 0x7CC850, dark = 0x3F7A2A;
		for (int i = -1; i <= 1; i += 2) {
			p.push().move(i * 2.5F, -8.5F, -2.2F).size(g).turn(0, -i * 0.38F, i * 0.1F);
			p.orb(Skin.SOFT, 0, 0, 0, 1.65F, 1.6F, 1.6F, 2, Mth.PI, (u, v) -> Pen.mix(skin, dark, v * 1.3F));
			if (m.blink) p.orb(Skin.SOFT, 0, -0.25F, -0.5F, 1.3F, 1.25F, 1.35F, 0, 1.6F, (u, v) -> Pen.mix(0x94D868, dark, v * 0.8F));
			else p.orb(Skin.FROG_EYE, 0, -0.25F, -0.5F, 1.3F, 1.25F, 1.35F, 0, 1.6F, (u, v) -> WHITE);
			p.pop();
		}
	}

	private static void turtle(Pen p, float g) {
		p.move(0, 5.8F, 1.9F).size(g);
		Vector3f[] rim = new Vector3f[29];
		for (int i = 0; i < rim.length; i++) {
			float a = Mth.TWO_PI * i / (rim.length - 1);
			rim[i] = new Vector3f(Mth.cos(a) * 4.15F, Mth.sin(a) * 5.35F, 0.45F);
		}
		p.tube(Skin.SOFT, rim, t -> 0.62F, 1, (u, v) -> Pen.mix(0x8E8A50, 0xD6CC8C, 0.5F + 0.5F * Mth.cos(v * Mth.TWO_PI * 14)));
		p.orb(Skin.SHELL, 0, 0, 0.35F, 4.2F, 5.4F, 2.5F, 1, Mth.HALF_PI, (u, v) -> WHITE);
	}

	/** A fin in the plane between top and back: thick at the root, thin at the edge, swept downwards. */
	private static void fin(Pen p, float base, float high, float sweep, float thick) {
		for (int s = -1; s <= 1; s += 2) {
			int side = s;
			p.sheet(Skin.SHARK, 10, 10, (u, v) -> {
				float chord = base * ((float) Math.pow(1 - v, 0.85) * 0.93F + 0.07F), hollow = 0.9F * Mth.sin(u * Mth.HALF_PI) * Mth.sin(v * Mth.PI) * (u * u);
				return new Vector3f(side * thick / 2 * Mth.sin(Mth.PI * Mth.sqrt(u)) * (1 - v * 0.75F), sweep * (float) Math.pow(v, 1.35) + u * chord - hollow, v * high);
			}, (u, v) -> WHITE);
		}
	}

	private static void shark(Bone bone, Pen p, float g, float side) {
		if (bone == Bone.BODY) {
			p.move(0, 1.7F, 1.8F).size(g);
			fin(p, 6.2F, 5.2F, 3.6F, 1.4F);
			return;
		}
		// Small ones on the forearms, pointing outwards.
		p.move(side * 2.7F, 4.6F, 0.4F).size(g).turn(0, side * Mth.HALF_PI, 0);
		fin(p, 3, 1.7F, 1.7F, 0.6F);
	}

	private static void gorilla(Pen p, float g, float side) {
		int from = side < 0 ? -3 : -1;
		p.fur(from, 1.6F, -2, from + 4, 8.4F, 2, 0.5F * g, 1, 0x1E1410, 0x5E463A);
	}

	private static void mole(Bone bone, Pen p, float g, float side) {
		if (bone == Bone.HEAD) {
			p.move(0, -2.7F, -4).size(g);
			p.orb(Skin.SOFT, 0, 0, 0.1F, 0.95F, 0.7F, 0.95F, 0, 1.75F, (u, v) -> Pen.mix(0xFFB4BC, 0xC06070, v));
			for (int i = -1; i <= 1; i += 2) p.orb(Skin.SOFT, i * 0.36F, 0.08F, -0.68F, 0.17F, 0.2F, 0.18F, 0, 1.5F, (u, v) -> 0x6A2A38);
			p.move(0, 2.7F, 4);
			whiskers(p, 0x4A3A3E);
			return;
		}
		p.move(side, 9.8F, 0).size(g);
		for (int i = 0; i < 4; i++) {
			float z = -1.5F + i;
			p.push().move(side * 0.9F, 0, z).turn((i - 1.5F) * 0.12F, 0, 0);
			Vector3f[] claw = new Vector3f[8];
			for (int k = 0; k < 8; k++) claw[k] = new Vector3f(side * (0.55F * Mth.sin(k * 0.42F) - 0.03F * k * k), k * 0.44F, 0);
			p.tube(Skin.HORN, claw, t -> 0.44F * (1 - 0.85F * t * t), 0.75F, fade(0xD8A898, IVORY)).pop();
		}
	}

	private static void elephant(Pen p, float g, Mood m) {
		int skin = 0xA4AEC0, dark = 0x6E788C;
		float flap = sway(m, 0.06F, 0.08F) + (Mth.sin(m.time * 0.021F) > 0.95F ? 0.25F * Mth.sin(m.time * 0.8F) : 0);
		for (int i = -1; i <= 1; i += 2) {
			int side = i;
			p.push().move(i * 3.9F, -4.6F, 0.4F).size(g).turn(0, -i * (0.45F + flap), 0);
			// Like a sail: broad at the top, running out into a tip at the bottom.
			for (int s = 0; s < 2; s++) {
				float back = s * 0.34F;
				p.sheet(s == 0 ? Skin.SOFT : Skin.WRINKLES, 12, 12, (u, v) -> {
					float edge = Mth.sin(Math.min(1, v * 1.06F + 0.12F) * Mth.PI), out = (float) Math.pow(Math.max(0, edge), 0.6) * (3.9F - 1.2F * v);
					return new Vector3f(side * u * out, -2.3F + v * 5.4F - 0.7F * u * (1 - v), 0.35F * Mth.sin(u * 5 + v * 3) * u + back * (1 - u * u));
				}, s == 0 ? (u, v) -> Pen.mix(0xC08C98, skin, u * 1.3F - 0.1F) : (u, v) -> Pen.mix(dark, skin, 0.3F + u * 0.7F));
			}
			p.pop().push().move(i * 1.65F, -1.5F, -3.8F).size(g);
			p.tube(Skin.HORN, line(9, 2.7F, t -> -0.75F - 1.25F * t, t -> side * 0.22F), t -> 0.36F * (1 - 0.8F * t * t), 1, fade(0xE8D8B4, WHITE)).pop();
		}
		p.move(0, -3.1F, -3.5F).size(g);
		p.tube(Skin.WRINKLES, line(22, 8.2F, t -> -1.05F + 1.05F * Math.min(1, t * 2.2F) - 1.5F * t * t * t + sway(m, 0.05F, 0.1F) * t, t -> sway(m, 0.037F, 0.3F) * t), t -> 1.16F - 0.52F * t, 0.92F, (u, v) -> Pen.mix(skin, dark, v * 0.5F));
	}

	private static void mouse(Bone bone, Pen p, float g, Mood m) {
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) {
				p.push().move(i * 3, -7.5F, 0.2F).size(g).turn(0, -i * 0.35F, i * (0.42F + sway(m, 0.07F, 0.04F)));
				ear(p, 4.2F, 4, 0.7F, 0.8F, GeneBody::round, 0x8E8078, 0xC8BCB2, PINK);
				p.pop();
			}
			whiskers(p, 0xE8E4E0);
			return;
		}
		p.move(0, 11.2F, 1.7F).size(g);
		p.tube(Skin.SOFT, line(24, 14, t -> 1.05F + 0.5F * Mth.sin(t * 5) + sway(m, 0.05F, 0.05F), t -> 0.5F * Mth.sin(m.time * 0.1F - t * 3.4F) * t), t -> 0.46F * (1 - 0.72F * t), 1, (u, v) -> Pen.mix(0xF4B4BC, 0xC87C88, 0.4F + 0.4F * Mth.sin(v * 110)));
	}

	/** How far the head goes up. */
	static final float NECK = 2.6F;

	private static void giraffe(Bone bone, Pen p, float g, Mood m) {
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) {
				int side = i;
				p.push().move(i * 1.6F, -7.8F, -0.8F).size(g).turn(0.16F, 0, i * 0.14F);
				p.tube(Skin.HAIR, line(8, 2.3F, t -> Mth.PI, t -> 0), t -> 0.42F - 0.1F * Mth.sin(t * Mth.PI), 1, fade(0xD8A050, 0xF0C880));
				p.orb(Skin.HAIR, 0, -2.5F, 0, 0.66F, 0.62F, 0.66F, 2, Mth.PI, (u, v) -> Pen.mix(0x6A4428, 0x2A180E, v)).pop();
				p.push().move(i * 3.7F, -6, 0.8F).size(g).turn(0, -i * 0.3F, side * (1.38F + sway(m, 0.08F, 0.09F)));
				ear(p, 1.8F, 3, 0.6F, 0.45F, GeneBody::leaf, 0xD8A050, 0xF4D498, 0xF8DCC8);
				p.pop();
			}
			return;
		}
		float up = NECK * Math.min(1, g);
		p.tube(Skin.PATCHES, new Vector3f[]{new Vector3f(0, 1, 0), new Vector3f(0, -up * 0.3F, 0), new Vector3f(0, -up * 0.7F, 0), new Vector3f(0, -up - 1, 0)}, t -> 2.55F - 0.3F * Mth.sin(t * Mth.PI), 0.88F, (u, v) -> WHITE);
	}

	/** One feather that hangs down from where the pen is. */
	private static void feather(Pen p, float wide, float high, float curl, int root, int tip) {
		p.sheet(Skin.FEATHER, 4, 7, (u, v) -> {
			float x = u * 2 - 1;
			return new Vector3f(x * wide / 2, v * high, curl * v * v + 0.12F * wide * x * x);
		}, fade(root, tip));
	}

	private static void bird(Pen p, float g, Mood m) {
		// Folded on the ground, beating in the air.
		float beat = m.air * Mth.sin(m.time * 1.05F), open = m.air, breath = sway(m, 0.06F, 0.03F);
		for (int i = -1; i <= 1; i += 2) {
			int side = i;
			p.push().move(i * 1.1F, 1.6F, 2).size(g * 1.35F).turn(0.12F, -i * (0.62F - 0.4F * open + breath), i * (0.1F - 0.55F * open - 0.5F * beat));
			Curve x = t -> 5.4F * t, y = t -> -1.7F * Mth.sin(t * 2.5F) + 1.1F * t * t;
			// Long ones first, shorter ones over them, down at the top.
			for (int row = 0; row < 3; row++) {
				int many = 8 - row;
				for (int f = 0; f < many; f++) {
					float t = (f + 0.4F) / many, fan = Mth.lerp(open, 0.12F + 0.32F * t, 0.25F + 1.05F * t), high = row == 0 ? 4.6F + 2.6F * t : row == 1 ? 2.9F + 1.1F * t : 1.6F + 0.4F * t;
					p.push().move(side * x.at(t), y.at(t), 0.1F + row * 0.17F + 0.03F * f).turn(0, 0, -side * fan);
					feather(p, row == 0 ? 1.5F : 1.35F, high, 0.35F, row == 0 ? 0x5C9CC8 : row == 1 ? 0x86C4E8 : 0xB4E0F6, row == 0 ? 0xDFF2FC : 0xF4FCFF);
					p.pop();
				}
			}
			Vector3f[] bone = new Vector3f[13];
			for (int k = 0; k < 13; k++) bone[k] = new Vector3f(side * x.at(k / 12F), y.at(k / 12F), 0.35F);
			p.tube(Skin.HAIR, bone, t -> 0.62F - 0.3F * t, 0.9F, fade(0xC8E8F8, 0xF4FCFF)).pop();
		}
	}

	private static void yeti(Bone bone, Pen p, float g, float side) {
		int root = 0x8EA8C0, tip = 0xFFFFFF;
		switch (bone) {
			case HEAD -> {
				for (int i = -1; i <= 1; i += 2) {
					int out = i;
					p.push().move(i * 2.9F, -7.2F, -1.4F).size(g);
					p.tube(Skin.HORN, line(12, 3.6F, t -> 2.7F + 0.5F * t, t -> out * (1.25F - 1.5F * t)), t -> 0.66F * (1 - 0.88F * t), 1, fade(0x7C8894, 0xF4F8FC)).pop();
				}
			}
			case BODY -> p.fur(-4, -0.2F, -2, 4, 2, 2, 0.6F * g, 1.2F, root, tip);
			case RIGHT_ARM, LEFT_ARM -> {
				int from = side < 0 ? -3 : -1;
				p.fur(from, -2, -2, from + 4, 1, 2, 0.52F * g, 1.1F, root, tip);
				p.fur(from, 5.2F, -2, from + 4, 8.4F, 2, 0.52F * g, 1, root, tip);
			}
			default -> p.fur(-2, 7, -2, 2, 10.4F, 2, 0.5F * g, 0.9F, root, tip);
		}
	}

	private static void scorpion(Pen p, float g, Mood m) {
		int shell = 0x8A4CC0, dark = 0x3A1860;
		p.move(0, 10.4F, 1.4F).size(g);
		Vector3f[] line = line(56, 16, t -> 1.35F + 2.95F * t * t * 0.55F + 1.25F * t + sway(m, 0.05F, 0.05F) * t, t -> sway(m, 0.035F, 0.16F) * t);
		for (int i = 0; i < 7; i++) {
			float big = 1.12F - i * 0.07F;
			p.tube(Skin.CHITIN, java.util.Arrays.copyOfRange(line, i * 8, i * 8 + 9), t -> big * (0.66F + 0.4F * (float) Math.pow(Mth.sin(Mth.PI * Math.min(1, t * 0.86F + 0.1F)), 0.7)), 0.92F, (u, v) -> Pen.mix(dark, shell, 0.15F + 1.5F * v));
		}
		Vector3f end = line[56], way = new Vector3f(end).sub(line[54]).normalize();
		float turn = (float) Math.atan2(way.z, way.y);
		p.move(end.x, end.y, end.z).turn(turn, 0, 0);
		p.tube(Skin.CHITIN, line(9, 2.1F, t -> 0, t -> 0), t -> 0.35F + 0.8F * Mth.sin(Mth.PI * (0.12F + 0.72F * t)), 1, (u, v) -> Pen.mix(0xA868DC, dark, v * 1.1F));
		p.move(0, 2, 0).tube(Skin.HORN, line(10, 2.6F, t -> 1.5F * t, t -> 0), t -> 0.42F * (1 - 0.9F * t), 1, fade(0x4A2470, 0x140820));
		Vector3f[] spike = line(10, 2.6F, t -> 1.5F * t, t -> 0);
		float drop = 0.12F + 0.16F * (m.time * 0.02F % 1);
		p.glow(true).orb(Skin.SOFT, spike[10].x, spike[10].y, spike[10].z, drop, drop * 1.3F, drop, 2, Mth.PI, (u, v) -> 0x9CFF6C).glow(false);
	}

	private static void brain(Pen p, float g, Mood m) {
		float beat = 1 + 0.02F * Mth.sin(m.time * 0.2F);
		p.move(0, -7.75F, 0.1F).size(g * beat);
		for (int i = -1; i <= 1; i += 2) p.orb(Skin.BRAIN, i * 1.42F, 0, 0, 1.8F, 2.1F, 3.4F, 2, 1.75F, (u, v) -> Pen.mix(0xFFD8E4, 0xC87890, v * v));
	}

	private static void rhino(Pen p, float g) {
		p.push().move(0, -2.9F, -3.6F).size(g);
		p.orb(Skin.WRINKLES, 0, 0, 0.3F, 1.45F, 1.25F, 1, 0, 1.7F, (u, v) -> Pen.mix(0xA8B0BC, 0x707A88, v));
		p.tube(Skin.HORN, line(16, 5, t -> -1.75F - 1.05F * t, t -> 0), t -> 1.02F * (float) Math.pow(1 - 0.97F * t, 0.8), 1, (u, v) -> Pen.mix(0x6E6050, 0xE8DCC4, v * 1.4F));
		p.pop().move(0, -5.2F, -3.8F).size(g);
		p.tube(Skin.HORN, line(8, 1.6F, t -> -1.8F - 0.7F * t, t -> 0), t -> 0.62F * (1 - 0.9F * t), 1, fade(0x6E6050, 0xD8CCB4));
	}

	private static void owl(Pen p, float g, Mood m) {
		for (int i = -1; i <= 1; i += 2) {
			int side = i;
			p.push().move(i * 2, -3.5F, -3.95F).size(g);
			if (m.blink) p.orb(Skin.HAIR, 0, 0, 0, 1.32F, 1.32F, 0.5F, 0, 1.57F, (u, v) -> 0xC8A070);
			else p.glow(true).orb(Skin.OWL_EYE, 0, 0, 0, 1.32F, 1.32F, 0.5F, 0, 1.57F, (u, v) -> WHITE).glow(false);
			p.pop();
			// Brows of feathers that end in a tuft.
			for (int f = 0; f < 5; f++) {
				p.push().move(i * (0.9F + f * 0.72F), -5 - f * 0.55F, -4.1F + f * 0.12F).size(g).turn(0.28F, -i * 0.12F * f, side * (Mth.PI - 1.15F + f * 0.17F));
				feather(p, 1.15F, 1.9F + f * 0.42F, 0.5F, f % 2 == 0 ? 0x5C4028 : 0x7A5838, f % 2 == 0 ? 0xC09870 : 0xE8D0A8);
				p.pop();
			}
		}
	}

	private static void axolotl(Bone bone, Pen p, float g, Mood m) {
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) for (int j = 0; j < 3; j++) {
				int side = i;
				float wave = Mth.sin(m.time * 0.08F + j * 0.9F + i) * 0.12F, up = 0.62F - j * 0.52F;
				float length = j == 1 ? 4.3F : 3.7F;
				Curve x = t -> side * length * t, y = t -> -length * t * up - 0.9F * t * t + wave * 3 * t * t, z = t -> 1.1F * t * t;
				p.push().move(i * 3.8F, -5.4F + j * 1.5F, 1).size(g);
				p.sheet(Skin.GILL, 10, 6, (u, v) -> new Vector3f(x.at(u), y.at(u) + (v - 0.5F) * 2.5F, z.at(u) + 0.7F * Mth.abs(v - 0.5F)), (u, v) -> WHITE);
				Vector3f[] stalk = new Vector3f[9];
				for (int k = 0; k < 9; k++) stalk[k] = new Vector3f(x.at(k / 8F), y.at(k / 8F), z.at(k / 8F));
				p.tube(Skin.SOFT, stalk, t -> 0.42F * (1 - 0.7F * t), 1, fade(0xF8B4CC, 0xE0588C)).pop();
			}
			return;
		}
		p.move(0, 10.8F, 1.6F).size(g);
		Vector3f[] line = line(16, 8, t -> 0.85F + 0.35F * t, t -> 0.32F * Mth.sin(m.time * 0.09F - t * 2.4F) * t);
		p.tube(Skin.SOFT, line, t -> 0.95F * (1 - 0.8F * t), 1, fade(0xF8B4CC, 0xF49CBC));
		p.sheet(Skin.GILL, 16, 4, (u, v) -> {
			Vector3f a = line[Math.clamp((int) (u * 16), 0, 15)], b = line[Math.clamp((int) (u * 16), 0, 15) + 1], c = new Vector3f(a).lerp(b, Math.clamp(u * 16 - Math.clamp((int) (u * 16), 0, 15), 0, 1));
			float high = 1.9F * Mth.sin(Mth.PI * (0.1F + 0.8F * u));
			return c.add(0, (v - 0.5F) * 2 * high * 0.75F, -(v - 0.5F) * 2 * high * 0.65F);
		}, (u, v) -> WHITE);
	}

	private static void eye(Pen p, float g, Mood m) {
		// It looks somewhere else every few seconds, and never where the others do.
		float beat = m.time * 0.035F, step = beat - Mth.floor(beat), to = Math.min(1, step * 9), now = Mth.floor(beat);
		float x = Mth.lerp(to, Mth.sin(now * 2.7F), Mth.sin(now * 2.7F + 2.7F)) * 0.34F, y = Mth.lerp(to, Mth.sin(now * 4.1F), Mth.sin(now * 4.1F + 4.1F)) * 0.16F;
		p.move(0, -6.35F, -3.72F).size(g);
		p.push().turn(y, x, 0).orb(Skin.EYE, 0, 0, 0, 1.12F, 1.12F, 1.02F, 0, 1.75F, (u, v) -> WHITE).pop();
		float open = m.time % 71 < 4 ? 0 : 1;
		for (int i = -1; i <= 1; i += 2) {
			int lid = i;
			p.sheet(Skin.SOFT, 14, 5, (u, v) -> {
				float a = (u * 2 - 1) * 1.45F, edge = Mth.cos(a / 1.45F * Mth.HALF_PI), b = Mth.lerp(v, 0.08F + 0.62F * open * edge, 1.35F) * lid;
				return new Vector3f(Mth.sin(a) * Mth.cos(b * 0.75F) * 1.42F, Mth.sin(b) * 1.3F, -Mth.cos(a) * Mth.cos(b) * 1.24F);
			}, (u, v) -> Pen.mix(0x5A2A68, 0xB080C0, v * 1.5F));
		}
	}

	private static void horns(Pen p, float g) {
		for (int i = -1; i <= 1; i += 2) {
			Vector3f[] spiral = new Vector3f[37];
			for (int k = 0; k < spiral.length; k++) {
				float t = k / 36F, a = -2.1F + 5.4F * t, r = 2.75F - 1.35F * t;
				spiral[k] = new Vector3f(i * (0.2F + 2.3F * t * t + 0.9F * Mth.sin(t * Mth.PI)), Mth.sin(a) * r, -Mth.cos(a) * -r);
			}
			Vector3f start = new Vector3f(spiral[0]);
			for (Vector3f v : spiral) v.sub(start);
			p.push().move(i * 3.1F, -7, -0.6F).size(g);
			p.tube(Skin.HORN, spiral, t -> 1.18F * (float) Math.pow(1 - 0.96F * t, 0.75), 0.9F, (u, v) -> Pen.mix(0x4A3830, 0xD8C4A0, v * 1.15F)).pop();
		}
	}

	private static void crystal(Bone bone, Pen p, float g, Mood m, float side) {
		int root = 0x3F8CD8, tip = Pen.mix(0x9CF4FF, WHITE, 0.3F + 0.3F * Mth.sin(m.time * 0.07F));
		// Sideways, tilted, long and thick, one after the other.
		float[][] all = bone == Bone.BODY ? new float[][]{{-1.9F, 2.2F, 2, 1.25F, -0.35F, 3, 0.62F}, {-0.6F, 3.4F, 2, 1.35F, 0, 3.6F, 0.75F}, {1.1F, 2.4F, 2, 1.1F, 0.3F, 2.5F, 0.58F}, {0.5F, 5, 2, 1.65F, 0.25F, 2.1F, 0.5F}}
				: new float[][]{{1.4F, -1.7F, 0.2F, 0, 0.42F, 3, 0.68F}, {0.2F, -1.8F, -0.9F, 0.4F, 0.1F, 2, 0.5F}, {0.6F, -1.8F, 1.1F, -0.4F, 0.2F, 2.4F, 0.55F}, {2.7F, 0.6F, 0.4F, -0.2F, 1.15F, 1.8F, 0.46F}, {2.7F, 6, -0.5F, 0.2F, 1, 1.9F, 0.48F}, {2.7F, 7.2F, 0.7F, -0.3F, 1.2F, 1.3F, 0.38F}};
		float out = bone == Bone.BODY ? 1 : side;
		p.glow(true);
		for (float[] c : all) p.push().move(c[0] * out, c[1], c[2]).size(g).turn(bone == Bone.BODY ? -c[3] : c[3], 0, c[4] * out).crystal(c[6], c[5], root, tip).pop();
		p.glow(false);
	}

	private static void leaf(Pen p, float wide, float high, float bend, int root, int tip) {
		p.sheet(Skin.LEAF, 4, 7, (u, v) -> {
			float x = u * 2 - 1;
			return new Vector3f(x * wide / 2, -v * high, -bend * v * v - 0.16F * wide * x * x);
		}, fade(root, tip));
	}

	private static void flower(Pen p, float r, int color) {
		p.sheet(Skin.FLOWER, 6, 6, (u, v) -> {
			float x = u * 2 - 1, y = v * 2 - 1;
			return new Vector3f(x * r, -0.28F * r * (x * x + y * y), y * r);
		}, (u, v) -> color);
		p.orb(Skin.HAIR, 0, 0, 0, 0.26F * r, 0.2F * r, 0.26F * r, 2, Mth.HALF_PI, (u, v) -> 0xF8C838);
	}

	private static void plant(Bone bone, Pen p, float g, Mood m) {
		int dark = 0x2F7A38, light = 0x9CDC68;
		if (bone == Bone.HEAD) {
			// A wreath around the hair.
			for (int i = 0; i < 18; i++) {
				float a = Mth.TWO_PI * i / 18, x = Mth.sin(a), z = Mth.cos(a), far = 4.35F / Math.max(Math.abs(x), Math.abs(z)) * 0.5F + 2.35F;
				p.push().move(x * far, -6.9F + 0.25F * Mth.sin(i * 2.3F), z * far).size(g).turn(0, a + Mth.PI, 0).turn(0.5F + 0.35F * Mth.sin(i * 1.7F) + sway(m, 0.05F, 0.04F), 0, 1 + 0.5F * Mth.sin(i * 2.9F));
				leaf(p, 1.35F, 2.3F, 0.5F, dark, i % 3 == 0 ? light : 0x68B850);
				p.pop();
			}
			float[][] flowers = {{-2.9F, -7.5F, -4, 1.3F, 0xFFB0D0}, {-4.3F, -7.2F, -2, 0.95F, 0xFFFFFF}, {4.2F, -7.3F, 1.6F, 1.15F, 0xFFD0E4}, {0.6F, -7.9F, 4.2F, 1, 0xFFFFFF}};
			for (float[] f : flowers) p.push().move(f[0], f[1], f[2]).size(g).turn(f[2] < -3 ? 0.85F : f[2] > 3 ? -0.8F : 0.1F, 0, f[0] < -4 ? -0.9F : f[0] > 4 ? 0.9F : -0.15F).also(q -> flower(q, f[3], (int) f[4])).pop();
			return;
		}
		// And a vine around one arm.
		Vector3f[] vine = new Vector3f[49];
		for (int k = 0; k < vine.length; k++) {
			float t = k / 48F, a = t * 13.5F, c = Mth.cos(a), s = Mth.sin(a), far = 2.6F / (float) Math.pow(Math.pow(Math.abs(c), 5) + Math.pow(Math.abs(s), 5), 0.2);
			vine[k] = new Vector3f(0.8F + c * far, 9 - 10.6F * t, s * far);
		}
		int shown = Math.max(3, (int) (vine.length * Math.min(1, g)));
		p.tube(Skin.WRINKLES, java.util.Arrays.copyOf(vine, shown), t -> 0.3F * (1 - 0.5F * t), 1, fade(0x4A7A34, 0x7CB850));
		for (int k = 4; k < shown; k += 5) {
			float a = k / 48F * 13.5F;
			p.push().move(vine[k].x, vine[k].y, vine[k].z).size(g).turn(0, -a + Mth.HALF_PI + Mth.PI, 0).turn(0.75F, 0, k % 2 == 0 ? 0.6F : -0.6F);
			leaf(p, 1.1F, 1.7F, 0.4F, dark, light);
			p.pop();
		}
	}

	/** A bent line through a few places. */
	private static Vector3f[] through(int steps, Vector3f... at) {
		Vector3f[] line = new Vector3f[steps + 1];
		for (int i = 0; i <= steps; i++) {
			float u = (float) i / steps * (at.length - 1);
			int k = Math.min(at.length - 2, (int) u);
			Vector3f a = at[Math.max(0, k - 1)], b = at[k], c = at[k + 1], d = at[Math.min(at.length - 1, k + 2)];
			line[i] = new Vector3f(Mth.catmullrom(u - k, a.x, b.x, c.x, d.x), Mth.catmullrom(u - k, a.y, b.y, c.y, d.y), Mth.catmullrom(u - k, a.z, b.z, c.z, d.z));
		}
		return line;
	}

	private static Vector3f v(float x, float y, float z) {
		return new Vector3f(x, y, z);
	}

	private static void dragon(Pen p, float g, Mood m) {
		// Folded on the ground, spread and beating in the air.
		float open = m.air, beat = m.air * Mth.sin(m.time * 0.62F), breath = sway(m, 0.055F, 0.035F);
		float[][] shut = {{6.4F, 1.6F}, {5.5F, 5.4F}, {3.9F, 7.6F}, {1.9F, 8.2F}}, wide = {{11.6F, -4.4F}, {11, 1.6F}, {8, 5.4F}, {4, 7}};
		int dark = 0x6A1420, red = 0xD04030;
		for (int i = -1; i <= 1; i += 2) {
			int side = i;
			p.push().move(i * 1.2F, 2.6F, 2).size(g * (1.12F + 0.28F * open)).turn(0, -i * (0.72F - 0.45F * open + breath), -i * 0.42F * beat);
			Vector3f root = v(0, 0, 0), elbow = v(i * Mth.lerp(open, 1.7F, 2.6F), Mth.lerp(open, -2.6F, -2.2F), 0.5F), wrist = v(i * Mth.lerp(open, 3.6F, 5.4F), Mth.lerp(open, -4.6F, -4.4F), 0.2F), anchor = v(i * 0.3F, 5, 0.1F);
			Vector3f[][] bones = new Vector3f[5][];
			for (int f = 0; f < 4; f++) {
				float x = Mth.lerp(open, shut[f][0], wide[f][0]), y = Mth.lerp(open, shut[f][1], wide[f][1]);
				Vector3f middle = new Vector3f(wrist).lerp(v(i * x, y, 0), 0.5F).add(i * 0.65F, -0.45F, -0.35F);
				bones[f] = through(10, wrist, middle, v(i * x, y, 0.5F));
				p.tube(Skin.HORN, bones[f], t -> 0.3F * (1 - 0.72F * t), 1, fade(0x7A2028, 0x3A1014));
			}
			bones[4] = through(10, new Vector3f(root).lerp(elbow, 0.35F), new Vector3f(anchor).mul(0.55F).add(i * 0.35F, 0, 0), anchor);
			for (int f = 0; f < 4; f++) {
				Vector3f[] a = bones[f], b = bones[f + 1];
				p.sheet(Skin.WING, 9, 10, (u, v) -> {
					float w = v * (1 - (0.2F - 0.06F * open) * Mth.sin(u * Mth.PI)) * 10;
					int k = Math.min(9, (int) w);
					Vector3f left = new Vector3f(a[k]).lerp(a[k + 1], w - k), right = new Vector3f(b[k]).lerp(b[k + 1], w - k);
					return left.lerp(right, u).add(0, 0, 0.75F * Mth.sin(u * Mth.PI) * Mth.sin(Math.min(1, v * 1.2F) * Mth.HALF_PI) * (1 + 0.6F * beat));
				}, (u, v) -> Pen.mix(Pen.mix(dark, red, 0.25F + 0.75F * v), 0xF08050, 0.45F * Mth.sin(u * Mth.PI) * v));
			}
			p.tube(Skin.SCALES, through(16, root, elbow, wrist), t -> 0.82F - 0.36F * t + 0.1F * Mth.sin(t * Mth.PI * 2), 1, fade(0x8E2028, 0xC03830));
			// The claw on top.
			p.push().move(wrist.x, wrist.y, wrist.z).tube(Skin.HORN, line(7, 1.7F, t -> 2.7F + 0.7F * t, t -> side * 0.5F), t -> 0.34F * (1 - 0.9F * t), 1, fade(0xE0D0B0, IVORY)).pop();
			p.pop();
		}
		// Spikes down the back.
		for (int i = 0; i < 5; i++) p.push().move(0, 1.4F + i * 2.1F, 1.9F).size(g).tube(Skin.HORN, line(6, 1.9F - 0.16F * i, t -> 1.35F - 0.9F * t, t -> 0), t -> 0.62F * (1 - 0.92F * t), 0.7F, fade(0x7A2028, IVORY)).pop();
	}

	private static void tentacles(Pen p, float g, Mood m) {
		float[][] from = {{-1.7F, 3}, {1.7F, 3}, {-1.5F, 7}, {1.5F, 7}};
		for (int i = 0; i < 4; i++) {
			int n = i, side = i % 2 == 0 ? -1 : 1;
			boolean up = i < 2;
			float beat = m.time * 0.055F + i * 1.7F;
			Vector3f[] arm = line(30, up ? 14.5F : 12.5F, t -> (up ? 1.95F : 1.1F) + (up ? 0.9F : -0.2F) * t + (0.35F + 0.8F * t) * Mth.sin(beat - t * 3.6F) + (up ? -2.3F : 1.9F) * t * t * t, t -> side * (0.75F + 0.35F * Mth.sin(beat * 0.8F - t * 2.6F + n) - 0.5F * t));
			p.push().move(from[i][0], from[i][1], 1.6F).size(g);
			p.tube(Skin.SUCKERS, arm, t -> 1.12F * (float) Math.pow(1 - 0.93F * t, 0.8), 0.95F, (u, v) -> Pen.mix(0x5A3CB4, 0xC890F0, v * 0.9F)).pop();
		}
	}

	/** The upper and the lower arm. The hand is added by {@link GeneView}. */
	private static void metal(Pen p, float g, Mood m) {
		int steel = 0xC8D4E0, dark = 0x3C4654, light = Pen.mix(0x38C8F0, 0xC8FAFF, 0.4F + 0.4F * Mth.sin(m.time * 0.12F));
		p.move(-1, 0, 0).size(Math.min(1.05F, g));
		p.orb(Skin.METAL, 0, 0.1F, 0, 2.75F, 2.7F, 2.7F, 2, 1.95F, (u, v) -> v > 0.84F ? 0xD84038 : steel);
		p.tube(Skin.METAL, line(8, 5, t -> 0, t -> 0), t -> 1.25F, 1, (u, v) -> dark);
		for (int i = 0; i < 6; i++) {
			float a = Mth.TWO_PI * i / 6 + 0.3F, x = Mth.cos(a) * 1.55F, z = Mth.sin(a) * 1.55F;
			p.tube(Skin.METAL, new Vector3f[]{v(x, 0.5F, z), v(x * 1.06F, 2, z * 1.06F), v(x, 4.6F, z)}, t -> t < 0.5F ? 0.5F : 0.34F, 1, (u, v) -> v < 0.5F ? steel : 0xF0F4F8);
		}
		p.push().move(0, 4.4F, 0);
		p.orb(Skin.METAL, 0, 0, 0, 1.75F, 1.35F, 1.75F, 2, Mth.PI, (u, v) -> dark);
		for (int i = -1; i <= 1; i += 2) p.orb(Skin.METAL, i * 1.35F, 0, 0, 0.75F, 1.05F, 1.05F, 0, Mth.PI, (u, v) -> steel);
		p.pop();
		Curve shell = t -> 1.55F + 0.85F * Mth.sin(Math.min(1, t * 1.9F) * Mth.HALF_PI) - 0.85F * t * t;
		p.push().move(0, 4.9F, 0).tube(Skin.METAL, line(14, 4.1F, t -> 0, t -> 0), shell, 0.98F, (u, v) -> v < 0.13F ? 0xD84038 : steel).pop();
		p.glow(true);
		for (float y : new float[]{5.7F, 8.5F}) {
			float r = shell.at((y - 4.9F) / 4.1F) + 0.02F;
			Vector3f[] ring = new Vector3f[25];
			for (int k = 0; k < 25; k++) ring[k] = v(Mth.cos(k * Mth.TWO_PI / 24) * r, y, Mth.sin(k * Mth.TWO_PI / 24) * r * 0.98F);
			p.tube(Skin.SOFT, ring, t -> 0.13F, 1, (u, v) -> light);
		}
		for (int i = 0; i < 4; i++) {
			float a = Mth.HALF_PI * i + 0.78F;
			Vector3f[] stripe = new Vector3f[9];
			for (int k = 0; k < 9; k++) {
				float y = 5.7F + 2.8F * k / 8, r = shell.at((y - 4.9F) / 4.1F) + 0.02F;
				stripe[k] = v(Mth.cos(a) * r, y, Mth.sin(a) * r);
			}
			p.tube(Skin.SOFT, stripe, t -> 0.1F, 1, (u, v) -> light);
		}
		p.orb(Skin.SOFT, -2.55F, 0.2F, 0, 0.35F, 0.75F, 0.75F, 0, Mth.PI, (u, v) -> light).glow(false);
	}

	private static void spider(Pen p, float g, Mood m) {
		int black = 0x2A2028, red = 0xB02838;
		for (int i = 0; i < 4; i++) {
			int side = i % 2 == 0 ? -1 : 1;
			boolean up = i < 2;
			float step = Mth.sin(m.time * (0.07F + 0.35F * Math.min(1, m.step)) + i * 1.9F) * (0.25F + 0.9F * Math.min(1, m.step)), lift = up ? -5.6F : -2.4F;
			Vector3f hip = v(0, 0, 0), knee = v(side * (up ? 5.4F : 6.6F), lift + 0.5F * step, 3.4F), foot = v(side * (up ? 11 : 12), lift + 5.4F - 0.4F * step, 3 - step), end = v(side * (up ? 11.6F : 12.6F), up ? 6.6F : 11, 1.2F - 1.6F * step);
			p.push().move(side * 1.2F, up ? 3.2F : 6.4F, 1.6F).size(g);
			Curve fat = t -> 0.42F + 0.42F * Mth.sin(Mth.PI * (float) Math.pow(t, 0.7));
			p.tube(Skin.CHITIN, through(10, hip, new Vector3f(hip).lerp(knee, 0.5F).add(0, -0.7F, 0.3F), knee), t -> fat.at(t) * 1.15F, 1, fade(black, red));
			p.tube(Skin.CHITIN, through(9, knee, new Vector3f(knee).lerp(foot, 0.5F).add(side * 0.7F, -0.4F, 0), foot), t -> fat.at(t) * 0.85F, 1, fade(black, 0x702030));
			p.tube(Skin.HORN, through(9, foot, new Vector3f(foot).lerp(end, 0.5F).add(side * 0.35F, 0, 0), end), t -> 0.42F * (1 - 0.9F * t), 1, fade(0x503040, 0x181018));
			p.orb(Skin.CHITIN, knee.x, knee.y, knee.z, 0.66F, 0.66F, 0.66F, 2, Mth.PI, (u, v) -> red).orb(Skin.CHITIN, foot.x, foot.y, foot.z, 0.5F, 0.5F, 0.5F, 2, Mth.PI, (u, v) -> red);
			// Bristles.
			for (int k = 1; k < 7; k++) {
				Vector3f at = new Vector3f(knee).lerp(foot, k / 7F).add(side * 0.55F * Mth.sin(k * Mth.PI / 7), -0.32F * Mth.sin(k * Mth.PI / 7), 0);
				p.tube(Skin.SOFT, new Vector3f[]{at, new Vector3f(at).add(side * 0.55F, -0.75F, k % 2 == 0 ? 0.5F : -0.5F)}, t -> 0.07F * (1 - 0.8F * t), 1, (u, v) -> 0x4A3038);
			}
			p.pop();
		}
		p.orb(Skin.CHITIN, 0, 4.8F, 1.7F, 2.1F * Math.min(1, g), 3.2F * Math.min(1, g), 1.1F * Math.min(1, g), 1, Mth.HALF_PI, (u, v) -> Pen.mix(red, black, v * 1.4F));
	}

	private static void antlers(Pen p, float g) {
		Pen.Shade tip = fade(0x9A7048, 0xF4E8CC);
		for (int i = -1; i <= 1; i += 2) {
			p.push().move(i * 2.2F, -7.7F, -0.6F).size(g);
			Vector3f[] beam = through(24, v(0, 0, 0), v(i * 1.7F, -2.6F, 1.2F), v(i * 4.6F, -5, 1.7F), v(i * 5.9F, -8.2F, 0.4F), v(i * 5, -11, -1.2F));
			p.tube(Skin.HORN, beam, t -> 0.78F * (float) Math.pow(1 - 0.92F * t, 0.7), 1, (u, v) -> Pen.mix(0x5A3C26, 0xE8D4B0, v * v));
			// The rough ring at the bottom.
			p.orb(Skin.BONE, 0, -0.1F, 0, 1.1F, 0.5F, 1.1F, 2, Mth.PI, (u, v) -> 0x8A6444);
			int[] from = {3, 9, 14, 18};
			float[][] to = {{0.5F, -1.9F, -3.4F}, {0.2F, -3.3F, -2.3F}, {2.3F, -2.7F, 0.6F}, {1.9F, -2, 0.9F}};
			for (int k = 0; k < 4; k++) {
				Vector3f a = beam[from[k]], b = new Vector3f(a).add(i * to[k][0], to[k][1], to[k][2]), c = new Vector3f(a).lerp(b, 0.5F).add(i * 0.35F, 0.55F, -0.15F);
				float r = 0.5F - 0.05F * k;
				p.tube(Skin.HORN, through(9, a, c, b), t -> r * (float) Math.pow(1 - 0.94F * t, 0.75), 1, tip);
			}
			p.pop();
		}
	}

	private static void fox(Bone bone, Pen p, float g, Mood m) {
		if (bone == Bone.HEAD) {
			for (int i = -1; i <= 1; i += 2) {
				float twitch = Mth.sin(m.time * 0.027F + i * 2) > 0.95F ? 0.22F * Mth.sin(m.time * 1.4F) : 0;
				p.push().move(i * 2.6F, -7.8F, -0.5F).size(g).turn(0, -i * (0.35F + twitch), i * 0.2F);
				ear(p, 3.3F, 4.2F, 0.9F, 0.8F, GeneBody::leaf, 0xE8772C, 0x2A1810, 0xFFF0DC);
				p.pop();
			}
			return;
		}
		p.move(0, 10.8F, 1.6F).size(g);
		Vector3f[] line = line(26, 14.5F, t -> 1.05F + 0.25F * t + 1.1F * t * t + sway(m, 0.05F, 0.06F), t -> 0.42F * Mth.sin(m.time * 0.08F - t * 2.2F) * (0.3F + t));
		Curve fat = t -> 0.5F + 1.75F * (float) Math.pow(Mth.sin(Mth.PI * (float) Math.pow(Math.min(1, t * 0.98F), 1.25)), 0.8);
		Pen.Shade fur = (u, v) -> v < 0.7F ? Pen.mix(0xC85A1C, 0xF59440, v * 1.4F) : Pen.mix(0xF59440, 0xFFFAF0, (v - 0.7F) * 12);
		p.tube(Skin.HAIR, line, t -> fat.at(t) * 0.82F, 1, fur);
		// Hair over hair, always pointing to the tip.
		for (int k = 1; k < 25; k++) {
			float t = k / 26F, r = fat.at(t) * 0.8F;
			Vector3f way = new Vector3f(line[k + 1]).sub(line[k - 1]).normalize(), across = new Vector3f(1, 0, 0).sub(new Vector3f(way).mul(way.x)).normalize(), up = new Vector3f(way).cross(across);
			for (int j = 0; j < 9; j++) {
				float a = Mth.TWO_PI * (j + 0.5F * (k % 2)) / 9 + 0.35F * Mth.sin(k * 4.1F + j * 2.3F), c = Mth.cos(a), s = Mth.sin(a), long_ = 1.9F + 0.5F * Mth.sin(k * 2.7F + j * 5.1F);
				Vector3f out = new Vector3f(across).mul(c).add(new Vector3f(up).mul(s)), flat = new Vector3f(across).mul(-s).add(new Vector3f(up).mul(c)), foot = new Vector3f(out).mul(r * 0.9F).add(line[k]);
				int tone = fur.at(0, t + 0.03F * Mth.sin(j * 3 + k));
				p.sheet(Skin.HAIR, 2, 3, (u, v) -> {
					float x = (u * 2 - 1) * 0.62F * (1 - v * v * 0.95F);
					return new Vector3f(flat).mul(x).add(new Vector3f(way).mul(v * long_)).add(new Vector3f(out).mul(0.55F * Mth.sin(v * 2.4F) - 0.15F * Math.abs(u * 2 - 1))).add(foot);
				}, (u, v) -> Pen.mix(tone, WHITE, 0.16F * v));
			}
		}
	}

	private static void bones(Bone bone, Pen p, float g, float side) {
		if (bone != Bone.BODY) {
			// A plate on the shoulder with three spikes.
			p.move(side * 1.1F, -1.3F, 0).size(g);
			p.push().turn(0, 0, side * 0.35F).orb(Skin.BONE, 0, 0.5F, 0, 2.75F, 2.2F, 2.75F, 2, 1.35F, (u, v) -> Pen.mix(WHITE, 0xC8B48C, v * v * v));
			for (int i = -1; i <= 1; i++) p.tube(Skin.HORN, new Vector3f[]{v(side * 0.5F, -1.2F, i * 1.35F), v(side * 0.9F, -2.6F, i * 1.7F), v(side * 1.6F, i == 0 ? -4 : -3.4F, i * 1.95F)}, t -> 0.55F * (1 - 0.92F * t), 1, fade(0xC8B48C, WHITE));
			p.pop();
			return;
		}
		p.move(0, 0.2F, 0);
		float big = Math.min(1.06F, 0.8F + 0.2F * g);
		p.size(big);
		// Breastbone, spine and six pairs of ribs that run around to them.
		p.tube(Skin.BONE, through(14, v(0, 0.9F, -2.75F), v(0, 3.6F, -3.05F), v(0, 6.6F, -2.8F)), t -> 0.75F - 0.3F * t, 0.55F, (u, v) -> WHITE);
		for (int i = -1; i <= 1; i += 2) {
			for (int r = 0; r < 6; r++) {
				float y = 1.1F + r * 1.42F, reach = r < 4 ? 0.35F : r == 4 ? 1.9F : 3, wide = 4.75F - (r == 0 ? 0.35F : 0) - Math.max(0, r - 3) * 0.12F, drop = 0.9F + 0.18F * r;
				Vector3f[] rib = through(26, v(i * 0.4F, y - 0.5F, 2.7F), v(i * 2.8F, y - 0.35F, 2.95F), v(i * wide, y + drop * 0.35F, 1.3F), v(i * wide, y + drop * 0.8F, -1.2F), v(i * Math.max(reach, 3), y + drop, -2.75F), v(i * reach, y + drop * (r < 4 ? 0.62F : 1), -3));
				float thick = 0.56F - 0.03F * r;
				p.tube(Skin.BONE, rib, t -> thick * (0.82F + 0.25F * Mth.sin(t * Mth.PI)), 0.8F, (u, v) -> Pen.mix(0xD8C49C, WHITE, 0.3F + 1.2F * Mth.sin(v * Mth.PI)));
			}
			// Collarbones.
			p.tube(Skin.BONE, through(10, v(i * 0.5F, 0.9F, -2.8F), v(i * 2.2F, 0.35F, -2.75F), v(i * 4, 0, -1.7F)), t -> 0.46F + 0.12F * t, 1, (u, v) -> WHITE);
		}
		for (int i = 0; i < 9; i++) {
			float y = 0.3F + i * 1.22F;
			p.orb(Skin.BONE, 0, y, 2.6F, 0.95F, 0.56F, 0.75F, 1, 2, (u, v) -> Pen.mix(WHITE, 0xC8B48C, v * v));
			p.tube(Skin.BONE, new Vector3f[]{v(0, y, 3), v(0, y + 0.35F, 3.7F), v(0, y + 0.85F, 4.2F)}, t -> 0.38F * (1 - 0.75F * t), 1, fade(0xE8D8B4, WHITE));
		}
	}

	private static void storm(Pen p, float g, Mood m) {
		int deep = 0x2A6CE0, light = 0x8CE4FF;
		p.glow(true);
		for (int i = 0; i < 46; i++) {
			// Evenly spread over the top of the head, like the seeds of a sunflower.
			float r = Mth.sqrt((i + 0.5F) / 46), a = i * 2.39996F, x = Math.clamp(Mth.cos(a) * r * 1.2F, -1, 1), z = Math.clamp(Mth.sin(a) * r * 1.2F, -1, 1), high = 4.6F - 1.7F * r + 0.8F * Mth.sin(i * 4.7F), shake = 0.12F * Mth.sin(m.time * 0.9F + i * 2.1F);
			Vector3f way = v(x * 0.75F, -1, z * 0.75F + 0.12F).normalize(high), knick = v(z, 0, -x).mul(0.5F * Mth.sin(i * 3.3F) + shake);
			p.push().move(x * 3.8F, -7.7F + 0.5F * r * r, z * 3.8F).size(g);
			p.tube(Skin.HAIR, new Vector3f[]{v(0, 0.4F, 0), new Vector3f(way).mul(0.33F).add(knick), new Vector3f(way).mul(0.6F).sub(new Vector3f(knick).mul(0.8F)), new Vector3f(way).add(new Vector3f(knick).mul(0.5F))}, t -> 0.85F * (float) Math.pow(1 - 0.95F * t, 0.85), 0.8F, (u, v) -> v < 0.55F ? Pen.mix(deep, light, v * 1.8F) : Pen.mix(light, WHITE, (v - 0.55F) * 2.2F)).pop();
		}
		// Sparks that jump from one tip to another, somewhere else every few moments.
		int beat = Mth.floor(m.time / 3);
		if (g > 0.9F) for (int i = 0; i < 3; i++) {
			int seed = beat * 7 + i * 31;
			if (Mth.sin(seed * 1.7F) < -0.1F) continue;
			float a = seed * 2.4F, b = a + 1.2F + 0.8F * Mth.sin(seed);
			Vector3f from = v(Mth.cos(a) * 4.6F, -10.5F + Mth.sin(seed * 3.1F), Mth.sin(a) * 4.6F), to = v(Mth.cos(b) * 5.2F, -9 + 2.5F * Mth.sin(seed * 5.3F), Mth.sin(b) * 5.2F);
			Vector3f[] arc = new Vector3f[8];
			for (int k = 0; k < 8; k++) {
				float in = k == 0 || k == 7 ? 0 : 0.6F;
				arc[k] = new Vector3f(from).lerp(to, k / 7F).add(in * Mth.sin(seed * 9 + k * 5.1F), in * Mth.sin(seed * 4 + k * 7.7F) - 1.1F * Mth.sin(k / 7F * Mth.PI), in * Mth.sin(seed * 6 + k * 3.9F));
			}
			p.tube(Skin.SOFT, arc, t -> 0.13F, 1, (u, v) -> 0xE8FBFF);
		}
		p.glow(false);
	}

	/** Overshoots a little, like everything that has waited for this. */
	static float grown(float ticks) {
		return ticks <= 0 ? 0 : Math.max(0.01F, Style.easeBack(ticks / 24));
	}
}
