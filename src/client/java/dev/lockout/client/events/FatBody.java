package dev.lockout.client.events;

import dev.lockout.client.mixin.ModelPartAccessor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Knows where on a model the fat goes. Finds out by itself what is belly, head and limb, so it works for every creature
 * there is. All lengths are in pixels of the model, and y points down.
 */
final class FatBody {
	enum Kind { UPRIGHT, LYING, HEAD, LIMB, WING }

	/** What moves and wobbles in this frame. The same numbers for every layer, otherwise clothes would not fit the body. */
	record Mood(float amount, float bounce, float sway, float breath) {
	}

	/** Everything below the root that carries fat of its own. Small things on it, like a nose, a hat or a sleeve, just go along. */
	static final class Bone {
		final ModelPart part;
		final String name;
		final Kind kind;
		/** The body it hangs on, null for the body itself. */
		Bone torso;
		/** Middle and half the size of the main box. */
		final Vector3f mid, half;
		/** Turns the directions of this part into those of the whole model, in rest. */
		final Matrix4f rest, parentRest;
		/** Axes of the part: along (down, or from end to end), across, and to the front. Signs say which way. */
		int along, across, front;
		float alongSign = 1, frontSign = 1;
		/** For lying bodies the way down; for them along runs from head to tail. */
		int down;
		float downSign = 1;

		Bone(ModelPart part, String name, Kind kind, Vector3f mid, Vector3f half, Matrix4f rest, Matrix4f parentRest) {
			this.part = part;
			this.name = name;
			this.kind = kind;
			this.mid = mid;
			this.half = half;
			this.rest = rest;
			this.parentRest = parentRest;
		}
	}

	private static final Map<ModelPart, FatBody> KNOWN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	final ModelPart root;
	final Map<ModelPart, Bone> owner = new IdentityHashMap<>();
	final List<Bone> bones = new ArrayList<>();
	/** What has been worked out for the faces of this model already. */
	final Map<Object, Object> meshes = new java.util.HashMap<>();
	/** True if it stands on the ground, then nothing may hang below. */
	final boolean grounded;

	static FatBody of(ModelPart root) {
		return KNOWN.computeIfAbsent(root, FatBody::new);
	}

	/** One arm alone, as it is seen in one's own hand. */
	static FatBody limb(ModelPart arm) {
		FatBody body = KNOWN.get(arm);
		if (body == null) KNOWN.put(arm, body = new FatBody(arm, "arm"));
		return body;
	}

	private FatBody(ModelPart root) {
		this(root, "root");
	}

	private FatBody(ModelPart root, String name) {
		this.root = root;
		Matrix4f start = new Matrix4f();
		collect(root, name, null, start, name.equals("arm") ? start : null);
		Bone main = null;
		boolean stands = false;
		for (Bone b : bones) {
			if ((b.kind == Kind.UPRIGHT || b.kind == Kind.LYING) && (main == null || volume(b) > volume(main))) main = b;
			if (b.name.contains("leg")) stands = true;
		}
		if (main != null) {
			Vector3f low = main.rest.transformPosition(new Vector3f(main.mid));
			float reach = extent(main, 1);
			stands |= Math.abs(low.y + reach - 24) < 1;
			for (Bone b : bones) if (b != main && b.torso == null) b.torso = main;
		}
		grounded = stands;
	}

	/** Half of its height, in rest. */
	private static float extent(Bone b, int axis) {
		Vector3f v = new Vector3f();
		float sum = 0;
		for (int i = 0; i < 3; i++) {
			v.set(0, 0, 0).setComponent(i, b.half.get(i));
			sum += Math.abs(b.rest.transformDirection(v).get(axis));
		}
		return sum;
	}

	private static float volume(Bone b) {
		return Math.max(0.1F, b.half.x) * Math.max(0.1F, b.half.y) * Math.max(0.1F, b.half.z);
	}

	private static Matrix4f place(Matrix4f before, PartPose p) {
		return new Matrix4f(before).translate(p.x(), p.y(), p.z()).rotateZYX(p.zRot(), p.yRot(), p.xRot()).scale(p.xScale(), p.yScale(), p.zScale());
	}

	private static boolean has(String name, String... words) {
		for (String w : words) if (name.contains(w)) return true;
		return false;
	}

	private void collect(ModelPart part, String name, Bone above, Matrix4f before, Matrix4f fixed) {
		Matrix4f rest = fixed != null ? fixed : place(before, part.getInitialPose());
		Bone mine = bone(part, name, above, rest, before);
		if (mine != null) {
			mine.torso = above == null ? null : above.kind == Kind.UPRIGHT || above.kind == Kind.LYING ? above : above.torso;
			bones.add(mine);
			above = mine;
		}
		if (above != null) owner.put(part, above);
		Matrix4f down = rest;
		Bone carrier = above;
		((ModelPartAccessor) (Object) part).lockout$children().forEach((n, child) -> collect(child, n, carrier, down, null));
	}

	private static Bone bone(ModelPart part, String name, Bone above, Matrix4f rest, Matrix4f before) {
		List<ModelPart.Cube> cubes = ((ModelPartAccessor) (Object) part).lockout$cubes();
		boolean body = has(name, "body", "cube", "segment", "shell") && !has(name, "stick", "inside");
		// Armour without a chestplate still sits on somebody who has a chest.
		if (cubes.isEmpty() && name.equals("body") && above == null && part.getInitialPose().y() == 0 && part.getInitialPose().xRot() == 0) {
			return aim(new Bone(part, name, Kind.UPRIGHT, new Vector3f(0, 6, 0), new Vector3f(4, 6, 2), rest, before));
		}
		if (cubes.isEmpty()) return null;
		boolean head = name.startsWith("head") || name.endsWith("_head"), wing = has(name, "wing"), limb = has(name, "leg", "arm", "tentacle", "tail", "neck", "rod", "part");
		if (above != null && above.kind == Kind.LIMB && !has(name, "leg", "tail", "neck")) return null;
		if (above != null && above.kind == Kind.HEAD && !head) return null;
		if (name.equals("head_parts")) {
			// The neck of a horse. What is on top of it is a head of its own.
			head = false;
			limb = true;
		}
		ModelPart.Cube big = null;
		Vector3f low = new Vector3f(Float.MAX_VALUE), high = new Vector3f(-Float.MAX_VALUE);
		float most = -1;
		for (ModelPart.Cube c : cubes) {
			float v = Math.max(0.1F, c.maxX - c.minX) * Math.max(0.1F, c.maxY - c.minY) * Math.max(0.1F, c.maxZ - c.minZ);
			low.min(new Vector3f(c.minX, c.minY, c.minZ));
			high.max(new Vector3f(c.maxX, c.maxY, c.maxZ));
			if (v <= most) continue;
			most = v;
			big = c;
		}
		// Crossed arms are one lump out of three boxes. Everywhere else the biggest box counts, the rest are horns and the like.
		if (!name.equals("arms")) {
			low.set(big.minX, big.minY, big.minZ);
			high.set(big.maxX, big.maxY, big.maxZ);
		}
		// A creature made out of slices is one big lump.
		if (name.matches("(cube|segment)_?\\d+") && high.x - low.x > 4 * (high.y - low.y)) {
			low.y = 16;
			high.y = 24;
		}
		Vector3f half = new Vector3f(high).sub(low).mul(0.5F), mid = new Vector3f(high).add(low).mul(0.5F);
		if (Math.min(half.x, Math.min(half.y, half.z)) < 0.3F) return null;
		if (!body && !head && !wing && !limb) {
			if (above != null && half.x * half.y * half.z < volume(above) * 0.34F) return null;
			if (above == null && half.x * half.y * half.z < 6) return null;
			body = true;
		}
		Kind kind = body ? null : head ? Kind.HEAD : wing ? Kind.WING : Kind.LIMB;
		return aim(new Bone(part, name, kind == null ? standing(half, rest) : kind, mid, half, rest, before));
	}

	/** Which axis of the part points most into this direction of the model. */
	private static int axis(Matrix4f rest, float x, float y, float z, float[] sign) {
		Vector3f v = new Matrix3f(rest).invert().transform(new Vector3f(x, y, z));
		int best = 0;
		for (int i = 1; i < 3; i++) if (Math.abs(v.get(i)) > Math.abs(v.get(best)) + 1e-4F) best = i;
		sign[0] = Math.signum(v.get(best));
		return best;
	}

	private static Kind standing(Vector3f half, Matrix4f rest) {
		float[] sign = new float[1];
		int down = axis(rest, 0, 1, 0, sign);
		float longest = Math.max(half.x, Math.max(half.y, half.z));
		return half.get(down) * 1.15F >= longest ? Kind.UPRIGHT : Kind.LYING;
	}

	private static Bone aim(Bone b) {
		float[] sign = new float[1];
		int down = axis(b.rest, 0, 1, 0, sign);
		float downSign = sign[0];
		int front = axis(b.rest, 0, 0, -1, sign);
		float frontSign = sign[0];
		if (front == down) front = (down + 1) % 3;
		b.down = down;
		b.downSign = downSign;
		switch (b.kind) {
			case UPRIGHT, HEAD -> {
				b.along = down;
				b.alongSign = downSign;
				b.front = front;
				b.frontSign = frontSign;
				b.across = 3 - down - front;
			}
			case LYING -> {
				int across = 3 - down - front;
				// Wider than long: a crab, or a phantom.
				b.along = front;
				b.alongSign = -frontSign;
				b.front = down;
				b.frontSign = downSign;
				b.across = across;
			}
			default -> {
				int along = 0;
				for (int i = 1; i < 3; i++) if (b.half.get(i) > b.half.get(along)) along = i;
				b.along = along;
				b.alongSign = b.mid.get(along) < 0 ? -1 : 1;
				b.front = (along + 1) % 3;
				b.across = (along + 2) % 3;
			}
		}
		return b;
	}

	// ------------------------------------------------------------------ the fat itself

	private static final float[] TORSO = {0.30F, 0.56F, 0.82F, 0.86F, 1.12F, 1.36F, 1.44F, 1.24F, 0.70F};
	private static final float[] TRUNK = {0.50F, 0.80F, 0.98F, 1.16F, 1.28F, 1.26F, 1.18F, 1.08F, 0.58F};
	private static final float[] SKULL = {0.08F, 0.18F, 0.30F, 0.45F, 0.62F, 0.76F, 0.80F, 0.76F, 0.46F};
	private static final float[] LIMB = {0.50F, 1.04F, 1.18F, 1.00F, 0.72F, 0.98F, 0.92F, 0.52F, 0.46F};

	private static float curve(float[] of, float t) {
		float at = Math.clamp(t, 0, 1) * (of.length - 1);
		int i = Math.min(of.length - 2, (int) at);
		float f = at - i;
		f = f * f * (3 - 2 * f);
		return of[i] + (of[i + 1] - of[i]) * f;
	}

	/** A narrow fold at this place. */
	private static float fold(float t, float at, float width) {
		float d = (t - at) / width;
		return d * d > 9 ? 0 : (float) Math.exp(-d * d);
	}

	/** Rolls between the folds: they swell slowly and hang over the next fold, as if they were heavy. */
	private static float roll(float t, float[] folds) {
		float from = 0;
		for (float to : folds) {
			if (t < to) return Mth.sin((float) (Math.PI * Math.pow(Math.max(0, (t - from) / (to - from)), 1.4)));
			from = to;
		}
		return Mth.sin((float) (Math.PI * Math.pow(Math.clamp((t - from) / (1.001F - from), 0, 1), 1.3)));
	}

	private static final float[] CHEST = {0.36F, 0.93F}, FLANK = {0.15F, 0.42F, 0.80F}, NECK = {0.79F}, JOINTS = {0.47F, 0.82F};

	private static float smooth(float t, float from, float to) {
		float x = Math.clamp((t - from) / (to - from), 0, 1);
		return x * x * (3 - 2 * x);
	}

	/**
	 * Moves one point of a part to where it is when everything is fat.
	 *
	 * @param p in the space of the bone, is changed
	 * @return how deep the point lies in a fold, 0 to 1
	 */
	static float push(Bone b, Mood mood, Vector3f p) {
		float fat = mood.amount;
		int l = b.along, c = b.across, f = b.front;
		float hl = b.half.get(l), hc = b.half.get(c), hf = b.half.get(f);
		float ql = (p.get(l) - b.mid.get(l)) * b.alongSign, qc = p.get(c) - b.mid.get(c), qf = (p.get(f) - b.mid.get(f)) * b.frontSign;
		// Whatever sticks out of the main box is moved by its nearest point and keeps its distance.
		float cl = Math.clamp(ql, -hl, hl), cc = Math.clamp(qc, -hc, hc), cf = Math.clamp(qf, -hf, hf);
		float t = (cl / hl + 1) / 2, s = cc / hc, v = cf / hf;
		// From the square to the circle.
		float round = switch (b.kind) {
			case UPRIGHT, LYING -> 0.9F;
			case HEAD -> 0.45F + 0.45F * smooth(t, 0.4F, 0.95F);
			case LIMB -> 0.8F;
			case WING -> 0.3F;
		} * Math.min(1, fat);
		float rs = Mth.lerp(round, s, s * Mth.sqrt(1 - v * v / 2)), rv = Mth.lerp(round, v, v * Mth.sqrt(1 - s * s / 2));
		float thick = (hc + hf) / 2, out = Math.min(1, Mth.sqrt(rs * rs + rv * rv)), crease = 0;
		float wide, deep, shift = 0, sink = 0;
		switch (b.kind) {
			case UPRIGHT -> {
				float p1 = curve(TORSO, t), g = fat * thick;
				// Folds hang lower at the front than on the sides.
				float droop = t - 0.055F * rv;
				crease = Math.max(fold(droop, 0.35F, 0.035F), Math.max(0.4F * fold(droop, 0.60F, 0.03F), 0.95F * fold(droop, 0.93F, 0.035F)));
				wide = hc + g * p1 * 1.02F;
				deep = hf + g * p1 * 1.05F + Math.max(0, hc - hf) * 0.5F * p1 * fat;
				float pinch = 1 + (0.09F * roll(droop, CHEST) - 0.04F - 0.07F * crease) * Math.min(1, fat);
				wide *= pinch;
				deep *= pinch;
				shift = g * 0.42F * p1 + mood.breath * thick * 0.07F * p1;
				if (rv > 0) {
					// Two heavy breasts and a deep navel.
					float side = Math.abs(rs) - 0.46F;
					shift += g * 0.42F * rv * (float) Math.exp(-side * side / 0.07F) * (float) Math.exp(-(t - 0.22F) * (t - 0.22F) / 0.012F);
					float navel = (float) Math.exp(-rs * rs / 0.012F - (t - 0.7F) * (t - 0.7F) / 0.0022F) * smooth(rv, 0.5F, 0.9F);
					shift -= g * 0.40F * navel;
					crease = Math.max(crease, navel);
				}
				// The apron: the belly hangs over the legs, most of all at the front.
				float heavy = smooth(t, 0.42F, 1) * out;
				sink = fat * hl * 0.36F * heavy * (0.42F + 0.58F * Math.max(0, rv)) + mood.bounce * thick * 0.42F * heavy;
				if (t < 0.02F) sink -= g * 0.16F * (1 - out);
				if (t > 0.98F) sink += g * 0.22F * (1 - out);
			}
			case LYING -> {
				float p1 = curve(TRUNK, t), g = fat * thick * 0.88F;
				float low = (rv + 1) / 2, side = smooth(Math.abs(rs) + 0.6F * Math.max(0, rv), 0.25F, 0.9F);
				// Folds behind the shoulders and in front of the hips, none of them straight and hardly any on the back.
				float bent = t + 0.05F * rv * (t < 0.5F ? 1 : -1) + 0.012F * Mth.sin(rs * 5 + rv * 3);
				for (int i = 0; i < FLANK.length; i++) crease = Math.max(crease, fold(bent, FLANK[i], 0.026F) * (i == 1 ? 0.45F : 1));
				crease *= side;
				float pinch = 1 + (0.11F * side * roll(bent, FLANK) - 0.05F * side - 0.07F * crease) * Math.min(1, fat);
				wide = (hc + g * p1 * (0.72F + 0.36F * low) + mood.breath * thick * 0.04F) * pinch;
				deep = (hf + g * p1 * (rv > 0 ? 1.15F : 0.34F)) * pinch;
				// Heaviest in the middle, where nothing holds it up.
				float hang = Mth.sin((float) Math.PI * t);
				shift = fat * thick * 0.42F * hang * low + mood.bounce * thick * 0.30F * hang * low;
				if (t < 0.02F) sink = -g * 0.38F * (1 - 0.8F * out);
				if (t > 0.98F) sink = g * 0.55F * (1 - 0.8F * out);
			}
			case HEAD -> {
				float p1 = curve(SKULL, t), g = fat * thick * 0.62F;
				float cheek = (float) Math.exp(-(t - 0.64F) * (t - 0.64F) / 0.02F) * smooth(Math.abs(rs), 0.3F, 0.95F);
				float back = Math.max(0, -rv);
				crease = Math.max(fold(t - 0.05F * Math.max(0, rv), 0.79F, 0.03F) * smooth(rv + 0.5F * Math.abs(rs), -0.1F, 0.4F), back * fold(t, 0.62F, 0.04F));
				float pinch = 1 + (0.05F * smooth(t, 0.4F, 0.7F) * roll(t, NECK) - 0.09F * crease) * Math.min(1, fat);
				wide = (hc + g * p1 + g * 0.16F * cheek) * pinch;
				deep = (hf + g * p1 * (rv > 0 ? 0.62F : 0.75F)) * pinch;
				float chin = smooth(t, 0.72F, 1) * out;
				sink = fat * hl * 0.26F * chin * (0.35F + 0.65F * Math.max(0, rv)) + mood.bounce * thick * 0.12F * chin;
				// A skull is round, not flat on top.
				if (t < 0.02F) sink = -g * 0.5F * (1 - out * out);
			}
			case LIMB -> {
				float p1 = curve(LIMB, t), g = fat * Math.max(thick * 0.92F, 1.15F);
				crease = Math.max(fold(t, 0.47F, 0.04F), fold(t, 0.82F, 0.035F));
				float pinch = 1 + (0.12F * roll(t, JOINTS) - 0.08F - 0.08F * crease) * Math.min(1, fat);
				wide = (hc + g * p1) * pinch;
				deep = (hf + g * p1) * pinch;
				if (t < 0.02F) sink = -g * 0.6F * (1 - out * out);
			}
			default -> {
				float g = fat * Math.max(thick * 0.2F, 0.7F) * (1 - 0.6F * t);
				wide = hc + g;
				deep = hf + g;
			}
		}
		float nl = cl + sink, nc = rs * wide + mood.sway * thick * 0.22F * (b.kind == Kind.UPRIGHT ? smooth(t, 0.4F, 1) : b.kind == Kind.LYING ? Mth.sin((float) Math.PI * t) * Math.max(0, rv + 0.4F) : 0);
		float nf = rv * deep + shift;
		p.setComponent(l, b.mid.get(l) + (nl + ql - cl) * b.alongSign);
		p.setComponent(c, b.mid.get(c) + nc + qc - cc);
		p.setComponent(f, b.mid.get(f) + (nf + qf - cf) * b.frontSign);
		return crease * Math.min(1, fat);
	}

	/** Arms, legs, heads and tails have to make room for the belly they are attached to. */
	void spread(Mood mood) {
		Mood still = new Mood(mood.amount, 0, 0, 0);
		Vector3f at = new Vector3f(), before = new Vector3f();
		for (Bone b : bones) {
			Bone t = b.torso;
			if (t == null || b.kind != Kind.LIMB && b.kind != Kind.HEAD && b.kind != Kind.WING) continue;
			if (b.name.contains("tentacle")) continue;
			b.rest.getTranslation(at);
			new Matrix4f(t.rest).invert().transformPosition(at);
			before.set(at);
			push(t, still, at);
			at.sub(before);
			t.rest.transformDirection(at);
			boolean leg = b.name.contains("leg"), arm = b.name.contains("arm"), upright = t.kind == Kind.UPRIGHT;
			if (leg) at.mul(0.5F, 0, upright ? 0.15F : 0.4F);
			else if (arm) at.mul(b.name.equals("arms") ? 0 : 0.92F, 0, b.name.equals("arms") ? 1.15F : 0.2F);
			else if (b.kind == Kind.HEAD) at.mul(0, upright ? 0.4F : 0.25F, upright ? 0.12F : 0.8F);
			else at.mul(0.9F, upright ? 0.5F : 0.3F, 0.9F);
			new Matrix4f(b.parentRest).invert().transformDirection(at);
			b.part.x += at.x;
			b.part.y += at.y;
			b.part.z += at.z;
			// Arms do not hang down any more, they lie on the sides of the belly.
			if (arm && upright && (b.name.equals("right_arm") || b.name.equals("left_arm"))) b.part.zRot += (b.name.equals("right_arm") ? 1 : -1) * 0.34F * mood.amount;
		}
	}
}
