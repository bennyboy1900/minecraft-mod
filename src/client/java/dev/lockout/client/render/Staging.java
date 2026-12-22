package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.world.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * The entrances. Every reward names one of these in its data; each has its own props, motion of the item and particles.
 * The entrance lasts {@link #LENGTH} ticks, afterwards the item idles with a quiet version of its theme.
 */
public final class Staging {
	public static final int LENGTH = 62;
	private static final double FLOOR = 1.12;
	private static final RandomSource RANDOM = RandomSource.create();

	/** Where the item is right now, relative to its place. */
	public record Pose(Vec3 offset, float size, float spin) {
	}

	private Staging() {
	}

	private static float part(float t, float from, float to) {
		return Math.clamp((t - from) / (to - from), 0, 1);
	}

	/** Motion of the item. */
	public static Pose item(String type, float t) {
		float idleSpin = t * 2.4F;
		double bob = Math.sin(t * 0.09) * 0.12;
		if (t >= LENGTH || ClientOptions.get().reducedMotion) {
			float beat = type.equals("life") ? 1 + 0.08F * Math.max(0, Mth.sin(t * 0.35F)) : type.equals("pulse") ? 1 + 0.06F * Mth.sin(t * 0.16F) : 1;
			return new Pose(new Vec3(0, bob, 0), beat, idleSpin);
		}
		return switch (type) {
			case "freeze" -> new Pose(new Vec3(0, t < 42 ? 0 : bob, 0), t < 42 ? 0.72F : Mth.lerp(Style.easeBack(part(t, 42, 54)), 0.72F, 1), t < 42 ? 20 : idleSpin);
			case "spring" -> {
				// Three bounces that get lower.
				float b = t < 14 ? 1 - part(t, 0, 14) * part(t, 0, 14) : t < 32 ? hop(part(t, 14, 32)) * 0.6F : t < 46 ? hop(part(t, 32, 46)) * 0.35F : 0;
				double y = t < 46 ? -1.9 + b * 7 : Mth.lerp(Style.easeBack(part(t, 46, 60)), -1.9, 0);
				yield new Pose(new Vec3(0, y, 0), 1, t * 9);
			}
			case "lightning" -> new Pose(new Vec3(0, bob, 0), t < 40 ? 0 : Style.easeBack(part(t, 40, 50)) * (1 + 0.4F * (1 - part(t, 40, 58))), idleSpin);
			case "ender" -> {
				if (t >= 46) yield new Pose(new Vec3(0, bob, 0), Style.easeBack(part(t, 46, 56)), idleSpin);
				int hop = (int) (t / 9);
				double angle = hop * 2.3;
				float in = part(t % 9, 0, 3) * (1 - part(t % 9, 6.5F, 9));
				yield new Pose(new Vec3(Math.sin(angle) * 2.6, (hop % 3 - 1) * 0.9, Math.cos(angle) * 2.6), in * 0.8F, t * 18);
			}
			case "wind" -> {
				float down = Style.easeInOut(part(t, 0, 56));
				yield new Pose(new Vec3(Math.sin(t * 0.17) * 2.4 * (1 - down), 8 * (1 - down), Math.cos(t * 0.13) * 0.8 * (1 - down)), 1, (float) (Math.sin(t * 0.17) * 70 * (1 - down)) + idleSpin * down);
			}
			case "fire", "water" -> new Pose(new Vec3(0, Mth.lerp(Style.easeInOut(part(t, 22, 54)), -2.4, 0), 0), t < 20 ? 0 : Style.easeOut(part(t, 20, 34)), idleSpin);
			case "timber" -> new Pose(new Vec3(0, bob, 0), Style.easeBack(part(t, 38, 52)), idleSpin);
			case "mine" -> new Pose(Vec3.ZERO, t < 8 ? 0 : 0.55F + 0.45F * Style.easeBack(part(t, 46, 58)), idleSpin);
			case "pulse" -> new Pose(new Vec3(0, bob, 0), t < 10 ? 0 : (0.4F + 0.6F * part(t, 10, 52)) * (1 + 0.35F * Math.max(0, Mth.sin((t - 10) * 0.45F))), idleSpin);
			case "totem" -> new Pose(new Vec3(0, bob, 0), t < 6 ? 0 : Mth.lerp(Style.easeInOut(part(t, 18, 56)), 2.6F * Style.easeOut(part(t, 6, 16)), 1), t * (26 - 23 * part(t, 10, 60)));
			case "life" -> new Pose(new Vec3(0, bob, 0), t < 8 ? 0 : 0.7F + 0.3F * part(t, 8, 56) + 0.35F * Math.max(0, Mth.sin(t * 0.55F)) * (1 - part(t, 30, 60)), idleSpin);
			case "time" -> new Pose(new Vec3(0, bob, 0), Style.easeOut(part(t, 4, 20)), -(LENGTH - t) * (LENGTH - t) * 0.9F);
			case "build" -> new Pose(new Vec3(0, Mth.lerp(Style.easeBack(part(t, 40, 54)), 4, 0), 0), t < 40 ? 0 : 1, idleSpin);
			default -> new Pose(new Vec3(0, bob, 0), t < 34 ? 0 : Style.easeBack(part(t, 34, 48)), idleSpin);
		};
	}

	private static float hop(float t) {
		return 4 * t * (1 - t);
	}

	/** Everything around the item. */
	public static void props(String type, float t, PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, String icon, int color) {
		if (ClientOptions.get().reducedMotion) return;
		Vec3 ground = new Vec3(at.x, Stage.ARENA_CENTER.y + FLOOR, at.z);
		boolean entrance = t < LENGTH;
		switch (type) {
			case "freeze" -> {
				// Ice spikes grow around the podium, a block of ice holds the item until it shatters.
				float grow = Style.easeOut(part(t, 0, 24));
				float away = 1 - part(t, 220, 250);
				for (int i = 0; i < 9; i++) {
					double a = i * Math.PI * 2 / 9;
					float h = (0.7F + (i * 7 % 5) * 0.22F) * grow * away;
					Vec3 p = ground.add(Math.sin(a) * 2.1, h / 2, Math.cos(a) * 2.1);
					World3D.block(pose, out, camera, p, i % 2 == 0 ? "packed_ice" : "blue_ice", 0.42F, h, 0.42F, i * 40, 14);
				}
				if (t < 42) {
					float shake = t > 32 ? Mth.sin(t * 4) * 3 : 0;
					World3D.block(pose, out, camera, at, "ice", 1.75F * Style.easeOut(part(t, 6, 20)), 1.75F * Style.easeOut(part(t, 6, 20)), 1.75F * Style.easeOut(part(t, 6, 20)), 20 + shake, 0);
				}
			}
			case "spring" -> {
				float squash = 1;
				if (entrance) for (int hit : new int[]{14, 32, 46}) if (t >= hit) squash = Math.min(squash, 0.45F + 0.55F * Style.easeBack((t - hit) / 9F));
				World3D.block(pose, out, camera, ground.add(0, 0.45 * squash, 0), "slime_block", 1.5F / squash, 0.9F * squash, 1.5F / squash, 0, 0);
			}
			case "lightning" -> {
				for (int strike : new int[]{14, 26, 38}) if (t >= strike && t < strike + 5) bolt(pose, out, camera, at, strike, 1 - (t - strike) / 5F);
				if (!entrance && t % 90 < 3) bolt(pose, out, camera, at, (int) (t / 90), 0.5F);
			}
			case "fire" -> {
				float up = Style.easeOut(part(t, 4, 20));
				World3D.block(pose, out, camera, ground.add(0, 0.35 * up, 0), "magma_block", 1.5F, 0.7F * up, 1.5F, 45, 0);
			}
			case "water" -> {
				float up = Style.easeInOut(part(t, 6, 40)) * (1 - 0.72F * part(t, LENGTH, LENGTH + 20));
				float h = 3 * up;
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6 + t * 0.03;
					double b = a + Math.PI / 6;
					double r = 0.95 + 0.07 * Math.sin(t * 0.2 + i * 2);
					Vec3 p = ground.add(Math.sin(a) * r, 0, Math.cos(a) * r);
					Vec3 q = ground.add(Math.sin(b) * r, 0, Math.cos(b) * r);
					World3D.quad(pose, out, camera, p, q, q.add(0, h, 0), p.add(0, h, 0), 0x902A7BD8, 0x4056D8F0);
				}
			}
			case "timber" -> {
				// A tree trunk tips over and makes room.
				float fall = part(t, 14, 38);
				if (t < 60) {
					double tilt = 90 * fall * fall;
					float gone = 1 - part(t, 50, 60);
					for (int i = 0; i < 4; i++) {
						double rad = Math.toRadians(tilt);
						Vec3 p = ground.add(Math.sin(rad) * (i + 0.5), Math.cos(rad) * (i + 0.5) + 0.3 * fall, 0.4);
						World3D.block(pose, out, camera, p, "oak_log", 0.95F * gone, 0.98F, 0.95F * gone, 90, (float) tilt);
					}
				}
				World3D.block(pose, out, camera, ground.add(0, 0.2, 0), "oak_log", 1, 0.4F, 1, 0, 0);
			}
			case "mine" -> {
				String[] stones = {"stone", "cobblestone", "coal_ore", "stone", "iron_ore", "cobblestone", "gold_ore", "stone"};
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4 + t * (t < 48 ? 0 : 0.03);
					boolean broken = t > 14 + i * 4;
					if (!broken) {
						Vec3 p = at.add((i & 1) - 0.5, ((i >> 1) & 1) - 0.5, ((i >> 2) & 1) - 0.5);
						World3D.block(pose, out, camera, p, stones[i], 0.99F * Style.easeOut(part(t, 0, 8)), 0.99F, 0.99F, 0, 0);
					} else if (i % 2 == 0) {
						float r = 1.9F * Style.easeOut(part(t, 14 + i * 4, 26 + i * 4));
						World3D.block(pose, out, camera, at.add(Math.sin(a) * r, Math.sin(t * 0.08 + i) * 0.2, Math.cos(a) * r), stones[i], 0.26F, 0.26F, 0.26F, t * 5, t * 3);
					}
				}
			}
			case "pulse" -> {
				for (int i = 0; i < 3; i++) {
					float p = ((t + i * 18) % 54) / 54F;
					World3D.ring(pose, out, camera, ground.add(0, 0.03, 0), p * 7.5, p * 7.5 + 0.35, Style.alpha(color, (1 - p) * 0.8F), Style.alpha(color, 0));
				}
			}
			case "time" -> {
				// A clock face whose hands run backwards until the item has arrived.
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6;
					float s = 0.2F * Style.easeBack(part(t, i * 2, i * 2 + 8));
					World3D.block(pose, out, camera, ground.add(Math.sin(a) * 2.5, 0.12, Math.cos(a) * 2.5), i % 3 == 0 ? "gold_block" : "quartz_block", s * 1.6F, s, s * 1.6F, (float) Math.toDegrees(a), 0);
				}
				double hand = entrance ? -(LENGTH - t) * (LENGTH - t) * 0.012 : (t - LENGTH) * 0.02;
				World3D.strip(pose, out, camera, ground.add(0, 0.05, 0), ground.add(Math.sin(hand) * 2.1, 0.05, Math.cos(hand) * 2.1), 0.14F, Style.GOLD, Style.GOLD);
				World3D.strip(pose, out, camera, ground.add(0, 0.06, 0), ground.add(Math.sin(hand / 12) * 1.4, 0.06, Math.cos(hand / 12) * 1.4), 0.2F, Style.WARM, Style.WARM);
			}
			case "build" -> {
				String[] blocks = {"oak_planks", "bricks", "oak_planks", "bricks", "scaffolding", "scaffolding", "scaffolding", "scaffolding", "quartz_block"};
				for (int i = 0; i < 9; i++) {
					float in = Style.easeBack(part(t, i * 4, i * 4 + 9));
					Vec3 goal = i < 4 ? new Vec3((i & 1) - 0.5, 0.4, (i >> 1) - 0.5) : i < 8 ? new Vec3((i & 1) * 2.4 - 1.2, 0.5, ((i - 4) >> 1) * 2.4 - 1.2) : new Vec3(0, 0.95, 0);
					float s = i == 8 ? 0.9F : i < 4 ? 0.8F : 0.7F;
					World3D.block(pose, out, camera, ground.add(goal).add(0, (1 - in) * 3, 0), blocks[i], s * in, i == 8 ? 0.3F * in : s * in, s * in, (1 - in) * 90, 0);
				}
			}
			case "totem" -> {
				if (t > 4 && t < 50) {
					float flash = 1 - part(t, 4, 50);
					World3D.ring(pose, out, camera, ground.add(0, 0.05, 0), 0, 9 * (1 - flash), Style.alpha(Style.GOLD, flash * 0.7F), 0);
				}
			}
			case "orbit" -> {
				// Copies circle around the place and merge.
				if (entrance) {
					float r = 3.4F * (1 - Style.easeInOut(part(t, 14, 42)));
					if (t < 42) for (int i = 0; i < 5; i++) {
						double a = i * Math.PI * 2 / 5 + t * 0.16;
						World3D.item(pose, out, camera, at.add(Math.sin(a) * r, Math.sin(a * 2 + t * 0.1) * 0.5, Math.cos(a) * r), dev.lockout.client.ui.Panel.stack(icon), 0.7F * Style.easeOut(part(t, i * 2, i * 2 + 8)), t * 8);
					}
				}
			}
			default -> {
			}
		}
	}

	/** Jagged line from the ceiling, the same shape for the whole strike. */
	private static void bolt(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, int seed, float strength) {
		RandomSource random = RandomSource.create(seed * 7919L);
		Vec3 last = at.add(random.nextDouble() * 4 - 2, 13, random.nextDouble() * 3 - 1.5);
		int parts = 9;
		for (int i = 1; i <= parts; i++) {
			double spread = 1.3 * (1 - i / (double) parts);
			Vec3 next = new Vec3(at.x + (random.nextDouble() - 0.5) * 2 * spread, at.y + 13 - 14.4 * i / parts, at.z + (random.nextDouble() - 0.5) * spread);
			for (float w : new float[]{0.34F, 0.12F}) {
				int c = Style.alpha(w > 0.2F ? 0xFF6F8CFF : 0xFFFFFFFF, strength * (w > 0.2F ? 0.45F : 1));
				World3D.glow(pose, out, camera, last.add(-w, 0, 0), last.add(w, 0, 0), next.add(w, 0, 0), next.add(-w, 0, 0), c, c);
			}
			last = next;
		}
		World3D.ring(pose, out, camera, new Vec3(at.x, Stage.ARENA_CENTER.y + FLOOR + 0.05, at.z), 0, 5, Style.alpha(0xFFBFD0FF, strength * 0.8F), 0);
	}

	// ------------------------------------------------------------------ particles, once per tick

	public static void particles(String type, int t, Vec3 at, int color) {
		Vec3 ground = new Vec3(at.x, Stage.ARENA_CENTER.y + FLOOR, at.z);
		boolean entrance = t < LENGTH;
		boolean calm = ClientOptions.get().reducedMotion;
		if (calm && t % 6 != 0) return;
		switch (type) {
			case "freeze" -> {
				ring(ParticleTypes.SNOWFLAKE, ground, 2.2, entrance ? 5 : 1, 0.04);
				if (t == 42) burst(block("ice"), at, 60, 0.5);
			}
			case "spring" -> {
				if (t == 14 || t == 32 || t == 46) burst(ParticleTypes.ITEM_SLIME, ground.add(0, 0.8, 0), 18, 0.4);
			}
			case "lightning" -> {
				if (t == 14 || t == 26 || t == 38) burst(ParticleTypes.ELECTRIC_SPARK, at, 40, 0.9);
				else if (RANDOM.nextInt(entrance ? 2 : 6) == 0) burst(ParticleTypes.ELECTRIC_SPARK, at, 2, 0.5);
			}
			case "ender" -> {
				if (entrance && t % 9 == 0 || t == 46) burst(ParticleTypes.REVERSE_PORTAL, at.add(item(type, t + 0.5F).offset()), 26, 0.15);
				burst(ParticleTypes.PORTAL, at, entrance ? 4 : 1, 0.8);
			}
			case "wind" -> {
				if (t % (entrance ? 7 : 40) == 0) spawn(ParticleTypes.SMALL_GUST, at.add(item(type, t).offset()).add(0, -0.4, 0), Vec3.ZERO);
				ring(ParticleTypes.CLOUD, ground, 2.5, entrance ? 1 : 0, 0.02);
			}
			case "fire" -> {
				ring(ParticleTypes.FLAME, ground, 2.2, entrance ? 5 : 2, 0.05);
				if (t == 22 || !entrance && t % 60 == 0) burst(ParticleTypes.LAVA, ground.add(0, 0.7, 0), 8, 0.3);
			}
			case "water" -> {
				ring(ParticleTypes.SPLASH, ground, 1.2, entrance ? 8 : 2, 0.15);
				if (entrance) burst(ParticleTypes.BUBBLE_POP, ground.add(0, 1.6, 0), 3, 0.05);
				if (t % 10 == 0) spawn(ParticleTypes.NAUTILUS, at.add(rnd(1.6), rnd(1), rnd(1.6)), new Vec3(0, 0, 0));
			}
			case "timber" -> {
				if (t == 38) burst(block("oak_log"), ground.add(2, 0.3, 0.4), 40, 0.3);
				if (t % 6 == 0) spawn(block("oak_leaves"), ground.add(rnd(3), 4 + rnd(1), rnd(3)), new Vec3(0, -0.05, 0));
			}
			case "mine" -> {
				if (t >= 14 && t <= 42 && (t - 14) % 4 == 0) burst(block("stone"), at, 16, 0.35);
				if (!entrance && t % 9 == 0) spawn(ParticleTypes.WAX_ON, at.add(rnd(0.8), rnd(0.8), rnd(0.8)), Vec3.ZERO);
			}
			case "totem" -> {
				if (t >= 6 && t < 26) burst(ParticleTypes.TOTEM_OF_UNDYING, at, 14, 0.55);
				else if (t % 6 == 0) burst(ParticleTypes.TOTEM_OF_UNDYING, at, 1, 0.1);
			}
			case "life" -> {
				if (t % (entrance ? 6 : 18) == 0) spawn(ParticleTypes.HEART, at.add(rnd(0.9), 0.5 + rnd(0.4), rnd(0.9)), Vec3.ZERO);
			}
			case "time" -> {
				if (t % 3 == 0) ring(ParticleTypes.END_ROD, ground, 2.5, 1, 0.02);
			}
			case "build" -> {
				if (entrance && t % 4 == 0 && t < 40) burst(ParticleTypes.POOF, ground.add(rnd(1), 0.4, rnd(1)), 3, 0.04);
			}
			case "pulse" -> {
				if (t % 5 == 0) spawn(ParticleTypes.SCULK_SOUL, ground.add(rnd(2), 0.3, rnd(2)), new Vec3(0, 0.05, 0));
			}
			default -> {
				if (t == 42) burst(ParticleTypes.FIREWORK, at, 30, 0.2);
			}
		}
		// A few slow motes in the colour of the reward for everyone.
		if (t % 4 == 0) spawn(new DustParticleOptions(color & 0xFFFFFF, 0.9F), at.add(rnd(1.4), rnd(1.1), rnd(1.4)), new Vec3(0, 0.02, 0));
	}

	static ParticleOptions block(String id) {
		return new BlockParticleOption(ParticleTypes.BLOCK, BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState());
	}

	static double rnd(double spread) {
		return (RANDOM.nextDouble() * 2 - 1) * spread;
	}

	static void spawn(ParticleOptions particle, Vec3 at, Vec3 speed) {
		var level = Minecraft.getInstance().level;
		if (level != null) level.addParticle(particle, at.x, at.y, at.z, speed.x, speed.y, speed.z);
	}

	static void burst(ParticleOptions particle, Vec3 at, int count, double speed) {
		if (ClientOptions.get().reducedMotion) count = Math.min(count, 4);
		for (int i = 0; i < count; i++) spawn(particle, at.add(rnd(0.35), rnd(0.35), rnd(0.35)), new Vec3(rnd(speed), rnd(speed), rnd(speed)));
	}

	private static void ring(ParticleOptions particle, Vec3 center, double radius, int count, double up) {
		for (int i = 0; i < count; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			spawn(particle, center.add(Math.sin(a) * radius, 0.1, Math.cos(a) * radius), new Vec3(0, up, 0));
		}
	}
}
