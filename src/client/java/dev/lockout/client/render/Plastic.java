package dev.lockout.client.render;

import dev.lockout.client.mixin.SpriteContentsAccessor;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** The whole world made of plastic bricks: plain colours, bright and dark edges, and studs wherever a top lies open. */
public final class Plastic {
	/** The three spots of a texture that give the colour of the face, its lit edge and its edge in the shade. */
	private record Paint(long plain, long bright, long dark, float solid) {
	}

	private static final double NEAR = 44, FAR = 110, EDGE = 1 / 16.0, LIP = 0.22;
	private static final Map<TextureAtlasSprite, Paint> PAINTS = new ConcurrentHashMap<>();
	private static final Map<BlockState, Model> MODELS = new ConcurrentHashMap<>();
	private static volatile boolean on;
	private static volatile BlockPos middle = BlockPos.ZERO;
	private static ClientLevel level;

	private Plastic() {
	}

	/** Once per tick. The sections around the player are built again when the event starts or ends. */
	public static void tick(boolean wanted) {
		Minecraft client = Minecraft.getInstance();
		if (client.level != level) {
			level = client.level;
			on = false;
		}
		if (client.level == null || client.player == null) return;
		if (wanted != on) {
			on = wanted;
			MODELS.clear();
			PAINTS.clear();
			middle = client.player.blockPosition();
			client.levelExtractor.allChanged();
		} else if (on && middle.distSqr(client.player.blockPosition()) > 26 * 26) {
			// Round studs are only made close by, so they have to follow.
			BlockPos before = middle;
			middle = client.player.blockPosition();
			int r = 4;
			for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -2; y <= 2; y++) {
				if (Math.max(Math.abs(x), Math.abs(z)) > 3 && before.distSqr(middle) < 80 * 80) continue;
				client.level.setSectionDirtyWithNeighbors((middle.getX() >> 4) + x, (middle.getY() >> 4) + y, (middle.getZ() >> 4) + z);
			}
		}
	}

	public static BlockStateModel wrap(BlockState state, BlockStateModel model) {
		if (!on || model instanceof Model) return model;
		Model made = MODELS.get(state);
		if (made == null || made.real != model) MODELS.put(state, made = new Model(state, model));
		return made;
	}

	// ------------------------------------------------------------------ colours

	private static Paint paint(TextureAtlasSprite sprite) {
		return PAINTS.computeIfAbsent(sprite, s -> {
			var contents = s.contents();
			var image = ((SpriteContentsAccessor) (Object) contents).lockout$image();
			int w = contents.width(), h = contents.height(), count = 0;
			double r = 0, g = 0, b = 0;
			int[] pixels = new int[w * h];
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
				int c = pixels[x + y * w] = image.getPixel(x, y);
				if (ARGB.alpha(c) < 128) continue;
				count++;
				r += ARGB.red(c);
				g += ARGB.green(c);
				b += ARGB.blue(c);
			}
			if (count == 0) return new Paint(0, 0, 0, 0);
			r /= count;
			g /= count;
			b /= count;
			int plain = 0, bright = 0, dark = 0;
			double best = 1e9, high = -1e9, low = 1e9, middle = r + g + b;
			for (int i = 0; i < pixels.length; i++) {
				int c = pixels[i];
				if (ARGB.alpha(c) < 128) continue;
				double dr = ARGB.red(c) - r, dg = ARGB.green(c) - g, db = ARGB.blue(c) - b, off = dr * dr + dg * dg + db * db, light = ARGB.red(c) + ARGB.green(c) + ARGB.blue(c);
				if (off < best) {
					best = off;
					plain = i;
				}
				// Not too far away from the colour of the brick, else single ores would paint the edges.
				double pull = Math.abs(light - middle) > 170 ? 400 : 0;
				if (light - pull > high) {
					high = light - pull;
					bright = i;
				}
				if (light + pull < low) {
					low = light + pull;
					dark = i;
				}
			}
			return new Paint(spot(s, plain, w, h), spot(s, bright, w, h), spot(s, dark, w, h), (float) count / pixels.length);
		});
	}

	private static long spot(TextureAtlasSprite s, int i, int w, int h) {
		return UVPair.pack(s.getU((i % w + 0.5F) / w), s.getV((i / w + 0.5F) / h));
	}

	// ------------------------------------------------------------------ shapes

	private static BakedQuad quad(BakedQuad like, Direction face, long uv, Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d) {
		return new BakedQuad(a, b, c, d, uv, uv, uv, uv, face, like.materialInfo());
	}

	private static Vector3f mix(Vector3fc a, Vector3fc b, double t) {
		return new Vector3f(a).lerp(b, (float) t);
	}

	/** A plain field with a frame around it, so that every brick can be told from the next. */
	private static void framed(BakedQuad q, Paint paint, List<BakedQuad> out) {
		Vector3fc a = q.position0(), b = q.position1(), c = q.position2(), d = q.position3();
		float w = a.distance(d), h = a.distance(b);
		if (w < 0.3 || h < 0.3) {
			out.add(quad(q, q.direction(), paint.plain, a, b, c, d));
			return;
		}
		double u = EDGE / w, v = EDGE / h;
		Vector3f top = new Vector3f(a).add(d).sub(b).sub(c);
		// Whichever pair of corners lies higher gets the light.
		boolean first = top.y > 0.01 || Math.abs(top.y) <= 0.01;
		Vector3f ad = mix(a, d, u), da = mix(d, a, u), bc = mix(b, c, u), cb = mix(c, b, u);
		Vector3f i0 = mix(ad, bc, v), i1 = mix(bc, ad, v), i2 = mix(cb, da, v), i3 = mix(da, cb, v);
		out.add(quad(q, q.direction(), paint.plain, i0, i1, i2, i3));
		long up = first ? paint.bright : paint.dark, down = first ? paint.dark : paint.bright;
		out.add(quad(q, q.direction(), up, a, i0, i3, d));
		out.add(quad(q, q.direction(), down, i1, b, c, i2));
		out.add(quad(q, q.direction(), paint.bright, a, b, i1, i0));
		out.add(quad(q, q.direction(), paint.dark, i3, i2, c, d));
	}

	/** Four studs on a whole top, one on every quarter that is covered. */
	private static void studs(BakedQuad q, Paint paint, int fine, List<BakedQuad> out) {
		float x0 = 9, z0 = 9, x1 = -9, z1 = -9, y = q.position0().y();
		for (int i = 0; i < 4; i++) {
			Vector3fc p = q.position(i);
			x0 = Math.min(x0, p.x());
			x1 = Math.max(x1, p.x());
			z0 = Math.min(z0, p.z());
			z1 = Math.max(z1, p.z());
			if (Math.abs(p.y() - y) > 0.01) return;
		}
		int parts = fine == 0 ? 10 : 4;
		float r = fine == 0 ? 0.15F : 0.19F, high = 0.1F, turn = fine == 0 ? 0 : (float) Math.PI / 4;
		for (int sx = 0; sx < 2; sx++) for (int sz = 0; sz < 2; sz++) {
			float cx = 0.25F + sx * 0.5F, cz = 0.25F + sz * 0.5F;
			if (cx - 0.24F < x0 || cx + 0.24F > x1 || cz - 0.24F < z0 || cz + 0.24F > z1) continue;
			Vector3f[] low = new Vector3f[parts], top = new Vector3f[parts];
			for (int i = 0; i < parts; i++) {
				double a = turn + Math.PI * 2 * i / parts;
				low[i] = new Vector3f(cx + (float) Math.cos(a) * r, y, cz + (float) Math.sin(a) * r);
				top[i] = new Vector3f(low[i]).add(0, high, 0);
			}
			for (int i = 0; i < parts; i++) {
				int k = (i + 1) % parts;
				double a = turn + Math.PI * 2 * (i + 0.5) / parts;
				Direction side = Direction.getApproximateNearest(Math.cos(a), 0, Math.sin(a));
				out.add(quad(q, side, paint.dark, top[k], low[k], low[i], top[i]));
			}
			// The lid out of strips, seen from above against the clock.
			for (int i = 0; i < parts / 2 - 1; i++) out.add(quad(q, Direction.UP, i == 0 && fine == 0 ? paint.bright : paint.bright, top[(parts - i) % parts], top[parts - i - 1], top[i + 1], top[i]));
		}
	}

	// ------------------------------------------------------------------ model

	private static final class Part implements BlockStateModelPart {
		private final BlockStateModelPart real;
		private final Map<Direction, List<BakedQuad>> sides = new EnumMap<>(Direction.class);
		private final List<BakedQuad> loose;

		Part(BlockStateModelPart real, BlockState state, int fine) {
			this.real = real;
			for (Direction d : Direction.values()) sides.put(d, make(real.getQuads(d), state, fine));
			loose = make(real.getQuads(null), state, fine);
		}

		private static boolean lip(BakedQuad q) {
			return q.materialInfo().sprite().contents().name().getPath().endsWith("grass_block_side_overlay");
		}

		private static List<BakedQuad> make(List<BakedQuad> quads, BlockState state, int fine) {
			if (quads.isEmpty()) return quads;
			List<BakedQuad> out = new ArrayList<>();
			boolean leaves = state.getBlock() instanceof LeavesBlock;
			boolean lip = quads.stream().anyMatch(Part::lip);
			for (BakedQuad q : quads) {
				Paint paint = paint(q.materialInfo().sprite());
				if (lip(q)) {
					// The green lip of a grass block, straight and as thick as an edge brick.
					Vector3fc a = q.position0(), b = q.position1(), c = q.position2(), d = q.position3();
					boolean up = a.y() > b.y();
					Vector3f m = mix(a, b, LIP), n = mix(d, c, LIP);
					if (up) out.add(quad(q, q.direction(), paint.bright, a, m, n, d));
					else out.add(q);
					continue;
				}
				// The earth ends where the lip begins. Two faces in the same place would flicker with every step.
				if (lip && q.position0().y() > q.position1().y()) {
					q = quad(q, q.direction(), paint.plain, mix(q.position0(), q.position1(), LIP), q.position1(), q.position2(), mix(q.position3(), q.position2(), LIP));
				}
				// Flowers, grass, glass and rails keep their picture. A flat colour would only be a board.
				if (paint.solid < 0.93F && !leaves) {
					out.add(q);
					if (q.direction() == Direction.UP && fine < 2 && state.isSolidRender()) studs(q, paint, fine, out);
					continue;
				}
				if (fine == 2) out.add(quad(q, q.direction(), paint.plain, q.position0(), q.position1(), q.position2(), q.position3()));
				else framed(q, paint, out);
				if (q.direction() == Direction.UP && fine < 2) studs(q, paint, fine, out);
			}
			return List.copyOf(out);
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable Direction direction) {
			return direction == null ? loose : sides.get(direction);
		}

		@Override
		public boolean useAmbientOcclusion() {
			return real.useAmbientOcclusion();
		}

		@Override
		public Material.Baked particleMaterial() {
			return real.particleMaterial();
		}

		@Override
		public int materialFlags() {
			return real.materialFlags();
		}
	}

	private static final class Model implements BlockStateModel {
		private final BlockState state;
		private final BlockStateModel real;
		@SuppressWarnings("unchecked")
		private final Map<BlockStateModelPart, Part>[] parts = new Map[]{new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), new ConcurrentHashMap<>()};

		Model(BlockState state, BlockStateModel real) {
			this.state = state;
			this.real = real;
		}

		private void collect(RandomSource random, List<BlockStateModelPart> output, int fine) {
			List<BlockStateModelPart> list = new ArrayList<>();
			real.collectParts(random, list);
			if (parts[fine].size() > 48) parts[fine].clear();
			for (BlockStateModelPart part : list) output.add(parts[fine].computeIfAbsent(part, p -> new Part(p, state, fine)));
		}

		@Override
		public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
			collect(random, output, 0);
		}

		@Override
		public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<@Nullable Direction> cullTest) {
			double far = Math.sqrt(pos.distSqr(middle));
			List<BlockStateModelPart> list = new ArrayList<>();
			collect(random, list, far < NEAR ? 0 : far < FAR ? 1 : 2);
			for (BlockStateModelPart part : list) part.emitQuads(emitter, cullTest);
		}

		@Override
		public Material.Baked particleMaterial() {
			return real.particleMaterial();
		}

		@Override
		public int materialFlags() {
			return real.materialFlags();
		}
	}
}
