package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.DoenerScreen;
import dev.lockout.events.Boeller;
import dev.lockout.events.Decor;
import dev.lockout.events.Doener;
import dev.lockout.events.Stuff;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything about the döner on the screen: how it is eaten, what falls out of it, what stays in the face, and the stand it comes from. */
public final class FeastView {
	/** Same clock as on the server. */
	private static final int FALL = 30;
	private static final float SPIT = 1.35F;
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Identifier[] STAINS = {stain("herb"), stain("garlic"), stain("hot")};
	private static final int[] SAUCES = {0xDDE8B0, 0xF6F0DC, 0xDB3E1C};

	/** @param stains one bit for each sauce, @param eats ticks since the first bite began, below 0 if not, @param lit share of the fuse that is gone, below 0 without one */
	private record Look(int stains, float faded, float belly, float eats, float lit, boolean left, boolean carries, boolean carriesLeft) {
	}

	private static final class Crumb {
		final int colour;
		final float w, h, d, turn;
		final boolean wet;
		Vec3 at, last, speed;
		float tilt;
		int age, down = -1;
		/** Runs in threads while it flies, and splashes when it lands. */
		boolean runny;

		Crumb(Vec3 at, Vec3 speed, int colour, float w, float h, float d, boolean wet) {
			this.at = last = at;
			this.speed = speed;
			this.colour = colour;
			this.w = w;
			this.h = h;
			this.d = d;
			this.wet = wet;
			turn = RANDOM.nextFloat() * 360;
			tilt = RANDOM.nextFloat() * 90;
		}
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:feast");
	private static final List<Crumb> CRUMBS = new ArrayList<>(), SPLASHES = new ArrayList<>();
	/** The last bite of everybody that has already left crumbs. */
	private static final Map<Integer, Integer> BITTEN = new HashMap<>();
	private static ItemStack spit, grill;

	private FeastView() {
	}

	private static Identifier stain(String name) {
		return Lockout.id("textures/entity/stain_" + name + ".png");
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Face(avatar));
		});
	}

	static void clear() {
		CRUMBS.clear();
		BITTEN.clear();
	}

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("doener_menu")) return false;
		DoenerScreen.open(tag);
		return true;
	}

	private static CompoundTag all(String what) {
		return ClientMatch.present && ClientMatch.isEvents() ? ClientMatch.raw.getCompoundOrEmpty("events").getCompoundOrEmpty(what) : new CompoundTag();
	}

	/** Sauce on the fingers makes a fuse burn faster. */
	public static boolean greasy(LivingEntity entity) {
		int[] stain = all("stains").getIntArray(Integer.toString(entity.getId())).orElse(null);
		return stain != null && EventView.now() < stain[1];
	}

	/** How far the fuse in the hand has burnt down, or below 0. */
	public static float lit(LivingEntity e, float partial) {
		if (e == null || !e.isUsingItem() || !(e.getUseItem().getItem() instanceof Boeller b)) return -1;
		return Math.min(1, e.getTicksUsingItem(partial) / Boeller.fuse(b.kind, greasy(e)));
	}

	// ------------------------------------------------------------------ bodies

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player player) || !(state instanceof AvatarRenderState body)) return;
		String id = Integer.toString(player.getId());
		int[] stain = all("stains").getIntArray(id).orElse(null), belly = all("bellies").getIntArray(id).orElse(null);
		float now = EventView.now(), partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float faded = stain == null ? 0 : Math.clamp((stain[1] - now) / 200, 0, 1), full = 0;
		if (belly != null) full = (belly[0] - 1) / 4F * Style.easeInOut((now - belly[1]) / 14) * Style.easeInOut((belly[2] - now) / 80);
		float eats = player.isUsingItem() && player.getUseItem().is(Stuff.DOENER) ? player.getTicksUsingItem(partial) : -1, lit = lit(player, partial);
		boolean left = (player.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.LEFT);
		boolean main = carried(player.getMainHandItem()), other = carried(player.getOffhandItem()), lefty = player.getMainArm() == HumanoidArm.LEFT;
		state.setData(LOOK, faded <= 0 && full <= 0 && eats < 0 && lit < 0 && !main && !other ? null : new Look(stain == null ? 0 : stain[0], faded, full, eats, lit, left, lefty ? other : main, lefty ? main : other));
	}

	private static boolean carried(ItemStack stack) {
		return stack.is(Stuff.DOENER) || stack.getItem() instanceof Boeller;
	}

	/** 0 to 1 around every bite. */
	private static float bite(float t) {
		float best = 0;
		for (int b : Doener.BITES) best = Math.max(best, 1 - Math.abs(t - b) / 5);
		return Style.easeInOut(best);
	}

	/** Both hands at the mouth, and an arm that shakes more and more. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel player)) return;
		Look look = body.getData(LOOK);
		if (look == null) return;
		if (look.belly > 0) {
			// The jacket hangs on the body and grows with it.
			player.body.zScale *= 1 + 1.05F * look.belly;
			player.body.xScale *= 1 + 0.22F * look.belly;
			player.rightArm.x -= 0.9F * look.belly;
			player.leftArm.x += 0.9F * look.belly;
		}
		// Upright, or everything falls out.
		if (look.carries) turn(player.rightArm, 0.85F, -1.25F, -0.1F, 0);
		if (look.carriesLeft) turn(player.leftArm, 0.85F, -1.25F, 0.1F, 0);
		if (look.eats >= 0) {
			float in = Style.easeInOut(look.eats / 7) * Style.easeInOut((Stuff.DOENER.ticks - look.eats) / 6), bite = bite(look.eats), chew = Mth.sin(look.eats * 1.5F) * 0.03F;
			float up = -1.42F - 0.2F * bite + player.head.xRot * 0.55F;
			ModelPart holds = look.left ? player.leftArm : player.rightArm, helps = look.left ? player.rightArm : player.leftArm;
			float side = look.left ? -1 : 1;
			turn(holds, in, up, side * -0.42F + player.head.yRot, 0);
			turn(helps, in, up - 0.04F, side * 0.62F + player.head.yRot, 0);
			player.head.xRot += in * (0.16F + 0.14F * bite + chew);
		}
		if (look.lit >= 0) {
			ModelPart arm = look.left ? player.leftArm : player.rightArm;
			float wild = shake(look.lit), t = body.ageInTicks;
			turn(arm, 1, -1.55F + player.head.xRot * 0.5F + wild * 0.2F * Mth.sin(t * 2.9F), (look.left ? 0.2F : -0.2F) + player.head.yRot * 0.6F + wild * 0.2F * Mth.sin(t * 3.7F + 1), wild * 0.12F * Mth.sin(t * 4.3F));
			// The other hand covers an ear when it gets close.
			if (look.lit > 0.6F) turn(look.left ? player.rightArm : player.leftArm, Style.easeInOut((look.lit - 0.6F) / 0.15F), -2.75F, look.left ? -0.35F : 0.35F, look.left ? 0.5F : -0.5F);
		}
	}

	private static void turn(ModelPart part, float amount, float x, float y, float z) {
		part.xRot = Mth.lerp(amount, part.xRot, x);
		part.yRot = Mth.lerp(amount, part.yRot, y);
		part.zRot = Mth.lerp(amount, part.zRot, z);
	}

	/** Calm at first, hardly to be held at the end. */
	private static float shake(float lit) {
		return 0.06F + 0.94F * lit * lit;
	}

	/** What has not found its way into the mouth. */
	static final class Face extends RenderLayer<AvatarRenderState, PlayerModel> {
		Face(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Look look = state.getData(LOOK);
			if (look == null || look.faded <= 0 || state.isInvisible) return;
			PlayerModel model = getParentModel();
			pose.pushPose();
			model.root().translateAndRotate(pose);
			// A hair in front of the skin.
			model.head.translateAndRotate(pose);
			pose.scale(1.012F, 1.012F, 1.012F);
			int tint = Style.alpha(0xFFFFFFFF, look.faded);
			for (int i = 0; i < STAINS.length; i++) if ((look.stains & 1 << i) != 0) out.order(1 + i).submitCustomGeometry(pose, RenderTypes.entityTranslucent(STAINS[i]), (p, buffer) -> face(p, buffer, light, tint));
			pose.popPose();
		}

		/** Front and both cheeks of a head, with the places these have on any skin. */
		static void face(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light, int tint) {
			float s = 4 / 16F, t = 8 / 16F;
			side(p, buffer, -s, -s, s, -s, t, 8, light, tint, 0, -1);
			side(p, buffer, -s, s, -s, -s, t, 0, light, tint, -1, 0);
			side(p, buffer, s, -s, s, s, t, 16, light, tint, 1, 0);
		}

		private static void side(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, float x0, float z0, float x1, float z1, float t, int u, int light, int tint, float nx, float nz) {
			float[][] v = {{x0, -t, z0, u, 8}, {x0, 0, z0, u, 16}, {x1, 0, z1, u + 8, 16}, {x1, -t, z1, u + 8, 8}};
			for (float[] c : v) buffer.addVertex(p, c[0], c[1], c[2]).setColor(tint).setUv(c[3] / 64, c[4] / 64).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, 0, nz);
		}
	}

	// ------------------------------------------------------------------ first person

	/** Two hands around the paper, seen from above. The döner is already in place. */
	public static void hands(PoseStack pose, float t, AvatarRenderState body, TempoView.Arm hands) {
		boolean slim = body.skin.model() == PlayerModelType.SLIM;
		float squeeze = 0.012F * bite(t);
		for (int i = 0; i < 2; i++) {
			float side = i == 0 ? 1 : -1;
			pose.pushPose();
			pose.translate(-side * (0.135F - squeeze), -0.12F, 0.07F);
			pose.scale(0.72F, 0.72F, 0.72F);
			TempoView.arm(pose, new Vector3f(side * 0.42F, 0.62F, -0.66F), new Vector3f(-side, 0.1F, 0.2F), side, slim, 11, 0);
			hands.submit(pose, i == 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
			pose.popPose();
		}
	}

	/** Holds the cracker up and cannot keep it still. */
	public static void fuse(PoseStack pose, float lit, float t, int side, float lowered) {
		float up = Style.easeInOut(Math.min(1, t / 6)), wild = shake(lit) * (EventView.calm() ? 0.4F : 1);
		pose.translate(side * (Mth.lerp(up, 0.56F, 0.36F) + 0.035F * wild * Mth.sin(t * 3.1F)), Mth.lerp(up, -0.52F, -0.4F) - lowered * 0.6F + 0.035F * wild * Mth.sin(t * 4.3F + 1), Mth.lerp(up, -0.72F, -0.66F) + 0.02F * wild * Mth.sin(t * 3.7F));
		pose.rotate(Axis.ZP.rotationDegrees(side * 6 * up + 11 * wild * Mth.sin(t * 3.9F)));
		pose.rotate(Axis.XP.rotationDegrees(-6 * up + 9 * wild * Mth.sin(t * 4.7F + 2)));
	}

	// ------------------------------------------------------------------ crumbs

	static void tick(ClientLevel level) {
		for (AbstractClientPlayer p : level.players()) {
			if (!p.isUsingItem() || !p.getUseItem().is(Stuff.DOENER)) {
				BITTEN.remove(p.getId());
				continue;
			}
			int t = p.getTicksUsingItem(), n = 0;
			for (int b : Doener.BITES) if (t >= b) n++;
			if (n > BITTEN.getOrDefault(p.getId(), 0)) {
				BITTEN.put(p.getId(), n);
				spill(p, p.getUseItem());
			}
		}
		CRUMBS.removeIf(c -> tick(level, c));
		CRUMBS.addAll(SPLASHES);
		SPLASHES.clear();
	}

	private static boolean tick(ClientLevel level, Crumb c) {
		c.last = c.at;
		c.age++;
		if (c.down >= 0) return c.age - c.down > 130 || level.getBlockState(BlockPos.containing(c.at.x, c.at.y - 0.05, c.at.z)).isAir();
		c.speed = c.speed.multiply(0.97, 0.98, 0.97).add(0, -0.028, 0);
		Vec3 to = c.at.add(c.speed);
		BlockPos pos = BlockPos.containing(to);
		var shape = level.getBlockState(pos).getCollisionShape(level, pos);
		double top = shape.isEmpty() ? -1 : pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
		if (top >= to.y && c.at.y >= top - 0.12) {
			c.at = new Vec3(to.x, top + 0.004 + RANDOM.nextFloat() * (CRUMBS.size() > 60 ? 0.035F : 0.006F), to.z);
			c.down = c.age;
			if (c.runny && c.w > 0.03F && RANDOM.nextInt(3) == 0) for (int i = 0; i < 2; i++) {
				Crumb drop = new Crumb(c.at.add(0, 0.03, 0), new Vec3(RANDOM.nextGaussian() * 0.05, 0.07 + RANDOM.nextFloat() * 0.07, RANDOM.nextGaussian() * 0.05), c.colour, 0.018F, 0.018F, 0.018F, true);
				SPLASHES.add(drop);
			}
			c.tilt = 0;
			return false;
		}
		if (top >= to.y) c.speed = new Vec3(0, Math.min(0, c.speed.y), 0);
		else c.at = to;
		return c.age > 200;
	}

	/** Some of everything that is in it. */
	private static void spill(AbstractClientPlayer p, ItemStack doener) {
		int extras = Doener.extras(doener);
		List<float[]> kinds = new ArrayList<>();
		kinds.add(new float[]{Doener.meat(doener) == 1 ? 0xC99A5E : Doener.meat(doener) == 2 ? 0x8A6A2E : 0x7D4A26, 0.05F, 0.02F, 0.035F});
		if ((extras & 1) != 0) for (int i = 0; i < 3; i++) kinds.add(new float[]{i == 1 ? 0x8CC04E : 0x5F9E36, 0.075F, 0.01F, 0.05F});
		if ((extras & 2) != 0) kinds.add(new float[]{0xD5342A, 0.055F, 0.03F, 0.055F});
		if ((extras & 4) != 0) kinds.add(new float[]{0xE2C6E4, 0.07F, 0.012F, 0.02F});
		if ((extras & 8) != 0) kinds.add(new float[]{0x9CCB6A, 0.055F, 0.014F, 0.055F});
		if ((extras & 16) != 0) kinds.add(new float[]{0x7A3A80, 0.07F, 0.012F, 0.022F});
		if ((extras & 32) != 0) kinds.add(new float[]{0xF6F3E8, 0.04F, 0.035F, 0.04F});
		boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		Vec3 look = p.getViewVector(1), mouth = p.getEyePosition().add(0, own ? -0.28 : -0.2, 0).add(look.scale(own ? 0.6 : 0.42));
		for (int i = 0; i < 9; i++) {
			float[] k = kinds.get(RANDOM.nextInt(kinds.size()));
			CRUMBS.add(new Crumb(mouth, fling(look), (int) k[0], k[1] * (0.8F + RANDOM.nextFloat() * 0.5F), k[2], k[3] * (0.8F + RANDOM.nextFloat() * 0.5F), false));
		}
		for (int s = 0; s < SAUCES.length; s++) if ((extras & 1 << Doener.SAUCES + s) != 0) for (int i = 0; i < 3; i++) CRUMBS.add(new Crumb(mouth, fling(look), SAUCES[s], 0.03F, 0.03F, 0.03F, true));
		// A piece of the paper comes off with every bite.
		for (int i = 0; i < 2; i++) CRUMBS.add(new Crumb(mouth.add(0, -0.12, 0), fling(look).multiply(0.8, 0.5, 0.8), i == 0 ? 0xF4F2EC : 0xD8443A, 0.08F, 0.006F, 0.055F, false));
		while (CRUMBS.size() > 700) CRUMBS.removeFirst();
	}

	private static Vec3 fling(Vec3 look) {
		return new Vec3(look.x * 0.05 + RANDOM.nextGaussian() * 0.035, 0.03 + RANDOM.nextFloat() * 0.06, look.z * 0.05 + RANDOM.nextGaussian() * 0.035);
	}

	/** For the sauce that comes out of a firecracker. */
	static void splash(Vec3 at, int sauces, int amount, double force) {
		for (int i = 0; i < amount; i++) {
			int s = RANDOM.nextInt(3);
			if ((sauces & 1 << s) == 0) continue;
			CRUMBS.add(new Crumb(at, new Vec3(RANDOM.nextGaussian() * force, 0.15 + RANDOM.nextFloat() * force * 1.5, RANDOM.nextGaussian() * force), SAUCES[s], 0.05F, 0.05F, 0.05F, true));
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		EventView.Live live = EventView.get("doener_stand");
		if (live != null && live.started()) live.data().getListOrEmpty("stands").forEach(s -> stand(pose, out, camera, (CompoundTag) s, now));
		if (CRUMBS.isEmpty()) return;
		ClientLevel level = Minecraft.getInstance().level;
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> {
			for (Crumb c : CRUMBS) {
				Vec3 at = c.last.lerp(c.at, partial);
				BlockPos pos = BlockPos.containing(at.x, at.y + 0.1, at.z);
				float light = 0.18F + 0.82F * Math.max(level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos) / 15F, level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) / 15F * day(level));
				float w = c.w, h = c.h, d = c.d, gone = c.down < 0 ? 1 : Math.clamp((130 - (c.age + partial - c.down)) / 12, 0.05F, 1);
				if (c.down >= 0 && c.wet) {
					// A drop becomes a flat stain.
					w = d = c.w * (1.5F + 1.3F * Math.min(1, (c.age + partial - c.down) / 4));
					h = 0.008F;
				}
				if (c.runny && c.down < 0) {
					double fast = c.speed.length();
					// Right in front of the own eyes a drop would fill half the picture.
					float near = (float) Math.clamp((at.distanceTo(camera) - 0.2) / 1.2, 0.12, 1);
					w *= near;
					h *= near;
					d *= near;
					cube(p, buffer, at.subtract(0, h / 2, 0), w, h, d + (float) Math.min(fast * 0.75, w * 6), (float) Math.toDegrees(Math.atan2(c.speed.x, c.speed.z)), fast < 0.001 ? 0 : (float) Math.toDegrees(Math.asin(c.speed.y / fast)), c.colour, light);
				} else cube(p, buffer, at, w * gone, h, d * gone, c.turn + (c.down < 0 ? c.age * 9 : 0), c.down < 0 ? c.tilt + c.age * 13 : 0, c.colour, light);
			}
		});
		pose.popPose();
	}

	/** Something small that flies and stays on the ground for a while. What is wet becomes a stain. */
	static void drop(Vec3 at, Vec3 speed, int colour, float size, boolean wet) {
		CRUMBS.add(new Crumb(at, speed, colour, size, size, size, wet));
		while (CRUMBS.size() > 700) CRUMBS.removeFirst();
	}

	/** Thick liquid: threads in the air, splashes on the ground. */
	static void pour(Vec3 at, Vec3 speed, int colour, float size) {
		Crumb c = new Crumb(at, speed, colour, size, size, size, true);
		c.runny = true;
		CRUMBS.add(c);
		while (CRUMBS.size() > 900) CRUMBS.removeFirst();
	}

	private static float day(ClientLevel level) {
		return Math.clamp((15 - level.getSkyDarken()) / 15F, 0.15F, 1);
	}

	private static void cube(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 at, float w, float h, float d, float turn, float tilt, int colour, float light) {
		Vec3[] v = new Vec3[8];
		for (int i = 0; i < 8; i++) v[i] = new Vec3((i & 1) == 0 ? -w / 2 : w / 2, (i & 2) == 0 ? 0 : h, (i & 4) == 0 ? -d / 2 : d / 2).xRot(tilt * Mth.DEG_TO_RAD).yRot(turn * Mth.DEG_TO_RAD).add(at);
		Vec3 middle = v[0].add(v[7]).scale(0.5);
		int[][] faces = {{2, 6, 7, 3}, {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}};
		float[] shades = {1, 0.78F, 0.78F, 0.62F, 0.62F};
		for (int i = 0; i < faces.length; i++) World3D.outside(p, buffer, middle, v[faces[i][0]], v[faces[i][1]], v[faces[i][2]], v[faces[i][3]], Style.mix(0xFF000000, 0xFF000000 | colour, shades[i] * light));
	}

	// ------------------------------------------------------------------ stand

	private static void stand(PoseStack pose, SubmitNodeCollector out, Vec3 camera, CompoundTag stand, float now) {
		Vec3 at = EventView.point(stand);
		float left = stand.getIntOr("lands", 0) - now, yaw = stand.getFloatOr("yaw", 0);
		double up = left <= 0 ? 0 : 0.045 * left * left + left * 0.5;
		if (left > FALL + 2) return;
		Vec3 high = new Vec3(0, up, 0);
		// It stays a moment longer, because the chunks need a few pictures to show the real blocks.
		if (left > -6) for (var line : stand.getListOrEmpty("blocks")) {
			String[] b = line.asString().orElse("").split(" ");
			if (b.length < 4) continue;
			World3D.block(pose, out, camera, new Vec3(Integer.parseInt(b[0]) + 0.5, Integer.parseInt(b[1]) + 0.5, Integer.parseInt(b[2]) + 0.5).add(high), b[3], 1, 1, 1, 0, 0);
		}
		if (left > -2) for (var part : stand.getListOrEmpty("pieces")) {
			CompoundTag p = (CompoundTag) part;
			Vec3 place = EventView.point(p).add(high);
			model(pose, out, camera, place, Decor.stack(p.getStringOr("model", ""), p.getIntArray("colours").orElse(new int[0])), 180 - p.getFloatOr("yaw", 0), p.getFloatOr("size", 1), ItemDisplayContext.FIXED,
					p.getBooleanOr("bright", false) ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(place)));
		}
		if (left > 0) World3D.ring(pose, out, camera, at.add(0, -0.9, 0), 0, 3.6 * (1 - left / FALL) + 0.4, Style.alpha(0xFF000000, 0), Style.alpha(0xFFFF6A3C, 0.5F * (1 - left / FALL)));
		if (spit == null) {
			spit = new ItemStack(Items.STICK);
			spit.set(DataComponents.ITEM_MODEL, Lockout.id("doener_spit"));
			grill = new ItemStack(Items.STICK);
			grill.set(DataComponents.ITEM_MODEL, Lockout.id("doener_grill"));
		}
		Vec3 middle = at.add(high).add(0, SPIT / 2, 0);
		int light = LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(at.add(0, 1.4, 0)));
		// The heater glows at the meat, so it is never dark there.
		light = LightCoordsUtil.pack(Math.max(12, LightCoordsUtil.block(light)), LightCoordsUtil.sky(light));
		model(pose, out, camera, middle, grill, 180 - yaw, SPIT, ItemDisplayContext.NONE, light);
		model(pose, out, camera, middle, spit, now * 2.4F % 360, SPIT, ItemDisplayContext.NONE, light);
	}

	private static void model(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, ItemStack stack, float yaw, float size, ItemDisplayContext context, int light) {
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, stack, context, client.level, null, 0);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(yaw));
		pose.scale(size, size, size);
		state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}
}
