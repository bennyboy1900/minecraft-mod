package dev.lockout.client.pillars;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.hud.Announcements;
import dev.lockout.client.render.Charges;
import dev.lockout.client.render.World3D;
import dev.lockout.pillars.Arena;
import dev.lockout.pillars.Shift;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Light and lines of Lucky Pillars: rings, warnings on the ground, domes, beams and ropes. */
public final class PillarsView {
	private record Shape(String what, Vec3 at, Vec3 to, float radius, int color, int since, int ticks, int from, int until) {
	}

	private static final List<Shape> SHAPES = new ArrayList<>();
	private static int clock;

	private PillarsView() {
	}

	public static void clear() {
		SHAPES.clear();
		PillarsHud.clear();
	}

	/** Whether this player stands in the arena, where the stage has nothing to say. */
	public static boolean here() {
		var player = Minecraft.getInstance().player;
		return player != null && player.level().dimension() == dev.lockout.Lockout.STAGE && Arena.inside(player.position());
	}

	public static void accept(CompoundTag tag) {
		String what = tag.getStringOr("what", "");
		switch (what) {
			case "shift" -> {
				var level = Minecraft.getInstance().level;
				if (level != null) Shift.run(level, Arrays.stream(tag.getLongArray("blocks").orElse(new long[0])).mapToObj(BlockPos::of).toList(), Direction.from3DDataValue(tag.getIntOr("way", 0)));
			}
			case "ring", "mark", "dome", "beam" -> SHAPES.add(new Shape(what, new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 0), tag.getDoubleOr("z", 0)),
					new Vec3(tag.getDoubleOr("tx", 0), tag.getDoubleOr("ty", 0), tag.getDoubleOr("tz", 0)), (float) tag.getDoubleOr("radius", 1),
					0xFF000000 | tag.getIntOr("color", 0xFFFFFF), clock, Math.max(1, tag.getIntOr("ticks", 20)), 0, 0));
			case "rope" -> SHAPES.add(new Shape(what, Vec3.ZERO, Vec3.ZERO, 0, 0xFF000000 | tag.getIntOr("color", 0xFFFFFF), clock, Math.max(1, tag.getIntOr("ticks", 20)), tag.getIntOr("from", 0), tag.getIntOr("to", 0)));
			case "unmark" -> SHAPES.removeIf(s -> s.what.equals("mark"));
			case "shake" -> Charges.rumble(tag.getFloatOr("strength", 0));
			case "announce" -> announce(tag);
			default -> PillarsHud.accept(tag);
		}
	}

	private static void announce(CompoundTag tag) {
		String key = tag.getStringOr("key", "");
		Object[] args = tag.getListOrEmpty("args").stream().map(t -> t.asString().orElse(""))
				.map(s -> s.startsWith("@") ? Component.translatable(s.substring(1)) : Component.literal(s)).toArray();
		String id = key.substring("lockout.pillars.".length());
		if (id.startsWith("sudden.")) {
			Announcements.banner(Component.translatable("lockout.pillars.sudden"), Component.translatable(key), Style.BAD);
		} else if (id.startsWith("event.") || id.startsWith("quest.")) {
			Announcements.banner(Component.translatable(key), Component.translatable(key + ".desc", args), id.startsWith("event.") ? PillarsHud.EVENT : PillarsHud.QUEST);
		} else {
			Announcements.banner(Component.translatable(key, args), Component.empty(), Style.GOLD);
		}
	}

	public static void tick() {
		clock++;
		SHAPES.removeIf(s -> clock - s.since > s.ticks);
		PillarsHud.tick();
	}

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		if (SHAPES.isEmpty() || !ClientMatch.present) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (Shape s : SHAPES) {
			float age = clock - s.since + partial;
			float t = Math.clamp(age / s.ticks, 0, 1);
			switch (s.what) {
				case "ring" -> ring(pose, out, camera, s, t);
				case "mark" -> mark(pose, out, camera, s, t, age);
				case "dome" -> dome(pose, out, camera, s, t, age);
				case "beam" -> beam(pose, out, camera, s.at, s.to, s.radius * (1 - t * 0.7F), Style.alpha(s.color, 1 - t));
				default -> rope(pose, out, camera, s, t, partial);
			}
		}
	}

	private static void ring(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Shape s, float t) {
		float r = s.radius * Style.easeOut(t);
		float light = 1 - t;
		Vec3 at = s.at.add(0, 0.06, 0);
		World3D.ring(pose, out, camera, at, Math.max(0, r - 0.9 - s.radius * 0.1), r, Style.alpha(s.color, 0), Style.alpha(s.color, 0.9F * light));
		World3D.ring(pose, out, camera, at, r, r + 0.12, Style.alpha(0xFFFFFFFF, light), Style.alpha(s.color, 0));
	}

	/** The inner ring arrives at the outer one when it happens. */
	private static void mark(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Shape s, float t, float age) {
		Vec3 at = s.at.add(0, 0.07, 0);
		float in = Math.min(1, age / 5F);
		float beat = 0.55F + 0.45F * (float) Math.sin(age * (0.25 + t * 0.6));
		World3D.ring(pose, out, camera, at, s.radius - 0.14, s.radius, Style.alpha(s.color, in), Style.alpha(s.color, in));
		World3D.ring(pose, out, camera, at, 0, s.radius, Style.alpha(s.color, 0.08F * in), Style.alpha(s.color, (0.16F + 0.24F * beat * t) * in));
		World3D.ring(pose, out, camera, at, Math.max(0, s.radius * t - 0.1), s.radius * t, Style.alpha(0xFFFFFFFF, 0.8F * in), Style.alpha(s.color, 0.9F * in));
	}

	private static void dome(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Shape s, float t, float age) {
		float light = Math.min(1, age / 6F) * Math.min(1, (1 - t) * 6);
		float r = s.radius * Style.easeOut(Math.min(1, age / 8F));
		pose.pushPose();
		pose.translate(s.at.x - camera.x, s.at.y - camera.y, s.at.z - camera.z);
		out.order(30).submitCustomGeometry(pose, RenderTypes.lightning(), (p, buffer) -> {
			int around = 20, up = 12;
			for (int i = 0; i < around; i++) {
				for (int j = 0; j < up; j++) {
					double wave = Math.sin(age * 0.18 + j * 0.9 + i * Math.PI * 4 / around);
					int color = Style.alpha(s.color, light * (float) (0.07 + 0.09 * Math.max(0, wave)));
					int edge = (i + j) % 2 == 0 ? color : Style.alpha(s.color, light * 0.05F);
					int[][] corners = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
					for (int side = 0; side < 2; side++) {
						for (int k = 0; k < 4; k++) {
							int[] c = corners[side == 0 ? k : 3 - k];
							double a = Math.PI * 2 * c[0] / around, b = Math.PI * c[1] / up;
							buffer.addVertex(p, (float) (Math.sin(a) * Math.sin(b) * r), (float) (Math.cos(b) * r), (float) (Math.cos(a) * Math.sin(b) * r)).setColor(edge);
						}
					}
				}
			}
		});
		pose.popPose();
	}

	private static void beam(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 from, Vec3 to, float wide, int color) {
		Vec3 way = to.subtract(from);
		if (way.lengthSqr() < 0.0001) return;
		Vec3 side = way.cross(camera.subtract(from)).normalize();
		if (side.lengthSqr() < 0.5) return;
		Vec3 outer = side.scale(wide * 3), inner = side.scale(wide);
		int none = Style.alpha(color, 0);
		World3D.glow(pose, out, camera, from.add(outer), to.add(outer), to, from, none, color);
		World3D.glow(pose, out, camera, from.subtract(outer), to.subtract(outer), to, from, none, color);
		int white = Style.alpha(0xFFFFFFFF, (color >>> 24) / 255F);
		World3D.glow(pose, out, camera, from.add(inner), to.add(inner), to.subtract(inner), from.subtract(inner), white, white);
	}

	/** Hangs through a little while the two are close to each other. */
	private static void rope(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Shape s, float t, float partial) {
		var level = Minecraft.getInstance().level;
		Entity a = level == null ? null : level.getEntity(s.from), b = level == null ? null : level.getEntity(s.until);
		if (a == null || b == null) return;
		Vec3 from = a.getPosition(partial).add(0, a.getBbHeight() * 0.6, 0), to = b.getPosition(partial).add(0, b.getBbHeight() * 0.6, 0);
		double sag = Math.max(0, 0.9 - from.distanceTo(to) * 0.08);
		Vec3 before = from;
		int parts = 14;
		for (int i = 1; i <= parts; i++) {
			double u = i / (double) parts;
			Vec3 next = from.lerp(to, u).add(0, -sag * 4 * u * (1 - u), 0);
			Vec3 side = next.subtract(before).cross(camera.subtract(before)).normalize().scale(0.045);
			int color = Style.mix(s.color, i % 2 == 0 ? 0xFFFFFFFF : 0xFF000000, 0.18F);
			World3D.quad(pose, out, camera, before.add(side), next.add(side), next.subtract(side), before.subtract(side), color, color);
			World3D.quad(pose, out, camera, before.subtract(side), next.subtract(side), next.add(side), before.add(side), color, color);
			before = next;
		}
	}
}
