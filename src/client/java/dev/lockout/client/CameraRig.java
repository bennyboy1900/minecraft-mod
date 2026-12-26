package dev.lockout.client;

import dev.lockout.Lockout;
import dev.lockout.client.pillars.PillarsView;
import dev.lockout.client.quiz.QuizCamera;
import dev.lockout.client.quiz.QuizView;
import dev.lockout.client.tutorial.TutorialClient;
import dev.lockout.core.GameState;
import dev.lockout.game.LockoutMode;
import dev.lockout.world.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Camera of the show. It never stores anything in the player or the game options. As soon as no shot is wanted, for
 * whatever reason, the normal view is simply back.
 */
public final class CameraRig {
	public record Shot(Vec3 position, float yaw, float pitch, float fov) {
	}

	/** Where the camera should be and how fast it may go there; 0 means cut. */
	public record Goal(Vec3 position, Vec3 target, float fov, double pace) {
	}

	private static Vec3 position;
	private static Vec3 target;
	private static float fov;
	private static Shot shot;
	private static float roll;
	private static float zoom = 1;
	private static Vec3 scoutFrom;
	private static int scoutTicks;
	private static double scoutRadius;
	private static Vec3 scoutAt;

	private CameraRig() {
	}

	public static Shot shot() {
		return shot;
	}

	public static float roll() {
		return roll;
	}

	public static float zoom() {
		return zoom;
	}

	/** Set by events every frame, 0 and 1 are neutral. */
	public static void tilt(float degrees, float fovFactor) {
		roll = degrees;
		zoom = fovFactor;
	}

	public static boolean scouting() {
		return scoutTicks > 0;
	}

	public static void scout(int ticks, double radius) {
		scoutTicks = ticks;
		scoutRadius = radius;
		scoutFrom = Minecraft.getInstance().player.getEyePosition();
		scoutAt = scoutFrom;
	}

	public static void reset() {
		shot = null;
		position = null;
		scoutTicks = 0;
		roll = 0;
		zoom = 1;
	}

	public static void tick() {
		if (scoutTicks > 0) scoutTicks--;
	}

	/** Runs once per frame before the world is drawn. */
	public static void frame(float seconds) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null || !ClientMatch.present) {
			reset();
			return;
		}
		if (TutorialClient.active()) {
			shot = TutorialClient.camera(client);
			position = null;
			return;
		}
		if (scoutTicks > 0) {
			scoutFrame(client, seconds);
			return;
		}
		if (QuizView.active()) {
			go(QuizCamera.goal(), seconds);
			return;
		}
		if (dev.lockout.client.mole.MoleView.active()) {
			go(dev.lockout.client.mole.MoleCamera.goal(), seconds);
			return;
		}
		Goal goal = client.level.dimension() == Lockout.STAGE && client.player.getZ() > 200 && !PillarsView.here() && !dev.lockout.client.mole.MoleView.here() && !dev.lockout.client.events.EventView.room() ? goal(client) : null;
		go(goal, seconds);
	}

	private static void go(Goal goal, float seconds) {
		if (goal == null) {
			shot = dev.lockout.client.events.EventCamera.shot(seconds);
			position = null;
			return;
		}
		double blend = position == null || goal.pace == 0 ? 1 : 1 - Math.exp(-seconds * goal.pace);
		position = position == null ? goal.position : position.lerp(goal.position, blend);
		target = target == null || blend == 1 ? goal.target : target.lerp(goal.target, blend);
		fov = blend == 1 ? goal.fov : Mth.lerp((float) blend, fov, goal.fov);
		shot = look(position, target, fov);
	}

	private static Shot look(Vec3 from, Vec3 to, float fov) {
		Vec3 way = to.subtract(from);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		float pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z)));
		return new Shot(from, yaw, pitch, fov);
	}

	/** Free flight above the player, controlled with the normal keys. The body stays where it is. */
	private static void scoutFrame(Minecraft client, float seconds) {
		Vec3 look = client.player.getViewVector(1);
		Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
		Vec3 move = Vec3.ZERO;
		if (client.options.keyUp.isDown()) move = move.add(look);
		if (client.options.keyDown.isDown()) move = move.subtract(look);
		if (client.options.keyRight.isDown()) move = move.add(side);
		if (client.options.keyLeft.isDown()) move = move.subtract(side);
		if (client.options.keyJump.isDown()) move = move.add(0, 1, 0);
		if (client.options.keyShift.isDown()) move = move.subtract(0, 1, 0);
		// The first moment lifts the view up on its own.
		if (scoutAt.y < scoutFrom.y + 14 && move.equals(Vec3.ZERO)) move = new Vec3(0, 0.9, 0);
		scoutAt = scoutAt.add(move.scale(seconds * 22));
		Vec3 off = scoutAt.subtract(scoutFrom);
		if (off.length() > scoutRadius) scoutAt = scoutFrom.add(off.normalize().scale(scoutRadius));
		shot = new Shot(scoutAt, client.player.getViewYRot(1), client.player.getViewXRot(1), 80);
	}

	// ------------------------------------------------------------------ choreography

	private static final Vec3 C = Stage.ARENA_CENTER;
	private static final Goal BIDDING = new Goal(C.add(4.6, 5.4, -8.6), C.add(0.2, 2.2, 5), 72, 2.2);

	private static Goal goal(Minecraft client) {
		ClientOptions options = ClientOptions.get();
		if (options.camera.equals("first_person")) return null;
		float time = ClientMatch.stateTicks + client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		boolean calm = options.calm();
		return switch (ClientMatch.state) {
			case BOARD_GENERATION, AUCTION_INTRO -> calm ? cut(BIDDING) : intro(time);
			case AUCTION_REVEAL -> {
				if (calm) yield cut(BIDDING);
				if (time > LockoutMode.REEL_TICKS + 62) yield BIDDING;
				// First the screen with the reels, then down to the reward.
				if (time < LockoutMode.REEL_TICKS) yield new Goal(C.add(0, 8.6, 6), C.add(0, 10.6, 22), 52, 3);
				time -= LockoutMode.REEL_TICKS;
				yield new Goal(C.add(2.2 - time * 0.02, 3.4, -7.5), C.add(0, 3.3, 0), 60, 3);
			}
			case AUCTION_BIDDING -> {
				if (calm) yield cut(BIDDING);
				double sway = Math.sin(time * 0.012) * 0.7;
				yield new Goal(BIDDING.position.add(sway, 0, 0), BIDDING.target, 72, 1.6);
			}
			case AUCTION_RESULT -> result(time, calm);
			case LOADOUT_RECAP -> calm ? cut(new Goal(C.add(0, 5.5, -9), C.add(0, 2.4, 10), 70, 0))
					: new Goal(C.add(-6 + time * 0.065, 4.6, -5), C.add(-3 + time * 0.033, 2.2, 11), 66, 1.4);
			case BOARD_PREVIEW, WORLD_PREPARATION -> new Goal(C.add(0, 9.4, 4), C.add(0, 10.6, 22), 58, calm ? 0 : 1.8);
			case CEREMONY -> ceremony(time, calm);
			default -> null;
		};
	}

	private static Goal cut(Goal goal) {
		return new Goal(goal.position, goal.target, goal.fov, 0);
	}

	/** Down from the ceiling, along the desks, then to the middle. */
	private static Goal intro(float time) {
		if (time < 50) {
			float t = Style.easeInOut(time / 50);
			return new Goal(C.add(0, 15.5 - 9 * t, -16 + 3 * t), C.add(0, 1 + 3 * t, 2 + 6 * t), 74, position == null ? 0 : 6);
		}
		if (time < 110) {
			float t = Style.easeInOut((time - 50) / 60);
			double side = Mth.lerp(t, -10, 10);
			return new Goal(C.add(side * 0.45, 4.2, -2), C.add(side, 1.6, 12), 62, 3);
		}
		return new Goal(C.add(2.2, 4, -9), C.add(0, 3, 0), 62, 2.6);
	}

	private static Goal result(float time, boolean calm) {
		int winner = ClientMatch.auction.getIntOr("soldTo", -1);
		boolean choosing = winner >= 0 && ClientMatch.auction.getIntOr("picked", -1) < 0;
		if (calm || winner < 0) return cut(BIDDING);
		if (choosing) return new Goal(C.add(0, 3.6, -8), C.add(0, 3.4, 0), 60, 2.5);
		List<ClientMatch.TeamView> teams = ClientMatch.activeTeams();
		int index = 0;
		while (index < teams.size() - 1 && teams.get(index).id() != winner) index++;
		Vec3 desk = Stage.desk(index, teams.size());
		Vec3 inwards = C.subtract(desk).normalize();
		if (time > 52) return BIDDING;
		return new Goal(desk.add(inwards.scale(6.2)).add(0, 3, 0), desk.add(0, 1.9, 0), 58, 2.8);
	}

	private static Goal ceremony(float time, boolean calm) {
		double angle = calm ? 0 : Math.sin(time * 0.006) * 0.5;
		return new Goal(C.add(Math.sin(angle) * 9, 4.2, -Math.cos(angle) * 9), C.add(0, 3.6, 0), 66, calm || time < 2 ? 0 : 2);
	}

	/** Hides hand, hotbar and hearts while the show has the screen. */
	public static boolean onStage() {
		return TutorialClient.active() || ClientMatch.present && Minecraft.getInstance().level != null && Minecraft.getInstance().level.dimension() == Lockout.STAGE
				&& ClientMatch.state != GameState.RESET && !PillarsView.here() && !dev.lockout.client.mole.MoleView.here() && !QuizView.playing() && !dev.lockout.client.events.EventView.room();
	}
}
