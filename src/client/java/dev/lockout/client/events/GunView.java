package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.GatlingBow;
import dev.lockout.events.Shotgun;
import dev.lockout.game.Marks;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The bow with the minigun and the shotgun: how they are held, how they move, and how they throw their owner around. */
public final class GunView {
	/** Everything that moves on the gun of one player. */
	private static final class Gun {
		final Shotgun.Magazine magazine = new Shotgun.Magazine();
		float heat, credit = 1, angle, angleBefore, kick, kickBefore, turn;
		/** Ticks since the last fire out of the barrel. */
		int flash = 100;
		/** Barrel of the last shot, 0 or 1. */
		int barrel;

		void fired(float strong) {
			kick = Math.min(1, kick + strong);
			flash = 0;
			turn = RANDOM.nextFloat() * Mth.TWO_PI;
		}
	}

	/** @param load how far the loading is, 0 to 1, or -1 */
	private record Hold(boolean bow, float angle, float kick, float flash, float turn, int barrel, float load, float heat, float time, float yaw, float pitch) {
	}

	private record Shot(Vec3 from, List<Vec3> ends, float since) {
	}

	private static final RenderStateDataKey<Hold> HOLD = RenderStateDataKey.create(() -> "lockout:gun");
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Map<Integer, Gun> GUNS = new HashMap<>();
	private static final List<Shot> SHOTS = new ArrayList<>();
	/** Joints of the models, see tools/make_guns.py. */
	private static final Vector3f BARRELS = new Vector3f(0, 3.2F, 4.2F), HINGE = new Vector3f(0, 1.6F, 5.6F);
	private static final float FLASH = 1.6F, TRACE = 3;
	private static int tricks;
	private static boolean spun;
	private static float trickSince = -1000;

	private GunView() {
	}

	static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Carried(avatar));
		});
	}

	static void clear() {
		GUNS.clear();
		SHOTS.clear();
		trickSince = -1000;
	}

	private static Gun gun(Player p) {
		return GUNS.computeIfAbsent(p.getId(), id -> new Gun());
	}

	private static boolean bow(Player p) {
		return p.getMainHandItem().has(Marks.GATLING);
	}

	static boolean shotgun(Player p) {
		return p != null && p.getMainHandItem().is(Marks.SHOTGUN);
	}

	static boolean holds(Player p) {
		return bow(p) || shotgun(p);
	}

	// ------------------------------------------------------------------ shooting

	/** A click with the shotgun in the hand. Shot and recoil come at once, the server only looks at what was hit. */
	static void trigger(LocalPlayer p) {
		if (!EventView.active("shotgun") || !p.isAlive() || p.isSpectator()) return;
		Gun g = gun(p);
		int barrel = g.magazine.shells % 2;
		if (!g.magazine.shoot(0)) {
			if (g.magazine.shells == 0 && g.magazine.since > 2) HardwareView.play(p, "gear.tick", 0.4F, 1.5F);
			return;
		}
		g.barrel = barrel;
		ClientMatch.send("event", Shotgun.aim(p.getYRot(), p.getXRot()), 0);
		blast(p, g);
		EventCamera.shake(0.45F);
		EventCamera.kick(barrel == 0 ? 2.2F : -2.2F);
		if (p.isPassenger() || p.getAbilities().flying) return;
		Vec3 back = p.getLookAngle().scale(-1), v = p.getDeltaMovement();
		// First it stops whatever goes against it. That is why one shot is enough to catch a fall.
		double along = v.dot(back);
		if (along < 0) v = v.subtract(back.scale(along * 0.9));
		v = v.add(back.scale(Shotgun.KICK));
		if (p.onGround()) v = new Vec3(v.x, Math.max(v.y, 0.28), v.z);
		p.setDeltaMovement(v);
		p.resetFallDistance();
	}

	private static void blast(Player p, Gun g) {
		g.fired(1);
		HardwareView.play(p, "gun.blast", 1.3F, 0.95F + RANDOM.nextFloat() * 0.1F);
		Vec3 look = p.getLookAngle(), at = muzzle(p, 1.4);
		for (int i = 0; i < 7; i++) p.level().addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, look.x * 0.12 + RANDOM.nextGaussian() * 0.03, look.y * 0.12 + RANDOM.nextGaussian() * 0.03, look.z * 0.12 + RANDOM.nextGaussian() * 0.03);
	}

	private static Vec3 muzzle(Player p, double ahead) {
		Vec3 look = p.getLookAngle();
		return p.getEyePosition().add(look.scale(ahead)).add(Vec3.directionFromRotation(0, p.getYRot() + 90).scale(0.28)).add(0, -0.25, 0);
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		Minecraft client = Minecraft.getInstance();
		switch (what) {
			case "shotgun_shot" -> {
				var list = tag.getListOrEmpty("ends");
				List<Vec3> ends = new ArrayList<>();
				for (int i = 0; i + 2 < list.size(); i += 3) ends.add(new Vec3(list.getDoubleOr(i, 0), list.getDoubleOr(i + 1, 0), list.getDoubleOr(i + 2, 0)));
				SHOTS.add(new Shot(at, ends, now));
				if (client.level.getEntity(tag.getIntOr("entity", -1)) instanceof AbstractClientPlayer p && p != client.player) {
					Gun g = gun(p);
					g.barrel = g.magazine.shells % 2;
					if (!g.magazine.shoot(100)) g.magazine.shells = 0;
					blast(p, g);
				}
			}
			case "shotgun_trick" -> {
				if (client.player == null) return true;
				gun(client.player).magazine.fill();
				tricks = tag.getIntOr("n", 1);
				spun = tag.getBooleanOr("spin", false);
				trickSince = now;
				HardwareView.play(client.player, "gun.trick", 0.8F, Math.min(1.6F, 0.92F + 0.08F * tricks));
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick(ClientLevel level) {
		GUNS.keySet().removeIf(id -> !(level.getEntity(id) instanceof Player p) || !holds(p) && !EventView.active("shotgun") && !EventView.active("gatling_bow"));
		for (AbstractClientPlayer p : level.players()) {
			if (!holds(p) && !GUNS.containsKey(p.getId())) continue;
			Gun g = gun(p);
			g.kickBefore = g.kick;
			g.kick *= 0.62F;
			g.flash++;
			g.angleBefore = g.angle;
			boolean fires = bow(p) && GatlingBow.fires(p);
			if (fires) {
				g.credit += GatlingBow.rate(g.heat);
				if (g.credit >= 1) {
					g.credit %= 1;
					g.fired(0.3F + 0.15F * g.heat);
					HardwareView.play(p, "gun.shot", 0.75F, 0.82F + 0.5F * g.heat + RANDOM.nextFloat() * 0.06F);
					// In front of the own eyes only a little of it, otherwise nobody would see where they shoot.
					boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
					Vec3 at = muzzle(p, own ? 2.6 : 1.5), look = p.getLookAngle();
					if (g.heat > 0.4F && (!own || p.tickCount % 5 == 0)) level.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, look.x * 0.1, look.y * 0.1 + 0.02, look.z * 0.1);
				}
			} else g.credit = Math.min(1, g.credit + 0.1F);
			g.heat = GatlingBow.heat(g.heat, fires);
			// Sixty degrees are one barrel, so at the end they only blur.
			g.angle += fires ? 0.12F + 0.95F * g.heat : 0.5F * g.heat * g.heat;
			if (!fires && g.heat > 0.45F && p.tickCount % 3 == 0 && bow(p)) {
				Vec3 at = muzzle(p, 1.7);
				level.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, 0, 0.03, 0);
			}
			HardwareView.Loop loop = HardwareView.loop(p, "gun.spin", 0.15F + 0.45F * g.heat, () -> bow(p) && (GatlingBow.fires(p) || gun(p).heat > 0.25F));
			if (loop != null) loop.tone = 0.55F + 1.15F * g.heat;
			if (shotgun(p)) load(p, g);
		}
	}

	private static void load(Player p, Gun g) {
		int before = g.magazine.loading, shells = g.magazine.shells;
		g.magazine.tick();
		int now = g.magazine.loading;
		if (now == 0 && before < 0) HardwareView.play(p, "gun.open", 0.7F, 1);
		if (now == 3) HardwareView.play(p, "gun.casing", 0.4F, 0.95F + RANDOM.nextFloat() * 0.1F);
		if (now == 8 && shells == 0 || now == 11) HardwareView.play(p, "gun.shell", 0.7F, now == 8 ? 0.95F : 1.05F);
		if (now == Shotgun.RELOAD - 3) HardwareView.play(p, "gun.close", 0.85F, 1);
	}

	/** The machine pushes the other way. Movement belongs to the client. */
	static void move(LocalPlayer p) {
		if (!bow(p) || !GatlingBow.fires(p) || p.isPassenger() || p.getAbilities().flying || !EventView.active("gatling_bow")) return;
		double strong = GatlingBow.thrust(gun(p).heat);
		Vec3 look = p.getLookAngle(), v = p.getDeltaMovement();
		double y = v.y;
		if (look.y < 0) y = Math.min(v.y - look.y * strong, Math.max(v.y, 0.62));
		else y -= look.y * strong * 0.4;
		p.setDeltaMovement(v.x - look.x * strong * 0.65, y, v.z - look.z * strong * 0.65);
		p.resetFallDistance();
		EventCamera.shake(0.05F + 0.2F * gun(p).heat);
	}

	static boolean any() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && holds(p);
	}

	/** The head goes back a little with every shot. */
	static Vec3 offset(LocalPlayer p, float partial) {
		Gun g = GUNS.get(p.getId());
		if (g == null || !holds(p) || EventView.calm()) return Vec3.ZERO;
		return p.getViewVector(partial).scale(-0.09 * Mth.lerp(partial, g.kickBefore, g.kick));
	}

	// ------------------------------------------------------------------ in the hands of a player

	private static Hold hold(Player p, float partial, float yaw, float pitch) {
		if (!holds(p) || p.isSpectator()) return null;
		Gun g = gun(p);
		int loading = g.magazine.loading;
		return new Hold(bow(p), Mth.lerp(partial, g.angleBefore, g.angle), Mth.lerp(partial, g.kickBefore, g.kick), g.flash + partial, g.turn, g.barrel,
				loading < 0 ? -1 : Math.min(1, (loading + partial) / Shotgun.RELOAD), g.heat, p.tickCount + partial, yaw, pitch);
	}

	static void extract(Player player, AvatarRenderState body) {
		Hold hold = hold(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), body.yRot, body.xRot);
		if (hold != null) {
			HardwareView.empty(body);
			if (!player.isPassenger()) {
				body.bodyRot += body.yRot;
				body.yRot = 0;
				hold = new Hold(hold.bow, hold.angle, hold.kick, hold.flash, hold.turn, hold.barrel, hold.load, hold.heat, hold.time, 0, hold.pitch);
			}
		}
		body.setData(HOLD, hold);
	}

	/** From pixels of a gun to pixels of the pose. */
	private static Matrix4f aim(Vector3f at, Vector3f dir, Vector3f up, float size) {
		Vector3f z = new Vector3f(dir).normalize(), x = new Vector3f(up).cross(z).normalize();
		return new Matrix4f().translate(at).mul(new Matrix4f(new Matrix3f(x, new Vector3f(z).cross(x), z))).scale(size);
	}

	/** In the space of the model of a player: y goes down and forward is -z. */
	private static Matrix4f carried(Hold h) {
		float y = h.yaw * Mth.DEG_TO_RAD, p = h.pitch * Mth.DEG_TO_RAD;
		Vector3f dir = new Vector3f(-Mth.sin(y) * Mth.cos(p), Mth.sin(p), -Mth.cos(y) * Mth.cos(p));
		// Never quite parallel to the way it looks.
		Vector3f up = new Vector3f(0, -Mth.cos(p), -Mth.sin(p)).rotateY(-y);
		float open = open(h);
		dir.add(new Vector3f(up).mul(0.12F * h.kick + 0.25F * open));
		Vector3f at = h.bow ? new Vector3f(-2.6F, 6.2F, -0.5F) : new Vector3f(-2.8F, 3.8F, -0.5F);
		return aim(at.add(new Vector3f(dir).mul((h.bow ? 8.6F : 7.6F) - 1.6F * h.kick)), dir, up, h.bow ? 0.82F : 0.8F);
	}

	static void model(PlayerModel player, AvatarRenderState body) {
		Hold h = body.getData(HOLD);
		if (h == null) return;
		Matrix4f at = carried(h);
		HardwareView.reach(player, false, at.transformPosition(right(h)));
		HardwareView.reach(player, true, at.transformPosition(left(h)));
	}

	private static Vector3f right(Hold h) {
		return h.bow ? new Vector3f(0, -1.4F, -0.4F) : new Vector3f(0, -1, -2.6F);
	}

	/** Under the barrels, and while loading with the new shells behind them. */
	private static Vector3f left(Hold h) {
		if (h.bow) return new Vector3f(1.2F, 0, 6.2F);
		Vector3f fore = barrels(h).transformPosition(new Vector3f(0.4F, -2.4F, 5)), breech = barrels(h).transformPosition(new Vector3f(1.6F, 0.6F, -3.2F));
		float in = h.load < 0 ? 0 : Style.easeInOut(Math.clamp((h.load - 0.16F) / 0.16F, 0, 1)) * Style.easeInOut(Math.clamp((0.86F - h.load) / 0.16F, 0, 1));
		return fore.lerp(breech, in);
	}

	/** How far the barrels hang down. */
	private static float open(Hold h) {
		if (h.bow || h.load < 0) return 0;
		return Style.easeInOut(Math.clamp(h.load / 0.18F, 0, 1)) * (1 - Math.clamp((h.load - 0.8F) / 0.12F, 0, 1));
	}

	private static Matrix4f barrels(Hold h) {
		return new Matrix4f().translate(HINGE).rotateX(0.72F * open(h));
	}

	private static Matrix4f blocks(Matrix4f pixels) {
		return new Matrix4f().scale(1 / 16F).mul(pixels).scale(16);
	}

	private static void part(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f at, String name) {
		pose.pushPose();
		pose.mulPose(blocks(at));
		HardwareView.part(pose, out, light, name, 0);
		pose.popPose();
	}

	private static void draw(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f gun, Hold h) {
		part(pose, out, light, gun, h.bow ? "gatling_bow_body" : "shotgun_body");
		Matrix4f barrels = new Matrix4f(gun).mul(h.bow ? new Matrix4f().translate(BARRELS).rotateZ(h.angle) : barrels(h));
		part(pose, out, light, barrels, h.bow ? "gatling_bow_barrels" : "shotgun_barrels");
		if (h.flash < FLASH) {
			float size = (h.bow ? 0.55F + 0.35F * h.heat : 1.15F) * (1 - 0.35F * h.flash / FLASH);
			Matrix4f fire = h.bow ? new Matrix4f(gun).translate(BARRELS).translate(0, 1.75F, 15.2F) : new Matrix4f(barrels).translate(h.barrel == 0 ? -1.02F : 1.02F, 0.15F, 15.6F);
			part(pose, out, LightCoordsUtil.FULL_BRIGHT, fire.rotateZ(h.turn).scale(size), "gun_flash");
		}
		if (h.bow || h.load < 0) return;
		for (int i = 0; i < 2; i++) {
			float x = i == 0 ? -1.02F : 1.02F;
			// The old ones jump out over the shoulder, the new ones slide in one after the other.
			float away = (h.load - 0.12F) / 0.3F, in = Math.clamp((h.load - 0.36F - i * 0.16F) / 0.14F, 0, 1);
			if (away > 0 && away < 1) part(pose, out, light, new Matrix4f(barrels).translate(x * (1 + 1.5F * away), 0.15F + 11 * away - 9 * away * away, 1 - 15 * away).rotateX(-7 * away), "shotgun_shell");
			if (in > 0) part(pose, out, light, new Matrix4f(barrels).translate(x, 0.15F + 1.2F * (1 - in), 1.3F - 7 * (1 - Style.easeInOut(in))), "shotgun_shell");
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

	/** In front of the own eyes. @return true if there was something to draw */
	static boolean hands(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body, float lowered) {
		LocalPlayer player = Minecraft.getInstance().player;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Hold h = player == null ? null : hold(player, partial, 0, 0);
		if (h == null) return false;
		int light = body.lightCoords;
		float open = open(h), breath = EventView.calm() ? 0 : Mth.sin(h.time * 0.08F) * 0.1F, strong = EventView.calm() ? 0.4F : 1;
		pose.pushPose();
		pose.translate(0, -lowered * 0.8F, 0);
		Matrix4f at;
		if (h.bow) {
			float shiver = h.heat * h.kick * 0.5F * strong;
			at = aim(new Vector3f(6.6F + Mth.sin(h.time * 9) * shiver, -8.2F + breath + Mth.cos(h.time * 7) * shiver, -15.5F + 2.2F * h.kick * strong), new Vector3f(-0.13F, 0.05F + 0.06F * h.kick * strong, -1), new Vector3f(0.62F, 1, 0), 0.66F);
		} else {
			at = aim(new Vector3f(5.4F - 1.6F * open, -6.6F + breath + 0.8F * open + 0.8F * h.kick * strong, -11.8F + 3.4F * h.kick * strong), new Vector3f(-0.1F - 0.22F * open, 0.05F + 0.3F * h.kick * strong + 0.2F * open, -1), new Vector3f(-0.06F - 0.35F * open, 1, 0), 0.78F);
		}
		draw(pose, out, light, at, h);
		HardwareView.limb(pose, out, light, body, false, new Vector3f(11.5F, -17, 3.5F), at.transformPosition(right(h)), new Vector3f(1, 0, 0), 0.95F);
		HardwareView.limb(pose, out, light, body, true, new Vector3f(-9.5F, -18, 2.5F), at.transformPosition(left(h)), new Vector3f(-1, 0, 0), 0.95F);
		pose.popPose();
		return true;
	}

	// ------------------------------------------------------------------ in the world and on the screen

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		SHOTS.removeIf(s -> now - s.since > TRACE || now < s.since - 5);
		for (Shot s : SHOTS) {
			float t = Math.clamp((now - s.since) / TRACE, 0, 1), left = 1 - t;
			for (Vec3 end : s.ends) {
				// Light that runs along the way, so nobody sees a fan of sticks.
				Vec3 a = s.from.lerp(end, Math.min(0.9, t * 0.9)), side = end.subtract(a).cross(a.subtract(camera));
				if (side.lengthSqr() < 1.0E-8) continue;
				side = side.normalize().scale(0.018);
				int bright = (int) (left * 190) << 24 | 0xFFE2A0;
				World3D.light(pose, out, camera, a.add(side), a.subtract(side), end.subtract(side), end.add(side), 0x00FFE2A0, 0x00FFE2A0, bright, bright);
			}
		}
	}

	/** @return true if the event has its sign here */
	static boolean draw(Draw d, EventView.Live l) {
		boolean bow = l.id().equals("gatling_bow");
		if (!bow && !l.id().equals("shotgun")) return false;
		LocalPlayer p = Minecraft.getInstance().player;
		if (CameraRig.onStage() || p == null || p.isSpectator()) return true;
		float cx = d.width() / 2F, cy = d.height() / 2F;
		if (bow) {
			Gun g = GUNS.get(p.getId());
			if (g == null || !bow(p) || g.heat <= 0) return true;
			d.rect(cx - 21, cy + 13, 42, 4, 0x90000000);
			d.rect(cx - 20, cy + 14, 40 * g.heat, 2, Style.mix(0xFFFFD45A, 0xFFFF4A1E, g.heat));
			return true;
		}
		if (shotgun(p)) {
			Shotgun.Magazine m = gun(p).magazine;
			for (int i = 0; i < Shotgun.SHELLS; i++) {
				float x = cx + 10 + i * 6, y = cy - 5, full = i < m.shells ? 1 : m.loading < 0 ? 0 : Math.clamp((m.loading - 8F - 3 * i) / 4, 0, 1);
				d.rect(x - 1, y - 1, 6, 12, 0x90000000);
				if (full <= 0) continue;
				d.rect(x, y + 8 - 8 * full, 4, 8 * full, 0xFFD8372B);
				d.rect(x, y + 8, 4, 2, 0xFFE9BC55);
			}
		}
		float age = EventView.now() - trickSince;
		if (age >= 0 && age < 32) {
			Component text = Component.translatable("event.lockout.shotgun." + (spun ? "spin" : "trick"));
			if (tricks > 1) text = Component.empty().append(text).append(" ×" + tricks);
			float in = EventView.calm() ? 1 : Style.easeBack(Math.min(1, age / 5)), gone = Math.clamp((32 - age) / 8, 0, 1);
			d.centeredShadowed(text, cx, cy - 46, 1.7F * in, Style.alpha(spun ? 0xFF6FE8FF : 0xFFFFC83D, gone));
		}
		return true;
	}
}
