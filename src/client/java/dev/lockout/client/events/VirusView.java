package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What the block virus looks like: a sick heart, veins that run ahead and a skin that flashes where it bites. */
final class VirusView {
	private record Bite(BlockPos pos, float at) {
	}

	private static final List<Bite> BITES = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static final int LIGHT = 0xFFD94CFF, DARK = 0xFF7A1FE0;

	private VirusView() {
	}

	static void clear() {
		BITES.clear();
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		if (!what.equals("ill")) return false;
		tag.getListOrEmpty("at").forEach(t -> BITES.add(new Bite(BlockPos.containing(EventView.point((CompoundTag) t)), now)));
		return true;
	}

	static void tick(ClientLevel level, float now) {
		BITES.removeIf(b -> now - b.at > 22);
		EventView.Live live = EventView.get("block_virus");
		if (live == null || !live.started()) return;
		live.data().getListOrEmpty("cores").forEach(t -> {
			Vec3 at = EventView.point((CompoundTag) t);
			for (int i = 0; i < 3; i++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, r = 0.8 + RANDOM.nextDouble() * 1.4;
				level.addParticle(new DustParticleOptions(i == 0 ? 0xF06BFF : 0x8A2BE2, 1.2F), at.x + Math.cos(a) * r, at.y + RANDOM.nextDouble() * 2, at.z + Math.sin(a) * r, 0, 0.05, 0);
			}
		});
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		for (Bite b : BITES) {
			float t = (now - b.at) / 22;
			if (t < 0 || t > 1) continue;
			// The skin jumps out a little and sinks back.
			double grow = 0.02 + 0.16 * Math.sin(Math.min(1, t * 1.6) * Math.PI) * (1 - t);
			shell(pose, out, camera, Vec3.atCenterOf(b.pos), 0.5 + grow, Style.alpha(LIGHT, 0.75F * (1 - t)), Style.alpha(DARK, 0.5F * (1 - t)));
		}
		EventView.Live live = EventView.get("block_virus");
		if (live == null || !live.started()) return;
		live.data().getListOrEmpty("cores").forEach(t -> {
			Vec3 at = EventView.point((CompoundTag) t);
			// Beats twice, like a heart.
			float beat = now % 20 / 20, push = (float) (Math.exp(-beat * 9) + 0.6 * Math.exp(-Math.max(0, beat - 0.25F) * 9) * (beat > 0.25F ? 1 : 0));
			for (int i = 0; i < 3; i++) shell(pose, out, camera, at, 0.52 + i * 0.09 + push * 0.16, Style.alpha(LIGHT, 0.5F - i * 0.13F), Style.alpha(DARK, 0.4F - i * 0.1F));
			World3D.flare(pose, out, camera, at.add(0, 0.6, 0), 1.6F + push, Style.alpha(LIGHT, 0.45F), Style.alpha(DARK, 0));
			World3D.ring(pose, out, camera, at.add(0, 0.54, 0), beat * 9, beat * 9 + 0.7, Style.alpha(LIGHT, 0), Style.alpha(LIGHT, 0.5F * (1 - beat)));
			for (int i = 0; i < 4; i++) {
				double a = Math.PI / 2 * i + now * 0.02;
				Vec3 side = new Vec3(Math.cos(a), 0, Math.sin(a)).scale(0.22), foot = at.add(0, 0.5, 0);
				World3D.glow(pose, out, camera, foot.subtract(side), foot.add(side), foot.add(side.scale(0.3)).add(0, 26, 0), foot.subtract(side.scale(0.3)).add(0, 26, 0), Style.alpha(LIGHT, 0.4F), Style.alpha(DARK, 0));
			}
		});
	}

	private static void shell(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, double r, int top, int bottom) {
		Vec3[] v = new Vec3[8];
		for (int i = 0; i < 8; i++) v[i] = at.add((i & 1) == 0 ? -r : r, (i & 2) == 0 ? -r : r, (i & 4) == 0 ? -r : r);
		World3D.glow(pose, out, camera, v[2], v[3], v[7], v[6], top, top);
		World3D.glow(pose, out, camera, v[2], v[3], v[1], v[0], top, bottom);
		World3D.glow(pose, out, camera, v[6], v[7], v[5], v[4], top, bottom);
		World3D.glow(pose, out, camera, v[2], v[6], v[4], v[0], top, bottom);
		World3D.glow(pose, out, camera, v[3], v[7], v[5], v[1], top, bottom);
	}
}
