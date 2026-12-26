package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.events.Boeller;
import dev.lockout.events.Corsa;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** The car with everything that moves on it. All numbers are pixels of the models from tools/make_boeller.py, whose middle is at 8, 8, 8. */
public final class CorsaRenderer extends EntityRenderer<Corsa, CorsaRenderer.State> {
	public static final class State extends EntityRenderState {
		float yaw, pitch, boot, door, wheels;
		boolean runs;
	}

	/** What lies in the boot: which one, where, how big, turned how far, and whether it lies on its side. */
	private static final float[][] GOODS = {{4, 4.4F, 19.6F, 0.4F, 172, 0}, {3, 9.4F, 19.4F, 0.42F, 188, 0}, {2, 13.4F, 19.8F, 0.4F, 180, 0}, {1, 12.6F, 23.2F, 0.4F, 170, 0}, {1, 9.8F, 23.4F, 0.4F, 200, 0},
			{0, 6.8F, 23.6F, 0.4F, 180, 0}, {0, 4.7F, 23.3F, 0.4F, 150, 0}, {0, 2.6F, 23.7F, 0.4F, 195, 0}};

	private ItemStack body, lid, door, wheel;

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
		s.yaw = car.getViewYRot(partial);
		s.pitch = car.getViewXRot(partial);
		s.boot = Mth.lerp(partial, car.bootBefore, car.boot);
		s.door = Mth.lerp(partial, car.doorBefore, car.door);
		s.wheels = Mth.lerp(partial, car.wheelsBefore, car.wheels);
		s.runs = car.runs();
	}

	@Override
	protected AABB getBoundingBoxForCulling(Corsa car, float partial) {
		return car.getBoundingBox().inflate(2);
	}

	private static ItemStack model(String name) {
		ItemStack stack = new ItemStack(Items.STICK);
		stack.set(DataComponents.ITEM_MODEL, Lockout.id(name));
		return stack;
	}

	private static void draw(ItemStack stack, PoseStack pose, SubmitNodeCollector out, int light) {
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState item = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.NONE, client.level, null, 0);
		item.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		if (body == null) {
			body = model("corsa");
			lid = model("corsa_lid");
			door = model("corsa_door");
			wheel = model("corsa_wheel");
		}
		float size = Corsa.SIZE;
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
		pose.rotate(Axis.XP.rotationDegrees(-s.pitch));
		pose.scale(size, size, size);
		pose.translate(0, 0.5F, 0);
		for (int i = 0; i < 4; i++) {
			pose.pushPose();
			pose.translate((i % 2 == 0 ? -6.9F : 6.9F) / 16, -5.1F / 16, (i < 2 ? -12.6F : 11.4F) / 16);
			pose.rotate(Axis.XP.rotationDegrees(-s.wheels % 360));
			draw(wheel, pose, out, s.lightCoords);
			pose.popPose();
		}
		// The engine shakes all of it but the wheels.
		if (s.runs) pose.translate(0, 0.006F * Mth.sin(s.ageInTicks * 2.6F), 0);
		draw(body, pose, out, s.lightCoords);
		turned(pose, 8, 14.8F, 23.8F, Axis.XP.rotationDegrees(-78 * Style.easeInOut(s.boot)), () -> draw(lid, pose, out, s.lightCoords));
		turned(pose, -0.6F, 8, 1.2F, Axis.YP.rotationDegrees(-62 * Style.easeInOut(s.door)), () -> draw(door, pose, out, s.lightCoords));
		for (float[] g : GOODS) {
			pose.pushPose();
			// They stand on the floor of the boot.
			pose.translate((g[1] - 8) / 16, (4.9F - 8) / 16 + 0.5F * g[3], (g[2] - 8) / 16);
			pose.rotate(Axis.YP.rotationDegrees(g[4]));
			pose.scale(g[3], g[3], g[3]);
			draw(new ItemStack(Boeller.ALL.get((int) g[0])), pose, out, s.lightCoords);
			pose.popPose();
		}
		pose.popPose();
		super.submit(s, pose, out, camera);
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
