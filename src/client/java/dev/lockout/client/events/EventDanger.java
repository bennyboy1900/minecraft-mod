package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.DangerEvents;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Looks of the deadly ones: boulder, wave, zone, shark, moving walls and the red line of the sniper. */
final class EventDanger {
	private record Wall(Vec3 middle, Vec3 dir, double lane, int kind, float at, int ticks) {
	}

	private record Laser(Vec3 from, Vec3 to, int state, float at) {
	}

	private static final Map<Integer, Laser> LASERS = new HashMap<>();
	private static Vec3 boulder, boulderGoal;
	private static double boulderWay, rolled;
	private static Vec3 shark, sharkGoal;
	private static double sharkWay, sharkWayGoal;
	private static float bite = -100;
	private static Wall wall;

	private EventDanger() {
	}

	static void clear() {
		LASERS.clear();
		boulder = boulderGoal = shark = sharkGoal = null;
		wall = null;
		bite = -100;
	}

	/** @return true if the message belongs here */
	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		switch (what) {
			case "boulder" -> {
				boulderGoal = at;
				boulderWay = tag.getDoubleOr("way", 0);
				if (boulder == null) boulder = at;
			}
			case "shark" -> {
				sharkGoal = at;
				sharkWayGoal = tag.getDoubleOr("way", 0);
				if (shark == null) shark = at;
				if (tag.getBooleanOr("bite", false)) bite = now;
			}
			case "wall" -> wall = new Wall(at, new Vec3(tag.getDoubleOr("dx", 0), 0, tag.getDoubleOr("dz", 1)), tag.getDoubleOr("lane", 0), tag.getIntOr("kind", 0), now, tag.getIntOr("ticks", 60));
			case "laser" -> LASERS.put(tag.getIntOr("entity", 0), new Laser(EventView.point(tag.getCompoundOrEmpty("from")), at, tag.getIntOr("state", 0), now));
			default -> {
				return false;
			}
		}
		return true;
	}

	/** @return true if the event has its own look here and needs no marker */
	static boolean render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, float seconds, float now) {
		switch (live.id()) {
			case "boulder" -> boulder(pose, out, camera, seconds);
			case "tsunami" -> {
				Vec3 at = EventView.point(live.data().getCompoundOrEmpty("wave"));
				if (at != null) wave(pose, out, camera, live, at, now);
			}
			case "zone" -> {
				if (live.spot() != null) zone(pose, out, camera, live, live.spot(), now);
			}
			case "hole_wall" -> {
				Vec3 at = live.spot();
				if (at != null) arena(pose, out, camera, at, now);
				if (wall != null) wall(pose, out, camera, now);
			}
			case "sniper" -> lasers(pose, out, camera, now);
			case "land_shark" -> shark(pose, out, camera, seconds, now);
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick() {
		if (EventView.get("boulder") == null) boulder = boulderGoal = null;
		if (EventView.get("land_shark") == null) shark = sharkGoal = null;
		if (EventView.get("hole_wall") == null) wall = null;
		if (EventView.get("sniper") == null) LASERS.clear();
	}

	// ------------------------------------------------------------------ boulder

	private static void boulder(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		if (boulderGoal == null) return;
		Vec3 before = boulder;
		boulder = boulder.lerp(boulderGoal, 1 - Math.exp(-seconds * 9));
		double r = 3.2;
		rolled += boulder.subtract(before).horizontalDistance() / r;
		Vec3 at = boulder.add(0, r, 0);
		int rows = 40, columns = 60;
		float turn = (float) -rolled, way = (float) boulderWay;
		Vec3[][] grid = new Vec3[rows + 1][columns + 1];
		for (int i = 0; i <= rows; i++) for (int k = 0; k <= columns; k++) {
			double a = Math.PI * i / rows, b = 2 * Math.PI * (k % columns) / columns;
			Vec3 n = new Vec3(Math.cos(a), Math.sin(a) * Math.cos(b), Math.sin(a) * Math.sin(b));
			// Dents and bumps, the same at every angle because they belong to the stone.
			double bump = 1 + 0.045 * Math.sin(n.x * 5 + 1) * Math.sin(n.y * 6 + 2) + 0.03 * Math.sin(n.z * 11 + n.x * 7);
			grid[i][k] = n.scale(r * bump).xRot(turn).yRot(way);
		}
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, buffer) -> {
			for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
				Vec3[] v = {grid[i][k], grid[i][k + 1], grid[i + 1][k + 1], grid[i + 1][k]};
				Vec3 m = v[0].add(v[2]).normalize();
				float light = (float) Math.clamp(0.52 + 0.36 * m.y + 0.14 * m.x, 0.16, 1);
				int hash = Math.floorMod(i * 7919 ^ k * 104729 ^ i * k * 31, 17);
				// Moss grows in patches, not in single spots.
				boolean moss = Math.sin(i * 0.55 + 1) * Math.sin(k * 0.42) + hash * 0.03 > 0.88;
				int stone = moss ? hash % 2 == 0 ? 0xFF66784C : 0xFF718458 : hash < 5 ? 0xFF77777A : hash < 9 ? 0xFF8C8C8F : hash < 14 ? 0xFF98979A : 0xFFA9A8A9;
				boolean crack = (i * 5 + k * 3) % 61 == 0 || (k + i / 3) % 20 == 0 && i % 6 != 0;
				int color = Style.mix(0xFF1E1C22, crack ? 0xFF4A494E : stone, light);
				for (Vec3 c : v) buffer.addVertex(p, (float) c.x, (float) c.y, (float) c.z).setColor(color);
			}
		});
		pose.popPose();
		World3D.ring(pose, out, camera, boulder.add(0, 0.06, 0), 0, 3, 0x90000000, 0x00000000);
	}

	// ------------------------------------------------------------------ tsunami

	private static void wave(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 middle, float now) {
		CompoundTag tag = live.data().getCompoundOrEmpty("wave");
		Vec3 dir = new Vec3(tag.getDoubleOr("dx", 0), 0, tag.getDoubleOr("dz", 1)), side = new Vec3(dir.z, 0, -dir.x);
		double from = tag.getDoubleOr("from", 70), front = -from + Math.max(0, now - live.begin()) * tag.getDoubleOr("pace", 0.6);
		// It builds up on the horizon during the warning.
		float grown = Style.easeOut((now - live.begin() + 140) / 140F) * Style.easeOut((float) (from + 14 - front) / 20F);
		if (grown <= 0) return;
		// Outline of the wave from the front foot over the crest to the long back.
		double[][] line = {{0, 0}, {-1, 2}, {-1.2, 4.2}, {-0.4, 6.4}, {1.4, 8.1}, {2.1, 8.4}, {0.6, 9.3}, {-2.2, 9.4}, {-6, 7.6}, {-12, 4.4}, {-20, 1.4}, {-27, -0.6}};
		int[] tint = {0xF0124F8C, 0xF0175F9F, 0xF01C70B0, 0xF0308CC6, 0xF89ED8EE, 0xFFF4FCFF, 0xFFFFFFFF, 0xFFC9EDF7, 0xF03A98CC, 0xE81F6FAE, 0xD8185F9C, 0x90124F8C};
		int parts = 44;
		double half = 62;
		pose.pushPose();
		pose.translate(middle.x - camera.x, middle.y - camera.y - 1, middle.z - camera.z);
		float height = grown;
		out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, buffer) -> {
			for (int k = 0; k < parts; k++) for (int i = 0; i + 1 < line.length; i++) for (int c = 0; c < 4; c++) {
				int s = k + (c == 1 || c == 2 ? 1 : 0), l = i + (c > 1 ? 1 : 0);
				double across = -half + 2 * half * s / parts;
				double swell = 1 + 0.09 * Math.sin(s * 0.9 + now * 0.16) + 0.05 * Math.sin(s * 2.3 - now * 0.27);
				double bend = -Math.pow(across / half, 2) * 12 + Math.sin(s * 1.7 + now * 0.2) * 0.4;
				Vec3 v = dir.scale(front + line[l][0] + bend).add(side.scale(across)).add(0, line[l][1] * swell * height, 0);
				int color = tint[l];
				if ((s * 13 + l * 7 + (int) (now / 4)) % 9 == 0) color = Style.mix(color, 0xFFFFFFFF, 0.3F);
				buffer.addVertex(p, (float) v.x, (float) v.y, (float) v.z).setColor(color);
			}
		});
		pose.popPose();
		// Spray along the crest.
		var level = net.minecraft.client.Minecraft.getInstance().level;
		if (level != null && live.started()) for (int i = 0; i < 3; i++) {
			Vec3 at = middle.add(dir.scale(front + 2)).add(side.scale((Math.random() * 2 - 1) * 30)).add(0, 7.5 * grown, 0);
			level.addAlwaysVisibleParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, true, at.x, at.y, at.z, dir.x * 0.3, 0.05, dir.z * 0.3);
		}
	}

	// ------------------------------------------------------------------ zone

	private static void zone(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 middle, float now) {
		double r = DangerEvents.zone(Math.clamp((now - live.begin()) / Math.max(1F, live.end() - live.begin()), 0, 1));
		float a = Style.easeOut((now - live.begin() + 60) / 60F);
		int parts = 64;
		double low = Math.min(middle.y, camera.y) - 24, high = Math.max(middle.y, camera.y) + 46;
		int color = 0xFFB040FF;
		for (int i = 0; i < parts; i++) {
			double p = i * 2 * Math.PI / parts, q = (i + 1) * 2 * Math.PI / parts;
			Vec3 u = new Vec3(middle.x + Math.sin(p) * r, 0, middle.z + Math.cos(p) * r), v = new Vec3(middle.x + Math.sin(q) * r, 0, middle.z + Math.cos(q) * r);
			float beat = 0.24F + 0.08F * Mth.sin(now * 0.12F + i * 0.8F);
			World3D.quad(pose, out, camera, u.add(0, low, 0), v.add(0, low, 0), v.add(0, high, 0), u.add(0, high, 0), Style.alpha(0xFF6A18C8, a * (beat + 0.22F)), Style.alpha(0xFF6A18C8, a * 0.12F));
			World3D.glow(pose, out, camera, u.add(0, low, 0), v.add(0, low, 0), v.add(0, high, 0), u.add(0, high, 0), Style.alpha(color, a * beat), Style.alpha(color, a * 0.06F));
			for (int k = 0; k < 4; k++) {
				double y = middle.y - 4 + ((now * 0.06 + k * 5) % 20);
				World3D.glow(pose, out, camera, u.add(0, y, 0), v.add(0, y, 0), v.add(0, y + 0.12, 0), u.add(0, y + 0.12, 0), Style.alpha(0xFFE8B0FF, a * 0.7F), Style.alpha(0xFFE8B0FF, a * 0.7F));
			}
		}
		EventWorld.column(pose, out, camera, middle, 0.4, 0.15, 50, 0xFFFFFFFF, a * 0.45F);
		World3D.ring(pose, out, camera, middle.add(0, 0.1, 0), 3.8, 4, Style.alpha(0xFFFFFFFF, a * 0.8F), Style.alpha(0xFFFFFFFF, a * 0.3F));
	}

	// ------------------------------------------------------------------ walls

	private static void arena(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float now) {
		float pulse = 0.5F + 0.2F * Mth.sin(now * 0.15F);
		for (int i = 0; i < 4; i++) {
			Vec3 d = new Vec3(Math.round(Math.sin(i * Math.PI / 2)), 0, Math.round(Math.cos(i * Math.PI / 2))), s = new Vec3(d.z, 0, -d.x);
			Vec3 a = at.add(d.scale(5.5)).add(s.scale(-5.5)).add(0, 0.07, 0), b = a.add(s.scale(11));
			World3D.glow(pose, out, camera, a, b, b.subtract(d.scale(0.22)), a.subtract(d.scale(0.22)), Style.alpha(0xFFFFC83D, pulse), Style.alpha(0xFFFFC83D, pulse));
		}
	}

	private static final String[] PAINT = {"yellow_concrete", "orange_concrete", "pink_concrete"};

	private static void wall(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		float t = (now - wall.at) / wall.ticks;
		if (t > 1.05F) return;
		Vec3 right = new Vec3(wall.dir.z, 0, -wall.dir.x);
		Vec3 at = wall.middle.add(wall.dir.scale(-17 + 34 * t));
		float in = Math.min(Style.easeOut(t * 8), Style.easeOut((1.05F - t) * 9));
		float yaw = (float) Math.toDegrees(Math.atan2(wall.dir.x, wall.dir.z));
		double left = -5.5, l = wall.lane - 1.15, r = wall.lane + 1.15, high = 3.2 * in;
		String paint = PAINT[wall.kind];
		panel(pose, out, camera, at, right, left, l, 0, high, paint, yaw);
		panel(pose, out, camera, at, right, r, -left, 0, high, paint, yaw);
		double bottom = wall.kind == 2 ? 0.75 * in : 0, top = (wall.kind == 1 ? 1.62 : 2.6) * in;
		panel(pose, out, camera, at, right, l, r, top, high, "white_concrete", yaw);
		if (bottom > 0) panel(pose, out, camera, at, right, l, r, 0, bottom, "white_concrete", yaw);
		// Where the gap will pass, drawn on the ground.
		Vec3 a = wall.middle.add(right.scale(l)).add(0, 0.08, 0), b = wall.middle.add(right.scale(r)).add(0, 0.08, 0);
		int glow = wall.kind == 0 ? 0xFF40E0FF : wall.kind == 1 ? 0xFFFFA040 : 0xFFFF60E0;
		World3D.glow(pose, out, camera, a.add(wall.dir.scale(-5.5)), b.add(wall.dir.scale(-5.5)), b.add(wall.dir.scale(5.5)), a.add(wall.dir.scale(5.5)), Style.alpha(glow, 0.55F), Style.alpha(glow, 0.12F));
		// Bright frame around the gap.
		for (double y : new double[]{bottom, top}) {
			Vec3 u = at.add(right.scale(l)).add(0, y, 0).subtract(wall.dir.scale(-0.3)), v = u.add(right.scale(r - l));
			World3D.glow(pose, out, camera, u, v, v.add(0, 0.1, 0), u.add(0, 0.1, 0), glow, glow);
		}
	}

	private static void panel(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 right, double from, double to, double low, double high, String id, float yaw) {
		if (to - from < 0.05 || high - low < 0.05) return;
		World3D.block(pose, out, camera, at.add(right.scale((from + to) / 2)).add(0, (low + high) / 2, 0), id, (float) (to - from), (float) (high - low), 0.5F, yaw, 0);
	}

	// ------------------------------------------------------------------ sniper

	private static void lasers(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		LASERS.values().removeIf(l -> now - l.at > 9);
		for (Laser l : LASERS.values()) {
			float age = now - l.at;
			if (l.state < 2 && age > 4) continue;
			boolean shot = l.state == 2;
			float fade = shot ? 1 - age / 9 : 1;
			Vec3 side = l.to.subtract(l.from).cross(camera.subtract(l.to)).normalize();
			double width = shot ? 0.16 * fade : l.state == 1 ? 0.045 : 0.022;
			int color = shot ? 0xFFFFE9B0 : l.state == 1 && (int) now / 2 % 2 == 0 ? 0xFFFFFFFF : 0xFFFF2020;
			line(pose, out, camera, l, side.scale(width), Style.alpha(color, fade));
			line(pose, out, camera, l, side.scale(width * 4), Style.alpha(0xFFFF2020, 0.3F * fade));
			World3D.flare(pose, out, camera, l.to, shot ? 0.9F : l.state == 1 ? 0.34F : 0.2F, Style.alpha(color, fade), 0x00FF2020);
			World3D.flare(pose, out, camera, l.from, shot ? 3 : 1.2F, Style.alpha(0xFFFF4030, fade), 0x00FF2020);
		}
	}

	private static void line(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Laser l, Vec3 side, int color) {
		World3D.glow(pose, out, camera, l.from.add(side), l.from.subtract(side), l.to.subtract(side.scale(0.4)), l.to.add(side.scale(0.4)), color, color);
	}

	// ------------------------------------------------------------------ shark

	private static void shark(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds, float now) {
		if (sharkGoal == null) return;
		shark = shark.lerp(sharkGoal, 1 - Math.exp(-seconds * 10));
		double off = sharkWayGoal - sharkWay;
		sharkWay += Math.atan2(Math.sin(off), Math.cos(off)) * (1 - Math.exp(-seconds * 8));
		double sway = Math.sin(now * 0.35) * 0.12;
		Vec3 ahead = new Vec3(Math.sin(sharkWay + sway), 0, Math.cos(sharkWay + sway)), side = new Vec3(ahead.z, 0, -ahead.x);
		float leap = (now - bite) / 22;
		if (leap >= 0 && leap < 1) {
			body(pose, out, camera, shark, ahead, side, leap);
			return;
		}
		// Back fin with a curved rear edge, and the tip of the tail behind it.
		fin(pose, out, camera, shark.add(ahead.scale(0.5)), ahead, side, 1.25, 1.5);
		fin(pose, out, camera, shark.subtract(ahead.scale(1.7)).add(side.scale(Math.sin(now * 0.35) * 0.25)), ahead, side, 0.6, 0.8);
		for (int i = -1; i <= 1; i += 2) {
			Vec3 a = shark.add(ahead.scale(0.8)).add(0, 0.05, 0), b = shark.subtract(ahead.scale(3.2)).add(side.scale(i * 1.3)).add(0, 0.05, 0);
			World3D.quad(pose, out, camera, a, a.add(side.scale(i * 0.12)), b.add(side.scale(i * 0.4)), b, 0xB03A2A1C, 0x003A2A1C);
		}
	}

	private static void fin(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 ahead, Vec3 side, double high, double wide) {
		int steps = 6;
		for (int i = 0; i < steps; i++) {
			double y0 = high * i / steps, y1 = high * (i + 1) / steps, a = i / (double) steps, b = (i + 1) / (double) steps;
			Vec3 f0 = at.add(ahead.scale(-wide * a * a * 0.95)).add(0, y0, 0), f1 = at.add(ahead.scale(-wide * b * b * 0.95)).add(0, y1, 0);
			Vec3 r0 = at.add(ahead.scale(-wide * (1 - 0.35 * Math.sin(a * Math.PI) * (1 - a)))).add(0, y0, 0), r1 = at.add(ahead.scale(-wide * (1 - 0.35 * Math.sin(b * Math.PI) * (1 - b)))).add(0, y1, 0);
			double t0 = 0.13 * (1 - a), t1 = 0.13 * (1 - b);
			for (int s = -1; s <= 1; s += 2) {
				int color = s > 0 ? 0xFF6D7F8C : 0xFF52626E;
				Vec3 m0 = f0.lerp(r0, 0.45).add(side.scale(s * t0)), m1 = f1.lerp(r1, 0.45).add(side.scale(s * t1));
				World3D.quad(pose, out, camera, f0, m0, m1, f1, color, Style.mix(color, 0xFF8FA2B0, 0.3F));
				World3D.quad(pose, out, camera, m0, r0, r1, m1, Style.mix(color, 0xFF2A343C, 0.25F), color);
			}
		}
	}

	/** Shoots out of the ground, mouth first. */
	private static void body(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 ahead, Vec3 side, float t) {
		double up = Math.sin(t * Math.PI) * 3.4 - 1.6;
		float yaw = (float) Math.toDegrees(Math.atan2(ahead.x, ahead.z));
		float jaw = 24 * (1 - Style.easeInOut(t * 2.4F));
		Vec3 base = at.add(0, up, 0);
		World3D.block(pose, out, camera, base.add(0, -0.7, 0), "gray_concrete", 1.5F, 2.8F, 1.3F, yaw, 0);
		World3D.block(pose, out, camera, base.add(0, -0.7, 0).add(ahead.scale(0.5)), "light_gray_concrete", 1.2F, 2.6F, 0.5F, yaw, 0);
		for (int s = -1; s <= 1; s += 2) {
			Vec3 part = base.add(0, 1.3, 0).add(ahead.scale(s * (0.34 + jaw * 0.012)));
			World3D.block(pose, out, camera, part, s < 0 ? "gray_concrete" : "light_gray_concrete", 1.35F, 1.5F, 0.5F, yaw, s * jaw);
			World3D.block(pose, out, camera, part.subtract(ahead.scale(s * 0.2)), "red_concrete", 1.1F, 1.3F, 0.2F, yaw, s * jaw);
			for (int i = -2; i <= 2; i++) World3D.block(pose, out, camera, part.subtract(ahead.scale(s * 0.3)).add(side.scale(i * 0.24)).add(0, 0.55, 0), "quartz_block", 0.13F, 0.34F, 0.13F, yaw + 45, s * jaw);
			World3D.block(pose, out, camera, base.add(0, 0.95, 0).add(side.scale(s * 0.72)).subtract(ahead.scale(0.3)), "black_concrete", 0.12F, 0.2F, 0.2F, yaw, 0);
			World3D.block(pose, out, camera, base.add(0, -0.5, 0).add(side.scale(s * 1.05)), "gray_concrete", 0.9F, 0.22F, 0.6F, yaw + s * 12, 0);
		}
	}
}
