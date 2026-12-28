package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Extinguisher;
import dev.lockout.events.Hardware;
import dev.lockout.events.Jackhammer;
import dev.lockout.events.Scooter;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** The machines in the hands of their owners: every moving part, the arms around them, their noise and what they do to the camera. */
public final class HardwareView {
	/** How far somebody is into using something. */
	private static final class Grip {
		float use, before;
		int ticks;

		float at(float partial) {
			return Style.easeInOut(Mth.lerp(partial, before, use));
		}
	}

	private record Hold(boolean hammer, int edition, float use, float press, float full, float time, float yaw, float pitch) {
	}

	private static final RenderStateDataKey<Hold> HOLD = RenderStateDataKey.create(() -> "lockout:hardware");
	private static final Map<String, ItemStack> PARTS = new HashMap<>();
	private static final Map<Integer, Grip> GRIPS = new HashMap<>();
	private static final Map<String, Loop> LOOPS = new HashMap<>();
	private static final Map<String, SoundEvent> SOUNDS = new HashMap<>();
	/** Half the size of a real one, otherwise nobody could see past it. */
	private static final float BOTTLE = 0.62F, HAMMER = 0.62F, GRIPS_AT = 21.5F, GRIPS_WIDE = 7.4F;
	private static float jam;

	private HardwareView() {
	}

	/** The painted parts of a machine. Gold is gold, and the rainbow wanders through all of them. */
	public record Paint(int base, float shift) implements ItemTintSource {
		static final MapCodec<Paint> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.INT.fieldOf("base").forGetter(Paint::base), Codec.FLOAT.fieldOf("shift").forGetter(Paint::shift)).apply(i, Paint::new));

		@Override
		public int calculate(ItemStack stack, ClientLevel level, LivingEntity owner) {
			return switch (Hardware.edition(stack)) {
				case Hardware.GOLD -> 0xFFFFC62E;
				case Hardware.RAINBOW -> rainbow(shift, 0.62F);
				default -> 0xFF000000 | base;
			};
		}

		@Override
		public MapCodec<Paint> type() {
			return CODEC;
		}
	}

	/** In steps, because every new colour in a slot has to be painted anew. */
	static int rainbow(float shift, float strong) {
		float hue = (Util.getMillis() / 80 * 80 / 3400F + shift) % 1;
		return 0xFF000000 | Mth.hsvToRgb(hue, strong, 1);
	}

	public static void init() {
		Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, Lockout.id("paint"), Paint.CODEC);
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Carried(avatar));
		});
		ScooterView.init();
		CarView.init();
		GunView.init();
		SniperView.init();
		CyberGun.all().forEach(CyberGun::init);
		RacerView.init();
	}

	static void clear() {
		GRIPS.clear();
		LOOPS.clear();
		jam = 0;
		FoamView.clear();
		ScooterView.clear();
		CarView.clear();
		GunView.clear();
		SniperView.clear();
		CyberGun.all().forEach(CyberGun::clear);
		RailgunView.clear();
		PrismView.clear();
		RacerView.clear();
	}

	static boolean accept(String what, CompoundTag tag) {
		int id = tag.getIntOr("entity", -1);
		switch (what) {
			case "hardware_tumble" -> Bodies.tumble(id, EventView.now(), (float) tag.getDoubleOr("force", 1));
			case "hardware_hose" -> FoamView.wild(id, tag.getIntOr("ticks", 40));
			case "hardware_jam" -> {
				LocalPlayer own = Minecraft.getInstance().player;
				if (own != null && own.getId() == id) jam = tag.getIntOr("ticks", 40);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ parts

	static ItemStack part(String name, int edition) {
		return PARTS.computeIfAbsent(name + edition, k -> {
			ItemStack stack = new ItemStack(Hardware.SCOOTER);
			stack.set(DataComponents.ITEM_MODEL, Lockout.id(name));
			if (edition != Hardware.NORMAL) {
				stack.set(Hardware.EDITION, edition);
				stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			}
			return stack;
		});
	}

	/** Draws a part with its joint at the origin of the pose. */
	static void part(PoseStack pose, SubmitNodeCollector out, int light, String name, int edition) {
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, part(name, edition), ItemDisplayContext.NONE, client.level, null, 0);
		state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
	}

	/**
	 * An arm of the player whose palm is at one place and which comes from the direction of another. In pixels.
	 *
	 * @param outer where the outer side of the arm looks
	 */
	public static void limb(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, boolean left, Vector3f shoulder, Vector3f palm, Vector3f outer, float size) {
		if (body.isInvisible) return;
		boolean slim = body.skin.model() == PlayerModelType.SLIM;
		Matrix3f turn = TempoView.aim(new Vector3f(palm).sub(shoulder), outer, left ? 1 : -1);
		Matrix4f at = new Matrix4f().translate(palm).mul(new Matrix4f(turn)).scale(size).translate(0, 1.5F, 0);
		float half = slim ? 1.5F : 2;
		Identifier skin = body.skin.body().texturePath();
		boolean sleeve = left ? body.showLeftSleeve : body.showRightSleeve;
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(skin), (p, b) -> {
			skinned(p, b, at, half, 0, left ? 32 : 40, left ? 48 : 16, light);
			if (sleeve) skinned(p, b, at, half, 0.25F, left ? 48 : 40, left ? 48 : 32, light);
		});
		Identifier spots = SickView.spots();
		if (spots != null) out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(spots), (p, b) -> {
			skinned(p, b, at, half, 0.02F, left ? 32 : 40, left ? 48 : 16, light);
			if (sleeve) skinned(p, b, at, half, 0.27F, left ? 48 : 40, left ? 48 : 32, light);
		});
	}

	private static void skinned(PoseStack.Pose p, VertexConsumer b, Matrix4f at, float half, float grow, int u, int v, int light) {
		float w = half * 2, x0 = -half - grow, x1 = half + grow, y0 = -12 - grow, y1 = grow, z0 = -2 - grow, z1 = 2 + grow;
		side(p, b, at, light, u + 4, v + 4, w, 12, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
		side(p, b, at, light, u + 8 + w, v + 4, w, 12, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
		side(p, b, at, light, u, v + 4, 4, 12, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
		side(p, b, at, light, u + 4 + w, v + 4, 4, 12, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
		side(p, b, at, light, u + 4, v, w, 4, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
		side(p, b, at, light, u + 4 + w, v, w, 4, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
	}

	private static void side(PoseStack.Pose p, VertexConsumer b, Matrix4f at, int light, float u, float v, float w, float h, float... c) {
		Vector3f[] q = new Vector3f[4];
		for (int i = 0; i < 4; i++) q[i] = at.transformPosition(new Vector3f(c[i * 3], c[i * 3 + 1], c[i * 3 + 2]));
		Vector3f n = new Vector3f(q[2]).sub(q[0]).cross(new Vector3f(q[3]).sub(q[1])).normalize();
		// The outside of the box, whichever way its corners run.
		Vector3f middle = at.transformPosition(new Vector3f(0, -6, 0)), face = new Vector3f(q[0]).add(q[2]).mul(0.5F).sub(middle);
		boolean turned = n.dot(face) < 0;
		if (turned) n.negate();
		for (int k = 0; k < 4; k++) {
			int i = turned ? 3 - k : k;
			b.addVertex(p, q[i].x / 16, q[i].y / 16, q[i].z / 16).setColor(-1).setUv((u + (i == 1 || i == 2 ? w : 0)) / 64, (v + (i > 1 ? h : 0)) / 64).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n.x, n.y, n.z);
		}
	}

	// ------------------------------------------------------------------ who holds what

	static boolean uses(LivingEntity e, net.minecraft.world.item.Item item) {
		return e != null && e.isUsingItem() && e.getUseItem().is(item);
	}

	/** Has both hands full with something else than a bar. */
	static boolean busy(Player p) {
		return holds(p) || GunView.holds(p) || SniperView.holds(p) || CyberGun.held(p) != null;
	}

	private static boolean holds(Player p) {
		return p.getMainHandItem().is(Hardware.EXTINGUISHER) || p.getMainHandItem().is(Hardware.JACKHAMMER);
	}

	private static Hold hold(Player p, float partial, float yaw, float pitch) {
		if (!holds(p) || p.isSpectator()) return null;
		ItemStack stack = p.getMainHandItem();
		Grip g = GRIPS.get(p.getId());
		float use = g == null ? 0 : g.at(partial);
		return new Hold(stack.is(Hardware.JACKHAMMER), Hardware.edition(stack), use, g == null ? 0 : Math.min(1, g.ticks == 0 ? use : (g.ticks + partial) / Extinguisher.LEVER), 1 - (float) stack.getDamageValue() / Math.max(1, stack.getMaxDamage()), EventView.calm() ? 0 : p.tickCount + partial, yaw, pitch);
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player player) || !(state instanceof AvatarRenderState body)) return;
		ScooterView.extract(player, body);
		CarView.extract(player, body);
		GunView.extract(player, body);
		SniperView.extract(player, body);
		for (CyberGun gun : CyberGun.all()) gun.extract(player, body);
		RacerView.extract(player, body);
		Hold hold = hold(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), body.yRot, body.xRot);
		if (hold != null) {
			empty(body);
			// Nobody works like that over the shoulder: the whole body turns to it.
			if (!player.isPassenger()) {
				float turn = Mth.lerp(hold.use, 0, body.yRot);
				body.bodyRot += turn;
				body.yRot -= turn;
				hold = new Hold(hold.hammer, hold.edition, hold.use, hold.press, hold.full, hold.time, body.yRot, body.xRot);
			}
		}
		state.setData(HOLD, hold);
	}

	/** Both hands are needed. */
	static void empty(AvatarRenderState body) {
		body.rightHandItemState.clear();
		body.leftHandItemState.clear();
		body.rightArmPose = body.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		body.isUsingItem = false;
	}

	/** Whoever digs a shaft hops on it. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		ScooterView.pose(state, pose);
		RacerView.pose(state, pose);
		SurfView.pose(state, pose);
		RideView.pose(state, pose);
		SkyView.pose(state, pose);
		Hold h = state.getData(HOLD);
		if (h == null || !h.hammer || h.use <= 0 || h.pitch <= 58) return;
		pose.translate(0, hop(h.time) * h.use, 0);
	}

	/** Same rhythm in every view. */
	private static float hop(float time) {
		return Math.abs(Mth.sin(time * 0.62F)) * 0.2F;
	}

	/** Where somebody looks, in the space of their own model: y goes down and forward is -z. */
	private static Vector3f look(Hold h) {
		float y = h.yaw * Mth.DEG_TO_RAD, p = h.pitch * Mth.DEG_TO_RAD;
		return new Vector3f(-Mth.sin(y) * Mth.cos(p), Mth.sin(p), -Mth.cos(y) * Mth.cos(p));
	}

	/** Hammer: grips and the way to the tip. */
	private static Vector3f axis(Hold h) {
		Vector3f work = h.pitch > 58 ? new Vector3f(0, 1, -0.1F) : look(h).add(0, 0.12F, 0);
		return new Vector3f(0, 0.9F, -0.42F).lerp(work, h.use).normalize();
	}

	private static Vector3f middle(Hold h) {
		return new Vector3f(0, Mth.lerp(h.use, 11.5F, h.pitch > 58 ? 9.8F : 9), -8.2F).add(shiver(h, 0.35F));
	}

	private static Vector3f shiver(Hold h, float strong) {
		return new Vector3f(Mth.sin(h.time * 7.3F), Mth.sin(h.time * 5.1F), Mth.cos(h.time * 6.7F)).mul(strong * h.use);
	}

	private static Matrix4f stand(Vector3f middle, Vector3f axis, Vector3f left, float size) {
		Vector3f y = new Vector3f(axis).negate(), x = new Vector3f(left).sub(new Vector3f(y).mul(left.dot(y))).normalize();
		return new Matrix4f().translate(new Vector3f(axis).mul(GRIPS_AT * size).add(middle)).mul(new Matrix4f(new Matrix3f(x, y, new Vector3f(x).cross(y)))).scale(size);
	}

	/** The hand that holds the horn. */
	private static Vector3f horn(Hold h) {
		Vector3f way = way(h);
		return new Vector3f(-4.4F, 3.4F, -1).add(new Vector3f(way).mul(10.2F)).add(shiver(h, 0.12F));
	}

	private static Vector3f way(Hold h) {
		return new Vector3f(0.18F, 0.78F, -0.6F).lerp(look(h), h.use).normalize();
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel player)) return;
		ScooterView.model(player, body);
		CarView.model(player, body);
		GunView.model(player, body);
		SniperView.model(player, body);
		for (CyberGun gun : CyberGun.all()) gun.model(player, body);
		RacerView.model(player, body);
		Hold h = body.getData(HOLD);
		if (h == null) return;
		Vector3f right, left;
		if (h.hammer) {
			Matrix4f at = stand(middle(h), axis(h), new Vector3f(1, 0, 0), HAMMER);
			left = at.transformPosition(new Vector3f(GRIPS_WIDE, GRIPS_AT, 0));
			right = at.transformPosition(new Vector3f(-GRIPS_WIDE, GRIPS_AT, 0));
		} else {
			right = horn(h);
			left = new Vector3f(0.2F, 8.6F, -7.4F);
		}
		reach(player, false, right);
		reach(player, true, left);
	}

	/** Points an arm at a place in the space of the model. */
	static void reach(PlayerModel player, boolean left, Vector3f to) {
		var arm = left ? player.leftArm : player.rightArm;
		TempoView.bend(arm, TempoView.aim(new Vector3f(to).sub(arm.x, arm.y, arm.z), new Vector3f(left ? 1 : -1, -0.2F, 0), left ? 1 : -1), 1);
	}

	// ------------------------------------------------------------------ the machines themselves

	/** @param at from pixels of the machine to pixels of the pose */
	private static void hammer(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f at, Hold h) {
		pose.pushPose();
		pose.mulPose(blocks(at));
		pose.pushPose();
		pose.translate(0, 14 / 16F, 0);
		part(pose, out, light, "jackhammer_body", h.edition);
		pose.popPose();
		// The chisel slides in its housing, up slowly and down hard.
		float beat = h.time * 1.35F % 1, stroke = beat < 0.65F ? beat / 0.65F : 1 - (beat - 0.65F) / 0.35F;
		pose.translate(0, (8 + (stroke * 2.6F - 1.6F) * h.use) / 16, 0);
		part(pose, out, light, "jackhammer_chisel", h.edition);
		pose.popPose();
	}

	private static Matrix4f blocks(Matrix4f pixels) {
		return new Matrix4f().scale(1 / 16F).mul(pixels).scale(16);
	}

	/** @param horn hand and direction, in the pixels of the pose */
	private static void bottle(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f at, Hold h, Vector3f horn, Vector3f way, float size, Vector3f sag) {
		pose.pushPose();
		pose.mulPose(blocks(at));
		part(pose, out, light, "extinguisher_body", h.edition);
		pose.pushPose();
		pose.translate(0, 16.9F / 16, 0.9F / 16);
		pose.mulPose(new Matrix4f().rotateX(-0.2F * h.press * h.use));
		part(pose, out, light, "extinguisher_lever", h.edition);
		pose.popPose();
		pose.pushPose();
		pose.translate(0, 15.4F / 16, 2.1F / 16);
		float tremble = h.use > 0.5F ? Mth.sin(h.time * 3.1F) * 0.03F : 0;
		pose.mulPose(new Matrix4f().rotateZ(Mth.lerp(h.full, -1.55F, 1.45F) + tremble));
		part(pose, out, light, "extinguisher_needle", h.edition);
		pose.popPose();
		pose.popPose();
		// From the valve in a bow to the horn.
		Vector3f from = at.transformPosition(new Vector3f(-1.9F, 15.7F, 0)), out1 = at.transformPosition(new Vector3f(-6.5F, 15.9F, 0)), to = new Vector3f(way).mul(-1.4F * size).add(horn), in = new Vector3f(way).mul(-7 * size).add(horn).add(sag);
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			Vector3f before = from;
			for (int i = 1; i <= 14; i++) {
				float t = i / 14F, u = 1 - t;
				Vector3f next = new Vector3f(from).mul(u * u * u).add(new Vector3f(out1).mul(3 * u * u * t)).add(new Vector3f(in).mul(3 * u * t * t)).add(new Vector3f(to).mul(t * t * t));
				Vector3f end = new Vector3f(next).sub(before).mul(0.12F).add(next);
				HeroProps.rod(p, b, before, end, 0.62F * size * (i % 2 == 0 ? 1.08F : 0.94F), i % 2 == 0 ? 0xFF1C1C20 : 0xFF141416, light);
				before = next;
			}
		});
		pose.pushPose();
		pose.translate(horn.x / 16, horn.y / 16, horn.z / 16);
		Vector3f z = new Vector3f(way).normalize(), x = Math.abs(z.y) > 0.95F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0).cross(z).normalize();
		pose.mulPose(new Matrix4f(new Matrix3f(x, new Vector3f(z).cross(x), z)));
		pose.scale(size, size, size);
		part(pose, out, light, "extinguisher_horn", h.edition);
		pose.popPose();
	}

	private static final class Carried extends RenderLayer<AvatarRenderState, PlayerModel> {
		Carried(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Hold h = state.getData(HOLD);
			if (h == null || state.isInvisible) return;
			pose.pushPose();
			getParentModel().root().translateAndRotate(pose);
			if (h.hammer) hammer(pose, out, light, stand(middle(h), axis(h), new Vector3f(1, 0, 0), HAMMER), h);
			else {
				Matrix4f at = new Matrix4f().translate(3.4F, 12.8F, -4.7F).rotateX(Mth.PI).rotateZ(0.1F).rotateY(-0.15F).scale(BOTTLE);
				bottle(pose, out, light, at, h, horn(h), way(h), 0.8F, new Vector3f(-1, 5, 2));
			}
			pose.popPose();
		}
	}

	// ------------------------------------------------------------------ in front of the own eyes

	/** Nothing is left for the off hand. */
	public static boolean both() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && (busy(player) || player.getVehicle() instanceof Scooter || CarView.hands() || RacerView.hands());
	}

	/** @return true if this has taken the place of everything the game would draw */
	public static boolean hands(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body, float lowered) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) return false;
		boolean rides = player.getVehicle() instanceof Scooter || CarView.hands() || RacerView.hands();
		// While riding both hands are on the bar, and that is drawn where the bar is.
		if (GunView.hands(pose, out, body, lowered) || SniperView.hands(pose, out, body, lowered)) return true;
		for (CyberGun gun : CyberGun.all()) if (gun.hands(pose, out, body, lowered)) return true;
		if (!holds(player)) return rides;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Hold h = hold(player, partial, 0, player.getViewXRot(partial));
		if (h == null) return rides;
		int light = body.lightCoords;
		pose.pushPose();
		pose.translate(0, -lowered * 0.8F, 0);
		Vector3f right = new Vector3f(1, 0, 0), left = new Vector3f(-1, 0, 0);
		if (h.hammer) {
			float hop = h.pitch > 58 ? hop(h.time) * h.use * 3.2F : 0;
			Vector3f middle = new Vector3f(0, -6.6F, -13).lerp(new Vector3f(0, -5.9F + hop, -11.6F), h.use).add(shiver(h, 0.13F));
			Vector3f axis = new Vector3f(0, -0.62F, -0.78F).lerp(new Vector3f(0, 0.13F, -0.98F), h.use).normalize();
			float size = 0.7F;
			Matrix4f at = stand(middle, axis, left, size);
			hammer(pose, out, light, at, h);
			for (int s = -1; s <= 1; s += 2) {
				Vector3f palm = at.transformPosition(new Vector3f(-s * GRIPS_WIDE, GRIPS_AT, 0));
				limb(pose, out, light, body, s < 0, new Vector3f(s * 9.5F, -17, 3.5F), palm, s < 0 ? left : right, 0.95F);
			}
		} else {
			float sway = Mth.sin(h.time * 0.09F) * 0.12F;
			Matrix4f at = new Matrix4f().translate(-7.6F, -15.8F + sway, -13.6F).rotateY(0.42F).rotateX(0.1F).rotateZ(-0.06F).scale(0.78F);
			Vector3f horn = new Vector3f(5.6F, -8.4F, -9.4F).lerp(new Vector3f(3.6F, -5.2F, -11.2F), h.use).add(shiver(h, 0.09F)), way = new Vector3f(-0.35F, -0.35F, -0.9F).lerp(new Vector3f(-0.13F, 0.1F, -1), h.use).normalize();
			bottle(pose, out, light, at, h, horn, way, 0.8F, new Vector3f(0.5F, -5, 2));
			limb(pose, out, light, body, false, new Vector3f(9.5F, -16, 2.5F), new Vector3f(horn).add(0.2F, -0.5F, 0.4F), right, 0.95F);
			limb(pose, out, light, body, true, new Vector3f(-14, -17, 3), new Vector3f(-5.6F, -10.2F, -10.2F), new Vector3f(-0.3F, 0, 1), 0.95F);
		}
		pose.popPose();
		return true;
	}

	// ------------------------------------------------------------------ every tick

	static SoundEvent sound(String name) {
		return SOUNDS.computeIfAbsent(name, n -> SoundEvent.createVariableRangeEvent(Lockout.id(n.contains(".") ? n : "gear." + n)));
	}

	/** Goes on as long as somebody keeps it going, and fades away then. */
	static final class Loop extends AbstractTickableSoundInstance {
		private final Entity at;
		private final BooleanSupplier on;
		float loud, tone = 1;

		Loop(Entity at, String name, float loud, BooleanSupplier on) {
			super(sound(name), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
			this.at = at;
			this.on = on;
			this.loud = loud;
			looping = true;
			volume = 0.01F;
			move();
		}

		private void move() {
			x = at.getX();
			y = at.getY() + 0.6;
			z = at.getZ();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			move();
			boolean goes = !at.isRemoved() && on.getAsBoolean();
			volume += ((goes ? loud : 0) - volume) * (goes ? 0.5F : 0.35F);
			pitch += (tone - pitch) * 0.35F;
			if (!goes && volume < 0.02F || at.isRemoved()) stop();
		}
	}

	/** One of a kind for everybody. */
	static Loop loop(Entity at, String name, float loud, BooleanSupplier on) {
		Loop loop = LOOPS.get(name + at.getId());
		if (loop == null || loop.isStopped() || loop.at != at) {
			if (!on.getAsBoolean()) return null;
			loop = new Loop(at, name, loud, on);
			LOOPS.put(name + at.getId(), loop);
			Minecraft.getInstance().getSoundManager().play(loop);
		}
		loop.loud = loud;
		return loop;
	}

	static void play(Entity at, String name, float loud, float pitch) {
		at.level().playLocalSound(at.getX(), at.getY() + 0.8, at.getZ(), sound(name), SoundSource.PLAYERS, loud, pitch, false);
	}

	static void tick(ClientLevel level) {
		if (jam > 0) {
			jam--;
			EventCamera.shake(0.75F);
		}
		GRIPS.keySet().removeIf(id -> level.getEntity(id) == null);
		LOOPS.values().removeIf(Loop::isStopped);
		for (AbstractClientPlayer p : level.players()) {
			boolean foam = uses(p, Hardware.EXTINGUISHER), hammer = uses(p, Hardware.JACKHAMMER);
			if (!holds(p)) {
				GRIPS.remove(p.getId());
				continue;
			}
			Grip g = GRIPS.computeIfAbsent(p.getId(), id -> new Grip());
			g.before = g.use;
			g.use = Mth.approach(g.use, foam || hammer ? 1 : 0, 0.25F);
			g.ticks = foam || hammer ? g.ticks + 1 : 0;
			if (foam && g.ticks >= Extinguisher.LEVER) {
				if (g.ticks == Extinguisher.LEVER) play(p, "hiss", 0.8F, 1);
				loop(p, "foam", 0.8F, () -> uses(p, Hardware.EXTINGUISHER));
				FoamView.spray(p, Hardware.edition(p.getUseItem()));
			}
			if (hammer) hammer(level, p, g);
			glitter(level, p);
		}
		FoamView.tick(level);
		ScooterView.tick(level);
		CarView.tick(level);
		GunView.tick(level);
		SniperView.tick(level);
		RailgunView.tick(level);
		PrismView.tick(level);
		RacerView.tick(level);
	}

	/** The rare ones are never quite still. */
	private static void glitter(ClientLevel level, Player p) {
		int edition = Hardware.edition(p.getMainHandItem());
		if (edition == Hardware.NORMAL || p.tickCount % 7 != 0) return;
		sparkle(level, p.position().add(0, 0.9, 0).add(Vec3.directionFromRotation(0, p.yBodyRot).scale(0.5)), edition, 0.35);
	}

	static void sparkle(ClientLevel level, Vec3 at, int edition, double wide) {
		var r = level.getRandom();
		double x = at.x + (r.nextDouble() - 0.5) * 2 * wide, y = at.y + (r.nextDouble() - 0.5) * 2 * wide, z = at.z + (r.nextDouble() - 0.5) * 2 * wide;
		if (edition == Hardware.GOLD) level.addParticle(ParticleTypes.WAX_ON, x, y, z, 0, 1.5, 0);
		else level.addParticle(new net.minecraft.core.particles.DustParticleOptions(rainbow(r.nextFloat(), 0.7F) & 0xFFFFFF, 0.8F), x, y, z, 0, 0.02, 0);
	}

	private static void hammer(ClientLevel level, AbstractClientPlayer p, Grip g) {
		Loop loop = loop(p, "hammer", 0.85F, () -> uses(p, Hardware.JACKHAMMER));
		BlockHitResult hit = Jackhammer.aim(p);
		// Under load it gets slower.
		if (loop != null) loop.tone = hit == null ? 1.16F : 0.98F;
		if (hit == null || g.ticks < 4) return;
		BlockState state = level.getBlockState(hit.getBlockPos());
		Vec3 at = hit.getLocation();
		var r = level.getRandom();
		if (g.ticks % 2 == 0) {
			BlockSoundSet kind = state.getSounds(level);
			(g.ticks % 6 == 0 ? kind.breakSound() : kind.hitSound()).ifPresent(s -> level.playLocalSound(at.x, at.y, at.z, s.value(), SoundSource.BLOCKS, 0.55F * kind.volume(), kind.pitch() * (0.62F + r.nextFloat() * 0.3F), false));
		}
		Vec3 up = Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i());
		// Chips that jump off, and a little fog.
		for (int i = 0; i < 3; i++) level.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z, up.x * 3 + r.nextGaussian() * 2.6, up.y * 1.5 + 1 + r.nextDouble() * 1.5, up.z * 3 + r.nextGaussian() * 2.6);
		if (g.ticks % 2 == 0) level.addParticle(new net.minecraft.core.particles.DustParticleOptions(0xB9B2A6, 1.2F), at.x + up.x * 0.1 + r.nextGaussian() * 0.3, at.y + 0.1 + r.nextDouble() * 0.2, at.z + up.z * 0.1 + r.nextGaussian() * 0.3, up.x * 0.1, 0.1, up.z * 0.1);
	}

	/** What the machines do to the one who holds them. Movement belongs to the client. */
	static void move(LocalPlayer player) {
		ScooterView.move(player);
		GunView.move(player);
		if (player.isPassenger()) return;
		if (uses(player, Hardware.EXTINGUISHER) && player.getTicksUsingItem() >= Extinguisher.LEVER && Extinguisher.lifts(player)) {
			float strong = Hardware.edition(player.getUseItem()) == Hardware.NORMAL ? 1 : 1.2F;
			Vec3 look = player.getLookAngle(), v = player.getDeltaMovement();
			double up = Math.min(v.y + 0.135 * strong * -look.y, Math.max(v.y, 0.34 * strong));
			player.setDeltaMovement(v.x - look.x * 0.045, up, v.z - look.z * 0.045);
			player.fallDistance = 0;
		}
		// Weight and springs: down the shaft it goes faster than anybody falls.
		if (uses(player, Hardware.JACKHAMMER) && Jackhammer.shaft(player) && !player.onGround() && player.getDeltaMovement().y < 0.05) {
			Vec3 v = player.getDeltaMovement();
			player.setDeltaMovement(v.x * 0.8, Math.max(v.y - 0.11, -0.95), v.z * 0.8);
		}
	}

	// ------------------------------------------------------------------ camera

	static boolean any() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && (jam > 0 || GunView.any() || SniperView.any() || RailgunView.any() || PrismView.any() || uses(p, Hardware.JACKHAMMER) || p.getVehicle() instanceof Scooter || CarView.own() != null || RacerView.own() != null);
	}

	static void frame(float seconds) {
		ScooterView.frame(seconds);
		CarView.frame(seconds);
		SniperView.frame(seconds);
		RailgunView.frame(seconds);
		PrismView.frame(seconds);
		RacerView.frame(seconds);
	}

	static float roll(float partial) {
		return ScooterView.roll(partial) + RacerView.roll();
	}

	static float zoom(float partial) {
		return ScooterView.zoom(partial) * CarView.zoom() * RacerView.zoom() * SniperView.zoom() * RailgunView.zoom() * PrismView.zoom();
	}

	/** The knocking of the hammer, felt in the head. */
	static Vec3 offset(LocalPlayer player, float partial) {
		Vec3 at = ScooterView.offset(player, partial).add(CarView.offset(player)).add(GunView.offset(player, partial)).add(RacerView.offset());
		Grip g = GRIPS.get(player.getId());
		if (g == null || !player.getMainHandItem().is(Hardware.JACKHAMMER)) return at;
		float use = g.at(partial), time = player.tickCount + partial, strong = EventView.calm() ? 0.15F : 1;
		if (use <= 0) return at;
		double y = Mth.sin(time * 2.6F) * 0.008 + Mth.sin(time * 5.3F) * 0.005;
		if (Jackhammer.shaft(player)) y += hop(time) * 0.75;
		return at.add(Mth.sin(time * 4.1F) * 0.006 * use * strong, y * use * strong, Mth.cos(time * 3.7F) * 0.006 * use * strong);
	}
}
