package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.game.Marks;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The ray that makes small and big, bubbles of gum, ghosts that come three seconds late and creatures made of bricks. */
public final class DreamView {
	private record Beam(int entity, Vec3 to, boolean grow, boolean self, float at) {
	}

	private record Look(boolean ghost, boolean ray, boolean gum, boolean fallen, float mess) {
	}

	/** One brick of a creature that has come apart. */
	private static final class Brick {
		ModelPart.Cube cube;
		RenderType type;
		int light;
		/** Turns and stretches around the middle of the brick. */
		Matrix4f shape;
		Vector3f middle;
		Vec3 at, before, speed;
		Quaternionf turn = new Quaternionf(), turned = new Quaternionf();
		Vector3f axis;
		float spin, half;
		int age, clicks;
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:dream");
	private static final Identifier WHITE = Lockout.id("textures/event/white.png");
	private static final int CYAN = 0xFF46DCFF, ORANGE = 0xFFFF9D2E, PINK = 0xFFFF8AC8;
	private static final Map<Integer, Beam> BEAMS = new HashMap<>();
	private static final Map<Integer, Float> POPPED = new HashMap<>();
	private static final Map<Integer, Float> BLOWN = new HashMap<>();
	private static final List<Brick> BRICKS = new ArrayList<>();
	/** Creatures that have already come apart, by their number. */
	private static final Set<Integer> FALLEN = new HashSet<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static final net.minecraft.sounds.SoundEvent CLICK = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.bone_block.place"));
	private static float splat = -1000;
	private static long seed;
	private static int sent;

	private DreamView() {
	}

	static void clear() {
		BEAMS.clear();
		POPPED.clear();
		BLOWN.clear();
		BRICKS.clear();
		FALLEN.clear();
		splat = -1000;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		int id = tag.getIntOr("entity", -1);
		LocalPlayer own = Minecraft.getInstance().player;
		switch (what) {
			case "ray" -> BEAMS.put(id, new Beam(id, at, tag.getBooleanOr("grow", false), tag.getBooleanOr("self", false), now));
			case "gum_pop" -> {
				POPPED.put(id, now);
				BLOWN.remove(id);
				if (id == own.getId()) {
					splat = now;
					seed = RANDOM.nextLong();
					EventCamera.shake(0.8F);
					EventCamera.kick(RANDOM.nextBoolean() ? 7 : -7);
				}
			}
			case "gum_stuck" -> EventCamera.shake(0.5F);
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ hands

	static boolean gun(LocalPlayer player) {
		return player != null && player.getMainHandItem().is(Marks.SHRINK_RAY) && EventView.active("shrink_ray");
	}

	/** The ray runs as long as a key is held. */
	static void shoot(boolean attack, boolean use) {
		if (sent > 0) sent--;
		LocalPlayer player = Minecraft.getInstance().player;
		if (sent > 0 || attack == use || !gun(player) || Minecraft.getInstance().gui.screen() != null) return;
		sent = 4;
		ClientMatch.send("event", "ray", use ? 1 : 0);
	}

	// ------------------------------------------------------------------ time

	static void tick(ClientLevel level, float now) {
		BEAMS.values().removeIf(b -> now > b.at + 7);
		POPPED.values().removeIf(at -> now > at + 90);
		if (EventView.active("bubblegum")) {
			for (var p : level.players()) {
				boolean blowing = p.isUsingItem() && p.getUseItem().is(Marks.BUBBLEGUM);
				float before = BLOWN.getOrDefault(p.getId(), 0F), goal = blowing ? Math.min(1, p.getTicksUsingItem() / 95F) : 0;
				float next = blowing ? Mth.lerp(0.5F, before, goal) : before * 0.75F;
				if (next < 0.02F && !blowing) BLOWN.remove(p.getId());
				else BLOWN.put(p.getId(), next);
			}
		} else BLOWN.clear();
		if (!EventView.active("lego_world")) FALLEN.clear();
		for (Iterator<Brick> all = BRICKS.iterator(); all.hasNext(); ) if (!move(level, all.next())) all.remove();
	}

	private static boolean move(ClientLevel level, Brick b) {
		b.before = b.at;
		b.turned.set(b.turn);
		if (++b.age > 130) return false;
		b.speed = b.speed.add(0, -0.045, 0).scale(0.985);
		Vec3 next = b.at.add(b.speed);
		boolean low = solid(level, next.x, next.y - b.half, next.z);
		if (low) {
			boolean loud = b.speed.y < -0.12;
			b.speed = new Vec3(b.speed.x * 0.62, b.speed.y < -0.12 ? -b.speed.y * 0.42 : 0, b.speed.z * 0.62);
			b.spin *= loud ? 0.6F : 0.4F;
			if (loud && b.clicks++ < 3) level.playLocalSound(b.at.x, b.at.y, b.at.z, CLICK, SoundSource.BLOCKS, 0.35F, 1.6F + RANDOM.nextFloat() * 0.5F, false);
			next = new Vec3(b.at.x + b.speed.x, solid(level, b.at.x, b.at.y - b.half, b.at.z) ? b.at.y + 0.05 : b.at.y, b.at.z + b.speed.z);
		}
		if (solid(level, next.x, b.at.y, next.z)) {
			b.speed = new Vec3(-b.speed.x * 0.4, b.speed.y, -b.speed.z * 0.4);
			next = new Vec3(b.at.x, next.y, b.at.z);
		}
		b.at = next;
		b.turn.premul(new Quaternionf().rotationAxis(b.spin, b.axis));
		return true;
	}

	private static boolean solid(ClientLevel level, double x, double y, double z) {
		BlockPos pos = BlockPos.containing(x, y, z);
		var shape = level.getBlockState(pos).getCollisionShape(level, pos);
		return !shape.isEmpty() && shape.bounds().move(pos).contains(x, y, z);
	}

	// ------------------------------------------------------------------ bodies

	public static void extract(Entity entity, EntityRenderState state) {
		Look look = null;
		if (entity instanceof LivingEntity living && state instanceof LivingEntityRenderState body) {
			boolean ghost = EventView.active("echo") && ghost(entity.getId());
			if (ghost) {
				body.isInvisible = true;
				body.isInvisibleToPlayer = false;
				body.outlineColor = CYAN;
				body.nameTag = null;
			}
			Float mess = POPPED.get(entity.getId());
			boolean ray = living instanceof Player && living.getMainHandItem().is(Marks.SHRINK_RAY), gum = living instanceof Player && living.isUsingItem() && living.getUseItem().is(Marks.BUBBLEGUM);
			boolean brick = EventView.active("lego_world") && body.deathTime > 0 && !(living instanceof Player);
			if (brick) {
				// They come apart instead of falling over.
				body.deathTime = 0;
				body.hasRedOverlay = false;
			}
			if (ghost || ray || gum || brick || mess != null) look = new Look(ghost, ray, gum, brick, mess == null ? -1 : EventView.now() - mess);
			if (brick) state.setData(NUMBER, entity.getId());
		}
		state.setData(LOOK, look);
	}

	private static final RenderStateDataKey<Integer> NUMBER = RenderStateDataKey.create(() -> "lockout:dream_number");

	private static boolean ghost(int id) {
		for (int one : EventView.get("echo").data().getIntArray("ghosts").orElse(new int[0])) if (one == id) return true;
		return false;
	}

	/** Glassy blue for the ghosts, 0 for everybody else. */
	public static int tint(LivingEntityRenderState state) {
		Look look = state.getData(LOOK);
		return look != null && look.ghost ? 0x8FAEEFFF : 0;
	}

	/** After the game has put arms and legs in place. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof HumanoidRenderState body)) return;
		Look look = body.getData(LOOK);
		if (look == null) return;
		ModelPart root = model.root();
		if (!root.hasChild("right_arm") || !root.hasChild("left_arm") || !root.hasChild("head")) return;
		ModelPart right = root.getChild("right_arm"), left = root.getChild("left_arm"), head = root.getChild("head");
		if (look.ray) {
			// Both hands on the gun, straight to where the eyes are.
			right.xRot = head.xRot - Mth.HALF_PI + 0.05F;
			right.yRot = head.yRot - 0.08F;
			right.zRot = 0;
			left.xRot = head.xRot - Mth.HALF_PI + 0.15F;
			left.yRot = head.yRot + 0.55F;
			left.zRot = 0;
		} else if (look.gum) {
			// The head goes back and the arms float.
			head.xRot -= 0.18F;
			float sway = Mth.sin(EventView.now() * 0.22F) * 0.12F;
			right.xRot = -0.25F + sway;
			right.zRot = 0.75F + sway;
			left.xRot = -0.25F - sway;
			left.zRot = -0.75F + sway;
		} else if (look.mess >= 0 && look.mess < 60) {
			// Wipes the face with both hands.
			float s = Math.min(1, look.mess / 6) * Math.min(1, (60 - look.mess) / 8), rub = Mth.sin(look.mess * 0.7F) * 0.25F;
			right.xRot = Mth.lerp(s, right.xRot, -2.25F + rub);
			right.yRot = Mth.lerp(s, right.yRot, -0.5F);
			left.xRot = Mth.lerp(s, left.xRot, -2.25F - rub);
			left.yRot = Mth.lerp(s, left.yRot, 0.5F);
		}
	}

	public static boolean fallen(LivingEntityRenderState state) {
		Look look = state.getData(LOOK);
		return look != null && look.fallen;
	}

	/** @return true if the creature lies around in pieces and must not be drawn as a whole */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static boolean apart(LivingEntityRenderState state, Model model, PoseStack pose, RenderType type) {
		Look look = state.getData(LOOK);
		if (look == null || !look.fallen) return false;
		Integer id = state.getData(NUMBER);
		if (id == null || !FALLEN.add(id) || type == null || BRICKS.size() > 500) return true;
		model.setupAnim(state);
		Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
		Vec3 body = new Vec3(state.x, state.y + state.boundingBoxHeight * 0.5, state.z);
		model.root().visit(pose, (at, path, n, cube) -> {
			if (cube.polygons.length == 0) return;
			Brick b = new Brick();
			b.cube = cube;
			b.type = type;
			b.light = state.lightCoords;
			b.middle = new Vector3f((cube.minX + cube.maxX) / 32, (cube.minY + cube.maxY) / 32, (cube.minZ + cube.maxZ) / 32);
			Matrix4f matrix = new Matrix4f(at.pose());
			Vector3f world = matrix.transformPosition(new Vector3f(b.middle));
			b.shape = matrix.setTranslation(0, 0, 0);
			b.at = b.before = camera.add(world.x, world.y, world.z);
			float size = b.shape.getScale(new Vector3f()).x;
			b.half = Math.max(0.03F, Math.min(cube.maxX - cube.minX, Math.min(cube.maxY - cube.minY, cube.maxZ - cube.minZ)) / 32 * size);
			Vec3 out = b.at.subtract(body);
			b.speed = out.normalize().scale(0.1 + RANDOM.nextDouble() * 0.14).add(RANDOM.nextGaussian() * 0.04, 0.2 + RANDOM.nextDouble() * 0.18, RANDOM.nextGaussian() * 0.04);
			b.axis = new Vector3f(RANDOM.nextFloat() - 0.5F, RANDOM.nextFloat() - 0.5F, RANDOM.nextFloat() - 0.5F).normalize();
			b.spin = 0.15F + RANDOM.nextFloat() * 0.35F;
			BRICKS.add(b);
		});
		return true;
	}

	// ------------------------------------------------------------------ picture

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		for (Brick b : BRICKS) {
			Vec3 at = b.before.lerp(b.at, partial);
			float gone = Math.clamp((130 - b.age - partial) / 12, 0, 1);
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			pose.scale(gone, gone, gone);
			pose.mulPose(new Matrix4f().rotation(new Quaternionf(b.turned).slerp(b.turn, partial)).mul(b.shape));
			pose.translate(-b.middle.x, -b.middle.y, -b.middle.z);
			out.submitCustomGeometry(pose, b.type, (p, buffer) -> b.cube.compile(p, buffer, b.light, OverlayTexture.NO_OVERLAY, -1));
			pose.popPose();
		}
		for (Beam b : BEAMS.values()) beam(pose, out, camera, level, b, now, partial);
		BLOWN.forEach((id, size) -> {
			Entity e = level.getEntity(id);
			if (e instanceof LivingEntity living && size > 0.03F) bubble(pose, out, camera, living, size, now, partial);
		});
		POPPED.forEach((id, at) -> {
			Entity e = level.getEntity(id);
			boolean own = e == client.player && client.options.getCameraType().isFirstPerson();
			if (e instanceof LivingEntity living && !own) mess(pose, out, camera, living, now - at, partial);
		});
	}

	private static Vec3 muzzle(Entity e, float partial) {
		boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		Vec3 look = e.getViewVector(partial), side = Vec3.directionFromRotation(0, e.getViewYRot(partial) + 90);
		double size = e instanceof LivingEntity living ? living.getScale() : 1;
		if (own) return e.getEyePosition(partial).add(look.scale(0.85 * size)).add(side.scale(0.3 * size)).add(0, -0.2 * size, 0);
		return e.getPosition(partial).add(0, 1.38 * size, 0).add(side.scale(0.3 * size)).add(look.scale(1.25 * size));
	}

	/** A bright core, a wave that winds around it and rings that run along. */
	private static void beam(PoseStack pose, SubmitNodeCollector out, Vec3 camera, ClientLevel level, Beam b, float now, float partial) {
		Entity e = level.getEntity(b.entity);
		if (e == null) return;
		float a = Math.clamp(1.15F - (now - b.at) / 7, 0, 1);
		int color = b.grow ? ORANGE : CYAN, light = b.grow ? 0xFFFFE7B8 : 0xFFD8F9FF;
		double size = e instanceof LivingEntity living ? living.getScale() : 1;
		if (b.self) {
			// Around oneself: rings run up or down.
			Vec3 foot = e.getPosition(partial);
			for (int i = 0; i < 5; i++) {
				float t = (now * 0.08F + i / 5F) % 1, y = b.grow ? t : 1 - t;
				double r = e.getBbWidth() * (0.85 + 0.25 * Math.sin(t * Math.PI));
				World3D.ring(pose, out, camera, foot.add(0, y * e.getBbHeight() * 1.05, 0), r, r + 0.12 * size, Style.alpha(light, a * 0.9F), Style.alpha(color, 0));
			}
			return;
		}
		Vec3 from = muzzle(e, partial), way = b.to.subtract(from);
		double far = way.length();
		if (far < 0.05) return;
		Vec3 dir = way.scale(1 / far), one = dir.cross(Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), two = dir.cross(one);
		double thick = 0.035 * Math.max(0.35, size);
		for (int i = 0; i < 2; i++) {
			Vec3 s = i == 0 ? one : two;
			World3D.glow(pose, out, camera, from.add(s.scale(thick * 2.6)), from.subtract(s.scale(thick * 2.6)), b.to.subtract(s.scale(thick * 2.6)), b.to.add(s.scale(thick * 2.6)), Style.alpha(color, a * 0.55F), Style.alpha(color, a * 0.55F));
			World3D.glow(pose, out, camera, from.add(s.scale(thick)), from.subtract(s.scale(thick)), b.to.subtract(s.scale(thick)), b.to.add(s.scale(thick)), Style.alpha(light, a), Style.alpha(light, a));
		}
		// Two threads wind around the core.
		int parts = Math.min(70, Math.max(6, (int) (far * 4)));
		for (int k = 0; k < 2; k++) {
			Vec3 last = null;
			for (int i = 0; i <= parts; i++) {
				double t = (double) i / parts, turn = t * far * 2.4 + (b.grow ? -1 : 1) * now * 0.9 + k * Math.PI, r = (0.09 + 0.05 * Math.sin(t * Math.PI)) * Math.max(0.5, size);
				Vec3 at = from.add(way.scale(t)).add(one.scale(Math.cos(turn) * r)).add(two.scale(Math.sin(turn) * r));
				if (last != null) {
					Vec3 s = at.subtract(last).cross(camera.subtract(at)).normalize().scale(0.018 * Math.max(0.5, size));
					World3D.glow(pose, out, camera, last.add(s), last.subtract(s), at.subtract(s), at.add(s), Style.alpha(light, a * 0.8F), Style.alpha(light, a * 0.8F));
				}
				last = at;
			}
		}
		// Rings get smaller on the way for the one, bigger for the other.
		int rings = (int) Math.clamp(far / 1.1, 2, 26);
		for (int i = 0; i < rings; i++) {
			double t = (now * 0.07 + (double) i / rings) % 1, r = (b.grow ? 0.07 + 0.42 * t : 0.49 - 0.42 * t) * Math.max(0.5, size);
			circle(pose, out, camera, from.add(way.scale(t)), one, two, r, r * 0.3, Style.alpha(color, a * 0.85F * (float) Math.sin(t * Math.PI)));
		}
		World3D.flare(pose, out, camera, from, (float) (0.32 * Math.max(0.4, size) * (0.85 + 0.15 * Math.sin(now * 3))), Style.alpha(light, a * 0.9F), Style.alpha(color, 0));
		World3D.flare(pose, out, camera, b.to, 0.75F + 0.1F * Mth.sin(now * 2.5F), Style.alpha(light, a * 0.7F), Style.alpha(color, 0));
		if (RANDOM.nextInt(4) == 0) level.addParticle(new DustParticleOptions(color & 0xFFFFFF, 1.1F), b.to.x + RANDOM.nextGaussian() * 0.3, b.to.y + RANDOM.nextGaussian() * 0.3, b.to.z + RANDOM.nextGaussian() * 0.3, 0, 0.02, 0);
	}

	private static void circle(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 one, Vec3 two, double r, double thick, int color) {
		int parts = 18;
		for (int i = 0; i < parts; i++) {
			double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
			Vec3 u = one.scale(Math.cos(a)).add(two.scale(Math.sin(a))), v = one.scale(Math.cos(b)).add(two.scale(Math.sin(b)));
			World3D.glow(pose, out, camera, at.add(u.scale(r)), at.add(v.scale(r)), at.add(v.scale(r + thick)), at.add(u.scale(r + thick)), color, color & 0xFFFFFF);
		}
	}

	private static Vec3 up(LivingEntity e, float partial) {
		float x = (e.getViewXRot(partial) - 90) * Mth.DEG_TO_RAD, y = -e.getViewYRot(partial) * Mth.DEG_TO_RAD;
		return new Vec3(Mth.sin(y) * Mth.cos(x), -Mth.sin(x), Mth.cos(y) * Mth.cos(x));
	}

	/** The bubble hangs on the mouth, trembles, and shines like a lacquered ball. */
	private static void bubble(PoseStack pose, SubmitNodeCollector out, Vec3 camera, LivingEntity e, float size, float now, float partial) {
		boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		double body = e.getScale();
		float r = (float) ((0.05 + 0.5 * Math.pow(size, 0.75)) * body);
		// Close to the end it trembles.
		float shake = Math.max(0, size - 0.72F) * 0.16F, wobble = 1 + 0.03F * Mth.sin(now * 0.7F) + shake * Mth.sin(now * 3.1F);
		Vec3 look = e.getViewVector(partial), up = up(e, partial), mouth;
		if (own) mouth = e.getEyePosition(partial).add(up.scale(-0.2 * body - r * 0.72)).add(look.scale(0.42 * body + r * 0.55));
		else mouth = e.getPosition(partial).add(0, 1.5 * body, 0).add(up.scale(0.08 * body)).add(look.scale(0.26 * body + r * 0.92));
		ball(pose, out, camera, mouth, r * wobble, r / wobble, Mth.lerp(size, 0.98F, 0.74F));
	}

	private static void ball(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float wide, float high, float dense) {
		int rows = 14, parts = 22;
		Vec3 sun = new Vec3(-0.45, 0.8, 0.35).normalize(), eye = camera.subtract(at).normalize(), half = sun.add(eye).normalize();
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCull(WHITE), (p, buffer) -> {
			for (int i = 0; i < rows; i++) for (int k = 0; k < parts; k++) {
				double a = Math.PI * i / rows, b = Math.PI * (i + 1) / rows, c = Math.PI * 2 * k / parts, d = Math.PI * 2 * (k + 1) / parts;
				dot(p, buffer, a, c, wide, high, sun, eye, half, dense);
				dot(p, buffer, a, d, wide, high, sun, eye, half, dense);
				dot(p, buffer, b, d, wide, high, sun, eye, half, dense);
				dot(p, buffer, b, c, wide, high, sun, eye, half, dense);
			}
		});
		pose.popPose();
	}

	private static void dot(PoseStack.Pose p, VertexConsumer buffer, double down, double around, float wide, float high, Vec3 sun, Vec3 eye, Vec3 half, float dense) {
		Vec3 n = new Vec3(Math.sin(down) * Math.cos(around), Math.cos(down), Math.sin(down) * Math.sin(around));
		float light = (float) (0.5 + 0.5 * n.dot(sun)), rim = (float) (1 - Math.max(0, n.dot(eye))), shine = (float) Math.pow(Math.max(0, n.dot(half)), 38);
		int color = Style.mix(0xFFD94F98, 0xFFFFA3D6, light);
		color = Style.mix(color, 0xFFFFC9E6, rim * rim * 0.7F);
		color = Style.mix(color, 0xFFFFFFFF, Math.min(1, shine * 1.2F));
		float alpha = Math.min(1, dense + rim * rim * 0.3F + shine);
		buffer.addVertex(p, (float) n.x * wide, (float) n.y * high, (float) n.z * wide).setColor(Style.alpha(color, alpha)).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
	}

	/** Burst gum in the face of somebody. */
	private static void mess(PoseStack pose, SubmitNodeCollector out, Vec3 camera, LivingEntity e, float age, float partial) {
		float gone = Math.clamp((90 - age) / 25, 0, 1), body = e.getScale();
		Vec3 look = e.getViewVector(partial), up = up(e, partial), side = look.cross(up);
		Vec3 face = e.getPosition(partial).add(0, 1.5 * body, 0).add(up.scale(0.24 * body)).add(look.scale(0.25 * body));
		RandomSource r = RandomSource.create(e.getId() * 31L);
		for (int i = 0; i < 9; i++) {
			double x = (r.nextDouble() - 0.5) * 0.46 * body, y = (r.nextDouble() - 0.55) * 0.42 * body - age * 0.0012 * r.nextDouble();
			float size = (0.05F + r.nextFloat() * 0.09F) * gone * body;
			ball(pose, out, camera, face.add(side.scale(x)).add(up.scale(y)), size, size, 1);
		}
	}

	/** Gum on the own glass: big blobs that run down slowly and let go one after the other. */
	static void overlay(Draw d) {
		float age = EventView.now() - splat;
		if (age < 0 || age > 95 || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		RandomSource r = RandomSource.create(seed);
		float w = d.width(), h = d.height();
		for (int i = 0; i < 13; i++) {
			float x = r.nextFloat() * w, y = r.nextFloat() * h * 0.85F, size = h * (0.28F + r.nextFloat() * 0.34F), late = r.nextFloat() * 30, slow = 0.4F + r.nextFloat();
			// The middle stays a little freer, one still wants to see where one falls.
			if (Math.abs(x - w / 2) < w * 0.16F && Math.abs(y - h / 2) < h * 0.2F) size *= 0.45F;
			float in = Style.easeOut(Math.min(1, (age + 1) / 3)), away = Math.clamp((age - 42 - late) / 22, 0, 1);
			if (away >= 1) continue;
			float run = age * slow * 0.16F + away * away * h * 0.5F, s = size * (0.55F + 0.45F * in), tall = s * (1 + age * 0.0028F * slow);
			Identifier picture = Lockout.id("textures/event/gum_" + r.nextInt(4) + ".png");
			boolean turned = r.nextBoolean();
			d.g.pose().pushMatrix();
			d.g.pose().translate(x, y + run);
			d.g.pose().scale((turned ? -1 : 1) * s / 48, tall / 48);
			d.g.blit(GuiPipeline.TEXTURED, picture, -24, -20, 0, 0, 48, 48, 48, 48, Style.alpha(0xFFFFFFFF, 1 - away));
			d.g.pose().popMatrix();
		}
	}
}
