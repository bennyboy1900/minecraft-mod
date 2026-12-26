package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Hundreds of ants and slime that lies over whatever the world is made of. Everything goes into one single batch. */
final class HeroCrowd {
	private static final class Ant {
		Vec3 before, at, up, way, wayBefore;
		final float seed = RANDOM.nextFloat() * 100, pace = 0.75F + RANDOM.nextFloat() * 0.5F;
		/** Its own place in the crowd, compared to the leader. */
		final Vec3 spot;

		Ant(Vec3 at) {
			double a = RANDOM.nextDouble() * Math.PI * 2, r = Math.sqrt(RANDOM.nextDouble()) * 3.1;
			spot = new Vec3(Math.cos(a) * r, 0, Math.sin(a) * r);
			this.before = this.at = at;
			up = new Vec3(0, 1, 0);
			way = wayBefore = new Vec3(Math.cos(a), 0, Math.sin(a));
		}
	}

	private record Face(BlockPos pos, Direction side) {
	}

	private static final class Slime {
		final List<Face> faces = new ArrayList<>();
		Vec3 middle = Vec3.ZERO;
		float wide, wideBefore;
		int age;
		boolean over;
	}

	private static final int MANY = 230, LIGHT = LightCoordsUtil.FULL_BRIGHT;
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Map<UUID, List<Ant>> SWARMS = new HashMap<>();
	private static final Map<UUID, Slime> SLIMES = new HashMap<>();

	private HeroCrowd() {
	}

	static void clear() {
		SWARMS.clear();
		SLIMES.clear();
	}

	static void tick(HeroView.Figure f, Entity e, ClientLevel level, float now) {
		if (f.swarms(now)) swarm(SWARMS.computeIfAbsent(f.id, i -> new ArrayList<>()), e, level, now);
		else SWARMS.remove(f.id);
		if (f.slimy(now) || SLIMES.containsKey(f.id)) {
			Slime s = SLIMES.computeIfAbsent(f.id, i -> new Slime());
			s.age++;
			s.wideBefore = s.wide;
			float goal = f.slimy(now) ? f.slimeWide : 0;
			s.wide += Math.clamp(goal - s.wide, -0.9F, 0.35F);
			s.over = f.mode.equals("ceil");
			Vec3 at = e.position();
			if (goal <= 0 && s.wide <= 0.05F) {
				SLIMES.remove(f.id);
				return;
			}
			if (s.age % 3 == 1 || at.distanceTo(s.middle) > 0.25) spread(s, level, at, e.getBbHeight());
		}
	}

	// ------------------------------------------------------------------ ants

	private static HitResult clip(ClientLevel level, Vec3 a, Vec3 b, Entity e) {
		return level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
	}

	private static void swarm(List<Ant> ants, Entity e, ClientLevel level, float now) {
		Vec3 leader = e.position().add(0, 0.05, 0);
		for (int i = 0; i < 24 && ants.size() < MANY; i++) ants.add(new Ant(leader.add(RANDOM.nextGaussian() * 0.25, 0.05, RANDOM.nextGaussian() * 0.25)));
		for (Ant a : ants) {
			a.before = a.at;
			a.wayBefore = a.way;
			Vec3 goal = leader.add(a.spot).subtract(a.at);
			if (goal.length() > 9) {
				a.at = a.before = leader.add(a.spot.scale(0.3)).add(0, 0.2, 0);
				a.up = new Vec3(0, 1, 0);
				continue;
			}
			// Everybody wants to its place, wanders about on the way there and never stands still.
			Vec3 stray = new Vec3(Math.sin(now * 0.21 + a.seed), Math.sin(now * 0.17 + a.seed * 2), Math.cos(now * 0.19 + a.seed * 3));
			Vec3 want = goal.scale(0.55).add(stray.scale(0.9));
			want = want.subtract(a.up.scale(want.dot(a.up)));
			if (want.lengthSqr() < 0.001) want = a.way;
			a.way = a.way.scale(0.72).add(want.normalize().scale(0.28));
			a.way = a.way.subtract(a.up.scale(a.way.dot(a.up)));
			a.way = a.way.lengthSqr() < 0.001 ? new Vec3(a.up.y, a.up.z, a.up.x) : a.way.normalize();
			double step = Math.min(0.62, 0.1 + goal.length() * 0.14) * a.pace;
			Vec3 from = a.at.add(a.up.scale(0.12)), to = from.add(a.way.scale(step));
			HitResult hit = clip(level, from, to, e);
			if (hit instanceof net.minecraft.world.phys.BlockHitResult b && hit.getType() != HitResult.Type.MISS) {
				// A wall: up it goes.
				Vec3 up = a.up;
				a.up = b.getDirection().getUnitVec3();
				a.at = hit.getLocation().add(a.up.scale(0.02));
				a.way = up;
				continue;
			}
			hit = clip(level, to, to.subtract(a.up.scale(0.75)), e);
			if (hit instanceof net.minecraft.world.phys.BlockHitResult b && hit.getType() != HitResult.Type.MISS) {
				a.at = hit.getLocation().add(a.up.scale(0.02));
				continue;
			}
			// The end of the block: around the edge and down on the other side.
			Vec3 below = to.subtract(a.up.scale(0.3));
			hit = clip(level, below, below.subtract(a.way.scale(step + 0.5)), e);
			if (hit instanceof net.minecraft.world.phys.BlockHitResult b && hit.getType() != HitResult.Type.MISS) {
				Vec3 up = a.up;
				a.up = b.getDirection().getUnitVec3();
				a.at = hit.getLocation().add(a.up.scale(0.02));
				a.way = up.scale(-1);
			} else {
				a.up = new Vec3(0, 1, 0);
				a.at = a.at.add(a.way.scale(step)).add(0, -0.6, 0);
				if (!level.noBlockCollision(null, net.minecraft.world.phys.AABB.ofSize(a.at, 0.05, 0.05, 0.05))) a.at = leader;
			}
		}
	}

	/** Three little boxes and six legs. */
	private static void ant(PoseStack.Pose p, VertexConsumer b, Vec3 at, Vec3 up, Vec3 way, float phase, float size, int light) {
		Vec3 side = up.cross(way);
		if (side.lengthSqr() < 1e-5) return;
		side = side.normalize();
		Vec3 z = side.cross(up);
		float s = size;
		Matrix4f m = new Matrix4f((float) side.x * s, (float) side.y * s, (float) side.z * s, 0, (float) up.x * s, (float) up.y * s, (float) up.z * s, 0, (float) z.x * s, (float) z.y * s, (float) z.z * s, 0, (float) at.x * 16, (float) at.y * 16, (float) at.z * 16, 1);
		HeroBody.plate(p, b, m, -0.55F, 0.45F, -2.2F, 0.55F, 1.4F, -0.7F, 0xFF241512, light);
		HeroBody.plate(p, b, m, -0.35F, 0.5F, -0.7F, 0.35F, 1.15F, 0.4F, 0xFF3A1D16, light);
		HeroBody.plate(p, b, m, -0.45F, 0.6F, 0.4F, 0.45F, 1.4F, 1.4F, 0xFF4A2219, light);
		for (int i = 0; i < 6; i++) {
			int l = i < 3 ? -1 : 1;
			float x = l * 1.35F, k = (i % 3 - 1) * 0.75F, swing = Mth.sin(phase * 1.9F + i * 2.1F) * 0.35F;
			Vector3f a = m.transformPosition(new Vector3f(l * 0.3F, 0.8F, k * 0.5F)), c = m.transformPosition(new Vector3f(l * 0.3F, 0.8F, k * 0.5F + 0.22F)), d = m.transformPosition(new Vector3f(x, 0, k + swing + 0.12F)), f = m.transformPosition(new Vector3f(x, 0, k + swing - 0.06F));
			HeroBody.quad(p, b, a, c, d, f, 0xFF1C100D, light);
		}
	}

	/** A handful of them that somebody has thrown. */
	static void clump(PoseStack.Pose p, VertexConsumer b, Vec3 at, Vec3 way, float now, int light) {
		RandomSource r = RandomSource.create(9);
		for (int i = 0; i < 16; i++) {
			Vec3 off = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(0.16), up = new Vec3(Math.sin(now * 0.5 + i), Math.cos(now * 0.45 + i), Math.sin(now * 0.4 + i * 2)).normalize();
			ant(p, b, at.add(off), up, way.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : way.normalize().add(off), now + i, 1.1F, light);
		}
	}

	/** All over somebody, always on the way up. */
	static void on(PoseStack.Pose p, VertexConsumer b, Entity e, Vec3 at, boolean eats, float age, float left, float now) {
		double w = e.getBbWidth() / 2 + 0.03, h = e.getBbHeight();
		int n = (int) Math.min(eats ? 260 : 90, (14 + age * 1.6) * Math.clamp(w * h * 1.6, 0.6, 3));
		RandomSource r = RandomSource.create(e.getId() * 13L);
		int light = LightCoordsUtil.getLightCoords(e.level(), BlockPos.containing(at.add(0, h, 0)));
		// Towards the end there is less and less left that they could stand on.
		double rest = eats ? Math.clamp(left / 26, 0.05, 1) : 1;
		for (int i = 0; i < n; i++) {
			double start = r.nextDouble(), fast = 0.004 + r.nextDouble() * 0.01, a = r.nextDouble() * Math.PI * 2 + now * (r.nextDouble() - 0.5) * 0.09, y = (start + now * fast) % 1;
			Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
			// A body is more of a box than of a pipe.
			double box = w / Math.max(Math.abs(out.x), Math.abs(out.z)) * 0.92;
			Vec3 spot = at.add(out.scale(box * (0.4 + 0.6 * rest))).add(0, y * h * rest, 0);
			ant(p, b, spot, out, new Vec3(-out.z * 0.5, 1, out.x * 0.5).normalize(), now * 1.4F + i, 1, light);
		}
	}

	// ------------------------------------------------------------------ slime

	private static boolean solid(ClientLevel level, BlockPos pos) {
		var shape = level.getBlockState(pos).getCollisionShape(level, pos);
		return !shape.isEmpty() && shape.bounds().getYsize() > 0.4 && shape.bounds().getXsize() > 0.7 && shape.bounds().getZsize() > 0.7;
	}

	/** From face to face, around every corner, until it is too far away. */
	private static void spread(Slime s, ClientLevel level, Vec3 at, double high) {
		s.middle = at;
		s.faces.clear();
		Deque<Face> next = new ArrayDeque<>();
		Set<Face> seen = new HashSet<>();
		BlockPos feet = BlockPos.containing(at.x, at.y + 0.1, at.z);
		for (Direction d : Direction.values()) {
			// Whatever it touches: the floor, a wall or the ceiling.
			BlockPos wall = feet.relative(d);
			double gap = d == Direction.DOWN ? 0 : d == Direction.UP ? s.over ? 0 : 9 : Math.abs(d.getAxis().choose(at.x, at.y, at.z) - (d.getAxis().choose(feet.getX(), feet.getY(), feet.getZ()) + (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0)));
			if (gap < 0.35 && solid(level, wall)) next.add(new Face(wall, d.getOpposite()));
		}
		if (next.isEmpty()) for (int y = 1; y < 4; y++) if (solid(level, feet.below(y))) {
			next.add(new Face(feet.below(y), Direction.UP));
			break;
		}
		double reach = Math.max(1.2, s.wide + 0.9);
		seen.addAll(next);
		while (!next.isEmpty() && s.faces.size() < 620) {
			Face f = next.removeFirst();
			s.faces.add(f);
			BlockPos air = f.pos.relative(f.side);
			for (Direction t : Direction.values()) {
				if (t.getAxis() == f.side.getAxis()) continue;
				BlockPos inner = air.relative(t), flat = f.pos.relative(t);
				Face to = solid(level, inner) ? new Face(inner, t.getOpposite()) : solid(level, flat) ? new Face(flat, f.side) : new Face(f.pos, t);
				if (middle(to).distanceTo(at) > reach || !seen.add(to)) continue;
				next.addLast(to);
			}
		}
	}

	private static Vec3 middle(Face f) {
		return Vec3.atCenterOf(f.pos).add(f.side.getUnitVec3().scale(0.5));
	}

	private static double noise(Vec3 v, float now) {
		return Math.sin(v.x * 2.1 + now * 0.05) * Math.sin(v.z * 1.9 - now * 0.04) + 0.6 * Math.sin(v.y * 2.7 + v.x * 1.3 + now * 0.07);
	}

	/** The surface at one place: how thick, and thinner towards the rim until nothing is left. */
	private static Vec3 lift(Vec3 v, Vec3 n, Vec3 middle, double wide, float now) {
		double d = v.distanceTo(middle), k = Math.clamp(1 - d / wide, 0, 1);
		double wave = Math.max(0, Math.sin(d * 2.6 - now * 0.32)) * 0.05 * k;
		return v.add(n.scale(0.015 + 0.16 * Math.sqrt(k) + 0.03 * noise(v, now) * k + wave));
	}

	private static int color(Vec3 v, Vec3 n, float now) {
		// Black with a cold shine that wanders over it.
		double shine = Math.pow(0.5 + 0.5 * Math.sin(v.x * 3.1 + v.y * 2.3 + v.z * 2.7 + now * 0.09 + noise(v, now) * 1.5), 9);
		int base = n.y > 0.5 ? 0xFF171924 : n.y < -0.5 ? 0xFF0C0C13 : 0xFF11121B;
		return Style.mix(base, 0xFF9FB2D8, (float) (0.42 * shine));
	}

	static void solid(PoseStack.Pose p, VertexConsumer b, Vec3 camera, ClientLevel level, float now, float partial) {
		SWARMS.forEach((id, ants) -> {
			for (Ant a : ants) {
				Vec3 at = a.before.lerp(a.at, partial);
				if (at.distanceToSqr(camera) > 60 * 60) continue;
				ant(p, b, at, a.up, a.wayBefore.lerp(a.way, partial), now * 1.5F + a.seed, 1.15F, LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.add(a.up.scale(0.3)))));
			}
		});
		SLIMES.forEach((id, s) -> slime(p, b, id, s, level, now, partial));
	}

	private static void slime(PoseStack.Pose p, VertexConsumer b, UUID id, Slime s, ClientLevel level, float now, float partial) {
		double wide = Mth.lerp(partial, s.wideBefore, s.wide);
		if (wide < 0.1) return;
		Entity e = level.getPlayerByUUID(id);
		Vec3 middle = e == null ? s.middle : e.getPosition(partial);
		int cuts = 4;
		for (Face f : s.faces) {
			Vec3 n = f.side.getUnitVec3(), u = f.side.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), v = n.cross(u), corner = middle(f).subtract(u.scale(0.5)).subtract(v.scale(0.5));
			int light = LightCoordsUtil.getLightCoords(level, f.pos.relative(f.side));
			for (int i = 0; i < cuts; i++) for (int k = 0; k < cuts; k++) {
				Vec3 a = corner.add(u.scale(i / (double) cuts)).add(v.scale(k / (double) cuts)), c = a.add(u.scale(0.5 / cuts)).add(v.scale(0.5 / cuts));
				// Fingers at the rim.
				double rim = wide * (0.86 + 0.16 * noise(c.scale(1.4), now * 0.6F));
				if (c.distanceTo(middle) > rim) continue;
				Vec3 a1 = a.add(u.scale(1.0 / cuts)), a2 = a1.add(v.scale(1.0 / cuts)), a3 = a.add(v.scale(1.0 / cuts));
				Vec3 q0 = lift(a, n, middle, rim + 0.2, now), q1 = lift(a1, n, middle, rim + 0.2, now), q2 = lift(a2, n, middle, rim + 0.2, now), q3 = lift(a3, n, middle, rim + 0.2, now);
				int tone = color(c, n, now);
				HeroBody.quad(p, b, px(q0), px(q1), px(q2), px(q3), tone, light);
			}
			int hash = f.pos.hashCode() * 31 + f.side.ordinal();
			if ((hash & 3) == 0 && f.side != Direction.UP && middle(f).distanceTo(middle) < wide * 0.9) {
				// It hangs over the edge and drips.
				float t = (now * 0.013F + (hash & 63) / 64F) % 1, long_ = 2 + 7 * Style.easeInOut(t);
				Vector3f at = px(middle(f).add(n.scale(0.06)));
				HeroProps.rod(p, b, at, new Vector3f(at).add(0, -long_, 0), 0.8F * (1 - t * 0.5F), 0xFF11121B, light);
				HeroProps.rod(p, b, new Vector3f(at).add(0, -long_, 0), new Vector3f(at).add(0, -long_ - 1.4F, 0), 1.1F, 0xFF1C1F2C, light);
			}
		}
		Minecraft client = Minecraft.getInstance();
		if (e == null || e == client.player && client.options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null) return;
		// In the middle something looks out of it.
		Vec3 up = s.over ? new Vec3(0, -1, 0) : new Vec3(0, 1, 0), look = Vec3.directionFromRotation(0, e.getViewYRot(partial)), side = up.cross(look);
		Vec3 foot = s.over ? middle.add(0, e.getBbHeight(), 0) : middle;
		int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(foot.add(up.scale(0.5))));
		int rows = 6, columns = 12;
		Vector3f[][] g = new Vector3f[rows + 1][columns + 1];
		for (int i = 0; i <= rows; i++) for (int k = 0; k <= columns; k++) {
			double t = i / (double) rows, a = k * Math.PI * 2 / columns, r = 0.85 * Math.pow(1 - t, 0.6) * (1 + 0.09 * Math.sin(a * 3 + now * 0.2)), y = 0.62 * Math.pow(t, 0.8) * (1 + 0.1 * Math.sin(now * 0.17));
			g[i][k] = px(foot.add(side.scale(Math.cos(a) * r)).add(look.scale(Math.sin(a) * r)).add(up.scale(y)));
		}
		for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
			Vec3 c = HeroProps.vec(g[i][k]).scale(1 / 16.0);
			HeroBody.quad(p, b, g[i][k], g[i][k + 1], g[i + 1][k + 1], g[i + 1][k], color(c, up, now), light);
		}
		for (int l = -1; l <= 1; l += 2) {
			// The eyes: white, pointed and never friendly.
			Vec3 eye = foot.add(up.scale(0.36)).add(look.scale(0.6)).add(side.scale(l * 0.1)), out = side.scale(l);
			HeroBody.quad(p, b, px(eye), px(eye.add(out.scale(0.34)).add(up.scale(0.2)).subtract(look.scale(0.18))), px(eye.add(out.scale(0.3)).add(up.scale(0.04)).subtract(look.scale(0.12))), px(eye.add(out.scale(0.08)).subtract(up.scale(0.05))), 0xFFF2F6FF, LIGHT);
		}
	}

	private static Vector3f px(Vec3 v) {
		return new Vector3f((float) (v.x * 16), (float) (v.y * 16), (float) (v.z * 16));
	}
}
