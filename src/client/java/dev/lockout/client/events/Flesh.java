package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Limbs with real muscles and hands with fingers, as tools/make_gene_flesh.py shapes them. What is right is mirrored for the left. */
final class Flesh {
	/** Creases, veins and light. Lies over whatever colour is below. */
	static final Identifier FINE = Lockout.id("textures/entity/gene_flesh.png");

	enum Part {
		ARM, SLEEVE, TORSO, LEG, HAND
	}

	/** Which place of a picture belongs to a corner. */
	interface Cloth {
		/** @param t 0 to 4: outside, front, inside, back  @param y pixels down the limb  @param s where it is in {@link #FINE}  @return u and v packed, see {@link #at} */
		long at(float t, float y, float s, float v);
	}

	/** One small square of a skin, for everything. */
	static Cloth plain(float x, float y) {
		long spot = at(x / 64, y / 64);
		return (t, down, s, v) -> spot;
	}

	static final Cloth DETAIL = (t, y, s, v) -> at(s, v);

	/** Wrapped around like on the box that it replaces. @param x where the box begins on the skin  @param top what row that box begins with */
	static Cloth box(int x, int y, int wide, int high, int deep, float top, boolean left) {
		return (t, down, s, v) -> {
			int face = Math.min(3, (int) t);
			float in = left ? 1 - (t - face) : t - face;
			float u = switch (face) {
				case 0 -> (left ? deep + wide : 0) + in * deep;
				case 1 -> deep + in * wide;
				case 2 -> (left ? 0 : deep + wide) + in * deep;
				default -> 2 * deep + wide + in * wide;
			};
			return at((x + Math.clamp(u, 0.02F, 2 * (wide + deep) - 0.02F)) / 64, (y + deep + Math.clamp(down - top, 0.02F, high - 0.02F)) / 64);
		};
	}

	static long at(float u, float v) {
		return (long) Float.floatToRawIntBits(u) << 32 | Float.floatToRawIntBits(v) & 0xFFFFFFFFL;
	}

	private record Mesh(float[] corners, int[] squares) {
	}

	private static Mesh[] meshes;

	private Flesh() {
	}

	static void forget() {
		meshes = null;
	}

	private static Mesh mesh(Part part, boolean fine) {
		if (meshes == null) {
			Mesh[] all = new Mesh[Part.values().length * 2];
			try (var in = new DataInputStream(new BufferedInputStream(Minecraft.getInstance().getResourceManager().open(Lockout.id("gene/flesh.bin"))))) {
				for (int i = 0; i < all.length; i++) {
					float[] corners = new float[in.readUnsignedShort() * 10];
					int[] squares = new int[in.readUnsignedShort() * 4];
					for (int k = 0; k < corners.length; k++) corners[k] = in.readShort() / (k % 10 < 3 || k % 10 == 6 || k % 10 == 7 ? 1000F : 30000F);
					for (int k = 0; k < squares.length; k++) squares[k] = in.readUnsignedShort() * 10;
					all[i] = new Mesh(corners, squares);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			meshes = all;
		}
		return meshes[part.ordinal() + (fine ? 0 : Part.values().length)];
	}

	static void draw(Part part, boolean fine, boolean left, Cloth cloth, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
		Mesh mesh = mesh(part, fine);
		float[] c = mesh.corners;
		float side = left ? -1 : 1;
		for (int i = 0; i < mesh.squares.length; i++) {
			int k = mesh.squares[left ? i ^ 3 : i];
			// Always just inside its own square, so nothing is stretched across an edge of the skin.
			int first = i & ~3;
			float middle = (c[mesh.squares[first] + 6] + c[mesh.squares[first + 2] + 6]) / 2;
			long uv = cloth.at(Mth.lerp(0.002F, c[k + 6], middle), c[k + 7], c[k + 8], c[k + 9]);
			out.addVertex(pose, side * c[k] / 16, c[k + 1] / 16, c[k + 2] / 16).setColor(color).setUv(Float.intBitsToFloat((int) (uv >> 32)), Float.intBitsToFloat((int) uv)).setOverlay(overlay).setLight(light).setNormal(pose, side * c[k + 3], c[k + 4], c[k + 5]);
		}
	}

	/** How big it is while it still grows. */
	static float size(float g) {
		return Mth.lerp(g, 0.78F, 1);
	}
}
