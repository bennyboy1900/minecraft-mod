package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.events.Machine;
import dev.lockout.events.Stuff;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The machines out of the sky. The pictures come from tools/make_machines.py, which knows the same boxes. */
public final class MachineRenderer extends EntityRenderer<Machine, MachineRenderer.State> {
	public static final class State extends EntityRenderState {
		Machine.Kind kind;
		int doing, number, id;
		float yaw, time, shaken, angle;
		ItemStack price = ItemStack.EMPTY;
		List<ItemStack> things = List.of();
	}

	private static final Identifier VENDING = skin("vending"), PRESS = skin("press"), WHEEL = skin("wheel"), CUBE = skin("cube"), WHITE = Lockout.id("textures/event/white.png");
	private static final int[] FIELDS = {0xFFE5484D, 0xFFF7A928, 0xFF3E9BE9, 0xFF56B848, 0xFF9A5BD0, 0xFFF2D13B, 0xFF27AFA6, 0xFFEE6BA8, 0xFF4B62D6, 0xFFF07A35};
	private static final double MIDDLE = 3.72, RADIUS = 2.32;

	private final ModelPart vending = bake(128, 128, root -> {
		part(root, "body", 0, 0, -11, -40, -3, 22, 40, 11);
		part(root, "edge", 68, 0, -11, -33, -8, 2, 25, 5);
		part(root, "pad", 84, 0, 4, -33, -8, 7, 25, 5);
		part(root, "flap", 56, 54, -11, -8, -8, 22, 8, 5);
		part(root, "shelf_1", 0, 70, -9, -25, -7.5F, 13, 1, 4);
		part(root, "shelf_2", 0, 70, -9, -17, -7.5F, 13, 1, 4);
	}), sign = bake(128, 128, root -> part(root, "sign", 0, 54, -11, -40, -8, 22, 7, 5));
	private final ModelPart press = bake(256, 256, root -> {
		part(root, "top", 0, 0, -17, -52, -17, 34, 14, 34);
		part(root, "base", 0, 48, -17, -10, -17, 34, 10, 34);
		part(root, "hole", 0, 130, -12, -55, -12, 24, 3, 24);
		for (int i = 0; i < 4; i++) part(root, "pillar_" + i, 140, 0, i % 2 == 0 ? -17 : 12, -38, i < 2 ? -17 : 12, 5, 28, 5);
		part(root, "chute", 140, 80, -8, -8, -20, 16, 6, 6);
		part(root, "wall", 140, 100, -12, -38, 12, 24, 28, 3);
	}), stamp = bake(256, 256, root -> {
		part(root, "plate", 0, 96, -11.5F, -38, -11.5F, 23, 7, 23);
		part(root, "rod", 140, 40, -4, -57, -4, 8, 20, 8);
	}), lamp = bake(256, 256, root -> {
		part(root, "lamp_1", 200, 0, -16, -55, -16, 4, 3, 4);
		part(root, "lamp_2", 200, 0, 12, -55, -16, 4, 3, 4);
	});
	private final ModelPart stand = bake(256, 96, root -> {
		part(root, "base", 0, 0, -26, -5, -7, 52, 5, 14);
		part(root, "bar", 0, 24, -20, -14, 3, 40, 4, 4);
		root.addOrReplaceChild("leg_1", CubeListBuilder.create().texOffs(136, 0).addBox(-2.5F, 0, 3, 5, 62, 4), PartPose.offsetAndRotation(-2, -62, 0, 0, 0, 0.36F));
		root.addOrReplaceChild("leg_2", CubeListBuilder.create().texOffs(136, 0).addBox(-2.5F, 0, 3, 5, 62, 4), PartPose.offsetAndRotation(2, -62, 0, 0, 0, -0.36F));
	}), hub = bake(256, 96, root -> part(root, "hub", 160, 0, -5, -5, -5, 10, 10, 4));
	private final ModelPart cube = bake(64, 32, root -> part(root, "cube", 0, 0, -7, -14, -7, 14, 14, 14));

	public MachineRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0;
	}

	private static Identifier skin(String name) {
		return Lockout.id("textures/entity/machine_" + name + ".png");
	}

	private static ModelPart bake(int w, int h, Consumer<PartDefinition> build) {
		MeshDefinition mesh = new MeshDefinition();
		build.accept(mesh.getRoot());
		return LayerDefinition.create(mesh, w, h).bakeRoot();
	}

	private static void part(PartDefinition root, String name, int u, int v, float x, float y, float z, int w, int h, int d) {
		root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.ZERO);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Machine m, State s, float partial) {
		super.extractRenderState(m, s, partial);
		s.kind = m.kind();
		s.doing = m.state();
		s.number = m.number();
		s.id = m.getId();
		s.yaw = m.getYRot();
		s.time = m.tickCount + partial - m.since;
		s.shaken = m.tickCount + partial - m.knocked;
		s.price = m.price();
		s.angle = m.lastAngle;
		if (s.kind == Machine.Kind.WHEEL && s.doing == Machine.BUSY) s.angle = Machine.angle(m.lastAngle, m.number(), Math.min(s.time, Machine.SPIN));
		s.things = new ArrayList<>();
		if (s.kind == Machine.Kind.PRESS || s.kind == Machine.Kind.CUBE) for (String id : m.list()) s.things.add(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id))));
		if (s.kind == Machine.Kind.WHEEL) for (String n : m.list()) s.things.add(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(Machine.POOL.get(Integer.parseInt(n)).icon()))));
	}

	@Override
	protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(Machine m, float partial) {
		return m.getBoundingBox().inflate(1);
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
		// Every knock makes it sway on its feet.
		float shake = s.shaken < 12 ? (1 - s.shaken / 12) * Mth.sin(s.shaken * 2.1F) : 0;
		if (s.kind != Machine.Kind.WHEEL) {
			pose.rotate(Axis.ZP.rotationDegrees(shake * (s.kind == Machine.Kind.PRESS ? 1.2F : s.kind == Machine.Kind.CUBE ? 9 : 4)));
			pose.rotate(Axis.XP.rotationDegrees(shake * 1.5F));
		}
		if (s.doing == Machine.STUCK) pose.rotate(Axis.ZP.rotationDegrees(4));
		pose.pushPose();
		pose.scale(-1, -1, 1);
		switch (s.kind) {
			case VENDING -> vending(s, pose, out);
			case PRESS -> press(s, pose, out);
			case WHEEL -> out.submitModelPart(stand, pose, RenderTypes.entityCutout(WHEEL), s.lightCoords, OverlayTexture.NO_OVERLAY, null);
			default -> out.submitModelPart(cube, pose, RenderTypes.entityCutout(CUBE), s.lightCoords, OverlayTexture.NO_OVERLAY, null);
		}
		pose.popPose();
		switch (s.kind) {
			case VENDING -> goods(s, pose, out);
			case PRESS -> rubbish(s, pose, out);
			case WHEEL -> wheel(s, pose, out);
			default -> scraps(s, pose, out);
		}
		pose.popPose();
		super.submit(s, pose, out, camera);
	}

	// All further places are in blocks: x to the left of the machine, y up, minus z to the front.

	private static void item(PoseStack pose, SubmitNodeCollector out, ItemStack stack, double x, double y, double z, float size, float flat, Consumer<PoseStack> turn, int light) {
		ItemStackRenderState item = new ItemStackRenderState();
		Minecraft client = Minecraft.getInstance();
		client.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.GUI, client.level, null, 0);
		pose.pushPose();
		pose.translate(x, y, z);
		turn.accept(pose);
		// The front of an item looks to the south, the front of a machine to the north.
		pose.rotate(Axis.YP.rotationDegrees(180));
		pose.scale(size, size, size * flat);
		item.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	// ------------------------------------------------------------------ drinks

	private void vending(State s, PoseStack pose, SubmitNodeCollector out) {
		out.submitModelPart(vending, pose, RenderTypes.entityCutout(VENDING), s.lightCoords, OverlayTexture.NO_OVERLAY, null);
		// The sign flickers when something is stuck.
		boolean on = s.doing != Machine.STUCK || Mth.sin(s.ageInTicks * 1.3F) + Mth.sin(s.ageInTicks * 0.47F) > 0;
		out.submitModelPart(sign, pose, RenderTypes.entityCutout(VENDING), on ? LightCoordsUtil.FULL_BRIGHT : s.lightCoords, OverlayTexture.NO_OVERLAY, null);
	}

	private void goods(State s, PoseStack pose, SubmitNodeCollector out) {
		int light = LightCoordsUtil.FULL_BRIGHT;
		for (int row = 0; row < 3; row++) for (int k = 0; k < 4; k++) {
			boolean beer = (row + k) % 2 == 0;
			// The one that has been bought leans forward and drops.
			boolean goes = s.doing == Machine.BUSY && row == 1 && k == 1 + (s.number + 1) % 2 && s.time > 20, stuck = s.doing == Machine.STUCK && row == 1 && k == 1 + (s.number + 1) % 2;
			float fall = goes ? Math.min(1, (s.time - 20) / 12) : stuck ? 0.3F : 0;
			if (fall >= 1) continue;
			item(pose, out, new ItemStack(beer ? Stuff.BEER : Stuff.WHITE_MONSTER), 0.47 - k * 0.2, 1.72 - row * 0.5 - fall * fall * 0.7, -0.33 - Math.min(0.08, fall * 0.3), 0.34F, 0.6F, p -> p.rotate(Axis.XP.rotationDegrees(-fall * 70)), light);
		}
		// Glass
		pose.pushPose();
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(VENDING), (p, buffer) -> {
			float x0 = 9 / 16F, x1 = -4 / 16F, y0 = 8 / 16F, y1 = 33 / 16F, z = -7.7F / 16;
			corner(p, buffer, x0, y1, z, 0, 80 / 128F, -1, s.lightCoords);
			corner(p, buffer, x1, y1, z, 13 / 128F, 80 / 128F, -1, s.lightCoords);
			corner(p, buffer, x1, y0, z, 13 / 128F, 106 / 128F, -1, s.lightCoords);
			corner(p, buffer, x0, y0, z, 0, 106 / 128F, -1, s.lightCoords);
		});
		pose.popPose();
		if (s.price.isEmpty()) return;
		item(pose, out, s.price, -0.47, 1.82, -0.53, 0.3F, 0.15F, p -> {
		}, light);
		text(pose, out, Component.literal("× " + s.price.getCount()), -0.47, 1.6, -0.52, 0.014F, 0xFFFFE27A);
	}

	private static void text(PoseStack pose, SubmitNodeCollector out, Component text, double x, double y, double z, float size, int color) {
		pose.pushPose();
		pose.translate(x, y, z);
		pose.rotate(Axis.YP.rotationDegrees(180));
		pose.scale(size, -size, size);
		out.order(1).submitText(pose, -Minecraft.getInstance().font.width(text) / 2F, 0, text.getVisualOrderText(), false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
		pose.popPose();
	}

	// ------------------------------------------------------------------ rubbish

	/** 0 up, 1 all the way down. Three blows, each one deeper. */
	private static float stamped(float t) {
		float[] hits = {16, 34, 52};
		for (int i = 0; i < 3; i++) {
			float deep = 0.72F + i * 0.14F;
			if (t < hits[i]) {
				float to = (hits[i] - t) / 5, before = i == 0 ? 0.12F * Math.min(1, t / 8) : Math.max(0.15F, 0.72F + (i - 1) * 0.14F - (t - hits[i - 1]) * 0.05F);
				return to < 1 ? Mth.lerp((1 - to) * (1 - to), before, deep) : before;
			}
		}
		return t < 62 ? 1 : Math.max(0, 1 - (t - 62) / 18);
	}

	private void press(State s, PoseStack pose, SubmitNodeCollector out) {
		var type = RenderTypes.entityCutout(PRESS);
		out.submitModelPart(press, pose, type, s.lightCoords, OverlayTexture.NO_OVERLAY, null);
		boolean busy = s.doing == Machine.BUSY;
		pose.pushPose();
		pose.translate(0, (busy ? stamped(s.time) : 0) * 18.5F / 16, 0);
		out.submitModelPart(stamp, pose, type, s.lightCoords, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
		out.submitModelPart(lamp, pose, type, busy && (int) (s.time / 5) % 2 == 0 ? LightCoordsUtil.FULL_BRIGHT : s.lightCoords, OverlayTexture.NO_OVERLAY, null);
	}

	private void rubbish(State s, PoseStack pose, SubmitNodeCollector out) {
		boolean busy = s.doing == Machine.BUSY;
		float down = busy ? stamped(s.time) : 0;
		int n = s.things.size();
		// Ten little lamps in front show how much is missing.
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, buffer) -> {
			for (int i = 0; i < Machine.FILL; i++) {
				float x = (8.1F - i * 1.6F - 0.3F) / 16, y = 45.5F / 16, w = 1.1F / 16, h = 1.6F / 16;
				quad(p, buffer, x, y + h, x - w, y - h, -17.1F / 16, i < n ? busy ? 0xFFFF6A3C : 0xFF7CF05A : 0xFF3A4044, i < n ? LightCoordsUtil.FULL_BRIGHT : s.lightCoords);
			}
		});
		if (busy && s.time >= 62) return;
		RandomSource r = RandomSource.create(s.id * 31L);
		// What lies there gets lower with every blow.
		float tall = busy ? s.time > 52 ? 0.25F : s.time > 34 ? 0.45F : s.time > 16 ? 0.7F : 1 : 1;
		for (int i = 0; i < n; i++) {
			double a = i * 2.4, far = 0.1 + 0.36 * r.nextDouble();
			float yaw = r.nextFloat() * 360, lie = 65 + r.nextFloat() * 30;
			double y = 0.72 + i / 4 * 0.2 * tall + r.nextDouble() * 0.05;
			pose.pushPose();
			pose.translate(Math.cos(a) * far, Math.min(y, 0.68 + (1 - down) * 1.3), Math.sin(a) * far);
			pose.scale(1, tall, 1);
			item(pose, out, s.things.get(i), 0, 0, 0, 0.62F, 1, p -> {
				p.rotate(Axis.YP.rotationDegrees(yaw));
				p.rotate(Axis.XP.rotationDegrees(lie));
			}, s.lightCoords);
			pose.popPose();
		}
	}

	private void scraps(State s, PoseStack pose, SubmitNodeCollector out) {
		RandomSource r = RandomSource.create(s.id * 17L);
		for (int i = 0; i < s.things.size() * 2; i++) {
			int side = i % 5;
			double a = (r.nextDouble() - 0.5) * 0.44, b = (r.nextDouble() - 0.5) * 0.44;
			float turn = r.nextFloat() * 360;
			// Pressed into the four walls and the top.
			pose.pushPose();
			pose.translate(0, 0.4375, 0);
			if (side < 4) pose.rotate(Axis.YP.rotationDegrees(side * 90));
			else pose.rotate(Axis.XP.rotationDegrees(90));
			item(pose, out, s.things.get(i % s.things.size()), a, b, -0.437, 0.4F, 0.12F, p -> p.rotate(Axis.ZP.rotationDegrees(turn)), s.lightCoords);
			pose.popPose();
		}
	}

	// ------------------------------------------------------------------ luck

	private void wheel(State s, PoseStack pose, SubmitNodeCollector out) {
		float angle = s.angle, width = 360F / Machine.FIELDS;
		boolean busy = s.doing == Machine.BUSY;
		pose.pushPose();
		pose.translate(0, MIDDLE, 0);
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, buffer) -> {
			for (int i = 0; i < Machine.FIELDS; i++) {
				float from = angle + (i - 0.5F) * width;
				for (int k = 0; k < 6; k++) sector(p, buffer, from + k * width / 6, from + (k + 1) * width / 6, 0, RADIUS, -0.1, FIELDS[i % FIELDS.length], s.lightCoords, true);
				// Lighter towards the rim, and a white line between two fields.
				for (int k = 0; k < 6; k++) sector(p, buffer, from + k * width / 6, from + (k + 1) * width / 6, RADIUS * 0.86, RADIUS, -0.104, Style.mix(FIELDS[i % FIELDS.length], 0xFFFFFFFF, 0.28F), s.lightCoords, true);
				sector(p, buffer, from - 0.7F, from + 0.7F, 0.3, RADIUS, -0.108, 0xFFFFF6DE, s.lightCoords, true);
			}
			int round = 60;
			for (int i = 0; i < round; i++) {
				float a = i * 360F / round, b = (i + 1) * 360F / round;
				sector(p, buffer, a, b, RADIUS, RADIUS + 0.18, -0.16, 0xFFE2A92B, s.lightCoords, true);
				sector(p, buffer, a, b, 0, RADIUS + 0.18, 0.1, 0xFF6B3F22, s.lightCoords, false);
				rim(p, buffer, a, b, RADIUS + 0.18, -0.16, 0.1, 0xFFC08A1E, s.lightCoords, 1);
				rim(p, buffer, a, b, RADIUS, -0.16, -0.1, 0xFF9A6C14, s.lightCoords, -1);
			}
			// Pegs, one at each border.
			for (int i = 0; i < Machine.FIELDS; i++) {
				double a = Math.toRadians(angle + (i + 0.5F) * width);
				dot(p, buffer, -Math.sin(a) * (RADIUS + 0.09), Math.cos(a) * (RADIUS + 0.09), -0.24, 0.05F, 0xFFF4F4F4, s.lightCoords);
			}
		});
		// Bulbs run around while it turns and blink all together when it has stopped.
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, buffer) -> {
			for (int i = 0; i < 30; i++) {
				double a = Math.toRadians(i * 12);
				boolean on = busy ? (i + (int) (s.time * 0.5F)) % 3 == 0 : (i + (int) (s.ageInTicks / 12)) % 2 == 0;
				if (!busy && s.number != 0 && s.time < 50) on = (int) (s.time / 4) % 2 == 0;
				dot(p, buffer, -Math.sin(a) * (RADIUS + 0.09), Math.cos(a) * (RADIUS + 0.09), -0.175, 0.055F, on ? 0xFFFFF3B0 : 0xFF8A6420, on ? LightCoordsUtil.FULL_BRIGHT : s.lightCoords);
			}
			// The pointer is pushed aside by every peg and snaps back.
			float phase = Mth.positiveModulo((angle + width / 2) / width, 1), bend = phase < 0.22F ? 26 * (1 - phase / 0.22F) : phase > 0.93F ? 8 * (phase - 0.93F) / 0.07F : 0;
			if (!busy) bend = 0;
			double t = Math.toRadians(-bend), top = RADIUS + 0.42, c = Math.cos(t), q = Math.sin(t);
			double[][] tip = {{-0.17, 0}, {0.17, 0}, {0.02, -0.5}, {-0.02, -0.5}};
			for (int layer = 0; layer < 2; layer++) {
				float z = layer == 0 ? -0.27F : -0.28F;
				double k = layer == 0 ? 1.25 : 0.85;
				float[][] v = new float[4][];
				for (int i = 0; i < 4; i++) {
					double x = tip[i][0] * k, y = (tip[i][1] + 0.2) * k - 0.2;
					v[i] = new float[]{(float) (x * c - y * q), (float) (x * q + y * c + top)};
				}
				int color = layer == 0 ? 0xFF5E1414 : 0xFFF03A36;
				corner(p, buffer, v[1][0], v[1][1], z, 0.5F, 0.5F, color, s.lightCoords);
				corner(p, buffer, v[0][0], v[0][1], z, 0.5F, 0.5F, color, s.lightCoords);
				corner(p, buffer, v[3][0], v[3][1], z, 0.5F, 0.5F, color, s.lightCoords);
				corner(p, buffer, v[2][0], v[2][1], z, 0.5F, 0.5F, color, s.lightCoords);
			}
		});
		int won = !busy && s.number != 0 && s.time < 50 ? s.number >> 8 : -1;
		for (int i = 0; i < s.things.size(); i++) {
			float a = angle + i * width;
			double r = Math.toRadians(a);
			float big = i == won ? 0.86F + 0.14F * Mth.sin(s.time * 0.6F) : 0.72F;
			item(pose, out, s.things.get(i), -Math.sin(r) * RADIUS * 0.68, Math.cos(r) * RADIUS * 0.68, -0.16, big, 0.12F, p -> p.rotate(Axis.ZP.rotationDegrees(a)), LightCoordsUtil.FULL_BRIGHT);
		}
		pose.pushPose();
		pose.scale(-1, -1, 1);
		pose.rotate(Axis.ZP.rotationDegrees(-angle));
		out.submitModelPart(hub, pose, RenderTypes.entityCutout(WHEEL), s.lightCoords, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
		pose.popPose();
	}

	/** A piece of a ring. Degrees run clockwise from the top, seen from the front. */
	private static void sector(PoseStack.Pose p, VertexConsumer buffer, float from, float to, double inner, double outer, double z, int color, int light, boolean front) {
		double a = Math.toRadians(from), b = Math.toRadians(to);
		double[][] v = {{-Math.sin(a) * outer, Math.cos(a) * outer}, {-Math.sin(b) * outer, Math.cos(b) * outer}, {-Math.sin(b) * inner, Math.cos(b) * inner}, {-Math.sin(a) * inner, Math.cos(a) * inner}};
		for (int i = 0; i < 4; i++) {
			double[] at = v[front ? i : 3 - i];
			buffer.addVertex(p, (float) at[0], (float) at[1], (float) z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0.6F, front ? -0.8F : 0.8F);
		}
	}

	private static void rim(PoseStack.Pose p, VertexConsumer buffer, float from, float to, double r, double z0, double z1, int color, int light, int out) {
		double a = Math.toRadians(from), b = Math.toRadians(to);
		double[][] v = {{-Math.sin(a) * r, Math.cos(a) * r, z1}, {-Math.sin(b) * r, Math.cos(b) * r, z1}, {-Math.sin(b) * r, Math.cos(b) * r, z0}, {-Math.sin(a) * r, Math.cos(a) * r, z0}};
		for (int i = 0; i < 4; i++) {
			double[] at = v[out > 0 ? i : 3 - i];
			buffer.addVertex(p, (float) at[0], (float) at[1], (float) at[2]).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, (float) (-Math.sin(a) * out), (float) (Math.cos(a) * out), 0);
		}
	}

	/** A small round lamp out of two crossed squares. */
	private static void dot(PoseStack.Pose p, VertexConsumer buffer, double x, double y, double z, float r, int color, int light) {
		quad(p, buffer, (float) x + r, (float) y + r * 0.55F, (float) x - r, (float) y - r * 0.55F, (float) z, color, light);
		quad(p, buffer, (float) x + r * 0.55F, (float) y + r, (float) x - r * 0.55F, (float) y - r, (float) z - 0.002F, color, light);
	}

	private static void quad(PoseStack.Pose p, VertexConsumer buffer, float x0, float y1, float x1, float y0, float z, int color, int light) {
		corner(p, buffer, x0, y1, z, 0.5F, 0.5F, color, light);
		corner(p, buffer, x1, y1, z, 0.5F, 0.5F, color, light);
		corner(p, buffer, x1, y0, z, 0.5F, 0.5F, color, light);
		corner(p, buffer, x0, y0, z, 0.5F, 0.5F, color, light);
	}

	private static void corner(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float u, float v, int color, int light) {
		buffer.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0.6F, -0.8F);
	}
}
