package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Extinguisher;
import dev.lockout.events.Hardware;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Foam out of hundreds of little white cubes. They fly in a bow, lose their speed in the air, stay where they hit, grow
 * together, run down walls and stick to whoever gets in the way. Every screen calculates its own.
 */
final class FoamView {
	private static final int FLYING = 900, LYING = 900, PER_BODY = 34;
	private static final RandomSource RANDOM = RandomSource.create();

	private static final class Flake {
		Vec3 at, before, motion;
		final float size;
		final int color, lives;
		final int from;
		int age;

		Flake(Vec3 at, Vec3 motion, float size, int color, int from) {
			this.at = before = at;
			this.motion = motion;
			this.size = size;
			this.color = color;
			this.from = from;
			lives = 26 + RANDOM.nextInt(12);
		}
	}

	/** Lies on a block. */
	private static final class Patch {
		final BlockPos on;
		final Direction side;
		final int color, light;
		Vec3 at;
		float wide, high, shown, tall;
		int age, lives;

		Patch(Vec3 at, BlockPos on, Direction side, float wide, int color, int light) {
			this.at = at;
			this.on = on;
			this.side = side;
			this.wide = wide;
			this.color = color;
			this.light = light;
			high = 0.035F + RANDOM.nextFloat() * 0.05F;
			lives = 110 + RANDOM.nextInt(70);
		}
	}

	/** Hangs on somebody, turned with the body. */
	private static final class Clump {
		final Vec3 at;
		final float size;
		final int color, lives;
		int age;

		Clump(Vec3 at, float size, int color) {
			this.at = at;
			this.size = size;
			this.color = color;
			lives = 75 + RANDOM.nextInt(35);
		}
	}

	private static final List<Flake> FLAKES = new ArrayList<>();
	private static final List<Patch> PATCHES = new ArrayList<>();
	private static final Map<Integer, List<Clump>> BODIES = new HashMap<>();
	private static final Map<Integer, Integer> WILD = new HashMap<>();

	private FoamView() {
	}

	static void clear() {
		FLAKES.clear();
		PATCHES.clear();
		BODIES.clear();
		WILD.clear();
	}

	static void wild(int entity, int ticks) {
		WILD.put(entity, ticks);
	}

	private static int color(int edition) {
		int white = Style.mix(0xFFFFFFFF, 0xFFDCE8F4, RANDOM.nextFloat());
		return switch (edition) {
			case Hardware.GOLD -> Style.mix(white, 0xFFFFD65C, 0.25F + RANDOM.nextFloat() * 0.45F);
			case Hardware.RAINBOW -> Style.mix(white, HardwareView.rainbow(RANDOM.nextFloat() * 0.35F, 0.7F), 0.65F);
			default -> white;
		};
	}

	static void spray(AbstractClientPlayer p, int edition) {
		shoot(p, Extinguisher.nozzle(p.getEyePosition(), p.getYRot(), p.getXRot()), p.getLookAngle(), edition, 13, 0.085);
	}

	private static void shoot(Entity from, Vec3 at, Vec3 look, int edition, int count, double wide) {
		Vec3 own = from.getDeltaMovement().multiply(1, 0.3, 1);
		double speed = Extinguisher.SPEED * (edition == Hardware.NORMAL ? 1 : 1.2);
		for (int i = 0; i < count && FLAKES.size() < FLYING; i++) {
			Vec3 way = look.add(RANDOM.nextGaussian() * wide, RANDOM.nextGaussian() * wide, RANDOM.nextGaussian() * wide).scale(speed * (0.72 + RANDOM.nextDouble() * 0.45)).add(own);
			// Spread over the tick, otherwise it comes in bursts.
			FLAKES.add(new Flake(at.add(way.scale(RANDOM.nextDouble() * 0.6)), way, 0.6F + RANDOM.nextFloat() * 0.8F, color(edition), from.getId()));
		}
		if (RANDOM.nextInt(3) == 0) from.level().addParticle(ParticleTypes.CLOUD, at.x + look.x, at.y + look.y, at.z + look.z, look.x * 0.4, look.y * 0.4, look.z * 0.4);
	}

	static void tick(ClientLevel level) {
		WILD.entrySet().removeIf(w -> {
			Entity e = level.getEntity(w.getKey());
			if (e == null || w.getValue() <= 0) return true;
			w.setValue(w.getValue() - 1);
			Vec3 way = new Vec3(Mth.sin(w.getValue() * 1.7F), Mth.sin(w.getValue() * 1.1F) * 0.8, Mth.cos(w.getValue() * 1.9F)).normalize();
			shoot(e, e.position().add(0, 1.1, 0), way, Hardware.NORMAL, 18, 0.12);
			return false;
		});
		if (!FLAKES.isEmpty()) {
			AABB room = null;
			for (Flake f : FLAKES) {
				AABB box = new AABB(f.at, f.at).inflate(1);
				room = room == null ? box : room.minmax(box);
			}
			List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, room, LivingEntity::isAlive);
			FLAKES.removeIf(f -> !fly(level, f, near));
		}
		PATCHES.removeIf(p -> !lie(level, p));
		BODIES.entrySet().removeIf(b -> {
			b.getValue().removeIf(c -> ++c.age > c.lives);
			return b.getValue().isEmpty() || level.getEntity(b.getKey()) == null;
		});
	}

	private static boolean fly(ClientLevel level, Flake f, List<LivingEntity> near) {
		f.before = f.at;
		if (++f.age > f.lives) return false;
		Vec3 to = f.at.add(f.motion);
		for (LivingEntity e : near) {
			if (e.getId() == f.from && f.age < 12) continue;
			AABB box = e.getBoundingBox().inflate(0.06);
			var hit = box.contains(to) ? java.util.Optional.of(to) : box.clip(f.at, to);
			if (hit.isEmpty()) continue;
			stick(e, hit.get(), f);
			return false;
		}
		BlockHitResult hit = level.clip(new ClipContext(f.at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.WATER, net.minecraft.world.phys.shapes.CollisionContext.empty()));
		if (hit.getType() != HitResult.Type.MISS) {
			land(level, hit, f);
			return false;
		}
		f.at = to;
		f.motion = f.motion.scale(Extinguisher.DRAG).add(0, -Extinguisher.FALL, 0);
		return true;
	}

	private static void stick(LivingEntity e, Vec3 at, Flake f) {
		List<Clump> list = BODIES.computeIfAbsent(e.getId(), id -> new ArrayList<>());
		if (list.size() >= PER_BODY || RANDOM.nextInt(3) == 0) return;
		Vec3 local = at.subtract(e.position()).yRot(e.yBodyRot * Mth.DEG_TO_RAD);
		// The box is wider than the body that is in it.
		double half = e.getBbWidth() / 2, pull = Math.min(1, half * 0.82 / Math.max(0.01, Math.max(Math.abs(local.x), Math.abs(local.z))));
		list.add(new Clump(new Vec3(local.x * pull, Math.clamp(local.y, 0.1, e.getBbHeight()), local.z * pull), 0.07F + RANDOM.nextFloat() * 0.09F, f.color));
	}

	private static void land(ClientLevel level, BlockHitResult hit, Flake f) {
		Vec3 at = hit.getLocation();
		// What is already there grows, up to a proper pile.
		for (int i = PATCHES.size() - 1; i >= Math.max(0, PATCHES.size() - 260); i--) {
			Patch p = PATCHES.get(i);
			if (p.side != hit.getDirection() || p.at.distanceToSqr(at) > 0.035) continue;
			p.wide = Math.min(0.3F, p.wide + 0.012F);
			p.high = Math.min(p.side == Direction.UP ? 0.2F : 0.12F, p.high + 0.012F);
			p.lives = Math.min(260, p.lives + 6);
			if (RANDOM.nextInt(3) != 0) return;
			break;
		}
		if (PATCHES.size() >= LYING) PATCHES.removeFirst();
		PATCHES.add(new Patch(at, hit.getBlockPos().immutable(), hit.getDirection(), 0.07F + RANDOM.nextFloat() * 0.12F, f.color, LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(0.1))))));
	}

	private static boolean lie(ClientLevel level, Patch p) {
		if (++p.age > p.lives) return false;
		if (p.age % 8 == 0 && level.getBlockState(p.on).getCollisionShape(level, p.on).isEmpty() && level.getFluidState(p.on).isEmpty()) {
			// Its block is gone, so it falls.
			if (FLAKES.size() < FLYING) FLAKES.add(new Flake(p.at, Vec3.ZERO, 1, p.color, -1));
			return false;
		}
		// Thick foam runs down a wall, slower and slower.
		if (p.side.getAxis().isHorizontal() && p.age < 70) {
			double y = p.at.y - 0.006 * (1 - p.age / 70.0) * (p.high / 0.06);
			if (y > p.on.getY() + 0.05) p.at = new Vec3(p.at.x, y, p.at.z);
		}
		float left = Math.min(1, (p.lives - p.age) / 40F);
		p.shown += (p.wide * left - p.shown) * 0.35F;
		p.tall += (p.high * left - p.tall) * 0.3F;
		return true;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (FLAKES.isEmpty() && PATCHES.isEmpty() && BODIES.isEmpty()) return;
		ClientLevel level = Minecraft.getInstance().level;
		boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson();
		int own = Minecraft.getInstance().player.getId();
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			for (Flake f : FLAKES) {
				Vec3 at = f.before.lerp(f.at, partial).subtract(camera);
				float age = f.age + partial, s = (0.028F + 0.06F * Style.easeOut(age / 14)) * f.size * Math.min(1, (f.lives - age) / 7 + 0.15F);
				if (at.lengthSqr() < (first ? 0.15 : 1.6) || s <= 0) continue;
				cube(p, b, at, s, s, s, f.color, LightCoordsUtil.getLightCoords(level, BlockPos.containing(f.at)));
			}
			for (Patch c : PATCHES) {
				float w = c.shown, h = c.tall / 2;
				if (w <= 0.005F) continue;
				Vec3 up = Vec3.atLowerCornerOf(c.side.getUnitVec3i()), at = c.at.add(up.scale(h)).subtract(camera);
				Direction.Axis axis = c.side.getAxis();
				cube(p, b, at, axis == Direction.Axis.X ? h : w, axis == Direction.Axis.Y ? h : w, axis == Direction.Axis.Z ? h : w, c.color, c.light);
			}
			BODIES.forEach((id, list) -> {
				if (id == own && first || !(level.getEntity(id) instanceof LivingEntity e)) return;
				Vec3 foot = e.getPosition(partial).subtract(camera);
				float turn = -Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD;
				int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(e.getEyePosition()));
				for (Clump c : list) {
					float s = c.size * Math.min(1, (c.lives - c.age) / 25F) * Math.min(1, (c.age + 1) / 4F);
					cube(p, b, foot.add(c.at.yRot(turn)), s, s * 0.8F, s, c.color, light);
				}
			});
		});
	}

	/** Straight along the axes, like everything else in this world. */
	private static void cube(PoseStack.Pose p, VertexConsumer b, Vec3 at, float hx, float hy, float hz, int color, int light) {
		float x = (float) at.x, y = (float) at.y, z = (float) at.z;
		for (Direction d : Direction.values()) {
			float nx = d.getStepX(), ny = d.getStepY(), nz = d.getStepZ();
			// Faces that look away cost nothing.
			if ((x + nx * hx) * nx + (y + ny * hy) * ny + (z + nz * hz) * nz >= 0) continue;
			float ux = ny != 0 || nz != 0 ? 1 : 0, uz = nx != 0 ? 1 : 0, vy = ny == 0 ? 1 : 0, vz = ny != 0 ? 1 : 0;
			// Seen from outside the corners run against the clock, only then the light falls on the right side.
			boolean turned = nx + ny - nz > 0;
			// Foam is soft and lets light through: no side of it is really dark.
			float up = ny == 0 ? 0.85F : ny, flat = ny == 0 ? 0.53F : 0;
			for (int k = 0; k < 4; k++) {
				int i = turned ? 3 - k : k;
				float u = i == 0 || i == 3 ? -1 : 1, v = i < 2 ? -1 : 1;
				b.addVertex(p, x + (nx + ux * u) * hx, y + (ny + vy * v) * hy, z + (nz + uz * u + vz * v) * hz).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx * flat, up, nz * flat);
			}
		}
	}
}
