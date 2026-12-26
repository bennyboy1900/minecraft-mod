package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.events.HardwareView;
import dev.lockout.client.events.RacerView;
import dev.lockout.events.Racer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A sports car with turning wheels, a body on springs, lamps, flames and everything the paint mirrors. */
public final class RacerRenderer extends EntityRenderer<Racer, RacerRenderer.State> {
	public static final class State extends EntityRenderState {
		Racer.Car car;
		int colour;
		float yaw, pitch, roll, sink, wheels, driven, steer, health, day, fire;
		boolean runs, burnt, brakes, boosts, dark;
		/** Only for the own eyes. */
		AvatarRenderState arms;
	}

	/** From here on nobody sees any more what is mirrored. */
	private static final double SHARP = 110;
	private static final Identifier WHITE = Lockout.id("textures/event/white.png");

	public RacerRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1.5F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Racer car, State s, float partial) {
		super.extractRenderState(car, s, partial);
		s.car = car.car();
		s.colour = car.colour();
		s.yaw = car.steers() ? Mth.rotLerp(partial, car.yRotO, car.getYRot()) : car.getViewYRot(partial);
		s.pitch = Mth.lerp(partial, car.tiltBefore + car.squatBefore, car.tilt + car.squat);
		s.roll = Mth.lerp(partial, car.rollBefore, car.roll);
		s.sink = Mth.lerp(partial, car.sinkBefore, car.sink);
		s.wheels = Mth.lerp(partial, car.wheelsBefore, car.wheels);
		s.driven = Mth.lerp(partial, car.drivenBefore, car.driven);
		s.steer = Mth.lerp(partial, car.steerBefore, car.steer);
		s.health = car.health();
		s.runs = car.runs();
		s.burnt = car.burnt();
		s.brakes = car.brakes();
		s.boosts = car.boosts();
		s.fire = RacerView.fire(car, partial);
		int sky = LightCoordsUtil.sky(s.lightCoords);
		s.dark = sky < 8 || car.level().isDarkOutside();
		s.day = car.level().isDarkOutside() ? 0 : sky / 15F;
		if (s.distanceToCameraSq < SHARP * SHARP) Mirror.look(car.getPosition(partial), s.distanceToCameraSq);
		s.arms = null;
		LocalPlayer own = Minecraft.getInstance().player;
		if (own != null && car.getFirstPassenger() == own && RacerView.inside() && !own.isInvisible()) s.arms = (AvatarRenderState) Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(own, partial);
	}

	@Override
	protected AABB getBoundingBoxForCulling(Racer car, float partial) {
		return car.getBoundingBox().inflate(3.2);
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		RacerModel model = RacerModel.of(s.car);
		RacerModel.Plan plan = model.plan;
		float hurt = s.burnt ? 1 : 1 - s.health, soot = s.burnt ? 1 : 0;
		Identifier paint = RacerModel.paint(s.car, s.colour);
		boolean near = s.distanceToCameraSq < 70 * 70;
		if (s.arms != null) {
			pose.pushPose();
			pose.translate(0, s.sink, 0);
			pose.rotate(Axis.YP.rotationDegrees(-s.yaw));
			pose.rotate(Axis.XP.rotationDegrees(s.pitch));
			for (int side = -1; side <= 1; side += 2) {
				Vector3f grip = RacerView.grip(s.car, side, s.steer);
				HardwareView.limb(pose, out, s.lightCoords, s.arms, side > 0, new Vector3f(plan.seat()[0] * 16 + side * 6.5F, (float) s.car.roof * 16 - 10, plan.seat()[2] * 16 + 1), grip, new Vector3f(side, -0.5F, 0), 0.62F);
			}
			pose.popPose();
		}
		pose.pushPose();
		Matrix4f world = new Matrix4f().translate((float) (s.x - camera.pos.x), (float) (s.y - camera.pos.y), (float) (s.z - camera.pos.z));
		move(pose, world, m -> m.translate(0, s.sink, 0).rotate(Axis.YP.rotationDegrees(-s.yaw)).rotate(Axis.XP.rotationDegrees(s.pitch)));
		if (s.burnt) pose.translate(0, -0.2F, 0);
		// Wheels stay on the road while the body leans on its springs.
		for (int i = 0; i < 4; i++) {
			int axle = i / 2;
			float side = i % 2 == 0 ? 1 : -1;
			pose.pushPose();
			Matrix4f here = new Matrix4f(world);
			move(pose, here, m -> {
				m.translate(side * plan.track()[axle], plan.radius()[axle], plan.axles()[axle]);
				if (axle == 0) m.rotate(Axis.YP.rotationDegrees(-s.steer));
				if (side < 0) m.rotate(Axis.YP.rotationDegrees(180));
			});
			// The caliper does not turn with the wheel.
			part(model, axle == 0 ? RacerModel.Part.CALIPER_FRONT : RacerModel.Part.CALIPER_REAR, paint, s, pose, out, here, false, 0, soot);
			float turn = (axle == 0 ? s.wheels : s.driven) % 360 * side;
			move(pose, here, m -> m.rotate(Axis.XP.rotationDegrees(turn)));
			part(model, axle == 0 ? RacerModel.Part.FRONT : RacerModel.Part.REAR, paint, s, pose, out, here, near, 0, soot);
			pose.popPose();
		}
		move(pose, world, m -> m.translate(0, 0.3F, 0).rotate(Axis.ZP.rotationDegrees(-s.roll)).translate(0, s.runs ? -0.3F + 0.004F * Mth.sin(s.ageInTicks * 2.9F) : -0.3F, 0));
		part(model, RacerModel.Part.BODY, paint, s, pose, out, world, near, hurt, soot);
		if (near) {
			pose.pushPose();
			float[] w = plan.wheel();
			Matrix4f here = new Matrix4f(world);
			move(pose, here, m -> m.translate(w[0], w[1], w[2]).rotate(Axis.XP.rotationDegrees(RacerView.RAKE)).rotate(Axis.ZP.rotationDegrees(s.steer * 2.6F)));
			part(model, RacerModel.Part.STEER, paint, s, pose, out, here, false, 0, soot);
			pose.popPose();
		}
		if (!s.burnt) {
			int back = s.brakes ? 0xFFFFFFFF : s.runs ? 0xFFC8C8C8 : 0xFF787878;
			var glow = RenderTypes.entityCutout(RacerModel.glow(s.car));
			if (s.runs) out.submitCustomGeometry(pose, glow, (p, b) -> model.lamps(RacerModel.HEAD, p, b, -1, hurt));
			if (s.runs || s.dark) out.submitCustomGeometry(pose, glow, (p, b) -> model.lamps(RacerModel.TAIL, p, b, back, hurt));
			if (s.runs) lights(s, plan, pose, out, hurt);
			if (s.fire > 0 || s.boosts) flames(s, plan, pose, out);
		}
		part(model, RacerModel.Part.GLASS, paint, s, pose, out, world, near, hurt, soot);
		pose.popPose();
		super.submit(s, pose, out, camera);
	}

	/** The same step for the picture and for the calculation of what is mirrored. */
	private static void move(PoseStack pose, Matrix4f world, java.util.function.Consumer<Matrix4f> step) {
		Matrix4f m = new Matrix4f();
		step.accept(m);
		world.mul(m);
		pose.mulPose(m);
	}

	private static void part(RacerModel model, RacerModel.Part part, Identifier paint, State s, PoseStack pose, SubmitNodeCollector out, Matrix4f world, boolean shines, float hurt, float soot) {
		int light = s.lightCoords;
		boolean glass = part == RacerModel.Part.GLASS;
		// From inside, windows are only in the way when they mirror.
		if (s.distanceToCameraSq < SHARP * SHARP && (glass ? Mirror.windows() && s.arms == null : Mirror.works())) {
			out.order(glass ? 2 : 0).submitCustomGeometry(pose, glass ? Mirror.window(paint) : Mirror.paint(paint), (p, b) -> model.polished(part, p, b, light, hurt, soot));
			return;
		}
		out.order(glass ? 2 : 0).submitCustomGeometry(pose, glass ? RenderTypes.entityTranslucentCull(paint) : RenderTypes.entityCutoutCull(paint), (p, b) -> model.draw(part, p, b, light, hurt, soot));
		if (!shines || soot > 0 || s.arms != null && glass) return;
		Matrix4f at = new Matrix4f(world);
		float day = s.day;
		out.order(glass ? 3 : 1).submitCustomGeometry(pose, RenderTypes.entityTranslucentCull(WHITE), (p, b) -> model.shine(part, p, b, at, light, day, hurt));
	}

	private static void lights(State s, RacerModel.Plan plan, PoseStack pose, SubmitNodeCollector out, float hurt) {
		World3D.lights(pose, out, Vec3.ZERO, to -> {
			for (int side = -1; side <= 1; side += 2) {
				float[] f = plan.lamps()[0], r = plan.lamps()[1];
				if (s.brakes) halo(to, new Vec3(side * r[0], r[1], r[2] - 0.06), s.dark ? 0.5 : 0.28, 0xB0FF2A1C);
				if (side < 0 && hurt > 0.5F) continue;
				Vec3 from = new Vec3(side * f[0], f[1], f[2] + 0.05 - 0.3 * hurt);
				if (s.arms == null) halo(to, from, s.dark ? 0.6 : 0.2, s.dark ? 0xD0F4F8FF : 0x60F4F8FF);
				if (!s.dark) continue;
				// Three cones inside each other, so that no edge can be seen.
				for (int shell = 1; shell <= 3; shell++) {
					double wide = shell * 0.55;
					for (int i = 0; i < 12; i++) {
						double a = i * Math.PI / 6, c = (i + 1) * Math.PI / 6;
						Vec3 end = new Vec3(0, -0.5, 7), u = new Vec3(Math.cos(a), Math.sin(a) * 0.5, 0), v = new Vec3(Math.cos(c), Math.sin(c) * 0.5, 0);
						to.quad(from.add(u.scale(0.07)), from.add(v.scale(0.07)), from.add(end).add(v.scale(wide)), from.add(end).add(u.scale(wide)), 0x0CF4F8FF, 0x00F4F8FF);
					}
				}
				// What they light up on the road.
				Vec3 bright = new Vec3(side * f[0] * 1.1, 0.04, f[2] + 3.2);
				for (int i = 0; i < 20; i++) {
					double a = i * Math.PI / 10, c = (i + 1) * Math.PI / 10;
					Vec3 u = pool(bright, a), v = pool(bright, c), near = bright.lerp(u, 0.55), next = bright.lerp(v, 0.55);
					to.quad(bright, bright, next, near, 0x60F4F8FF, 0x4CF4F8FF);
					to.quad(near, next, v, u, 0x4CF4F8FF, 0x00F4F8FF);
				}
			}
		});
	}

	/** Short towards the car and long away from it. */
	private static Vec3 pool(Vec3 middle, double turn) {
		double z = Math.sin(turn);
		return middle.add(Math.cos(turn) * (3 + 3.4 * Math.max(0, z)), 0, z * (z > 0 ? 18 : 2.9));
	}

	private static void halo(World3D.Lights to, Vec3 at, double size, int colour) {
		for (int i = 0; i < 12; i++) {
			double a = i * Math.PI / 6, c = (i + 1) * Math.PI / 6;
			to.quad(at, at, at.add(Math.cos(c) * size, Math.sin(c) * size, 0), at.add(Math.cos(a) * size, Math.sin(a) * size, 0), colour, colour & 0xFFFFFF);
		}
	}

	/** Orange for a moment after a gear change, blue and long with nitro. */
	private static void flames(State s, RacerModel.Plan plan, PoseStack pose, SubmitNodeCollector out) {
		float flicker = 0.75F + 0.25F * Mth.sin(s.ageInTicks * 5.3F) * Mth.sin(s.ageInTicks * 3.1F + 1);
		float longer = (s.boosts ? 1.25F : 0.65F * s.fire) * flicker, wide = s.boosts ? 0.085F : 0.075F;
		int inner = s.boosts ? 0xF0C8E8FF : 0xF0FFE9A8, middle = s.boosts ? 0xC03A8CFF : 0xC0FF8A24, end = s.boosts ? 0x002A3CFF : 0x00FF3010;
		World3D.lights(pose, out, Vec3.ZERO, to -> {
			for (float[] pipe : plan.pipes()) {
				Vec3 at = new Vec3(pipe[0], pipe[1], pipe[2]);
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4, c = (i + 1) * Math.PI / 4;
					Vec3 u = new Vec3(Math.cos(a), Math.sin(a), 0).scale(wide), v = new Vec3(Math.cos(c), Math.sin(c), 0).scale(wide);
					Vec3 belly = at.add(0, 0, -longer * 0.3), tip = at.add(0, 0.03, -longer);
					to.quad(at.add(u.scale(0.6)), at.add(v.scale(0.6)), belly.add(v), belly.add(u), inner, middle);
					to.quad(belly.add(u), belly.add(v), tip, tip, middle, end);
				}
			}
		});
	}
}
