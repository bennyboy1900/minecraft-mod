package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Sounds;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** The blast charge of the market: flight, burning fuse and the big moment. */
public final class Charges {
	private static final int AFTER = 16;
	private static final int SPARKS = 0xFFFFC44D;
	private static final RandomSource RANDOM = RandomSource.create();
	private static final List<Charge> ALL = new ArrayList<>();
	private static final List<Debris> DEBRIS = new ArrayList<>();
	private static float shake;

	private static final class Charge {
		int id;
		/** Where it is at the end of every tick of its flight. */
		List<Vec3> path;
		Vec3 stuck;
		BlockPos start;
		Direction face;
		int fuse;
		int age;
		/** Ticks since the explosion, or -1. */
		int blast = -1;

		boolean flying() {
			return age < path.size() - 1;
		}

		int burning() {
			return age - path.size() + 1;
		}

		Vec3 normal() {
			return Vec3.atLowerCornerOf(face.getUnitVec3i());
		}
	}

	/** A block that was torn out and tumbles through the air. */
	private static final class Debris {
		ItemStack block;
		Vec3 at;
		Vec3 before;
		Vec3 speed;
		float spin;
		float turn;
		float size;
		int age;
		int life;
	}

	private Charges() {
	}

	static void clear() {
		ALL.clear();
		DEBRIS.clear();
		shake = 0;
	}

	private static Vec3 vec(CompoundTag tag, String name) {
		return new Vec3(tag.getDoubleOr(name + "x", 0), tag.getDoubleOr(name + "y", 0), tag.getDoubleOr(name + "z", 0));
	}

	private static boolean elsewhere(CompoundTag tag) {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null || !level.dimension().identifier().toString().equals(tag.getStringOr("dimension", ""));
	}

	public static void thrown(CompoundTag tag) {
		if (elsewhere(tag)) return;
		Charge charge = new Charge();
		read(charge, tag);
		charge.fuse = tag.getIntOr("fuse", 36);
		Vec3 at = vec(tag, "from");
		Vec3 speed = vec(tag, "speed");
		charge.path = new ArrayList<>(List.of(at));
		int lands = tag.getIntOr("lands", 1);
		for (int i = 1; i < lands; i++) {
			at = at.add(speed);
			charge.path.add(at);
			speed = speed.scale(tag.getDoubleOr("drag", 1)).add(0, -tag.getDoubleOr("gravity", 0), 0);
		}
		charge.path.add(charge.stuck);
		UiSounds.playAt(Sounds.MARKET_THROW, charge.path.getFirst(), 1, 1);
		ALL.add(charge);
	}

	private static void read(Charge charge, CompoundTag tag) {
		charge.id = tag.getIntOr("id", 0);
		charge.start = BlockPos.of(tag.getLongOr("start", 0));
		charge.face = Direction.from3DDataValue(tag.getIntOr("face", 1));
		charge.stuck = vec(tag, "at");
	}

	public static void blast(CompoundTag tag) {
		if (elsewhere(tag)) return;
		int id = tag.getIntOr("id", 0);
		Charge charge = ALL.stream().filter(c -> c.id == id).findFirst().orElse(null);
		if (charge == null) {
			charge = new Charge();
			read(charge, tag);
			charge.path = List.of(charge.stuck);
			ALL.add(charge);
		}
		charge.blast = 0;
		tearOut(charge);
		burst(charge);
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			double far = client.player.getEyePosition().distanceTo(charge.stuck);
			shake = Math.max(shake, (float) Math.clamp(1.25 - far / 28, 0, 1));
		}
		UiSounds.playAt(Sounds.MARKET_BLAST, charge.stuck, 1, 5);
	}

	private static void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level != null) level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch, false);
	}

	/** Takes real blocks out of the hole before the server clears it. */
	private static void tearOut(Charge charge) {
		ClientLevel level = Minecraft.getInstance().level;
		boolean calm = ClientOptions.get().reducedMotion;
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(charge.start.offset(-3, -3, -3), charge.start.offset(3, 3, 3))) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && state.getFluidState().isEmpty() && state.isCollisionShapeFullBlock(level, pos) && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0) found.add(pos.immutable());
		}
		Collections.shuffle(found);
		Vec3 normal = charge.normal();
		int count = Math.min(calm ? 14 : 44, found.size());
		for (int i = 0; i < count; i++) {
			BlockPos pos = found.get(i);
			ItemStack block = new ItemStack(level.getBlockState(pos).getBlock());
			if (block.isEmpty()) continue;
			Debris debris = new Debris();
			debris.block = block;
			Vec3 side = Vec3.atCenterOf(pos).subtract(charge.stuck);
			side = side.subtract(normal.scale(side.dot(normal)));
			// Everything starts in the opening and fans out from there.
			debris.at = charge.stuck.add(normal.scale(0.4)).add(side.scale(0.55));
			debris.before = debris.at;
			debris.speed = normal.scale(0.45 + RANDOM.nextFloat() * 0.6).add(side.scale(0.09 + RANDOM.nextFloat() * 0.08)).add(spread(0.12)).add(0, 0.16 + RANDOM.nextFloat() * 0.3, 0);
			debris.spin = RANDOM.nextFloat() * 360;
			debris.turn = (RANDOM.nextFloat() - 0.5F) * 70;
			debris.size = i % 5 == 0 ? 0.62F : 0.2F + RANDOM.nextFloat() * 0.28F;
			debris.life = 34 + RANDOM.nextInt(26);
			DEBRIS.add(debris);
		}
	}

	private static Vec3 spread(double size) {
		return new Vec3(RANDOM.nextGaussian() * size, RANDOM.nextGaussian() * size, RANDOM.nextGaussian() * size);
	}

	private static void burst(Charge charge) {
		ClientLevel level = Minecraft.getInstance().level;
		Vec3 at = charge.stuck;
		Vec3 normal = charge.normal();
		BlockState ground = level.getBlockState(charge.start);
		for (int i = 0; i < 5; i++) {
			Vec3 p = at.add(spread(1.4));
			level.addParticle(ParticleTypes.EXPLOSION, true, true, p.x, p.y, p.z, 0.2, 0, 0);
		}
		for (int i = 0; i < 60; i++) {
			Vec3 v = normal.scale(0.25 + RANDOM.nextFloat() * 0.5).add(spread(0.22));
			level.addParticle(i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, at.x, at.y, at.z, v.x, v.y, v.z);
		}
		for (int i = 0; i < 14; i++) level.addParticle(ParticleTypes.LAVA, at.x, at.y, at.z, 0, 0, 0);
		// Smoke that rises for a while after the flash is gone.
		for (int i = 0; i < 26; i++) {
			Vec3 p = at.add(spread(1.1));
			Vec3 v = normal.scale(0.05 + RANDOM.nextFloat() * 0.09).add(spread(0.02));
			level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, p.x, p.y, p.z, v.x, 0.05 + RANDOM.nextFloat() * 0.07, v.z);
		}
		if (ground.isAir()) return;
		for (int i = 0; i < 70; i++) {
			Vec3 p = at.add(spread(1.2)).add(normal.scale(0.5));
			Vec3 v = normal.scale(0.4 + RANDOM.nextFloat() * 0.5).add(spread(0.3));
			level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x, p.y, p.z, v.x, v.y + 0.2, v.z);
		}
	}

	static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			clear();
			return;
		}
		if (client.isPaused()) return;
		shake = shake < 0.02F ? 0 : shake * 0.86F;
		for (Iterator<Charge> it = ALL.iterator(); it.hasNext(); ) {
			Charge charge = it.next();
			if (charge.blast >= 0) {
				if (++charge.blast > AFTER) it.remove();
				continue;
			}
			boolean flying = charge.flying();
			charge.age++;
			if (flying) fly(client.level, charge);
			else burn(client.level, charge);
			// The server says when it goes off. Should that never arrive, for example after a change of dimension, it just goes out.
			if (charge.burning() > charge.fuse + 60) it.remove();
		}
		DEBRIS.removeIf(d -> fall(client.level, d));
	}

	private static void fly(ClientLevel level, Charge charge) {
		Vec3 at = charge.path.get(charge.age);
		Vec3 back = charge.path.get(charge.age - 1).subtract(at);
		for (int i = 0; i < 3; i++) {
			Vec3 p = at.add(back.scale(i / 3.0));
			Vec3 v = spread(0.02);
			// Right in front of the eyes a single flame would hide the charge.
			if (p.distanceToSqr(Minecraft.getInstance().gameRenderer.mainCamera().position()) < 9) continue;
			level.addParticle(i == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.SMOKE, p.x, p.y, p.z, v.x, v.y, v.z);
		}
		if (charge.flying()) return;
		BlockState ground = level.getBlockState(charge.start);
		UiSounds.playAt(Sounds.MARKET_STICK, charge.stuck, 1, 1.5F);
		if (ground.isAir()) return;
		for (int i = 0; i < 12; i++) {
			Vec3 v = charge.normal().scale(0.15).add(spread(0.08));
			level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), charge.stuck.x, charge.stuck.y, charge.stuck.z, v.x, v.y, v.z);
		}
	}

	/** 0 when it sticks, 1 when it goes off. */
	private static float heat(Charge charge, float partial) {
		return Math.clamp((charge.burning() + partial) / charge.fuse, 0, 1);
	}

	private static float beat(float heat) {
		// The pulse gets faster and faster: its phase grows with the square of the time.
		return heat * 2.5F + heat * heat * heat * 7;
	}

	private static void burn(ClientLevel level, Charge charge) {
		float heat = heat(charge, 0);
		Vec3 tip = charge.stuck.add(charge.normal().scale(0.45));
		level.addParticle(ParticleTypes.SMALL_FLAME, tip.x, tip.y, tip.z, spread(0.02).x, 0.02, spread(0.02).z);
		if (charge.age % 2 == 0) level.addParticle(ParticleTypes.SMOKE, tip.x, tip.y, tip.z, 0, 0.04, 0);
		if ((int) beat(heat) != (int) beat(heat(charge, -1)) && heat < 1) sound(charge.stuck, SoundEvents.NOTE_BLOCK_BIT.value(), 1, 1 + heat);
		if (heat < 0.55F) return;
		// Air and dust rush in before everything flies out.
		for (int i = 0; i < 4 + heat * 6; i++) {
			Vec3 out = spread(1).normalize().scale(2.6 + RANDOM.nextFloat());
			if (out.dot(charge.normal()) < 0) out = out.scale(-1);
			Vec3 p = charge.stuck.add(out);
			Vec3 v = out.scale(-0.13);
			level.addParticle(i % 2 == 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CRIT, p.x, p.y, p.z, v.x, v.y, v.z);
		}
	}

	private static boolean fall(ClientLevel level, Debris debris) {
		if (++debris.age > debris.life) return true;
		debris.before = debris.at;
		Vec3 next = debris.at.add(debris.speed);
		BlockPos below = BlockPos.containing(next);
		// The hole is still being cleared in the first moments.
		if (debris.age > 7 && !level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
			debris.speed = new Vec3(debris.speed.x * 0.55, Math.abs(debris.speed.y) * 0.35, debris.speed.z * 0.55);
			debris.turn *= 0.5F;
			next = debris.at;
		}
		debris.at = next;
		debris.speed = debris.speed.scale(0.97).add(0, -0.055, 0);
		if (debris.age < 14 && debris.size > 0.5F) level.addParticle(ParticleTypes.SMOKE, next.x, next.y, next.z, 0, 0, 0);
		return false;
	}

	public static void rumble(float strength) {
		shake = Math.max(shake, Math.clamp(strength, 0, 1));
	}

	/** Movement of the camera, stronger the closer the explosion was. */
	public static Vec3 shake(float partial) {
		if (shake <= 0 || ClientOptions.get().reducedMotion) return Vec3.ZERO;
		float t = Minecraft.getInstance().player.tickCount + partial;
		float force = shake * shake * 0.32F;
		return new Vec3(Mth.sin(t * 2.7F) * force, Mth.sin(t * 3.4F + 1) * force, Mth.sin(t * 3.1F + 2) * force);
	}

	// ------------------------------------------------------------------ drawing

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		if (ALL.isEmpty() && DEBRIS.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (Charge charge : ALL) {
			if (charge.blast >= 0) flash(pose, out, camera, charge, charge.blast + partial);
			else if (charge.flying()) flying(pose, out, camera, charge, partial);
			else fuse(pose, out, camera, charge, partial);
		}
		for (Debris debris : DEBRIS) {
			Vec3 at = debris.before.lerp(debris.at, partial);
			float left = Math.min(1, (debris.life - debris.age - partial) / 8F);
			if (left <= 0) continue;
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			float angle = debris.spin + debris.turn * (debris.age + partial);
			pose.rotate(Axis.YP.rotationDegrees(angle));
			pose.rotate(Axis.XP.rotationDegrees(angle * 1.3F));
			// Fresh out of the fire they still glow.
			int light = debris.age < 6 ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(at));
			World3D.part(pose, out, debris.block, 0, 0, 0, debris.size * left, debris.size * left, debris.size * left, light);
			pose.popPose();
		}
	}

	private static void flying(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Charge charge, float partial) {
		Vec3 at = charge.path.get(charge.age).lerp(charge.path.get(charge.age + 1), partial);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		Vec3 way = charge.path.get(charge.age + 1).subtract(charge.path.get(charge.age));
		pose.rotate(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
		pose.rotate(Axis.XP.rotationDegrees((charge.age + partial) * 38));
		bundle(pose, out, 1.4F, 1.4F, 0);
		pose.popPose();
		World3D.flare(pose, out, camera, at, 0.55F, Style.alpha(SPARKS, 0.55F), Style.alpha(SPARKS, 0));
		// Tail of light along the way it came.
		Vec3 last = at;
		for (int i = 0; i < 7; i++) {
			int index = charge.age - i;
			if (index < 0) break;
			Vec3 next = charge.path.get(index);
			Vec3 side = last.subtract(next).cross(camera.subtract(next));
			if (side.lengthSqr() > 1e-6) {
				side = side.normalize();
				double near = 0.14 * (1 - i / 7.0);
				double far = 0.14 * (1 - (i + 1) / 7.0);
				World3D.glow(pose, out, camera, last.add(side.scale(near)), last.subtract(side.scale(near)), next.subtract(side.scale(far)), next.add(side.scale(far)),
						Style.alpha(SPARKS, 0.7F * (1 - i / 7F)), Style.alpha(0xFFFF5A1F, 0.7F * (1 - (i + 1) / 7F)));
			}
			last = next;
		}
	}

	private static void fuse(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Charge charge, float partial) {
		float heat = heat(charge, partial);
		float phase = beat(heat);
		float pulse = 1 - (phase - (float) Math.floor(phase));
		float land = Math.min(1, (charge.burning() + partial) / 5F);
		float swell = 1 + 0.12F * pulse * heat + 0.75F * (float) Math.pow(heat, 5);
		float jitter = heat > 0.6F ? (heat - 0.6F) * 0.08F : 0;
		Vec3 normal = charge.normal();
		Vec3 at = charge.stuck.add(normal.scale(0.16 * swell)).add(spread(jitter * 0.5));
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(charge.face.getRotation());
		pose.rotate(Axis.YP.rotationDegrees(charge.id * 47 % 360));
		pose.rotate(Axis.XP.rotationDegrees(90));
		// Squashed by the impact, then back in shape.
		float squash = 1 - 0.45F * Mth.sin(land * Mth.PI);
		bundle(pose, out, 1.5F * swell * (2 - squash), 1.5F * swell * squash, pulse);
		pose.popPose();

		int hot = Style.mix(0xFFFF3B1F, 0xFFFFF2C4, heat * heat);
		World3D.flare(pose, out, camera, at.add(normal.scale(0.12)), (0.45F + 1.5F * heat * heat) * (0.6F + 0.4F * pulse), Style.alpha(hot, 0.35F + 0.5F * pulse), Style.alpha(hot, 0));

		// What it is going to take: a square on the wall and rings that close in on the charge.
		Vec3 wall = Vec3.atCenterOf(charge.start).add(normal.scale(0.53));
		Vec3 u = charge.face.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 v = normal.cross(u);
		double size = 3.5 * Style.easeOut(land);
		int line = Style.alpha(0xFFFF4A2A, 0.25F + 0.55F * pulse);
		for (int i = 0; i < 4; i++) {
			Vec3 a = i % 2 == 0 ? u : v;
			Vec3 b = i % 2 == 0 ? v : u;
			double sign = i < 2 ? 1 : -1;
			Vec3 edge = wall.add(a.scale(size * sign));
			Vec3 inner = wall.add(a.scale((size - 0.35) * sign));
			World3D.glow(pose, out, camera, edge.add(b.scale(size)), edge.subtract(b.scale(size)), inner.subtract(b.scale(size)), inner.add(b.scale(size)), line, Style.alpha(line, 0));
		}
		ring(pose, out, camera, wall, charge.face, 0.4 + 3 * pulse, 0.25, Style.alpha(hot, 0.7F * (1 - pulse)));
	}

	private static void flash(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Charge charge, float t) {
		boolean calm = ClientOptions.get().reducedMotion;
		Vec3 normal = charge.normal();
		Vec3 at = charge.stuck.add(normal.scale(0.6));
		float fade = Math.clamp(1 - t / 7F, 0, 1);
		float grow = Style.easeOut(Math.min(1, t / 5F));
		if (fade > 0) {
			World3D.flare(pose, out, camera, at, 1.5F + 5 * grow, Style.alpha(0xFFFFF6DC, fade * (calm ? 0.35F : 1)), Style.alpha(0xFFFF8A2A, 0));
			World3D.flare(pose, out, camera, at, 1 + 2.4F * grow, Style.alpha(0xFFFFFFFF, fade * (calm ? 0.35F : 1)), Style.alpha(0xFFFFC44D, fade * 0.3F));
		}
		float wave = Math.clamp(t / 12F, 0, 1);
		if (wave < 1) {
			float strong = (1 - wave) * (1 - wave);
			ring(pose, out, camera, at, charge.face, 1 + 11 * Style.easeOut(wave), 1.6 * (1 - wave) + 0.2, Style.alpha(0xFFFFE2A8, strong));
			ring(pose, out, camera, at.add(normal.scale(1 + 3 * wave)), charge.face, 0.6 + 5 * Style.easeOut(wave), 0.8 * (1 - wave) + 0.1, Style.alpha(0xFFFF7A3A, strong * 0.8F));
		}
		if (fade <= 0) return;
		// Rays that shoot out of the opening.
		RandomSource random = RandomSource.create(charge.id * 31L);
		for (int i = 0; i < 14; i++) {
			Vec3 way = normal.scale(0.7).add(random.nextGaussian() * 0.6, random.nextGaussian() * 0.6, random.nextGaussian() * 0.6).normalize();
			double length = (4 + random.nextFloat() * 6) * grow;
			Vec3 from = at.add(way.scale(length * 0.25 * t / 7));
			Vec3 to = at.add(way.scale(length));
			Vec3 side = way.cross(camera.subtract(at)).normalize().scale(0.05 + random.nextFloat() * 0.12);
			World3D.glow(pose, out, camera, from.add(side), from.subtract(side), to, to, Style.alpha(0xFFFFE9B8, fade * 0.8F), Style.alpha(0xFFFF6A1F, 0));
		}
	}

	private static void ring(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Direction face, double radius, double width, int color) {
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(face.getRotation());
		World3D.ring(pose, out, Vec3.ZERO, Vec3.ZERO, Math.max(0, radius - width), radius, Style.alpha(color, 0), color);
		World3D.ring(pose, out, Vec3.ZERO, Vec3.ZERO, radius, radius + width * 0.4, color, Style.alpha(color, 0));
		pose.popPose();
	}

	/** Three red sticks held by a dark band, with a lamp on top. The sticks point along the y axis. */
	private static void bundle(PoseStack pose, SubmitNodeCollector out, float wide, float thick, float lamp) {
		int light = LightCoordsUtil.FULL_BRIGHT;
		pose.pushPose();
		pose.scale(wide, wide, thick);
		for (int i = -1; i <= 1; i++) {
			World3D.part(pose, out, Panel.stack("red_concrete"), i * 0.135F, 0, 0, 0.13F, 0.5F, 0.13F, light);
			World3D.part(pose, out, Panel.stack("smooth_quartz"), i * 0.135F, 0.262F, 0, 0.07F, 0.03F, 0.07F, light);
		}
		World3D.part(pose, out, Panel.stack("black_concrete"), 0, 0.12F, 0, 0.43F, 0.06F, 0.155F, light);
		World3D.part(pose, out, Panel.stack("black_concrete"), 0, -0.12F, 0, 0.43F, 0.06F, 0.155F, light);
		World3D.part(pose, out, Panel.stack("gold_block"), 0, 0, -0.085F, 0.17F, 0.17F, 0.06F, light);
		World3D.part(pose, out, Panel.stack(lamp > 0.5F ? "sea_lantern" : "redstone_block"), 0, 0, -0.125F, 0.08F, 0.08F, 0.05F, light);
		pose.popPose();
	}
}
