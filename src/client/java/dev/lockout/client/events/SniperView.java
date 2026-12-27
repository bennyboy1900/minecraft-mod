package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.SniperModel;
import dev.lockout.client.render.SniperModel.Part;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Sniper;
import dev.lockout.game.Marks;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The sniper rifle: how it is held, how bolt and magazine move, and what one sees through the scope. */
public final class SniperView {
	private static final class Gun {
		final Sniper.Magazine magazine = new Sniper.Magazine();
		float turn;
	}

	/** @param since ticks since the shot @param bolt ticks into moving the bolt, or -1 @param load ticks into the new magazine, or -1 */
	private record Hold(float since, float bolt, float load, float turn, float time, float yaw, float pitch, float aim) {
	}

	private record Shot(Vec3 from, Vec3 to, float since) {
	}

	private static final RenderStateDataKey<Hold> HOLD = RenderStateDataKey.create(() -> "lockout:sniper");
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Map<Integer, Gun> GUNS = new HashMap<>();
	private static final List<Shot> SHOTS = new ArrayList<>();
	private static final Identifier SCOPE = Lockout.id("textures/gui/scope.png");
	/** See tools/make_sniper.py: height of the bolt, middle of the scope, end of the barrel. */
	private static final Identifier CARTRIDGE = Lockout.id("textures/gui/cartridge.png");
	/** How high a cartridge is next to the hotbar, and how far it is to the next one */
	private static final float TALL = 14, STEP = 6;
	private static final float BORE = 2.6F, SIGHT = 7, MUZZLE = 35.6F;
	private static final float TRACE = 16, FLASH = 1.8F;
	/** From here on the scope fills the picture. */
	private static final float THROUGH = 0.72F;
	/** At this tick of the new magazine the hand reaches for the bolt. */
	private static final int CHAMBER = 37;
	private static final float[] ZOOMS = {0.3F, 0.145F};

	private static float aim, recoil;
	private static int zoom;
	private static float hitSince = -1000;
	private static boolean head, killed;
	private static int far, distance;

	private SniperView() {
	}

	static void init() {
		Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, Lockout.id("sniper"), Unbaked.CODEC);
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Carried(avatar));
		});
	}

	static void clear() {
		GUNS.clear();
		SHOTS.clear();
		aim = recoil = 0;
		zoom = 0;
		hitSince = -1000;
	}

	private static Gun gun(Player p) {
		return GUNS.computeIfAbsent(p.getId(), id -> new Gun());
	}

	static boolean holds(Player p) {
		return p != null && p.getMainHandItem().is(Marks.SNIPER);
	}

	private static boolean ready(LocalPlayer p) {
		return holds(p) && p.isAlive() && !p.isSpectator() && EventView.active("sniper");
	}

	static boolean any() {
		return holds(Minecraft.getInstance().player);
	}

	/** The eye is behind the glass. */
	public static boolean scoped() {
		return aim > THROUGH && holds(Minecraft.getInstance().player) && Minecraft.getInstance().options.getCameraType().isFirstPerson() && !CameraRig.onStage();
	}

	// ------------------------------------------------------------------ shooting

	/** Shot and recoil come at once, the server only looks at what was hit. */
	static void trigger(LocalPlayer p) {
		if (!ready(p)) return;
		Gun g = gun(p);
		if (!g.magazine.shoot(0)) {
			if (g.magazine.rounds == 0 && g.magazine.loading < 0) HardwareView.play(p, "gear.tick", 0.4F, 1.5F);
			return;
		}
		ClientMatch.send("event", Sniper.aim(p.getYRot(), p.getXRot()), aim > 0.6F ? 1 : 0);
		g.turn = RANDOM.nextFloat() * Mth.TWO_PI;
		blast(p);
		EventCamera.shake(0.6F);
		EventCamera.kick(RANDOM.nextBoolean() ? 2.6F : -2.6F);
	}

	private static void blast(Player p) {
		HardwareView.play(p, "gun.sniper", 5, 0.96F + RANDOM.nextFloat() * 0.08F);
		Vec3 look = p.getLookAngle(), at = muzzle(p);
		for (int i = 0; i < 12; i++) p.level().addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, look.x * 0.16 + RANDOM.nextGaussian() * 0.05, look.y * 0.16 + RANDOM.nextGaussian() * 0.05, look.z * 0.16 + RANDOM.nextGaussian() * 0.05);
	}

	private static Vec3 muzzle(Player p) {
		boolean own = p == Minecraft.getInstance().player && scoped();
		Vec3 look = p.getLookAngle();
		return p.getEyePosition().add(look.scale(2.1)).add(Vec3.directionFromRotation(0, p.getYRot() + 90).scale(own ? 0 : 0.26)).add(0, own ? -0.35 : -0.2, 0);
	}

	/** Before the game sees them. */
	public static void keys(Minecraft client) {
		LocalPlayer p = client.player;
		if (!ready(p)) return;
		boolean load = false;
		while (Keys.ABILITY_1.consumeClick()) load = true;
		if (load && client.gui.screen() == null && gun(p).magazine.load()) ClientMatch.send("event", "sniper_load", 0);
	}

	/** Through the scope the wheel changes how near everything is. */
	public static boolean scroll(double way) {
		if (way == 0 || !scoped() || Minecraft.getInstance().gui.screen() != null) return false;
		int next = way > 0 ? 1 : 0;
		if (next != zoom) HardwareView.play(Minecraft.getInstance().player, "gear.tick", 0.5F, next == 1 ? 1.3F : 1.1F);
		zoom = next;
		return true;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		Minecraft client = Minecraft.getInstance();
		switch (what) {
			case "sniper_shot" -> {
				if (!(client.level.getEntity(tag.getIntOr("entity", -1)) instanceof AbstractClientPlayer p)) return true;
				SHOTS.add(new Shot(muzzle(p), EventView.point(tag.getCompoundOrEmpty("end")), now));
				if (p == client.player) return true;
				Gun g = gun(p);
				g.magazine.shoot(100);
				g.turn = RANDOM.nextFloat() * Mth.TWO_PI;
				blast(p);
			}
			case "sniper_load" -> {
				if (client.level.getEntity(tag.getIntOr("entity", -1)) instanceof AbstractClientPlayer p) gun(p).magazine.load();
			}
			case "sniper_hit" -> {
				head = tag.getBooleanOr("head", false);
				killed = tag.getBooleanOr("kill", false);
				far = tag.getIntOr("far", 0);
				hitSince = now;
				HardwareView.play(client.player, head ? "gun.headshot" : "gun.hit", 0.8F, killed ? 1.12F : 1);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick(ClientLevel level) {
		GUNS.keySet().removeIf(id -> !(level.getEntity(id) instanceof Player p) || !holds(p) && !EventView.active("sniper"));
		for (AbstractClientPlayer p : level.players()) {
			if (!holds(p) && !GUNS.containsKey(p.getId())) continue;
			Sniper.Magazine m = gun(p).magazine;
			m.tick();
			// Only what is in the hands makes a noise.
			if (!holds(p)) continue;
			if (m.bolt >= 0) bolt(p, m.bolt, true);
			if (m.loading < 0) continue;
			if (m.loading == 10) HardwareView.play(p, "gun.mag_out", 0.8F, 1);
			if (m.loading == 28) {
				HardwareView.play(p, "gun.mag_in", 1, 1);
				if (p == Minecraft.getInstance().player) EventCamera.shake(0.12F);
			}
			if (m.loading >= CHAMBER) bolt(p, m.loading - CHAMBER + 2, false);
		}
		LocalPlayer own = Minecraft.getInstance().player;
		if (scoped() && own != null) distance = measure(own);
	}

	private static void bolt(Player p, int t, boolean casing) {
		if (t == 7) HardwareView.play(p, "gun.bolt_up", 0.7F, 1);
		if (t == 10) HardwareView.play(p, "gun.bolt_back", 0.9F, 1);
		if (t == 15) HardwareView.play(p, "gun.bolt_forward", 0.9F, 1);
		if (t == 18) HardwareView.play(p, "gun.bolt_down", 0.8F, 1);
		if (t == 20 && casing) HardwareView.play(p, "gun.casing", 0.5F, 0.78F + RANDOM.nextFloat() * 0.08F);
	}

	/** How far away is what stands in the cross, or -1. */
	private static int measure(LocalPlayer p) {
		Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(192));
		var wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		double best = wall.getType() == HitResult.Type.MISS ? -1 : wall.getLocation().distanceTo(eye);
		for (Entity e : ((ClientLevel) p.level()).entitiesForRendering()) {
			if (e == p || !e.isPickable()) continue;
			var at = e.getBoundingBox().inflate(0.1).clip(eye, end);
			if (at.isPresent() && (best < 0 || at.get().distanceTo(eye) < best)) best = at.get().distanceTo(eye);
		}
		return (int) Math.round(best);
	}

	// ------------------------------------------------------------------ camera

	static void frame(float seconds) {
		LocalPlayer p = Minecraft.getInstance().player;
		boolean wants = false;
		float up = 0;
		if (ready(p)) {
			Sniper.Magazine m = gun(p).magazine;
			boolean hands = m.bolt > 1 && m.bolt < Sniper.BOLT - 3 || m.loading >= 0 && m.loading < Sniper.RELOAD - 4;
			wants = Minecraft.getInstance().options.keyUse.isDown() && Minecraft.getInstance().gui.screen() == null && !hands;
			// Jumps up and comes back to where it was.
			float t = m.since + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			up = t < 1.5F ? t / 1.5F : 1 - Style.easeInOut(Math.min(1, (t - 1.5F) / 11));
			up *= EventView.calm() ? 1 : 4.2F - 1.6F * aim;
			p.setXRot(Math.clamp(p.getXRot() - (up - recoil), -90, 90));
		}
		recoil = up;
		aim = Mth.approach(aim, wants ? 1 : 0, seconds / (wants ? 0.2F : 0.14F));
	}

	static float zoom() {
		if (!any() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return 1;
		float in = Style.easeInOut(Math.clamp((aim - 0.45F) / 0.5F, 0, 1));
		return Mth.lerp(in, 1, ZOOMS[zoom]);
	}

	/** The mouse gets slower by as much as the picture gets bigger. */
	public static float mouse() {
		return scoped() ? Math.min(1, zoom() * 1.15F) : 1;
	}

	// ------------------------------------------------------------------ how it moves

	/** Up between the first two times, down again between the last two. */
	private static float hill(float t, float a, float b, float c, float d) {
		return t <= a || t >= d ? 0 : t < b ? Style.easeInOut((t - a) / (b - a)) : t <= c ? 1 : 1 - Style.easeInOut((t - c) / (d - c));
	}

	/** Time of the bolt, whichever reason it has to move, or -1. */
	private static float stroke(Hold h) {
		return h.load >= CHAMBER ? Math.min(Sniper.BOLT, h.load - CHAMBER + 2) : h.bolt;
	}

	private static Matrix4f bolt(Hold h) {
		float t = stroke(h), lift = hill(t, 6, 8.4F, 17.2F, 19.2F), back = hill(t, 8.4F, 11, 13.2F, 16.6F);
		return new Matrix4f().translate(0, BORE, -5.4F * back).rotateZ(-1.15F * lift).translate(0, -BORE, 0);
	}

	/** Where the new magazine is on its way up. */
	private static Matrix4f fresh(Hold h) {
		float far = 1 - Style.easeInOut(Math.clamp((h.load - 19) / 7.5F, 0, 1)), last = 1 - Math.clamp((h.load - 26.5F) / 1.5F, 0, 1);
		return new Matrix4f().translate(3.5F * far, -15 * far - 2.4F * last, 2.5F * far).rotateZ(0.6F * far).rotateX(0.35F * far);
	}

	private static Vector3f right(Hold h) {
		Vector3f grip = new Vector3f(-0.2F, -3.2F, -5.2F);
		float t = stroke(h);
		if (t < 0) return grip;
		return grip.lerp(bolt(h).transformPosition(new Vector3f(-4.1F, 0.3F, -5.4F)), hill(t, 1.5F, 5.6F, 19.4F, 23.5F));
	}

	private static Vector3f left(Hold h) {
		Vector3f fore = new Vector3f(0.5F, -1.5F, 12);
		if (h.load < 0) return fore;
		Vector3f mag = new Vector3f(0.9F, -5.2F, 5.8F);
		// Pulls the old one out, fetches a new one from the belt, pushes it in and gives it a slap.
		if (h.load < 14) {
			float out = Style.easeInOut(Math.clamp((h.load - 9.5F) / 4.5F, 0, 1));
			return fore.lerp(mag.add(1.5F * out, -7 * out, -1 * out), Style.easeInOut(Math.clamp((h.load - 2) / 6, 0, 1)));
		}
		Vector3f hand = fresh(h).transformPosition(mag);
		if (h.load < 20) return new Vector3f(2.4F, -12.2F, 4.8F).lerp(fresh(h).transformPosition(new Vector3f(0.9F, -5.2F, 5.8F)), Style.easeInOut((h.load - 14) / 6));
		if (h.load > 29) hand.add(0, -2.6F * hill(h.load, 29, 31, 31.2F, 32.6F), 0);
		return hand.lerp(fore, Style.easeInOut(Math.clamp((h.load - 33.5F) / 5, 0, 1)));
	}

	private static float kick(Hold h) {
		return h.since < 1 ? h.since : (float) Math.exp((1 - h.since) * 0.42F);
	}

	// ------------------------------------------------------------------ in the hands of a player

	private static Hold hold(Player p, float partial, float yaw, float pitch) {
		if (!holds(p) || p.isSpectator()) return null;
		Gun g = gun(p);
		Sniper.Magazine m = g.magazine;
		return new Hold(m.since + partial, m.bolt < 0 ? -1 : m.bolt + partial, m.loading < 0 ? -1 : m.loading + partial, g.turn, p.tickCount + partial, yaw, pitch, p == Minecraft.getInstance().player ? aim : 0);
	}

	static void extract(Player player, AvatarRenderState body) {
		Hold h = hold(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), body.yRot, body.xRot);
		if (h != null) {
			HardwareView.empty(body);
			if (!player.isPassenger()) {
				body.bodyRot += body.yRot;
				body.yRot = 0;
				h = new Hold(h.since, h.bolt, h.load, h.turn, h.time, 0, h.pitch, h.aim);
			}
		}
		body.setData(HOLD, h);
	}

	/** From pixels of the rifle to pixels of the pose. */
	private static Matrix4f place(Vector3f at, Vector3f dir, Vector3f up, float size) {
		Vector3f z = new Vector3f(dir).normalize(), x = new Vector3f(up).cross(z).normalize();
		return new Matrix4f().translate(at).mul(new Matrix4f(new Matrix3f(x, new Vector3f(z).cross(x), z))).scale(size);
	}

	/** In the space of the model of a player: y goes down and forward is -z. */
	private static Matrix4f carried(Hold h) {
		float y = h.yaw * Mth.DEG_TO_RAD, p = h.pitch * Mth.DEG_TO_RAD, load = hill(h.load, 0, 7, 30, 38), work = hill(stroke(h), 1, 6, 18, 24);
		Vector3f dir = new Vector3f(-Mth.sin(y) * Mth.cos(p), Mth.sin(p), -Mth.cos(y) * Mth.cos(p)), up = new Vector3f(0, -Mth.cos(p), -Mth.sin(p)).rotateY(-y);
		Vector3f side = new Vector3f(dir).cross(up).normalize();
		dir.add(new Vector3f(up).mul(0.1F * kick(h) + 0.3F * load));
		Vector3f tilted = new Vector3f(up).add(new Vector3f(side).mul(0.5F * load - 0.4F * work));
		return place(new Vector3f(-3.2F, 2.2F, -0.5F).add(new Vector3f(dir).mul(9 - 2 * kick(h))), dir, tilted, 0.64F);
	}

	static void model(PlayerModel player, AvatarRenderState body) {
		Hold h = body.getData(HOLD);
		if (h == null) return;
		Matrix4f at = carried(h);
		HardwareView.reach(player, false, at.transformPosition(right(h)));
		HardwareView.reach(player, true, at.transformPosition(left(h)));
	}

	private static void part(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f at, Part part) {
		pose.pushPose();
		pose.mulPose(new Matrix4f().scale(1 / 16F).mul(at).scale(16));
		SniperModel.draw(part, pose, out, light);
		pose.popPose();
	}

	private static void draw(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f gun, Hold h) {
		part(pose, out, light, gun, Part.BODY);
		part(pose, out, light, gun, Part.GLASS);
		part(pose, out, light, new Matrix4f(gun).mul(bolt(h)), Part.BOLT);
		// The magazine: in its place, thrown away, or a new one on its way.
		if (h.load < 9.5F || h.load >= 28) part(pose, out, light, gun, Part.MAGAZINE);
		else {
			float t = h.load - 9.5F;
			if (t < 13) {
				float pull = Math.min(t, 4.5F), falls = Math.max(0, t - 4.5F);
				part(pose, out, light, new Matrix4f(gun).translate(0.35F * pull + 1.1F * falls, -1.55F * pull - 0.9F * falls - 0.3F * falls * falls, -0.22F * pull).rotateX(0.35F * falls).rotateZ(0.25F * falls), Part.MAGAZINE);
			}
			if (h.load > 18) part(pose, out, light, new Matrix4f(gun).mul(fresh(h)), Part.MAGAZINE);
		}
		// The empty case jumps out to the right and turns over.
		float t = h.bolt - 10.4F;
		if (t > 0 && t < 12) part(pose, out, light, new Matrix4f(gun).translate(-1.2F - 1.5F * t, BORE + 1.7F * t - 0.15F * t * t, 2.6F - 0.5F * t).rotateY(0.75F * t).rotateX(0.5F * t).scale(1.1F), Part.CASING);
		// A new one can be seen in the port while the bolt is open.
		float s = stroke(h), back = hill(s, 8.4F, 11, 13.2F, 16.6F);
		if (s > 12 && back > 0.02F) part(pose, out, light, new Matrix4f(gun).translate(-0.55F, BORE - 0.2F, 3.4F - 2 * back), Part.ROUND);
		if (h.since < FLASH) {
			pose.pushPose();
			pose.mulPose(new Matrix4f().scale(1 / 16F).mul(new Matrix4f(gun).translate(0, BORE - 0.1F, MUZZLE).rotateZ(h.turn).scale(1.7F * (1 - 0.3F * h.since / FLASH))).scale(16));
			HardwareView.part(pose, out, LightCoordsUtil.FULL_BRIGHT, "gun_flash", 0);
			pose.popPose();
		}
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
			draw(pose, out, light, carried(h), h);
			pose.popPose();
		}
	}

	/** In front of the own eyes. @return true if this has taken the place of the hands */
	static boolean hands(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body, float lowered) {
		LocalPlayer player = Minecraft.getInstance().player;
		Hold h = player == null ? null : hold(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), 0, 0);
		if (h == null) return false;
		if (scoped()) return true;
		boolean calm = EventView.calm();
		float size = 0.66F, breath = calm ? 0 : Mth.sin(h.time * 0.07F) * 0.1F, kick = kick(h) * (calm ? 0.4F : 1);
		float s = stroke(h), work = hill(s, 0.5F, 6, 17.5F, 23.5F), pull = hill(s, 8.4F, 11, 13.2F, 16.6F), load = hill(h.load, 0, 8, 30, 38), slap = hill(h.load, 27.6F, 28.6F, 28.8F, 32) + 0.8F * hill(h.load, 31.6F, 32.4F, 32.6F, 35);
		// At the hip, across the picture with the right side to the eyes for the bolt, and with the belly turned to them for the magazine.
		Vector3f at = new Vector3f(4.6F, -7.2F, -13).lerp(new Vector3f(-3, -6.5F, -17 + 0.9F * pull), work).add(-1.2F * load, breath + 2.4F * load + 0.9F * slap, -2.5F * load);
		Vector3f dir = new Vector3f(-0.12F, 0.06F, -1).lerp(new Vector3f(0.8F, 0.3F, -1), work).add(0.1F * load, 0.42F * load + 0.04F * slap, 0);
		Vector3f up = new Vector3f(0.3F, 1, 0).lerp(new Vector3f(-0.45F, 1, 0), work).add(0.75F * load, 0, 0);
		float in = Style.easeInOut(Math.min(1, h.aim / THROUGH));
		at.lerp(new Vector3f(0, -SIGHT * size, -10.8F * size - 5), in);
		dir.lerp(new Vector3f(0, 0, -1), in);
		up.lerp(new Vector3f(0, 1, 0), in);
		at.add(0, 0.9F * kick, 4.2F * kick);
		dir.add(0, 0.16F * kick, 0);
		Matrix4f gun = place(at, dir, up, size);
		int light = body.lightCoords;
		pose.pushPose();
		pose.translate(0, -lowered * 0.8F, 0);
		draw(pose, out, light, gun, h);
		HardwareView.limb(pose, out, light, body, false, new Vector3f(11.5F, -17, 3.5F).lerp(new Vector3f(15, -22, -4), work), gun.transformPosition(right(h)), new Vector3f(1, 0, 0), 0.95F);
		HardwareView.limb(pose, out, light, body, true, new Vector3f(-9.5F, -18, 2.5F), gun.transformPosition(left(h)), new Vector3f(-1, 0, 0), 0.95F);
		pose.popPose();
		return true;
	}

	// ------------------------------------------------------------------ in a slot, on the ground and in other hands

	private static final class Thing implements SpecialModelRenderer<Boolean> {
		@Override
		public Boolean extractArgument(ItemStack stack) {
			return true;
		}

		@Override
		public void getExtents(Consumer<Vector3fc> out) {
			for (int i = 0; i < 8; i++) out.accept(new Vector3f((i & 1) == 0 ? 0.3F : 0.7F, (i & 2) == 0 ? 0.1F : 1.1F, (i & 4) == 0 ? -0.7F : 2.8F));
		}

		@Override
		public void submit(Boolean there, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
			pose.pushPose();
			pose.translate(0.5F, 0.5F, 0.5F);
			SniperModel.whole(pose, out, light);
			pose.popPose();
		}
	}

	private record Unbaked() implements SpecialModelRenderer.Unbaked<Boolean> {
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

		@Override
		public SpecialModelRenderer<Boolean> bake(SpecialModelRenderer.BakingContext context) {
			return new Thing();
		}

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}
	}

	// ------------------------------------------------------------------ in the world and on the screen

	/** The way of the bullet: a flash first, then a trail of vapour that gets wider and fades. */
	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		SHOTS.removeIf(s -> now - s.since > TRACE || now < s.since - 5);
		if (SHOTS.isEmpty()) return;
		World3D.lights(pose, out, camera, to -> {
			for (Shot s : SHOTS) {
				float t = Math.max(0, now - s.since), old = t / TRACE, hot = Math.max(0, 1 - t / 3);
				World3D.ray(to, camera, s.from, s.to, 0.03 + 0.09 * old, Style.alpha(0xFFBFD4E8, 0.12F * (1 - old)), Style.alpha(0xFFBFD4E8, 0.5F * (1 - old)));
				if (hot > 0) World3D.ray(to, camera, s.from.lerp(s.to, Math.min(0.85, t * 0.4)), s.to, 0.05, Style.alpha(0xFFFFE2A0, 0.1F * hot), Style.alpha(0xFFFFE2A0, hot));
			}
		});
	}

	/** Everything the scope shows. Lies under the hotbar. */
	public static void scope(Draw d) {
		if (!scoped()) return;
		LocalPlayer p = Minecraft.getInstance().player;
		float w = d.width(), h = d.height(), in = Style.easeInOut((aim - THROUGH) / (1 - THROUGH)), kick = EventView.calm() ? 0 : kick(hold(p, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), 0, 0));
		float size = h * (1.02F + 0.25F * (1 - in) + 0.12F * kick), x = (w - size) / 2, y = (h - size) / 2 + 5 * kick;
		int side = 0xFF060608;
		d.rect(0, 0, x + 1, h, side);
		d.rect(x + size - 1, 0, w - x - size + 1, h, side);
		if (y > 0) d.rect(0, 0, w, y + 1, side);
		if (y + size < h) d.rect(0, y + size - 1, w, h - y - size + 1, side);
		d.at(x, y, size / 512, () -> d.g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, SCOPE, 0, 0, 0, 0, 512, 512, 512, 512));
		// The cross: thin with marks in the middle, thick towards the rim. The top stays free.
		d.at(w / 2, h / 2, size / 2 * 0.93F / 400, () -> {
			int black = 0xF0050506;
			for (int s = -1; s <= 1; s += 2) {
				bar(d, s, 0, 8, 286, 2, true, black);
				bar(d, s, 0, 286, 402, 14, true, black);
				for (int i = 1; i <= 13; i++) bar(d, s, 0, i * 21 - 1, i * 21 + 1, i % 2 == 0 ? 18 : 10, true, black);
			}
			bar(d, 1, 0, 8, 286, 2, false, black);
			bar(d, 1, 0, 286, 402, 16, false, black);
			for (int i = 1; i <= 13; i++) bar(d, 1, 0, i * 21 - 1, i * 21 + 1, i % 2 == 0 ? 26 : 14, false, black);
			d.rect(-2, -2, 4, 4, 0xFFFF3326);
		});
		float edge = w / 2 + size * 0.24F;
		// On a dark plate, because the sky behind it is as bright as the letters.
		d.rect(edge - 4, h / 2 + size * 0.045F - 4, 38, 26, 0xB0060608);
		d.shadowed(Component.literal(distance >= 0 ? distance + " m" : "--- m"), edge, h / 2 + size * 0.045F, 1, 0xFFFF5A48);
		d.shadowed(Component.literal(zoom == 0 ? "3x" : "7x"), edge, h / 2 + size * 0.045F + 12, 0.8F, 0xFFD8D8DC);
		if (in < 1) d.rect(0, 0, w, h, Style.alpha(0xFF000000, 0.8F * (1 - in)));
	}

	private static void bar(Draw d, int sign, float off, float from, float to, float wide, boolean across, int color) {
		float a = sign > 0 ? from : -to, long_ = to - from;
		if (across) d.rect(a, off - wide / 2, long_, wide, color);
		else d.rect(off - wide / 2, a, wide, long_, color);
	}

	static void hints(List<EventKeys.Hint> list) {
		if (!holds(Minecraft.getInstance().player)) return;
		var o = Minecraft.getInstance().options;
		list.add(new EventKeys.Hint(o.keyAttack, "shoot"));
		list.add(new EventKeys.Hint(o.keyUse, "scope"));
		if (scoped()) list.add(new EventKeys.Hint(Component.translatable("lockout.key.wheel"), "zoom"));
		list.add(new EventKeys.Hint(Keys.ABILITY_1, "reload"));
	}

	/** The cartridges next to the hotbar. The empty case leaves together with the real one, and the new magazine fills up one after the other. */
	private static void ammo(Draw d, Sniper.Magazine m, float x, float bottom) {
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), load = m.loading < 0 ? -1 : m.loading + partial, since = m.since + partial;
		for (int i = 0; i < Sniper.ROUNDS; i++) {
			float at = x + (i + 0.5F) * STEP;
			round(d, 2, at, bottom, 0, 1);
			if (load >= 0) {
				// What is left falls out with the old magazine.
				float out = Math.clamp((load - 9.5F) / 5, 0, 1), in = Math.clamp((load - 28 - i * 2.2F) / 5, 0, 1);
				if (i < m.rounds && out < 1) round(d, 0, at, bottom + 10 * out * out, 0, 1 - out);
				if (in > 0) round(d, 0, at, bottom - 8 * (EventView.calm() ? 0 : 1 - Style.easeBack(in)), 0, Math.min(1, in * 2.5F));
			} else if (i < m.rounds) round(d, 0, at, bottom, 0, 1);
			else if (i == m.rounds && since < Sniper.BOLT + Sniper.REST) {
				float t = m.bolt < 0 ? 0 : Math.max(0, m.bolt + partial - 10.4F);
				if (t < 12) round(d, 1, at + 1.5F * t, bottom - 3.4F * t + 0.27F * t * t, 0.22F * t, Math.min(1, (12 - t) / 5));
			}
		}
		if (load >= 0) {
			float wide = Sniper.ROUNDS * STEP - 1;
			d.rect(x + 0.5F, bottom - TALL - 4, wide, 2, 0x90000000);
			d.rect(x + 0.5F, bottom - TALL - 4, wide * Math.min(1, load / Sniper.RELOAD), 2, Style.GOLD);
		}
	}

	/** @param kind 0 for a cartridge, 1 for an empty case, 2 for the shadow of a missing one */
	private static void round(Draw d, int kind, float x, float bottom, float turn, float alpha) {
		d.at(x, bottom - TALL / 2, 1, () -> {
			d.g.pose().rotate(turn);
			d.g.pose().translate(-3.5F, -8);
			d.g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, CARTRIDGE, 0, 0, 7 * kind, 0, 7, 16, 21, 16, Style.alpha(0xFFFFFFFF, alpha));
		});
	}

	/** @return true if the event has its sign here */
	static boolean draw(Draw d, EventView.Live l) {
		if (!l.id().equals("sniper")) return false;
		LocalPlayer p = Minecraft.getInstance().player;
		if (CameraRig.onStage() || p == null || p.isSpectator()) return true;
		float cx = d.width() / 2F, cy = d.height() / 2F;
		if (holds(p)) {
			ammo(d, gun(p).magazine, d.width() / 2 + 97, d.height() - 4);
		}
		float age = EventView.now() - hitSince;
		if (age >= 0 && age < 9) {
			float fade = 1 - age / 9;
			int color = Style.alpha(head ? 0xFFFF4A3A : 0xFFFFFFFF, fade);
			for (int i = 5; i < 11; i++) for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) d.rect(cx + sx * i - 0.5F, cy + sy * i - 0.5F, 1, 1, color);
		}
		if ((head || killed) && age >= 0 && age < 34) {
			float in = EventView.calm() ? 1 : Style.easeBack(Math.min(1, age / 5)), gone = Math.clamp((34 - age) / 8, 0, 1);
			d.centeredShadowed(Component.translatable("event.lockout.sniper." + (head ? "head" : "kill")), cx, cy - 56, 1.7F * in, Style.alpha(head ? 0xFFFF5A48 : 0xFFFFC83D, gone));
			d.centeredShadowed(Component.literal(far + " m"), cx, cy - 38, 1, Style.alpha(0xFFFFFFFF, gone));
		}
		return true;
	}
}
