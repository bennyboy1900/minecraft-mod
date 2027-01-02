package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Hero;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Webs, rays, small things that fly, waves in the ground: whatever heroes leave in the world. */
final class HeroEffects {
	private record Web(int by, int other, String kind, Vec3 at, float since, float until) {
	}

	private record Beam(int by, String kind, Vec3 at, float since, float until) {
	}

	private static final class Fly {
		String kind;
		Vec3 before, at, way;
		float seen, since;
	}

	private record Cover(int other, String kind, float since, float until) {
	}

	private record Burst(String kind, Vec3 at, float size, float yaw, float since) {
	}

	private record Wave(Vec3 at, float far, float high, float since) {
	}

	private record Echo(HeroView.Figure figure, Vec3 at, float yaw, float[] pose, float from, float to, float since) {
	}

	private record Star(Vec3 at, List<Vec3> ends, int by, float since, float until) {
	}

	private record Cone(Vec3 at, Vec3 way, String kind, float since) {
	}

	private record Claw(int by, int step, float since) {
	}

	private static final int LIGHT = LightCoordsUtil.FULL_BRIGHT, WEB = 0xFFE9EEF2, BLACK = 0xFF14141C;
	private static final Identifier BEAM = Identifier.withDefaultNamespace("textures/entity/beacon/beacon_beam.png");
	private static final Map<String, Web> WEBS = new HashMap<>();
	private static final Map<String, Beam> BEAMS = new HashMap<>();
	private static final Map<Integer, Fly> FLIES = new HashMap<>();
	private static final Map<String, Cover> COVERS = new HashMap<>();
	/** A web nobody holds any more: it still hangs on its place and falls down. */
	private record Loose(Vec3 hand, Vec3 at, Vec3 way, float since) {
	}

	/** The moment a blow arrives. */
	private record Impact(Vec3 at, float size, int color, float turn, float since) {
	}

	private static final List<Impact> IMPACTS = new ArrayList<>();
	private static final List<Loose> LOOSE = new ArrayList<>();
	private static final List<Burst> BURSTS = new ArrayList<>();
	private static final List<Wave> WAVES = new ArrayList<>();
	private static final List<Echo> ECHOES = new ArrayList<>();
	private static final List<Star> STARS = new ArrayList<>();
	private static final List<Cone> CONES = new ArrayList<>();
	private static final List<Claw> CLAWS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static Vec3 shadow;
	private static float shadowWide, shadowSeen = -100;
	private static int gather = -1;
	private static float space = -100, spaceUntil = -100;
	private static float gatherUntil = -100;

	private HeroEffects() {
	}

	static void clear() {
		WEBS.clear();
		LOOSE.clear();
		IMPACTS.clear();
		BEAMS.clear();
		FLIES.clear();
		COVERS.clear();
		BURSTS.clear();
		WAVES.clear();
		ECHOES.clear();
		STARS.clear();
		CONES.clear();
		CLAWS.clear();
		HeroCrowd.clear();
		shadowSeen = gatherUntil = spaceUntil = -100;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		int id = tag.getIntOr("entity", -1), other = tag.getIntOr("other", -1), ticks = tag.getIntOr("ticks", 0);
		String kind = tag.getStringOr("kind", "");
		Vec3 way = new Vec3(tag.getDoubleOr("dx", 0), tag.getDoubleOr("dy", 0), tag.getDoubleOr("dz", 0));
		var own = Minecraft.getInstance().player;
		switch (what) {
			case "hero_web" -> {
				String key = id + kind + other + (kind.equals("hang") ? at.toString() : "");
				if (ticks <= 0) WEBS.remove(key);
				else WEBS.put(key, new Web(id, other, kind, at, now, now + ticks));
			}
			case "hero_beam" -> {
				if (ticks <= 0) BEAMS.remove(id + kind);
				else BEAMS.put(id + kind, new Beam(id, kind, at, now, now + ticks));
			}
			case "hero_fly" -> {
				int n = tag.getIntOr("n", 0);
				if (tag.getBooleanOr("over", false)) {
					FLIES.remove(n);
					return true;
				}
				Fly f = FLIES.computeIfAbsent(n, i -> new Fly());
				if (f.at == null) {
					f.before = at;
					f.since = now;
				} else f.before = place(f, now);
				f.kind = kind;
				f.at = at;
				f.way = way;
				f.seen = now;
			}
			case "hero_cover" -> {
				String key = other + kind;
				Cover old = COVERS.get(key);
				if (ticks <= 0) COVERS.remove(key);
				else COVERS.put(key, new Cover(other, kind, old == null ? now : old.since, now + ticks));
			}
			case "hero_burst" -> burst(new Burst(kind, at, tag.getFloatOr("size", 1), tag.getFloatOr("yaw", 0), now));
			case "hero_wave" -> WAVES.add(new Wave(at, tag.getFloatOr("far", 6), tag.getFloatOr("high", 0.6F), now));
			case "hero_quake" -> {
				double far = own.position().distanceTo(at), reach = 30 + 14 * tag.getDoubleOr("hard", 0.5);
				// What is not hard is only to be seen and heard.
				double hard = tag.getDoubleOr("hard", 0.5);
				if (far < reach && hard >= 0.5) EventCamera.tremble((float) (hard * (1 - far / reach)));
			}
			case "hero_echo" -> {
				HeroView.Figure f = HeroView.of(id);
				Entity e = own.level().getEntity(id);
				if (f == null || e == null || f.shown == null) return true;
				ECHOES.add(new Echo(f, at, e.getVisualRotationYInDegrees(), f.shown.clone(), tag.getFloatOr("from", 1), tag.getFloatOr("to", 1), now));
				if (e == own) HeroCamera.lift(0.6F);
			}
			case "hero_star" -> {
				List<Vec3> ends = new ArrayList<>();
				tag.getListOrEmpty("ends").forEach(t -> {
					if (t instanceof CompoundTag c) ends.add(EventView.point(c));
				});
				STARS.add(new Star(at, ends, id, now, now + ticks));
			}
			case "hero_cone" -> {
				CONES.add(new Cone(at, way.normalize(), kind, now));
				if (own.position().distanceTo(at) < 14) EventCamera.tremble(kind.equals("ice") ? 0 : 0.7F);
			}
			case "hero_claw" -> CLAWS.add(new Claw(id, tag.getIntOr("step", 0), now));
			case "hero_gather" -> {
				gather = id;
				gatherUntil = now + ticks;
			}
			case "hero_space" -> {
				space = now;
				spaceUntil = now + ticks;
			}
			case "hero_shadow" -> {
				shadow = at;
				shadowWide = tag.getFloatOr("r", 9);
				shadowSeen = now;
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void loose(HeroView.Figure f, Vec3 anchor, float now) {
		Entity e = Minecraft.getInstance().level.getEntity(f.entity);
		if (e != null && now - f.modeSince < 200) LOOSE.add(new Loose(HeroView.hand(e, HeroMotion.left(f), 1), anchor, f.way, now));
	}

	/** The lower end flies on a little and then everything sinks. */
	private static void slack(PoseStack.Pose p, VertexConsumer b, Loose l, float now) {
		float age = now - l.since, t = age / 11;
		if (t >= 1) return;
		Vec3 end = l.hand.add(l.way.scale(2.2 * Style.easeOut(t))).add(0, -0.02 * age * age, 0), middle = l.hand.lerp(l.at, 0.5).add(0, -0.03 * age * age, 0);
		Vector3f before = px(end);
		for (int i = 1; i <= 16; i++) {
			double k = i / 16.0;
			Vec3 at = end.scale((1 - k) * (1 - k)).add(middle.scale(2 * k * (1 - k))).add(l.at.scale(k * k));
			at = at.add(Math.sin(i * 1.3 + age * 0.7) * 0.14 * t, 0, Math.cos(i * 1.1 + age * 0.6) * 0.14 * t);
			Vector3f next = px(at);
			HeroProps.rod(p, b, before, next, 0.5F * (1 - t) * near(at), WEB, LIGHT);
			before = next;
		}
	}

	static void impact(HeroView.Figure f, int other, int ticks, float now) {
		ClientLevel level = Minecraft.getInstance().level;
		Entity by = level.getEntity(f.entity), e = level.getEntity(other);
		if (e == null || by == null) return;
		Vec3 middle = e.getBoundingBox().getCenter(), to = by.getEyePosition().subtract(middle);
		Vec3 at = middle.add(to.normalize().scale(Math.min(to.length() * 0.5, e.getBbWidth() * 0.6)));
		IMPACTS.add(new Impact(at, 0.42F + 0.17F * Math.min(5, ticks), shine(f.hero), RANDOM.nextFloat() * 6, now));
		spray(ParticleTypes.CRIT, at, 4 + ticks * 3, 0.1, 0.45);
	}

	/** The colour of what a hero leaves in the air. */
	private static int shine(Hero hero) {
		return switch (hero) {
			case SPIDER -> 0xFFFF5548;
			case IRON -> 0xFF6CD2FF;
			case HULK -> 0xFF7CE04A;
			case FLASH -> 0xFFFFC030;
			case BATMAN -> 0xFF8C9CC8;
			case SUPERMAN -> 0xFF6AA0FF;
			case ANT -> 0xFFFF7848;
			case VENOM -> 0xFFB9A8E8;
		};
	}

	/** Lines that run out of the point where it hit, and a ring around it. */
	private static void impacts(World3D.Lights l, Vec3 camera, float now) {
		for (Impact i : IMPACTS) {
			float t = (now - i.since) / 7;
			if (t < 0 || t >= 1) continue;
			Vec3 look = camera.subtract(i.at).normalize(), side = look.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
			Vec3 up = side.cross(look);
			double out = Style.easeOut(Math.min(1, t * 1.5F)), s = i.size;
			for (int n = 0; n < 9; n++) {
				double a = i.turn + n * Math.PI * 2 / 9 + (n % 3) * 0.12, far = s * (n % 2 == 0 ? 2.1 : 1.35);
				Vec3 dir = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
				World3D.ray(l, camera, i.at.add(dir.scale(far * (0.15 + 0.7 * out))), i.at.add(dir.scale(far * (0.35 + 0.75 * out))), 0.085 * s * (1 - t), Style.alpha(0xFFFFFFFF, 1 - t), Style.alpha(i.color, 0.8F * (1 - t)));
			}
			if (i.size < 0.75F) continue;
			double r0 = s * (0.3 + 1.1 * out), r1 = r0 + 0.2 * s * (1 - t);
			int in = Style.alpha(i.color, 0), edge = Style.alpha(Style.mix(i.color, 0xFFFFFFFF, 0.4F), 0.75F * (1 - t));
			for (int n = 0; n < 24; n++) {
				double a = n * Math.PI / 12, b = a + Math.PI / 12;
				Vec3 u = side.scale(Math.cos(a)).add(up.scale(Math.sin(a))), v = side.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
				l.quad(i.at.add(u.scale(r1)), i.at.add(v.scale(r1)), i.at.add(v.scale(r0)), i.at.add(u.scale(r0)), edge, in);
			}
		}
	}

	/** The way of the hand or the foot that strikes, as a ribbon that fades. */
	private static void swoosh(World3D.Lights l, Vec3 camera, HeroView.Figure f, boolean own, float now) {
		if (f.act.startsWith("venom_") && f.act.length() == 7 || f.act.startsWith("flurry") || f.slimy(now) || f.swarms(now)) return;
		HeroPose.Clip clip = HeroPose.clip(f.act);
		float age = f.age(now);
		if (clip == null || age < 0 || now > f.actSince + f.actTicks) return;
		int color = shine(f.hero);
		for (float[] blow : clip.blows()) {
			float from = Math.max(blow[0], age - 4), to = Math.min(age, blow[1] + 0.5F), left = 1 - (age - blow[1]) / 4;
			if (to - from < 0.1F || left <= 0) continue;
			int parts = 12, limb = (int) blow[2];
			Vec3[] before = null;
			for (int i = 0; i <= parts; i++) {
				float at = Mth.lerp(i / (float) parts, from, to), k = i / (float) parts * Math.min(1, left);
				Vec3[] tip = own ? HeroArms.tip(clip, f, at, limb) : HeroView.tip(clip, f, at, limb, now);
				if (tip == null) break;
				if (before != null) {
					Vec3 a = before[0].lerp(before[1], 0.22), b = tip[0].lerp(tip[1], 0.22);
					l.quad(before[0], tip[0], tip[1], before[1], Style.alpha(color, 0.6F * k * k), Style.alpha(color, 0));
					l.quad(before[0], tip[0], b, a, Style.alpha(0xFFFFFFFF, 0.75F * k * k), Style.alpha(color, 0.1F * k));
				}
				before = tip;
			}
		}
	}

	private static Vec3 place(Fly f, float now) {
		return f.before.lerp(f.at, Math.clamp((now - f.seen) / 1.05, 0, 1));
	}

	private static void spray(ParticleOptions type, Vec3 at, int n, double wide, double fast) {
		ClientLevel level = Minecraft.getInstance().level;
		for (int i = 0; i < n; i++) level.addAlwaysVisibleParticle(type, true, at.x + RANDOM.nextGaussian() * wide, at.y + RANDOM.nextGaussian() * wide, at.z + RANDOM.nextGaussian() * wide, RANDOM.nextGaussian() * fast, RANDOM.nextGaussian() * fast, RANDOM.nextGaussian() * fast);
	}

	/** Dust of whatever the body lands on. */
	static void landed(HeroView.Figure f, Entity e, float now) {
		if (!f.awake(now) || f.landHard < 0.35F) return;
		BlockState state = e.level().getBlockState(BlockPos.containing(e.getX(), e.getY() - 0.3, e.getZ()));
		int n = (int) (12 + 26 * f.landHard * Math.max(1, f.scale));
		for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * i / n, r = 0.4 * f.scale;
			e.level().addParticle(state.isAir() ? ParticleTypes.POOF : new BlockParticleOption(ParticleTypes.BLOCK, state), e.getX() + Math.cos(a) * r, e.getY() + 0.1, e.getZ() + Math.sin(a) * r, Math.cos(a) * 0.25, 0.12, Math.sin(a) * 0.25);
			if (i % 3 == 0) e.level().addParticle(ParticleTypes.POOF, e.getX() + Math.cos(a) * r, e.getY() + 0.1, e.getZ() + Math.sin(a) * r, Math.cos(a) * 0.14 * f.scale, 0.02, Math.sin(a) * 0.14 * f.scale);
		}
		if (e == Minecraft.getInstance().player && f.landHard > 0.7F) EventCamera.tremble(0.35F * f.landHard * Math.min(2, f.scale));
	}

	private static void burst(Burst b) {
		BURSTS.add(b);
		float s = b.size;
		var own = Minecraft.getInstance().player;
		double far = own.position().distanceTo(b.at);
		switch (b.kind) {
			case "web" -> spray(ParticleTypes.WHITE_ASH, b.at, (int) (14 * s), 0.3 * s, 0.05);
			case "sonic" -> {
				spray(ParticleTypes.CLOUD, b.at, 6, 0.4 * s, 0.16);
				if (far < 12) EventCamera.tremble(0.5F);
			}
			case "firework" -> {
				for (int i = 0; i < 90; i++) {
					Vec3 v = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).normalize().scale(0.35 + RANDOM.nextDouble() * 0.2);
					own.level().addAlwaysVisibleParticle(ParticleTypes.FIREWORK, true, b.at.x, b.at.y, b.at.z, v.x * s, v.y * s, v.z * s);
				}
				spray(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), b.at, 1, 0, 0);
			}
			case "rage" -> spray(ParticleTypes.ANGRY_VILLAGER, b.at, 4, 0.6, 0);
			case "spark", "bill" -> spray(ParticleTypes.ELECTRIC_SPARK, b.at, (int) (18 * s), 0.3 * s, 0.5);
			case "smoke" -> {
				for (int i = 0; i < 26 * s; i++) own.level().addAlwaysVisibleParticle(i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE, true, b.at.x + RANDOM.nextGaussian() * s * 0.6, b.at.y + RANDOM.nextDouble() * s * 0.5, b.at.z + RANDOM.nextGaussian() * s * 0.6, RANDOM.nextGaussian() * 0.02, 0.01, RANDOM.nextGaussian() * 0.02);
			}
			case "slime" -> {
				spray(ParticleTypes.SQUID_INK, b.at, (int) (24 * s), 0.35 * s, 0.22);
				if (far < 14) EventCamera.tremble(0.4F);
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level, float now) {
		WEBS.values().removeIf(w -> now > w.until);
		LOOSE.removeIf(l -> now > l.since + 11);
		IMPACTS.removeIf(i -> now > i.since + 7);
		BEAMS.values().removeIf(b -> now > b.until);
		FLIES.values().removeIf(f -> now > f.seen + 60);
		COVERS.values().removeIf(c -> now > c.until || level.getEntity(c.other) == null);
		BURSTS.removeIf(b -> now > b.since + 26);
		WAVES.removeIf(w -> now > w.since + w.far / 0.8F + 5);
		ECHOES.removeIf(e -> now > e.since + 12);
		STARS.removeIf(s -> now > s.until);
		CONES.removeIf(c -> now > c.since + 24);
		CLAWS.removeIf(c -> now > c.since + 8);
		for (HeroView.Figure f : HeroView.figures()) {
			Entity e = level.getEntity(f.entity);
			if (e == null) continue;
			if (f.awake(now)) around(f, e, level, now);
			else if (f.gone < 0 && now > f.since) comes(f, e, level, now);
			HeroCrowd.tick(f, e, level, now);
		}
		for (Fly f : FLIES.values()) {
			Vec3 at = f.at;
			if (f.kind.equals("missile")) {
				Vec3 back = at.subtract(f.way.normalize().scale(0.35));
				level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, back.x, back.y, back.z, 0, 0.01, 0);
				level.addAlwaysVisibleParticle(ParticleTypes.FLAME, true, back.x, back.y, back.z, -f.way.x * 0.1, -f.way.y * 0.1, -f.way.z * 0.1);
			}
			if (f.kind.equals("charge") && RANDOM.nextInt(4) == 0) level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.1, at.z, 0, 0.05, 0);
		}
		for (Beam b : BEAMS.values()) {
			Vec3[] line = line(b, 1, now);
			if (line == null) continue;
			boolean chest = b.kind.equals("chest"), eyes = b.kind.equals("eyes");
			spray(eyes ? ParticleTypes.FLAME : ParticleTypes.ELECTRIC_SPARK, line[1], chest ? 9 : 3, chest ? 0.35 : 0.1, 0.12);
			if (chest || eyes) spray(ParticleTypes.LAVA, line[1], chest ? 2 : RANDOM.nextInt(2), 0.2, 0);
		}
		for (Cone c : CONES) if (c.kind.equals("ice") && now < c.since + 20) for (int i = 0; i < 26; i++) {
			Vec3 v = c.way.add(RANDOM.nextGaussian() * 0.2, RANDOM.nextGaussian() * 0.16, RANDOM.nextGaussian() * 0.2).scale(0.7 + RANDOM.nextDouble() * 0.5);
			level.addAlwaysVisibleParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SNOWFLAKE, true, c.at.x, c.at.y, c.at.z, v.x, v.y, v.z);
		}
		if (now < gatherUntil && level.getEntity(gather) instanceof Entity e) {
			Vec3 chest = e.position().add(0, 1.25, 0);
			for (int i = 0; i < 9; i++) {
				Vec3 off = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).normalize().scale(2.4 + RANDOM.nextDouble() * 1.6), at = chest.add(off);
				level.addAlwaysVisibleParticle(ParticleTypes.ELECTRIC_SPARK, true, at.x, at.y, at.z, -off.x * 0.8, -off.y * 0.8, -off.z * 0.8);
				if (i % 4 == 0) level.addAlwaysVisibleParticle(ParticleTypes.END_ROD, true, at.x, at.y, at.z, -off.x * 0.07, -off.y * 0.07, -off.z * 0.07);
			}
		}
	}

	/** While the new skin grows. */
	private static void comes(HeroView.Figure f, Entity e, ClientLevel level, float now) {
		float t = f.grown(now);
		Vec3 at = e.position();
		double a = RANDOM.nextDouble() * Math.PI * 2, y = RANDOM.nextDouble() * 1.8;
		switch (f.hero) {
			case SPIDER -> {
				for (int i = 0; i < 2; i++) level.addParticle(ParticleTypes.WHITE_ASH, at.x + Math.cos(a) * 0.5, at.y + y, at.z + Math.sin(a) * 0.5, 0, 0.02, 0);
			}
			case IRON -> {
				if (RANDOM.nextInt(2) == 0) level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x + Math.cos(a) * 0.4, at.y + y, at.z + Math.sin(a) * 0.4, Math.cos(a) * 0.4, 0.2, Math.sin(a) * 0.4);
			}
			case HULK -> {
				BlockState under = level.getBlockState(e.blockPosition().below());
				if (!under.isAir()) for (int i = 0; i < 4 * t; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x + Math.cos(a + i) * 0.8, at.y + 0.1, at.z + Math.sin(a + i) * 0.8, 0, 0.25 * t, 0);
			}
			case FLASH -> {
				for (int i = 0; i < 4; i++) level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x + Math.cos(a + i) * 0.7, at.y + y, at.z + Math.sin(a + i) * 0.7, -Math.sin(a + i) * 0.9, 0, Math.cos(a + i) * 0.9);
			}
			case BATMAN -> level.addParticle(ParticleTypes.LARGE_SMOKE, at.x + Math.cos(a) * 0.7, at.y + 2 - 1.8 * t, at.z + Math.sin(a) * 0.7, 0, -0.04, 0);
			case SUPERMAN -> level.addParticle(ParticleTypes.END_ROD, at.x + Math.cos(a) * 0.8, at.y + y * 0.6, at.z + Math.sin(a) * 0.8, 0, 0.12, 0);
			case ANT -> level.addParticle(ParticleTypes.CRIT, at.x + Math.cos(a) * 0.6, at.y + y, at.z + Math.sin(a) * 0.6, -Math.cos(a) * 0.3, 0, -Math.sin(a) * 0.3);
			default -> level.addParticle(ParticleTypes.SQUID_INK, at.x + Math.cos(a) * 0.9, at.y + 0.1, at.z + Math.sin(a) * 0.9, -Math.cos(a) * 0.05, 0.12, -Math.sin(a) * 0.05);
		}
	}

	/** What follows a hero all the time. */
	private static void around(HeroView.Figure f, Entity e, ClientLevel level, float now) {
		Vec3 at = e.position(), back = f.way.scale(-1);
		double fast = f.way.length();
		boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		switch (f.hero) {
			case IRON -> {
				if (f.flies() && !own) {
					Vec3 down = fast > 0.5 ? back.normalize().scale(0.4) : new Vec3(0, -0.3, 0);
					for (int i = 0; i < 3; i++) level.addAlwaysVisibleParticle(i == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.SMALL_FLAME, true, at.x + RANDOM.nextGaussian() * 0.15, at.y + 0.2, at.z + RANDOM.nextGaussian() * 0.15, down.x, down.y, down.z);
				}
			}
			case SUPERMAN -> {
				if (f.flies() && fast > 1 && !own) for (int i = 0; i < 2; i++) level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, at.x + RANDOM.nextGaussian() * 0.3, at.y + 0.7, at.z + RANDOM.nextGaussian() * 0.3, 0, 0, 0);
			}
			case FLASH -> {
				if (fast > 0.35) for (int i = 0; i < 3; i++) level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x + RANDOM.nextGaussian() * 0.3, at.y + RANDOM.nextDouble() * 1.7, at.z + RANDOM.nextGaussian() * 0.3, back.x * 0.6, 0.1, back.z * 0.6);
			}
			case HULK -> {
				if (f.ground && fast > 0.2 && Mth.floor(f.phase / Math.PI) != Mth.floor(f.phaseBefore / Math.PI)) {
					BlockState under = level.getBlockState(BlockPos.containing(at.x, at.y - 0.3, at.z));
					if (!under.isAir()) for (int i = 0; i < 9; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x + RANDOM.nextGaussian() * 0.5, at.y + 0.1, at.z + RANDOM.nextGaussian() * 0.5, 0, 0.2, 0);
				}
			}
			case VENOM -> {
				if (RANDOM.nextInt(5) == 0 && !f.slimy(now)) level.addParticle(ParticleTypes.FALLING_OBSIDIAN_TEAR, at.x + RANDOM.nextGaussian() * 0.35, at.y + RANDOM.nextDouble() * 1.9, at.z + RANDOM.nextGaussian() * 0.35, 0, 0, 0);
			}
			case BATMAN -> {
				// Around the own head the smoke would only be a wall.
				if (now < f.nightUntil && (!own || HeroCamera.filming())) for (int i = 0; i < 3; i++) level.addParticle(ParticleTypes.LARGE_SMOKE, at.x + RANDOM.nextGaussian() * 0.5, at.y + RANDOM.nextDouble() * 1.4, at.z + RANDOM.nextGaussian() * 0.5, 0, 0.01, 0);
			}
			default -> {
			}
		}
		if (now < f.fireUntil) for (int i = 0; i < 16; i++) level.addAlwaysVisibleParticle(i % 4 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, true, at.x + RANDOM.nextGaussian() * 0.8, at.y + 1 + RANDOM.nextGaussian(), at.z + RANDOM.nextGaussian() * 0.8, back.x * 0.3, back.y * 0.3, back.z * 0.3);
	}

	// ------------------------------------------------------------------ every frame

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !HeroView.any()) return;
		if (now < spaceUntil) space(pose, out, camera, now);
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			for (Web w : WEBS.values()) web(p, b, w, level, now, partial, camera);
			for (HeroView.Figure f : HeroView.figures()) if (f.mode.equals("swing") && f.anchor != null && level.getEntity(f.entity) instanceof Entity e) swingWeb(p, b, HeroView.hand(e, HeroMotion.left(f), partial), f.anchor, now - f.modeSince);
			for (Loose l : LOOSE) slack(p, b, l, now);
			for (Star s : STARS) for (int i = 0; i < s.ends.size(); i++) {
				thread(p, b, s.at, s.ends.get(i), now - s.since - i * 0.8F, 0.04, WEB, 0.4);
				if (i > 0 && now - s.since > 9) for (double k : new double[]{0.18, 0.34, 0.52}) thread(p, b, s.at.lerp(s.ends.get(i - 1), k), s.at.lerp(s.ends.get(i), k), now - s.since - 8 - i, 0.022, WEB, 0.12);
			}
			for (Fly f : FLIES.values()) fly(p, b, f, now, camera);
			for (Cover c : COVERS.values()) if (level.getEntity(c.other) instanceof Entity e) cover(p, b, c, e, now, partial);
			for (Burst t : BURSTS) if (t.kind.equals("slime") || t.kind.equals("web")) drops(p, b, t, now);
			for (Claw c : CLAWS) if (level.getEntity(c.by) instanceof Entity e) claw(p, b, c, e, now, partial);
			HeroCrowd.solid(p, b, camera, level, now, partial);
		});
		for (Beam b : BEAMS.values()) beam(pose, out, b, partial, now);
		pose.popPose();
		lights(pose, out, camera, now, partial, level);
		for (Wave w : WAVES) wave(pose, out, camera, w, level, now);
		for (Echo e : ECHOES) echo(pose, out, camera, e, now);
		for (HeroView.Figure f : HeroView.figures()) {
			if (f.ghosts.size() > 1) shades(pose, out, camera, f, now);
		}
		for (Cover c : COVERS.values()) if (c.kind.equals("ice") && level.getEntity(c.other) instanceof Entity e) ice(pose, out, camera, e, now - c.since, c.until - now, partial);
	}

	/** So high up the sky is black. Below the horizon the blue of the world still shines. */
	private static void space(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		float in = Style.easeInOut((now - space) / 14) * Style.easeInOut((spaceUntil - now) / 8);
		double r = 110;
		out.order(-1).submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, b) -> {
			int rows = 14, columns = 28;
			for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
				double[] v = {-0.5 + 2.07 * i / rows, -0.5 + 2.07 * (i + 1) / rows};
				double[] u = {Math.PI * 2 * k / columns, Math.PI * 2 * (k + 1) / columns};
				int[][] corners = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
				for (int[] c : corners) {
					double a = v[c[0]];
					float dark = Style.easeInOut((float) ((a + 0.5) / 0.75));
					int color = Style.mix(0xFF3A78D8, 0xFF020208, Style.easeInOut((float) ((a + 0.35) / 0.8)));
					b.addVertex(p, (float) (Math.cos(a) * Math.sin(u[c[1]]) * r), (float) (Math.sin(a) * r), (float) (Math.cos(a) * Math.cos(u[c[1]]) * r)).setColor(Style.alpha(color, dark * in));
				}
			}
		});
		World3D.lights(pose, out, camera, l -> {
			RandomSource stars = RandomSource.create(77);
			for (int i = 0; i < 420; i++) {
				double a = -0.15 + stars.nextDouble() * 1.7, u = stars.nextDouble() * Math.PI * 2, size = 0.16 + stars.nextDouble() * stars.nextDouble() * 0.55;
				float shine = in * (0.55F + 0.45F * Mth.sin(now * 0.2F + i)) * (float) Math.clamp((a + 0.15) * 4, 0, 1);
				Vec3 way = new Vec3(Math.cos(a) * Math.sin(u), Math.sin(a), Math.cos(a) * Math.cos(u)), side = way.cross(new Vec3(0, 1, 0)).normalize().scale(size), up = side.cross(way), at = camera.add(way.scale(r * 0.96));
				int color = Style.alpha(i % 7 == 0 ? 0xFFFFD8A8 : i % 5 == 0 ? 0xFFA8C8FF : 0xFFFFFFFF, shine);
				l.quad(at.add(side).add(up), at.add(side).subtract(up), at.subtract(side).subtract(up), at.subtract(side).add(up), color, color);
			}
		});
	}

	// ------------------------------------------------------------------ threads

	/** Right in front of the eyes even a thread would be a beam. */
	private static float near(Vec3 at) {
		return (float) Math.clamp(at.distanceTo(Minecraft.getInstance().gameRenderer.mainCamera().position()) / 5, 0.12, 1);
	}

	private static Vector3f px(Vec3 v) {
		return new Vector3f((float) (v.x * 16), (float) (v.y * 16), (float) (v.z * 16));
	}

	/** Shoots out of the hand, swings like rubber and comes to rest. */
	private static void thread(PoseStack.Pose p, VertexConsumer b, Vec3 from, Vec3 to, float age, double thick, int color, double slack) {
		if (age < 0) return;
		Vec3 way = to.subtract(from);
		double long_ = way.length();
		if (long_ < 0.05) return;
		double grown = Math.min(1, (age + 0.6) / Math.max(1.5, long_ / 11));
		Vec3 side = way.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(way).normalize();
		int parts = (int) Math.clamp(long_ * 1.3, 4, 26);
		double swing = slack * Math.exp(-age * 0.16) * Math.sin(age * 1.5) * Math.min(1, long_ / 6), curl = slack * Math.max(0, 1 - age / 5);
		Vector3f before = px(from);
		for (int i = 1; i <= parts; i++) {
			double s = i / (double) parts * grown, bow = Math.sin(Math.PI * i / parts);
			Vec3 at = from.add(way.scale(s)).add(up.scale(bow * swing)).add(side.scale(Math.sin(i * 1.9 + age) * curl * bow * 0.4)).add(0, -bow * slack * 0.15, 0);
			Vector3f next = px(at);
			HeroProps.rod(p, b, before, next, (float) (thick * 16) * near(at), slack > 0.2 && i % 2 == 1 ? Style.mix(color, 0xFF8A949C, 0.25F) : color, LIGHT);
			before = next;
		}
	}

	/** The one that carries somebody: tight after a moment, with a little star where it sticks. */
	private static void swingWeb(PoseStack.Pose p, VertexConsumer b, Vec3 hand, Vec3 to, float age) {
		thread(p, b, hand, to, age, 0.03, WEB, age > 5 ? 0 : 0.35);
		if (age < 2) return;
		Vec3 way = to.subtract(hand).normalize(), side = way.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(way);
		double r = 0.55 * Style.easeOut(Math.min(1, (age - 2) / 3));
		for (int i = 0; i < 6; i++) {
			double a = i * Math.PI / 3;
			HeroProps.rod(p, b, px(to.subtract(way.scale(0.4))), px(to.add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r))), 0.3F, WEB, LIGHT);
		}
	}

	private static Vec3 middle(Entity e, float partial) {
		return e.getPosition(partial).add(0, e.getBbHeight() * 0.55, 0);
	}

	private static void web(PoseStack.Pose p, VertexConsumer b, Web w, ClientLevel level, float now, float partial, Vec3 camera) {
		Entity by = level.getEntity(w.by), other = w.other < 0 ? null : level.getEntity(w.other);
		float age = now - w.since;
		if (w.kind.startsWith("tentacle")) {
			if (by != null) tentacle(p, b, by, w.kind.charAt(8) - '0', other == null ? w.at : middle(other, partial), age, w.until - now, now, partial);
			return;
		}
		if (w.kind.equals("hang") || w.kind.equals("ceiling")) {
			if (other == null) return;
			thread(p, b, w.at, other.getPosition(partial).add(0, other.getBbHeight() * (w.kind.equals("hang") ? 0.95 : 0.1), 0), age, 0.045, WEB, 0.3);
			return;
		}
		if (by == null) return;
		boolean cable = w.kind.equals("cable");
		Vec3 to = other == null ? w.at : middle(other, partial), hand = HeroView.hand(by, false, partial);
		thread(p, b, hand, to, age, cable ? 0.022 : 0.045, cable ? 0xFF2A2D36 : WEB, cable ? 0.12 : 0.55);
		if (cable) {
			// The hook at the end with its three claws.
			Vector3f at = px(to);
			for (int i = 0; i < 3; i++) HeroProps.rod(p, b, at, new Vector3f(at).add(Mth.cos(i * 2.1F) * 3, 2, Mth.sin(i * 2.1F) * 3), 0.5F, 0xFF8A93A6, LIGHT);
		} else if (other == null) for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			thread(p, b, to, to.add(Math.cos(a) * 0.5, Math.sin(a * 2) * 0.12, Math.sin(a) * 0.5), age - 2, 0.03, WEB, 0);
		}
	}

	/** Thick at the shoulder, thin at the end, and alive in between. */
	private static void tentacle(PoseStack.Pose p, VertexConsumer b, Entity by, int n, Vec3 to, float age, float left, float now, float partial) {
		float yaw = by.getViewYRot(partial);
		Vec3 side = Vec3.directionFromRotation(0, yaw + 90), ahead = Vec3.directionFromRotation(0, yaw);
		double s = by.getBbHeight() / 1.9, x = (n % 2 == 0 ? -1 : 1) * 0.35, y = n < 2 ? 1.5 : 1.1;
		Vec3 from = by.getPosition(partial).add(side.scale(x * s)).add(0, y * s, 0).subtract(ahead.scale(0.2));
		double grown = Style.easeOut(Math.min(1, age / 5)) * Math.clamp(left / 5, 0, 1);
		Vec3 end = from.lerp(to, grown), bow = from.lerp(end, 0.45).add(side.scale(x * 4.5 * grown)).add(0, (n < 2 ? 2.2 : 0.4) * grown, 0);
		Vector3f before = px(from);
		int parts = 18;
		for (int i = 1; i <= parts; i++) {
			double t = i / (double) parts;
			Vec3 at = from.scale((1 - t) * (1 - t)).add(bow.scale(2 * t * (1 - t))).add(end.scale(t * t));
			at = at.add(side.scale(Math.sin(now * 0.5 + i * 0.7 + n) * 0.16 * Math.sin(Math.PI * t))).add(0, Math.cos(now * 0.43 + i * 0.8 + n * 2) * 0.16 * Math.sin(Math.PI * t), 0);
			Vector3f next = px(at);
			HeroProps.rod(p, b, before, next, (float) (3.4 - 2 * t + 0.35 * Math.sin(now * 0.6 - i * 0.9)), i % 3 == 0 ? 0xFF242838 : BLACK, LIGHT);
			before = next;
		}
		for (int i = 0; i < 5; i++) {
			double a = i * Math.PI * 2 / 5 + now * 0.05;
			Vec3 way = end.subtract(from).normalize(), u = way.cross(new Vec3(0, 1, 0)).normalize(), v = u.cross(way);
			Vec3 finger = end.add(u.scale(Math.cos(a) * 0.4)).add(v.scale(Math.sin(a) * 0.4)), tip = finger.add(way.scale(0.45)).subtract(u.scale(Math.cos(a) * 0.2)).subtract(v.scale(Math.sin(a) * 0.2));
			HeroProps.rod(p, b, px(end), px(finger), 1.1F, BLACK, LIGHT);
			HeroProps.rod(p, b, px(finger), px(tip), 0.6F, 0xFFDDE3EE, LIGHT);
		}
	}

	// ------------------------------------------------------------------ small things that fly

	private static Matrix4f towards(Vec3 at, Vec3 way) {
		Vector3f z = new Vector3f((float) way.x, (float) way.y, (float) way.z);
		if (z.lengthSquared() < 1e-6F) z.set(0, 0, 1);
		z.normalize();
		Vector3f x = Math.abs(z.y) > 0.98F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0).cross(z).normalize(), y = new Vector3f(z).cross(x).normalize();
		Vector3f o = px(at);
		return new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, o.x, o.y, o.z, 1);
	}

	private static void fly(PoseStack.Pose p, VertexConsumer b, Fly f, float now, Vec3 camera) {
		Vec3 at = place(f, now);
		int light = LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(at));
		switch (f.kind) {
			case "missile" -> {
				Matrix4f m = towards(at, f.way).rotateZ(now * 0.7F);
				HeroBody.plate(p, b, m, -0.9F, -0.9F, -3.4F, 0.9F, 0.9F, 2.4F, 0xFFC4C9D2, light);
				HeroBody.plate(p, b, m, -0.65F, -0.65F, 2.4F, 0.65F, 0.65F, 3.8F, 0xFFB8242A, light);
				HeroBody.plate(p, b, m, -1.9F, -0.15F, -3.6F, 1.9F, 0.15F, -1.8F, 0xFF6A6E78, light);
				HeroBody.plate(p, b, m, -0.15F, -1.9F, -3.6F, 0.15F, 1.9F, -1.8F, 0xFF6A6E78, light);
			}
			case "blade" -> HeroProps.blade(p, b, towards(at, f.way).rotateX(1.35F).rotateZ(now * 1.9F), 1.15F, light);
			case "bomb" -> {
				Matrix4f m = towards(at, f.way).rotateX(now * 0.4F);
				HeroBody.plate(p, b, m, -1.8F, -1.8F, -1.8F, 1.8F, 1.8F, 1.8F, 0xFF23262F, light);
				HeroBody.plate(p, b, m, -2.1F, -0.5F, -2.1F, 2.1F, 0.5F, 2.1F, 0xFF5A6070, light);
			}
			case "charge" -> {
				Matrix4f m = new Matrix4f().translation(px(at));
				HeroBody.plate(p, b, m, -3, 0, -2, 3, 1.6F, 2, 0xFF2A2D36, light);
				HeroBody.plate(p, b, m, -0.8F, 1.6F, -0.8F, 0.8F, 2.2F, 0.8F, (int) (now / 4) % 2 == 0 ? 0xFFFF3020 : 0xFF501010, LIGHT);
			}
			case "bats" -> bats(p, b, at, now - f.since, light);
			case "ants" -> HeroCrowd.clump(p, b, at, f.way, now, light);
			default -> {
			}
		}
	}

	/** A cloud of black wings. */
	static void bats(PoseStack.Pose p, VertexConsumer b, Vec3 at, float age, int light) {
		RandomSource r = RandomSource.create(42);
		for (int i = 0; i < 22; i++) {
			double a = r.nextDouble() * Math.PI * 2 + age * (0.18 + r.nextDouble() * 0.2) * (r.nextBoolean() ? 1 : -1), wide = 0.4 + r.nextDouble() * 1.3, y = (r.nextDouble() - 0.5) * 2 + 0.3 * Math.sin(age * 0.3 + i);
			Vec3 spot = at.add(Math.cos(a) * wide, y, Math.sin(a) * wide);
			Matrix4f m = new Matrix4f().translation(px(spot)).rotateY((float) (-a + r.nextFloat()));
			float flap = Mth.sin(age * 1.7F + i * 1.3F) * 0.9F;
			HeroBody.plate(p, b, m, -0.8F, -0.8F, -1.1F, 0.8F, 0.8F, 1.1F, 0xFF20222C, light);
			for (int s = -1; s <= 1; s += 2) {
				Matrix4f wing = new Matrix4f(m).rotateZ(flap * s);
				HeroBody.plate(p, b, wing, Math.min(0, s * 3.6F), -0.1F, -1.2F, Math.max(0, s * 3.6F), 0.1F, 1.2F, 0xFF14151C, light);
				HeroBody.plate(p, b, new Matrix4f(wing).translate(s * 3.6F, 0, 0).rotateZ(flap * 0.7F * s), Math.min(0, s * 2.4F), -0.1F, -0.7F, Math.max(0, s * 2.4F), 0.1F, 0.9F, 0xFF1A1B24, light);
			}
		}
	}

	// ------------------------------------------------------------------ on somebody

	private static void cover(PoseStack.Pose p, VertexConsumer b, Cover c, Entity e, float now, float partial) {
		float age = now - c.since, left = c.until - now, strong = Math.min(1, age / 5) * Math.clamp(left / 5, 0, 1);
		Vec3 at = state(e, now, partial);
		double w = e.getBbWidth() / 2, h = e.getBbHeight();
		RandomSource r = RandomSource.create(e.getId() * 31L);
		switch (c.kind) {
			case "web", "cocoon" -> {
				boolean whole = c.kind.equals("cocoon");
				int rings = whole ? 9 : 5;
				if (whole) {
					// A white bundle that gets tighter from the feet up.
					for (int i = 0; i < rings; i++) {
						double y0 = h * i / rings, y1 = h * (i + 1) / rings, u0 = i / (double) rings, u1 = (i + 1) / (double) rings;
						if (age < i * 1.1) break;
						ring(p, b, at.add(0, y0, 0), at.add(0, y1, 0), (w + 0.12) * bulge(u0), (w + 0.12) * bulge(u1), i % 2 == 0 ? 0xFFDCE2E6 : 0xFFC9D0D6);
					}
				}
				for (int i = 0; i < rings * 2; i++) {
					double y = h * r.nextDouble(), tilt = (r.nextDouble() - 0.5) * h * 0.7, turn = r.nextDouble() * 6.28, wide = (w + 0.14) * (whole ? bulge(y / h) : 1);
					if (age < i * 0.4) break;
					Vector3f before = null;
					for (int k = 0; k <= 10; k++) {
						double a = turn + k * Math.PI / 5;
						Vector3f v = px(at.add(Math.cos(a) * wide * 1.05, Math.clamp(y + Math.sin(a) * tilt, 0, h), Math.sin(a) * wide * 1.05));
						if (before != null) HeroProps.rod(p, b, before, v, 0.42F * strong, WEB, LIGHT);
						before = v;
					}
				}
			}
			case "wall" -> {
				// A shield of slime in front of the arms.
				float yaw = e.getViewYRot(partial);
				Vec3 look = e.getViewVector(partial), side = Vec3.directionFromRotation(0, yaw + 90), up = side.cross(look);
				Vec3 middle = e.getEyePosition(partial).add(look.scale(1.5)).add(0, -0.35, 0);
				boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
				int rows = 7;
				Vector3f[][] g = new Vector3f[rows + 1][13];
				for (int i = 0; i <= rows; i++) for (int k = 0; k <= 12; k++) {
					// Seen from behind there is a hole to look through.
					double a = k * Math.PI / 6, d = (own ? 0.85 + 0.75 * i / rows : 1.55 * i / rows) * strong * (1 + 0.06 * Math.sin(a * 3 + now * 0.3) * i / rows);
					double bend = -0.35 * d * d * 0.5 + 0.06 * Math.sin(now * 0.4 + i + a * 2);
					g[i][k] = px(middle.add(side.scale(Math.cos(a) * d)).add(up.scale(Math.sin(a) * d)).add(look.scale(bend)));
				}
				for (int i = 0; i < rows; i++) for (int k = 0; k < 12; k++) HeroBody.quad(p, b, g[i][k], g[i][k + 1], g[i + 1][k + 1], g[i + 1][k], (i + k + (int) (now / 5)) % 4 == 0 ? 0xFF2A2F42 : BLACK, LIGHT);
				for (int k = 0; k < 12; k += 2) HeroProps.rod(p, b, g[rows][k], new Vector3f(g[rows][k]).add(0, -4 - 3 * Mth.sin(now * 0.1F + k), 0), 0.7F * strong, BLACK, LIGHT);
			}
			case "hands" -> {
				// They come out of the slime, bend over and hold on.
				for (int i = 0; i < 7; i++) {
					double a = i * Math.PI * 2 / 7 + r.nextDouble() * 0.5, grown = Style.easeInOut((float) Math.clamp((age - i * 1.6) / 9, 0, 1)) * Math.clamp(left / 6, 0, 1);
					if (grown <= 0) continue;
					Vec3 foot = at.add(Math.cos(a) * (w + 0.9), -0.1, Math.sin(a) * (w + 0.9)), top = at.add(Math.cos(a) * (w + 1), h * 0.8 + 0.7, Math.sin(a) * (w + 1)), grip = at.add(Math.cos(a) * w * 0.95, h * (0.35 + 0.5 * r.nextDouble()), Math.sin(a) * w * 0.95);
					Vector3f before = px(foot);
					for (int k = 1; k <= 10; k++) {
						double t = k / 10.0 * grown;
						Vec3 v = foot.scale((1 - t) * (1 - t)).add(top.scale(2 * t * (1 - t))).add(grip.scale(t * t)).add(Math.sin(now * 0.4 + k + i) * 0.04, 0, Math.cos(now * 0.37 + k + i) * 0.04);
						Vector3f n = px(v);
						HeroProps.rod(p, b, before, n, (float) (2.6 - 1.4 * k / 10), k % 3 == 0 ? 0xFF242838 : BLACK, LIGHT);
						before = n;
					}
					if (grown > 0.9) for (int k = -1; k <= 1; k++) HeroProps.rod(p, b, before, px(grip.add(-Math.sin(a) * k * 0.22, -0.22, Math.cos(a) * k * 0.22)), 0.6F, 0xFFDDE3EE, LIGHT);
				}
				mouths(p, b, at, w + 2, age, left, now);
			}
			case "ants", "eaten" -> HeroCrowd.on(p, b, e, at, c.kind.equals("eaten"), age, left, now);
			default -> {
			}
		}
	}

	/** Mouths that open around somebody, right out of the ground. */
	private static void mouths(PoseStack.Pose p, VertexConsumer b, Vec3 at, double wide, float age, float left, float now) {
		for (int i = 0; i < 3; i++) {
			double a = i * 2.1 + 0.7;
			float grown = Style.easeInOut((age - 8 - i * 4) / 8) * Math.clamp(left / 6, 0, 1), open = 0.5F + 0.5F * Mth.sin(now * 0.5F + i * 2);
			if (grown <= 0) continue;
			Matrix4f m = new Matrix4f().translation(px(at.add(Math.cos(a) * wide, 0.05, Math.sin(a) * wide))).rotateY((float) (-a - Math.PI / 2)).scale(grown);
			for (int s = -1; s <= 1; s += 2) {
				Matrix4f lip = new Matrix4f(m).rotateX(s * (0.3F + 0.7F * open));
				HeroBody.plate(p, b, lip, -7, 0, -1, 7, 8, 1, BLACK, LIGHT);
				for (int k = -3; k <= 3; k++) HeroProps.spike(p, b, new Matrix4f(lip).translate(k * 1.9F, 7.5F, 0), 0.7F, 2.6F, 0xFFF0ECDA, LIGHT);
			}
			HeroBody.plate(p, b, m, -5, 0, -1.6F, 5, 1.5F, 1.6F, 0xFF7A1424, LIGHT);
		}
	}

	/** Where the picture of somebody is, also when somebody else holds it. */
	private static Vec3 state(Entity e, float now, float partial) {
		HeroView.Grip g = HeroView.GRIPS.get(e.getId());
		Entity by = g == null || g.by() < 0 ? null : Minecraft.getInstance().level.getEntity(g.by());
		if (by == null) return e.getPosition(partial);
		float yaw = by.getViewYRot(partial);
		return by.getPosition(partial).add(Vec3.directionFromRotation(0, yaw + 90).scale(g.r())).add(0, g.u(), 0).add(Vec3.directionFromRotation(0, yaw).scale(g.f()));
	}

	private static double bulge(double t) {
		return 0.62 + 0.45 * Math.sin(Math.PI * Math.clamp(t * 0.9 + 0.08, 0, 1));
	}

	private static void ring(PoseStack.Pose p, VertexConsumer b, Vec3 low, Vec3 high, double r0, double r1, int color) {
		for (int k = 0; k < 8; k++) {
			double a = k * Math.PI / 4, c = a + Math.PI / 4;
			HeroBody.quad(p, b, px(high.add(Math.cos(a) * r1, 0, Math.sin(a) * r1)), px(low.add(Math.cos(a) * r0, 0, Math.sin(a) * r0)), px(low.add(Math.cos(c) * r0, 0, Math.sin(c) * r0)), px(high.add(Math.cos(c) * r1, 0, Math.sin(c) * r1)), k % 2 == 0 ? color : Style.mix(color, 0xFF000000, 0.08F), LIGHT);
		}
	}

	private static void ice(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Entity e, float age, float left, float partial) {
		float grown = Style.easeBack(Math.min(1, age / 6));
		if (left < 3) return;
		Vec3 at = e.getPosition(partial);
		float w = (e.getBbWidth() + 0.35F) * grown, h = (e.getBbHeight() + 0.2F) * grown;
		World3D.block(pose, out, camera, at.add(0, h / 2, 0), "ice", w, h, w, 0, 0);
		RandomSource r = RandomSource.create(e.getId());
		for (int i = 0; i < 7; i++) World3D.block(pose, out, camera, at.add((r.nextDouble() - 0.5) * w * 1.2, r.nextDouble() * h * 0.7, (r.nextDouble() - 0.5) * w * 1.2), i % 2 == 0 ? "packed_ice" : "blue_ice", w * 0.34F, h * 0.4F * grown, w * 0.34F, r.nextFloat() * 90, r.nextFloat() * 50 - 25);
	}

	/** Pieces of web or slime that fly apart in bows. */
	private static void drops(PoseStack.Pose p, VertexConsumer b, Burst t, float now) {
		float age = now - t.since;
		boolean web = t.kind.equals("web");
		if (age > (web ? 12 : 22)) return;
		RandomSource r = RandomSource.create((long) (t.at.x * 1000 + t.at.z * 77));
		for (int i = 0; i < (web ? 9 : 30); i++) {
			Vec3 v = new Vec3(r.nextGaussian(), Math.abs(r.nextGaussian()) * 0.8 + 0.2, r.nextGaussian()).normalize().scale((web ? 0.12 : 0.2) * t.size * (0.5 + r.nextDouble()));
			Vec3 at = t.at.add(v.scale(age * (1 - age * 0.012))).add(0, -0.014 * age * age * (web ? 0.6 : 1), 0), next = at.add(v.scale(web ? 2.4 : 1.6)).add(0, -0.02 * age, 0);
			HeroProps.rod(p, b, px(at), px(next), (web ? 0.5F : 1.5F) * (1 - age / (web ? 12 : 22)), web ? WEB : i % 4 == 0 ? 0xFF2A2F42 : BLACK, LIGHT);
		}
	}

	/** Three cuts through the air. */
	private static void claw(PoseStack.Pose p, VertexConsumer b, Claw c, Entity e, float now, float partial) {
		float t = (now - c.since - 2) / 5;
		if (t < 0 || t > 1) return;
		Vec3 look = e.getViewVector(partial), side = Vec3.directionFromRotation(0, e.getViewYRot(partial) + 90), up = side.cross(look), middle = e.getEyePosition(partial).add(0, -0.3, 0);
		for (int hand = 0; hand < (c.step == 2 ? 2 : 1); hand++) {
			double s = c.step == 1 || hand == 1 ? -1 : 1;
			for (int i = -1; i <= 1; i++) {
				Vector3f before = null;
				for (int k = 0; k <= 9; k++) {
					double u = k / 9.0, a = (u - 0.5) * 2.1, head = Style.easeOut(Math.min(1, t * 1.8F));
					if (u > head || u < head - 0.75 * (1.2 - t)) continue;
					Vec3 at = middle.add(look.scale(2.3 * Math.cos(a) + 0.4)).add(side.scale(-s * 2.2 * Math.sin(a))).add(up.scale((-a * 0.9 + i * 0.3) * (c.step == 2 ? 1.4 : 1)));
					Vector3f v = px(at);
					if (before != null) HeroProps.rod(p, b, before, v, (float) (1.1 * Math.sin(Math.PI * u) * (1 - t * 0.6)), i == 0 ? 0xFFE4E9F4 : 0xFF1A1B26, LIGHT);
					before = v;
				}
			}
		}
	}

	// ------------------------------------------------------------------ rays

	/** Whether the player of this screen looks at it out of this head. */
	private static boolean ownEyes(int id) {
		var client = Minecraft.getInstance();
		return client.player != null && client.player.getId() == id && client.options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null;
	}

	/** From where to where a ray goes in this moment. */
	private static Vec3[] line(Beam b, float partial, float now) {
		ClientLevel level = Minecraft.getInstance().level;
		Entity by = level.getEntity(b.by);
		if (by == null) return null;
		HeroView.Figure f = HeroView.of(by);
		boolean own = ownEyes(b.by);
		Vec3 eye = by.getEyePosition(partial), look = by.getViewVector(partial);
		return switch (b.kind) {
			case "palm_l", "palm_r" -> new Vec3[]{HeroView.hand(by, b.kind.equals("palm_l"), partial), b.at};
			case "lift" -> new Vec3[]{b.at, HeroView.hand(by, false, partial)};
			default -> {
				boolean chest = b.kind.equals("chest");
				Vec3 from = f == null || own ? null : chest ? HeroView.place(f, f.rig == null ? null : f.rig.chest, 0, 3.2F, -2.6F, now) : HeroView.place(f, f.rig == null ? null : f.rig.head, 0, -4, -4.1F, now);
				if (from == null) from = chest ? own ? eye.add(look.scale(0.9)).subtract(by.getUpVector(partial).scale(0.95)) : eye.add(0, -0.45, 0).add(look.scale(0.5)) : eye.add(0, own ? -0.09 : 0, 0).add(look.scale(0.2));
				var hit = level.clip(new ClipContext(eye, eye.add(look.scale(chest ? 48 : 40)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by));
				yield new Vec3[]{from, hit.getLocation()};
			}
		};
	}

	/** Square and solid like the light of a beacon, only that it lies down. */
	private static void beam(PoseStack pose, SubmitNodeCollector out, Beam b, float partial, float now) {
		Vec3[] line = line(b, partial, now);
		if (line == null) return;
		float age = now - b.since, left = b.until - now;
		float in = Math.min(1, age / 1.5F) * Math.clamp(left / 3, 0, 1);
		switch (b.kind) {
			case "chest" -> {
				float breath = 1 + 0.12F * Mth.sin(now * 1.9F) + 0.08F * Mth.sin(now * 3.1F);
				// Seen with the own eyes it is thinner, or nobody sees what it hits.
				float thick = in * breath * (ownEyes(b.by) ? 0.42F : 1);
				square(pose, out, line[0], line[1], 0.34F * thick, 0.78F * thick, 0xFFD8F6FF, 0xFF58C4FF, now, 0.6F);
			}
			case "eyes" -> {
				Vec3 way = line[1].subtract(line[0]).normalize(), side = way.cross(new Vec3(0, 1, 0));
				side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
				HeroView.Figure f = HeroView.of(b.by);
				double apart = 0.115 * (f == null ? 1 : f.scale);
				for (int s = -1; s <= 1; s += 2) square(pose, out, line[0].add(side.scale(apart * s)), line[1].add(side.scale(0.05 * s)), 0.045F * in, 0.11F * in, 0xFFFFE0C0, 0xFFFF3A1C, now, 1.2F);
			}
			case "lift" -> square(pose, out, line[0], line[1], 0.16F * in, 0.4F * in, 0xFFE8FAFF, 0xFF7AD2FF, now, 0.8F);
			default -> square(pose, out, line[0], line[1], 0.1F * in, 0.24F * in, 0xFFE8FAFF, 0xFF6CCBFF, now, 1);
		}
	}

	private static void square(PoseStack pose, SubmitNodeCollector out, Vec3 from, Vec3 to, float core, float hull, int inner, int outer, float now, float fast) {
		Vec3 way = to.subtract(from);
		double long_ = way.length();
		if (long_ < 0.05 || core <= 0.004F) return;
		way = way.scale(1 / long_);
		Vec3 side = way.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(way), s = side, end = to.add(way.scale(0.1));
		double turn = now * 0.12;
		out.submitCustomGeometry(pose, RenderTypes.beaconBeam(BEAM, false), (p, b) -> tube(p, b, from, end, s, up, core, turn, inner, long_, now * fast, core));
		out.order(1).submitCustomGeometry(pose, RenderTypes.beaconBeam(BEAM, true), (p, b) -> tube(p, b, from, end, s, up, hull, turn * 0.4, outer & 0xFFFFFF | 0x60000000, long_, now * fast * 0.7F, hull));
	}

	private static void tube(PoseStack.Pose p, VertexConsumer b, Vec3 from, Vec3 to, Vec3 side, Vec3 up, float half, double turn, int color, double long_, float scroll, float wide) {
		Vec3[] off = new Vec3[4];
		for (int i = 0; i < 4; i++) {
			double a = turn + Math.PI / 4 + i * Math.PI / 2;
			off[i] = side.scale(Math.cos(a) * half * 1.414).add(up.scale(Math.sin(a) * half * 1.414));
		}
		float v0 = -scroll * 0.4F % 1, v1 = v0 + (float) (long_ / Math.max(0.3, wide * 5));
		Vec3 way = to.subtract(from).normalize();
		for (int i = 0; i < 4; i++) {
			Vec3 a = off[i], c = off[(i + 1) % 4];
			light(p, b, from.add(a), color, 0, v0);
			light(p, b, from.add(c), color, 1, v0);
			light(p, b, to.add(c), color, 1, v1);
			light(p, b, to.add(a), color, 0, v1);
			light(p, b, to.add(a), color, 0, v1);
			light(p, b, to.add(c), color, 1, v1);
			light(p, b, from.add(c), color, 1, v0);
			light(p, b, from.add(a), color, 0, v0);
		}
		for (Vec3 at : new Vec3[]{from, to.subtract(way.scale(0.05))}) for (int k = 0; k < 2; k++) for (int i = 0; i < 4; i++) light(p, b, at.add(off[k == 0 ? i : 3 - i]), color, 0.5F, 0.5F);
	}

	private static void light(PoseStack.Pose p, VertexConsumer b, Vec3 at, int color, float u, float v) {
		b.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(p, 0, 1, 0);
	}

	private static void lights(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial, ClientLevel level) {
		for (Beam b : BEAMS.values()) {
			Vec3[] line = line(b, partial, now);
			if (line == null) continue;
			boolean chest = b.kind.equals("chest"), eyes = b.kind.equals("eyes");
			float in = Math.clamp((b.until - now) / 3, 0, 1), size = chest ? 1.9F : eyes ? 0.5F : 0.6F;
			int core = eyes ? 0xFFFFD090 : 0xFFE0F8FF, rim = eyes ? 0xFFFF3010 : 0xFF3AA8FF;
			World3D.flare(pose, out, camera, line[1].subtract(line[1].subtract(line[0]).normalize().scale(0.25)), size * in * (0.9F + 0.2F * Mth.sin(now * 3)), Style.alpha(core, 0.95F * in), Style.alpha(rim, 0));
			World3D.flare(pose, out, camera, line[0], (chest ? ownEyes(b.by) ? 0.3F : 0.9F : eyes ? 0.12F : 0.28F) * in, Style.alpha(core, 0.9F * in), Style.alpha(rim, 0));
		}
		for (Fly f : FLIES.values()) if (f.kind.equals("missile")) World3D.flare(pose, out, camera, place(f, now).subtract(f.way.normalize().scale(0.3)), 0.32F, 0xFFFFE0A0, 0x00FF6010);
		if (!IMPACTS.isEmpty()) World3D.lights(pose, out, camera, l -> impacts(l, camera, now));
		for (HeroView.Figure f : HeroView.figures()) {
			if (!f.awake(now) || f.act.isEmpty()) continue;
			boolean own = f.entity == Minecraft.getInstance().player.getId() && Minecraft.getInstance().options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null;
			World3D.lights(pose, out, camera, l -> swoosh(l, camera, f, own, now));
		}
		for (Burst b : BURSTS) {
			float age = now - b.since;
			switch (b.kind) {
				case "twinkle" -> {
					float t = age / 14;
					if (t < 1) World3D.lights(pose, out, camera, l -> {
						Vec3 look = camera.subtract(b.at).normalize(), side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look);
						double s = b.size * 2.4 * Math.sin(Math.PI * t), a = t * 1.4;
						for (int i = 0; i < 4; i++) {
							Vec3 dir = side.scale(Math.cos(a + i * Math.PI / 2)).add(up.scale(Math.sin(a + i * Math.PI / 2)));
							World3D.ray(l, camera, b.at, b.at.add(dir.scale(s)), 0.1 * s, 0xFFFFFFFF, 0x00FFFFFF);
						}
					});
				}
				case "sonic" -> {
					float t = age / 12;
					if (t < 1) for (int i = 0; i < 3; i++) {
						double r = b.size * (0.8 + 3.4 * Style.easeOut(Math.clamp(t * 1.2F - i * 0.12F, 0, 1)));
						World3D.ring(pose, out, camera, b.at.add(0, (i - 1) * 0.25, 0), r * 0.72, r, Style.alpha(0xFFFFFFFF, 0), Style.alpha(0xFFF0F6FF, 0.55F * (1 - t)));
					}
				}
				case "rage" -> {
					float t = age / 14;
					if (t < 1) World3D.ring(pose, out, camera, b.at, 3.6 * t, 3.6 * t + 0.9, 0x0070FF40, Style.alpha(0xFF7CE04A, 0.7F * (1 - t)));
				}
				case "spark", "bill" -> {
					float t = age / 8;
					if (t < 1) World3D.flare(pose, out, camera, b.at, b.size * (0.6F + t), Style.alpha(0xFFFFF4C0, 1 - t), Style.alpha(0xFFFFC020, 0));
				}
				case "vortex" -> {
					float t = age / 22;
					if (t < 1) for (int i = 0; i < 3; i++) Wonders.whirl(pose, out, camera, b.at.add(0, -0.2, 0), Math.min(1, t * 5) * (1 - t * t), now * (1.4F - i * 0.3F) + i * 2, b.size * (0.6F + i * 0.3F), 4.2F + i, i == 1 ? 0xFFFFE08A : 0xFFFFFFFF);
				}
				case "slice" -> {
					float t = age / 16;
					if (t >= 1) break;
					// One thin line from edge to edge, that is all one sees.
					Vec3 side = Vec3.directionFromRotation(0, b.yaw + 90), up = new Vec3(0, 0.22, 0);
					double s = b.size * (0.4 + 1.6 * Style.easeOut(Math.min(1, t * 4)));
					Vec3 a = b.at.subtract(side.add(up).scale(s)), c = b.at.add(side.add(up).scale(s));
					World3D.lights(pose, out, camera, l -> {
						World3D.ray(l, camera, a, b.at, 0.3 * (1 - t), 0x00FFFFFF, Style.alpha(0xFFFFFFFF, 1 - t));
						World3D.ray(l, camera, b.at, c, 0.3 * (1 - t), Style.alpha(0xFFFFFFFF, 1 - t), 0x00FFFFFF);
					});
				}
				default -> {
				}
			}
		}
		for (Cone c : CONES) if (!c.kind.equals("ice")) {
			float t = (now - c.since) / 16;
			if (t < 1) World3D.lights(pose, out, camera, l -> {
				Vec3 side = c.way.cross(new Vec3(0, 1, 0));
				side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
				Vec3 up = side.cross(c.way);
				for (int i = 0; i < 5; i++) {
					double k = t * 1.35 - i * 0.09;
					if (k < 0) continue;
					double far = 1 + 13 * Style.easeOut((float) Math.min(1, k)), r = 0.5 + far * 0.42;
					int color = Style.alpha(0xFFFFFFFF, (float) (0.5 * (1 - t) * (1 - i * 0.12)));
					Vec3 middle = c.at.add(c.way.scale(far));
					for (int n = 0; n < 20; n++) {
						double a = n * Math.PI / 10, e = a + Math.PI / 10;
						Vec3 u = side.scale(Math.cos(a)).add(up.scale(Math.sin(a))), v = side.scale(Math.cos(e)).add(up.scale(Math.sin(e)));
						l.quad(middle.add(u.scale(r)), middle.add(v.scale(r)), middle.add(v.scale(r * 0.8)).subtract(c.way.scale(0.7)), middle.add(u.scale(r * 0.8)).subtract(c.way.scale(0.7)), color, 0x00FFFFFF);
					}
				}
			});
		}
		for (Cover c : COVERS.values()) if (c.kind.equals("field") && level.getEntity(c.other) instanceof Entity e) field(pose, out, camera, e, now - c.since, c.until - now, now, partial);
		for (HeroView.Figure f : HeroView.figures()) {
			Entity e = level.getEntity(f.entity);
			if (e == null) continue;
			if (f.is(Hero.FLASH) && f.ghosts.size() > 1) World3D.lights(pose, out, camera, l -> trail(l, camera, f, e, now, partial));
			if (now < f.fireUntil) {
				Vec3 at = e.getPosition(partial).add(0, 0.8, 0), back = f.way.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : f.way.normalize().scale(-1);
				for (int i = 0; i < 6; i++) World3D.flare(pose, out, camera, at.add(back.scale(i * 0.9)), 2.6F - i * 0.35F + 0.2F * Mth.sin(now * 4 + i), Style.alpha(i == 0 ? 0xFFFFF0C0 : 0xFFFFA030, 0.7F - i * 0.1F), 0x00FF3A08);
			}
			if (now < f.parry + 7) World3D.flare(pose, out, camera, e.getEyePosition(partial).add(Vec3.directionFromRotation(0, e.getViewYRot(partial)).scale(0.8)), 0.9F * (1 - (now - f.parry) / 7), 0xFFFFFFFF, 0x00A0C8FF);
			if (now < f.nightUntil && (e != Minecraft.getInstance().player || dev.lockout.client.CameraRig.shot() != null)) {
				// Only the eyes are still to be seen.
				for (int s = -1; s <= 1; s += 2) {
					Vec3 eye = f.rig == null ? null : HeroView.place(f, f.rig.head, s * 2, -3.6F, -4.4F, now);
					if (eye != null) World3D.flare(pose, out, camera, eye, 0.11F, 0xFFFFFFFF, 0x0090B8FF);
				}
			}
		}
		if (shadow != null && now < shadowSeen + 4) {
			World3D.ring(pose, out, camera, shadow.add(0, 0.12, 0), shadowWide - 0.35, shadowWide, 0x305FD040, 0xE07CE04A);
			World3D.ring(pose, out, camera, shadow.add(0, 0.11, 0), 8.8, 9.05, 0x20FFFFFF, 0x90FFFFFF);
		}
	}

	/** Six sided plates that light up where something hits. */
	private static void field(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Entity e, float age, float left, float now, float partial) {
		float strong = Math.min(1, age / 4) * Math.clamp(left / 5, 0, 1);
		Vec3 middle = e.getPosition(partial).add(0, 1, 0);
		World3D.lights(pose, out, camera, l -> {
			for (int i = 1; i < 9; i++) for (int k = 0; k < 14; k++) {
				double v = Math.PI * i / 9, u = (k + (i % 2) * 0.5) * Math.PI * 2 / 14;
				float grown = Math.clamp(age * 0.5F - i * 0.25F, 0, 1);
				if (grown <= 0) continue;
				Vec3 n = new Vec3(Math.sin(v) * Math.cos(u), Math.cos(v), Math.sin(v) * Math.sin(u)), at = middle.add(n.scale(1.75)), side = n.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(n);
				float shine = 0.16F + 0.3F * (float) Math.pow(0.5 + 0.5 * Math.sin(now * 0.4 - i * 0.8 + k * 0.4), 6);
				double r = 0.36 * grown;
				for (int s = 0; s < 6; s++) {
					double a = s * Math.PI / 3, c = a + Math.PI / 3;
					Vec3 x = side.scale(Math.cos(a)).add(up.scale(Math.sin(a))), y = side.scale(Math.cos(c)).add(up.scale(Math.sin(c)));
					l.quad(at.add(x.scale(r)), at.add(y.scale(r)), at.add(y.scale(r * 0.72)), at.add(x.scale(r * 0.72)), Style.alpha(0xFF8EE0FF, (shine + 0.2F) * strong), Style.alpha(0xFF58B8FF, shine * 0.2F * strong));
				}
			}
		});
	}

	/** Lightning along the way of the last moments. */
	private static void trail(World3D.Lights l, Vec3 camera, HeroView.Figure f, Entity e, float now, float partial) {
		List<Vec3> way = new ArrayList<>();
		// The newest place is where the body only gets to during this tick. The trail must not run ahead of it.
		f.ghosts.forEach(g -> {
			if (g.at().distanceToSqr(e.position()) > 1e-6) way.add(g.at());
		});
		way.add(e.getPosition(partial));
		if (way.size() < 2) return;
		RandomSource r = RandomSource.create((long) (now / 1.4F) * 7919);
		boolean own = ownEyes(f.entity);
		for (int line = 0; line < 4; line++) {
			double y = (0.25 + line * 0.42) * f.scale, x = (r.nextDouble() - 0.5) * 0.5;
			Vec3 before = null;
			for (int i = 0; i < way.size(); i++) {
				float k = i / (float) (way.size() - 1);
				Vec3 at = way.get(i).add(x, y, x);
				if (before != null) for (int n = 1; n <= 3; n++) {
					Vec3 a = before, c = way.get(i - 1).lerp(way.get(i), n / 3.0).add(x + (r.nextDouble() - 0.5) * 0.34, y + (r.nextDouble() - 0.5) * 0.34, x + (r.nextDouble() - 0.5) * 0.34);
					// Right in front of the own eyes lightning is only a white wall.
					double away = Math.min(a.lerp(c, 0.5).distanceTo(camera), Math.min(a.distanceTo(camera), c.distanceTo(camera))), near = own ? Math.clamp((away - 1.8) / 5, 0, 1) : Math.clamp((away - 0.8) / 2, 0, 1);
					if (near > 0) {
						World3D.ray(l, camera, a, c, 0.14 * near, Style.alpha(0xFFFFB820, (float) (0.5 * k * near)), Style.alpha(0xFFFFB820, (float) (0.5 * k * near)));
						World3D.ray(l, camera, a, c, 0.04 * near, Style.alpha(0xFFFFFFE0, (float) (k * near)), Style.alpha(0xFFFFFFE0, (float) (k * near)));
					}
					before = c;
				}
				else before = at;
			}
		}
	}

	// ------------------------------------------------------------------ pictures of the body

	/** Draws a body that is not there any more. */
	private static void body(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Hero hero, Vec3 at, float yaw, float[] p, float headYaw, float headPitch, float scale, int color, boolean plain, float now) {
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.scale(scale, scale, scale);
		pose.rotate(com.mojang.math.Axis.YP.rotationDegrees(180 - yaw));
		HeroView.root(p, pose);
		pose.scale(-1, -1, 1);
		pose.scale(0.9375F, 0.9375F, 0.9375F);
		pose.translate(0, -1.501F, 0);
		var texture = plain ? HeroView.World3DWhite.TEXTURE : HeroView.texture(hero);
		HeroBody.draw(pose, out, 3, HeroBody.rig(p, hero.ordinal(), headYaw, headPitch), new HeroBody.Paint(RenderTypes.entityTranslucentEmissive(texture), false, LIGHT, OverlayTexture.NO_OVERLAY, color, 0, 0, now, false, HeroBody.ALL));
		pose.popPose();
	}

	private static void shades(PoseStack pose, SubmitNodeCollector out, Vec3 camera, HeroView.Figure f, float now) {
		if (f.entity == Minecraft.getInstance().player.getId() && Minecraft.getInstance().options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null) return;
		for (HeroView.Ghost g : f.ghosts) {
			float t = (now - g.since()) / 6;
			if (t < 0.12F || t >= 1 || g.at().add(0, 1, 0).distanceToSqr(camera) < 7) continue;
			body(pose, out, camera, f.hero, g.at(), g.yaw(), g.pose(), g.headYaw(), g.headPitch(), g.scale(), Style.alpha(Style.mix(0xFFFFFFFF, 0xFFFFC040, t), 0.55F * (1 - t)), false, now);
		}
	}

	/** Every size on the way stays in the air for a moment. */
	private static void echo(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Echo e, float now) {
		float age = now - e.since;
		boolean own = e.figure.entity == Minecraft.getInstance().player.getId() && Minecraft.getInstance().options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null;
		if (own && Math.max(e.from, e.to) > 0.5F && age < 3) return;
		for (int i = 0; i < 5; i++) {
			float s = Mth.lerp(i / 4F, e.from, e.to), t = (age - i * 0.9F) / 7;
			if (t < 0 || t >= 1) continue;
			body(pose, out, camera, e.figure.hero, e.at, e.yaw, e.pose, 0, 0, s, Style.alpha(i % 2 == 0 ? 0xFFFF7050 : 0xFFFFFFFF, 0.42F * (1 - t)), true, now);
		}
	}

	// ------------------------------------------------------------------ the ground

	/** A ring in which every block of the floor jumps up for a moment. They are only drawn there, the world itself stays. */
	private static void wave(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Wave w, ClientLevel level, float now) {
		double r = 1 + (now - w.since) * 0.8;
		int reach = (int) Math.ceil(r + 1);
		BlockPos middle = BlockPos.containing(w.at);
		for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
			double d = Math.hypot(middle.getX() + x + 0.5 - w.at.x, middle.getZ() + z + 0.5 - w.at.z), off = r - d;
			if (off < 0 || off > 2.6 || d > w.far) continue;
			double high = w.high * Math.sin(Math.PI * off / 2.6) * (1 - 0.6 * d / (w.far + 1));
			if (high < 0.03) continue;
			BlockPos pos = null;
			for (int y = 2; y >= -4; y--) {
				BlockPos at = middle.offset(x, y, z);
				if (level.getBlockState(at).isCollisionShapeFullBlock(level, at) && !level.getBlockState(at.above()).isCollisionShapeFullBlock(level, at.above())) {
					pos = at;
					break;
				}
			}
			if (pos == null) continue;
			block(pose, out, camera, level, pos, Vec3.atLowerCornerOf(pos).add(0, high, 0));
			BlockPos above = pos.above();
			BlockState plant = level.getBlockState(above);
			if (!plant.isAir() && plant.getFluidState().isEmpty()) block(pose, out, camera, level, above, Vec3.atLowerCornerOf(above).add(0, high * 1.6, 0));
		}
	}

	static void block(PoseStack pose, SubmitNodeCollector out, Vec3 camera, ClientLevel level, BlockPos pos, Vec3 at) {
		BlockState state = level.getBlockState(pos);
		if (state.getRenderShape() != RenderShape.MODEL) return;
		MovingBlockRenderState m = new MovingBlockRenderState();
		m.randomSeedPos = pos;
		// The light comes from the air above, inside of the ground it is dark.
		m.blockPos = pos.above();
		m.blockState = state;
		m.biome = level.getBiome(pos);
		m.cardinalLighting = level.cardinalLighting();
		m.lightEngine = level.getLightEngine();
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		out.submitMovingBlock(pose, m, 0);
		pose.popPose();
	}

	static boolean wall(ClientLevel level, Vec3 from, Vec3 to, Entity e) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)).getType() != HitResult.Type.MISS;
	}
}
