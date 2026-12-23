package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A world that is still loading: nothing is drawn but the ground around the feet, and every column of it falls into place
 * from above. Only the picture is empty, the blocks are always there.
 */
public final class WorldLoad {
	/** Drawn part of a column of blocks. Read by the threads that build the chunks. */
	private record Column(int low, int high) {
	}

	private record Falling(BlockPos pos, BlockState state, float at, float spin) {
	}

	private static final float FALL = 11;
	private static Map<Long, Column> shown;
	private static final List<Falling> FALLING = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static ClientLevel level;

	private WorldLoad() {
	}

	public static boolean active() {
		return shown != null;
	}

	/** Asked while chunks are built, from several threads. */
	public static boolean missing(int x, int y, int z) {
		Map<Long, Column> map = shown;
		if (map == null) return false;
		Column c = map.get(key(x, z));
		return c == null || y < c.low || y > c.high;
	}

	public static boolean hides(Entity entity) {
		return shown != null && missing(entity.getBlockX(), Mth.floor(entity.getY() + 0.2), entity.getBlockZ()) && entity != Minecraft.getInstance().player;
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	public static void clear() {
		if (shown == null) return;
		shown = null;
		FALLING.clear();
		level = null;
		Minecraft client = Minecraft.getInstance();
		if (client.level != null) client.levelExtractor.allChanged();
	}

	/** @param radius how far the ground reaches at the moment */
	public static void tick(float now, float radius) {
		Minecraft client = Minecraft.getInstance();
		if (shown != null && level != client.level) {
			shown = null;
			FALLING.clear();
		}
		boolean first = shown == null;
		if (first) {
			shown = new ConcurrentHashMap<>();
			level = client.level;
			client.levelExtractor.allChanged();
		}
		BlockPos feet = client.player.blockPosition();
		int r = Mth.ceil(radius);
		for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
			double far = Math.sqrt(dx * dx + dz * dz);
			if (far > radius) continue;
			int x = feet.getX() + dx, z = feet.getZ() + dz;
			Column before = shown.get(key(x, z));
			// Ragged at the bottom, like a piece torn out of the ground.
			int depth = 4 + Math.floorMod(x * 31 + z * 17 + x * z, 4) + (int) Math.max(0, 5 - far);
			int low = feet.getY() - depth, high = feet.getY() + 26;
			if (before != null && low >= before.low && high <= before.high + 8) continue;
			if (before != null) {
				Column wider = new Column(Math.min(low, before.low), Math.max(high, before.high));
				shown.put(key(x, z), wider);
				dirty(x, z, low, before.low);
				dirty(x, z, before.high, high);
				continue;
			}
			if (first && far < 2.5) {
				shown.put(key(x, z), new Column(low, high));
				dirty(x, z, low, high);
				continue;
			}
			// Not all at once: a few columns per tick, the near ones first.
			if (RANDOM.nextFloat() > 0.34F) continue;
			fall(x, z, low, high, now);
		}
		FALLING.removeIf(f -> {
			if (now < f.at + FALL) return false;
			BlockPos p = f.pos;
			if (RANDOM.nextInt(3) == 0) for (int i = 0; i < 3; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, f.state), p.getX() + RANDOM.nextDouble(), p.getY() + 1.05, p.getZ() + RANDOM.nextDouble(), 0, 0.05, 0);
			if (RANDOM.nextInt(14) == 0) {
				var sound = f.state.getSounds(level);
				float pitch = 0.7F + RANDOM.nextFloat() * 0.5F;
				sound.placeSound().ifPresent(s -> level.playLocalSound(p, s.value(), SoundSource.BLOCKS, 0.35F, pitch, false));
			}
			return true;
		});
	}

	/** Everything of the column that can be seen comes from above, the lowest block first. */
	private static void fall(int x, int z, int low, int high, float now) {
		int count = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = low; y <= high && count < 9; y++) {
			BlockState state = level.getBlockState(pos.set(x, y, z));
			if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) continue;
			boolean open = false;
			for (Direction d : Direction.values()) if (!level.getBlockState(pos.relative(d)).canOcclude()) open = true;
			if (!open) continue;
			FALLING.add(new Falling(pos.immutable(), state, now + count * 1.3F, RANDOM.nextFloat() * 50 - 25));
			count++;
		}
		// The column itself appears when its lowest block arrives. The others cover the same places on their way.
		LANDING.add(new Landing(x, z, low, high, now + FALL));
		shown.put(key(x, z), new Column(0, -1));
	}

	private record Landing(int x, int z, int low, int high, float at) {
	}

	private static final List<Landing> LANDING = new ArrayList<>();

	/** Puts the columns down whose blocks have arrived. */
	public static void land(float now) {
		if (shown == null) {
			LANDING.clear();
			return;
		}
		LANDING.removeIf(l -> {
			if (now < l.at) return false;
			shown.put(key(l.x, l.z), new Column(l.low, l.high));
			dirty(l.x, l.z, l.low, l.high);
			return true;
		});
	}

	private static void dirty(int x, int z, int low, int high) {
		if (high < low) return;
		int x0 = x - 1 >> 4, x1 = x + 1 >> 4, z0 = z - 1 >> 4, z1 = z + 1 >> 4;
		level.setSectionRangeDirty(x0, Math.max(level.getMinY(), low - 1) >> 4, z0, x1, high + 1 >> 4, z1);
	}

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		if (shown == null) return;
		for (Falling f : FALLING) {
			float t = Math.clamp((now - f.at) / FALL, 0, 1);
			if (now < f.at) continue;
			// Accelerates like a real fall and bounces a little at the end.
			float up = t < 0.8F ? 17 * (1 - t / 0.8F * (t / 0.8F)) : 0.35F * Mth.sin((t - 0.8F) / 0.2F * Mth.PI);
			float size = Math.min(1, t * 5);
			MovingBlockRenderState state = new MovingBlockRenderState();
			state.randomSeedPos = f.pos;
			state.blockPos = f.pos.above((int) up + 1);
			state.blockState = f.state;
			state.biome = level.getBiome(f.pos);
			state.cardinalLighting = level.cardinalLighting();
			state.lightEngine = level.getLightEngine();
			pose.pushPose();
			pose.translate(f.pos.getX() + 0.5 - camera.x, f.pos.getY() + up - camera.y, f.pos.getZ() + 0.5 - camera.z);
			pose.rotate(Axis.YP.rotationDegrees(f.spin * (1 - Math.min(1, t / 0.8F))));
			pose.scale(size, size, size);
			pose.translate(-0.5, 0, -0.5);
			out.submitMovingBlock(pose, state, 0);
			pose.popPose();
		}
	}

	public static BlockState air() {
		return Blocks.AIR.defaultBlockState();
	}
}
