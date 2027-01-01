package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Phase;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Zombies that dig themselves out of the ground: first the hands, then they push themselves up. */
public final class RiseView {
	private static final int STAYS = 110;

	private record Rise(float since, Vec3 at) {
	}

	/** The earth that is thrown out. It lies there for a while. */
	private record Hole(Vec3 at, float since, String block, int seed) {
	}

	/** Somebody who is pulled into the ground by ants. */
	private record Sink(float since, float ticks, Vec3 at, double wide) {
	}

	private record Look(float t, float time, int seed) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:rise");
	private static final Map<Integer, Rise> RISES = new HashMap<>();
	private static final Map<Integer, Sink> SINKS = new HashMap<>();
	private static final List<Hole> HOLES = new ArrayList<>();

	private RiseView() {
	}

	static void clear() {
		RISES.clear();
		SINKS.clear();
		HOLES.clear();
	}

	static void accept(CompoundTag tag, Vec3 at, float now) {
		RISES.put(tag.getIntOr("entity", -1), new Rise(now, at));
		HOLES.add(new Hole(at, now, BuiltInRegistries.BLOCK.getKey(Block.stateById(tag.getIntOr("block", 1)).getBlock()).toString(), tag.getIntOr("entity", 0)));
	}

	static void sink(CompoundTag tag, Vec3 at, float now) {
		SINKS.put(tag.getIntOr("entity", -1), new Sink(now, tag.getIntOr("ticks", 40), at, tag.getDoubleOr("wide", 0.6)));
		HOLES.add(new Hole(at, now + 8, BuiltInRegistries.BLOCK.getKey(Block.stateById(tag.getIntOr("block", 1)).getBlock()).toString(), tag.getIntOr("entity", 0)));
	}

	static void tick() {
		float now = EventView.now();
		SINKS.values().removeIf(s -> now > s.since + s.ticks + 14 || now < s.since - 20);
		RISES.values().removeIf(r -> now > r.since + Phase.RISES + 12 || now < r.since - 20);
		HOLES.removeIf(h -> now > h.since + STAYS || now < h.since - 20);
	}

	public static void extract(Entity entity, EntityRenderState state) {
		Rise r = RISES.get(entity.getId());
		if (r == null) {
			state.setData(LOOK, null);
			Sink s = SINKS.get(entity.getId());
			if (s != null) light(state, s.at);
			return;
		}
		float now = EventView.now();
		state.setData(LOOK, new Look((now - r.since) / Phase.RISES, now, entity.getId()));
		light(state, r.at);
	}

	/** Below the ground it is dark. What looks out of it is not. */
	private static void light(EntityRenderState state, Vec3 at) {
		BlockPos cell = BlockPos.containing(at.x, at.y + 0.6, at.z);
		var level = Minecraft.getInstance().level;
		state.lightCoords = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, cell), level.getBrightness(LightLayer.SKY, cell));
		state.shadowPieces.clear();
	}

	private static float step(float from, float to, float t) {
		return Style.easeInOut(Math.clamp((t - from) / (to - from), 0F, 1F));
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof EntityRenderState s) || !(model instanceof HumanoidModel<?> m)) return;
		Look l = s.getData(LOOK);
		if (l == null || l.t > 1.25F) return;
		// Straight up through the earth, then flat on the ground to push, then as always.
		float push = step(0.34F, 0.5F, l.t), done = step(0.9F, 1.2F, l.t);
		for (int i = -1; i <= 1; i += 2) {
			ModelPart arm = i > 0 ? m.leftArm : m.rightArm;
			float claw = Mth.sin(l.time * 0.75F + i * 1.5F + l.seed);
			float x = Mth.lerp(push, -2.95F + 0.32F * claw, -0.95F + 0.14F * claw), z = i * Mth.lerp(push, 0.1F + 0.12F * claw, -0.62F);
			arm.xRot = Mth.lerp(done, x, arm.xRot);
			arm.yRot = Mth.lerp(done, 0, arm.yRot);
			arm.zRot = Mth.lerp(done, z, arm.zRot);
			// Stretched out of the hole, long before the head follows.
			arm.y -= 6.5F * (1 - push);
			ModelPart leg = i > 0 ? m.leftLeg : m.rightLeg;
			// One knee after the other comes out of the hole.
			float climb = (i > 0 ? Mth.sin(Math.clamp((l.t - 0.55F) / 0.3F, 0F, 1F) * Mth.PI) : Mth.sin(Math.clamp((l.t - 0.75F) / 0.3F, 0F, 1F) * Mth.PI));
			leg.xRot = Mth.lerp(done, -0.95F * climb, leg.xRot);
		}
		m.head.xRot = Mth.lerp(done, -0.45F + 0.5F * push + 0.1F * Mth.sin(l.time * 0.5F), m.head.xRot);
		m.head.zRot = (1 - done) * 0.24F * Mth.sin(l.time * 0.62F + l.seed);
		m.body.zRot = (1 - done) * 0.07F * Mth.sin(l.time * 0.62F + l.seed);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		for (Sink s : SINKS.values()) {
			float age = now - s.since, open = Style.easeInOut(age / 8) * Style.easeInOut((s.ticks + 12 - age) / 12);
			if (open <= 0 || s.at.distanceToSqr(camera) > 60 * 60) continue;
			World3D.shadow(pose, out, camera, s.at.add(0, 0.02, 0), (s.wide + 0.35) * open, 0.95F * open);
			HeroCrowd.hole(pose, out, camera, s.at, s.wide, age, open, now);
		}
		for (Hole h : HOLES) {
			float age = now - h.since, gone = Style.easeInOut(Math.clamp((age - STAYS + 25) / 25F, 0F, 1F));
			if (age < 0 || h.at.distanceToSqr(camera) > 60 * 60) continue;
			World3D.shadow(pose, out, camera, h.at.add(0, 0.015, 0), 0.75 * Math.min(1, age / 10), 0.75F * (1 - gone));
			for (int i = 0; i < 9; i++) {
				// Every lump flies out in a small arc and comes to rest around the hole.
				float t = Math.clamp((age - i % 4 * 5) / 11F, 0F, 1F);
				if (t <= 0) continue;
				double a = i * 0.698 + h.seed, far = (0.5 + i * 37 % 5 * 0.06) * Style.easeOut(t);
				float size = 0.17F + i * 53 % 4 * 0.045F;
				double y = size * 0.3 + 0.85 * Math.sin(Math.PI * t) * (1 - t * 0.4) - gone * size * 1.2;
				World3D.block(pose, out, camera, h.at.add(Math.sin(a) * far, y, Math.cos(a) * far), h.block, size, size, size, i * 47 + t * 200, i * 31 + t * 160);
			}
		}
	}
}
