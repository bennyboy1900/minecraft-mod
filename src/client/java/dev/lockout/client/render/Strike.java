package dev.lockout.client.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;

/** Draws the scope of the orbital railgun and the places it hits over the finished world. All the light is made in core/strike. */
public final class Strike {
	/** The shader knows the same number. */
	public static final int MOST = 4;

	/** @param dark 0 to 1 @param since seconds since the beam has arrived, negative before @param shot seconds since the shot @param crater its radius */
	public record Place(Vec3 at, float dark, float since, float shot, float crater, float seen) {
	}

	/** @param at middle of the block that would be hit, or null @param open 0 to 1 @param reach radius that gets hit */
	public record Scope(Vec3 at, float open, float reach, float loaded) {
	}

	private static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform("Strike", UniformType.UNIFORM_BUFFER).withUniform("WorldSampler", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER).build();
	private static final RenderPipeline PIPELINE = Orbit.full("strike", LAYOUT).build();
	private static Orbit.Sheet world;
	private static MappableRingBuffer frame;

	private Strike() {
	}

	public static void close() {
		if (world != null) world.close();
		world = null;
	}

	/** @param projection what the world was drawn with, walking included @param lens the same without the walking */
	public static void draw(RenderTarget main, Matrix4f projection, Matrix4f lens, Matrix4f view, Vec3 camera, List<Place> places, Scope scope, float seconds) {
		if (main.getColorTexture() == null || main.getDepthTextureView() == null) return;
		if (world == null || world.width != main.width || world.height != main.height) {
			close();
			world = new Orbit.Sheet("world below the scope", GpuFormat.RGBA8_UNORM, main.width, main.height);
		}
		// Walking swings the eye around a little. The light on the ground must not swing with it.
		Matrix4f eye = new Matrix4f(lens).invert().mul(projection).mul(view);
		Vector3f right = eye.getRow(0, new Vector3f()).normalize(), up = eye.getRow(1, new Vector3f()).normalize(), back = eye.getRow(2, new Vector3f()).normalize();
		Vec3 at = camera.add(new Vec3(right).scale(-eye.m30())).add(new Vec3(up).scale(-eye.m31())).add(new Vec3(back).scale(-eye.m32()));
		int count = Math.min(MOST, places.size());
		if (frame == null) frame = new MappableRingBuffer(() -> "Lockout strike", 130, 16 * (7 + 2 * MOST));
		frame.rotate();
		try (var mapped = frame.currentBuffer().map(false, true)) {
			Std140Builder b = Std140Builder.intoBuffer(mapped.data());
			put(b, right, 1 / lens.m00());
			put(b, up, 1 / lens.m11());
			put(b, back, seconds);
			b.putVec4(lens.m22(), lens.m32(), main.width, count);
			// Far out numbers get too coarse, the pattern of the blocks repeats anyway.
			b.putVec4((float) Mth.positiveModulo(at.x, 1024), (float) Mth.positiveModulo(at.y, 1024), (float) Mth.positiveModulo(at.z, 1024), 0);
			Vec3 aim = scope == null || scope.at == null ? Vec3.ZERO : scope.at.subtract(at);
			b.putVec4((float) aim.x, (float) aim.y, (float) aim.z, scope == null ? 0 : scope.open);
			b.putVec4(scope == null ? 0 : scope.reach, scope == null || scope.at == null ? 0 : 1, scope == null ? 0 : scope.loaded, (float) main.height / main.width);
			for (int i = 0; i < MOST; i++) {
				Vec3 there = i < count ? places.get(i).at.subtract(at) : Vec3.ZERO;
				b.putVec4((float) there.x, (float) there.y, (float) there.z, i < count ? places.get(i).dark : 0);
			}
			for (int i = 0; i < MOST; i++) {
				if (i < count) b.putVec4(places.get(i).since, places.get(i).shot, places.get(i).crater, places.get(i).seen);
				else b.putVec4(100, 0, 0, 0);
			}
		}
		var encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.copyTextureToTexture(main.getColorTexture(), world.texture, 0, 0, 0, 0, 0, main.width, main.height);
		try (RenderPass pass = encoder.createRenderPass(() -> "Lockout strike", RenderPassLayouts.COLOR_ONLY, main.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("Strike", frame.currentBuffer());
			pass.setUniform("WorldSampler", world.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.setUniform("DepthSampler", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.draw(3, 1, 0, 0);
		}
	}

	private static void put(Std140Builder b, Vector3f v, float w) {
		Orbit.put(b, new Vector3d(v), w);
	}
}
