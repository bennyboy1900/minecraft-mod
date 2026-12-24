package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The slide out of ice: rides it, builds it in front and lets it burst behind. */
public final class Slides {
	/** Same as on the server. */
	private static final double PIECE = 0.8;
	private static final Identifier ICE = Identifier.withDefaultNamespace("textures/block/packed_ice.png"), RIM = Identifier.withDefaultNamespace("textures/block/blue_ice.png");

	private record Node(Vec3 at, float yaw, float pitch, float roll, float born) {
	}

	private static final class Track {
		final int entity;
		final List<Node> nodes = new ArrayList<>();
		/** Number of the first piece that is still in the list. */
		int first;
		double s = PIECE * 3, before = s, v = 0.5, server = s;
		float over = -1;
		int burst;

		Track(int entity) {
			this.entity = entity;
		}

		Node node(int i) {
			return nodes.get(Math.clamp(i - first, 0, nodes.size() - 1));
		}

		Vec3 at(double s) {
			double i = s / PIECE - 1;
			int k = (int) Math.floor(i);
			return node(k).at.lerp(node(k + 1).at, Math.clamp(i - k, 0, 1));
		}

		float yaw(double s) {
			double i = s / PIECE - 1;
			int k = (int) Math.floor(i);
			return Mth.rotLerp((float) (i - k), node(k).yaw, node(k + 1).yaw);
		}

		float roll(double s) {
			double i = s / PIECE - 1;
			int k = (int) Math.floor(i);
			return Mth.lerp((float) (i - k), node(k).roll, node(k + 1).roll);
		}
	}

	private static final List<Track> OLD = new ArrayList<>();
	private static final Map<Integer, Track> TRACKS = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static float roll, fast;

	private Slides() {
	}

	static void clear() {
		OLD.clear();
		TRACKS.clear();
		roll = 0;
		fast = 0;
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		int id = tag.getIntOr("entity", -1);
		switch (what) {
			case "slide_new" -> {
				leave(id, now);
				TRACKS.put(id, new Track(id));
			}
			case "slide" -> {
				Track t = TRACKS.computeIfAbsent(id, Track::new);
				tag.getListOrEmpty("nodes").forEach(n -> {
					CompoundTag c = (CompoundTag) n;
					t.nodes.add(new Node(EventView.point(c), c.getFloatOr("yaw", 0), c.getFloatOr("pitch", 0), c.getFloatOr("roll", 0), now));
				});
				t.server = tag.getDoubleOr("s", 0);
				t.v = tag.getDoubleOr("v", 1);
				if (Math.abs(t.server - t.s) > 8) t.s = t.before = t.server;
			}
			case "slide_end" -> leave(id, now);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void leave(int id, float now) {
		Track t = TRACKS.remove(id);
		if (t == null || t.nodes.isEmpty()) return;
		t.over = now;
		OLD.add(t);
	}

	/** The one this player is riding right now. */
	private static Track own() {
		LocalPlayer player = Minecraft.getInstance().player;
		Track t = player == null || !EventView.active("ice_slide") ? null : TRACKS.get(player.getId());
		return t == null || t.nodes.size() < 5 ? null : t;
	}

	public static boolean rides(Entity entity) {
		Track t = TRACKS.get(entity.getId());
		return t != null && t.nodes.size() > 4 && !entity.isPassenger();
	}

	/** At the end of the tick of the player: from here to the next point of the slide. */
	static void move(LocalPlayer player) {
		Track t = own();
		if (t == null) return;
		Entity body = player;
		if (player.isPassenger()) {
			if (!(player.getVehicle() instanceof AbstractBoat boat) || boat.getControllingPassenger() != player) return;
			body = boat;
		}
		Vec3 goal = t.at(t.s + t.v);
		Vec3 way = goal.subtract(body.position());
		if (way.length() > 3 + t.v) {
			body.setPos(t.at(t.s));
			way = goal.subtract(body.position());
		}
		body.setDeltaMovement(way);
		body.fallDistance = 0;
		player.fallDistance = 0;
		if (body != player) {
			float turn = Mth.wrapDegrees(t.yaw(t.s) - body.getYRot());
			body.setYRot(body.getYRot() + turn);
			body.setXRot(0);
		}
	}

	static void tick(ClientLevel level, float now) {
		for (Track t : TRACKS.values()) {
			t.before = t.s;
			t.s += t.v + Math.clamp((t.server - t.s) * 0.08, -0.2, 0.2);
			shards(level, t);
			while (t.nodes.size() > 4 && t.first * PIECE < t.s - 26) {
				t.nodes.removeFirst();
				t.first++;
			}
		}
		OLD.removeIf(t -> now > t.over + 26);
	}

	/** Splinters and noise where it breaks. */
	private static void shards(ClientLevel level, Track t) {
		int now = (int) ((t.s - 3.2) / PIECE);
		if (now <= t.burst || t.nodes.isEmpty()) return;
		t.burst = now;
		Vec3 at = t.node(now).at;
		for (int i = 0; i < 9; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, (i % 2 == 0 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE).defaultBlockState()), at.x + RANDOM.nextGaussian() * 0.7, at.y + 0.2, at.z + RANDOM.nextGaussian() * 0.7, RANDOM.nextGaussian() * 0.15, 0.2, RANDOM.nextGaussian() * 0.15);
		if (now % 3 == 0) level.playLocalSound(at.x, at.y, at.z, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("block.glass.break")), SoundSource.AMBIENT, 0.5F, 0.9F + RANDOM.nextFloat() * 0.5F, false);
	}

	static void frame(float seconds) {
		Track t = own();
		float k = 1 - (float) Math.exp(-seconds * 7);
		roll = Mth.lerp(k, roll, t == null || EventView.calm() ? 0 : -t.roll(t.s) * 0.55F);
		fast = Mth.lerp(k, fast, t == null ? 0 : (float) t.v);
	}

	static float roll() {
		return Math.abs(roll) < 0.05F ? 0 : roll;
	}

	static float zoom() {
		return 1 + (EventView.calm() ? 0.2F : 1) * Math.clamp((fast - 0.7F) * 0.16F, 0, 0.3F);
	}

	/** One sits on the ice, so the eyes are lower. */
	static double low() {
		LocalPlayer player = Minecraft.getInstance().player;
		return own() == null || player.isPassenger() ? 0 : -0.55;
	}

	static void draw(Draw d) {
		if (own() != null) d.centeredShadowed(Component.translatable("event.lockout.rollercoaster.speed", Math.round(fast * 72)), d.width() / 2F, d.height() - 74, 1.3F, fast > 1.3F ? Style.GOLD : Style.WARM);
	}

	// ------------------------------------------------------------------ picture

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (TRACKS.isEmpty() && OLD.isEmpty()) return;
		List<Track> all = new ArrayList<>(OLD);
		all.addAll(TRACKS.values());
		for (int kind = 0; kind < 2; kind++) {
			boolean rim = kind == 1;
			pose.pushPose();
			pose.translate(-camera.x, -camera.y, -camera.z);
			out.submitCustomGeometry(pose, RenderTypes.entityCutout(rim ? RIM : ICE), (p, buffer) -> all.forEach(t -> track(p, buffer, t, now, partial, rim)));
			pose.popPose();
		}
	}

	private static void track(PoseStack.Pose p, VertexConsumer buffer, Track t, float now, float partial, boolean rim) {
		ClientLevel level = Minecraft.getInstance().level;
		double s = Mth.lerp(partial, t.before, t.s);
		for (int i = 1; i < t.nodes.size(); i++) {
			Node a = t.nodes.get(i - 1), b = t.nodes.get(i);
			double here = (t.first + i + 1) * PIECE;
			// Ticks since this piece has broken. The rest breaks one after the other when the ride is over.
			double broken = (s - 3 - here) / Math.max(0.4, t.v);
			if (t.over >= 0) broken = Math.max(broken, now - t.over - Math.max(0, here - s) * 0.25);
			if (broken > 16) continue;
			int light = net.minecraft.util.LightCoordsUtil.getLightCoords(level, BlockPos.containing(b.at.add(0, 0.5, 0)));
			float grown = Style.easeBack(Math.clamp((now - b.born) / 7F, 0, 1));
			for (int part = -1; part <= 1; part++) if (rim == (part != 0)) piece(p, buffer, a, b, part, grown, (float) Math.max(0, broken), light, t.first + i);
		}
	}

	private static Vec3[] frame(Node n) {
		Vec3 ahead = Vec3.directionFromRotation(n.pitch, n.yaw), flat = Vec3.directionFromRotation(0, n.yaw + 90), up = flat.cross(ahead);
		double r = Math.toRadians(-n.roll);
		return new Vec3[]{flat.scale(Math.cos(r)).add(up.scale(Math.sin(r))), up.scale(Math.cos(r)).subtract(flat.scale(Math.sin(r)))};
	}

	/** The floor, or one of the two edges that keep the rider in. All of them are thick like real blocks. */
	private static void piece(PoseStack.Pose p, VertexConsumer buffer, Node a, Node b, int part, float grown, float broken, int light, int number) {
		// Left and right, below and above, seen from the middle of the slide.
		double x0 = part == 0 ? -1.05 : part > 0 ? 0.95 : -1.4, x1 = part == 0 ? 1.05 : part > 0 ? 1.4 : -0.95, y0 = -0.38, y1 = part == 0 ? 0 : 0.55;
		Vec3[] fa = frame(a), fb = frame(b);
		Vec3[] v = new Vec3[8];
		for (int i = 0; i < 8; i++) {
			Vec3[] f = (i & 4) == 0 ? fa : fb;
			v[i] = ((i & 4) == 0 ? a : b).at.add(f[0].scale((i & 1) == 0 ? x0 : x1)).add(f[1].scale((i & 2) == 0 ? y0 : y1));
		}
		if (grown < 1 || broken > 0) {
			Vec3 middle = v[0].add(v[7]).scale(0.5);
			RandomSource r = RandomSource.create(number * 31L + part * 7L);
			Vec3 axis = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
			double turn = broken > 0 ? broken * (0.1 + r.nextDouble() * 0.16) : (1 - grown) * 2.5, size = broken > 0 ? 1 - broken / 17 : Math.max(0.05, grown);
			Vec3 off = broken > 0 ? new Vec3((r.nextDouble() - 0.5) * 0.12, 0.05 + r.nextDouble() * 0.06, (r.nextDouble() - 0.5) * 0.12).scale(broken).add(fa[0].scale(part * 0.06 * broken)).add(0, -0.035 * broken * broken, 0)
					: fa[0].scale(part * 1.6 * (1 - grown)).add(0, -2.2 * (1 - grown), 0);
			for (int i = 0; i < 8; i++) v[i] = spin(v[i].subtract(middle).scale(size), axis, turn).add(middle).add(off);
		}
		float w = (float) Math.min(1, x1 - x0), h = (float) (y1 - y0), u = number % 2 * 0.2F;
		quad(p, buffer, v[2], v[3], v[7], v[6], u, 0, w, 0.8F, 1, light);
		quad(p, buffer, v[1], v[0], v[4], v[5], u, 0, w, 0.8F, 0.55F, light);
		quad(p, buffer, v[0], v[2], v[6], v[4], u, 0, h, 0.8F, 0.75F, light);
		quad(p, buffer, v[3], v[1], v[5], v[7], u, 0, h, 0.8F, 0.75F, light);
		{
			quad(p, buffer, v[0], v[1], v[3], v[2], u, 0, w, h, 0.65F, light);
			quad(p, buffer, v[5], v[4], v[6], v[7], u, 0, w, h, 0.65F, light);
		}
	}

	private static Vec3 spin(Vec3 v, Vec3 axis, double a) {
		return v.scale(Math.cos(a)).add(axis.cross(v).scale(Math.sin(a))).add(axis.scale(axis.dot(v) * (1 - Math.cos(a))));
	}

	private static void quad(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u, float v, float w, float h, float bright, int light) {
		int tone = (int) (255 * bright), color = 0xFF000000 | tone << 16 | tone << 8 | tone;
		Vec3[] at = {a, b, c, d};
		float[] us = {u, u + w, u + w, u}, vs = {v, v, v + h, v + h};
		// Once, with the side that faces out: the game lights the back of a face differently.
		Vec3 normal = b.subtract(a).cross(d.subtract(a)).normalize();
		for (int k = 0; k < 4; k++) {
			buffer.addVertex(p, (float) at[k].x, (float) at[k].y, (float) at[k].z).setColor(color).setUv(Math.min(1, us[k]), vs[k]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, (float) normal.x, (float) normal.y, (float) normal.z);
		}
	}
}
