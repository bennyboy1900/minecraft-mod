package dev.lockout.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderPassLayouts;

import java.util.function.Consumer;

/**
 * Light that is brighter than white. It is drawn into a picture of its own, what is too bright there runs over its edges, and then all
 * of it is laid over the world. Every weapon that shines has one of these.
 */
final class Bloom {
	/** Says how much of the world stays in its alpha. Needs LightSampler, NearSampler, FarSampler and WorldSampler to be put over the world. */
	static final BindGroupLayout OVER = samplers("WorldSampler", "LightSampler", "NearSampler", "FarSampler");
	static final RenderPipeline LAY = Orbit.full("glow_over", OVER).build();

	private final String name;
	private Orbit.Sheet world, light, near, nearer, far, farther;

	Bloom(String name) {
		this.name = name;
	}

	static BindGroupLayout samplers(String... names) {
		var all = BindGroupLayout.builder();
		for (String name : names) all.withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER);
		return all.build();
	}

	/** Copies the finished world, so that it can be read while it is painted over. */
	void open(RenderTarget main) {
		int w = main.width, h = main.height;
		if (world == null || world.width != w || world.height != h) {
			close();
			world = new Orbit.Sheet("world below " + name, GpuFormat.RGBA8_UNORM, w, h);
			light = new Orbit.Sheet("light of " + name, GpuFormat.RGBA16_FLOAT, w, h);
			near = small("glow", 4);
			nearer = small("glow 2", 4);
			far = small("wide glow", 16);
			farther = small("wide glow 2", 16);
		}
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), world.texture, 0, 0, 0, 0, 0, w, h);
	}

	private Orbit.Sheet small(String what, int by) {
		return new Orbit.Sheet(what + " of " + name, GpuFormat.RGBA16_FLOAT, Math.max(1, world.width / by), Math.max(1, world.height / by));
	}

	void close() {
		if (world == null) return;
		for (Orbit.Sheet s : new Orbit.Sheet[]{world, light, near, nearer, far, farther}) s.close();
		world = null;
	}

	/** Draws the light and lets it run over. @param with sets what the shader needs besides WorldSampler and DepthSampler */
	void shine(RenderTarget main, RenderPipeline pipeline, Consumer<RenderPass> with) {
		Orbit.pass(name + " light", Orbit.HDR, light.view, pipeline, p -> {
			with.accept(p);
			below(p, main);
		});
		Orbit.pass("glow", Orbit.HDR, near.view, Orbit.BRIGHT, p -> Orbit.look(p, "InSampler", light.view));
		Orbit.pass("glow", Orbit.HDR, nearer.view, Orbit.ACROSS, p -> Orbit.look(p, "InSampler", near.view));
		Orbit.pass("glow", Orbit.HDR, near.view, Orbit.DOWN, p -> Orbit.look(p, "InSampler", nearer.view));
		Orbit.pass("glow", Orbit.HDR, far.view, Orbit.ACROSS, p -> Orbit.look(p, "InSampler", near.view));
		Orbit.pass("glow", Orbit.HDR, farther.view, Orbit.ACROSS, p -> Orbit.look(p, "InSampler", far.view));
		Orbit.pass("glow", Orbit.HDR, far.view, Orbit.DOWN, p -> Orbit.look(p, "InSampler", farther.view));
	}

	/** The world and how far away everything in it is */
	void below(RenderPass p, RenderTarget main) {
		Orbit.look(p, "WorldSampler", world.view);
		GpuTextureView depth = main.getDepthTextureView();
		p.setUniform("DepthSampler", depth, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
	}

	/** Lays the light over the world. */
	void lay(RenderTarget main, RenderPipeline pipeline, Consumer<RenderPass> with) {
		Orbit.pass(name, RenderPassLayouts.COLOR_ONLY, main.getColorTextureView(), pipeline, p -> {
			Orbit.look(p, "WorldSampler", world.view);
			Orbit.look(p, "LightSampler", light.view);
			Orbit.look(p, "NearSampler", near.view);
			Orbit.look(p, "FarSampler", far.view);
			with.accept(p);
		});
	}
}
