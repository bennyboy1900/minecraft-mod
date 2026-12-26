package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.events.CarView;
import dev.lockout.client.events.Glows;
import dev.lockout.client.events.HardwareView;
import dev.lockout.events.Boeller;
import dev.lockout.events.Corsa;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** The car with everything that moves on it. All numbers are pixels of the models from tools/make_boeller.py, whose middle is at 8, 8, 8. */
public final class CorsaRenderer extends EntityRenderer<Corsa, CorsaRenderer.State> {
	public static final class State extends EntityRenderState {
		float yaw, pitch, roll, sink, boot, door, wheels, steer, health;
		boolean runs, free, burnt, brakes, dark;
		int left;
		/** Only for the own eyes. */
		AvatarRenderState arms;
	}

	private static final Map<String, ItemStack> PARTS = new HashMap<>();

	public CorsaRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1.3F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Corsa car, State s, float partial) {
		super.extractRenderState(car, s, partial);
		s.yaw = car.steers() ? Mth.rotLerp(partial, car.yRotO, car.getYRot()) : car.getViewYRot(partial);
		s.pitch = Mth.lerp(partial, car.tiltBefore, car.tilt);
		s.roll = Mth.lerp(partial, car.rollBefore, car.roll);
		s.sink = Mth.lerp(partial, car.sinkBefore, car.sink);
		s.boot = Mth.lerp(partial, car.bootBefore, car.boot);
		s.door = Mth.lerp(partial, car.doorBefore, car.door);
		s.wheels = Mth.lerp(partial, car.wheelsBefore, car.wheels);
		s.steer = Mth.lerp(partial, car.steerBefore, car.steer);
		s.health = car.health();
		s.runs = car.runs();
		s.free = car.free();
		s.burnt = car.burnt();
		s.brakes = car.brakes();
		s.dark = LightCoordsUtil.sky(s.lightCoords) < 8 || car.level().isDarkOutside();
		s.left = 0;
		for (int i = 0; i < Corsa.GOODS.length; i++) if (car.has(i)) s.left |= 1 << i;
		s.arms = null;
		LocalPlayer own = Minecraft.getInstance().player;
		if (own != null && car.getFirstPassenger() == own && Minecraft.getInstance().options.getCameraType().isFirstPerson() && !own.isInvisible()) {
			s.arms = (AvatarRenderState) Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(own, partial);
		}
	}

	@Override
	protected AABB getBoundingBoxForCulling(Corsa car, float partial) {
		return car.getBoundingBox().inflate(3);
	}

	/** Scratched, dented or burnt out, whatever fits. */
	private static void draw(String name, State s, PoseStack pose, SubmitNodeCollector out) {
		int worse = s.burnt ? 3 : s.health < 0.4F ? 2 : s.health < 0.85F ? 1 : 0;
		draw(PARTS.computeIfAbsent(worse == 0 ? name : name + "_" + worse, n -> {
			ItemStack stack = new ItemStack(Items.STICK);
			stack.set(DataComponents.ITEM_MODEL, Lockout.id(n));
			return stack;
		}), pose, out, s.lightCoords);
	}

	private static void draw(ItemStack stack, PoseStack pose, SubmitNodeCollector out, int light) {
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState item = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.NONE, client.level, null, 0);
		item.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		float size = Corsa.SIZE, hurt = 1 - s.health;
		boolean total = s.health <= 0;
		if (s.arms != null) {
			pose.pushPose();
			pose.translate(0, s.sink, 0);
			pose.rotate(Axis.YP.rotationDegrees(-s.yaw));
			pose.rotate(Axis.XP.rotationDegrees(s.pitch));
			for (int side = -1; side <= 1; side += 2) HardwareView.limb(pose, out, s.lightCoords, s.arms, side > 0, new Vector3f(6.7F + side * 7.5F, 9, -3), CarView.grip(side, s.steer), new Vector3f(side, -0.4F, 0), 0.7F);
			pose.popPose();
		}
		pose.pushPose();
		pose.translate(0, s.sink, 0);
		pose.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
		pose.rotate(Axis.XP.rotationDegrees(-s.pitch));
		pose.scale(size, size, size);
		pose.translate(0, 0.5F, 0);
		// Burnt out it lies on its belly.
		if (s.burnt) pose.translate(0, -1.7F / 16, 0);
		else for (int i = 0; i < 4; i++) {
			pose.pushPose();
			boolean off = total && i == 0;
			pose.translate((i % 2 == 0 ? -7.8F : 7.8F) / 16, (off ? -6.6F : -5.1F) / 16, (i < 2 ? -12.6F : 11.4F) / 16);
			if (off) pose.translate(-2.5F / 16, 0, 0);
			if (i < 2) pose.rotate(Axis.YP.rotationDegrees(-s.steer));
			if (i == 0 && hurt > 0.4F) pose.rotate(Axis.ZP.rotationDegrees(off ? 72 : -26 * hurt));
			pose.rotate(Axis.XP.rotationDegrees(-s.wheels % 360));
			draw("corsa_wheel", s, pose, out);
			pose.popPose();
		}
		// The body leans on its springs, and where a wheel is missing it hangs down.
		turned(pose, 8, 3, 8, Axis.ZP.rotationDegrees(s.roll + (total && !s.burnt ? 4 : 0)), () -> {
			// The engine shakes all of it but the wheels.
			if (s.runs) pose.translate(0, (0.006F + 0.012F * hurt) * Mth.sin(s.ageInTicks * 2.6F), 0);
			draw("corsa", s, pose, out);
			// The front folds up a little more with every wall.
			turned(pose, 8, 4, -7, Axis.YP.rotationDegrees(9 * hurt).mul(Axis.XP.rotationDegrees(-11 * hurt)), () -> {
				pose.translate(0, 0, -15F / 16);
				pose.scale(1, 1 - 0.1F * hurt, 1 - 0.5F * hurt);
				pose.translate(0, 0, 15F / 16);
				draw("corsa_nose", s, pose, out);
			});
			float open = Math.clamp((hurt - 0.25F) / 0.6F, 0, 1);
			turned(pose, 8, 7.6F, 0.8F, Axis.XP.rotationDegrees(42 * open + (s.runs ? 2 * open * Mth.sin(s.ageInTicks * 1.3F) : 0)).mul(Axis.ZP.rotationDegrees(5 * open)), () -> draw("corsa_hood", s, pose, out));
			turned(pose, 4.3F, 8.8F, 3.7F, Axis.ZP.rotationDegrees(-s.steer * 1.7F), () -> draw("corsa_steer", s, pose, out));
			if (!s.burnt && !total) draw(hurt > 0.3F ? "corsa_cracked" : "corsa_screen", s, pose, out);
			float lid = Math.max(Style.easeInOut(s.boot), hurt > 0.5F ? 0.16F + (s.runs ? 0.03F * Mth.sin(s.ageInTicks * 0.9F) : 0) : 0);
			turned(pose, 8, 14.8F, 23.8F, Axis.XP.rotationDegrees(-78 * lid), () -> draw("corsa_lid", s, pose, out));
			float door = Math.max(Style.easeInOut(s.door), hurt > 0.65F ? 0.25F : 0);
			turned(pose, -0.6F, 8, 1.2F, Axis.YP.rotationDegrees(-62 * door), () -> draw("corsa_door", s, pose, out));
			for (int i = 0; i < Corsa.GOODS.length; i++) {
				if ((s.left & 1 << i) == 0) continue;
				float[] g = Corsa.GOODS[i];
				pose.pushPose();
				pose.translate((g[1] - 8) / 16, (g[2] - 8) / 16 + 0.5F * g[4], (g[3] - 8) / 16);
				pose.rotate(Axis.YP.rotationDegrees(g[5]));
				pose.scale(g[4], g[4], g[4]);
				draw(new ItemStack(Boeller.ALL.get((int) g[0])), pose, out, s.lightCoords);
				pose.popPose();
			}
			if (s.free && s.runs) lights(s, pose, out, hurt);
		});
		pose.popPose();
		super.submit(s, pose, out, camera);
	}

	/** One of the two front lamps does not survive for long. */
	private static void lights(State s, PoseStack pose, SubmitNodeCollector out, float hurt) {
		for (int side = -1; side <= 1; side += 2) {
			double x = side * 6 / 16.0;
			if (s.brakes) Glows.dot(pose, out, new Vec3(side * 7.8 / 16, -1.4 / 16, 18.9 / 16), 0.1F, 0xFFFF2A1C);
			if (side < 0 && hurt > 0.35F) continue;
			Vec3 from = new Vec3(x, -2.1 / 16, -19 / 16.0 + 0.3 * hurt);
			// Behind the wheel only the light on the road counts.
			if (s.arms == null) Glows.dot(pose, out, from, s.dark ? 0.34F : 0.12F, 0xD0FFF6DC);
			if (s.dark) World3D.lights(pose, out, Vec3.ZERO, to -> {
				for (int i = 0; i < 10; i++) {
					double a = i * Math.PI / 5, c = (i + 1) * Math.PI / 5;
					Vec3 end = new Vec3(0, -0.4, -5), u = new Vec3(Math.cos(a), Math.sin(a), 0), v = new Vec3(Math.cos(c), Math.sin(c), 0);
					to.quad(from.add(u.scale(0.1)), from.add(v.scale(0.1)), from.add(end).add(v.scale(1.2)), from.add(end).add(u.scale(1.2)), 0x2CFFF6DC, 0x00FFF6DC);
				}
			});
		}
	}

	private static void turned(PoseStack pose, float x, float y, float z, org.joml.Quaternionf turn, Runnable draw) {
		pose.pushPose();
		pose.translate((x - 8) / 16, (y - 8) / 16, (z - 8) / 16);
		pose.rotate(turn);
		pose.translate(-(x - 8) / 16, -(y - 8) / 16, -(z - 8) / 16);
		draw.run();
		pose.popPose();
	}
}
