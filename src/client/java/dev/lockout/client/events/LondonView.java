package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.GunModel;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Glock;
import dev.lockout.events.London;
import dev.lockout.game.Marks;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** London, UK: the gang in its tracksuits, the stab from below, and the Glock in every hand. */
public final class LondonView {
	/** What one of them is doing. Times are those of the event. */
	private static final class Act {
		float stab = -1000, shot = -1000, load = -1000;
		/** How far the pistol is raised. */
		float aim, before;
	}

	/** @param stab ticks since the arm went back @param shot ticks since the last shot @param load ticks since the last of seven */
	private record Look(boolean knife, float stab, float shot, float load, float aim) {
	}

	private record Trace(Vec3 from, Vec3 to, float since) {
	}

	private record Shell(Vec3 at, Vec3 way, float since, float turn, int light) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:london");
	private static final Identifier ZOMBIE = Lockout.id("textures/entity/london_zombie.png"), SKELETON = Lockout.id("textures/entity/london_skeleton.png");
	private static final GunModel KNIFE = new GunModel("knife");
	private static final Map<Integer, Act> ACTS = new HashMap<>();
	private static final List<Trace> TRACES = new ArrayList<>();
	private static final List<Shell> SHELLS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static final float TRACE = 3, FLASH = 1.6F, FALL = 16;
	private static Gangster gangster;
	private static float last = -1000;
	private static float turn;

	/** See tools/make_london.py: body and slide. The slide stays open when the last shot is gone. */
	static final CyberGun GLOCK = new CyberGun("glock", Marks.GLOCK, new Vector3f(0, -2.2F, -1.5F), new Vector3f(0.5F, -2.9F, -0.6F), new Vector3f(0, 2.3F, 8.3F)) {
		@Override
		void parts(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f gun, Hold h) {
			pistol(pose, out, light, gun, h.since(), h.heat() > 0);
		}

		@Override
		float aim(Player p) {
			return 0;
		}

		/** Empty or not. */
		@Override
		float heat(Player p) {
			return loaded(p) ? 0 : 1;
		}

		@Override
		float stretch() {
			return 9.6F;
		}

		@Override
		float outside() {
			return 0.7F;
		}

		@Override
		float inside() {
			return 0.8F;
		}

		@Override
		Vector3f hip() {
			return new Vector3f(4.6F, -5.6F, -13);
		}
	};

	private LondonView() {
	}

	static void clear() {
		ACTS.clear();
		TRACES.clear();
		SHELLS.clear();
		last = -1000;
	}

	private static boolean on() {
		EventView.Live live = EventView.get("london");
		return live != null && live.started() && live.left() > 0;
	}

	// ------------------------------------------------------------------ the pistol in the own hand

	static boolean loaded(Player p) {
		return GLOCK.holds(p) && Glock.rounds(p.getMainHandItem()) > 0;
	}

	/** Shot and recoil come at once, the server only looks at what was hit. */
	static void trigger(LocalPlayer p) {
		if (!p.isAlive() || p.isSpectator() || !ClientMatch.state.isPlaying()) return;
		float now = EventView.now();
		if (now >= last && now - last < Glock.PAUSE) return;
		last = now;
		if (!loaded(p)) {
			HardwareView.play(p, "gear.tick", 0.5F, 1.6F);
			return;
		}
		ClientMatch.send("event", Glock.aim(p.getYRot(), p.getXRot()), 0);
		GLOCK.shot(p);
		turn = RANDOM.nextFloat() * Mth.TWO_PI;
		HardwareView.play(p, "london.glock", 1.2F, 0.97F + RANDOM.nextFloat() * 0.06F);
		EventCamera.shake(0.25F);
		EventCamera.kick(RANDOM.nextBoolean() ? 1 : -1);
		Vec3 look = p.getLookAngle(), right = Vec3.directionFromRotation(0, p.getYRot() + 90);
		shell(p, p.getEyePosition().add(look.scale(0.7)).add(right.scale(0.28)).add(0, -0.2, 0), right);
	}

	private static void shell(Entity by, Vec3 at, Vec3 right) {
		BlockPos pos = BlockPos.containing(at);
		int light = LightCoordsUtil.pack(by.level().getBrightness(LightLayer.BLOCK, pos), by.level().getBrightness(LightLayer.SKY, pos));
		SHELLS.add(new Shell(at, right.scale(0.11 + RANDOM.nextFloat() * 0.05).add(0, 0.16 + RANDOM.nextFloat() * 0.05, 0), EventView.now(), RANDOM.nextFloat() * 6, light));
	}

	private static void pistol(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f gun, float since, boolean empty) {
		float back = empty ? 2.1F : since < 1 ? 2.3F : 2.3F * Math.max(0, 1 - (since - 1) / 1.6F);
		GLOCK.part(pose, out, light, gun, 0, false, -1);
		GLOCK.part(pose, out, light, new Matrix4f(gun).translate(0, 0, -back), 1, false, -1);
		if (since < 0 || since >= FLASH) return;
		pose.pushPose();
		pose.mulPose(new Matrix4f().scale(1 / 16F).mul(new Matrix4f(gun).translate(0, 2.3F, 8.6F).rotateZ(turn).scale(0.8F * (1 - 0.35F * since / FLASH))).scale(16));
		HardwareView.part(pose, out, LightCoordsUtil.FULL_BRIGHT, "gun_flash", 0);
		pose.popPose();
	}

	// ------------------------------------------------------------------ what happens

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.startsWith("london_")) return false;
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) return true;
		if (what.equals("london_siren")) {
			HardwareView.play(client.player, "london.siren", 0.55F, 1);
			return true;
		}
		if (!(client.level.getEntity(tag.getIntOr("entity", -1)) instanceof LivingEntity who)) return true;
		switch (what) {
			case "london_stab" -> {
				act(who).stab = now;
				HardwareView.play(who, "london.draw", 0.7F, 0.95F + RANDOM.nextFloat() * 0.1F);
			}
			case "london_in" -> HardwareView.play(who, "london.stab", 1.1F, 0.92F + RANDOM.nextFloat() * 0.12F);
			case "london_miss" -> HardwareView.play(who, "london.swish", 0.8F, 0.95F + RANDOM.nextFloat() * 0.1F);
			case "london_load" -> {
				act(who).load = now;
				HardwareView.play(who, "gun.casing", 0.6F, 1.1F);
			}
			case "london_shot" -> {
				Vec3 from = EventView.point(tag.getCompoundOrEmpty("from"));
				if (from == null || at == null) return true;
				TRACES.add(new Trace(from, at, now));
				if (who == client.player) return true;
				if (who instanceof Player p) GLOCK.shot(p);
				else act(who).shot = now;
				HardwareView.play(who, "london.glock", 2.2F, 0.95F + RANDOM.nextFloat() * 0.08F);
				Vec3 way = at.subtract(from).normalize();
				shell(who, from.subtract(way.scale(0.5)), way.cross(new Vec3(0, 1, 0)).normalize());
				for (int i = 0; i < 3; i++) client.level.addParticle(ParticleTypes.SMOKE, from.x, from.y, from.z, way.x * 0.06 + RANDOM.nextGaussian() * 0.02, 0.02, way.z * 0.06 + RANDOM.nextGaussian() * 0.02);
			}
			default -> {
			}
		}
		return true;
	}

	private static Act act(LivingEntity e) {
		return ACTS.computeIfAbsent(e.getId(), id -> new Act());
	}

	static void tick(ClientLevel level) {
		float now = EventView.now();
		ACTS.entrySet().removeIf(e -> !(level.getEntity(e.getKey()) instanceof Mob));
		for (var entry : ACTS.entrySet()) {
			Act a = entry.getValue();
			if (!(level.getEntity(entry.getKey()) instanceof Mob m)) continue;
			a.before = a.aim;
			a.aim = Mth.approach(a.aim, m.isAggressive() && m.isAlive() ? 1 : 0, 0.18F);
			float load = now - a.load;
			if (load >= 20 && load < 21) HardwareView.play(m, "gun.shell", 0.7F, 1.2F);
			if (load >= London.RELOAD - 8 && load < London.RELOAD - 7) HardwareView.play(m, "gun.close", 0.7F, 1.35F);
		}
	}

	// ------------------------------------------------------------------ their bodies

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(state instanceof HumanoidRenderState) || !London.member(entity) || !on()) {
			if (state.getData(LOOK) != null) state.setData(LOOK, null);
			return;
		}
		Act a = act((LivingEntity) entity);
		float now = EventView.now(), partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		state.setData(LOOK, new Look(London.KNIVES.contains(entity.getType()), now - a.stab, now - a.shot, now - a.load, Style.easeInOut(Mth.lerp(partial, a.before, a.aim))));
	}

	public static boolean is(LivingEntityRenderState state) {
		return state.getData(LOOK) != null && !state.isInvisible;
	}

	/** Instead of the body the game would draw. */
	public static boolean draw(LivingEntityRenderState living, PoseStack pose, SubmitNodeCollector out, int light, int overlay, int tint, int outline) {
		if (!(living instanceof HumanoidRenderState state) || !is(living)) return false;
		Look look = state.getData(LOOK);
		if (gangster == null) gangster = new Gangster(layer().bakeRoot());
		pose.pushPose();
		if (state.isBaby) {
			pose.translate(0, 0.75F, 0);
			pose.scale(0.5F, 0.5F, 0.5F);
		}
		out.submitModel(gangster, state, pose, RenderTypes.entityCutout(look.knife ? ZOMBIE : SKELETON), light, overlay, tint, null, outline);
		gangster.setupAnim(state);
		gangster.root().translateAndRotate(pose);
		gangster.rightArm.translateAndRotate(pose);
		// In the hand, along the arm or forwards from it.
		if (look.knife) {
			Matrix4f at = CyberGun.place(new Vector3f(-1, 9.6F, -0.2F), new Vector3f(0, 0.5F, -0.87F), new Vector3f(0, -0.87F, -0.5F), 0.9F).translate(0, 0, 1);
			pose.mulPose(new Matrix4f().scale(1 / 16F).mul(at).scale(16));
			KNIFE.draw(0, pose, out, light, false, -1);
		} else {
			// Held sideways, of course.
			float roll = 1.15F * look.aim;
			Matrix4f at = CyberGun.place(new Vector3f(-1, 10.2F, -0.3F), new Vector3f(0, 1, -0.06F), new Vector3f(Mth.sin(roll), 0, -Mth.cos(roll)), 0.82F).translate(0, 2, 1.4F);
			pistol(pose, out, light, at, look.shot, look.load >= 0 && look.load < London.RELOAD - 8);
		}
		pose.popPose();
		return true;
	}

	/** 128 x 128 pixels of skin, and the picture has four for each of them. */
	private static LayerDefinition layer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		CubeDeformation none = CubeDeformation.NONE, cloth = new CubeDeformation(0.35F), thin = new CubeDeformation(0.25F);
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8, none), PartPose.ZERO);
		PartDefinition cap = head.addOrReplaceChild("hat", CubeListBuilder.create()
				.texOffs(0, 16).addBox(-4.5F, -10.6F, -4.5F, 9, 5, 9, new CubeDeformation(0.1F))
				.texOffs(36, 16).addBox(-4, -11.6F, -4, 8, 1, 8, new CubeDeformation(0.05F))
				.texOffs(0, 112).addBox(-1, -12.1F, -1, 2, 1, 2, new CubeDeformation(-0.1F)), PartPose.ZERO);
		cap.addOrReplaceChild("brim", CubeListBuilder.create().texOffs(32, 0).addBox(-5, -0.5F, -4, 10, 1, 4, new CubeDeformation(0, -0.15F, 0)), PartPose.offsetAndRotation(0, -6, -4.4F, 0.1F, 0, 0));
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 32).addBox(-4, 0, -2, 8, 12, 4, none)
				.texOffs(24, 32).addBox(-4, 0.2F, -2, 8, 11, 4, cloth)
				.texOffs(48, 32).addBox(-3.5F, -0.7F, -2.5F, 7, 2, 5, none), PartPose.ZERO);
		// Thirteen links in a bow from one shoulder to the other
		for (int i = 0; i < 13; i++) {
			double a = Math.PI * i / 12;
			float x = (float) (-Math.cos(a) * 2.9), y = (float) (0.3 + Math.pow(Math.sin(a), 0.8) * 4.2);
			boolean flat = i % 2 == 0;
			body.addOrReplaceChild("link" + i, CubeListBuilder.create().texOffs(flat ? 60 : 68, 64).addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1, flat ? new CubeDeformation(0.12F, 0.02F, -0.18F) : new CubeDeformation(0.05F, -0.15F, -0.05F)),
					PartPose.offsetAndRotation(x, y, -2.85F, 0, 0, (float) Math.atan2(Math.cos(a) * 4.2, Math.sin(a) * 2.9)));
		}
		root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(0, 48).addBox(-3, -2, -2, 4, 12, 4, none).texOffs(16, 48).addBox(-3, -2, -2, 4, 9, 4, cloth), PartPose.offset(-5, 2, 0));
		root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(32, 48).addBox(-1, -2, -2, 4, 12, 4, none).texOffs(48, 48).addBox(-1, -2, -2, 4, 9, 4, cloth), PartPose.offset(5, 2, 0));
		root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 64).addBox(-2, 0, -2, 4, 10, 4, thin).texOffs(32, 64).addBox(-2, 9, -3.5F, 4, 3, 6, new CubeDeformation(0.3F, 0, 0.1F)), PartPose.offset(-1.9F, 12, 0));
		root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(16, 64).addBox(-2, 0, -2, 4, 10, 4, thin).texOffs(32, 64).mirror().addBox(-2, 9, -3.5F, 4, 3, 6, new CubeDeformation(0.29F, 0, 0.1F)), PartPose.offset(1.9F, 12, 0));
		return LayerDefinition.create(mesh, 128, 128);
	}

	public static final class Gangster extends HumanoidModel<HumanoidRenderState> {
		private Gangster(ModelPart root) {
			super(root);
		}

		@Override
		public void setupAnim(HumanoidRenderState s) {
			super.setupAnim(s);
			Look look = s.getData(LOOK);
			if (look == null) return;
			if (s.isBaby) head.xScale = head.yScale = head.zScale = 1.5F;
			// A walk with a lot of shoulder, arms a little away from the body
			float speed = Math.min(1, s.walkAnimationSpeed), step = Mth.cos(s.walkAnimationPos * 0.6662F), breath = Mth.sin(s.ageInTicks * 0.067F) * 0.04F;
			body.yRot = step * speed * 0.14F;
			rightArm.xRot = -step * speed * 0.55F + breath;
			leftArm.xRot = step * speed * 0.75F - breath;
			rightArm.yRot = leftArm.yRot = 0;
			rightArm.zRot = 0.13F + breath;
			leftArm.zRot = -0.13F - breath;
			if (look.knife) stab(look);
			else shoot(look);
			// The shoulders follow the chest.
			rightArm.z += Mth.sin(body.yRot) * 5;
			rightArm.x = -Mth.cos(body.yRot) * 5;
			leftArm.z -= Mth.sin(body.yRot) * 5;
			leftArm.x = Mth.cos(body.yRot) * 5;
		}

		private void stab(Look look) {
			float t = look.stab;
			if (t < 0 || t >= London.STAB) {
				lean(0.16F * look.aim);
				return;
			}
			float back = Style.easeInOut(Math.min(1, t / (London.THRUST - 2.5F))), in = Math.clamp((t - London.THRUST + 2.5F) / 2.5F, 0, 1), out = Style.easeInOut(Math.clamp((t - 14) / (London.STAB - 14F), 0, 1));
			in = in * in;
			// Once inside it goes a little further up.
			float more = Style.easeInOut(Math.clamp((t - London.THRUST - 1) / 4, 0, 1));
			float keep = (1 - out) * (back);
			float arm = Mth.lerp(in, 0.85F, -1.12F - 0.24F * more);
			rightArm.xRot = Mth.lerp(keep, rightArm.xRot, arm);
			rightArm.yRot = Mth.lerp(keep, 0, Mth.lerp(in, 0.1F, -0.32F));
			rightArm.zRot = Mth.lerp(keep, rightArm.zRot, Mth.lerp(in, 0.22F, 0.02F));
			rightArm.z -= 2.2F * in * keep;
			rightArm.y -= 0.8F * more * keep;
			body.yRot = Mth.lerp(keep, body.yRot, Mth.lerp(in, 0.38F, -0.5F));
			// The other hand holds the shoulder of whoever it is.
			leftArm.xRot = Mth.lerp(keep, leftArm.xRot, Mth.lerp(in, -0.9F, -1.5F));
			leftArm.yRot = Mth.lerp(keep, 0, 0.2F);
			lean(Mth.lerp(keep, 0.16F * look.aim, Mth.lerp(in, 0.55F, 0.35F)));
		}

		private void shoot(Look look) {
			float load = look.load >= 0 && look.load < London.RELOAD ? Style.easeInOut(Math.clamp(look.load / 7, 0, 1)) * Style.easeInOut(Math.clamp((London.RELOAD - look.load) / 7, 0, 1)) : 0;
			float kick = look.shot < 0 || look.shot > 12 ? 0 : look.shot < 1 ? look.shot : (float) Math.exp((1 - look.shot) * 0.5F);
			rightArm.xRot = Mth.lerp(look.aim, rightArm.xRot, Mth.lerp(load, -Mth.HALF_PI + head.xRot, -0.85F) - 0.45F * kick);
			rightArm.yRot = Mth.lerp(look.aim, 0, Mth.lerp(load, head.yRot, -0.45F));
			rightArm.zRot = Mth.lerp(look.aim, rightArm.zRot, 0);
			body.yRot = Mth.lerp(look.aim, body.yRot, -0.3F);
			// The left hand brings the next magazine.
			float push = load * (0.75F + 0.25F * Mth.sin(look.load * 0.35F));
			leftArm.xRot = Mth.lerp(load, leftArm.xRot, -1.05F * push);
			leftArm.yRot = Mth.lerp(load, leftArm.yRot, 0.6F);
		}

		/** Like somebody who sneaks, but only as far as said. */
		private void lean(float far) {
			body.xRot = 0.5F * far;
			rightLeg.z += 4 * far;
			leftLeg.z += 4 * far;
			head.y += 4.2F * far;
			body.y += 3.2F * far;
			leftArm.y += 3.2F * far;
			rightArm.y += 3.2F * far;
		}
	}

	// ------------------------------------------------------------------ in the world and on the screen

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		TRACES.removeIf(s -> now - s.since > TRACE || now < s.since - 5);
		SHELLS.removeIf(s -> now - s.since > FALL || now < s.since - 5);
		for (Trace s : TRACES) {
			float t = Math.clamp((now - s.since) / TRACE, 0, 1);
			Vec3 a = s.from.lerp(s.to, Math.min(0.92, t)), side = s.to.subtract(a).cross(a.subtract(camera));
			if (side.lengthSqr() < 1.0E-8) continue;
			side = side.normalize().scale(0.022);
			int bright = (int) ((1 - t) * 220) << 24 | 0xFFE2A0;
			World3D.light(pose, out, camera, a.add(side), a.subtract(side), s.to.subtract(side), s.to.add(side), 0x30FFE2A0, 0x30FFE2A0, bright, bright);
		}
		for (Shell s : SHELLS) {
			float t = now - s.since;
			Vec3 at = s.at.add(s.way.scale(t)).add(0, -0.021 * t * t, 0).subtract(camera);
			pose.pushPose();
			pose.translate(at.x, at.y, at.z);
			pose.mulPose(new Matrix4f().rotateY(s.turn).rotateX(s.turn + t * 0.9F).scale(0.85F));
			GLOCK.model.draw(2, pose, out, s.light, false, -1);
			pose.popPose();
		}
	}

	/** Seven cartridges next to the cross, for as long as there are some. */
	static void draw(Draw d) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (!GLOCK.holds(p) || CameraRig.onStage() || p.isSpectator()) return;
		float x = d.width() / 2F + 10, y = d.height() / 2F - 4;
		int rounds = Glock.rounds(p.getMainHandItem());
		if (rounds == 0) return;
		d.rect(x - 1, y - 1, Glock.ROUNDS * 3 + 1, 9, 0x90000000);
		for (int i = 0; i < rounds; i++) {
			d.rect(x + i * 3, y, 2, 2, 0xFFC9793A);
			d.rect(x + i * 3, y + 2, 2, 5, 0xFFE9BC55);
		}
	}
}
