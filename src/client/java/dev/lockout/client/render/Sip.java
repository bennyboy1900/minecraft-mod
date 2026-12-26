package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.events.Stuff;
import net.minecraft.util.Mth;

import java.util.Map;

/** How the things of the dealer are lifted to the mouth in first person. A few poses each, everything between them is calculated. */
public final class Sip {
	/** @param rx top of the thing towards the eye, @param rz to the side, all in degrees */
	private record Key(float t, float x, float y, float z, float rx, float ry, float rz, float size) {
	}

	private static Key k(float t, float x, float y, float z, float rx, float ry, float rz, float size) {
		return new Key(t, x, y, z, rx, ry, rz, size);
	}

	private static final Map<String, Key[]> POSES = Map.of(
			"vape", new Key[] {k(0, 0.56F, -0.52F, -0.72F, 0, 0, 0, 1), k(6, 0.2F, -0.34F, -0.66F, 12, -8, 8, 1), k(11, 0.03F, -0.34F, -0.52F, 38, 0, 0, 1), k(26, 0.02F, -0.33F, -0.5F, 42, 0, 0, 1), k(31, 0.24F, -0.5F, -0.66F, 14, 0, 10, 1), k(36, 0.5F, -0.62F, -0.74F, 0, 0, 0, 1)},
			"joint", new Key[] {k(0, 0.56F, -0.52F, -0.72F, 0, 0, 0, 1), k(7, 0.1F, -0.27F, -0.66F, -62, 14, 0, 1), k(15, 0.07F, -0.27F, -0.62F, -60, 8, 0, 1), k(19, 0.03F, -0.29F, -0.52F, -56, 3, 0, 1), k(29, 0.03F, -0.28F, -0.51F, -58, 3, 0, 1), k(34, 0.3F, -0.36F, -0.66F, -50, 22, 0, 1), k(39, 0.3F, -0.35F, -0.66F, -50, 22, 0, 1), k(44, 0.03F, -0.29F, -0.52F, -56, 3, 0, 1), k(57, 0.03F, -0.28F, -0.5F, -58, 3, 0, 1), k(66, 0.5F, -0.6F, -0.74F, -30, 20, 0, 1)},
			"beer", new Key[] {k(0, 0.56F, -0.52F, -0.72F, 0, 0, 0, 1), k(6, 0.16F, -0.33F, -0.68F, 4, 0, 5, 1), k(9, 0.15F, -0.38F, -0.68F, -6, 0, 9, 1), k(12, 0.15F, -0.32F, -0.68F, 4, 0, 4, 1), k(19, 0.03F, -0.28F, -0.5F, 62, 0, 0, 1), k(30, 0.02F, -0.19F, -0.48F, 86, 0, 0, 1), k(42, 0.02F, -0.12F, -0.48F, 106, 0, 0, 1), k(48, 0.4F, -0.55F, -0.7F, 20, 0, 6, 1)},
			"blotter", new Key[] {k(0, 0.56F, -0.52F, -0.72F, 0, 0, 0, 1), k(7, 0.08F, -0.24F, -0.6F, 34, -10, 0, 1), k(13, 0.06F, -0.24F, -0.58F, 30, 4, 0, 1), k(21, 0, -0.34F, -0.36F, -8, 0, 0, 0.7F), k(26, 0, -0.42F, -0.24F, -20, 0, 0, 0.45F), k(28, 0, -0.5F, -0.2F, -20, 0, 0, 0.01F), k(34, 0, -0.5F, -0.2F, -20, 0, 0, 0.01F)},
			"shrooms", new Key[] {k(0, 0.56F, -0.52F, -0.72F, 0, 0, 0, 1), k(7, 0.12F, -0.32F, -0.62F, 10, 0, 0, 1), k(12, 0.04F, -0.33F, -0.48F, 30, 0, 0, 1), k(16, 0.12F, -0.35F, -0.58F, 12, 12, 0, 1), k(25, 0.04F, -0.32F, -0.47F, 32, 0, 0, 1), k(29, 0.12F, -0.35F, -0.58F, 12, -14, 0, 1), k(38, 0.04F, -0.31F, -0.46F, 34, 0, 0, 1), k(42, 0.1F, -0.34F, -0.55F, 14, 0, 0, 1), k(50, 0.02F, -0.36F, -0.34F, 40, 0, 0, 0.7F), k(53, 0, -0.5F, -0.25F, 40, 0, 0, 0.05F)},
			"white_monster", new Key[] {k(0, 0.56F, -0.52F, -0.72F, 0, 0, 0, 1), k(7, 0.08F, -0.36F, -0.68F, 26, 0, 0, 1), k(10, 0.08F, -0.4F, -0.68F, 34, 0, 5, 1), k(12, 0.08F, -0.33F, -0.68F, 24, 0, -3, 1), k(16, 0.08F, -0.36F, -0.68F, 26, 0, 0, 1), k(23, 0.03F, -0.29F, -0.52F, 58, 0, 0, 1), k(36, 0.02F, -0.2F, -0.5F, 82, 0, 0, 1), k(52, 0.02F, -0.12F, -0.5F, 104, 0, 0, 1), k(58, 0.4F, -0.55F, -0.7F, 20, 0, 6, 1)},
			"doener", new Key[] {k(0, 0.56F, -0.52F, -0.72F, 0, 0, 0, 1), k(7, 0, -0.33F, -0.66F, 8, 0, 0, 1), k(12, 0, -0.27F, -0.5F, 26, 0, 0, 1), k(14, 0, -0.29F, -0.48F, 32, 0, 0, 1), k(19, 0, -0.36F, -0.66F, 8, 8, 3, 1),
					k(25, 0, -0.26F, -0.5F, 26, 0, 0, 1), k(27, 0, -0.28F, -0.48F, 32, 0, 0, 1), k(32, 0, -0.36F, -0.66F, 8, -8, -3, 1), k(38, 0, -0.24F, -0.5F, 26, 0, 0, 1), k(40, 0, -0.26F, -0.48F, 32, 0, 0, 1),
					k(45, 0, -0.35F, -0.66F, 8, 8, 3, 1), k(51, 0, -0.22F, -0.5F, 26, 0, 0, 1), k(53, 0, -0.24F, -0.48F, 32, 0, 0, 1), k(58, 0, -0.34F, -0.64F, 8, -6, -2, 1), k(64, 0, -0.2F, -0.48F, 28, 0, 0, 1),
					k(66, 0, -0.24F, -0.46F, 34, 0, 0, 1), k(74, 0, -0.8F, -0.6F, 20, 0, 0, 1)});

	private Sip() {
	}

	/** @param side 1 for the right hand, -1 for the left one */
	public static void pose(PoseStack pose, Stuff.Treat treat, float used, int side) {
		Key[] keys = POSES.get(treat.kind);
		// One pull is quick, the movement stays the same.
		if (treat == Stuff.VAPE) used *= 36F / treat.ticks;
		int i = 1;
		while (i < keys.length - 1 && keys[i].t < used) i++;
		Key a = keys[i - 1], b = keys[i];
		float t = Math.clamp((used - a.t) / (b.t - a.t), 0, 1);
		t = t * t * (3 - 2 * t);
		// Hands are never perfectly still, and gulps go through the whole arm.
		boolean drinks = treat == Stuff.BEER && used > 19 && used < 43 || treat == Stuff.WHITE_MONSTER && used > 23 && used < 53;
		float gulp = drinks ? 0.012F * Mth.sin(used * 1.05F) : 0.003F * Mth.sin(used * 0.5F);
		boolean chews = treat == Stuff.SHROOMS && (Math.abs(used - 13) < 3 || Math.abs(used - 26) < 3 || Math.abs(used - 39) < 3 || used > 48);
		if (chews) gulp = 0.02F * Mth.sin(used * 2.4F);
		pose.translate(side * Mth.lerp(t, a.x, b.x), Mth.lerp(t, a.y, b.y) + gulp, Mth.lerp(t, a.z, b.z));
		pose.rotate(Axis.XP.rotationDegrees(Mth.lerp(t, a.rx, b.rx) + (drinks ? 3 * Mth.sin(used * 1.05F) : 0)));
		pose.rotate(Axis.YP.rotationDegrees(side * Mth.lerp(t, a.ry, b.ry)));
		pose.rotate(Axis.ZP.rotationDegrees(side * Mth.lerp(t, a.rz, b.rz)));
		float size = Mth.lerp(t, a.size, b.size);
		pose.scale(size, size, size);
	}
}
