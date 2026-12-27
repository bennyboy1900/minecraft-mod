package dev.lockout.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.lockout.Lockout;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * What polished cars mirror. A picture of everything around the car is made again and again from the blocks that are really
 * there, away from the game thread, and the shader core/racer looks into it for every pixel.
 */
public final class Mirror {
	private static final int WIDE = 256, HIGH = 128, FAR = 72, FADE = 65, REACH = (FAR >> 4) + 1, SIDE = 2 * REACH + 1;
	private static final Identifier PICTURE = Lockout.id("mirror");
	private static final BindGroupLayout SAMPLER = BindGroupLayout.builder().withUniform("MirrorSampler", UniformType.COMBINED_IMAGE_SAMPLER).build();

	private static final RenderPipeline SOLID = pipeline("racer").withColorTargetState(ColorTargetState.DEFAULT).build();
	private static final RenderPipeline GLASS = pipeline("racer_glass").withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build();
	private static final Function<Identifier, RenderType> PAINTS = Util.memoize(texture -> type("lockout_racer", SOLID, texture, false));
	private static final Function<Identifier, RenderType> WINDOWS = Util.memoize(texture -> type("lockout_racer_glass", GLASS, texture, true));

	/** One picture that is being worked on, with everything that the other thread may look at. */
	private record Job(ClientLevel level, LevelChunk[] chunks, int chunkX, int chunkZ, Vec3 from, Vector3f sky, Vector3f fog, Vector3f sun, Vector3f moon, float day, float dry, double clouds) {
	}

	/** Directions of the pixels, always the same. */
	private static final float[] TO = new float[WIDE * HIGH * 3];
	/** Colour of a block, 0 for those one can see through. In the highest byte how much it glows. */
	private static final Map<BlockState, Integer> LOOKS = new ConcurrentHashMap<>();
	private static final java.lang.reflect.Method SHADERS = iris();

	static {
		for (int y = 0; y < HIGH; y++) {
			double down = (y + 0.5) / HIGH * Math.PI;
			for (int x = 0; x < WIDE; x++) {
				double turn = ((x + 0.5) / WIDE - 0.5) * 2 * Math.PI;
				int o = (y * WIDE + x) * 3;
				TO[o] = (float) (Math.sin(down) * Math.sin(turn));
				TO[o + 1] = (float) Math.cos(down);
				TO[o + 2] = (float) (Math.sin(down) * Math.cos(turn));
			}
		}
	}

	private static TextureResources texture;
	private static NativeImage image;
	/** The picture before, the newest one, and what has come out of the other thread. */
	private static int[] before, next;
	private static volatile int[] ready;
	private static volatile boolean busy;
	private static long since, asked, frame;
	private static double nearest;
	private static ClientLevel world;

	private Mirror() {
	}

	private static RenderPipeline.Builder pipeline(String name) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
				.withLocation(Lockout.id("pipeline/" + name))
				.withVertexShader(Lockout.id("core/racer"))
				.withFragmentShader(Lockout.id("core/racer"))
				.withVertexBinding(0, DefaultVertexFormat.ENTITY)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withBindGroupLayout(BindGroupLayouts.LIGHTING)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
				.withBindGroupLayout(SAMPLER)
				.withDepthStencilState(DepthStencilState.DEFAULT);
	}

	private static RenderType type(String name, RenderPipeline pipeline, Identifier texture, boolean sorted) {
		var setup = RenderSetup.nonOitBuilder(pipeline)
				.withTexture("Sampler0", texture, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
				.withTexture("MirrorSampler", PICTURE, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR))
				.useLightmap();
		return RenderType.create(name, (sorted ? setup.sortOnUpload() : setup).createRenderSetup());
	}

	public static RenderType paint(Identifier texture) {
		return PAINTS.apply(texture);
	}

	public static RenderType window(Identifier texture) {
		return WINDOWS.apply(texture);
	}

	/** Shader packs of Iris replace all shaders and know nothing of this one. */
	private static java.lang.reflect.Method iris() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return null;
		try {
			return Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("isShaderPackInUse");
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	/** Whether the shader can be used. If not, the cars have to do with a simple shine. */
	public static boolean works() {
		return texture != null && !shaderPack();
	}

	/** Whether a shader pack is on, so that no shader of this mod can be used. */
	public static boolean shaderPack() {
		if (SHADERS == null) return false;
		try {
			return (boolean) SHADERS.invoke(SHADERS.getDeclaringClass().getMethod("getInstance").invoke(null));
		} catch (ReflectiveOperationException e) {
			return true;
		}
	}

	/** Windows have to be sorted in another way with improved transparency, and this shader can not do that. */
	public static boolean windows() {
		return works() && !Minecraft.getInstance().options.improvedTransparency().get();
	}

	/** Called for every car in every frame. The closest one is in the middle of the picture. */
	public static void look(Vec3 at, double far) {
		Minecraft game = Minecraft.getInstance();
		long now = Util.getNanos() / 1_000_000;
		if (game.level == null) return;
		if (world != game.level) {
			world = game.level;
			before = next = ready = null;
			nearest = Double.MAX_VALUE;
		}
		// Forget the last one when it is gone.
		if (now - asked > 250) nearest = Double.MAX_VALUE;
		if (far <= nearest + 1) {
			nearest = far;
			if (!busy && ready == null && now - asked >= 60) {
				asked = now;
				ask(game, at);
			}
		}
		if (now == frame) return;
		frame = now;
		show(now);
	}

	private static void ask(Minecraft game, Vec3 at) {
		ClientLevel level = game.level;
		int cx = Mth.floor(at.x) >> 4, cz = Mth.floor(at.z) >> 4;
		LevelChunk[] chunks = new LevelChunk[SIDE * SIDE];
		for (int x = 0; x < SIDE; x++) for (int z = 0; z < SIDE; z++) chunks[x + z * SIDE] = level.getChunkSource().getChunk(cx + x - REACH, cz + z - REACH, ChunkStatus.FULL, false);
		var probe = game.gameRenderer.mainCamera().attributeProbe();
		float sun = probe.getValue(EnvironmentAttributes.SUN_ANGLE, 1) * Mth.DEG_TO_RAD, moon = probe.getValue(EnvironmentAttributes.MOON_ANGLE, 1) * Mth.DEG_TO_RAD;
		Vector3fc sky = probe.getValue(EnvironmentAttributes.SKY_COLOR, 1), fog = probe.getValue(EnvironmentAttributes.FOG_COLOR, 1);
		Job job = new Job(level, chunks, cx - REACH, cz - REACH, at.add(0, 0.9, 0), new Vector3f(sky), new Vector3f(fog), new Vector3f(-Mth.sin(sun), Mth.cos(sun), 0), new Vector3f(-Mth.sin(moon), Mth.cos(moon), 0),
				Math.clamp(probe.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1), 0.06F, 1), 1 - level.getRainLevel(1), level.getGameTime() * 0.03);
		busy = true;
		Util.backgroundExecutor().execute(() -> {
			try {
				ready = picture(job);
			} catch (RuntimeException e) {
				// The world has changed under our hands. The next picture will be fine again.
			} finally {
				busy = false;
			}
		});
	}

	/** Fades from one picture to the next, so that nothing jumps while driving. */
	private static void show(long now) {
		int[] fresh = ready;
		if (fresh != null && (next == null || now - since >= FADE)) {
			before = next == null ? fresh : next;
			next = fresh;
			ready = null;
			since = now;
		} else if (next == null || before == next) return;
		float part = Math.min(1, (now - since) / (float) FADE);
		if (texture == null) {
			var device = RenderSystem.getDevice();
			var made = device.createTexture(() -> "Surroundings of the cars", 5, GpuFormat.RGBA8_UNORM, WIDE, HIGH, 1, 1);
			texture = new TextureResources(made, device.createTextureView(made), RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
			Minecraft.getInstance().getTextureManager().registerProvider(PICTURE, new ExternalTextureProvider(texture));
			image = new NativeImage(WIDE, HIGH, false);
		}
		int b = Math.round(part * 256), a = 256 - b;
		for (int i = 0; i < next.length; i++) {
			int p = before[i], q = next[i];
			int even = ((p & 0xFF00FF) * a + (q & 0xFF00FF) * b) >>> 8 & 0xFF00FF, odd = (p >>> 8 & 0xFF00FF) * a + (q >>> 8 & 0xFF00FF) * b & 0xFF00FF00;
			image.setPixel(i % WIDE, i / WIDE, even | odd);
		}
		image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
		if (part >= 1) before = next;
	}

	private static int[] picture(Job job) {
		int[] out = new int[WIDE * HIGH];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < out.length; i++) out[i] = ray(job, TO[i * 3], TO[i * 3 + 1], TO[i * 3 + 2], pos);
		return out;
	}

	/** From block to block until something is in the way. */
	private static int ray(Job job, float dx, float dy, float dz, BlockPos.MutableBlockPos pos) {
		double ox = job.from.x, oy = job.from.y, oz = job.from.z;
		int x = Mth.floor(ox), y = Mth.floor(oy), z = Mth.floor(oz), low = job.level.getMinY(), high = job.level.getMaxY();
		int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double stepX = Math.abs(1 / dx), stepY = Math.abs(1 / dy), stepZ = Math.abs(1 / dz);
		double nx = (dx > 0 ? x + 1 - ox : ox - x) * stepX, ny = (dy > 0 ? y + 1 - oy : oy - y) * stepY, nz = (dz > 0 ? z + 1 - oz : oz - z) * stepZ;
		double far = 0;
		int face = 1;
		int inX = Integer.MIN_VALUE, inY = 0, inZ = 0;
		LevelChunkSection section = null;
		boolean empty = true;
		while (far < FAR) {
			if (y < low || y > high) break;
			if (x >> 4 != inX || y >> 4 != inY || z >> 4 != inZ) {
				inX = x >> 4;
				inY = y >> 4;
				inZ = z >> 4;
				int cx = inX - job.chunkX, cz = inZ - job.chunkZ;
				LevelChunk chunk = cx < 0 || cz < 0 || cx >= SIDE || cz >= SIDE ? null : job.chunks[cx + cz * SIDE];
				section = chunk == null ? null : chunk.getSection(chunk.getSectionIndex(y));
				empty = section == null || section.hasOnlyAir();
			}
			if (!empty && far > 0) {
				BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
				if (!state.isAir()) {
					int look = LOOKS.computeIfAbsent(state, s -> look(job, s));
					if (look != 0) return hit(job, look, x, y, z, face, sx, sy, sz, dy, far, pos);
				}
			}
			if (nx < ny && nx < nz) {
				x += sx;
				far = nx;
				nx += stepX;
				face = 0;
			} else if (ny < nz) {
				y += sy;
				far = ny;
				ny += stepY;
				face = 1;
			} else {
				z += sz;
				far = nz;
				nz += stepZ;
				face = 2;
			}
		}
		return sky(job, dx, dy, dz);
	}

	private static int look(Job job, BlockState state) {
		boolean thick = state.canOcclude() || !state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES);
		int glow = state.getLightEmission();
		MapColor map = state.getMapColor(job.level, BlockPos.containing(job.from));
		if (!thick && glow == 0 && map != MapColor.SNOW) return 0;
		int c = map == MapColor.NONE ? 0xFFD8A0 : map.col, r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
		// Colours of a map are louder than those of the blocks.
		float grey = 0.3F * r + 0.55F * g + 0.15F * b, less = glow > 0 ? 1 : 0.82F;
		int red = Math.round(Mth.lerp(0.22F, r, grey) * less), green = Math.round(Mth.lerp(0.22F, g, grey) * less), blue = Math.round(Mth.lerp(0.22F, b, grey) * less);
		return (glow << 3 | 1) << 24 | red << 16 | green << 8 | blue;
	}

	private static int hit(Job job, int look, int x, int y, int z, int face, int sx, int sy, int sz, float dy, double far, BlockPos.MutableBlockPos pos) {
		int glow = look >>> 27;
		float bright;
		if (glow > 0) bright = 0.7F + glow * 0.02F;
		else {
			pos.set(face == 0 ? x - sx : x, face == 1 ? y - sy : y, face == 2 ? z - sz : z);
			float sky = job.level.getBrightness(LightLayer.SKY, pos) / 15F, lamp = job.level.getBrightness(LightLayer.BLOCK, pos) / 15F;
			bright = Math.max(sky * sky * job.day, lamp * lamp * 0.95F) * (face == 1 ? dy < 0 ? 1 : 0.5F : face == 2 ? 0.8F : 0.62F) + 0.02F;
		}
		float haze = (float) (far / FAR);
		haze *= haze * haze * 0.8F * job.day;
		float r = Mth.lerp(haze, (look >> 16 & 255) * bright, job.fog.x * 255), g = Mth.lerp(haze, (look >> 8 & 255) * bright, job.fog.y * 255), b = Mth.lerp(haze, (look & 255) * bright, job.fog.z * 255);
		return pack(r, g, b, glow > 9 ? 40 : 0);
	}

	private static int sky(Job job, float dx, float dy, float dz) {
		float up = Math.clamp(dy * 2.2F, 0, 1);
		up = up * (2 - up);
		float r = Mth.lerp(up, job.fog.x, job.sky.x), g = Mth.lerp(up, job.fog.y, job.sky.y), b = Mth.lerp(up, job.fog.z, job.sky.z);
		if (dy < 0) return pack(r * 200, g * 200, b * 200, 0);
		// Clouds as square as the real ones
		if (dy > 0.06F) {
			double cx = (job.from.x + job.clouds + dx / dy * 110) / 26, cz = (job.from.z + dz / dy * 110) / 26;
			if (cloud(Mth.floor(cx), Mth.floor(cz))) {
				float much = Math.min(1, (dy - 0.06F) * 6) * 0.75F, white = 0.1F + 0.9F * job.day;
				r = Mth.lerp(much, r, white);
				g = Mth.lerp(much, g, white);
				b = Mth.lerp(much, b, white);
			}
		}
		float sun = dx * job.sun.x + dy * job.sun.y + dz * job.sun.z, moon = dx * job.moon.x + dy * job.moon.y + dz * job.moon.z;
		float warm = job.dry * Math.max(0, sun);
		warm *= warm;
		warm *= warm;
		warm *= warm;
		warm *= warm;
		if (sun > 0.993F) return pack(255, 250, 225, 255 * job.dry);
		r += warm * 0.35F;
		g += warm * 0.3F;
		b += warm * 0.2F;
		if (moon > 0.996F && job.day < 0.6F) return pack(215, 225, 240, 60 * job.dry);
		return pack(r * 255, g * 255, b * 255, 0);
	}

	private static boolean cloud(int x, int z) {
		// Several fields next to each other belong together.
		int a = mix(x >> 1, z >> 1), b = mix(x, z);
		return (a & 7) < 2 && (b & 7) < 7 || (b & 31) == 0;
	}

	private static int mix(int x, int z) {
		int h = x * 0x27D4EB2D ^ z * 0x165667B1;
		h = (h ^ h >>> 15) * 0x2C1B3C6D;
		return h ^ h >>> 13;
	}

	private static int pack(float r, float g, float b, float a) {
		return Math.clamp(Math.round(a), 0, 255) << 24 | Math.clamp(Math.round(r), 0, 255) << 16 | Math.clamp(Math.round(g), 0, 255) << 8 | Math.clamp(Math.round(b), 0, 255);
	}
}
