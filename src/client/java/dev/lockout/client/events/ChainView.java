package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Chained;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The chain between two friends: how it hangs, how it pulls on the own body, and how both hold on to it. */
public final class ChainView {
	private static final int PARTS = 32;
	private static final double PART = Chained.LENGTH / PARTS;
	private static final int STEEL = 0xFF5B5D66, IRON = 0xFFA4A7B0, LEATHER = 0xFF4A3222;

	/** A rope of points that only know their neighbours. */
	private static final class Rope {
		final Vec3[] at = new Vec3[PARTS + 1], before = new Vec3[PARTS + 1];

		Rope(Vec3 a, Vec3 b) {
			for (int i = 0; i <= PARTS; i++) at[i] = before[i] = a.lerp(b, i / (double) PARTS);
		}

		void step(ClientLevel level, Vec3 a, Vec3 b, Vec3 edge) {
			// Taken along by a teleport.
			if (at[0].distanceToSqr(a) > 64 || at[PARTS].distanceToSqr(b) > 64) {
				Rope fresh = new Rope(a, b);
				System.arraycopy(fresh.at, 0, at, 0, PARTS + 1);
				System.arraycopy(fresh.at, 0, before, 0, PARTS + 1);
				return;
			}
			for (int i = 0; i <= PARTS; i++) {
				Vec3 v = at[i].subtract(before[i]).scale(0.93);
				if (v.lengthSqr() > 1) v = v.normalize();
				before[i] = at[i];
				at[i] = at[i].add(v).add(0, -0.055, 0);
			}
			// Over the edge it goes around the corner, with as many links on each side as it takes.
			int bend = edge == null ? -1 : Math.clamp(Math.round(PARTS * a.distanceTo(edge) / Math.max(0.1, a.distanceTo(edge) + edge.distanceTo(b))), 1, PARTS - 1);
			for (int round = 0; round < 36; round++) {
				at[0] = a;
				at[PARTS] = b;
				if (bend > 0) at[bend] = edge;
				for (int n = 0; n < PARTS; n++) {
					int i = round % 2 == 0 ? n : PARTS - 1 - n;
					Vec3 way = at[i + 1].subtract(at[i]);
					double far = way.length();
					if (far < 1e-6) continue;
					Vec3 fix = way.scale((far - PART) / far * 0.5);
					if (i > 0) at[i] = at[i].add(fix);
					if (i + 1 < PARTS) at[i + 1] = at[i + 1].subtract(fix);
				}
				if (round % 9 == 8) for (int i = 1; i < PARTS; i++) out(level, i);
			}
			at[0] = a;
			at[PARTS] = b;
		}

		/** Pushes a point out of the block it is in, the shortest way. */
		private void out(ClientLevel level, int i) {
			Vec3 p = at[i];
			BlockPos pos = BlockPos.containing(p);
			var shape = level.getBlockState(pos).getCollisionShape(level, pos);
			if (shape.isEmpty()) return;
			for (AABB part : shape.toAabbs()) {
				AABB box = part.move(pos).inflate(0.06);
				if (!box.contains(p)) continue;
				double up = box.maxY - p.y, w = p.x - box.minX, e = box.maxX - p.x, n = p.z - box.minZ, s = box.maxZ - p.z, side = Math.min(Math.min(w, e), Math.min(n, s));
				// Up is right for everything that lies on the ground, the sides are for edges.
				if (up <= side + 0.25) p = new Vec3(p.x, box.maxY, p.z);
				else if (side == w) p = new Vec3(box.minX, p.y, p.z);
				else if (side == e) p = new Vec3(box.maxX, p.y, p.z);
				else if (side == n) p = new Vec3(p.x, p.y, box.minZ);
				else p = new Vec3(p.x, p.y, box.maxZ);
				at[i] = p;
				// Iron does not slide far.
				before[i] = before[i].lerp(p, 0.4);
				return;
			}
		}
	}

	/** How tight the chain is for one body, where it goes, and whether this one hangs on it. */
	private record Pull(Vec3 dir, float tight, float hang, float hold) {
	}

	private record Look(Vector3f dir, float hang, float hold, float time) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:chained");
	private static final Map<Long, Rope> ROPES = new HashMap<>();
	/** Soft versions of what the bodies do, by entity: hang and hold, now and a tick ago. */
	private static final Map<Integer, float[]> SOFT = new HashMap<>();
	private static final Map<Integer, Vec3> LAST = new HashMap<>();
	/** Where the chain bends over an edge, by the two entities. */
	private static final Map<Long, Vec3> EDGES = new HashMap<>();
	private static boolean climbs;

	private ChainView() {
	}

	static void clear() {
		ROPES.clear();
		SOFT.clear();
		LAST.clear();
		EDGES.clear();
		climbs = false;
	}

	private static List<int[]> links() {
		// Whoever only watches sees it as well.
		EventView.Live live = ClientMatch.present && ClientMatch.isEvents() ? EventView.get("tether") : null;
		if (live == null || !live.started() || live.left() <= 0) return List.of();
		List<int[]> list = new ArrayList<>();
		for (var t : live.data().getListOrEmpty("links")) {
			int[] ids = t.asIntArray().orElse(new int[0]);
			if (ids.length == 2) list.add(ids);
		}
		return list;
	}

	private static boolean here(Entity e) {
		return e != null && e.isAlive() && !e.isSpectator();
	}

	private static Vec3 edge(Entity a, Entity b) {
		return EDGES.get(key(a.getId(), b.getId()));
	}

	private static long key(int a, int b) {
		return (long) Math.min(a, b) << 32 | Math.max(a, b) & 0xFFFFFFFFL;
	}

	private static Vec3 bend(Entity a, Entity b) {
		Vec3 edge = a.onGround() ? Chained.edge(a, b, edge(a, b)) : Chained.edge(b, a, edge(a, b));
		if (edge == null) EDGES.remove(key(a.getId(), b.getId()));
		else EDGES.put(key(a.getId(), b.getId()), edge);
		return edge;
	}

	// ------------------------------------------------------------------ the pull

	/** After the own body has moved: the chain corrects what it did. */
	static void move(LocalPlayer player) {
		List<int[]> links = links();
		boolean hooked = false;
		for (int[] l : links) {
			int other = l[0] == player.getId() ? l[1] : l[1] == player.getId() ? l[0] : -1;
			Entity o = other < 0 ? null : player.level().getEntity(other);
			if (!here(o) || player.isSpectator()) continue;
			Vec3 before = LAST.getOrDefault(other, o.position()), theirs = o.position().subtract(before);
			LAST.put(other, o.position());
			if (theirs.lengthSqr() > 16) theirs = Vec3.ZERO;
			hooked |= pull(player, o, theirs);
		}
		if (!hooked) climbs = false;
		LAST.keySet().removeIf(id -> links.stream().noneMatch(l -> l[0] == id || l[1] == id));
	}

	/** @return true while this one is held by the other */
	private static boolean pull(LocalPlayer me, Entity o, Vec3 theirs) {
		Vec3 bend = bend(me, o), way = (bend == null ? o.position() : bend).subtract(me.position());
		double far = Chained.far(me.position(), o.position(), bend), over = far - Chained.LENGTH;
		if (far < 0.5 || far > Chained.LENGTH + 8) return false;
		Vec3 n = way.normalize(), v = me.getDeltaMovement();
		boolean ground = me.onGround(), held = !ground && o.onGround(), braced = ground && me.isShiftKeyDown();
		boolean above = way.y > 0.6;
		if (held && above && (climbs || over > -0.3)) {
			// Hand over hand up the chain. Without this nobody ever gets over the edge again.
			climbs = me.input.keyPresses.jump();
			if (climbs) {
				Vec3 flat = new Vec3(n.x, 0, n.z);
				double in = me.horizontalCollision ? 0.05 : 0.09;
				me.setDeltaMovement(v.x * 0.8 + flat.x * in, Math.max(v.y, way.y < 1.3 ? 0.3 : 0.17), v.z * 0.8 + flat.z * in);
				me.fallDistance = 0;
				return true;
			}
		} else if (climbs && held && me.input.keyPresses.jump()) {
			// The last bit, over the edge and onto the ground.
			me.setDeltaMovement(n.x * 0.2, Math.max(v.y, 0.05), n.z * 0.2);
			return true;
		}
		boolean hangs = ground && !o.onGround() && o.getY() < me.getY() - 0.5;
		// The weight is there as soon as the chain is almost straight.
		if (over <= (hangs ? -0.4 : 0)) return held;
		// Around a corner only the part along the other half of the chain counts.
		if (bend != null) theirs = n.scale(theirs.dot(o.position().subtract(bend).normalize()));
		double apart = Math.max(0, theirs.subtract(v).dot(n)), spring = Math.clamp(over, 0, 3) * 0.25;
		if (!ground) {
			// On the end of the chain: a pendulum. Air hardly slows it down.
			double give = o.onGround() ? 1 : 0.5;
			if (o.onGround() && bend == null) v = new Vec3(v.x * 1.075, v.y, v.z * 1.075);
			// Over an edge the chain slides back to the shortest way.
			else if (bend != null) v = v.add(new Vec3(o.getX() - me.getX(), 0, o.getZ() - me.getZ()).normalize().scale(0.02));
			apart = Math.max(0, theirs.subtract(v).dot(n));
			me.setDeltaMovement(v.add(n.scale(apart * give + spring * give)));
			// Pulled up against the edge: the last bit goes over it, not into it.
			if (o.onGround() && me.horizontalCollision && way.y > -0.2 && o.getY() - me.getY() < 1.4) me.setDeltaMovement(n.x * 0.15, 0.34, n.z * 0.15);
			if (o.onGround()) me.fallDistance = 0;
			return held;
		}
		if (hangs) {
			// The weight of the friend pulls towards the edge. Sneaking holds it, walking backwards pulls the friend up.
			Vec3 edge = new Vec3(way.x, 0, way.z);
			if (edge.lengthSqr() < 1e-4) return false;
			edge = edge.normalize();
			double jerk = Math.max(0, (bend == null ? -theirs.y : theirs.dot(n)) - 0.15);
			double force = braced ? jerk * 0.08 : jerk * 0.5 + 0.05 + Math.min(0.03, spring * 0.3);
			// A friend is heavy: step by step, and never faster than the friend comes up.
			double away = -v.dot(edge), most = over > 0.6 ? 0 : 0.09;
			if (away > most) v = v.add(edge.scale(away - most));
			me.setDeltaMovement(v.add(edge.scale(force)));
			return false;
		}
		// Both on their feet: whoever walks away takes the other one along.
		Vec3 flat = new Vec3(n.x, 0, n.z);
		double give = braced ? 0.12 : 0.5;
		me.setDeltaMovement(v.add(flat.scale((apart + spring) * give)));
		return false;
	}

	// ------------------------------------------------------------------ what everybody sees

	private static Pull pull(Entity e, float partial) {
		Pull best = null;
		for (int[] l : links()) {
			int other = l[0] == e.getId() ? l[1] : l[1] == e.getId() ? l[0] : -1;
			Entity o = other < 0 ? null : e.level().getEntity(other);
			if (!here(o) || !here(e)) continue;
			Vec3 at = e.getPosition(partial), there = o.getPosition(partial), bend = edge(e, o), way = there.subtract(at);
			double far = Chained.far(at, there, bend);
			if (far < 0.3) continue;
			float tight = Style.easeInOut((float) (far - Chained.LENGTH + 0.7) / 0.6F);
			float hang = !e.onGround() && o.onGround() && way.y > 0.8 ? tight : 0, hold = e.onGround() && (!o.onGround() && way.y < -0.8 || e.isCrouching()) ? tight : 0;
			if (best == null || tight > best.tight) best = new Pull(aim(at, there, bend), tight, hang, hold);
		}
		return best;
	}

	/** Where the chain goes from here. The hands are higher than the feet, so to the edge it goes down a little. */
	private static Vec3 aim(Vec3 at, Vec3 there, Vec3 bend) {
		if (bend == null) return there.subtract(at).normalize();
		return bend.subtract(at.add(0, at.y > there.y ? 1 : 0, 0)).normalize();
	}

	static void tick(ClientLevel level) {
		List<int[]> links = links();
		if (links.isEmpty()) {
			if (!ROPES.isEmpty() || !SOFT.isEmpty()) clear();
			return;
		}
		List<Long> alive = new ArrayList<>();
		for (int[] l : links) {
			Entity a = level.getEntity(l[0]), b = level.getEntity(l[1]);
			if (!here(a) || !here(b)) continue;
			Vec3 bend = bend(a, b);
			for (Entity e : List.of(a, b)) {
				Pull p = pull(e, 1);
				float[] soft = SOFT.computeIfAbsent(e.getId(), i -> new float[4]);
				soft[2] = soft[0];
				soft[3] = soft[1];
				soft[0] += ((p == null ? 0 : p.hang) - soft[0]) * 0.3F;
				soft[1] += ((p == null ? 0 : p.hold) - soft[1]) * 0.3F;
			}
			Vec3 from = end(a, b, 1), to = end(b, a, 1);
			if (from.distanceTo(to) > 40) continue;
			long key = (long) l[0] << 32 | l[1] & 0xFFFFFFFFL;
			alive.add(key);
			ROPES.computeIfAbsent(key, k -> new Rope(from, to)).step(level, from, to, corner(a, b, bend));
		}
		ROPES.keySet().retainAll(alive);
	}

	static void hints(List<EventKeys.Hint> list) {
		var options = Minecraft.getInstance().options;
		int own = Minecraft.getInstance().player.getId();
		if (soft(own, 0, 1) > 0.3F) list.add(new EventKeys.Hint(options.keyJump, "climb"));
		else {
			list.add(new EventKeys.Hint(options.keyShift, "hold_on"));
			if (soft(own, 1, 1) > 0.3F) list.add(new EventKeys.Hint(options.keyDown, "pull_up"));
		}
	}

	/** The chain lies on the edge itself, the body hangs a little in front of it. */
	private static Vec3 corner(Entity a, Entity b, Vec3 bend) {
		if (bend == null) return null;
		Vec3 back = (a.getY() > b.getY() ? a : b).position().subtract(bend).multiply(1, 0, 1);
		return bend.add(back.normalize().scale(Math.min(back.length(), 0.24))).add(0, 0.07, 0);
	}

	private static float soft(int id, int what, float partial) {
		float[] s = SOFT.get(id);
		return s == null ? 0 : Mth.lerp(partial, s[what + 2], s[what]);
	}

	private static float body(Entity e, float partial) {
		return e instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : e.getViewYRot(partial);
	}

	private static boolean firstPerson(Entity e) {
		Minecraft client = Minecraft.getInstance();
		return e == client.player && client.options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null;
	}

	private static double waist(Entity e) {
		return (e.isCrouching() ? 0.62 : 0.74) * e.getBbHeight() / (e.isCrouching() ? 1.5 : 1.8);
	}

	/** Where the chain leaves the body: the ring on the belt, or the hands while they hold it. */
	private static Vec3 end(Entity e, Entity other, float partial) {
		Vec3 at = e.getPosition(partial), way = other.getPosition(partial).subtract(at);
		float hands = Math.max(soft(e.getId(), 0, partial), soft(e.getId(), 1, partial));
		int side = side(e, way, partial);
		float yaw = body(e, partial);
		Vec3 out = Vec3.directionFromRotation(0, yaw + side * 90);
		Vec3 belt = at.add(out.scale(side % 2 == 0 ? 0.24 : 0.33)).add(0, waist(e), 0);
		if (hands < 0.01F) return belt;
		boolean own = firstPerson(e);
		Vec3 dir = aim(at, other.getPosition(partial), edge(e, other)), grip = at.add(0, own ? 0.95 : 1.12, 0).add(dir.scale(own ? 0.45 : 0.62));
		return belt.lerp(grip, hands);
	}

	/** 0 front, 1 right, 2 back, 3 left. */
	private static int side(Entity e, Vec3 way, float partial) {
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		return Math.floorMod(Math.round(Mth.wrapDegrees(yaw - body(e, partial)) / 90), 4);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		for (int[] l : links()) {
			Rope rope = ROPES.get((long) l[0] << 32 | l[1] & 0xFFFFFFFFL);
			Entity a = level.getEntity(l[0]), b = level.getEntity(l[1]);
			if (rope == null || a == null || b == null) continue;
			Vec3 from = end(a, b, partial), to = end(b, a, partial);
			Vec3[] at = new Vec3[PARTS + 1];
			for (int i = 0; i <= PARTS; i++) at[i] = rope.before[i].lerp(rope.at[i], partial);
			// Between two ticks the bodies move smoothly, so the ends have to go with them.
			Vec3 da = from.subtract(at[0]), db = to.subtract(at[PARTS]);
			for (int i = 0; i <= PARTS; i++) {
				double t = i / (double) PARTS;
				at[i] = at[i].add(da.scale((1 - t) * (1 - t))).add(db.scale(t * t));
			}
			pose.pushPose();
			pose.translate(-camera.x, -camera.y, -camera.z);
			out.submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> chain(p, buffer, level, at, camera));
			for (Entity e : List.of(a, b)) if (!firstPerson(e) && !e.isInvisible()) out.submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> belt(p, buffer, level, e, e == a ? b : a, partial, camera));
			pose.popPose();
		}
	}

	private static void chain(PoseStack.Pose p, VertexConsumer buffer, ClientLevel level, Vec3[] at, Vec3 camera) {
		Vec3 up = new Vec3(0, 1, 0);
		for (int i = 0; i < PARTS; i++) {
			Vec3 way = at[i + 1].subtract(at[i]);
			if (way.lengthSqr() < 1e-8) continue;
			Vec3 t = way.normalize();
			// Carried along from link to link, so that the chain never twists on its own.
			Vec3 u = up.subtract(t.scale(up.dot(t)));
			if (u.lengthSqr() < 1e-4) u = Math.abs(t.x) > 0.7 ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0).subtract(t.scale(t.x));
			u = u.normalize();
			up = u;
			Vec3 w = t.cross(u), wide = i % 2 == 0 ? u : w, flat = i % 2 == 0 ? w : u, middle = at[i].lerp(at[i + 1], 0.5);
			int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(middle.add(0, 0.1, 0)));
			double half = way.length() * 0.5 + 0.055, thick = 0.02, out = 0.062;
			for (int s = -1; s <= 1; s += 2) {
				box(p, buffer, middle.add(wide.scale(s * out)), t.scale(half), wide.scale(thick), flat.scale(thick), STEEL, light);
				box(p, buffer, middle.add(t.scale(s * (half - thick))), t.scale(thick), wide.scale(out - thick), flat.scale(thick), STEEL, light);
			}
		}
	}

	/** Around the hips, with a ring on the side where the friend is. */
	private static void belt(PoseStack.Pose p, VertexConsumer buffer, ClientLevel level, Entity e, Entity other, float partial, Vec3 camera) {
		Vec3 feet = e.getPosition(partial), way = other.getPosition(partial).subtract(feet);
		float yaw = body(e, partial);
		Vec3 ahead = Vec3.directionFromRotation(0, yaw), right = Vec3.directionFromRotation(0, yaw + 90), up = new Vec3(0, 1, 0);
		Vec3 middle = feet.add(0, waist(e), 0);
		if (e.isCrouching()) middle = middle.subtract(ahead.scale(0.1));
		int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(feet.add(0, 0.9, 0)));
		double x = 0.252, z = 0.135, high = 0.045;
		box(p, buffer, middle, right.scale(x), up.scale(high), ahead.scale(z), LEATHER, light);
		int side = side(e, way, partial);
		Vec3 out = Vec3.directionFromRotation(0, yaw + side * 90), along = up.cross(out);
		Vec3 ring = middle.add(out.scale((side % 2 == 0 ? z : x) + 0.025));
		for (int s = -1; s <= 1; s += 2) {
			box(p, buffer, ring.add(up.scale(s * 0.06)), along.scale(0.08), up.scale(0.02), out.scale(0.025), IRON, light);
			box(p, buffer, ring.add(along.scale(s * 0.06)), along.scale(0.02), up.scale(0.042), out.scale(0.025), IRON, light);
		}
	}

	/** A box around a point, given by its three half sides. */
	private static void box(PoseStack.Pose p, VertexConsumer buffer, Vec3 c, Vec3 a, Vec3 b, Vec3 d, int color, int light) {
		Vec3[] s = {a, b, d};
		for (int i = 0; i < 3; i++) for (int k = -1; k <= 1; k += 2) {
			Vec3 n = s[i].scale(k), u = s[(i + 1) % 3], v = s[(i + 2) % 3], m = c.add(n), normal = n.normalize();
			if (u.cross(v).dot(n) < 0) u = u.scale(-1);
			// Light from above and a little from the side.
			float bright = (float) (0.72 + 0.34 * normal.y + 0.1 * normal.x - 0.06 * normal.z);
			int shade = Style.mix(0xFF000000, color, Math.clamp(bright, 0.3F, 1)), top = bright > 1 ? Style.mix(shade, 0xFFFFFFFF, 0.12F) : shade;
			corner(p, buffer, m.subtract(u).subtract(v), top, light);
			corner(p, buffer, m.add(u).subtract(v), top, light);
			corner(p, buffer, m.add(u).add(v), top, light);
			corner(p, buffer, m.subtract(u).add(v), top, light);
		}
	}

	private static void corner(PoseStack.Pose p, VertexConsumer buffer, Vec3 at, int color, int light) {
		buffer.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
	}

	// ------------------------------------------------------------------ bodies

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player)) return;
		state.setData(LOOK, null);
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float hang = soft(entity.getId(), 0, partial), hold = soft(entity.getId(), 1, partial);
		if (Math.max(hang, hold) < 0.02F || !(state instanceof AvatarRenderState s)) return;
		Pull p = pull(entity, partial);
		if (p == null) return;
		// Turned to the chain, the eyes still go where they want.
		float head = s.bodyRot + s.yRot, strong = Math.max(hang, hold);
		if (p.dir.horizontalDistance() > 0.15) s.bodyRot = Mth.rotLerp(strong, s.bodyRot, (float) Math.toDegrees(Math.atan2(-p.dir.x, p.dir.z)));
		s.yRot = Math.clamp(Mth.wrapDegrees(head - s.bodyRot), -75F, 75F);
		if (hang > 0.3F) s.walkAnimationSpeed = 0;
		// Into the space of the model: x to its left, y down, z to the back.
		Vec3 ahead = Vec3.directionFromRotation(0, s.bodyRot), right = Vec3.directionFromRotation(0, s.bodyRot + 90);
		s.setData(LOOK, new Look(new Vector3f((float) -p.dir.dot(right), (float) -p.dir.y, (float) -p.dir.dot(ahead)), hang, hold, EventView.now()));
	}

	/** Leans against the weight. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look look = state.getData(LOOK);
		if (look != null && look.hold > 0) pose.rotate(Axis.XP.rotationDegrees(13 * look.hold));
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState s) || !(model instanceof PlayerModel m)) return;
		Look look = s.getData(LOOK);
		if (look == null) return;
		float strong = Math.max(look.hang, look.hold), pull = EventView.calm() ? 0 : Mth.sin(look.time * 0.35F) * 0.05F;
		for (int side = -1; side <= 1; side += 2) {
			var arm = side > 0 ? m.leftArm : m.rightArm;
			// Both hands close around the chain in front of the chest, one above the other.
			Vector3f along = new Vector3f(look.dir).mul(11 - side * 1.5F).add(-side * 4.6F, 2 + pull * 10, -0.5F);
			TempoView.bend(arm, TempoView.aim(along, new Vector3f(side, 0, 0.1F), side), strong);
		}
		if (look.hang > 0) {
			float swing = Mth.sin(look.time * 0.13F) * 0.22F;
			m.rightLeg.xRot = Mth.lerp(look.hang, m.rightLeg.xRot, 0.12F + swing);
			m.leftLeg.xRot = Mth.lerp(look.hang, m.leftLeg.xRot, 0.05F - swing);
			m.rightLeg.zRot = 0.08F * look.hang;
			m.leftLeg.zRot = -0.08F * look.hang;
		}
		if (look.hold > 0 && !s.isCrouching) {
			// One foot against the ground in front.
			m.rightLeg.xRot = Mth.lerp(look.hold, m.rightLeg.xRot, -0.75F);
			m.leftLeg.xRot = Mth.lerp(look.hold, m.leftLeg.xRot, 0.2F);
		}
	}
}
