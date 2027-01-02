package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.render.GunModel;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.Registry;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** A weapon from the future in both hands: how it is carried, how it kicks and what of it moves and glows. */
abstract class CyberGun {
	/** @param since ticks since the last shot @param aim 0 at the hip, 1 in front of the eye @param heat 0 to 1, whatever the gun makes of it */
	record Hold(float since, float aim, float heat, float time, float yaw, float pitch) {
	}

	/** Where a hand is and where the end of the barrel, in pixels of the gun */
	final Vector3f right, left, muzzle;
	final GunModel model;
	private final Item item;
	private final String name;
	private final RenderStateDataKey<Hold> key;
	/** Where the end of the barrel is in front of the own eyes, in blocks. */
	final Vector3f tip = new Vector3f(0.3F, -0.3F, -1);
	private final Map<Integer, Float> shots = new HashMap<>();

	CyberGun(String name, Item item, Vector3f right, Vector3f left, Vector3f muzzle) {
		this.name = name;
		this.item = item;
		this.right = right;
		this.left = left;
		this.muzzle = muzzle;
		model = new GunModel(name);
		key = RenderStateDataKey.create(() -> "lockout:" + name);
	}

	/** Part by part. {@link #part} draws one of them. */
	abstract void parts(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f gun, Hold h);

	abstract float aim(Player p);

	abstract float heat(Player p);

	/** Nothing is drawn in front of the eye while it looks through a scope. */
	boolean hidden() {
		return false;
	}

	final void init() {
		Unbaked model = new Unbaked(this);
		Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, Lockout.id(name), model.codec);
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Carried(avatar, this));
		});
	}

	void clear() {
		shots.clear();
	}

	final boolean holds(Player p) {
		return p != null && p.getMainHandItem().is(item);
	}

	final void shot(Player p) {
		shots.put(p.getId(), EventView.now());
	}

	final float since(Player p) {
		return Math.max(0, EventView.now() - shots.getOrDefault(p.getId(), -1000F));
	}

	private Hold hold(Player p, float partial, float yaw, float pitch) {
		if (!holds(p) || p.isSpectator()) return null;
		return new Hold(since(p), aim(p), heat(p), p.tickCount + partial, yaw, pitch);
	}

	final void extract(Player player, AvatarRenderState body) {
		Hold h = hold(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), body.yRot, body.xRot);
		if (h != null) {
			HardwareView.empty(body);
			if (!player.isPassenger()) {
				body.bodyRot += body.yRot;
				body.yRot = 0;
				h = new Hold(h.since, h.aim, h.heat, h.time, 0, h.pitch);
			}
		}
		body.setData(key, h);
	}

	static float kick(Hold h) {
		return h.since < 1 ? h.since : (float) Math.exp((1 - h.since) * 0.34F);
	}

	static Matrix4f place(Vector3f at, Vector3f dir, Vector3f up, float size) {
		Vector3f z = new Vector3f(dir).normalize(), x = new Vector3f(up).cross(z).normalize();
		return new Matrix4f().translate(at).mul(new Matrix4f(new Matrix3f(x, new Vector3f(z).cross(x), z))).scale(size);
	}

	/** How long the arms are, how big it is, and where it is in front of the eyes. */
	float stretch() {
		return 8.4F;
	}

	float outside() {
		return 0.68F;
	}

	float inside() {
		return 0.62F;
	}

	Vector3f hip() {
		return new Vector3f(5, -7.4F, -13.5F);
	}

	/** In the space of the model of a player: y goes down and forward is -z. */
	private Matrix4f carried(Hold h) {
		float y = h.yaw * Mth.DEG_TO_RAD, p = h.pitch * Mth.DEG_TO_RAD;
		Vector3f dir = new Vector3f(-Mth.sin(y) * Mth.cos(p), Mth.sin(p), -Mth.cos(y) * Mth.cos(p)), up = new Vector3f(0, -Mth.cos(p), -Mth.sin(p)).rotateY(-y);
		dir.add(new Vector3f(up).mul(0.14F * kick(h)));
		return place(new Vector3f(-3.6F, 3.2F - 1.2F * h.aim, -0.5F).add(new Vector3f(dir).mul(stretch() - 2.4F * kick(h))), dir, up, outside());
	}

	final void model(PlayerModel player, AvatarRenderState body) {
		Hold h = body.getData(key);
		if (h == null) return;
		Matrix4f at = carried(h);
		HardwareView.reach(player, false, at.transformPosition(new Vector3f(right)));
		HardwareView.reach(player, true, at.transformPosition(new Vector3f(left)));
	}

	final void part(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f at, int part, boolean bright, int tint) {
		pose.pushPose();
		pose.mulPose(new Matrix4f().scale(1 / 16F).mul(at).scale(16));
		model.draw(part, pose, out, light, bright, tint);
		pose.popPose();
	}

	/** In front of the own eyes. @return true if this has taken the place of the hands */
	final boolean hands(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body, float lowered) {
		LocalPlayer player = Minecraft.getInstance().player;
		Hold h = player == null ? null : hold(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), 0, 0);
		if (h == null) return false;
		if (hidden()) return true;
		boolean calm = EventView.calm();
		float size = inside(), breath = calm ? 0 : Mth.sin(h.time * 0.07F) * 0.1F, kick = kick(h) * (calm ? 0.4F : 1), in = Style.easeInOut(Math.min(1, h.aim * 1.3F));
		Vector3f at = hip().add(0, breath, 0).lerp(new Vector3f(0, -5.4F, -12), in);
		Vector3f dir = new Vector3f(-0.13F, 0.07F, -1).lerp(new Vector3f(0, 0.02F, -1), in), up = new Vector3f(0.24F, 1, 0).lerp(new Vector3f(0, 1, 0), in);
		at.add(0, 0.9F * kick, 4.6F * kick);
		dir.add(0, 0.2F * kick, 0);
		Matrix4f gun = place(at, dir, up, size);
		gun.transformPosition(muzzle, tip).add(0, -lowered * 12.8F, 0).div(16);
		int light = body.lightCoords;
		pose.pushPose();
		pose.translate(0, -lowered * 0.8F, 0);
		parts(pose, out, light, gun, h);
		HardwareView.limb(pose, out, light, body, false, new Vector3f(11.5F, -17, 3.5F), gun.transformPosition(new Vector3f(right)), new Vector3f(1, 0, 0), 0.95F);
		HardwareView.limb(pose, out, light, body, true, new Vector3f(-9.5F, -18, 2.5F), gun.transformPosition(new Vector3f(left)), new Vector3f(-1, 0, 0), 0.95F);
		pose.popPose();
		return true;
	}

	private static final class Carried extends RenderLayer<AvatarRenderState, PlayerModel> {
		private final CyberGun gun;

		Carried(RenderLayerParent<AvatarRenderState, PlayerModel> parent, CyberGun gun) {
			super(parent);
			this.gun = gun;
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Hold h = state.getData(gun.key);
			if (h == null || state.isInvisible) return;
			pose.pushPose();
			getParentModel().root().translateAndRotate(pose);
			gun.parts(pose, out, light, gun.carried(h), h);
			pose.popPose();
		}
	}

	/** In a slot, on the ground and in other hands */
	private record Thing(CyberGun gun) implements SpecialModelRenderer<Boolean> {
		@Override
		public Boolean extractArgument(ItemStack stack) {
			return true;
		}

		@Override
		public void getExtents(Consumer<Vector3fc> out) {
			for (int i = 0; i < 8; i++) out.accept(new Vector3f((i & 1) == 0 ? 0.2F : 0.8F, (i & 2) == 0 ? 0.1F : 1.1F, (i & 4) == 0 ? -0.7F : 2.8F));
		}

		@Override
		public void submit(Boolean there, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
			pose.pushPose();
			pose.translate(0.5F, 0.5F, 0.5F);
			gun.parts(pose, out, light, new Matrix4f(), new Hold(1000, 0, 0, 0, 0, 0));
			pose.popPose();
		}
	}

	private static final class Unbaked implements SpecialModelRenderer.Unbaked<Boolean> {
		final CyberGun gun;
		final MapCodec<Unbaked> codec = MapCodec.unit(this);

		Unbaked(CyberGun gun) {
			this.gun = gun;
		}

		@Override
		public SpecialModelRenderer<Boolean> bake(SpecialModelRenderer.BakingContext context) {
			return new Thing(gun);
		}

		@Override
		public MapCodec<Unbaked> type() {
			return codec;
		}
	}

	static List<CyberGun> all() {
		return List.of(RailgunView.GUN, PrismView.GUN, LondonView.GLOCK);
	}

	static CyberGun held(Player p) {
		for (CyberGun gun : all()) if (gun.holds(p)) return gun;
		return null;
	}
}
