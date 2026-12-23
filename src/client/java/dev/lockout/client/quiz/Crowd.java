package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.quiz.Studio;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The audience. Everybody hears the same thing and nobody reacts at the same moment. */
final class Crowd {
	private static final List<Studio.Seat> SEATS = Studio.seats();
	private static final Vec3 LOW = new Vec3(0, -0.24, 0);
	private static final int CHAIR = 0xFF232C4E, CHAIR_BACK = 0xFF2E3A68;
	private static final Map<Identifier, List<Figures.Posture>> GROUPS = new HashMap<>();
	private static final List<Figures.Posture> POOL = new ArrayList<>();
	private static String mood = "", last = "";
	private static float power;
	private static int age, length;

	private Crowd() {
	}

	static void react(String what, float strength) {
		last = age < length ? mood : "";
		mood = what;
		power = strength;
		age = 0;
		length = switch (what) {
			case "gasp" -> 34;
			case "laugh" -> 60;
			case "aww" -> 56;
			case "count" -> 64;
			case "wave" -> 110;
			case "stand" -> 260;
			case "cheer" -> 90;
			default -> 80;
		} + (int) (20 * strength);
		QuizSound.crowd(what, strength);
	}

	static void tick() {
		if (age < length) age++;
	}

	static void clear() {
		mood = "";
		length = 0;
	}

	/** Seats that are taken. The rest of the stands stays dark. */
	static int size() {
		int percent = ClientMatch.settings.getInt("qz_crowd");
		return SEATS.size() * percent / 100 * (ClientMatch.settings.on("qz_eco") ? 40 : 100) / 100;
	}

	private static float random(int person, int salt) {
		int h = (person * 73428767) ^ (salt * 912931);
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65536F;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, int light, float time) {
		int count = size();
		if (count == 0) return;
		GROUPS.values().forEach(List::clear);
		Vector3f view = new Vector3f(0, 0, -1).rotate(camera.orientation);
		List<Integer> seen = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			Studio.Seat seat = SEATS.get(i);
			double x = seat.at().x - camera.pos.x, y = seat.at().y + 1 - camera.pos.y, z = seat.at().z - camera.pos.z;
			double ahead = x * view.x + y * view.y + z * view.z, distance = Math.sqrt(x * x + y * y + z * z);
			if (distance > 3 && ahead < distance * 0.25) continue;
			seen.add(i);
			while (POOL.size() <= i) POOL.add(new Figures.Posture());
			Figures.Posture p = POOL.get(i).reset(seat.at(), seat.yaw(), light);
			p.detailed = distance < 26;
			pose(p, i, seat, time);
			GROUPS.computeIfAbsent(Figures.guest((int) (random(i, 5) * 1000)), k -> new ArrayList<>()).add(p);
		}
		Mesh.draw(pose, out, camera.pos, Vec3.ZERO.add(Studio.C), 0, light, m -> {
			for (int i : seen) {
				Studio.Seat seat = SEATS.get(i);
				m.at().translate((float) (seat.at().x - Studio.C.x), (float) (seat.at().y - Studio.C.y), (float) (seat.at().z - Studio.C.z)).rotateY((float) Math.toRadians(-seat.yaw()));
				m.box(-0.42F, 0, -0.42F, 0.42F, 0.4F, 0.3F, CHAIR);
				m.box(-0.42F, 0.4F, -0.5F, 0.42F, 1.05F, -0.36F, CHAIR_BACK);
			}
		});
		GROUPS.forEach((skin, people) -> Figures.draw(pose, out, skin, camera.pos, people));
	}

	private static void pose(Figures.Posture p, int i, Studio.Seat seat, float time) {
		float own = random(i, 1), tempo = 0.85F + 0.3F * random(i, 2);
		// Sitting, breathing, looking around now and then.
		float up = 0;
		p.rightLeg = p.leftLeg = -1.45F;
		p.rightArm = p.leftArm = -0.55F - 0.2F * own;
		p.rightTurn = -0.3F;
		p.leftTurn = 0.3F;
		p.headYaw = 0.25F * Mth.sin(time * 0.013F * tempo + own * 40) * Mth.sin(time * 0.031F + own * 90);
		p.headPitch = 0.05F * Mth.sin(time * 0.04F + own * 30) - 0.02F * seat.row();
		p.bodyPitch = 0.02F * Mth.sin(time * 0.06F + own * 20);
		if (length == 0) {
			p.at = p.at.add(LOW);
			return;
		}
		float delay = mood.equals("wave") ? (float) (seat.angle() + 112) * 0.26F + own * 3 : own * own * 16;
		float t = age + QuizView.partial() - delay, rest = length - 24 * random(i, 3) - delay;
		float w = Math.clamp(t / 6, 0, 1) * Math.clamp((rest - t) / 10, 0, 1);
		boolean joins = random(i, 4 + age / 1000) < 0.45F + 0.6F * power;
		if (w > 0 && joins) up = act(p, i, t, w, own, tempo);
		p.at = p.at.add(0, LOW.y * (1 - up), 0);
		p.rightLeg *= 1 - up;
		p.leftLeg *= 1 - up;
	}

	/** @return how far this person stands up, 0 to 1 */
	private static float act(Figures.Posture p, int i, float t, float w, float own, float tempo) {
		switch (mood) {
			case "cheer" -> {
				boolean stands = own < 0.25F + 0.5F * power;
				float swing = Mth.sin(t * 0.55F * tempo + own * 6);
				p.rightArm = Mth.lerp(w, p.rightArm, -2.7F + swing * 0.3F);
				p.leftArm = Mth.lerp(w, p.leftArm, random(i, 7) < 0.6F ? -2.7F - swing * 0.3F : -1);
				p.rightOut = p.leftOut = 0.25F * w;
				p.headPitch -= 0.15F * w;
				p.at = p.at.add(0, stands ? Math.max(0, swing) * 0.12F * w : 0, 0);
				return stands ? w : 0;
			}
			case "gasp" -> {
				p.rightArm = Mth.lerp(w, p.rightArm, -2.1F);
				p.leftArm = Mth.lerp(w, p.leftArm, own < 0.5F ? -2.1F : -0.6F);
				p.rightTurn = -0.6F;
				p.leftTurn = 0.6F;
				p.bodyPitch -= 0.16F * w;
				p.headPitch -= 0.1F * w;
				return 0;
			}
			case "laugh" -> {
				float shake = Mth.sin(t * 1.3F * tempo);
				p.bodyPitch += (0.22F + 0.09F * shake) * w;
				p.headPitch += (own < 0.5F ? -0.35F : 0.3F) * w + 0.06F * shake * w;
				p.rightArm = Mth.lerp(w, p.rightArm, -1.0F + 0.12F * shake);
				return 0;
			}
			case "aww" -> {
				p.headPitch += 0.42F * w;
				p.bodyPitch += 0.12F * w;
				if (own < 0.35F) {
					p.rightArm = Mth.lerp(w, p.rightArm, -2.3F);
					p.rightTurn = -0.7F;
				}
				p.headYaw = 0.2F * Mth.sin(t * 0.35F) * w;
				return 0;
			}
			case "count" -> {
				float beat = (float) Math.pow(Math.abs(Mth.sin((age + QuizView.partial() - own * 2) * Mth.PI / 20)), 3);
				p.rightArm = Mth.lerp(w, p.rightArm, -1.3F - 1.3F * beat);
				p.bodyPitch += 0.08F * beat * w;
				return 0;
			}
			case "wave" -> {
				float up = Mth.sin(Math.clamp(t / 22, 0, 1) * Mth.PI);
				p.rightArm = Mth.lerp(up, p.rightArm, -2.9F);
				p.leftArm = Mth.lerp(up, p.leftArm, -2.9F);
				return up;
			}
			default -> {
				float beat = Math.abs(Mth.sin(t * (0.75F + 0.2F * tempo) + own * 6));
				p.rightArm = Mth.lerp(w, p.rightArm, -1.35F);
				p.leftArm = Mth.lerp(w, p.leftArm, -1.35F);
				p.rightTurn = p.leftTurn = 0;
				p.rightOut = -(0.38F - 0.3F * beat) * w;
				p.leftOut = -(0.38F - 0.3F * beat) * w;
				p.headPitch -= 0.05F * w;
				return mood.equals("stand") ? w : own < 0.12F * power ? w : 0;
			}
		}
	}
}
