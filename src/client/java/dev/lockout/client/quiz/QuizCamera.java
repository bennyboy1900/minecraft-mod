package dev.lockout.client.quiz;

import dev.lockout.client.CameraRig.Goal;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.quiz.Studio;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The director's camera. The server names the shot, the movement inside of it happens here. */
public final class QuizCamera {
	private static final Vec3 C = Studio.C;
	private static final Vec3 HALL = Vec3.atBottomCenterOf(Studio.HALL);
	private static String last = "";
	private static int lastAt;
	/** Whom somebody without a task follows in the arena: 0 is the whole picture. */
	private static int choice;

	private QuizCamera() {
	}

	static void clear() {
		last = "";
		choice = 0;
	}

	/** The next or previous picture for whoever only watches. */
	static boolean cycle(int direction) {
		CompoundTag cam = QuizView.data().getCompoundOrEmpty("cam");
		if (!cam.getStringOr("shot", "").equals("arena")) return false;
		int count = Tags.ints(cam, "ids").length + 1;
		choice = Math.floorMod(choice + direction, count);
		last = "";
		return true;
	}

	/** Whether the studio is seen from behind the own desk only. */
	static boolean own() {
		return ClientOptions.get().camera.equals("first_person");
	}

	static boolean watching() {
		return QuizView.data().getCompoundOrEmpty("cam").getStringOr("shot", "").equals("arena");
	}

	/** @return null for the player's own eyes */
	public static Goal goal() {
		CompoundTag cam = QuizView.data().getCompoundOrEmpty("cam");
		String shot = cam.getStringOr("shot", "own");
		boolean desk = !shot.equals("arena") && !shot.equals("track") && !shot.equals("stay") && !shot.equals("follow");
		if (shot.equals("own") || QuizView.playing() || desk && own()) {
			last = shot;
			return null;
		}
		int at = cam.getIntOr("at", 0);
		boolean calm = StudioRenderer.calm();
		String name = shot.equals("desk") ? shot + cam.getIntOr("seat", 0) : shot;
		boolean cut = !name.equals(last) || at < lastAt || !java.util.List.of("screen", "track", "arena", "stage").contains(shot) && at != lastAt;
		last = name;
		lastAt = at;
		float t = calm ? 0 : Math.max(0, QuizView.now() - at);
		Goal goal = view(cam, shot, t, calm);
		return goal == null || !cut ? goal : new Goal(goal.position(), goal.target(), goal.fov(), 0);
	}

	private static Goal view(CompoundTag cam, String shot, float t, boolean calm) {
		int pick = cam.getIntOr("pick", 0);
		int side = pick % 2 == 0 ? 1 : -1;
		double sway = calm ? 0 : Math.sin(t * 0.018);
		return switch (shot) {
			case "screen" -> screen(cam.getBooleanOr("wide", false), sway);
			case "host" -> {
				Vec3 host = Host.at().add(0, 1.55, 0);
				boolean far = cam.getBooleanOr("far", false);
				double way = (far ? 8 : 4.6) - Math.min(1, t * 0.006);
				yield new Goal(host.add(1.5 * side + sway * 0.3, far ? 1.2 : 0.35, way), host.add(0.35 * side, far ? 0.6 : 0.05, 0), far ? 52 : 40, 5);
			}
			case "desks" -> {
				double a = Math.toRadians(calm ? 0 : side * (-52 + Math.min(104, t * 0.8)));
				yield new Goal(C.add(Math.sin(a) * 4.5, 4.4, 1 + Math.cos(a) * 2), Studio.round(a, 15.4, 2.1), 58, 5);
			}
			case "desk" -> {
				int seat = cam.getIntOr("seat", 0);
				Vec3 place = QuizView.place(seat).add(0, 1.35, 0), in = C.subtract(place).multiply(1, 0, 1).normalize(), across = new Vec3(-in.z, 0, in.x).scale(side * 1.3);
				yield new Goal(place.add(in.scale(5.6 - Math.min(1.2, t * 0.012))).add(across).add(0, 0.75, 0), place.add(0, -0.05, 0), 44, 5);
			}
			case "stage" -> {
				double tall = cam.getDoubleOr("tall", 0);
				boolean close = cam.getBooleanOr("close", false);
				double a = 0.5 * side + (calm ? 0 : t * 0.0025 * side), r = close ? 7.4 : 9.6 + tall * 0.35, y = close ? 5.4 : 3.6 + tall * 0.35;
				if (r > 12) a *= 0.3;
				yield new Goal(C.add(Math.sin(a) * r, y, Math.cos(a) * r), C.add(0, close ? 1.4 : 1.8 + tall * 0.42, close ? -0.4 : 0), close ? 58 : 60, 4);
			}
			case "audience" -> {
				double a = Math.toRadians(new int[] {-46, 46, 0}[pick % 3] + sway * 9);
				yield new Goal(C.add(-Math.sin(a) * 3, 7.5, -Math.cos(a) * 3), Studio.round(a, 26, 5.6), 56, 5);
			}
			case "gates" -> new Goal(C.add(sway * 0.8, 6.8, 8 - Math.min(9, t * 0.07)), C.add(0, 7.6, -34), 62, 5);
			case "fly" -> {
				float s = calm ? 1 : Style.easeInOut(t / Math.max(1, cam.getIntOr("ticks", 60)));
				yield new Goal(Tags.vec(cam, "a").lerp(Tags.vec(cam, "b"), s), Tags.vec(cam, "c").lerp(Tags.vec(cam, "d"), s), fov(cam), 0);
			}
			case "orbit" -> {
				Vec3 a = Tags.vec(cam, "a");
				double angle = Math.toRadians(cam.getDoubleOr("angle", 0) + t * cam.getDoubleOr("speed", 1)), r = cam.getDoubleOr("radius", 10);
				yield new Goal(a.add(Math.sin(angle) * r, cam.getDoubleOr("height", 3), Math.cos(angle) * r), a, fov(cam), 0);
			}
			case "stay", "track" -> new Goal(Tags.vec(cam, "from").add(sway * 0.4, 0, 0), Tags.vec(cam, "look"), fov(cam), calm ? 1 : 2.6);
			case "follow" -> {
				Entity entity = Minecraft.getInstance().level.getEntity(cam.getIntOr("entity", -1));
				yield entity == null ? wide(side, 0) : new Goal(eye(entity).add(Tags.vec(cam, "a")), eye(entity), fov(cam), 5);
			}
			case "arena" -> arena(cam, t, calm);
			default -> wide(side, calm ? 0 : t);
		};
	}

	private static float fov(CompoundTag cam) {
		return cam.getFloatOr("fov", 65);
	}

	private static Goal wide(int side, float t) {
		double a = side * (0.42 - Math.min(0.5, t * 0.0016));
		return new Goal(C.add(Math.sin(a) * 19, 13.5, Math.cos(a) * 17), C.add(0, 6.6, -9), 70, 5);
	}

	/** Straight in front of the big screen, as far away as the shape of the window needs. */
	private static Goal screen(boolean wide, double sway) {
		var window = Minecraft.getInstance().getWindow();
		double aspect = Math.max(0.6, window.getWidth() / (double) Math.max(1, window.getHeight()));
		Vec3 middle = Studio.SCREEN.add(0, QuizScreen.lifted(), 0);
		double way = wide ? 23 : 17.4, high = Studio.SCREEN_HEIGHT / 2 + 1.7, broad = Studio.SCREEN_WIDTH / 2 + 1.4;
		double fov = Math.toDegrees(2 * Math.atan(Math.max(high / way, broad / way / aspect)));
		if (wide) return new Goal(C.add(sway * 1.2, 8.6, middle.z - C.z + way), middle.subtract(0, 1.6, 0), (float) Math.min(100, fov + 9), 3);
		// The keys at the lower edge need some room below the picture.
		return new Goal(middle.add(sway * 0.3, -0.7, way), middle.add(0, -0.7, 0), (float) Math.min(100, fov + 1), 4);
	}

	private static Goal arena(CompoundTag cam, float t, boolean calm) {
		int[] ids = Tags.ints(cam, "ids");
		Entity target = choice > 0 && choice <= ids.length ? Minecraft.getInstance().level.getEntity(ids[choice - 1]) : null;
		if (target == null) {
			double a = calm ? 0 : Math.sin(t * 0.0035) * 0.45;
			return new Goal(HALL.add(Math.sin(a) * 27, 17, Math.cos(a) * 27), HALL.add(0, 0.5, -1), 66, 2);
		}
		// Over the shoulder. The mouse turns the picture around the one in front of it.
		var me = Minecraft.getInstance().player;
		Vec3 eye = eye(target), look = Vec3.directionFromRotation(Math.clamp(me.getViewXRot(1) + 16, 2, 70), me.getViewYRot(1));
		return new Goal(eye.subtract(look.scale(6)), eye, 70, 8);
	}

	private static Vec3 eye(Entity entity) {
		return entity.getEyePosition(QuizView.partial());
	}

	/** Whether the hall is what the picture shows, not the studio. */
	static boolean inHall() {
		var camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
		return camera.z < Studio.Z + Studio.WALL - 4 || Math.abs(camera.x) > 44 || camera.z > Studio.Z + 44;
	}

}
