package dev.lockout.client.mole;

import dev.lockout.client.CameraRig.Goal;
import dev.lockout.client.Style;
import dev.lockout.mole.Town;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Pictures of the shift that nobody has with their own eyes: the way down, a role, a crime, a verdict and the morning after. */
public final class MoleCamera {
	static final int FLIGHT = 112, REVEAL = 196;
	/** From the airship across the lake, over the roofs of the smithy and down to the bell. */
	private static final Vec3[] WAY = {Town.vec(-26, 66, 66), Town.vec(10, 48, 64), Town.vec(24, 34, 44), Town.vec(12, 22, 34), Town.vec(1, 12, 28), Town.vec(-1, 6, 20), Town.vec(0, 3.2, 13)};
	private static final Vec3[] LOOK = {Town.vec(0, 10, 0), Town.vec(0, 10, 0), Town.vec(0, 12, 0), Town.vec(0, 14, 0), Town.vec(0, 13, 0), Town.vec(0, 8, 0), Town.vec(0, 3, 0)};
	private static String last = "";

	private MoleCamera() {
	}

	static void clear() {
		last = "";
	}

	static boolean films() {
		return !name().isEmpty();
	}

	/** Which picture is on, or "" for the own eyes. */
	private static String name() {
		String phase = MoleView.phase();
		float age = MoleView.age();
		if (phase.equals("intro")) return age < FLIGHT ? "flight" : age < 238 ? "reveal" : "";
		if (phase.equals("over")) return "end";
		if (phase.equals("meeting")) {
			String part = MoleView.meeting().getStringOr("phase", "");
			return switch (part) {
				case "alarm" -> MoleView.since(MoleView.meeting(), "since") < 32 ? "alarm" : "table";
				case "count", "verdict" -> part;
				default -> "";
			};
		}
		return MoleScenes.own() != null ? "kill" : "";
	}

	/** @return null for the player's own eyes */
	public static Goal goal() {
		String name = name();
		boolean cut = !name.equals(last);
		last = name;
		if (name.isEmpty()) return null;
		Goal goal = view(name);
		return cut && goal != null ? new Goal(goal.position(), goal.target(), goal.fov(), 0) : goal;
	}

	private static Vec3 curve(Vec3[] p, float t) {
		float f = Math.clamp(t, 0, 1) * (p.length - 1);
		int i = Math.min((int) f, p.length - 2);
		float u = f - i;
		Vec3 a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], d = p[Math.min(p.length - 1, i + 2)];
		return b.scale(2).add(c.subtract(a).scale(u)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(u * u)).add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(u * u * u)).scale(0.5);
	}

	/** Not through a wall. */
	static Vec3 free(Vec3 from, Vec3 wish) {
		LocalPlayer me = Minecraft.getInstance().player;
		var hit = me.level().clip(new ClipContext(from, wish, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, me));
		return hit.getType() == HitResult.Type.MISS ? wish : hit.getLocation().lerp(from, Math.min(0.9, 0.35 / Math.max(0.4, hit.getLocation().distanceTo(from))));
	}

	private static Goal view(String name) {
		boolean calm = MoleView.calm();
		float age = MoleView.age();
		LocalPlayer me = Minecraft.getInstance().player;
		Vec3 table = Town.vec(Town.TABLE);
		switch (name) {
			case "flight" -> {
				float t = calm ? 1 : Style.easeInOut(age / FLIGHT);
				return new Goal(curve(WAY, t), curve(LOOK, t), 72, 0);
			}
			case "reveal" -> {
				Vec3 eye = me.getEyePosition(MoleView.partial()), in = Town.vec(0, 0, 0).subtract(me.position()).multiply(1, 0, 1);
				in = in.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : in.normalize();
				Vec3 across = new Vec3(-in.z, 0, in.x);
				float t = age - FLIGHT;
				if (age < REVEAL) {
					double push = calm ? 0 : t * 0.006;
					return new Goal(eye.add(in.scale(2.7 - push)).add(across.scale(0.55 - t * 0.008)).add(0, -0.25, 0), eye.add(0, -0.02, 0), 54, 0);
				}
				// Around the shoulder and into the own eyes.
				float s = Style.easeInOut((age - REVEAL) / 42);
				double a = Math.PI * s;
				Vec3 at = eye.add(in.scale(Math.cos(a) * 2.2 * (1 - s * 0.75))).add(across.scale(Math.sin(a) * 2.6)).add(0, 0.25 * Math.sin(a), 0);
				return new Goal(at, eye.add(0, -0.02 * (1 - s), 0).add(in.scale(3 * s)), 52 + 18 * s, 0);
			}
			case "alarm" -> {
				CompoundTag m = MoleView.meeting();
				float t = MoleView.since(m, "since");
				CompoundTag body = MoleScenes.body(m.getIntOr("victim", -1));
				Vec3 at = body == null ? Town.vec(Town.BELL).add(0, 0.6, 0) : Town.vec(Tags.vec(body, "at").x, Tags.vec(body, "at").y + 0.3, Tags.vec(body, "at").z);
				double a = 0.7 + (calm ? 0 : t * 0.012), r = body == null ? 4.6 - t * 0.035 : 3.4 - t * 0.03;
				return new Goal(free(at, at.add(Math.sin(a) * r, body == null ? 0.7 : 1.9, Math.cos(a) * r)), at, 58, 0);
			}
			case "table" -> {
				float t = Style.easeInOut((MoleView.since(MoleView.meeting(), "since") - 32) / 42);
				Vec3 eye = me.getEyePosition(MoleView.partial()), far = table.add(7.5, 5.6, 7.2);
				Vec3 way = Vec3.directionFromRotation(me.getViewXRot(1), me.getViewYRot(1));
				return new Goal(far.lerp(eye, t), table.add(0, 0.6, 0).lerp(eye.add(way.scale(5)), t), 66, 0);
			}
			case "count" -> {
				float t = MoleView.since(MoleView.meeting(), "since");
				double a = 0.5 + (calm ? 0 : t * 0.0045);
				return new Goal(table.add(Math.sin(a) * 8.2, 5.4, Math.cos(a) * 7.4), table.add(0, 0.4, 0), 62, 3);
			}
			case "verdict" -> {
				CompoundTag m = MoleView.meeting();
				float t = MoleView.since(m, "since");
				if (m.getIntOr("out", -1) < 0) return new Goal(table.add(0.5, 6 + t * 0.004, 7.4), table, 62, 2.4);
				if (t < 58) return new Goal(table.add(2.1 - t * 0.012, 1.1, 3.9 - (calm ? 0 : t * 0.012)), table.add(0, 1.35, 0), 50, 0);
				float s = Style.easeInOut((t - 58) / 16);
				return new Goal(table.add(1.4 * (1 - s) + 0.05, 1.2 + 4.2 * s, 3.2 * (1 - s) + 0.75), table.add(0, 1.2 - 7 * s, 0), 50 + 14 * s, 0);
			}
			case "kill" -> {
				return MoleScenes.own().camera(calm);
			}
			case "end" -> {
				float t = calm ? 90 : age;
				double a = Math.toRadians(-24 + Math.min(200, t) * 0.24), r = 9.5 - Math.min(3.2, t * 0.022);
				Vec3 at = Town.vec(0, 1.5, 6.4);
				return new Goal(at.add(Math.sin(a) * r, 1.3 + Math.max(0, 5 - t * 0.09), Math.cos(a) * r), at.add(0, 0.25, 0), 56, 0);
			}
			default -> {
				return null;
			}
		}
	}
}
