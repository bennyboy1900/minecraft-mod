package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.GroundEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Pieces of the world as big as a chunk that fly around in one go. Their faces are collected once, then only moved. */
public final class Slabs {
	private static final int SHOWN = 12, UP = 20, TURN = 34, DOWN = 12;

	private static final class Slab {
		final Map<BlockPos, BlockState> blocks = new HashMap<>();
		/** Eleven numbers for every corner: place, picture, normal; colour and light behind them. */
		float[] corners;
		int[] looks;
		boolean flip;
		int x, z, top, high, age;
		/** This block is where the piece arrives, so that nothing flickers in between. */
		BlockPos check;
		int gone;

		double up(float t) {
			return GroundEvents.lifted(t) * high;
		}
	}

	private static final List<Slab> SLABS = new ArrayList<>();

	private Slabs() {
	}

	static void clear() {
		SLABS.clear();
	}

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("slab")) return false;
		ClientLevel level = Minecraft.getInstance().level;
		Slab s = new Slab();
		s.x = tag.getIntOr("x", 0) * 16;
		s.z = tag.getIntOr("z", 0) * 16;
		if (!level.hasChunk(s.x >> 4, s.z >> 4)) return true;
		s.flip = tag.getStringOr("kind", "").equals("flip");
		Map<BlockPos, BlockPos> real = new HashMap<>();
		if (s.flip) {
			s.top = tag.getIntOr("top", 64);
			int bottom = tag.getIntOr("bottom", level.getMinY());
			for (int i = 0; i < 256; i++) for (int y = 0; y < SHOWN * 2 + 32; y++) {
				BlockPos from = new BlockPos(s.x + (i & 15), y < SHOWN ? bottom + y : s.top + 1 + y - SHOWN * 2, s.z + (i >> 4));
				BlockState state = level.getBlockState(from);
				if (y < SHOWN * 2) state = GroundEvents.turned(state);
				if (state.isAir()) continue;
				BlockPos to = new BlockPos(i & 15, y, i >> 4);
				s.blocks.put(to, state);
				real.put(to, from);
			}
		} else {
			s.high = tag.getIntOr("high", 60);
			int[] tops = tag.getIntArray("tops").orElse(new int[256]);
			s.top = tops[120];
			for (int i = 0; i < 256; i++) for (int y = tops[i] - GroundEvents.depth(i & 15, i >> 4); y <= tops[i] + 30; y++) {
				BlockPos from = new BlockPos(s.x + (i & 15), y, s.z + (i >> 4));
				BlockState state = level.getBlockState(from);
				if (state.isAir()) continue;
				BlockPos to = new BlockPos(i & 15, y - s.top, i >> 4);
				s.blocks.put(to, state);
				real.put(to, from);
			}
			s.check = new BlockPos(s.x + 8, tops[136] + s.high, s.z + 8);
		}
		bake(s, level, real);
		SLABS.add(s);
		return true;
	}

	private static void bake(Slab s, ClientLevel level, Map<BlockPos, BlockPos> real) {
		var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		var colors = Minecraft.getInstance().getBlockColors();
		List<float[]> corners = new ArrayList<>();
		List<int[]> looks = new ArrayList<>();
		RandomSource random = RandomSource.create();
		List<BlockStateModelPart> parts = new ArrayList<>();
		s.blocks.forEach((pos, state) -> {
			boolean[] open = new boolean[7];
			boolean any = false;
			for (Direction d : Direction.values()) {
				BlockState next = s.blocks.get(pos.relative(d));
				open[d.ordinal()] = next == null || !next.canOcclude() || !next.isSolidRender();
				if (next != null && next == state && !state.canOcclude()) open[d.ordinal()] = state.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock;
				any |= open[d.ordinal()];
			}
			if (!any) return;
			open[6] = true;
			BlockPos from = real.get(pos);
			random.setSeed(state.getSeed(from));
			parts.clear();
			models.get(state).collectParts(random, parts);
			var tints = colors.getTintSources(state);
			Vec3 shift = state.getOffset(from);
			int light = LightCoordsUtil.pack(state.getLightEmission(), 15);
			for (BlockStateModelPart part : parts) for (int side = 0; side < 7; side++) {
				if (!open[side]) continue;
				Direction dir = side == 6 ? null : Direction.values()[side];
				for (BakedQuad quad : part.getQuads(dir)) {
					int tint = quad.materialInfo().tintIndex(), color = 0xFFFFFFFF;
					if (tint >= 0 && tint < tints.size() && tints.get(tint) != null) color = tints.get(tint).colorInWorld(state, level, from) | 0xFF000000;
					float[] c = new float[32];
					for (int k = 0; k < 4; k++) {
						var at = quad.position(k);
						long uv = quad.packedUV(k);
						c[k * 8] = (float) (pos.getX() + at.x() + shift.x);
						c[k * 8 + 1] = (float) (pos.getY() + at.y() + shift.y);
						c[k * 8 + 2] = (float) (pos.getZ() + at.z() + shift.z);
						c[k * 8 + 3] = net.minecraft.client.model.geom.builders.UVPair.unpackU(uv);
						c[k * 8 + 4] = net.minecraft.client.model.geom.builders.UVPair.unpackV(uv);
						// Plants are lit from above, like in the world.
						Direction n = dir == null && !state.canOcclude() ? Direction.UP : quad.direction();
						c[k * 8 + 5] = n.getStepX();
						c[k * 8 + 6] = n.getStepY();
						c[k * 8 + 7] = n.getStepZ();
					}
					corners.add(c);
					looks.add(new int[]{color, light});
				}
			}
		});
		s.corners = new float[corners.size() * 32];
		s.looks = new int[corners.size() * 2];
		for (int i = 0; i < corners.size(); i++) {
			System.arraycopy(corners.get(i), 0, s.corners, i * 32, 32);
			s.looks[i * 2] = looks.get(i)[0];
			s.looks[i * 2 + 1] = looks.get(i)[1];
		}
	}

	static void tick(ClientLevel level) {
		for (Iterator<Slab> all = SLABS.iterator(); all.hasNext(); ) {
			Slab s = all.next();
			s.age++;
			if (s.flip) {
				if (s.age >= UP + TURN + DOWN && !level.getBlockState(new BlockPos(s.x + 8, s.top, s.z + 8)).isAir()) s.gone++;
				if (s.gone > 3 || s.age > UP + TURN + DOWN + 40) all.remove();
				else if (s.age < UP + TURN + DOWN) for (int i = 0; i < 6; i++) {
					Vec3 at = middle(s, s.age).add((level.getRandom().nextDouble() - 0.5) * 18, -8, (level.getRandom().nextDouble() - 0.5) * 18);
					level.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()), at.x, at.y, at.z, 0, -0.1, 0);
				}
			} else {
				if (s.age > GroundEvents.RISE && !level.getBlockState(s.check).isAir()) s.gone++;
				// The sections of the world need a few frames until they are drawn.
				if (s.gone > 6 || s.age > GroundEvents.RISE + 80) all.remove();
			}
		}
	}

	/** Called while the own player moves: whoever stands on a flying piece goes up with it. */
	public static void carry(LocalPlayer player) {
		for (Slab s : SLABS) {
			if (s.flip || s.age > GroundEvents.RISE || !over(s, player)) continue;
			double step = s.up(s.age) - s.up(s.age - 1);
			player.setPos(player.getX(), player.getY() + step, player.getZ());
			player.resetFallDistance();
		}
	}

	private static boolean over(Slab s, LocalPlayer player) {
		AABB box = player.getBoundingBox();
		double y = player.getY() - s.up(Math.max(0, s.age - 1)) - s.top;
		return box.maxX > s.x && box.minX < s.x + 16 && box.maxZ > s.z && box.minZ < s.z + 16 && y > -3 && y < 34;
	}

	/** What the own player bumps into although it is no block of the world at the moment. */
	private static void collide(AABB box, List<VoxelShape> into) {
		for (Slab s : SLABS) {
			if (s.flip || s.gone > 0) continue;
			double up = s.up(Math.min(s.age, GroundEvents.RISE)) + s.top;
			AABB local = box.move(-s.x, -up, -s.z).inflate(1);
			if (local.maxX < -1 || local.maxZ < -1 || local.minX > 17 || local.minZ > 17) continue;
			for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(local.minX, local.minY, local.minZ), BlockPos.containing(local.maxX, local.maxY, local.maxZ))) {
				BlockState state = s.blocks.get(pos);
				if (state == null) continue;
				VoxelShape shape = state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
				if (!shape.isEmpty()) into.add(shape.move(pos.getX() + s.x, pos.getY() + up, pos.getZ() + s.z));
			}
		}
	}

	/** Works on the finished movement, because Lithium has its own way of asking for the blocks. */
	public static Vec3 stop(AABB box, Vec3 way) {
		List<VoxelShape> shapes = new ArrayList<>();
		collide(box.expandTowards(way), shapes);
		if (shapes.isEmpty()) return way;
		double y = net.minecraft.world.phys.shapes.Shapes.collide(Direction.Axis.Y, box, shapes, way.y);
		box = box.move(0, y, 0);
		double x = net.minecraft.world.phys.shapes.Shapes.collide(Direction.Axis.X, box, shapes, way.x);
		box = box.move(x, 0, 0);
		return new Vec3(x, y, net.minecraft.world.phys.shapes.Shapes.collide(Direction.Axis.Z, box, shapes, way.z));
	}

	public static boolean any() {
		return !SLABS.isEmpty();
	}

	private static double height(float t) {
		if (t < UP) return Style.easeOut(t / UP) * 30;
		if (t < UP + TURN) return 30 + Math.sin((t - UP) / TURN * Math.PI) * 3;
		float k = Math.min(1, (t - UP - TURN) / DOWN);
		return 30 * (1 - k * k * k);
	}

	private static Vec3 middle(Slab s, float t) {
		return new Vec3(s.x + 8, s.top + 1 - SHOWN + height(t), s.z + 8);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		for (Slab s : SLABS) {
			pose.pushPose();
			if (s.flip) {
				float t = s.age + partial;
				Vec3 at = middle(s, t);
				float k = Math.clamp((t - UP + 4) / (TURN + 4), 0F, 1F);
				k = k * k * (3 - 2 * k);
				pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
				pose.rotate(Axis.XP.rotationDegrees(180 * k));
				pose.translate(-8, -SHOWN, -8);
				// A hair smaller, so that it does not fight with the walls of the hole.
				pose.translate(8, 0, 8);
				pose.scale(0.999F, 1, 0.999F);
				pose.translate(-8, 0, -8);
			} else {
				double up = Math.min(s.up(Math.max(0, s.age - 1)), s.high) * (1 - partial) + s.up(s.age) * partial;
				pose.translate(s.x - camera.x, s.top + up - camera.y, s.z - camera.z);
			}
			out.submitCustomGeometry(pose, RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS), (p, buffer) -> {
				float[] c = s.corners;
				for (int q = 0; q < s.looks.length / 2; q++) {
					int color = s.looks[q * 2], light = s.looks[q * 2 + 1];
					for (int i = q * 32; i < q * 32 + 32; i += 8) {
						buffer.addVertex(p, c[i], c[i + 1], c[i + 2]).setColor(color).setUv(c[i + 3], c[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, c[i + 5], c[i + 6], c[i + 7]);
					}
				}
			});
			pose.popPose();
		}
		for (String id : List.of("chunk_flip", "chunk_fly")) {
			EventView.Live live = EventView.get(id);
			if (live != null && !live.started()) live.data().getListOrEmpty("chunks").forEach(t -> border(pose, out, camera, (CompoundTag) t, live.begin() - now));
		}
	}

	/** Light shines out of the crack around the chunk. */
	private static void border(PoseStack pose, SubmitNodeCollector out, Vec3 camera, CompoundTag tag, float left) {
		double x = tag.getIntOr("x", 0) * 16, z = tag.getIntOr("z", 0) * 16, y = camera.y - 12, high = 14 + 3 * Math.sin(left * 0.3);
		float a = 0.25F + 0.5F * (1 - Math.min(1, left / 80));
		Vec3[] v = {new Vec3(x, y, z), new Vec3(x + 16, y, z), new Vec3(x + 16, y, z + 16), new Vec3(x, y, z + 16)};
		for (int i = 0; i < 4; i++) World3D.glow(pose, out, camera, v[i], v[(i + 1) % 4], v[(i + 1) % 4].add(0, high, 0), v[i].add(0, high, 0), Style.alpha(0xFFFFC46B, a), Style.alpha(0xFFFFC46B, 0));
	}
}
