package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Panel;
import dev.lockout.game.Powers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What the bigger abilities and the auction gadgets look like. The server only says that something began. */
public final class PowerView {
	private static final List<Scene> SCENES = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();

	/** One thing that is going on. Its age counts in ticks. */
	private abstract static class Scene {
		int age;
		int life;
		int player = -1;

		boolean tick(ClientLevel level) {
			return ++age > life;
		}

		abstract void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial);
	}

	private PowerView() {
	}

	static void clear() {
		SCENES.clear();
	}

	private static Vec3 vec(CompoundTag tag, String name) {
		return new Vec3(tag.getDoubleOr(name + "x", 0), tag.getDoubleOr(name + "y", 0), tag.getDoubleOr(name + "z", 0));
	}

	public static void accept(CompoundTag tag) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !level.dimension().identifier().toString().equals(tag.getStringOr("dimension", ""))) return;
		int player = tag.getIntOr("player", -1);
		Scene scene = switch (tag.getStringOr("what", "")) {
			case "boomerang" -> new Boomerang(vec(tag, "from"), vec(tag, "way"), tag.getDoubleOr("reach", 14), Panel.stack(tag.getStringOr("item", "iron_pickaxe")));
			case "boomerang_turn" -> {
				for (Scene s : SCENES) if (s instanceof Boomerang b && b.player == player && !b.back) b.turn();
				yield null;
			}
			case "rewind" -> new Rewind(tag.getListOrEmpty("path").stream().mapToDouble(t -> t.asDouble().orElse(0.0)).toArray(), tag.getIntOr("ticks", 16));
			case "carpet" -> new Carpet(tag.getIntOr("ticks", 200));
			case "pocket" -> new Pocket(vec(tag, "at"), tag.getFloatOr("size", 1));
			case "decoy_pop" -> new Pop(vec(tag, "at"));
			case "lift" -> new Lift(vec(tag, "at"), Block.stateById(tag.getIntOr("block", 0)), tag.getIntOr("ticks", 400));
			case "drop" -> {
				SCENES.removeIf(s -> s instanceof Lift && s.player == player);
				yield tag.contains("entity") ? new Trail(tag.getIntOr("entity", -1)) : null;
			}
			case "arc" -> new Arc(tag.getListOrEmpty("points").stream().mapToDouble(t -> t.asDouble().orElse(0.0)).toArray());
			case "storm" -> new Storm(vec(tag, "at"), tag.getIntOr("ticks", 18));
			case "bubble" -> new Bubble(vec(tag, "from"), tag.getIntOr("entity", -1), tag.getIntOr("ticks", 80));
			case "time_bubble" -> new Dome(vec(tag, "at"), tag.getDoubleOr("radius", 7), tag.getIntOr("ticks", 120));
			case "grow" -> new Growth(vec(tag, "at"), tag.getDoubleOr("radius", 6));
			case "gust" -> new Gust(vec(tag, "from"), vec(tag, "way"));
			case "dice" -> new Dice(vec(tag, "from"), vec(tag, "to"), tag.getIntOr("number", 1), tag.getIntOr("ticks", 52));
			case "house" -> new House(tag.getLongArray("at").orElse(new long[0]), tag.getIntArray("blocks").orElse(new int[0]), tag.getIntOr("speed", 5), tag.getIntOr("lead", 9));
			default -> null;
		};
		if (scene == null) return;
		scene.player = player;
		if (scene instanceof Carpet || scene instanceof Lift) SCENES.removeIf(s -> s.getClass() == scene.getClass() && s.player == player);
		SCENES.add(scene);
	}

	static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			clear();
			return;
		}
		SCENES.removeIf(s -> s.tick(client.level));
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		if (SCENES.isEmpty()) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (Scene scene : SCENES) scene.render(pose, out, camera, scene.age + partial, partial);
	}

	// ------------------------------------------------------------------ helpers

	private static Entity entity(int id) {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? null : level.getEntity(id);
	}

	private static boolean firstPerson(int player) {
		Minecraft client = Minecraft.getInstance();
		return client.player != null && client.player.getId() == player && client.options.getCameraType().isFirstPerson();
	}

	private static Vec3 spread(double size) {
		return new Vec3(RANDOM.nextGaussian() * size, RANDOM.nextGaussian() * size, RANDOM.nextGaussian() * size);
	}

	/** A band of light that always shows its broad side. */
	private static void beam(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, double wideA, double wideB, int colorA, int colorB) {
		Vec3 side = b.subtract(a).cross(camera.subtract(a));
		if (side.lengthSqr() < 1e-9) return;
		side = side.normalize();
		World3D.glow(pose, out, camera, a.add(side.scale(wideA)), a.subtract(side.scale(wideA)), b.subtract(side.scale(wideB)), b.add(side.scale(wideB)), colorA, colorB);
	}

	/** Ring of light around any direction. */
	private static void hoop(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 way, double radius, double width, int color) {
		Vec3 u = way.cross(Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 v = u.cross(way).normalize();
		int parts = 28;
		for (int i = 0; i < parts; i++) {
			double a = i * Math.PI * 2 / parts, b = (i + 1) * Math.PI * 2 / parts;
			Vec3 da = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))), db = u.scale(Math.cos(b)).add(v.scale(Math.sin(b)));
			World3D.glow(pose, out, camera, at.add(da.scale(radius)), at.add(db.scale(radius)), at.add(db.scale(Math.max(0, radius - width))), at.add(da.scale(Math.max(0, radius - width))), color, Style.alpha(color, 0));
		}
	}

	private static void cube(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, ItemStack block, float size, float yaw, float pitch, int light) {
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(yaw));
		pose.rotate(Axis.XP.rotationDegrees(pitch));
		World3D.part(pose, out, block, 0, 0, 0, size, size, size, light);
		pose.popPose();
	}

	private static int light(Vec3 at) {
		return LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(at));
	}

	// ------------------------------------------------------------------ boomerang

	private static final class Boomerang extends Scene {
		final Vec3 from;
		final Vec3 way;
		final double reach;
		final ItemStack tool;
		final List<Vec3> trail = new ArrayList<>();
		Vec3 at;
		Vec3 before;
		boolean back;
		int turned;

		Boomerang(Vec3 from, Vec3 way, double reach, ItemStack tool) {
			this.from = from;
			this.way = way;
			this.reach = reach;
			this.tool = tool;
			at = from;
			before = from;
			life = 60;
		}

		void turn() {
			back = true;
			turned = age;
		}

		@Override
		boolean tick(ClientLevel level) {
			age++;
			before = at;
			Entity owner = entity(player);
			if (owner == null || age > life) return true;
			if (!back) {
				at = from.add(way.scale(reach * Powers.out(age)));
			} else {
				double t = (age - turned) / 14.0;
				Vec3 home = owner.position().add(0, 1, 0);
				at = at.lerp(home, Math.min(1, t * t + 0.08));
				if (t >= 1 || at.distanceTo(home) < 0.8) return true;
			}
			trail.addFirst(at);
			if (trail.size() > 7) trail.removeLast();
			return false;
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			Vec3 now = before.lerp(at, partial);
			// Right in front of the eyes it would only be in the way.
			if (firstPerson(player) && now.distanceTo(camera) < 1.8) return;
			pose.pushPose();
			pose.translate(now.x - camera.x, now.y - camera.y, now.z - camera.z);
			pose.rotate(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
			pose.rotate(Axis.ZP.rotationDegrees(78));
			pose.rotate(Axis.YP.rotationDegrees(90));
			pose.rotate(Axis.ZP.rotationDegrees(time * -52));
			World3D.item(pose, out, Vec3.ZERO, Vec3.ZERO, tool, 2, 0);
			pose.popPose();
			Vec3 last = now;
			for (int i = 0; i < trail.size(); i++) {
				Vec3 next = trail.get(i);
				float a = 0.55F * (1 - i / 7F);
				beam(pose, out, camera, last, next, 0.34 * (1 - i / 7.0), 0.34 * (1 - (i + 1) / 7.0), Style.alpha(0xFF8FE3FF, a), Style.alpha(0xFF3C6BFF, a * 0.8F));
				last = next;
			}
			hoop(pose, out, camera, now, new Vec3(0, 1, 0), 0.75, 0.3, Style.alpha(0xFFBFF0FF, 0.4F));
		}
	}

	// ------------------------------------------------------------------ rewind

	/** The way back as a row of shimmering figures that go out one after the other. */
	private static final class Rewind extends Scene {
		final double[] path;
		final int ticks;

		Rewind(double[] path, int ticks) {
			this.path = path;
			this.ticks = ticks;
			life = ticks + 14;
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			int count = path.length / 4;
			double t = Math.min(1, time / ticks);
			double reached = t * t * (3 - 2 * t) * count;
			float fade = Math.clamp((life - time) / 14F, 0, 1);
			Vec3 last = null;
			for (int i = 0; i < count; i++) {
				Vec3 at = new Vec3(path[i * 4], path[i * 4 + 1], path[i * 4 + 2]);
				float a = (i < reached ? 0.25F : 0.75F) * fade;
				int color = Style.alpha(Style.mix(0xFF4DE1D2, 0xFFB45CFF, i / (float) count), a);
				if (last != null && last.distanceTo(at) < 12) beam(pose, out, camera, last.add(0, 0.9, 0), at.add(0, 0.9, 0), 0.07, 0.07, color, color);
				last = at;
				if (i % 3 != 0 && i != count - 1 || at.distanceTo(camera) < 1.7) continue;
				figure(pose, out, camera, at, (float) path[i * 4 + 3], color);
			}
			if (last == null) return;
			// A clock face that turns backwards marks the place where it ends.
			Vec3 floor = last.add(0, 0.05, 0);
			World3D.ring(pose, out, camera, floor, 0.95, 1.1, Style.alpha(0xFF4DE1D2, 0.9F * fade), Style.alpha(0xFF4DE1D2, 0));
			for (int i = 0; i < 12; i++) {
				double angle = i * Math.PI / 6;
				Vec3 d = new Vec3(Math.sin(angle), 0, Math.cos(angle));
				World3D.strip(pose, out, camera, floor.add(d.scale(0.8)), floor.add(d.scale(0.95)), 0.05F, Style.alpha(0xFFBFFFF6, fade), Style.alpha(0xFFBFFFF6, fade));
			}
			for (int hand = 0; hand < 2; hand++) {
				double angle = time * (hand == 0 ? 0.9 : 0.16);
				World3D.strip(pose, out, camera, floor, floor.add(Math.sin(angle) * (hand == 0 ? 0.75 : 0.5), 0, Math.cos(angle) * (hand == 0 ? 0.75 : 0.5)), 0.06F, Style.alpha(0xFFFFFFFF, fade), Style.alpha(0xFF4DE1D2, fade));
			}
		}

		/** A body made of light: head, trunk, arms and legs as upright panels. */
		private static void figure(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float yaw, int color) {
			double r = Math.toRadians(yaw);
			Vec3 side = new Vec3(Math.cos(r), 0, Math.sin(r));
			double[][] parts = {{-0.25, 0.25, 1.4, 1.88}, {-0.25, 0.25, 0.72, 1.38}, {-0.5, -0.27, 0.72, 1.38}, {0.27, 0.5, 0.72, 1.38}, {-0.24, -0.02, 0, 0.7}, {0.02, 0.24, 0, 0.7}};
			for (double[] p : parts) {
				Vec3 a = at.add(side.scale(p[0])), b = at.add(side.scale(p[1]));
				World3D.glow(pose, out, camera, a.add(0, p[2], 0), b.add(0, p[2], 0), b.add(0, p[3], 0), a.add(0, p[3], 0), Style.alpha(color, 0.35F * (color >>> 24) / 255F), color);
			}
		}
	}

	// ------------------------------------------------------------------ magic carpet

	private static final class Carpet extends Scene {
		private static final int ROWS = 12;
		final int ticks;
		float yaw;
		float yawBefore;
		boolean placed;

		Carpet(int ticks) {
			this.ticks = ticks;
			life = ticks;
		}

		@Override
		boolean tick(ClientLevel level) {
			Entity rider = entity(player);
			if (super.tick(level) || rider == null || !rider.isAlive()) return true;
			yawBefore = yaw;
			if (!placed) yaw = yawBefore = rider.getYRot();
			placed = true;
			yaw += Mth.wrapDegrees(rider.getYRot() - yaw) * 0.35F;
			if (age % 2 == 0) {
				Vec3 back = Vec3.directionFromRotation(0, yaw).scale(-1.2);
				Vec3 at = rider.position().add(back).add(spread(0.35));
				level.addParticle(age % 6 == 0 ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON, at.x, rider.getY() - 0.1, at.z, 0, -0.02, 0);
			}
			return false;
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			Entity rider = entity(player);
			if (rider == null) return;
			float grow = Style.easeBack(Math.min(1, time / 9F));
			float left = ticks - time;
			// In the last seconds it flickers and shrinks.
			if (left < 60 && left % 10 < 2.5F) return;
			if (left < 8) grow *= Math.max(0.05F, left / 8F);
			Vec3 at = rider.getPosition(partial);
			int light = light(at.add(0, 0.5, 0));
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y - 0.12, at.z - camera.z);
			pose.rotate(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, yawBefore, yaw)));
			float length = 2.7F * grow, width = 1.7F * grow;
			float row = length / ROWS;
			for (int i = 0; i < ROWS; i++) {
				float z = (i + 0.5F) * row - length / 2;
				float loose = 0.03F + 0.09F * Math.abs(i - ROWS / 2F) / ROWS;
				float y = Mth.sin(time * 0.35F - i * 0.75F) * loose * 1.6F;
				boolean edge = i == 0 || i == ROWS - 1;
				World3D.part(pose, out, Panel.stack(edge ? "yellow_wool" : "red_wool"), 0, y, z, width, 0.06F, row * 1.04F, light);
				for (int s = -1; s <= 1; s += 2) {
					World3D.part(pose, out, Panel.stack("yellow_wool"), s * width * 0.46F, y + 0.012F, z, width * 0.05F, 0.06F, row * 1.04F, light);
					if (!edge && i % 2 == 0) World3D.part(pose, out, Panel.stack("purple_wool"), s * width * 0.25F, y + 0.014F, z, width * 0.13F, 0.06F, row * 0.8F, light);
				}
				if (i > 2 && i < ROWS - 3) World3D.part(pose, out, Panel.stack(i % 2 == 0 ? "orange_wool" : "yellow_wool"), 0, y + 0.014F, z, width * (0.3F - 0.055F * Math.abs(i - (ROWS - 1) / 2F)), 0.06F, row * 0.9F, light);
			}
			// Tassels
			for (int end = -1; end <= 1; end += 2) {
				int i = end < 0 ? 0 : ROWS - 1;
				float y = Mth.sin(time * 0.35F - i * 0.75F) * 0.12F;
				for (int k = 0; k < 7; k++) {
					World3D.part(pose, out, Panel.stack("yellow_wool"), (k - 3) * width * 0.15F, y - 0.03F, end * (length / 2 + 0.08F), 0.04F, 0.04F, 0.16F, light);
				}
			}
			pose.popPose();
			World3D.flare(pose, out, camera, at.add(0, -0.25, 0), 1.1F * grow, Style.alpha(0xFFFFC83D, firstPerson(player) ? 0.1F : 0.22F), 0x00FFC83D);
		}
	}

	// ------------------------------------------------------------------ mob in the pocket

	private static final class Pocket extends Scene {
		final Vec3 at;
		final float size;

		Pocket(Vec3 at, float size) {
			this.at = at;
			this.size = size;
			life = 12;
		}

		@Override
		boolean tick(ClientLevel level) {
			Entity owner = entity(player);
			if (owner != null) {
				Vec3 goal = owner.position().add(0, 1, 0);
				for (int i = 0; i < 5; i++) {
					Vec3 p = at.lerp(goal, Math.min(1, age / 10.0)).add(spread(0.25 * size * (1 - age / 13.0)));
					level.addParticle(i % 2 == 0 ? ParticleTypes.WITCH : ParticleTypes.POOF, p.x, p.y, p.z, 0, 0, 0);
				}
			}
			return super.tick(level);
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			Entity owner = entity(player);
			if (owner == null) return;
			float t = Math.min(1, time / 11F);
			Vec3 goal = owner.getPosition(partial).add(0, 1, 0);
			Vec3 now = at.lerp(goal, t * t);
			float s = (1 - t) * size;
			for (int i = 0; i < 3; i++) hoop(pose, out, camera, now, new Vec3(Math.sin(time + i * 2), 1, Math.cos(time * 0.8 + i * 2)).normalize(), s * (0.9 - i * 0.2) + 0.1, 0.18, Style.alpha(0xFFB45CFF, 0.8F * (1 - t * 0.5F)));
			World3D.flare(pose, out, camera, now, s + 0.2F, Style.alpha(0xFFE5C8FF, 0.6F), 0x00B45CFF);
		}
	}

	private static final class Pop extends Scene {
		final Vec3 at;

		Pop(Vec3 at) {
			this.at = at;
			life = 14;
			for (int i = 0; i < 40; i++) {
				Vec3 v = spread(0.18);
				Minecraft.getInstance().level.addParticle(i % 2 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.POOF, at.x, at.y, at.z, v.x, v.y + 0.1, v.z);
			}
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			float t = time / 14F;
			World3D.ring(pose, out, camera, at.add(0, -0.7, 0), 4.5 * Style.easeOut(t) * 0.7, 4.5 * Style.easeOut(t), 0x00FFFFFF, Style.alpha(0xFFFFF3DC, 0.8F * (1 - t)));
			World3D.flare(pose, out, camera, at, 1 + 2 * t, Style.alpha(0xFFFFFFFF, 0.9F * (1 - t)), 0x00FFC83D);
		}
	}

	// ------------------------------------------------------------------ telekinesis

	private static final class Lift extends Scene {
		final Vec3 from;
		final ItemStack block;
		Vec3 now;
		Vec3 before;

		Lift(Vec3 from, BlockState state, int ticks) {
			this.from = from;
			block = new ItemStack(state.getBlock());
			now = from;
			before = from;
			life = ticks + 20;
		}

		@Override
		boolean tick(ClientLevel level) {
			Entity holder = entity(player);
			if (holder == null || super.tick(level)) return true;
			before = now;
			boolean own = firstPerson(player);
			Vec3 look = holder.getLookAngle();
			Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
			// To the side of the crosshair, so that the holder still sees where it will go.
			Vec3 goal = holder.getEyePosition().add(look.scale(2.4)).add(side.scale(own ? 1.15 : 0.2)).add(0, own ? 0.05 : 0.1, 0);
			now = now.lerp(goal, now.distanceTo(goal) > 14 ? 1 : 0.38);
			if (age % 2 == 0) {
				Vec3 p = now.add(spread(0.5));
				Vec3 v = now.subtract(p).scale(0.08);
				level.addParticle(ParticleTypes.WITCH, p.x, p.y, p.z, v.x, v.y, v.z);
			}
			return false;
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			Vec3 at = before.lerp(now, partial).add(0, Mth.sin(time * 0.18F) * 0.06, 0);
			cube(pose, out, camera, at, block, 0.7F, time * 3.1F, 14 * Mth.sin(time * 0.1F), light(at));
			for (int i = 0; i < 2; i++) {
				Vec3 way = new Vec3(Math.sin(time * 0.11 + i * 1.6), i == 0 ? 1 : 0.5, Math.cos(time * 0.13 + i * 1.6)).normalize();
				hoop(pose, out, camera, at, way, 0.72 + 0.04 * Mth.sin(time * 0.4F + i), 0.1, Style.alpha(i == 0 ? 0xFFB45CFF : 0xFF7FA8FF, 0.75F));
			}
			World3D.flare(pose, out, camera, at, 0.95F, Style.alpha(0xFFB45CFF, 0.28F), 0x00B45CFF);
			Entity holder = entity(player);
			if (holder == null || firstPerson(player)) return;
			Vec3 hand = holder.getPosition(partial).add(0, 1.2, 0);
			beam(pose, out, camera, hand, at, 0.03, 0.09, Style.alpha(0xFFB45CFF, 0.2F), Style.alpha(0xFFB45CFF, 0.7F));
		}
	}

	/** Streak behind a block that was hurled. */
	private static final class Trail extends Scene {
		final int id;
		final List<Vec3> points = new ArrayList<>();

		Trail(int id) {
			this.id = id;
			life = 80;
		}

		@Override
		boolean tick(ClientLevel level) {
			Entity block = entity(id);
			if (block != null) points.addFirst(block.position().add(0, 0.5, 0));
			else if (age > 3 && !points.isEmpty()) points.removeLast();
			if (points.size() > 8) points.removeLast();
			return super.tick(level) || age > 5 && points.isEmpty();
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			for (int i = 0; i + 1 < points.size(); i++) {
				float a = 0.6F * (1 - i / 8F);
				beam(pose, out, camera, points.get(i), points.get(i + 1), 0.42 * (1 - i / 8.0), 0.42 * (1 - (i + 1) / 8.0), Style.alpha(0xFFB45CFF, a), Style.alpha(0xFF7FA8FF, a * 0.7F));
			}
		}
	}

	// ------------------------------------------------------------------ lightning

	private static void bolt(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, long seed, double wide, float strength) {
		RandomSource random = RandomSource.create(seed);
		double length = a.distanceTo(b);
		int parts = Math.max(3, (int) (length * 1.6));
		Vec3 last = a;
		for (int i = 1; i <= parts; i++) {
			Vec3 next = a.lerp(b, i / (double) parts);
			if (i < parts) next = next.add((random.nextDouble() - 0.5) * 0.7, (random.nextDouble() - 0.5) * 0.7, (random.nextDouble() - 0.5) * 0.7);
			beam(pose, out, camera, last, next, wide * 3.2, wide * 3.2, Style.alpha(0xFF5B8CFF, 0.3F * strength), Style.alpha(0xFF5B8CFF, 0.3F * strength));
			beam(pose, out, camera, last, next, wide, wide, Style.alpha(0xFFF4FBFF, strength), Style.alpha(0xFFF4FBFF, strength));
			if (random.nextInt(4) == 0) {
				Vec3 twig = next.add((random.nextDouble() - 0.5) * 1.4, (random.nextDouble() - 0.5) * 1.4, (random.nextDouble() - 0.5) * 1.4);
				beam(pose, out, camera, next, twig, wide * 0.8, 0, Style.alpha(0xFFBFD8FF, strength), 0x00BFD8FF);
			}
			last = next;
		}
	}

	private static final class Arc extends Scene {
		final List<Vec3> points = new ArrayList<>();
		final long seed = RANDOM.nextLong();

		Arc(double[] list) {
			for (int i = 0; i + 2 < list.length; i += 3) points.add(new Vec3(list[i], list[i + 1], list[i + 2]));
			life = 9 + points.size();
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			for (int i = 0; i + 1 < points.size(); i++) {
				float since = time - i * 0.9F;
				if (since < 0) continue;
				float strength = Math.clamp(1 - since / 8F, 0, 1);
				bolt(pose, out, camera, points.get(i), points.get(i + 1), seed + i * 77L + (long) (time / 1.5F) * 131, 0.035, strength);
				World3D.flare(pose, out, camera, points.get(i + 1), 0.9F, Style.alpha(0xFFBFD8FF, 0.7F * strength), 0x005B8CFF);
			}
		}
	}

	private static final class Storm extends Scene {
		final Vec3 at;
		final int ticks;

		Storm(Vec3 at, int ticks) {
			this.at = at;
			this.ticks = ticks;
			life = ticks + 14;
		}

		@Override
		boolean tick(ClientLevel level) {
			if (age < ticks) for (int i = 0; i < 4; i++) {
				double angle = RANDOM.nextDouble() * Math.PI * 2;
				level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x + Math.cos(angle) * 2.6, at.y + 0.2, at.z + Math.sin(angle) * 2.6, -Math.cos(angle) * 0.4, 0.35, -Math.sin(angle) * 0.4);
			}
			return super.tick(level);
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			Vec3 floor = at.add(0, 0.08, 0);
			if (time < ticks) {
				float t = time / ticks;
				double radius = 3.2 - 2.4 * Style.easeOut(t);
				World3D.ring(pose, out, camera, floor, radius - 0.25, radius, 0x007FD0FF, Style.alpha(0xFFBFE8FF, 0.5F + 0.5F * t));
				World3D.ring(pose, out, camera, floor, 3, 3.12, Style.alpha(0xFFFFE14D, 0.8F), Style.alpha(0xFFFFE14D, 0.8F));
				// Four marks that turn around the target.
				for (int i = 0; i < 4; i++) {
					double angle = i * Math.PI / 2 + time * 0.12;
					Vec3 d = new Vec3(Math.sin(angle), 0, Math.cos(angle));
					World3D.strip(pose, out, camera, floor.add(d.scale(2.3)), floor.add(d.scale(3.4)), 0.12F, 0xFFFFE14D, 0xFFFFF6B0);
				}
				beam(pose, out, camera, floor, floor.add(0, 40, 0), 0.05 + 0.3 * t, 0.05 + 0.5 * t, Style.alpha(0xFF9FC8FF, 0.15F + 0.4F * t), 0x009FC8FF);
				return;
			}
			float t = (time - ticks) / 14F;
			boolean calm = ClientOptions.get().reducedMotion;
			for (int i = 0; i < 3 && t < 0.6F; i++) bolt(pose, out, camera, at.add(spreadBy(i), 34, spreadBy(i + 5)), at, 991L * i + (long) (time / 2), 0.12, 1 - t / 0.6F);
			World3D.flare(pose, out, camera, at.add(0, 0.6, 0), 2 + 5 * t, Style.alpha(0xFFFFFFFF, (calm ? 0.3F : 0.95F) * (1 - t)), 0x005B8CFF);
			World3D.ring(pose, out, camera, floor, 7 * Style.easeOut(t) * 0.8, 7 * Style.easeOut(t), 0x005B8CFF, Style.alpha(0xFFBFE8FF, 1 - t));
		}

		private static double spreadBy(int i) {
			return Math.sin(i * 12.9898) * 7;
		}
	}

	// ------------------------------------------------------------------ bubble

	private static final class Bubble extends Scene {
		private static final int FLIGHT = 6;
		final Vec3 from;
		final int inside;

		Bubble(Vec3 from, int inside, int ticks) {
			this.from = from;
			this.inside = inside;
			life = ticks;
		}

		@Override
		boolean tick(ClientLevel level) {
			return super.tick(level) || entity(inside) == null;
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			Entity mob = entity(inside);
			if (mob == null) return;
			Vec3 center = mob.getPosition(partial).add(0, mob.getBbHeight() / 2, 0);
			float full = 0.35F + 0.62F * (float) Math.hypot(mob.getBbWidth(), mob.getBbHeight());
			float in = Math.min(1, time / FLIGHT);
			Vec3 at = from.lerp(center, in);
			float radius = in < 1 ? 0.15F + 0.35F * in : full * Style.easeBack(Math.min(1, (time - FLIGHT) / 6F));
			// Just before it bursts it trembles.
			float left = life - time;
			if (left < 16) radius *= 1 + 0.05F * Mth.sin(time * 3) * (1 - left / 16);
			sphere(pose, out, camera, at, radius, time);
		}

		/** Rainbow rims seen from every side, a soft skin and a highlight. */
		private static void sphere(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float radius, float time) {
			Vec3 view = camera.subtract(at);
			if (view.length() < radius + 0.1) view = Minecraft.getInstance().player.getLookAngle();
			view = view.normalize();
			boolean within = camera.distanceTo(at) < radius + 0.4;
			if (!within) World3D.flare(pose, out, camera, at, radius, 0x08BFEFFF, 0x55BFEFFF);
			hoop(pose, out, camera, at, view, radius, radius * 0.22, 0xCCD8F6FF);
			hoop(pose, out, camera, at, view, radius * 0.95, radius * 0.14, Style.alpha(Style.mix(0xFFFF8AE0, 0xFF8AFFD8, 0.5F + 0.5F * Mth.sin(time * 0.12F)), 0.5F));
			for (int i = 0; i < 3; i++) {
				Vec3 way = new Vec3(Math.sin(time * 0.05 + i * 2.1), 0.7 * Math.cos(time * 0.04 + i), Math.cos(time * 0.05 + i * 2.1)).normalize();
				hoop(pose, out, camera, at, way, radius * 0.98, radius * 0.07, Style.alpha(i == 0 ? 0xFFFFB0EA : i == 1 ? 0xFFB0FFE4 : 0xFFB8C8FF, 0.35F));
			}
			if (within) return;
			Vec3 side = view.cross(new Vec3(0, 1, 0)).normalize();
			Vec3 shine = at.add(view.scale(radius * 0.75)).add(side.scale(-radius * 0.4)).add(0, radius * 0.45, 0);
			World3D.flare(pose, out, camera, shine, radius * 0.2F, 0xE0FFFFFF, 0x00FFFFFF);
		}
	}

	// ------------------------------------------------------------------ time bubble

	/** A golden dome with the hands of a clock on the ground, which stand still until the end. */
	private static final class Dome extends Scene {
		final Vec3 at;
		final double radius;

		Dome(Vec3 at, double radius, int ticks) {
			this.at = at;
			this.radius = radius;
			life = ticks;
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			float open = Style.easeOut(Math.min(1, time / 9)), close = Math.min(1, (life - time) / 7);
			double r = radius * open * (0.3 + 0.7 * Math.max(0, close));
			float a = Math.max(0, close);
			boolean within = camera.distanceTo(at) < r;
			Vec3 floor = at.add(0, -0.9, 0);
			int slices = 20, rows = 7;
			for (int i = 0; i < rows; i++) for (int k = 0; k < slices; k++) {
				double u1 = Math.PI * 0.62 * i / rows, u2 = Math.PI * 0.62 * (i + 1) / rows, f1 = Math.PI * 2 * k / slices, f2 = Math.PI * 2 * (k + 1) / slices;
				float glow = (i % 2 == 0 ? 0.08F : 0.13F) + (k % 5 == 0 ? 0.08F : 0);
				int color = Style.alpha(i % 2 == 0 ? 0xFFFFE14D : 0xFFFFF3B8, glow * a * (within ? 0.55F : 1));
				World3D.quad(pose, out, camera, point(u1, f1, r), point(u2, f1, r), point(u2, f2, r), point(u1, f2, r), color, color);
			}
			World3D.ring(pose, out, camera, floor, r - 0.25, r, Style.alpha(0xFFFFC83D, 0.75F * a), Style.alpha(0xFFFFF3B8, 0.9F * a));
			for (int i = 0; i < 12; i++) {
				double angle = i * Math.PI / 6;
				Vec3 way = new Vec3(Math.sin(angle), 0, Math.cos(angle));
				World3D.strip(pose, out, camera, floor.add(way.scale(r * (i % 3 == 0 ? 0.78 : 0.86))), floor.add(way.scale(r * 0.94)), i % 3 == 0 ? 0.2F : 0.1F, Style.alpha(0xFFFFE14D, 0.9F * a), Style.alpha(0xFFFFF3B8, 0.9F * a));
			}
			// The hands spin up, stop and run on in the last second.
			float run = Math.min(time, 12) * 0.9F - (float) Math.pow(Math.min(time, 12), 2) * 0.0375F + Math.max(0, time - life + 20) * 0.6F;
			for (int i = 0; i < 2; i++) {
				double angle = run * (i == 0 ? 1 : 0.083) + i;
				Vec3 way = new Vec3(Math.sin(angle), 0, Math.cos(angle));
				World3D.strip(pose, out, camera, floor.add(0, 0.02, 0), floor.add(way.scale(r * (i == 0 ? 0.72 : 0.45))).add(0, 0.02, 0), i == 0 ? 0.12F : 0.22F, Style.alpha(0xFFFFF3B8, 0.9F * a), Style.alpha(0xFFFFC83D, 0.9F * a));
			}
		}

		private Vec3 point(double up, double around, double r) {
			return at.add(Math.sin(up) * Math.cos(around) * r, Math.cos(up) * r, Math.sin(up) * Math.sin(around) * r);
		}
	}

	// ------------------------------------------------------------------ green thumb

	/** A green wave rolls over the ground and leaves petals behind. */
	private static final class Growth extends Scene {
		final Vec3 at;
		final double radius;

		Growth(Vec3 at, double radius) {
			this.at = at;
			this.radius = radius;
			life = 26;
		}

		@Override
		boolean tick(ClientLevel level) {
			double r = radius * Style.easeOut(Math.min(1, age / 18F));
			for (int i = 0; i < 10 && age < 18; i++) {
				double angle = RANDOM.nextDouble() * Math.PI * 2;
				level.addParticle(i % 3 == 0 ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.COMPOSTER, at.x + Math.sin(angle) * r, at.y + 0.3 + RANDOM.nextDouble() * 0.8, at.z + Math.cos(angle) * r, 0, 0.05, 0);
			}
			return super.tick(level);
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			float t = Math.min(1, time / 18);
			double r = radius * Style.easeOut(t);
			float a = 1 - Math.max(0, (time - 10) / 16);
			World3D.ring(pose, out, camera, at.add(0, 0.12, 0), r * 0.55, r, Style.alpha(0xFF6BD65F, 0), Style.alpha(0xFF9BEF4C, 0.75F * a));
			for (int i = 0; i < 14; i++) {
				double angle = i * Math.PI / 7;
				Vec3 foot = at.add(Math.sin(angle) * r, 0.05, Math.cos(angle) * r);
				beam(pose, out, camera, foot, foot.add(0, 1.1 * a, 0), 0.12, 0.02, Style.alpha(0xFF6BD65F, 0.8F * a), Style.alpha(0xFFD9FFB0, 0));
			}
		}
	}

	// ------------------------------------------------------------------ wind cannon

	private static final class Gust extends Scene {
		final Vec3 from;
		final Vec3 way;

		Gust(Vec3 from, Vec3 way) {
			this.from = from;
			this.way = way;
			life = 13;
			ClientLevel level = Minecraft.getInstance().level;
			for (int i = 0; i < 34; i++) {
				Vec3 v = way.scale(0.5 + RANDOM.nextFloat() * 0.9).add(spread(0.17));
				level.addParticle(i % 3 == 0 ? ParticleTypes.SMALL_GUST : ParticleTypes.CLOUD, from.x + way.x * 0.6, from.y + way.y * 0.6, from.z + way.z * 0.6, v.x, v.y, v.z);
			}
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			for (int i = 0; i < 4; i++) {
				float t = (time - i * 1.3F) / 9F;
				if (t <= 0 || t >= 1) continue;
				float far = 9 * Style.easeOut(t);
				hoop(pose, out, camera, from.add(way.scale(far)), way, 0.25 + far * 0.42, 0.25 + far * 0.1, Style.alpha(0xFFE8F6FF, 0.65F * (1 - t)));
			}
		}
	}

	// ------------------------------------------------------------------ dice

	/** Flies in an arc, bounces twice and comes to rest with the number on top. */
	private static final class Dice extends Scene {
		/** Where the pips of each face sit, from -1 to 1. */
		private static final float[][][] PIPS = {{{0, 0}}, {{-1, -1}, {1, 1}}, {{-1, -1}, {0, 0}, {1, 1}}, {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}},
				{{-1, -1}, {-1, 1}, {0, 0}, {1, -1}, {1, 1}}, {{-1, -1}, {-1, 0}, {-1, 1}, {1, -1}, {1, 0}, {1, 1}}};
		private static final float SIZE = 0.8F;
		private static final float REST = 30;
		final Vec3 from;
		final Vec3 to;
		final int number;

		Dice(Vec3 from, Vec3 to, int number, int ticks) {
			this.from = from;
			this.to = to.add(0, SIZE / 2 + 0.01, 0);
			this.number = number;
			life = ticks + 30;
		}

		private static double hop(float t) {
			// Three arcs, each lower than the one before.
			if (t < 0.42F) return 0;
			if (t < 0.74F) return 1.1 * Math.sin((t - 0.42F) / 0.32F * Math.PI);
			return 0.4 * Math.sin(Math.min(1, (t - 0.74F) / 0.26F) * Math.PI);
		}

		private Vec3 place(float time) {
			float t = Math.min(1, time / REST);
			if (t < 0.42F) {
				float s = t / 0.42F;
				return from.lerp(from.lerp(to, 0.62).with(net.minecraft.core.Direction.Axis.Y, to.y), s).add(0, 1.3 * Math.sin(s * Math.PI), 0);
			}
			double s = (t - 0.42F) / 0.58F;
			return from.lerp(to, 0.62 + 0.38 * (1 - (1 - s) * (1 - s))).with(net.minecraft.core.Direction.Axis.Y, to.y + hop(t));
		}

		@Override
		boolean tick(ClientLevel level) {
			for (float hit : new float[] {0.42F, 0.74F, 1}) {
				if (age != (int) (hit * REST)) continue;
				Vec3 at = place(age);
				level.playLocalSound(at.x, at.y, at.z, SoundEvents.BAMBOO_WOOD_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 1.4F - hit * 0.5F, 1.2F + hit * 0.3F, false);
				for (int i = 0; i < 8; i++) level.addParticle(ParticleTypes.POOF, at.x, at.y - SIZE / 2, at.z, spread(0.06).x, 0.02, spread(0.06).z);
			}
			if (age == (int) REST + 4) {
				level.playLocalSound(to.x, to.y, to.z, number >= 4 ? SoundEvents.NOTE_BLOCK_BELL.value() : number == 1 ? SoundEvents.NOTE_BLOCK_BASS.value() : SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.5F, 0.7F + number * 0.15F, false);
			}
			return super.tick(level);
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			Vec3 at = place(time);
			float t = Math.min(1, time / REST);
			float turn = (1 - t) * (1 - t) * 1080;
			float end = Math.clamp((time - life + 10) / 10F, 0, 1);
			float size = SIZE * (1 - end) * (time > REST ? 1 + 0.12F * Mth.sin(Math.min(1, (time - REST) / 8) * Mth.PI) : 1);
			if (size < 0.02F) return;
			int color = number == 1 ? 0xFFFF5C5C : number == 6 ? 0xFFFFC83D : 0xFF9BEF4C;
			if (time > REST) {
				float a = Math.min(1, (time - REST) / 5) * (1 - end);
				World3D.ring(pose, out, camera, to.add(0, -SIZE / 2 + 0.02, 0), 0.6, 1.3 + 0.1 * Mth.sin(time * 0.3F), Style.alpha(color, 0.8F * a), Style.alpha(color, 0));
				for (int i = 0; i < 6; i++) {
					double angle = i * Math.PI / 3 + time * 0.04;
					Vec3 d = new Vec3(Math.sin(angle), 0, Math.cos(angle)).scale(0.8);
					beam(pose, out, camera, to.add(d).add(0, -SIZE / 2, 0), to.add(d.scale(1.5)).add(0, 1.4 * a, 0), 0.05, 0.16, Style.alpha(color, 0.5F * a), Style.alpha(color, 0));
				}
			}
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			pose.rotate(Axis.YP.rotationDegrees(turn * 0.35F + 25));
			pose.rotate(Axis.XP.rotationDegrees(turn));
			// Turns the wanted face up. Opposite faces add up to seven: 1 up, 2 north, 3 east.
			switch (number) {
				case 2 -> pose.rotate(Axis.XP.rotationDegrees(90));
				case 3 -> pose.rotate(Axis.ZP.rotationDegrees(90));
				case 4 -> pose.rotate(Axis.ZP.rotationDegrees(-90));
				case 5 -> pose.rotate(Axis.XP.rotationDegrees(-90));
				case 6 -> pose.rotate(Axis.XP.rotationDegrees(180));
				default -> {
				}
			}
			pose.scale(size, size, size);
			int light = LightCoordsUtil.FULL_BRIGHT;
			ItemStack body = Panel.stack("white_concrete");
			// Three crossed boxes instead of one give it round corners.
			World3D.part(pose, out, body, 0, 0, 0, 1, 0.86F, 0.86F, light);
			World3D.part(pose, out, body, 0, 0, 0, 0.86F, 1, 0.86F, light);
			World3D.part(pose, out, body, 0, 0, 0, 0.86F, 0.86F, 1, light);
			for (int face = 1; face <= 6; face++) {
				pose.pushPose();
				switch (face) {
					case 2 -> pose.rotate(Axis.XP.rotationDegrees(-90));
					case 3 -> pose.rotate(Axis.ZP.rotationDegrees(-90));
					case 4 -> pose.rotate(Axis.ZP.rotationDegrees(90));
					case 5 -> pose.rotate(Axis.XP.rotationDegrees(90));
					case 6 -> pose.rotate(Axis.XP.rotationDegrees(180));
					default -> {
					}
				}
				float big = face == 1 ? 0.26F : 0.17F;
				for (float[] pip : PIPS[face - 1]) World3D.part(pose, out, Panel.stack(face == 1 ? "red_concrete" : "black_concrete"), pip[0] * 0.25F, 0.5F, pip[1] * 0.25F, big, 0.03F, big, light);
				pose.popPose();
			}
			pose.popPose();
		}
	}

	// ------------------------------------------------------------------ house

	/** Blocks that drop into place one after the other. The real ones appear when they land. */
	private static final class House extends Scene {
		final long[] at;
		final ItemStack[] blocks;
		final int speed;
		final int lead;

		House(long[] at, int[] states, int speed, int lead) {
			this.at = at;
			this.speed = speed;
			this.lead = lead;
			blocks = new ItemStack[states.length];
			for (int i = 0; i < states.length; i++) blocks[i] = new ItemStack(Block.stateById(states[i]).getBlock());
			life = at.length / speed + lead + 2;
		}

		@Override
		void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float time, float partial) {
			int first = Math.max(0, ((int) time - lead) * speed);
			int last = Math.min(blocks.length, ((int) time + 1) * speed);
			for (int i = first; i < last; i++) {
				float since = time - i / speed;
				if (since < 0 || since > lead + 1 || blocks[i].isEmpty()) continue;
				float t = Math.min(1, since / lead);
				float fall = 1 - t * t;
				Vec3 goal = Vec3.atCenterOf(BlockPos.of(at[i]));
				RandomSource random = RandomSource.create(at[i]);
				Vec3 now = goal.add((random.nextDouble() - 0.5) * 2.4 * fall, 4.5 * fall, (random.nextDouble() - 0.5) * 2.4 * fall);
				cube(pose, out, camera, now, blocks[i], 0.25F + 0.74F * t, (random.nextFloat() - 0.5F) * 260 * fall, (random.nextFloat() - 0.5F) * 160 * fall, LightCoordsUtil.FULL_BRIGHT);
			}
		}
	}
}
