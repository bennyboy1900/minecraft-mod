package dev.lockout.client.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.lockout.Lockout;
import dev.lockout.events.OrbitMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The film of the orbital railgun: up from the place that gets hit, through the clouds, until the world is a ball, then
 * back behind the station that aims at it and loads. One does not see it shoot: the light goes on loading on the ground. Everything here is drawn into pictures of its own, the game is not touched.
 *
 * One unit is one block and the origin is the target. East is right, north is up as long as the camera looks down.
 */
public final class Orbit {
	/** In ticks: the camera starts to rise, is nearly there, stands still behind the station. */
	public static final float RISE = 20, SPACE = 72, BEHIND = 116;
	/** The station loads, the camera looks closer, everything gets bright, over. The same as {@link dev.lockout.events.Strikes#BACK}. */
	public static final float LOAD = 92, CLOSE = 126, FLASH = 143, END = 150;
	private static final double HIGH = 13000, FIRST = 14, LATER = HIGH * 0.62, RADIUS = 8000;
	private static final double SIDE = -84, NORTH = -84, ABOVE = HIGH + 205;
	private static final float FOV = 66;
	private static final int SHADOW = 2048, UNIFORMS = 16 * 13 + 64 * 3 + 16;

	static final RenderPassLayout HDR = RenderPassLayout.simple("lockout_orbit", GpuFormat.RGBA16_FLOAT);
	private static final RenderPassLayout HDR_DEPTH = RenderPassLayout.simple("lockout_orbit_depth", GpuFormat.RGBA16_FLOAT, GpuFormat.D32_FLOAT);
	private static final BindGroupLayout FRAME = BindGroupLayout.builder().withUniform("Orbit", UniformType.UNIFORM_BUFFER).build();
	private static final VertexFormat FACES = VertexFormat.builder(0).addAttribute("Position", GpuFormat.RGB32_FLOAT).addAttribute("Color", GpuFormat.RGBA8_UNORM).addAttribute("Normal", GpuFormat.RGBA8_SNORM).build();

	private static final RenderPipeline SKY = full("orbit_space", FRAME, Bloom.samplers("MapSampler")).build();
	private static final RenderPipeline STATION = station("orbit_station").withBindGroupLayout(Bloom.samplers("ShadowSampler")).withColorTargetState(ColorTargetState.DEFAULT).build();
	private static final RenderPipeline DARK = station("orbit_shadow").withShaderDefine("SHADOW").build();
	private static final RenderPipeline JOIN = full("orbit_join", Bloom.samplers("InSampler")).withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA))).build();
	static final RenderPipeline BRIGHT = full("orbit_glow", Bloom.samplers("InSampler")).withShaderDefine("STEP", 0).build();
	static final RenderPipeline ACROSS = full("orbit_glow", "_across", Bloom.samplers("InSampler")).withShaderDefine("STEP", 1).withShaderDefine("ACROSS").build();
	static final RenderPipeline DOWN = full("orbit_glow", "_down", Bloom.samplers("InSampler")).withShaderDefine("STEP", 1).build();
	private static final RenderPipeline LAST = full("orbit_final", FRAME, Bloom.samplers("InSampler", "NearSampler", "FarSampler", "WorldSampler")).build();

	/** A picture to draw into. */
	static final class Sheet {
		final GpuTexture texture;
		final GpuTextureView view;
		final int width, height;

		Sheet(String name, GpuFormat format, int width, int height) {
			this.width = width;
			this.height = height;
			var device = RenderSystem.getDevice();
			texture = device.createTexture(() -> "Lockout " + name, 15, format, width, height, 1, 1);
			view = device.createTextureView(texture);
		}

		void close() {
			view.close();
			texture.close();
		}
	}

	private static Sheet sky, big, depth, shadow, near, nearer, far, farther, world;
	private static MappableRingBuffer frame;
	private static GpuBuffer faces;
	private static int count;
	private static GpuTexture map;
	private static GpuTextureView mapView;
	private static int mapX, mapZ, kind;

	private Orbit() {
	}

	static RenderPipeline.Builder full(String shader, BindGroupLayout... layouts) {
		return full(shader, "", layouts);
	}

	/** One triangle over the whole picture */
	private static RenderPipeline.Builder full(String shader, String more, BindGroupLayout... layouts) {
		var b = RenderPipeline.builder().withLocation(Lockout.id("pipeline/" + shader + more)).withVertexShader("core/screentriangle").withFragmentShader(Lockout.id("core/" + shader)).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				// OpenGL paints without this, Vulkan does not.
				.withColorTargetState(ColorTargetState.DEFAULT);
		for (BindGroupLayout layout : layouts) b.withBindGroupLayout(layout);
		return b;
	}

	private static RenderPipeline.Builder station(String shader) {
		return RenderPipeline.builder().withLocation(Lockout.id("pipeline/" + shader)).withVertexShader(Lockout.id("core/orbit_station")).withFragmentShader(Lockout.id("core/" + shader)).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withVertexBinding(0, FACES).withCull(false).withBindGroupLayout(FRAME).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true));
	}

	// ------------------------------------------------------------------ the way of the camera

	private static double ease(double x) {
		x = Math.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	private static double smooth(double x) {
		x = Math.clamp(x, 0, 1);
		return x * x * x * (x * (x * 6 - 15) + 10);
	}

	/** Grows by the same factor in the same time at first, then runs out behind the station. */
	public static double height(double t) {
		double k = Math.max(0, (t - RISE) / (SPACE - RISE)), grown = Math.log(LATER / FIRST);
		if (t < SPACE) return FIRST * Math.exp(grown * Math.pow(k, 1.2));
		double speed = grown * 1.2 / (SPACE - RISE) * LATER, way = ABOVE - LATER;
		return ABOVE - way * Math.exp(-(t - SPACE) * speed / way);
	}

	public static float fov() {
		return FOV;
	}

	/** How much of the world is hidden behind the picture from space. @param roof blocks of free sight above the target */
	public static float share(double t, double roof) {
		return (float) ease((Math.log(Math.max(height(t), 1)) - Math.log(Math.clamp(roof * 0.75, 7, 170))) / 0.9);
	}

	// ------------------------------------------------------------------ what it needs

	public static boolean ready() {
		return map != null;
	}

	/** @param colours ARGB with the height in the highest byte, SIZE * SIZE */
	public static void map(int[] colours, int x, int z, int world) {
		int size = OrbitMap.SIZE, levels = 7;
		var device = RenderSystem.getDevice();
		if (map == null) {
			map = device.createTexture(() -> "Lockout map from space", 5, GpuFormat.RGBA8_UNORM, size, size, 1, levels);
			mapView = device.createTextureView(map);
		}
		mapX = x;
		mapZ = z;
		kind = world;
		float[] all = new float[size * size * 4];
		for (int i = 0; i < colours.length; i++) for (int k = 0; k < 4; k++) all[i * 4 + k] = colours[i] >> (k == 3 ? 24 : 16 - 8 * k) & 255;
		var encoder = device.createCommandEncoder();
		for (int level = 0; level < levels; level++, size /= 2) {
			ByteBuffer bytes = MemoryUtil.memAlloc(size * size * 4);
			try {
				for (int i = 0; i < size * size * 4; i++) bytes.put(i, (byte) Math.round(all[i]));
				encoder.writeToTexture(map, bytes, level, 0, 0, 0, size, size);
			} finally {
				MemoryUtil.memFree(bytes);
			}
			int half = size / 2;
			float[] next = new float[half * half * 4];
			for (int j = 0; j < half; j++) for (int i = 0; i < half; i++) for (int k = 0; k < 4; k++) {
				int o = (j * 2 * size + i * 2) * 4 + k;
				next[(j * half + i) * 4 + k] = (all[o] + all[o + 4] + all[o + size * 4] + all[o + size * 4 + 4]) / 4;
			}
			all = next;
		}
	}

	/** The faces that tools/make_station.py has written */
	private static void load() {
		if (faces != null) return;
		try (var in = new DataInputStream(new java.io.BufferedInputStream(Minecraft.getInstance().getResourceManager().open(Lockout.id("guns/station.bin")), 1 << 16))) {
			int n = in.readInt();
			ByteBuffer out = MemoryUtil.memAlloc(n * 6 * FACES.getVertexSize()).order(ByteOrder.nativeOrder());
			try {
				float[] at = new float[12];
				int[] open = new int[4], order = {0, 1, 2, 0, 2, 3};
				for (int i = 0; i < n; i++) {
					for (int k = 0; k < 12; k++) at[k] = in.readShort() / 128F;
					int r = in.readUnsignedByte(), g = in.readUnsignedByte(), b = in.readUnsignedByte(), stuff = in.readUnsignedByte() + 1;
					if (in.readUnsignedByte() > 0) stuff = -stuff;
					for (int k = 0; k < 4; k++) open[k] = in.readUnsignedByte();
					float ax = at[6] - at[0], ay = at[7] - at[1], az = at[8] - at[2], bx = at[9] - at[3], by = at[10] - at[4], bz = at[11] - at[5];
					float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, size = Math.max(1e-9F, Mth.sqrt(nx * nx + ny * ny + nz * nz));
					for (int k : order) {
						out.putFloat(at[k * 3]).putFloat(at[k * 3 + 1]).putFloat(at[k * 3 + 2]).put((byte) r).put((byte) g).put((byte) b).put((byte) open[k]);
						out.put((byte) Math.round(nx / size * 127)).put((byte) Math.round(ny / size * 127)).put((byte) Math.round(nz / size * 127)).put((byte) stuff);
					}
				}
				out.flip();
				faces = RenderSystem.getDevice().createBuffer(() -> "Lockout station", 32, out);
				count = n * 6;
			} finally {
				MemoryUtil.memFree(out);
			}
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** Pictures as big as the window, the station twice as big so that its edges get smooth. */
	private static void sheets(int w, int h) {
		if (sky != null && sky.width == w && sky.height == h) return;
		close();
		int two = w <= 2600 ? 2 : 1;
		sky = new Sheet("space", GpuFormat.RGBA16_FLOAT, w, h);
		big = new Sheet("station", GpuFormat.RGBA16_FLOAT, w * two, h * two);
		depth = new Sheet("station depth", GpuFormat.D32_FLOAT, w * two, h * two);
		shadow = new Sheet("station shadow", GpuFormat.D32_FLOAT, SHADOW, SHADOW);
		int w4 = Math.max(1, w / 4), h4 = Math.max(1, h / 4), w16 = Math.max(1, w / 16), h16 = Math.max(1, h / 16);
		near = new Sheet("glow", GpuFormat.RGBA16_FLOAT, w4, h4);
		nearer = new Sheet("glow 2", GpuFormat.RGBA16_FLOAT, w4, h4);
		far = new Sheet("wide glow", GpuFormat.RGBA16_FLOAT, w16, h16);
		farther = new Sheet("wide glow 2", GpuFormat.RGBA16_FLOAT, w16, h16);
		world = new Sheet("world", GpuFormat.RGBA8_UNORM, w, h);
	}

	/** Gives the memory back when nobody shoots any more. */
	public static void close() {
		if (sky == null) return;
		for (Sheet s : new Sheet[]{sky, big, depth, shadow, near, nearer, far, farther, world}) s.close();
		sky = null;
	}

	// ------------------------------------------------------------------ drawing

	static void pass(String name, RenderPassLayout layout, GpuTextureView to, RenderPipeline pipeline, java.util.function.Consumer<RenderPass> with) {
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Lockout " + name, layout, to)) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
			RenderSystem.bindDefaultUniforms(pass);
			with.accept(pass);
			pass.draw(3, 1, 0, 0);
		}
	}

	static void look(RenderPass pass, String name, GpuTextureView view) {
		pass.setUniform(name, view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
	}

	/**
	 * @param t ticks since the shot @param x where the target is, for the map @param day 0 to 1, how bright it is down there
	 * @param roof blocks of free sight above the target @param calm no jolts
	 */
	public static void draw(RenderTarget main, double t, double x, double z, float day, double roof, boolean calm) {
		float share = share(t, roof);
		double flash = ease((t - FLASH) / (END - FLASH));
		if (share <= 0 && t < 2 || map == null) return;
		sheets(main.width, main.height);
		load();
		double h = height(t), rate = height(t + 0.5) - height(t - 0.5);
		boolean seen = h > HIGH - 3000;

		// The camera
		double m = smooth((t - SPACE + 6) / (BEHIND - SPACE)), out = ease((t - 60) / 22), late = Math.max(0, t - 96), drift = late * late / (late + 16);
		double jolt = calm ? 0 : ease((t - LOAD) / 50) * 0.16;
		Vector3d eye = new Vector3d(-26 * out * (1 - m) + SIDE * m - 0.10 * drift, h - 0.62 * drift, -22 * out * (1 - m) + NORTH * m - 0.06 * drift);
		eye.add(Math.sin(t * 5.3) * jolt, Math.sin(t * 4.1) * jolt, Math.cos(t * 6.7) * jolt);
		Vector3d look = new Vector3d(0, -1, 0.02).mul(1 - m).add(new Vector3d(-34, HIGH, -52).sub(SIDE, ABOVE, NORTH).normalize().mul(m)).normalize();
		look.add(Math.sin(t * 6.1) * jolt * 0.006, 0, Math.cos(t * 7.3) * jolt * 0.006).normalize();
		Vector3d right = new Vector3d(look).cross(0, 0, -1).normalize(), up = new Vector3d(right).cross(look), back = new Vector3d(look).negate();
		double close = smooth((t - CLOSE) / (END + 4 - CLOSE));
		if (close > 0) {
			// It looks into the light, closer and closer.
			look.lerp(new Vector3d(0, HIGH - 130, 0).sub(eye).normalize(), close * 0.85).normalize();
			right.set(look).cross(0, 0, -1).normalize();
			up.set(right).cross(look);
			back.set(look).negate();
		}
		double high = Math.tan(Math.toRadians(FOV) / 2) * (1 - 0.62 * close), wide = high * main.width / main.height;

		// The same from the station: z is where it shoots, straight down. x goes west and y north.
		Vector3d se = station(eye.x, eye.y - HIGH, eye.z), sr = station(right), su = station(up), sb = station(back);
		Matrix4f view = rows(sr, -sr.dot(se), su, -su.dot(se), sb, -sb.dot(se), null);
		// Endless view, near is 1
		Matrix4f projection = new Matrix4f().zero().m00((float) (1 / wide)).m11((float) (1 / high)).m23(-1).m32(1);
		view = projection.mul(view, new Matrix4f());
		Vector3d sun = new Vector3d(-0.62, 0.62, -0.40).normalize(), ss = station(sun), lu = new Vector3d(0, 1, 0).cross(ss).normalize(), lv = new Vector3d(ss).cross(lu);
		double q = 140;
		Matrix4f light = rows(new Vector3d(lu).div(q), 0, new Vector3d(lv).div(q), 0, new Vector3d(ss).div(2 * q), 0.5, new Vector4f(0, 0, 0, 1));
		Matrix4f ring = new Matrix4f().rotateZ((float) (t * 0.006));

		double load = ease((t - LOAD) / 44), full = ease((t - CLOSE) / (END - CLOSE));
		Vector3d muzzle = new Vector3d(-eye.x, HIGH - 130 - eye.y, -eye.z);
		if (frame == null) frame = new MappableRingBuffer(() -> "Lockout orbit", 130, UNIFORMS);
		frame.rotate();
		try (var mapped = frame.currentBuffer().map(false, true)) {
			Std140Builder b = Std140Builder.intoBuffer(mapped.data());
			put(b, right, wide);
			put(b, up, high);
			put(b, back, t / 20);
			put(b, eye, eye.x * eye.x + eye.z * eye.z + eye.y * (eye.y + 2 * RADIUS));
			put(b, new Vector3d(-eye.x, -RADIUS - eye.y, -eye.z), RADIUS);
			put(b, sun, day);
			b.putVec4((float) (x - mapX), (float) (z - mapZ), (float) OrbitMap.SCALE, (float) OrbitMap.STRETCH);
			double cloud = Math.min(330, Math.max(roof * 1.5, 30));
			b.putVec4(share, (float) (Math.exp(-Math.pow((h - cloud) / (cloud * 0.52), 2)) * 1.1), (float) load, (float) full);
			b.putVec4(0, (float) flash, (float) ease((t - 4) / 10), calm || t > SPACE + 12 ? 0 : (float) Math.clamp(rate / h / 0.16, 0, 1));
			put(b, muzzle, main.width);
			b.putMat4f(view).putMat4f(ring).putMat4f(light);
			put(b, se, kind);
		}

		finish(main, share, seen);
	}

	/**
	 * The same world without the station, straight from above.
	 *
	 * @param h blocks above the ground @param share how much of it covers what the game has drawn @param yaw what is up in the picture
	 */
	public static void globe(RenderTarget main, double h, float share, float fov, float yaw, double seconds, double x, double z, float day) {
		if (share <= 0 || map == null) return;
		sheets(main.width, main.height);
		double high = Math.tan(Math.toRadians(fov) / 2), wide = high * main.width / main.height, turn = Math.toRadians(yaw);
		Vector3d look = new Vector3d(0, -1, 0), up = new Vector3d(-Math.sin(turn), 0, Math.cos(turn)), right = new Vector3d(look).cross(up), back = new Vector3d(0, 1, 0);
		Vector3d none = new Vector3d(0, -1, 0);
		if (frame == null) frame = new MappableRingBuffer(() -> "Lockout orbit", 130, UNIFORMS);
		frame.rotate();
		try (var mapped = frame.currentBuffer().map(false, true)) {
			Std140Builder b = Std140Builder.intoBuffer(mapped.data());
			put(b, right, wide);
			put(b, up, high);
			put(b, back, seconds);
			put(b, new Vector3d(0, h, 0), h * (h + 2 * RADIUS));
			put(b, new Vector3d(0, -RADIUS - h, 0), RADIUS);
			put(b, new Vector3d(-0.62, 0.62, -0.40).normalize(), day);
			b.putVec4((float) (x - mapX), (float) (z - mapZ), (float) OrbitMap.SCALE, (float) OrbitMap.STRETCH);
			b.putVec4(share, 0, 0, 0);
			b.putVec4(0, 0, 0, 0);
			put(b, none, main.width);
			Matrix4f same = new Matrix4f();
			b.putMat4f(same).putMat4f(same).putMat4f(same);
			put(b, none, kind);
		}
		finish(main, share, false);
	}

	/** Draws everything and lays it over the picture of the game. */
	private static void finish(RenderTarget main, float share, boolean seen) {
		var encoder = RenderSystem.getDevice().createCommandEncoder();
		if (share < 1) encoder.copyTextureToTexture(main.getColorTexture(), world.texture, 0, 0, 0, 0, 0, main.width, main.height);
		if (share > 0) {
			var samplers = RenderSystem.getSamplerCache();
			pass("space", HDR, sky.view, SKY, p -> {
				p.setUniform("Orbit", frame.currentBuffer());
				p.setUniform("MapSampler", mapView, samplers.getClampToEdge(FilterMode.LINEAR, true));
			});
			if (seen) {
				var dark = RenderPassDescriptor.builder(() -> "Lockout station shadow", RenderPassLayouts.DEPTH_ONLY);
				dark.withAttachment(shadow.view, 0F);
				try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(dark.build())) {
					station(p, DARK);
				}
				var all = RenderPassDescriptor.builder(() -> "Lockout station", HDR_DEPTH);
				all.withAttachment(big.view, new Vector4f(0, 0, 0, 0));
				all.withAttachment(depth.view, 0F);
				try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(all.build())) {
					p.setPipeline(RenderSystem.getCompiledPipeline(STATION, p.activeSubpass()));
					p.setUniform("ShadowSampler", shadow.view, samplers.getClampToEdge(FilterMode.NEAREST));
					station(p, STATION);
				}
				pass("station in space", HDR, sky.view, JOIN, p -> look(p, "InSampler", big.view));
			}
			pass("glow", HDR, near.view, BRIGHT, p -> look(p, "InSampler", sky.view));
			pass("glow", HDR, nearer.view, ACROSS, p -> look(p, "InSampler", near.view));
			pass("glow", HDR, near.view, DOWN, p -> look(p, "InSampler", nearer.view));
			pass("glow", HDR, far.view, ACROSS, p -> look(p, "InSampler", near.view));
			pass("glow", HDR, farther.view, ACROSS, p -> look(p, "InSampler", far.view));
			pass("glow", HDR, far.view, DOWN, p -> look(p, "InSampler", farther.view));
		}
		pass("film", RenderPassLayouts.COLOR_ONLY, main.getColorTextureView(), LAST, p -> {
			p.setUniform("Orbit", frame.currentBuffer());
			look(p, "InSampler", sky.view);
			look(p, "NearSampler", near.view);
			look(p, "FarSampler", far.view);
			look(p, "WorldSampler", world.view);
		});
	}

	private static void station(RenderPass pass, RenderPipeline pipeline) {
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("Orbit", frame.currentBuffer());
		pass.setVertexBuffer(0, faces.slice());
		pass.draw(count, 1, 0, 0);
	}

	private static Vector3d station(Vector3d v) {
		return station(v.x, v.y, v.z);
	}

	private static Vector3d station(double x, double y, double z) {
		return new Vector3d(-x, -z, -y);
	}

	static void put(Std140Builder b, Vector3d v, double w) {
		b.putVec4((float) v.x, (float) v.y, (float) v.z, (float) w);
	}

	private static Matrix4f rows(Vector3d a, double aw, Vector3d b, double bw, Vector3d c, double cw, Vector4f d) {
		Matrix4f m = new Matrix4f();
		m.setRow(0, new Vector4f((float) a.x, (float) a.y, (float) a.z, (float) aw));
		m.setRow(1, new Vector4f((float) b.x, (float) b.y, (float) b.z, (float) bw));
		m.setRow(2, new Vector4f((float) c.x, (float) c.y, (float) c.z, (float) cw));
		m.setRow(3, d == null ? new Vector4f(0, 0, 0, 1) : d);
		return m;
	}
}
