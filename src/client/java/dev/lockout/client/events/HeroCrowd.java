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
		int n = (int) Math.min(eats ? 170 : 90, (14 + age * 1.6) * Math.clamp(w * h * 1.6, 0.6, 3));
		RandomSource r = RandomSource.create(e.getId() * 13L);
		int light = LightCoordsUtil.getLightCoords(e.level(), BlockPos.containing(at.add(0, h + (eats ? 1 : 0), 0)));
		for (int i = 0; i < n; i++) {
			double start = r.nextDouble(), fast = 0.004 + r.nextDouble() * 0.01, a = r.nextDouble() * Math.PI * 2 + now * (r.nextDouble() - 0.5) * 0.09, y = (start + now * fast) % 1;
			Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
			// A body is more of a box than of a pipe.
			double box = w / Math.max(Math.abs(out.x), Math.abs(out.z)) * 0.92;
			Vec3 spot = at.add(out.scale(box)).add(0, y * h, 0);
			ant(p, b, spot, out, new Vec3(-out.z * 0.5, 1, out.x * 0.5).normalize(), now * 1.4F + i, 1, light);
		}
	}

	/** They come from all sides in curved lanes, and go down the hole with what they have got. */
	static void hole(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out, Vec3 camera, Vec3 at, double wide, float age, float open, float now) {
		int light = LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(at.add(0, 0.5, 0)));
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, dev.lockout.client.render.World3D.solid(), (p, b) -> {
			RandomSource r = RandomSource.create(5);
			for (int i = 0; i < 90; i++) {
				double start = r.nextDouble(), t = (start + age * (0.018 + r.nextDouble() * 0.012)) % 1, far = (wide + 2.2) * (1 - t) + wide * 0.45 * t;
				double a = (i % 6) * Math.PI / 3 + (r.nextDouble() - 0.5) * 0.35 + t * 1.5;
				// Nobody appears out of nothing: small at the rim, and gone below the edge in the middle.
				float size = (float) (1.2 * Math.min(1, t * 5) * open);
				if (size < 0.05F) continue;
				Vec3 out2 = new Vec3(Math.cos(a), 0, Math.sin(a)), way = out2.scale(-1).add(new Vec3(-out2.z, 0, out2.x).scale(0.7)).normalize();
				ant(p, b, at.add(out2.scale(far)).add(0, 0.03 - Math.max(0, t - 0.85) * 1.2, 0), new Vec3(0, 1, 0), way, now * 1.6F + i, size, light);
			}
		});
		pose.popPose();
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

	/** Black with a cold shine that wanders over it, in the same steps of colour as any other block. */
	private static int color(Vec3 v, Vec3 n, float now) {
		double shine = 0.5 + 0.5 * Math.sin(v.x * 1.7 + v.y * 1.9 + v.z * 1.4 + Math.floor(now / 3) * 0.16 + noise(v, 0));
		int hash = (int) (Math.floor(v.x * 8) * 73856093) ^ (int) (Math.floor(v.y * 8) * 19349663) ^ (int) (Math.floor(v.z * 8) * 83492791);
		int tone = Math.floorMod(hash >> 3, 7);
		int base = shine > 0.97 ? 0xFF8C9CC4 : shine > 0.9 ? 0xFF3C4460 : tone < 2 ? 0xFF1E2130 : tone < 5 ? 0xFF161824 : 0xFF10111A;
		return n.y > 0.5 ? base : Style.mix(base, 0xFF000000, n.y < -0.5 ? 0.45F : 0.25F);
	}

	/** How thick the slime is at a place of the surface, or 0 where there is none: fingers at the rim, and two steps up to the middle. */
	private static double thick(Vec3 v, Vec3 middle, double wide, float now) {
		double d = v.distanceTo(middle), rim = wide * (0.84 + 0.2 * noise(v.scale(1.4), (float) Math.floor(now / 4) * 2.4F));
		return d > rim ? 0 : d > rim - 0.3 ? 0.045 : d > wide * 0.45 ? 0.09 : 0.14;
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
		// A skin of little blocks with real sides, also around every edge of the ground.
		int cuts = s.faces.size() > 260 ? 4 : 8;
		double part = 1.0 / cuts;
		for (Face f : s.faces) {
			Vec3 n = f.side.getUnitVec3(), u = f.side.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), v = n.cross(u), corner = middle(f).subtract(u.scale(0.5)).subtract(v.scale(0.5));
			if (middle(f).distanceTo(middle) > wide * 1.1 + 0.8) continue;
			int light = LightCoordsUtil.getLightCoords(level, f.pos.relative(f.side));
			BlockPos air = f.pos.relative(f.side);
			// At an outer edge the skin sticks out so far that it meets the one on the other side.
			boolean[] open = new boolean[4];
			Vec3[] ways = {u.scale(-1), u, v.scale(-1), v};
			for (int w = 0; w < 4; w++) {
				Direction to = Direction.getApproximateNearest(ways[w]);
				open[w] = !solid(level, f.pos.relative(to)) && !solid(level, air.relative(to));
			}
			for (int i = 0; i < cuts; i++) for (int k = 0; k < cuts; k++) {
				Vec3 c = corner.add(u.scale((i + 0.5) * part)).add(v.scale((k + 0.5) * part));
				double high = thick(c, middle, wide, now);
				if (high <= 0) continue;
				double[] around = {thick(c.subtract(u.scale(part)), middle, wide, now), thick(c.add(u.scale(part)), middle, wide, now), thick(c.subtract(v.scale(part)), middle, wide, now), thick(c.add(v.scale(part)), middle, wide, now)};
				boolean[] edge = {i == 0 && open[0], i == cuts - 1 && open[1], k == 0 && open[2], k == cuts - 1 && open[3]};
				double u0 = i * part - (edge[0] ? high : 0), u1 = (i + 1) * part + (edge[1] ? high : 0), v0 = k * part - (edge[2] ? high : 0), v1 = (k + 1) * part + (edge[3] ? high : 0);
				Vec3 up = n.scale(high + 0.004);
				Vec3 a = corner.add(u.scale(u0)).add(v.scale(v0)), a1 = corner.add(u.scale(u1)).add(v.scale(v0)), a2 = corner.add(u.scale(u1)).add(v.scale(v1)), a3 = corner.add(u.scale(u0)).add(v.scale(v1));
				int tone = color(c, n, now);
				HeroBody.quad(p, b, px(a.add(up)), px(a1.add(up)), px(a2.add(up)), px(a3.add(up)), tone, light);
				Vec3[][] sides = {{a3, a}, {a1, a2}, {a, a1}, {a2, a3}};
				for (int w = 0; w < 4; w++) {
					double low = edge[w] ? -high : around[w];
					if (low >= high) continue;
					Vec3 foot = n.scale(Math.max(low, edge[w] ? -high : 0));
					HeroBody.quad(p, b, px(sides[w][0].add(foot)), px(sides[w][1].add(foot)), px(sides[w][1].add(up)), px(sides[w][0].add(up)), Style.mix(tone, 0xFF000000, 0.3F), light);
				}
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
