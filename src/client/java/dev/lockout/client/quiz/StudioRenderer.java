package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Sounds;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.quiz.Studio;
import dev.lockout.quiz.Tags;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Everything in the studio that moves or shines: desks, buzzers, gates, platform, podium, lamps. The walls are blocks. */
public final class StudioRenderer {
	private static final int DARK = 0xFF171A24, EDGE = 0xFF242A3C, NAVY = 0xFF1B2A5C, GOLD = 0xFFE8B540, WHITE = 0xFFF1ECE0;
	private static final Vec3 C = Studio.C;

	private record Mark(Vec3 at, int color, float from, int ticks) {
	}

	private static final class Flake {
		private double x, y, z, dx, dy, dz;
		private float turn, spin;
		private int color, age;
	}

	/** When each buzzer was hit last, and whether it was a real buzz. */
	private static final Map<Integer, Float> PRESSED = new HashMap<>(), BUZZED = new HashMap<>(), JOKERS = new HashMap<>();
	private static final List<Mark> MARKS = new ArrayList<>();
	private static final List<Flake> FLAKES = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static float bright = 1, oldBright = 1;
	private static int color = 0xFFFFC766, oldColor = color;
	private static float podium, oldPodium;
	private static int cannon;

	private StudioRenderer() {
	}

	// ------------------------------------------------------------------ state

	static void press(int seat, boolean buzz) {
		if (seat < 0) return;
		PRESSED.put(seat, QuizView.now());
		if (buzz) BUZZED.put(seat, QuizView.now());
		else if (seat != QuizView.me()) UiSounds.playAt(Sounds.QZ_STEP, QuizView.desk(seat), 1, 0.5F);
	}

	static void joker(int seat, int which) {
		JOKERS.put(seat, QuizView.now());
	}

	static void mark(CompoundTag tag) {
		MARKS.add(new Mark(Tags.vec(tag, "at"), 0xFF000000 | tag.getIntOr("color", 0xFFC83D), QuizView.now(), tag.getIntOr("ticks", 60)));
	}

	static void confetti(float power) {
		cannon = (int) (60 * power);
	}

	static void clear() {
		PRESSED.clear();
		BUZZED.clear();
		JOKERS.clear();
		MARKS.clear();
		FLAKES.clear();
		cannon = 0;
		bright = oldBright = 1;
		podium = oldPodium = 0;
		Host.clear();
	}

	static void tick() {
		CompoundTag stage = QuizView.data().getCompoundOrEmpty("stage");
		oldBright = bright;
		oldColor = color;
		bright += (stage.getFloatOr("bright", 1) - bright) * 0.12F;
		int goal = switch (stage.getStringOr("mood", "gold")) {
			case "blue" -> 0xFF5C86FF;
			case "violet" -> 0xFFA068FF;
			case "red" -> 0xFFFF5040;
			case "dark" -> 0xFF3A4C8C;
			case "color" -> 0xFF000000 | stage.getIntOr("color", -1);
			default -> 0xFFFFC766;
		};
		color = Style.mix(color, goal, 0.12F);
		if (color == oldColor) color = goal;
		oldPodium = podium;
		podium = Mth.approach(podium, QuizView.data().contains("podium") ? 1 : 0, 0.03F);
		MARKS.removeIf(m -> QuizView.now() - m.from > m.ticks);
		Host.tick();
		flakes();
	}

	private static void flakes() {
		boolean eco = ClientMatch.settings.on("qz_eco");
		if (cannon > 0) {
			cannon--;
			for (int side = -1; side <= 1; side += 2) for (int i = 0; i < (eco ? 3 : 9); i++) {
				Flake f = new Flake();
				f.x = C.x + side * 9.5;
				f.y = C.y + 2;
				f.z = C.z + 5 * (RANDOM.nextInt(2) * 2 - 1);
				f.dx = -side * (0.1 + RANDOM.nextDouble() * 0.35);
				f.dy = 0.55 + RANDOM.nextDouble() * 0.45;
				f.dz = RANDOM.nextGaussian() * 0.12;
				f.spin = 0.2F + RANDOM.nextFloat() * 0.5F;
				f.turn = RANDOM.nextFloat() * 6;
				f.color = new int[] {GOLD, 0xFFF4EFE3, 0xFF8A5CFF, 0xFF4C7DFF, 0xFFFFD873}[RANDOM.nextInt(5)];
				FLAKES.add(f);
			}
		}
		FLAKES.removeIf(f -> f.age++ > 260 || f.y < C.y + 0.5);
		for (Flake f : FLAKES) {
			f.x += f.dx + Math.sin(f.age * 0.12 + f.turn) * 0.02;
			f.y += f.dy;
			f.z += f.dz;
			f.dx *= 0.96;
			f.dz *= 0.96;
			f.dy = Math.max(-0.055, f.dy * 0.95 - 0.02);
		}
	}

	/** Everything is off but the lamp above the host. */
	public static boolean lonely() {
		return QuizView.data().getCompoundOrEmpty("stage").getStringOr("spot", "").equals("host");
	}

	/** 0 to 1, smooth. */
	public static float bright() {
		return Mth.lerp(QuizView.partial(), oldBright, bright);
	}

	public static int color() {
		return Style.mix(oldColor, color, QuizView.partial());
	}

	/** How far the gates are open. */
	static float gates() {
		CompoundTag data = QuizView.data();
		float t = Math.clamp((QuizView.now() - data.getIntOr("gatesAt", -100)) / 50, 0, 1);
		return Style.easeInOut(data.getBooleanOr("gates", false) ? t : 1 - t);
	}

	static double lift() {
		CompoundTag lift = QuizView.data().getCompoundOrEmpty("lift");
		// The answer is only sent when something changes, so the way since then is counted from the clock of the show.
		float ago = lift.getIntOr("ago", 0) + QuizView.now() - QuizView.data().getIntOr("now", 0);
		double t = Math.clamp(ago / Math.max(1F, lift.getIntOr("ticks", 1)), 0, 1);
		return Mth.lerp(t * t * (3 - 2 * t), lift.getDoubleOr("from", 0), lift.getDoubleOr("to", 0));
	}

	// ------------------------------------------------------------------ drawing

	static void render(PoseStack pose, SubmitNodeCollector out, CameraRenderState state, float seconds) {
		Vec3 camera = state.pos;
		float time = QuizView.now();
		boolean eco = ClientMatch.settings.on("qz_eco");
		if (camera.z < Studio.Z + Studio.WALL - 6 || Math.abs(camera.x - C.x) > 44 || camera.z > Studio.Z + 44) return;
		int light = LightCoordsUtil.pack(15, 0);
		gate(pose, out, camera, light);
		platform(pose, out, camera, light);
		for (QuizView.Seat seat : QuizView.seats()) desk(pose, out, camera, seat, light, time, seconds);
		guests(pose, out, camera, light, time);
		Host.render(pose, out, camera, lonely() ? Mesh.GLOW : light, time);
		Crowd.render(pose, out, state, LightCoordsUtil.pack(12, 0), time);
		QuizScreen.render(pose, out, camera, seconds);
		sides(pose, out, camera, seconds);
		if (podium > 0) podium(pose, out, camera, light, time);
		floor(pose, out, camera, time);
		beams(pose, out, camera, time, eco);
		for (Mark m : MARKS) {
			float t = time - m.from, pulse = 1 + 0.12F * Mth.sin(t * 0.3F), a = Math.clamp((m.ticks - t) / 10, 0, 1) * Math.clamp(t / 5, 0, 1);
			World3D.ring(pose, out, camera, m.at, 0.9 * pulse, 1.25 * pulse, Style.alpha(m.color, 0.9F * a), Style.alpha(m.color, 0));
		}
		if (!FLAKES.isEmpty()) confetti(pose, out, camera);
	}

	/** Two halves behind the screen: one goes up behind the wall, one into the ground. */
	private static void gate(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int light) {
		float open = gates();
		if (open >= 0.999F) return;
		float half = (float) Studio.GATE_HEIGHT / 2 + 0.5F, way = open * (half + 0.2F);
		Vec3 at = C.add(0, 0, Studio.WALL - 1.5);
		Mesh.draw(pose, out, camera, at, 0, light, m -> {
			for (int part = 0; part < 2; part++) {
				float y0 = part == 0 ? -way : half + way, y1 = y0 + half;
				m.at();
				m.box(-16, y0, -0.4F, 16, y1, 0.4F, NAVY);
				for (int i = -4; i <= 4; i++) {
					m.box(i * 3.4F - 1.5F, y0 + 0.6F, 0.4F, i * 3.4F + 1.5F, y1 - 0.6F, 0.62F, i % 2 == 0 ? EDGE : 0xFF22356F);
				}
				float seam = part == 0 ? y1 : y0;
				m.box(-16, seam - 0.22F, 0.4F, 16, seam + 0.22F, 0.75F, GOLD);
				m.box(-16, seam - 0.06F, 0.75F, 16, seam + 0.06F, 0.8F, color(), Mesh.GLOW);
			}
		});
	}

	private static void platform(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int light) {
		float y = 1 + (float) lift(), r = (float) Studio.LIFT_RADIUS;
		int glow = color();
		Mesh.draw(pose, out, camera, C, 0, light, m -> {
			m.at();
			m.column(0, 0, y - 0.5F, y - 0.01F, r, r, 40, GOLD, light);
			m.column(0, 0, -11, y - 0.5F, 1.1F, 1.1F, 16, 0xFF8A90A0, light);
			m.ring(0, 0, y, 0, r - 0.35F, 40, 0xFF20242F, light);
			m.ring(0, 0, y + 0.005F, r - 0.35F, r, 40, 0xFFF1D489, light);
			m.ring(0, 0, y + 0.01F, r - 0.75F, r - 0.6F, 40, glow, Mesh.GLOW);
			// The sign of the show, seen from the desks: a ring with a short tail.
			m.ring(0, 0, y + 0.01F, 1.55F, 2.05F, 32, 0xFFE8B540, light);
			m.at().rotateY(0.785F);
			m.box(-0.25F, y, 1.3F, 0.25F, y + 0.02F, 2.7F, 0xFFE8B540);
		});
	}

	// ---- desks

	private static void desk(PoseStack pose, SubmitNodeCollector out, Vec3 camera, QuizView.Seat seat, int light, float time, float seconds) {
		Vec3 at = QuizView.desk(seat.index());
		float yaw = Studio.yawTo(at, C);
		float pressed = 100, buzzed = 100;
		if (PRESSED.containsKey(seat.index())) pressed = time - PRESSED.get(seat.index());
		if (BUZZED.containsKey(seat.index())) buzzed = time - BUZZED.get(seat.index());
		float down = pressed < 10 ? Mth.sin(Math.clamp(pressed / 10, 0, 1) * Mth.PI) : 0;
		boolean flash = buzzed < 60 && (int) (buzzed / 4) % 2 == 0;
		boolean ready = seat.asked() && !seat.done();
		float breathe = ready ? 0.65F + 0.35F * Mth.sin(time * 0.25F) : seat.done() ? 1 : 0.35F;
		int own = seat.online() ? seat.color() : 0xFF555A66, lit = Style.mix(0xFF101218, flash ? 0xFFFFFFFF : own, flash ? 1 : breathe);
		Mesh.draw(pose, out, camera, at, yaw, light, m -> {
			m.at();
			m.box(-1.05F, 0, -0.42F, 1.05F, 0.12F, 0.5F, GOLD);
			m.box(-0.95F, 0.12F, -0.36F, 0.95F, 0.98F, 0.4F, DARK);
			m.box(-1.2F, 0.98F, -0.5F, 1.2F, 1.06F, 0.58F, WHITE);
			m.box(-1.2F, 0.94F, 0.5F, 1.2F, 0.98F, 0.58F, GOLD);
			// Wings at the sides, leaning outwards, and the light in the colour of the candidate.
			for (int s = -1; s <= 1; s += 2) {
				m.at().translate(s * 1.02F, 0, 0).rotateZ(-s * 0.1F);
				m.box(-0.06F, 0.02F, -0.44F, 0.06F, 0.98F, 0.52F, EDGE);
				m.box(-0.07F, 0.1F, 0.52F, 0.07F, 0.94F, 0.56F, lit, Mesh.GLOW);
			}
			m.at();
			m.box(-0.95F, 0.12F, 0.4F, 0.95F, 0.16F, 0.46F, lit, Mesh.GLOW);
			// The buzzer.
			m.column(0, 0.12F, 1.06F, 1.12F, 0.36F, 0.33F, 20, GOLD, light);
			m.column(0, 0.12F, 1.12F, 1.17F, 0.29F, 0.29F, 20, 0xFF2A0B0B, light);
			int red = flash ? 0xFFFFE0D0 : ready ? Style.mix(0xFFC81E1E, 0xFFFF5A48, breathe) : 0xFFB01818;
			m.dome(0, 0.12F, 1.13F - 0.07F * down, 0.27F, 0.2F, 20, 5, red, flash || ready ? Mesh.GLOW : light);
			// A little lamp for "answered".
			m.column(0.85F, 0.1F, 1.06F, 1.13F, 0.07F, 0.05F, 10, seat.done() ? 0xFF6BE060 : 0xFF2C3040, seat.done() ? Mesh.GLOW : light);
		});
		front(pose, out, camera, seat, at, yaw, seconds, time);
		if (flash || buzzed < 60) {
			Vec3 top = at.add(0, 1.3, 0);
			World3D.flare(pose, out, camera, top, 1.6F * (1 - buzzed / 60), Style.alpha(0xFFFF6A50, 0.8F), 0x00FF3020);
		}
		if (JOKERS.containsKey(seat.index()) && time - JOKERS.get(seat.index()) < 40) {
			float t = (time - JOKERS.get(seat.index())) / 40;
			World3D.ring(pose, out, camera, at.add(0, 0.2 + 2.2 * t, 0), 1.3, 1.6, Style.alpha(GOLD, 1 - t), 0);
		}
	}

	/** Name, face and points on the front of the desk. */
	private static void front(PoseStack pose, SubmitNodeCollector out, Vec3 camera, QuizView.Seat seat, Vec3 desk, float yaw, float seconds, float time) {
		double rad = Math.toRadians(yaw);
		Vec3 at = desk.add(-Math.sin(rad) * 0.42, 0.57, Math.cos(rad) * 0.42);
		if (at.distanceToSqr(camera) > 45 * 45) return;
		Panel p = new Panel(at, yaw, 118, 48, 64, 0.006F);
		p.begin(pose, out, camera, seconds, 0);
		p.rect(0, 0, 118, 48, 0xFF0C0F1A, 0);
		p.rect(0, 0, 118, 1.5F, seat.color(), 1);
		face(p, seat, 4, 6, 20, 1);
		p.fitted(seat.title(), 28, 6, 1.2F, 86, seat.online() ? Style.WARM : Style.MUTED, 1);
		String label = seat.label().isEmpty() ? seat.gain() == 0 ? "" : (seat.gain() > 0 ? "+" : "") + seat.gain() : seat.label();
		if (!label.isEmpty()) p.fitted(QuizView.text(label), 28, 18, 0.9F, 86, seat.label().isEmpty() ? seat.gain() > 0 ? Style.GOOD : Style.BAD : Style.GOLD, 1);
		p.centered(Component.literal(Integer.toString(seat.points())), 59, 29, 2, Style.GOLD, 1);
		p.end();
	}

	/** The head of a candidate, with the second layer of the skin. */
	static void face(Panel p, QuizView.Seat seat, float x, float y, float size, int layer) {
		p.rect(x - 1, y - 1, size + 2, size + 2, seat.color(), layer);
		var skin = QuizView.skin(seat);
		int tint = seat.online() ? -1 : 0xFF606060;
		p.picture(skin, x, y, size, size, 8 / 64F, 8 / 64F, 16 / 64F, 16 / 64F, tint, layer + 1);
		p.picture(skin, x, y, size, size, 40 / 64F, 8 / 64F, 48 / 64F, 16 / 64F, tint, layer + 2);
	}

	/** Computer candidates have no body in the world. This is it. */
	private static void guests(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int light, float time) {
		Map<Integer, Integer> places = new HashMap<>();
		for (int[] p : winners()) places.put(p[0], p[1]);
		for (QuizView.Seat seat : QuizView.seats()) {
			if (seat.id() != null) continue;
			Vec3 at = QuizView.place(seat.index());
			float own = seat.index() * 1.7F;
			Integer place = places.get(seat.index());
			if (place != null) at = C.add(STEPS[place][0], 1 + STEPS[place][1], 0);
			Figures.Posture p = new Figures.Posture().reset(at, place != null ? 0 : Studio.yawTo(at, seat.asked() ? Studio.SCREEN : Host.at()), light);
			p.bodyPitch = 0.02F * Mth.sin(time * 0.06F + own);
			p.headPitch = 0.06F * Mth.sin(time * 0.05F + own) - (seat.asked() ? 0.15F : 0);
			p.headYaw = 0.12F * Mth.sin(time * 0.02F + own * 3);
			p.rightArm = p.leftArm = -0.12F + 0.04F * Mth.sin(time * 0.07F + own);
			float since = PRESSED.containsKey(seat.index()) ? time - PRESSED.get(seat.index()) : 100;
			if (since < 14) p.rightArm = -1.3F * Mth.sin(since / 14 * Mth.PI);
			if (place != null) {
				p.rightArm = -2.8F + 0.25F * Mth.sin(time * 0.4F);
				p.leftArm = place == 0 ? -2.8F - 0.25F * Mth.sin(time * 0.4F) : -0.3F;
				p.at = p.at.add(0, Math.max(0, Mth.sin(time * 0.4F)) * 0.15, 0);
			}
			Figures.draw(pose, out, QuizView.skin(seat), camera, List.of(p));
		}
	}

	// ---- award

	private static final double[][] STEPS = {{0, 3}, {-3, 2}, {3, 1}};

	private static List<int[]> winners() {
		List<int[]> list = new ArrayList<>();
		for (var t : QuizView.data().getCompoundOrEmpty("podium").getListOrEmpty("places")) t.asIntArray().filter(a -> a.length == 2).ifPresent(list::add);
		return list;
	}

	private static void podium(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int light, float time) {
		float up = Style.easeInOut(Mth.lerp(QuizView.partial(), oldPodium, podium));
		List<int[]> winners = winners();
		boolean first = winners.stream().anyMatch(w -> w[1] == 0);
		Mesh.draw(pose, out, camera, C.add(0, 1, 0), 0, light, m -> {
			for (int i = 0; i < 3; i++) {
				float x = (float) STEPS[i][0], h = (float) STEPS[i][1] * up;
				if (h < 0.05F) continue;
				int metal = new int[] {0xFFFFD25A, 0xFFDDE3EE, 0xFFD98A4E}[i];
				m.at();
				m.box(x - 1.49F, 0, -1.49F, x + 1.49F, h, 1.49F, i == 0 ? NAVY : EDGE);
				m.box(x - 1.52F, h - 0.14F, -1.52F, x + 1.52F, h + 0.005F, 1.52F, metal);
				m.box(x - 1.3F, 0.1F, 1.49F, x + 1.3F, 0.16F, 1.54F, color(), Mesh.GLOW);
			}
			if (!first) return;
			// The cup.
			m.at().translate(0, 0, 3.1F).rotateY(time * 0.03F);
			m.column(0, 0, 0, 0.7F, 0.5F, 0.42F, 24, DARK, light);
			m.column(0, 0, 0.7F, 0.78F, 0.46F, 0.46F, 24, GOLD, light);
			m.column(0, 0, 0.78F, 0.9F, 0.3F, 0.12F, 20, 0xFFFFD25A, light);
			m.column(0, 0, 0.9F, 1.12F, 0.07F, 0.07F, 12, 0xFFFFD25A, light);
			m.column(0, 0, 1.12F, 1.35F, 0.12F, 0.36F, 20, 0xFFFFD25A, light);
			m.column(0, 0, 1.35F, 1.75F, 0.36F, 0.42F, 20, 0xFFFFDC78, light);
			for (int s = -1; s <= 1; s += 2) {
				m.box(s * 0.62F - 0.05F, 1.3F, -0.05F, s * 0.62F + 0.05F, 1.66F, 0.05F, 0xFFFFD25A);
				m.box(Math.min(s * 0.38F, s * 0.66F), 1.6F, -0.05F, Math.max(s * 0.38F, s * 0.66F), 1.69F, 0.05F, 0xFFFFD25A);
				m.box(Math.min(s * 0.3F, s * 0.66F), 1.28F, -0.05F, Math.max(s * 0.3F, s * 0.66F), 1.36F, 0.05F, 0xFFFFD25A);
			}
		});
		for (int i = 0; i < 3; i++) {
			float h = (float) STEPS[i][1] * up;
			if (h < 0.5F) continue;
			Panel p = new Panel(C.add(STEPS[i][0], 1 + h / 2, 1.56), 0, 100, 60, 40, 0.01F);
			p.begin(pose, out, camera, 0, 0);
			p.centered(Component.literal(Integer.toString(i + 1)), 51, 12, Math.min(5, h * 3), 0xFFF4EFE3, 1);
			p.end();
		}
		if (first) World3D.flare(pose, out, camera, C.add(0, 2.5, 3.1), 1.7F + 0.15F * Mth.sin(time * 0.1F), 0x50FFD25A, 0x00FFD25A);
	}

	// ---- screens at the side

	private static void sides(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		List<QuizView.Seat> ranking = QuizView.ranking();
		for (int side = -1; side <= 1; side += 2) {
			Panel p = new Panel(C.add(side * 23.5, 24.6, Studio.WALL + 1.9), side * 14, 150, 118, 20, 0.02F);
			p.begin(pose, out, camera, seconds, 0);
			p.rect(-2, -2, 154, 122, GOLD, 0);
			p.rect(0, 0, 150, 118, 0xFF0A0E1C, 1);
			p.rect(0, 0, 150, 15, 0xFF17244F, 2);
			p.centered(Component.translatable("lockout.quiz.standings"), 75, 4, 1, Style.GOLD, 3);
			int from = side < 0 ? 0 : 6;
			boolean twice = ranking.size() <= 6;
			for (int i = 0; i < 6; i++) {
				int rank = twice ? i : from + i;
				if (rank >= ranking.size()) break;
				QuizView.Seat s = ranking.get(rank);
				float y = 19 + i * 16.4F;
				p.rect(3, y, 144, 14.5F, rank == 0 ? 0xFF2C2A20 : 0xFF141A2E, 2);
				p.rect(3, y, 2, 14.5F, s.color(), 3);
				p.centered(Component.literal(Integer.toString(rank + 1)), 13, y + 3.5F, 1, rank == 0 ? Style.GOLD : Style.MUTED, 3);
				face(p, s, 21, y + 2, 10.5F, 3);
				p.fitted(s.title(), 36, y + 3.5F, 1, 72, s.online() ? Style.WARM : Style.MUTED, 3);
				p.right(Component.literal(Integer.toString(s.points())), 143, y + 3.5F, 1, Style.GOLD, 3);
			}
			p.end();
		}
	}

	// ---- light

	private static void floor(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time) {
		int c = color();
		float b = 0.25F + 0.6F * bright();
		World3D.ring(pose, out, camera, C.add(0, 1.02, 0), 9.75, 10.4, Style.alpha(c, 0.1F * b), Style.alpha(c, 0.8F * b));
		// The time that is left runs around the stage.
		CompoundTag ask = QuizView.ask();
		int until = ask.getIntOr("until", 0), from = ask.getIntOr("at", 0);
		if (until > time && until > from && QuizView.seats().stream().anyMatch(QuizView.Seat::asked)) {
			float left = (until - time) / (until - from);
			int parts = 60;
			for (int i = 0; i < parts; i++) {
				if (i / (float) parts > left) break;
				double a = Math.PI - Math.PI * 2 * i / parts, e = Math.PI - Math.PI * 2 * (i + 0.75) / parts;
				int tone = until - time < 100 && (int) (time / 5) % 2 == 0 ? 0xFFFF5040 : c;
				World3D.glow(pose, out, camera, Studio.round(a, 9.75, 1.03), Studio.round(e, 9.75, 1.03), Studio.round(e, 9.2, 1.03), Studio.round(a, 9.2, 1.03), Style.alpha(tone, 0.9F), Style.alpha(tone, 0.5F));
			}
		}
	}

	/** Moving heads under the ceiling. Quiet while somebody thinks, all in the middle for a reveal. */
	private static void beams(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, boolean eco) {
		float b = bright();
		String music = QuizView.data().getStringOr("music", "talk");
		boolean calm = music.equals("think") || music.equals("silence"), wild = music.equals("opening") || music.equals("awards") || music.equals("finale") && b > 0.6F;
		// In front of the big screen the light only gets a word in when nobody has to read.
		float weak = QuizView.data().getCompoundOrEmpty("cam").getStringOr("shot", "").equals("screen") ? 0.4F : 1;
		int count = eco ? 6 : 12;
		int c = color();
		if (lonely()) {
			beam(pose, out, camera, Host.at().add(0.6, 22, -2), Host.at(), 1.7F, 0xFFFFEBC8, 0.3F);
			return;
		}
		for (int i = 0; i < count; i++) {
			double a = Math.PI * 2 * (i + 0.5) / count;
			Vec3 from = C.add(Math.sin(a) * 16.2, 25, 2 + Math.cos(a) * 16.2);
			double speed = wild ? 0.05 : 0.012, reach = calm ? 1.5 : wild ? 11 : 6;
			Vec3 to = C.add(Math.sin(time * speed + i * 2.1) * reach + Math.sin(a) * (calm ? 1 : 5), 1, Math.cos(time * speed * 0.8 + i * 1.3) * reach + Math.cos(a) * (calm ? 1 : 5));
			boolean warm = i % 3 == 0;
			beam(pose, out, camera, from, to, calm ? 1.1F : 1.5F, warm ? 0xFFFFE2B0 : c, ((calm ? 0.09F : 0.13F) + 0.07F * b) * weak);
		}
		// Whoever speaks stands in the light.
		if (b < 0.95F || QuizHud.speaking()) beam(pose, out, camera, C.add(-9, 25, 2), Host.at(), 1.5F, 0xFFFFEBC8, 0.17F);
	}

	private static void beam(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 from, Vec3 to, float width, int tone, float strength) {
		Vec3 way = to.subtract(from), side = way.cross(camera.subtract(from.add(way.scale(0.6)))).normalize();
		if (side.lengthSqr() < 0.5) return;
		int near = Style.alpha(tone, strength * 2.2F), far = Style.alpha(tone, strength * 0.25F), none = Style.alpha(tone, 0);
		// Bright in the middle, nothing at the edge.
		for (int s = -1; s <= 1; s += 2) {
			Vec3 a = from.add(side.scale(0.16 * s)), b = to.add(side.scale(width * s));
			light(pose, out, camera, from, a, b, to, near, none, none, far);
		}
		World3D.ring(pose, out, camera, to.add(0, 0.03, 0), 0, width, Style.alpha(tone, strength * 2), none);
		World3D.flare(pose, out, camera, from, 0.55F, Style.alpha(tone, 0.8F), none);
	}

	/** A quad with its own colour in every corner, visible from both sides. */
	private static void light(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.order(30).submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.lightning(), (p, buffer) -> {
			Vec3[] at = {a, b, c, d, d, c, b, a};
			int[] tones = {ca, cb, cc, cd, cd, cc, cb, ca};
			for (int i = 0; i < 8; i++) buffer.addVertex(p, (float) at[i].x, (float) at[i].y, (float) at[i].z).setColor(tones[i]);
		});
		pose.popPose();
	}

	private static void confetti(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		float t = QuizView.partial();
		Mesh.draw(pose, out, camera, C, 0, LightCoordsUtil.pack(15, 0), m -> {
			for (Flake f : FLAKES) {
				m.at().translate((float) (f.x + f.dx * t - C.x), (float) (f.y + f.dy * t - C.y), (float) (f.z + f.dz * t - C.z)).rotateY(f.turn).rotateX(f.turn + (f.age + t) * f.spin);
				m.box(-0.07F, -0.004F, -0.045F, 0.07F, 0.004F, 0.045F, f.color, Mesh.GLOW);
			}
		});
	}

	static boolean calm() {
		return ClientMatch.settings.get("qz_camera").equals("reduced") || dev.lockout.client.ClientOptions.get().calm();
	}

	static boolean seen(Vec3 at) {
		return CameraRig.shot() == null || at.distanceToSqr(CameraRig.shot().position()) > 1;
	}
}
