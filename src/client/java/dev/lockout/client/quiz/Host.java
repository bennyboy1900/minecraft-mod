package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.quiz.Studio;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Rainer Zufall. Where he should be and what he looks at comes from the server, how he gets there is his own business. */
final class Host {
	private static final Figures.Posture POSTURE = new Figures.Posture();
	private static final float P = 1 / 16F;
	private static double x = Double.NaN, z, oldX, oldZ;
	private static float yaw, oldYaw, head, oldHead, steps, oldSteps, pace, oldPace;
	/** 1 while the microphone is at his mouth. */
	private static float raised, oldRaised;

	private Host() {
	}

	static void clear() {
		x = Double.NaN;
	}

	static Vec3 at() {
		if (Double.isNaN(x)) return Studio.C.add(-6.5, 1, -13.2);
		float t = QuizView.partial();
		double px = Mth.lerp(t, oldX, x), pz = Mth.lerp(t, oldZ, z);
		return Studio.C.add(px, floor(px, pz), pz);
	}

	/** The stage and his own step are one block higher than the floor between the desks. */
	private static double floor(double x, double z) {
		double d = Math.hypot(x, z);
		return d < Studio.STAGE_RADIUS + 0.4 || z < -9.2 || d > 12.6 && d < 18 && z > -1 ? 1 : 0;
	}

	static void tick() {
		CompoundTag host = QuizView.data().getCompoundOrEmpty("host");
		double goalX = host.getDoubleOr("x", -6.5), goalZ = host.getDoubleOr("z", -13.2);
		if (Double.isNaN(x)) {
			x = goalX;
			z = goalZ;
			yaw = head = 0;
		}
		oldX = x;
		oldZ = z;
		oldYaw = yaw;
		oldHead = head;
		oldSteps = steps;
		oldPace = pace;
		oldRaised = raised;
		raised = Mth.approach(raised, QuizHud.speaking() ? 1 : 0, 0.2F);
		double dx = goalX - x, dz = goalZ - z, way = Math.hypot(dx, dz);
		float wanted;
		if (way > 0.06) {
			double speed = Math.min(way, way > 6 ? 0.17 : 0.125);
			x += dx / way * speed;
			z += dz / way * speed;
			// Around the platform in the middle, never across it.
			double d = Math.hypot(x, z);
			if (d < 5.9 && Math.hypot(goalX, goalZ) > 5.9) {
				if (d < 0.1) x = 0.1;
				double turn = Math.signum(x * dz - z * dx) * 0.03;
				double a = Math.atan2(x, z) - turn;
				x = Math.sin(a) * 5.9;
				z = Math.cos(a) * 5.9;
			}
			double mx = x - oldX, mz = z - oldZ;
			wanted = (float) Math.toDegrees(Math.atan2(-mx, mz));
			steps += (float) Math.hypot(mx, mz) * 2.6F;
			pace = Mth.approach(pace, 1, 0.15F);
		} else {
			wanted = look(host);
			pace = Mth.approach(pace, 0, 0.12F);
		}
		yaw += Mth.wrapDegrees(wanted - yaw) * 0.16F;
		// The head is always a little faster than the body.
		head += (Math.clamp(Mth.wrapDegrees(look(host) - yaw), -65, 65) - head) * 0.22F;
	}

	private static float look(CompoundTag host) {
		String look = host.getStringOr("look", "desks");
		Vec3 me = Studio.C.add(x, 1, z), to = switch (look) {
			case "screen" -> Studio.SCREEN.add(x < 0 ? 8 : -8, 0, 0);
			case "stage" -> Studio.C;
			case "gate" -> Studio.C.add(0, 0, Studio.WALL);
			default -> look.startsWith("desk:") ? QuizView.desk(Integer.parseInt(look.substring(5))) : Studio.C.add(3 * Math.sin(QuizView.now() * 0.008), 0, 14);
		};
		return Studio.yawTo(me, to);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int light, float time) {
		CompoundTag host = QuizView.data().getCompoundOrEmpty("host");
		float t = QuizView.partial();
		Figures.Posture p = POSTURE.reset(at(), Mth.rotLerp(t, oldYaw, yaw), light);
		p.size = 1.06F;
		float walk = Mth.lerp(t, oldPace, pace), step = Mth.sin(Mth.lerp(t, oldSteps, steps));
		boolean talks = QuizHud.speaking();
		p.headYaw = -(float) Math.toRadians(Mth.lerp(t, oldHead, head));
		p.rightLeg = step * 0.65F * walk;
		p.leftLeg = -step * 0.65F * walk;
		p.bodyPitch = 0.04F * walk + 0.015F * Mth.sin(time * 0.07F);
		p.at = p.at.add(0, Math.abs(step) * 0.04F * walk, 0);
		// Left: the cards, sometimes a glance at them. Right: the microphone.
		float glance = talks ? 0 : Math.max(0, Mth.sin(time * 0.021F) - 0.72F) * 3.5F;
		p.leftArm = -1.05F - 0.25F * glance;
		p.leftTurn = 0.45F;
		float gesture = talks ? 0.5F + 0.5F * Mth.sin(time * 0.16F) * Mth.sin(time * 0.043F + 1) : 0;
		if (talks) {
			p.leftArm = -0.9F - 0.75F * gesture;
			p.leftOut = 0.1F + 0.45F * gesture;
			p.headPitch = 0.09F * Mth.sin(time * 0.31F) * Mth.sin(time * 0.11F) - 0.04F;
			p.lean = 0.02F * Mth.sin(time * 0.05F);
		} else {
			p.headPitch = 0.45F * glance;
		}
		float up = Mth.lerp(t, oldRaised, raised);
		up = up * up * (3 - 2 * up);
		p.rightArm = Mth.lerp(up, -0.75F + step * 0.35F * walk, -1.42F);
		p.rightIn = Mth.lerp(up, 0.2F, 0.6F);
		float pointing = host.getStringOr("pose", "").equals("point") && walk < 0.4F ? Math.clamp(QuizView.since(host, "poseAt") / 8, 0, 1) * Math.clamp((70 - QuizView.since(host, "poseAt")) / 10, 0, 1) : 0;
		if (pointing > 0) {
			p.leftArm = Mth.lerp(pointing, p.leftArm, -1.9F);
			p.leftOut = Mth.lerp(pointing, p.leftOut, 0.55F);
			p.leftTurn = Mth.lerp(pointing, p.leftTurn, 0);
		}
		Figures.draw(pose, out, Figures.HOST, camera, List.of(p));
		Mesh.draw(pose, out, camera, p.at, p.yaw, light, m -> {
			float s = 0.9375F * p.size;
			m.at().scale(s).translate(0, 12 * P, 0).rotateX(p.bodyPitch).translate(-5 * P, 10 * P, 0).rotateZ(-p.rightOut).rotateY(p.rightIn).rotateX(p.rightArm).rotateY(p.rightTurn).translate(-P, -8.4F * P, 0).rotateX(1.3F);
			// The handle goes through the fist and comes out below it, the head leans towards the mouth.
			m.column(0, 0, -3.4F * P, 3.4F * P, 0.6F * P, 0.75F * P, 8, 0xFF16181D, light);
			m.column(0, 0, 3.3F * P, 4 * P, 1.1F * P, 1.1F * P, 8, 0xFFE8B93C, light);
			m.dome(0, 0, 4 * P, 1.15F * P, 1.8F * P, 8, 3, 0xFF9AA0AC, light);
			m.at().scale(s).translate(0, 12 * P, 0).rotateX(p.bodyPitch).translate(5 * P, 10 * P, 0).rotateZ(p.leftOut).rotateX(p.leftArm).rotateY(p.leftTurn).translate(P, -11 * P, 2.4F * P);
			for (int i = 0; i < 3; i++) m.box(-2.4F * P, (-1 + i * 0.35F) * P, (-0.4F + i * 0.3F) * P, 2.4F * P, (2.6F + i * 0.35F) * P, (-0.2F + i * 0.3F) * P, i == 1 ? 0xFFE8B93C : 0xFFF4EFE3);
			m.box(-1.6F * P, 0, 0.55F * P, 1.6F * P, 2.4F * P, 0.6F * P, 0xFF1C2A5E);
		});
	}
}
