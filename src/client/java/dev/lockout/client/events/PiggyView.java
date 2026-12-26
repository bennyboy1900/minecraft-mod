package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Phase;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Somebody on the back of a friend: how both sit and walk, the darkness below and the white arrows out of it. */
public final class PiggyView {
	/** How high the feet of the first and the second rider are above the ground. */
	private static final double LIFT = 0.62, MORE = 0.74;
	private static final float LASTS = 110;

	/** Place in the tower, how far the climb is, and how fresh the last pointing. */
	private record Seat(int place, float up, float point) {
	}

	private record Arrow(Vec3 way, int by, float since) {
	}

	private static final RenderStateDataKey<Seat> SEAT = RenderStateDataKey.create(() -> "lockout:seat");
	/** By the one who walks. */
	private static final Map<Integer, Arrow> ARROWS = new HashMap<>();
	private static final Set<Integer> GHOSTS = new HashSet<>();

	private PiggyView() {
	}

	static void clear() {
		ARROWS.clear();
		ClientLevel level = Minecraft.getInstance().level;
		for (int id : GHOSTS) if (level != null && level.getEntity(id) != null) Phase.ghost(level.getEntity(id), 0);
		GHOSTS.clear();
	}

	private static int[] tower(int id) {
		if (!ClientMatch.present || !ClientMatch.isEvents() || !EventView.active("piggyback")) return null;
		for (var t : EventView.get("piggyback").data().getListOrEmpty("towers")) {
			int[] ids = ((CompoundTag) t).getIntArray("ids").orElse(new int[0]);
			for (int one : ids) if (one == id) return ids;
		}
		return null;
	}

	private static int place(int[] tower, int id) {
		for (int i = 0; tower != null && i < tower.length; i++) if (tower[i] == id) return i;
		return -1;
	}

	/** -1 alone, 0 walks and is blind, above that sits on somebody */
	static int role() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null ? -1 : place(tower(player.getId()), player.getId());
	}

	static boolean rides() {
		return role() > 0;
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		if (!what.equals("point")) return false;
		Vec3 way = EventView.point(tag);
		if (way != null && way.lengthSqr() > 1e-6) ARROWS.put(tag.getIntOr("entity", -1), new Arrow(way.normalize(), tag.getIntOr("by", -1), now));
		return true;
	}

	/** The guide hits the air. */
	static void point() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) return;
		player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		ClientMatch.send("event", "point", 0);
	}

	// ------------------------------------------------------------------ the body

	/** Feet of a rider above the feet of the one who walks. Under a low ceiling everybody ducks. */
	private static double lift(Entity walker, int place, float partial) {
		double want = LIFT + (place - 1) * MORE - (walker.isCrouching() ? 0.25 : 0), eye = 1.62;
		Vec3 from = walker.getPosition(partial).add(0, 1, 0), to = walker.getPosition(partial).add(0, want + eye + 0.35, 0);
		var hit = walker.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, walker));
		return hit.getType() == HitResult.Type.MISS ? want : Math.max(0.05, Math.min(want, hit.getLocation().y - walker.getPosition(partial).y - eye - 0.22));
	}

	private static float climb(float now) {
		EventView.Live l = EventView.get("piggyback");
		return l == null ? 1 : Style.easeOut((now - l.begin()) / 12);
	}

	/** The own body goes where the friend goes. */
	static void move(LocalPlayer player) {
		int[] tower = tower(player.getId());
		int place = place(tower, player.getId());
		if (place < 1) return;
		Entity walker = player.level().getEntity(tower[0]);
		if (walker == null) return;
		player.setPos(walker.getX(), walker.getY() + lift(walker, place, 1) * climb(EventView.now()), walker.getZ());
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0;
	}

	static void tick(ClientLevel level, float now) {
		ARROWS.values().removeIf(a -> now > a.since + LASTS || now < a.since - 5);
		Set<Integer> riders = new HashSet<>();
		if (EventView.active("piggyback")) for (var t : EventView.get("piggyback").data().getListOrEmpty("towers")) {
			int[] ids = ((CompoundTag) t).getIntArray("ids").orElse(new int[0]);
			for (int i = 1; i < ids.length; i++) riders.add(ids[i]);
		}
		for (int id : riders) {
			Entity e = level.getEntity(id);
			if (e != null) Phase.ghost(e, 2);
		}
		for (int id : GHOSTS) {
			Entity e = level.getEntity(id);
			if (!riders.contains(id) && e != null) Phase.ghost(e, 0);
		}
		GHOSTS.clear();
		GHOSTS.addAll(riders);
	}

	/** Riders are drawn where their seat is, not where the network believes them to be. */
	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player)) return;
		int[] tower = tower(entity.getId());
		int place = place(tower, entity.getId());
		if (place < 0 || !(state instanceof AvatarRenderState s)) {
			state.setData(SEAT, null);
			return;
		}
		float now = EventView.now(), up = climb(now);
		Arrow arrow = ARROWS.get(tower[0]);
		float point = arrow != null && arrow.by == entity.getId() ? Math.clamp(1 - (now - arrow.since - 7) / 5, 0, 1) : 0;
		state.setData(SEAT, new Seat(place, up, point));
		if (place == 0) {
			// It would be written across the back of the one on top.
			state.nameTag = null;
			// Under a low ceiling both heads are in the same place, and the one on top would only see hair.
			Minecraft client = Minecraft.getInstance();
			int own = place(tower, client.player.getId());
			if (own > 0 && client.options.getCameraType().isFirstPerson() && lift(entity, own, 1) < 0.45) {
				s.isInvisible = s.isInvisibleToPlayer = true;
				s.headEquipment = s.chestEquipment = ItemStack.EMPTY;
			}
			return;
		}
		if (!(entity.level().getEntity(tower[0]) instanceof LivingEntity walker)) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float body = Mth.rotLerp(partial, walker.yBodyRotO, walker.yBodyRot), head = s.bodyRot + s.yRot;
		Vec3 back = Vec3.directionFromRotation(0, body).scale(-0.27 * place), at = walker.getPosition(partial);
		// Up and down with every step.
		double bob = Math.abs(Mth.cos(walker.walkAnimation.position(partial) * 0.6662F)) * 0.05 * Math.min(1, walker.walkAnimation.speed(partial));
		state.x = at.x + back.x * up;
		state.y = at.y + lift(walker, place, partial) * up + bob;
		state.z = at.z + back.z * up;
		state.shadowPieces.clear();
		s.bodyRot = body;
		s.yRot = Math.clamp(Mth.wrapDegrees(head - body), -100F, 100F);
		s.isCrouching = false;
		s.walkAnimationSpeed = 0;
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState s) || !(model instanceof PlayerModel m)) return;
		Seat seat = s.getData(SEAT);
		if (seat == null) return;
		float up = seat.up, breath = Mth.sin(s.ageInTicks * 0.09F) * 0.03F;
		if (seat.place == 0) {
			// Bent forward a little, both hands under the knees of the friend.
			m.rightArm.xRot = Mth.lerp(up, m.rightArm.xRot, 0.42F + breath);
			m.leftArm.xRot = Mth.lerp(up, m.leftArm.xRot, 0.42F + breath);
			m.rightArm.yRot = m.leftArm.yRot = 0;
			m.rightArm.zRot = Mth.lerp(up, m.rightArm.zRot, 0.24F);
			m.leftArm.zRot = Mth.lerp(up, m.leftArm.zRot, -0.24F);
			return;
		}
		// Legs around the waist, arms over the shoulders.
		m.rightLeg.xRot = Mth.lerp(up, m.rightLeg.xRot, -1.12F + breath);
		m.leftLeg.xRot = Mth.lerp(up, m.leftLeg.xRot, -1.12F - breath);
		m.rightLeg.yRot = 0.42F * up;
		m.leftLeg.yRot = -0.42F * up;
		m.rightLeg.zRot = 0.1F * up;
		m.leftLeg.zRot = -0.1F * up;
		m.leftArm.xRot = Mth.lerp(up, m.leftArm.xRot, -1.02F + breath);
		m.leftArm.yRot = 0.38F * up;
		m.leftArm.zRot = 0;
		float p = Style.easeInOut(seat.point);
		// The right one points with the whole arm.
		m.rightArm.xRot = Mth.lerp(p, Mth.lerp(up, m.rightArm.xRot, -1.02F - breath), -Mth.HALF_PI + m.head.xRot);
		m.rightArm.yRot = Mth.lerp(p, -0.38F * up, m.head.yRot);
		m.rightArm.zRot = 0;
	}

	// ------------------------------------------------------------------ the arrow

	private record Face(Vec3[] corners, Vec3 normal) {
	}

	/** A thick arrow around the origin, pointing somewhere. */
	private static List<Face> arrow(Vec3 way, Vec3 right, double size) {
		Vec3 side = Math.abs(way.y) > 0.96 ? right : way.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(way).normalize();
		double[][] line = {{-0.55, -0.12}, {0.08, -0.12}, {0.08, -0.34}, {0.58, 0}, {0.08, 0.34}, {0.08, 0.12}, {-0.55, 0.12}};
		Vec3[] top = new Vec3[line.length], low = new Vec3[line.length];
		for (int i = 0; i < line.length; i++) {
			Vec3 at = way.scale(line[i][0] * size).add(side.scale(line[i][1] * size));
			top[i] = at.add(up.scale(0.07 * size));
			low[i] = at.subtract(up.scale(0.07 * size));
		}
		List<Face> faces = new ArrayList<>();
		for (Vec3[] v : List.of(top, low)) {
			Vec3 normal = v == top ? up : up.scale(-1);
			faces.add(new Face(new Vec3[]{v[0], v[1], v[5], v[6]}, normal));
			faces.add(new Face(new Vec3[]{v[2], v[3], v[4], v[4]}, normal));
		}
		for (int i = 0; i < line.length; i++) {
			int k = (i + 1) % line.length;
			double dx = line[k][0] - line[i][0], dy = line[k][1] - line[i][1];
			faces.add(new Face(new Vec3[]{top[i], top[k], low[k], low[i]}, way.scale(dy).subtract(side.scale(dx)).normalize()));
		}
		return faces;
	}

	private static int shade(Vec3 normal) {
		int c = (int) Math.clamp(214 + 41 * normal.y - 18 * Math.abs(normal.x), 120, 255);
		return 0xFF000000 | c << 16 | c << 8 | c;
	}

	private static float size(Arrow a, float now) {
		float age = now - a.since;
		return (EventView.calm() ? 1 : Style.easeBack(Math.clamp(age / 5, 0, 1))) * Style.easeInOut(Math.clamp((LASTS - age) / 10, 0, 1));
	}

	/** Everybody who can see sees it in front of the two. */
	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (!EventView.active("piggyback")) return;
		ClientLevel level = Minecraft.getInstance().level;
		ARROWS.forEach((id, a) -> {
			Entity walker = level.getEntity(id);
			float size = size(a, now);
			if (walker == null || size < 0.02F) return;
			Vec3 at = walker.getPosition(partial).add(0, 1.65, 0).add(a.way.scale(2.1)).add(0, Mth.sin(now * 0.2F) * 0.04, 0);
			List<Face> faces = arrow(a.way, new Vec3(1, 0, 0), size);
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			out.submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> {
				for (Face f : faces) quad(p, buffer, f);
			});
			pose.popPose();
		});
	}

	/** One side only, turned to the outside. */
	private static void quad(PoseStack.Pose p, VertexConsumer buffer, Face f) {
		Vec3[] v = f.corners;
		boolean turned = v[1].subtract(v[0]).cross(v[2].subtract(v[0])).dot(f.normal) < 0;
		for (int i = 0; i < 4; i++) {
			Vec3 at = v[turned ? 3 - i : i];
			buffer.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(shade(f.normal)).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
		}
	}

	/** Below everything else on the screen: black, and the arrow out of nowhere. */
	public static void blind(Draw d) {
		if (role() != 0 || CameraRig.onStage()) return;
		float now = EventView.now(), dark = Style.easeInOut((now - EventView.get("piggyback").begin()) / 14);
		d.rect(0, 0, d.width(), d.height(), Style.alpha(0xFF000000, dark));
		LocalPlayer player = Minecraft.getInstance().player;
		Arrow a = ARROWS.get(player.getId());
		if (a == null) return;
		float size = size(a, now);
		if (size < 0.02F) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), yaw = player.getViewYRot(partial);
		Vec3 ahead = Vec3.directionFromRotation(player.getViewXRot(partial), yaw), right = Vec3.directionFromRotation(0, yaw + 90), up = right.cross(ahead);
		Vec3 at = ahead.scale(2.5).subtract(up.scale(1.25));
		List<Face> faces = new ArrayList<>();
		for (Face f : arrow(a.way, right, size * 1.7)) if (f.normal.dot(at.add(f.corners[0])) < 0) faces.add(f);
		faces.sort(Comparator.comparingDouble(f -> -at.add(f.corners[0].add(f.corners[1]).add(f.corners[2]).add(f.corners[3]).scale(0.25)).lengthSqr()));
		// Drawn in real pixels, the units of the interface are too coarse for slanted edges.
		float scale = Minecraft.getInstance().getWindow().getGuiScale(), w = d.width() * scale, h = d.height() * scale;
		d.at(0, 0, 1 / scale, () -> {
			for (Face f : faces) {
				double[] x = new double[4], y = new double[4];
				for (int i = 0; i < 4; i++) {
					Vec3 v = at.add(f.corners[i]);
					double deep = Math.max(0.15, v.dot(ahead));
					x[i] = w / 2 + v.dot(right) / deep * h * 0.85;
					y[i] = h * 0.04 - v.dot(up) / deep * h * 0.85;
				}
				fill(d, x, y, h, shade(f.normal));
			}
		});
	}

	/** Row by row between the outermost edges. Every face is convex. */
	private static void fill(Draw d, double[] x, double[] y, float height, int color) {
		double top = Math.max(0, Math.min(Math.min(y[0], y[1]), Math.min(y[2], y[3]))), end = Math.min(height, Math.max(Math.max(y[0], y[1]), Math.max(y[2], y[3])));
		for (int row = (int) Math.floor(top); row < end; row++) {
			double from = Double.MAX_VALUE, to = -Double.MAX_VALUE, at = row + 0.5;
			for (int i = 0; i < 4; i++) {
				int k = (i + 1) % 4;
				if (y[i] > at == y[k] > at) continue;
				double cut = x[i] + (at - y[i]) / (y[k] - y[i]) * (x[k] - x[i]);
				from = Math.min(from, cut);
				to = Math.max(to, cut);
			}
			if (to > from) d.g.fill((int) Math.round(from), row, (int) Math.round(to), row + 1, color);
		}
	}
}
