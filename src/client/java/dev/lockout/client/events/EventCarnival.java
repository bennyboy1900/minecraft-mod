package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Looks of the fairground events: tornado, volcano, hamster balls, cannon, moles, judges, tax notice and commercials. */
final class EventCarnival {
	private record Bomb(Vec3 from, Vec3 to, float at, int ticks) {
	}

	private record Mole(Vec3 at, int kind, float since, int ticks) {
	}

	private record Gone(Mole mole, float at) {
	}

	private static final String[] DEBRIS = {"oak_leaves", "hay_block", "oak_planks", "dirt", "barrel", "cobblestone", "pumpkin", "oak_log", "white_wool", "crafting_table"};
	private static final RandomSource RANDOM = RandomSource.create();
	private static final List<Bomb> BOMBS = new ArrayList<>();
	private static final Map<Integer, Mole> MOLES = new HashMap<>();
	private static final List<Gone> GONE = new ArrayList<>();
	/** Distance rolled and where a ball was last seen. */
	private static final Map<Integer, double[]> ROLLED = new HashMap<>();
	private static Vec3 funnel, funnelGoal;
	private static CompoundTag spot;
	private static float spotSince;
	private static float lagSince = -1000;
	private static int lagTicks;

	private EventCarnival() {
	}

	static void clear() {
		BOMBS.clear();
		MOLES.clear();
		GONE.clear();
		ROLLED.clear();
		funnel = funnelGoal = null;
		spot = null;
		lagSince = -1000;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		switch (what) {
			case "tornado" -> {
				funnelGoal = at;
				if (funnel == null || funnel.distanceTo(at) > 20) funnel = at;
			}
			case "lavabomb" -> BOMBS.add(new Bomb(new Vec3(tag.getDoubleOr("fx", 0), tag.getDoubleOr("fy", 0), tag.getDoubleOr("fz", 0)), at, now, tag.getIntOr("ticks", 40)));
			case "mole" -> MOLES.put(tag.getIntOr("mole", 0), new Mole(at, tag.getIntOr("kind", 0), now, tag.getIntOr("ticks", 38)));
			case "whacked" -> {
				Mole mole = MOLES.remove(tag.getIntOr("mole", 0));
				if (mole != null) GONE.add(new Gone(mole, now));
			}
			case "ad" -> {
				spot = tag;
				spotSince = now;
			}
			case "lag" -> {
				lagSince = now;
				lagTicks = tag.getIntOr("ticks", 26);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick(ClientLevel level) {
		float now = EventView.now();
		BOMBS.removeIf(b -> now > b.at + b.ticks);
		MOLES.values().removeIf(m -> now > m.since + m.ticks);
		GONE.removeIf(g -> now > g.at + 8);
		if (funnelGoal != null && funnel != null) funnel = funnel.lerp(funnelGoal, 0.3);
		if (EventView.get("tornado") == null) funnel = funnelGoal = null;
		if (EventView.get("ad_break") == null) spot = null;
		if (!EventView.active("hamster_ball")) ROLLED.clear();
		else for (AbstractClientPlayer p : level.players()) {
			double[] r = ROLLED.computeIfAbsent(p.getId(), k -> new double[2]);
			double dx = p.getX() - p.xo, dz = p.getZ() - p.zo, way = Math.hypot(dx, dz);
			r[0] = (r[0] + way / 1.35) % (Math.PI * 2);
			if (way > 0.02) r[1] = Math.atan2(dx, dz);
		}
		for (Bomb b : BOMBS) {
			Vec3 at = arc(b, now);
			level.addAlwaysVisibleParticle(ParticleTypes.FLAME, true, at.x, at.y, at.z, 0, 0, 0);
			level.addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, at.x + RANDOM.nextGaussian() * 0.2, at.y, at.z + RANDOM.nextGaussian() * 0.2, 0, 0.03, 0);
		}
	}

	/** @return true if the event has its own look here and needs no marker */
	static boolean render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, float now, float partial) {
		CompoundTag data = live.data();
		switch (live.id()) {
			case "tornado" -> {
				Vec3 at = funnel != null ? funnel : EventView.point(data.getCompoundOrEmpty("tornado"));
				if (at != null) tornado(pose, out, camera, live, at, now);
			}
			case "volcano" -> {
				Vec3 at = EventView.point(data.getCompoundOrEmpty("volcano"));
				if (at != null) volcano(pose, out, camera, live, at, now);
			}
			case "hamster_ball" -> {
				if (live.started()) for (AbstractClientPlayer p : Minecraft.getInstance().level.players()) ball(pose, out, camera, live, p, now, partial);
			}
			case "cannonball" -> {
				Vec3 at = EventView.point(data.getCompoundOrEmpty("target"));
				if (at != null) cannon(pose, out, camera, live, at, now, partial);
			}
			case "whack_a_mole" -> {
				for (Mole m : MOLES.values()) mole(pose, out, camera, m, now, 0);
				for (Gone g : GONE) mole(pose, out, camera, g.mole, now, (now - g.at) / 8);
			}
			case "talent_show" -> judges(pose, out, camera, live, now, partial);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static Vec3 flat(double angle) {
		return new Vec3(Math.sin(angle), 0, Math.cos(angle));
	}

	// ------------------------------------------------------------------ tornado

	private static double width(double up) {
		return 1.1 + up * 0.13 + up * up * 0.011;
	}

	/** Bends in the middle, so that it looks alive. */
	private static Vec3 spine(Vec3 at, double up, float now) {
		return at.add(Math.sin(now * 0.05 + up * 0.16) * up * 0.09, up, Math.cos(now * 0.043 + up * 0.13) * up * 0.09);
	}

	private static void tornado(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		float grow = live.started() ? Math.min(1, Style.easeOut(live.left() / 30F)) : 0.25F + 0.75F * Style.easeInOut(1 - (live.begin() - now) / (live.def().warning() * 20F));
		double tall = 28 * grow;
		int rings = 22, parts = 18;
		for (int layer = 0; layer < 2; layer++) for (int i = 0; i < rings; i++) {
			double a = tall * i / rings, b = tall * (i + 1) / rings;
			Vec3 low = spine(at, a, now), high = spine(at, b, now);
			double ra = width(a) * grow * (layer == 0 ? 1 : 0.6), rb = width(b) * grow * (layer == 0 ? 1 : 0.6);
			double spin = -now * (0.34 - 0.007 * i) * (layer == 0 ? 1 : 1.5) + i * 0.5;
			for (int k = 0; k < parts; k++) {
				double one = spin + k * Math.PI * 2 / parts, two = spin + (k + 1) * Math.PI * 2 / parts;
				// Bands of light and dark dust wind around it.
				float shade = 0.5F + 0.5F * Mth.sin((float) (k * Math.PI * 4 / parts + i * 0.55));
				float alpha = (layer == 0 ? 0.2F + 0.32F * shade : 0.5F) * grow * (1 - 0.45F * i / rings);
				int color = Style.mix(0xFF5B554C, 0xFFCDC5B6, shade);
				World3D.quad(pose, out, camera, low.add(flat(one).scale(ra)), low.add(flat(two).scale(ra)), high.add(flat(two).scale(rb)), high.add(flat(one).scale(rb)), Style.alpha(color, alpha), Style.alpha(color, alpha * 0.92F));
			}
		}
		for (int i = 0; i < 26; i++) {
			double up = (i * 7.3 + now * (0.16 + i % 5 * 0.03)) % Math.max(1, tall);
			double r = (width(up) + 0.6 + i % 4 * 0.5) * grow;
			Vec3 p = spine(at, up, now).add(flat(-now * (0.3 - up * 0.006) + i * 2.4).scale(r));
			float size = (0.35F + i % 3 * 0.22F) * grow;
			World3D.block(pose, out, camera, p, DEBRIS[i % DEBRIS.length], size, size, size, now * 11 + i * 40, now * 8 + i * 70);
		}
		World3D.ring(pose, out, camera, at.add(0, 0.2, 0), 0, 4.5 * grow, Style.alpha(0xFFB8AC98, 0.45F), 0);
	}

	// ------------------------------------------------------------------ volcano

	private static void volcano(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		float age = now - live.begin();
		if (age < 0) {
			float pulse = 0.5F + 0.5F * Mth.sin(now * 0.5F);
			for (int i = 0; i < 3; i++) World3D.ring(pose, out, camera, at.add(0, 0.1 + i * 0.02, 0), 2.2 * i, 2.2 * i + 0.5, Style.alpha(0xFFFF6A20, 0.4F + 0.4F * pulse), 0);
			return;
		}
		float hot = Math.min(Style.easeOut((age - 90) / 20), Style.easeOut(live.left() / 20F));
		if (hot <= 0) return;
		Vec3 mouth = at.add(0, 10.1, 0);
		World3D.flare(pose, out, camera, mouth.add(0, 0.6, 0), 3.4F + 0.4F * Mth.sin(now * 0.4F), Style.alpha(0xFFFFB040, 0.75F * hot), 0x00FF3010);
		EventWorld.column(pose, out, camera, mouth, 1.2, 3, 15, 0xFFFF7A20, 0.3F * hot);
		// Glowing cracks run down the slope.
		for (int i = 0; i < 7; i++) {
			Vec3 way = flat(i * 0.9 + 0.3), before = mouth.add(0, -0.1, 0).add(way.scale(0.9));
			for (int k = 1; k <= 8; k++) {
				Vec3 next = mouth.add(0, -k * 1.12, 0).add(flat(i * 0.9 + 0.3 + 0.12 * Math.sin(k * 2.1 + i)).scale(1.5 + k * 0.78));
				float glow = (0.45F + 0.4F * Mth.sin(now * 0.18F - k * 0.8F + i)) * hot;
				Vec3 side = new Vec3(way.z, 0, -way.x).scale(0.2);
				World3D.glow(pose, out, camera, before.add(side), before.subtract(side), next.subtract(side), next.add(side), Style.alpha(0xFFFFA030, glow), Style.alpha(0xFFFF4A10, glow));
				before = next;
			}
		}
		for (Bomb b : BOMBS) {
			float t = (now - b.at) / b.ticks;
			Vec3 p = arc(b, now);
			World3D.block(pose, out, camera, p, "magma_block", 0.8F, 0.75F, 0.8F, now * 17, now * 13);
			World3D.flare(pose, out, camera, p, 1.3F, 0xB0FFA030, 0x00FF3010);
			World3D.ring(pose, out, camera, b.to.add(0, 0.12, 0), 2.5 * t, 2.5 * t + 0.2, 0xD0FF5020, 0xD0FF5020);
			World3D.ring(pose, out, camera, b.to.add(0, 0.1, 0), 2.4, 2.6, 0xA0FF5020, 0);
		}
	}

	private static Vec3 arc(Bomb b, float now) {
		double t = Math.clamp((now - b.at) / b.ticks, 0, 1);
		return b.from.lerp(b.to, t).add(0, Math.sin(Math.PI * t) * 11, 0);
	}

	// ------------------------------------------------------------------ hamster ball

	private static void ball(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, AbstractClientPlayer p, float now, float partial) {
		if (p.isSpectator()) return;
		boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		double[] rolled = ROLLED.getOrDefault(p.getId(), new double[2]);
		double r = 1.35 * Math.min(Style.easeBack((now - live.begin()) / 10), Style.easeOut(live.left() / 6F)) * p.getBbHeight() / 1.8;
		if (r < 0.05) return;
		Vec3 middle = p.getPosition(partial).add(0, r * 0.74, 0);
		Vec3 ahead = flat(rolled[1]), side = new Vec3(ahead.z, 0, -ahead.x), up = new Vec3(0, 1, 0);
		double turn = rolled[0];
		// The ball rolls around the axis at right angles to the way.
		Vec3 a = ahead.scale(Math.cos(turn)).add(up.scale(-Math.sin(turn))), b = ahead.scale(Math.sin(turn)).add(up.scale(Math.cos(turn)));
		int slices = 14, rows = 8;
		for (int i = 0; i < rows; i++) for (int k = 0; k < slices; k++) {
			double t1 = Math.PI * i / rows, t2 = Math.PI * (i + 1) / rows, f1 = Math.PI * 2 * k / slices, f2 = Math.PI * 2 * (k + 1) / slices;
			Vec3[] c = new Vec3[4];
			double[][] at = {{t1, f1}, {t2, f1}, {t2, f2}, {t1, f2}};
			for (int j = 0; j < 4; j++) c[j] = middle.add(side.scale(Math.cos(at[j][0]) * r)).add(a.scale(Math.sin(at[j][0]) * Math.cos(at[j][1]) * r)).add(b.scale(Math.sin(at[j][0]) * Math.sin(at[j][1]) * r));
			boolean stripe = k % 7 == 0, belt = i == 0 || i == rows - 1;
			int color = belt ? 0xFFFF5FA2 : stripe ? 0xFFFFFFFF : 0xFF6FD8FF;
			float alpha = belt || stripe ? 0.42F : 0.13F;
			if (own) alpha *= 0.55F;
			World3D.quad(pose, out, camera, c[0], c[1], c[2], c[3], Style.alpha(color, alpha), Style.alpha(color, alpha));
		}
		if (!own) World3D.flare(pose, out, camera, middle.add(camera.subtract(middle).normalize().scale(r)).add(0, r * 0.45, 0), (float) (0.3 * r), 0x90FFFFFF, 0x00FFFFFF);
	}

	// ------------------------------------------------------------------ cannon

	private static void cannon(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now, float partial) {
		int[] rings = {0xFFFF4040, 0xFFFFFFFF, 0xFFFF4040, 0xFFFFFFFF};
		double[] edges = {0, 2, 4, 6.5, 9};
		for (int i = 0; i < 4; i++) World3D.ring(pose, out, camera, at.add(0, 0.12, 0), edges[i], edges[i + 1], Style.alpha(rings[i], 0.5F), Style.alpha(rings[i], 0.35F));
		EventWorld.column(pose, out, camera, at, 0.3, 0.1, 40, 0xFFFFC83D, 0.5F);
		var player = Minecraft.getInstance().player;
		if (!live.started() || live.data().getBooleanOr("fired", false) || player == null) return;
		// The barrel below the feet points where the eyes look.
		Vec3 look = player.getViewVector(partial), feet = player.getPosition(partial);
		float yaw = -player.getViewYRot(partial), pitch = player.getViewXRot(partial);
		Vec3 base = feet.add(0, 0.35, 0);
		for (int i = 0; i < 4; i++) World3D.block(pose, out, camera, base.add(look.scale(0.4 + i * 0.75)), i == 3 ? "gold_block" : "black_concrete", 1.25F - i * 0.06F, 1.25F - i * 0.06F, 0.78F, yaw, pitch);
		// Same sums as the game does for a flying player: first friction of the ground, then of the air.
		Vec3 pos = feet, motion = look.scale(3.6);
		ClientLevel level = Minecraft.getInstance().level;
		for (int i = 0; i < 90; i++) {
			Vec3 next = pos.add(motion);
			// Dots that run along the way, all of the same size on the screen.
			Vec3 dot = pos.lerp(next, now * 0.12 % 1);
			double far = dot.distanceTo(camera);
			if (far > 5) World3D.flare(pose, out, camera, dot, (float) (far * 0.011), 0xC0FFD860, 0x00FF8A20);
			var hit = level.clip(new net.minecraft.world.level.ClipContext(pos, next, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, player));
			if (i > 0 && hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
				World3D.ring(pose, out, camera, hit.getLocation().add(0, 0.16, 0), 0.7, 1.1, 0xF0FFE070, 0xF0FFE070);
				return;
			}
			double drag = i == 0 ? 0.546 : 0.91;
			motion = new Vec3(motion.x * drag, (motion.y - 0.08) * 0.98, motion.z * drag);
			pos = next;
		}
	}

	// ------------------------------------------------------------------ moles

	private static void mole(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Mole m, float now, float hit) {
		float age = now - m.since;
		float up = hit > 0 ? 1 - Style.easeOut(hit) : Math.min(Style.easeBack(age / 6), Style.easeOut((m.ticks - age) / 5));
		Vec3 way = camera.subtract(m.at);
		double angle = Math.atan2(way.x, way.z) + 0.22 * Math.sin(now * 0.25 + m.at.x);
		float yaw = (float) Math.toDegrees(angle);
		Vec3 ahead = flat(angle), side = new Vec3(ahead.z, 0, -ahead.x);
		for (int i = 0; i < 7; i++) World3D.block(pose, out, camera, m.at.add(flat(i * 0.9).scale(0.55)).add(0, 0.06, 0), "coarse_dirt", 0.36F, 0.22F, 0.3F, i * 52, 0);
		World3D.ring(pose, out, camera, m.at.add(0, 0.03, 0), 0, 0.5, 0xFF000000, 0xFF000000);
		if (up <= 0.03F) return;
		float squash = hit > 0 ? 1 - 0.6F * Math.min(1, hit * 2) : 1, tall = 0.95F * up * squash, wide = 0.62F / (0.5F + 0.5F * squash);
		String fur = m.kind == 1 ? "lime_wool" : m.kind == 2 ? "gold_block" : "brown_wool";
		World3D.block(pose, out, camera, m.at.add(0, tall / 2, 0), fur, wide, tall, wide * 0.9F, yaw, 0);
		Vec3 face = m.at.add(ahead.scale(wide * 0.46)).add(0, tall * 0.72, 0);
		if (m.kind == 1) {
			for (int s = -1; s <= 1; s += 2) {
				World3D.block(pose, out, camera, face.add(side.scale(s * 0.14)).add(0, 0.06, 0), "black_concrete", 0.13F, 0.13F, 0.04F, yaw, 0);
				World3D.block(pose, out, camera, face.add(side.scale(s * 0.08)).add(0, -0.2, 0), "black_concrete", 0.08F, 0.15F, 0.04F, yaw, 0);
			}
			World3D.block(pose, out, camera, face.add(0, -0.12, 0), "black_concrete", 0.13F, 0.16F, 0.04F, yaw, 0);
			return;
		}
		World3D.block(pose, out, camera, face.add(ahead.scale(0.08)).add(0, -0.08, 0), "pink_wool", 0.18F, 0.14F, 0.18F, yaw, 0);
		for (int s = -1; s <= 1; s += 2) {
			World3D.block(pose, out, camera, face.add(side.scale(s * 0.17)).add(0, 0.07, 0), hit > 0 ? "white_concrete" : "black_concrete", 0.08F, 0.1F, 0.04F, yaw, 0);
			World3D.block(pose, out, camera, face.add(side.scale(s * 0.07)).add(0, -0.21, 0), "white_concrete", 0.07F, 0.1F, 0.04F, yaw, 0);
			World3D.block(pose, out, camera, m.at.add(side.scale(s * 0.4)).add(ahead.scale(0.2)).add(0, tall * 0.38, 0), "pink_wool", 0.16F, 0.1F, 0.22F, yaw, 0);
		}
		// A tiny helmet with a lamp for the hard worker.
		World3D.block(pose, out, camera, m.at.add(0, tall + 0.05, 0), "yellow_concrete", wide * 0.8F, 0.16F, wide * 0.8F, yaw, 0);
		World3D.flare(pose, out, camera, m.at.add(ahead.scale(wide * 0.45)).add(0, tall + 0.05, 0), 0.22F, 0xD0FFF0A0, 0x00FFF0A0);
	}

	// ------------------------------------------------------------------ talent show

	private static void judges(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, float now, float partial) {
		int[] ids = live.data().getIntArray("judges").orElse(new int[0]), marks = live.data().getIntArray("marks").orElse(new int[0]);
		var level = Minecraft.getInstance().level;
		String[] colors = {"light_blue_concrete", "pink_concrete", "yellow_concrete"};
		for (int i = 0; i < ids.length; i++) {
			Entity judge = level.getEntity(ids[i]);
			if (judge == null) continue;
			double angle = Math.toRadians(-judge.getYRot());
			Vec3 ahead = flat(angle), at = judge.getPosition(partial);
			float yaw = (float) Math.toDegrees(angle);
			World3D.block(pose, out, camera, at.add(ahead.scale(0.85)).add(0, 0.5, 0), colors[i % 3], 1.7F, 1, 0.5F, yaw, 0);
			World3D.block(pose, out, camera, at.add(ahead.scale(0.85)).add(0, 1.04, 0), "smooth_quartz", 1.8F, 0.1F, 0.7F, yaw, 0);
			World3D.block(pose, out, camera, at.add(ahead.scale(1.0)).add(0, 1.18, 0), "red_concrete", 0.3F, 0.16F, 0.3F, yaw, 0);
			if (marks.length <= i) continue;
			// The cards go up one after the other.
			float t = Style.easeBack((90 - live.left() - i * 14) / 8F);
			if (t <= 0) continue;
			Vec3 card = at.add(ahead.scale(0.7)).add(0, 1.6 + 1.25 * t, 0);
			World3D.block(pose, out, camera, card, "white_concrete", 0.85F, 0.85F, 0.06F, yaw, 0);
			World3D.block(pose, out, camera, card.add(0, -0.6, 0), "stripped_oak_log", 0.08F, 0.6F, 0.06F, yaw, 0);
			World3D.label(pose, out, camera, card.add(ahead.scale(0.12)).add(0, 0.3, 0), Component.literal(Integer.toString(marks[i])), 0.075F, marks[i] >= 8 ? 0xFF1E8A3C : marks[i] >= 5 ? 0xFFB07A10 : 0xFFC02020);
		}
	}

	// ------------------------------------------------------------------ on the screen

	/** @return true if the event draws something of its own */
	static boolean draw(Draw d, EventView.Live l) {
		if (CameraRig.onStage()) return false;
		var sneak = Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage();
		float now = EventView.now();
		switch (l.id()) {
			case "cannonball" -> {
				if (l.data().getBooleanOr("fired", false)) return true;
				int left = (l.data().getIntOr("aim", 180) + l.begin() - ClientMatch.running + 19) / 20;
				d.centeredShadowed(Component.translatable("event.lockout.cannonball.key", sneak), d.width() / 2F, d.height() - 74, 0.9F, Style.GOLD);
				if (left <= 5) d.centeredShadowed(Component.literal(Integer.toString(Math.max(0, left))), d.width() / 2F, d.height() / 2F + 14, 1.8F, left <= 3 ? Style.BAD : Style.GOLD);
			}
			case "talent_show" -> {
				if (now - l.begin() < 160) d.centeredShadowed(Component.translatable("event.lockout.talent_show.hint"), d.width() / 2F, d.height() - 90, 0.9F, Style.GOLD);
			}
			case "tax_inspector" -> notice(d, l, sneak, now);
			case "ad_break" -> commercial(d, sneak, now);
			case "lag" -> connection(d, now);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** A form with a stamp, as it should be. */
	private static void notice(Draw d, EventView.Live l, Component sneak, float now) {
		if (!l.data().contains("item")) return;
		boolean paid = l.data().getBooleanOr("paid", false);
		float in = Style.easeOut((now - l.begin()) / 10), w = 118, h = 74;
		float x = d.width() - (w + 8) * in, y = d.height() * 0.36F;
		d.rect(x + 2, y + 2, w, h, 0x60000000);
		d.rect(x, y, w, h, 0xFFF3EDDC);
		d.rect(x, y, w, 13, 0xFF2F4858);
		d.text(Component.translatable("event.lockout.tax_inspector.title"), x + 6, y + 3, 0.85F, 0xFFFFFFFF);
		d.text(Component.translatable("event.lockout.tax_inspector.due"), x + 6, y + 18, 0.7F, 0xFF7A2020);
		d.item(l.data().getStringOr("item", "paper"), x + 18, y + 40, 20);
		d.text(Component.literal(l.data().getIntOr("count", 1) + " ×"), x + 34, y + 30, 1.1F, 0xFF202020);
		d.fitted(dev.lockout.client.ui.Panel.stack(l.data().getStringOr("item", "paper")).getHoverName(), x + 34, y + 42, 0.8F, w - 40, 0xFF404040);
		d.rect(x + 6, y + 56, w - 12, 0.7F, 0xFFB8AE96);
		if (!paid) {
			d.fitted(Component.translatable("event.lockout.tax_inspector.key", sneak), x + 6, y + 61, 0.7F, w - 12, 0xFF2F4858);
			return;
		}
		d.g.pose().pushMatrix();
		d.g.pose().translate(x + w / 2, y + h / 2 + 6);
		d.g.pose().rotate(-0.22F);
		d.frame(-34, -10, 68, 20, 0xFFC02A2A);
		d.frame(-32, -8, 64, 16, 0xFFC02A2A);
		d.fittedCentered(Component.translatable("event.lockout.tax_inspector.stamp"), 0, -5, 1.4F, 58, 0xFFC02A2A);
		d.g.pose().popMatrix();
	}

	private static final String[] ICONS = {"golden_carrot", "slime_block", "creeper_head", "torch", "ender_pearl", "bread", "poppy", "bee_nest"};
	private static final int[] BRANDS = {0xFFE09A20, 0xFF55B04A, 0xFF2E7D4F, 0xFFD9622B, 0xFF1F6E78, 0xFFB07A3C, 0xFFC64A5A, 0xFFE0B020};

	/** Loud colours, big promise, small button. */
	private static void commercial(Draw d, Component sneak, float now) {
		if (spot == null || spot.getIntOr("spot", -1) < 0) return;
		int which = Math.clamp(spot.getIntOr("spot", 0), 0, ICONS.length - 1);
		float age = now - spotSince, w = Math.min(230, d.width() - 20), h = 92;
		float in = Style.easeBack(age / 9);
		float x = d.width() / 2F - w / 2, y = d.height() * 0.27F - (1 - in) * 150;
		int brand = BRANDS[which];
		d.rect(x + 3, y + 3, w, h, 0x70000000);
		d.rect(x, y, w, h, Style.mix(brand, 0xFF000000, 0.35F));
		// Rays behind the product.
		for (int i = 0; i < 6; i++) d.rect(x + 4 + i * 11, y + 14, 5.5F, h - 32, Style.alpha(Style.mix(brand, 0xFFFFFFFF, 0.35F), 0.35F + 0.2F * Mth.sin(now * 0.2F + i)));
		d.rect(x, y, w, 12, 0xFF101217);
		d.text(Component.translatable("event.lockout.ad_break.label", spot.getIntOr("number", 1)), x + 5, y + 2.5F, 0.75F, Style.GOLD);
		d.item(ICONS[which], x + 36, y + 45, 40 + 5 * Mth.sin(now * 0.22F));
		d.fitted(Component.translatable("event.lockout.ad_break.t" + which), x + 76, y + 19, 1.5F, w - 82, 0xFFFFFFFF);
		d.wrapped(Component.translatable("event.lockout.ad_break.d" + which), x + 76, y + 36, 0.85F, w - 84, 0xFFFFF4DC, false);
		int skip = (int) Math.ceil((spot.getIntOr("skip", 100) - age) / 20), free = (int) Math.ceil((spot.getIntOr("ticks", 190) - age) / 20);
		d.rect(x, y + h - 16, w, 16, 0xE0101217);
		d.fitted(Component.translatable("event.lockout.ad_break.free", Math.max(0, free)), x + 5, y + h - 11, 0.8F, w / 2 - 8, Style.WARM);
		Component button = skip > 0 ? Component.translatable("event.lockout.ad_break.wait", skip) : Component.translatable("event.lockout.ad_break.skip", sneak);
		float bw = w / 2 - 6;
		d.rect(x + w - bw - 3, y + h - 14, bw, 12, skip > 0 ? 0xFF33363F : 0xFFF4EFE3);
		d.fittedCentered(button, x + w - bw / 2 - 3, y + h - 11, 0.8F, bw - 6, skip > 0 ? Style.MUTED : 0xFF101217);
	}

	private static void connection(Draw d, float now) {
		float age = now - lagSince;
		boolean bad = age >= 0 && age < lagTicks;
		// Bars of the connection, top right.
		float x = d.width() - 24;
		for (int i = 0; i < 5; i++) d.rect(x + i * 3.6F, 16 - i * 2, 2.6F, 3 + i * 2, bad ? i == 0 ? Style.BAD : 0x60FFFFFF : i < 2 + (int) (Util.getMillis() / 700 % 3) ? 0xFFFFC83D : 0x60FFFFFF);
		d.right(Component.literal((bad ? 9999 : 340 + (int) (Util.getMillis() / 300 % 7) * 61) + " ms"), x - 4, 10, 0.8F, bad ? Style.BAD : Style.GOLD);
		if (!bad) return;
		d.rect(0, 0, d.width(), d.height(), 0x50101217);
		d.centeredShadowed(Component.translatable("event.lockout.lag.lost"), d.width() / 2F, d.height() * 0.36F, 1.5F, 0xFFFFFFFF);
		d.centeredShadowed(Component.translatable("event.lockout.lag.wait"), d.width() / 2F, d.height() * 0.36F + 17, 0.9F, Style.MUTED);
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			float lit = 1 - (float) ((i - now * 0.6 % 8 + 8) % 8) / 8;
			d.rect((float) (d.width() / 2F + Math.sin(a) * 10 - 1.5), (float) (d.height() * 0.36F + 44 - Math.cos(a) * 10 - 1.5), 3, 3, Style.alpha(0xFFFFFFFF, 0.2F + 0.8F * lit));
		}
	}
}
