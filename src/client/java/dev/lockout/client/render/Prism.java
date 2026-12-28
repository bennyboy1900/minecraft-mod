package dev.lockout.client.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** Draws all the light of the prism laser over the finished world. The light itself is made in core/prism. */
public final class Prism {
	/** The shader knows the same numbers. */
	public static final int PARTS = 32, MARKS = 32;

	/** @param size how thick @param hue 0 to 1 @param wall whether something throws it back at the end */
	public record Beam(Vec3 from, Vec3 to, float size, float hue, boolean wall) {
	}

	/** @param age seconds */
	public record Mark(Vec3 at, float age) {
	}

	private static final RenderPipeline LIGHT = Orbit.full("prism", BindGroupLayout.builder().withUniform("Prism", UniformType.UNIFORM_BUFFER).build(), Bloom.samplers("WorldSampler", "DepthSampler")).build();
	private static final Bloom BLOOM = new Bloom("the prism");
	private static MappableRingBuffer frame;

	private Prism() {
	}

	public static void close() {
		BLOOM.close();
	}

	/** See {@link Strike#draw}. @param dark 0 to 1 */
	public static void draw(RenderTarget main, Matrix4f projection, Matrix4f lens, Matrix4f view, Vec3 camera, List<Beam> beams, List<Mark> marks, float dark, float seconds) {
		if (main.getColorTexture() == null || main.getDepthTextureView() == null) return;
		BLOOM.open(main);
		Vector3f right = new Vector3f(), up = new Vector3f(), back = new Vector3f();
		Vec3 at = Strike.eye(projection, lens, view, camera, right, up, back);
		int count = Math.min(PARTS, beams.size());
		if (frame == null) frame = new MappableRingBuffer(() -> "Lockout prism", 130, 16 * (5 + 2 * PARTS + MARKS));
		frame.rotate();
		try (var mapped = frame.currentBuffer().map(false, true)) {
			Std140Builder b = Std140Builder.intoBuffer(mapped.data());
			Strike.put(b, right, 1 / lens.m00());
			Strike.put(b, up, 1 / lens.m11());
			Strike.put(b, back, seconds);
			b.putVec4(lens.m22(), lens.m32(), main.width, dark);
			b.putVec4((float) Mth.positiveModulo(at.x, 256), (float) Mth.positiveModulo(at.y, 256), (float) Mth.positiveModulo(at.z, 256), count);
			for (int i = 0; i < PARTS; i++) put(b, i < count ? beams.get(i).from.subtract(at) : Vec3.ZERO, i < count ? beams.get(i).size : 0);
			for (int i = 0; i < PARTS; i++) put(b, i < count ? beams.get(i).to.subtract(at) : Vec3.ZERO, i < count ? Math.clamp(beams.get(i).hue, 0, 0.99F) + (beams.get(i).wall ? 2 : 0) : 0);
			for (int i = 0; i < MARKS; i++) put(b, i < marks.size() ? marks.get(i).at.subtract(at) : Vec3.ZERO, i < marks.size() ? marks.get(i).age : 100);
		}
		BLOOM.shine(main, LIGHT, p -> p.setUniform("Prism", frame.currentBuffer()));
		BLOOM.lay(main, Bloom.LAY, p -> {
		});
	}

	private static void put(Std140Builder b, Vec3 v, float w) {
		b.putVec4((float) v.x, (float) v.y, (float) v.z, w);
	}
}
