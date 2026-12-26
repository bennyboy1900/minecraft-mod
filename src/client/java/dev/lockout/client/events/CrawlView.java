package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.mixin.ModelPartAccessor;
import dev.lockout.events.Crawl;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Everybody on all fours, the way a horror film would do it. Nothing here knows a single creature by name: the shape of a
 * model says whether it stands upright, has legs that can be splayed, or can only wriggle.
 */
public final class CrawlView {
	private enum Kind {
		/** Falls forward onto its hands. */
		UPRIGHT,
		/** Drags its belly over the ground, with the legs out to the sides. */
		LEGS,
		/** Has nothing to crawl with. */
		WORM
	}

	/**
	 * @param joint in pixels of the model, y goes down and 24 is the ground
	 * @param above how the parts above it are turned
	 * @param straight false if it does not hang down from its joint, as with spiders and turtles
	 */
	private record Limb(String name, Vector3f joint, Quaternionf above, float length, boolean straight, boolean arm, float side, int row) {
	}

	private record Box(Vector3f min, Vector3f max) {
		Box() {
			this(new Vector3f(Float.MAX_VALUE), new Vector3f(-Float.MAX_VALUE));
		}

		boolean empty() {
			return min.x > max.x;
		}

		void add(Vector3f v) {
			min.min(v);
			max.max(v);
		}
	}

	/** What a model looks like when it stands still. */
	private record Shape(Kind kind, List<Limb> limbs, float neck, float hip, float belly, float top, float front, boolean four) {
	}

	private static final class Look {
		final float share, speed, stride, time;
		final int seed;
		Shape shape;
		/** Radians that the body is tipped forward, and where its origin is afterwards. */
		float tip, down, back;

		Look(float share, float speed, float stride, float time, int seed) {
			this.share = share;
			this.speed = speed;
			this.stride = stride;
			this.time = time;
			this.seed = seed;
		}
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:crawl");
	private static final Map<Model<?>, Shape> SHAPES = new WeakHashMap<>();
	private static final Map<Model<?>, Map<String, ModelPart>> PARTS = new WeakHashMap<>();
	private static final float GROUND = 24;

	private CrawlView() {
	}

	private static boolean on() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && EventView.active("all_fours") && !dev.lockout.client.CameraRig.onStage();
	}

	static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) Crawl.forget();
		else Crawl.client(client.level, client.level.entitiesForRendering(), on());
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof LivingEntity living) || !(state instanceof LivingEntityRenderState body)) return;
		boolean crawls = entity instanceof Player p ? Crawl.crawls(p) : Crawl.is(entity);
		if (!crawls || body.isAutoSpinAttack || body.bedOrientation != null) {
			state.setData(LOOK, null);
			return;
		}
		// Always in a hurry, however slow they are.
		state.setData(LOOK, new Look(Crawl.share(living), Math.min(1, body.walkAnimationSpeed * 1.8F), body.walkAnimationPos * 1.25F, EventView.calm() ? 0 : body.ageInTicks, entity.getId()));
	}

	// ------------------------------------------------------------------ what a model is made of

	private static Vector3f place(PoseStack pose, float x, float y, float z) {
		return pose.last().pose().transformPosition(x, y, z, new Vector3f()).mul(16);
	}

	private static float side(String name) {
		return name.startsWith("left_") ? 1 : name.startsWith("right_") ? -1 : 0;
	}

	private static void measure(ModelPart part, String name, PoseStack pose, boolean skip, List<Limb> limbs, Box body, Box trunk, float[] neck) {
		Quaternionf above = pose.last().pose().getNormalizedRotation(new Quaternionf());
		pose.pushPose();
		part.translateAndRotate(pose);
		boolean arm = name.endsWith("_arm"), limb = !skip && side(name) != 0 && (arm || name.endsWith("_leg"));
		if (limb) {
			Vector3f joint = place(pose, 0, 0, 0);
			Matrix3f back = new Matrix3f().set(new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot)).transpose();
			Box local = new Box();
			part.getExtentsForGui(new PoseStack(), v -> local.add(back.transform(new Vector3f(v).mul(16).sub(part.x, part.y, part.z))));
			if (!local.empty()) {
				Vector3f middle = new Vector3f(local.min).add(local.max).mul(0.5F);
				boolean straight = local.max.y > 2.5F && middle.y > 0.8F * Math.max(Math.abs(middle.x), Math.abs(middle.z));
				int row = name.contains("middle") ? 0 : arm || name.contains("front") ? 1 : -1;
				limbs.add(new Limb(name, joint, above, Math.max(1, local.max.y), straight, arm, joint.x == 0 ? side(name) : Math.signum(joint.x), row));
			}
			skip = true;
		}
		if (!skip && neck[0] == Float.MAX_VALUE && name.equals("head")) neck[0] = place(pose, 0, 0, 0).y;
		boolean head = name.equals("head") || name.equals("head_parts");
		if (!skip) {
			part.visit(new PoseStack(), (p, path, index, cube) -> {
				if (!path.isEmpty()) return;
				for (var polygon : cube.polygons) for (var v : polygon.vertices()) {
					Vector3f at = place(pose, v.worldX(), v.worldY(), v.worldZ());
					body.add(at);
					if (!head && !name.contains("tail") && !name.contains("ear") && !name.contains("nose") && !name.contains("wing")) trunk.add(at);
				}
			});
		}
		boolean leave = skip;
		((ModelPartAccessor) (Object) part).lockout$children().forEach((child, p) -> measure(p, child, pose, leave, limbs, body, head ? new Box() : trunk, neck));
		pose.popPose();
	}

	private static Shape shape(Model<?> model) {
		return SHAPES.computeIfAbsent(model, m -> {
			ModelPart root = m.root();
			root.getAllParts().forEach(ModelPart::resetPose);
			List<Limb> limbs = new ArrayList<>();
			Box body = new Box(), trunk = new Box();
			float[] neck = {Float.MAX_VALUE};
			measure(root, "root", new PoseStack(), false, limbs, body, trunk, neck);
			if (body.empty()) return new Shape(Kind.WORM, limbs, 0, 0, GROUND, 0, 0, false);
			if (trunk.empty()) trunk = body;
			float tall = trunk.max.y - trunk.min.y, deep = trunk.max.z - trunk.min.z;
			List<Limb> legs = limbs.stream().filter(l -> !l.arm).toList();
			boolean upright = legs.size() >= 2 && tall >= 8 && tall > deep * 1.1F && legs.stream().allMatch(Limb::straight);
			float hip = (float) legs.stream().mapToDouble(l -> l.joint.y).average().orElse(trunk.max.y);
			float top = neck[0] == Float.MAX_VALUE ? trunk.min.y : Math.max(trunk.min.y, Math.min(neck[0], hip - 4));
			return new Shape(upright ? Kind.UPRIGHT : legs.size() >= 2 ? Kind.LEGS : Kind.WORM, limbs, top, hip, trunk.max.y, body.min.y, -trunk.min.z, legs.size() > 2);
		});
	}

	private static ModelPart part(Model<?> model, String name) {
		return PARTS.computeIfAbsent(model, m -> {
			Map<String, ModelPart> all = new HashMap<>();
			collect(m.root(), all);
			return all;
		}).get(name);
	}

	private static void collect(ModelPart part, Map<String, ModelPart> all) {
		((ModelPartAccessor) (Object) part).lockout$children().forEach((name, child) -> {
			all.putIfAbsent(name, child);
			collect(child, all);
		});
	}

	// ------------------------------------------------------------------ the body

	/** Moves everything at once, so that clothes, things in the hand and mushrooms on the back stay where they belong. */
	public static void pose(Model<?> model, LivingEntityRenderState state, PoseStack pose) {
		Look l = state.getData(LOOK);
		if (l == null) return;
		Shape s = l.shape = shape(model);
		float wave = Mth.sin(l.stride) * l.speed, breath = Mth.sin(l.time * 0.13F + l.seed);
		switch (s.kind) {
			case UPRIGHT -> {
				float shortest = (float) s.limbs.stream().mapToDouble(Limb::length).min().orElse(6);
				float high = Math.max(s.front + 1.2F, Math.min(8, shortest * 0.7F)) + Math.abs(wave) * 0.5F;
				// The backside a little higher than the shoulders.
				l.tip = (s.four ? 90 : 97) * Mth.DEG_TO_RAD + breath * 0.015F;
				float middle = (s.neck + s.hip) / 2;
				l.down = GROUND - high - middle * Mth.cos(l.tip);
				l.back = -middle * Mth.sin(l.tip);
				// Wriggles like a lizard.
				turn(pose, wave * 7, wave * 5);
				pose.translate(0, l.down / 16, l.back / 16);
				pose.rotate(Axis.XP.rotation(l.tip));
			}
			case LEGS -> {
				l.down = Math.max(0, GROUND - s.belly - 1.2F) - Math.abs(wave) * 0.4F;
				float high = GROUND - s.top - l.down, flat = high > 21 ? Math.max(0.62F, 21 / high) : 1;
				turn(pose, wave * 9, wave * 4);
				pose.translate(0, GROUND / 16 * (1 - flat), 0);
				pose.scale(1, flat, 1);
				pose.translate(0, l.down / 16, 0);
			}
			case WORM -> {
				// Pulls itself together and stretches again.
				float pull = Mth.sin(l.time * 0.32F + l.seed) * (0.07F + 0.06F * l.speed), wide = l.share < 1 ? 1 + (1 - l.share) * 0.25F : 1;
				pose.translate(0, GROUND / 16 * (1 - l.share * (1 + pull)), 0);
				pose.scale(wide, l.share * (1 + pull), wide * (1 - pull));
			}
		}
	}

	private static void turn(PoseStack pose, float yaw, float roll) {
		pose.translate(0, GROUND / 16, 0);
		pose.rotate(Axis.YP.rotationDegrees(yaw));
		pose.rotate(Axis.ZP.rotationDegrees(roll));
		pose.translate(0, -GROUND / 16, 0);
	}

	// ------------------------------------------------------------------ arms, legs and heads

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof LivingEntityRenderState creature)) return;
		Look l = creature.getData(LOOK);
		if (l == null || l.shape == null || l.shape.kind == Kind.WORM) return;
		Shape s = l.shape;
		boolean upright = s.kind == Kind.UPRIGHT;
		for (Limb limb : s.limbs) {
			ModelPart part = part(model, limb.name);
			if (part != null) limb(part, limb, l, upright, hand(creature, limb));
		}
		ModelPart head = part(model, "head");
		if (head == null) return;
		// Now and then it looks at things from an angle that no neck should allow.
		float beat = (l.time + l.seed * 37) % 90, tilt = beat < 26 && l.time > 0 ? Mth.sin(Math.min(1, beat / 4) * Mth.HALF_PI) * (beat > 20 ? (26 - beat) / 6 : 1) : 0;
		float roll = tilt * ((l.seed + (int) ((l.time + l.seed * 37) / 90) & 1) == 0 ? 0.75F : -0.75F) + Mth.sin(l.stride) * l.speed * 0.12F;
		if (!upright) {
			head.zRot += roll * 0.7F;
			return;
		}
		Quaternionf turned = new Quaternionf().rotationX(-l.tip).mul(new Quaternionf().rotationZYX(head.zRot + roll, head.yRot, head.xRot));
		angles(head, turned);
		// The neck bends where the shoulders end.
		head.y -= 1;
		head.z -= 1;
	}

	private static void angles(ModelPart part, Quaternionf q) {
		Vector3f a = new Matrix3f().set(q).getEulerAnglesZYX(new Vector3f());
		part.setRotation(a.x, a.y, a.z);
	}

	/** How much this arm is busy with hitting or holding something up, instead of walking. */
	private static float hand(LivingEntityRenderState state, Limb limb) {
		if (!limb.arm || !(state instanceof ArmedEntityRenderState armed)) return 0;
		boolean main = (armed.mainArm == HumanoidArm.LEFT) == (limb.side > 0);
		if (state instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState human && human.isUsingItem && main == (human.useItemHand == net.minecraft.world.InteractionHand.MAIN_HAND)) return 1;
		return main ? Mth.sin(Math.clamp(armed.swingAnimation, 0, 1) * Mth.PI) : 0;
	}

	private static void limb(ModelPart part, Limb limb, Look l, boolean upright, float busy) {
		// Diagonal pairs, as everything on four legs does it.
		float step = l.stride + (limb.side * (limb.row == 0 ? -1 : limb.row) > 0 ? 0 : Mth.PI), nervous = Mth.sin(l.time * 0.4F + limb.joint.x + limb.row) * 0.05F;
		float swing = Mth.cos(step) * 0.6F * l.speed + nervous, lift = Math.max(0, Mth.sin(step)) * l.speed;
		if (!limb.straight) {
			// Those that already stick out to the side only have to paddle.
			part.yRot += swing * 0.7F * limb.side;
			part.zRot -= lift * 0.35F * limb.side;
			return;
		}
		Vector3f joint = new Vector3f(limb.joint);
		if (upright) {
			if (!limb.arm && limb.row > 0) {
				// The front legs of a creeper belong under its shoulders now.
				float y = l.shape.neck + 3;
				part.y += y - limb.joint.y;
				part.z -= limb.joint.z;
				joint.set(limb.joint.x, y, 0);
			}
			joint.rotateX(l.tip).add(0, l.down, l.back);
		} else joint.y += l.down;
		float high = GROUND - joint.y - lift * 2.6F, down = Math.clamp(high / limb.length, -0.15F, 0.97F), out = Mth.sqrt(1 - down * down);
		float ahead = limb.row * 0.55F + swing;
		Vector3f to = new Vector3f(limb.side * Mth.cos(ahead) * out, down, -Mth.sin(ahead) * out);
		if (busy > 0) to.lerp(new Vector3f(-limb.side * 0.1F, -0.25F, -1), busy).normalize();
		Vector3f outer = new Vector3f(limb.side, -0.35F, 0);
		if (upright) {
			to.rotateX(-l.tip);
			outer.rotateX(-l.tip);
		}
		Quaternionf back = new Quaternionf(limb.above).conjugate();
		back.transform(to);
		back.transform(outer);
		Matrix3f aim = TempoView.aim(to, outer, limb.side);
		Vector3f a = aim.getEulerAnglesZYX(new Vector3f());
		part.setRotation(a.x, a.y, a.z);
	}

	// ------------------------------------------------------------------ camera

	/** The own head sways from hand to hand. */
	static float roll(float partial) {
		var p = Minecraft.getInstance().player;
		if (p == null || EventView.calm() || !Crawl.crawls(p) || !on()) return 0;
		return Mth.sin(p.walkAnimation.position(partial) * 1.25F) * Math.min(1, p.walkAnimation.speed(partial) * 1.8F) * 1.6F;
	}
}
