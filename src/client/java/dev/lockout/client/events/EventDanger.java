package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Looks of the deadly ones: boulder, wave, shark, moving walls and the red line of the sniper. */
final class EventDanger {
	private record Wall(Vec3 middle, Vec3 dir, double lane, int kind, float at, int ticks) {
	}

	private record Laser(Vec3 from, Vec3 to, int state, float at) {
	}

	private static final Map<Integer, Laser> LASERS = new HashMap<>();
	private static Vec3 boulder, boulderGoal;
	private static double boulderWay, rolled;
	private static float bite = -100;
	private static Wall wall;

	private EventDanger() {
	}

	static void clear() {
		LASERS.clear();
		boulder = boulderGoal = null;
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
			case "hole_wall" -> {
				Vec3 at = live.spot();
				if (at != null) arena(pose, out, camera, at, now);
				if (wall != null) wall(pose, out, camera, now);
			}
			case "sniper" -> lasers(pose, out, camera, now);
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick() {
		if (EventView.get("boulder") == null) boulder = boulderGoal = null;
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
		int rows = 40, columns = 60, around = World3D.around(boulder.add(0, 1, 0));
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
		// Real stone out of the game, with moss and cracks in patches. Three skins, one pass for each.
		String[] skins = {"cobblestone", "mossy_cobblestone", "stone"};
		for (int skin = 0; skin < skins.length; skin++) {
			int mine = skin;
			out.submitCustomGeometry(pose, RenderTypes.entityCutout(net.minecraft.resources.Identifier.withDefaultNamespace("textures/block/" + skins[skin] + ".png")), (p, buffer) -> {
				for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
					double patch = Math.sin(i * 0.31 + 1) * Math.sin(k * 0.42) + 0.5 * Math.sin(i * 0.73 + k * 0.21);
					if ((patch > 0.62 ? 1 : patch < -0.7 ? 2 : 0) != mine) continue;
					Vec3[] v = {grid[i][k], grid[i][k + 1], grid[i + 1][k + 1], grid[i + 1][k]};
					Vec3 m = v[0].add(v[2]).normalize();
					float light = (float) Math.clamp(0.56 + 0.36 * m.y + 0.14 * m.x, 0.24, 1);
					int color = Style.mix(0xFF1A181C, 0xFFFFFFFF, light);
					// One block of texture is one block of stone, as everywhere else.
					float u0 = (k % 3) / 3F, v0 = (i % 4) / 4F;
					float[][] uv = {{u0, v0}, {u0 + 1 / 3F, v0}, {u0 + 1 / 3F, v0 + 0.25F}, {u0, v0 + 0.25F}};
					// Both sides, whichever of them the game thinks is the front.
					for (int side = 0; side < 2; side++) for (int c = 0; c < 4; c++) {
						int n = side == 0 ? c : 3 - c;
						buffer.addVertex(p, (float) v[n].x, (float) v[n].y, (float) v[n].z).setColor(color).setUv(uv[n][0], uv[n][1])
								.setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(around).setNormal(p, 0, 1, 0);
					}
				}
			});
		}
		pose.popPose();
		World3D.shadow(pose, out, camera, boulder.add(0, 0.04, 0), 3.6, 0.7F);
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
		for (int i = -5; i <= 5; i += 2) World3D.shadow(pose, out, camera, at.add(right.scale(i)).add(0, 0.05, 0), 1.3, 0.4F * in);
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
		// Cushions like those of a gym mat, every other one a bit further out, held by a white frame.
		int wide = (int) Math.max(1, Math.round((to - from) / 1.05)), tall = (int) Math.max(1, Math.round((high - low) / 1.05));
		double w = (to - from) / wide, h = (high - low) / tall;
		String other = switch (id) {
			case "yellow_concrete" -> "orange_concrete";
			case "orange_concrete" -> "red_concrete";
			case "pink_concrete" -> "magenta_concrete";
			default -> "light_gray_concrete";
		};
		World3D.block(pose, out, camera, at.add(right.scale((from + to) / 2)).add(0, (low + high) / 2, 0), "white_concrete", (float) (to - from), (float) (high - low), 0.4F, yaw, 0);
		for (int i = 0; i < wide; i++) for (int k = 0; k < tall; k++) {
			boolean odd = (i + k) % 2 == 1;
			World3D.block(pose, out, camera, at.add(right.scale(from + (i + 0.5) * w)).add(0, low + (k + 0.5) * h, 0), odd ? other : id, (float) (w - 0.1), (float) (h - 0.1), odd ? 0.5F : 0.6F, yaw, 0);
		}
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


}
